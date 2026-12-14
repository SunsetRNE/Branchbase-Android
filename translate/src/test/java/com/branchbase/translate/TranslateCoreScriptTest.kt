package com.branchbase.translate

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页面核心脚本（`01-core.js`）与语言模型的**跨语言钉子**。
 *
 * 模块里没有 JS 运行时，所以这里钉源码里的那张表：页面脚本的「哪些目标语言有自己的文字」
 * 必须与 Kotlin 的 [TranslateLang] 逐项一致 —— 两边对不上的坏法是「页面筛掉了原生其实想翻的段落」，
 * 页面上看不出任何报错。
 */
class TranslateCoreScriptTest {

    private fun coreScript(): String {
        val file = File("src/main/assets/translate/01-core.js")
        assertTrue(
            "找不到页面脚本：${file.absolutePath}（单测工作目录应为 translate 模块根）",
            file.exists(),
        )
        return file.readText()
    }

    @Test
    fun `页面脚本的目标文字表与语言模型一致`() {
        val js = coreScript()
        val table = Regex("""var TARGET_SCRIPT = \{([^}]*)\};""").find(js)
        assertTrue("01-core.js 里找不到 TARGET_SCRIPT 表", table != null)
        val keys = Regex("""['"]?([A-Za-z-]+)['"]?\s*:""").findAll(table!!.groupValues[1]).map { it.groupValues[1] }.toSet()
        val expected = TranslateLang.entries
            .filter { it.detectsSource && it.script != LangScript.NONE }
            .map { it.code }
            .toSet()
        assertEquals("页面脚本与 TranslateLang 的「有自己文字的目标语言」对不上", expected, keys)
    }

    @Test
    fun `中英两向仍走原判定`() {
        val js = coreScript()
        assertTrue(
            "zh-CN / en 必须仍走 2026-11 起的原判定（'legacy'），否则已有用户的判定结果会变",
            js.contains("if (to === 'zh-CN' || to === 'en') return 'legacy';"),
        )
    }
}
