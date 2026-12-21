package com.branchbase.ui.repository

import com.branchbase.browse.BrowsePluralKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 相对时间（[relativeTimeOf]）的模块侧钉子（versionCode 458 / B6b）。
 *
 * 断言**键与数量**，不断言文案：措辞改一次不该让这里假红；「哪一档走哪个复数键」与
 * 「数量是不是按分钟 / 小时 / 天折算」才是这里要钉的东西。
 *
 * 「现在」由调用方传进来，所以整条链是纯函数 —— 不依赖系统时钟。
 */
class RelativeTimeTest {

    private val now = 1_800_000_000_000L

    private fun isoOf(deltaMs: Long): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        return f.format(java.util.Date(now - deltaMs))
    }

    @Test
    fun `一分钟内是刚刚`() {
        assertEquals(RelativeTime.JustNow, relativeTimeOf(isoOf(30_000), now))
        // 阈值边界：恰好一分钟就不是「刚刚」了
        assertTrue(relativeTimeOf(isoOf(JUST_NOW_MS), now) is RelativeTime.Plural)
    }

    @Test
    fun `分钟小时天各自走自己的复数键`() {
        val fiveMin = relativeTimeOf(isoOf(5 * 60_000), now) as RelativeTime.Plural
        assertEquals(BrowsePluralKey.RELATIVE_MINUTES, fiveMin.key)
        assertEquals(5, fiveMin.quantity)
        assertEquals(listOf(5L), fiveMin.args)

        val threeHours = relativeTimeOf(isoOf(3 * 3_600_000), now) as RelativeTime.Plural
        assertEquals(BrowsePluralKey.RELATIVE_HOURS, threeHours.key)
        assertEquals(3, threeHours.quantity)

        val twoDays = relativeTimeOf(isoOf(50 * 3_600_000), now) as RelativeTime.Plural
        assertEquals(BrowsePluralKey.RELATIVE_DAYS, twoDays.key)
        assertEquals(2, twoDays.quantity)
    }

    @Test
    fun `解析失败原样透出时间戳`() {
        assertEquals(RelativeTime.Raw("not a timestamp"), relativeTimeOf("not a timestamp", now))
        // 小数秒：模板以字面 Z 收尾，整串解析失败 —— 宁可显示原文，也不要「1970 年」
        assertEquals(RelativeTime.Raw("2026-01-01T00:00:00.123Z"), relativeTimeOf("2026-01-01T00:00:00.123Z", now))
    }

    // ── 文件树右列（treeAgeOf，2026-12-21）：对齐 GitHub 网页端，多周 / 月 / 年三档 ──

    private val minute = 60_000L
    private val hour = 60 * minute
    private val day = 24 * hour

    private fun pluralOf(ms: Long): TreeAge.Plural = treeAgeOf(now - ms, now) as TreeAge.Plural

    @Test
    fun `文件树右列_分钟小时天与通用相对时间同键`() {
        assertEquals(TreeAge.JustNow, treeAgeOf(now - 30_000, now))
        val fiveMin = pluralOf(5 * minute)
        assertEquals(BrowsePluralKey.RELATIVE_MINUTES, fiveMin.key)
        assertEquals(5, fiveMin.quantity)
        val threeHours = pluralOf(3 * hour)
        assertEquals(BrowsePluralKey.RELATIVE_HOURS, threeHours.key)
        assertEquals(3, threeHours.quantity)
        val fourDays = pluralOf(4 * day)
        assertEquals(BrowsePluralKey.RELATIVE_DAYS, fourDays.key)
        assertEquals(4, fourDays.quantity)
    }

    @Test
    fun `文件树右列_跨周跨月跨年`() {
        assertEquals(TreeAge.LastWeek, treeAgeOf(now - 7 * day, now))
        assertEquals(TreeAge.LastWeek, treeAgeOf(now - 10 * day, now))
        val twoWeeks = pluralOf(14 * day)
        assertEquals(BrowsePluralKey.RELATIVE_WEEKS, twoWeeks.key)
        assertEquals(2, twoWeeks.quantity)
        assertEquals(3, pluralOf(21 * day).quantity)
        assertEquals(TreeAge.LastMonth, treeAgeOf(now - 30 * day, now))
        val threeMonths = pluralOf(90 * day)
        assertEquals(BrowsePluralKey.RELATIVE_MONTHS, threeMonths.key)
        assertEquals(3, threeMonths.quantity)
        assertEquals(TreeAge.LastYear, treeAgeOf(now - 365 * day, now))
        val twoYears = pluralOf(800 * day)
        assertEquals(BrowsePluralKey.RELATIVE_YEARS, twoYears.key)
        assertEquals(2, twoYears.quantity)
    }

    @Test
    fun `文件树右列_边界不串档`() {
        // 6.5 天四舍五入是 7 —— 但「上周」那一档从 7 天才开，夹在 6，否则会冒出「7 天前」紧挨着「上周」
        val sixDays = pluralOf(6 * day + 12 * hour)
        assertEquals(BrowsePluralKey.RELATIVE_DAYS, sixDays.key)
        assertEquals(6, sixDays.quantity)
        // 59.5 分钟同理夹在 59
        val fiftyNine = pluralOf(59 * minute + 30_000)
        assertEquals(BrowsePluralKey.RELATIVE_MINUTES, fiftyNine.key)
        assertEquals(59, fiftyNine.quantity)
        // 时钟偏差：时间戳在「现在」之后按「刚刚」算，不出负数
        assertEquals(TreeAge.JustNow, treeAgeOf(now + 5 * minute, now))
    }
}
