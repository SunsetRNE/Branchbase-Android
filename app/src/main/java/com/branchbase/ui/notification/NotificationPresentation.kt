package com.branchbase.ui.notification

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.branchbase.R
import com.branchbase.messages.model.NotifIcon
import com.branchbase.messages.model.NotifReason
import com.branchbase.messages.model.NotifTint
import com.branchbase.messages.model.Notification
import com.branchbase.messages.model.notifReasonOf
import com.branchbase.messages.review.NotifPrMeta
import com.branchbase.messages.review.stageOf
import com.branchbase.messages.review.waitingOnMe
import com.branchbase.theme.TintRole
import com.branchbase.ui.settings.SettingsKeys
import com.branchbase.uikit.LocalizedText
import com.branchbase.uikit.icons.BranchbaseIcons
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 通知的**展示层口径**（留在壳里的那一半模型）：模块给 key，这里给资源 / 图标 / 主题角色。
 *
 * ## 为什么分成两半
 *
 * `:messages` 是纯逻辑层，读不到 `:app` 的 `R`、也不该依赖 Compose 的图标类型
 * （`docs/specs/messages-module-design.md` §1 / §8 风险 1）。所以模型层的 `Notification` 只带
 * [NotifIcon] / [NotifTint] / [NotifReason] 三个**枚举 key**，由这里映射成
 * [ImageVector] / [TintRole] / `R.string`。映射写成**扩展属性**，页面的读法（`n.icon` / `n.tint` /
 * `n.reasonColor` / `n.reasonLabelRes`）一个字都不用改。
 *
 * 留在壳里的还有：六个带 `@StringRes` 的 UI 枚举（`NotifCategory` / `NotifFocus` / `NotifList` /
 * `NotifRange` / `NotifSort` / `NotifLayout`）与读它们的纯函数（[matchesFocus] / [matchesList]）、
 * 读 `R` 的 [relativeTimeOf] / [typeShortNameRes]、读 `Context` 的显示模式运行时 —— M6 改 key 后再搬。
 */

// ───────────────────────── key → 展示类型（唯一映射点） ─────────────────────────

/** 通知行图标：模块的 [NotifIcon] → 具体图标（穷尽 `when`，新增 key 漏映射编译不过）。 */
val Notification.icon: ImageVector
    get() = when (iconKey) {
        NotifIcon.ISSUE -> BranchbaseIcons.Filled.Adjust
        NotifIcon.PULL_REQUEST -> BranchbaseIcons.AutoMirrored.Filled.CallMerge
        NotifIcon.DISCUSSION -> BranchbaseIcons.Filled.Code
        NotifIcon.RELEASE -> BranchbaseIcons.Filled.LocalOffer
        NotifIcon.COMMIT -> BranchbaseIcons.Filled.History
        NotifIcon.WORKFLOW -> BranchbaseIcons.Filled.PlayCircle
        NotifIcon.SECURITY -> BranchbaseIcons.Filled.Warning
        NotifIcon.GENERIC -> BranchbaseIcons.Filled.Adjust
    }

/** 通知行语义色：模块的 [NotifTint] → 主题角色。 */
val Notification.tint: TintRole
    get() = when (tintKey) {
        NotifTint.ACCENT -> TintRole.ACCENT
        NotifTint.SUCCESS -> TintRole.SUCCESS
        NotifTint.DANGER -> TintRole.DANGER
        NotifTint.WARNING -> TintRole.WARNING
        NotifTint.DONE -> TintRole.DONE
        NotifTint.NEUTRAL -> TintRole.NEUTRAL
        NotifTint.NEUTRAL_SUBTLE -> TintRole.NEUTRAL_SUBTLE
    }

/** 原因标签色：模块的 [NotifTint] → 主题角色。 */
val Notification.reasonColor: TintRole
    get() = when (reasonColorKey) {
        NotifTint.ACCENT -> TintRole.ACCENT
        NotifTint.SUCCESS -> TintRole.SUCCESS
        NotifTint.DANGER -> TintRole.DANGER
        NotifTint.WARNING -> TintRole.WARNING
        NotifTint.DONE -> TintRole.DONE
        NotifTint.NEUTRAL -> TintRole.NEUTRAL
        NotifTint.NEUTRAL_SUBTLE -> TintRole.NEUTRAL_SUBTLE
    }

/**
 * 原因码 → 文案资源 ID（首页待处理条目的「为什么找你」与列表行的原因标签共用同一张表）。
 *
 * 原始 reason 字符串先由模块归一化成 [NotifReason]（认不出的落 [NotifReason.OTHER]），
 * 再在这里取资源 —— 调用方不各自抄一份 `when`。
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

/** 原因标签的**资源 ID**（不是文案）：模型层不认识 Context，交由 UI 侧 stringResource 解析。 */
@get:StringRes
val Notification.reasonLabelRes: Int
    get() = reasonLabelResOf(reasonKind)

// ───────────────────────── 相对时间（读 `R`，渲染期计算） ─────────────────────────

/**
 * 相对时间（**渲染期计算**，输入原始毫秒时间戳）。
 *
 * 放在渲染期而不是解析期的原因见 [Notification.updatedAtMs] 的注释；
 * 预加载快照会存几十分钟，解析期算好的相对时间必然失真。
 *
 * 返回 [LocalizedText] 而不是 `String`：这里六档里**混着 string 与 plurals**
 * （「刚刚」是 string，「N 分钟前」是 plurals —— 英文要分 `1 minute ago` / `2 minutes ago`），
 * 所以需要一个能同时装下两者的载体。分档判断留在纯函数里，因此可单测。
 */
fun relativeTimeOf(ms: Long, nowMs: Long = System.currentTimeMillis()): LocalizedText {
    // 时间戳缺失：解析为空串，界面上不占位（不显示「1970 年」这类噪声）
    if (ms <= 0L) return LocalizedText()
    val diff = (nowMs - ms).coerceAtLeast(0L)
    val m = diff / 60000
    val h = diff / 3600000
    val d = diff / 86400000
    return when {
        m < 1 -> LocalizedText(R.string.relative_just_now)
        m < 60 -> LocalizedText.plural(R.plurals.relative_minutes, m.toInt(), listOf(m))
        h < 24 -> LocalizedText.plural(R.plurals.relative_hours, h.toInt(), listOf(h))
        d == 1L -> LocalizedText(R.string.relative_yesterday)
        d < 30 -> LocalizedText.plural(R.plurals.relative_days, d.toInt(), listOf(d))
        else -> {
            val dt = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
            LocalizedText(R.string.relative_date_md, listOf(dt.monthValue, dt.dayOfMonth))
        }
    }
}

// ───────────────────────── 筛选 / 视图维度（右下角面板用） ─────────────────────────

/**
 * 分类（面板第一段）。
 *
 * 与改造前的「未读 / 全部」两格相比新增两类：
 * - [PARTICIPATING]：服务端 `participating=true`（我参与/被提及的会话），此前没有入口；
 * - [DONE]：本地归档（GitHub 没有 done 列表，官方 App 也是本地维护），
 *   让「处理完的消息」有一个可回看的去处，而不是从列表里凭空消失。
 */
enum class NotifCategory(@StringRes val labelRes: Int) {
    UNREAD(R.string.notif_category_unread),
    ALL(R.string.notif_category_all),
    PARTICIPATING(R.string.notif_category_participating),
    DONE(R.string.notif_category_done),
}

/**
 * 「关注点」轴：这条通知**要我做什么**。
 *
 * 与 [NotifCategory]（状态：未读 / 全部 / 参与 / 已完成）**正交**：状态回答「这条还在不在收件箱里」，
 * 关注点回答「它是不是我现在要处理的那一类」。两者相乘才是「专精查看」——
 * 例如「未读 × 待我处理」就是真正的待办队列，「全部 × CI」就是构建看板。
 *
 * ⚠️ 轴只能到 6 个：抽屉里是一行方块标签，再多就会换行、把「分类」段撑到一屏之外。
 * 想加新的先问「它能不能由现有 6 个的组合表达」——例如「我参与的评论」= 参与 + 有人回复。
 */
enum class NotifFocus(@StringRes val labelRes: Int) {
    /**
     * **真正等我审批**的 PR（需要富化：`NotifReviewStage.waitingOnMe`）。
     *
     * 与 [ACTION] 的区别正是用户指出的那一点：`reason == review_requested` 只证明
     * 「GitHub 记过一次审查请求」，不代表现在还等我（可能已审 / 已合并 / 已关闭）。
     * 这一项**必须**有 [NotifPrMeta] 才判定；未核对时计数显示为空，而不是 0。
     */
    REVIEW(R.string.notif_focus_review),

    /** 等我动手：被 @ / 被指派 / 被请求审查（**不依赖富化**的近似口径）。 */
    ACTION(R.string.notif_focus_action),

    /** 有人在本会话里说话（不含 CI 与状态变更）。 */
    REPLY(R.string.notif_focus_reply),

    /** 工作流 / 检查运行结果（折叠后一折一行）。 */
    CI(R.string.notif_focus_ci),

    /** 新版本发布。 */
    RELEASE(R.string.notif_focus_release),

    /** 安全告警 / 依赖漏洞。 */
    SECURITY(R.string.notif_focus_security),

    /**
     * 有未解决讨论（`reviewThreads` 里存在 `isResolved = false`）。
     *
     * 代价最高的一项（每 PR 一次 50 节点的 connection），所以**按需**：只有用户选中它之后才扫，
     * 且扫描结果 TTL 5 分钟。没扫到的行不匹配（未知 ≠ 没有），计数在扫完前不显示数字。
     */
    UNRESOLVED(R.string.notif_focus_unresolved),
}

/** 「待我处理」包含的 reason。与模块里原因表的 `highSignal` 同源，但这里是**可筛**的判据。 */
private val ACTION_REASONS = setOf("review_requested", "assign", "mention", "team_mention")

/**
 * 一条通知是否落在某个关注点里（纯函数，钉子见 `NotificationFocusTest`）。
 *
 * 判据只读 [Notification.reason] / [Notification.subjectType] 两个原始字段 ——
 * 不引入新的网络字段，也不依赖解析期派生的图标/颜色，因此后端新增 reason 时
 * 最坏只是「不落进任何关注点」，不会把整条通知判错。
 */
fun matchesFocus(
    n: Notification,
    focus: NotifFocus,
    meta: NotifPrMeta? = null,
    /** 未解决讨论数；`null` = 还没扫过（不等于 0）。 */
    unresolvedThreads: Int? = null,
): Boolean = when (focus) {
    // 唯一需要富化的关注点：判据是「PR 现在还等我吗」，不是「reason 说了什么」
    NotifFocus.REVIEW -> stageOf(meta).waitingOnMe
    NotifFocus.UNRESOLVED -> (unresolvedThreads ?: 0) > 0
    NotifFocus.ACTION -> n.reason in ACTION_REASONS
    NotifFocus.REPLY -> n.reason == "comment"
    NotifFocus.CI -> n.reason == "ci_activity"
    NotifFocus.RELEASE -> n.subjectType == "Release"
    NotifFocus.SECURITY ->
        n.reason == "security_alert" ||
            n.subjectType == "RepositoryVulnerabilityAlert" ||
            n.subjectType == "RepositoryAdvisory"
}

/**
 * 空集合 = 不筛（沿用「未选即全部」的全局口径）。多选之间是**并集**。
 *
 * [meta] 只有 `REVIEW` 用得上：没传 / 没核对完时它不匹配任何行（**不会**退化成
 * 「reason 里带 review_requested 就算」——那就又变成近似口径，而这一项存在的意义就是不近似）。
 */
fun matchesAnyFocus(
    n: Notification,
    focus: Set<NotifFocus>,
    meta: NotifPrMeta? = null,
    unresolvedThreads: Int? = null,
): Boolean = focus.isEmpty() || focus.any { matchesFocus(n, it, meta, unresolvedThreads) }

/**
 * 顶栏「扩展常驻槽」上的**功能列表**：提前预设好的一套口径，自带判定。
 *
 * 与抽屉里的参数是**两层**：列表判定 ∧ 分类 ∧ 参数 同时成立，列表不写任何抽屉状态。
 * 判据只读 [Notification.reason] / [Notification.subjectType] 两个原始字段，
 * 不依赖富化，后端新增 reason / 类型时最坏只是「不落进这个列表」。
 */
enum class NotifList(@StringRes val labelRes: Int) {
    /** 全部 PR（不分 reason）。 */
    PR(R.string.notif_list_pr),

    /** 订阅仓库产生的通知（没有直接参与）。 */
    SUBSCRIBED(R.string.notif_list_subscribed),

    /** 被指派给我的 Issue（`assign` ∧ `Issue`）。 */
    ASSIGNED_ISSUE(R.string.notif_list_assigned_issue),

    /**
     * 过往 Issue：本地归档里处理过的 Issue / PR。
     *
     * 它**不是一条判定**，而是另一套数据源（主列表换成归档条目，抽屉的分类与参数不参与），
     * 所以 [matchesList] 对它恒真 —— 走普通管线的旁路（计数等）不会因此出错。
     */
    PAST_ISSUE(R.string.label_past_issues),
}

/** 一条通知是否落在某个功能列表里（纯函数，钉子见 `NotificationListTest`）。`null` = 没有应用列表。 */
fun matchesList(n: Notification, list: NotifList?): Boolean = when (list) {
    null -> true
    NotifList.PR -> n.subjectType == "PullRequest"
    NotifList.SUBSCRIBED -> n.reason == "subscribed"
    NotifList.ASSIGNED_ISSUE -> n.reason == "assign" && n.subjectType == "Issue"
    // 另一套数据源，见 [NotifList.PAST_ISSUE]
    NotifList.PAST_ISSUE -> true
}

/** 时间范围（客户端过滤，基于 `updated_at`）。 */
enum class NotifRange(@StringRes val labelRes: Int, val maxAgeMs: Long?) {
    TODAY(R.string.notif_range_today, 24 * 60 * 60 * 1000L),
    THREE_DAYS(R.string.notif_range_three_days, 3 * 24 * 60 * 60 * 1000L),
    WEEK(R.string.notif_range_week, 7 * 24 * 60 * 60 * 1000L),
    ALL(R.string.notif_range_all, null),
}

/** 排序。 */
enum class NotifSort(@StringRes val labelRes: Int) {
    NEWEST(R.string.notif_sort_newest),
    OLDEST(R.string.notif_sort_oldest),
    UNREAD_FIRST(R.string.notif_sort_unread_first),

    /**
     * 等我审批优先（需要 [NotifPrMeta]）。
     *
     * 没有富化结果的行**排在后面**而不是被藏起来：未核对 ≠ 不需要处理。
     * 组内仍按时间倒序（同一天里先看新的）。
     */
    REVIEW_FIRST(R.string.notif_sort_review_first),
}

/** 类型筛选用到的**短名**（面板芯片与列表胶囊共用，避免同类型两种文案）。 */
/**
 * 类型短名的资源 ID；**没有对应资源时返回 null**。
 *
 * 这个 null 就是「未知类型原样透出、不吞掉后端新增类型」这条约定的载体 ——
 * 它可单测（`NotificationModelsTest` 里那条钉子），UI 侧按 null 回落到 `subjectType`。
 * 之所以不让模型层直接给文案：这里没有 Context。
 */
internal fun typeShortNameResOrNull(subjectType: String): Int? =
    typeShortNameRes(subjectType).takeIf { it != 0 }

@StringRes
fun typeShortNameRes(subjectType: String): Int = when (subjectType) {
    "PullRequest" -> R.string.notif_type_short_pr
    "Discussion" -> R.string.notif_type_short_discussion
    "Release" -> R.string.notif_type_short_release
    "Commit" -> R.string.notif_type_short_commit
    "CheckSuite", "CheckRun", "WorkflowRun" -> R.string.notif_type_short_workflow
    "RepositoryVulnerabilityAlert", "RepositoryAdvisory" -> R.string.notif_type_short_security
    // 未知类型原样透出：模型层给不出资源 ID，用 0 表示「没有对应资源」，
    // 调用方按 0 判断后回落到原始 subjectType
    else -> 0
}

// ───────────────────────── 通知显示模式（用户可选，默认平铺） ─────────────────────────

/** 通知列表显示模式：平铺 / 按仓库分组 / 按 thread 合并 / 两级折叠 */
enum class NotifLayout(@StringRes val labelRes: Int, @StringRes val descRes: Int) {
    FLAT(R.string.notif_layout_flat, R.string.notif_layout_flat_desc),
    GROUP_BY_REPO(R.string.notif_layout_group_by_repo, R.string.notif_layout_group_by_repo_desc),
    MERGE_BY_THREAD(R.string.notif_layout_merge_by_thread, R.string.notif_layout_merge_by_thread_desc),
    TWO_LEVEL(R.string.notif_layout_two_level, R.string.notif_layout_two_level_desc),
}

/** 读取通知显示模式（未设置默认 FLAT） */
fun readNotifLayout(context: Context): NotifLayout {
    val name = SettingsKeys.prefs(context)
        .getString(SettingsKeys.NOTIF_LAYOUT, null) ?: return NotifLayout.FLAT
    return NotifLayout.entries.firstOrNull { it.name == name } ?: NotifLayout.FLAT
}

/** 持久化通知显示模式 */
fun writeNotifLayout(context: Context, layout: NotifLayout) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.NOTIF_LAYOUT, layout.name).apply()
}

/**
 * 通知显示模式的**运行时真源**（照 `ui/theme/ThemeRuntime.kt` 的形状）。
 *
 * ## 为什么不能各页各持一份 `remember { readNotifLayout(context) }`
 *
 * 显示模式有**两个入口**：消息页右下角面板、设置 → 通知 → 通知显示模式。
 * 两个页面各自 `remember` 一份的话，谁后改都不会通知对方：
 * 在设置页选了「平铺」，退回消息页看到的仍是进来时那份（按仓库分组）——
 * 用户看到的是「选了平铺，列表还是按仓库分组」，也就是**设置不生效**。
 * 更麻烦的是它只在「消息页还活着」时复现：TabSwitcher 重建页面后又是对的，
 * 于是变成「偶尔不生效」，最难查的那类。
 *
 * 单一真源 + `StateFlow`：两个入口都写它、都读它，改完立刻就一致（不需要重建页面）。
 * 落盘仍是 [writeNotifLayout]（prefs），所以杀进程重进也保持。
 */
object NotifLayoutRuntime {

    private val _layout = MutableStateFlow(NotifLayout.FLAT)

    /** 当前显示模式。页面用 `collectAsState()` 订阅。 */
    val layout: StateFlow<NotifLayout> = _layout.asStateFlow()

    /**
     * 启动时同步一次持久化的档位（由 `MainActivity` 调用，照 `ThemeRuntime.init` 的形状）。
     *
     * 必须在 `setContent` **之前**调：`collectAsState()` 的初始值是 [NotifLayout.FLAT]，
     * 若等页面进入再同步，存了「按仓库分组」的用户会先看到一帧平铺再跳成分组。
     * 页内不重复同步 —— 写入口只有两个，都走 [set]，内存里的值不会落后于 prefs。
     */
    fun init(context: Context) {
        _layout.value = readNotifLayout(context)
    }

    /** 改模式：内存与 prefs 一起写，两个入口共享。 */
    fun set(context: Context, layout: NotifLayout) {
        writeNotifLayout(context, layout)
        _layout.value = layout
    }
}
