package com.branchbase.ui.home

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 671 的钉子：首页重进不先出骨架。
 *
 * 个人页是外层切换器的另一条路由，回来时首页从零重建；670 真机上「个人主页返回卡」点按 45 次，
 * 首帧中位 143ms —— 骨架 → 取数 → 内容这一段就是用户说的「页面抖动加载效果」。
 * 修法是把上一次显示过的数据留在内存里（[HomeSnapshot]），重进时直接当初值用。
 *
 * 纯函数（[reposLoadingAtStart] / [todoLoadingAtStart]）直接测；页面接线没有编译期约束，按源码钉住。
 */
class HomeReentrySnapshotTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private fun data(
        repos: List<RepoSummary> = emptyList(),
        reposFailed: Boolean = false,
        unread: TodoWay? = TodoWay(1, emptyList()),
        review: TodoWay? = null,
        assigned: TodoWay? = null,
    ) = HomeSnapshot.Data(repos, reposFailed, unread, review, assigned, emptyList())

    @Test
    fun `没有快照时两栏都从骨架开始`() {
        assertTrue("首进 / 冷启动：常用仓库从骨架开始", reposLoadingAtStart(null))
        assertTrue("首进 / 冷启动：待处理从骨架开始", todoLoadingAtStart(null))
    }

    @Test
    fun `有快照时两栏都直接出内容`() {
        val snapshot = data()
        assertFalse("重进：常用仓库不再从骨架开始", reposLoadingAtStart(snapshot))
        assertFalse("重进：待处理不再从骨架开始", todoLoadingAtStart(snapshot))
    }

    @Test
    fun `上一次是失败态或三路都没取到_还是从骨架开始`() {
        assertTrue("失败态：手里没数据，重进要重取", reposLoadingAtStart(data(reposFailed = true)))
        assertTrue("三路一条都没取到", todoLoadingAtStart(data(unread = null, review = null, assigned = null)))
        assertFalse("失败态不妨碍待处理那一栏", todoLoadingAtStart(data(reposFailed = true)))
        assertFalse("三路没取到不妨碍常用仓库那一栏", reposLoadingAtStart(data(unread = null, review = null, assigned = null)))
    }

    @Test
    fun `只认最后一次写的那个键`() {
        val starred = data()
        val pinned = data(reposFailed = true)
        HomeSnapshot.write("acct|starred", starred)
        assertEquals(starred, HomeSnapshot.read("acct|starred"))
        assertNull("换了账号桶 / 数据源就不命中", HomeSnapshot.read("acct|pinned"))
        HomeSnapshot.write("acct|pinned", pinned)
        assertEquals(pinned, HomeSnapshot.read("acct|pinned"))
        assertNull("只留最后一次：旧键不再命中", HomeSnapshot.read("acct|starred"))
    }

    @Test
    fun `首页接了快照`() {
        val home = source("src/main/java/com/branchbase/ui/home/HomeScreen.kt")
        assertFalse(
            "常用仓库不许再无条件从骨架开始",
            home.contains("var reposLoading by remember { mutableStateOf(true) }"),
        )
        assertFalse(
            "待处理不许再无条件从骨架开始",
            home.contains("var todoLoading by remember { mutableStateOf(true) }"),
        )
        assertTrue(home.contains("val snapshot = remember(snapshotKey) { HomeSnapshot.read(snapshotKey) }"))
        assertTrue(home.contains("mutableStateOf(reposLoadingAtStart(snapshot))"))
        assertTrue(home.contains("mutableStateOf(todoLoadingAtStart(snapshot))"))
        assertTrue("两栏都取完数才写快照", home.contains("if (!reposLoading && !todoLoading) {"))
        assertTrue(
            "重进后这一轮失败不把已有列表打成失败态",
            home.contains("var gotData = repos.isNotEmpty()"),
        )
    }
}
