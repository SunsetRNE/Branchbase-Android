package com.branchbase.ui.repository

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「哪些功能上工具弹窗」落盘格式的钉子（versionCode 836）。
 *
 * 读坏、读到不认识的 schema、字段类型不对都不能崩，也不能把半份带进来 —— 回落默认是唯一可接受的结果。
 */
class EditorToolMenuStoreTest {

    @Test
    fun `出厂默认`() {
        val defaults = ToolMenuFunction.defaults()
        assertEquals("每个功能都有一项", ToolMenuFunction.entries.size, defaults.size)
        assertTrue("行操作默认上弹窗", defaults.getValue(ToolMenuFunction.COPY_LINE))
        assertTrue("替换行默认上弹窗", defaults.getValue(ToolMenuFunction.REPLACE_LINE))
        assertTrue("条件项默认上弹窗", defaults.getValue(ToolMenuFunction.TOGGLE_COMMENT))
        assertFalse("搜索默认不上", defaults.getValue(ToolMenuFunction.SEARCH))
        assertFalse("转到指定行默认不上", defaults.getValue(ToolMenuFunction.GO_TO_LINE))
    }

    @Test
    fun `写出去再读回来一样`() {
        val onMenu = ToolMenuFunction.entries.associateWith { it != ToolMenuFunction.COPY_LINE }
        assertEquals(onMenu, parseToolMenu(onMenu.toToolMenuJson()))
    }

    @Test
    fun `落盘的是一段带 schema 的 JSON`() {
        val root = JSONObject(ToolMenuFunction.defaults().toToolMenuJson())
        assertEquals(1, root.getInt("schema"))
        assertTrue(root.getJSONObject("onMenu").getBoolean("line.copy"))
        assertFalse(root.getJSONObject("onMenu").getBoolean("action.search"))
    }

    @Test
    fun `读不到、坏掉、不认识的 schema 都整份回落默认`() {
        val defaults = ToolMenuFunction.defaults()
        assertEquals(defaults, parseToolMenu(null))
        assertEquals(defaults, parseToolMenu(""))
        assertEquals(defaults, parseToolMenu("   "))
        assertEquals(defaults, parseToolMenu("不是 JSON"))
        assertEquals(defaults, parseToolMenu("[]"))
        assertEquals(defaults, parseToolMenu("{}"))
        assertEquals(defaults, parseToolMenu("""{"schema":1}"""))
        // schema 不认识：哪怕字段都在也不信
        assertEquals(defaults, parseToolMenu("""{"schema":2,"onMenu":{"line.copy":false}}"""))
    }

    @Test
    fun `单个功能缺失或类型不对只影响那一个`() {
        val parsed = parseToolMenu("""{"schema":1,"onMenu":{"line.copy":false,"line.cut":"true","line.delete":3}}""")
        assertFalse("关掉的照常读", parsed.getValue(ToolMenuFunction.COPY_LINE))
        assertTrue("布尔值接受字符串 true", parsed.getValue(ToolMenuFunction.CUT_LINE))
        assertTrue("类型不对 → 默认", parsed.getValue(ToolMenuFunction.DELETE_LINE))
        assertTrue("没提到的照常", parsed.getValue(ToolMenuFunction.INDENT))
    }

    @Test
    fun `认不出的 id 丢掉`() {
        val parsed = parseToolMenu("""{"schema":1,"onMenu":{"line.copy":false,"no.such.function":true}}""")
        assertEquals(ToolMenuFunction.entries.size, parsed.size)
        assertFalse(parsed.getValue(ToolMenuFunction.COPY_LINE))
    }
}
