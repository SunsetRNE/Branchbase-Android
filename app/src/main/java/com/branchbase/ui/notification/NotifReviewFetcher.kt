package com.branchbase.ui.notification

import com.branchbase.core.RustBridge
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
 * PR 的评审状态时效性很短（几分钟就变），落盘的价值低、还要处理「换账号 / 换 host」的
 * 桶隔离与过期；先做内存（进程内），杀进程后重新拉一次。真机上代价是每次冷启动 3 个请求，
 * 可以接受。
 */
object NotifPrMetaStore {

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

    private val metas = LinkedHashMap<String, NotifPrMeta>()

    /** threadId → 上次失败时间（成功后清除）。 */
    private val failedAt = LinkedHashMap<String, Long>()

    /** threadId → 未解决讨论扫描结果（**按需**拉取：用户选中「未解决讨论」之后才开始）。 */
    private val threads = LinkedHashMap<String, NotifThreadScan>()

    /** threadId → 上次扫描失败时间。 */
    private val threadFailedAt = LinkedHashMap<String, Long>()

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
    fun meta(threadId: String): NotifPrMeta? = metas[threadId]

    /** 交给 UI 的一份快照（不可变，避免组合期读到正在被改动的 map）。 */
    @Synchronized
    fun snapshot(): Map<String, NotifPrMeta> = LinkedHashMap(metas)

    /** 这个 thread 现在还需不需要拉（无缓存 / 过期 / 且不在退避窗口内）。 */
    @Synchronized
    fun needsFetch(threadId: String, nowMs: Long): Boolean {
        val failed = failedAt[threadId]
        if (failed != null && nowMs - failed < FAIL_BACKOFF_MS) return false
        val m = metas[threadId] ?: return true
        return nowMs - m.fetchedAtMs > TTL_MS
    }

    @Synchronized
    fun put(values: Map<String, NotifPrMeta>) {
        values.forEach { (id, meta) ->
            metas[id] = meta
            failedAt.remove(id)
        }
        trim(metas)
        trim(failedAt)
    }

    @Synchronized
    fun markFailed(threadId: String, nowMs: Long) {
        failedAt[threadId] = nowMs
        trim(failedAt)
    }

    // ── 未解决讨论（reviewThreads）──

    @Synchronized
    fun threadScan(threadId: String): NotifThreadScan? = threads[threadId]

    @Synchronized
    fun threadScansSnapshot(): Map<String, NotifThreadScan> = LinkedHashMap(threads)

    @Synchronized
    fun needsThreadScan(threadId: String, nowMs: Long): Boolean {
        val failed = threadFailedAt[threadId]
        if (failed != null && nowMs - failed < THREAD_FAIL_BACKOFF_MS) return false
        val scan = threads[threadId] ?: return true
        return nowMs - scan.fetchedAtMs > THREAD_TTL_MS
    }

    @Synchronized
    fun putThreadScans(values: Map<String, NotifThreadScan>) {
        values.forEach { (id, scan) ->
            threads[id] = scan
            threadFailedAt.remove(id)
        }
        trim(threads)
        trim(threadFailedAt)
    }

    @Synchronized
    fun markThreadScanFailed(threadId: String, nowMs: Long) {
        threadFailedAt[threadId] = nowMs
        trim(threadFailedAt)
    }

    /** 换账号 / 显式刷新时清空（缓存不带账号维度，必须由调用方保证隔离）。 */
    @Synchronized
    fun clear() {
        metas.clear()
        failedAt.clear()
        threads.clear()
        threadFailedAt.clear()
    }
}

/**
 * 拉一批 PR 的富化信息。
 *
 * @return 成功拿到的那些（**失败 / 缺节点的不在返回值里**）
 *
 * 批次之间 `delay(150)`：GraphQL 没有 REST 那样的二级限流提示，但短时间内打多个
 * 复杂查询同样会被判定为滥用。150ms × 3 批 = 450ms，肉眼不可感，够稳妥。
 */
suspend fun fetchPrMeta(
    host: String,
    token: String,
    refs: List<NotifPrRef>,
    nowMs: Long = System.currentTimeMillis(),
): Map<String, NotifPrMeta> {
    if (refs.isEmpty()) return emptyMap()
    val out = LinkedHashMap<String, NotifPrMeta>()
    val chunks = chunkPrRefs(refs)
    chunks.forEachIndexed { index, chunk ->
        val response = runCatching { RustBridge.graphQL(host, token, prMetaQuery(chunk)) }.getOrNull()
        val ok = response != null && !response.startsWith("ERROR:")
        if (ok) {
            // 解析放到后台：一屏 20 个节点的 JSON 在滚动中读主线程会掉帧
            val parsed = withContext(Dispatchers.Default) { parsePrMeta(response!!, chunk, nowMs) }
            out.putAll(parsed)
            NotifPrMetaStore.put(parsed)
            // 解析不出节点的也标失败：可能是 PR 已删 / 仓库改名，重试没有意义，
            // 但也不能一直当作「新鲜」—— 退避窗口过了再试一次即可
            chunk.map { it.threadId }.filterNot { parsed.containsKey(it) }
                .forEach { NotifPrMetaStore.markFailed(it, nowMs) }
        } else {
            chunk.forEach { NotifPrMetaStore.markFailed(it.threadId, nowMs) }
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
 * 与 [fetchPrMeta] 同一套纪律：批间 delay、解析在后台、失败退避。
 */
suspend fun fetchThreadScans(
    host: String,
    token: String,
    refs: List<NotifPrRef>,
    nowMs: Long = System.currentTimeMillis(),
): Map<String, NotifThreadScan> {
    if (refs.isEmpty()) return emptyMap()
    val out = LinkedHashMap<String, NotifThreadScan>()
    val chunks = chunkThreadRefs(refs)
    chunks.forEachIndexed { index, chunk ->
        val response = runCatching { RustBridge.graphQL(host, token, prThreadsQuery(chunk)) }.getOrNull()
        val ok = response != null && !response.startsWith("ERROR:")
        if (ok) {
            val parsed = withContext(Dispatchers.Default) { parseThreadScans(response!!, chunk, nowMs) }
            out.putAll(parsed)
            NotifPrMetaStore.putThreadScans(parsed)
            chunk.map { it.threadId }.filterNot { parsed.containsKey(it) }
                .forEach { NotifPrMetaStore.markThreadScanFailed(it, nowMs) }
        } else {
            chunk.forEach { NotifPrMetaStore.markThreadScanFailed(it.threadId, nowMs) }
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
