package com.branchbase.ui.auth

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 冷启动 C / D + 搜索预填的源码级钉子。
 *
 * 三条都是「首帧那一下」的缺陷，Compose 运行时在 JVM 单测里没有，按仓库既有套路钉源码：
 *
 * 1. **冷启动欢迎页 → 主界面瞬切**：那一跳不是用户导航，播「新页从右滑入」会让整屏横移
 *    （2026-12-05 录屏 228–230 帧，114px × 3 帧），还会卡在首帧取数半途。
 * 2. **首页首帧不写假空态**：取数完成前显示骨架，不能拿 `isEmpty()` 当结论
 *    （录屏 228–237 帧的「暂无星标仓库 / 暂无最近活动」）。
 * 3. **搜索预填**：`SearchScreen` 接受 query / type，首页「待我审查 / 分配给我」带着词进去。
 */
class ColdStartSwitchTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun `冷启动欢迎页到主界面瞬切`() {
        val switcher = source("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertTrue("PageSwitcher 必须支持「这一跳瞬切」", switcher.contains("jumpWhen"))
        assertTrue(
            "瞬切必须与「动效关闭」同一条分支（都不播动画、不留退场格）",
            source("src/main/java/com/branchbase/ui/navigation/PageBackCache.kt")
                .contains("animates = MotionRuntime.animates && jumpWhen?.invoke(cells.top, state) != true"),
        )

        val flow = source("src/main/java/com/branchbase/ui/auth/LoginFlow.kt")
        assertTrue(
            "冷启动判定必须由 LoginFlow 认领（WelcomeScreen 不再自己 claim，否则两处各认一次）",
            flow.contains("val coldStart = remember { BrandSession.claimColdStart() }"),
        )
        assertTrue(
            "只有冷启动首次 Idle → LoggedIn 瞬切；之后登出→登录仍播动效",
            flow.contains("from is LoginState.Idle && to is LoginState.LoggedIn"),
        )

        val welcome = source("src/main/java/com/branchbase/ui/auth/WelcomeScreen.kt")
        assertTrue("冷启动判定改为传参（LoginFlow 认领）", welcome.contains("coldStart: Boolean = true"))
    }

    @Test
    fun `首页首轮取数不写空态`() {
        val home = source("src/main/java/com/branchbase/ui/home/HomeScreen.kt")
        assertTrue("常用仓库要有首轮加载标记", home.contains("reposLoading"))
        assertTrue(
            "加载中必须走骨架而不是空态分支（否则首帧先断言「暂无…」）",
            home.contains("homeListStateOf(reposLoading, reposFailed"),
        )
        assertTrue("骨架组件必须存在", home.contains("HomeListSkeleton"))
        assertTrue(
            "失败态必须存在（476 起失败不再落「暂无…」）",
            home.contains("HomeListState.Failed") && home.contains("HomeListFailRow"),
        )
        assertFalse(
            "最近活动段已删（477 首页重设计）：不许再回来",
            home.contains("loadEvents(") || home.contains("state_no_recent_activity"),
        )
    }

    @Test
    fun `搜索页接受预填并带类型`() {
        val search = source("src/main/java/com/branchbase/ui/search/SearchScreen.kt")
        assertTrue("SearchScreen 要有 initialQuery 参数", search.contains("initialQuery: String? = null"))
        assertTrue("SearchScreen 要有 initialType 参数", search.contains("initialType: SearchType? = null"))
        assertTrue(
            "预填进来要写进 ViewModel 状态并走正常搜索（缓存命中就直出）",
            search.contains("LaunchedEffect(initialQuery, initialType)"),
        )
        val prefill = search
            .substringAfter("LaunchedEffect(initialQuery, initialType)")
            .substringBefore("doSearch(forceRefresh = false)")
        assertFalse(
            "预填不能落盘成用户的默认矩阵（预填是这一次导航的意图）",
            prefill.contains("persistOptions()"),
        )
        assertTrue(
            "新开的一页要清掉上一次的会话（首页搜索条 = 空搜索页）",
            search.contains("vm.startNewSession(optionStore.load())"),
        )

        val main = source("src/main/java/com/branchbase/ui/main/MainScreen.kt")
        assertTrue("路由要把预填传给搜索页", main.contains("initialQuery = searchQuery"))
        assertTrue(
            "两个入口都要标记「新开的一页」，搜索页处理完收回",
            main.contains("freshEntry = searchFresh") && main.contains("onFreshEntryHandled = { searchFresh = false }"),
        )
        // 「待我审查 / 分配给我」带什么词与类型，改由 HomeSearchEntryTest 按生效查询串钉（行为钉子）。
    }
}
