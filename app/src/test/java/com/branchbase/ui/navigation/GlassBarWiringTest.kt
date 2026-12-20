package com.branchbase.ui.navigation

import com.branchbase.uikit.countBadgeLabel
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.R
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 玻璃底栏三件事的钉子（issue #3 P0-1 / P0-2 / P1-1）。
 *
 * ## 为什么一半是纯函数、一半是源码扫描
 *
 * 这三条的**表现**全在真机上（点不回第一个 Tab、开了玻璃栏看不到未读），
 * JVM 单测里没有 Compose 运行时也没有手势。所以能提成纯函数的提出来钉死
 * （「哪一格选中」「滑块停哪」「角标写几」），剩下的接线用源码扫描钉住
 * （与 `GitWorkbenchWiringTest` / `LogAnchorsTest` 同一手法）—— 它们要挡的是
 * 「有人图省事又写回 `coerceAtLeast(0)`」「录制层又接上了点击」这种**静默回退**。
 */
class GlassBarWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private fun item(selected: Boolean) = GlassBarItem(
        icon = BranchbaseIcons.Filled.Home,
        labelRes = R.string.nav_home,
        selected = selected,
        onClick = {},
    )

    // ── ① 选中槽位：-1 是语义，不是 0 ───────────────────────────────────────────

    @Test
    fun `一个都没选中时槽位是 -1 而不是 0`() {
        // 一个都没选中时不许假装选中第 0 格：
        // 滑块会停在 0 号格上，把那一格的点按吃掉（「点不回概览」）
        assertEquals(-1, selectedBarSlot(listOf(item(false), item(false), item(false))))
        assertEquals(-1, selectedBarSlot(emptyList()))
    }

    @Test
    fun `选中项按真实下标给槽位`() {
        assertEquals(0, selectedBarSlot(listOf(item(true), item(false))))
        assertEquals(1, selectedBarSlot(listOf(item(false), item(true))))
        assertEquals(2, selectedBarSlot(listOf(item(false), item(false), item(true))))
    }

    @Test
    fun `滑块位置在无选中时退到 0（但不能据此判定选中）`() {
        // 滑块必须待在轨道里（DampedDragAnimation 从 -1 开始会画到栏外），
        // 但「画不画」由 selectedSlot >= 0 决定 —— 两条各管一件事
        assertEquals(0, sliderSlotOf(-1))
        assertEquals(0, sliderSlotOf(0))
        assertEquals(3, sliderSlotOf(3))
    }

    // ── ② 源码级接线 ────────────────────────────────────────────────────────────

    @Test
    fun `玻璃栏不许把选中槽位 coerce 成 0`() {
        val text = source("src/main/java/com/branchbase/ui/navigation/GlassBar.kt")
        assertTrue("必须走 selectedBarSlot()", text.contains("selectedBarSlot(items)"))
        assertTrue("滑块位置必须走 sliderSlotOf()", text.contains("sliderSlotOf(selectedSlot)"))
        assertFalse(
            "选中槽位不许再 coerceAtLeast(0)：-1 = 一个都没选中，coerce 掉就会吃掉第 0 格的点按",
            text.contains("indexOfFirst { it.selected }.coerceAtLeast(0)"),
        )
        assertTrue(
            "无选中时不画滑块（滑块带着 pointerInput，压在选中格上就吃掉那一格）",
            text.contains("selectedSlot >= 0"),
        )
    }

    @Test
    fun `录制层声明自己是录制层且不接点击`() {
        val glass = source("src/main/java/com/branchbase/ui/navigation/GlassBar.kt")
        assertTrue(
            "录制层必须下发 LocalIsBackdropCapture = true（Popup / 点击据此降级成纯像素）",
            glass.contains("LocalIsBackdropCapture provides true"),
        )
        // 单元格：录制层走「无 clickable」的那一支
        val cell = glass.substringAfter("private fun RowScope.GlassBarCell")
        assertTrue("单元格要读 capture", cell.contains("LocalIsBackdropCapture.current"))
        assertTrue(
            "录制层不许挂 clickable（它画在可见层之上，会把点击全吞掉）",
            cell.contains("if (capture)") && cell.contains("Modifier.clickable("),
        )
    }

    @Test
    fun `两种底栏都显示未读角标`() {
        val nav = source("src/main/java/com/branchbase/ui/main/MainScreen.kt")
        val wired = Regex("""badgeCounts = mapOf\(NavDestination\.Notifications to notifUnread\)""")
        assertEquals(
            "玻璃栏与实心悬浮栏都要拿到未读数（issue #3 P1-1：开玻璃栏就看不到角标）",
            2,
            wired.findAll(nav).count(),
        )
        val glassNav = source("src/main/java/com/branchbase/ui/navigation/GlassNavigationBar.kt")
        assertTrue("GlassBarItem 必须带 badgeCount", glassNav.contains("badgeCount = badgeCounts[dest] ?: 0"))
        val glass = source("src/main/java/com/branchbase/ui/navigation/GlassBar.kt")
        assertTrue("玻璃栏单元格要画 CountBadge", glass.contains("CountBadge(item.badgeCount"))
        assertTrue(
            "角标只在可见层画（录制层会被整片染色）",
            glass.substringBefore("CountBadge(item.badgeCount").takeLast(120).contains("!capture"),
        )
    }

    @Test
    fun `角标数字 99 以上收成 99+`() {
        // 规则本身收在 :ui-kit 的 `RoundCountBadge.kt`（消息页标题徽标与图标角标共用同一份），
        // 这里仍然钉行为：底栏角标与那两处必须写出同一个字。
        assertEquals("1", countBadgeLabel(1))
        assertEquals("12", countBadgeLabel(12))
        assertEquals("99", countBadgeLabel(99))
        assertEquals("99+", countBadgeLabel(100))
        assertEquals("99+", countBadgeLabel(1234))
    }

    // ── ③ 仓库设置 / PR 行为流程是独立全屏页（695） ───────────────────────────────

    @Test
    fun `仓库设置与 PR 行为流程不再嵌在仓库页里`() {
        val host = source("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        val list = source("src/main/java/com/branchbase/ui/repository/RepositoryListScreens.kt")
        val more = source("src/main/java/com/branchbase/ui/repository/RepositoryMoreContent.kt")
        val collab = source("src/main/java/com/branchbase/ui/decision/CollabScreens.kt")
        val shell = source("src/main/java/com/branchbase/ui/decision/DecisionComponents.kt")
        assertTrue(
            "二级入口列表（仓库设置 / 开 PR 一条龙）已砍掉：设置直接进仓库设置页",
            !list.contains("fun RepositorySettingsContent("),
        )
        assertTrue(
            "「更多」列表里有「PR 行为流程」这一行，入口只报名字与另造的图标",
            more.contains("R.string.nav_pr_flow") && more.contains("CustomIcons.PrFlow"),
        )
        assertTrue(
            "两个页面各有一条全屏路由（底栏只在 Tab 骨架显示）",
            host.contains("data object RepoSettings : RepoRoute") &&
                host.contains("data object PrFlow : RepoRoute") &&
                host.contains("data object PrFlowWizard : RepoRoute"),
        )
        assertTrue(
            "三步向导是功能面板里那个功能的交互：盖在面板之上（depth 2）",
            host.contains("if (showPrFlow) {") &&
                host.contains("prFlowWizardOpen -> RepoRoute.PrFlowWizard") &&
                host.contains("prFlowPage != null -> RepoRoute.PrFlowPage(prFlowPage!!)"),
        )
        assertTrue(
            "两页不再走嵌入形态，也不往宿主冒泡结果",
            !collab.contains("embedded") && !collab.contains("onFeedback"),
        )
        assertTrue(
            "壳子的嵌入分支已删除（没有调用点留着）",
            !shell.contains("embedded"),
        )
        // 向导每一步的内容落在 TabSwitcher 保活层的 Box 里：几块要自己排成纵向，否则叠在一起
        // （695 的真机截图：说明文字、区块头与表单卡全压在顶部）。加一步就要多包一个 Column。
        assertEquals(
            "三步各包一个 Column",
            3,
            Regex("""Column\(Modifier\.fillMaxWidth\(\)\) \{""").findAll(collab).count(),
        )
    }

    // ── ④ PR 行为流程的兜底冗余：七个功能平铺，六个独立入口（697） ───────────────────

    @Test
    fun `PR 行为流程的每个环节都有独立入口`() {
        val host = source("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        val pages = source("src/main/java/com/branchbase/ui/decision/PrFlowPages.kt")
        assertTrue(
            "面板上七行功能：一条龙 + 六个独立功能",
            Regex("""(?m)^\s+PrFlowFunctionRow\(""").findAll(pages).count() == 7,
        )
        assertTrue(
            "六个功能各有一页（向导仍是主路径，单独一条路由）",
            listOf("fun PrDraftsScreen(", "fun PrNewBranchScreen(", "fun PrCommitToBranchScreen(", "fun PrOpenPrScreen(", "fun PrPullsScreen(")
                .all { pages.contains(it) } &&
                host.contains("PrFlowFunction.DRAFTS -> PrDraftsScreen(") &&
                host.contains("PrFlowFunction.NEW_BRANCH -> PrNewBranchScreen(") &&
                host.contains("PrFlowFunction.COMMIT -> PrCommitToBranchScreen(") &&
                host.contains("PrFlowFunction.COMPARE -> BranchCompareScreen(") &&
                host.contains("PrFlowFunction.OPEN_PR -> PrOpenPrScreen(") &&
                host.contains("PrFlowFunction.PULLS -> PrPullsScreen("),
        )
        assertTrue(
            "独立功能从面板再进一层，返回回到面板",
            host.contains("data class PrFlowPage(val target: PrFlowFunction) : RepoRoute") &&
                host.contains("is RepoRoute.PrFlowPage -> prFlowPage = null"),
        )
        // 草稿箱点开文件、PR 列表点开 PR 都要盖在 PR 行为流程之上：文件页 / 文件列表 / PR 详情的路由条件
        // 必须排在 showPrFlow 前面，否则点了没反应（返回时还会直接跳回「更多」）
        // 路由是「一层层条件谁先成立谁赢」（`layers`）：层序就是返回落点的次序
        val layers = host.substringAfter("val layers: List<RepoRoute?> = listOf(").substringBefore("val route: RepoRoute = layeredRoute")
        val routeOrder = listOf("filePage?.let { RepoRoute.File(it) }", "RepoRoute.Code.takeIf { showCodePage }", "pullPage?.let { RepoRoute.Pull(it) }", "if (showPrFlow) {")
        val positions = routeOrder.map { layers.indexOf(it) }
        assertTrue("四个路由层的先后不对：$positions", positions.all { it >= 0 } && positions == positions.sorted())
        // 向导第②步成功后把分支名交给宿主：分支对比默认拿它当对比分支
        assertTrue(
            "向导与宿主之间有 onBranchCommitted 这条线",
            host.contains("onBranchCommitted = { prFlowLastBranch = it }"),
        )
    }

    @Test
    fun `提交到已有分支成功后也清草稿`() {
        val pages = source("src/main/java/com/branchbase/ui/decision/PrFlowPages.kt")
        val body = pages.substringAfter("fun PrCommitToBranchScreen(").substringBefore("fun PrOpenPrScreen(")
        assertTrue(
            "「提交到已有分支」提交成功后要清草稿（699，与向导 698 同一套）",
            body.contains("clearCommittedDrafts(draftRootOf(context, owner, repo)"),
        )
    }

    @Test
    fun `badgeCountDoesNotAffectSelection`() {
        // 角标是叠加层，不参与槽位判定：带 badgeCount 的项「没选中」时仍然是 -1
        val items = listOf(
            GlassBarItem(BranchbaseIcons.Filled.Home, R.string.nav_home, false, {}),
            GlassBarItem(BranchbaseIcons.Filled.Notifications, R.string.nav_messages, false, {}, badgeCount = 3),
        )
        assertEquals(-1, selectedBarSlot(items))
    }
}
