package com.branchbase.ui.notification

import com.branchbase.messages.model.notificationOf
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶栏轨道「功能列表」的钉子（`matchesList`，纯函数）。
 *
 * 列表是**预设的一套口径**：判错一条的后果是「点了『订阅通知』却混进别的通知」或
 * 「点了『被分派给我的议题』却漏掉一条」—— 用户会以为这一类不存在。
 *
 * 这里钉三件事：
 * 1. 各列表的**边界**（哪些 reason / subjectType 落进来）；
 * 2. 没有应用列表（`null`）时全部通过 —— 列表与抽屉参数是两层，不应用就是「不筛」；
 * 3. 后端新增 reason / 类型时**不误判**：认不出的不落进任何列表。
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
    fun `被分派给我的议题要同时满足 assign 与 Issue`() {
        assertTrue(matchesList(n(reason = "assign", type = "Issue"), NotifList.ASSIGNED_ISSUE))
        assertFalse(matchesList(n(reason = "assign", type = "PullRequest"), NotifList.ASSIGNED_ISSUE))
        assertFalse(matchesList(n(reason = "mention", type = "Issue"), NotifList.ASSIGNED_ISSUE))
    }

    @Test
    fun `未知 reason 与未知类型不落进任何按判定筛的列表`() {
        val unknown = n(reason = "future_reason", type = "FutureType")
        // 「过往 Issue」不是判定（另一套数据源），不参与这条
        NotifList.entries.filter { it != NotifList.PAST_ISSUE }.forEach { list ->
            assertFalse(list.name, matchesList(unknown, list))
        }
    }

    @Test
    fun `过往 Issue 不是判定：任何通知都算通过`() {
        // 它是另一套数据源（主列表换成归档条目），matchesList 恒真只为让计数等旁路不出错
        assertTrue(matchesList(n(), NotifList.PAST_ISSUE))
        assertTrue(matchesList(n(reason = "future_reason", type = "FutureType"), NotifList.PAST_ISSUE))
    }
}
