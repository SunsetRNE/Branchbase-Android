package com.branchbase.messages.model

import com.branchbase.messages.model.notificationOf
import com.branchbase.messages.review.NotifCiState
import com.branchbase.messages.review.NotifMyReview
import com.branchbase.messages.review.NotifPrMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶栏轨道「功能列表」的钉子（`matchesList`，纯函数）。
 *
 * 列表是**预设的一套口径**：判错一条的后果是「点了『订阅通知』却混进别的通知」或
 * 「点了『待我审查 PR』却漏掉一条」—— 用户会以为这一类不存在。
 *
 * 这里钉三件事：
 * 1. 各列表的**边界**（哪些 reason / subjectType 落进来）；
 * 2. 没有应用列表（`null`）时全部通过 —— 列表与抽屉参数是两层，不应用就是「不筛」；
 * 3. 后端新增 reason / 类型时**不误判**：认不出的不落进任何按判定筛的列表。
 *
 * 「被分派给我的议题」528 起是**搜索源**（不是判定）：它的口径是 issue 现在的 assignees，
 * 与收件箱里有没有一条 `assign` 通知无关 —— 见 [数据源按列表分路] 与 [只有搜索源带查询串]。
 */
class NotificationListTest {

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
    fun `没有应用列表时全部通过`() {
        assertTrue(matchesList(n(), null))
        assertTrue(matchesList(n(reason = "future_reason", type = "FutureType"), null))
    }

    @Test
    fun `PR 列表只看类型，不看 reason`() {
        assertTrue(matchesList(n(reason = "review_requested", type = "PullRequest"), NotifList.PR))
        assertTrue(matchesList(n(reason = "subscribed", type = "PullRequest"), NotifList.PR))
        assertFalse(matchesList(n(reason = "review_requested", type = "Issue"), NotifList.PR))
    }

    @Test
    fun `订阅通知只认 subscribed`() {
        assertTrue(matchesList(n(reason = "subscribed", type = "Issue"), NotifList.SUBSCRIBED))
        assertTrue(matchesList(n(reason = "subscribed", type = "Release"), NotifList.SUBSCRIBED))
        assertFalse(matchesList(n(reason = "mention", type = "Issue"), NotifList.SUBSCRIBED))
        assertFalse(matchesList(n(reason = "ci_activity", type = "CheckSuite"), NotifList.SUBSCRIBED))
    }

    @Test
    fun `被分派给我的议题不看收件箱里的 reason`() {
        // 528 起它是搜索源（`assignee:@me type:issue state:open`）：收件箱里有没有 assign 通知都影响不到它，
        // 所以判定恒真 —— 自己指派给自己的、thread 已 done 的都不该因为「没有通知」而被漏掉
        assertTrue(matchesList(n(reason = "assign", type = "Issue"), NotifList.ASSIGNED_ISSUE))
        assertTrue(matchesList(n(reason = "subscribed", type = "Issue"), NotifList.ASSIGNED_ISSUE))
        assertTrue(matchesList(n(reason = "future_reason", type = "FutureType"), NotifList.ASSIGNED_ISSUE))
    }

    /** 一条「现在还等我审批」的 PR 富化结果（`requestedOfMe` 且我还没给结论）。 */
    private fun waitingMeta(threadId: String = "t") = NotifPrMeta(
        threadId = threadId,
        state = "OPEN",
        isDraft = false,
        ci = NotifCiState.NONE,
        myReview = NotifMyReview.NONE,
        myReviewAtMs = 0L,
        lastCommitAtMs = 0L,
        reviewDecision = "REVIEW_REQUIRED",
        requestedOfMe = true,
        labels = emptyList(),
        milestone = null,
        fetchedAtMs = 0L,
    )

    @Test
    fun `待我审查 PR 只认现在还等我审批的 PR`() {
        val pr = n(reason = "review_requested", type = "PullRequest")
        assertTrue(matchesList(pr, NotifList.REVIEW_PR, waitingMeta()))
        // 没核对到（meta 为空）不匹配 —— 宁可先不显示，也不退化成「请求过审查就算」
        assertFalse(matchesList(pr, NotifList.REVIEW_PR))
        // Issue 再怎么「等我」也不是 PR
        assertFalse(matchesList(n(reason = "assign", type = "Issue"), NotifList.REVIEW_PR, waitingMeta()))
        // reason 说了不算：同一个列表不看 reason，只看富化出来的结论
        assertTrue(matchesList(n(reason = "subscribed", type = "PullRequest"), NotifList.REVIEW_PR, waitingMeta()))
    }

    @Test
    fun `待我审查 PR 排除了已审完的 PR`() {
        val pr = n(reason = "review_requested", type = "PullRequest")
        val approved = waitingMeta().copy(myReview = NotifMyReview.APPROVED, myReviewAtMs = 5_000L, lastCommitAtMs = 1_000L)
        assertFalse(matchesList(pr, NotifList.REVIEW_PR, approved))
        // 已合并 / 已关闭 / 草稿都不在等我
        assertFalse(matchesList(pr, NotifList.REVIEW_PR, waitingMeta().copy(state = "MERGED")))
        assertFalse(matchesList(pr, NotifList.REVIEW_PR, waitingMeta().copy(state = "CLOSED")))
        assertFalse(matchesList(pr, NotifList.REVIEW_PR, waitingMeta().copy(isDraft = true)))
    }

    @Test
    fun `未知 reason 与未知类型不落进任何按判定筛的列表`() {
        val unknown = n(reason = "future_reason", type = "FutureType")
        // 「另一套数据源」的列表（归档 / 搜索）不是判定，不参与这条
        NotifList.entries.filter { it.source == NotifListSource.INBOX }.forEach { list ->
            assertFalse(list.name, matchesList(unknown, list))
        }
    }

    @Test
    fun `另一套数据源的列表不是判定：任何通知都算通过`() {
        // 主列表换成归档条目 / 搜索结果，matchesList 恒真只为让计数等旁路不出错
        listOf(NotifList.ASSIGNED_ISSUE, NotifList.PAST_ISSUE, NotifList.PAST_PR, NotifList.PAST_HISTORY_ISSUE).forEach { list ->
            assertTrue(list.name, matchesList(n(), list))
            assertTrue(list.name, matchesList(n(reason = "future_reason", type = "FutureType"), list))
        }
    }

    @Test
    fun `数据源按列表分路`() {
        assertEquals(NotifListSource.INBOX, NotifList.PR.source)
        assertEquals(NotifListSource.INBOX, NotifList.SUBSCRIBED.source)
        assertEquals(NotifListSource.INBOX, NotifList.REVIEW_PR.source)
        assertEquals(NotifListSource.SEARCH, NotifList.PAST_ISSUE.source)
        assertEquals(NotifListSource.SEARCH, NotifList.ASSIGNED_ISSUE.source)
        assertEquals(NotifListSource.SEARCH, NotifList.PAST_PR.source)
        assertEquals(NotifListSource.SEARCH, NotifList.PAST_HISTORY_ISSUE.source)
    }

    @Test
    fun `只有搜索源带查询串`() {
        // 指派的**现状**只在 issue 的 assignees 里：现在还指派给我、且没关闭的
        assertEquals("assignee:@me type:issue state:open", NotifList.ASSIGNED_ISSUE.searchQuery)
        assertEquals("involves:@me type:pr is:closed", NotifList.PAST_PR.searchQuery)
        // 历史 Issue 不设状态限定：开着与关着的都在（`involves` 已含「我评论过的」）
        assertEquals("involves:@me type:issue", NotifList.PAST_HISTORY_ISSUE.searchQuery)
        // 过往 Issue：远端的「已经结束」—— 我参与过的、关闭或已合并的 Issue / PR（不限类型）
        assertEquals("involves:@me is:closed", NotifList.PAST_ISSUE.searchQuery)
        listOf(NotifList.PR, NotifList.SUBSCRIBED, NotifList.REVIEW_PR)
            .forEach { assertNull(it.name, it.searchQuery) }
    }
}
