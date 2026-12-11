package com.branchbase.messages.mutation

import com.branchbase.messages.MessageCache
import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageKeys
import com.branchbase.messages.MessageRemoteWrites
import com.branchbase.messages.MessageSession
import com.branchbase.messages.model.notifListPath
import com.branchbase.messages.state.MessageSnapshot
import kotlinx.coroutines.delay

/**
 * 批量写操作之间的时间隔（毫秒）：避免同一秒内连发多次写请求触发 GitHub 的二级速率限制。
 *
 * 规格 §4「保留的硬参数」之一，原样从页面带走 —— 不是可以随手删掉的魔法数。
 */
const val NOTIF_BULK_GAP_MS = 120L

/** 远端写操作的种类（与页面多选态的三种批量动作一一对应；页面的 `BulkOp` 由壳薄封装映射到这里）。 */
enum class NotifMutation(val label: String) {
    READ("已读"),
    DONE("完成"),
    MUTE("静音"),
}

/**
 * 消息的**远端写操作**（规格 `docs/specs/messages-module-design.md` §1「写操作」→ `messages/mutation/`）。
 *
 * ## 为什么搬
 *
 * 四种写操作原先散在页面里：单条已读 / 单条完成 / 批量三种 / 全部已读 / 单条静音。
 * 只有批量那一路带 120ms 间隔，单条路径（折叠行会打散成组内 N 条）是一口气连发；
 * 成功后「删列表缓存 + 让快照失效」也是页面里另写的一份。现在**串行 + 间隔的限流保护、
 * 成功后的失效、每轮一行日志**都在这里，页面只留乐观更新与回滚的界面状态机。
 *
 * ## 口径（逐条照搬，别当成可改的细节）
 *
 * - **串行**，每条之间隔 [NOTIF_BULK_GAP_MS]（最后一条之后不再等）；不并发；
 * - 单条路径（[markRead] / [markDone] / [mute]）：**第一个失败即停**并如实回 `false` ——
 *   不把「一半成功」说成成功，也不继续硬打远端；
 * - 批量路径（[bulk]）：单条失败**不影响后续**，返回失败的那些 id 供页面只回滚它们；
 * - 成功后失效：删掉首屏列表的缓存键（`notifications:<notifListPath()>`，[MessageKeys] 是唯一真源）
 *   并让进程内快照失效 —— 首页那一路与消息页共用同一个键，删掉它首页自然回源。
 *   **静音是例外**（沿用搬动前的口径）：单条静音不改列表内容，不做失效；批量静音全部成功时仍失效。
 * - 写操作**不重试**（规格 §4「写操作不重试」：重放有副作用）；401 也不走续期自愈。
 * - 凭据不全时一个请求都不发。
 */
class NotifMutations(
    private val writes: MessageRemoteWrites,
    private val cache: MessageCache,
    private val session: MessageSession,
    private val env: MessageEnv,
    private val snapshot: MessageSnapshot,
) {

    /** 单条已读（折叠行由调用方打散成组内全部 id）：全部成功才 `true` 并失效缓存与快照。 */
    suspend fun markRead(threadIds: List<String>): Boolean = single(NotifMutation.READ, threadIds, invalidate = true)

    /** 单条完成：全部成功才 `true` 并失效缓存与快照。 */
    suspend fun markDone(threadIds: List<String>): Boolean = single(NotifMutation.DONE, threadIds, invalidate = true)

    /** 单条静音：只动远端，本地没有任何可见状态可失效（沿用搬动前的口径）。 */
    suspend fun mute(threadIds: List<String>): Boolean = single(NotifMutation.MUTE, threadIds, invalidate = false)

    /** 全部已读：服务端整表清空，一次请求；成功才 `true` 并失效缓存与快照。 */
    suspend fun markAllRead(): Boolean {
        if (blankCredentials()) {
            env.log("写操作 ▸ 全部已读 ▸ 没发（凭据不全）")
            return false
        }
        val ok = writes.markAllRead()
        if (ok) invalidate()
        env.log("写操作 ▸ 全部已读 ▸ " + if (ok) "成功" else "失败")
        return ok
    }

    /**
     * 批量写：串行 + 间隔，单条失败不影响后续。
     *
     * @return 失败的那些 thread id（顺序与入参一致）；空集 = 全部成功，此时已失效缓存与快照。
     */
    suspend fun bulk(op: NotifMutation, threadIds: List<String>): Set<String> {
        if (blankCredentials()) {
            env.log("批量写 ▸ ${op.label} ▸ ${threadIds.size} 条｜没发（凭据不全）")
            return threadIds.toSet()
        }
        val failed = mutableListOf<String>()
        threadIds.forEachIndexed { index, id ->
            if (!writeOne(op, id)) failed += id
            if (index != threadIds.lastIndex) delay(NOTIF_BULK_GAP_MS)
        }
        if (failed.isEmpty()) invalidate()
        env.log(
            "批量写 ▸ ${op.label} ▸ ${threadIds.size} 条｜" +
                if (failed.isEmpty()) "全部成功" else "失败 ${failed.size} 条",
        )
        return failed.toSet()
    }

    /** 单条路径：串行 + 间隔，第一个失败即停。 */
    private suspend fun single(op: NotifMutation, threadIds: List<String>, invalidate: Boolean): Boolean {
        if (blankCredentials()) {
            env.log("写操作 ▸ ${op.label} ▸ ${threadIds.size} 条｜没发（凭据不全）")
            return false
        }
        var failedAt = -1
        for ((index, id) in threadIds.withIndex()) {
            if (!writeOne(op, id)) {
                failedAt = index
                break
            }
            if (index != threadIds.lastIndex) delay(NOTIF_BULK_GAP_MS)
        }
        val ok = failedAt < 0
        if (ok && invalidate) invalidate()
        env.log(
            "写操作 ▸ ${op.label} ▸ ${threadIds.size} 条｜" +
                if (ok) "全部成功" else "第 ${failedAt + 1} 条失败即停",
        )
        return ok
    }

    private suspend fun writeOne(op: NotifMutation, threadId: String): Boolean = when (op) {
        NotifMutation.READ -> writes.markRead(threadId)
        NotifMutation.DONE -> writes.markDone(threadId)
        NotifMutation.MUTE -> writes.mute(threadId)
    }

    /**
     * 写成功后让「首屏列表」的两份读法一起过期：磁盘缓存与进程内快照。
     *
     * 只删首屏那一个键（与搬动前一致）：首页那一路与消息页共用它，删掉首页自然回源；
     * 分页的键各有各的游标，留着无害 —— 翻页时仍按 `before` 游标回源。
     */
    private suspend fun invalidate() {
        cache.delete(MessageKeys.notificationsKey(notifListPath()))
        snapshot.invalidate()
    }

    /** 凭据不全（host / token 有一个是空的）：一个请求都不该发。日志里不记令牌本身。 */
    private fun blankCredentials(): Boolean = session.host.isBlank() || session.token.isBlank()
}
