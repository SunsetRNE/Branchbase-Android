package com.branchbase.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 待处理条目（477）的纯函数钉子：解析、三路合并、收起的计数。
 *
 * 解析失败一律返回空表（不抛）；合并按时间倒序，同刻保持「通知 → 待审 → 指派」的拼接序。
 */
class TodoItemsTest {

    private val json = """
        {"total_count":7,"items":[
          {"title":"旧","repository_url":"https://api.github.com/repos/o/r","number":2,"updated_at":"2026-12-06T10:00:00Z"},
          {"title":"新","repository_url":"https://api.github.com/repos/o/r","number":1,"updated_at":"2026-12-06T12:00:00Z"},
          {"title":"无仓库","repository_url":"","number":0,"updated_at":""},
          {"title":"第三条","repository_url":"https://api.github.com/repos/o/r","number":3,"updated_at":"2026-12-06T11:00:00Z"}
        ]}
    """.trimIndent()

    private fun notif(n: Long) = TodoItem(TodoKind.NOTIFICATION, "n$n", "comment", "o/r", 0L, "", n)
    private fun review(n: Long) = TodoItem(TodoKind.REVIEW, "r$n", "review_requested", "o/r", n, "", n)

    @Test
    fun `解析条目_仓库编号与时间`() {
        val items = parseTodoItems(json, TodoKind.REVIEW)
        assertEquals(4, items.size)
        // 解析按接口顺序返回、不排序（排序在 todoVisibleItems 里做）
        assertEquals(listOf("旧", "新", "无仓库", "第三条"), items.map { it.title })
        val newest = items[1]
        assertEquals("o/r", newest.repo)
        assertEquals(1L, newest.number)
        assertEquals("review_requested", newest.why)
        assertTrue(newest.updatedAtMs > items[0].updatedAtMs)
        // 解析不出仓库 / 时间：字段留空，不崩
        assertEquals("", items[2].repo)
        assertEquals(0L, items[2].updatedAtMs)
    }

    @Test
    fun `只取前 limit 条_解析失败返回空表`() {
        assertEquals(2, parseTodoItems(json, TodoKind.ASSIGNED, limit = 2).size)
        assertEquals("assign", parseTodoItems(json, TodoKind.ASSIGNED, limit = 1).first().why)
        assertTrue(parseTodoItems("不是 JSON", TodoKind.REVIEW).isEmpty())
        assertTrue(parseTodoItems("""{"total_count":0}""", TodoKind.REVIEW).isEmpty())
    }

    @Test
    fun `三路合并按时间倒序取前 3`() {
        val visible = todoVisibleItems(
            unread = listOf(notif(1L), notif(5L)),
            reviews = listOf(review(3L)),
            assigned = listOf(TodoItem(TodoKind.ASSIGNED, "a", "assign", "o/r", 9L, "", 4L)),
        )
        assertEquals(listOf(5L, 4L, 3L), visible.map { it.updatedAtMs })
        // 没取到的路按空表算
        assertEquals(listOf(3L), todoVisibleItems(null, listOf(review(3L)), null).map { it.updatedAtMs })
        assertEquals(listOf(5L, 4L), todoVisibleItems(listOf(notif(1L), notif(5L)), null, listOf(TodoItem(TodoKind.ASSIGNED, "a", "assign", "o/r", 9L, "", 4L)), limit = 2).map { it.updatedAtMs })
    }

    @Test
    fun `收起的按路计数_用计数减已显示`() {
        val visible = listOf(notif(5L), review(3L))
        assertEquals(
            listOf(TodoKind.NOTIFICATION to 1, TodoKind.ASSIGNED to 2),
            todoHiddenCounts(unreadCount = 2, reviewsCount = 1, assignedCount = 2, visible = visible),
        )
        // 计数为 null 的路不计入；已全部显示的路不出现
        assertTrue(todoHiddenCounts(null, 1, null, visible).isEmpty())
    }
}
