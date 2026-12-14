package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * **浮层层级与让位值**的源码级钉子（issue #3 P1-2 / P1-4 / P1-5）。
 *
 * 与本包其它源码级测试同一套路：这些问题的共同表现是「真机上看一眼才知道」——
 * 横幅被页内容盖住、传统底栏多一圈留白、贴底抽屉被玻璃栏压住 —— 而在 JVM 单测里
 * 既没有 Compose 运行时、也没有屏幕像素。所以钉**结构**：谁画在谁上面、谁读哪个值、
 * 哪份留白只属于悬浮形态。
 *
 * 三条契约（改之前先读）：
 * 1. **横幅是内容区的上一层，不是浮窗**。它必须和页内容分属不同的布局行；同级兄弟时
 *    `fillMaxSize()` 的页会把先画的横幅整条盖住（P1-2 的原形状）。用 `zIndex` 抬成浮窗
 *    则违反「横幅是状态，不遮内容」这条。
 * 2. **悬浮槽位的 12dp / 8dp 只属于悬浮形态**。占位形态的栏是不透明整宽条，再套一层
 *    就是「比设计多一圈留白」（P1-4）；2026-12-06 起占位形态整体删掉，这条由
 *    「没有第二个形态」保证。系统手势条内边距仍只承担一次（悬浮槽位那一处）。
 * 3. **页面贴底件一律读 `LocalFloatingBarReservedHeight`**（415 起是动态 local），
 *    不许再按「悬浮 / 占位」写死 dp —— 写死的那份与实测差一截（72dp vs ≈88dp，P1-5）。
 */
class FloatingLayeringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /**
     * 去注释后的源码：这些断言钉的是「代码里有没有这件事」，注释里写着同样的词不算。
     *
     * 直接把整段 KDoc 留下会制造假红（例如 `NavigationShell` 的文件头里就写着
     * `navigationBarsPadding()` 的约定），所以扫之前先剥掉 `//` 与块注释。
     */
    private fun code(path: String): String = source(path)
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .lines()
        .filterNot { it.trimStart().startsWith("//") }
        .joinToString("\n")

    private val shellPath = "src/main/java/com/branchbase/ui/navigation/NavigationShell.kt"
    private val repoPath = "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt"
    private val notifPanelPath = "../messages/src/main/java/com/branchbase/messages/ui/NotificationPanel.kt"
    private val notifScreenPath = "../messages/src/main/java/com/branchbase/messages/ui/NotificationScreen.kt"

    @Test
    fun `悬浮槽位留白只属于悬浮形态`() {
        val shell = code(shellPath)
        val floatingAt = shell.indexOf("private fun FloatingNavigationShell(")
        assertTrue("找不到 FloatingNavigationShell", floatingAt > 0)
        val publicShell = shell.substring(0, floatingAt)
        val floating = shell.substring(floatingAt)

        // 2026-12-06 起只有悬浮形态：外层 `NavigationShell` 只做「可见性合成 + 转交」，
        // 槽位的 12dp / 8dp 与系统手势条内边距都只允许出现在悬浮分支里（P1-4 的那条约定
        // 现在由「没有第二个形态」保证，而不是由「占位分支别多套一圈」保证）。
        assertEquals(
            "栏槽位又出现了第二处悬浮留白：12dp 只属于悬浮胶囊",
            1,
            Regex("horizontal = FloatingSlotHorizontal").findAll(shell).count(),
        )
        assertTrue(
            "那唯一的一处必须在悬浮分支里",
            floating.contains("horizontal = FloatingSlotHorizontal") &&
                !publicShell.contains("horizontal = FloatingSlotHorizontal"),
        )
        assertFalse(
            "外层壳子不许再用悬浮槽位的纵向留白（8dp）—— 留白跟着槽位走，不跟着入口走",
            publicShell.contains("vertical = FloatingSlotVertical"),
        )
        assertFalse(
            "外层壳子不许替栏补 navigationBarsPadding —— 那一处只在悬浮分支的槽位上，栏自己不再取",
            publicShell.contains("navigationBarsPadding()"),
        )
        assertFalse(
            "外层壳子不许再长出 floating 参数：底栏全局统一为悬浮形态，两种材质只在栏的实现里分叉",
            publicShell.contains("floating: Boolean"),
        )
    }

    @Test
    fun `侧栏提示条与消息页贴底件读同一个让位值`() {
        // 贴底抽屉（GitWorkbenchSheet）已删除：它那份 `barReserved` / `NonFloatingSheetGap`
        // 随载体一起退场（侧栏在根层，让位由容器读同一个 `LocalFloatingBarReservedHeight`）。
        // 留在根层的 Git 覆盖物是**提示条**（无写权限提示 / 推拉结果），它不许写死 dp。
        // 556：提示条从 `GitRailContribution.kt` 搬到 `GitRailOverlays.kt`（由根层宿主自己调）。
        // 559：改由宿主经容器的 `hostOverlay` 槽调用 —— 让位值由容器量好（`geometry.bottomInset`）交给它，
        // 它不再自己读 local；读的还是同一个值（宿主把它作为 `bottomReserved` 传给容器）。
        val rail = code("src/main/java/com/branchbase/ui/repository/GitRailOverlays.kt")
        assertTrue(
            "提示条必须走容器量好的让位线（与侧栏 / 组件页同一条）",
            rail.contains("RailHintCard(") && rail.contains("geometry = geometry,"),
        )
        assertFalse(
            "提示条不再自己读让位 local（容器量好交给它）",
            rail.contains("LocalFloatingBarReservedHeight.current"),
        )
        assertFalse(
            "不许写死让位高度",
            rail.contains("padding(bottom = 80.dp)") || rail.contains("padding(bottom = 72.dp)"),
        )
        val railHost = code("src/main/java/com/branchbase/ui/rail/SideRailHost.kt")
        assertTrue(
            "宿主把壳子实测的让位高度交给容器",
            railHost.contains("bottomReserved = LocalFloatingBarReservedHeight.current"),
        )
        assertTrue(
            "Git 覆盖物经 hostOverlay 槽画在正文之上（槽在容器根 Box 的最后组合）",
            railHost.contains("hostOverlay = { geometry -> GitRailOverlays(gitRailHost, geometry) },"),
        )
        assertFalse(
            "覆盖物不许再在正文之前组合（那样会被正文的不透明底色盖住）",
            Regex("""(?m)^\s*GitRailOverlays\(gitRailHost\)\s*$""").containsMatchIn(railHost),
        )
        val repo = code(repoPath)
        assertFalse(
            "贴底抽屉已删除：仓库页不再持有它那份让位值",
            repo.contains("val barReserved = LocalFloatingBarReservedHeight.current") ||
                repo.contains("NonFloatingSheetGap"),
        )

        // M6：消息页搬进模块，让位高度由壳薄封装经参数传进去（页面仍按它让位）。
        val notif = code(notifScreenPath)
        assertTrue(
            "消息页多选条 / 撤销条仍按同一个值让位（与侧栏同一条契约）",
            notif.contains("padding(bottom = barReserved)") &&
                code("src/main/java/com/branchbase/ui/notification/NotificationScreenShell.kt").contains("barReserved = LocalFloatingBarReservedHeight.current"),
        )
    }

    @Test
    fun `多选条不再重复计数`() {
        val panel = code(notifPanelPath)
        val bar = panel.substringAfter("fun NotifSelectionBar(", missingDelimiterValue = "")
        assertTrue("找不到 NotifSelectionBar", bar.isNotEmpty())

        assertFalse(
            "底部多选条不再渲染「已选 N / 共 M」：360dp 上它只剩 54dp（360 − 16 − 5×58），" +
                "而顶部多选栏已经用 label_selected + suffix_of_total 各显示一个数（P1-5）",
            bar.contains("label_selected_of_visible"),
        )
        assertTrue(
            "动作仍靠右（剩余宽度由 weight 吸收）、仍是 5 枚",
            bar.contains("Spacer(Modifier.weight(1f))") &&
                Regex("SelectionAction\\(BranchbaseIcons").findAll(bar).count() == 5,
        )
        assertTrue(
            "顶部多选栏必须还在显示两个数 —— 底部那条去掉的前提就是「信息没丢」",
            panel.contains("notifText(NotifOwnedKey.LABEL_SELECTED, selectedCount)") &&
                panel.contains("notifText(NotifOwnedKey.SUFFIX_OF_TOTAL, visibleCount)"),
        )
        assertTrue(
            "顶部多选栏仍接收选中数 / 可见数",
            code(notifScreenPath).contains("NotifSelectionTopBar(") &&
                code(notifScreenPath).contains("visibleCount = visibleIds.size"),
        )
    }

    @Test
    fun `凭据横幅在内容区的上一层`() {
        val repo = code(repoPath)
        val tabRouteAt = repo.indexOf("RepoRoute.Tab ->")
        assertTrue("找不到仓库 Tab 骨架", tabRouteAt > 0)

        val bannerAt = repo.indexOf("RepoCredentialBanner(", tabRouteAt)
        assertTrue("找不到 RepoCredentialBanner 调用点", bannerAt > tabRouteAt)
        val contentBoxAt = repo.indexOf("Box(Modifier.weight(1f).fillMaxWidth()) {", bannerAt)
        assertTrue("找不到内容区的 Box", contentBoxAt > bannerAt)
        val switcherAt = repo.indexOf("TabSwitcher(", contentBoxAt)
        assertTrue("找不到仓库页的 TabSwitcher", switcherAt > contentBoxAt)

        assertTrue(
            "横幅必须在内容区那一层**之前**出现（Column 的直接子项）—— 与页内容同级时会被 fillMaxSize 的页盖住",
            bannerAt < contentBoxAt && contentBoxAt < switcherAt,
        )
        assertFalse(
            "不许用 zIndex 把横幅抬成浮窗（横幅是状态，不该遮住页内容）",
            repo.substring(tabRouteAt, contentBoxAt).contains("zIndex"),
        )
        assertTrue(
            "横幅仍由「有独立凭据」这一个条件门控（不要顺手改成常显）",
            repo.substring(bannerAt - 200, bannerAt).contains("if (activeToken != null)"),
        )
    }
}
