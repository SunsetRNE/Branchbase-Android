package com.branchbase.messages.security

import com.branchbase.messages.CacheEntry
import com.branchbase.messages.Conditional
import com.branchbase.messages.HttpResult
import com.branchbase.messages.MessageCache
import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageHttp
import com.branchbase.messages.MessageSession
import com.branchbase.messages.source.ReadPolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 安全告警取数的钉子（M4：从 `SecurityAlertScreen.kt` 的取数段搬进模块）。
 *
 * 守的是搬动时最容易丢的三件事：
 * 1. **两步的口径** —— 先直出缓存（含过期）、再回源；未过期时零请求；回源失败**不覆盖**旧缓存；
 * 2. **键不动** —— `profile:<login>:security:<path>` 由调用方给，模块只按这个键读写；
 * 3. **401 自愈与日志** —— 这一路以前直连引擎，撞 401 就静默回退骨架；现在与主列表同一份续期重试，每轮记一行。
 *
 * ⚠️ 用 `runBlocking` 的用例一律 ASCII 方法名（中文名 + lambda 在本机会写出含中文的 class 文件）。
 */
class SecurityAlertSourceTest {

    private val path = "/repos/o/r/dependabot/alerts/1"
    private val key = "profile:me:security:$path"
    private val body = """{"security_advisory":{"severity":"high","summary":"s"},
        "dependency":{"package":{"name":"lodash"}},"published_at":"2026-09-11T00:00:00Z"}"""

    private class World(
        private val fresh: String? = null,
        private val stale: String? = null,
        private val responses: List<HttpResult> = listOf(HttpResult(200, "{\"ok\":true}")),
        private val renewed: String? = "tok-new",
        override val host: String = "github.com",
        override var token: String = "tok",
        var now: Long = 1_000L,
    ) : MessageHttp, MessageCache, MessageSession, MessageEnv {

        val gets = mutableListOf<String>()
        val puts = mutableListOf<Pair<String, String>>()
        val logs = mutableListOf<String>()
        var renewCalls = 0

        fun source(): SecurityAlertSource = SecurityAlertSource(
            this, this, this, this,
            policy = ReadPolicy(this, this, this).apply { sleep = {}; jitter = { 0L } },
        )

        override suspend fun get(path: String, conditional: Conditional): HttpResult {
            gets += token
            return responses.getOrElse(gets.size - 1) { HttpResult(status = null, body = null) }
        }

        override suspend fun graphQl(query: String): HttpResult = HttpResult(200, "{}")

        override suspend fun fresh(key: String): CacheEntry? = fresh?.let { CacheEntry(it, storedAtMs = now) }

        override suspend fun stale(key: String): CacheEntry? = stale?.let { CacheEntry(it, storedAtMs = now) }

        override suspend fun put(key: String, entry: CacheEntry) {
            puts += key to entry.body
        }

        override suspend fun touch(key: String, nowMs: Long) = Unit

        override suspend fun delete(key: String) = Unit

        override val accountKey: String = "acc-1"

        override suspend fun renew(seenToken: String): String? {
            renewCalls++
            if (renewed != null) token = renewed
            return renewed
        }

        override suspend fun scopes(): String? = null

        override fun nowMs(): Long = now

        override fun prefetchEnabled(): Boolean = true

        override fun log(line: String) {
            logs += line
        }
    }

    @Test
    fun cached_shows_the_stale_entry_without_any_request() = runBlocking {
        val io = World(stale = body)
        val detail = io.source().cached(key)
        assertEquals("high", detail?.severity)
        assertEquals("lodash", detail?.dependency)
        assertEquals("2026-09-11T00:00:00Z", detail?.publishedAt)
        assertTrue("直出缓存不该发请求", io.gets.isEmpty())
    }

    @Test
    fun cached_without_an_entry_is_null() = runBlocking {
        assertNull(World().source().cached(key))
    }

    @Test
    fun refresh_uses_the_fresh_entry_without_any_request() = runBlocking {
        val io = World(fresh = body)
        val detail = io.source().refresh(path, key)
        assertEquals("high", detail?.severity)
        assertTrue("未过期时零请求", io.gets.isEmpty())
        assertTrue("未过期时不重写缓存", io.puts.isEmpty())
        assertEquals(1, io.logs.size)
    }

    @Test
    fun refresh_fetches_writes_back_and_logs_one_line() = runBlocking {
        val io = World(responses = listOf(HttpResult(200, body)))
        val detail = io.source().refresh(path, key)
        assertEquals("high", detail?.severity)
        assertEquals(listOf("tok"), io.gets)
        assertEquals("回源成功要写回调用方给的键", listOf(key to body), io.puts)
        assertTrue(io.logs.single().startsWith("安全告警 ▸ $path ▸ 回源成功"))
    }

    @Test
    fun refresh_renews_once_on_401_and_retries_with_the_new_token() = runBlocking {
        val io = World(
            responses = listOf(HttpResult(status = 401, body = null), HttpResult(200, body)),
            token = "tok-old",
        )
        val detail = io.source().refresh(path, key)
        assertEquals("high", detail?.severity)
        assertEquals("只续一次", 1, io.renewCalls)
        assertEquals("第二次必须用新令牌", listOf("tok-old", "tok-new"), io.gets)
        assertEquals(1, io.puts.size)
        assertTrue(io.logs.single().contains("401 → 单飞续期 → 重试成功"))
    }

    @Test
    fun refresh_failure_keeps_the_old_cache_and_returns_null() = runBlocking {
        val io = World(stale = body, responses = listOf(HttpResult(status = 403, body = null)))
        assertNull(io.source().refresh(path, key))
        assertTrue("失败不写缓存（否则旧数据会被覆盖 / 续命）", io.puts.isEmpty())
        assertTrue("失败原因要带出去", io.logs.single().contains("HTTP 403"))
    }

    @Test
    fun blank_credentials_never_send_a_request_and_log_one_line() = runBlocking {
        val io = World(token = "")
        assertNull(io.source().refresh(path, key))
        assertTrue(io.gets.isEmpty())
        assertTrue(io.logs.single().contains("凭据不全"))
        assertTrue("日志里不许出现令牌本身", io.logs.none { it.contains("tok") })
    }
}
