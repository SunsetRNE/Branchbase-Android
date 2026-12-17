package com.branchbase.ui.settings

import kotlin.math.roundToInt

/**
 * 「设备与权限」页那几行只读信息的**拼法**（纯函数，能单测；采集在 `ui/log/DeviceProfile`）。
 */

internal fun deviceModelText(brand: String, model: String): String =
    listOf(brand.trim(), model.trim()).filter { it.isNotEmpty() }.joinToString(" ")

/** 屏幕：`1440 × 3168 · 640 dpi · 120 Hz`；拿不到刷新率时只给分辨率与密度。 */
internal fun deviceScreenText(widthPx: Int, heightPx: Int, densityDpi: Int, refreshHz: Float): String {
    val size = "$widthPx × $heightPx · $densityDpi dpi"
    return if (refreshHz > 0f) "$size · ${refreshHz.roundToInt()} Hz" else size
}

/** MB → GB，一位小数（`22528` → `22.0`）。 */
internal fun formatGb(mb: Long): String = "%.1f".format(mb / 1024.0)
