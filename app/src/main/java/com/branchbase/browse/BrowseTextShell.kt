package com.branchbase.browse

import com.branchbase.R
import com.branchbase.ui.LocalizedText

/**
 * 壳映射：`:feature-browse` 的 [BrowseTextKey] → `:app` 的 `R.string`（D6 裁决 ①，versionCode 445）。
 *
 * ## 为什么映射在壳里
 *
 * 模块不碰 `R`（`nonTransitiveRClass=true`，模块与 App 各有各的 R 类），也不自带 `res`
 * （规格 §3.2：字符串按「谁独占谁拥有」随页面批次 B5 / B6 搬）。模块只返回 key，
 * **每个壳各自映射**成自己的资源 —— 未来的 `:appLite` 会有自己的一份（可以少映射几个 key，
 * 也可以换一套文案），`:feature-browse` 一行都不用改。
 *
 * ## 唯一映射点
 *
 * 全仓只有这一处 `when`（穷尽，新增 key 漏映射编译不过）；`BrowseTextShellTest` 另外钉住
 * 「每个 key 在 `values` / `values-en` 里都存在、中英值不同、且没有两个 key 映射到同一资源」。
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
    BrowseTextKey.RESULT_COUNT_ALL -> R.string.result_count_all
    BrowseTextKey.RESULT_COUNT_PARTIAL -> R.string.result_count_partial
    BrowseTextKey.SEARCH_LOAD_MORE_PROGRESS -> R.string.search_load_more_progress
    BrowseTextKey.LABEL_RESULTS -> R.string.label_results
    BrowseTextKey.LABEL_CODE_RESULTS -> R.string.label_code_results
    BrowseTextKey.SEARCH_TYPE_CODE -> R.string.search_type_code
    BrowseTextKey.SEARCH_TYPE_REPOS -> R.string.search_type_repos
    BrowseTextKey.SEARCH_TYPE_ISSUES -> R.string.search_type_issues
    BrowseTextKey.SEARCH_TYPE_PULLS -> R.string.search_type_pulls
    BrowseTextKey.SEARCH_TYPE_USERS -> R.string.search_type_users
    BrowseTextKey.SEARCH_TYPE_COMMITS -> R.string.search_type_commits
    BrowseTextKey.SEARCH_TYPE_TOPICS -> R.string.search_type_topics

    // ── 仓库模型 ──
    BrowseTextKey.BADGE_AUTHOR -> R.string.badge_author
    BrowseTextKey.BADGE_OWNER -> R.string.badge_owner
    BrowseTextKey.BADGE_MEMBER -> R.string.badge_member
    BrowseTextKey.BADGE_COLLABORATOR -> R.string.badge_collaborator
    BrowseTextKey.BADGE_CONTRIBUTOR -> R.string.badge_contributor
    BrowseTextKey.MERGE_HINT_CONFLICT -> R.string.merge_hint_conflict
    BrowseTextKey.MERGE_HINT_MISSING_BRANCH -> R.string.merge_hint_missing_branch
    BrowseTextKey.MERGE_HINT_CALCULATING -> R.string.merge_hint_calculating
    BrowseTextKey.MERGE_LOCAL_HINT_NO_LOCAL -> R.string.merge_local_hint_no_local
    BrowseTextKey.MERGE_LOCAL_HINT_FORK -> R.string.merge_local_hint_fork
    BrowseTextKey.MERGE_LOCAL_HINT_READY -> R.string.merge_local_hint_ready
    BrowseTextKey.RELATION_OWN -> R.string.relation_own
    BrowseTextKey.RELATION_COLLABORATOR -> R.string.relation_collaborator
    BrowseTextKey.RELATION_FOREIGN -> R.string.relation_foreign
    BrowseTextKey.RELATION_NOT_COLLABORATOR -> R.string.relation_not_collaborator
    BrowseTextKey.TIMELINE_LABEL_ADDED -> R.string.timeline_label_added
    BrowseTextKey.TIMELINE_LABEL_REMOVED -> R.string.timeline_label_removed
    BrowseTextKey.TIMELINE_ASSIGNED -> R.string.timeline_assigned
    BrowseTextKey.TIMELINE_UNASSIGNED -> R.string.timeline_unassigned
    BrowseTextKey.TIMELINE_CLOSED_NOT_PLANNED -> R.string.timeline_closed_not_planned
    BrowseTextKey.TIMELINE_CLOSED_COMPLETED -> R.string.timeline_closed_completed
    BrowseTextKey.TIMELINE_REOPENED -> R.string.timeline_reopened
    BrowseTextKey.TIMELINE_MILESTONED -> R.string.timeline_milestoned
    BrowseTextKey.TIMELINE_DEMILESTONED -> R.string.timeline_demilestoned
    BrowseTextKey.TIMELINE_RENAMED -> R.string.timeline_renamed
    BrowseTextKey.TIMELINE_REFERENCED_ISSUE -> R.string.timeline_referenced_issue
    BrowseTextKey.TIMELINE_REFERENCED_COMMIT -> R.string.timeline_referenced_commit
    BrowseTextKey.TIMELINE_CROSS_REFERENCED -> R.string.timeline_cross_referenced

    // ── 仓库页 tab ──
    BrowseTextKey.REPO_PAGE_OVERVIEW -> R.string.repo_page_overview
    BrowseTextKey.REPO_PAGE_CODE -> R.string.repo_page_code
    BrowseTextKey.REPO_PAGE_ISSUES -> R.string.repo_page_issues
    BrowseTextKey.REPO_PAGE_WORKFLOWS -> R.string.repo_page_workflows
    BrowseTextKey.REPO_PAGE_RELEASES -> R.string.repo_page_releases
    BrowseTextKey.REPO_PAGE_PULL_REQUESTS -> R.string.repo_page_pull_requests
    BrowseTextKey.REPO_PAGE_COMMITS -> R.string.repo_page_commits
    BrowseTextKey.REPO_PAGE_SETTINGS -> R.string.repo_page_settings

    // ── Markdown 正文（versionCode 446 / B4a） ──
    BrowseTextKey.STATE_COMPLETED -> R.string.state_completed
    BrowseTextKey.ACTION_COPY -> R.string.action_copy

    // ── Issue 详情只读内容（versionCode 454 / B5a） ──
    BrowseTextKey.ACTION_BACK -> R.string.action_back
    BrowseTextKey.ACTION_MORE -> R.string.action_more
    BrowseTextKey.ACTION_COPY_LINK -> R.string.action_copy_link
    BrowseTextKey.ACTION_OPEN_IN_BROWSER -> R.string.action_open_in_browser
    BrowseTextKey.ACTION_SHARE -> R.string.action_share
    BrowseTextKey.ACTION_SHARE_ISSUE -> R.string.action_share_issue
    BrowseTextKey.ACTION_SHOW_EARLIER -> R.string.action_show_earlier
    BrowseTextKey.ACTION_COLLAPSE -> R.string.action_collapse
    BrowseTextKey.ACTION_EXPAND_FULL_TEXT -> R.string.action_expand_full_text
    BrowseTextKey.ACTION_ADD_REACTION -> R.string.action_add_reaction
    BrowseTextKey.ACTION_COPY_COMMENT_LINK -> R.string.action_copy_comment_link
    BrowseTextKey.ACTION_COPY_MARKDOWN -> R.string.action_copy_markdown
    BrowseTextKey.ACTION_EDIT_COMMENT -> R.string.action_edit_comment
    BrowseTextKey.ACTION_DELETE_COMMENT -> R.string.action_delete_comment
    BrowseTextKey.FILTER_ALL -> R.string.filter_all
    BrowseTextKey.ISSUE_TIMELINE_COMMENTS_ONLY -> R.string.issue_timeline_comments_only
    BrowseTextKey.ISSUE_TIMELINE_EVENTS_ONLY -> R.string.issue_timeline_events_only
    BrowseTextKey.ISSUE_STATE_OPEN -> R.string.issue_state_open
    BrowseTextKey.ISSUE_STATE_CLOSED -> R.string.issue_state_closed
    BrowseTextKey.ISSUE_STATE_CLOSED_COMPLETED -> R.string.issue_state_closed_completed
    BrowseTextKey.ISSUE_STATE_CLOSED_NOT_PLANNED -> R.string.issue_state_closed_not_planned
    BrowseTextKey.LABEL_ISSUE_META -> R.string.label_issue_meta
    BrowseTextKey.LABEL_COMMENTED_AT -> R.string.label_commented_at
    BrowseTextKey.LABEL_COMMENT_ACTIONS -> R.string.label_comment_actions
    BrowseTextKey.LABEL_PLUS -> R.string.label_plus
    BrowseTextKey.SUFFIX_EDITED -> R.string.suffix_edited
    BrowseTextKey.ERROR_LOAD_FAILED -> R.string.error_load_failed
    BrowseTextKey.ERROR_NO_BROWSER -> R.string.error_no_browser
    BrowseTextKey.TOAST_LINK_COPIED -> R.string.toast_link_copied
    BrowseTextKey.TOAST_CODE_COPIED -> R.string.toast_code_copied
    BrowseTextKey.TOAST_COMMENT_LINK_COPIED -> R.string.toast_comment_link_copied
    BrowseTextKey.TOAST_MARKDOWN_COPIED -> R.string.toast_markdown_copied

    // ── PR / 提交详情只读内容（versionCode 455 / B5b） ──
    BrowseTextKey.ACTION_MERGE_THIS_PR -> R.string.action_merge_this_pr
    BrowseTextKey.ACTION_RESOLVE_LOCALLY -> R.string.action_resolve_locally
    BrowseTextKey.ACTION_EXPAND_FILE_DIFF -> R.string.action_expand_file_diff
    BrowseTextKey.LABEL_MERGE_INTENT -> R.string.label_merge_intent
    BrowseTextKey.LABEL_FILES_CHANGED_COUNT -> R.string.label_files_changed_count
    BrowseTextKey.LABEL_PULL_REVIEWS -> R.string.label_pull_reviews
    BrowseTextKey.LABEL_PULL_COMMENTS -> R.string.label_pull_comments
    BrowseTextKey.NOTE_PULL_PATCH_UNAVAILABLE -> R.string.note_pull_patch_unavailable
    BrowseTextKey.STATE_NO_PULL_COMMENTS -> R.string.state_no_pull_comments
    BrowseTextKey.STATE_REVIEW_APPROVED -> R.string.state_review_approved
    BrowseTextKey.STATE_REVIEW_CHANGES_REQUESTED -> R.string.state_review_changes_requested
    BrowseTextKey.STATE_REVIEW_DISMISSED -> R.string.state_review_dismissed
    BrowseTextKey.STATE_REVIEW_PENDING -> R.string.state_review_pending
    BrowseTextKey.STATE_REVIEW_COMMENTED -> R.string.state_review_commented

    // ── 列表分页页脚（versionCode 455 / B5b） ──
    BrowseTextKey.LIST_LOAD_MORE_FAILED -> R.string.list_load_more_failed
    BrowseTextKey.ACTION_RETRY -> R.string.action_retry
    BrowseTextKey.ACTION_LOAD_MORE -> R.string.action_load_more
    BrowseTextKey.STATE_LOADING -> R.string.state_loading
    BrowseTextKey.LABEL_LIST_ALL_LOADED -> R.string.label_list_all_loaded
}

/** 模块文案的资源 ID（`:app` 的单测按资源 ID 断言事件文案时用；渲染走 [toLocalizedText]）。 */
internal val BrowseText.res: Int get() = key.res()

/**
 * 模块文案 → `:app` 的 [LocalizedText]（参数里的嵌套 [BrowseText] 递归转）。
 *
 * 之后 `LocalizedText.resolve(context)` / `@Composable resolve()` 的行为与搬模块之前完全一致。
 */
internal fun BrowseText.toLocalizedText(): LocalizedText =
    LocalizedText(key.res(), args.map { if (it is BrowseText) it.toLocalizedText() else it })
