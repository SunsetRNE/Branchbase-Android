package com.branchbase.ui.home

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页重设计（477）的结构钉子：大标题 + 整行搜索 + 待处理条目 + 我的工作三行 + 本机一行 + 常用仓库清单。
 *
 * 钉两件事：① 新结构件都在（少一个就是「改了但没接」）；② 已删的内容不许回来
 * （问候语 / 最近活动 / 首页「工作台」入口 —— 删掉的东西没有任何编译期约束，只靠人记得）。
 */
class HomeStructureTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val home = source("src/main/java/com/branchbase/ui/home/HomeScreen.kt")

    @Test
    fun `新结构件都在`() {
        listOf(
            "fun HomeScaffold(", "fun HomeSearchRow(", "fun DestRow(", "fun RepoListRow(", "fun TodoMoreRow(",
            "TodoItemRow(", "todoVisibleItems(", "todoHiddenCounts(", "parseTodoItems(",
            "R.string.label_my_work", "R.string.label_awaiting_review_pr", "R.string.label_assigned_issues",
            "R.string.label_my_repos", "R.string.label_local_repos",
            "R.plurals.home_todo_more_notifications", "R.plurals.home_todo_more_reviews", "R.plurals.home_todo_more_assigned",
            "onOpenRepoDeepLink", "onOpenLocalRepos", "onOpenMyRepos",
        ).forEach { assertTrue("首页缺这个结构件：$it", home.contains(it)) }
    }

    @Test
    fun `问候语_最近活动与工作台入口不许回来`() {
        listOf(
            "GreetingRow", "greet_", "label_recent_activity", "state_no_recent_activity", "ActivityItem(", "parseActivities(",
            // 531：首页「本机」里的「工作台」一行已删（Git 面板从仓库页 / 设置 → 本地仓库进）
            "label_workbench", "openGitPanel",
        )
            .forEach { assertFalse("首页又出现已删的内容：$it", home.contains(it)) }
    }

    @Test
    fun `骨架到内容走 PlaceholderSwap 且骨架不延迟`() {
        assertTrue("骨架 → 内容用 PlaceholderSwap", home.contains("PlaceholderSwap("))
        assertTrue("首页的骨架不延迟（冷启动首帧就要是骨架）", home.contains("skeletonDelayMs = 0L"))
    }
}
