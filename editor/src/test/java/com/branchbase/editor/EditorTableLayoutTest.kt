package com.branchbase.editor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 表格列宽怎么给（versionCode 839）。
 *
 * 818 真机录屏：三张表的窄列都被挤成一两个字宽（「Sign-in」一字一行、「Channel」四行），行高跟着被拉得极高。
 * 819 换成网页表格那套两档分配，可 819–838 一直把整张表挤进给定的宽度里；手机上表格比页宽是常态，
 * 2026-12-30 用户截图里表头还是「义务跟 / 着谁走」。839 起不再挤：每列按最宽的整格给，只有比页宽还宽的那一列在页宽处折行。
 */
class EditorTableLayoutTest {

    @Test
    fun `都放得下：各列按最宽的整格`() {
        assertArrayEquals(intArrayOf(100, 200), tableColumnWidths(intArrayOf(100, 200), 400))
    }

    @Test
    fun `窄列不再被挤扁：整张表比页宽宽也不缩`() {
        // README 的 Download 表：Channel / Package / Signing / Where
        assertArrayEquals(intArrayOf(170, 330, 250, 900), tableColumnWidths(intArrayOf(170, 330, 250, 900), 980))
    }

    @Test
    fun `单列超过页宽：那一列在页宽处折行，其余列不受影响`() {
        assertArrayEquals(intArrayOf(120, 400, 90), tableColumnWidths(intArrayOf(120, 1500, 90), 400))
    }

    @Test
    fun `没有列、或页宽是 0 也不崩`() {
        assertArrayEquals(intArrayOf(), tableColumnWidths(intArrayOf(), 500))
        val out = tableColumnWidths(intArrayOf(200, 200), 0)
        assertEquals(2, out.size)
        out.forEach { assertEquals(1, it) }
    }

    @Test
    fun `量出来的宽度是 0 或负数时至少 1 像素`() {
        assertArrayEquals(intArrayOf(1, 1, 50), tableColumnWidths(intArrayOf(0, -5, 50), 400))
    }

    @Test
    fun `横条滑块：宽度按页宽与表宽的比例`() {
        // 页宽 400、表宽 1000（max 600）：滑块 160，起手在最左
        assertEquals(0f to 160f, tableScrollThumb(offset = 0, max = 600, viewport = 400, minWidth = 48f))
        // 滑到最右：滑块右缘贴着页宽
        val (right, width) = tableScrollThumb(offset = 600, max = 600, viewport = 400, minWidth = 48f)
        assertEquals(160f, width, 0.01f)
        assertEquals(400f, right + width, 0.01f)
        // 滑到一半
        val (mid, _) = tableScrollThumb(offset = 300, max = 600, viewport = 400, minWidth = 48f)
        assertEquals(120f, mid, 0.01f)
    }

    @Test
    fun `横条滑块：表很宽时不比最小宽度窄，也不比页宽宽`() {
        // 页宽 400、表宽 5400：按比例只有 29.6，取最小宽度 48；滑到最右时右缘贴着页宽
        val (left, width) = tableScrollThumb(offset = 5000, max = 5000, viewport = 400, minWidth = 48f)
        assertEquals(48f, width, 0.01f)
        assertEquals(400f, left + width, 0.01f)
        // 只比页宽宽一点：滑块几乎占满
        val (_, wide) = tableScrollThumb(offset = 0, max = 10, viewport = 400, minWidth = 48f)
        assertEquals(390.24f, wide, 0.01f)
        // 表不比页宽宽：整条都是滑块
        assertEquals(0f to 400f, tableScrollThumb(offset = 0, max = 0, viewport = 400, minWidth = 48f))
        // 偏移越界夹回来
        assertEquals(0f to 160f, tableScrollThumb(offset = -50, max = 600, viewport = 400, minWidth = 48f))
    }
}
