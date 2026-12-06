package com.branchbase.ui.search

import com.branchbase.browse.toLocalizedText
import com.branchbase.uikit.LocalizedText

/**
 * 搜索文案的**壳封装**（D6 裁决 ①，versionCode 445；B6c / versionCode 459 收窄）。
 *
 * `SearchQuery.kt` 搬进 `:feature-browse` 之后，文案函数返回模块侧的 `BrowseText`（key + 参数）；
 * 这里把**壳还在用**的那一个包回原来的名字与签名（返回 [LocalizedText]）。
 *
 * B6c（versionCode 459）把搜索页的只读渲染搬进模块之后，结果计数条与分页页脚由模块自己读文案，
 * 壳侧那三个薄封装（`resultCountText` / `loadMoreText` / `SearchType.labelRes`）连同
 * 「结果单位资源 → key」的登记表一起删掉 —— 主源集零调用方，按规格 §6 不留空壳。
 * 只剩错误分级这一句：它由壳的取数容器解析（`.resolve(context)`）。
 *
 * 逻辑（哪个条件给哪句话）只有模块里一份；这里只做 key → `:app` 资源的映射。
 */

/** 后端错误 → 用户能据此行动的一句话（原 `friendlySearchError`）。 */
internal fun friendlySearchError(raw: String?): LocalizedText = searchErrorText(raw).toLocalizedText()
