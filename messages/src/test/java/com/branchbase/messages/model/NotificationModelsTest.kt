package com.branchbase.messages.model

import com.branchbase.messages.state.ArchivedThread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通知模型的钉子（M3：随代码从 `:app` 搬进 `:messages`）。
 *
 * 覆盖三处「改错了不会崩、但会静默变慢或静默失效」的地方：
 * 1. **缓存键的查询串**：预取器与页面必须拼出完全一致的 `/notifications` 路径，差一个参数就是永不命中；
 * 2. **原始时间戳**：快照/缓存会让解析期算好的相对时间失真，因此必须由原始时间戳在渲染期算；
 * 3. **派生规则只有一套**：网络解析与本地归档回读走同一个 `notificationOf`。
 *
 * 读壳 `R` 的那几条（类型短名 / 相对时间）留在 `:app` 的 `NotificationModelsTest`；
 * 消息首屏的**取数口径**（开关 / 窗口 / 401 自愈 / 兜底）在 `MessageGuardianTest`。
 */
class NotificationModelsTest {

    // ───────────────── 查询串（预取器与页面共用） ─────────────────

    @Test
    fun `首屏路径固定为 per_page 50 且 all=true`() {
        assertEquals("/notifications?per_page=50&all=true", notifListPath())
    }

    @Test
    fun `参与筛选与游标参数按约定拼接`() {
        assertEquals("/notifications?per_page=50&all=true&participating=true", notifListPath(participating = true))
        // before 里的时间戳含 `+` 与 `:`，必须 URL 编码，否则分页会拿到错误页
        val path = notifListPath(before = "2026-09-11T10:00:00+08:00")
        assertTrue(path.startsWith("/notifications?per_page=50&all=true&before="))
        assertTrue(path.contains("%3A"))
    }

    // ───────────────── 解析 ─────────────────

    @Test
    fun `解析通知时保留原始时间戳`() {
        val json = """
            [{"id":"1","unread":true,"reason":"mention","updated_at":"2026-09-11T00:00:00Z",
              "subject":{"type":"Issue","title":"标题","url":"https://api.github.com/repos/a/b/issues/42"},
              "repository":{"full_name":"a/b"}}]
        """.trimIndent()
        val list = parseNotifications(json)
        assertEquals(1, list.size)
        val n = list[0]
        assertEquals("a/b", n.repoFullName)
        assertEquals("a", n.owner)
        assertEquals("b", n.repo)
        assertEquals(42L, n.targetNumber)
        assertTrue(n.issueLike)
        assertEquals(parseIsoMs("2026-09-11T00:00:00Z"), n.updatedAtMs)
        assertTrue(n.updatedAtMs > 0)
    }

    @Test
    fun `通知构造器派生字段一致`() {
        val n = notificationOf(
            id = "t1", unread = true, reason = "review_requested", subjectType = "PullRequest",
            title = "标题", url = "https://api.github.com/repos/a/b/pulls/9",
            latestCommentUrl = null, repoFullName = "a/b", updatedAtMs = 1L,
        )
        assertEquals(9L, n.targetNumber)
        // 模型层给的是**归一化 key**，文案资源由壳映射（`reasonLabelResOf(NotifReason)`）
        assertEquals(NotifReason.REVIEW_REQUESTED, n.reasonKind)
        assertEquals(NotifIcon.PULL_REQUEST, n.iconKey)
        assertEquals(NotifTint.DONE, n.tintKey)
        assertTrue("被请求审查是要我动手的，列表行要挂标签", n.reasonHighSignal)
        assertTrue(n.issueLike)
        assertTrue(n.copy(unread = false).unread.not())
    }

    @Test
    fun `认不出的 reason 落到 OTHER 且不高信号`() {
        val n = notificationOf(
            id = "t2", unread = true, reason = "future_reason", subjectType = "FutureType",
            title = "标题", url = "", latestCommentUrl = null, repoFullName = "a/b", updatedAtMs = 1L,
        )
        assertEquals(NotifReason.OTHER, n.reasonKind)
        assertEquals(NotifReason.OTHER, notifReasonOf("future_reason"))
        assertFalse("后端新增的 reason 不该被当成「等我动手」", n.reasonHighSignal)
        assertEquals(NotifIcon.GENERIC, n.iconKey)
        // 原始 reason 一个字不动：可筛的判据（壳里的关注点）只读它
        assertEquals("future_reason", n.reason)
    }

    // ───────────────── 预取策略 ─────────────────
    // 消息首屏的取数口径 478 起搬到 `MessageSources`（只看「预加载」开关、不看计费标记），
    // 钉子在 `MessageGuardianTest`；这里不再重复。

    @Test
    fun `归档条目可以还原成与网络同构的行`() {
        val entry = ArchivedThread(
            id = "t9", title = "标题", repoFullName = "a/b", number = 7L,
            subjectType = "PullRequest", reason = "review_requested",
            updatedAtMs = 123L, state = ArchivedThread.STATE_DONE, archivedAtMs = 456L,
        )
        val n = entry.toNotification()
        assertEquals("t9", n.id)
        assertEquals("a", n.owner)
        assertEquals("b", n.repo)
        assertEquals(7L, n.targetNumber)
        assertFalse("归档行必须是已读", n.unread)
        assertTrue(n.issueLike)
        // 派生字段与网络解析一致（同一套派生规则）
        assertEquals(NotifReason.REVIEW_REQUESTED, n.reasonKind)
        assertEquals(NotifIcon.PULL_REQUEST, n.iconKey)
    }

    @Test
    fun `未读计数只统计未读项`() {
        val list = listOf(
            notificationOf("1", true, "mention", "Issue", "a", "", null, "a/b", 1L),
            notificationOf("2", false, "comment", "Issue", "b", "", null, "a/b", 2L),
        )
        assertEquals(1, list.count { it.unread })
        assertNull(list.first { it.id == "2" }.targetNumber)
    }
}
