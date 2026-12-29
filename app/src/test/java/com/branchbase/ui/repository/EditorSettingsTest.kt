package com.branchbase.ui.repository

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编辑器设置落盘格式的钉子（versionCode 761）。
 *
 * 读坏、读到不认识的 schema、字段越界都不能崩，也不能把半份设置带进来 —— 回落默认是唯一可接受的结果。
 */
class EditorSettingsTest {

    @Test
    fun `默认值`() {
        val d = EditorSettings()
        assertEquals(12f, d.fontSize, 0f)
        assertEquals(1f, d.lineSpacing, 0f)
        assertTrue(d.showLineNumbers)
        assertEquals("缩进参考线默认不画（Branchbase 现状）", false, d.indentGuides)
        assertTrue(d.wrapWholeWords)
        assertTrue(d.symbolBar)
        assertEquals("显示空白符号默认关", false, d.showWhitespace)
        assertEquals("隐藏单个空格默认关", false, d.hideSingleSpaces)
        assertEquals("ASCII 控制字符默认不标", false, d.showAsciiControls)
        assertEquals("Unicode 特殊字符默认标", true, d.showUnicodeSpecials)
    }

    @Test
    fun `写出去再读回来一样`() {
        val s = EditorSettings(
            fontSize = 18f,
            lineSpacing = 1.5f,
            showLineNumbers = false,
            indentGuides = true,
            wrapWholeWords = false,
            symbolBar = false,
            showWhitespace = true,
            hideSingleSpaces = true,
            showAsciiControls = true,
            showUnicodeSpecials = false,
        )
        assertEquals(s, parseEditorSettings(s.toJson()))
    }

    @Test
    fun `落盘的是一段带 schema 的 JSON`() {
        val o = JSONObject(EditorSettings().toJson())
        assertEquals(EditorSettings.SCHEMA, o.getInt("schema"))
        assertEquals(12.0, o.getDouble("fontSize"), 0.0)
        assertEquals(1.0, o.getDouble("lineSpacing"), 0.0)
        assertEquals(true, o.getBoolean("showLineNumbers"))
        assertEquals(false, o.getBoolean("indentGuides"))
        assertEquals(false, o.getBoolean("showWhitespace"))
        assertEquals(false, o.getBoolean("hideSingleSpaces"))
        assertEquals(false, o.getBoolean("showAsciiControls"))
        assertEquals(true, o.getBoolean("showUnicodeSpecials"))
    }

    @Test
    fun `读不到、坏掉、不认识的 schema 都整份回落默认`() {
        val d = EditorSettings()
        assertEquals(d, parseEditorSettings(null))
        assertEquals(d, parseEditorSettings(""))
        assertEquals(d, parseEditorSettings("   "))
        assertEquals(d, parseEditorSettings("不是 JSON"))
        assertEquals(d, parseEditorSettings("[]"))
        assertEquals(d, parseEditorSettings("{}"))
        // schema 不认识：哪怕字段都在也不信
        assertEquals(d, parseEditorSettings("""{"schema":2,"fontSize":20,"symbolBar":false}"""))
    }

    @Test
    fun `字段缺失、类型不对、越界都只影响那一个字段`() {
        val d = EditorSettings()
        val s = parseEditorSettings(
            """{"schema":1,"fontSize":999,"lineSpacing":"abc","showLineNumbers":false,"symbolBar":"true"}""",
        )
        assertEquals("字体大小越界 → 默认", d.fontSize, s.fontSize, 0f)
        assertEquals("行距不是数 → 默认", d.lineSpacing, s.lineSpacing, 0f)
        assertEquals("别的字段照常读", false, s.showLineNumbers)
        assertEquals("布尔值接受字符串 true", true, s.symbolBar)
        // 边界上的值要；越界一点就不要（落盘被改坏时宁可回到默认，也别把字号放到界外）
        assertEquals(10f, parseEditorSettings("""{"schema":1,"fontSize":10}""").fontSize, 0f)
        assertEquals(24f, parseEditorSettings("""{"schema":1,"fontSize":24}""").fontSize, 0f)
        assertEquals(d.fontSize, parseEditorSettings("""{"schema":1,"fontSize":9.9}""").fontSize, 0f)
        assertEquals(2f, parseEditorSettings("""{"schema":1,"lineSpacing":2}""").lineSpacing, 0f)
        assertEquals(d.lineSpacing, parseEditorSettings("""{"schema":1,"lineSpacing":2.1}""").lineSpacing, 0f)
    }
}
