package com.branchbase.ui.notification

import com.branchbase.messages.model.collapseCiRuns
import com.branchbase.messages.model.notificationOf
import com.branchbase.messages.review.NotifCiState
import com.branchbase.messages.review.NotifMyReview
import com.branchbase.messages.review.NotifPrMeta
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
 * 1. 各关注点的**边界**（哪些 reason / subjectType 落进来）；「待我审批」另钉一条：
 *    它只认富化结果，**绝不退回** `reason == review_requested` 这种近似；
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
    fun `发布看 subjectType`() {
        assertTrue(matchesFocus(n(type = "Release"), NotifFocus.RELEASE))
        assertFalse(matchesFocus(n(type = "PullRequest"), NotifFocus.RELEASE))
    }

    // ── 「待我审批」：必须靠富化，不许退回 reason 近似 ──

    private fun meta(
        myReview: NotifMyReview = NotifMyReview.NONE,
        requested: Boolean = true,
        state: String = "OPEN",
        draft: Boolean = false,
        lastCommitAt: Long = 0L,
        myReviewAt: Long = 0L,
    ) = NotifPrMeta(
        threadId = "t",
        state = state,
        isDraft = draft,
        ci = NotifCiState.SUCCESS,
        myReview = myReview,
        myReviewAtMs = myReviewAt,
        lastCommitAtMs = lastCommitAt,
        reviewDecision = "REVIEW_REQUIRED",
        requestedOfMe = requested,
        labels = emptyList(),
        milestone = null,
        fetchedAtMs = 0L,
    )

    @Test
    fun `待我审批：首次待审与复审都命中`() {
        assertTrue(matchesFocus(n(reason = "review_requested", type = "PullRequest"), NotifFocus.REVIEW, meta()))
        assertTrue(
            matchesFocus(
                n(reason = "review_requested", type = "PullRequest"),
                NotifFocus.REVIEW,
                meta(myReview = NotifMyReview.CHANGES_REQUESTED, myReviewAt = 1_000, lastCommitAt = 5_000),
            ),
        )
    }

    @Test
    fun `待我审批：没有富化结果时不命中（宁可少显示，也不冒充待办）`() {
        assertFalse(matchesFocus(n(reason = "review_requested", type = "PullRequest"), NotifFocus.REVIEW, null))
    }

    @Test
    fun `待我审批：reason 是 review_requested 但我已经批过 → 不命中`() {
        val approved = meta(myReview = NotifMyReview.APPROVED, myReviewAt = 5_000, lastCommitAt = 1_000)
        assertFalse(matchesFocus(n(reason = "review_requested", type = "PullRequest"), NotifFocus.REVIEW, approved))
    }

    @Test
    fun `待我审批：PR 已合并或草稿时都不命中`() {
        assertFalse(matchesFocus(n(type = "PullRequest"), NotifFocus.REVIEW, meta(state = "MERGED")))
        assertFalse(matchesFocus(n(type = "PullRequest"), NotifFocus.REVIEW, meta(draft = true)))
    }

    @Test
    fun `待我审批：我打回但作者没改 → 不命中（在等别人）`() {
        val m = meta(myReview = NotifMyReview.CHANGES_REQUESTED, myReviewAt = 5_000, lastCommitAt = 1_000)
        assertFalse(matchesFocus(n(type = "PullRequest"), NotifFocus.REVIEW, m))
    }

    @Test
    fun `未解决讨论：只有大于 0 才命中，没扫过不等于 0`() {
        assertTrue(matchesFocus(n(type = "PullRequest"), NotifFocus.UNRESOLVED, unresolvedThreads = 2))
        assertFalse(matchesFocus(n(type = "PullRequest"), NotifFocus.UNRESOLVED, unresolvedThreads = 0))
        // 没扫过（null）→ 不命中；配合空态的「正在核对」提示，绝不冒充「没有」
        assertFalse(matchesFocus(n(type = "PullRequest"), NotifFocus.UNRESOLVED, unresolvedThreads = null))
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
