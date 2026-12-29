package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 行操作算法的钉子（versionCode 733）。
 *
 * 「选中的各行」怎么算、删行时删的是前面还是后面那个换行符、缩进后光标落在哪 ——
 * 这些算错了编译不报，现象是误删一行、撤销后光标乱跳，只有用起来才知道，所以按纯函数钉住。
 */
class LineOpsTest {

    private val text = "ab\ncd\nef"

    private fun applied(source: String, result: LineOps.Result): String =
        source.replaceRange(result.replaceStart, result.replaceEnd, result.replacement)

    // ───────────────────── 复制 / 剪切 / 删除 ─────────────────────

    @Test
    fun `没有选区时作用于当前行`() {
        val result = LineOps.apply(LineOp.COPY_LINE, text, 4, 4)
        assertEquals("cd", result.clipboard)
        assertEquals("文本不动", text, applied(text, result))
        assertEquals(4, result.selectionStart)
        assertEquals(4, result.selectionEnd)
    }

    @Test
    fun `有选区时作用于选中的各行`() {
        val result = LineOps.apply(LineOp.COPY_LINE, text, 1, 6)
        assertEquals("ab\ncd", result.clipboard)
        assertEquals(1, result.selectionStart)
        assertEquals(6, result.selectionEnd)
    }

    @Test
    fun `选区正好停在行首时那一行不算`() {
        // 选区 [0,3) 结束在第二行行首：第二行只是光标的落点，不算选中
        assertEquals("ab", LineOps.apply(LineOp.COPY_LINE, text, 0, 3).clipboard)
    }

    @Test
    fun `剪切中间一行：连同后面的换行符一起删`() {
        val result = LineOps.apply(LineOp.CUT_LINE, text, 4, 4)
        assertEquals("cd", result.clipboard)
        assertEquals("ab\nef", applied(text, result))
        assertEquals(3, result.selectionStart)
        assertEquals(3, result.selectionEnd)
    }

    @Test
    fun `删除中间一行不写剪贴板`() {
        val result = LineOps.apply(LineOp.DELETE_LINE, text, 4, 4)
        assertNull(result.clipboard)
        assertEquals("ab\nef", applied(text, result))
    }

    @Test
    fun `删除末行：连同前面的换行符一起删`() {
        val result = LineOps.apply(LineOp.DELETE_LINE, text, 7, 7)
        assertEquals("ab\ncd", applied(text, result))
        assertEquals(5, result.selectionStart)
        assertEquals(5, result.selectionEnd)
    }

    @Test
    fun `全文只有一行时删完是空文本`() {
        val result = LineOps.apply(LineOp.DELETE_LINE, "abc", 1, 1)
        assertEquals("", applied("abc", result))
        assertEquals(0, result.selectionStart)
        assertEquals(0, result.selectionEnd)
        assertEquals("空文本上删行是空操作", "", applied("", LineOps.apply(LineOp.DELETE_LINE, "", 0, 0)))
    }

    @Test
    fun `删除多行`() {
        val result = LineOps.apply(LineOp.DELETE_LINE, text, 0, 5)
        assertEquals("ef", applied(text, result))
    }

    // ───────────────────── 清空 / 重复 ─────────────────────

    @Test
    fun `清空行：内容删掉、空行留着`() {
        val result = LineOps.apply(LineOp.CLEAR_LINE, text, 0, 5)
        assertEquals("\n\nef", applied(text, result))
        assertEquals(0, result.selectionStart)
        assertEquals(0, result.selectionEnd)
    }

    @Test
    fun `重复行：下面插一份一样的，选区落在新插的那份上`() {
        val result = LineOps.apply(LineOp.DUPLICATE_LINE, text, 4, 4)
        assertEquals("ab\ncd\ncd\nef", applied(text, result))
        assertEquals(6, result.selectionStart)
        assertEquals(8, result.selectionEnd)
    }

    // ───────────────────── 大小写 ─────────────────────

    @Test
    fun `转为大写与小写`() {
        val upper = LineOps.apply(LineOp.UPPERCASE, text, 0, 8)
        assertEquals("AB\nCD\nEF", applied(text, upper))
        assertEquals(0, upper.selectionStart)
        assertEquals(8, upper.selectionEnd)

        val lower = LineOps.apply(LineOp.LOWERCASE, "AB\nCD", 0, 2)
        assertEquals("ab\nCD", applied("AB\nCD", lower))
        assertEquals(2, lower.selectionEnd)
    }

    @Test
    fun `大小写转换后长度变了，选区夹在块内`() {
        // ß 转大写是两个字符
        val result = LineOps.apply(LineOp.UPPERCASE, "ß", 0, 1)
        assertEquals("SS", applied("ß", result))
        assertEquals(0, result.selectionStart)
        assertEquals(1, result.selectionEnd)
    }

    // ───────────────────── 缩进 ─────────────────────

    @Test
    fun `增加缩进：每行前面加四个空格，光标跟着往后`() {
        val result = LineOps.apply(LineOp.INDENT, text, 4, 4)
        assertEquals("ab\n    cd\nef", applied(text, result))
        assertEquals(8, result.selectionStart)
        assertEquals(8, result.selectionEnd)
    }

    @Test
    fun `光标在行首时缩进不加在自己前面`() {
        val result = LineOps.apply(LineOp.INDENT, text, 3, 3)
        assertEquals("ab\n    cd\nef", applied(text, result))
        assertEquals(3, result.selectionStart)
    }

    @Test
    fun `增加缩进多行：选区两端各按自己所在的行往后挪`() {
        val result = LineOps.apply(LineOp.INDENT, text, 1, 7)
        assertEquals("    ab\n    cd\n    ef", applied(text, result))
        assertEquals(5, result.selectionStart)
        assertEquals(19, result.selectionEnd)
    }

    @Test
    fun `减小缩进：最多去四个空格，有一个制表符就去掉它`() {
        val source = "    ab\n  cd\n\tef"
        val result = LineOps.apply(LineOp.OUTDENT, source, 0, source.length)
        assertEquals("ab\ncd\nef", applied(source, result))
        assertEquals(0, result.selectionStart)
        assertEquals(8, result.selectionEnd)
    }

    @Test
    fun `减小缩进后光标与选区往前挪`() {
        val source = "    ab\n    cd"
        val caret = LineOps.apply(LineOp.OUTDENT, source, 5, 5)
        assertEquals("ab\n    cd", applied(source, caret))
        assertEquals(1, caret.selectionStart)

        // 选区跨了两行：两行都去缩进；选区从第一行的 'a' 前到第二行的 'c' 前，落在 "ab\n" 上
        val selection = LineOps.apply(LineOp.OUTDENT, source, 4, 11)
        assertEquals("ab\ncd", applied(source, selection))
        assertEquals(0, selection.selectionStart)
        assertEquals(3, selection.selectionEnd)
    }

    @Test
    fun `没有缩进可减时原样不动`() {
        val result = LineOps.apply(LineOp.OUTDENT, text, 0, 8)
        assertEquals(text, applied(text, result))
        assertEquals(0, result.selectionStart)
        assertEquals(8, result.selectionEnd)
    }

    // ───────────────────── 边界 ─────────────────────

    @Test
    fun `越界的选区按全文算`() {
        val result = LineOps.apply(LineOp.COPY_LINE, text, -3, 99)
        assertEquals(text, result.clipboard)
    }

    // ───────────────────── 替换行（versionCode 834）─────────────────────

    @Test
    fun `替换行：当前行换成剪贴板里的文本，光标落在换上的那段末尾`() {
        val result = LineOps.apply(LineOp.REPLACE_LINE, text, 4, 4, clipboard = "XY")
        assertEquals("ab\nXY\nef", applied(text, result))
        assertEquals(5, result.selectionStart)
        assertEquals(5, result.selectionEnd)
        assertNull("替换行不写剪贴板", result.clipboard)
    }

    @Test
    fun `替换行：选中的各行一起换`() {
        val result = LineOps.apply(LineOp.REPLACE_LINE, text, 1, 6, clipboard = "Z")
        assertEquals("Z\nef", applied(text, result))
        assertEquals(1, result.selectionStart)
        assertEquals(1, result.selectionEnd)
    }

    @Test
    fun `替换行：剪贴板里多行、换行符统一成 LF、末尾多带的那一个换行去掉`() {
        val result = LineOps.apply(LineOp.REPLACE_LINE, text, 4, 4, clipboard = "x\r\ny\r\n")
        assertEquals("ab\nx\ny\nef", applied(text, result))
        assertEquals(6, result.selectionStart)
        // 末尾本来就有空行：只去掉一个
        val two = LineOps.apply(LineOp.REPLACE_LINE, text, 4, 4, clipboard = "x\n\n")
        assertEquals("ab\nx\n\nef", applied(text, two))
        // 单独的 CR 也算换行
        val cr = LineOps.apply(LineOp.REPLACE_LINE, text, 4, 4, clipboard = "x\ry")
        assertEquals("ab\nx\ny\nef", applied(text, cr))
    }

    @Test
    fun `切换注释不走这里：什么都不改`() {
        val result = LineOps.apply(LineOp.TOGGLE_COMMENT, text, 4, 4)
        assertEquals("文本不动", text, applied(text, result))
        assertEquals(4, result.selectionStart)
        assertEquals(4, result.selectionEnd)
        assertNull(result.clipboard)
    }

    @Test
    fun `替换行：剪贴板里没有文本时什么都不做`() {
        listOf(null, "", "\n", "\r\n").forEach { clipboard ->
            val result = LineOps.apply(LineOp.REPLACE_LINE, text, 4, 4, clipboard = clipboard)
            assertEquals("文本不动", text, applied(text, result))
            assertEquals(4, result.selectionStart)
            assertEquals(4, result.selectionEnd)
        }
        // 别的行操作不看剪贴板
        assertEquals("cd", LineOps.apply(LineOp.COPY_LINE, text, 4, 4, clipboard = "XY").clipboard)
    }
}
