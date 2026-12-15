package com.branchbase.ui.profile

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import com.branchbase.ui.rail.RailDockIcons
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「侧边轨道默认停靠位置」那一行的**接线钉子**（598；源码级，套路同 `LogModeSwitchWiringTest`）。
 *
 * 597 删掉了「设置 → 侧边工作栏」设置页（整页只有「停靠边」一项），598 把这一项并进提交模式页。
 * 用户裁决的形态是「一行、单独分类、开关是白色卡片 + 灰色轨道」，位置、样式、落盘任何一环被改掉，
 * 表现都是「入口不见了」「样式退回旧的那一套」或「改了不生效」，所以把机械可判定的几条钉住：
 *
 * | # | 钉子 | 为什么 |
 * |---|---|---|
 * | 1 | 那一行在提交模式页、落在三张模式卡之后，单独一张浮层卡 | 位置与「单独分类」是用户要求的一部分 |
 * | 2 | 开关是 `TrackSwitchCard`（灰底轨道 + 滑动白胶囊），两段各带贴左 / 贴右图标 | 用户裁决的样式；轨道卡本身的样式由 `LogModeSwitchWiringTest` 钉着 |
 * | 3 | 读写与握柄换边同一份（进程级 state + `setSideRailDockSide`），不另开写盘路径 | 侧栏本体留着，两处必须永远一致 |
 * | 4 | 设置页里不再有「侧边工作栏」入口与子页 | 同一个开关不许有两个入口（597 已删，钉住别让它长回来） |
 * | 5 | 两枚图标是严格镜像、24×24、不 autoMirror | 「左侧」在 RTL 下画成朝右就是错的；几何靠手写，镜像关系要机器可判 |
 */
class RailDockRowWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val pagePath = "src/main/java/com/branchbase/ui/profile/CommitModeScreen.kt"
    private val profilePath = "src/main/java/com/branchbase/ui/profile/ProfileScreen.kt"
    private val subPagesPath = "src/main/java/com/branchbase/ui/profile/SubPageScreens.kt"
    private val oldPagePath = "src/main/java/com/branchbase/ui/settings/SideRailScreen.kt"

    /** `anchor` 之后、从第一个 `{` 到**配平**的右花括号为止的那一段 —— 取一个函数体。 */
    private fun blockAfter(src: String, anchor: String): String {
        val start = src.indexOf(anchor)
        assertTrue("找不到 $anchor（锚点写歪了）", start >= 0)
        var depth = 0
        var i = src.indexOf('{', start)
        assertTrue("$anchor 后面没有函数体", i >= 0)
        while (i < src.length) {
            when (src[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return src.substring(start, i + 1)
                }
            }
            i++
        }
        throw AssertionError("$anchor 没有配平的右花括号")
    }

    // ── ① 位置：提交模式页、三张模式卡之后、单独一张浮层卡 ──────────────

    @Test
    fun `停靠位置一行在提交模式页且落在模式卡之后`() {
        val page = source(pagePath)
        // 第一次出现是 `CommitModeScreen` 里的调用（定义在文件后半段）。
        val optionsAt = page.indexOf("CommitModeOptions(")
        val rowAt = page.indexOf("RailDockRow()")
        assertTrue("找不到 CommitModeOptions( 或 RailDockRow()（锚点写歪了）", optionsAt >= 0 && rowAt >= 0)
        assertTrue("停靠位置一行必须落在三张模式卡之后", optionsAt < rowAt)

        val row = blockAfter(page, "private fun RailDockRow(")
        assertTrue("行名必须走资源（10 份语言）", row.contains("R.string.rail_dock_side"))
        assertTrue(
            "这一行必须是单独一张浮层卡（与三张模式卡同一套 cardShadow）",
            row.contains("cardShadow(level = CardShadowLevel.Subtle"),
        )
    }

    // ── ② 样式：灰底轨道 + 滑动白卡 + 图标 ──────────────────────────────

    @Test
    fun `开关是轨道卡且两段各带图标`() {
        val row = blockAfter(source(pagePath), "private fun RailDockRow(")
        assertTrue("开关必须是 TrackSwitchCard（灰底轨道 + 滑动白胶囊）", row.contains("TrackSwitchCard("))
        assertTrue(
            "第一段必须是「左侧」+ 贴左图标",
            row.contains("TrackSegment(stringResource(R.string.rail_dock_left), RailDockIcons.Left)"),
        )
        assertTrue(
            "第二段必须是「右侧」+ 贴右图标",
            row.contains("TrackSegment(stringResource(R.string.rail_dock_right), RailDockIcons.Right)"),
        )
    }

    // ── ③ 读写与握柄换边同一份 ──────────────────────────────────────────

    @Test
    fun `读写与握柄换边同一份`() {
        val row = blockAfter(source(pagePath), "private fun RailDockRow(")
        assertTrue("必须读进程级 state（握柄换边也写它）", row.contains("val side = SideRailDockRuntime.side"))
        assertTrue("首次读盘走幂等的 init", row.contains("SideRailDockRuntime.init(context)"))
        assertTrue("写入必须走 setSideRailDockSide（落盘 + 同步 state）", row.contains("setSideRailDockSide(context, next)"))
        assertFalse("不许在这一页另开写盘路径", row.contains("putString("))
    }

    // ── ④ 旧入口不许长回来 ──────────────────────────────────────────────

    @Test
    fun `设置页不再有侧边工作栏入口`() {
        assertFalse("路由里又出现了 SubPage.SideRail", source(profilePath).contains("SubPage.SideRail"))
        val subPages = source(subPagesPath)
        assertFalse("设置主页又出现了「侧边工作栏」入口行", subPages.contains("rail_settings_title"))
        assertFalse("SettingsScreen 又接回了 onOpenSideRail", subPages.contains("onOpenSideRail"))
        assertFalse("被删掉的设置子页又回来了", File(oldPagePath).exists())
    }

    // ── ⑤ 两枚图标：严格镜像 ────────────────────────────────────────────

    @Test
    fun `两枚图标是严格镜像`() {
        val left = RailDockIcons.Left
        val right = RailDockIcons.Right
        listOf("Left" to left, "Right" to right).forEach { (name, icon) ->
            assertEquals("$name viewport 宽度", 24f, icon.viewportWidth, 0f)
            assertEquals("$name viewport 高度", 24f, icon.viewportHeight, 0f)
            assertFalse("$name 不应 autoMirror：「左侧 / 右侧」是物理方向，RTL 下也不翻", icon.autoMirror)
            assertEquals("$name 必须只有一条路径（三段轮廓共用一个 NonZero 填充）", 1, paths(icon).size)
        }
        val l = paths(left).single().pathData
        val r = paths(right).single().pathData
        assertEquals("两枚图标的节点数必须一致", l.size, r.size)
        assertTrue("几何被改过了（节点数不该少于外框 + 内框 + 竖条三段轮廓）", l.size >= 20)
        l.zip(r).forEachIndexed { i, (a, b) ->
            when (a) {
                is PathNode.MoveTo -> {
                    assertTrue("第 $i 个节点类型不一致", b is PathNode.MoveTo)
                    b as PathNode.MoveTo
                    assertEquals("第 $i 个节点 x 不是镜像", 24f - a.x, b.x, 0f)
                    assertEquals("第 $i 个节点 y 不该变", a.y, b.y, 0f)
                }
                is PathNode.HorizontalTo -> {
                    assertTrue("第 $i 个节点类型不一致", b is PathNode.HorizontalTo)
                    b as PathNode.HorizontalTo
                    assertEquals("第 $i 个节点 x 不是镜像", 24f - a.x, b.x, 0f)
                }
                is PathNode.VerticalTo -> {
                    assertTrue("第 $i 个节点类型不一致", b is PathNode.VerticalTo)
                    b as PathNode.VerticalTo
                    assertEquals("第 $i 个节点 y 不该变", a.y, b.y, 0f)
                }
                is PathNode.ArcTo -> {
                    assertTrue("第 $i 个节点类型不一致", b is PathNode.ArcTo)
                    b as PathNode.ArcTo
                    // ArcTo 的 `arcStartX / arcStartY` 是**终点**坐标（见 PathNode.ArcTo 的 KDoc）。
                    assertEquals("第 $i 个弧的终点 x 不是镜像", 24f - a.arcStartX, b.arcStartX, 0f)
                    assertEquals("第 $i 个弧的终点 y 不该变", a.arcStartY, b.arcStartY, 0f)
                    assertEquals("第 $i 个弧的半径不该变", a.horizontalEllipseRadius, b.horizontalEllipseRadius, 0f)
                    assertEquals("第 $i 个弧的半径不该变", a.verticalEllipseRadius, b.verticalEllipseRadius, 0f)
                    assertEquals("第 $i 个弧的扫描方向必须取反（镜像后顺逆互换）", a.isPositiveArc, !b.isPositiveArc)
                }
                is PathNode.Close -> assertTrue("第 $i 个节点类型不一致", b is PathNode.Close)
                else -> throw AssertionError("第 $i 个节点类型不该出现在这对图标里：$a")
            }
        }
    }

    /** 深度优先收集所有 [VectorPath]。 */
    private fun paths(v: ImageVector): List<VectorPath> {
        val out = mutableListOf<VectorPath>()
        fun visit(g: VectorGroup) {
            for (node in g) {
                when (node) {
                    is VectorPath -> out += node
                    is VectorGroup -> visit(node)
                }
            }
        }
        visit(v.root)
        return out
    }
}
