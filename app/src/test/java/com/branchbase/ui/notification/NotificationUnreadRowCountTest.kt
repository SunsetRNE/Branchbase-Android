package com.branchbase.ui.notification

import com.branchbase.messages.model.notificationOf
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 「全部」列表的未读**行**数（[unreadRowCount]，驱动底部导航徽标）的口径单测。
 *
 * 为什么按行而不按条：折叠行在屏幕上就是一个未读点，报 8 会让徽标与眼睛看到的对不上。
 * ⚠️ 顺序要求：必须**先折叠再筛未读** —— 反过来先把未读挑出来，组里已读的那几条被抽走、
 * 折叠组不再成立，「8 条折成 1 行」会退回 3 行，徽标报 3 而屏幕上只有一个点。
 *
 * M3：`collapseCiRuns` 搬进了 `:messages`（它的边界在模块的 `NotificationCiFoldTest`），
 * `unreadRowCount` 是壳里 `NotificationScreen.kt` 的函数，所以这五条留在这里。
 *
 * 全部用**固定时刻**而不是 `now - 24h`：跑在午夜附近时「同一天」会随机失败。
 */
class NotificationUnreadRowCountTest {

    /** 固定时刻（本地时区）。 */
    private fun at(dayOffset: Int, hour: Int, minute: Int = 0): Long {
        val c = Calendar.getInstance()
        c.set(2026, Calendar.MARCH, 10, hour, minute, 0)
        c.set(Calendar.MILLISECOND, 0)
        c.add(Calendar.DAY_OF_YEAR, dayOffset)
        return c.timeInMillis
    }

    private fun ci(id: String, ms: Long = at(0, 10)) = notificationOf(
        id = id,
        unread = true,
        reason = "ci_activity",
        subjectType = "CheckSuite",
        title = "Build workflow run failed for main branch",
        url = "https://api.github.com/repos/o/r/check-suites/$id",
        latestCommentUrl = null,
        repoFullName = "o/r",
        updatedAtMs = ms,
    )

    private fun issue(id: String) = notificationOf(
        id = id,
        unread = true,
        reason = "subscribed",
        subjectType = "Issue",
        title = "标题 $id",
        url = "https://api.github.com/repos/o/r/issues/1",
        latestCommentUrl = null,
        repoFullName = "o/r",
        updatedAtMs = at(0, 9),
    )


    @Test
    fun `未读行数按行而不是按条`() {
        // 8 条未读的 CI 折成一行 → 徽标报 1，屏幕上也是 1 个未读点
        val list = (1..8).map { ci("$it", ms = at(0, 12) - it * 60_000L) }
        assertEquals(1, unreadRowCount(list))
    }

    @Test
    fun `组内只要有一条未读整行就算未读`() {
        // 后 5 条已读、前 3 条未读：仍是同一折（折叠键不含未读标志），屏幕上是一个未读点。
        // ⚠️ 这里正是「先筛未读再折叠」会算错的地方 —— 那样只剩 3 条且不再相邻成组，报 3。
        val list = (1..8).map { ci("$it", ms = at(0, 12) - it * 60_000L) }
            .mapIndexed { i, n -> if (i >= 3) n.copy(unread = false) else n }
        assertEquals(1, unreadRowCount(list))
    }

    @Test
    fun `组内全部已读时不计入`() {
        val list = (1..8).map { ci("$it", ms = at(0, 12) - it * 60_000L).copy(unread = false) }
        assertEquals(0, unreadRowCount(list))
    }

    @Test
    fun `未读与已读的普通行分别计数`() {
        val list = listOf(
            issue("1").copy(unread = true),
            issue("2").copy(unread = false),
            issue("3").copy(unread = true),
        )
        assertEquals(2, unreadRowCount(list))
    }

    @Test
    fun `空列表的未读行数为 0`() {
        assertEquals(0, unreadRowCount(emptyList()))
    }
}
