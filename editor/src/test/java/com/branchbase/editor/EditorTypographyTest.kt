package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体大小 / 行距 / 行号换算的钉子（versionCode 762）。
 *
 * 最要紧的一条：不传设置时两种排版都得是**原来的样子** —— 设置页是新加的，
 * 没动过设置的老用户不该看到字号或行距变了一点。
 */
class EditorTypographyTest {

    @Test
    fun `不传设置就是排版自带的字号与行距`() {
        assertEquals(12f, EditorTypography.textSizeSp(EditorAppearance.CODE, null), 0f)
        assertEquals(14f, EditorTypography.textSizeSp(EditorAppearance.PLAIN, null), 0f)
        assertEquals(1.15f, EditorTypography.lineSpacingMultiplier(EditorAppearance.CODE, null), 1e-6f)
        assertEquals(1.35f, EditorTypography.lineSpacingMultiplier(EditorAppearance.PLAIN, null), 1e-6f)
    }

    @Test
    fun `字体大小说的是代码排版，纯文本按 14 比 12 跟着变`() {
        assertEquals(18f, EditorTypography.textSizeSp(EditorAppearance.CODE, 18f), 0f)
        assertEquals(21f, EditorTypography.textSizeSp(EditorAppearance.PLAIN, 18f), 1e-6f)
        // 代码 12sp 对应的就是纯文本的现状 14sp（14 : 12）
        assertEquals(14f, EditorTypography.textSizeSp(EditorAppearance.PLAIN, 12f), 1e-6f)
    }

    @Test
    fun `行距是倍数`() {
        assertEquals(1.15f * 1.5f, EditorTypography.lineSpacingMultiplier(EditorAppearance.CODE, 1.5f), 1e-6f)
        assertEquals(1.35f * 2f, EditorTypography.lineSpacingMultiplier(EditorAppearance.PLAIN, 2f), 1e-6f)
    }

    @Test
    fun `行号：不传时代码有、纯文本没有`() {
        assertTrue(EditorTypography.showLineNumbers(EditorAppearance.CODE, null))
        assertFalse(EditorTypography.showLineNumbers(EditorAppearance.PLAIN, null))
    }

    @Test
    fun `行号：关掉后代码排版也不画，纯文本怎么传都没有`() {
        assertFalse(EditorTypography.showLineNumbers(EditorAppearance.CODE, false))
        assertTrue(EditorTypography.showLineNumbers(EditorAppearance.CODE, true))
        assertFalse(EditorTypography.showLineNumbers(EditorAppearance.PLAIN, true))
        assertFalse(EditorTypography.showLineNumbers(EditorAppearance.PLAIN, false))
    }

    @Test
    fun `常量和换算对得上`() {
        assertEquals(12f, EditorTypography.CODE_TEXT_SIZE_SP, 0f)
        assertEquals(14f, EditorTypography.PLAIN_TEXT_SIZE_SP, 0f)
        assertEquals(1.15f, EditorTypography.CODE_LINE_SPACING_MULTIPLIER, 1e-6f)
        assertEquals(1.35f, EditorTypography.PLAIN_LINE_SPACING_MULTIPLIER, 1e-6f)
    }
}
