package com.branchbase.ui.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 应用帧率（设置 → 通用 → 应用帧率，规范 §二十九）单测。
 *
 * 行为模型四档：跟随系统 / 120 / 90 / 60。能纯函数测的都测了（认档、屏幕支持判定、挑显示模式）；
 * 「落到窗口上」要真机才看得到，这里只钉源码：走的是平台推荐的那条路，且两处时机没写丢。
 */
class AppFrameRateTest {

    @Test
    fun `四档按 name 认_脏值回落跟随系统`() {
        assertEquals(4, AppFrameRate.entries.size)
        assertEquals(listOf(null, 120f, 90f, 60f), AppFrameRate.entries.map { it.hz })
        assertEquals(AppFrameRate.FOLLOW_SYSTEM, AppFrameRate.fromName(null))
        assertEquals(AppFrameRate.FOLLOW_SYSTEM, AppFrameRate.fromName(""))
        assertEquals("认不出来的值不能崩，也不能乱落到某一档", AppFrameRate.FOLLOW_SYSTEM, AppFrameRate.fromName("HZ_144"))
        assertEquals(AppFrameRate.FOLLOW_SYSTEM, AppFrameRate.fromName("follow_system"))
        assertEquals(AppFrameRate.HZ_120, AppFrameRate.fromName("HZ_120"))
        assertEquals(AppFrameRate.HZ_90, AppFrameRate.fromName("HZ_90"))
        assertEquals(AppFrameRate.HZ_60, AppFrameRate.fromName("HZ_60"))
    }

    @Test
    fun `屏幕支持这一档才算可选_跟随系统恒可选`() {
        val supported = listOf(60f, 90f, 120f)
        assertTrue(supportsRate(supported, null))
        assertTrue(supportsRate(supported, 90f))
        assertTrue("59.94 也算 60（屏上标的刷新率常带小数）", supportsRate(listOf(59.94f), 60f))
        assertFalse(supportsRate(listOf(60f, 120f), 90f))
        assertFalse("读不到屏幕时只有跟随系统可选", supportsRate(emptyList(), 60f))
        assertTrue(supportsRate(emptyList(), null))
    }

    @Test
    fun `挑显示模式_分辨率不变_取最接近的_挑不到给 0`() {
        val modes = listOf(
            RefreshMode(1, 1440, 3168, 120f),
            RefreshMode(2, 1440, 3168, 90f),
            RefreshMode(3, 1440, 3168, 60f),
            RefreshMode(4, 1440, 3168, 59.94f),
            RefreshMode(5, 1080, 2400, 90f),
        )
        assertEquals(2, pickDisplayModeId(modes, 1440, 3168, 90f))
        assertEquals("同一刷新率有两个模式时取最接近的", 3, pickDisplayModeId(modes, 1440, 3168, 60f))
        assertEquals(1, pickDisplayModeId(modes, 1440, 3168, 120f))
        assertEquals("跟随系统不挑", 0, pickDisplayModeId(modes, 1440, 3168, null))
        assertEquals("分辨率不同的模式不选：用户没要求改分辨率", 0, pickDisplayModeId(modes, 720, 1280, 90f))
        assertEquals("屏幕不支持的刷新率不挑", 0, pickDisplayModeId(modes, 1440, 3168, 144f))
    }

    @Test
    fun `落窗口走平台推荐的那条路_屏幕不支持退回跟随系统`() {
        val src = File("src/main/java/com/branchbase/ui/settings/AppFrameRate.kt").readText()
        assertTrue("API 30+ 用 preferredRefreshRate", src.contains("attrs.preferredRefreshRate = hz"))
        assertTrue(
            "preferredDisplayModeId 设了的话 preferredRefreshRate 会被忽略 —— 两边只能留一个",
            src.contains("attrs.preferredDisplayModeId = 0"),
        )
        assertTrue("API 24–29 退到 preferredDisplayModeId", src.contains("attrs.preferredDisplayModeId = display?.let"))
        assertTrue(
            "屏幕不支持要退回跟随系统并记 WARN",
            src.contains("屏幕不支持，按跟随系统处理") && src.contains("Logger.warn("),
        )
        assertFalse("不改系统设置，也不碰别的应用", src.contains("Settings.System"))

        val keys = File("src/main/java/com/branchbase/ui/settings/SettingsKeys.kt").readText()
        assertTrue("落盘存 name", keys.contains("putString(SettingsKeys.APP_FRAME_RATE, choice.name)"))
        assertTrue("读回来走同一个解析口", keys.contains("AppFrameRate.fromName("))

        val main = File("src/main/java/com/branchbase/MainActivity.kt").readText()
        assertTrue(
            "启动时要在窗口加进 WindowManager 之前落一次（晚一步，第一帧会先按系统刷新率画再切过去）",
            main.contains("applyAppFrameRate(this, com.branchbase.ui.settings.AppFrameRateRuntime.choice.value)"),
        )
        assertTrue(
            "设置页改完要立刻落到窗口上",
            main.contains("AppFrameRateRuntime.choice.drop(1).collect"),
        )
    }
}
