package com.branchbase.ui.task

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页「进行中」跟着任务库走的钉子（852）。
 *
 * 真机问题：首页以前只在「首页重新可见」时读一次任务库 —— 会话在后台被结束后，
 * 首页还一直显示「运行中」（2026-12-31 真机：两条会话 20:06 就已空闲自动结束，20:58 首页还写着运行中）。
 *
 * 单测里没有 Compose / Room 运行时，所以接线按源码钉住：DAO 给的是 Flow、门面原样透出并兜底、
 * 首页在 STARTED 期间收集，且不再回到「读一次」的写法。
 */
class TaskRunningObserverWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun `dao 按账号只观察运行中`() {
        val db = source("src/main/java/com/branchbase/ui/task/TaskDatabase.kt")
        assertTrue("DAO 给的是 Flow", db.contains("fun observeRunning(account: String): Flow<List<TaskEntity>>"))
        assertTrue(
            "只查当前账号运行中的记录",
            db.contains("SELECT * FROM tasks WHERE account = :account AND status = 'RUNNING' ORDER BY createdAt DESC"),
        )
    }

    @Test
    fun `门面透出并兜底`() {
        val store = source("src/main/java/com/branchbase/ui/task/TaskStore.kt")
        assertTrue("门面对外给 Flow", store.contains("fun observeRunning(context: Context): Flow<List<TaskRecord>>"))
        assertTrue("账号取当前账号", store.contains("dao(context).observeRunning(account(context))"))
        assertTrue("读库出错发空列表而不是崩掉收集方", store.contains(".catch { error ->"))
    }

    @Test
    fun `首页在 STARTED 期间收集_不再读一次`() {
        val home = source("src/main/java/com/branchbase/ui/home/HomeScreen.kt")
        assertTrue("首页收集门面的 Flow", home.contains("TaskStore.observeRunning(context).collect { runningTasks = it }"))
        assertTrue(
            "只在 Activity STARTED 期间收集",
            home.contains("lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED)"),
        )
        assertFalse("首页不再回到「读一次」的写法", home.contains("TaskStore.list(context)"))
    }
}
