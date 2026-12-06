package com.branchbase.ui.profile

import com.branchbase.uikit.LocalizedText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 动态页事件流的**进程内记忆**（[ActivityMemory]）：时间戳 + **列表本身**。
 *
 * 这条记忆被真机日志教训过两次，两次都不是逻辑错、而是**放错了层级**：
 *
 * 1. 375 把它放在页面的 `remember` 里 —— 一离开个人页（进设置 / 项目 / 星标 / 任务）就清零，
 *    一程 25 次切到动态仍打了 6 次 300 条的请求；
 * 2. 376 把它改进程级、但**只记时间戳** —— 重新进个人页时 `events` 从空列表开始，
 *    `shouldReloadEvents` 的第一条判据（`existing <= 0` ⇒ 必须拉）直接命中，
 *    19 次切动态仍打了 4 次、且相隔只有 5~12 秒。
 *
 * 所以这里钉四件事：按 login 分桶（多账号不串）、只留最近一次、**列表也一起记住**
 * （重进页面同帧直出）、没有记录时返回 0 / null（等于「必须拉」）。
 */
class ActivityMemoryTest {

    private val memory = ActivityMemory(clock = { 1_000L })

    private fun activity(id: String) = ActivityEvent(
        type = id,
        repo = "SunsetRNE/Branchbase-Android",
        detail = LocalizedText(raw = id),
        createdAt = 0L,
    )

    @After
    fun tearDown() {
        memory.resetForTest()
    }

    @Test
    fun `没记过时返回 0 与 null`() {
        assertEquals(0L, memory.lastEventsFetchAt("SunsetRNE"))
        assertNull(memory.events("SunsetRNE"))
    }

    @Test
    fun `按 login 分桶_多账号不串`() {
        memory.putEvents("A", listOf(activity("a1")), listOf(activity("a1")), now = 5_000L)
        assertEquals(5_000L, memory.lastEventsFetchAt("A"))
        assertEquals("B 没拉过，不能被 A 顶替", 0L, memory.lastEventsFetchAt("B"))
        assertNull(memory.events("B"))
    }

    @Test
    fun `重复记录只保留最近一次`() {
        memory.putEvents("A", listOf(activity("a1")), listOf(activity("a1")), now = 5_000L)
        memory.putEvents("A", listOf(activity("a2")), listOf(activity("a2")), now = 9_000L)
        assertEquals(9_000L, memory.lastEventsFetchAt("A"))
        assertEquals(listOf(activity("a2")), memory.events("A"))
    }

    @Test
    fun `列表也一起记住_重进页面同帧直出`() {
        // 376 的现场：只记时间戳时，重进页面 events 为空 ⇒ existing <= 0 ⇒ TTL 再新也照打。
        val list = listOf(activity("x"), activity("y"))
        memory.putEvents("A", list, list, now = 1_000L)
        assertEquals(list, memory.events("A"))
        assertFalse(
            "列表就在手上 + TTL 内 ⇒ 不该回源",
            shouldReloadEvents(
                now = 2_000L,
                lastSuccessAt = memory.lastEventsFetchAt("A"),
                existing = memory.events("A")!!.size,
            ),
        )
    }

    @Test
    fun `折叠结果也一起记住_重进页面不再主线程折叠`() {
        // 377 的现场：第二次进动态页时事件从记忆直出、零请求，但折叠仍跑在组合期，
        // 叠上「首帧建 30 张卡」后是 535.1 + 537.8ms 两帧。
        val raw = listOf(activity("push-1"), activity("push-2"))
        val folded = collapsePushes(raw)
        memory.putEvents("A", raw, folded, now = 1_000L)
        assertEquals("原始列表用于筛选", raw, memory.events("A"))
        assertEquals("折叠结果用于首屏直出", folded, memory.collapsed("A"))
        assertNull(memory.collapsed("B"))
    }

    @Test
    fun `记忆跨页面销毁仍然有效`() {
        // 模拟：拉过一次 → 离开个人页（页面 remember 没了，但 memory 是进程级的）→ 2 秒后回来
        memory.putEvents("A", listOf(activity("a")), listOf(activity("a")), now = 10_000L)
        assertFalse(
            "TTL 内回来不该重拉",
            shouldReloadEvents(now = 12_000L, lastSuccessAt = memory.lastEventsFetchAt("A"), existing = 1),
        )
        assertTrue(
            "TTL 到期后必须回源",
            shouldReloadEvents(
                now = 10_000L + EVENTS_TTL_MS,
                lastSuccessAt = memory.lastEventsFetchAt("A"),
                existing = 1,
            ),
        )
    }
}
