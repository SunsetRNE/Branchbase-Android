package com.branchbase.ui.main

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「本地仓库」列表是**主界面的独立页面**（2026-12-24 由个人页子页拆出来）的接线钉子（源码级）。
 *
 * 为什么钉在源码上：这些都只表现成真机行为 —— JVM 单测里既没有 Compose 运行时，也跑不起 libgit2。
 *
 * 拆之前的样子：列表页是个人页的子页（`SubPage.LocalRepo`），只能从个人页那条线进 ——
 * 首页「本机 · 本地仓库」先开个人页再压子页，设置 → 存储 / 提交模式里的入口也把个人页主页压在底下，
 * 仓库对比页的入口还要先把仓库栈清掉。返回一律回个人页，而不是回调用它的那个页面。
 *
 * 拆之后：它是主界面的一层路由（`MainRoute.LocalRepos`），排在所有页面之上；
 * 哪一页打开它，返回就回哪一页（返回链的第一层）。
 */
class LocalRepoStandaloneWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 去掉 Kotlin 注释后的源码：钉「代码里不许出现某个写法」时，注释里写坑不算数。 */
    private fun stripComments(src: String): String {
        val out = StringBuilder(src.length)
        var i = 0
        while (i < src.length) {
            val c = src[i]
            when {
                c == '/' && src.startsWith("//", i) -> while (i < src.length && src[i] != '\n') i++
                c == '/' && src.startsWith("/*", i) -> {
                    var depth = 1
                    i += 2
                    while (i < src.length && depth > 0) {
                        when {
                            src.startsWith("/*", i) -> { depth++; i += 2 }
                            src.startsWith("*/", i) -> { depth--; i += 2 }
                            else -> i++
                        }
                    }
                }
                c == '"' -> {
                    out.append(c)
                    i++
                    while (i < src.length && src[i] != '"') {
                        if (src[i] == '\\') { out.append(src[i]); i++ }
                        if (i < src.length) { out.append(src[i]); i++ }
                    }
                    if (i < src.length) { out.append(src[i]); i++ }
                }
                else -> { out.append(c); i++ }
            }
        }
        return out.toString()
    }

    private val main = stripComments(source("src/main/java/com/branchbase/ui/main/MainScreen.kt"))
    private val profile = stripComments(source("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt"))
    private val subPages = stripComments(source("src/main/java/com/branchbase/ui/profile/SubPageScreens.kt"))
    private val repoPage = stripComments(source("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt"))

    @Test
    fun `本地仓库是主界面的一层路由`() {
        assertTrue("要有 LocalRepos 这条路由", main.contains("data object LocalRepos : MainRoute"))
        assertTrue("路由要认 showLocalRepos", main.contains("showLocalRepos -> MainRoute.LocalRepos"))
        assertTrue("页面要由主界面渲染", main.contains("MainRoute.LocalRepos -> LocalRepoScreen("))
        assertTrue(
            "列表页自己的左上角返回 = 关掉这一层",
            main.contains("LocalRepoScreen(sessionJson, onBack = { showLocalRepos = false })"),
        )
    }

    @Test
    fun `它排在所有页面之上_返回回调用它的那个页面`() {
        // 优先级路由：谁先成立谁赢。排在仓库详情之前，仓库页才会留在返回链里。
        val local = main.indexOf("showLocalRepos -> MainRoute.LocalRepos")
        val repo = main.indexOf("currentRepo != null -> MainRoute.Repo(currentRepo)")
        assertTrue("本地仓库必须排在仓库详情之前（当前：local=$local repo=$repo）", local in 0 until repo)
        // 返回链（backCache）的第一层 —— 少这一层，返回时上一页要从零重组。
        assertTrue(
            "返回链要带上本地仓库这一层",
            main.contains("MainRoute.LocalRepos.takeIf { showLocalRepos },"),
        )
        // 退一层是一条穷尽 when：新增路由必须在这里表态。
        assertTrue("leavePage 要关掉本地仓库", main.contains("MainRoute.LocalRepos -> showLocalRepos = false"))
        // 层级 3：比仓库详情（2）深，从任何一层打开都是「推进」。
        val at = main.indexOf("data object LocalRepos : MainRoute")
        val body = main.substring(at, main.indexOf("}", at))
        assertTrue("本地仓库的层级应为 3（当前：$body）", body.contains("override val depth: Int get() = 3"))
    }

    @Test
    fun `个人页不再持有本地仓库`() {
        assertFalse("子页枚举里不该再有本地仓库", subPages.contains("LocalRepo(\"本地仓库\")"))
        assertFalse("个人页不该再渲染本地仓库", profile.contains("LocalRepoScreen("))
        assertFalse("个人页里不该再提这个子页", profile.contains("SubPage.LocalRepo"))
    }

    @Test
    fun `四个入口都直接打开独立页`() {
        // 首页「本机 · 本地仓库」：不再先开个人页再压子页。
        assertFalse("首页入口不该再借道个人页", main.contains("pendingSubPage = SubPage.LocalRepo"))
        assertTrue("首页入口直接开独立页", main.contains("onOpenLocalRepos = { showLocalRepos = true }"))
        // 设置 → 存储 / 提交模式：个人页把回调原样交给宿主。
        assertEquals(
            "设置里的两处入口（存储 / 提交模式）都要交给宿主",
            2,
            Regex("onOpenLocalRepo = onOpenLocalRepo").findAll(profile).count(),
        )
        // 仓库对比页的 0 文件入口：不再绕道个人页。
        assertFalse("仓库页入口不该再借道个人页", repoPage.contains("onOpenProfileSubPage(SubPage.LocalRepo)"))
        assertEquals(
            "仓库页的两处入口（PR 流程里的对比 / 独立对比页）都要交给宿主",
            2,
            Regex("onOpenLocalRepo = onOpenLocalRepo").findAll(repoPage).count(),
        )
        // 宿主给个人页与仓库页各接一次。
        assertEquals(
            "主界面要给个人页与仓库页各接一次入口",
            2,
            Regex("onOpenLocalRepo = \\{ showLocalRepos = true \\}").findAll(main).count(),
        )
    }
}
