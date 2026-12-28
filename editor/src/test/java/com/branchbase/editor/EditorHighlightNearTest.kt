package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 高亮窗口的边界（versionCode 817）。
 *
 * 边界按逻辑行算：视口顶上 / 底上那两条逻辑行往外各扩固定行数。按像素算会跟「摘样式让行变高」互相触发，
 * 滑动时整篇内容上下跳 —— 这里钉住「按行、不按像素」。
 */
class EditorHighlightNearTest {

    @Test
    fun `视口上下各扩固定的行数`() {
        assertEquals(76..144, EditorHighlightNear.near(100, 120))
        assertEquals(0..29, EditorHighlightNear.near(5, 5))
    }

    @Test
    fun `顶上扩到第 0 行为止`() {
        assertEquals(0..(EditorHighlightNear.NEAR_LINES + 10), EditorHighlightNear.near(3, 10))
        assertEquals(0..EditorHighlightNear.NEAR_LINES, EditorHighlightNear.near(0, 0))
    }

    @Test
    fun `底上那一行不会比顶上那一行还靠前`() {
        // 正常不会发生（底上的排版行一定在顶上的之后）；真发生了也别算出倒着的范围
        assertEquals(6..54, EditorHighlightNear.near(30, 20))
    }

    @Test
    fun `窗口边界只跟逻辑行号有关，跟行高无关`() {
        // 同一段视口，不管那些行是「小牌」还是摊开的原始网址（高度差几倍），窗口覆盖的逻辑行一样
        val first = 40
        val last = 58
        val expected = (first - EditorHighlightNear.NEAR_LINES)..(last + EditorHighlightNear.NEAR_LINES)
        repeat(3) { assertEquals(expected, EditorHighlightNear.near(first, last)) }
    }
}
