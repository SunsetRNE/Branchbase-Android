package com.branchbase.messages.ui

import com.branchbase.messages.model.notificationOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通知页两件事的纯函数钉子（issue #2 P0-4 J 与 issue #3 P1-3）：
 *
 * 1. **0 未读不误清全站**：「全部标为已读」走的是服务端整表清空端点，作用范围是**整个收件箱**，
 *    不是当前分类 / 筛选取到的 `rows`。以前按 `rows` 算目标：当前视图 0 未读也照样发请求，
 *    用户没看见的未读被清掉，本地连回滚依据都没有。目标为空时只能做一次只读刷新。
 * 2. **左滑丢弃的撤销要真的恢复**：`discardLocal` 把行从 `items` / 快照里删了；撤销只把 id
 *    从「丢弃集合」里去掉的话，行已经不在列表里 —— 「全部 / 未读 / 参与」三个分类都不恢复，
 *    只有「已完成」（行源是归档）看起来有效。
 *
 * M6（versionCode 513）：两个纯函数随页面搬进 `:messages`（跨模块读不到 `internal`），纯函数断言跟着走；
 * 「目标为空时不得调用清全站的远端端点」与「撤销必须回写 items 与快照」两条扫源码的留在 `:app`。
 */
class NotificationUndoAndMarkAllTest {

    private fun n(id: String, unread: Boolean = true) = notificationOf(
        id = id,
        unread = unread,
        reason = "subscribed",
        subjectType = "Issue",
        title = "t-$id",
        url = "https://api.github.com/repos/o/r/issues/1",
        latestCommentUrl = null,
        repoFullName = "o/r",
        updatedAtMs = 1_000L,
    )

    // ── 撤销丢弃：插回原位置 ──

    @Test
    fun `撤销丢弃把行插回原来的位置`() {
        val a = n("a")
        val b = n("b")
        val c = n("c")
        val d = n("d")
        val before = listOf(a, b, c, d)
        val current = listOf(a, c) // discardLocal 之后：b、d 已被删掉
        val restored = restoreDiscardedRows(current, before, setOf("b", "d")).map { it.id }
        assertEquals(listOf("a", "b", "c", "d"), restored)
    }

    @Test
    fun `撤销不会把已经存在的行再插一遍`() {
        val before = listOf(n("a"), n("b"), n("c"))
        val current = listOf(n("a"), n("b"), n("c")) // 期间下拉刷新已经把行带回来了
        val restored = restoreDiscardedRows(current, before, setOf("a", "b", "c"))
        assertEquals(listOf("a", "b", "c"), restored.map { it.id })
        assertEquals(3, restored.size)
    }

    @Test
    fun `撤销时列表已换过一批也不会越界`() {
        val before = listOf(n("a"), n("b"), n("c"), n("d"))
        val current = listOf(n("z")) // 刷新后只剩一条
        val restored = restoreDiscardedRows(current, before, setOf("b", "d"))
        // 下标按当前长度夹住：不抛异常、不丢行
        assertEquals(setOf("z", "b", "d"), restored.map { it.id }.toSet())
        assertEquals(3, restored.size)
    }

    @Test
    fun `空 ids 原样返回`() {
        val current = listOf(n("a"))
        assertEquals(current, restoreDiscardedRows(current, emptyList(), emptySet()))
    }

    // ── 全部已读：目标是整个收件箱 ──

    @Test
    fun `全部已读的目标是整个收件箱里的未读条目`() {
        // 当前视图可能只有 b（被分类 / 类型筛过），但服务端整表清空 → 目标必须是 a、b、c
        val live = listOf(n("a"), n("b"), n("c"), n("read", unread = false))
        assertEquals(listOf("a", "b", "c"), markAllReadTargets(live).map { it.id })
    }

    @Test
    fun `全已读时目标为空`() {
        val live = listOf(n("a", unread = false), n("b", unread = false))
        assertTrue(markAllReadTargets(live).isEmpty())
    }
}
