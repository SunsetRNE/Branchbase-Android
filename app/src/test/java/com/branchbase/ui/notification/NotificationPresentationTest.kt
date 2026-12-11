package com.branchbase.ui.notification

import com.branchbase.R
import com.branchbase.messages.model.NotifIcon
import com.branchbase.messages.model.NotifReason
import com.branchbase.messages.model.NotifTint
import com.branchbase.messages.model.notificationOf
import com.branchbase.theme.TintRole
import com.branchbase.uikit.icons.BranchbaseIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 模块 key → 壳展示类型的映射钉子（M3，`NotificationPresentation.kt`）。
 *
 * ## 防的是什么
 *
 * `:messages` 是纯逻辑层，模型只给 [NotifIcon] / [NotifTint] / [NotifReason] 三个枚举 key，
 * 由壳映射成图标 / 主题角色 / `R.string`。映射漏一个分支编译不过（穷尽 `when`），
 * 但**映射到错的资源不报错** —— 表现是「所有通知长一个样」或「原因标签全是同一句」，
 * 而这种错只有在真机上看消息页才会发现。所以这里把每个 key 都过一遍。
 */
class NotificationPresentationTest {

    private fun n(reason: String = "subscribed", subjectType: String = "Issue") = notificationOf(
        id = "t1",
        unread = true,
        reason = reason,
        subjectType = subjectType,
        title = "标题",
        url = "https://api.github.com/repos/a/b/issues/1",
        latestCommentUrl = null,
        repoFullName = "a/b",
        updatedAtMs = 1L,
    )

    @Test
    fun `每个原因 key 都有文案资源`() {
        NotifReason.entries.forEach { reason ->
            assertNotEquals("${reason.name} 没有映射到文案资源", 0, reasonLabelResOf(reason))
        }
        // 五个「要我动手」的原因各有各的文案，不许串
        listOf(
            NotifReason.MENTION to R.string.notif_reason_mention,
            NotifReason.TEAM_MENTION to R.string.notif_reason_team_mention,
            NotifReason.REVIEW_REQUESTED to R.string.notif_reason_review_requested,
            NotifReason.ASSIGN to R.string.notif_reason_assign,
            NotifReason.SECURITY_ALERT to R.string.notif_reason_security_alert,
        ).forEach { (reason, res) -> assertEquals(reason.name, res, reasonLabelResOf(reason)) }
    }

    @Test
    fun `认不出的 reason 与 manual 沿用订阅那句`() {
        assertEquals(R.string.notif_reason_subscribed, reasonLabelResOf("subscribed"))
        assertEquals(R.string.notif_reason_subscribed, reasonLabelResOf("manual"))
        assertEquals(R.string.notif_reason_subscribed, reasonLabelResOf("future_reason"))
        // 原始字符串入口（首页「为什么找你」）与行上的扩展属性读的是同一张表
        assertEquals(reasonLabelResOf("review_requested"), n(reason = "review_requested").reasonLabelRes)
        assertEquals(R.string.notif_reason_review_requested, n(reason = "review_requested").reasonLabelRes)
    }

    @Test
    fun `每个图标 key 都有图标`() {
        NotifIcon.entries.forEach { icon ->
            val n = n(subjectType = "Issue").copy(iconKey = icon)
            // 类型是 ImageVector（非空），这里钉的是「没有落到同一个兜底图标上」
            assertNotEquals("${icon.name} 落到了未初始化的图标", null, n.icon)
        }
        assertSame(BranchbaseIcons.AutoMirrored.Filled.CallMerge, n(subjectType = "PullRequest").icon)
        assertSame(BranchbaseIcons.Filled.PlayCircle, n(subjectType = "CheckSuite").icon)
        assertSame(BranchbaseIcons.Filled.PlayCircle, n(subjectType = "WorkflowRun").icon)
        assertSame(BranchbaseIcons.Filled.Warning, n(subjectType = "RepositoryAdvisory").icon)
        assertSame(BranchbaseIcons.Filled.Adjust, n(subjectType = "FutureType").icon)
    }

    @Test
    fun `每个语义色 key 都有主题角色`() {
        NotifTint.entries.forEach { tint ->
            val n = n().copy(tintKey = tint, reasonColorKey = tint)
            assertEquals("${tint.name} 应映射到同名主题角色", TintRole.valueOf(tint.name), n.tint)
            assertEquals(TintRole.valueOf(tint.name), n.reasonColor)
        }
        assertEquals(TintRole.DONE, n(subjectType = "PullRequest").tint)
        assertEquals(TintRole.DANGER, n(subjectType = "CheckSuite").tint)
        assertEquals(TintRole.NEUTRAL, n(subjectType = "FutureType").tint)
        assertEquals(TintRole.ACCENT, n(reason = "mention").reasonColor)
    }

    @Test
    fun `映射只在 NotificationPresentation 一处`() {
        // 页面里不许再各自写一份 `when (iconKey)` / `reasonLabelResOf` 的副本：
        // 两份映射迟早会分叉，而分叉的那天只有真机能看出来。
        val dir = java.io.File("src/main/java/com/branchbase/ui/notification")
        val offenders = dir.listFiles { f -> f.isFile && f.extension == "kt" && f.name != "NotificationPresentation.kt" }
            .orEmpty()
            .flatMap { f ->
                f.readLines().mapIndexedNotNull { i, line ->
                    if (line.contains("when (iconKey)") || line.contains("when (tintKey)") || line.contains("when (reasonColorKey)")) {
                        "${f.name}:${i + 1}: ${line.trim()}"
                    } else {
                        null
                    }
                }
            }
        assertEquals("key → 展示类型的映射应只在 NotificationPresentation.kt：\n" + offenders.joinToString("\n"), 0, offenders.size)
    }
}
