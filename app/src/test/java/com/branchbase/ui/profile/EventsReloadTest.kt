package com.branchbase.ui.profile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「切回动态页要不要重新拉事件流」的判据（[shouldReloadEvents]）。
 *
 * 背景（真机日志 `review/log-2026-11-29-perf.md`）：动态页的事件流是唯一**没有缓存**的数据腿 ——
 * 每次切回都重新打 3 页 `/users/{login}/events` 并重新解析 300 条，对应帧是
 * **等待 296.4ms + 动画 148.7ms**。贡献日历那条腿走 `PageCache`（10 分钟 TTL），所以没这个问题。
 *
 * 这条判据的三个出口都要钉住，写错任何一个的表现都是**用户看不出来、只有日志能发现**的：
 * - 少了「已有数据 + TTL 内不拉」→ 恢复成每次切 Tab 都打（白耗配额 + 296ms 卡顿）；
 * - 少了「没有数据必须拉」→ 冷启动 / 上次失败后页面永远空着；
 * - 少了「TTL 到了要拉」→ 动态永远停在第一次的数据（用户以为实时，其实是旧的）。
 */
class EventsReloadTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `TTL 内且已有数据时不重拉`() {
        // 刚拉完 1 秒：切回 Tab 应当零请求
        assertFalse(shouldReloadEvents(now, lastSuccessAt = now - 1_000, existing = 300))
        // 卡在 TTL 边界前一毫秒：仍算新鲜
        assertFalse(shouldReloadEvents(now, lastSuccessAt = now - EVENTS_TTL_MS + 1, existing = 1))
    }

    @Test
    fun `TTL 到期后重拉`() {
        assertTrue(shouldReloadEvents(now, lastSuccessAt = now - EVENTS_TTL_MS, existing = 300))
        assertTrue(shouldReloadEvents(now, lastSuccessAt = now - 10 * 60_000, existing = 300))
    }

    @Test
    fun `没有数据时必须拉_不看 TTL`() {
        // 冷启动 / 上次失败（列表为空）：TTL 再新也得拉，否则页面永远空着
        assertTrue(shouldReloadEvents(now, lastSuccessAt = now - 1_000, existing = 0))
        assertTrue(shouldReloadEvents(now, lastSuccessAt = now, existing = 0))
    }

    @Test
    fun `从没成功过时必须拉`() {
        // lastSuccessAt = 0 是初始值（进程刚起来）：不能被当成「很久以前」，也不能被当成「刚刚」
        assertTrue(shouldReloadEvents(now, lastSuccessAt = 0, existing = 300))
    }
}
