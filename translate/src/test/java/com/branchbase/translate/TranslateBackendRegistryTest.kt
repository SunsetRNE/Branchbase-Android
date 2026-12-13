package com.branchbase.translate

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B2：后端注册表与路由（规格 `docs/specs/local-translation-editions-design.md` §4.1 / §4.2）。
 *
 * 钉住三条：
 * 1. **未知码回落 MyMemory**（覆盖安装换 edition 后，旧设置里的 `onnx` / `mlkit` 必须安静降级）；
 * 2. **本地码只进本地后端**（绝不交给网络后端的引擎 —— 那道 Rust `Provider::from_code` 对未知码
 *    会回落 MyMemory 并真的发网络）；
 * 3. **探测经路由**（设置页「测试翻译」按草稿配置选后端，本地后端也测得到）。
 */
class TranslateBackendRegistryTest {

    private class FakeBackend(
        override val code: String,
        override val kind: BackendKind,
        override val requiresKey: Boolean = false,
        override val requiresModel: Boolean = false,
        override val label: TranslateTextKey = TranslateTextKey.PROVIDER_MYMEMORY_LABEL,
        override val desc: TranslateTextKey = TranslateTextKey.PROVIDER_MYMEMORY_DESC,
    ) : TranslateBackend {
        val texts = mutableListOf<String>()
        val configs = mutableListOf<TranslateConfig?>()
        var probes = 0
        var strict = false

        override val engine: TranslateEngine = object : TranslateEngine {
            override suspend fun translate(
                text: String,
                from: String,
                to: String,
                config: TranslateConfig?,
            ): EngineResult {
                texts += text
                configs += config
                return EngineResult.Ok("[$code]$text")
            }

            override suspend fun probe(
                text: String,
                from: String,
                to: String,
                config: TranslateConfig,
                strictThinking: Boolean,
            ): EngineResult {
                probes++
                strict = strictThinking
                texts += text
                return EngineResult.Ok("[$code]$text")
            }
        }
    }

    private val mymemory = FakeBackend("mymemory", BackendKind.NETWORK)
    private val external = FakeBackend(
        "deepseek",
        BackendKind.NETWORK,
        requiresKey = true,
        requiresModel = true,
        label = TranslateTextKey.PROVIDER_EXTERNAL_LABEL,
        desc = TranslateTextKey.PROVIDER_EXTERNAL_DESC,
    )
    private val onnx = FakeBackend("onnx", BackendKind.LOCAL)
    private val registry = listOf(mymemory, external, onnx)

    @Test
    fun `按码取后端_大小写与空格不影响`() {
        assertSame(external, TranslateBackends.resolve(registry, "deepseek"))
        assertSame(external, TranslateBackends.resolve(registry, "  DeepSeek "))
        assertSame(onnx, TranslateBackends.resolve(registry, "onnx"))
    }

    @Test
    fun `未知码回落 MyMemory_不卡死`() {
        // 标准版里没有 onnx：覆盖安装回来后旧设置必须安静降级
        assertSame(mymemory, TranslateBackends.resolve(listOf(mymemory, external), "onnx"))
        assertSame(mymemory, TranslateBackends.resolve(registry, "mlkit"))
        assertSame(mymemory, TranslateBackends.resolve(registry, null))
        assertSame(mymemory, TranslateBackends.resolve(registry, ""))
    }

    @Test
    fun `没有 MyMemory 时回落到第一个网络后端_再没有才取第一个`() {
        val onlyExternal = listOf(external, onnx)
        assertSame(external, TranslateBackends.resolve(onlyExternal, "天知道"))
        val onlyLocal = listOf(onnx)
        assertSame(onnx, TranslateBackends.resolve(onlyLocal, "天知道"))
    }

    @Test
    fun `空注册表返回 null`() {
        assertNull(TranslateBackends.resolve(emptyList(), "mymemory"))
    }

    @Test
    fun `本地码只进本地后端_网络后端一次都不被调用`() = runBlocking {
        val engine = RoutingTranslateEngine(registry) { TranslateConfig(provider = "onnx") }
        val r = engine.translate("hello", LANG_EN, LANG_ZH)
        assertEquals(EngineResult.Ok("[onnx]hello"), r)
        assertEquals(listOf("hello"), onnx.texts)
        assertTrue("网络后端不该被碰", mymemory.texts.isEmpty() && external.texts.isEmpty())
    }

    @Test
    fun `未知码交给 MyMemory_并带上当前配置`() = runBlocking {
        val engine = RoutingTranslateEngine(registry) { TranslateConfig(provider = "mlkit", model = "m") }
        val r = engine.translate("hello", LANG_EN, LANG_ZH)
        assertEquals(EngineResult.Ok("[mymemory]hello"), r)
        assertEquals("mlkit", mymemory.configs.single()?.provider)
        assertTrue(onnx.texts.isEmpty())
    }

    @Test
    fun `探测按草稿配置选后端_并把严格模式传下去`() = runBlocking {
        val engine = RoutingTranslateEngine(registry) { TranslateConfig() }
        val draft = TranslateConfig(provider = "onnx")
        val r = engine.probe("Hello", LANG_EN, LANG_ZH, draft, strictThinking = true)
        assertEquals(EngineResult.Ok("[onnx]Hello"), r)
        assertEquals(1, onnx.probes)
        assertTrue(onnx.strict)
        assertTrue(mymemory.texts.isEmpty())
    }

    @Test
    fun `空注册表的路由安静失败`() = runBlocking {
        val engine = RoutingTranslateEngine(emptyList()) { TranslateConfig() }
        val r = engine.translate("hello", LANG_EN, LANG_ZH)
        assertTrue(r is EngineResult.Fail)
        assertFalse((r as EngineResult.Fail).message.isBlank())
    }

    @Test
    fun `网络后端的缓存变体与 B2 之前逐字相同`() {
        // 键空间不变 = 标准版升级后整库译文不失效
        val cfg = TranslateConfig(provider = "deepseek", model = "gpt-4o-mini", baseUrl = "https://x")
        assertEquals(cfg.cacheVariant(), external.cacheVariant(cfg))
        assertEquals("deepseek|${cfg.protocol}|gpt-4o-mini|https://x|${cfg.thinking}:", cfg.cacheVariant())
    }
}
