package com.branchbase.ui.notification

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.branchbase.R
import com.branchbase.messages.NotifPluralKey
import com.branchbase.messages.NotifTextKey
import com.branchbase.messages.model.NotifReason
import com.branchbase.messages.model.notifReasonOf
import com.branchbase.messages.ui.NotifStrings

/**
 * 壳映射：`:messages` 的**共享键** → `:app` 的 `R.string` / `R.plurals`（versionCode 513 / M6）。
 *
 * ## 为什么映射在壳里、为什么只剩共享键
 *
 * 模块不碰 `:app` 的 `R`（`nonTransitiveRClass=true`，模块与 App 各有各的 R 类）。
 * M6 按 B5c 的「谁独占谁拥有」把消息页**独占**的 114 个键搬进了模块自己的 `res`
 * （`NotifOwnedKey`，模块读自己的 `R`）—— 那些键不再由壳映射；这里只剩共享键
 * （`:app` 的页面与模块都要用同一句）。未来的 `:appLite` 会有自己的一份映射表，`:messages` 一行都不用改。
 *
 * ## 唯一映射点
 *
 * 全仓只有这一处 `when`（穷尽，新增**共享**键漏映射编译不过）；`NotifTextShellTest` 另外钉住
 * 「每个共享键在 `values` / `values-en` 里都存在、中英值不同、且没有两个 key 映射到同一资源」，
 * 以及「独占键既不在壳的映射表里、也不留在 `:app` 的 `res` 里」。
 */
internal fun NotifTextKey.res(): Int = when (this) {
    NotifTextKey.ACTION_CANCEL -> R.string.action_cancel
    NotifTextKey.ACTION_CLEAR_SEARCH -> R.string.action_clear_search
    NotifTextKey.ACTION_COLLAPSE -> R.string.action_collapse
    NotifTextKey.ACTION_COPY_LINK -> R.string.action_copy_link
    NotifTextKey.ACTION_DELETE -> R.string.action_delete
    NotifTextKey.ACTION_DISCARD -> R.string.action_discard
    NotifTextKey.ACTION_MORE -> R.string.action_more
    NotifTextKey.ACTION_OPEN_IN_BROWSER -> R.string.action_open_in_browser
    NotifTextKey.ACTION_REFRESH -> R.string.action_refresh
    NotifTextKey.ACTION_RESET -> R.string.action_reset
    NotifTextKey.ACTION_RETRY -> R.string.action_retry
    NotifTextKey.ACTION_SAVE -> R.string.action_save
    NotifTextKey.ACTION_SHARE -> R.string.action_share
    NotifTextKey.ACTION_UNDO -> R.string.action_undo
    NotifTextKey.ERROR_MESSAGES_RATE_LIMITED -> R.string.error_messages_rate_limited
    NotifTextKey.ERROR_NO_BROWSER -> R.string.error_no_browser
    NotifTextKey.ERROR_SHARE_FAILED -> R.string.error_share_failed
    NotifTextKey.LABEL_FILTER -> R.string.label_filter
    NotifTextKey.LABEL_TAG -> R.string.label_tag
    NotifTextKey.LABEL_TYPE -> R.string.label_type
    NotifTextKey.NAV_MESSAGES -> R.string.nav_messages
    NotifTextKey.NOTIF_LAYOUT_FLAT -> R.string.notif_layout_flat
    NotifTextKey.NOTIF_LAYOUT_FLAT_DESC -> R.string.notif_layout_flat_desc
    NotifTextKey.NOTIF_LAYOUT_GROUP_BY_REPO -> R.string.notif_layout_group_by_repo
    NotifTextKey.NOTIF_LAYOUT_GROUP_BY_REPO_DESC -> R.string.notif_layout_group_by_repo_desc
    NotifTextKey.NOTIF_LAYOUT_MERGE_BY_THREAD -> R.string.notif_layout_merge_by_thread
    NotifTextKey.NOTIF_LAYOUT_MERGE_BY_THREAD_DESC -> R.string.notif_layout_merge_by_thread_desc
    NotifTextKey.NOTIF_LAYOUT_TWO_LEVEL -> R.string.notif_layout_two_level
    NotifTextKey.NOTIF_LAYOUT_TWO_LEVEL_DESC -> R.string.notif_layout_two_level_desc
    NotifTextKey.NOTIF_REASON_ASSIGN -> R.string.notif_reason_assign
    NotifTextKey.NOTIF_REASON_AUTHOR -> R.string.notif_reason_author
    NotifTextKey.NOTIF_REASON_CI_ACTIVITY -> R.string.notif_reason_ci_activity
    NotifTextKey.NOTIF_REASON_COMMENT -> R.string.notif_reason_comment
    NotifTextKey.NOTIF_REASON_MENTION -> R.string.notif_reason_mention
    NotifTextKey.NOTIF_REASON_REVIEW_REQUESTED -> R.string.notif_reason_review_requested
    NotifTextKey.NOTIF_REASON_SECURITY_ALERT -> R.string.notif_reason_security_alert
    NotifTextKey.NOTIF_REASON_STATE_CHANGE -> R.string.notif_reason_state_change
    NotifTextKey.NOTIF_REASON_SUBSCRIBED -> R.string.notif_reason_subscribed
    NotifTextKey.NOTIF_REASON_TEAM_MENTION -> R.string.notif_reason_team_mention
    NotifTextKey.RELATIVE_DATE_MD -> R.string.relative_date_md
    NotifTextKey.RELATIVE_JUST_NOW -> R.string.relative_just_now
    NotifTextKey.RELATIVE_YESTERDAY -> R.string.relative_yesterday
    NotifTextKey.STATE_DONE -> R.string.state_done
    NotifTextKey.TOAST_LINK_COPIED -> R.string.toast_link_copied
}

internal fun NotifPluralKey.res(): Int = when (this) {
    NotifPluralKey.RELATIVE_DAYS -> R.plurals.relative_days
    NotifPluralKey.RELATIVE_HOURS -> R.plurals.relative_hours
    NotifPluralKey.RELATIVE_MINUTES -> R.plurals.relative_minutes
}

/**
 * 壳实现：模块组合函数读**共享键**文案的「key → 本壳资源」。
 *
 * 在 `MainActivity` 的 `setContent` 里（`BranchbaseTheme` **之外**）provide 一次 —— 与 `AppBrowseStrings` 同一处。
 */
internal object AppNotifStrings : NotifStrings {

    @Composable
    override fun text(key: NotifTextKey, vararg args: Any): String = stringResource(key.res(), *args)

    @Composable
    override fun plural(key: NotifPluralKey, quantity: Int, vararg args: Any): String =
        pluralStringResource(key.res(), quantity, *args)

    override fun text(context: Context, key: NotifTextKey, vararg args: Any): String =
        context.getString(key.res(), *args)
}

/**
 * 原因码 → 文案资源 ID（首页「待处理」条目的「为什么找你」在用；消息页行上的原因标签走模块的 key）。
 *
 * 原始 reason 字符串先由模块归一化成 [NotifReason]（认不出的落 [NotifReason.OTHER]），再在这里取资源。
 */
fun reasonLabelResOf(reason: String): Int = reasonLabelResOf(notifReasonOf(reason))

/** [NotifReason] → 文案资源（穷尽 `when`，新增 key 漏映射编译不过）。 */
fun reasonLabelResOf(reason: NotifReason): Int = when (reason) {
    NotifReason.MENTION -> R.string.notif_reason_mention
    NotifReason.TEAM_MENTION -> R.string.notif_reason_team_mention
    NotifReason.REVIEW_REQUESTED -> R.string.notif_reason_review_requested
    NotifReason.ASSIGN -> R.string.notif_reason_assign
    NotifReason.SECURITY_ALERT -> R.string.notif_reason_security_alert
    NotifReason.CI_ACTIVITY -> R.string.notif_reason_ci_activity
    NotifReason.STATE_CHANGE -> R.string.notif_reason_state_change
    NotifReason.COMMENT -> R.string.notif_reason_comment
    NotifReason.AUTHOR -> R.string.notif_reason_author
    // 「你订阅的」「手动」「认不出的新 reason」历史上就是同一句
    NotifReason.SUBSCRIBED, NotifReason.MANUAL, NotifReason.OTHER -> R.string.notif_reason_subscribed
}
