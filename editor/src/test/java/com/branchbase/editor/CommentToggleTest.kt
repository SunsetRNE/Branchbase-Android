package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 切换注释（versionCode 835）的纯逻辑钉子：各语种认什么注释符、怎么加怎么去、选区落在哪。
 *
 * 接线（工具弹窗里按语种出现、编辑器怎么调它）在 `CommentToggleWiringTest` 里按源码钉。
 */
class CommentToggleTest {

    private fun applied(source: String, result: CommentToggle.Result): String =
        if (result.changed) source.replaceRange(result.start, result.end, result.replacement) else source

    @Test
    fun `各语种的注释写法`() {
        assertEquals(CommentToggle.Syntax.Line("//"), CommentToggle.syntaxOf(EditorLanguage.KOTLIN))
        assertEquals(CommentToggle.Syntax.Line("//"), CommentToggle.syntaxOf(EditorLanguage.PHP))
        assertEquals(CommentToggle.Syntax.Line("#"), CommentToggle.syntaxOf(EditorLanguage.PYTHON))
        assertEquals(CommentToggle.Syntax.Line("#"), CommentToggle.syntaxOf(EditorLanguage.DOCKERFILE))
        assertEquals(CommentToggle.Syntax.Line("--"), CommentToggle.syntaxOf(EditorLanguage.SQL))
        assertEquals(CommentToggle.Syntax.Line("--"), CommentToggle.syntaxOf(EditorLanguage.LUA))
        assertEquals(CommentToggle.Syntax.Block("<!--", "-->"), CommentToggle.syntaxOf(EditorLanguage.HTML))
        assertEquals(CommentToggle.Syntax.Block("<!--", "-->"), CommentToggle.syntaxOf(EditorLanguage.MARKDOWN))
        assertEquals(CommentToggle.Syntax.Block("/*", "*/"), CommentToggle.syntaxOf(EditorLanguage.CSS))
        assertNull("JSON 没有注释", CommentToggle.syntaxOf(EditorLanguage.JSON))
        assertNull("认不出语种", CommentToggle.syntaxOf(null))
    }

    @Test
    fun `每个语种要么有写法要么明确不支持`() {
        EditorLanguage.entries.forEach { language ->
            val syntax = CommentToggle.syntaxOf(language)
            assertEquals(language == EditorLanguage.JSON, syntax == null)
            assertEquals(syntax != null, CommentToggle.supports(language))
        }
    }

    @Test
    fun `行注释：当前行在缩进后面加记号和一个空格`() {
        val text = "fun a() {\n    val x = 1\n}"
        val result = CommentToggle.toggle(EditorLanguage.KOTLIN, text, 16, 16)
        assertTrue(result.changed)
        assertEquals("fun a() {\n    // val x = 1\n}", applied(text, result))
        // 光标原来在 l 前面；记号插在缩进后面，l 往后挪了三个字符
        assertEquals(19, result.selectionStart)
        assertEquals(19, result.selectionEnd)
    }

    @Test
    fun `行注释：选中的各行都加，制表符缩进原样留着`() {
        val text = "a\n\tb\nc"
        val result = CommentToggle.toggle(EditorLanguage.SHELL, text, 0, text.length)
        assertEquals("# a\n\t# b\n# c", applied(text, result))
    }

    @Test
    fun `行注释：全部已注释就去掉，记号后面没有空格也去`() {
        val text = "// a\n// b\n\t//c"
        val result = CommentToggle.toggle(EditorLanguage.JAVASCRIPT, text, 0, text.length)
        assertEquals("a\nb\n\tc", applied(text, result))
    }

    @Test
    fun `行注释：只有一部分已注释时全部加上`() {
        val text = "a\n// b\nc"
        val result = CommentToggle.toggle(EditorLanguage.JAVASCRIPT, text, 0, text.length)
        assertEquals("// a\n// // b\n// c", applied(text, result))
        // 三行各加三个字符：原来在末尾（8）的选区末端挪到 17
        assertEquals(17, result.selectionEnd)
    }

    @Test
    fun `行注释：空行不加也不去`() {
        val text = "a\n\n  \nb"
        val commented = CommentToggle.toggle(EditorLanguage.PYTHON, text, 0, text.length)
        assertEquals("# a\n\n  \n# b", applied(text, commented))
        val back = CommentToggle.toggle(EditorLanguage.PYTHON, applied(text, commented), 0, text.length + 2)
        assertEquals(text, applied(applied(text, commented), back))
    }

    @Test
    fun `行注释：选区落在换完之后的同一处`() {
        val text = "fun a() {\n    // val x = 1\n    // val y = 2\n}"
        val result = CommentToggle.toggle(EditorLanguage.KOTLIN, text, 10, 42)
        assertEquals("fun a() {\n    val x = 1\n    val y = 2\n}", applied(text, result))
        assertEquals(10, result.selectionStart)
        assertEquals(36, result.selectionEnd)
    }

    @Test
    fun `选区正好停在行首时那一行不算`() {
        val text = "a\nb\nc"
        val result = CommentToggle.toggle(EditorLanguage.LUA, text, 0, 2)
        assertEquals("-- a\nb\nc", applied(text, result))
    }

    @Test
    fun `块注释：整段包起来，再切一次拆掉`() {
        val text = "<p>\n  hello\n  world\n</p>"
        val wrapped = CommentToggle.toggle(EditorLanguage.HTML, text, 4, 19)
        assertTrue(wrapped.changed)
        assertEquals("<p>\n  <!-- hello\n  world -->\n</p>", applied(text, wrapped))
        assertEquals(4, wrapped.selectionStart)
        assertEquals(24, wrapped.selectionEnd)
        // 再切一次要选被包起来的那一段（4..28），不是整篇
        val after = applied(text, wrapped)
        val unwrapped = CommentToggle.toggle(EditorLanguage.HTML, after, 4, 28)
        assertEquals(text, applied(after, unwrapped))
    }

    @Test
    fun `块注释：单行`() {
        val text = "x = 1"
        val wrapped = CommentToggle.toggle(EditorLanguage.CSS, text, 0, text.length)
        assertEquals("/* x = 1 */", applied(text, wrapped))
        val after = applied(text, wrapped)
        val unwrapped = CommentToggle.toggle(EditorLanguage.CSS, after, 0, after.length)
        assertEquals(text, applied(after, unwrapped))
    }

    @Test
    fun `块注释：记号紧贴着内容也拆得掉`() {
        val text = "<!--x-->"
        val result = CommentToggle.toggle(EditorLanguage.XML, text, 0, text.length)
        assertEquals("x", applied(text, result))
    }

    @Test
    fun `不支持的语种与空白的块都不动`() {
        val json = "{\"a\":1}"
        val result = CommentToggle.toggle(EditorLanguage.JSON, json, 2, 2)
        assertFalse(result.changed)
        assertEquals(json, applied(json, result))
        assertEquals(2, result.selectionStart)
        assertEquals(2, result.selectionEnd)

        val blank = "   "
        val onBlank = CommentToggle.toggle(EditorLanguage.HTML, blank, 1, 1)
        assertFalse(onBlank.changed)
        assertEquals(blank, applied(blank, onBlank))
    }
}
