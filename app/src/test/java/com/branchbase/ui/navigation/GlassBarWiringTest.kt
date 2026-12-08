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
 * 这三条的**表现**全在真机上（点不回第一个 Tab、⋮ 菜单点了没反应、开了玻璃栏看不到未读），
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
        // 仓库页的 ⋮ 子页（设置/PR/提交）不属于底栏任何一格 —— 这时不许假装选中第 0 格：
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
    fun `More 手柄在录制层只画像素不建 Popup`() {
        val text = source("src/main/java/com/branchbase/ui/navigation/MoreBubble.kt")
        val captureAt = text.indexOf("if (LocalIsBackdropCapture.current)")
        val stateAt = text.indexOf("val popupState = remember")
        assertTrue("MoreBubbleHandle 必须识别录制层", captureAt >= 0)
        assertTrue("状态（含 Popup）必须在录制层分支之后才创建", stateAt > captureAt)
        // 录制层那一支里不许出现 Popup —— 判据就是「两个位置之间没有 Popup(」
        assertFalse(
            "录制层分支里出现了 Popup：那正是「两个 focusable 窗口」的来源",
            text.substring(captureAt, stateAt).contains("Popup("),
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

    // ── ③ 决策页嵌入形态（P0-7b） ───────────────────────────────────────────────

    @Test
    fun `仓库设置不再套第二个顶栏`() {
        val host = source("src/main/java/com/branchbase/ui/repository/RepositoryListScreens.kt")
        assertTrue(
            "仓库设置 / PR 一条龙必须按嵌入形态打开（否则双顶栏 + 玻璃栏盖住确认键）",
            Regex("""RepoSettingScreen\(""").findAll(host).count() == 1 &&
                host.contains("embedded = true"),
        )
        assertTrue(
            "设置 Tab 的系统返回键要先回入口列表，不能直接踢掉整个仓库",
            host.contains("PageBackHandler(subPage != 0) { subPage = 0 }"),
        )
        val shell = source("src/main/java/com/branchbase/ui/decision/DecisionComponents.kt")
        assertTrue("壳子要支持嵌入形态", shell.contains("embedded: Boolean = false"))
        assertTrue(
            "嵌入形态的按钮区必须让开悬浮底栏（否则确认键点不到）",
            shell.contains("padding(bottom = LocalFloatingBarReservedHeight.current)"),
        )
        // 嵌入分支里不许再补 inset：宿主（仓库页）已经补过，再补就是双份留白
        val embeddedBranch = shell.substringAfter("if (embedded) {").substringBefore("return")
        assertTrue(
            "嵌入形态不许再补状态栏内边距（宿主已经补过）",
            !embeddedBranch.contains("statusBarsPadding()"),
        )
        assertTrue(
            "嵌入形态不许再补手势条内边距（宿主已经补过）",
            !embeddedBranch.contains("navigationBarsPadding()"),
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
