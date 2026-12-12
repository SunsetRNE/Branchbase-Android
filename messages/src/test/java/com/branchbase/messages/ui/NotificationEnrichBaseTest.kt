package com.branchbase.messages.ui

import com.branchbase.messages.model.NotifFocus
import com.branchbase.messages.model.NotifList
import com.branchbase.messages.model.notificationOf
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 富化的**底**的钉子（`matchesEnrichBase`，纯函数）。
 *
 * 钉的是一条死锁：富化只给「底里的 PR 行」拉，而轨道列表「待我审查 PR」、关注点「待我审批 /
 * 未解决讨论」、标签、里程碑都要先拿到富化结果才判得动。底若跟着这些轴一起收窄，
 * 就是「没核对 → 不匹配 → 不可见 → 不去核对」—— 列表永远空。
 *
 * 所以底只许套用**不依赖富化结果**的轴：列表（依赖富化的那一枚跳过判定）、关注点（依赖富化 /
 * 扫描的那两项跳过判定）、类型、时间、搜索词。
 */
class NotificationEnrichBaseTest {

    private fun n(
        reason: String = "review_requested",
        type: String = "PullRequest",
        title: String = "fix crash",
        repo: String = "o/r",
        updatedAtMs: Long = 10_000L,
    ) = notificationOf(
        id = "t",
        unread = true,
        reason = reason,
        subjectType = type,
        title = title,
        url = "https://api.github.com/repos/o/r/pulls/1",
        latestCommentUrl = null,
        repoFullName = repo,
        updatedAtMs = updatedAtMs,
    )

    @Test
    fun `没有口径时全收`() {
        assertTrue(matchesEnrichBase(n(), null, emptySet(), emptySet(), null, ""))
    }

    @Test
    fun `待我审查 PR 列表不参与收窄（它自己就依赖富化）`() {
        // 同一个列表在 matchesList 里会把「没核对到」的行全滤掉；底里必须原样收进来
        assertTrue(matchesEnrichBase(n(), NotifList.REVIEW_PR, emptySet(), emptySet(), null, ""))
        // 不依赖富化的列表照常收窄
        assertFalse(matchesEnrichBase(n(reason = "subscribed"), NotifList.ASSIGNED_ISSUE, emptySet(), emptySet(), null, ""))
        assertTrue(matchesEnrichBase(n(reason = "assign", type = "Issue"), NotifList.ASSIGNED_ISSUE, emptySet(), emptySet(), null, ""))
    }

    @Test
    fun `依赖富化的关注点不参与收窄，其余照常`() {
        assertTrue(matchesEnrichBase(n(reason = "subscribed"), null, setOf(NotifFocus.REVIEW), emptySet(), null, ""))
        assertTrue(matchesEnrichBase(n(reason = "subscribed"), null, setOf(NotifFocus.UNRESOLVED), emptySet(), null, ""))
        assertFalse(matchesEnrichBase(n(reason = "subscribed"), null, setOf(NotifFocus.ACTION), emptySet(), null, ""))
        assertTrue(matchesEnrichBase(n(reason = "mention"), null, setOf(NotifFocus.ACTION), emptySet(), null, ""))
    }

    @Test
    fun `类型 时间 搜索词照常收窄`() {
        assertFalse(matchesEnrichBase(n(type = "Issue"), null, emptySet(), setOf("PullRequest"), null, ""))
        assertFalse(matchesEnrichBase(n(updatedAtMs = 1_000L), null, emptySet(), emptySet(), 5_000L, ""))
        assertFalse(matchesEnrichBase(n(title = "docs"), null, emptySet(), emptySet(), null, "crash"))
        assertFalse(matchesEnrichBase(n(repo = "a/b"), null, emptySet(), emptySet(), null, "o/r"))
        assertTrue(matchesEnrichBase(n(), null, emptySet(), setOf("PullRequest"), 5_000L, "CRASH"))
    }
}
