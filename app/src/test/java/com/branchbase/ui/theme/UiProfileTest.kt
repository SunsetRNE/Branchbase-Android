package com.branchbase.ui.theme

import com.branchbase.theme.UiProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiProfileTest {

    @Test
    fun `默认与未知都回落标准`() {
        assertEquals(UiProfile.STANDARD, UiProfile.fromId(null))
        assertEquals(UiProfile.STANDARD, UiProfile.fromId(""))
        assertEquals(UiProfile.STANDARD, UiProfile.fromId("enterprise"))
    }

    @Test
    fun `accessible 解析不区分大小写与空白`() {
        assertEquals(UiProfile.ACCESSIBLE, UiProfile.fromId("ACCESSIBLE"))
        assertEquals(UiProfile.ACCESSIBLE, UiProfile.fromId(" accessible "))
    }

    @Test
    fun `accessible 放大字体并标记高对比与减动效`() {
        val tokens = UiProfile.ACCESSIBLE.tokens
        assertTrue(tokens.fontScaleMultiplier > 1f)
        assertTrue(tokens.highContrast)
        assertFalse(tokens.motionEnabled)
        assertTrue(tokens.minTouchTargetDp >= 48)
    }

    @Test
    fun `标准保持原样`() {
        val tokens = UiProfile.STANDARD.tokens
        assertEquals(1f, tokens.fontScaleMultiplier, 0f)
        assertFalse(tokens.highContrast)
        assertTrue(tokens.motionEnabled)
        assertEquals(40, tokens.minTouchTargetDp)
    }

    @Test
    fun `BuildConfig 注入的是合法 profile`() {
        assertTrue(com.branchbase.BuildConfig.UI_PROFILE in setOf("standard", "accessible"))
    }
}
