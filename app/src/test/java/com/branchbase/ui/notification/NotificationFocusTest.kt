package com.branchbase.ui.notification

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「关注点」轴的钉子（`matchesFocus` / `matchesAnyFocus`，纯函数）。
 *
 * 为什么值得单独钉：这一轴是**可筛的判据**，不是展示用的装饰色。
 * 判错一条的后果是「勾了『待我处理』却漏掉被 review_requested 的那条」——
 * 用户会以为自己没有待处理，而这类漏是最难被发现的（列表看起来很正常）。
 *
 * 所以这里钉三件事：
 * 1. 六个关注点各自的**边界**（哪些 reason / subjectType 落进来）；
 * 2. 多选是**并集**，空集是**不筛**（沿用全局「未选即全部」口径）；
 * 3. 后端新增 reason 时**不误判**：认不出的 reason 不会落进「待我处理」。
 */
class NotificationFocusTest {

    private fun n(reason: String = "subscribed", type: String = "Issue") = notificationOf(
        id = "t",
        unread = true,
        reason = reason,
        subjectType = type,
        title = "t",
        url = "https://api.github.com/repos/o/r/issues/1",
        latestCommentUrl = null,
        repoFullName = "o/r",
        updatedAtMs = 1_000L,
    )

    @Test
    fun `待我处理 includes the four action reasons`() {
        val actions = listOf("review_requested", "assign", "mention", "team_mention")
        actions.forEach { reason ->
            assertTrue(reason, matchesFocus(n(reason = reason), NotifFocus.ACTION))
        }
    }

    @Test
    fun `待我处理 excludes read-only reasons`() {
        // subscribed / comment / ci_activity / state_change 都只要「知道」，不要求动手
        listOf("subscribed", "comment", "ci_activity", "state_change").forEach { reason ->
            assertFalse(reason, matchesFocus(n(reason = reason), NotifFocus.ACTION))
        }
    }

    @Test
    fun `未知 reason 不会被当成待我处理`() {
        // 后端加新 reason（例如 future_reason）时，最坏是「不落进任何关注点」，而不是误判成待办
        assertFalse(matchesFocus(n(reason = "future_reason"), NotifFocus.ACTION))
    }

    @Test
    fun `CI 只认 ci_activity`() {
        assertTrue(matchesFocus(n(reason = "ci_activity", type = "CheckSuite"), NotifFocus.CI))
        assertFalse(matchesFocus(n(reason = "subscribed", type = "CheckSuite"), NotifFocus.CI))
        // 工作流形态的标题挂在别的原因上时不算 CI —— 与 collapseCiRuns 的判据同源
        assertFalse(matchesFocus(n(reason = "subscribed", type = "WorkflowRun"), NotifFocus.CI))
    }

    @Test
    fun `安全优先看 reason，也认两种漏洞类型`() {
        assertTrue(matchesFocus(n(reason = "security_alert"), NotifFocus.SECURITY))
        assertTrue(matchesFocus(n(reason = "subscribed", type = "RepositoryVulnerabilityAlert"), NotifFocus.SECURITY))
        assertTrue(matchesFocus(n(reason = "subscribed", type = "RepositoryAdvisory"), NotifFocus.SECURITY))
        assertFalse(matchesFocus(n(reason = "subscribed", type = "Issue"), NotifFocus.SECURITY))
    }

    @Test
    fun `发布看 subjectType，我创建的看 author`() {
        assertTrue(matchesFocus(n(type = "Release"), NotifFocus.RELEASE))
        assertFalse(matchesFocus(n(type = "PullRequest"), NotifFocus.RELEASE))
        assertTrue(matchesFocus(n(reason = "author"), NotifFocus.AUTHOR))
    }

    @Test
    fun `多选是并集，空集不筛`() {
        val reply = n(reason = "comment")
        val ci = n(reason = "ci_activity", type = "CheckSuite")
        val issue = n(reason = "subscribed")

        assertTrue(matchesAnyFocus(reply, setOf(NotifFocus.REPLY, NotifFocus.CI)))
        assertTrue(matchesAnyFocus(ci, setOf(NotifFocus.REPLY, NotifFocus.CI)))
        assertFalse(matchesAnyFocus(issue, setOf(NotifFocus.REPLY, NotifFocus.CI)))

        // 空集 = 不筛（勾选全部取消后列表要回到「这个分类的全部」）
        assertTrue(matchesAnyFocus(issue, emptySet()))
    }
}
