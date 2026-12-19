package com.branchbase.uikit.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手绘图标的钉子（[CustomIcons]）。
 *
 * [BranchbaseIcons] 的几何由 `BranchbaseIconsInventoryTest` 钉住（「逐字取自上游」），这里钉的是
 * **自己画的那几只**：没有上游可对照，改坏了编译照样过，所以把网格、路径数、节点数与外接框写死。
 */
class CustomIconsTest {

    @Test
    fun `包裹箱是 24×24 的单路径填充图标`() {
        val icon = CustomIcons.Parcel
        assertEquals("Custom.Parcel", icon.name)
        assertEquals(24f, icon.viewportWidth, 0f)
        assertEquals(24f, icon.viewportHeight, 0f)
        assertEquals(24f, icon.defaultWidth.value, 0f)
        assertEquals(24f, icon.defaultHeight.value, 0f)
        val path = paths(icon).single()
        assertEquals("四块 + 四个 close", 24, path.pathData.size)
    }

    @Test
    fun `包裹箱是四块闭合的填充_外接框落在 24 网格里`() {
        val nodes = paths(CustomIcons.Parcel).single().pathData
        assertEquals("顶面两半 + 左右两面", 4, nodes.count { it is PathNode.MoveTo })
        assertEquals("每一块都要闭合", 4, nodes.count { it is PathNode.Close })

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        fun visit(x: Float, y: Float) {
            minX = minOf(minX, x); maxX = maxOf(maxX, x)
            minY = minOf(minY, y); maxY = maxOf(maxY, y)
        }
        nodes.forEach { node ->
            when (node) {
                is PathNode.MoveTo -> visit(node.x, node.y)
                is PathNode.LineTo -> visit(node.x, node.y)
                is PathNode.Close -> Unit
                else -> error("包裹箱只该有直线段，遇到 $node")
            }
        }
        assertEquals(3f, minX, 0.001f)
        assertEquals(2.2f, minY, 0.001f)
        assertEquals(21f, maxX, 0.001f)
        assertEquals(21.6f, maxY, 0.001f)
        assertTrue("外接框必须留在 24×24 网格内", minX >= 0f && minY >= 0f && maxX <= 24f && maxY <= 24f)
    }

    @Test
    fun `PR 行为流程是 24×24 的单路径填充图标`() {
        val icon = CustomIcons.PrFlow
        assertEquals("Custom.PrFlow", icon.name)
        assertEquals(24f, icon.viewportWidth, 0f)
        assertEquals(24f, icon.viewportHeight, 0f)
        assertEquals(24f, icon.defaultWidth.value, 0f)
        assertEquals(24f, icon.defaultHeight.value, 0f)
        val path = paths(icon).single()
        // 上下两枚节点（各 1 move + 4 curve + 1 close）+ 分支线（1 + 3 + 1）+ 横向连线带箭头（1 + 6 + 1）
        assertEquals(25, path.pathData.size)
    }

    @Test
    fun `PR 行为流程是四块同向的填充_外接框落在 24 网格里`() {
        val nodes = paths(CustomIcons.PrFlow).single().pathData
        assertEquals("两枚节点 + 分支线 + 横向连线", 4, nodes.count { it is PathNode.MoveTo })
        assertEquals("每一块都要闭合", 4, nodes.count { it is PathNode.Close })
        assertEquals("两枚圆各四段三次贝塞尔", 8, nodes.count { it is PathNode.CurveTo })
        assertEquals("分支线与横向连线、箭头全是直线段", 9, nodes.count { it is PathNode.LineTo })

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        fun visit(x: Float, y: Float) {
            minX = minOf(minX, x); maxX = maxOf(maxX, x)
            minY = minOf(minY, y); maxY = maxOf(maxY, y)
        }
        nodes.forEach { node ->
            when (node) {
                is PathNode.MoveTo -> visit(node.x, node.y)
                is PathNode.LineTo -> visit(node.x, node.y)
                // 控制点也算进外接框：贝塞尔曲线不会越出控制点围成的框
                is PathNode.CurveTo -> { visit(node.x1, node.y1); visit(node.x2, node.y2); visit(node.x3, node.y3) }
                is PathNode.Close -> Unit
                else -> error("PR 行为流程只该有直线段与三次贝塞尔，遇到 $node")
            }
        }
        assertEquals(2.9f, minX, 0.001f)
        assertEquals(2.0f, minY, 0.001f)
        assertEquals(22.0f, maxX, 0.001f)
        assertEquals(22.0f, maxY, 0.001f)
        assertTrue("外接框必须留在 24×24 网格内", minX >= 0f && minY >= 0f && maxX <= 24f && maxY <= 24f)
    }

    /** 深度优先收集所有 [VectorPath]（手绘图标是单层，这里仍按通用结构走）。 */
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
