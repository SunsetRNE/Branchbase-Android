package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 实心悬浮栏（[FloatingBar]）的接线钉子 —— 2026-12-06「底栏全局统一为悬浮形态」这一版的收口。
 *
 * ## 为什么钉在源码上
 *
 * 这一版换掉的是**三处整宽占位栏**（M3 `NavigationBar` / `RepoBottomBar` / 个人页整宽分支），
 * 换来的是一份实心悬浮胶囊 + 一枚「滑过去裹住选中项」的凸起滑块。
 * 它的几个要点都不会编译报错、也不会崩，只会在真机上看出来：
 *
 * - 图标颜色**不参与**选中表达（选中与否都是 `IconPrimary`）—— 有人「顺手」加回 `selectionColor`
 *   或 `Primer.Blue500`，观感就退回「变色 + 滑块」两套语言叠在一起；
 * - 滑块是纯视觉层，**不许接手势** —— 玻璃栏的滑块带 `pointerInput`，那正是它必须始终跟着真实
 *   选中项走的原因；这一版滑块画在图标行**之下**，接了手势就会吃掉点按；
 * - 版式必须与玻璃栏同源（同一个 `AdaptiveLayoutPolicy.metrics`、同一个槽位模型）——
 *   两种材质来回切时栏宽、格宽、图标尺寸不该变；
 * - 阴影只走 `cardShadow`（全仓 `Modifier.shadow(` 归零由 `CardShadowSourceTest` 管，这里再钉一次
 *   是因为滑块这种「浮在栏面上的小卡」最容易被人图省事写成 `shadow(2.dp)`）。
 *
 * 动效时长必须过 `MotionRuntime.duration` —— 关闭档 / 系统「移除动画」时当帧到位。
 */
class FloatingBarWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 去注释后的源码：钉的是「代码里有没有这件事」，注释里写着同样的词不算。 */
    private fun code(path: String): String = source(path)
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .lines()
        .filterNot { it.trimStart().startsWith("//") }
        .joinToString("\n")

    private val barPath = "src/main/java/com/branchbase/ui/navigation/FloatingBar.kt"
    private val mainBarPath = "src/main/java/com/branchbase/ui/navigation/FloatingNavigationBar.kt"
    private val shellPath = "src/main/java/com/branchbase/ui/navigation/NavigationShell.kt"
    private val repoPath = "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt"
    private val profilePath = "src/main/java/com/branchbase/ui/profile/ProfileScreen.kt"

    @Test
    fun `选中态是包裹而不是变色`() {
        val bar = code(barPath)
        assertTrue(
            "滑块必须是凸起的白色胶囊（深色下换成更亮的中性面）—— " +
                "浅色板里 canvas 与 canvasSubtle 同为纯白，白滑块压在白栏上只剩阴影可读",
            bar.contains("Primer.BackgroundPrimary") && bar.contains("Primer.Gray200") &&
                bar.contains("LocalIsDarkTheme"),
        )
        assertTrue(
            "滑块必须带 cardShadow（凸起的那一半是阴影给的）",
            bar.contains("cardShadow(CardShadowLevel.Subtle"),
        )
        assertTrue(
            "栏面必须用中性填充（Primer.Gray150），给白滑块一个可读的底",
            bar.contains("Primer.Gray150"),
        )
        assertFalse(
            "图标颜色不许再参与选中表达（selectionColor / Blue500 都不许出现在实心栏里）—— " +
                "选中与否都是 IconPrimary，切换由滑块的位移表达",
            bar.contains("selectionColor(") || bar.contains("Primer.Blue500"),
        )
        assertTrue(
            "图标仍取 IconPrimary（两种状态同一个颜色）",
            bar.contains("tint = Primer.IconPrimary"),
        )
    }

    @Test
    fun `滑块位置与显隐走 MotionRuntime 且不接手势`() {
        val bar = code(barPath)
        assertTrue(
            "滑块位移与显隐的时长必须由 MotionRuntime.duration 换算（关闭 0ms / 系统缩放按比例）",
            Regex("""MotionRuntime\.duration\(""").findAll(bar).count() >= 2,
        )
        assertTrue(
            "动画值必须在 graphicsLayer {} 里读（只在绘制期消费，不触发每帧重组）",
            bar.contains("slot.value") && bar.contains("pillAlpha.value"),
        )
        assertFalse(
            "滑块不许接手势（pointerInput）—— 它画在图标行之下，接了就会吃掉那一格的点按",
            bar.contains("pointerInput"),
        )
        assertTrue(
            "无选中（-1）时滑块淡出、不压任何一格：与玻璃栏「无选中时不画滑块」同一条语义",
            bar.contains("if (selectedSlot >= 0) 1f else 0f"),
        )
        assertFalse(
            "选中槽位不许 coerceAtLeast(0)：-1 = 一个都没选中",
            bar.contains("indexOfFirst { it.selected }.coerceAtLeast(0)"),
        )
    }

    @Test
    fun `版式与玻璃栏同源`() {
        val bar = code(barPath)
        assertTrue(
            "栏宽 / 格宽 / 图标尺寸必须来自 AdaptiveLayoutPolicy.metrics（与玻璃栏同一个引擎）",
            bar.contains("AdaptiveLayoutPolicy.metrics(") &&
                bar.contains("maxCellWidth = maxCellWidth ?: navPlan.maxCellWidth"),
        )
        assertTrue(
            "槽位数就是导航项数（末尾的手柄已随「更多」面板移除）",
            bar.contains("val cellCount = items.size.coerceAtLeast(1)"),
        )
        assertTrue(
            "选中槽位必须走共用的 selectedBarSlot / sliderSlotOf",
            bar.contains("selectedBarSlot(items)") && bar.contains("sliderSlotOf(selectedSlot)"),
        )
        assertTrue(
            "角标与玻璃栏共用同一个 CountBadge（两种材质都必须显示未读数）",
            bar.contains("CountBadge(item.badgeCount"),
        )
        assertFalse(
            "实心栏不许用 Modifier.shadow( —— 阴影只走 cardShadow 的档位",
            bar.contains("Modifier.shadow("),
        )
    }

    @Test
    fun `三处底栏都接了实心悬浮栏且壳子没有第二种形态`() {
        assertTrue(
            "主界面必须用共用的薄包装 FloatingNavigationBar(",
            code("src/main/java/com/branchbase/ui/main/MainScreen.kt").contains("FloatingNavigationBar("),
        )
        listOf("仓库页" to repoPath, "个人页" to profilePath).forEach { (name, path) ->
            assertTrue(
                "$name：实心栏必须用共用的 FloatingBar( —— 滑块、阴影、图标色只有一份真源",
                code(path).contains("FloatingBar("),
            )
        }

        assertTrue(
            "仓库页底栏要传 56dp 的单格上限（两种材质都传），否则压缩间距只对实心栏生效",
            code(repoPath).contains("FloatingBar(items = items, maxCellWidth = RepoBarCellWidth)") &&
                code(repoPath).contains("GlassBar(items = items, maxCellWidth = RepoBarCellWidth)"),
        )

        val shell = code(shellPath)
        assertFalse(
            "壳子不许再长出 floating 参数：底栏全局统一为悬浮形态，两种材质只在栏的实现里分叉",
            shell.contains("floating: Boolean"),
        )
        assertFalse(
            "壳子的占位分支（Column：内容区 + 栏各占一行）应当已经删掉",
            shell.contains("Column("),
        )
        assertTrue(
            "悬浮槽位仍是唯一一处补手势条内边距的地方",
            shell.contains(".navigationBarsPadding()"),
        )
    }
}
