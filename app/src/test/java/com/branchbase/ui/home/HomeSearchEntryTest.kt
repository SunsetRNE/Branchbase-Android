package com.branchbase.ui.home

import com.branchbase.ui.search.SearchType
import com.branchbase.ui.search.buildSearchQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页两行搜索入口 + 两栏列表四态的**行为**钉子。
 *
 * 475 的源码级钉子只钉字符串（「首页里有 `review-requested:@me state:open type:pr`」），
 * 于是把类型传错（`SearchType.ISSUES`）它照样绿 —— 真机实测点「待我审查」拿到的是 issue。
 * 这里改成钉**生效查询串**：入口给什么词与类型，`buildSearchQuery` 拼出来就是什么。
 */
class HomeSearchEntryTest {

    private fun effective(query: String, type: SearchType): String =
        buildSearchQuery(query, type, language = null, advanced = emptyMap(), advancedFilters = emptyList())

    @Test
    fun `待我审查搜的是 PR 且生效串里只有一个类型限定符`() {
        val entry = reviewSearchEntry()
        assertEquals(SearchType.PULLS, entry.second)
        val q = effective(entry.first, entry.second)
        assertEquals("review-requested:@me state:open type:pr", q)
        assertFalse("生效串里不能再有 type:issue（GitHub 取最后一个 type: 限定符）", q.contains("type:issue"))
        assertEquals(1, Regex("type:").findAll(q).count())
    }

    @Test
    fun `分配给我搜的是 issue`() {
        val entry = assignedSearchEntry()
        assertEquals(SearchType.ISSUES, entry.second)
        val q = effective(entry.first, entry.second)
        assertEquals("assignee:@me state:open type:issue", q)
        assertEquals(1, Regex("type:").findAll(q).count())
    }

    @Test
    fun `加载中优先于失败与空`() {
        assertEquals(HomeListState.Loading, homeListStateOf(loading = true, failed = false, hasData = false))
        assertEquals(HomeListState.Loading, homeListStateOf(loading = true, failed = true, hasData = true))
    }

    @Test
    fun `失败且没有数据才是失败态`() {
        assertEquals(HomeListState.Failed, homeListStateOf(loading = false, failed = true, hasData = false))
    }

    @Test
    fun `失败但手里有数据算就绪`() {
        // 缓存直出后回源失败、或手动刷新失败：旧数据比一句「取不到」有用
        assertEquals(HomeListState.Ready, homeListStateOf(loading = false, failed = true, hasData = true))
    }

    @Test
    fun `没失败且没有数据才是空态`() {
        assertEquals(HomeListState.Empty, homeListStateOf(loading = false, failed = false, hasData = false))
        assertEquals(HomeListState.Ready, homeListStateOf(loading = false, failed = false, hasData = true))
        // 加载标记没置回去时不能下结论（骨架 vs 空态是两件事）
        assertTrue(homeListStateOf(loading = true, failed = false, hasData = false) != HomeListState.Empty)
    }
}
