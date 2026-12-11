package com.branchbase.ui.notification

import com.branchbase.messages.model.notificationOf
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通知页两件事的钉子（issue #2 P0-4 J 与 issue #3 P1-3）：
 *
 * 1. **0 未读不误清全站**：「全部标为已读」走的是服务端整表清空端点，作用范围是**整个收件箱**，
 *    不是当前分类 / 筛选取到的 `rows`。以前按 `rows` 算目标：当前视图 0 未读也照样发请求，
 *    用户没看见的未读被清掉，本地连回滚依据都没有。目标为空时只能做一次只读刷新。
 * 2. **左滑丢弃的撤销要真的恢复**：`discardLocal` 把行从 `items` / 快照里删了；撤销只把 id
 *    从「丢弃集合」里去掉的话，行已经不在列表里 —— 「全部 / 未读 / 参与」三个分类都不恢复，
 *    只有「已完成」（行源是归档）看起来有效。
 */
class NotificationUndoAndMarkAllTest {

    private val sourcePath = "src/main/java/com/branchbase/ui/notification/NotificationScreen.kt"

    private fun code(): String {
        val file = File(sourcePath)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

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

    @Test
    fun `目标为空时不得调用清全站的远端端点`() {
        val text = code()
        val guard = text.indexOf("val targets = markAllReadTargets(liveItems)")
        val emptyBranch = text.indexOf("if (targets.isEmpty())", guard)
        val earlyReturn = text.indexOf("return@TopBar", emptyBranch)
        val remoteWrite = text.indexOf("RustBridge.markAllNotificationsRead(host, token)", guard)
        assertTrue("必须按整个收件箱算目标", guard > 0)
        assertTrue("必须有 0 目标守卫", emptyBranch > guard)
        assertTrue("守卫分支必须先 return", earlyReturn > emptyBranch)
        assertTrue("写远端必须在守卫之后", remoteWrite > earlyReturn)
        // 守卫分支里（isEmpty → return 之间）一次远端写都不能有
        assertFalse(
            "0 未读分支不得再发 mark-all-read",
            text.substring(emptyBranch, earlyReturn).contains("markAllNotificationsRead"),
        )
        assertTrue(
            "0 未读时只做只读刷新",
            text.substring(emptyBranch, earlyReturn).contains("load(force = true)"),
        )
        // 全文件只有一个调用点（不再有两处各自发请求）
        assertEquals(
            1,
            Regex("RustBridge\\.markAllNotificationsRead\\(").findAll(text).count(),
        )
    }

    @Test
    fun `撤销丢弃必须回写 items 与快照`() {
        val text = code()
        assertTrue(
            "items 要按原位置恢复",
            text.contains("items = restoreDiscardedRows(items, itemsBefore, ids)"),
        )
        assertTrue(
            "快照要一起恢复（否则首页未读徽标对不上）",
            text.contains("restoreDiscardedRows(snap, snapshotBefore, ids)"),
        )
        assertTrue(
            "「参与」分类的行源是 participatingItems，也要恢复",
            Regex("restoreDiscardedRows\\(it, participatingBefore\\.orEmpty\\(\\), ids\\)").containsMatchIn(text),
        )
    }
}
