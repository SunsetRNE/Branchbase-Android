package com.branchbase.ui.home

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 479 的接线钉子：首页「待处理」的**另两路**（待我审查的 PR / 分配给我的议题）也必须走
 * `MessageGuardian`，与通知那一路同口径（401 → 按账号单飞续期 → 重试一次；回源失败用过期缓存兜底；
 * 每轮一行日志）。
 *
 * ## 防的是什么
 *
 * 478 之后这两路仍只调 `PageCache.refresh`：新鲜命中或回源，`ERROR:HTTP_401…` 被收敛成 null 就完了 ——
 * 令牌过期窗口内冷启动会整块进失败态，磁盘上有过期数据也不吃。行为钉子在 `MessageGuardianTest`
 * （`fetchSearchWith` 那一组），这里只钉**壳有没有真的接上**（接线写错不会有任何编译错误）。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class HomeTodoGuardianWiringTest {

    private val path = "src/main/java/com/branchbase/ui/home/HomeScreen.kt"
    private val source = File(path).readText()

    private val searchTodoBody: String by lazy {
        val body = source.substringAfter("suspend fun loadSearchTodo(")
            .substringBefore("suspend fun loadUnreadTodo(")
        assertFalse("找不到 loadSearchTodo 的函数体（锚点写歪了）", body.contains("fun loadTodoCounts("))
        body
    }

    @Test
    fun `搜索两路走守护而不是自己回源`() {
        assertTrue("两路必须交给 MessageGuardian.fetchSearch", searchTodoBody.contains("MessageGuardian.fetchSearch("))
        assertFalse(
            "不许退回 PageCache.refresh（它遇 401 只收敛成 null，也没有过期兜底）",
            searchTodoBody.contains("PageCache.refresh("),
        )
        assertFalse(
            "壳里不许自己发搜索请求（401 自愈与单飞续期都在守护里）",
            searchTodoBody.contains("RustBridge.searchIssues("),
        )
    }

    @Test
    fun `两路的键与类型没变且兜底口径与通知那一路一致`() {
        // 键 / 类型变了等于把 5 分钟 TTL 的那份缓存丢了（冷启动重新空一轮）。
        assertTrue("缓存键仍是 PageCache.homeKey(name)", searchTodoBody.contains("PageCache.homeKey(name)"))
        assertTrue("缓存类型仍是 PageCache.TYPE_HOME（5 分钟 TTL）", searchTodoBody.contains("PageCache.TYPE_HOME"))
        // 「重试」要真的回源（跳过 5 分钟 TTL）；但**兜底口径必须与通知那一路一致** ——
        // 首页三路都允许过期兜底，不许只有搜索两路在 force 时不兜底（479 的裁决）。
        assertTrue("force 要传下去", searchTodoBody.contains("force = force"))
        assertTrue("首页三路一致：回源失败都允许过期兜底", searchTodoBody.contains("staleOnFailure = true"))
        assertFalse(
            "不许把兜底与 force 绑成反比（那会让同一个「待处理」块里三路行为不同）",
            searchTodoBody.contains("staleOnFailure = !force"),
        )
    }

    @Test
    fun `重试把 force 同时给三路`() {
        val counts = source.substringAfter("suspend fun loadTodoCounts(").substringBefore("PageResumeEffect(")
        listOf(
            "loadUnreadTodo(force)",
            """loadSearchTodo("review", TodoKind.REVIEW, "review-requested:@me state:open type:pr", force)""",
            """loadSearchTodo("assigned", TodoKind.ASSIGNED, "assignee:@me state:open", force)""",
        ).forEach { needle ->
            assertTrue("重试必须真的回源（否则 TTL 内只是再读一遍缓存）：缺 $needle", counts.contains(needle))
        }
    }
}
