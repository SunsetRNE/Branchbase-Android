package com.branchbase.messages.review

import com.branchbase.messages.model.Notification
import com.branchbase.messages.source.ReadPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 「我的评审」富化层：**取数 + 缓存 + 失败退避**（P2）。
 *
 * ## 只做一件事
 *
 * 列表里的 PR 行 → [NotifPrRef] → 每批 20 个别名的 GraphQL → [NotifPrMeta] 挂回 threadId。
 * 判定逻辑不在本文件（见 `NotifReviewState.kt` 的 [stageOf]），所以这里可以很薄。
 *
 * ## 三条纪律（都是被现成的坑教出来的）
 *
 * 1. **只拉「需要且不新鲜」的**：TTL 90 秒。富化会随通知列表滚动反复触发，
 *    缓存不住的话同一屏每重组一次就是 3 个请求；
 * 2. **失败要退避**：失败后 5 分钟内不再对这个 thread 重试。否则一次限流会让整页
 *    每帧都在重打（预览加载器那条注释说的就是同一个二级限流坑）；
 * 3. **失败不编造**：拿不到的条目**不出现在结果里**，上层按 `UNKNOWN` 处理 ——
 *    「没拿到」绝不能被显示成「没有待办」。
 *
 * ## 为什么缓存是内存的
 *
 * PR 的评审状态时效性很短（几分钟就变），落盘的价值低、还要处理过期；先做内存（进程内），
 * 杀进程后重新拉一次。真机上代价是每次冷启动 3 个请求，可以接受。
 *
 * ## 为什么按账号分桶
 *
 * 同一个 App 可以登录多个 GitHub 账号：thread id 在不同账号 / host 之间会撞，
 * 一份不带账号维度的缓存会让 A 号的评审结论挂到 B 号的同名 thread 上（把「没拿到」显示成别人的状态）。
 * 进模块后**每个账号一个桶**（[NotifPrMetaStore] 的 `accountKey` 参数），不再靠调用方记得 `clear()`。
 */
class NotifPrMetaStore {

    companion object {
        /** 命中后的有效期：超过就重新拉（评审状态是分钟级变化的东西）。 */
        const val TTL_MS = 90_000L

        /** 失败退避：失败后这段时间内不再对这个 thread 发起请求。 */
        const val FAIL_BACKOFF_MS = 5 * 60_000L

        /** 「未解决讨论」的 TTL：比评审状态长得多 —— resolved 状态变化不频繁，而扫描贵 3~5 倍。 */
        const val THREAD_TTL_MS = 5 * 60_000L

        /** 扫描失败的退避，同样更长：一次限流后不该每屏都重扫。 */
        const val THREAD_FAIL_BACKOFF_MS = 10 * 60_000L

        /**
         * 内存条目上限（2026-12-03，versionCode 419）。
         *
         * 富化会随通知列表滚动不断写入；通知流是「只增不减」的，没有上限时一份长期在线的会话
         * 可以把几张 map 撑到几千条。按插入序淘汰最旧的：过期条目本来也会被 TTL 判成
         * `needsFetch`，淘汰它们不损失正确性。
         */
        const val MAX_ENTRIES = 200
    }

    /** 一个账号的四个表（评审 / 评审失败时间 / 扫描 / 扫描失败时间）。 */
    private class Bucket {
        val metas = LinkedHashMap<String, NotifPrMeta>()
        val failedAt = LinkedHashMap<String, Long>()
        val threads = LinkedHashMap<String, NotifThreadScan>()
        val threadFailedAt = LinkedHashMap<String, Long>()
    }

    private val buckets = HashMap<String, Bucket>()

    private fun bucket(accountKey: String): Bucket = buckets.getOrPut(accountKey) { Bucket() }

    /** 只留最近 [MAX_ENTRIES] 条（插入序淘汰）。 */
    private fun <K, V> trim(map: LinkedHashMap<K, V>) {
        if (map.size <= MAX_ENTRIES) return
        val it = map.entries.iterator()
        while (map.size > MAX_ENTRIES && it.hasNext()) {
            it.next()
            it.remove()
        }
    }

    @Synchronized
    fun meta(accountKey: String, threadId: String): NotifPrMeta? = bucket(accountKey).metas[threadId]

    /** 交给 UI 的一份快照（不可变，避免组合期读到正在被改动的 map）。 */
    @Synchronized
    fun snapshot(accountKey: String): Map<String, NotifPrMeta> = LinkedHashMap(bucket(accountKey).metas)

    /** 这个 thread 现在还需不需要拉（无缓存 / 过期 / 且不在退避窗口内）。 */
    @Synchronized
    fun needsFetch(accountKey: String, threadId: String, nowMs: Long): Boolean {
        val b = bucket(accountKey)
        val failed = b.failedAt[threadId]
        if (failed != null && nowMs - failed < FAIL_BACKOFF_MS) return false
        val m = b.metas[threadId] ?: return true
        return nowMs - m.fetchedAtMs > TTL_MS
    }

    @Synchronized
    fun put(accountKey: String, values: Map<String, NotifPrMeta>) {
        val b = bucket(accountKey)
        values.forEach { (id, meta) ->
            b.metas[id] = meta
            b.failedAt.remove(id)
        }
        trim(b.metas)
        trim(b.failedAt)
    }

    @Synchronized
    fun markFailed(accountKey: String, threadId: String, nowMs: Long) {
        val b = bucket(accountKey)
        b.failedAt[threadId] = nowMs
        trim(b.failedAt)
    }

    // ── 未解决讨论（reviewThreads）──

    @Synchronized
    fun threadScan(accountKey: String, threadId: String): NotifThreadScan? = bucket(accountKey).threads[threadId]

    @Synchronized
    fun threadScansSnapshot(accountKey: String): Map<String, NotifThreadScan> =
        LinkedHashMap(bucket(accountKey).threads)

    @Synchronized
    fun needsThreadScan(accountKey: String, threadId: String, nowMs: Long): Boolean {
        val b = bucket(accountKey)
        val failed = b.threadFailedAt[threadId]
        if (failed != null && nowMs - failed < THREAD_FAIL_BACKOFF_MS) return false
        val scan = b.threads[threadId] ?: return true
        return nowMs - scan.fetchedAtMs > THREAD_TTL_MS
    }

    @Synchronized
    fun putThreadScans(accountKey: String, values: Map<String, NotifThreadScan>) {
        val b = bucket(accountKey)
        values.forEach { (id, scan) ->
            b.threads[id] = scan
            b.threadFailedAt.remove(id)
        }
        trim(b.threads)
        trim(b.threadFailedAt)
    }

    @Synchronized
    fun markThreadScanFailed(accountKey: String, threadId: String, nowMs: Long) {
        val b = bucket(accountKey)
        b.threadFailedAt[threadId] = nowMs
        trim(b.threadFailedAt)
    }

    /** 清掉**这个账号**的桶（显式刷新 / 登出时调用；别的账号不受影响）。 */
    @Synchronized
    fun clear(accountKey: String) {
        buckets.remove(accountKey)
    }
}

/**
 * 拉一批 PR 的富化信息。
 *
 * 取数经 [ReadPolicy]：401 自愈 / 按 key 单飞 / 限流退避 / 能力降级都在那一层。
 * GraphQL 是 POST，**不重试**（规格 §4：只有幂等 GET 走有限重试）。
 *
 * @return 成功拿到的那些（**失败 / 缺节点的不在返回值里**）
 *
 * 批次之间 `delay(150)`：GraphQL 没有 REST 那样的二级限流提示，但短时间内打多个
 * 复杂查询同样会被判定为滥用。150ms × 3 批 = 450ms，肉眼不可感，够稳妥。
 */
suspend fun fetchPrMeta(
    policy: ReadPolicy,
    store: NotifPrMetaStore,
    accountKey: String,
    refs: List<NotifPrRef>,
    nowMs: Long = System.currentTimeMillis(),
): Map<String, NotifPrMeta> {
    if (refs.isEmpty()) return emptyMap()
    val out = LinkedHashMap<String, NotifPrMeta>()
    val chunks = chunkPrRefs(refs)
    chunks.forEachIndexed { index, chunk ->
        // 端口约定：只有 2xx 才带 body；401 / 限流 / 网络失败都是 `body == null`（状态码在 `status` 里）。
        val response = runCatching { policy.graphQl(prMetaQuery(chunk)).result.body }.getOrNull()
        if (response != null) {
            // 解析放到后台：一屏 20 个节点的 JSON 在滚动中读主线程会掉帧
            val parsed = withContext(Dispatchers.Default) { parsePrMeta(response, chunk, nowMs) }
            out.putAll(parsed)
            store.put(accountKey, parsed)
            // 解析不出节点的也标失败：可能是 PR 已删 / 仓库改名，重试没有意义，
            // 但也不能一直当作「新鲜」—— 退避窗口过了再试一次即可
            chunk.map { it.threadId }.filterNot { parsed.containsKey(it) }
                .forEach { store.markFailed(accountKey, it, nowMs) }
        } else {
            chunk.forEach { store.markFailed(accountKey, it.threadId, nowMs) }
        }
        if (index != chunks.lastIndex) delay(150)
    }
    return out
}

/**
 * 扫一批 PR 的未解决讨论数。
 *
 * **只在用户显式选择「未解决讨论」之后调用**：这条每 PR 是一次 50 节点的 connection，
 * 成本约为评审富化的 3~5 倍。常驻拉取会让滚动变成配额黑洞，而「未解决」不是每次看消息都需要的维度。
 *
 * 与 [fetchPrMeta] 同一套纪律：批间 delay、解析在后台、失败退避、取数经 [ReadPolicy]。
 */
suspend fun fetchThreadScans(
    policy: ReadPolicy,
    store: NotifPrMetaStore,
    accountKey: String,
    refs: List<NotifPrRef>,
    nowMs: Long = System.currentTimeMillis(),
): Map<String, NotifThreadScan> {
    if (refs.isEmpty()) return emptyMap()
    val out = LinkedHashMap<String, NotifThreadScan>()
    val chunks = chunkThreadRefs(refs)
    chunks.forEachIndexed { index, chunk ->
        val response = runCatching { policy.graphQl(prThreadsQuery(chunk)).result.body }.getOrNull()
        if (response != null) {
            val parsed = withContext(Dispatchers.Default) { parseThreadScans(response, chunk, nowMs) }
            out.putAll(parsed)
            store.putThreadScans(accountKey, parsed)
            chunk.map { it.threadId }.filterNot { parsed.containsKey(it) }
                .forEach { store.markThreadScanFailed(accountKey, it, nowMs) }
        } else {
            chunk.forEach { store.markThreadScanFailed(accountKey, it.threadId, nowMs) }
        }
        if (index != chunks.lastIndex) delay(200)
    }
    return out
}

/** 从通知行里挑出**能富化**的那些：PR 且拿得到编号（Issue / CI / Release 没有评审轴）。 */
fun prRefsOf(rows: List<Notification>): List<NotifPrRef> {
    val seen = HashSet<String>()
    return rows.mapNotNull { n ->
        if (n.subjectType != "PullRequest") return@mapNotNull null
        val number = n.targetNumber ?: return@mapNotNull null
        if (!seen.add(n.id)) return@mapNotNull null
        NotifPrRef(threadId = n.id, owner = n.owner, repo = n.repo, number = number)
    }
}
