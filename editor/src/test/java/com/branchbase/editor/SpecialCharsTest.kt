package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缩写标记（versionCode 833）的纯逻辑钉子：哪些字符要标、标成什么缩写。
 *
 * 看不见的字符一律写成 `Char(0xXXXX)`（源码里放字面量的话自己也看不见）。
 * 接线（开关、窗口、挂摘、组件）在 `SpecialCharsWiringTest` 里按源码钉。
 */
class SpecialCharsTest {

    @Test
    fun `ASCII 控制字符标成缩写`() {
        assertEquals("NUL", SpecialChars.label(Char(0x0000), ascii = true, unicode = false))
        assertEquals("BEL", SpecialChars.label(Char(0x0007), ascii = true, unicode = false))
        assertEquals("BS", SpecialChars.label(Char(0x0008), ascii = true, unicode = false))
        assertEquals("ESC", SpecialChars.label(Char(0x001B), ascii = true, unicode = false))
        assertEquals("US", SpecialChars.label(Char(0x001F), ascii = true, unicode = false))
        assertEquals("DEL", SpecialChars.label(Char(0x007F), ascii = true, unicode = false))
    }

    @Test
    fun `制表符与换行符不算 ASCII 控制字符`() {
        assertNull(SpecialChars.label(Char(0x0009), ascii = true, unicode = true))
        assertNull(SpecialChars.label(Char(0x000A), ascii = true, unicode = true))
    }

    @Test
    fun `C0 里除了制表符与换行符都有缩写`() {
        for (code in 0x00..0x1F) {
            if (code == 0x09 || code == 0x0A) continue
            val label = SpecialChars.label(Char(code), ascii = true, unicode = false)
            val what = "0x%02X 的缩写应是 2–3 个大写字母或数字（BS 是两个字母，DC1–DC4 带数字）".format(code)
            assertTrue(what, label != null && label.length in 2..3)
            assertTrue(what, label?.all { it in 'A'..'Z' || it in '0'..'9' } == true)
        }
    }

    @Test
    fun `普通字符不标`() {
        listOf('a', 'Z', '0', ' ', '~', Char(0x0080), Char(0x4E2D), Char(0x3000), Char(0x2007)).forEach { c ->
            assertNull("0x%04X 不该有缩写".format(c.code), SpecialChars.label(c, ascii = true, unicode = true))
        }
    }

    @Test
    fun `Unicode 特殊字符标成缩写`() {
        val expected = mapOf(
            0x00A0 to "NBSP", 0x061C to "ALM", 0x200B to "ZWSP", 0x200C to "ZWNJ", 0x200D to "ZWJ",
            0x200E to "LRM", 0x200F to "RLM", 0x2028 to "LS", 0x2029 to "PS",
            0x202A to "LRE", 0x202B to "RLE", 0x202C to "PDF", 0x202D to "LRO", 0x202E to "RLO",
            0x202F to "NNBSP", 0x205F to "MMSP", 0x2060 to "WJ",
            0x2066 to "LRI", 0x2067 to "RLI", 0x2068 to "FSI", 0x2069 to "PDI", 0xFEFF to "BOM",
        )
        expected.forEach { (code, label) ->
            assertEquals(label, SpecialChars.label(Char(code), ascii = false, unicode = true))
        }
    }

    @Test
    fun `两类开关互不相干`() {
        assertNull("ASCII 关着", SpecialChars.label(Char(0x0000), ascii = false, unicode = true))
        assertNull("Unicode 关着", SpecialChars.label(Char(0x200B), ascii = true, unicode = false))
        assertNull("两个都关着", SpecialChars.label(Char(0x200B), ascii = false, unicode = false))
        assertEquals("NUL", SpecialChars.label(Char(0x0000), ascii = true, unicode = true))
        assertEquals("ZWSP", SpecialChars.label(Char(0x200B), ascii = true, unicode = true))
    }
}
