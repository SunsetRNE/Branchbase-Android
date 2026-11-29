package com.branchbase.ui.navigation

import com.branchbase.ui.theme.UiProfileRuntime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverMotionProfileTest {

    @After
    fun resetProfile() {
        UiProfileRuntime.init("standard")
    }

    @Test
    fun `accessible 关闭门控与旧页保持`() {
        UiProfileRuntime.init("accessible")
        assertFalse(CoverMotion.motionEnabled())
        assertEquals(0, CoverMotion.holdMs())
        assertEquals(0, CoverMotion.gateMs())
    }

    @Test
    fun `standard 保留弹簧参数`() {
        UiProfileRuntime.init("standard")
        assertTrue(CoverMotion.motionEnabled())
        assertEquals(CoverMotion.HOLD_MS, CoverMotion.holdMs())
        assertEquals(CoverMotion.GATE_MS, CoverMotion.gateMs())
    }
}
