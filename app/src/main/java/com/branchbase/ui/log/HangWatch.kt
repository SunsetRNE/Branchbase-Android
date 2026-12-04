package com.branchbase.ui.log

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 主线程卡顿守望：把「**主线程被占住多久、卡在哪一行**」记进日志。
 *
 * ## 为什么必须有它（[FrameWatch] 天生抓不到这一类）
 *
 * [FrameWatch] 监听的是系统下发的 `FrameMetrics` —— **一帧画完了才有回调**。而我们真实遇到的
 * 两次闪退正是这个盲区：切到「发布」Tab 之后那一帧**再也没画完**，进程在约 5 秒后静默消失，
 * 日志里最后一条还是切页前的那一帧（105.6ms），ERROR/WARN 计数 0、没有任何栈。
 * 「阻塞的那一帧」在 FrameWatch 的视角里等于**不存在** —— 于是我们手上只有症状，没有现场。
 *
 * ## 它怎么工作
 *
 * 后台守护线程每 [PROBE_MS] 往主线程 `Handler` 投一枚探针（`latch.countDown()`），然后带超时
 * 等回音：
 *
 * - 正常：毫秒级返回，代价是每秒一次空投递，**可忽略**；
 * - 异常：主线程 [BLOCK_MS] 没回 → 卡住了。此时**从守望线程**（不是主线程，主线程正卡着）
 *   把 `主线程卡住 ≥Nms · 页面「…」` 与**主线程当前的调用栈**写进日志。
 *
 * 写盘走 `LogManager` 的异步队列（`FileAppender` 自己的线程），所以**即使主线程一直卡到被系统杀掉，
 * 这几行也已经落盘** —— 下一次导出的日志包里就能看到「卡在哪一行」。这是它与
 * [ExitWatch][ExitReport]（读系统 `ApplicationExitInfo`，只能事后给原因码 + 系统留下的 trace）
 * 的分工：一个给**现场**，一个给**结论**。
 *
 * ## 边界（诚实写下来，免得日志被误读）
 *
 * - 「≥Nms」是**下界**：探针只能证明「到这为止还没回」，真实卡顿时长由恢复时的
 *   `主线程恢复（约卡了 Nms）` 那一行补全；
 * - 卡在 native（JNI / Rust core）里时，栈里看不到被调用的 native 函数内部帧，只能看到
 *   `nativeXxx` 这一层 —— 那正是 [ExitReport] 的 tombstone 可打印串要补的位；
 * - 不加任何设置开关：它只在「已经出问题」时写日志（正常时零输出），属于诊断地基而不是可选项。
 */
object HangWatch {

    /** 本仪表自己的 tag（写进日志与锚点表，见 `LogManager.lastUiMessage` 的排除用法）。 */
    internal const val MAIN_THREAD_LOG_TAG = "主线程"

    /** 探针间隔（ms）：每秒一次，正常时只是一次空投递。 */
    private const val PROBE_MS = 1_000L

    /** 探针超时（ms）：主线程这么久没回音 = 判定卡住。 */
    internal const val BLOCK_MS = 2_000L

    /** 同类日志最小间隔（ms）：一直卡着时不要每 5 秒刷一条同样的栈。 */
    private const val MIN_GAP_MS = 10_000L

    /** 栈最多记多少层：真机上 40 层足够认出手指头，再多的都是系统胶水帧。 */
    internal const val STACK_MAX_LINES = 40

    @Volatile private var installed = false

    /** 面板读取的最近一次卡顿（恢复后会把下界补成真实时长）。 */
    @Volatile private var lastStuckMs = 0L
    @Volatile private var lastStuckAt = 0L
    @Volatile private var hangCount = 0

    internal data class HangSnapshot(
        val lastStuckMs: Long,
        val lastAtMs: Long,
        val count: Int,
    )

    /** 面板 / 设置入口用的只读快照（无锁：三个字段各自 volatile，读到的组合最多差一次事件）。 */
    internal fun snapshot(): HangSnapshot = HangSnapshot(lastStuckMs, lastStuckAt, hangCount)

    @Volatile private var enabled = true

    /**
     * 是否在前台（`MainActivity.onStart` 置 true、`onStop` 置 false）。
     *
     * ## 为什么要有这个开关（M2 415 / review #4 P1-12）
     *
     * 探针是**常驻 1Hz** 的：哪怕界面完全静止、App 已经退到桌面，它仍每秒往主线程投一次空消息。
     * 主线程卡顿只可能发生在「有人在看、有帧要画」的时候 —— 退后台继续探是纯白干的周期唤醒
     * （M2 门禁「退桌面静置 60s 零周期唤醒」正是量这个）。
     *
     * 退后台时探针线程**阻塞等待**（[foregroundLock]），不是 `sleep(500)` 轮询：
     * 轮询本身仍是一次次定时唤醒，等于把 1Hz 换成 2Hz，门禁上是同一条账。
     */
    @Volatile private var foreground = true

    /** 后台等待用的锁；[setForeground] 唤回探针线程。 */
    private val foregroundLock = java.util.concurrent.locks.ReentrantLock()
    private val foregroundChanged = foregroundLock.newCondition()

    /** 打开 / 关闭（单测与极端省电场景用；默认开）。 */
    fun setEnabled(value: Boolean) {
        enabled = value
    }

    fun isEnabled(): Boolean = enabled

    /**
     * 切换前台态（`MainActivity.onStart` / `onStop`；可重复调用）。
     *
     * 退后台只在**状态真的翻转**时记一行，方便真机验收时确认「探针确实停了」；
     * 恢复时再记一行，两行之间不应出现任何 `主线程卡住` / `主线程恢复` 日志。
     */
    fun setForeground(value: Boolean) {
        if (foreground == value) return
        foregroundLock.lock()
        try {
            foreground = value
            LogManager.log(
                LogCategory.LOCAL_TASK,
                LogLevel.INFO,
                MAIN_THREAD_LOG_TAG,
                if (value) "主线程守望恢复（回到前台）" else "主线程守望暂停（退到后台，不再每秒投探针）",
            )
            foregroundChanged.signalAll()
        } finally {
            foregroundLock.unlock()
        }
    }

    /** 启动守望线程（幂等；可重复调用）。 */
    fun install() {
        if (installed) return
        installed = true
        Thread(::probeLoop, "bb-main-watch").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    private fun probeLoop() {
        val handler = Handler(Looper.getMainLooper())
        var lastAt = 0L
        var lastElapsed = 0L
        var stuckSince = 0L
        while (true) {
            // 后台：不探、不投、不写。阻塞等待而不是 sleep 轮询（理由见 [foreground]）。
            // 卡住中的本地状态一并清掉：否则「退后台前卡了 3 秒、回前台才恢复」会补一条
            // 横跨整个后台的假恢复时长。
            if (!foreground) {
                stuckSince = 0L
                lastAt = 0L
                lastElapsed = 0L
                foregroundLock.lock()
                try {
                    while (!foreground) foregroundChanged.await()
                } catch (_: InterruptedException) {
                    return
                } finally {
                    foregroundLock.unlock()
                }
                continue
            }
            val started = System.currentTimeMillis()
            val latch = CountDownLatch(1)
            handler.post { latch.countDown() }
            val answered = try {
                latch.await(BLOCK_MS, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                return
            }
            val elapsed = System.currentTimeMillis() - started

            if (answered) {
                // 上一次判定卡住之后第一次拿到回音 = 主线程活了，把真实时长补上
                if (stuckSince > 0L) {
                    if (enabled) logRecovered(started - stuckSince)
                    stuckSince = 0L
                    lastAt = 0L
                    lastElapsed = 0L
                }
            } else if (enabled) {
                if (stuckSince == 0L) stuckSince = started
                val now = System.currentTimeMillis()
                if (shouldReport(elapsed, now, lastAt, lastElapsed)) {
                    lastAt = now
                    lastElapsed = elapsed
                    hangCount++
                    lastStuckMs = elapsed
                    lastStuckAt = now
                    report(elapsed)
                }
            }

            try {
                Thread.sleep(PROBE_MS)
            } catch (_: InterruptedException) {
                return
            }
        }
    }

    /**
     * 这一次超时该不该**写**下来（纯函数，便于单测）。
     *
     * 限流不能吞掉更严重的现场：一直卡着时每 [MIN_GAP_MS] 最多一条，但如果这一次测到的下界
     * **比上次记下的更长**，说明卡得更久了，也得记 —— 否则日志里会留下「只卡了 2 秒」的假象。
     */
    internal fun shouldReport(elapsedMs: Long, nowMs: Long, lastAtMs: Long, lastElapsedMs: Long): Boolean =
        elapsedMs >= BLOCK_MS && (nowMs - lastAtMs >= MIN_GAP_MS || elapsedMs > lastElapsedMs)

    private fun report(elapsedMs: Long) {
        val page = LogManager.lastUiMessage(excludeTag = MAIN_THREAD_LOG_TAG)
        LogManager.log(
            LogCategory.LOCAL_TASK, LogLevel.WARN, MAIN_THREAD_LOG_TAG,
            hangMessage(elapsedMs, page, mainThreadStack()),
        )
    }

    private fun logRecovered(stuckMs: Long) {
        // 恢复这一刻才知道真实时长：把卡住时记下的下界补成真实值，面板读的就是它
        lastStuckMs = stuckMs
        lastStuckAt = System.currentTimeMillis()
        val page = LogManager.lastUiMessage(excludeTag = MAIN_THREAD_LOG_TAG)
        LogManager.log(
            LogCategory.LOCAL_TASK, LogLevel.WARN, MAIN_THREAD_LOG_TAG,
            recoveredMessage(stuckMs, page),
        )
    }

}

/** 主线程当前的调用栈（在守望线程上取，安全；native 内部帧看不到，见类注释）。 */
internal fun mainThreadStack(): List<String> =
    Looper.getMainLooper().thread.stackTrace.map { it.toString() }

/**
 * 卡住那一刻的正文（纯函数，便于单测）。
 *
 * 多行是有意的：调用栈天然多行，而日志格式的契约是「一行一条、每行都带表头」——
 * 逐行补表头的活由 `logFileLines` 统一做（1.1.12 起），所以这里只管正文。
 */
internal fun hangMessage(
    elapsedMs: Long,
    page: String?,
    stack: List<String>,
    maxLines: Int = HangWatch.STACK_MAX_LINES,
): String {
    val sb = StringBuilder(256)
    sb.append("主线程卡住 ≥").append(elapsedMs).append("ms（后台每 1s 投一次探针，这次 ")
        .append(elapsedMs).append("ms 没回；「≥」是下界）")
    if (!page.isNullOrBlank()) sb.append(" · 页面「").append(page).append('」')
    val kept = trimStack(stack, maxLines)
    if (kept.isEmpty()) {
        sb.append('\n').append("主线程栈取不到（可能整个进程都卡在 native / 内核里，见异常退出上报）")
    } else {
        sb.append('\n').append("主线程栈 ").append(stack.size).append(" 层：")
        kept.forEach { sb.append('\n').append(it) }
    }
    return sb.toString()
}

/** 主线程恢复时的正文（纯函数，便于单测）：补上「到底卡了多久」。 */
internal fun recoveredMessage(stuckMs: Long, page: String?): String {
    val sb = StringBuilder(64)
    sb.append("主线程恢复：约卡了 ").append(stuckMs).append("ms 后继续（上一条的「≥」到此为止）")
    if (!page.isNullOrBlank()) sb.append(" · 页面「").append(page).append('」')
    return sb.toString()
}

/** 只留前 [maxLines] 层，末尾交代还有多少层没记（纯函数，便于单测）。 */
internal fun trimStack(frames: List<String>, maxLines: Int = HangWatch.STACK_MAX_LINES): List<String> {
    if (maxLines <= 0) return emptyList()
    if (frames.size <= maxLines) return frames
    return frames.take(maxLines) + "…（余下 ${frames.size - maxLines} 层没记）"
}
