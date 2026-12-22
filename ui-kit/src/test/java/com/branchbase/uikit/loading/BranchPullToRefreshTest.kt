package com.branchbase.uikit.loading

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 下拉刷新**跟手**的钉子：间隙怎么跟手指走、各阶段字形画什么。
 *
 * 容器本身（嵌套滚动、图层平移）要真机才跑得起来，但「手指移动多少、间隙就变多少」这条约定全在
 * [BranchPullToRefreshState] 的三个方法里，所以钉这里 —— 上一版正是这条没钉住，才出现「回推不跟着退」。
 */
class BranchPullToRefreshTest {

    // 88dp / 72dp @ 3x
    private fun state() = BranchPullToRefreshState(thresholdPx = 264f, holdPx = 216f)

    // ── 跟手 ──

    @Test
    fun `下拉时间隙 1 比 1 跟手`() {
        val s = state()
        assertFalse(s.pullDown(30f))
        assertEquals(30f, s.pullPx, 0f)
        assertEquals(BranchRefreshPhase.Pulling, s.phase)
        assertEquals(30f / 264f, s.fraction, 1e-6f)
        assertFalse(s.pullDown(40f))
        assertEquals(70f, s.pullPx, 0f)
    }

    @Test
    fun `间隙到阈值封顶且只报一次越阈值`() {
        val s = state()
        assertFalse("还没到阈值", s.pullDown(200f))
        assertTrue("第一次到阈值", s.pullDown(100f))
        assertFalse("继续往下拉不再报", s.pullDown(50f))
        assertEquals(264f, s.pullPx, 0f)
        assertEquals(1f, s.fraction, 0f)
        assertFalse(s.pullDown(1000f))
        assertEquals(264f, s.pullPx, 0f)
    }

    @Test
    fun `回推时间隙 1 比 1 收回到 0 为止`() {
        val s = state()
        s.pullDown(100f)
        assertEquals(40f, s.pullBack(40f), 0f)
        assertEquals(60f, s.pullPx, 0f)
        assertEquals("间隙只有 60，多出的吃不掉", 60f, s.pullBack(500f), 0f)
        assertEquals(0f, s.pullPx, 0f)
        assertEquals(BranchRefreshPhase.Hidden, s.phase)
        assertEquals(0f, s.pullBack(10f), 0f)
    }

    @Test
    fun `退回阈值以下再推上去算新的一次越阈值`() {
        val s = state()
        assertTrue(s.pullDown(264f))
        s.pullBack(100f)
        assertFalse("退回阈值以下、还没再推到位", s.pullDown(50f))
        assertEquals(214f, s.pullPx, 0f)
        assertTrue("再推到阈值算新的一次", s.pullDown(50f))
        assertEquals(264f, s.pullPx, 0f)
    }

    @Test
    fun `没在拖的时候回推什么都不吃`() {
        val s = state()
        assertEquals(0f, s.pullBack(30f), 0f)
        assertEquals(BranchRefreshPhase.Hidden, s.phase)
    }

    @Test
    fun `刷新中不接受拖动`() {
        val s = state()
        s.refreshing = true
        assertFalse(s.pullDown(50f))
        assertEquals(0f, s.pullBack(50f), 0f)
        assertEquals(0f, s.pullPx, 0f)
        assertEquals(BranchRefreshPhase.Refreshing, s.phase)
    }

    @Test
    fun `收起到一半时抓住它接着拉`() = runBlocking {
        val s = state()
        s.settle.snapTo(50f)
        s.pullDown(10f)
        assertEquals(60f, s.pullPx, 0f)
    }

    // ── 松手 ──

    @Test
    fun `没到阈值松手不触发刷新`() = runBlocking {
        val s = state()
        s.pullDown(263f)
        assertFalse(s.release())
        assertEquals(BranchRefreshPhase.Settling, s.phase)
        assertEquals("松手时间隙停在原地，交给收起动画", 263f, s.pullPx, 0f)
        assertEquals("收起时字形停在松手那一刻", 263f / 264f, s.held, 1e-6f)
    }

    @Test
    fun `到阈值松手触发刷新`() = runBlocking {
        val s = state()
        s.pullDown(264f)
        assertTrue(s.release())
        s.armed = true
        assertEquals(BranchRefreshPhase.Armed, s.phase)
        assertEquals(1f, s.held, 0f)
    }

    // ── 指示盒的位置 ──

    @Test
    fun `盒底始终贴着间隙底边`() {
        // 盒底 = 平移 + 盒高 = 间隙高度：间隙多高，盒底就在多高的地方（列表顶边）
        for (pull in listOf(0f, 30f, 120f, 216f, 264f)) {
            assertEquals(pull, indicatorOffset(pull, boxPx = 120f) + 120f, 0f)
        }
    }

    @Test
    fun `间隙为 0 时整只盒在窗口上方`() {
        assertEquals(-120f, indicatorOffset(0f, boxPx = 120f), 0f)
        assertEquals("间隙有盒高时整只露出", 0f, indicatorOffset(120f, boxPx = 120f), 0f)
    }

    // ── 阶段绘制 ──

    @Test
    fun `各阶段画什么`() {
        val pulling = branchRefreshPaint(BranchRefreshPhase.Pulling, pull = 0.5f, ring = 0.3f)
        assertEquals(0.5f, pulling.litEnd, 1e-6f)
        assertEquals(0.3f, pulling.ring, 0f)

        val armed = branchRefreshPaint(BranchRefreshPhase.Armed, pull = 0.8f, ring = 0.6f)
        assertEquals("松手后整条路径全亮", 1f, armed.litEnd, 0f)
        assertEquals(0.6f, armed.ring, 0f)

        val settling = branchRefreshPaint(BranchRefreshPhase.Settling, pull = 0.2f, held = 0.7f)
        assertEquals("收起时停在松手那一刻", 0.7f, settling.litEnd, 1e-6f)

        val refreshing = branchRefreshPaint(BranchRefreshPhase.Refreshing, pull = 0f, loop = 0.5f, litFade = 1f)
        assertEquals(1f, refreshing.baseAlpha, 0f)
        assertTrue(refreshing.litEnd > refreshing.litStart)

        val hidden = branchRefreshPaint(BranchRefreshPhase.Hidden, pull = 0.9f)
        assertFalse(hidden.litEnd > hidden.litStart)
    }

    @Test
    fun `刷新第一帧从全亮退回底描边`() {
        val start = branchRefreshPaint(BranchRefreshPhase.Refreshing, pull = 0f, loop = 0f, litFade = 1f)
        val end = branchRefreshPaint(BranchRefreshPhase.Refreshing, pull = 0f, loop = 0f, litFade = 0f)
        assertEquals(1f, start.baseAlpha, 0f)
        assertEquals(WAITING_BASE_ALPHA, end.baseAlpha, 0f)
    }
}
