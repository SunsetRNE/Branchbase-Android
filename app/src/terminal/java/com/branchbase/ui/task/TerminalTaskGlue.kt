package com.branchbase.ui.task

import android.content.Context
import android.content.Intent
import com.branchbase.terminal.TerminalBridgeGlue
import com.branchbase.terminal.TerminalEnd
import com.branchbase.terminal.TerminalEndReason
import com.branchbase.terminal.TerminalSessionManager
import com.branchbase.terminal.TerminalTaskHooks
import com.branchbase.terminal.terminalEndText
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * 终端会话 ↔ 任务记录的接线：会话开始时建一条记录，结束时把它收成成功 / 失败 / 取消。
 *
 * ## 为什么在这个源集里
 *
 * 本目录（`app/src/terminal/java`）只加进带 `:terminal` 的通道（见 `app/build.gradle.kts` 的 `sourceSets`）：
 * 这里在编译期引用 `:terminal` 的类型，放进 `src/main` 的话不带终端的正式版编不过。
 *
 * `BranchbaseApp` 按**类名**装进来（[TerminalContract.GLUE_CLASS]）；不带终端的包里这个类不存在，装配静默跳过。
 */
internal object TerminalTaskGlue : TerminalTaskHooks, TerminalTaskPort {

    /** 单线程：保证「建记录 → 记映射」一定排在同一会话的「收记录」之前。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    /** 任务记录 id → 会话编号。只在进程内有效；会话活着时它的记录一定在本进程里。 */
    private val sessionIds = ConcurrentHashMap<Long, Long>()

    /** 会话编号 → 正在写的「开始」记录（写完才知道记录 id）。 */
    private val starting = ConcurrentHashMap<Long, Deferred<Long>>()

    @Volatile
    private var app: Context? = null

    /** 必须在 `TerminalSessionManager.taskHooks` 指向本类**之前**调用。 */
    @JvmStatic
    fun install(context: Context) {
        val application = context.applicationContext
        app = application
        TerminalSessionManager.taskHooks = this
        TerminalTaskRegistry.port = this
        // 能力桥的壳侧接线（同一源集里的另一个类）：把只读能力交给 `:terminal` 的命令层。
        TerminalBridgeGlue.install(application)
        // 进程刚起：上次留下的「运行中」终端记录对应的会话已经随进程没了，收成失败。
        scope.launch {
            for (record in TaskStore.list(application)) {
                if (record.kind == TaskKind.TERMINAL && record.status == TaskStatus.RUNNING) {
                    TaskStore.finish(
                        application,
                        record.id,
                        TaskStatus.FAILED,
                        application.getString(com.branchbase.terminal.R.string.terminal_session_ended),
                    )
                }
            }
        }
    }

    override fun onSessionStarted(sessionId: Long, title: String) {
        // app 在 install 里就设好了，回调只会在那之后到来；真为 null 只可能是进程状态异常，放弃记这条。
        val context = app ?: return
        val record = scope.async { TaskStore.start(context, TaskKind.TERMINAL, title) }
        starting[sessionId] = record
        scope.launch {
            val recordId = record.await()
            if (recordId > 0L) sessionIds[recordId] = sessionId
        }
    }

    override fun onSessionEnded(sessionId: Long, end: TerminalEnd) {
        val context = app ?: return
        val record = starting.remove(sessionId)
        scope.launch {
            val recordId = record?.await() ?: 0L
            if (recordId <= 0L) return@launch
            sessionIds.remove(recordId)
            val status = when {
                end.reason != TerminalEndReason.EXITED -> TaskStatus.CANCELED
                end.exitCode == 0 -> TaskStatus.SUCCESS
                else -> TaskStatus.FAILED
            }
            TaskStore.finish(context, recordId, status, terminalEndText(context, end))
        }
    }

    override fun openSession(context: Context, recordId: Long): Boolean {
        val sessionId = sessionIds[recordId] ?: return false
        if (TerminalSessionManager.find(sessionId) == null) return false
        context.startActivity(
            Intent().setClassName(context, TerminalContract.ACTIVITY_CLASS)
                .putExtra(TerminalContract.EXTRA_SESSION_ID, sessionId),
        )
        return true
    }

    override fun endSession(recordId: Long) {
        val sessionId = sessionIds[recordId] ?: return
        TerminalSessionManager.find(sessionId)?.let { TerminalSessionManager.finish(it) }
    }
}
