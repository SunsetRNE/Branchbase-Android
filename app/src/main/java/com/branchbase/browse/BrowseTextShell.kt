package com.branchbase.browse

import com.branchbase.R
import com.branchbase.uikit.LocalizedText

/**
 * 壳映射：`:feature-browse` 的**共享键** [BrowseTextKey] → `:app` 的 `R.string`
 * （D6 裁决 ①，versionCode 445；B5c / versionCode 456 起只映射共享键）。
 *
 * ## 为什么映射在壳里、为什么只剩共享键
 *
 * 模块不碰 `:app` 的 `R`（`nonTransitiveRClass=true`，模块与 App 各有各的 R 类）。
 * B5c 按规格 §3.2 的「谁独占谁拥有」把两个目标页**独占**的 62 个键搬进了模块自己的 `res`
 * （[BrowseOwnedKey]，模块读自己的 `R`）—— 那些键不再由壳映射；这里只剩共享键
 * （`:app` 的页面与模块都要用同一句；B7a / versionCode 462 之后是 52 个 —— 计数条的两个结果单位
 * 改由模块按类型自己取，转成了独占键）。未来的 `:appLite`
 * 会有自己的一份映射表，`:feature-browse` 一行都不用改。
 *
 * ## 唯一映射点
 *
 * 全仓只有这一处 `when`（穷尽，新增**共享**键漏映射编译不过）；`BrowseTextShellTest` 另外钉住
 * 「每个共享键在 `values` / `values-en` 里都存在、中英值不同、且没有两个 key 映射到同一资源」，
 * 以及「独占键不再出现在这张表里」。
 *
 * 渲染仍走 `LocalizedText`（`:ui-kit`）：[toLocalizedText] 把 key + 参数（嵌套 [BrowseText] 递归）
 * 转成 `LocalizedText`，之后的解析、复数、原文透出全部复用既有能力。
 */
internal fun BrowseTextKey.res(): Int = when (this) {
    // ── 搜索 ──
    BrowseTextKey.SEARCH_ERROR_RATE_LIMITED -> R.string.search_error_rate_limited
    BrowseTextKey.SEARCH_ERROR_CAP_REACHED -> R.string.search_error_cap_reached
    BrowseTextKey.SEARCH_ERROR_VALIDATION -> R.string.search_error_validation
    BrowseTextKey.SEARCH_ERROR_UNAUTHORIZED -> R.string.search_error_unauthorized
    BrowseTextKey.SEARCH_ERROR_NO_RESPONSE -> R.string.search_error_no_response
    BrowseTextKey.SEARCH_ERROR_RAW -> R.string.search_error_raw
    // versionCode 459 / B6c：搜索页的只读渲染搬进模块后，壳的取数容器与模块共用的同一句
    BrowseTextKey.ACTION_CLEAR_SEARCH -> R.string.action_clear_search
    BrowseTextKey.ACTION_SEARCH -> R.string.action_search
    BrowseTextKey.ACTION_DONE -> R.string.action_done
    BrowseTextKey.LABEL_LANGUAGE -> R.string.label_language
    BrowseTextKey.LABEL_ALL_LANGUAGES -> R.string.label_all_languages

    // ── 热门仓库（versionCode 662：周期档位搬进模块，壳的取数容器经这张表读同一句） ──
    BrowseTextKey.TRENDING_SINCE_DAILY -> R.string.trending_since_daily
    BrowseTextKey.TRENDING_SINCE_WEEKLY -> R.string.trending_since_weekly
    BrowseTextKey.TRENDING_SINCE_MONTHLY -> R.string.trending_since_monthly

    // ── 仓库模型（账号与仓库的关系） ──
    BrowseTextKey.RELATION_OWN -> R.string.relation_own
    BrowseTextKey.RELATION_COLLABORATOR -> R.string.relation_collaborator
    BrowseTextKey.RELATION_FOREIGN -> R.string.relation_foreign
    BrowseTextKey.RELATION_NOT_COLLABORATOR -> R.string.relation_not_collaborator

    // ── 仓库页 tab ──
    BrowseTextKey.REPO_PAGE_OVERVIEW -> R.string.repo_page_overview
    BrowseTextKey.REPO_PAGE_CODE -> R.string.repo_page_code
    BrowseTextKey.REPO_PAGE_ISSUES -> R.string.repo_page_issues
    BrowseTextKey.REPO_PAGE_WORKFLOWS -> R.string.repo_page_workflows
    BrowseTextKey.REPO_PAGE_RELEASES -> R.string.repo_page_releases
    BrowseTextKey.REPO_PAGE_PULL_REQUESTS -> R.string.repo_page_pull_requests
    BrowseTextKey.REPO_PAGE_COMMITS -> R.string.repo_page_commits
    BrowseTextKey.REPO_PAGE_SETTINGS -> R.string.repo_page_settings
    BrowseTextKey.REPO_PAGE_MORE -> R.string.repo_page_more

    // ── Markdown 正文（versionCode 446 / B4a） ──
    BrowseTextKey.STATE_COMPLETED -> R.string.state_completed

    // ── Issue 详情只读内容（versionCode 454 / B5a） ──
    BrowseTextKey.ACTION_BACK -> R.string.action_back
    BrowseTextKey.ACTION_MORE -> R.string.action_more
    BrowseTextKey.ACTION_COPY_LINK -> R.string.action_copy_link
    BrowseTextKey.ACTION_OPEN_IN_BROWSER -> R.string.action_open_in_browser
    BrowseTextKey.ACTION_SHARE -> R.string.action_share
    BrowseTextKey.ACTION_EXPAND -> R.string.action_expand
    BrowseTextKey.ACTION_COLLAPSE -> R.string.action_collapse
    BrowseTextKey.FILTER_ALL -> R.string.filter_all
    BrowseTextKey.ERROR_LOAD_FAILED -> R.string.error_load_failed
    BrowseTextKey.ERROR_NO_BROWSER -> R.string.error_no_browser
    BrowseTextKey.TOAST_LINK_COPIED -> R.string.toast_link_copied

    // ── 列表分页页脚（versionCode 455 / B5b） ──
    BrowseTextKey.LIST_LOAD_MORE_FAILED -> R.string.list_load_more_failed
    BrowseTextKey.ACTION_RETRY -> R.string.action_retry
    BrowseTextKey.ACTION_LOAD_MORE -> R.string.action_load_more
    BrowseTextKey.STATE_LOADING -> R.string.state_loading

    // ── 仓库概览只读内容（versionCode 457 / B6a） ──
    BrowseTextKey.ACTION_STAR -> R.string.action_star
    BrowseTextKey.ACTION_FORK -> R.string.action_fork
    BrowseTextKey.LABEL_CONTRIBUTORS -> R.string.label_contributors
    BrowseTextKey.STATE_NO_CONTRIBUTORS -> R.string.state_no_contributors

    // ── 列表行卡（versionCode 458 / B6b） ──
    BrowseTextKey.ACTION_NEW_RELEASE -> R.string.action_new_release
    BrowseTextKey.LABEL_LATEST_RELEASE -> R.string.label_latest_release
    BrowseTextKey.LABEL_PRERELEASE -> R.string.label_prerelease
    BrowseTextKey.LABEL_DRAFT -> R.string.label_draft
    BrowseTextKey.STATE_CLOSED -> R.string.state_closed
    BrowseTextKey.STATE_MERGED -> R.string.state_merged

    // ── 相对时间（versionCode 458 / B6b） ──
    BrowseTextKey.RELATIVE_JUST_NOW -> R.string.relative_just_now

    // ── 首页 / 常用仓库页只读内容（versionCode 460 / B6d） ──
    // 模块的常用仓库页抽屉与仓库行读这两句，`:app` 的发布编辑 / 仓库卡 / 个人页 / 子页也还在用同一句
    BrowseTextKey.ACTION_REMOVE -> R.string.action_remove
    BrowseTextKey.STATE_NO_REPO_DESCRIPTION -> R.string.state_no_repo_description

    // ── 文件查看器只读块（versionCode 461 / B6e） ──
    // 模块的顶栏读这一句，`:app` 的发布页与本页的 git 气泡也还在用同一句
    BrowseTextKey.ACTION_EDIT -> R.string.action_edit
}

/**
 * 复数键（共享）→ `:app` 的 `R.plurals`（versionCode 457 / B6a）。
 *
 * 与 [BrowseTextKey.res] 分成两张表：复数键映射的是 `R.plurals` 而不是 `R.string`，
 * 混在一张穷尽 `when` 里就得按标志分派，「漏映射编译不过」这条保证会被 `else` 稀释。
 */
internal fun BrowsePluralKey.res(): Int = when (this) {
    BrowsePluralKey.LABEL_COMMIT_COUNT -> R.plurals.label_commit_count

    BrowsePluralKey.RELATIVE_MINUTES -> R.plurals.relative_minutes
    BrowsePluralKey.RELATIVE_HOURS -> R.plurals.relative_hours
    BrowsePluralKey.RELATIVE_DAYS -> R.plurals.relative_days
    BrowsePluralKey.RELATIVE_WEEKS -> R.plurals.relative_weeks
    BrowsePluralKey.RELATIVE_MONTHS -> R.plurals.relative_months
    BrowsePluralKey.RELATIVE_YEARS -> R.plurals.relative_years
}

/**
 * 模块文案 → `:app` 的 [LocalizedText]（参数里的嵌套 [BrowseText] 递归转）。
 *
 * 只服务共享键：独占键（[BrowseOwnedKey]）的字符串在模块自己的 `res` 里、由模块自己解析 ——
 * 壳拿到它说明有人把独占文案往壳里送（`:app` 构造乐观更新的时间线事件除外，那条路只进模块的数据、
 * 不经过这里），当场 `error` 比静默显示成 key 名好。
 */
internal fun BrowseText.toLocalizedText(): LocalizedText {
    val key = key
    require(key is BrowseTextKey) {
        "$key 的字符串在 :feature-browse 的 res 里（B5c 独占键），壳不再映射；请让模块自己解析"
    }
    return LocalizedText(key.res(), args.map { if (it is BrowseText) it.toLocalizedText() else it })
}
