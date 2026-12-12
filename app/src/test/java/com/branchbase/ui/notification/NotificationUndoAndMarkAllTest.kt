package com.branchbase.ui.notification

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通知页两件事的**源码**钉子（issue #2 P0-4 J 与 issue #3 P1-3）：
 *
 * 1. **0 未读不误清全站**：「全部标为已读」走的是服务端整表清空端点，作用范围是**整个收件箱**，
 *    不是当前分类 / 筛选取到的 `rows`。目标为空时只能做一次只读刷新。
 * 2. **左滑丢弃的撤销要真的恢复**：`discardLocal` 把行从 `items` / 快照里删了；撤销只把 id
 *    从「丢弃集合」里去掉的话，行已经不在列表里 —— 「全部 / 未读 / 参与」三个分类都不恢复。
 *
 * M6（versionCode 513）：页面搬进了 `:messages` 的 `ui/NotificationScreen.kt`，路径与远端写的字面量跟着改
 * （原壳薄封装 `NotifWrites.markAllRead(context)` → `sources.mutations.markAllRead()`，那个薄封装 514 起已删）；
 * 两个纯函数（`restoreDiscardedRows` / `markAllReadTargets`）的断言随代码搬进了模块的同名测试。
 */
class NotificationUndoAndMarkAllTest {

    private val sourcePath = "../messages/src/main/java/com/branchbase/messages/ui/NotificationScreen.kt"

    private fun code(): String {
        val file = File(sourcePath)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `目标为空时不得调用清全站的远端端点`() {
        val text = code()
        val guard = text.indexOf("val targets = markAllReadTargets(liveItems)")
        val emptyBranch = text.indexOf("if (targets.isEmpty())", guard)
        val earlyReturn = text.indexOf("return@TopBar", emptyBranch)
        val remoteWrite = text.indexOf("sources.mutations.markAllRead()", guard)
        assertTrue("必须按整个收件箱算目标", guard > 0)
        assertTrue("必须有 0 目标守卫", emptyBranch > guard)
        assertTrue("守卫分支必须先 return", earlyReturn > emptyBranch)
        assertTrue("写远端必须在守卫之后", remoteWrite > earlyReturn)
        // 守卫分支里（isEmpty → return 之间）一次远端写都不能有
        assertFalse(
            "0 未读分支不得再发 mark-all-read",
            text.substring(emptyBranch, earlyReturn).contains("markAllRead"),
        )
        assertTrue(
            "0 未读时只做只读刷新",
            text.substring(emptyBranch, earlyReturn).contains("load(force = true)"),
        )
        // 全文件只有一个调用点（不再有两处各自发请求）
        assertEquals(
            1,
            Regex("sources\\.mutations\\.markAllRead\\(").findAll(text).count(),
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
