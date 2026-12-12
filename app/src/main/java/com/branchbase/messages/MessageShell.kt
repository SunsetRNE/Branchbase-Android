package com.branchbase.messages

import android.content.Context
import com.branchbase.cache.CacheRow
import com.branchbase.cache.PageCache
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.AccountRenewal
import com.branchbase.core.AccountStore
import com.branchbase.core.HttpMetaResult
import com.branchbase.core.RustBridge
import com.branchbase.core.SessionRepository
import com.branchbase.core.engineErrorStatus
import com.branchbase.messages.source.MessageSources
import com.branchbase.messages.source.ReadPolicy
import com.branchbase.ui.log.Logger
import com.branchbase.ui.notification.NotifPrefs
import com.branchbase.ui.settings.SettingsKeys

/**
 * 壳装配：把 `:messages` 的端口接到 App 侧的实现上（规格 `docs/specs/messages-module-design.md` §2「装配」）。
 *
 * ## 为什么是这个文件
 *
 * 模块只认端口；只有壳知道引擎桥接、Room 缓存、账号表、`notif_state` 偏好文件与日志锚点在哪。
 * 文件名刻意叫 `MessageShell`（模块里没有同名文件）：同包同名会生成重复的 facade 类
 * （B2b / 445 踩过，见 `branchbase-modules` skill）。
 *
 * ## M3：壳只建一个实例
 *
 * 守护的进程级状态（单飞 / 窗口 / 快照 / 本地状态 / 富化缓存）都是 `MessageSources` 的**实例字段**，
 * 所以这里缓存一份单例（[sources]），在 `BranchbaseApp.onCreate` 最先调 [init] 建好；
 * 壳里剩下的三个薄封装（`MessageGuardianFacade` / `NotifSnapshotFacade` / `SecurityAlertFacade`）都只是转手；
 * M6 页面搬进模块后直接调 `MessageSources`，本地状态 / 富化 / 预览 / run 解析 / 写操作的薄封装零调用方，514 整组删掉。
 *
 * 首页「待处理」另两路搜索走 [homeSearch]：同一套端口实现，只是缓存落库类型换成 `PageCache.TYPE_HOME`
 * （5 分钟 TTL，与通知的 2 分钟不同 —— 换了类型等于把那份缓存丢了）。
 *
 * ## M4：旁路与写操作也走这里
 *
 * 安全告警取数、工作流 run 解析、四种写操作在 M4 收进模块（`security/` / `workflow/` / `mutation/`），
 * 安全告警页经 `ui/notification/SecurityAlertFacade.kt` 走同一个单例；run 解析与写操作的薄封装随页面搬进模块
 * （零调用方，514 删）。写端口因此收敛成「一次一条」（串行 + 120ms 间隔是模块的限流保护）。
 */
object MessageShell {

    @Volatile
    private var instance: MessageSources? = null

    @Volatile
    private var homeInstance: MessageSources? = null

    @Volatile
    private var policy: ReadPolicy? = null

    @Volatile
    private var filterPrefsInstance: MessagePrefs? = null

    /** `Application.onCreate` 里**最先**调一次：建好单例（只建端口，不发请求、不读设置）。 */
    fun init(context: Context) {
        sources(context)
    }

    /** 消息那一路的单例（无 Context 版本：给 `NotifSnapshot.unreadFlow` 这类拿不到 Context 的调用点用）。 */
    fun sources(): MessageSources = instance
        ?: error("MessageShell 尚未初始化：Application.onCreate 里先调 MessageShell.init(this)")

    /** 消息那一路的单例（已在 [init] 建好时不再重复建）。 */
    fun sources(context: Context): MessageSources =
        instance ?: synchronized(this) {
            instance ?: build(context.applicationContext, PageCache.TYPE_NOTIFICATION).also { instance = it }
        }

    /**
     * 筛选任务（`notif_filters:<账号>` / `notif_views:<账号>`）落的那份偏好（M6）。
     *
     * 与已读 / 归档 / 丢弃的 `notif_state` **不是同一个文件**：筛选任务一直落在壳的设置偏好里
     * （`SettingsKeys.prefs`），搬进模块时只把读写换成端口，文件与键名一个字没改
     * （用户 2026-12-12 裁决：壳加第二个 `MessagePrefs` 实例）。
     */
    fun filterPrefs(context: Context): MessagePrefs =
        filterPrefsInstance ?: synchronized(this) {
            filterPrefsInstance ?: SettingsPrefs(context.applicationContext).also { filterPrefsInstance = it }
        }

    /** 首页「待处理」另两路搜索用的实例：缓存类型 `PageCache.TYPE_HOME`（5 分钟 TTL）。 */
    fun homeSearch(context: Context): MessageSources =
        homeInstance ?: synchronized(this) {
            homeInstance ?: build(context.applicationContext, PageCache.TYPE_HOME).also { homeInstance = it }
        }

    private fun build(app: Context, cacheType: String): MessageSources {
        val session = ShellSession(app)
        return MessageSources(
            http = BridgeHttp(session),
            writes = BridgeWrites(session),
            cache = RoomCache(app, cacheType),
            session = session,
            prefs = NotifStatePrefs(app),
            env = ShellEnv(app),
            search = BridgeSearch(session),
            // 消息与首页两路**共用一份读策略**：限流退避窗口按账号全局（用户 2026-12-12 裁决「全读路退避」）
            policy = sharedPolicy(app),
        )
    }

    /** 两份实例（通知 / 首页搜索）共用的读策略：限流退避 / 能力降级各只有一份状态。 */
    private fun sharedPolicy(app: Context): ReadPolicy = policy
        ?: synchronized(this) {
            policy ?: ReadPolicy(BridgeHttp(ShellSession(app)), ShellSession(app), ShellEnv(app)).also { policy = it }
        }
}

/** 会话端口：账号表在进程内的唯一投影 + 按账号单飞续期。 */
private class ShellSession(private val app: Context) : MessageSession {

    private val active get() = SessionRepository.active.value

    override val accountKey: String get() = active?.accountId ?: SessionRepository.GUEST_SCOPE

    override val host: String get() = active?.host.orEmpty()

    override val token: String get() = active?.token.orEmpty()

    override suspend fun renew(seenToken: String): String? {
        val id = active?.accountId ?: return null
        val account = AccountStore.byId(app, id) ?: return null
        // 别人（启动续期 / 账号健康检查）已经换过令牌：直接用新的，不再消耗一次性的 refresh token
        if (account.token.isNotBlank() && account.token != seenToken) return account.token
        return AccountRenewal.renew(app, account)
    }

    override suspend fun scopes(): String? {
        val h = host
        val t = token
        if (h.isBlank() || t.isBlank()) return null
        return RustBridge.oauthScopes(h, t)
    }
}

/**
 * 网络读端口：走 M1 的新导出（带响应头 + 304 是正常结局），老 `.so` 缺符号时回退老导出。
 *
 * 回退那一路**拿不到任何响应头**（老导出只带 body，失败折成 `ERROR:…`），所以条件请求 / 限流退避 /
 * 能力发现在老 `.so` 上都做不了 —— 这是已知的能力差，不是「有头但为空」。
 */
private class BridgeHttp(private val session: MessageSession) : MessageHttp {

    override suspend fun get(path: String, conditional: Conditional): HttpResult {
        val host = session.host
        val token = session.token
        if (host.isBlank() || token.isBlank()) return HttpResult(status = null, body = null)
        val meta = RustBridge.getJsonWithMeta(
            host = host,
            token = token,
            path = path,
            ifNoneMatch = conditional.ifNoneMatch,
            ifModifiedSince = conditional.ifModifiedSince,
        ) ?: return legacyGet(host, token, path)
        return HttpResult(status = meta.status, body = meta.body, headers = meta.toMessageHeaders())
    }

    override suspend fun graphQl(query: String): HttpResult {
        val host = session.host
        val token = session.token
        if (host.isBlank() || token.isBlank()) return HttpResult(status = null, body = null)
        // 老导出只回 `data` 部分：成功即 2xx，失败折成 `ERROR:…`（状态码走单一真源解析）。
        val raw = RustBridge.graphQL(host, token, query) ?: return HttpResult(status = null, body = null)
        if (raw.startsWith("ERROR:")) return HttpResult(status = engineErrorStatus(raw), body = null)
        return HttpResult(status = 200, body = raw)
    }

    /** 老 `.so` 的回退（`docs/specs/github-api-ports.md` §2.2）：只有 body，没有响应头。 */
    private suspend fun legacyGet(host: String, token: String, path: String): HttpResult {
        val raw = RustBridge.getJson(host, token, path) ?: return HttpResult(status = null, body = null)
        if (raw.startsWith("ERROR:")) return HttpResult(status = engineErrorStatus(raw), body = null)
        return HttpResult(status = 200, body = raw)
    }
}

/** 搜索取数端口（首页「待处理」另两路）：与 [BridgeHttp] 同一套失败口径，只有 2xx 才带 body。 */
private class BridgeSearch(private val session: MessageSession) : MessageSearch {

    override suspend fun search(query: String): HttpResult {
        val host = session.host
        val token = session.token
        if (host.isBlank() || token.isBlank()) return HttpResult(status = null, body = null)
        val raw = RustBridge.searchIssues(host, token, query) ?: return HttpResult(status = null, body = null)
        if (raw.startsWith("ERROR:")) return HttpResult(status = engineErrorStatus(raw), body = null)
        return HttpResult(status = 200, body = raw)
    }
}

/** 信封里的响应头（名统一小写、缺失不出现）→ 端口的十个字段。 */
private fun HttpMetaResult.toMessageHeaders(): HttpHeaders = HttpHeaders(
    etag = header("etag"),
    lastModified = header("last-modified"),
    retryAfterSec = header("retry-after")?.toIntOrNull(),
    rateLimit = header("x-ratelimit-limit")?.toIntOrNull(),
    rateRemaining = header("x-ratelimit-remaining")?.toIntOrNull(),
    rateResetEpochSec = header("x-ratelimit-reset")?.toLongOrNull(),
    rateResource = header("x-ratelimit-resource"),
    pollIntervalSec = header("x-poll-interval")?.toIntOrNull(),
    scopes = header("x-oauth-scopes"),
    requestId = header("x-github-request-id"),
)

/**
 * 网络写端口：把模块的四种写操作逐条交给引擎的四个写导出。
 *
 * M4 起端口一次只收一条（规格 §2 的草案收的是一组）：**串行与 120ms 间隔是模块的限流保护**
 * （`messages/mutation/NotifMutations.kt`），批量路径还要逐条知道谁失败了 —— 循环在模块里，这里只管发一次。
 * 凭据每次调用现取（401 续期后的新令牌立刻生效）；凭据不全时一个请求都不发，如实回 `false`。
 */
private class BridgeWrites(private val session: MessageSession) : MessageRemoteWrites {

    override suspend fun markRead(threadId: String): Boolean =
        call { host, token -> RustBridge.markNotificationRead(host, token, threadId) }

    override suspend fun markDone(threadId: String): Boolean =
        call { host, token -> RustBridge.markNotificationDone(host, token, threadId) }

    override suspend fun mute(threadId: String): Boolean =
        call { host, token -> RustBridge.unsubscribeThread(host, token, threadId) }

    override suspend fun markAllRead(): Boolean =
        call { host, token -> RustBridge.markAllNotificationsRead(host, token) }

    private suspend fun call(block: suspend (host: String, token: String) -> Boolean): Boolean {
        val host = session.host
        val token = session.token
        if (host.isBlank() || token.isBlank()) return false
        return block(host, token)
    }
}

/**
 * 缓存端口：Room + 进程内 L1（账号命名空间由缓存管理器统一加前缀）。
 *
 * [type] 决定 TTL 与落库类型：消息（列表 / 预览）用 `PageCache.TYPE_NOTIFICATION`（「通知」，2 分钟），
 * 首页两路搜索用 `PageCache.TYPE_HOME`（「首页」，5 分钟）—— **换了类型，旧缓存全成孤儿**。
 * 缓存管理器**懒建**：壳的薄封装（如 `NotifSnapshot.unreadFlow`）会在组合期触发单例创建，那一帧不该顺手打开数据库。
 *
 * ## M5：条件请求的三件套接上了
 *
 * M1 只加了 `etag` / `lastModified` 两列（schema），读写口径留给 M5。现在：
 * [put] 带校验值写、[fresh] / [stale] 带校验值与落库时刻读、[touch] 只推窗口不动 body 与校验值
 * （`SearchCacheManager.entry` / `put` / `touch`）。304 续期因此不再靠「读旧 body 再写回」。
 */
private class RoomCache(app: Context, private val type: String) : MessageCache {

    private val manager by lazy { SearchCacheManager(SearchCacheDatabase.getInstance(app).searchCacheDao()) }

    override suspend fun fresh(key: String): CacheEntry? = entryOf(manager.entry(key, type, freshOnly = true))

    override suspend fun stale(key: String): CacheEntry? = entryOf(manager.entry(key, type))

    override suspend fun put(key: String, entry: CacheEntry) {
        manager.put(key, type, entry.body, entry.etag, entry.lastModified)
    }

    override suspend fun touch(key: String, nowMs: Long) {
        manager.touch(key, type, nowMs)
    }

    override suspend fun delete(key: String) {
        manager.delete(key)
    }

    private fun entryOf(row: CacheRow?): CacheEntry? = row?.let {
        CacheEntry(body = it.data, etag = it.etag, lastModified = it.lastModified, storedAtMs = it.createdAt)
    }
}

/**
 * 本地偏好端口：`notif_state` 文件（已读 / 归档 / 丢弃的用户数据）。
 *
 * 一次性迁移（`NotifPrefs.ensureMigrated`，把旧 `branchbase` 里的四个键抄过来）仍在壳里、仍是调用方的事 ——
 * 端口只有同步读写，模块碰不到 Android API。筛选任务（`NotifFilterStore`）走另一份实例 [SettingsPrefs]。
 */
private class NotifStatePrefs(app: Context) : MessagePrefs {

    /**
     * **懒开**：`notif_state` 是 417 专门拆出来的独立文件，图的就是「冷启动不打开它」
     * （归档最多 300 条、已读 / 丢弃各 500 个 id，重度用户上百 KB）。单例在 `Application.onCreate`
     * 最先建，这里若写成 `val prefs = NotifPrefs.get(app)` 就把那份解析又压回启动路径上；
     * 懒开之后，第一次真的读本地状态（进消息页 / 首页首屏取数）时才打开，与搬动前同一时刻。
     */
    private val prefs by lazy { NotifPrefs.get(app) }

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun getStringSet(key: String): Set<String>? = prefs.getStringSet(key, null)

    override fun putString(key: String, value: String?) {
        prefs.edit().putString(key, value).apply()
    }
}

/**
 * 本地偏好端口的**第二份实例**：筛选任务（`NotifFilterStore`）落在壳的设置偏好（`SettingsKeys.prefs`）。
 *
 * 两份实例的差别只有「哪个文件」：`NotifStatePrefs` → `notif_state`（已读 / 归档 / 丢弃的用户数据），
 * 本类 → 设置偏好（筛选口径与待办任务，按账号分桶）。懒开：与 [NotifStatePrefs] 同一条理由。
 */
private class SettingsPrefs(app: Context) : MessagePrefs {

    private val prefs by lazy { SettingsKeys.prefs(app) }

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun getStringSet(key: String): Set<String>? = prefs.getStringSet(key, null)

    override fun putString(key: String, value: String?) {
        prefs.edit().putString(key, value).apply()
    }
}

/** 环境端口：系统时钟 / 「预加载」开关 / `消息守护` 日志锚点。 */
private class ShellEnv(private val app: Context) : MessageEnv {

    override fun nowMs(): Long = System.currentTimeMillis()

    override fun prefetchEnabled(): Boolean = com.branchbase.cache.prefetchEnabled(app)

    override fun log(line: String) {
        Logger.net(line, MessageSources.LOG_TAG)
    }
}
