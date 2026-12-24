package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 自动缩进与 Tab 的单测（versionCode 735）。
 *
 * 钉的是清单 §3.7 的三项：自动缩进开（回车沿用上一行的缩进）、不用制表符缩进（Tab 插四个空格）、制表符大小 4。
 */
class EditorIndentTest {

    /** 按结果换一遍正文（与视图里 `Editable.replace` 同一套语义）。 */
    private fun applied(text: String, result: SymbolKeys.Result): String =
        text.replaceRange(result.replaceStart, result.replaceEnd, result.replacement)

    // ───────────────────── 回车后要补的缩进 ─────────────────────

    @Test
    fun `回车后沿用这一行行首的缩进`() {
        assertEquals("    ", EditorIndent.leadingIndent("    foo", 7))
        assertEquals("    ", EditorIndent.leadingIndent("    foo", 5))
        assertEquals("  ", EditorIndent.leadingIndent("  foo", 5))
        assertEquals("\t", EditorIndent.leadingIndent("\tfoo", 4))
        assertEquals("  \t ", EditorIndent.leadingIndent("  \t x", 6))
        assertEquals("  \t ", EditorIndent.leadingIndent("  \t x", 5))
    }

    @Test
    fun `这一行没有缩进就不补`() {
        assertEquals("", EditorIndent.leadingIndent("foo", 3))
        assertEquals("", EditorIndent.leadingIndent("", 0))
    }

    @Test
    fun `回车处之前只有空白时不补`() {
        // 光标停在行首空白里、或这一行本来就是空的：不给新行留一串尾随空白
        assertEquals("", EditorIndent.leadingIndent("    ", 4))
        assertEquals("", EditorIndent.leadingIndent("    foo", 3))
        assertEquals("", EditorIndent.leadingIndent("\t ", 2))
        assertEquals("", EditorIndent.leadingIndent("  foo\n    ", 10))
    }

    @Test
    fun `只看光标所在的那一行`() {
        // 第二行没有缩进：不受第一行影响
        assertEquals("", EditorIndent.leadingIndent("    a\nb", 7))
        // 第二行有自己的缩进
        assertEquals("        ", EditorIndent.leadingIndent("    a\n        b", 15))
    }

    @Test
    fun `位置越界时按正文长度算`() {
        assertEquals("    ", EditorIndent.leadingIndent("    foo", 99))
        assertEquals("", EditorIndent.leadingIndent("ab\ncd", -3))
    }

    // ───────────────────── Tab / Shift+Tab ─────────────────────

    @Test
    fun `缩进单位是四个空格`() {
        assertEquals("    ", EditorIndent.INDENT)
        assertEquals(LineOps.INDENT, EditorIndent.INDENT)
    }

    @Test
    fun `Tab 在光标处插四个空格`() {
        assertEquals(SymbolKeys.Result(1, 1, "    ", 5, 5), EditorIndent.tab("ab", 1, 1, outdent = false))
        assertEquals(SymbolKeys.Result(0, 0, "    ", 4, 4), EditorIndent.tab("", 0, 0, outdent = false))
    }

    @Test
    fun `选区在一行之内时 Tab 替换选区`() {
        assertEquals(SymbolKeys.Result(1, 3, "    ", 5, 5), EditorIndent.tab("abcd", 1, 3, outdent = false))
    }

    @Test
    fun `选区跨行时 Tab 给各行加一档并挪动选区`() {
        val text = "ab\ncd"
        val result = EditorIndent.tab(text, 0, text.length, outdent = false)
        assertEquals("    ab\n    cd", applied(text, result))
        // 整篇选中时选区仍盖住整篇（与行操作的「增加缩进」同一套算法、同一口径）
        assertEquals(0, result.selectionStart)
        assertEquals(13, result.selectionEnd)
        assertEquals(LineOps.apply(LineOp.INDENT, text, 0, text.length).replacement, result.replacement)
        // 从第一行中间选到第二行中间：选区跟着各自那一行的缩进往后挪
        val partial = EditorIndent.tab(text, 1, 4, outdent = false)
        assertEquals("b\n    c", applied(text, partial).substring(partial.selectionStart, partial.selectionEnd))
    }

    @Test
    fun `Shift+Tab 减当前行一档`() {
        val text = "    ab"
        val result = EditorIndent.tab(text, 6, 6, outdent = true)
        assertEquals("ab", applied(text, result))
        assertEquals(2, result.selectionStart)
        assertEquals(2, result.selectionEnd)
    }

    @Test
    fun `Shift+Tab 跨行时各行减一档`() {
        val text = "    ab\n\tcd"
        val result = EditorIndent.tab(text, 0, text.length, outdent = true)
        // 四个空格去掉四个；制表符去掉一个
        assertEquals("ab\ncd", applied(text, result))
    }

    @Test
    fun `没有可减的缩进时原样返回`() {
        val text = "ab"
        val result = EditorIndent.tab(text, 1, 1, outdent = true)
        assertEquals(text, applied(text, result))
    }

    @Test
    fun `选区两端颠倒或越界都先收进正文范围`() {
        assertEquals(EditorIndent.tab("abcd", 1, 3, outdent = false), EditorIndent.tab("abcd", 3, 1, outdent = false))
        assertEquals(SymbolKeys.Result(2, 2, "    ", 6, 6), EditorIndent.tab("ab", 9, 9, outdent = false))
    }
}
