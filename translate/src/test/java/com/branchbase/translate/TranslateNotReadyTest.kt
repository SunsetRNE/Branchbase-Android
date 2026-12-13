package com.branchbase.translate

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B2：[FailKind.NOT_READY] 的调度口径（规格 §4.3）。
 *
 * 按 `AUTH` 的方式处理（停发、不累计连续失败），但状态字单独是 `model`；
 * 模型下载完成后由模型管理器调 `reset()` 恢复，不必等用户点重试。
 */
class TranslateNotReadyTest {

    private class ScriptedEngine(private val script: (Int) -> EngineResult) : TranslateEngine {
        var calls = 0
        override suspend fun translate(text: String, from: String, to: String, config: TranslateConfig?): EngineResult =
            script(calls++)
    }

    private fun scheduler(engine: TranslateEngine) =
        TranslateScheduler(engine, SchedulerConfig(maxRetries = 0, baseBackoffMs = 100)) {}

    @Test
    fun `未就绪立刻停发_不累计连续失败_状态字是 model`() = runBlocking {
        val engine = ScriptedEngine { EngineResult.Fail(FailKind.NOT_READY, "模型未下载") }
        val s = scheduler(engine)

        val first = s.call("hello", LANG_EN, LANG_ZH)
        assertTrue(first is EngineResult.Fail)
        assertEquals(FailKind.NOT_READY, (first as EngineResult.Fail).kind)
        assertEquals("model", s.state().pageStatus())
        assertTrue(s.state().notReady)
        assertFalse(s.state().usable)
        assertEquals("不累计连续失败（否则改完模型还要额外点一次重试）", 0, s.state().consecutiveFailures)
        assertFalse(s.state().paused)

        // 停发：后续请求不再碰引擎
        val second = s.call("hello", LANG_EN, LANG_ZH)
        assertEquals(FailKind.NOT_READY, (second as EngineResult.Fail).kind)
        assertEquals(1, engine.calls)
    }

    @Test
    fun `未就绪不重试`() = runBlocking {
        val delays = mutableListOf<Long>()
        val engine = ScriptedEngine { EngineResult.Fail(FailKind.NOT_READY, "模型未下载") }
        val s = TranslateScheduler(engine, SchedulerConfig(maxRetries = 3, baseBackoffMs = 100)) { delays += it }
        s.call("hello", LANG_EN, LANG_ZH)
        assertEquals("重试只会拿到同一个答案", 1, engine.calls)
        assertTrue(delays.isEmpty())
    }

    @Test
    fun `模型就绪后 reset 即可恢复`() = runBlocking {
        val engine = ScriptedEngine { i ->
            if (i == 0) EngineResult.Fail(FailKind.NOT_READY, "下载中") else EngineResult.Ok("好了")
        }
        val s = scheduler(engine)

        s.call("hello", LANG_EN, LANG_ZH)
        assertEquals("model", s.state().pageStatus())

        // 模型管理器下载完成 → reset（不必等用户点重试）
        s.reset()
        assertEquals("ok", s.state().pageStatus())
        assertEquals(EngineResult.Ok("好了"), s.call("hello", LANG_EN, LANG_ZH))
    }

    @Test
    fun `页面协议认识 model 状态并把它算作阻断态`() {
        val snap = TranslatePageSnapshot.parse("""{"on":true,"status":"model","translated":0}""")
        assertEquals(TranslatePageSnapshot.STATUS_MODEL, snap?.status)
        assertTrue(snap!!.blocked)
        assertTrue(TranslatePageSnapshot.STATUS_MODEL in TranslatePageSnapshot.BLOCKED_STATUSES)
    }

    @Test
    fun `测试翻译走调度器_按草稿配置发出去`() = runBlocking {
        val seen = mutableListOf<TranslateConfig?>()
        val engine = object : TranslateEngine {
            override suspend fun translate(text: String, from: String, to: String, config: TranslateConfig?): EngineResult {
                seen += config
                return EngineResult.Ok("你好")
            }
        }
        val t = Translator(engine = engine, cache = TranslateCache(memoryEntries = 8) { null })
        val draft = TranslateConfig(provider = "deepseek", apiKey = "sk-draft", model = "m")
        assertEquals(EngineResult.Ok("你好"), t.probe(config = draft))
        assertEquals(draft, seen.single())
        assertEquals("测试文本不进缓存", 0, t.stats().memoryCount)
    }
}
