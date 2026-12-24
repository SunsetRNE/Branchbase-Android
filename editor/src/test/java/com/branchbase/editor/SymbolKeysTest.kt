package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 符号栏键位与插入算法的单测（versionCode 734）。
 *
 * 钉的是清单 §3.5 的三条：出厂三排 18 个键、成对键一次插一对、`→` 是 Tab。
 */
class SymbolKeysTest {

    private fun key(label: String): SymbolKey = SymbolKeys.DefaultKeys.first { it.label == label }

    @Test
    fun `出厂默认页是三排十八个键`() {
        assertEquals(3, SymbolKeys.DefaultRows.size)
        assertEquals(listOf(7, 7, 4), SymbolKeys.DefaultRows.map { it.size })
        assertEquals(18, SymbolKeys.DefaultKeys.size)
    }

    @Test
    fun `三排键面与清单一致`() {
        assertEquals(listOf("→", "/", "+", "-", "*", "=", "<"), SymbolKeys.DefaultRows[0].map { it.label })
        assertEquals(listOf(">", "\"", "'", ";", "|", "_", "()"), SymbolKeys.DefaultRows[1].map { it.label })
        assertEquals(listOf("\\", "[]", "{}", "..."), SymbolKeys.DefaultRows[2].map { it.label })
    }

    @Test
    fun `只有三个括号键是成对键`() {
        assertEquals(listOf("()", "[]", "{}"), SymbolKeys.DefaultKeys.filter { it.paired }.map { it.label })
    }

    @Test
    fun `Tab 键的插入内容是制表符`() {
        val tab = key("→")
        assertEquals("\t", tab.insert)
        assertFalse(tab.paired)
    }

    @Test
    fun `Tab 键按下后正文里是四个空格`() {
        // 没有选区：光标处插一个缩进单位（735：Tab 键与符号栏的 → 走同一套规矩）
        assertEquals(SymbolKeys.Result(1, 1, "    ", 5, 5), SymbolKeys.apply(key("→"), "ab", 1, 1))
    }

    @Test
    fun `Tab 键在选区跨行时给各行加一档`() {
        val text = "ab\ncd"
        val result = SymbolKeys.apply(key("→"), text, 0, text.length)
        assertEquals("    ab\n    cd", text.replaceRange(result.replaceStart, result.replaceEnd, result.replacement))
    }

    @Test
    fun `三个点插入三个点`() {
        assertEquals("...", key("...").insert)
    }

    @Test
    fun `普通键插在光标处`() {
        assertEquals(SymbolKeys.Result(1, 1, "/", 2, 2), SymbolKeys.apply(key("/"), "ab", 1, 1))
    }

    @Test
    fun `普通键替换选区`() {
        assertEquals(SymbolKeys.Result(1, 3, "/", 2, 2), SymbolKeys.apply(key("/"), "abcd", 1, 3))
    }

    @Test
    fun `普通键在文末与空文本里也能插`() {
        assertEquals(SymbolKeys.Result(2, 2, "+", 3, 3), SymbolKeys.apply(key("+"), "ab", 2, 2))
        assertEquals(SymbolKeys.Result(0, 0, "+", 1, 1), SymbolKeys.apply(key("+"), "", 0, 0))
    }

    @Test
    fun `成对键一次插一对且光标落在中间`() {
        listOf("()", "[]", "{}").forEach { label ->
            assertEquals(SymbolKeys.Result(2, 2, label, 3, 3), SymbolKeys.apply(key(label), "ab", 2, 2))
        }
    }

    @Test
    fun `成对键把选区包起来且选区留在里面`() {
        val result = SymbolKeys.apply(key("()"), "abcd", 1, 3)
        assertEquals(SymbolKeys.Result(1, 3, "(bc)", 2, 4), result)
        // 换完之后正文是 a(bc)d：选区仍盖着 bc
        val text = "abcd".replaceRange(result.replaceStart, result.replaceEnd, result.replacement)
        assertEquals("a(bc)d", text)
        assertEquals("bc", text.substring(result.selectionStart, result.selectionEnd))
    }

    @Test
    fun `选区两端颠倒或越界都先收进正文范围`() {
        assertEquals(SymbolKeys.apply(key("/"), "abcd", 1, 3), SymbolKeys.apply(key("/"), "abcd", 3, 1))
        // 光标越界：收进文末
        assertEquals(SymbolKeys.Result(2, 2, "/", 3, 3), SymbolKeys.apply(key("/"), "ab", 9, 9))
        // 选区两端一个在文末之后、一个在开头之前：就是整篇
        assertEquals(SymbolKeys.Result(0, 2, "/", 1, 1), SymbolKeys.apply(key("/"), "ab", 9, -4))
    }
}
