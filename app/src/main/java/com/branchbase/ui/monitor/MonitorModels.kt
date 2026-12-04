package com.branchbase.ui.monitor

import java.util.Locale
import kotlin.math.roundToInt

/**
 * 应用监控面板的**纯函数层**（口径、格式化、断点）。
 *
 * 这里不碰 Android：面板的每个数字怎么读、什么时候变红、几列方块、复制出去的四行长什么样，
 * 都在这里钉住，单测直接用 JVM 跑（`AppMonitorSpecTest`）。
 */

internal enum class MonitorTone { OK, WARN, BAD }

/** 超预算比例（%）；没有帧时返回 null（= 未采样，**不是 0%**）。 */
internal fun overBudgetPercent(overBudget: Int, frames: Int): Float? =
    if (frames <= 0) null else overBudget.toFloat() * 100f / frames

/**
 * 颜色档：≥ 10% 红、≥ 5% 琥珀，其余中性。
 *
 * 阈值与原型一致（`design/app-monitor/runtime-panel.html` 的 10% 虚线）。
 * 不在这里做「≥ 0.5% 就提醒」—— 一屏全是黄等于没有优先级。
 */
internal fun percentTone(percent: Float?): MonitorTone = when {
    percent == null -> MonitorTone.OK
    percent >= 10f -> MonitorTone.BAD
    percent >= 5f -> MonitorTone.WARN
    else -> MonitorTone.OK
}

/** 八段里最大那一段的下标；全是 0 / 空 → -1（面板不标主段）。并列取靠前（与日志 `*` 一致）。 */
internal fun dominantPartIndex(parts: DoubleArray?): Int {
    if (parts == null || parts.isEmpty()) return -1
    // 只统计前 8 段：FrameWatch 的原始数组第 9 项是 TOTAL_DURATION，
    // 面板的名字表只有 8 项（427 首版就是在这里 names[8] 越界闪退的）。
    val count = minOf(parts.size, 8)
    var idx = 0
    for (i in 0 until count) if (parts[i] > parts[idx]) idx = i
    return if (parts[idx] <= 0.0) -1 else idx
}

/** 一个数的显示：一位小数 + 单位，整数不补 `.0`（`16` 而不是 `16.0`）。 */
internal fun formatOneDecimal(value: Double): String =
    if (kotlin.math.abs(value - value.roundToInt()) < 0.05) value.roundToInt().toString()
    else String.format(Locale.US, "%.1f", value)

internal fun formatPercent(percent: Float?): String =
    if (percent == null) "—" else String.format(Locale.US, "%.1f", percent)

/** PSS 是 kB：< 1GB 用 MB 取整，≥ 1GB 用一位小数 GB（日志与面板同一口径）。 */
internal fun formatMemoryKb(kb: Long): String = when {
    kb <= 0L -> "—"
    kb < 1024L * 1024L -> "${kb / 1024L} MB"
    else -> String.format(Locale.US, "%.1f GB", kb / 1024.0 / 1024.0)
}

/** 可用内存：字节 → 一位小数 GB。 */
internal fun formatGb(bytes: Long): String =
    String.format(Locale.US, "%.1f GB", bytes / 1024.0 / 1024.0 / 1024.0)

/**
 * 方块列数：正常两列，**大字体或窄屏退单列**。
 *
 * 与 `docs/specs/app-monitor-design.md` §10.3 同一条：130% 时「164.7 ms」在 163dp 宽的方块里
 * 已经贴边，再放大必然裁切；340dp 以下同理。做成纯函数才能在 JVM 里钉边界。
 */
internal fun tileColumns(screenWidthDp: Int, fontScale: Float): Int =
    if (fontScale >= 1.3f || screenWidthDp < 340) 1 else 2

/** 复制诊断摘要要的输入（全部来自面板已经采到的值）。 */
internal data class DigestFacts(
    val version: String,
    val android: String,
    val hz: Double,
    val percent: Float?,
    val worstMs: Double,
    val dominant: String?,
    val pssKb: Long,
    val heapUsedMb: Long,
    val heapMaxMb: Long,
    val availGb: Double,
    val totalGb: Double,
    val threads: Int,
    val hangMs: Long,
    val errors: Int,
    val firstFrameMs: Double?,
)

/**
 * 复制出去的 4 行：给人贴到 issue / 聊天里的**最小现场**。
 *
 * 第一行版本，第二行帧，第三行内存，第四行运行；不含账号 / token / 页面标题。
 * 空值写成「未检查」而不是留空（否则读的人分不清「没有」和「没采到」）。
 */
internal fun diagnosticsDigest(f: DigestFacts): String {
    val frame = buildString {
        append("帧 ").append(formatOneDecimal(f.hz)).append("Hz")
        append(" · 超预算 ").append(formatPercent(f.percent)).append("%")
        append(" · 最慢 ").append(formatOneDecimal(f.worstMs)).append("ms")
        if (!f.dominant.isNullOrBlank()) append(" · ").append(f.dominant)
    }
    val memory = "内存 PSS ${formatMemoryKb(f.pssKb)} · 堆 ${f.heapUsedMb}/${f.heapMaxMb}MB" +
        " · 系统可用 ${formatOneDecimal(f.availGb)}/${formatOneDecimal(f.totalGb)}GB"
    val run = "线程 ${f.threads} · 卡顿 ${if (f.hangMs > 0) formatOneDecimal(f.hangMs / 1000.0) + "s" else "无"}" +
        " · 错误 ${f.errors} · 首帧 ${f.firstFrameMs?.let { formatOneDecimal(it) + "ms" } ?: "未检查"}"
    return listOf("应用监控 · ${f.version} · ${f.android}", frame, memory, run).joinToString("\n")
}
