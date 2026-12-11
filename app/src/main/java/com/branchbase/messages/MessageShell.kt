package com.branchbase.messages

import android.content.Context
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
import com.branchbase.ui.log.Logger
import com.branchbase.ui.notification.MessageGuardian
import com.branchbase.ui.notification.NotifPrefs

/**
 * 壳装配：把 `:messages` 的六个端口接到 App 侧的实现上（规格 `docs/specs/messages-module-design.md` §2「装配」）。
 *
 * ## 为什么是这个文件
 *
 * 模块只认端口；只有壳知道引擎桥接、Room 缓存、账号表、`notif_state` 偏好文件与日志锚点在哪。
 * 文件名刻意叫 `MessageShell`（模块里没有同名文件）：同包同名会生成重复的 facade 类
 * （B2b / 445 踩过，见 `branchbase-modules` skill）。
 *
 * ## M2 的边界
 *
 * 本批**不接任何页面、不改任何现有调用点** —— 现有的守护 / 预览 / 富化 / 安全告警 / 写操作照旧各走各的路，
 * 这里只是把「将来要注入的东西」先摆好；`:app` 行为零变化。端口签名是规格 §2 的草案，M3 / M4 按真实调用收敛。
 */
object MessageShell {

    /**
     * 建一份装配好的 [MessageSources]（壳只建一个实例，进程级状态将来挂在它身上）。
     *
     * 不读任何设置、不发任何请求：六个端口都是「调用时才去问」的实现。
     */
    fun sources(context: Context): MessageSources {
        val app = context.applicationContext
        val session = ShellSession(app)
        return MessageSources(
            http = BridgeHttp(session),
            writes = BridgeWrites(session),
            cache = RoomCache(app),
            session = session,
            prefs = NotifStatePrefs(app),
            env = ShellEnv(app),
        )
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
 * 网络写端口：逐条交给引擎的四个写导出。
 *
 * 这里**不带批量间隔** —— 串行 + 120ms 间隔是模块的限流保护（规格 §1「写操作」一行，M4 搬 `runBulk` 时接）。
 * 第一个失败就停并如实回 `false`（不把「一半成功」说成成功，也不继续硬打远端）。
 */
private class BridgeWrites(private val session: MessageSession) : MessageRemoteWrites {

    override suspend fun markRead(threadIds: List<String>): Boolean =
        each(threadIds) { host, token, id -> RustBridge.markNotificationRead(host, token, id) }

    override suspend fun markDone(threadIds: List<String>): Boolean =
        each(threadIds) { host, token, id -> RustBridge.markNotificationDone(host, token, id) }

    override suspend fun mute(threadIds: List<String>): Boolean =
        each(threadIds) { host, token, id -> RustBridge.unsubscribeThread(host, token, id) }

    override suspend fun markAllRead(): Boolean {
        val host = session.host
        val token = session.token
        if (host.isBlank() || token.isBlank()) return false
        return RustBridge.markAllNotificationsRead(host, token)
    }

    private suspend fun each(
        threadIds: List<String>,
        call: suspend (host: String, token: String, threadId: String) -> Boolean,
    ): Boolean {
        val host = session.host
        val token = session.token
        if (host.isBlank() || token.isBlank()) return false
        for (id in threadIds) {
            if (!call(host, token, id)) return false
        }
        return true
    }
}

/**
 * 缓存端口：Room + 进程内 L1（账号命名空间由缓存管理器统一加前缀）。
 *
 * ## M2 骨架的三个已知缺口（M5 接校验值读写时一并补）
 *
 * - 落库 type 固定用 [PageCache.TYPE_NOTIFICATION]（「通知」，TTL 2 分钟）—— 今天消息相关的键
 *   （列表 / 预览 / 安全告警）落的就是这一种；
 * - 缓存管理器目前只回 body：`createdAt` 与两列校验值不外露，所以 [CacheEntry.storedAtMs] 只能取**读取时刻**、
 *   `etag` / `lastModified` 恒为 `null`（M1 只加了列，读写口径留给 M5）；
 * - [touch] 只能「读出旧 body 再写回」来续期（条目已被淘汰时什么也不做）。
 */
private class RoomCache(app: Context) : MessageCache {

    private val manager = SearchCacheManager(SearchCacheDatabase.getInstance(app).searchCacheDao())

    override suspend fun fresh(key: String): CacheEntry? = entryOf(manager.get(key, PageCache.TYPE_NOTIFICATION))

    override suspend fun stale(key: String): CacheEntry? = entryOf(manager.getStale(key, PageCache.TYPE_NOTIFICATION))

    override suspend fun put(key: String, entry: CacheEntry) {
        manager.put(key, PageCache.TYPE_NOTIFICATION, entry.body)
    }

    override suspend fun touch(key: String, nowMs: Long) {
        val body = manager.getStale(key, PageCache.TYPE_NOTIFICATION) ?: return
        manager.put(key, PageCache.TYPE_NOTIFICATION, body)
    }

    override suspend fun delete(key: String) {
        manager.delete(key)
    }

    private fun entryOf(body: String?): CacheEntry? =
        body?.let { CacheEntry(body = it, storedAtMs = System.currentTimeMillis()) }
}

/**
 * 本地偏好端口：`notif_state` 文件（已读 / 归档 / 丢弃 / 筛选任务的用户数据）。
 *
 * 一次性迁移（`NotifPrefs.ensureMigrated`，把旧 `branchbase` 里的四个键抄过来）仍在壳里、仍是调用方的事 ——
 * 端口只有同步读写，模块碰不到 Android API。
 */
private class NotifStatePrefs(app: Context) : MessagePrefs {

    private val prefs = NotifPrefs.get(app)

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
        Logger.net(line, MessageGuardian.LOG_TAG)
    }
}
