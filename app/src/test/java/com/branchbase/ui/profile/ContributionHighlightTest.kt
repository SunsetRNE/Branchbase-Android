package com.branchbase.ui.profile

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 贡献墙「区间外压暗」的口径钉子（工单 413 / review #4 P0-5）。
 *
 * 改前：`isOutside` 在 Canvas 的 draw lambda 里逐格 `SimpleDateFormat.parse` + `copy(alpha)`，
 * 筛选 7/30/365 天时每帧 210（视口内列）～371（整面墙）次；默认 `highlightDays == null`
 * 时首行就 return（0 次）—— 所以这条不是「默认每帧都在算」，而是「一开筛选就每帧都在算」。
 *
 * 改后：截止日期在**组合期**算一次，绘制期只做 `yyyy-MM-dd` 的字典序比较。这里同时钉两件事：
 *  1. 新判定与旧实现**逐日等价**（字典序 = 时间序，且边界含截止日）；
 *  2. 源码形状：绘制期不许再把日期解析加回来（回退后功能完全正常、帧耗时只有真机看得见）。
 */
class ContributionHighlightTest {

    private val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val dayMs = 24L * 60 * 60 * 1000

    /** 改前的实现，只留在测试里做等价对照（`now` 是逐帧取的毫秒）。 */
    private fun legacyIsOutside(date: String, highlightDays: Int, now: Long): Boolean {
        val t = runCatching { fmt.parse(date)?.time ?: 0L }.getOrDefault(0L)
        return t > 0 && (now - t) / dayMs >= highlightDays
    }

    /** 本地时区的某天某时（与线上 `SimpleDateFormat` 用同一个默认时区）。 */
    private fun at(date: String, plusMs: Long = 0): Long = fmt.parse(date)!!.time + plusMs

    @Test
    fun `区间外判定与旧实现逐日等价`() {
        // 覆盖：零点 / 正午 / 23:59:59 / 闰日 / 月初 —— 边界最容易差一天
        val nows = listOf(
            at("2026-12-03"),
            at("2026-12-03", 12 * 3_600_000L),
            at("2026-12-03", 23 * 3_600_000L + 59 * 60_000L + 59_000L),
            at("2024-02-29", 23 * 3_600_000L),
            at("2026-03-01", 1_000L),
        )
        for (now in nows) {
            for (days in listOf(7, 30, 365)) {
                val cutoff = cutoffDate(days, now)
                for (offset in -400..400) {
                    val date = fmt.format(Date(now + offset * dayMs))
                    assertEquals(
                        "判定漂移：now=$now days=$days date=$date cutoff=$cutoff",
                        legacyIsOutside(date, days, now),
                        isOutsideDate(date, cutoff),
                    )
                }
            }
        }
    }

    @Test
    fun `截止日当天算区间外且只差一天就翻转`() {
        val now = at("2026-12-03", 12 * 3_600_000L)
        val cutoff = cutoffDate(7, now)
        assertEquals("7 天前的那一天", "2026-11-26", cutoff)
        assertTrue("截止日当天要压暗（旧口径 (now - t) / DAY >= 7）", isOutsideDate("2026-11-26", cutoff))
        assertFalse("晚一天就不该压暗", isOutsideDate("2026-11-27", cutoff))
    }

    @Test
    fun `没有区间筛选时一次都不压暗`() {
        assertFalse(isOutsideDate("2020-01-01", null))
        assertFalse(isOutsideDate("2027-01-01", null))
    }

    @Test
    fun `绘制期不再解析日期`() {
        val file = File("src/main/java/com/branchbase/ui/profile/ContributionWall.kt")
        assertTrue("源文件不在这里（单测工作目录应为 app 模块根）", file.isFile)
        val src = file.readText()
        assertFalse(
            "draw lambda 里又出现了 SimpleDateFormat.parse —— 开筛选时每帧 210~371 次解析会回来",
            src.contains("DATE_FMT.parse"),
        )
        assertFalse(
            "逐格判定 isOutside(date, highlightDays, now) 又把日期算术放回了绘制期",
            src.contains("isOutside("),
        )
        // 两个墙（一年 / 半年）都必须走同一份预算好的截止日期
        assertEquals(
            "一年墙与半年墙都要用 isOutsideDate(day.date, cutoff)",
            2,
            Regex("""isOutsideDate\(day\.date, cutoff\)""").findAll(src).count(),
        )
    }
}
