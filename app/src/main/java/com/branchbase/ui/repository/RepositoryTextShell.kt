package com.branchbase.ui.repository

import android.content.Context
import androidx.compose.runtime.Composable
import com.branchbase.browse.BrowseText
import com.branchbase.browse.res
import com.branchbase.browse.toLocalizedText
import com.branchbase.ui.resolve

/**
 * 仓库模型的**壳映射**（D6 裁决 ①，versionCode 445）。
 *
 * `RepositoryModels.kt` / `RepoDeepLink.kt` 搬进 `:feature-browse` 之后，模型层不再返回
 * `@StringRes Int` / `LocalizedText`，而是返回模块侧的 key（`BrowseTextKey` / `BrowseText`）。
 * 这里把它们映射回 `:app` 的资源 ID，**用与搬走之前相同的名字**：
 *
 * | 模块侧 | 壳侧（本文件） | 调用点 |
 * |---|---|---|
 * | `BrowseText` | `.res`（在 `browse/BrowseTextShell.kt`）/ `.resolve(context)` / `@Composable .resolve()` | `IssueDetailScreen` 的 `entry.text.resolve(context)` |
 * | `RepoPage.labelKey` | `RepoPage.labelRes` | 仓库壳 3 处 + 气泡 |
 * | `RepoRelation.labelKey` | `RepoRelation.labelRes` | `SubPageScreens` 的关系徽章 |
 * | `CommentItem.badgeKey` | `CommentItem.badgeRes` | `IssueDetailScreen` 的评论头 |
 * | `pullMergeHintKey` | `pullMergeHintRes` | `RepositoryDetailScreens` |
 * | `pullLocalResolveHintKey` | `pullLocalResolveHintRes` | 同上 |
 *
 * 都是 `internal`（只给 `:app` 自己用）；`:appLite` 会有自己的一份映射。
 */

/** 模块文案 → 当前界面语言的一句话（与 `LocalizedText.resolve(context)` 同口径）。 */
internal fun BrowseText.resolve(context: Context): String = toLocalizedText().resolve(context)

/** 在 `@Composable` 里解析模块文案（省掉每个调用点一行 `LocalContext.current`）。 */
@Composable
internal fun BrowseText.resolve(): String = toLocalizedText().resolve()

/** 仓库页 tab 的显示文案（跟随界面语言；日志用的 `logLabel` 仍在模块里固定中文）。 */
internal val RepoPage.labelRes: Int get() = labelKey.res()

/** 账号与仓库关系的徽章文案。 */
internal val RepoRelation.labelRes: Int get() = labelKey.res()

/** 评论徽章（作者 / 协作者身份）；没有徽章时为 null。 */
internal val CommentItem.badgeRes: Int? get() = badgeKey?.res()

/** 「合并」入口下方那句说明（入口露出时才有意义）；可合并时为 null。 */
internal fun pullMergeHintRes(mergeable: Boolean?, headRef: String, baseRef: String): Int? =
    pullMergeHintKey(mergeable, headRef, baseRef)?.res()

/** 「拉到本地解决」置灰的那一句理由；不适用时为 null。 */
internal fun pullLocalResolveHintRes(
    mergeable: Boolean?,
    localRepoExists: Boolean,
    headRepoFullName: String,
    headRef: String,
    ownerRepo: String,
): Int? = pullLocalResolveHintKey(mergeable, localRepoExists, headRepoFullName, headRef, ownerRepo)?.res()
