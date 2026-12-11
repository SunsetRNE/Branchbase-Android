package com.branchbase.messages

/**
 * 环境端口（规格 `docs/specs/messages-module-design.md` §2）：时钟、预加载开关、日志。
 *
 * 抽成端口是为了让窗口 / 退避 / TTL 这类**只看时间**的策略能在纯 JVM 单测里驱动。
 */
interface MessageEnv {
    fun nowMs(): Long

    /** 「预加载」开关（478 口径：只看开关，不看计费标记）。 */
    fun prefetchEnabled(): Boolean

    /** 一行日志；tag 固定 `消息守护`（登记在壳的 `LOG_ANCHORS`，收到日志的人 grep 一个词看全部结局）。 */
    fun log(line: String)
}
