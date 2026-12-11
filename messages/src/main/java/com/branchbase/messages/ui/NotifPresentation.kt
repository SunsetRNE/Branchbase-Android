package com.branchbase.messages.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.branchbase.messages.NotifOwnedKey
import com.branchbase.messages.NotifPluralKey
import com.branchbase.messages.NotifTextKey
import com.branchbase.messages.model.NotifIcon
import com.branchbase.messages.model.NotifReason
import com.branchbase.messages.model.NotifTint
import com.branchbase.messages.model.Notification
import com.branchbase.messages.model.notifReasonOf
import com.branchbase.theme.TintRole
import com.branchbase.uikit.icons.BranchbaseIcons
import java.util.Calendar

/**
 * 通知的**展示层口径**（versionCode 513 / M6 从壳的 `NotificationPresentation.kt` 搬进来）。
 *
 * ## 为什么分成两半
 *
 * 模型层的 [Notification] 只带 [NotifIcon] / [NotifTint] / [NotifReason] 三个**枚举 key**（M3 裁决：
 * 模型层不依赖 `:ui-kit` / `:theme-api`），由这里映射成 [ImageVector] / [TintRole] / 文案 key。
 * M6 之前这一层在壳里（模块当时是纯 Kotlin）；页面搬进模块后，映射跟着页面走 —— 壳里只剩
 * 「共享 key → 壳自己的 `R`」（`ui/notification/NotifTextShell.kt`）。
 *
 * 映射写成**扩展属性**，页面的读法（`n.icon` / `n.tint` / `n.reasonColor`）一个字都不用改。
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
 * 原因码 → 文案 key（列表行的原因标签用；首页「为什么找你」经壳的 `reasonLabelResOf` 读同一组共享键）。
 *
 * 原始 reason 字符串先由模块归一化成 [NotifReason]（认不出的落 [NotifReason.OTHER]），
 * 再在这里取 key —— 调用方不各自抄一份 `when`。
 */
fun reasonLabelKeyOf(reason: String): NotifTextKey = reasonLabelKeyOf(notifReasonOf(reason))

/** [NotifReason] → 文案 key（穷尽 `when`，新增 key 漏映射编译不过）。 */
fun reasonLabelKeyOf(reason: NotifReason): NotifTextKey = when (reason) {
    NotifReason.MENTION -> NotifTextKey.NOTIF_REASON_MENTION
    NotifReason.TEAM_MENTION -> NotifTextKey.NOTIF_REASON_TEAM_MENTION
    NotifReason.REVIEW_REQUESTED -> NotifTextKey.NOTIF_REASON_REVIEW_REQUESTED
    NotifReason.ASSIGN -> NotifTextKey.NOTIF_REASON_ASSIGN
    NotifReason.SECURITY_ALERT -> NotifTextKey.NOTIF_REASON_SECURITY_ALERT
    NotifReason.CI_ACTIVITY -> NotifTextKey.NOTIF_REASON_CI_ACTIVITY
    NotifReason.STATE_CHANGE -> NotifTextKey.NOTIF_REASON_STATE_CHANGE
    NotifReason.COMMENT -> NotifTextKey.NOTIF_REASON_COMMENT
    NotifReason.AUTHOR -> NotifTextKey.NOTIF_REASON_AUTHOR
    // 「你订阅的」「手动」「认不出的新 reason」历史上就是同一句
    NotifReason.SUBSCRIBED, NotifReason.MANUAL, NotifReason.OTHER -> NotifTextKey.NOTIF_REASON_SUBSCRIBED
}

/** 原因标签的文案 key（不是文案）：模型层不认识 Context，交由 UI 侧 [notifText] 解析。 */
val Notification.reasonLabelKey: NotifTextKey
    get() = reasonLabelKeyOf(reasonKind)

// ───────────────────────── 类型短名 ─────────────────────────

/**
 * 类型筛选用到的**短名**（面板芯片与列表胶囊共用，避免同类型两种文案）的文案 key；
 * **没有对应文案时返回 null**。
 *
 * 这个 null 就是「未知类型原样透出、不吞掉后端新增类型」这条约定的载体 ——
 * 它可单测（模块 `NotificationModelsTest` 里那条钉子），UI 侧按 null 回落到 `subjectType`。
 */
fun typeShortNameKeyOrNull(subjectType: String): NotifOwnedKey? = when (subjectType) {
    "PullRequest" -> NotifOwnedKey.NOTIF_TYPE_SHORT_PR
    "Discussion" -> NotifOwnedKey.NOTIF_TYPE_SHORT_DISCUSSION
    "Release" -> NotifOwnedKey.NOTIF_TYPE_SHORT_RELEASE
    "Commit" -> NotifOwnedKey.NOTIF_TYPE_SHORT_COMMIT
    "CheckSuite", "CheckRun", "WorkflowRun" -> NotifOwnedKey.NOTIF_TYPE_SHORT_WORKFLOW
    "RepositoryVulnerabilityAlert", "RepositoryAdvisory" -> NotifOwnedKey.NOTIF_TYPE_SHORT_SECURITY
    // 未知类型原样透出：模型层给不出文案，调用方按 null 判断后回落到原始 subjectType
    else -> null
}

// ───────────────────────── 相对时间（渲染期计算） ─────────────────────────

/**
 * 相对时间的一档：**哪一句文案 + 什么数量 + 按什么顺序传参**（不带资源 ID）。
 *
 * 六档里**混着 string 与 plurals**（「刚刚」是 string，「N 分钟前」是 plurals —— 英文要分
 * `1 minute ago` / `2 minutes ago`），所以需要一个能同时装下两者的载体。分档判断留在纯函数里，因此可单测。
 */
sealed interface NotifRelativeTime {

    /** 时间戳缺失：解析为空串，界面上不占位（不显示「1970 年」这类噪声）。 */
    data object None : NotifRelativeTime

    data class Text(val key: NotifTextKey, val args: List<Any> = emptyList()) : NotifRelativeTime

    data class Plural(val key: NotifPluralKey, val quantity: Int, val args: List<Any>) : NotifRelativeTime
}

/**
 * 相对时间（**渲染期计算**，输入原始毫秒时间戳）。
 *
 * 放在渲染期而不是解析期的原因见 [Notification.updatedAtMs] 的注释；
 * 预加载快照会存几十分钟，解析期算好的相对时间必然失真。
 *
 * 月 / 日用 `java.util.Calendar` 取（搬进模块前是 `java.time`）：模块没有开 core library desugaring
 * （只有 `:app` 为 Sora Editor 开了），`java.time` 在 minSdk 24 上不可用；两者都按系统默认时区取同一个值。
 */
fun relativeTimeOf(ms: Long, nowMs: Long = System.currentTimeMillis()): NotifRelativeTime {
    // 时间戳缺失：解析为空串，界面上不占位（不显示「1970 年」这类噪声）
    if (ms <= 0L) return NotifRelativeTime.None
    val diff = (nowMs - ms).coerceAtLeast(0L)
    val m = diff / 60000
    val h = diff / 3600000
    val d = diff / 86400000
    return when {
        m < 1 -> NotifRelativeTime.Text(NotifTextKey.RELATIVE_JUST_NOW)
        m < 60 -> NotifRelativeTime.Plural(NotifPluralKey.RELATIVE_MINUTES, m.toInt(), listOf(m))
        h < 24 -> NotifRelativeTime.Plural(NotifPluralKey.RELATIVE_HOURS, h.toInt(), listOf(h))
        d == 1L -> NotifRelativeTime.Text(NotifTextKey.RELATIVE_YESTERDAY)
        d < 30 -> NotifRelativeTime.Plural(NotifPluralKey.RELATIVE_DAYS, d.toInt(), listOf(d))
        else -> {
            val dt = Calendar.getInstance().apply { timeInMillis = ms }
            NotifRelativeTime.Text(
                NotifTextKey.RELATIVE_DATE_MD,
                listOf(dt.get(Calendar.MONTH) + 1, dt.get(Calendar.DAY_OF_MONTH)),
            )
        }
    }
}

/** 相对时间 → 当前语言的一句话（页面三处调用的读法）。 */
@Composable
fun relativeTimeText(ms: Long, nowMs: Long = System.currentTimeMillis()): String =
    when (val t = relativeTimeOf(ms, nowMs)) {
        NotifRelativeTime.None -> ""
        is NotifRelativeTime.Text -> notifText(t.key, *t.args.toTypedArray())
        is NotifRelativeTime.Plural -> notifTextPlural(t.key, t.quantity, *t.args.toTypedArray())
    }
