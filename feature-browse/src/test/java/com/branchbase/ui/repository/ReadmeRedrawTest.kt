package com.branchbase.ui.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「滑到底再往上滑，自述文件整块白屏」的**行为钉子**（复发修复）。
 *
 * ## 现场与复发
 *
 * 1.4.96（真机 2026-11-28）修过一次：挂回窗口后主动 invalidate，让 `OnDrawHardware` 重跑。
 * 当时补重绘只接在 `OnAttachStateChangeListener` 上，后来这个 bug 又冒了出来 —— 源码钉子
 * （`ReadmeReattachTest`：监听器在、`v.post { v.invalidate() }` 在）一路是绿的，bug 照样复发：
 * **attach 事件可能先于监听器注册**（item 就地组合时，Compose 先 `applyChanges` 把视图挂上窗口，
 * 再派发 `DisposableEffect`），那种情况下监听器根本收不到事件，重绘一次都没发。
 *
 * ## 这里钉什么
 *
 * 时机逻辑收在 [ReadmeRedrawScheduler]（不碰 Android 类型，所以 JVM 上钉得住），两个时机都要补：
 * 1. 效果开始时视图**已经**在窗口上（[ReadmeRedrawScheduler.onEntry]）—— 上一版缺的就是这一条；
 * 2. 监听器注册**之后**才挂上（[ReadmeRedrawScheduler.onAttached]）；
 * 3. 没挂上就一次都别补（attach 事件随后会到，重复补只是白画）。
 *
 * 接线（「效果体里必须调 `onEntry`、监听器里必须调 `onAttached`」）按源码钉在 `:app` 的
 * `ReadmeReattachTest` —— 写在被扫的模块里会自触发。
 */
class ReadmeRedrawTest {

    private class FakeWindow(var attached: Boolean) {
        val posted = mutableListOf<() -> Unit>()
        val delayed = mutableListOf<Pair<() -> Unit, Long>>()
        var invalidates = 0

        fun scheduler() = ReadmeRedrawScheduler(
            isAttached = { attached },
            post = { posted += it },
            postDelayed = { action, delay -> delayed += action to delay },
            invalidate = { invalidates++ },
        )

        /** 把排队的任务都跑一遍（下一帧 + 延迟那一次）。 */
        fun runPending() {
            posted.toList().forEach { it() }
            delayed.toList().forEach { it.first() }
        }
    }

    @Test
    fun `效果进入时视图已在窗口上也要补重绘`() {
        val window = FakeWindow(attached = true)
        window.scheduler().onEntry()
        window.runPending()
        assertEquals("已经在窗口上时必须补两次重绘（下一帧 + 延迟一次）", 2, window.invalidates)
    }

    @Test
    fun `监听器注册之后才挂上也要补重绘`() {
        val window = FakeWindow(attached = false)
        val scheduler = window.scheduler()
        scheduler.onEntry()
        assertTrue("还没挂上就补，等于白画", window.posted.isEmpty() && window.delayed.isEmpty())
        window.attached = true
        scheduler.onAttached()
        window.runPending()
        assertEquals("attach 事件到了必须补两次重绘", 2, window.invalidates)
    }

    @Test
    fun `重绘必须排到下一帧而不是当帧`() {
        val window = FakeWindow(attached = true)
        window.scheduler().onEntry()
        assertEquals("当帧立刻 invalidate 可能仍拿不到 compositor 的帧", 0, window.invalidates)
        assertEquals(1, window.posted.size)
        assertEquals(1, window.delayed.size)
        assertEquals("第二次落在 README_REDRAW_RETRY_MS 之后", README_REDRAW_RETRY_MS, window.delayed[0].second)
    }

    @Test
    fun `延迟补的那一次在视图已摘下时跳过`() {
        val window = FakeWindow(attached = true)
        window.scheduler().onEntry()
        window.posted.toList().forEach { it() }
        assertEquals(1, window.invalidates)
        window.attached = false
        window.delayed.toList().forEach { it.first() }
        assertEquals("视图已经摘下，延迟那次不该再画", 1, window.invalidates)
    }
}
