package com.branchbase.messages.source

import com.branchbase.messages.CacheEntry
import com.branchbase.messages.HttpResult
import com.branchbase.messages.MessageCache
import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageHttp
import com.branchbase.messages.MessageKeys
import com.branchbase.messages.MessagePrefs
import com.branchbase.messages.MessageRemoteWrites
import com.branchbase.messages.MessageSearch
import com.branchbase.messages.MessageSession
import com.branchbase.messages.model.notifListPath
import com.branchbase.messages.model.parseNotifications
import com.branchbase.messages.mutation.NotifMutations
import com.branchbase.messages.preview.NotificationPreview
import com.branchbase.messages.preview.prefetchPreviews as prefetchPreviewBatch
import com.branchbase.messages.review.NotifPrMeta
import com.branchbase.messages.review.NotifPrMetaStore
import com.branchbase.messages.review.NotifPrRef
import com.branchbase.messages.review.NotifThreadScan
import com.branchbase.messages.review.fetchPrMeta as fetchPrMetaBatch
import com.branchbase.messages.review.fetchThreadScans as fetchThreadScanBatch
import com.branchbase.messages.state.MessageSnapshot
import com.branchbase.messages.state.NotifArchive
import com.branchbase.messages.state.NotifDiscard
import com.branchbase.messages.state.NotifReadStore
import com.branchbase.messages.security.SecurityAlertSource
import com.branchbase.messages.workflow.WorkflowRunResolver
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 这一轮取数的结局。**每一种都对应一行日志**，不再有「什么都没说」的 null。
 */
enum class FetchSource {
    /** 进程内快照还新鲜：零请求、零 DB。 */
    SNAPSHOT,

    /** 缓存未过期：零请求。 */
    FRESH_CACHE,

    /** 回源成功。 */
    NETWORK,

    /** 401 → 单飞续期 → 重试一次成功。 */
    RETRY_AFTER_RENEW,

    /** 回源失败，用过期缓存兜底。 */
    STALE_FALLBACK,

    /** 预加载开关关着：只读了缓存，没发请求。 */
    SKIPPED_SWITCH_OFF,

    /** 去重 / 退避窗口内：只读了缓存，没发请求。 */
    SKIPPED_WINDOW,

    /** 另一批正在取：只读了缓存，没发请求。 */
    SKIPPED_INFLIGHT,

    /** 什么都没拿到。 */
    FAILED;

    /**
     * 这一轮是否拿到了一份**可下结论**的数据（网络 / 缓存 / 快照 / 兜底）。
     *
     * 调用方据此区分「明确为空」与「没取到」—— 477 起首页「待处理」的四态就建立在这个区分上
     * （见壳里 `TodoState.todoStateOf`），不能把失败静默成空态。
     */
    val authoritative: Boolean
        get() = this == SNAPSHOT ||
            this == FRESH_CACHE ||
            this == NETWORK ||
            this == RETRY_AFTER_RENEW ||
            this == STALE_FALLBACK
}

/** 一轮取数的结果：[json] 非 null 时一定是一份**可解析**的列表 JSON（失败与 304 都不带 body）。 */
data class Fetched(val json: String?, val source: FetchSource, val status: Int? = null)

/** 窗口 / 单飞判定（纯函数）。 */
enum class Gate { GO, WINDOW_SUCCESS, WINDOW_BACKOFF, IN_FLIGHT }

/**
 * 消息守护（478）+ 消息逻辑层的**装配点**：**消息首屏取数的唯一入口**。
 *
 * ## 为什么单开一个守护
 *
 * 2026-12-07 真机定位（材料见 `.local-plan/MESSAGES-INSTABILITY-2026-12-07.md`）：用户说的
 * 「消息获取不稳定」不是接口时好时坏，而是五条成因叠在同一条链路上 —— 其中三条在令牌、
 * 两条在策略与兜底：
 *
 * 1. **计费网络下首页那一路「策略跳过」且完全无日志** —— 旧实现 `planPrefetch` 的
 *    `notifications = userOptIn && !metered`，而这台设备的默认网络是 **VPN + 计费**，
 *    于是首页通知一路**永不取数**（连 L2 里新鲜的缓存都不读），只能吃进程内存快照；
 *    冷启动必空，叠上另两路失败就整块进失败态。**用户 2026-12-07 裁决：首页可见就取，
 *    只受「预加载」开关约束，不再看计费标记**（见 [speculativeAllowed]）。
 * 2. **令牌 8 小时过期，数据请求遇 401 不重试** —— 只有 `/user` 健康检查会自愈；
 *    数据路径把失败收敛成 null 就完了。现在这里**遇 401 → 按账号单飞续期 → 重试一次**（见 [fetchCore]）。
 * 3. **每次冷启动无条件续期，旧令牌立刻作废**（GitHub：refresh 之后旧 access token 同时失效）
 *    —— 与首页并行取数抢跑，落在窗口里的请求 401。是否命中看时序 ⇒ 天然间歇；
 *    有了 ② 的重试，命中窗口的那一次不再变成失败。
 * 4. **失败不吃过期缓存** —— 首页两路与通知一路都只吃「新鲜」缓存，磁盘上有数据也判失败。
 *    现在回源失败会**用过期缓存兜底**（[FetchSource.STALE_FALLBACK]）。
 * 5. **失败被 45s 去重窗口钉住、且跳过 / 失败在日志里是黑洞** —— 现在成功才占长窗口、
 *    失败只退避 [FAIL_BACKOFF_MS]；**每一种结果都记一行**（tag 见 [LOG_TAG]）。
 *
 * ## 边界（不做什么）
 *
 * - 只管**消息**（`/notifications` 及其缓存键）与**首页「待处理」的另两路搜索**
 *   （待我审查的 PR / 分配给我的议题，479 起接进来，见 [fetchSearch]）——
 *   它们与消息同一套 401 自愈 / 过期兜底 / 结局日志，但**不是通用取数口**：
 *   其它取数路径（仓库页、搜索页、详情页…）一律不经过这里，回归面只有这两路；
 * - 不改 [MessageSnapshot] 的语义：它仍是「进程内已解析快照」，本地改动（已读 / 完成 / 撤销）
 *   照旧走 `mutate`；这里只负责**取数**并在拿到整份列表时按版本号写入；
 * - 不做无限重试：401 只重试一次，失败就落到兜底 / 失败；
 * - 消息页的分页 / 「我参与的」也走 [fetch]，因此同样拿到 401 自愈与统一日志；
 * - M4 起另外三路旁路也收在这里、各自一个实例字段：[security]（安全告警取数）、[workflow]（run 解析）、
 *   [mutations]（远端写操作）—— 401 自愈与 `消息守护` 日志因此对六类数据源都成立。
 *
 * ## 壳只建一个实例
 *
 * 进程级状态（单飞 / 窗口 / 快照 / 本地状态 / 富化缓存）都是**实例字段**而不是 `object` 的静态字段；
 * 壳在 `Application` 里建一份并交给薄封装。取数所需的「外部世界」（网络 / 缓存 / 凭据 / 偏好 / 时钟 / 日志）
 * 全部由构造参数里的端口注入 —— 模块不持有凭据、不发 HTTP、不碰 Android API。
 */
class MessageSources(
    val http: MessageHttp,
    val writes: MessageRemoteWrites,
    val cache: MessageCache,
    val session: MessageSession,
    val prefs: MessagePrefs,
    val env: MessageEnv,
    val search: MessageSearch,
) {

    companion object {
        /** 日志锚点（登记在壳的 `LOG_ANCHORS`）：收到日志的人 grep 这一个词就能看到消息取数的全部结局。 */
        const val LOG_TAG = "消息守护"

        /** 成功后同一账号的去重窗口：与旧实现一致（快照 TTL 2 分钟，这个更短是为了「手动刷新后快速回首页」也能更新）。 */
        internal const val DEDUPE_WINDOW_MS = 45_000L

        /**
         * 失败后的退避窗口。
         *
         * 旧实现把窗口记在**发起**时刻，失败那次也占满 45s —— 一次抖动就让首页 45 秒内怎么刷都
         * 「取不到」。现在失败只退避 5s：既不 hammering，也不把一次抖动钉死。
         */
        internal const val FAIL_BACKOFF_MS = 5_000L

        /**
         * 首页阶段预取的预览条数。
         *
         * 每条预览都是一次额外 HTTP，GitHub 的二级速率限制对突发很敏感 —— 宁少勿多。
         */
        private const val PREVIEW_LIMIT = 8

        /**
         * 首页投机取数要不要发请求。
         *
         * 478 起**只看「预加载」开关，不再看计费标记**（用户 2026-12-07 裁决）：这台设备的默认网络
         * 是 VPN + 计费，旧口径下首页通知一路永远空 —— 一次约 50 条 JSON 的代价，换「首页不再装作
         * 没有通知」。开关关掉时仍然一个请求都不发（只读缓存）。
         */
        internal fun speculativeAllowed(userOptIn: Boolean): Boolean = userOptIn

        internal fun gateOf(nowMs: Long, lastAtMs: Long, lastOk: Boolean, inFlight: Boolean): Gate = when {
            inFlight -> Gate.IN_FLIGHT
            lastAtMs <= 0L -> Gate.GO
            nowMs - lastAtMs < (if (lastOk) DEDUPE_WINDOW_MS else FAIL_BACKOFF_MS) ->
                if (lastOk) Gate.WINDOW_SUCCESS else Gate.WINDOW_BACKOFF
            else -> Gate.GO
        }
    }

    // ───────────────────────── 进程级状态（实例字段） ─────────────────────────

    private val inFlight = AtomicBoolean(false)

    @Volatile
    private var lastAtMs = 0L

    /** 上一轮是否真的拿到了一份数据（决定下一轮落在去重窗口还是退避窗口）。 */
    @Volatile
    private var lastOk = false

    /** 进程内快照（首页预取 → 消息页首帧直出）。 */
    val snapshot: MessageSnapshot = MessageSnapshot()

    /** 本地状态：已读 / 已丢弃 / 归档（落在壳注入的 `notif_state` 偏好上）。 */
    val readStore: NotifReadStore = NotifReadStore(prefs)
    val discard: NotifDiscard = NotifDiscard(prefs)
    val archive: NotifArchive = NotifArchive(prefs)

    /** 评审富化的内存缓存（按账号分桶）。 */
    val prMetaStore: NotifPrMetaStore = NotifPrMetaStore()

    /** 安全告警详情取数（M4：旁路收口，缓存键仍由壳给）。 */
    val security: SecurityAlertSource = SecurityAlertSource(http, cache, session, env)

    /** 工作流通知 → 具体 run 的解析（M4：旁路收口，不进缓存）。 */
    val workflow: WorkflowRunResolver = WorkflowRunResolver(http, session, env)

    /** 远端写操作（M4：串行 + 120ms 间隔的限流保护、成功后的失效都在这里）。 */
    val mutations: NotifMutations = NotifMutations(writes, cache, session, env, snapshot)

    // ───────────────────────── 窗口 ─────────────────────────

    /**
     * 清掉去重 / 退避窗口（网络路径变了时由壳的 `NetworkWatch` 调用）。
     *
     * 与仓库预取的 `forgetDedupe` 同一个理由：窗口在发起时就记账，失败那次也占着它，
     * 不重新打开窗口的话，VPN 刚连上也不会补取消息首屏。
     *
     * 不动 [inFlight]：真的还在跑的那一批不该被叠上第二批。
     */
    fun forgetDedupe() {
        lastAtMs = 0L
    }

    // ───────────────────────── 取数核心 ─────────────────────────

    /**
     * 取数链路的唯一实现：新鲜缓存 → 回源（401 则单飞续期后**重试一次**）→ 过期缓存兜底。
     *
     * 端口约定：只有 2xx 才带 body；401 / 限流 / 网络失败都是 `body == null`、状态码在 `status` 里
     * （`null` = 没发出去 / 没回来）。
     */
    private suspend fun fetchCore(
        key: String,
        force: Boolean,
        staleOnFailure: Boolean,
        request: suspend () -> HttpResult,
    ): Fetched {
        if (!force) cache.fresh(key)?.let { return Fetched(it.body, FetchSource.FRESH_CACHE) }

        // 401 自愈只有一份实现（`RequestRenewal.kt`）：安全告警 / run 解析两路旁路也走它。
        val (result, retried) = requestWithRenew(session, request)
        val source = if (retried) FetchSource.RETRY_AFTER_RENEW else FetchSource.NETWORK
        val json = result.body?.takeIf { it.isNotBlank() }
        if (json != null) {
            cache.put(key, CacheEntry(body = json, storedAtMs = env.nowMs()))
            return Fetched(json, source)
        }
        if (staleOnFailure) {
            cache.stale(key)?.let { return Fetched(it.body, FetchSource.STALE_FALLBACK, result.status) }
        }
        return Fetched(null, FetchSource.FAILED, result.status)
    }

    /**
     * 通用取数（消息页首屏 / 分页 / 「我参与的」共用）。
     *
     * 与 [refreshFirstScreen] 的差别：这里**不做策略与窗口判定** —— 调用方是用户明确打开的页面，
     * 该取就取；只补上「401 自愈 + 过期兜底 + 统一日志」。
     *
     * @param staleOnFailure 回源失败时是否允许用过期缓存兜底。
     *   **与 [force] 是两件事**：消息页的手动刷新（用户明确要求「真的回源」）传 `false` ——
     *   静默给旧数据等于骗人；首页通知那一路的「重试」传 `true` —— 首页宁可给旧数据，
     *   也不因为一次抖动把整块打进失败态。默认值是 `!force`（按页面语义取）。
     */
    suspend fun fetch(
        path: String,
        key: String,
        force: Boolean = false,
        staleOnFailure: Boolean = !force,
    ): Fetched {
        if (blankCredentials()) {
            env.log("取数 ▸ $path ▸ ${FetchSource.FAILED.label}（凭据不全，不发请求）")
            return Fetched(null, FetchSource.FAILED)
        }
        val fetched = runCatching {
            fetchCore(key, force, staleOnFailure) { http.get(path) }
        }.getOrElse { e ->
            env.log("取数异常 ▸ $path ▸ ${e.message}")
            Fetched(null, FetchSource.FAILED)
        }
        env.log("取数 ▸ $path ▸ ${fetched.source.label}" + fetched.statusSuffix())
        return fetched
    }

    /**
     * 首页「待处理」另两路的取数（479）：**待我审查的 PR / 分配给我的议题**。
     *
     * 与 [fetch] 同口径（401 → 按账号单飞续期 → 重试一次；回源失败用过期缓存兜底；每轮一行日志），
     * 只是发的是搜索请求（经注入的 [MessageSearch]）、缓存键由调用方给（壳的 `PageCache.homeKey(name)`，
     * 落库类型也是壳按这一路另给的那份缓存端口）。
     *
     * **不做窗口 / 开关判定**：这两路本来就有自己的 5 分钟 TTL（未过期零请求），首页「重试」传
     * `force = true` 跳过它 —— 否则 5 分钟内点重试只是再读一遍缓存。
     *
     * @param staleOnFailure 默认 `true`：**首页三路口径一致** —— 通知那一路（[refreshFirstScreen]）
     *   在首页「重试」时也允许过期兜底，这两路必须一样：首页宁可给旧数据，
     *   也不因为一次抖动把整块「待处理」打进失败态。
     *   **不兜底的只有消息页的手动刷新**（用户明确要求「真的回源」，静默给旧数据等于骗人）——
     *   那是 [fetch] 的默认值 `!force`，与这里无关。
     */
    suspend fun fetchSearch(
        query: String,
        key: String,
        force: Boolean = false,
        staleOnFailure: Boolean = true,
    ): Fetched {
        if (blankCredentials()) {
            env.log("待办取数 ▸ $query ▸ ${FetchSource.FAILED.label}（凭据不全，不发请求）")
            return Fetched(null, FetchSource.FAILED)
        }
        val fetched = runCatching {
            fetchCore(key, force, staleOnFailure) { search.search(query) }
        }.getOrElse { e ->
            env.log("待办取数异常 ▸ $query ▸ ${e.message}")
            Fetched(null, FetchSource.FAILED)
        }
        env.log("待办取数 ▸ $query ▸ ${fetched.source.label}" + fetched.statusSuffix())
        return fetched
    }

    /**
     * 凭据不全（host / token 有一个是空的）：一个请求都不该发。
     *
     * 单独抽出来是因为它**也是九种结局之外的一种**（`FAILED`），以前在这里早退时一行日志都没有 ——
     * 「每一种结局一行日志」在这一点上是破的（479 补上）。**不记 token 本身**。
     */
    private fun blankCredentials(): Boolean = session.host.isBlank() || session.token.isBlank()

    /**
     * 首页那一路：策略 → 窗口 / 单飞 → 取数 → 写快照（+ 网络成功时预取预览）→ 一行日志。
     *
     * 不新增请求：与消息页首屏**同一个缓存键**（`notifListPath()` 是唯一真源），
     * 首页取到的这一份进消息页直接直出。
     *
     * @param force 首页「重试」：跳过开关 / 窗口 / 快照，直奔回源（失败仍允许过期兜底 ——
     *              首页宁可给旧数据，也不因为一次抖动把整块打进失败态）
     */
    suspend fun refreshFirstScreen(force: Boolean = false): Fetched {
        if (blankCredentials()) {
            env.log("消息首屏 ▸ ${FetchSource.FAILED.label}（凭据不全，不发请求）")
            return Fetched(null, FetchSource.FAILED)
        }
        val now = env.nowMs()

        // ① 快照还新鲜：零请求、零 DB（与旧实现一致）
        if (!force && snapshot.isFresh(now)) {
            log(FetchSource.SNAPSHOT, snapshot.value.size, snapshot.unreadCount(), null)
            return Fetched(null, FetchSource.SNAPSHOT)
        }

        val path = notifListPath(participating = false)
        val key = MessageKeys.notificationsKey(path)

        // ② 开关关着 / ③ 窗口与单飞：都只读缓存（不发请求），有就用、没有就如实说「跳过」
        val gate = when {
            force -> Gate.GO
            !speculativeAllowed(env.prefetchEnabled()) -> null
            else -> gateOf(now, lastAtMs, lastOk, inFlight.get())
        }
        if (gate != Gate.GO) {
            val skipSource = when {
                gate == null -> FetchSource.SKIPPED_SWITCH_OFF
                gate == Gate.IN_FLIGHT -> FetchSource.SKIPPED_INFLIGHT
                else -> FetchSource.SKIPPED_WINDOW
            }
            val cached = cachedOnly(key, skipSource)
            applySnapshot(cached)
            log(cached.source, snapshot.value.size, snapshot.unreadCount(), cached.status)
            return cached
        }

        if (!inFlight.compareAndSet(false, true)) {
            val cached = cachedOnly(key, FetchSource.SKIPPED_INFLIGHT)
            applySnapshot(cached)
            log(cached.source, snapshot.value.size, snapshot.unreadCount(), cached.status)
            return cached
        }
        lastAtMs = now
        return try {
            val fetched = fetchCore(key, force, staleOnFailure = true) { http.get(path) }
            lastOk = fetched.json != null
            applySnapshot(fetched)
            log(fetched.source, snapshot.value.size, snapshot.unreadCount(), fetched.status)
            fetched
        } catch (e: Throwable) {
            lastOk = false
            env.log("消息首屏 ▸ 取数异常：${e.message}")
            Fetched(null, FetchSource.FAILED)
        } finally {
            inFlight.set(false)
        }
    }

    /** 只读缓存（零网络）。都没有时把结局如实记成 [skipSource]。 */
    private suspend fun cachedOnly(key: String, skipSource: FetchSource): Fetched {
        cache.fresh(key)?.let { return Fetched(it.body, FetchSource.FRESH_CACHE) }
        cache.stale(key)?.let { return Fetched(it.body, FetchSource.STALE_FALLBACK) }
        return Fetched(null, skipSource)
    }

    /**
     * 把拿到的那份 JSON 落进快照（本地已读 / 已完成口径照旧）。
     *
     * 版本号在**解析前**取：期间用户可能刚在消息页点开一条，回源结果按旧状态过滤过，
     * 直接覆盖会把「刚标记已读」又变回未读（见 [MessageSnapshot.update]）。
     *
     * `notif_state` 的一次性迁移（把旧 `branchbase` 里的四个键抄过来）仍在壳里、仍是调用方的事：
     * 壳的薄封装在进这里之前先调一次。
     */
    private suspend fun applySnapshot(fetched: Fetched) {
        val json = fetched.json ?: return
        val versionBefore = snapshot.version()
        // 已「完成」的会话只存在于本地归档：远端仍返回它们（GitHub 没有 done 列表），
        // 这里必须剔除，否则首页徽标会把已完成的会话重新算成未读。
        val doneIds = archive.entries().filter { it.isDone }.map { it.id }.toSet()
        val items = readStore.apply(parseNotifications(json)).filterNot { it.id in doneIds }
        if (!snapshot.update(items, nowMs = env.nowMs(), expectedVersion = versionBefore)) {
            env.log("消息首屏 ▸ 快照已被本地改动抢先，本轮回源结果不覆盖")
            return
        }

        // 首屏预览：只在**真的回源成功**时预取（缓存 / 兜底不额外发 HTTP）；失败静默（纯增强信息）
        if (fetched.source != FetchSource.NETWORK && fetched.source != FetchSource.RETRY_AFTER_RENEW) return
        runCatching {
            val targets = items.filter {
                it.unread &&
                    (it.subjectType == "Issue" || it.subjectType == "PullRequest") &&
                    !it.latestCommentUrl.isNullOrBlank()
            }.take(PREVIEW_LIMIT)
            if (targets.isNotEmpty()) {
                val urlById = targets.associate { it.id to it.latestCommentUrl }
                prefetchPreviewBatch(
                    http = http,
                    cache = cache,
                    env = env,
                    threadIds = targets.map { it.id },
                    commentUrlOf = { id -> urlById[id] },
                ) { p -> snapshot.putPreview(p) }
            }
        }.onFailure { env.log("消息首屏 ▸ 预览预取失败：${it.message}") }
    }

    // ───────────────────────── 预览 / 富化（页面直接用） ─────────────────────────

    /**
     * 批量预取内容预览（并发 2、缓存命中零请求、单条失败静默）。
     *
     * 页面与 [refreshFirstScreen] 共用这一条实现。
     */
    suspend fun prefetchPreviews(
        threadIds: List<String>,
        commentUrlOf: (String) -> String? = { null },
        maxConcurrent: Int = 2,
        onEach: (NotificationPreview) -> Unit,
    ) = prefetchPreviewBatch(http, cache, env, threadIds, commentUrlOf, maxConcurrent, onEach)

    /** 拉一批 PR 的评审富化（GraphQL 批 20；TTL 90s / 失败退避 5min；失败不编造）。 */
    suspend fun fetchPrMeta(refs: List<NotifPrRef>, nowMs: Long = env.nowMs()): Map<String, NotifPrMeta> =
        fetchPrMetaBatch(http, prMetaStore, session.accountKey, refs, nowMs)

    /** 扫一批 PR 的未解决讨论数（GraphQL 批 10；TTL 5min / 失败退避 10min）。 */
    suspend fun fetchThreadScans(refs: List<NotifPrRef>, nowMs: Long = env.nowMs()): Map<String, NotifThreadScan> =
        fetchThreadScanBatch(http, prMetaStore, session.accountKey, refs, nowMs)

    // ───────────────────────── 日志 ─────────────────────────

    private val FetchSource.label: String
        get() = when (this) {
            FetchSource.SNAPSHOT -> "快照新鲜，零请求"
            FetchSource.FRESH_CACHE -> "缓存未过期，零请求"
            FetchSource.NETWORK -> "回源成功"
            FetchSource.RETRY_AFTER_RENEW -> "401 → 单飞续期 → 重试成功"
            FetchSource.STALE_FALLBACK -> "回源失败，用过期缓存兜底"
            FetchSource.SKIPPED_SWITCH_OFF -> "预加载开关关闭，只读缓存（无可用）"
            FetchSource.SKIPPED_WINDOW -> "去重 / 退避窗口内，只读缓存（无可用）"
            FetchSource.SKIPPED_INFLIGHT -> "另一批正在取，只读缓存（无可用）"
            FetchSource.FAILED -> "没取到"
        }

    private fun Fetched.statusSuffix(): String = status?.let { "｜HTTP $it" } ?: ""

    private fun log(source: FetchSource, size: Int, unread: Int, status: Int?) {
        env.log(
            "消息首屏 ▸ ${source.label}｜$size 条（未读 $unread）" + (status?.let { "｜HTTP $it" } ?: ""),
        )
    }
}
