package com.branchbase.messages

import com.branchbase.messages.source.MessageSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 端口数据类的模块侧钉子（M2 骨架起）。
 *
 * 钉**端口自己的口径**：304 是正常结局、缺失的头是 `null` 而不是空串 / 0、无条件请求与空头是单例默认值，
 * 以及装配点原样持有注入的端口（M3 起多一个搜索取数端口 `MessageSearch`）。
 */
class MessagePortsTest {

    @Test
    fun `304 是正常结局，其余都不是`() {
        assertTrue(HttpResult(status = 304, body = null).notModified)
        assertFalse(HttpResult(status = 200, body = "[]").notModified)
        assertFalse(HttpResult(status = null, body = null).notModified)
    }

    @Test
    fun `没带响应头时十个字段全是 null`() {
        val h = HttpResult(status = 200, body = "[]").headers
        assertSame(HttpHeaders.EMPTY, h)
        assertNull(h.etag)
        assertNull(h.lastModified)
        assertNull(h.retryAfterSec)
        assertNull(h.rateLimit)
        assertNull(h.rateRemaining)
        assertNull(h.rateResetEpochSec)
        assertNull(h.rateResource)
        assertNull(h.pollIntervalSec)
        assertNull(h.scopes)
        assertNull(h.requestId)
    }

    @Test
    fun `无条件请求与空头是默认值`() {
        assertEquals(Conditional(), Conditional.NONE)
        assertNull(Conditional.NONE.ifNoneMatch)
        assertNull(Conditional.NONE.ifModifiedSince)
        assertEquals(HttpHeaders(), HttpHeaders.EMPTY)
    }

    @Test
    fun `MessageSources 原样持有六个端口`() {
        val http = FakeHttp()
        val writes = FakeWrites()
        val cache = FakeCache()
        val session = FakeSession()
        val prefs = FakePrefs()
        val env = FakeEnv()
        val search = FakeSearch()
        val sources = MessageSources(http, writes, cache, session, prefs, env, search)

        assertSame(http, sources.http)
        assertSame(writes, sources.writes)
        assertSame(cache, sources.cache)
        assertSame(session, sources.session)
        assertSame(prefs, sources.prefs)
        assertSame(env, sources.env)
        assertSame(search, sources.search)
    }

    // ── 假实现（只为钉「装配点没有偷偷加工端口」）────────────────────────────

    private class FakeHttp : MessageHttp {
        override suspend fun get(path: String, conditional: Conditional) = HttpResult(200, "[]")
        override suspend fun graphQl(query: String) = HttpResult(200, "{}")
    }

    private class FakeWrites : MessageRemoteWrites {
        override suspend fun markRead(threadIds: List<String>) = true
        override suspend fun markDone(threadIds: List<String>) = true
        override suspend fun mute(threadIds: List<String>) = true
        override suspend fun markAllRead() = true
    }

    private class FakeCache : MessageCache {
        override suspend fun fresh(key: String): CacheEntry? = null
        override suspend fun stale(key: String): CacheEntry? = null
        override suspend fun put(key: String, entry: CacheEntry) = Unit
        override suspend fun touch(key: String, nowMs: Long) = Unit
        override suspend fun delete(key: String) = Unit
    }

    private class FakeSession : MessageSession {
        override val accountKey = "acc-1"
        override val host = "github.com"
        override val token = "t"
        override suspend fun renew(seenToken: String): String? = null
        override suspend fun scopes(): String? = null
    }

    private class FakeSearch : MessageSearch {
        override suspend fun search(query: String) = HttpResult(200, """{"total_count":0,"items":[]}""")
    }

    private class FakePrefs : MessagePrefs {
        override fun getString(key: String): String? = null
        override fun getStringSet(key: String): Set<String>? = null
        override fun putString(key: String, value: String?) = Unit
    }

    private class FakeEnv : MessageEnv {
        override fun nowMs() = 0L
        override fun prefetchEnabled() = true
        override fun log(line: String) = Unit
    }
}
