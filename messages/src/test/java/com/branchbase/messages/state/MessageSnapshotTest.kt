package com.branchbase.messages.state

import com.branchbase.messages.model.notificationOf
import com.branchbase.messages.preview.NotificationPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进程内快照的钉子（M3：`object` → `class` 后随代码搬进 `:messages`）。
 *
 * 快照最容易坏的两处：
 * 1. **旧结果覆盖新状态**：回源结果按「请求发起时」的本地状态过滤过，期间用户点开了一条，
 *    不比版本号直接覆盖就会出现「刚标记已读的通知又变回未读」；
 * 2. **预览表只增不减**：滚动 / 多次预取后一直涨，封顶后必须按插入序丢最旧的。
 */
class MessageSnapshotTest {

    private fun n(id: String, unread: Boolean = true) =
        notificationOf(id, unread, "mention", "Issue", "t$id", "", null, "a/b", 1L)

    private fun preview(id: String) = NotificationPreview(id, "", "", "", "")

    @Test
    fun `版本号对不上时不写入`() {
        val snapshot = MessageSnapshot()
        val before = snapshot.version()
        assertTrue(snapshot.update(listOf(n("1"))))
        assertEquals(1, snapshot.value.size)

        // 期间发生了本地改动
        snapshot.mutate { it.map { row -> row.copy(unread = false) } }
        val afterMutate = snapshot.version()
        assertFalse("回源结果比本地改动旧，不能覆盖", snapshot.update(listOf(n("2")), expectedVersion = before))
        assertEquals(listOf("1"), snapshot.value.map { it.id })
        assertFalse(snapshot.value.single().unread)

        assertTrue("版本号对得上才写", snapshot.update(listOf(n("2")), expectedVersion = afterMutate))
        assertEquals(listOf("2"), snapshot.value.map { it.id })
    }

    @Test
    fun `未读数与列表同源_任何写入都同步`() {
        val snapshot = MessageSnapshot()
        assertEquals(0, snapshot.unreadCount())
        snapshot.update(listOf(n("1"), n("2", unread = false)))
        assertEquals(1, snapshot.unreadCount())
        assertEquals(1, snapshot.unreadFlow.value)
        snapshot.mutate { it.map { row -> row.copy(unread = false) } }
        assertEquals(0, snapshot.unreadFlow.value)
        snapshot.invalidate()
        assertEquals(0, snapshot.unreadFlow.value)
    }

    @Test
    fun `只在两分钟 TTL 内且非空时算新鲜`() {
        val snapshot = MessageSnapshot()
        val t0 = 1_000_000L
        assertFalse("空快照不算新鲜", snapshot.isFresh(t0))
        snapshot.update(listOf(n("1")), nowMs = t0)
        assertTrue(snapshot.isFresh(t0 + 60_000L))
        assertFalse("过了 2 分钟就要重新取", snapshot.isFresh(t0 + 2 * 60_000L))
        snapshot.clear()
        assertFalse(snapshot.isFresh(t0))
    }

    @Test
    fun `预览表封顶 200 条并按插入序淘汰`() {
        val snapshot = MessageSnapshot()
        repeat(250) { snapshot.putPreview(preview("p$it")) }
        assertEquals(200, snapshot.previewMap.size)
        assertNull("最旧的被淘汰", snapshot.previewMap["p0"])
        assertEquals("p249", snapshot.previewMap["p249"]?.threadId)
        snapshot.clear()
        assertTrue("清空时预览表也要清（换账号不串号）", snapshot.previewMap.isEmpty())
    }
}
