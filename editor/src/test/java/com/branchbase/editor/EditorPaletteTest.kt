package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编辑器配色的单测。
 *
 * 钉的是**用户可见的契约**（不是实现细节）：
 * - 亮色正文与行号必须是**纯黑**，深色必须是**纯白**（换内核前 Sora 的默认正文色 `#333333` 不分深浅，
 *   浅色下发灰、深色下几乎看不见）；
 * - 正文与底色必须分属明暗两端（否则文字会糊在背景里）；
 * - 只读预览与编辑态共用同一份配色。
 *
 * 颜色错了编译不会报、跑起来不崩，只有真机上肉眼才能发现。
 */
class EditorPaletteTest {

    /** 换内核前 Sora 的默认正文色（不分明暗），即「发灰」的来源。 */
    private val legacyDefaultText = 0xFF333333.toInt()

    private val alpha = 0xFF

    private fun argbAlpha(color: Int): Int = (color ushr 24) and 0xFF

    private fun luminance(color: Int): Int {
        val r = (color ushr 16) and 0xFF
        val g = (color ushr 8) and 0xFF
        val b = color and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    @Test
    fun `缩进参考线在两种配色里都看得见、也不抢正文`() {
        listOf(EditorPalette.Light, EditorPalette.Dark).forEach { p ->
            assertNotEquals("参考线不能和正文同色", p.text, p.indentGuide)
            assertNotEquals("参考线不能和底色同色", p.background, p.indentGuide)
            assertNotEquals("参考线不能和折行箭头同色（那是另一个东西）", p.wrapArrow, p.indentGuide)
            assertEquals("参考线不透明", 0xFF, argbAlpha(p.indentGuide))
        }
    }

    @Test
    fun `浅色模式正文与行号是纯黑而不是灰`() {
        assertEquals(EditorPalette.PURE_BLACK, EditorPalette.Light.text)
        assertEquals(EditorPalette.PURE_BLACK, EditorPalette.Light.lineNumber)
        assertNotEquals(legacyDefaultText, EditorPalette.Light.text)
        assertNotEquals(legacyDefaultText, EditorPalette.Light.lineNumber)
    }

    @Test
    fun `深色模式正文与行号是纯白而不是灰`() {
        assertEquals(EditorPalette.PURE_WHITE, EditorPalette.Dark.text)
        assertEquals(EditorPalette.PURE_WHITE, EditorPalette.Dark.lineNumber)
        assertNotEquals(legacyDefaultText, EditorPalette.Dark.text)
        assertNotEquals(legacyDefaultText, EditorPalette.Dark.lineNumber)
    }

    @Test
    fun `forDark 选到对应的一套`() {
        assertSame(EditorPalette.Light, EditorPalette.forDark(dark = false))
        assertSame(EditorPalette.Dark, EditorPalette.forDark(dark = true))
    }

    @Test
    fun `正文与底色分属明暗两端`() {
        // 亮色：底亮字暗；深色：底暗字亮 —— 反了就是「黑底黑字 / 白底白字」
        assertTrue(luminance(EditorPalette.Light.background) > luminance(EditorPalette.Light.text))
        assertTrue(luminance(EditorPalette.Dark.background) < luminance(EditorPalette.Dark.text))
    }

    @Test
    fun `两套配色的底色不同且都不透明`() {
        assertNotEquals(EditorPalette.Light.background, EditorPalette.Dark.background)
        assertEquals(alpha, argbAlpha(EditorPalette.Light.background))
        assertEquals(alpha, argbAlpha(EditorPalette.Dark.background))
    }

    @Test
    fun `盖在正文上的颜色都是半透明的`() {
        // 选中、括号配对、滚动条滑块都压在文字上面：不透明就会把字盖住，全透明又等于没画
        listOf(EditorPalette.Light, EditorPalette.Dark).forEach { palette ->
            listOf(palette.selection, palette.bracketPair, palette.scrollBar).forEach { color ->
                val a = argbAlpha(color)
                assertTrue("颜色 $color 的透明度应在 1..254 之间，实际 $a", a in 1..254)
            }
        }
    }

    @Test
    fun `光标不透明`() {
        // 选区手柄走系统默认（738 起不着色：int 重载在这台机器上按资源 id 解析）
        listOf(EditorPalette.Light, EditorPalette.Dark).forEach { palette ->
            assertEquals(alpha, argbAlpha(palette.cursor))
        }
    }

    @Test
    fun `当前行高亮是浅黄`() {
        // 浅色：实底的浅黄（红、绿高，蓝低一档）；深色：压暗的黄，半透明地叠在近黑的底上
        val light = EditorPalette.Light.currentLine
        assertEquals(alpha, argbAlpha(light))
        assertTrue("红通道要高", (light ushr 16) and 0xFF > 0xF0)
        assertTrue("绿通道要高", (light ushr 8) and 0xFF > 0xF0)
        assertTrue("蓝通道要低一档", light and 0xFF < 0xE0)
        val dark = EditorPalette.Dark.currentLine
        assertTrue("深色下要半透明，不能盖住字", argbAlpha(dark) in 1..0x40)
        assertTrue("黄：红不低于绿、绿高于蓝", (dark ushr 16) and 0xFF >= (dark ushr 8) and 0xFF && (dark ushr 8) and 0xFF > dark and 0xFF)
    }

    @Test
    fun `符号栏底色不透明且与编辑区底色不同`() {
        listOf(EditorPalette.Light, EditorPalette.Dark).forEach { palette ->
            assertEquals(alpha, argbAlpha(palette.symbolBar))
            assertNotEquals("符号栏要像键盘附件那样与编辑区分开", palette.background, palette.symbolBar)
        }
    }

    @Test
    fun `符号栏键面文字与栏底分属明暗两端`() {
        // 亮色：底亮字暗；深色：底暗字亮 —— 反了就是「黑底黑字 / 白底白字」
        assertTrue(luminance(EditorPalette.Light.symbolBar) > luminance(EditorPalette.Light.symbolKey))
        assertTrue(luminance(EditorPalette.Dark.symbolBar) < luminance(EditorPalette.Dark.symbolKey))
    }

    @Test
    fun `符号栏按下高亮是半透明的`() {
        listOf(EditorPalette.Light, EditorPalette.Dark).forEach { palette ->
            val a = argbAlpha(palette.symbolKeyPressed)
            assertTrue("颜色 ${palette.symbolKeyPressed} 的透明度应在 1..254 之间，实际 $a", a in 1..254)
        }
    }

    @Test
    fun `符号栏标签与分隔线不透明`() {
        listOf(EditorPalette.Light, EditorPalette.Dark).forEach { palette ->
            assertEquals(alpha, argbAlpha(palette.symbolTab))
            assertEquals(alpha, argbAlpha(palette.symbolDivider))
        }
    }

    @Test
    fun `搜索命中底色不透明，正文压在上面读得清`() {
        listOf(EditorPalette.Light, EditorPalette.Dark).forEach { palette ->
            listOf(palette.searchMatch, palette.searchCurrent).forEach { color ->
                assertEquals(alpha, argbAlpha(color))
            }
            // 命中底色与正文分属明暗两端（浅色：底亮字暗；深色：底暗字亮）—— 反了就是命中处「黑底黑字 / 白底白字」
            val textIsDark = luminance(palette.text) < luminance(palette.background)
            listOf(palette.searchMatch, palette.searchCurrent).forEach { color ->
                assertTrue("颜色 $color 与正文同明暗", (luminance(color) > luminance(palette.text)) == textIsDark)
            }
        }
    }

    @Test
    fun `当前那一处命中比其余命中更显眼`() {
        listOf(EditorPalette.Light, EditorPalette.Dark).forEach { palette ->
            val background = luminance(palette.background)
            assertNotEquals(palette.searchMatch, palette.searchCurrent)
            assertTrue(
                "当前命中要离底色更远",
                kotlin.math.abs(luminance(palette.searchCurrent) - background) >
                    kotlin.math.abs(luminance(palette.searchMatch) - background),
            )
        }
    }

    @Test
    fun `只读预览与编辑态共用同一份配色`() {
        // 模块**不提供**「只读专用色板」：同一主题只有一份实例。
        assertSame(EditorPalette.Light, EditorPalette.forDark(false))
        assertSame(EditorPalette.Dark, EditorPalette.forDark(true))
    }
}
