package com.branchbase.ui.search

import androidx.annotation.StringRes
import com.branchbase.R
import com.branchbase.browse.BrowseText
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.res
import com.branchbase.browse.toLocalizedText
import com.branchbase.ui.LocalizedText

/**
 * 搜索文案的**壳封装**（D6 裁决 ①，versionCode 445）。
 *
 * `SearchQuery.kt` 搬进 `:feature-browse` 之后，三个文案函数返回模块侧的 [BrowseText]（key + 参数）；
 * 这里把它们包回原来的名字与签名（返回 [LocalizedText]），所以 `SearchScreen.kt` 与既有单测
 * **一行未改**，资源 ID 的断言也仍然成立。
 *
 * 逻辑（哪个条件给哪句话）只有模块里一份；这里只做 key → `:app` 资源的映射。
 */

/** 后端错误 → 用户能据此行动的一句话（原 `friendlySearchError`）。 */
internal fun friendlySearchError(raw: String?): LocalizedText = searchErrorText(raw).toLocalizedText()

/** 结果计数文案（原 `resultCountText`）；单位由调用方给资源 ID，这里翻成模块的 key。 */
internal fun resultCountText(total: Long, shown: Int, @StringRes unitRes: Int): LocalizedText =
    searchResultCountText(total, shown, BrowseText(unitKeyOf(unitRes))).toLocalizedText()

/** 底部「加载更多」的文案（原 `loadMoreText`）。 */
internal fun loadMoreText(shown: Int, total: Long): LocalizedText =
    searchLoadMoreText(shown, total).toLocalizedText()

/** 搜索页 Tab 的展示名（模块只给 key，这里映射成 `:app` 的资源）。 */
internal val SearchType.labelRes: Int get() = labelKey.res()

/**
 * 结果单位资源 → 模块 key。
 *
 * 只有两个单位（通用「结果」与代码搜索的「代码结果」）。新增单位要在这里登记，
 * 否则宁可在开发期 `error` 也不要静默错映射 —— 静默错映射是「英文界面里冒出中文」那一类。
 */
private fun unitKeyOf(@StringRes unitRes: Int): BrowseTextKey = when (unitRes) {
    R.string.label_results -> BrowseTextKey.LABEL_RESULTS
    R.string.label_code_results -> BrowseTextKey.LABEL_CODE_RESULTS
    else -> error("结果单位资源没有登记到 BrowseTextKey：$unitRes（见 SearchTextShell.kt）")
}
