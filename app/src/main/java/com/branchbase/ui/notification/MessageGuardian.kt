package com.branchbase.ui.notification

import android.content.Context
import com.branchbase.cache.PageCache
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.cache.prefetchEnabled
import com.branchbase.core.AccountRenewal
import com.branchbase.core.AccountStore
import com.branchbase.core.RustBridge
import com.branchbase.core.SessionRepository
import com.branchbase.core.engineErrorStatus
import com.branchbase.ui.log.Logger
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 消息守护（478）：**消息首屏取数的唯一入口**。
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
 *    数据路径把 `ERROR:HTTP_401…` 收敛成 null 就完了。现在这里**遇 401 → 按账号单飞续期 →
 *    重试一次**（见 [fetchWith]）。
 * 3. **每次冷启动无条件续期，旧令牌立刻作废**（GitHub：refresh 之后旧 access token 同时失效）
 *    —— 与首页并行取数抢跑，落在窗口里的请求 401。是否命中看时序 ⇒ 天然间歇；
 *    有了 ② 的重试，命中窗口的那一次不再变成失败。
 * 4. **失败不吃过期缓存** —— 首页两路与通知一路都只吃「新鲜」缓存，磁盘上有数据也判失败。
 *    现在回源失败会**用过期缓存兜底**（[Source.STALE_FALLBACK]）。
 * 5. **失败被 45s 去重窗口钉住、且跳过 / 失败在日志里是黑洞** —— 现在成功才占长窗口、
 *    失败只退避 [FAIL_BACKOFF_MS]；**每一种结果都记一行**（tag 见 [LOG_TAG]）。
 *
 * ## 边界（不做什么）
 *
 * - 只管**消息**（`/notifications` 及其缓存键）与**首页「待处理」的另两路搜索**
 *   （待我审查的 PR / 分配给我的议题，479 起接进来，见 [fetchSearch]）——
 *   它们与消息同一套 401 自愈 / 过期兜底 / 结局日志，但**不是通用取数口**：
 *   其它取数路径（仓库页、搜索页、详情页…）一律不经过这里，回归面只有这两路；
 * - 不改 [NotifSnapshot] 的语义：它仍是「进程内已解析快照」，本地改动（已读 / 完成 / 撤销）
 *   照旧走 `mutate`；这里只负责**取数**并在拿到整份列表时按版本号写入；
 * - 不做无限重试：401 只重试一次，失败就落到兜底 / 失败；
 * - 消息页的分页 / 「我参与的」也走 [fetch]，因此同样拿到 401 自愈与统一日志。
 */
object MessageGuardian {

    /** 日志锚点（登记在 `LOG_ANCHORS`）：收到日志的人 grep 这一个词就能看到消息取数的全部结局。 */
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

    private val inFlight = AtomicBoolean(false)

    @Volatile
    private var lastAtMs = 0L

    /** 上一轮是否真的拿到了一份数据（决定下一轮落在去重窗口还是退避窗口）。 */
    @Volatile
    private var lastOk = false

    // ───────────────────────── 结果 ─────────────────────────

    /** 这一轮取数的结局。**每一种都对应一行日志**，不再有「什么都没说」的 null。 */
    enum class Source {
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
         * （见 `TodoState.todoStateOf`），不能把失败静默成空态。
         */
        val authoritative: Boolean
            get() = this == SNAPSHOT ||
                this == FRESH_CACHE ||
                this == NETWORK ||
                this == RETRY_AFTER_RENEW ||
                this == STALE_FALLBACK
    }

    /** 一轮取数的结果：[json] 非 null 时一定是一份**可解析**的列表 JSON（`ERROR:` 已被收敛掉）。 */
    data class Fetched(val json: String?, val source: Source, val status: Int? = null)

    // ───────────────────────── 口径（纯函数，可单测） ─────────────────────────

    /**
     * 首页投机取数要不要发请求。
     *
     * 478 起**只看「预加载」开关，不再看计费标记**（用户 2026-12-07 裁决）：这台设备的默认网络
     * 是 VPN + 计费，旧口径下首页通知一路永远空 —— 一次约 50 条 JSON 的代价，换「首页不再装作
     * 没有通知」。开关关掉时仍然一个请求都不发（只读缓存）。
     */
    internal fun speculativeAllowed(userOptIn: Boolean): Boolean = userOptIn

    /** 窗口 / 单飞判定（纯函数）。 */
    internal enum class Gate { GO, WINDOW_SUCCESS, WINDOW_BACKOFF, IN_FLIGHT }

    internal fun gateOf(nowMs: Long, lastAtMs: Long, lastOk: Boolean, inFlight: Boolean): Gate = when {
        inFlight -> Gate.IN_FLIGHT
        lastAtMs <= 0L -> Gate.GO
        nowMs - lastAtMs < (if (lastOk) DEDUPE_WINDOW_MS else FAIL_BACKOFF_MS) ->
            if (lastOk) Gate.WINDOW_SUCCESS else Gate.WINDOW_BACKOFF
        else -> Gate.GO
    }

    /**
     * 清掉去重 / 退避窗口（网络路径变了时由 `NetworkWatch` 调用）。
     *
     * 与 `RepoPrefetcher.forgetDedupe` 同一个理由：窗口在发起时就记账，失败那次也占着它，
     * 不重新打开窗口的话，VPN 刚连上也不会补取消息首屏。
     *
     * 不动 [inFlight]：真的还在跑的那一批不该被叠上第二批。
     */
    fun forgetDedupe() {
        lastAtMs = 0L
    }

    // ───────────────────────── 外部世界（可单测） ─────────────────────────

    /**
     * 取数所需的「外部世界」：缓存 / 网络 / 续期 / 写回。
     *
     * 抽成接口是为了让「401 自愈 + 兜底」这条链能在**纯 JVM 单测**里驱动
     * （本机跑不了 Android 的 RustBridge / KeyStore / Room，见 `MessageGuardianTest`）。
     */
    internal interface IO {
        /** 未过期的缓存（零网络）。 */
        suspend fun fresh(key: String): String?

        /** 忽略 TTL 的缓存（零网络）。 */
        suspend fun stale(key: String): String?

        /** 一次 GET；失败返回 `ERROR:…` 或 null。 */
        suspend fun get(host: String, token: String, path: String): String?

        /** 一次搜索（`GET /search/issues`）；失败返回 `ERROR:…` 或 null。 */
        suspend fun search(host: String, token: String, query: String): String?

        /**
         * 按账号单飞续期，返回**新的 access token**；续不了返回 null（PAT / 失败 / 没有账号）。
         *
         * [seenToken] 是这一轮请求实际用的那枚：账号表里已经是另一枚时直接返回那一枚，
         * **不再消耗一次性的 refresh token**。
         */
        suspend fun renew(seenToken: String): String?

        /** 写回缓存（只有真的回源成功才写）。 */
        suspend fun put(key: String, json: String)
    }

    /** 生产实现：Room 缓存 + Rust 引擎 + 账号表。 */
    private class AndroidIO(context: Context, private val type: String) : IO {
        private val app = context.applicationContext
        private val manager = SearchCacheManager(SearchCacheDatabase.getInstance(app).searchCacheDao())

        override suspend fun fresh(key: String): String? = manager.get(key, type)

        override suspend fun stale(key: String): String? = manager.getStale(key, type)

        override suspend fun get(host: String, token: String, path: String): String? =
            RustBridge.getJson(host, token, path)

        override suspend fun search(host: String, token: String, query: String): String? =
            RustBridge.searchIssues(host, token, query)

        override suspend fun renew(seenToken: String): String? {
            val id = SessionRepository.active.value?.accountId ?: return null
            val account = AccountStore.byId(app, id) ?: return null
            // 别人（启动续期 / 账号健康检查）已经换过令牌：直接用新的，一次请求都不发
            if (account.token.isNotBlank() && account.token != seenToken) return account.token
            return AccountRenewal.renew(app, account)
        }

        override suspend fun put(key: String, json: String) = manager.put(key, type, json)
    }

    // ───────────────────────── 取数核心（可单测） ─────────────────────────

    /**
     * 一轮取数：新鲜缓存 → 回源（401 则单飞续期后**重试一次**）→ 过期缓存兜底。
     *
     * @param force 手动刷新：跳过新鲜缓存、真的回源
     * @param staleOnFailure 回源失败时是否允许用过期缓存兜底。
     *   **与 [force] 是两件事**：消息页的手动刷新（用户明确要求「真的回源」）传 `false` ——
     *   静默给旧数据等于骗人；首页通知那一路的「重试」传 `true` —— 首页宁可给旧数据，
     *   也不因为一次抖动把整块打进失败态。`fetch` 的默认值是 `!force`（按页面语义取）；
     *   479 起的首页另两路（[fetchSearch]）用同一个默认值。
     */
    internal suspend fun fetchWith(
        io: IO,
        host: String,
        token: String,
        path: String,
        key: String,
        force: Boolean = false,
        staleOnFailure: Boolean = true,
    ): Fetched = fetchCore(io, token, key, force, staleOnFailure) { used ->
        io.get(host, used, path)
    }

    /**
     * 首页「待我审查的 PR / 分配给我的议题」两路的取数核心（479）：与 [fetchWith] **同一套**
     * 401 自愈 / 过期兜底 / 结局，只是把「发什么请求」换成了搜索。
     *
     * 单独一个入口而不是把 [fetchWith] 提成通用取数口：回归面只有这两路，
     * 其它取数路径一行都不经过这里。
     */
    internal suspend fun fetchSearchWith(
        io: IO,
        host: String,
        token: String,
        query: String,
        key: String,
        force: Boolean = false,
        staleOnFailure: Boolean = true,
    ): Fetched = fetchCore(io, token, key, force, staleOnFailure) { used ->
        io.search(host, used, query)
    }

    /** 取数链路的唯一实现：新鲜缓存 → 回源（401 则单飞续期后**重试一次**）→ 过期缓存兜底。 */
    private suspend fun fetchCore(
        io: IO,
        token: String,
        key: String,
        force: Boolean,
        staleOnFailure: Boolean,
        request: suspend (String) -> String?,
    ): Fetched {
        if (!force) io.fresh(key)?.let { return Fetched(it, Source.FRESH_CACHE) }

        var usedToken = token
        var raw = request(usedToken)
        var source = Source.NETWORK
        if (is401(raw)) {
            val renewed = io.renew(usedToken)
            if (renewed != null && renewed != usedToken) {
                usedToken = renewed
                raw = request(usedToken)
                source = Source.RETRY_AFTER_RENEW
            }
        }
        val json = raw?.takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
        if (json != null) {
            io.put(key, json)
            return Fetched(json, source)
        }
        if (staleOnFailure) {
            io.stale(key)?.let { return Fetched(it, Source.STALE_FALLBACK, engineErrorStatus(raw)) }
        }
        return Fetched(null, Source.FAILED, engineErrorStatus(raw))
    }

    /** 引擎回的是不是「令牌不行」（401）。状态码只解析一处（`:core-json` 的 [engineErrorStatus]）。 */
    private fun is401(raw: String?): Boolean =
        raw != null && raw.startsWith("ERROR:") && engineErrorStatus(raw) == 401

    // ───────────────────────── 对外入口 ─────────────────────────

    /**
     * 通用取数（消息页首屏 / 分页 / 「我参与的」共用）。
     *
     * 与 [refreshFirstScreen] 的差别：这里**不做策略与窗口判定** —— 调用方是用户明确打开的页面，
     * 该取就取；只补上「401 自愈 + 过期兜底 + 统一日志」。
     */
    suspend fun fetch(
        context: Context,
        host: String,
        token: String,
        path: String,
        key: String,
        type: String = PageCache.TYPE_NOTIFICATION,
        force: Boolean = false,
        staleOnFailure: Boolean = !force,
    ): Fetched {
        if (blankCredentials(host, token)) {
            Logger.net("取数 ▸ $path ▸ ${Source.FAILED.label}（凭据不全，不发请求）", LOG_TAG)
            return Fetched(null, Source.FAILED)
        }
        val fetched = runCatching {
            fetchWith(AndroidIO(context, type), host, token, path, key, force, staleOnFailure)
        }.getOrElse { e ->
            Logger.net("取数异常 ▸ $path ▸ ${e.message}", LOG_TAG)
            Fetched(null, Source.FAILED)
        }
        Logger.net("取数 ▸ $path ▸ ${fetched.source.label}" + fetched.statusSuffix(), LOG_TAG)
        return fetched
    }

    /**
     * 首页「待处理」另两路的取数（479）：**待我审查的 PR / 分配给我的议题**。
     *
     * 与 [fetch] 同口径（401 → 按账号单飞续期 → 重试一次；回源失败用过期缓存兜底；每轮一行日志），
     * 只是发的是搜索请求、缓存键与类型由调用方给（`PageCache.homeKey(name)` / `PageCache.TYPE_HOME`）。
     *
     * **不做窗口 / 开关判定**：这两路本来就有自己的 5 分钟 TTL（未过期零请求），首页「重试」传
     * `force = true` 跳过它 —— 否则 5 分钟内点重试只是再读一遍缓存。
     *
     * @param staleOnFailure 默认 `true`：**首页三路口径一致** —— 通知那一路（[refreshFirstScreen] 的
     *   `fetchWith(..., staleOnFailure = true)`）在首页「重试」时也允许过期兜底，这两路必须一样：
     *   首页宁可给旧数据，也不因为一次抖动把整块「待处理」打进失败态。
     *   **不兜底的只有消息页的手动刷新**（用户明确要求「真的回源」，静默给旧数据等于骗人）——
     *   那是 [fetch] 的默认值 `!force`，与这里无关。
     */
    suspend fun fetchSearch(
        context: Context,
        host: String,
        token: String,
        query: String,
        key: String,
        type: String = PageCache.TYPE_HOME,
        force: Boolean = false,
        staleOnFailure: Boolean = true,
    ): Fetched {
        if (blankCredentials(host, token)) {
            Logger.net("待办取数 ▸ $query ▸ ${Source.FAILED.label}（凭据不全，不发请求）", LOG_TAG)
            return Fetched(null, Source.FAILED)
        }
        val fetched = runCatching {
            fetchSearchWith(AndroidIO(context, type), host, token, query, key, force, staleOnFailure)
        }.getOrElse { e ->
            Logger.net("待办取数异常 ▸ $query ▸ ${e.message}", LOG_TAG)
            Fetched(null, Source.FAILED)
        }
        Logger.net("待办取数 ▸ $query ▸ ${fetched.source.label}" + fetched.statusSuffix(), LOG_TAG)
        return fetched
    }

    /**
     * 凭据不全（host / token 有一个是空的）：一个请求都不该发。
     *
     * 单独抽出来是因为它**也是九种结局之外的一种**（`FAILED`），以前在这里早退时一行日志都没有 ——
     * 「每一种结局一行日志」在这一点上是破的（479 补上）。**不记 token 本身**。
     */
    private fun blankCredentials(host: String, token: String): Boolean = host.isBlank() || token.isBlank()

    /**
     * 首页那一路：策略 → 窗口 / 单飞 → 取数 → 写快照（+ 网络成功时预取预览）→ 一行日志。
     *
     * 不新增请求：与消息页首屏**同一个缓存键**（[notifListPath] 是唯一真源），
     * 首页取到的这一份进消息页直接直出。
     *
     * @param force 首页「重试」：跳过开关 / 窗口 / 快照，直奔回源（失败仍允许过期兜底 ——
     *              首页宁可给旧数据，也不因为一次抖动把整块打进失败态）
     */
    suspend fun refreshFirstScreen(
        context: Context,
        host: String,
        token: String,
        force: Boolean = false,
    ): Fetched {
        if (blankCredentials(host, token)) {
            Logger.net("消息首屏 ▸ ${Source.FAILED.label}（凭据不全，不发请求）", LOG_TAG)
            return Fetched(null, Source.FAILED)
        }
        val app = context.applicationContext
        val now = System.currentTimeMillis()

        // ① 快照还新鲜：零请求、零 DB（与旧实现一致）
        if (!force && NotifSnapshot.isFresh(now)) {
            val snapshot = NotifSnapshot.value
            log(Source.SNAPSHOT, snapshot.size, snapshot.count { it.unread }, null)
            return Fetched(null, Source.SNAPSHOT)
        }

        val path = notifListPath(participating = false)
        val key = PageCache.notificationKey(path)
        val io = AndroidIO(app, PageCache.TYPE_NOTIFICATION)

        // ② 开关关着 / ③ 窗口与单飞：都只读缓存（不发请求），有就用、没有就如实说「跳过」
        val gate = when {
            force -> Gate.GO
            !speculativeAllowed(prefetchEnabled(app)) -> null
            else -> gateOf(now, lastAtMs, lastOk, inFlight.get())
        }
        if (gate != Gate.GO) {
            val skipSource = when {
                gate == null -> Source.SKIPPED_SWITCH_OFF
                gate == Gate.IN_FLIGHT -> Source.SKIPPED_INFLIGHT
                else -> Source.SKIPPED_WINDOW
            }
            val cached = cachedOnly(io, key, skipSource)
            applySnapshot(app, host, token, cached)
            log(cached.source, NotifSnapshot.value.size, NotifSnapshot.unreadCount(), cached.status)
            return cached
        }

        if (!inFlight.compareAndSet(false, true)) {
            val cached = cachedOnly(io, key, Source.SKIPPED_INFLIGHT)
            applySnapshot(app, host, token, cached)
            log(cached.source, NotifSnapshot.value.size, NotifSnapshot.unreadCount(), cached.status)
            return cached
        }
        lastAtMs = now
        return try {
            val fetched = fetchWith(io, host, token, path, key, force = force, staleOnFailure = true)
            lastOk = fetched.json != null
            applySnapshot(app, host, token, fetched)
            log(fetched.source, NotifSnapshot.value.size, NotifSnapshot.unreadCount(), fetched.status)
            fetched
        } catch (e: Throwable) {
            lastOk = false
            Logger.net("消息首屏 ▸ 取数异常：${e.message}", LOG_TAG)
            Fetched(null, Source.FAILED)
        } finally {
            inFlight.set(false)
        }
    }

    /** 只读缓存（零网络）。都没有时把结局如实记成 [skipSource]。 */
    private suspend fun cachedOnly(io: IO, key: String, skipSource: Source): Fetched {
        io.fresh(key)?.let { return Fetched(it, Source.FRESH_CACHE) }
        io.stale(key)?.let { return Fetched(it, Source.STALE_FALLBACK) }
        return Fetched(null, skipSource)
    }

    /**
     * 把拿到的那份 JSON 落进快照（本地已读 / 已完成口径照旧）。
     *
     * 版本号在**解析前**取：期间用户可能刚在消息页点开一条，回源结果按旧状态过滤过，
     * 直接覆盖会把「刚标记已读」又变回未读（见 [NotifSnapshot.update]）。
     */
    private suspend fun applySnapshot(app: Context, host: String, token: String, fetched: Fetched) {
        val json = fetched.json ?: return
        // 417：通知本地状态已从 branchbase 拆到 notif_state.xml。旧值在首帧后的
        // StartupWork 里迁；这里再兜一次（IO），保证首屏的「已读 / 已完成」不会被漏掉。
        NotifPrefs.ensureMigrated(app)
        val versionBefore = NotifSnapshot.version()
        // 已「完成」的会话只存在于本地归档：远端仍返回它们（GitHub 没有 done 列表），
        // 这里必须剔除，否则首页徽标会把已完成的会话重新算成未读。
        val doneIds = NotifArchive.entries(app).filter { it.isDone }.map { it.id }.toSet()
        val items = NotifReadStore.apply(app, parseNotifications(json)).filterNot { it.id in doneIds }
        if (!NotifSnapshot.update(items, expectedVersion = versionBefore)) {
            Logger.net("消息首屏 ▸ 快照已被本地改动抢先，本轮回源结果不覆盖", LOG_TAG)
            return
        }

        // 首屏预览：只在**真的回源成功**时预取（缓存 / 兜底不额外发 HTTP）；失败静默（纯增强信息）
        if (fetched.source != Source.NETWORK && fetched.source != Source.RETRY_AFTER_RENEW) return
        runCatching {
            val targets = items.filter {
                it.unread &&
                    (it.subjectType == "Issue" || it.subjectType == "PullRequest") &&
                    !it.latestCommentUrl.isNullOrBlank()
            }.take(PREVIEW_LIMIT)
            if (targets.isNotEmpty()) {
                val urlById = targets.associate { it.id to it.latestCommentUrl }
                prefetchPreviews(
                    context = app,
                    host = host,
                    token = token,
                    threadIds = targets.map { it.id },
                    commentUrlOf = { id -> urlById[id] },
                ) { p -> NotifSnapshot.putPreview(p) }
            }
        }.onFailure { Logger.net("消息首屏 ▸ 预览预取失败：${it.message}", LOG_TAG) }
    }

    // ───────────────────────── 日志 ─────────────────────────

    private val Source.label: String
        get() = when (this) {
            Source.SNAPSHOT -> "快照新鲜，零请求"
            Source.FRESH_CACHE -> "缓存未过期，零请求"
            Source.NETWORK -> "回源成功"
            Source.RETRY_AFTER_RENEW -> "401 → 单飞续期 → 重试成功"
            Source.STALE_FALLBACK -> "回源失败，用过期缓存兜底"
            Source.SKIPPED_SWITCH_OFF -> "预加载开关关闭，只读缓存（无可用）"
            Source.SKIPPED_WINDOW -> "去重 / 退避窗口内，只读缓存（无可用）"
            Source.SKIPPED_INFLIGHT -> "另一批正在取，只读缓存（无可用）"
            Source.FAILED -> "没取到"
        }

    private fun Fetched.statusSuffix(): String = status?.let { "｜HTTP $it" } ?: ""

    private fun log(source: Source, size: Int, unread: Int, status: Int?) {
        Logger.net(
            "消息首屏 ▸ ${source.label}｜$size 条（未读 $unread）" + (status?.let { "｜HTTP $it" } ?: ""),
            LOG_TAG,
        )
    }
}
