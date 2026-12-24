package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 仓库页**顶栏改造**与导轨两枚页面级动作的源码级钉子（495）。
 *
 * 顶栏从「通栏白底 + 四个元素」改成「返回 / 仓库名两枚浮层小卡」，分支切换与刷新挪到侧边导轨的动作段。
 * 这几件事**只表现成真机上的版式**：JVM 单测里没有 Compose 运行时，所以按源码钉住 —
 * 改回去（重新把分支胶囊 / 刷新按钮放回顶栏、或把标题拼回 `owner/repo`）时这里先红。
 */
class RepoTopBarTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 顶层函数的正文（从签名到下一个行首 `}`）。 */
    private fun topLevelBody(src: String, signature: String): String {
        val start = src.indexOf(signature)
        assertTrue("找不到函数：$signature", start >= 0)
        val end = src.indexOf("\n}\n", start)
        return if (end > start) src.substring(start, end) else src.substring(start)
    }

    private val repoPage = "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt"
    private val filePage = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"
    private val contribution = "src/main/java/com/branchbase/ui/repository/GitRailContribution.kt"

    @Test
    fun `顶栏只有返回卡与标题卡`() {
        val repo = source(repoPage)
        assertTrue("顶栏入口是两枚小卡", repo.contains("RepoScaffold("))
        assertFalse("通栏顶栏已砍掉", repo.contains("RepoHeaderRow("))
        assertFalse("分支胶囊已挪到导轨", repo.contains("private fun BranchChip("))
        assertFalse("顶栏不再拼 owner/repo", repo.contains("title = \"\$owner/\$repo\""))

        val body = topLevelBody(repo, "private fun RepoScaffold(")
        // 小卡参数（9dp / Subtle / 32dp / 18dp 图标）已收进 :ui-kit 的 PageHeaderCards，
        // 这里只钉「仓库页走的是那一份」；参数本身由 PageHeaderUnificationTest 钉。
        assertTrue("仓库页顶栏走全 App 统一的那一份（返回小卡 + 标题小卡）", body.contains("PageHeaderScaffold("))
        // 495 的裁决是「顶栏只剩两枚小卡」。代码页的「新建」曾经是第三个槽（actions）；
        // 679 起文件列表拆成独立页面，「新建」跟着走了，成了那一页的悬浮球。
        // 2026-12-23 用户裁决：issue 页右上角加一枚筛选入口，actions 槽因此重新接上 ——
        // 它只是原样转发给统一顶栏，调用点只在 issue 页与发布页往里放东西（见下两条）。
        assertTrue("actions 槽原样转发给统一顶栏", body.contains("actions = actions"))
        assertTrue(
            "筛选入口只在 issue 页出现",
            repo.contains("if (page == RepoPage.Issues) {") && repo.contains("IssueFilterButton("),
        )
        // 同日裁决：发布页「新建发布」的加号从列表标题行挪进顶栏，独立成一枚方块卡（有写权限才出现）；
        // 「发布数量」也挪进顶栏右端做成方块卡，点开是筛选浮窗（全部 / 发行版 / 预发行版 / 标签）
        assertTrue(
            "「新建发布」入口与数量卡只在发布页出现",
            repo.contains("if (page == RepoPage.Releases) {") && repo.contains("NewReleaseButton(") && repo.contains("ReleaseFilterButton("),
        )
        assertTrue("「新建发布」要有写权限才出现", repo.contains("if (releaseCanPush) {"))
        assertFalse("顶栏里不再有代码页的「新建」", body.contains("CodeCreate"))
        assertFalse("仓库名卡里不许再出现持有者", body.contains("owner"))
        assertFalse("顶栏里不许再有刷新按钮", body.contains("BranchbaseIcons.Filled.Refresh"))
        assertFalse("顶栏里不许再有分支入口", body.contains("onOpenBranches"))
    }

    @Test
    fun `导轨动作段有分支切换与刷新_更多里不再有刷新`() {
        val contrib = source(contribution)
        val actions = contrib.substring(contrib.indexOf("val actions = listOfNotNull("), contrib.indexOf("val more = buildList {"))
        assertTrue("分支切换是动作段的一格", actions.contains("id = \"branch-switch\""))
        assertTrue("刷新是动作段的一格", actions.contains("id = \"refresh\""))
        assertTrue(
            "刷新图标不许与翻译宿主「重试」的 Filled.Refresh 撞脸（全轨图标唯一）",
            actions.contains("icon = BranchbaseIcons.Filled.Sync"),
        )
        assertTrue("刷新走强制刷新（先清缓存再重载）", actions.contains("latest { it.onForceRefresh() }"))
        assertFalse("回调不许挂声明时那一份上下文", Regex("onClick = page\\.").containsMatchIn(actions))

        val more = contrib.substring(contrib.indexOf("val more = buildList {"))
        assertFalse("同一件事只摆一处：「更多」里不再有刷新", more.contains("id = \"refresh\""))
    }

    @Test
    fun `强制刷新只有仓库页接_文件页不再接侧栏`() {
        val repo = source(repoPage)
        assertTrue("仓库页接上强制刷新", repo.contains("onForceRefresh = forceRefresh"))
        assertTrue("仓库页的强制刷新要清分支与 README 缓存", repo.contains("cacheManager.delete(\"\$owner/\$repo\")"))
        assertTrue("仓库页接上分支切换（开既有的分支切换弹层）", repo.contains("onOpenBranchSwitch = { showBranchDialog = true }"))
        // 739：文件页的 Git 侧栏不保留、不出现 —— 两个回调都不再声明
        val file = source(filePage)
        assertFalse("文件页不再接强制刷新", file.contains("onForceRefresh ="))
        assertFalse("文件页不再声明分支切换", file.contains("onOpenBranchSwitch ="))
    }
}
