package com.branchbase.translate

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 页面桥「在途批次遇到作用域取消」（571）。
 *
 * WebView 被回收时作用域没了；在途批次若不回传，页面脚本的 `state.inflight` 就永远为真 ——
 * 那个页面之后再扫多少段都不会再翻。这里用慢引擎把「在途」造出来，再取消作用域。
 */
class TranslateBridgeTest {

    private class SlowEngine(private val wait: Long) : TranslateEngine {
        override suspend fun translate(text: String, from: String, to: String, config: TranslateConfig?): EngineResult {
            delay(wait)
            return EngineResult.Ok("译：$text")
        }
    }

    private fun translator(engine: TranslateEngine): Translator = Translator(
        engine = engine,
        cache = TranslateCache(memoryEntries = 32) { null },
        scheduler = TranslateScheduler(engine, SchedulerConfig(maxRetries = 0)) {},
        rules = { PageRules.DEFAULT },
        protectTokens = { false },
    )

    private fun bridge(scope: CoroutineScope, engine: TranslateEngine): Pair<TranslateBridge, CompletableDeferred<List<ParagraphTranslation>>> {
        val got = CompletableDeferred<List<ParagraphTranslation>>()
        val bridge = TranslateBridge(
            scope = scope,
            translator = translator(engine),
            onResult = { _, _, results -> got.complete(results) },
        )
        return bridge to got
    }

    @Test
    fun `在途批次遇到作用域取消仍然回传`() = runBlocking {
        val scope = CoroutineScope(Job())
        val (bridge, got) = bridge(scope, SlowEngine(wait = 50))
        bridge.request("r1", "zh-CN", """["hello world"]""")
        scope.cancel() // 页面被回收
        assertEquals(1, withTimeout(5_000) { got.await() }.size)
    }

    @Test
    fun `作用域已取消后到来的请求也回传`() = runBlocking {
        val scope = CoroutineScope(Job())
        val (bridge, got) = bridge(scope, SlowEngine(wait = 0))
        scope.cancel()
        bridge.request("r2", "zh-CN", """["hello world"]""")
        assertEquals(1, withTimeout(5_000) { got.await() }.size)
    }
}
