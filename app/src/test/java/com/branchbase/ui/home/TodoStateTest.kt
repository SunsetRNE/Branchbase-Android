package com.branchbase.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页「待处理」四态与折叠判定的单测（477 起三路是**条目列表**）。
 *
 * 这里钉的都是**用户能直接感知、但错了不会崩**的边界：
 * - 断网不能显示成「都处理完了」（那正是改造前「失败静默为 0」的毛病）；
 * - 三路都明确为空才算空 —— 拿 `null`（没取到）当空表会让空态冒充失败，反过来也一样；
 * - 默认折叠（空 / 加载中 / 有内容），失败态**强制展开**（重试不能藏在折叠里）；
 * - 手动收起要记住（按账号），但失败态临时覆盖记忆。
 */
class TodoStateTest {

    private fun item(kind: TodoKind, n: Long = 1L) =
        TodoItem(kind = kind, title = "t$n", why = "w", repo = "o/r", number = n, updatedAt = "", updatedAtMs = n)

    @Test
    fun `加载优先于任何条目`() {
        assertEquals(TodoState.Loading, todoStateOf(loading = true, unread = emptyList(), reviews = emptyList(), assigned = emptyList()))
        // 手上可能还有旧值：这一轮没结束就不该拿旧值下结论
        assertEquals(TodoState.Loading, todoStateOf(loading = true, unread = listOf(item(TodoKind.NOTIFICATION)), reviews = null, assigned = null))
    }

    @Test
    fun `三路都明确为空才是空`() {
        assertEquals(TodoState.Empty, todoStateOf(loading = false, unread = emptyList(), reviews = emptyList(), assigned = emptyList()))
    }

    @Test
    fun `任一路有条目就是就绪`() {
        assertEquals(TodoState.Ready, todoStateOf(false, listOf(item(TodoKind.NOTIFICATION)), emptyList(), emptyList()))
        assertEquals(TodoState.Ready, todoStateOf(false, emptyList(), listOf(item(TodoKind.REVIEW)), emptyList()))
        assertEquals(TodoState.Ready, todoStateOf(false, emptyList(), emptyList(), listOf(item(TodoKind.ASSIGNED))))
    }

    @Test
    fun `有路没取到且手里一条都没有才是失败`() {
        assertEquals(TodoState.Failed, todoStateOf(false, null, emptyList(), emptyList()))
        assertEquals(TodoState.Failed, todoStateOf(false, emptyList(), null, emptyList()))
        assertEquals(TodoState.Failed, todoStateOf(false, null, null, null))
    }

    @Test
    fun `有路没取到但手里有条目算就绪`() {
        // 已知条目比一句「取不到」有用：照旧显示，不把失败静默成空态，也不丢掉已知的
        assertEquals(TodoState.Ready, todoStateOf(false, null, listOf(item(TodoKind.REVIEW)), emptyList()))
    }

    @Test
    fun `空态_加载中与就绪默认折叠_只有失败态默认展开`() {
        assertTrue(todoCollapsedByDefault(TodoState.Empty))
        assertTrue(todoCollapsedByDefault(TodoState.Loading))
        assertTrue(todoCollapsedByDefault(TodoState.Ready))
        assertFalse(todoCollapsedByDefault(TodoState.Failed))
    }

    @Test
    fun `失败态强制展开_记忆不覆盖`() {
        assertFalse(todoCollapsed(TodoState.Failed, remembered = true))
        assertFalse(todoCollapsed(TodoState.Failed, remembered = null))
    }

    @Test
    fun `手动收起的记忆在非失败态生效`() {
        assertTrue(todoCollapsed(TodoState.Ready, remembered = true))
        // 手动展开也记住：默认是折叠，但用户点开过就一直开着
        assertFalse(todoCollapsed(TodoState.Ready, remembered = false))
        // 没切过 → 走默认（就绪态默认折叠）
        assertTrue(todoCollapsed(TodoState.Ready, remembered = null))
    }

    @Test
    fun `摘要只数已知项`() {
        assertEquals(5, todoSummaryCount(unread = 2, reviews = null, assigned = 3))
        assertEquals(0, todoSummaryCount(null, null, null))
    }
}
