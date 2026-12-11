package com.branchbase.messages

/**
 * 网络**写**端口：四种远端写操作（规格 `docs/specs/messages-module-design.md` §2 / §3 `messages.mutate.*`）。
 *
 * 与读端口 [MessageHttp] 分开是有意的：将来 L2 的权限模型按「读 / 写」授权（规格 §7）。
 *
 * 串行与批量间隔（`NOTIF_BULK_GAP_MS` = 120ms）是**模块的限流保护**，不是这个端口的事 ——
 * 实现只管「给定一组 id，逐条执行并如实回答成没成」。
 */
interface MessageRemoteWrites {
    suspend fun markRead(threadIds: List<String>): Boolean

    suspend fun markDone(threadIds: List<String>): Boolean

    suspend fun mute(threadIds: List<String>): Boolean

    suspend fun markAllRead(): Boolean
}
