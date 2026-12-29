package com.branchbase.editor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空白符可视化（versionCode 832）的纯逻辑钉子：哪些字符要画标记、标记量在哪。
 *
 * 接线（开关、缓存、绘制入口、组件）在 `WhitespaceMarksWiringTest` 里按源码钉。
 */
class WhitespaceMarksTest {

    private fun find(text: String, hideSingle: Boolean = false, rowStart: Int = 0, rowEnd: Int = text.length) =
        WhitespaceMarks.find(text, rowStart, rowEnd, hideSingle).toList()

    @Test
    fun `空格与制表符要画，其它字符不画`() {
        assertEquals(listOf(1, 3, 4), find("a b \tc"))
        assertEquals(emptyList<Int>(), find("abc"))
        assertEquals(emptyList<Int>(), find(""))
    }

    @Test
    fun `只量这一排里的字符`() {
        // 第二排从换行符（4）之后算起
        assertEquals(listOf(6, 8), find("ab c\nd e f", rowStart = 4))
    }

    @Test
    fun `隐藏单个空格：前后都没有别的空白符的空格不画`() {
        val text = "a b  c \td\ne \nf"
        // 1：两个词之间的那一个，不画；3 / 4：连着；6：挨着制表符；7：制表符；11：行尾那一个（挨着换行符）
        assertEquals(listOf(3, 4, 6, 7, 11), find(text, hideSingle = true))
        assertEquals(listOf(1, 3, 4, 6, 7, 11), find(text, hideSingle = false))
    }

    @Test
    fun `行首的单个空格挨着换行符，照画`() {
        assertEquals(listOf(3), find("ab\n c", hideSingle = true))
    }

    @Test
    fun `正文开头与结尾的单个空格算单个`() {
        assertEquals(emptyList<Int>(), find(" a", hideSingle = true))
        assertEquals(emptyList<Int>(), find("a ", hideSingle = true))
        assertEquals(listOf(0), find(" a", hideSingle = false))
    }

    @Test
    fun `快路：按宽度表一趟量出每个标记的左缘与宽度`() {
        val text = "a b \tc"
        val marks = WhitespaceMarks.find(text, 0, text.length, false)
        val widths = floatArrayOf(10f, 5f, 10f, 5f, 0f, 10f) // 宽度表里制表符那条不算数
        val measured = WhitespaceMarks.measure(text, 0, text.length, marks, widths, widths.size, rowLeft = 100f) { 176f }!!
        // a: 100..110；空格 1: 110..115；b: 115..125；空格 3: 125..130；制表符 4: 130..176；c: 176..186
        assertArrayEquals(
            floatArrayOf(
                110f, 5f, WhitespaceMarks.KIND_SPACE,
                125f, 5f, WhitespaceMarks.KIND_SPACE,
                130f, 46f, WhitespaceMarks.KIND_TAB,
            ),
            measured.boxes,
            0.001f,
        )
        assertEquals(186f, measured.endX, 0.001f)
    }

    @Test
    fun `快路：制表符的右缘跑到左缘前面、宽度表不够长都量不了`() {
        val text = "a b \tc"
        val marks = WhitespaceMarks.find(text, 0, text.length, false)
        val widths = floatArrayOf(10f, 5f, 10f, 5f, 0f, 10f)
        assertNull("制表符右缘比左缘还靠左", WhitespaceMarks.measure(text, 0, text.length, marks, widths, widths.size, 100f) { 100f })
        assertNull("宽度表不够长", WhitespaceMarks.measure(text, 0, text.length, marks, widths, 3, 100f) { 176f })
    }

    @Test
    fun `快路：宽度表一个码点一个时，代理对只吃一个宽度`() {
        val text = "😀 a" // 😀 占 2 个字符、1 个码点
        val marks = WhitespaceMarks.find(text, 0, text.length, false)
        assertEquals(listOf(2), marks.toList())
        val widths = floatArrayOf(20f, 5f, 10f)
        val measured = WhitespaceMarks.measure(text, 0, text.length, marks, widths, widths.size, rowLeft = 0f) { 0f }!!
        assertArrayEquals(floatArrayOf(20f, 5f, WhitespaceMarks.KIND_SPACE), measured.boxes, 0.001f)
        assertEquals(35f, measured.endX, 0.001f)
    }

    @Test
    fun `慢路：逐个问排版，两条边谁在左都行`() {
        val text = "a b\tc"
        val marks = WhitespaceMarks.find(text, 0, text.length, false)
        val boxes = WhitespaceMarks.measureEach(
            text,
            0,
            text.length,
            marks,
            { offset -> offset * 10f },
            { offset -> offset * 10f + if (offset == 3) 30f else 5f },
        )!!
        assertArrayEquals(
            floatArrayOf(10f, 5f, WhitespaceMarks.KIND_SPACE, 30f, 30f, WhitespaceMarks.KIND_TAB),
            boxes,
            0.001f,
        )
        // 从右往左的段落：两条边对调，取靠左的那条
        val swapped = WhitespaceMarks.measureEach(text, 0, text.length, marks, { 100f }, { 95f })!!
        assertEquals(95f, swapped[0], 0.001f)
        assertEquals(5f, swapped[1], 0.001f)
    }

    @Test
    fun `慢路：太花的一排不画`() {
        val text = " ".repeat(2000)
        val marks = WhitespaceMarks.find(text, 0, text.length, false)
        assertNull(WhitespaceMarks.measureEach(text, 0, text.length, marks, { 0f }, { 0f }))
        // 预算的边界：标记数 × 2 × 字符数不超过 MAX_STEPS 才量
        assertTrue(WhitespaceMarks.measureEach(text, 0, text.length, marks.copyOf(50), { 0f }, { 1f }) != null)
        assertNull(WhitespaceMarks.measureEach(text, 0, text.length, marks.copyOf(51), { 0f }, { 1f }))
    }
}
