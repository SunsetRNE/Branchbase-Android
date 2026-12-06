package com.branchbase.ui.theme

import androidx.compose.ui.graphics.Color
import com.branchbase.theme.DarkHighContrastPalette
import com.branchbase.theme.DarkPrimerPalette
import com.branchbase.theme.LightHighContrastPalette
import com.branchbase.theme.LightPrimerPalette
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高对比板的 WCAG 钉子：只查「读」的角色（文字/次要图标/边界），不查品牌/语义填充。
 * 阈值按 **AAA 7:1** 定文字，边界按 1.4.11 的 3:1 留余量取 4.5。
 */
class HighContrastPaletteTest {

    private fun channel(value: Float): Double {
        val c = value.toDouble()
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(color: Color): Double =
        0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)

    private fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun `浅色高对比的文字与边界达到可读阈值`() {
        val p = LightHighContrastPalette
        listOf(p.textPrimary, p.textSecondary, p.textTertiary, p.iconSecondary, p.neutralText)
            .forEach { assertTrue("浅色文字/图标对比度 ${ratio(it, p.canvas)} 应 ≥ 7", ratio(it, p.canvas) >= 7.0) }
        assertTrue("浅色边界对比度应 ≥ 4.5", ratio(p.border, p.canvas) >= 4.5)
        assertTrue("浅色控件边界应 ≥ 7", ratio(p.borderControl, p.canvas) >= 7.0)
    }

    @Test
    fun `深色高对比的文字与边界达到可读阈值`() {
        val p = DarkHighContrastPalette
        listOf(p.textPrimary, p.textSecondary, p.textTertiary, p.iconSecondary, p.neutralText)
            .forEach { assertTrue("深色文字/图标对比度 ${ratio(it, p.canvas)} 应 ≥ 7", ratio(it, p.canvas) >= 7.0) }
        assertTrue("深色边界对比度应 ≥ 4.5", ratio(p.border, p.canvasSubtle) >= 4.5)
        assertTrue("深色控件边界应 ≥ 7", ratio(p.borderControl, p.canvasSubtle) >= 7.0)
    }

    @Test
    fun `高对比确实抬了次级文字与边界`() {
        assertTrue(LightHighContrastPalette.textSecondary != LightPrimerPalette.textSecondary)
        assertTrue(LightHighContrastPalette.border != LightPrimerPalette.border)
        assertTrue(DarkHighContrastPalette.textSecondary != DarkPrimerPalette.textSecondary)
        assertTrue(DarkHighContrastPalette.border != DarkPrimerPalette.border)
    }
}
