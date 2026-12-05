package com.branchbase.ui.repository

import com.branchbase.browse.res

/**
 * 仓库模型的**壳映射**（D6 裁决 ①，versionCode 445）。
 *
 * `RepositoryModels.kt` / `RepoDeepLink.kt` 搬进 `:feature-browse` 之后，模型层不再返回
 * `@StringRes Int` / `LocalizedText`，而是返回模块侧的 key。这里把**共享键**映射回 `:app` 的资源 ID，
 * **用与搬走之前相同的名字**：
 *
 * | 模块侧 | 壳侧（本文件） | 调用点 |
 * |---|---|---|
 * | `RepoPage.labelKey` | `RepoPage.labelRes` | 仓库壳 3 处 + 气泡 |
 * | `RepoRelation.labelKey` | `RepoRelation.labelRes` | `SubPageScreens` 的关系徽章 |
 *
 * ## B5c（versionCode 456）起删掉的三样
 *
 * 评论徽章（`CommentItem.badgeKey`）、合并提示（`pullMergeHintKey` / `pullLocalResolveHintKey`）与
 * 时间线事件文案（`TimelineEntry.Event.text`）都是**独占键**：只在模块里渲染，字符串搬进了模块自己的
 * `res`、模块读自己的 `R`。所以 `CommentItem.badgeRes` 没有调用方（徽章 B5a 起就在模块里画），
 * `BrowseText.resolve(context)` / `@Composable BrowseText.resolve()` 也没有调用方（时间线 B5a 起在
 * 模块里解析）—— 一并删掉，不留空壳（规格 §6）。
 *
 * 都是 `internal`（只给 `:app` 自己用）；`:appLite` 会有自己的一份映射。
 */

/** 仓库页 tab 的显示文案（跟随界面语言；日志用的 `logLabel` 仍在模块里固定中文）。 */
internal val RepoPage.labelRes: Int get() = labelKey.res()

/** 账号与仓库关系的徽章文案。 */
internal val RepoRelation.labelRes: Int get() = labelKey.res()
