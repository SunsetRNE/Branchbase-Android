package com.branchbase.uikit.loading

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分支字形**曲线几何**的源码级钉子。
 *
 * 画的那一层（`BranchGlyph`）是 Canvas，JVM 单测里跑不了，所以按仓库既有套路钉源码（见 `BrandMomentTest`）。
 *
 * 2026-12-22 用户真机截图指出：应用内字形（登录页品牌位、消息页下拉刷新指示器）与应用图标**画反了**。
 * 图标 `ic_launcher_foreground.xml` 的曲线是 `M18,9 a9,9 0 0 1 -9,9`（圆心 (9,9)）：从基点圆右侧水平离开、
 * 竖直向上接进分支端点圆下方；应用内却按圆心 (18,18) 画成了镜像的另一条（从基点圆上方离开、水平接进分支端点圆左侧）。
 * 圆心 (9,9) 这条弧的外接正方形是 (0,0)–(18,18)，起点角 90°、扫角 -90°（Compose `drawArc`：0° = 3 点钟，顺时针为正）。
 */
class BranchGlyphGeometryTest {

    private val src = File("src/main/java/com/branchbase/uikit/loading/BranchGlyph.kt").readText()

    @Test
    fun `曲线的圆心是 (9,9)`() {
        assertTrue("曲线外接正方形左上角必须是 (0,0)（圆心 (9,9)、半径 9）", src.contains("val arcTopLeft = p(0f, 0f)"))
        assertFalse("曲线外接正方形左上角不能是 (9,9) —— 那是镜像弧（圆心 (18,18)）", src.contains("val arcTopLeft = p(9f, 9f)"))
    }

    @Test
    fun `底描边与点亮段都从 6 点钟逆时针画到 3 点钟`() {
        assertTrue("底描边：起点角 90°、扫角 -90°", src.contains("drawArc(base, 90f, -90f,"))
        assertTrue("点亮段：起点角 90° - from、扫角 -sweep", src.contains("drawArc(color, 90f - from, -sweep,"))
        assertFalse("不能再出现镜像弧的 180° 起点", src.contains("180f + from"))
    }

    @Test
    fun `光点位置按圆心 (9,9) 算`() {
        assertTrue(
            "曲线上的光点必须落在圆心 (9,9)、半径 9 的圆上",
            src.contains("p(9f + 9f * cos(th).toFloat(), 9f + 9f * sin(th).toFloat())"),
        )
        assertFalse("光点不能按镜像弧的圆心 (18,18) 算", src.contains("p(18f + 9f * cos(th)"))
    }
}
