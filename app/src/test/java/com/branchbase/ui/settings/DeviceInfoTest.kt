package com.branchbase.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** 「设备与权限」页那几行只读信息的拼法（纯函数）。 */
class DeviceInfoTest {

    @Test
    fun `机型是品牌加型号_空串不留下多余空格`() {
        assertEquals("OnePlus PJD110", deviceModelText("OnePlus", "PJD110"))
        assertEquals("PJD110", deviceModelText("", "PJD110"))
        assertEquals("OnePlus", deviceModelText(" OnePlus ", "  "))
        assertEquals("", deviceModelText("", ""))
    }

    @Test
    fun `屏幕是分辨率_密度_刷新率`() {
        assertEquals("1440 × 3168 · 640 dpi · 120 Hz", deviceScreenText(1440, 3168, 640, 120.0f))
        assertEquals("59.94 进位成 60", "1080 × 2400 · 420 dpi · 60 Hz", deviceScreenText(1080, 2400, 420, 59.94f))
        assertEquals("拿不到刷新率时只给分辨率与密度", "1080 × 2400 · 420 dpi", deviceScreenText(1080, 2400, 420, 0f))
    }

    @Test
    fun `内存从 MB 换算成 GB_一位小数`() {
        assertEquals("22.0", formatGb(22528))
        assertEquals("7.2", formatGb(7373))
        assertEquals("0.0", formatGb(0))
    }
}
