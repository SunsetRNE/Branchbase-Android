package com.branchbase.uikit.rail

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 本体容器圆角的**纯函数**钉子（`railBodyShape` 不读 CompositionLocal，布局方向由调用处传进来）。
 *
 * 钉住两件事：
 * 1. 贴屏幕边的那一侧永远是直角，只有朝正文的上下两角倒 `RailBodyCorner`；
 * 2. 「朝正文」按**屏幕左右**算：停右 → 屏幕左侧圆；停左 → 屏幕右侧圆。RTL 下 start 是右，
 *    直接拿 start 当左会把圆角倒到贴屏幕边那一侧。
 */
class SideRailShapeTest {

    private val density = Density(1f)

    private fun px(size: CornerSize) = size.toPx(shapeSize = Size(100f, 100f), density = density)

    /** [innerAtStart]：朝正文的那一侧在 start（LTR 的屏幕左 / RTL 的屏幕右）。 */
    private fun assertOnlyInnerCorners(side: RailSide, direction: LayoutDirection, innerAtStart: Boolean) {
        val shape = railBodyShape(side, direction)
        val corner = RailBodyCorner.value
        val innerTop = if (innerAtStart) px(shape.topStart) else px(shape.topEnd)
        val innerBottom = if (innerAtStart) px(shape.bottomStart) else px(shape.bottomEnd)
        val edgeTop = if (innerAtStart) px(shape.topEnd) else px(shape.topStart)
        val edgeBottom = if (innerAtStart) px(shape.bottomEnd) else px(shape.bottomStart)
        assertEquals("朝正文一侧的上角", corner, innerTop, 0f)
        assertEquals("朝正文一侧的下角", corner, innerBottom, 0f)
        assertEquals("贴屏幕边一侧的上角必须是直角", 0f, edgeTop, 0f)
        assertEquals("贴屏幕边一侧的下角必须是直角", 0f, edgeBottom, 0f)
    }

    @Test
    fun `LTR 下停右圆角在屏幕左、停左圆角在屏幕右`() {
        assertOnlyInnerCorners(RailSide.Right, LayoutDirection.Ltr, innerAtStart = true)
        assertOnlyInnerCorners(RailSide.Left, LayoutDirection.Ltr, innerAtStart = false)
    }

    @Test
    fun `RTL 下镜像依据仍是屏幕上的停靠边`() {
        assertOnlyInnerCorners(RailSide.Right, LayoutDirection.Rtl, innerAtStart = false)
        assertOnlyInnerCorners(RailSide.Left, LayoutDirection.Rtl, innerAtStart = true)
    }
}
