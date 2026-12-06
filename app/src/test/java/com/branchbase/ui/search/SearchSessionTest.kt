package com.branchbase.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「新开一页 = 空搜索页」的钉子（476）。
 *
 * ViewModel 是 Activity 作用域的，本来只为「点进结果再返回不用重输」而存在；
 * 副作用是退出搜索页后从首页搜索条再进来，会带着上一次的词、类型和结果（475 真机）。
 * [SearchViewModel.startNewSession] 把这条边界钉成行为：词清空、「已搜过」清掉、
 * 选项矩阵回到落盘那份，并且让上一轮还在飞的响应作废。
 */
class SearchSessionTest {

    @Test
    fun `新开一页清掉上一次的词与已搜过并回到落盘矩阵`() {
        val vm = SearchViewModel(
            SearchOptions(type = SearchType.CODE, sortKey = "stars", language = "Kotlin", advanced = mapOf("星标数" to ">10")),
        )
        // 上一轮：首页「分配给我」预填进来搜过
        vm.queryState.value = "assignee:@me state:open"
        vm.typeState.value = SearchType.ISSUES
        vm.searchedState.value = true
        val stale = vm.nextSeq()
        assertTrue(vm.hasPendingSession())

        vm.startNewSession(
            SearchOptions(type = SearchType.REPOS, sortKey = "updated", language = null, advanced = emptyMap()),
        )

        assertEquals("", vm.queryState.value)
        assertFalse(vm.searchedState.value)
        assertFalse("空搜索页不能自动重搜上一轮的词", vm.hasPendingSession())
        assertEquals(SearchType.REPOS, vm.typeState.value)
        assertEquals("updated", vm.sortKeyState.value)
        assertNull(vm.languageState.value)
        assertTrue(vm.advancedState.value.isEmpty())
        assertFalse("上一轮还在飞的响应回来时必须被丢掉", vm.isCurrent(stale))
    }

    @Test
    fun `没有落盘矩阵时回到默认类型`() {
        val vm = SearchViewModel(null)
        vm.queryState.value = "compose"
        vm.typeState.value = SearchType.ISSUES
        vm.sortKeyState.value = "stars"
        vm.searchedState.value = true

        vm.startNewSession(null)

        assertEquals("", vm.queryState.value)
        assertFalse(vm.searchedState.value)
        assertEquals(SearchType.REPOS, vm.typeState.value)
        assertEquals("", vm.sortKeyState.value)
        assertNull(vm.languageState.value)
        assertTrue(vm.advancedState.value.isEmpty())
    }
}
