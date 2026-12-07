package com.branchbase.uikit.rail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 侧栏状态机的**纯函数**钉子（`RailStage.kt` 零 import，JVM 单测不需要 Compose 运行时）。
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
    fun `点握柄一次收起到底`() {
        assertEquals(RailStage.Collapsed, railCollapse(RailStage.Collapsed))
        assertEquals(RailStage.Collapsed, railCollapse(RailStage.Expanded))
        assertEquals(RailStage.Collapsed, railCollapse(RailStage.Sheet("data")))
        assertEquals(RailStage.Collapsed, railCollapse(RailStage.SubSheet("data", "detail")))
    }

    // ── 选中态：派生值，每一条外部关闭路径都清掉 ──

    @Test
    fun `每一条外部关闭路径都清掉选中态`() {
        val sheet = RailStage.Sheet("data")
        val sub = RailStage.SubSheet("data", "detail")
        // 点遮罩 / 收起侧栏 / 页面切换（宿主统一走 railCloseSheet）
        assertNull(selectedComponentOf(railCloseSheet(sheet)))
        assertNull(selectedComponentOf(railCloseSheet(sub)))
        // 收起侧栏
        assertNull(selectedComponentOf(railCollapse(sheet)))
        assertNull(selectedComponentOf(railCollapse(sub)))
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
    fun `默认停右_纵向位置按窗口高度归一化`() {
        val dock = RailDock()
        assertEquals(RailSide.Right, dock.side)
        assertEquals(0f, dock.yFraction, 0f)
    }

    @Test
    fun `过中线换边_窗口宽度未知时保持原边`() {
        assertEquals(RailSide.Left, railSideAfterDrag(releaseX = 10f, width = 100f, current = RailSide.Right))
        assertEquals(RailSide.Right, railSideAfterDrag(releaseX = 90f, width = 100f, current = RailSide.Left))
        assertEquals(RailSide.Right, railSideAfterDrag(releaseX = 50f, width = 100f, current = RailSide.Right))
        assertEquals(RailSide.Left, railSideAfterDrag(releaseX = 0f, width = 0f, current = RailSide.Left))
    }

    @Test
    fun `纵向位置钳制在窗口内`() {
        assertEquals(0f, clampRailHandleY(-0.5f), 0f)
        assertEquals(1f, clampRailHandleY(1.5f), 0f)
        assertEquals(0.25f, clampRailHandleY(0.25f), 0f)
    }
}
