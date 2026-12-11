package com.branchbase.messages

/**
 * 网络**写**端口：四种远端写操作（规格 `docs/specs/messages-module-design.md` §2 / §3 `messages.mutate.*`）。
 *
 * 与读端口 [MessageHttp] 分开是有意的：将来 L2 的权限模型按「读 / 写」授权（规格 §7）。
 *
 * ## M4 按真实调用收敛：一次一条
 *
 * 草案里三个方法收的是 `List<String>`；M4 把串行与批量间隔（`NOTIF_BULK_GAP_MS` = 120ms）收进模块后，
 * 循环是模块的事 —— 端口只管「把这一条写出去，如实回答成没成」。批量路径要逐条知道谁失败了
 * （只回滚失败的那些），一次收一组也拿不到这个结果。
 *
 * 凭据由壳在**每次调用时**现取（401 续期后的新令牌立刻生效）；端口实现里不缓存 host / token。
 */
interface MessageRemoteWrites {
    suspend fun markRead(threadId: String): Boolean

    suspend fun markDone(threadId: String): Boolean

    suspend fun mute(threadId: String): Boolean

    suspend fun markAllRead(): Boolean
}
