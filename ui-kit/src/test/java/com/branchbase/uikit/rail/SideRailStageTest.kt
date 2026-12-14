package com.branchbase.uikit.rail

import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 侧栏状态机的**纯函数**钉子（`RailStage.kt` 只 import 布局方向枚举，JVM 单测不需要 Compose 运行时）。
 *
 * 钉住的是四件事：
 * 1. 层级与返回顺序（子页 → 组件页 → 侧栏收起 → 页面返回）；
 * 2. **每一条**外部关闭路径都把选中态清掉（选中态是派生值，不可能说谎）；
 * 3. 子页打开时父组件保持选中；两个宿主**共用一套**选中态（同一时刻只开一个组件页）；
 * 4. 声明变化只清自己那一枚，不误清另一个宿主开着的组件页。
 */
class SideRailStageTest {

    // ── 层级 ──

    @Test
    fun `层级四档`() {
        assertEquals(0, railDepth(RailStage.Collapsed))
        assertEquals(1, railDepth(RailStage.Expanded))
        assertEquals(2, railDepth(RailStage.Sheet("data")))
        assertEquals(3, railDepth(RailStage.SubSheet("data", "detail")))
    }

    // ── 返回：逐层退 ──

    @Test
    fun `返回逐层退_收起态原地不动`() {
        assertEquals(RailStage.Sheet("data"), railBack(RailStage.SubSheet("data", "detail")))
        assertEquals(RailStage.Expanded, railBack(RailStage.Sheet("data")))
        assertEquals(RailStage.Collapsed, railBack(RailStage.Expanded))
        assertEquals("收起态按返回不该把侧栏弹开", RailStage.Collapsed, railBack(RailStage.Collapsed))
    }

    @Test
    fun `点握柄_收起态展开_其余逐档退`() {
        // 484：握柄不再是「一次收起到底」的销毁键（那一枚重复的叉也删了）
        assertEquals(RailStage.Expanded, railHandleTap(RailStage.Collapsed))
        assertEquals(RailStage.Collapsed, railHandleTap(RailStage.Expanded))
        assertEquals(RailStage.Expanded, railHandleTap(RailStage.Sheet("data")))
        assertEquals(RailStage.Sheet("data"), railHandleTap(RailStage.SubSheet("data", "detail")))
    }

    // ── 选中态：派生值，每一条外部关闭路径都清掉 ──

    @Test
    fun `每一条外部关闭路径都清掉选中态`() {
        val sheet = RailStage.Sheet("data")
        val sub = RailStage.SubSheet("data", "detail")
        // 点遮罩 / 收起侧栏 / 页面切换（宿主统一走 railCloseSheet）
        assertNull(selectedComponentOf(railCloseSheet(sheet)))
        assertNull(selectedComponentOf(railCloseSheet(sub)))
        // 握柄逐档退：组件页点一下回到展开（清选中）；子页点一下回到组件页（父组件保持选中），再点一下才清
        assertNull(selectedComponentOf(railHandleTap(sheet)))
        assertEquals("data", selectedComponentOf(railHandleTap(sub)))
        assertNull(selectedComponentOf(railHandleTap(railHandleTap(sub))))
        // 返回键逐层退到底
        assertNull(selectedComponentOf(railBack(railBack(railBack(sub)))))
        // 条件件消失
        assertNull(selectedComponentOf(railAfterDeclarationChange(sheet, setOf("other"))))
        assertNull(selectedComponentOf(railAfterDeclarationChange(sub, setOf("other"))))
        // 收起态与展开态本来就没有选中态
        assertNull(selectedComponentOf(RailStage.Collapsed))
        assertNull(selectedComponentOf(RailStage.Expanded))
    }

    @Test
    fun `外部关闭只关组件页_不动侧栏本体`() {
        assertEquals(RailStage.Expanded, railCloseSheet(RailStage.Sheet("data")))
        assertEquals(RailStage.Expanded, railCloseSheet(RailStage.SubSheet("data", "detail")))
        assertEquals(RailStage.Expanded, railCloseSheet(RailStage.Expanded))
        assertEquals(RailStage.Collapsed, railCloseSheet(RailStage.Collapsed))
    }

    // ── 点组件型按钮 ──

    @Test
    fun `点组件_展开进组件页_再点同一枚收起`() {
        assertEquals(RailStage.Sheet("data"), railSelect(RailStage.Expanded, "data"))
        assertEquals(RailStage.Expanded, railSelect(RailStage.Sheet("data"), "data"))
    }

    @Test
    fun `点另一枚_选中态换过去_同一时刻只开一个组件页`() {
        // 两个宿主共用一套选中态：点翻译的再点 Git 的 → 选中态换到另一枚
        val fromTranslate = railSelect(RailStage.Sheet("translate.data"), "git.graph")
        assertEquals(RailStage.Sheet("git.graph"), fromTranslate)
        assertEquals("git.graph", selectedComponentOf(fromTranslate))
        // 子页里点另一枚同样换过去（不叠两层）
        val fromSub = railSelect(RailStage.SubSheet("translate.data", "detail"), "git.graph")
        assertEquals(RailStage.Sheet("git.graph"), fromSub)
    }

    @Test
    fun `子页里点同一枚_关掉子页回到组件页`() {
        assertEquals(
            RailStage.Sheet("data"),
            railSelect(RailStage.SubSheet("data", "detail"), "data"),
        )
    }

    // ── 子页 ──

    @Test
    fun `子页打开时父组件保持选中`() {
        val sub = railOpenSub(RailStage.Sheet("data"), "detail")
        assertEquals(RailStage.SubSheet("data", "detail"), sub)
        assertEquals("选中的是组件不是页", "data", selectedComponentOf(sub))
        // 子页里换子页，父组件不变
        assertEquals(
            RailStage.SubSheet("data", "other"),
            railOpenSub(sub, "other"),
        )
        // 没有组件页时开不了子页
        assertEquals(RailStage.Expanded, railOpenSub(RailStage.Expanded, "detail"))
        assertEquals(RailStage.Collapsed, railOpenSub(RailStage.Collapsed, "detail"))
    }

    // ── 声明变化：只清自己那一枚 ──

    @Test
    fun `声明变化只清自己那一枚_不误清另一宿主`() {
        val gitOpen = RailStage.Sheet("git.graph")
        // 翻译那部分整体消失，Git 的组件页不受影响
        assertEquals(gitOpen, railAfterDeclarationChange(gitOpen, setOf("git.graph")))
        // Git 的组件不再声明 → 收起（只清它自己）
        assertEquals(RailStage.Expanded, railAfterDeclarationChange(gitOpen, setOf("translate.data")))
        // 子页同理
        val gitSub = RailStage.SubSheet("git.graph", "commit")
        assertEquals(gitSub, railAfterDeclarationChange(gitSub, setOf("git.graph")))
        assertEquals(RailStage.Expanded, railAfterDeclarationChange(gitSub, emptySet()))
        // 展开 / 收起态不受声明变化影响
        assertEquals(RailStage.Expanded, railAfterDeclarationChange(RailStage.Expanded, emptySet()))
        assertEquals(RailStage.Collapsed, railAfterDeclarationChange(RailStage.Collapsed, emptySet()))
    }

    // ── 方向与日志名 ──

    @Test
    fun `方向_进一层前进_退一层返回_同层不位移`() {
        assertEquals(1, railDirection(RailStage.Collapsed, RailStage.Expanded))
        assertEquals(1, railDirection(RailStage.Expanded, RailStage.Sheet("data")))
        assertEquals(1, railDirection(RailStage.Sheet("data"), RailStage.SubSheet("data", "d")))
        assertEquals(-1, railDirection(RailStage.SubSheet("data", "d"), RailStage.Sheet("data")))
        assertEquals(-1, railDirection(RailStage.Expanded, RailStage.Collapsed))
        assertEquals(0, railDirection(RailStage.Sheet("data"), RailStage.Sheet("other")))
    }

    @Test
    fun `日志名稳定_与界面语言无关`() {
        assertEquals("Collapsed", railStageLogName(RailStage.Collapsed))
        assertEquals("Expanded", railStageLogName(RailStage.Expanded))
        assertEquals("Sheet(data)", railStageLogName(RailStage.Sheet("data")))
        assertEquals("SubSheet(data,detail)", railStageLogName(RailStage.SubSheet("data", "detail")))
    }

    // ── 停靠 ──

    @Test
    fun `默认停右_只有停靠边`() {
        // 484：握柄固定在可用区的垂直中线，纵向不再记位置
        assertEquals(RailSide.Right, RailDock().side)
    }

    @Test
    fun `过中线换边_窗口宽度未知时保持原边`() {
        val ltr = LayoutDirection.Ltr
        assertEquals(RailSide.Left, railSideAfterDrag(releaseX = 10f, width = 100f, current = RailSide.Right, layoutDirection = ltr))
        assertEquals(RailSide.Right, railSideAfterDrag(releaseX = 90f, width = 100f, current = RailSide.Left, layoutDirection = ltr))
        assertEquals(RailSide.Right, railSideAfterDrag(releaseX = 50f, width = 100f, current = RailSide.Right, layoutDirection = ltr))
        assertEquals(RailSide.Left, railSideAfterDrag(releaseX = 0f, width = 0f, current = RailSide.Left, layoutDirection = ltr))
    }

    @Test
    fun `RTL 下屏幕左侧是逻辑右`() {
        // 581：RailSide 是逻辑边（Right = 布局的 end 侧）；松手位置是物理像素，RTL 下屏幕左侧算 Right
        val rtl = LayoutDirection.Rtl
        assertEquals(RailSide.Right, railSideAfterDrag(releaseX = 10f, width = 100f, current = RailSide.Left, layoutDirection = rtl))
        assertEquals(RailSide.Left, railSideAfterDrag(releaseX = 90f, width = 100f, current = RailSide.Right, layoutDirection = rtl))
        // 窗口宽度未知时仍是保持原边
        assertEquals(RailSide.Left, railSideAfterDrag(releaseX = 0f, width = 0f, current = RailSide.Left, layoutDirection = rtl))
    }

    // ── 握柄落点（587） ──

    @Test
    fun `握柄命中区_收起态贴屏幕边_展开态贴本体内侧`() {
        // 停右 + LTR：屏宽 1000、本体 52、命中区 48
        val collapsed = railHandleRestX(atPhysicalEnd = true, containerWidthPx = 1000f, railWidthPx = 52f, hitWidthPx = 48f, progress = 0f)
        val expanded = railHandleRestX(atPhysicalEnd = true, containerWidthPx = 1000f, railWidthPx = 52f, hitWidthPx = 48f, progress = 1f)
        assertEquals(952f, collapsed, 0.01f)
        assertEquals(948f, expanded, 0.01f)
        // 展开态命中区整个落在本体那一列里（不盖正文）
        assertTrue(expanded >= 1000f - 52f && expanded + 48f <= 1000f)
        // 停左 + LTR
        assertEquals(0f, railHandleRestX(false, 1000f, 52f, 48f, 0f), 0.01f)
        assertEquals(4f, railHandleRestX(false, 1000f, 52f, 48f, 1f), 0.01f)
        // 中途是线性插值
        assertEquals(950f, railHandleRestX(true, 1000f, 52f, 48f, 0.5f), 0.01f)
    }

    @Test
    fun `握柄胶囊_收起态贴屏幕边_展开态贴本体内侧`() {
        // 停右 + LTR：命中区 48、留白 4、胶囊 6
        assertEquals(38f, railHandlePillX(true, 48f, 4f, 6f, 0f), 0.01f)
        assertEquals(4f, railHandlePillX(true, 48f, 4f, 6f, 1f), 0.01f)
        // 停左 + LTR
        assertEquals(4f, railHandlePillX(false, 48f, 4f, 6f, 0f), 0.01f)
        assertEquals(38f, railHandlePillX(false, 48f, 4f, 6f, 1f), 0.01f)
        // 按下 / 拖动中加粗到 8：仍然贴着那一端
        assertEquals(36f, railHandlePillX(true, 48f, 4f, 8f, 0f), 0.01f)
        assertEquals(4f, railHandlePillX(true, 48f, 4f, 8f, 1f), 0.01f)
    }
}
