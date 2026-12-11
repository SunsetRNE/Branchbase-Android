package com.branchbase.messages.source

import com.branchbase.messages.CacheEntry
import com.branchbase.messages.Conditional
import com.branchbase.messages.HttpResult
import com.branchbase.messages.MessageCache
import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageHttp
import com.branchbase.messages.MessagePrefs
import com.branchbase.messages.MessageRemoteWrites
import com.branchbase.messages.MessageSearch
import com.branchbase.messages.MessageSession
import java.io.File
import kotlinx.coroutines.runBlocking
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
        private val responses: List<HttpResult> = listOf(HttpResult(200, "[]")),
        private val renewed: String? = "tok-new",
        override val host: String = "github.com",
        override var token: String = "tok",
        private val prefetch: Boolean = true,
        var now: Long = 1_000_000L,
    ) : MessageHttp, MessageSearch, MessageCache, MessageSession, MessagePrefs, MessageEnv, MessageRemoteWrites {

        val gets = java.util.Collections.synchronizedList(mutableListOf<String>())
        val searches = java.util.Collections.synchronizedList(mutableListOf<String>())
        val puts = java.util.Collections.synchronizedList(mutableListOf<String>())
        val logs = java.util.Collections.synchronizedList(mutableListOf<String>())
        private val prefs = HashMap<String, String>()
        var renewCalls = 0

        fun sources(): MessageSources = MessageSources(this, this, this, this, this, this, this)

        // ── 网络读 / 搜索：记录**这一轮实际用的令牌**（续期后第二次必须换新） ──
        override suspend fun get(path: String, conditional: Conditional): HttpResult {
            gets += token
            return responses.getOrElse(gets.size - 1) { HttpResult(status = null, body = null) }
        }

        override suspend fun search(query: String): HttpResult {
            searches += token
            return responses.getOrElse(searches.size - 1) { HttpResult(status = null, body = null) }
        }

        override suspend fun graphQl(query: String): HttpResult = HttpResult(200, "{}")

        // ── 缓存 ──
        override suspend fun fresh(key: String): CacheEntry? = fresh?.let { CacheEntry(it, storedAtMs = now) }

        override suspend fun stale(key: String): CacheEntry? = stale?.let { CacheEntry(it, storedAtMs = now) }

        override suspend fun put(key: String, entry: CacheEntry) {
            puts += entry.body
        }

        override suspend fun touch(key: String, nowMs: Long) = Unit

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

        // ── 写（这批不搬，端口先原样持有） ──
        override suspend fun markRead(threadIds: List<String>) = true
        override suspend fun markDone(threadIds: List<String>) = true
        override suspend fun mute(threadIds: List<String>) = true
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
            FetchSource.STALE_FALLBACK,
        ).forEach { assertTrue("$it 应算拿到数据", it.authoritative) }
        listOf(
            FetchSource.SKIPPED_SWITCH_OFF,
            FetchSource.SKIPPED_WINDOW,
            FetchSource.SKIPPED_INFLIGHT,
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
