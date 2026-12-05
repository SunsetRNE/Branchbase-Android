package com.branchbase.browse

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/**
 * 壳实现：模块组合函数读文案时的「key → 本壳资源」（versionCode 446 / B4a）。
 *
 * ## 与 [BrowseTextShell] 的分工
 *
 * [BrowseTextShell] 服务**模型层**（数据）：`BrowseText` → `LocalizedText`，解析由调用方按需做。
 * 本文件服务**组合函数**（当场要显示的字符串）：模块的 `MarkdownBody` 读
 * [LocalBrowseStrings] 拿到 key，这里用 `stringResource` 换成当前语言的文案。
 * 两者共用同一张 key → `R.string` 的映射表（[BrowseTextKey.res]），所以不会出现两套口径。
 *
 * ## 在哪里 provide
 *
 * 根组合 `BranchbaseTheme`（`ui/theme/Theme.kt`）里 provide 一次 —— 模块里所有组合函数
 * 都能读到，`:app` 的调用点零改动。接线由 `BrowseStringsWiringTest` 钉住。
 */
internal object AppBrowseStrings : BrowseStrings {

    @Composable
    override fun text(key: BrowseTextKey): String = stringResource(key.res())
}
