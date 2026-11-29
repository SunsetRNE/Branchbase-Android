package com.branchbase.ui.profile

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 动态页「屏幕外的分区不许进首屏」的结构钉子：**根容器是 LazyColumn + 活动行逐行 items**。
 *
 * ## 为什么必须钉在源码形状上
 *
 * 这是 2026-11-30 那一轮唯一剩下的性能口子，而且**回退后功能完全正常、单测也全绿**：
 * 把根容器改回 `Column(verticalScroll)`、或用 `collapsed.forEach` 把 30 行一次性铺进
 * 同一个组合域，页面照样能滚、能点、能筛 —— 只是 300 条事件到达那一帧又回到 ~300ms。
 * 帧耗时只有真机 `FrameWatch` 看得见，所以像 `CrossfadeLayoutTest` 一样把结构钉在源码上。
 *
 * 真机依据（同一台 OnePlus PJD110 / 锁 60Hz / debug）：
 * - 377 · `Column(verticalScroll)` + 30 行：事件到达 **592.6 + 610.9ms**；
 * - 378 · 首屏只建 8 行：**298.5 + 309.3ms**（证明条数不是主因）；
 * - 所以这一版改成惰性组合：只组合视口内的分区，活动行滚动到才组合。
 */
class ActivityFeedLazyTest {

    /** 只取动态页这一个 composable 的源码，避免把文件里别的 `verticalScroll` 扫进来。 */
    private fun dynamicPageSource(): String {
        val file = File("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
        assertTrue("源文件不在这里（单测工作目录应为 app 模块根）", file.isFile)
        val text = file.readText()
        val start = text.indexOf("private fun ProfileActivity(")
        val end = text.indexOf("// ───────────────────────── 动态页重绘")
        assertTrue(
            "找不到 ProfileActivity 区块（页面结构变了？请同步本钉子）",
            start >= 0 && end > start,
        )
        return text.substring(start, end)
    }

    @Test
    fun `动态页根容器必须是 LazyColumn`() {
        val body = dynamicPageSource()
        assertTrue(
            "动态页根容器必须用 BranchbaseLazyColumn（首屏只组合可见分区）。",
            body.contains("BranchbaseLazyColumn("),
        )
        assertFalse(
            "根容器退回了 verticalScroll：屏幕外的类型分布 / 热力 / 活动行会被一起组合、一起绘制，" +
                "300 条事件到达那一帧会回到 ~300ms。",
            body.contains("verticalScroll("),
        )
    }

    @Test
    fun `活动行必须逐行 lazy items`() {
        val body = dynamicPageSource()
        assertTrue(
            "活动行必须走 LazyListScope 的 items(count = activityFeedRows(...))，滚动到才组合。",
            body.contains("count = activityFeedRows(collapsed.size)"),
        )
        assertFalse(
            "又出现了把整个活动区包进同一个组合域的写法（一次性 forEach），会把所有行塞回首帧。",
            body.contains("collapsed.forEach"),
        )
    }

    @Test
    fun `条数上限仍是 30 条`() {
        assertEquals("可见信息量沿用重绘前 take(30) 的口径", 30, ACTIVITY_FEED_MAX)
        assertEquals(0, activityFeedRows(-1))
        assertEquals(0, activityFeedRows(0))
        assertEquals(5, activityFeedRows(5))
        assertEquals(30, activityFeedRows(30))
        assertEquals(30, activityFeedRows(300))
        assertEquals(30, activityFeedRows(Int.MAX_VALUE))
    }
}
