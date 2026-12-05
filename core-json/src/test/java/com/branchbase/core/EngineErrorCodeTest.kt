package com.branchbase.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 认码 / 状态码的模块侧钉子（versionCode 445）。
 *
 * `:app` 的 `EngineErrorTest` 钉的是「码 → 资源 ID 与参数」（壳那一半）；这里钉**认码本身**
 * （`:core-json` 那一半，无资源、无 `Context`）：新码 / 旧文案双读、未知码原样透出、
 * 状态码只解析一处。两者一起保证搬模块前后行为一致。
 */
class EngineErrorCodeTest {

    @Test
    fun `没有错误与空错误是两件事`() {
        assertNull("null = 没有错误", parseEngineErrorCode(null))
        assertNull("空串 = 没有错误", parseEngineErrorCode("   "))
        assertNull("只有前缀也不算错误", parseEngineErrorCode("ERROR:"))
    }

    @Test
    fun `稳定码解析出码_详情与状态码`() {
        val c = parseEngineErrorCode("""ERROR:HTTP_404:{"message":"Not Found"}""") as EngineErrorCode.Coded
        assertEquals("HTTP_404", c.code)
        assertEquals(404, c.status)
        assertEquals("""{"message":"Not Found"}""", c.detail)
    }

    @Test
    fun `没有 ERROR 前缀也能认`() {
        val c = parseEngineErrorCode("HTTP_429: {\"message\":\"API rate limit exceeded\"}") as EngineErrorCode.Coded
        assertEquals("HTTP_429", c.code)
        assertEquals(429, c.status)
    }

    @Test
    fun `旧文案里的状态码同样能认_迁移期双读`() {
        val notFound = parseEngineErrorCode("ERROR:未知错误: HTTP 404 Not Found") as EngineErrorCode.Coded
        assertEquals("HTTP_404", notFound.code)
        assertEquals(404, notFound.status)
        val unauthorized = parseEngineErrorCode("未知错误: HTTP 401 Unauthorized: {}") as EngineErrorCode.Coded
        assertEquals("HTTP_401", unauthorized.code)
        assertEquals(401, unauthorized.status)
    }

    @Test
    fun `引擎不可用两种写法都认`() {
        val legacy = parseEngineErrorCode("引擎不可用") as EngineErrorCode.Coded
        assertEquals(EngineCodes.ENGINE_UNAVAILABLE, legacy.code)
        assertNull("不是 HTTP 错误", legacy.status)
        val coded = parseEngineErrorCode("ERROR:ENGINE_UNAVAILABLE") as EngineErrorCode.Coded
        assertEquals(EngineCodes.ENGINE_UNAVAILABLE, coded.code)
    }

    @Test
    fun `没见过的码原样透出_不猜`() {
        val raw = parseEngineErrorCode("ERROR:SOMETHING_NEW:不是 git 仓库") as EngineErrorCode.Raw
        assertTrue(raw.text.contains("SOMETHING_NEW"))
        assertTrue(raw.text.contains("不是 git 仓库"))
        assertNull(raw.code)
    }

    @Test
    fun `应用自己的说明句不会被当成引擎错误`() {
        // `repoAccessHint` 的说明句以「HTTP 404」开头但是全角冒号；正文中间的状态码同样不认
        val hint = "HTTP 404：GitHub 对无权限的私有仓库也返回 404 —— 可能是私有仓库"
        assertTrue(parseEngineErrorCode(hint) is EngineErrorCode.Raw)
        assertNull(engineErrorStatus(hint))
        assertNull(engineErrorStatus("拉取失败：第 2 页返回 HTTP 404"))
    }

    @Test
    fun `状态码提取兼容新码与旧文案`() {
        assertEquals(404, engineErrorStatus("ERROR:HTTP_404: Not Found"))
        assertEquals(403, engineErrorStatus("未知错误: HTTP 403 Forbidden: {}"))
        assertNull("不是 HTTP 错误", engineErrorStatus("引擎不可用"))
        assertNull(engineErrorStatus(null))
        assertNull("git 层的码没有状态码", engineErrorStatus("ERROR:NFF:nff: 推送被拒"))
    }

    @Test
    fun `已知码全集都认得出来`() {
        // 壳里的资源表（`:app` 的 CODE_TABLE）必须逐码覆盖这张集合；这里钉「认码一侧不漏」
        EngineCodes.known.forEach { code ->
            val c = parseEngineErrorCode("ERROR:$code:旧文案原文")
            assertTrue("已知码 $code 没被认出来（成了 Raw）", c is EngineErrorCode.Coded)
            assertEquals(code, (c as EngineErrorCode.Coded).code)
        }
    }
}
