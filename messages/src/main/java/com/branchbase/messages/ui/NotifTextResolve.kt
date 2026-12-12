package com.branchbase.messages.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.branchbase.messages.NotifKey
import com.branchbase.messages.R
import com.branchbase.messages.NotifOwnedKey
import com.branchbase.messages.NotifPluralKey
import com.branchbase.messages.NotifTextKey

/**
 * 模块**独占**文案的解析（versionCode 513 / M6；与 `:feature-browse` 的 `BrowseOwnedText.kt` 同一套）。
 *
 * ## 为什么独占键读模块自己的 `R`
 *
 * 「谁独占谁拥有」：只在模块里渲染的 114 个键已经成对搬进模块的 `res`（`values` / `values-en`），
 * `:app` 的页面不再引用它们 —— 模块组合函数直接读自己的 `R`（`nonTransitiveRClass=true`，
 * 模块与 App 各有各的 R 类，资源合并后由 AGP 回填 ID）。共享键没有搬，仍经 [LocalNotifStrings] 由壳映射。
 *
 * ## 为什么组合函数只认 [notifText]
 *
 * key 有两族，读文案的入口就收成一处：[notifText] 按 key 的族分派 —— 独占键 → 模块自己的资源，
 * 共享键 → 壳。这样「某个键的字符串到底在哪」只有一个答案。
 *
 * ## 回调里（非组合期）怎么读
 *
 * `toast` / 复制链接 / 外跳这些回调里拿不到 `stringResource`，用 [NotifStrings.resolve]：
 * 页面在组合期先取一份 `val strings = LocalNotifStrings.current` 捕获进闭包，回调里按 `Context` 解析。
 */
internal val NotifOwnedKey.res: Int get() = when (this) {
    NotifOwnedKey.ACTION_COLLAPSE_GROUP -> R.string.action_collapse_group
    NotifOwnedKey.ACTION_COMPLETE_SELECTED -> R.string.action_complete_selected
    NotifOwnedKey.ACTION_COPY_SELECTED_LINKS -> R.string.action_copy_selected_links
    NotifOwnedKey.ACTION_DESELECT_ALL -> R.string.action_deselect_all
    NotifOwnedKey.ACTION_EXIT -> R.string.action_exit
    NotifOwnedKey.ACTION_EXIT_MULTISELECT -> R.string.action_exit_multiselect
    NotifOwnedKey.ACTION_EXPAND_GROUP -> R.string.action_expand_group
    NotifOwnedKey.ACTION_EXPAND_REMAINING_RUNS -> R.string.action_expand_remaining_runs
    NotifOwnedKey.ACTION_LOAD_EARLIER -> R.string.action_load_earlier
    NotifOwnedKey.ACTION_MARK_ALL_UNREAD -> R.string.action_mark_all_unread
    NotifOwnedKey.ACTION_MARK_AS_READ -> R.string.action_mark_as_read
    NotifOwnedKey.ACTION_MARK_AS_UNREAD -> R.string.action_mark_as_unread
    NotifOwnedKey.ACTION_MARK_DONE -> R.string.action_mark_done
    NotifOwnedKey.ACTION_MARK_READ -> R.string.action_mark_read
    NotifOwnedKey.ACTION_MOVE_TO_DONE -> R.string.action_move_to_done
    NotifOwnedKey.ACTION_MUTE -> R.string.action_mute
    NotifOwnedKey.ACTION_MUTE_CONVERSATION -> R.string.action_mute_conversation
    NotifOwnedKey.ACTION_RENAME -> R.string.action_rename
    NotifOwnedKey.ACTION_RESTORE_UNREAD -> R.string.action_restore_unread
    NotifOwnedKey.ACTION_SAVE_TASK -> R.string.action_save_task
    NotifOwnedKey.ACTION_SELECT_ALL -> R.string.action_select_all
    NotifOwnedKey.ACTION_SHARE_FIRST -> R.string.action_share_first
    NotifOwnedKey.ERROR_DISCARD_SYNC_FAILED -> R.string.error_discard_sync_failed
    NotifOwnedKey.ERROR_LIST_LOAD_FAILED -> R.string.error_list_load_failed
    NotifOwnedKey.ERROR_MARK_ALL_READ_FAILED -> R.string.error_mark_all_read_failed
    NotifOwnedKey.ERROR_MARK_DONE_FAILED -> R.string.error_mark_done_failed
    NotifOwnedKey.ERROR_MARK_READ_FAILED -> R.string.error_mark_read_failed
    NotifOwnedKey.ERROR_MESSAGES_LOAD_FAILED -> R.string.error_messages_load_failed
    NotifOwnedKey.ERROR_MUTE_FAILED -> R.string.error_mute_failed
    NotifOwnedKey.ERROR_TASK_NAME_EMPTY -> R.string.error_task_name_empty
    NotifOwnedKey.HINT_DISCARD_HIDDEN -> R.string.hint_discard_hidden
    NotifOwnedKey.HINT_LONG_PRESS_RANGE -> R.string.hint_long_press_range
    NotifOwnedKey.HINT_SEARCH_NOTIFICATIONS -> R.string.hint_search_notifications
    NotifOwnedKey.HINT_SWIPE_RIGHT_SAME -> R.string.hint_swipe_right_same
    NotifOwnedKey.HINT_TASK_NAME -> R.string.hint_task_name
    NotifOwnedKey.LABEL_FILTERS_AND_VIEWS -> R.string.label_filters_and_views
    NotifOwnedKey.LABEL_FOCUS -> R.string.label_focus
    NotifOwnedKey.LABEL_GROUP -> R.string.label_group
    NotifOwnedKey.LABEL_LOCAL_ONLY -> R.string.label_local_only
    NotifOwnedKey.LABEL_MILESTONE -> R.string.label_milestone
    NotifOwnedKey.LABEL_MULTI_SELECT -> R.string.label_multi_select
    NotifOwnedKey.LABEL_NOTIF_LIST_RAIL -> R.string.label_notif_list_rail
    NotifOwnedKey.LABEL_PAST_ISSUES -> R.string.label_past_issues
    NotifOwnedKey.LABEL_PREVIEW_AUTHOR_BODY -> R.string.label_preview_author_body
    NotifOwnedKey.LABEL_REVIEW_AWAITING_AUTHOR -> R.string.label_review_awaiting_author
    NotifOwnedKey.LABEL_REVIEW_RECHECK -> R.string.label_review_recheck
    NotifOwnedKey.LABEL_REVIEW_WAITING -> R.string.label_review_waiting
    NotifOwnedKey.LABEL_SELECTED -> R.string.label_selected
    NotifOwnedKey.LABEL_SELECTED_MESSAGES -> R.string.label_selected_messages
    NotifOwnedKey.LABEL_SORT -> R.string.label_sort
    NotifOwnedKey.LABEL_TIME -> R.string.label_time
    NotifOwnedKey.LABEL_UNRESOLVED_COUNT -> R.string.label_unresolved_count
    NotifOwnedKey.NOTE_ARCHIVED_HERE -> R.string.note_archived_here
    NotifOwnedKey.NOTE_BULK_SCOPE -> R.string.note_bulk_scope
    NotifOwnedKey.NOTE_MULTISELECT_HELP -> R.string.note_multiselect_help
    NotifOwnedKey.NOTE_MUTE_THREAD -> R.string.note_mute_thread
    NotifOwnedKey.NOTE_NO_MESSAGE_MATCH -> R.string.note_no_message_match
    NotifOwnedKey.NOTE_NO_PAST_ISSUES -> R.string.note_no_past_issues
    NotifOwnedKey.NOTE_NO_PAST_PRS -> R.string.note_no_past_prs
    NotifOwnedKey.NOTE_NO_PAST_HISTORY_ISSUES -> R.string.note_no_past_history_issues
    NotifOwnedKey.NOTE_NO_REVIEW_PRS -> R.string.note_no_review_prs
    NotifOwnedKey.NOTE_PREFETCHED_FIRST_FRAME -> R.string.note_prefetched_first_frame
    NotifOwnedKey.NOTE_RUN_NOT_LOCATED -> R.string.note_run_not_located
    NotifOwnedKey.NOTE_SCANNING_THREADS -> R.string.note_scanning_threads
    NotifOwnedKey.NOTE_VERIFYING_REVIEW -> R.string.note_verifying_review
    NotifOwnedKey.NOTE_WHEN_MESSAGES_ARRIVE -> R.string.note_when_messages_arrive
    NotifOwnedKey.NOTIF_CATEGORY_ALL -> R.string.notif_category_all
    NotifOwnedKey.NOTIF_CATEGORY_DONE -> R.string.notif_category_done
    NotifOwnedKey.NOTIF_CATEGORY_PARTICIPATING -> R.string.notif_category_participating
    NotifOwnedKey.NOTIF_CATEGORY_UNREAD -> R.string.notif_category_unread
    NotifOwnedKey.NOTIF_FOCUS_ACTION -> R.string.notif_focus_action
    NotifOwnedKey.NOTIF_FOCUS_CI -> R.string.notif_focus_ci
    NotifOwnedKey.NOTIF_FOCUS_RELEASE -> R.string.notif_focus_release
    NotifOwnedKey.NOTIF_FOCUS_REPLY -> R.string.notif_focus_reply
    NotifOwnedKey.NOTIF_FOCUS_REVIEW -> R.string.notif_focus_review
    NotifOwnedKey.NOTIF_FOCUS_SECURITY -> R.string.notif_focus_security
    NotifOwnedKey.NOTIF_FOCUS_UNRESOLVED -> R.string.notif_focus_unresolved
    NotifOwnedKey.NOTIF_LIST_ASSIGNED_ISSUE -> R.string.notif_list_assigned_issue
    NotifOwnedKey.NOTIF_LIST_PR -> R.string.notif_list_pr
    NotifOwnedKey.NOTIF_LIST_PAST_PR -> R.string.notif_list_past_pr
    NotifOwnedKey.NOTIF_LIST_PAST_HISTORY_ISSUE -> R.string.notif_list_past_history_issue
    NotifOwnedKey.NOTIF_LIST_REVIEW_PR -> R.string.notif_list_review_pr
    NotifOwnedKey.NOTIF_LIST_SUBSCRIBED -> R.string.notif_list_subscribed
    NotifOwnedKey.NOTIF_RANGE_ALL -> R.string.notif_range_all
    NotifOwnedKey.NOTIF_RANGE_THREE_DAYS -> R.string.notif_range_three_days
    NotifOwnedKey.NOTIF_RANGE_TODAY -> R.string.notif_range_today
    NotifOwnedKey.NOTIF_RANGE_WEEK -> R.string.notif_range_week
    NotifOwnedKey.NOTIF_SORT_NEWEST -> R.string.notif_sort_newest
    NotifOwnedKey.NOTIF_SORT_OLDEST -> R.string.notif_sort_oldest
    NotifOwnedKey.NOTIF_SORT_REVIEW_FIRST -> R.string.notif_sort_review_first
    NotifOwnedKey.NOTIF_SORT_UNREAD_FIRST -> R.string.notif_sort_unread_first
    NotifOwnedKey.NOTIF_SUMMARY_TYPE_COUNT -> R.string.notif_summary_type_count
    NotifOwnedKey.NOTIF_TYPE_SHORT_COMMIT -> R.string.notif_type_short_commit
    NotifOwnedKey.NOTIF_TYPE_SHORT_DISCUSSION -> R.string.notif_type_short_discussion
    NotifOwnedKey.NOTIF_TYPE_SHORT_PR -> R.string.notif_type_short_pr
    NotifOwnedKey.NOTIF_TYPE_SHORT_RELEASE -> R.string.notif_type_short_release
    NotifOwnedKey.NOTIF_TYPE_SHORT_SECURITY -> R.string.notif_type_short_security
    NotifOwnedKey.NOTIF_TYPE_SHORT_WORKFLOW -> R.string.notif_type_short_workflow
    NotifOwnedKey.NOTIFICATION_CI_FOLDED_TITLE -> R.string.notification_ci_folded_title
    NotifOwnedKey.NOTIFICATION_CI_TITLE -> R.string.notification_ci_title
    NotifOwnedKey.NOTIFICATION_UNTITLED -> R.string.notification_untitled
    NotifOwnedKey.STATE_ALL_CAUGHT_UP -> R.string.state_all_caught_up
    NotifOwnedKey.STATE_DISCARDED -> R.string.state_discarded
    NotifOwnedKey.STATE_LOADING_EARLIER -> R.string.state_loading_earlier
    NotifOwnedKey.STATE_NO_ASSIGNED_ISSUES -> R.string.state_no_assigned_issues
    NotifOwnedKey.STATE_NO_COMPLETED_MESSAGES -> R.string.state_no_completed_messages
    NotifOwnedKey.STATE_NO_MESSAGE_MATCH -> R.string.state_no_message_match
    NotifOwnedKey.STATE_NO_MESSAGES -> R.string.state_no_messages
    NotifOwnedKey.STATE_NO_MESSAGES_IN_FILTER -> R.string.state_no_messages_in_filter
    NotifOwnedKey.STATE_NO_PAST_ISSUES -> R.string.state_no_past_issues
    NotifOwnedKey.STATE_NO_PAST_PRS -> R.string.state_no_past_prs
    NotifOwnedKey.STATE_NO_PAST_HISTORY_ISSUES -> R.string.state_no_past_history_issues
    NotifOwnedKey.STATE_NO_REVIEW_PRS -> R.string.state_no_review_prs
    NotifOwnedKey.STATE_NO_UNREAD_MESSAGES -> R.string.state_no_unread_messages
    NotifOwnedKey.STATE_PROCESSING -> R.string.state_processing
    NotifOwnedKey.STATE_READ -> R.string.state_read
    NotifOwnedKey.STATE_SCANNING_THREADS -> R.string.state_scanning_threads
    NotifOwnedKey.STATE_VERIFYING_REVIEW -> R.string.state_verifying_review
    NotifOwnedKey.SUFFIX_OF_TOTAL -> R.string.suffix_of_total
    NotifOwnedKey.TITLE_SHARE_MESSAGE -> R.string.title_share_message
    NotifOwnedKey.TOAST_BATCH_RESULT -> R.string.toast_batch_result
    NotifOwnedKey.TOAST_BATCH_SUMMARY -> R.string.toast_batch_summary
    NotifOwnedKey.TOAST_CONVERSATION_MUTED -> R.string.toast_conversation_muted
    NotifOwnedKey.TOAST_LINKS_COPIED -> R.string.toast_links_copied
    NotifOwnedKey.TOAST_MARKED_READ_COUNT -> R.string.toast_marked_read_count
    NotifOwnedKey.TOAST_RESTORED_UNREAD -> R.string.toast_restored_unread
    NotifOwnedKey.TOAST_TASK_DELETED -> R.string.toast_task_deleted
    NotifOwnedKey.TOAST_TASK_SAVED -> R.string.toast_task_saved
}

/** 组合函数读文案的**唯一入口**：独占键读模块自己的资源，共享键交给壳（[LocalNotifStrings]）。 */
@Composable
internal fun notifText(key: NotifKey, vararg args: Any): String = when (key) {
    is NotifOwnedKey -> stringResource(key.res, *args)
    is NotifTextKey -> LocalNotifStrings.current.text(key, *args)
}

/** 复数文案的读法（相对时间）：[quantity] 决定取 `one` 还是 `other`；复数键全是共享键，整条交给壳。 */
@Composable
internal fun notifTextPlural(key: NotifPluralKey, quantity: Int, vararg args: Any): String =
    LocalNotifStrings.current.plural(key, quantity, *args)

/**
 * 回调里（非组合期）按 `Context` 解析一句文案；参数原样交给资源（语序由资源决定）。
 *
 * 调用方在组合期取好 `LocalNotifStrings.current`（[LocalNotifStrings] 在组合之外读不到 provide 的值）。
 */
internal fun NotifStrings.resolve(context: Context, key: NotifKey, vararg args: Any): String = when (key) {
    is NotifOwnedKey -> context.getString(key.res, *args)
    is NotifTextKey -> text(context, key, *args)
}
