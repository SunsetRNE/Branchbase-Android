package com.branchbase.ui.repository

import androidx.compose.runtime.Composable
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
