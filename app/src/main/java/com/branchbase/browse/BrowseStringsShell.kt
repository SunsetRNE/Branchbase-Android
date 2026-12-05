package com.branchbase.browse

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.branchbase.ui.resolve

/**
 * 壳实现：模块组合函数读文案的「key → 本壳资源」（versionCode 446 / B4a）。
 *
 * ## 与 [BrowseTextShell] 的分工
 *
 * [BrowseTextShell] 服务**模型层**（数据）：`BrowseText` → `LocalizedText`，解析由调用方按需做。
 * 本文件服务**组合函数**（当场要显示的字符串）：模块的 `MarkdownBody` / `IssueDetailContent`
 * 读 [LocalBrowseStrings] 拿到 key，这里用 `stringResource` 换成当前语言的文案。
 * 两者共用同一张 key → `R.string` 的映射表（[BrowseTextKey.res]），所以不会出现两套口径。
 *
 * ## 在哪里 provide
 *
 * `MainActivity` 的 `setContent` 里（`BranchbaseTheme` **之外**）provide 一次 —— B4c2 起主题层搬进了
 * `:ui-kit`，底座不能再 provide 上层模块的接口。模块里所有组合函数都能读到；接线由
 * `BrowseStringsWiringTest` 钉住。
 */
internal object AppBrowseStrings : BrowseStrings {

    @Composable
    override fun text(key: BrowseTextKey): String = stringResource(key.res())

    /** 带参数：语序由本壳的资源决定（`%1$s` / `%2$d`），模块不拼字符串。 */
    @Composable
    override fun text(key: BrowseTextKey, vararg args: Any): String = stringResource(key.res(), *args)

    /** 模型层文案（时间线事件行）：与 `BrowseText.resolve()` 同一条解析路径。 */
    @Composable
    override fun text(text: BrowseText): String = text.toLocalizedText().resolve()
}
