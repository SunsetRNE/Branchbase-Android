package com.branchbase.messages.source

import com.branchbase.messages.CacheEntry
import com.branchbase.messages.Conditional
import com.branchbase.messages.HttpHeaders
import com.branchbase.messages.HttpResult
import com.branchbase.messages.capability.CapabilitySource
import com.branchbase.messages.capability.CapabilityTracker
import com.branchbase.messages.review.NotifPrRef
import com.branchbase.messages.MessageCache
import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageHttp
import com.branchbase.messages.MessagePrefs
import com.branchbase.messages.MessageRemoteWrites
import com.branchbase.messages.MessageSearch
import com.branchbase.messages.MessageSession
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 消息守护的钉子（478；479 扩到首页另两路；M3 搬进 `:messages`）。
 *
 * ## 防的是什么
 *
 * 2026-12-07 真机定位的「消息获取不稳定」有五条成因（材料见
 * `.local-plan/MESSAGES-INSTABILITY-2026-12-07.md`），其中四条由这个类兜住，
 * 每一条都在这里钉住：
 *
 * 1. 计费网络下首页那一路**永不取数**（旧口径 `userOptIn && !metered`；这台设备是 VPN + 计费）
 *    → [MessageSources.speculativeAllowed] 只看开关；
 * 2. 数据请求遇 **401 不重试**（令牌 8 小时过期；每次冷启动续期还会让旧令牌立刻作废）
 *    → [MessageSources.fetch] 遇 401 单飞续期后**重试一次**；
 * 3. **失败不吃过期缓存**（首页三路只吃新鲜缓存，磁盘上有数据也判失败）
 *    → 回源失败用过期缓存兜底（`staleOnFailure`）；
 * 4. **失败被 45s 去重窗口钉住** → [MessageSources.gateOf]：成功占长窗口，失败只退避 5s。
 *
 * 479 起首页「待处理」的另两路（待我审查的 PR / 分配给我的议题）也走这里
 * （[MessageSources.fetchSearch]）—— **同口径**的 401 自愈 / 过期兜底 / 结局，
 * 所以下面按同一组情形再钉一遍搜索那条腿；另外补一条源码钉子：凭据不全的早退也必须记一行日志。
 *
 * ## M3 的变化
 *
 * 原来的 `IO` 假实现换成了**七个端口的假实现**（[World]）：行为口径逐条照旧，
 * 多出来的是 `refreshFirstScreen` 这条状态机（窗口 / 单飞 / 快照 / 本地状态）现在也能在纯 JVM 里驱动了 ——
 * `object` → `class` 之后，进程级状态是实例字段，换一份端口就是一份干净的状态。
 *
 * ⚠️ 用 `runBlocking` 的用例一律 ASCII 方法名（中文名 + lambda 在本机会写出含中文的
 * class 文件，见壳里 `SearchCacheManagerTest` / `SingleFlightRefreshTest` 文件头的说明）。
 */
class MessageGuardianTest {

    private val path = "/notifications?per_page=50&all=true"
    private val key = "notifications:$path"
    private val unauthorized = HttpResult(status = 401, body = null)
    private val forbidden = HttpResult(status = 403, body = null)

    /** 假的外部世界：七个端口一肩挑（缓存 + 可编排的 GET / 搜索 / 续期 / 偏好 / 时钟 / 日志）。 */
    private class World(
        private val fresh: String? = null,
        private val stale: String? = null,
        private val staleEtag: String? = null,
        private val staleLastModified: String? = null,
        private val responses: List<HttpResult> = listOf(HttpResult(200, "[]")),
        private val renewed: String? = "tok-new",
        override val host: String = "github.com",
        override var token: String = "tok",
        private val prefetch: Boolean = true,
        /** 单飞用例用：让第一次 GET 挂住，等第二个人也到了再放行。 */
        private val gate: CompletableDeferred<Unit>? = null,
        var now: Long = 1_000_000L,
    ) : MessageHttp, MessageSearch, MessageCache, MessageSession, MessagePrefs, MessageEnv, MessageRemoteWrites {

        val gets = java.util.Collections.synchronizedList(mutableListOf<String>())
        val searches = java.util.Collections.synchronizedList(mutableListOf<String>())
        val puts = java.util.Collections.synchronizedList(mutableListOf<String>())
        val putEntries = java.util.Collections.synchronizedList(mutableListOf<CacheEntry>())
        val conditionals = java.util.Collections.synchronizedList(mutableListOf<Conditional>())
        val touches = java.util.Collections.synchronizedList(mutableListOf<String>())
        val graphQls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val logs = java.util.Collections.synchronizedList(mutableListOf<String>())
        private val prefs = HashMap<String, String>()
        var renewCalls = 0

        /** M5：策略层接上之后，单测里的重试间隔 / 抖动都要换成「不等」。 */
        fun sources(): MessageSources = MessageSources(
            this, this, this, this, this, this, this,
            policy = ReadPolicy(this, this, this).apply {
                sleep = {}
                jitter = { 0L }
            },
        )

        // ── 网络读 / 搜索：记录**这一轮实际用的令牌**（续期后第二次必须换新） ──
        override suspend fun get(path: String, conditional: Conditional): HttpResult {
            gets += token
            conditionals += conditional
            gate?.await()
            return responses.getOrElse(gets.size - 1) { HttpResult(status = null, body = null) }
        }

        override suspend fun search(query: String): HttpResult {
            searches += token
            gate?.await()
            return responses.getOrElse(searches.size - 1) { HttpResult(status = null, body = null) }
        }

        override suspend fun graphQl(query: String): HttpResult {
            graphQls += query
            return HttpResult(200, "{}")
        }

        // ── 缓存 ──
        private fun entryOf(body: String): CacheEntry =
            CacheEntry(body = body, etag = staleEtag, lastModified = staleLastModified, storedAtMs = now)

        override suspend fun fresh(key: String): CacheEntry? = fresh?.let(::entryOf)

        override suspend fun stale(key: String): CacheEntry? = stale?.let(::entryOf)

        override suspend fun put(key: String, entry: CacheEntry) {
            puts += entry.body
            putEntries += entry
        }

        override suspend fun touch(key: String, nowMs: Long) {
            touches += key
        }

        override suspend fun delete(key: String) = Unit

        // ── 会话：续期成功后，端口读到的令牌跟着换新（与壳里账号表重新发布同一口径） ──
        override val accountKey: String = "acc-1"

        override suspend fun renew(seenToken: String): String? {
            renewCalls++
            if (renewed != null) token = renewed
            return renewed
        }

        override suspend fun scopes(): String? = null

        // ── 偏好 ──
        override fun getString(key: String): String? = prefs[key]

        override fun getStringSet(key: String): Set<String>? = null

        override fun putString(key: String, value: String?) {
            if (value == null) prefs.remove(key) else prefs[key] = value
        }

        // ── 环境 ──
        override fun nowMs(): Long = now

        override fun prefetchEnabled(): Boolean = prefetch

        override fun log(line: String) {
            logs += line
        }

        // ── 写（M4 起一次一条；这里不验写操作，交给 mutation 包的钉子） ──
        override suspend fun markRead(threadId: String) = true
        override suspend fun markDone(threadId: String) = true
        override suspend fun mute(threadId: String) = true
        override suspend fun markAllRead() = true
    }

    // ───────────────────────── ① 取数口径 ─────────────────────────

    @Test
    fun `消息首屏只看预加载开关_不再看计费标记`() {
        assertTrue("开关开着就取（VPN + 计费也取）", MessageSources.speculativeAllowed(userOptIn = true))
        assertFalse("开关关着一个请求都不发", MessageSources.speculativeAllowed(userOptIn = false))
    }

    @Test
    fun `窗口判定_成功占45秒_失败只退避5秒`() {
        val now = 1_000_000L
        // 从没取过 → 直接取
        assertEquals(Gate.GO, MessageSources.gateOf(now, lastAtMs = 0L, lastOk = false, inFlight = false))
        // 成功 45s 内不重复取；过了窗口就取
        assertEquals(
            Gate.WINDOW_SUCCESS,
            MessageSources.gateOf(now, lastAtMs = now - 10_000L, lastOk = true, inFlight = false),
        )
        assertEquals(
            Gate.GO,
            MessageSources.gateOf(now, lastAtMs = now - 45_001L, lastOk = true, inFlight = false),
        )
        // 失败只退避 5s（旧实现把失败也钉满 45s，一次抖动让首页 45 秒怎么刷都取不到）
        assertEquals(
            Gate.WINDOW_BACKOFF,
            MessageSources.gateOf(now, lastAtMs = now - 1_000L, lastOk = false, inFlight = false),
        )
        assertEquals(
            Gate.GO,
            MessageSources.gateOf(now, lastAtMs = now - 5_001L, lastOk = false, inFlight = false),
        )
        // 另一批正在取 → 不叠第二批
        assertEquals(
            Gate.IN_FLIGHT,
            MessageSources.gateOf(now, lastAtMs = 0L, lastOk = true, inFlight = true),
        )
    }

    @Test
    fun `只有拿到数据的结局才算可下结论`() {
        listOf(
            FetchSource.SNAPSHOT,
            FetchSource.FRESH_CACHE,
            FetchSource.NETWORK,
            FetchSource.RETRY_AFTER_RENEW,
            FetchSource.NOT_MODIFIED,
            FetchSource.STALE_FALLBACK,
        ).forEach { assertTrue("$it 应算拿到数据", it.authoritative) }
        listOf(
            FetchSource.SKIPPED_SWITCH_OFF,
            FetchSource.SKIPPED_WINDOW,
            FetchSource.SKIPPED_INFLIGHT,
            FetchSource.SKIPPED_BACKOFF,
            FetchSource.FAILED,
        ).forEach { assertFalse("$it 不算拿到数据（首页要判成「没取到」而不是空态）", it.authoritative) }
    }

    // ───────────────────────── ② 取数链路 ─────────────────────────

    @Test
    fun fresh_cache_is_used_without_any_network() = runBlocking {
        val io = World(fresh = "[]")
        val out = io.sources().fetch(path, key)
        assertEquals(FetchSource.FRESH_CACHE, out.source)
        assertEquals("[]", out.json)
        assertTrue("缓存未过期时一次网络都不该发", io.gets.isEmpty())
    }

    @Test
    fun force_skips_fresh_cache_and_really_refetches() = runBlocking {
        val io = World(fresh = "[]", responses = listOf(HttpResult(200, """[{"id":"1"}]""")))
        val out = io.sources().fetch(path, key, force = true)
        assertEquals(FetchSource.NETWORK, out.source)
        assertEquals("手动刷新必须真的回源", listOf("tok"), io.gets)
        assertEquals("回源成功要写回缓存", 1, io.puts.size)
    }

    @Test
    fun network_success_writes_cache_and_never_renews() = runBlocking {
        val io = World(responses = listOf(HttpResult(200, """[{"id":"1"}]""")))
        val out = io.sources().fetch(path, key)
        assertEquals(FetchSource.NETWORK, out.source)
        assertEquals(1, io.puts.size)
        assertEquals("没撞 401 就不该动 refresh token", 0, io.renewCalls)
    }

    @Test
    fun unauthorized_renews_once_and_retries_with_the_new_token() = runBlocking {
        val io = World(responses = listOf(unauthorized, HttpResult(200, """[{"id":"1"}]""")), token = "tok-old")
        val out = io.sources().fetch(path, key)
        assertEquals(FetchSource.RETRY_AFTER_RENEW, out.source)
        assertEquals("只续一次", 1, io.renewCalls)
        assertEquals("第二次必须用新令牌", listOf("tok-old", "tok-new"), io.gets)
        assertEquals(1, io.puts.size)
    }

    @Test
    fun unauthorized_without_renewable_token_fails_without_retrying() = runBlocking {
        val io = World(responses = listOf(unauthorized), renewed = null, token = "tok-pat")
        val out = io.sources().fetch(path, key)
        assertEquals(FetchSource.FAILED, out.source)
        assertNull(out.json)
        assertEquals("PAT 续不了：一次网络 + 零次重试", listOf("tok-pat"), io.gets)
        assertEquals("失败不写缓存", 0, io.puts.size)
        assertEquals("401 状态码要带出去（首页按它判失败）", 401, out.status)
    }

    @Test
    fun renewed_to_the_same_token_does_not_retry() = runBlocking {
        val io = World(responses = listOf(unauthorized), renewed = "tok-old", token = "tok-old")
        val out = io.sources().fetch(path, key)
        assertEquals(FetchSource.FAILED, out.source)
        assertEquals("续回来的还是同一枚废令牌 → 重试只会再 401 一次", listOf("tok-old"), io.gets)
    }

    @Test
    fun retry_is_bounded_to_one_attempt() = runBlocking {
        // 续期后仍然 401（例如令牌被吊销）：只重试一次就收手，不无限打
        val io = World(responses = listOf(unauthorized, unauthorized))
        val out = io.sources().fetch(path, key)
        assertEquals(FetchSource.FAILED, out.source)
        assertEquals("最多两次 GET（首发 + 一次重试）", 2, io.gets.size)
        assertEquals(1, io.renewCalls)
    }

    @Test
    fun failure_falls_back_to_stale_cache() = runBlocking {
        val io = World(stale = """[{"id":"old"}]""", responses = listOf(forbidden))
        val out = io.sources().fetch(path, key)
        assertEquals(FetchSource.STALE_FALLBACK, out.source)
        assertEquals("""[{"id":"old"}]""", out.json)
        assertEquals("兜底不写缓存（否则过期数据会被续命）", 0, io.puts.size)
        assertEquals("失败原因要带出去（日志里看得到为什么兜底）", 403, out.status)
    }

    @Test
    fun manual_refresh_never_serves_stale_data() = runBlocking {
        val io = World(stale = """[{"id":"old"}]""", responses = listOf(forbidden))
        // 手动刷新 = force（跳过新鲜缓存）+ staleOnFailure = false（失败不兜底）：
        // 用户明确要求「真的回源」，静默给旧数据等于骗人。两者是**独立**的两个参数。
        val out = io.sources().fetch(path, key, force = true, staleOnFailure = false)
        assertEquals("手动刷新失败就是失败，不能静默给旧数据", FetchSource.FAILED, out.source)
        assertNull(out.json)
    }

    @Test
    fun home_retry_forces_refetch_but_still_falls_back_to_stale() = runBlocking {
        // 首页「重试」也传 force（跳过窗口 / 快照直奔回源），但**允许**兜底：
        // 首页宁可给旧数据，也不因为一次抖动把整块打进失败态。
        val io = World(fresh = "[]", stale = """[{"id":"old"}]""", responses = listOf(forbidden))
        val out = io.sources().fetch(path, key, force = true, staleOnFailure = true)
        assertEquals(FetchSource.STALE_FALLBACK, out.source)
        assertEquals("""[{"id":"old"}]""", out.json)
    }

    @Test
    fun nothing_cached_and_network_down_is_a_plain_failure() = runBlocking {
        val io = World(responses = listOf(HttpResult(status = null, body = null)))
        val out = io.sources().fetch(path, key)
        assertEquals(FetchSource.FAILED, out.source)
        assertNull(out.json)
        assertNull("拿不到状态码时不要编一个", out.status)
    }

    /** 空列表也是**明确为空**（首页据此显示「都处理完了」，不是失败态）。 */
    @Test
    fun empty_list_from_network_is_authoritative() = runBlocking {
        val io = World(responses = listOf(HttpResult(200, "[]")))
        val out: Fetched = io.sources().fetch(path, key)
        assertEquals(FetchSource.NETWORK, out.source)
        assertTrue(out.source.authoritative)
        assertEquals("[]", out.json)
    }

    @Test
    fun blank_credentials_never_send_a_request_and_log_one_line() = runBlocking {
        val io = World(token = "")
        val out = io.sources().fetch(path, key)
        assertEquals(FetchSource.FAILED, out.source)
        assertTrue("凭据不全时一个请求都不该发", io.gets.isEmpty())
        assertEquals("凭据不全本身也是 FAILED 的一种结局，要记一行", 1, io.logs.size)
        assertTrue(io.logs.single().contains("凭据不全"))
    }

    // ───────────────────────── ③ 首页另两路（待我审查 / 分配给我，479） ─────────────────────────

    private val query = "review-requested:@me state:open type:pr"
    private val homeKey = "home:review"

    @Test
    fun search_route_uses_fresh_cache_without_any_network() = runBlocking {
        val io = World(fresh = """{"total_count":0,"items":[]}""")
        val out = io.sources().fetchSearch(query, homeKey)
        assertEquals(FetchSource.FRESH_CACHE, out.source)
        assertTrue("5 分钟 TTL 内一次请求都不该发", io.searches.isEmpty())
        assertTrue("更不该碰到 GET 那条腿", io.gets.isEmpty())
    }

    @Test
    fun search_route_renews_once_on_401_and_retries_with_the_new_token() = runBlocking {
        // 令牌过期窗口内冷启动：这两路以前只会整块进失败态（`PageCache.refresh` 把 401 收敛成 null）。
        val io = World(
            responses = listOf(unauthorized, HttpResult(200, """{"total_count":1,"items":[]}""")),
            token = "tok-old",
        )
        val out = io.sources().fetchSearch(query, homeKey)
        assertEquals(FetchSource.RETRY_AFTER_RENEW, out.source)
        assertEquals("只续一次", 1, io.renewCalls)
        assertEquals("第二次必须用新令牌", listOf("tok-old", "tok-new"), io.searches)
        assertEquals("回源成功要写回缓存", 1, io.puts.size)
    }

    @Test
    fun search_route_retry_is_bounded_to_one_attempt() = runBlocking {
        val io = World(responses = listOf(unauthorized, unauthorized))
        val out = io.sources().fetchSearch(query, homeKey)
        assertEquals(FetchSource.FAILED, out.source)
        assertEquals("最多两次搜索（首发 + 一次重试）", 2, io.searches.size)
        assertEquals(1, io.renewCalls)
    }

    @Test
    fun search_route_falls_back_to_stale_cache_on_failure() = runBlocking {
        val io = World(stale = """{"total_count":3,"items":[]}""", responses = listOf(forbidden))
        val out = io.sources().fetchSearch(query, homeKey)
        assertEquals(FetchSource.STALE_FALLBACK, out.source)
        assertEquals("""{"total_count":3,"items":[]}""", out.json)
        assertEquals("兜底不写缓存（否则过期数据会被续命）", 0, io.puts.size)
        assertEquals("失败原因要带出去", 403, out.status)
    }

    @Test
    fun search_route_retry_still_falls_back_to_stale_cache() = runBlocking {
        // 首页「重试」= force：**必须真的回源**（跳过新鲜缓存），但回源失败**仍然允许过期兜底** ——
        // 与通知那一路（首页「重试」传 `staleOnFailure = true`）同口径：同一个「待处理」块里
        // 三路不能一个兜底两个不兜底（479 的裁决）。
        val io = World(fresh = "[]", stale = """{"total_count":3,"items":[]}""", responses = listOf(forbidden))
        val out = io.sources().fetchSearch(query, homeKey, force = true)
        assertEquals("force 必须真的回源（跳过新鲜缓存）", listOf("tok"), io.searches)
        assertEquals(FetchSource.STALE_FALLBACK, out.source)
        assertEquals("""{"total_count":3,"items":[]}""", out.json)
        assertEquals("兜底不写缓存（否则过期数据会被续命）", 0, io.puts.size)
    }

    @Test
    fun search_route_can_opt_out_of_stale_fallback() = runBlocking {
        // 显式传 `staleOnFailure = false`（消息页手动刷新那种语义）时，失败如实落 FAILED、不给旧数据。
        val io = World(fresh = "[]", stale = """{"total_count":3,"items":[]}""", responses = listOf(forbidden))
        val out = io.sources().fetchSearch(query, homeKey, force = true, staleOnFailure = false)
        assertEquals(FetchSource.FAILED, out.source)
        assertNull(out.json)
        assertEquals("force 必须真的回源（跳过新鲜缓存）", listOf("tok"), io.searches)
    }

    @Test
    fun search_route_without_renewable_token_fails_without_retrying() = runBlocking {
        val io = World(responses = listOf(unauthorized), renewed = null, token = "tok-pat")
        val out = io.sources().fetchSearch(query, homeKey)
        assertEquals(FetchSource.FAILED, out.source)
        assertEquals("PAT 续不了：一次搜索 + 零次重试", listOf("tok-pat"), io.searches)
        assertEquals(401, out.status)
    }

    // ───────────────────────── ④ 首页首屏的状态机（M3 起可在纯 JVM 里驱动） ─────────────────────────

    private fun notif(id: String, unread: Boolean = true, reason: String = "mention") =
        """{"id":"$id","unread":$unread,"reason":"$reason","updated_at":"2026-09-11T00:00:00Z",
           "subject":{"type":"Issue","title":"t$id","url":"https://api.github.com/repos/a/b/issues/1"},
           "repository":{"full_name":"a/b"}}"""

    @Test
    fun first_screen_fills_the_snapshot_and_logs_one_line() = runBlocking {
        val io = World(responses = listOf(HttpResult(200, "[${notif("1")},${notif("2", unread = false)}]")))
        val sources = io.sources()
        val out = sources.refreshFirstScreen()
        assertEquals(FetchSource.NETWORK, out.source)
        assertEquals(listOf("1", "2"), sources.snapshot.value.map { it.id })
        assertEquals(1, sources.snapshot.unreadCount())
        assertEquals("首屏那条路用的键与消息页是同一份", "notifications:/notifications?per_page=50&all=true", key)
        assertTrue("每轮一行日志", io.logs.any { it.startsWith("消息首屏 ▸ 回源成功｜2 条（未读 1）") })
    }

    @Test
    fun success_window_blocks_the_second_speculative_fetch() = runBlocking {
        val io = World(responses = listOf(HttpResult(200, "[${notif("1")}]")))
        val sources = io.sources()
        assertEquals(FetchSource.NETWORK, sources.refreshFirstScreen().source)
        // 快照还新鲜：零请求
        val second = sources.refreshFirstScreen()
        assertEquals(FetchSource.SNAPSHOT, second.source)
        assertEquals("快照新鲜时一个请求都不该再发", 1, io.gets.size)
    }

    @Test
    fun force_bypasses_snapshot_and_window() = runBlocking {
        val io = World(
            responses = listOf(HttpResult(200, "[${notif("1")}]"), HttpResult(200, "[${notif("2")}]")),
        )
        val sources = io.sources()
        sources.refreshFirstScreen()
        val forced = sources.refreshFirstScreen(force = true)
        assertEquals(FetchSource.NETWORK, forced.source)
        assertEquals("首页「重试」必须真的回源", 2, io.gets.size)
        assertEquals(listOf("2"), sources.snapshot.value.map { it.id })
    }

    @Test
    fun forget_dedupe_reopens_the_window() = runBlocking {
        val io = World(
            responses = listOf(HttpResult(200, "[${notif("1")}]"), HttpResult(200, "[${notif("2")}]")),
        )
        val sources = io.sources()
        sources.refreshFirstScreen()
        sources.forgetDedupe()
        // 快照仍新鲜时先吃快照；手动刷新才回源 —— 这里验的是「窗口被清掉后 force 照常回源、状态没卡死」
        sources.snapshot.invalidate()
        assertEquals(FetchSource.NETWORK, sources.refreshFirstScreen().source)
        assertEquals(2, io.gets.size)
    }

    @Test
    fun prefetch_switch_off_reads_cache_only() = runBlocking {
        val io = World(fresh = "[${notif("1")}]", prefetch = false)
        val sources = io.sources()
        val out = sources.refreshFirstScreen()
        assertEquals(FetchSource.FRESH_CACHE, out.source)
        assertTrue("开关关着一个请求都不发", io.gets.isEmpty())
        assertEquals(listOf("1"), sources.snapshot.value.map { it.id })
    }

    @Test
    fun window_skip_without_cache_is_reported_as_skipped() = runBlocking {
        val io = World(responses = listOf(HttpResult(200, "[${notif("1")}]")))
        val sources = io.sources()
        sources.refreshFirstScreen()
        sources.snapshot.invalidate()
        io.now += 1_000L
        val out = sources.refreshFirstScreen()
        assertEquals(FetchSource.SKIPPED_WINDOW, out.source)
        assertNull(out.json)
        assertEquals("窗口内只读缓存，缓存没有就如实说跳过", 1, io.gets.size)
    }

    @Test
    fun done_threads_are_dropped_and_local_read_is_applied() = runBlocking {
        val io = World(responses = listOf(HttpResult(200, "[${notif("1")},${notif("2")},${notif("3")}]")))
        val sources = io.sources()
        // 「完成」只存在于本地归档：远端仍返回它，首页徽标不能把它算成未读
        sources.archive.put(
            listOf(
                com.branchbase.messages.state.ArchivedThread(
                    id = "1", title = "t1", repoFullName = "a/b", number = 1L, subjectType = "Issue",
                    reason = "mention", updatedAtMs = 0L, state = "done", archivedAtMs = 0L,
                ),
            ),
        )
        // 「已读」是本地覆盖层：回源结果按它覆盖
        sources.readStore.add(listOf("2"))
        sources.refreshFirstScreen()
        assertEquals(listOf("2", "3"), sources.snapshot.value.map { it.id })
        assertEquals("本地已读要盖住远端的未读", listOf(false, true), sources.snapshot.value.map { it.unread })
        assertEquals(1, sources.snapshot.unreadCount())
    }

    // ───────────────────────── ⑥ M5：限流退避 / 有限重试 / 304 / 单飞 / 轮询间隔 / 能力 ─────────────────────────

    private fun rateLimited(
        retryAfterSec: Int? = null,
        remaining: Int? = 0,
        resetEpochSec: Long? = null,
    ) = HttpResult(
        status = 429,
        body = null,
        headers = HttpHeaders(
            retryAfterSec = retryAfterSec,
            rateRemaining = remaining,
            rateResetEpochSec = resetEpochSec,
            requestId = "ABCD:1234",
        ),
    )

    /** 403 且没有任何限流证据（没有 `Retry-After`、剩余配额不为 0）= 权限问题，不是限流。 */
    private val permissionDenied = HttpResult(status = 403, body = null)

    @Test
    fun rate_limit_backs_off_and_the_next_round_sends_nothing() = runBlocking {
        val io = World(responses = listOf(rateLimited(retryAfterSec = 30)))
        val sources = io.sources()
        val first = sources.fetch(path, key)
        assertEquals("撞限流如实落 FAILED", FetchSource.FAILED, first.source)
        assertEquals(429, first.status)
        assertTrue("日志要带上限流 <remaining>/<reset>", io.logs.first().contains("限流 0/-"))
        assertTrue("日志要带上 request-id", io.logs.first().contains("request-id ABCD:1234"))

        val second = sources.fetch(path, key)
        assertEquals(FetchSource.SKIPPED_BACKOFF, second.source)
        assertEquals("Retry-After 优先", 30, second.retryAfterSec)
        assertEquals("退避期内一个请求都不该再发", 1, io.gets.size)

        // 全读路退避（用户 2026-12-12 裁决）：首页两路搜索也在同一个窗口里
        val search = sources.fetchSearch(query, homeKey)
        assertEquals(FetchSource.SKIPPED_BACKOFF, search.source)
        assertTrue("搜索那一路同样不发请求", io.searches.isEmpty())
    }

    @Test
    fun backoff_uses_the_reset_header_when_retry_after_is_missing_and_is_clamped() = runBlocking {
        // 只有 x-ratelimit-reset：离现在 1 小时 → 钳到 15 分钟
        val far = World(responses = listOf(rateLimited(resetEpochSec = 1_000L + 3_600L)))
        val farSources = far.sources()
        farSources.fetch(path, key)
        assertEquals(900, farSources.fetch(path, key).retryAfterSec)

        // Retry-After 只有 1 秒 → 钳到 5 秒（再短就是 hammering）
        val near = World(responses = listOf(rateLimited(retryAfterSec = 1)))
        val nearSources = near.sources()
        nearSources.fetch(path, key)
        assertEquals(5, nearSources.fetch(path, key).retryAfterSec)
    }

    @Test
    fun manual_refresh_during_backoff_sends_nothing_and_reports_the_wait() = runBlocking {
        val io = World(stale = """[{"id":"old"}]""", responses = listOf(rateLimited(retryAfterSec = 45)))
        val sources = io.sources()
        sources.fetch(path, key)
        val forced = sources.fetch(path, key, force = true, staleOnFailure = false)
        assertEquals(FetchSource.SKIPPED_BACKOFF, forced.source)
        assertNull("手动刷新不静默给旧数据", forced.json)
        assertEquals("要说清约多少秒后再试", 45, forced.retryAfterSec)
        assertEquals(1, io.gets.size)
    }

    @Test
    fun backoff_window_lets_the_home_route_read_cache_only() = runBlocking {
        val io = World(stale = "[${notif("1")}]", responses = listOf(rateLimited(retryAfterSec = 60)))
        val sources = io.sources()
        sources.refreshFirstScreen()
        sources.snapshot.invalidate()
        val second = sources.refreshFirstScreen()
        assertEquals("退避期内只读缓存", FetchSource.STALE_FALLBACK, second.source)
        assertEquals(listOf("1"), sources.snapshot.value.map { it.id })
        assertEquals(1, io.gets.size)

        // 什么都没有时如实说「退避中」，并带上剩余秒数
        val empty = World(responses = listOf(rateLimited(retryAfterSec = 60)))
        val emptySources = empty.sources()
        emptySources.refreshFirstScreen()
        empty.now += 6_000L // 过了 5s 的失败退避窗口，但限流窗口还在
        val skipped = emptySources.refreshFirstScreen()
        assertEquals(FetchSource.SKIPPED_BACKOFF, skipped.source)
        assertEquals(54, skipped.retryAfterSec)
        assertEquals(1, empty.gets.size)
    }

    @Test
    fun not_modified_touches_the_cache_and_is_authoritative() = runBlocking {
        val io = World(
            stale = """[{"id":"old"}]""",
            staleEtag = "W/\"abc\"",
            responses = listOf(HttpResult(304, null)),
        )
        val out = io.sources().fetch(path, key, force = true, staleOnFailure = false)
        assertEquals(FetchSource.NOT_MODIFIED, out.source)
        assertEquals("304 的零 body 由缓存那份补上", """[{"id":"old"}]""", out.json)
        assertTrue("304 也算可下结论", out.source.authoritative)
        assertEquals("304 命中要续期缓存", listOf(key), io.touches)
        assertEquals("304 不重写 body", 0, io.puts.size)
        assertEquals("条件头取缓存条目的 etag", "W/\"abc\"", io.conditionals.single().ifNoneMatch)
    }

    @Test
    fun not_modified_without_a_cache_row_refetches_unconditionally() = runBlocking {
        val io = World(responses = listOf(HttpResult(304, null), HttpResult(200, """[{"id":"1"}]""")))
        val out = io.sources().fetch(path, key)
        assertEquals(FetchSource.NETWORK, out.source)
        assertEquals(2, io.gets.size)
        assertEquals("第二次不带条件头", Conditional.NONE, io.conditionals[1])
    }

    @Test
    fun validators_from_the_response_are_written_back() = runBlocking {
        val io = World(
            responses = listOf(
                HttpResult(200, "[]", HttpHeaders(etag = "W/\"x\"", lastModified = "Thu, 25 Oct 2012 15:16:27 GMT")),
            ),
        )
        io.sources().fetch(path, key)
        val entry = io.putEntries.single()
        assertEquals("W/\"x\"", entry.etag)
        assertEquals("Thu, 25 Oct 2012 15:16:27 GMT", entry.lastModified)
    }

    @Test
    fun server_errors_are_retried_twice_and_then_give_up() = runBlocking {
        val dead = World(responses = listOf(HttpResult(503, null), HttpResult(503, null), HttpResult(503, null)))
        val out = dead.sources().fetch(path, key)
        assertEquals(FetchSource.FAILED, out.source)
        assertEquals("首发 + 两次重试", 3, dead.gets.size)
        assertEquals(503, out.status)

        val recovers = World(responses = listOf(HttpResult(500, null), HttpResult(200, "[]")))
        assertEquals(FetchSource.NETWORK, recovers.sources().fetch(path, key).source)
        assertEquals(2, recovers.gets.size)

        // 传输层失败（status == null）同样最多再试两次
        val flaky = World(responses = listOf(HttpResult(null, null), HttpResult(null, null), HttpResult(200, "[]")))
        assertEquals(FetchSource.NETWORK, flaky.sources().fetch(path, key).source)
        assertEquals(3, flaky.gets.size)

        // 4xx 不重试（401 走续期那条，404 / 403 不是传输层问题）
        val missing = World(responses = listOf(HttpResult(404, null)))
        missing.sources().fetch(path, key)
        assertEquals(1, missing.gets.size)
    }

    @Test
    fun success_window_follows_the_poll_interval_and_is_capped() = runBlocking {
        val io = World(
            responses = listOf(
                HttpResult(200, "[${notif("1")}]", HttpHeaders(pollIntervalSec = 120)),
                HttpResult(200, "[${notif("2")}]"),
            ),
        )
        val sources = io.sources()
        assertEquals(FetchSource.NETWORK, sources.refreshFirstScreen().source)
        sources.snapshot.invalidate()
        io.now += 60_000L // 过了写死的 45s，但没到服务器要求的 120s
        assertEquals(FetchSource.SKIPPED_WINDOW, sources.refreshFirstScreen().source)
        assertEquals(1, io.gets.size)
        io.now += 61_000L
        assertEquals(FetchSource.NETWORK, sources.refreshFirstScreen().source)
        assertEquals(2, io.gets.size)

        // 服务器要 10 分钟：上限 5 分钟
        val capped = World(
            responses = listOf(
                HttpResult(200, "[${notif("1")}]", HttpHeaders(pollIntervalSec = 600)),
                HttpResult(200, "[${notif("2")}]"),
            ),
        )
        val cappedSources = capped.sources()
        cappedSources.refreshFirstScreen()
        cappedSources.snapshot.invalidate()
        capped.now += 299_000L
        assertEquals(FetchSource.SKIPPED_WINDOW, cappedSources.refreshFirstScreen().source)
        capped.now += 2_000L
        assertEquals(FetchSource.NETWORK, cappedSources.refreshFirstScreen().source)
    }

    @Test
    fun concurrent_fetches_of_the_same_path_are_merged_into_one_request() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val io = World(responses = listOf(HttpResult(200, "[]")), gate = gate)
        val sources = io.sources()
        coroutineScope {
            val first = async { sources.fetch(path, key) }
            while (io.gets.isEmpty()) yield()
            val second = async { sources.fetch(path, key) }
            // 第一趟还挂在 `gate` 上、没从单飞表里摘掉；第二个人此刻只能搭车。
            // 这里给调度器一点时间让第二个人真的走到单飞入口（它不会自己发请求）。
            delay(50)
            gate.complete(Unit)
            assertEquals(FetchSource.NETWORK, first.await().source)
            assertEquals(FetchSource.NETWORK, second.await().source)
        }
        assertEquals("同一路径的并发只发一次", 1, io.gets.size)
    }

    @Test
    fun two_consecutive_403s_degrade_the_capability_and_it_recovers_after_the_backoff() = runBlocking {
        val io = World(responses = listOf(permissionDenied, permissionDenied, HttpResult(200, "[]")))
        val sources = io.sources()
        assertEquals(FetchSource.FAILED, sources.fetch(path, key).source)
        assertEquals(FetchSource.FAILED, sources.fetch(path, key).source)
        assertEquals(2, io.gets.size)

        val denied = sources.fetch(path, key)
        assertEquals("降级后不再发请求", 2, io.gets.size)
        assertEquals(FetchSource.FAILED, denied.source)
        assertEquals("带上那次的状态码", 403, denied.status)
        assertEquals(CapabilitySource.PROBED, sources.capabilities().source)
        assertFalse(sources.capabilities().list)
        assertFalse("没见过的 scope 头不许说「知道」", sources.capabilities().scopesKnown)

        // 退避窗口过去：放一次探测；成功即恢复（不永久拉黑）
        io.now += CapabilityTracker.PROBE_BACKOFF_MS + 1
        assertEquals(FetchSource.NETWORK, sources.fetch(path, key).source)
        assertEquals(3, io.gets.size)
        assertTrue(sources.capabilities().list)
        assertEquals(CapabilitySource.UNKNOWN, sources.capabilities().source)
    }

    @Test
    fun scopes_header_seeds_the_capabilities_and_blocks_the_missing_ones() = runBlocking {
        val rich = World(responses = listOf(HttpResult(200, "[]", HttpHeaders(scopes = "repo, notifications"))))
        val richSources = rich.sources()
        richSources.fetch(path, key)
        val full = richSources.capabilities()
        assertTrue(full.scopesKnown)
        assertEquals(CapabilitySource.SCOPES_HEADER, full.source)
        assertTrue(full.list)
        assertTrue(full.review)
        assertTrue("安全告警没有统一 scope：只能探测", full.securityAlerts)

        val poor = World(responses = listOf(HttpResult(200, "[]", HttpHeaders(scopes = "read:user"))))
        val poorSources = poor.sources()
        poorSources.fetch(path, key)
        val thin = poorSources.capabilities()
        assertTrue("实测成功过的那一项优先于响应头", thin.list)
        assertFalse("没在 scope 表里的评审富化按头降级", thin.review)
        assertEquals(CapabilitySource.SCOPES_HEADER, thin.source)

        // 降级之后：整批富化一个请求都不发（也不编造）
        assertTrue(poorSources.fetchPrMeta(listOf(NotifPrRef("t1", "o", "r", 1L))).isEmpty())
        assertEquals(0, poor.graphQls.size)
    }

    // ───────────────────────── ⑤ 源码钉子 ─────────────────────────

    /**
     * 凭据不全（host / token 为空）的早退也必须记一行 —— 479 之前这里是**日志黑洞**，
     * 而规格写的是「每一种结局一行日志」。三个对外入口都要过同一个判定。
     */
    @Test
    fun `凭据不全的早退也记一行日志`() {
        val src = File("src/main/java/com/branchbase/messages/source/MessageSources.kt").readText()
        assertEquals(
            "三个对外入口（fetch / fetchSearch / refreshFirstScreen）各判一次空凭据",
            3,
            BLANK_GUARD.findAll(src).count(),
        )
        assertEquals(
            "三处早退都要紧跟一行日志（凭据不全本身也是 FAILED 的一种结局）",
            3,
            BLANK_GUARD_LOGGED.findAll(src).count(),
        )
        // 日志里只说「凭据不全」，**不许把 token 本身写进去**
        assertEquals(
            "守护的日志里不许出现 token 变量",
            0,
            LOGGED_TOKEN.findAll(src).count(),
        )
    }

    private companion object {
        val BLANK_GUARD = Regex("""if \(blankCredentials\(\)\) \{""")
        val BLANK_GUARD_LOGGED = Regex("""if \(blankCredentials\(\)\) \{\s*env\.log\(""")
        val LOGGED_TOKEN = Regex("""env\.log\("[^"]*${'$'}token""")
    }
}
