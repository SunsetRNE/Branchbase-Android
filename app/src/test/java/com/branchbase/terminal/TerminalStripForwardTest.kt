package com.branchbase.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶部留白里的触摸怎么转发给网格：落点判定与纵坐标的夹取。
 *
 * 真机上的端到端（按圆盘拖得动、按圆盘下方文字拖得动）在 `terminal-design.md` §6 里记了验收。
 */
class TerminalStripForwardTest {

    // 设备像素：终端占满宽度，网格顶边在 448，上方 96 px（24dp）是留白。
    private val strip = TerminalStripForward(left = 0f, right = 1440f, top = 352f, bottom = 448f)

    @Test
    fun containsOnlyTheStrip() {
        assertTrue(strip.contains(720f, 400f))
        assertTrue("上边界算留白", strip.contains(720f, 352f))
        assertTrue("左边界算留白", strip.contains(0f, 400f))
        assertFalse("网格顶边起不算留白", strip.contains(720f, 448f))
        assertFalse("留白上方（顶栏）不算", strip.contains(720f, 300f))
        assertFalse("左边界外不算", strip.contains(-1f, 400f))
        assertFalse("右边界外不算", strip.contains(1440f, 400f))
    }

    @Test
    fun clampsEverythingAboveTheGridToItsTopEdge() {
        assertEquals(448f, strip.mapY(400f), 0f)
        assertEquals(448f, strip.mapY(352f), 0f)
        assertEquals("手指越过留白进了顶栏：停在网格顶边", 448f, strip.mapY(100f), 0f)
    }

    @Test
    fun leavesTouchesBelowTheGridUntouched() {
        assertEquals(448f, strip.mapY(448f), 0f)
        assertEquals(449f, strip.mapY(449f), 0f)
        assertEquals(2000f, strip.mapY(2000f), 0f)
    }

    @Test
    fun isInvalidWithoutArea() {
        assertTrue(strip.isValid)
        assertFalse(TerminalStripForward(left = 0f, right = 0f, top = 352f, bottom = 448f).isValid)
        assertFalse(TerminalStripForward(left = 0f, right = 1440f, top = 448f, bottom = 448f).isValid)
    }
}
