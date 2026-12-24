package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 逻辑行 / 排版行换算的钉子。
 *
 * 行号栏与按行滚动都靠这层：数错一行，行号就整体错位；自动换行时把续排当成新行，
 * 一行会占好几个号 —— 两种错编译都不报，只有真机上肉眼能看出来，所以按纯函数钉住。
 */
class EditorLinesTest {

    @Test
    fun `空文本也是一行`() {
        assertEquals(1, EditorLines.lineCount(""))
        assertEquals(0, EditorLines.offsetOfLine("", 0))
        assertEquals(0, EditorLines.offsetOfLine("", 7))
        assertEquals(0, EditorLines.logicalLineAt("", 0))
    }

    @Test
    fun `行数是换行符加一，末尾的空行也算一行`() {
        assertEquals(1, EditorLines.lineCount("abc"))
        assertEquals(2, EditorLines.lineCount("a\nb"))
        assertEquals(3, EditorLines.lineCount("a\nb\n"))
        assertEquals(3, EditorLines.lineCount("\n\n"))
    }

    @Test
    fun `行号栏位数跟着行数涨`() {
        assertEquals(1, EditorLines.digitsFor(0))
        assertEquals(1, EditorLines.digitsFor(1))
        assertEquals(1, EditorLines.digitsFor(9))
        assertEquals(2, EditorLines.digitsFor(10))
        assertEquals(2, EditorLines.digitsFor(99))
        assertEquals(3, EditorLines.digitsFor(100))
        assertEquals(5, EditorLines.digitsFor(12345))
    }

    @Test
    fun `只有换行符之后的那一排是新逻辑行的开头`() {
        val text = "ab\ncd"
        assertTrue("全文开头是", EditorLines.startsLogicalLine(text, 0))
        assertTrue("换行符之后是", EditorLines.startsLogicalLine(text, 3))
        // 自动换行折出来的续排：起点前面不是换行符
        assertFalse("行中间不是", EditorLines.startsLogicalLine(text, 1))
        assertFalse("行中间不是", EditorLines.startsLogicalLine(text, 4))
    }

    @Test
    fun `逻辑行号是起点之前的换行符个数`() {
        val text = "a\nb\nc"
        assertEquals(0, EditorLines.logicalLineAt(text, 0))
        assertEquals(1, EditorLines.logicalLineAt(text, 2))
        assertEquals(2, EditorLines.logicalLineAt(text, 4))
        assertEquals(2, EditorLines.logicalLineAt(text, text.length))
        assertEquals("越界按 0", 0, EditorLines.logicalLineAt(text, -3))
        assertEquals("越界按全文", 2, EditorLines.logicalLineAt(text, 99))
    }

    @Test
    fun `按逻辑行取起点，越界夹到末行`() {
        val text = "aa\nbb\ncc"
        assertEquals(0, EditorLines.offsetOfLine(text, 0))
        assertEquals(3, EditorLines.offsetOfLine(text, 1))
        assertEquals(6, EditorLines.offsetOfLine(text, 2))
        assertEquals("越界夹到末行", 6, EditorLines.offsetOfLine(text, 3))
        assertEquals("负数按首行", 0, EditorLines.offsetOfLine(text, -1))
    }

    @Test
    fun `末尾有空行时，末行的起点是文本长度`() {
        val text = "aa\n"
        assertEquals(3, EditorLines.offsetOfLine(text, 1))
        assertEquals(3, EditorLines.offsetOfLine(text, 5))
        assertEquals(2, EditorLines.lineCount(text))
    }

    @Test
    fun `没有换行符时永远在首行`() {
        assertEquals(0, EditorLines.offsetOfLine("one long line", 4))
    }

    // ───────────────────── 光标的行列（副栏用，731） ─────────────────────

    @Test
    fun `行列都从 1 起`() {
        assertEquals(1 to 1, EditorLines.lineAndColumnAt("", 0))
        assertEquals(1 to 1, EditorLines.lineAndColumnAt("abc", 0))
        assertEquals(1 to 4, EditorLines.lineAndColumnAt("abc", 3))
    }

    @Test
    fun `换行后行加一、列回到 1`() {
        val text = "ab\ncd"
        assertEquals("换行符之前", 1 to 3, EditorLines.lineAndColumnAt(text, 2))
        assertEquals("换行符之后", 2 to 1, EditorLines.lineAndColumnAt(text, 3))
        assertEquals(2 to 3, EditorLines.lineAndColumnAt(text, 5))
    }

    @Test
    fun `空行也算一行，末尾空行的列是 1`() {
        assertEquals(2 to 1, EditorLines.lineAndColumnAt("a\n\nb", 2))
        assertEquals(3 to 2, EditorLines.lineAndColumnAt("a\n\nb", 4))
        assertEquals(2 to 1, EditorLines.lineAndColumnAt("a\n", 2))
    }

    @Test
    fun `越界的偏移按文本末尾算`() {
        assertEquals(2 to 3, EditorLines.lineAndColumnAt("ab\ncd", 99))
        assertEquals(1 to 1, EditorLines.lineAndColumnAt("ab\ncd", -5))
    }
}
