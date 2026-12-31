package com.branchbase.terminal

/**
 * 空闲判定（纯 Kotlin，不碰 Android；单测在 `:app` 的 `TerminalIdlePolicyTest`）。
 *
 * 会话「空闲」= 这么久既没有输入也没有输出，**并且** shell 前面没有命令在跑。
 *
 * 为什么要看「前面有没有命令在跑」：`sleep 3600`、不带进度的大文件传输、安静编译这类命令
 * 本来就半小时不出一个字节，只看输入输出会把它们当成忘了关的会话杀掉（可能打断一次推送或构建）。
 * 所以前台有命令时不算空闲；读不到 `/proc/<pid>/stat`（[foregroundJob] 返回 `null`）时同样不算 ——
 * 宁可多留一条会话，也不杀错。
 *
 * 后台命令（`cmd &`）不在保护范围内：shell 没在等它，按上面的定义仍算空闲。
 */
object TerminalIdlePolicy {

    /** 多久没有输入也没有输出就算空闲：30 分钟。 */
    const val IDLE_TIMEOUT_MS = 30L * 60 * 1000

    /** 多久查一次空闲（正常情况下）。 */
    const val CHECK_INTERVAL_MS = 60_000L

    /**
     * `/proc/<pid>/stat` 的内容里，shell 前面有没有命令在跑。
     *
     * 第 8 个字段 `tpgid` 是控制终端的**前台进程组**；shell 自己的进程组是 `pgrp`。
     * 两者相同（或 `tpgid` 为 0，即没有前台进程组）说明 shell 自己在提示符前等着。
     *
     * 进程名 `comm` 可能含空格和括号（`(a b)`），所以从**最后一个** `)` 之后开始数：
     * 之后依次是 `state ppid pgrp session tty_nr tpgid …`。
     *
     * @return `true` 有前台命令；`false` 没有；`null` 内容读不出来或解析不了。
     */
    fun foregroundJob(statText: String): Boolean? {
        val close = statText.lastIndexOf(')')
        if (close < 0) return null
        val fields = statText.substring(close + 1).trim().split(Regex("\\s+"))
        if (fields.size < 6) return null
        val pgrp = fields[2].toIntOrNull() ?: return null
        val tpgid = fields[5].toIntOrNull() ?: return null
        return tpgid != 0 && tpgid != pgrp
    }

    /**
     * 这条会话该不该按空闲结束。
     *
     * @param foregroundJob [foregroundJob] 的结果；`null`（未知）时一律不结束。
     * @param timeoutMs 空闲多久算（默认 [IDLE_TIMEOUT_MS]）。
     */
    fun shouldEnd(
        lastActivityAt: Long,
        now: Long,
        foregroundJob: Boolean?,
        timeoutMs: Long = IDLE_TIMEOUT_MS,
    ): Boolean = foregroundJob == false && now - lastActivityAt >= timeoutMs
}
