package com.branchbase.browse

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/**
 * 模块**独占**文案的解析（versionCode 456 / B5c）。
 *
 * ## 为什么独占键读模块自己的 `R`
 *
 * 规格 §3.2 的「谁独占谁拥有」：两个目标页独占的 62 个键已经成对搬进模块的 `res`
 * （`values` / `values-en`），`:app` 的页面不再引用它们 —— 模块组合函数直接读自己的 `R`
 * （`nonTransitiveRClass=true`，模块与 App 各有各的 R 类，资源合并后由 AGP 回填 ID）。
 * 共享键（`:app` 的页面还在用同一句）没有搬，仍经 [LocalBrowseStrings] 由壳映射。
 *
 * ## 为什么组合函数只认 [browseText]
 *
 * 搬之前模块组合函数读文案一律是 `LocalBrowseStrings.current.text(key)`（B4a 立的规矩）。
 * 现在 key 有两族，读文案的入口就收成一处：[browseText] 按 key 的族分派 ——
 * 独占键 → 模块自己的资源，共享键 → 壳。这样「某个键的字符串到底在哪」只有一个答案，
 * 也不会有人在页面里手滑把共享键写死成模块资源（那样 `:appLite` 换一套文案就漏了一句）。
 */
internal val BrowseOwnedKey.res: Int get() = when (this) {
    BrowseOwnedKey.ACTION_COPY -> R.string.action_copy

    BrowseOwnedKey.ACTION_SHARE_ISSUE -> R.string.action_share_issue
    BrowseOwnedKey.ACTION_SHOW_EARLIER -> R.string.action_show_earlier
    BrowseOwnedKey.ACTION_EXPAND_FULL_TEXT -> R.string.action_expand_full_text
    BrowseOwnedKey.ACTION_ADD_REACTION -> R.string.action_add_reaction
    BrowseOwnedKey.ACTION_COPY_COMMENT_LINK -> R.string.action_copy_comment_link
    BrowseOwnedKey.ACTION_COPY_MARKDOWN -> R.string.action_copy_markdown
    BrowseOwnedKey.ACTION_EDIT_COMMENT -> R.string.action_edit_comment
    BrowseOwnedKey.ACTION_DELETE_COMMENT -> R.string.action_delete_comment
    BrowseOwnedKey.ISSUE_TIMELINE_COMMENTS_ONLY -> R.string.issue_timeline_comments_only
    BrowseOwnedKey.ISSUE_TIMELINE_EVENTS_ONLY -> R.string.issue_timeline_events_only
    BrowseOwnedKey.ISSUE_STATE_OPEN -> R.string.issue_state_open
    BrowseOwnedKey.ISSUE_STATE_CLOSED -> R.string.issue_state_closed
    BrowseOwnedKey.ISSUE_STATE_CLOSED_COMPLETED -> R.string.issue_state_closed_completed
    BrowseOwnedKey.ISSUE_STATE_CLOSED_NOT_PLANNED -> R.string.issue_state_closed_not_planned
    BrowseOwnedKey.LABEL_ISSUE_META -> R.string.label_issue_meta
    BrowseOwnedKey.LABEL_COMMENTED_AT -> R.string.label_commented_at
    BrowseOwnedKey.LABEL_COMMENT_ACTIONS -> R.string.label_comment_actions
    BrowseOwnedKey.LABEL_PLUS -> R.string.label_plus
    BrowseOwnedKey.SUFFIX_EDITED -> R.string.suffix_edited
    BrowseOwnedKey.TOAST_CODE_COPIED -> R.string.toast_code_copied
    BrowseOwnedKey.TOAST_COMMENT_LINK_COPIED -> R.string.toast_comment_link_copied
    BrowseOwnedKey.TOAST_MARKDOWN_COPIED -> R.string.toast_markdown_copied

    BrowseOwnedKey.ACTION_MERGE_THIS_PR -> R.string.action_merge_this_pr
    BrowseOwnedKey.ACTION_RESOLVE_LOCALLY -> R.string.action_resolve_locally
    BrowseOwnedKey.ACTION_EXPAND_FILE_DIFF -> R.string.action_expand_file_diff
    BrowseOwnedKey.LABEL_MERGE_INTENT -> R.string.label_merge_intent
    BrowseOwnedKey.LABEL_FILES_CHANGED_COUNT -> R.string.label_files_changed_count
    BrowseOwnedKey.LABEL_PULL_REVIEWS -> R.string.label_pull_reviews
    BrowseOwnedKey.LABEL_PULL_COMMENTS -> R.string.label_pull_comments
    BrowseOwnedKey.NOTE_PULL_PATCH_UNAVAILABLE -> R.string.note_pull_patch_unavailable
    BrowseOwnedKey.STATE_NO_PULL_COMMENTS -> R.string.state_no_pull_comments
    BrowseOwnedKey.STATE_REVIEW_APPROVED -> R.string.state_review_approved
    BrowseOwnedKey.STATE_REVIEW_CHANGES_REQUESTED -> R.string.state_review_changes_requested
    BrowseOwnedKey.STATE_REVIEW_DISMISSED -> R.string.state_review_dismissed
    BrowseOwnedKey.STATE_REVIEW_PENDING -> R.string.state_review_pending
    BrowseOwnedKey.STATE_REVIEW_COMMENTED -> R.string.state_review_commented

    BrowseOwnedKey.LABEL_LIST_ALL_LOADED -> R.string.label_list_all_loaded

    BrowseOwnedKey.BADGE_AUTHOR -> R.string.badge_author
    BrowseOwnedKey.BADGE_OWNER -> R.string.badge_owner
    BrowseOwnedKey.BADGE_MEMBER -> R.string.badge_member
    BrowseOwnedKey.BADGE_COLLABORATOR -> R.string.badge_collaborator
    BrowseOwnedKey.BADGE_CONTRIBUTOR -> R.string.badge_contributor
    BrowseOwnedKey.MERGE_HINT_CONFLICT -> R.string.merge_hint_conflict
    BrowseOwnedKey.MERGE_HINT_MISSING_BRANCH -> R.string.merge_hint_missing_branch
    BrowseOwnedKey.MERGE_HINT_CALCULATING -> R.string.merge_hint_calculating
    BrowseOwnedKey.MERGE_LOCAL_HINT_NO_LOCAL -> R.string.merge_local_hint_no_local
    BrowseOwnedKey.MERGE_LOCAL_HINT_FORK -> R.string.merge_local_hint_fork
    BrowseOwnedKey.MERGE_LOCAL_HINT_READY -> R.string.merge_local_hint_ready
    BrowseOwnedKey.TIMELINE_LABEL_ADDED -> R.string.timeline_label_added
    BrowseOwnedKey.TIMELINE_LABEL_REMOVED -> R.string.timeline_label_removed
    BrowseOwnedKey.TIMELINE_ASSIGNED -> R.string.timeline_assigned
    BrowseOwnedKey.TIMELINE_UNASSIGNED -> R.string.timeline_unassigned
    BrowseOwnedKey.TIMELINE_CLOSED_NOT_PLANNED -> R.string.timeline_closed_not_planned
    BrowseOwnedKey.TIMELINE_CLOSED_COMPLETED -> R.string.timeline_closed_completed
    BrowseOwnedKey.TIMELINE_REOPENED -> R.string.timeline_reopened
    BrowseOwnedKey.TIMELINE_MILESTONED -> R.string.timeline_milestoned
    BrowseOwnedKey.TIMELINE_DEMILESTONED -> R.string.timeline_demilestoned
    BrowseOwnedKey.TIMELINE_RENAMED -> R.string.timeline_renamed
    BrowseOwnedKey.TIMELINE_REFERENCED_ISSUE -> R.string.timeline_referenced_issue
    BrowseOwnedKey.TIMELINE_REFERENCED_COMMIT -> R.string.timeline_referenced_commit
    BrowseOwnedKey.TIMELINE_CROSS_REFERENCED -> R.string.timeline_cross_referenced

    BrowseOwnedKey.LABEL_FILE_LIST -> R.string.label_file_list
    BrowseOwnedKey.LABEL_README -> R.string.label_readme
    BrowseOwnedKey.STATE_LOADING_README -> R.string.state_loading_readme
    BrowseOwnedKey.STATE_NO_README -> R.string.state_no_readme
    BrowseOwnedKey.LABEL_LICENSE -> R.string.label_license
    BrowseOwnedKey.LABEL_NONE_VALUE -> R.string.label_none_value
    BrowseOwnedKey.LABEL_CONTRIBUTORS_TOTAL -> R.string.label_contributors_total
    BrowseOwnedKey.ACTION_VIEW_ALL -> R.string.action_view_all
    BrowseOwnedKey.STATE_LOADING_CONTRIBUTORS -> R.string.state_loading_contributors
    BrowseOwnedKey.LABEL_LANGUAGES -> R.string.label_languages
    BrowseOwnedKey.LABEL_LANGUAGES_TOTAL -> R.string.label_languages_total
    BrowseOwnedKey.STATE_LOADING_LANGUAGES -> R.string.state_loading_languages
    BrowseOwnedKey.STATE_NO_LANGUAGE_DATA -> R.string.state_no_language_data
    BrowseOwnedKey.ACTION_WATCH -> R.string.action_watch
    BrowseOwnedKey.STATE_IGNORED -> R.string.state_ignored
    BrowseOwnedKey.STATE_STARRED -> R.string.state_starred

    BrowseOwnedKey.NAV_UP_ONE_LEVEL -> R.string.nav_up_one_level
    BrowseOwnedKey.SUFFIX_ASSET_COUNT -> R.string.suffix_asset_count
    BrowseOwnedKey.LABEL_PATH_MATCH_MODE -> R.string.label_path_match_mode
    BrowseOwnedKey.PATH_MATCH_STRICT -> R.string.path_match_strict
    BrowseOwnedKey.PATH_MATCH_IGNORE_CASE -> R.string.path_match_ignore_case
    BrowseOwnedKey.PATH_MATCH_ROUGH -> R.string.path_match_rough
    BrowseOwnedKey.LABEL_CREATE_PATH -> R.string.label_create_path
    BrowseOwnedKey.RELATIVE_LAST_WEEK -> R.string.relative_last_week
    BrowseOwnedKey.RELATIVE_LAST_MONTH -> R.string.relative_last_month
    BrowseOwnedKey.RELATIVE_LAST_YEAR -> R.string.relative_last_year
    BrowseOwnedKey.STATE_OPEN -> R.string.state_open
    BrowseOwnedKey.STATE_DRAFT -> R.string.state_draft

    BrowseOwnedKey.HINT_SEARCH_OR_JUMP -> R.string.hint_search_or_jump
    BrowseOwnedKey.LABEL_SEARCH_OPTIONS -> R.string.label_search_options
    BrowseOwnedKey.SEARCH_BADGE_ADVANCED -> R.string.search_badge_advanced
    BrowseOwnedKey.LABEL_MINE -> R.string.label_mine
    BrowseOwnedKey.NOTE_PATHS_TRUNCATED -> R.string.note_paths_truncated
    BrowseOwnedKey.LABEL_MATCH_COUNT -> R.string.label_match_count
    BrowseOwnedKey.TITLE_SEARCH_OPTIONS -> R.string.title_search_options
    BrowseOwnedKey.SEARCH_OPTIONS_TARGET -> R.string.search_options_target
    BrowseOwnedKey.SEARCH_OPTIONS_SORT -> R.string.search_options_sort
    BrowseOwnedKey.SEARCH_OPTIONS_MORE -> R.string.search_options_more
    BrowseOwnedKey.SEARCH_SORT_REPOS_ONLY -> R.string.search_sort_repos_only
    BrowseOwnedKey.ACTION_CLEAR_ADVANCED -> R.string.action_clear_advanced
    BrowseOwnedKey.LABEL_NAME_VALUE -> R.string.label_name_value
    BrowseOwnedKey.LABEL_NAME_SYNTAX -> R.string.label_name_syntax
    BrowseOwnedKey.ACTION_APPLY -> R.string.action_apply
    BrowseOwnedKey.SEARCH_REPO_META -> R.string.search_repo_meta
    BrowseOwnedKey.SEARCH_SORT_BEST -> R.string.search_sort_best
    BrowseOwnedKey.SEARCH_SORT_STARS -> R.string.search_sort_stars
    BrowseOwnedKey.SEARCH_SORT_FORKS -> R.string.search_sort_forks
    BrowseOwnedKey.SEARCH_SORT_UPDATED -> R.string.search_sort_updated
    BrowseOwnedKey.ADVANCED_FILTER_OWNER -> R.string.advanced_filter_owner
    BrowseOwnedKey.ADVANCED_FILTER_SIZE -> R.string.advanced_filter_size
    BrowseOwnedKey.ADVANCED_FILTER_FOLLOWERS -> R.string.advanced_filter_followers
    BrowseOwnedKey.ADVANCED_FILTER_FORKS -> R.string.advanced_filter_forks
    BrowseOwnedKey.ADVANCED_FILTER_STARS -> R.string.advanced_filter_stars
    BrowseOwnedKey.ADVANCED_FILTER_CREATED -> R.string.advanced_filter_created
    BrowseOwnedKey.ADVANCED_FILTER_PUSHED -> R.string.advanced_filter_pushed
    BrowseOwnedKey.ADVANCED_FILTER_TOPIC -> R.string.advanced_filter_topic
    BrowseOwnedKey.ADVANCED_FILTER_LICENSE -> R.string.advanced_filter_license
    BrowseOwnedKey.ADVANCED_FILTER_ARCHIVED -> R.string.advanced_filter_archived
    BrowseOwnedKey.ADVANCED_FILTER_VISIBILITY -> R.string.advanced_filter_visibility
    BrowseOwnedKey.STATE_LOADING_ELLIPSIS -> R.string.state_loading_ellipsis
    BrowseOwnedKey.STATE_END_OF_RESULTS -> R.string.state_end_of_results
    BrowseOwnedKey.LABEL_RESULTS -> R.string.label_results
    BrowseOwnedKey.LABEL_CODE_RESULTS -> R.string.label_code_results
    BrowseOwnedKey.LABEL_PULL_RESULTS -> R.string.label_pull_results
    BrowseOwnedKey.LABEL_COMMIT_RESULTS -> R.string.label_commit_results
    BrowseOwnedKey.LABEL_TOPIC_RESULTS -> R.string.label_topic_results
    BrowseOwnedKey.RESULT_COUNT_ALL -> R.string.result_count_all
    BrowseOwnedKey.RESULT_COUNT_PARTIAL -> R.string.result_count_partial
    BrowseOwnedKey.SEARCH_LOAD_MORE_PROGRESS -> R.string.search_load_more_progress
    BrowseOwnedKey.SEARCH_TYPE_CODE -> R.string.search_type_code
    BrowseOwnedKey.SEARCH_TYPE_REPOS -> R.string.search_type_repos
    BrowseOwnedKey.SEARCH_TYPE_ISSUES -> R.string.search_type_issues
    BrowseOwnedKey.SEARCH_TYPE_PULLS -> R.string.search_type_pulls
    BrowseOwnedKey.SEARCH_TYPE_USERS -> R.string.search_type_users
    BrowseOwnedKey.SEARCH_TYPE_COMMITS -> R.string.search_type_commits
    BrowseOwnedKey.SEARCH_TYPE_TOPICS -> R.string.search_type_topics

    BrowseOwnedKey.LABEL_FREQUENT_REPOS_PINNED_COUNT -> R.string.label_frequent_repos_pinned_count
    BrowseOwnedKey.LABEL_FREQUENT_REPOS_PINNED -> R.string.label_frequent_repos_pinned
    BrowseOwnedKey.ACTION_UNPIN_ALL -> R.string.action_unpin_all
    BrowseOwnedKey.LABEL_FREQUENT_REPOS_TOTAL_REPOS -> R.string.label_frequent_repos_total_repos
    BrowseOwnedKey.NOTE_FREQUENT_REPOS_PIN_ORDER -> R.string.note_frequent_repos_pin_order
    BrowseOwnedKey.NOTE_FREQUENT_REPOS_SELECTED_EMPTY -> R.string.note_frequent_repos_selected_empty
    BrowseOwnedKey.LABEL_REPO_PRIVATE -> R.string.label_repo_private
}

/**
 * 模块组合函数读文案的**唯一入口**：独占键读模块自己的资源，共享键交给壳（[LocalBrowseStrings]）。
 *
 * 参数原样交给资源（语序由资源决定 —— 英文语序与中文不同，模块不能自己拼字符串）。
 */
@Composable
internal fun browseText(key: BrowseKey, vararg args: Any): String = when (key) {
    is BrowseOwnedKey -> stringResource(key.res, *args)
    is BrowseTextKey -> LocalBrowseStrings.current.text(key, *args)
}

/** 模型层文案（[BrowseText]：key + 参数，参数可嵌套）→ 当前语言的一句话。 */
@Composable
internal fun browseText(text: BrowseText): String {
    val args = text.args.map { if (it is BrowseText) browseText(it) else it }.toTypedArray()
    return browseText(text.key, *args)
}

/**
 * 复数文案的读法（versionCode 457 / B6a 起）：[quantity] 决定取 `one` 还是 `other` 那一条。
 *
 * 复数键目前全是共享键（[BrowsePluralKey]：概览页贡献者行的提交次数），所以整条交给壳；
 * 语序与单复数都由壳的资源决定，模块不拼字符串。
 */
@Composable
internal fun browseTextPlural(key: BrowsePluralKey, quantity: Int, vararg args: Any): String =
    LocalBrowseStrings.current.plural(key, quantity, *args)
