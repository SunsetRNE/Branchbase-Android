package com.branchbase.ui.repository

import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue 详情只读内容的**模块侧**钉子（versionCode 454 / B5a）。
 *
 * 搬进 `:feature-browse` 的是渲染与几个纯函数；这里钉纯函数的口径 ——
 * 组合函数本身要真机 / 截图才验得到，单测只覆盖「给数据算得出什么」。
 */
class IssueDetailContentTest {

    private fun comment(id: Long, author: String = "octo") = TimelineEntry.Comment(
        CommentItem(
            id = id,
            author = author,
            avatarUrl = null,
            body = "body $id",
            createdAt = "2026-12-05T00:00:00Z",
            authorAssociation = null,
            reactions = emptyList(),
            isIssueAuthor = false,
        ),
    )

    private fun event(kind: String, createdAt: String = "2026-12-05T00:00:00Z") = TimelineEntry.Event(
        kind = kind,
        actor = "octo",
        text = BrowseText(BrowseOwnedKey.TIMELINE_REOPENED, listOf("octo")),
        createdAt = createdAt,
    )

    // ── 反应计数的本地增减（主帖与评论共用） ──

    @Test
    fun `已有反应加一改计数与我的标记`() {
        val list = listOf(ReactionSummary("+1", "👍", 2, mine = false))
        val out = applyReactionDelta(list, "+1", delta = 1, mine = true)
        assertEquals(1, out.size)
        assertEquals(3, out[0].count)
        assertTrue(out[0].mine)
    }

    @Test
    fun `减到零把这一项整个拿掉`() {
        val list = listOf(
            ReactionSummary("+1", "👍", 1, mine = true),
            ReactionSummary("heart", "❤️", 4, mine = false),
        )
        val out = applyReactionDelta(list, "+1", delta = -1, mine = false)
        assertEquals(listOf("heart"), out.map { it.content })
    }

    @Test
    fun `没有的反应加一就新建一项并按固定顺序排`() {
        val list = listOf(ReactionSummary("heart", "❤️", 4, mine = false))
        val out = applyReactionDelta(list, "+1", delta = 1, mine = true)
        assertEquals(listOf("+1", "heart"), out.map { it.content })
        assertEquals("👍", out[0].emoji)
        assertEquals(1, out[0].count)
    }

    @Test
    fun `计数不会减成负数`() {
        val list = listOf(ReactionSummary("+1", "👍", 0, mine = false))
        val out = applyReactionDelta(list, "+1", delta = -1, mine = false)
        assertTrue("计数为 0 时这一项应当被拿掉", out.isEmpty())
    }

    // ── LazyColumn 的稳定 key ──

    @Test
    fun `评论与事件的 key 互不冲突`() {
        val c = entryKey(comment(42))
        val e = entryKey(event("closed"))
        assertEquals("c42", c)
        assertTrue("事件 key 要带上种类与时间", e.startsWith("eclosed-2026-12-05T00:00:00Z-"))
        assertFalse(c == e)
    }

    // ── 正文是否必须退回富文本 ──

    @Test
    fun `含 HTML 标签或图片的正文才退回富文本`() {
        assertTrue(needsRichRenderer("<img src=\"x\">"))
        assertTrue(needsRichRenderer("前文 ![alt](https://x/y.png) 后文"))
        assertFalse(needsRichRenderer("普通 **markdown** 与 `代码`"))
        assertFalse(needsRichRenderer("a < b 且 c > d 不是标签"))
    }

    // ── 时间线筛选 ──

    @Test
    fun `筛选档只留对应种类的条目`() {
        val entries = listOf(comment(1), event("closed"), comment(2))
        assertEquals(entries, filterTimeline(entries, IssueTimelineFilter.ALL))
        assertEquals(listOf(1L, 2L), filterTimeline(entries, IssueTimelineFilter.COMMENT).map {
            (it as TimelineEntry.Comment).comment.id
        })
        assertEquals(listOf("closed"), filterTimeline(entries, IssueTimelineFilter.EVENT).map {
            (it as TimelineEntry.Event).kind
        })
    }

    // ── 首屏只画最近 30 条（保留第一条） ──

    @Test
    fun `不超过阈值时全部可见`() {
        val entries = (1L..30L).map { comment(it) }
        assertEquals(30, visibleTimelineEntries(entries, showAllOlder = false).size)
    }

    @Test
    fun `超过阈值时保留第一条与最后二十九条`() {
        val entries = (1L..40L).map { comment(it) }
        val visible = visibleTimelineEntries(entries, showAllOlder = false)
        assertEquals(30, visible.size)
        assertEquals(1L, (visible.first() as TimelineEntry.Comment).comment.id)
        assertEquals(40L, (visible.last() as TimelineEntry.Comment).comment.id)
        assertEquals(10, entries.size - visible.size)
    }

    @Test
    fun `点了显示更早之后全部可见`() {
        val entries = (1L..40L).map { comment(it) }
        assertEquals(40, visibleTimelineEntries(entries, showAllOlder = true).size)
    }
}
