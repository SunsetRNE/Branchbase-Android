package com.branchbase.uikit.icons

import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Lucide 图标的钉子（[LucideIcons]）。
 *
 * 几何逐字取自上游，换图标库版本时这里会红 —— 描边图标最容易在搬迁时被悄悄改成填充。
 */
class LucideIconsTest {

    @Test
    fun `房子是 24×24 的两条描边路径`() {
        val icon = LucideIcons.House
        assertEquals("Lucide.House", icon.name)
        assertEquals(24f, icon.viewportWidth, 0f)
        assertEquals(24f, icon.viewportHeight, 0f)
        assertEquals(24f, icon.defaultWidth.value, 0f)
        assertEquals(24f, icon.defaultHeight.value, 0f)

        val paths = paths(icon)
        assertEquals("门 + 屋顶与外墙", 2, paths.size)
        assertEquals(listOf(6, 11), paths.map { it.pathData.size })
        paths.forEach { path ->
            assertNull("描边图标不填充", path.fill)
            assertEquals(2f, path.strokeLineWidth, 0f)
            assertEquals(StrokeCap.Round, path.strokeLineCap)
            assertEquals(StrokeJoin.Round, path.strokeLineJoin)
        }
    }

    /** 深度优先收集所有 [VectorPath]（Lucide 图标是单层，这里仍按通用结构走）。 */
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
