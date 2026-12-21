package com.branchbase.ui.repository

import androidx.compose.runtime.Composable
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowsePluralKey
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.browse.browseTextPlural

/**
 * 相对时间（「刚刚 / N 分钟前 / N 小时前 / N 天前」）的**模块侧真源**（versionCode 458 / B6b）。
 *
 * ## 为什么搬进来
 *
 * 列表的行卡（议题 / PR / 提交 / 发布）每一行都要显示一个相对时间，搬进模块之后行卡自己算。
 * 原来那个函数返回的是「资源 ID + 参数」的壳侧文案模型，模块造不出来（模块不碰壳的资源）；
 * 所以这里改成返回**键**：一句话的键、复数键 + 数量、或者解析失败时的原文。
 *
 * 逻辑只有这一份：模块里的页面（列表行卡、首页活动、Issue / PR / 提交详情）都直接读
 * [relativeTimeText]，不再由壳注入「资源 ID + 参数」形态的函数（versionCode 462 / B7a 起）。
 * 壳里还需要那个形态的三个调用点（工作流页 / 发布页 / 凭据页把它嵌进另一句话里）经壳侧那个薄封装
 * 转一道，薄封装只是键 → 壳资源的映射。
 *
 * ## 为什么复数键单独一张表
 *
 * 「N 分钟前」是复数资源（英文要分 `1 minute ago` / `2 minutes ago`），与普通一句话不是同一张表；
 * 键的族与读法见 `browse/BrowseText.kt`。
 */

/** 「刚刚」的阈值：一分钟内。提出来是为了让 [relativeTimeOf] 与调用方（如「上次使用」那一档）共用**同一个判据** —— 调用方需要知道"是不是刚刚"，但不该去比对输出文案。 */
const val JUST_NOW_MS = 60_000L

/**
 * 一段相对时间的三种形态：普通一句话 / 复数 + 数量 / 解析失败原样透出。
 *
 * 解析失败**原样透出**原文 —— 宁可显示原始时间戳，也不要空一格或显示「1970 年」。
 */
sealed interface RelativeTime {

    /** 一分钟内：一句不带参数的话。 */
    data object JustNow : RelativeTime

    /** 分钟 / 小时 / 天：复数资源 + 数量（参数与数量同值，语序由资源决定）。 */
    data class Plural(
        val key: BrowsePluralKey,
        val quantity: Int,
        val args: List<Any>,
    ) : RelativeTime

    /** 时间戳解析失败：原样透出。 */
    data class Raw(val iso: String) : RelativeTime
}

/**
 * ISO-8601 UTC → 相对时间的**键**（纯函数，可单测）。
 *
 * @param nowMs 「现在」的时间戳；默认取系统时间，测试里传固定值。
 */
fun relativeTimeOf(iso: String, nowMs: Long = System.currentTimeMillis()): RelativeTime = runCatching {
    val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }
    val e = f.parse(iso)?.time ?: return@runCatching RelativeTime.Raw(iso)
    val elapsed = nowMs - e
    val m = elapsed / 60000
    when {
        elapsed < JUST_NOW_MS -> RelativeTime.JustNow
        m < 60 -> RelativeTime.Plural(BrowsePluralKey.RELATIVE_MINUTES, m.toInt(), listOf(m))
        m < 1440 -> RelativeTime.Plural(BrowsePluralKey.RELATIVE_HOURS, (m / 60).toInt(), listOf(m / 60))
        else -> RelativeTime.Plural(BrowsePluralKey.RELATIVE_DAYS, (m / 1440).toInt(), listOf(m / 1440))
    }
}.getOrElse { RelativeTime.Raw(iso) }

/** 模块里的行卡读相对时间的入口：键 → 当前语言的一句话。 */
@Composable
fun relativeTimeText(iso: String): String = when (val t = relativeTimeOf(iso)) {
    RelativeTime.JustNow -> browseText(BrowseTextKey.RELATIVE_JUST_NOW)
    is RelativeTime.Plural -> browseTextPlural(t.key, t.quantity, *t.args.toTypedArray())
    is RelativeTime.Raw -> t.iso
}

// ── 文件树右列：GitHub 网页端那一套分档（2026-12-21） ──

private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 60 * MINUTE_MS
private const val DAY_MS = 24 * HOUR_MS
private const val WEEK_MS = 7 * DAY_MS
private const val MONTH_MS = 30 * DAY_MS
private const val YEAR_MS = 365 * DAY_MS

/**
 * 文件树右列那一格的档位。
 *
 * 分钟 / 小时 / 天与通用相对时间（[RelativeTime]）共用复数键；周 / 月 / 年是这一列多出来的三档 ——
 * 它要读的是「多久没动过」，跨周之后「73 天前」已经没有「2 个月前」好读。
 * 数量为 1 的周 / 月 / 年不写数字（「上周 / 上个月 / 去年」），所以那三个复数键只会拿到 ≥ 2 的数量。
 */
sealed interface TreeAge {

    /** 一分钟内。 */
    data object JustNow : TreeAge

    /** 分钟 / 小时 / 天 / 周 / 月 / 年：复数资源 + 数量（参数与数量同值，语序由资源决定）。 */
    data class Plural(
        val key: BrowsePluralKey,
        val quantity: Int,
        val args: List<Any>,
    ) : TreeAge

    /** 7–10 天。 */
    data object LastWeek : TreeAge

    /** 30–44 天。 */
    data object LastMonth : TreeAge

    /** 365–547 天。 */
    data object LastYear : TreeAge
}

/**
 * 时间戳（毫秒）→ [TreeAge]（纯函数，可单测）。
 *
 * 分档与取整照 GitHub 网页端 `relative-time` 的口径：分钟 / 小时 / 天四舍五入；
 * 7 天起按周（1 → 上周），30 天起按月（1 → 上个月），365 天起按年（1 → 去年）。
 * 时间戳在「现在」之后（时钟偏差）按「刚刚」算，不出负数。
 *
 * @param nowMs 「现在」的时间戳；默认取系统时间，测试里传固定值。
 */
fun treeAgeOf(ms: Long, nowMs: Long = System.currentTimeMillis()): TreeAge {
    val elapsed = nowMs - ms
    if (elapsed < JUST_NOW_MS) return TreeAge.JustNow
    fun rounded(unit: Long, max: Long): Long = ((elapsed + unit / 2) / unit).coerceIn(1L, max)
    fun counted(key: BrowsePluralKey, n: Long): TreeAge.Plural = TreeAge.Plural(key, n.toInt(), listOf(n))
    return when {
        elapsed < HOUR_MS -> counted(BrowsePluralKey.RELATIVE_MINUTES, rounded(MINUTE_MS, 59))
        elapsed < DAY_MS -> counted(BrowsePluralKey.RELATIVE_HOURS, rounded(HOUR_MS, 23))
        elapsed < WEEK_MS -> counted(BrowsePluralKey.RELATIVE_DAYS, rounded(DAY_MS, 6))
        elapsed < MONTH_MS -> rounded(WEEK_MS, 4).let { if (it == 1L) TreeAge.LastWeek else counted(BrowsePluralKey.RELATIVE_WEEKS, it) }
        elapsed < YEAR_MS -> rounded(MONTH_MS, 12).let { if (it == 1L) TreeAge.LastMonth else counted(BrowsePluralKey.RELATIVE_MONTHS, it) }
        else -> rounded(YEAR_MS, Long.MAX_VALUE).let { if (it == 1L) TreeAge.LastYear else counted(BrowsePluralKey.RELATIVE_YEARS, it) }
    }
}

/** 文件树右列读这一格的入口：时间戳（毫秒，0 = 未知由调用方留空）→ 当前语言的一句话。 */
@Composable
fun treeAgeText(ms: Long): String = when (val t = treeAgeOf(ms)) {
    TreeAge.JustNow -> browseText(BrowseTextKey.RELATIVE_JUST_NOW)
    is TreeAge.Plural -> browseTextPlural(t.key, t.quantity, *t.args.toTypedArray())
    TreeAge.LastWeek -> browseText(BrowseOwnedKey.RELATIVE_LAST_WEEK)
    TreeAge.LastMonth -> browseText(BrowseOwnedKey.RELATIVE_LAST_MONTH)
    TreeAge.LastYear -> browseText(BrowseOwnedKey.RELATIVE_LAST_YEAR)
}
