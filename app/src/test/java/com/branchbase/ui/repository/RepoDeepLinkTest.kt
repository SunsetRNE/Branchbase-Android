package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 深链接的落点（`RepoDeepLink` / `tabPageOf` / `initialCodePageOpen`）。
 *
 * 「设置 → 本地仓库」那一行点「进入」走的就是它：打开文件列表页 + 把 Git 面板展开到工作台。
 * 这条路上最容易漏的是 **tab 与面板两个字段的搭配** —— 只传 `openGitPanel` 而 `page` 留空，
 * 页面落在项目页而工作台只长在文件列表页上，用户看到的是「点了『进入』什么都没发生」。
 * 所以 `openGitPanel` **隐式带上文件列表页**，这条规则钉在这里。
 */
class RepoDeepLinkTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun `默认落点还是项目页`() {
        assertEquals(RepoPage.Overview, tabPageOf(RepoPage.Overview))
        assertFalse(initialCodePageOpen(openGitPanel = false, explicit = null))
    }

    @Test
    fun `openGitPanel 隐式带上文件列表页`() {
        assertTrue(initialCodePageOpen(openGitPanel = true, explicit = null))
        // Tab 骨架那一层仍然落在项目页：文件列表是独立页面，不是 Tab
        assertEquals(RepoPage.Overview, tabPageOf(RepoPage.Overview))
    }

    @Test
    fun `显式指定的 tab 优先`() {
        // 将来的入口可能要把面板和别的 tab 组合（例如从通知直达提交页再开面板）
        assertFalse(initialCodePageOpen(openGitPanel = true, explicit = RepoPage.Issues))
        assertEquals(RepoPage.Issues, tabPageOf(RepoPage.Issues))
    }

    @Test
    fun `PR 提交 设置 是「更多」的子页_落点归到「更多」`() {
        // 694：这三页不再是 Tab，Tab 骨架落在「更多」，具体子页由 moreChild 记
        assertEquals(RepoPage.More, tabPageOf(RepoPage.PullRequests))
        assertEquals(RepoPage.More, tabPageOf(RepoPage.Commits))
        assertEquals(RepoPage.More, tabPageOf(RepoPage.Settings))
        assertEquals(RepoPage.More, tabPageOf(RepoPage.More))
    }

    @Test
    fun `代码不再是 Tab_深链接与旧存档都归到项目页`() {
        assertEquals(RepoPage.Overview, tabPageOf(RepoPage.Code))
        // 显式要「代码」的深链接：Tab 归项目页，文件列表页另外打开
        assertTrue(initialCodePageOpen(openGitPanel = false, explicit = RepoPage.Code))
    }

    @Test
    fun `落点走的是这两个纯函数`() {
        val repo = source("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        assertTrue(
            "Tab 骨架读到的必须是归一化后的那一页（旧存档可能停在「代码」）",
            repo.contains("val page = tabPageOf(pageState)"),
        )
        assertTrue(
            "文件列表页的初值走纯函数",
            repo.contains("mutableStateOf(initialCodePageOpen(initial?.openGitPanel == true, initial?.page))"),
        )
    }

    @Test
    fun `深链接默认不开面板`() {
        // 通知 / 搜索结果这些入口进的是仓库首页，面板弹出来会挡住它们要看的正文
        assertFalse(RepoDeepLink("o", "r").openGitPanel)
        assertEquals(
            GitPanelStage.Collapsed,
            initialGitPanelStage(RepoDeepLink("o", "r").openGitPanel),
        )
    }
}
