package com.branchbase.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 热门面板的保留状态（[TrendingViewModel]）。
 *
 * 钉三件事：
 * 1. 首帧是加载态（没有请求会把它置回 false 之前不能闪一帧空列表）；
 * 2. 快照按周期各存一份，保鲜期内直接给、过期要回源；
 * 3. 换周期会让在途响应作废（否则旧周期的结果会盖到新周期上）。
 */
class TrendingPanelTest {

    private fun repo(name: String) = TrendingRepo("o", name, "", null, stars = 1, forks = 2, starsPeriod = 3)

    @Test
    fun `首帧是加载态`() {
        val vm = TrendingViewModel()
        assertTrue(vm.loading)
        assertFalse(vm.failed)
        assertTrue(vm.items.isEmpty())
        assertEquals(TrendingSince.DAILY, vm.since)
        assertNull("没有快照时必须回源", vm.fresh(0L))
    }

    @Test
    fun `加载成功后记快照并退出加载态`() {
        val vm = TrendingViewModel()
        vm.onStart()
        vm.onLoaded(listOf(repo("a"), repo("b")), now = 1_000L)
        assertFalse(vm.loading)
        assertFalse(vm.failed)
        assertEquals(listOf(repo("a"), repo("b")), vm.items)
        assertEquals(listOf(repo("a"), repo("b")), vm.fresh(1_000L))
    }

    @Test
    fun `快照在保鲜期内直接给过期后要回源`() {
        val vm = TrendingViewModel()
        vm.onLoaded(listOf(repo("a")), now = 1_000L)
        assertEquals(listOf(repo("a")), vm.fresh(1_000L + TRENDING_TTL_MS - 1))
        assertNull(vm.fresh(1_000L + TRENDING_TTL_MS))
    }

    @Test
    fun `各周期各存一份快照`() {
        val vm = TrendingViewModel()
        vm.onLoaded(listOf(repo("daily")), now = 1_000L)
        vm.select(TrendingSince.WEEKLY)
        assertNull("换档后没有这一档的快照", vm.fresh(1_000L))
        vm.onLoaded(listOf(repo("weekly")), now = 2_000L)
        vm.select(TrendingSince.DAILY)
        assertEquals(listOf(repo("daily")), vm.fresh(2_000L))
        vm.select(TrendingSince.WEEKLY)
        assertEquals(listOf(repo("weekly")), vm.fresh(2_000L))
    }

    @Test
    fun `换周期会让在途响应作废`() {
        val vm = TrendingViewModel()
        val token = vm.nextSeq()
        vm.onStart()
        assertTrue(vm.isCurrent(token))

        vm.select(TrendingSince.MONTHLY)
        assertFalse("旧周期的响应回来时必须被丢掉", vm.isCurrent(token))

        // 重复点当前这一档不算换档，也不该让在途响应作废
        val token2 = vm.nextSeq()
        vm.select(TrendingSince.MONTHLY)
        assertTrue(vm.isCurrent(token2))
        assertEquals(TrendingSince.MONTHLY, vm.since)
    }

    @Test
    fun `失败不记快照重试会重新请求`() {
        val vm = TrendingViewModel()
        vm.onStart()
        vm.onFailed()
        assertFalse(vm.loading)
        assertTrue(vm.failed)
        assertNull(vm.fresh(1_000L))

        // 重试：重新进加载态，失败标记收掉
        vm.onStart()
        assertTrue(vm.loading)
        assertFalse(vm.failed)
    }

    @Test
    fun `周期档位与网页参数值一一对应`() {
        assertEquals(listOf("daily", "weekly", "monthly"), TrendingSince.entries.map { it.wire })
    }
}
