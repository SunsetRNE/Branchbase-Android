package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 换行符的钉子。
 *
 * 认错一种，保存出去的文件就整篇变了样（Unix 的文件存成 Windows 的换行，或者反过来）；
 * 统一时漏掉 `\r\n` 里的 `\r`，正文里就会多出看不见的字符。两种错编译都不报，所以按纯函数钉住。
 */
class EditorEolTest {

    @Test
    fun `只有一种换行符时认那一种`() {
        assertEquals(EditorEol.LF, EditorEol.detect("a\nb\nc"))
        assertEquals(EditorEol.CRLF, EditorEol.detect("a\r\nb\r\nc"))
        assertEquals(EditorEol.CR, EditorEol.detect("a\rb\rc"))
    }

    @Test
    fun `一个换行符都没有时是 LF`() {
        assertEquals(EditorEol.LF, EditorEol.detect(""))
        assertEquals(EditorEol.LF, EditorEol.detect("abc"))
    }

    @Test
    fun `混用时认出现次数最多的`() {
        // 2 个 CRLF、1 个 LF
        assertEquals(EditorEol.CRLF, EditorEol.detect("a\r\nb\r\nc\n"))
        // 2 个 LF、1 个 CRLF
        assertEquals(EditorEol.LF, EditorEol.detect("a\nb\nc\r\n"))
        // 2 个 CR、1 个 LF
        assertEquals(EditorEol.CR, EditorEol.detect("a\rb\rc\n"))
    }

    @Test
    fun `平手取 LF，CRLF 与 CR 各占一半取 CRLF`() {
        assertEquals(EditorEol.LF, EditorEol.detect("a\r\nb\nc"))
        assertEquals(EditorEol.CRLF, EditorEol.detect("a\rb\r\nc"))
    }

    @Test
    fun `统一成 LF：三种换行符都变成一个 LF`() {
        assertEquals("a\nb\nc\nd", EditorEol.apply("a\r\nb\nc\rd", EditorEol.LF))
        assertEquals("a\nb\nc\nd", EditorEol.normalize("a\r\nb\nc\rd"))
        // 本来就是 LF：原样
        assertEquals("a\nb", EditorEol.normalize("a\nb"))
    }

    @Test
    fun `统一成 CRLF 或 CR`() {
        assertEquals("a\r\nb\r\nc\r\nd", EditorEol.apply("a\r\nb\nc\rd", EditorEol.CRLF))
        assertEquals("a\rb\rc\rd", EditorEol.apply("a\r\nb\nc\rd", EditorEol.CR))
        assertEquals("a\r\nb", EditorEol.apply("a\rb", EditorEol.CRLF))
        assertEquals("a\rb", EditorEol.apply("a\r\nb", EditorEol.CR))
    }

    @Test
    fun `CRLF 算一个换行符，不会在中间多插一个`() {
        assertEquals("a\r\nb", EditorEol.apply("a\r\nb", EditorEol.CRLF))
        assertEquals("a\rb", EditorEol.apply("a\r\nb", EditorEol.CR))
        // 末尾的换行符也照换
        assertEquals("a\r\n", EditorEol.apply("a\n", EditorEol.CRLF))
        assertEquals("a\n", EditorEol.apply("a\r\n", EditorEol.LF))
    }

    @Test
    fun `统一两次结果不变`() {
        val mixed = "a\r\nb\nc\rd"
        listOf(EditorEol.LF, EditorEol.CRLF, EditorEol.CR).forEach { eol ->
            val once = EditorEol.apply(mixed, eol)
            assertEquals(once, EditorEol.apply(once, eol))
        }
    }

    @Test
    fun `只有一种换行符时，统一再写回原样`() {
        listOf("a\nb\n", "a\r\nb\r\n", "a\rb\r").forEach { original ->
            val eol = EditorEol.detect(original)
            assertEquals(original, EditorEol.apply(EditorEol.normalize(original), eol))
        }
    }

    @Test
    fun `名字认得出来才给枚举`() {
        assertEquals(EditorEol.LF, EditorEol.ofName("LF"))
        assertEquals(EditorEol.CRLF, EditorEol.ofName("CRLF"))
        assertEquals(EditorEol.CR, EditorEol.ofName("CR"))
        assertNull(EditorEol.ofName("crlf"))
        assertNull(EditorEol.ofName(""))
        assertNull(EditorEol.ofName(null))
    }
}
