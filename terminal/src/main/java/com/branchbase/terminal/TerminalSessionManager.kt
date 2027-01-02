package com.branchbase.terminal

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 会话为什么结束。 */
enum class TerminalEndReason {
    /** shell 自己退出（`exit`、命令跑完、被外部信号杀死）。 */
    EXITED,

    /** 用户在终端页、通知或任务页里结束。 */
    KILLED,

    /** 空闲太久被自动结束（见 [TerminalIdlePolicy]）。 */
    IDLE_TIMEOUT,
}

/**
 * 会话结束后的最终状态。
 *
 * @param exitCode shell 的退出码（被信号杀死是负的信号号）；读不到时为 `null`。
 */
data class TerminalEnd(val reason: TerminalEndReason, val exitCode: Int?)

/**
 * 壳注入的会话事件回调（`:terminal` 不认识任务页，只管把「开始 / 结束」发出去）。
 *
 * 两个回调都在主线程上调用，实现方自己决定怎么落库。
 */
interface TerminalTaskHooks {
    fun onSessionStarted(sessionId: Long, title: String)
    fun onSessionEnded(sessionId: Long, end: TerminalEnd)
}

/** 同时活着的会话到了 [TerminalSessionManager.MAX_LIVE_SESSIONS] 条。 */
class TerminalSessionLimitException(val limit: Int) : IllegalStateException("terminal session limit: $limit")

/**
 * 会话表里的一行：会话本身 + 它此刻的结束状态（还在跑是 `null`）。
 *
 * 结束状态并进这一行，而不是只存在会话里：表每次有变化（新建 / 结束 / 移除）都发一份**全新的列表**，
 * 订阅者（前台服务、页面）才收得到「会话结束了」—— 只换一份内容相同的会话列表，`StateFlow` 不会发射。
 */
data class TerminalSessionState(val session: TerminalSession, val end: TerminalEnd?) {
    val id: Long get() = session.id
    val isLive: Boolean get() = end == null
}

/**
 * 进程级的会话表：会话归它所有，页面只是「挂上去看」。
 *
 * ## 为什么要有它
 *
 * 页面关掉后会话要继续跑（前台服务保活），所以会话不能由页面持有。页面每次打开时按 id 找回来，
 * 把同一个模拟器挂回 `Terminal` 组件即可（见 [TerminalSession]）。
 *
 * ## 线程
 *
 * [create] / [remove] / [find] 在主线程调用（会话的模拟器回调挂在主 Looper 上）；
 * 会话结束由读线程回调 [onSessionEnded]，转投到主线程再改表。空闲检查在一条后台线程上，
 * 只读表并调用会话自己的 [TerminalSession.finish]（任意线程可调）。
 */
object TerminalSessionManager {

    private const val TAG = "Terminal"

    /** 同时活着的会话上限：每条会话是一个 shell 进程加两条线程。 */
    const val MAX_LIVE_SESSIONS = 8

    /** 结束后还留着看的会话上限（留着是为了看最后那一屏）。 */
    private const val MAX_ENDED_SESSIONS = 3

    /** 多久读一次会话的工作目录（毫秒）。 */
    private const val CWD_POLL_MS = 2_000L

    private val _sessions = MutableStateFlow<List<TerminalSessionState>>(emptyList())

    /** 全部会话（含已结束的），按创建顺序。 */
    val sessions: StateFlow<List<TerminalSessionState>> = _sessions.asStateFlow()

    /** 壳注入的任务事件回调（`:app` 的接线）；没注入时为 `null`。 */
    @Volatile
    var taskHooks: TerminalTaskHooks? = null

    /**
     * 空闲多久自动结束（毫秒）；0 = 用默认的 30 分钟。
     *
     * 只给真机验证用：可调试的包里由 `TerminalActivity` 读 Intent 额外键设置（见 `EXTRA_IDLE_TIMEOUT_MS`）。
     */
    @Volatile
    var idleTimeoutOverrideMs: Long = 0L

    /** 实际生效的空闲时长（毫秒）。 */
    val idleTimeoutMs: Long get() = idleTimeoutOverrideMs.takeIf { it > 0 } ?: TerminalIdlePolicy.IDLE_TIMEOUT_MS

    /** 实际生效的空闲时长（分钟，至少 1），文案里用。 */
    val idleMinutes: Int get() = (idleTimeoutMs / 60_000L).toInt().coerceAtLeast(1)

    private val mainHandler = Handler(Looper.getMainLooper())
    private var nextId = 1L
    private var appContext: Context? = null
    private var idleExecutor: ScheduledExecutorService? = null
    private var idleFuture: ScheduledFuture<*>? = null
    private var cwdFuture: ScheduledFuture<*>? = null

    /** 已经为「读不到 `/proc/<pid>/stat`」打过日志的会话（只在空闲检查线程上碰）：同一条会话只打一次，免得每分钟刷。 */
    private val statUnreadableLogged = mutableSetOf<Long>()

    /**
     * 新建一条会话并拉起前台服务。**必须在主线程调用。**
     *
     * @throws TerminalSessionLimitException 活着的会话已到上限。
     * @throws Throwable 起不了伪终端或 shell（唤醒管道已收掉）。
     */
    fun create(context: Context): TerminalSession {
        val app = context.applicationContext
        val live = _sessions.value.count { it.isLive }
        if (live >= MAX_LIVE_SESSIONS) throw TerminalSessionLimitException(MAX_LIVE_SESSIONS)
        val id = nextId
        val title = app.getString(R.string.terminal_session_title, id)
        // 能力桥：脚本要在 shell 起来前写好（PATH 里就指着那个目录），监听起不来只记日志。
        TerminalBridge.onSessionCreated(app)
        val session = TerminalSession.start(app, id, title, ::onSessionEnded)
        nextId = id + 1
        appContext = app
        _sessions.value = _sessions.value + TerminalSessionState(session, null)
        taskHooks?.onSessionStarted(id, title)
        // 后台拉不起前台服务（应用不在前台）时会话照常跑，只是没有保活与通知：记一条日志。
        runCatching { TerminalService.start(app) }
            .onFailure { Log.w(TAG, "拉起终端前台服务失败：${it.javaClass.simpleName}") }
        startIdleWatcher()
        Log.i(TAG, "会话 $id 启动（pid=${session.pid}，活着的会话 ${live + 1} 条）")
        return session
    }

    /** 按 id 找会话（含已结束的）。 */
    fun find(id: Long): TerminalSession? = _sessions.value.firstOrNull { it.id == id }?.session

    /** 最近一条还活着的会话。 */
    fun mostRecentLive(): TerminalSession? = _sessions.value.lastOrNull { it.isLive }?.session

    /** 结束一条会话（默认按「用户结束」算）。 */
    fun finish(session: TerminalSession, reason: TerminalEndReason = TerminalEndReason.KILLED) {
        session.finish(reason)
    }

    /** 把一条已结束的会话从表里拿掉（活着的拿不掉：先 [finish]）。 */
    fun remove(session: TerminalSession) {
        if (session.isLive) return
        _sessions.value = _sessions.value.filterNot { it.id == session.id }
    }

    /** 读线程收尾后回调：转投主线程改表、通知壳、收掉通知与空闲检查。 */
    private fun onSessionEnded(session: TerminalSession) {
        mainHandler.post {
            val end = session.end.value ?: return@post
            val current = _sessions.value
            if (current.none { it.id == session.id }) return@post
            _sessions.value = current.map { if (it.id == session.id) it.copy(end = end) else it }
            taskHooks?.onSessionEnded(session.id, end)
            if (end.reason == TerminalEndReason.IDLE_TIMEOUT) {
                appContext?.let { TerminalNotifications.postIdleEnded(it, session) }
            }
            trimEnded()
            if (_sessions.value.none { it.isLive }) stopIdleWatcher()
            Log.i(TAG, "会话 ${session.id} 结束：${end.reason}，退出码 ${end.exitCode}")
        }
    }

    /** 已结束的会话只留最近 [MAX_ENDED_SESSIONS] 条。 */
    private fun trimEnded() {
        val current = _sessions.value
        val ended = current.filter { !it.isLive }
        if (ended.size <= MAX_ENDED_SESSIONS) return
        val drop = ended.take(ended.size - MAX_ENDED_SESSIONS).map { it.id }.toSet()
        _sessions.value = current.filterNot { it.id in drop }
    }

    private fun startIdleWatcher() {
        if (idleFuture != null) return
        val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "terminal-idle").apply { isDaemon = true }
        }
        // 验证时把时长调短了，检查间隔也跟着短（最短 1 秒），否则要等满一个间隔才看得到。
        val interval = minOf(TerminalIdlePolicy.CHECK_INTERVAL_MS, (idleTimeoutMs / 4).coerceAtLeast(1_000L))
        idleExecutor = executor
        idleFuture = executor.scheduleWithFixedDelay(::checkIdle, interval, interval, TimeUnit.MILLISECONDS)
        // 工作目录：浮窗与通知上的路径要跟着 shell 的 `cd` 变（读一次符号链接，开销可忽略）。
        cwdFuture = executor.scheduleWithFixedDelay(::refreshCwds, CWD_POLL_MS, CWD_POLL_MS, TimeUnit.MILLISECONDS)
    }

    private fun stopIdleWatcher() {
        idleFuture?.cancel(false)
        idleFuture = null
        cwdFuture?.cancel(false)
        cwdFuture = null
        idleExecutor?.shutdown()
        idleExecutor = null
    }

    /**
     * 后台线程：逐条刷新活着会话的工作目录；变了就重发那条会话的通知。
     *
     * 浮窗不用这里推：它自己订阅 [TerminalSession.cwd]。通知得主动重发（会话表没变，前台服务不会自己同步）。
     */
    private fun refreshCwds() {
        runCatching {
            for (state in _sessions.value) {
                if (!state.isLive) continue
                val session = state.session
                val before = session.cwd.value
                session.refreshCwd()
                if (session.cwd.value == before) continue
                val context = appContext ?: continue
                mainHandler.post {
                    // 轮询到重发之间会话可能已经结束：那就别把通知发回去（服务撤过了）。
                    if (session.isLive) TerminalNotifications.postSession(context, session)
                }
            }
        }.onFailure { Log.w(TAG, "读会话工作目录出错", it) }
    }

    /** 后台线程：逐条看活着的会话，空闲够久且前面没有命令在跑就结束它。 */
    private fun checkIdle() {
        // 定时任务里抛异常会被静默取消：包一层，出错只记日志、检查照常继续。
        runCatching {
            val now = SystemClock.elapsedRealtime()
            val timeout = idleTimeoutMs
            for (state in _sessions.value) {
                if (!state.isLive) continue
                val session = state.session
                val job = session.foregroundJob()
                if (job == null) {
                    if (statUnreadableLogged.add(session.id)) {
                        Log.w(TAG, "读不到 /proc/${session.pid}/stat：会话 ${session.id} 不做空闲判定")
                    }
                    continue
                }
                if (TerminalIdlePolicy.shouldEnd(session.lastActivityAt, now, job, timeout)) {
                    Log.i(TAG, "会话 ${session.id} 空闲 ${(now - session.lastActivityAt) / 60_000L} 分钟，自动结束")
                    session.finish(TerminalEndReason.IDLE_TIMEOUT)
                }
            }
        }.onFailure { Log.w(TAG, "空闲检查出错：${it.javaClass.simpleName}") }
    }
}

/**
 * 会话结束状态的一句话（终端页副标题、会话列表、任务记录详情共用）。
 */
fun terminalEndText(context: Context, end: TerminalEnd): String = when (end.reason) {
    TerminalEndReason.EXITED -> when {
        end.exitCode == null -> context.getString(R.string.terminal_session_ended)
        end.exitCode >= 0 -> context.getString(R.string.terminal_exited, end.exitCode)
        else -> context.getString(R.string.terminal_signaled, -end.exitCode)
    }
    TerminalEndReason.KILLED -> context.getString(R.string.terminal_session_ended_by_user)
    TerminalEndReason.IDLE_TIMEOUT ->
        context.getString(R.string.terminal_session_ended_idle, TerminalSessionManager.idleMinutes)
}
