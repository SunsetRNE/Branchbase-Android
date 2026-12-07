package com.branchbase.ui.notification

import com.branchbase.ui.notification.MessageGuardian.Fetched
import com.branchbase.ui.notification.MessageGuardian.Gate
import com.branchbase.ui.notification.MessageGuardian.Source
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 消息守护的钉子（478）。
 *
 * ## 防的是什么
 *
 * 2026-12-07 真机定位的「消息获取不稳定」有五条成因（材料见
 * `.local-plan/MESSAGES-INSTABILITY-2026-12-07.md`），其中四条由这个对象兜住，
 * 每一条都在这里钉住：
 *
 * 1. 计费网络下首页那一路**永不取数**（旧口径 `userOptIn && !metered`；这台设备是 VPN + 计费）
 *    → [MessageGuardian.speculativeAllowed] 只看开关；
 * 2. 数据请求遇 **401 不重试**（令牌 8 小时过期；每次冷启动续期还会让旧令牌立刻作废）
 *    → [MessageGuardian.fetchWith] 遇 401 单飞续期后**重试一次**；
 * 3. **失败不吃过期缓存**（首页三路只吃新鲜缓存，磁盘上有数据也判失败）
 *    → 回源失败用过期缓存兜底（`staleOnFailure`）；
 * 4. **失败被 45s 去重窗口钉住** → [MessageGuardian.gateOf]：成功占长窗口，失败只退避 5s。
 *
 * 用 [MessageGuardian.IO] 的假实现驱动，不碰 Android / Rust / Room（本机跑不了那些）。
 * ⚠️ 用 `runBlocking` 的用例一律 ASCII 方法名（中文名 + lambda 在本机会写出含中文的
 * class 文件，见 `SearchCacheManagerTest` / `SingleFlightRefreshTest` 文件头的说明）。
 */
class MessageGuardianTest {

    private val path = "/notifications?per_page=50&all=true"
    private val key = "notifications:$path"
    private val unauthorized = """ERROR:HTTP_401:未知错误: HTTP 401: {"message":"Bad credentials"}"""
    private val forbidden = """ERROR:HTTP_403:未知错误: HTTP 403: {"message":"Forbidden"}"""

    /** 假的外部世界：缓存 + 可编排的 GET / 续期。 */
    private class FakeIo(
        private val fresh: String? = null,
        private val stale: String? = null,
        private val responses: List<String?> = listOf("[]"),
        private val renewed: String? = "tok-new",
    ) : MessageGuardian.IO {
        val gets = java.util.Collections.synchronizedList(mutableListOf<String>())
        val puts = java.util.Collections.synchronizedList(mutableListOf<String>())
        var renewCalls = 0

        override suspend fun fresh(key: String): String? = fresh

        override suspend fun stale(key: String): String? = stale

        override suspend fun get(host: String, token: String, path: String): String? {
            gets += token
            return responses.getOrElse(gets.size - 1) { null }
        }

        override suspend fun renew(seenToken: String): String? {
            renewCalls++
            return renewed
        }

        override suspend fun put(key: String, json: String) {
            puts += json
        }
    }

    // ───────────────────────── ① 取数口径 ─────────────────────────

    @Test
    fun `消息首屏只看预加载开关_不再看计费标记`() {
        assertTrue("开关开着就取（VPN + 计费也取）", MessageGuardian.speculativeAllowed(userOptIn = true))
        assertFalse("开关关着一个请求都不发", MessageGuardian.speculativeAllowed(userOptIn = false))
    }

    @Test
    fun `窗口判定_成功占45秒_失败只退避5秒`() {
        val now = 1_000_000L
        // 从没取过 → 直接取
        assertEquals(Gate.GO, MessageGuardian.gateOf(now, lastAtMs = 0L, lastOk = false, inFlight = false))
        // 成功 45s 内不重复取；过了窗口就取
        assertEquals(
            Gate.WINDOW_SUCCESS,
            MessageGuardian.gateOf(now, lastAtMs = now - 10_000L, lastOk = true, inFlight = false),
        )
        assertEquals(
            Gate.GO,
            MessageGuardian.gateOf(now, lastAtMs = now - 45_001L, lastOk = true, inFlight = false),
        )
        // 失败只退避 5s（旧实现把失败也钉满 45s，一次抖动让首页 45 秒怎么刷都取不到）
        assertEquals(
            Gate.WINDOW_BACKOFF,
            MessageGuardian.gateOf(now, lastAtMs = now - 1_000L, lastOk = false, inFlight = false),
        )
        assertEquals(
            Gate.GO,
            MessageGuardian.gateOf(now, lastAtMs = now - 5_001L, lastOk = false, inFlight = false),
        )
        // 另一批正在取 → 不叠第二批
        assertEquals(
            Gate.IN_FLIGHT,
            MessageGuardian.gateOf(now, lastAtMs = 0L, lastOk = true, inFlight = true),
        )
    }

    @Test
    fun `只有拿到数据的结局才算可下结论`() {
        listOf(
            Source.SNAPSHOT,
            Source.FRESH_CACHE,
            Source.NETWORK,
            Source.RETRY_AFTER_RENEW,
            Source.STALE_FALLBACK,
        ).forEach { assertTrue("$it 应算拿到数据", it.authoritative) }
        listOf(
            Source.SKIPPED_SWITCH_OFF,
            Source.SKIPPED_WINDOW,
            Source.SKIPPED_INFLIGHT,
            Source.FAILED,
        ).forEach { assertFalse("$it 不算拿到数据（首页要判成「没取到」而不是空态）", it.authoritative) }
    }

    // ───────────────────────── ② 取数链路 ─────────────────────────

    @Test
    fun fresh_cache_is_used_without_any_network() = runBlocking {
        val io = FakeIo(fresh = "[]")
        val out = MessageGuardian.fetchWith(io, "github.com", "tok", path, key)
        assertEquals(Source.FRESH_CACHE, out.source)
        assertEquals("[]", out.json)
        assertTrue("缓存未过期时一次网络都不该发", io.gets.isEmpty())
    }

    @Test
    fun force_skips_fresh_cache_and_really_refetches() = runBlocking {
        val io = FakeIo(fresh = "[]", responses = listOf("[{\"id\":\"1\"}]"))
        val out = MessageGuardian.fetchWith(io, "github.com", "tok", path, key, force = true)
        assertEquals(Source.NETWORK, out.source)
        assertEquals("手动刷新必须真的回源", listOf("tok"), io.gets)
        assertEquals("回源成功要写回缓存", 1, io.puts.size)
    }

    @Test
    fun network_success_writes_cache_and_never_renews() = runBlocking {
        val io = FakeIo(responses = listOf("[{\"id\":\"1\"}]"))
        val out = MessageGuardian.fetchWith(io, "github.com", "tok", path, key)
        assertEquals(Source.NETWORK, out.source)
        assertEquals(1, io.puts.size)
        assertEquals("没撞 401 就不该动 refresh token", 0, io.renewCalls)
    }

    @Test
    fun unauthorized_renews_once_and_retries_with_the_new_token() = runBlocking {
        val io = FakeIo(responses = listOf(unauthorized, "[{\"id\":\"1\"}]"))
        val out = MessageGuardian.fetchWith(io, "github.com", "tok-old", path, key)
        assertEquals(Source.RETRY_AFTER_RENEW, out.source)
        assertEquals("只续一次", 1, io.renewCalls)
        assertEquals("第二次必须用新令牌", listOf("tok-old", "tok-new"), io.gets)
        assertEquals(1, io.puts.size)
    }

    @Test
    fun unauthorized_without_renewable_token_fails_without_retrying() = runBlocking {
        val io = FakeIo(responses = listOf(unauthorized), renewed = null)
        val out = MessageGuardian.fetchWith(io, "github.com", "tok-pat", path, key)
        assertEquals(Source.FAILED, out.source)
        assertNull(out.json)
        assertEquals("PAT 续不了：一次网络 + 零次重试", listOf("tok-pat"), io.gets)
        assertEquals("失败不写缓存", 0, io.puts.size)
        assertEquals("401 状态码要带出去（首页按它判失败）", 401, out.status)
    }

    @Test
    fun renewed_to_the_same_token_does_not_retry() = runBlocking {
        val io = FakeIo(responses = listOf(unauthorized), renewed = "tok-old")
        val out = MessageGuardian.fetchWith(io, "github.com", "tok-old", path, key)
        assertEquals(Source.FAILED, out.source)
        assertEquals("续回来的还是同一枚废令牌 → 重试只会再 401 一次", listOf("tok-old"), io.gets)
    }

    @Test
    fun retry_is_bounded_to_one_attempt() = runBlocking {
        // 续期后仍然 401（例如令牌被吊销）：只重试一次就收手，不无限打
        val io = FakeIo(responses = listOf(unauthorized, unauthorized))
        val out = MessageGuardian.fetchWith(io, "github.com", "tok-old", path, key)
        assertEquals(Source.FAILED, out.source)
        assertEquals("最多两次 GET（首发 + 一次重试）", 2, io.gets.size)
        assertEquals(1, io.renewCalls)
    }

    @Test
    fun failure_falls_back_to_stale_cache() = runBlocking {
        val io = FakeIo(stale = "[{\"id\":\"old\"}]", responses = listOf(forbidden))
        val out = MessageGuardian.fetchWith(io, "github.com", "tok", path, key)
        assertEquals(Source.STALE_FALLBACK, out.source)
        assertEquals("[{\"id\":\"old\"}]", out.json)
        assertEquals("兜底不写缓存（否则过期数据会被续命）", 0, io.puts.size)
        assertEquals("失败原因要带出去（日志里看得到为什么兜底）", 403, out.status)
    }

    @Test
    fun manual_refresh_never_serves_stale_data() = runBlocking {
        val io = FakeIo(stale = "[{\"id\":\"old\"}]", responses = listOf(forbidden))
        // 手动刷新 = force（跳过新鲜缓存）+ staleOnFailure = false（失败不兜底）：
        // 用户明确要求「真的回源」，静默给旧数据等于骗人。两者是**独立**的两个参数。
        val out = MessageGuardian.fetchWith(
            io, "github.com", "tok", path, key,
            force = true,
            staleOnFailure = false,
        )
        assertEquals("手动刷新失败就是失败，不能静默给旧数据", Source.FAILED, out.source)
        assertNull(out.json)
    }

    @Test
    fun home_retry_forces_refetch_but_still_falls_back_to_stale() = runBlocking {
        // 首页「重试」也传 force（跳过窗口 / 快照直奔回源），但**允许**兜底：
        // 首页宁可给旧数据，也不因为一次抖动把整块打进失败态。
        val io = FakeIo(fresh = "[]", stale = "[{\"id\":\"old\"}]", responses = listOf(forbidden))
        val out = MessageGuardian.fetchWith(
            io, "github.com", "tok", path, key,
            force = true,
            staleOnFailure = true,
        )
        assertEquals(Source.STALE_FALLBACK, out.source)
        assertEquals("[{\"id\":\"old\"}]", out.json)
    }

    @Test
    fun nothing_cached_and_network_down_is_a_plain_failure() = runBlocking {
        val io = FakeIo(responses = listOf(null))
        val out = MessageGuardian.fetchWith(io, "github.com", "tok", path, key)
        assertEquals(Source.FAILED, out.source)
        assertNull(out.json)
        assertNull("拿不到状态码时不要编一个", out.status)
    }

    /** 空列表也是**明确为空**（首页据此显示「都处理完了」，不是失败态）。 */
    @Test
    fun empty_list_from_network_is_authoritative() = runBlocking {
        val io = FakeIo(responses = listOf("[]"))
        val out: Fetched = MessageGuardian.fetchWith(io, "github.com", "tok", path, key)
        assertEquals(Source.NETWORK, out.source)
        assertTrue(out.source.authoritative)
        assertEquals("[]", out.json)
    }
}
