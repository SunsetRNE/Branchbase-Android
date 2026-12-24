package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 符号栏几何的单测（versionCode 734）。密度取 1，于是 1dp = 1px，数字能直接对着设计读。
 *
 * 钉的是三件事：两档的高度、栏高怎么夹 / 怎么吸附、键位在两档与拖动途中分别摆在哪。
 */
class SymbolBarGeometryTest {

    private val geometry = SymbolBarGeometry(density = 1f)

    /** 栏宽 700：每列正好 100。 */
    private val width = 700

    @Test
    fun `两档高度`() {
        assertEquals(48f, geometry.collapsedHeight, 0f)
        assertEquals(160f, geometry.expandedHeight, 0f)
        assertEquals(48f, SymbolBarGeometry.COLLAPSED_HEIGHT_DP, 0f)
        assertEquals(160f, SymbolBarGeometry.EXPANDED_HEIGHT_DP, 0f)
        assertEquals(3, geometry.rowCount)
        assertEquals(7, geometry.columnCount)
    }

    @Test
    fun `密度只是等比放大`() {
        val x3 = SymbolBarGeometry(density = 3f)
        assertEquals(144f, x3.collapsedHeight, 0.01f)
        assertEquals(480f, x3.expandedHeight, 0.01f)
    }

    @Test
    fun `栏高夹在两档之间`() {
        assertEquals(48f, geometry.clampHeight(-5f), 0f)
        assertEquals(48f, geometry.clampHeight(48f), 0f)
        assertEquals(100f, geometry.clampHeight(100f), 0f)
        assertEquals(160f, geometry.clampHeight(160f), 0f)
        assertEquals(160f, geometry.clampHeight(1000f), 0f)
    }

    @Test
    fun `松手后停在离得近的一档`() {
        assertEquals(48f, geometry.snapHeight(48f, wasExpanded = false), 0f)
        assertEquals(48f, geometry.snapHeight(100f, wasExpanded = false), 0f)
        assertEquals(160f, geometry.snapHeight(110f, wasExpanded = false), 0f)
        assertEquals(160f, geometry.snapHeight(160f, wasExpanded = true), 0f)
        // 越界的高度也照常吸附
        assertEquals(48f, geometry.snapHeight(-5f, wasExpanded = true), 0f)
        assertEquals(160f, geometry.snapHeight(1000f, wasExpanded = false), 0f)
    }

    @Test
    fun `正好在正中时保持起拖时的那一档`() {
        assertEquals(48f, geometry.snapHeight(104f, wasExpanded = false), 0f)
        assertEquals(160f, geometry.snapHeight(104f, wasExpanded = true), 0f)
    }

    @Test
    fun `过半即算展开`() {
        assertFalse(geometry.isExpanded(48f))
        assertFalse(geometry.isExpanded(103.9f))
        assertTrue(geometry.isExpanded(104f))
        assertTrue(geometry.isExpanded(160f))
    }

    @Test
    fun `收起态第一排键贴着顶边且标签栏整个在栏外`() {
        assertEquals(4f, geometry.stackTop(48f), 0f)
        assertEquals(4f, geometry.rowTop(0, 48f), 0f)
        assertEquals(-28f, geometry.tabTop(48f), 0f)
        // 标签栏只有最底下那条留白（4dp）压在栏顶的留白上：那里不画字，指示条与分隔线也要等整条露出来才画
        assertTrue("标签栏的顶边在收起态的栏外", geometry.tabTop(48f) < 0f)
        assertEquals(geometry.padding, geometry.stackTop(48f), 0f)
    }

    @Test
    fun `展开态标签栏在三排键上面`() {
        assertEquals(36f, geometry.stackTop(160f), 0f)
        assertEquals(4f, geometry.tabTop(160f), 0f)
        assertEquals(36f, geometry.rowTop(0, 160f), 0f)
        assertEquals(76f, geometry.rowTop(1, 160f), 0f)
        assertEquals(116f, geometry.rowTop(2, 160f), 0f)
        // 最下面一排的底边 + 留白 = 栏高
        assertEquals(160f, geometry.rowTop(2, 160f) + geometry.keyHeight + geometry.padding, 0f)
    }

    @Test
    fun `拖动前半段第一排键不动`() {
        assertEquals(4f, geometry.stackTop(60f), 0f)
        assertEquals(4f, geometry.stackTop(100f), 0f)
        assertEquals(4f, geometry.stackTop(124f), 0f)
    }

    @Test
    fun `拖动后半段三排键被底边带着往下让`() {
        assertEquals(6f, geometry.stackTop(130f), 0f)
        assertEquals(36f, geometry.stackTop(160f), 0f)
        assertTrue(geometry.tabTop(130f) < 0f)
    }

    @Test
    fun `收起态只有第一排键能按到`() {
        assertEquals(0, geometry.keyAt(50f, 24f, width, 48f))
        assertEquals(6, geometry.keyAt(650f, 24f, width, 48f))
        assertEquals(-1, geometry.keyAt(50f, 2f, width, 48f))
        assertEquals(-1, geometry.keyAt(50f, 46f, width, 48f))
        assertEquals(-1, geometry.keyAt(50f, 60f, width, 48f))
        assertEquals(-1, geometry.keyAt(-1f, 24f, width, 48f))
        assertEquals(-1, geometry.keyAt(700f, 24f, width, 48f))
    }

    @Test
    fun `展开态三排键与标签栏`() {
        assertEquals(-1, geometry.keyAt(50f, 2f, width, 160f))
        assertEquals(-1, geometry.keyAt(50f, 20f, width, 160f))
        assertEquals(0, geometry.keyAt(50f, 56f, width, 160f))
        assertEquals(6, geometry.keyAt(650f, 56f, width, 160f))
        assertEquals(7, geometry.keyAt(50f, 96f, width, 160f))
        assertEquals(13, geometry.keyAt(650f, 96f, width, 160f))
        assertEquals(14, geometry.keyAt(50f, 136f, width, 160f))
        assertEquals(17, geometry.keyAt(350f, 136f, width, 160f))
        // 第 3 排只有 4 个键：右侧三个格子是空的
        assertEquals(-1, geometry.keyAt(450f, 136f, width, 160f))
        assertEquals(-1, geometry.keyAt(650f, 136f, width, 160f))
    }

    @Test
    fun `每个键的中心都命中自己`() {
        SymbolKeys.DefaultKeys.indices.forEach { index ->
            val row = geometry.rowOf(index)
            val column = geometry.columnOf(index)
            assertTrue("下标 $index 越界", row >= 0 && column >= 0)
            val x = (column + 0.5f) * geometry.cellWidth(width)
            val y = geometry.rowTop(row, 160f) + geometry.keyHeight / 2f
            assertEquals("下标 $index 的中心", index, geometry.keyAt(x, y, width, 160f))
        }
    }

    @Test
    fun `摊平下标的排与列`() {
        assertEquals(0, geometry.rowOf(0))
        assertEquals(6, geometry.columnOf(6))
        assertEquals(1, geometry.rowOf(7))
        assertEquals(0, geometry.columnOf(14))
        assertEquals(2, geometry.rowOf(17))
        assertEquals(3, geometry.columnOf(17))
        assertEquals(-1, geometry.rowOf(18))
        assertEquals(-1, geometry.columnOf(18))
    }

    @Test
    fun `拖动途中第一排键仍按得到`() {
        assertEquals(0, geometry.keyAt(50f, 24f, width, 100f))
    }
}
