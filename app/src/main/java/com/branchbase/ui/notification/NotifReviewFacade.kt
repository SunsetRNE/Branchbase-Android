package com.branchbase.ui.notification

import com.branchbase.messages.MessageShell
import com.branchbase.messages.review.NotifPrMeta
import com.branchbase.messages.review.NotifPrRef
import com.branchbase.messages.review.NotifThreadScan

/**
 * 「我的评审」富化的**壳薄封装**（M3）：判定与取数搬进 `:messages` 的 `review/`，
 * 这里只转手。文件名不叫 `NotifReviewFetcher.kt`：壳薄封装必须换文件名（同包同名会生成重复 facade 类）。
 *
 * 账号维度由薄封装补上：模块的 `NotifPrMetaStore` 按 `accountKey` 分桶（thread id 在不同账号之间会撞），
 * 页面拿到的永远是**当前账号**那一份。
 */
object NotifPrMetaStore {

    private val store get() = MessageShell.sources().prMetaStore

    private val accountKey: String get() = MessageShell.sources().session.accountKey

    /** 交给 UI 的一份快照（不可变，避免组合期读到正在被改动的 map）。 */
    fun snapshot(): Map<String, NotifPrMeta> = store.snapshot(accountKey)

    /** 未解决讨论扫描结果的一份快照。 */
    fun threadScansSnapshot(): Map<String, NotifThreadScan> = store.threadScansSnapshot(accountKey)

    /** 这个 thread 现在还需不需要拉（无缓存 / 过期 / 且不在退避窗口内）。 */
    fun needsFetch(threadId: String, nowMs: Long): Boolean = store.needsFetch(accountKey, threadId, nowMs)

    /** 这个 thread 现在还需不需要扫未解决讨论。 */
    fun needsThreadScan(threadId: String, nowMs: Long): Boolean = store.needsThreadScan(accountKey, threadId, nowMs)

    /** 清掉当前账号的桶（显式刷新 / 换账号时调用）。 */
    fun clear() = store.clear(accountKey)
}

/** 拉一批 PR 的富化信息（GraphQL 批 20；TTL 90s / 失败退避 5min；失败不编造）。 */
@Suppress("UNUSED_PARAMETER")
suspend fun fetchPrMeta(
    host: String,
    token: String,
    refs: List<NotifPrRef>,
    nowMs: Long = System.currentTimeMillis(),
): Map<String, NotifPrMeta> = MessageShell.sources().fetchPrMeta(refs, nowMs)

/** 扫一批 PR 的未解决讨论数（GraphQL 批 10；TTL 5min / 失败退避 10min）。 */
@Suppress("UNUSED_PARAMETER")
suspend fun fetchThreadScans(
    host: String,
    token: String,
    refs: List<NotifPrRef>,
    nowMs: Long = System.currentTimeMillis(),
): Map<String, NotifThreadScan> = MessageShell.sources().fetchThreadScans(refs, nowMs)
