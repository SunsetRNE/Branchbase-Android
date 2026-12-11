package com.branchbase.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 信封解析的钉子（`docs/specs/github-api-ports.md` §2.1 / §2.2）。
 *
 * 引擎侧的对应测试在 `core/src/api/meta.rs`（信封序列化）；这里钉 Kotlin 侧**读**出来是什么，
 * 两边对同一份 JSON 必须给出同一个结论 —— 尤其「304 不是错误」「缺失的头不出现」这两条。
 */
class HttpMetaEnvelopeTest {

    @Test
    fun `2xx 信封带响应头且没有错误码`() {
        val r = parseHttpMetaEnvelope(
            """{"status":200,"body":"[{\"id\":\"1\"}]","headers":{"etag":"W/\"abc\"","x-ratelimit-remaining":"4999"},"code":null,"message":null}""",
        )!!
        assertEquals(200, r.status)
        assertEquals("[{\"id\":\"1\"}]", r.body)
        assertEquals("W/\"abc\"", r.header("etag"))
        assertEquals("4999", r.header("x-ratelimit-remaining"))
        assertNull(r.code)
        assertNull(r.message)
        assertTrue(r.isSuccess)
        assertFalse(r.notModified)
    }

    @Test
    fun `304 是正常结局`() {
        val r = parseHttpMetaEnvelope("""{"status":304,"body":null,"headers":{"etag":"W/\"abc\""},"code":null,"message":null}""")!!
        assertEquals(304, r.status)
        assertNull(r.body)
        assertNull(r.code)
        assertTrue(r.notModified)
        assertFalse("304 不是 2xx", r.isSuccess)
    }

    @Test
    fun `4xx 带稳定码与旧文案`() {
        val r = parseHttpMetaEnvelope(
            """{"status":404,"body":"{\"message\":\"Not Found\"}","headers":{},"code":"HTTP_404","message":"未知错误: HTTP 404: {\"message\":\"Not Found\"}"}""",
        )!!
        assertEquals(404, r.status)
        assertEquals("HTTP_404", r.code)
        assertTrue(r.message!!.startsWith("未知错误: HTTP 404"))
        assertFalse(r.isSuccess)
    }

    @Test
    fun `缺失的响应头是 null 而不是空串`() {
        val r = parseHttpMetaEnvelope("""{"status":200,"body":"{}","headers":{"etag":"W/\"x\""},"code":null,"message":null}""")!!
        assertEquals("W/\"x\"", r.header("etag"))
        assertNull(r.header("retry-after"))
        assertNull(r.header("x-oauth-scopes"))
        assertFalse(r.headers.containsKey("retry-after"))
    }

    @Test
    fun `头名大小写不敏感`() {
        val r = parseHttpMetaEnvelope("""{"status":200,"body":"{}","headers":{"X-Poll-Interval":"60"},"code":null,"message":null}""")!!
        assertEquals("60", r.header("x-poll-interval"))
        assertEquals("60", r.header("X-Poll-Interval"))
    }

    @Test
    fun `传输层失败没有状态码`() {
        val r = parseHttpMetaEnvelope("""{"status":null,"body":null,"headers":{},"code":"NETWORK","message":"HTTP 请求失败: 连接超时"}""")!!
        assertNull(r.status)
        assertNull(r.body)
        assertEquals("NETWORK", r.code)
        assertFalse(r.isSuccess)
        assertFalse(r.notModified)
    }

    @Test
    fun `不是信封或损坏都返回 null`() {
        assertNull(parseHttpMetaEnvelope(null))
        assertNull(parseHttpMetaEnvelope(""))
        assertNull(parseHttpMetaEnvelope("ERROR:HTTP_401:未知错误"))
        assertNull(parseHttpMetaEnvelope("{不是 JSON"))
        assertNull("没有 status 键的 JSON 不是信封", parseHttpMetaEnvelope("""{"body":"{}"}"""))
        assertNull(parseHttpMetaEnvelope("[1,2,3]"))
    }

    @Test
    fun `空 body 与 null body 分得清`() {
        val empty = parseHttpMetaEnvelope("""{"status":204,"body":"","headers":{},"code":null,"message":null}""")!!
        assertEquals("", empty.body)
        val none = parseHttpMetaEnvelope("""{"status":204,"body":null,"headers":{},"code":null,"message":null}""")!!
        assertNull(none.body)
    }

    @Test
    fun `旧格式折成 code 与状态码`() {
        // panic 仍由 `jni_guard_string!` 折成旧格式（不是信封）
        val panic = httpMetaOf("ERROR:INTERNAL_PANIC:index out of bounds")!!
        assertNull(panic.status)
        assertEquals("INTERNAL_PANIC", panic.code)
        assertNull(panic.body)
        assertTrue(panic.headers.isEmpty())

        val unauthorized = httpMetaOf("ERROR:HTTP_401:未知错误: HTTP 401: Bad credentials")!!
        assertEquals(401, unauthorized.status)
        assertEquals("HTTP_401", unauthorized.code)

        assertNull(httpMetaOf(null))
        assertNull(httpMetaOf("   "))
    }

    @Test
    fun `httpMetaOf 优先认信封`() {
        val r = httpMetaOf("""{"status":200,"body":"[]","headers":{},"code":null,"message":null}""")!!
        assertEquals(200, r.status)
        assertEquals("[]", r.body)
    }

    @Test
    fun `options 只带非空字段`() {
        assertEquals("{}", metaOptionsJson())
        val one = metaOptionsJson(ifNoneMatch = "W/\"a\"")
        assertTrue(one.contains("\"ifNoneMatch\":\"W/\\\"a\\\"\""))
        assertFalse(one.contains("ifModifiedSince"))
        assertFalse(one.contains("accept"))
        val all = metaOptionsJson("W/\"a\"", "Thu, 25 Oct 2012 15:16:27 GMT", "application/vnd.github+json")
        assertTrue(all.contains("ifNoneMatch"))
        assertTrue(all.contains("ifModifiedSince"))
        assertTrue(all.contains("accept"))
    }
}
