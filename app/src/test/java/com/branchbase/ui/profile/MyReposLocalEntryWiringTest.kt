package com.branchbase.ui.profile

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「仓库」Tab 顶栏右上角的「本地仓库」**图标入口**（2026-12-24 用户裁决）的接线钉子（源码级）。
 *
 * 用户的三条裁决：
 *
 * 1. 只放一个图标（不写文字）；
 * 2. 本地仓库模式下才出现；
 * 3. 列表滚动起来被覆盖收起 —— 搜索行收进顶栏时盖在它身上，收到底就不再摆放。
 *
 * 另外：「主 Tab 显示仓库列表」关掉时列表回到个人页，那一页不加入口。
 *
 * 为什么钉在源码上：这些都只表现成真机行为 —— JVM 单测里没有 Compose 运行时，量不出「盖没盖住」。
 */
class MyReposLocalEntryWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val tab = source("src/main/java/com/branchbase/ui/profile/MyReposTab.kt")
    private val screen = source("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
    private val main = source("src/main/java/com/branchbase/ui/main/MainScreen.kt")

    /** 函数正文（从签名到行首的 `}`）。 */
    private fun body(src: String, signature: String): String {
        assertTrue("找不到函数：$signature（签名改了就同步这条钉子）", src.contains(signature))
        return src.substringAfter(signature).substringBefore("\n}\n")
    }

    @Test
    fun `入口只在本地仓库模式下出现`() {
        assertTrue("出现条件是提交模式为本地仓库", tab.contains("commitMode(context) == CommitMode.LOCAL_REPO"))
        assertTrue("只在本地仓库模式下把入口交给列表", tab.contains("trailingIcon = if (localRepoMode) {"))
        assertTrue("模式在别处改过要重读", tab.contains("remember(modeRevision)"))
    }

    @Test
    fun `只有图标没有文字`() {
        val entry = body(tab, "private fun RepoLocalReposEntry(")
        assertTrue("图标沿用首页「本机 · 本地仓库」那一行", entry.contains("BranchbaseIcons.Filled.AccountTree"))
        assertTrue("读屏要念得出这是什么", entry.contains("contentDescription = stringResource(R.string.label_local_repos)"))
        assertFalse("入口只有图标，不写文字", entry.contains("Text("))
    }

    @Test
    fun `画在搜索行下面_收到底不再摆放`() {
        val list = body(screen, "internal fun ProfileRepositories(")
        val trailing = list.indexOf("RepoHeaderTrailing(")
        val row = list.indexOf("RepoFilterRow(")
        assertTrue("入口要画在搜索行之前（z 序在它下面），当前：trailing=$trailing row=$row", trailing in 0 until row)
        val layer = body(screen, "private fun RepoHeaderTrailing(")
        assertTrue("折叠到底就不再摆放（不画、不吃触控）", layer.contains("if (progress() < 1f) placeable.place("))
        assertTrue("贴右缘", layer.contains("constraints.maxWidth - end - placeable.width"))
    }

    @Test
    fun `个人页那一格不加入口`() {
        val line = screen.lineSequence().firstOrNull { it.contains("ProfileTab.Repositories -> ProfileRepositories(") }
        assertTrue("找不到个人页的仓库列表调用（锚点写歪了）", line != null)
        assertFalse("开关关掉时的那一页不加入口", line!!.contains("trailingIcon"))
    }

    @Test
    fun `点击直接跳本地仓库列表`() {
        val anchor = "NavDestination.Repositories -> MyReposTab("
        assertTrue("找不到主界面「仓库」Tab 的调用（锚点写歪了）", main.contains(anchor))
        val call = main.substringAfter(anchor).substringBefore("\n                                )")
        assertTrue("入口直接打开独立页", call.contains("onOpenLocalRepos = { showLocalRepos = true }"))
    }
}
