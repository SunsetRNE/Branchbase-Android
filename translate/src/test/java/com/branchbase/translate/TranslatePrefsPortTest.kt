package com.branchbase.translate

import android.app.Application
import android.content.Context
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 设置读写走注入端口（[TranslatePrefs]）的钉子。
 *
 * 缺陷背景：模块原先自带旧首选项文件名直接读写，壳在 versionCode 417 把设置迁到
 * `ui_settings.xml` 之后每次启动都清旧键 —— 两边各认一个文件，升级后翻译设置回默认，
 * 之后的改动也在下次启动被清掉。修法是把落盘改成端口，壳接到 `ui_settings.xml`。
 * 这里钉两件事：
 * - 行为：全部 setter / getter 只经注入的端口读写（fake 端口里能看见每一个键）；
 * - 源码：模块不再为设置读写自开首选项文件。
 *
 * 两个端口都装 fake，所以不需要真的 SharedPreferences；`Context` 只当令牌用
 * （fake 实现不碰它），JVM 单测里拿 `Application()` 顶一下。
 */
class TranslatePrefsPortTest {

    private val context: Context = Application()
    private val prefs = FakePrefs()
    private val secrets = FakeSecretStore()

    @Before
    fun installFakes() {
        TranslateSettings.installPrefs(prefs)
        TranslateSettings.installSecretStore(secrets)
    }

    @Test
    fun `全部设置经注入的端口读写`() {
        TranslateSettings.setEnabled(context, true)
        TranslateSettings.setTarget(context, LANG_EN)
        TranslateSettings.setDual(context, false)
        TranslateSettings.setStyle(context, TranslateConfig.STYLE_PLAIN)
        TranslateSettings.setPersist(context, false)
        TranslateSettings.setProtect(context, false)
        TranslateSettings.setProvider(context, "  DeepSeek  ")
        TranslateSettings.setApiKey(context, "  sk-x  ")
        TranslateSettings.setModel(context, "  gpt-x  ")
        TranslateSettings.setBaseUrl(context, "  https://relay.example.com/v1/  ")
        TranslateSettings.setProtocol(context, TranslateProtocol.ANTHROPIC_MESSAGES.code)
        TranslateSettings.setThinking(context, " low ", " 2048 ")
        TranslateSettings.setMatchPolicy(context, PageRules.MATCH_POLICY_WHOLE)

        val c = TranslateSettings.read(context)
        assertTrue(c.enabled)
        assertEquals(LANG_EN, c.target)
        assertFalse(c.dual)
        assertEquals(TranslateConfig.STYLE_PLAIN, c.style)
        assertFalse(c.persist)
        assertFalse(c.protect)
        assertEquals("deepseek", c.provider)
        assertEquals("sk-x", c.apiKey)
        assertEquals("gpt-x", c.model)
        assertEquals("https://relay.example.com/v1", c.baseUrl)
        assertEquals(TranslateProtocol.ANTHROPIC_MESSAGES.code, c.protocol)
        assertEquals(TranslateThinking.LOW.code, c.thinking)
        assertEquals("2048", c.thinkingCustom)
        assertEquals(PageRules.MATCH_POLICY_WHOLE, c.matchPolicy)

        // 写进去的 13 个设置键都在端口里（没有落到别处）；API Key 走密文库端口
        assertEquals(
            setOf(
                "translate.enabled", "translate.target", "translate.dual", "translate.style",
                "translate.persist", "translate.protect", "translate.provider",
                "translate.deepseek.model", "translate.deepseek.baseUrl", "translate.deepseek.protocol",
                "translate.thinking.level", "translate.thinking.custom", "translate.matchPolicy",
            ),
            prefs.values.keys,
        )
        assertEquals("sk-x", secrets.value)
    }

    @Test
    fun `恢复默认只清本功能的键`() {
        prefs.values["theme.dark"] = true
        TranslateSettings.setEnabled(context, true)
        TranslateSettings.setThinking(context, "low", "")
        TranslateSettings.setModels(context, "scope", listOf("a"))
        TranslateSettings.setThinkingSupport(context, "scope", true)
        TranslateSettings.setApiKey(context, "sk-x")

        TranslateSettings.reset(context)

        assertEquals(TranslateConfig.DEFAULT, TranslateSettings.read(context))
        assertEquals("别的设置不动", setOf("theme.dark"), prefs.values.keys)
        assertNull("API Key 走密文库端口，一并清掉", secrets.value)
    }

    @Test
    fun `模型列表与探测结论按_scope_读写`() {
        val a = TranslateSettings.modelsScope(TranslateProtocol.OPENAI_CHAT, "https://api.openai.com/v1")
        val b = TranslateSettings.modelsScope(TranslateProtocol.ANTHROPIC_MESSAGES, "https://api.anthropic.com")
        TranslateSettings.setModels(context, a, listOf(" gpt-x ", "", "gpt-x", "gpt-y"))
        TranslateSettings.setModels(context, b, listOf("claude-x"))

        assertEquals(listOf("gpt-x", "gpt-y"), TranslateSettings.readModels(context, a))
        assertEquals(listOf("claude-x"), TranslateSettings.readModels(context, b))
        assertEquals(emptyList<String>(), TranslateSettings.readModels(context, "没见过的 scope"))

        val t = TranslateSettings.thinkingScope(TranslateProtocol.OPENAI_CHAT, "https://api.openai.com/v1", "gpt-x")
        assertNull("没测过 = null", TranslateSettings.readThinkingSupport(context, t))
        TranslateSettings.setThinkingSupport(context, t, false)
        assertEquals(false, TranslateSettings.readThinkingSupport(context, t))
        assertNull(TranslateSettings.readThinkingSupport(context, "别的 scope"))
    }

    @Test
    fun `模块不再为设置自开首选项文件`() {
        val src = File("src/main/java/com/branchbase/translate/TranslateConfig.kt").readText()
        assertFalse("设置读写不得再走模块自带的首选项文件", src.contains("getSharedPreferences(PREFS"))
        assertFalse(src.contains("""PREFS = "branchbase""""))
        assertTrue("设置读写必须经注入的端口", src.contains("TranslatePrefs"))
    }
}

private class FakePrefs : TranslatePrefs {
    val values = linkedMapOf<String, Any>()

    override fun getBoolean(context: Context, key: String, default: Boolean): Boolean =
        values[key] as? Boolean ?: default

    override fun getString(context: Context, key: String, default: String?): String? =
        values[key] as? String ?: default

    override fun edit(context: Context): TranslatePrefs.Editor = Editor()

    inner class Editor : TranslatePrefs.Editor {
        private val pending = linkedMapOf<String, Any?>()
        override fun putBoolean(key: String, value: Boolean): TranslatePrefs.Editor = apply { pending[key] = value }
        override fun putString(key: String, value: String): TranslatePrefs.Editor = apply { pending[key] = value }
        override fun remove(key: String): TranslatePrefs.Editor = apply { pending[key] = null }
        override fun apply() {
            pending.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
        }
    }
}

private class FakeSecretStore : TranslateSecretStore {
    var value: String? = null
    override fun read(context: Context): String? = value
    override fun write(context: Context, key: String) {
        value = key
    }

    override fun clear(context: Context) {
        value = null
    }
}
