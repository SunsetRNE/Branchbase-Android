package com.branchbase.messages

/**
 * 模块侧的**文案键**：只描述「哪一句话」，不带资源 ID。
 *
 * ## 两族键（与 `:feature-browse` 的 `BrowseTextKey` / `BrowseOwnedKey` 同一套口径，versionCode 513 / M6）
 *
 * | 族 | 字符串在哪 | 谁解析 |
 * |---|---|---|
 * | [NotifTextKey]（共享键，44 个） | `:app` 的 `res` | 壳（唯一映射点 `:app` 的 `ui/notification/NotifTextShell.kt`，穷尽 `when`）|
 * | [NotifOwnedKey]（独占键，114 个） | **模块自己的 `res`**（`values` / `values-en`）| 模块（`ui/NotifTextResolve.kt` 的穷尽 `when` → 模块自己的 `R`）|
 * | [NotifPluralKey]（共享复数键，3 个） | `:app` 的 `res` | 壳（同一张映射表里的 `R.plurals`）|
 *
 * ## 怎么分「独占 / 共享」（B5c 的三条判据）
 *
 * ① `:app` 主源集直接引用 `R.string.<键>` → 共享；② `:app` 经壳映射渲染（首页「为什么找你」的原因标签、
 * 设置 → 通知的显示模式、相对时间）→ 共享；③ 其余只在模块里渲染 → 独占。
 * 逐键审过：三件页面 + 六个枚举一共 161 个键，**114 独占 / 47 共享**（用户 2026-12-12 裁决按 B5c 口径）。
 *
 * ## 为什么是两张表而不是一个枚举加一个「归属」标志
 *
 * 两族各自要一张**穷尽**的映射表 —— 新增 key 漏映射必须编译不过；一个枚举做不到两张都穷尽
 * （一边写 `else` 就等于把这条保证丢掉）。所以按类型分成两个枚举，共同实现 [NotifKey]。
 *
 * ## key 的命名口径
 *
 * 枚举名 = 资源键的**大写**形态（`action_mark_read` → `ACTION_MARK_READ`），一一对应、不重排；
 * 两族的映射表与 `values` / `values-en` 的键集合由钉子测试校验（每个 key 在中英两边都存在且值不同）。
 */
sealed interface NotifKey

/**
 * **共享键**：字符串仍在 `:app` 的 `res` 里（`:app` 的页面与模块都要用同一句）。
 *
 * 模块只出 key，壳映射成自己的 `R.string` —— `:app` 的 `ui/notification/NotifTextShell.kt` 是唯一映射点
 * （穷尽 `when`，新增共享键漏映射编译不过）；未来的 `:appLite` 会有自己的一份映射。
 */
enum class NotifTextKey : NotifKey {
    // ── 页面里与 :app 其它页面共用的同一句（action_* / label_* / state_* / toast_* / error_*） ──
    ACTION_CANCEL,
    ACTION_CLEAR_SEARCH,
    ACTION_COLLAPSE,
    ACTION_COPY_LINK,
    ACTION_DELETE,
    ACTION_DISCARD,
    ACTION_MORE,
    ACTION_OPEN_IN_BROWSER,
    ACTION_REFRESH,
    ACTION_RESET,
    ACTION_RETRY,
    ACTION_SAVE,
    ACTION_SHARE,
    ACTION_UNDO,
    ERROR_MESSAGES_RATE_LIMITED,
    ERROR_NO_BROWSER,
    ERROR_SHARE_FAILED,
    LABEL_FILTER,
    LABEL_TAG,
    LABEL_TYPE,
    NAV_MESSAGES,
    // ── 通知显示模式（设置 → 通知那个入口在渲染 → 共享） ──
    NOTIF_LAYOUT_FLAT,
    NOTIF_LAYOUT_FLAT_DESC,
    NOTIF_LAYOUT_GROUP_BY_REPO,
    NOTIF_LAYOUT_GROUP_BY_REPO_DESC,
    NOTIF_LAYOUT_MERGE_BY_THREAD,
    NOTIF_LAYOUT_MERGE_BY_THREAD_DESC,
    NOTIF_LAYOUT_TWO_LEVEL,
    NOTIF_LAYOUT_TWO_LEVEL_DESC,
    // ── 原因标签（首页「为什么找你」经壳的 reasonLabelResOf 渲染 → 共享） ──
    NOTIF_REASON_ASSIGN,
    NOTIF_REASON_AUTHOR,
    NOTIF_REASON_CI_ACTIVITY,
    NOTIF_REASON_COMMENT,
    NOTIF_REASON_MENTION,
    NOTIF_REASON_REVIEW_REQUESTED,
    NOTIF_REASON_SECURITY_ALERT,
    NOTIF_REASON_STATE_CHANGE,
    NOTIF_REASON_SUBSCRIBED,
    NOTIF_REASON_TEAM_MENTION,
    // ── 相对时间（个人页 / 仓库列表 / :feature-browse 的壳映射共用同一句） ──
    RELATIVE_DATE_MD,
    RELATIVE_JUST_NOW,
    RELATIVE_YESTERDAY,
    // ── 页面里与 :app 其它页面共用的同一句（action_* / label_* / state_* / toast_* / error_*） ──
    STATE_DONE,
    TOAST_LINK_COPIED,
}

/**
 * **共享复数键**：字符串仍在 `:app` 的 `res` 里（相对时间的「N 分钟前 / N 小时前 / N 天前」——
 * 个人页与 `:feature-browse` 的壳映射也在用同一组 `R.plurals`）。单复数与语序都由壳的资源决定，模块不拼字符串。
 */
enum class NotifPluralKey {
    RELATIVE_DAYS,
    RELATIVE_HOURS,
    RELATIVE_MINUTES,
}

/**
 * **独占键**：字符串搬进了模块自己的 `res`（`values` / `values-en`），模块读自己的 `com.branchbase.messages.R`。
 *
 * `:app` 的两份 `strings.xml` 里已经没有它们（不许留两套）；壳的映射表里也不许出现。
 */
enum class NotifOwnedKey : NotifKey {
    // ── NotificationScreen ──
    ACTION_COLLAPSE_GROUP,
    ACTION_COMPLETE_SELECTED,
    ACTION_COPY_SELECTED_LINKS,
    ACTION_EXIT_MULTISELECT,
    ACTION_EXPAND_GROUP,
    ACTION_EXPAND_REMAINING_RUNS,
    ACTION_LOAD_EARLIER,
    ACTION_MARK_ALL_UNREAD,
    ACTION_MARK_AS_READ,
    ACTION_MARK_AS_UNREAD,
    ACTION_MARK_DONE,
    ACTION_MARK_READ,
    ACTION_MOVE_TO_DONE,
    ACTION_MUTE,
    ACTION_MUTE_CONVERSATION,
    ACTION_RENAME,
    ACTION_RESTORE_UNREAD,
    ACTION_SHARE_FIRST,
    ERROR_DISCARD_SYNC_FAILED,
    ERROR_LIST_LOAD_FAILED,
    ERROR_MARK_ALL_READ_FAILED,
    ERROR_MARK_DONE_FAILED,
    ERROR_MARK_READ_FAILED,
    ERROR_MESSAGES_LOAD_FAILED,
    ERROR_MUTE_FAILED,
    ERROR_TASK_NAME_EMPTY,
    HINT_DISCARD_HIDDEN,
    HINT_LONG_PRESS_RANGE,
    HINT_SWIPE_RIGHT_SAME,
    LABEL_LOCAL_ONLY,
    LABEL_MULTI_SELECT,
    LABEL_PREVIEW_AUTHOR_BODY,
    LABEL_REVIEW_AWAITING_AUTHOR,
    LABEL_REVIEW_RECHECK,
    LABEL_REVIEW_WAITING,
    LABEL_SELECTED_MESSAGES,
    LABEL_UNRESOLVED_COUNT,
    NOTE_ARCHIVED_HERE,
    NOTE_BULK_SCOPE,
    NOTE_MULTISELECT_HELP,
    NOTE_MUTE_THREAD,
    NOTE_NO_MESSAGE_MATCH,
    NOTE_NO_PAST_ISSUES,
    NOTE_NO_PAST_HISTORY_ISSUES,
    NOTE_NO_PAST_PRS,
    NOTE_NO_REVIEW_PRS,
    NOTE_PREFETCHED_FIRST_FRAME,
    NOTE_RUN_NOT_LOCATED,
    NOTE_SCANNING_THREADS,
    NOTE_VERIFYING_REVIEW,
    NOTE_WHEN_MESSAGES_ARRIVE,
    NOTIFICATION_CI_FOLDED_TITLE,
    NOTIFICATION_CI_TITLE,
    NOTIFICATION_UNTITLED,
    STATE_ALL_CAUGHT_UP,
    STATE_DISCARDED,
    STATE_LOADING_EARLIER,
    STATE_NO_ASSIGNED_ISSUES,
    STATE_NO_COMPLETED_MESSAGES,
    STATE_NO_MESSAGE_MATCH,
    STATE_NO_MESSAGES,
    STATE_NO_MESSAGES_IN_FILTER,
    STATE_NO_PAST_ISSUES,
    STATE_NO_PAST_HISTORY_ISSUES,
    STATE_NO_PAST_PRS,
    STATE_NO_REVIEW_PRS,
    STATE_NO_UNREAD_MESSAGES,
    STATE_READ,
    STATE_SCANNING_THREADS,
    STATE_VERIFYING_REVIEW,
    TITLE_SHARE_MESSAGE,
    TOAST_BATCH_RESULT,
    TOAST_BATCH_SUMMARY,
    TOAST_CONVERSATION_MUTED,
    TOAST_LINKS_COPIED,
    TOAST_MARKED_READ_COUNT,
    TOAST_RESTORED_UNREAD,
    TOAST_TASK_DELETED,
    TOAST_TASK_SAVED,
    // ── NotificationPanel ──
    ACTION_DESELECT_ALL,
    ACTION_EXIT,
    ACTION_SAVE_TASK,
    ACTION_SELECT_ALL,
    HINT_SEARCH_NOTIFICATIONS,
    HINT_TASK_NAME,
    LABEL_FILTERS_AND_VIEWS,
    LABEL_FOCUS,
    LABEL_GROUP,
    LABEL_MILESTONE,
    LABEL_SELECTED,
    LABEL_SORT,
    LABEL_TIME,
    NOTIF_SUMMARY_TYPE_COUNT,
    STATE_PROCESSING,
    SUFFIX_OF_TOTAL,
    // ── NotifListRail ──
    LABEL_NOTIF_LIST_RAIL,
    // ── NotificationPresentation ──
    LABEL_PAST_ISSUES,
    NOTIF_CATEGORY_ALL,
    NOTIF_CATEGORY_DONE,
    NOTIF_CATEGORY_PARTICIPATING,
    NOTIF_CATEGORY_UNREAD,
    NOTIF_FOCUS_ACTION,
    NOTIF_FOCUS_CI,
    NOTIF_FOCUS_RELEASE,
    NOTIF_FOCUS_REPLY,
    NOTIF_FOCUS_REVIEW,
    NOTIF_FOCUS_SECURITY,
    NOTIF_FOCUS_UNRESOLVED,
    NOTIF_LIST_ASSIGNED_ISSUE,
    NOTIF_LIST_PAST_HISTORY_ISSUE,
    NOTIF_LIST_PAST_PR,
    NOTIF_LIST_PR,
    NOTIF_LIST_REVIEW_PR,
    NOTIF_LIST_SUBSCRIBED,
    NOTIF_RANGE_ALL,
    NOTIF_RANGE_THREE_DAYS,
    NOTIF_RANGE_TODAY,
    NOTIF_RANGE_WEEK,
    NOTIF_SORT_NEWEST,
    NOTIF_SORT_OLDEST,
    NOTIF_SORT_REVIEW_FIRST,
    NOTIF_SORT_UNREAD_FIRST,
    NOTIF_TYPE_SHORT_COMMIT,
    NOTIF_TYPE_SHORT_DISCUSSION,
    NOTIF_TYPE_SHORT_PR,
    NOTIF_TYPE_SHORT_RELEASE,
    NOTIF_TYPE_SHORT_SECURITY,
    NOTIF_TYPE_SHORT_WORKFLOW,
}
