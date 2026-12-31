package com.branchbase.ui.task

import android.content.Context

/**
 * 壳与 `:terminal` 之间的约定（终端页类名、Intent 额外键、接线类名）。
 *
 * 壳在编译期不依赖 `:terminal`（只有 Beta 类通道带），所以两边各写一份字面量，
 * 由 `TerminalContractTest` 逐字核对。
 */
internal object TerminalContract {
    const val ACTIVITY_CLASS = "com.branchbase.terminal.TerminalActivity"
    const val EXTRA_SESSION_ID = "com.branchbase.terminal.extra.SESSION_ID"
    const val GLUE_CLASS = "com.branchbase.ui.task.TerminalTaskGlue"
}

/**
 * 任务页对终端会话的两个动作（按**任务记录 id**）。
 *
 * 实现住在 `src/terminal/java` 的接线类里（只有带 `:terminal` 的通道才编），
 * 经 [TerminalTaskRegistry] 注入；没有终端能力的包里 [TerminalTaskRegistry.port] 恒为 `null`，
 * 任务页里也不会有终端记录。
 */
interface TerminalTaskPort {
    /** 打开终端页并切到这条记录对应的会话；会话已不在（进程重启过）时返回 `false`。 */
    fun openSession(context: Context, recordId: Long): Boolean

    /** 结束这条记录对应的会话（shell 与它正在跑的子进程一起杀掉）。 */
    fun endSession(recordId: Long)
}

object TerminalTaskRegistry {
    @Volatile
    var port: TerminalTaskPort? = null
}
