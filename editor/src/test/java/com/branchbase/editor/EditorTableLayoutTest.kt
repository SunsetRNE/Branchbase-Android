package com.branchbase.editor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 表格列宽怎么分（versionCode 819）。
 *
 * 818 真机录屏：三张表的窄列都被挤成一两个字宽（「Sign-in」一字一行、「Channel」四行），行高跟着被拉得极高。
 * 根因是 814 的「按最宽的整格等比例缩」。这里钉住换成网页表格那套之后的分配结果。
 */
class EditorTableLayoutTest {

    @Test
    fun `都放得下：各列按最宽的整格`() {
        assertArrayEquals(intArrayOf(100, 200), fitTableColumns(intArrayOf(50, 80), intArrayOf(100, 200), 400))
    }

    @Test
    fun `窄列不再被挤扁：每列先拿最宽的一个词，剩下的按宽出多少分`() {
        // README 的 Download 表：Channel / Package / Signing / Where
        val out = fitTableColumns(intArrayOf(170, 330, 150, 280), intArrayOf(170, 330, 250, 900), 980)
        assertArrayEquals(intArrayOf(170, 330, 156, 324), out)
        assertEquals("总宽正好用满", 980, out.sum())
    }

    @Test
    fun `放得下最宽的一个词时，每列都不比它窄`() {
        val narrowest = intArrayOf(150, 250, 200, 180)
        val widest = intArrayOf(160, 1000, 400, 300)
        val out = fitTableColumns(narrowest, widest, 800)
        assertEquals(800, out.sum())
        for (i in out.indices) assertTrue("第 $i 列 ${out[i]} 比最宽的一个词 ${narrowest[i]} 还窄", out[i] >= narrowest[i])
        assertEquals("窄列只比最宽的一个词多一点点", 150, out[0])
    }

    @Test
    fun `连最宽的一个词都放不下：按比例缩`() {
        assertArrayEquals(intArrayOf(150, 150), fitTableColumns(intArrayOf(300, 300), intArrayOf(300, 300), 300))
    }

    @Test
    fun `最窄的一档比最宽的一档还大时按最宽的算`() {
        // 量错了也不至于把列撑到比整格还宽
        assertArrayEquals(intArrayOf(100, 120), fitTableColumns(intArrayOf(300, 400), intArrayOf(100, 120), 500))
    }

    @Test
    fun `没有列、或可用宽度是 0 也不崩`() {
        assertArrayEquals(intArrayOf(), fitTableColumns(intArrayOf(), intArrayOf(), 500))
        val out = fitTableColumns(intArrayOf(100, 100), intArrayOf(200, 200), 0)
        assertEquals(2, out.size)
        out.forEach { assertEquals(1, it) }
    }
}
