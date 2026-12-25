package com.branchbase.editor

import java.nio.charset.Charset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读入编码的钉子。
 *
 * 挑错编码整篇乱码；解码时因为几个坏字节抛异常，文件就打不开了。两种错编译都不报，
 * 只有真机上肉眼能看出来，所以把「怎么挑」「怎么解」按纯函数钉住。
 */
class EditorEncodingTest {

    private val gbk = Charset.forName("GBK")

    @Test
    fun `按给定编码解码`() {
        assertEquals("中文", EditorEncoding.decode("中文".toByteArray(gbk), gbk))
        assertEquals("中文", EditorEncoding.decode("中文".toByteArray(Charsets.UTF_8), Charsets.UTF_8))
        assertEquals("A", EditorEncoding.decode("A".toByteArray(Charsets.UTF_16LE), Charsets.UTF_16LE))
        assertEquals("", EditorEncoding.decode(ByteArray(0), Charsets.UTF_8))
    }

    @Test
    fun `解不出来的字节换成替换字符，不抛异常`() {
        // GBK 的「中文」按 UTF-8 读是坏的
        val text = EditorEncoding.decode("中文".toByteArray(gbk), Charsets.UTF_8)
        assertTrue("坏字节应换成 U+FFFD", text.contains("�"))
        assertEquals("�", EditorEncoding.decode(byteArrayOf(0xFF.toByte()), Charsets.UTF_8))
    }

    @Test
    fun `开头的 BOM 去掉`() {
        val withBom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "ab".toByteArray(Charsets.UTF_8)
        assertEquals("ab", EditorEncoding.decode(withBom, Charsets.UTF_8))
        val utf16 = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "A".toByteArray(Charsets.UTF_16LE)
        assertEquals("A", EditorEncoding.decode(utf16, Charsets.UTF_16LE))
        // 正文中间的 U+FEFF 不是 BOM，不动
        assertEquals("a\uFEFFb", EditorEncoding.stripBom("a\uFEFFb"))
    }

    @Test
    fun `BOM 指向哪种编码`() {
        assertEquals("UTF-8", EditorEncoding.bomCharset(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0x41)))
        assertEquals("UTF-16LE", EditorEncoding.bomCharset(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x41, 0x00)))
        assertEquals("UTF-16BE", EditorEncoding.bomCharset(byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0x00, 0x41)))
        assertNull(EditorEncoding.bomCharset("abc".toByteArray(Charsets.UTF_8)))
        assertNull(EditorEncoding.bomCharset(ByteArray(0)))
        // 只有一个字节不成 BOM
        assertNull(EditorEncoding.bomCharset(byteArrayOf(0xFF.toByte())))
    }

    @Test
    fun `合法 UTF-8 认得出来，坏的不认`() {
        assertTrue(EditorEncoding.isUtf8("abc".toByteArray(Charsets.UTF_8)))
        assertTrue(EditorEncoding.isUtf8("é中😀".toByteArray(Charsets.UTF_8)))
        assertTrue(EditorEncoding.isUtf8(ByteArray(0)))
        assertFalse(EditorEncoding.isUtf8(byteArrayOf(0xC3.toByte(), 0x28)))
        assertFalse(EditorEncoding.isUtf8("中文".toByteArray(gbk)))
    }

    @Test
    fun `猜编码：BOM 优先`() {
        val bom = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "A".toByteArray(Charsets.UTF_16LE)
        // 就算探测器说别的，BOM 也说了算
        assertEquals("UTF-16LE", EditorEncoding.guess(bom, listOf(EncodingCandidate("GB18030", 100))))
    }

    @Test
    fun `猜编码：ASCII 与合法 UTF-8 都按 UTF-8`() {
        assertEquals("UTF-8", EditorEncoding.guess("abc".toByteArray(Charsets.UTF_8), listOf(EncodingCandidate("ISO-8859-1", 15))))
        assertEquals("UTF-8", EditorEncoding.guess("é".toByteArray(Charsets.UTF_8), listOf(EncodingCandidate("ISO-8859-1", 15))))
        assertEquals("UTF-8", EditorEncoding.guess(ByteArray(0), emptyList()))
    }

    @Test
    fun `猜编码：不是 UTF-8 时取探测器里置信度够高的那种`() {
        val bytes = "中文".toByteArray(gbk)
        assertEquals("GB18030", EditorEncoding.guess(bytes, listOf(EncodingCandidate("GB18030", 100), EncodingCandidate("Big5", 30))))
        // 置信度都不够（单字节编码对任何字节都能「匹配上」）：退回 UTF-8
        assertEquals("UTF-8", EditorEncoding.guess(bytes, listOf(EncodingCandidate("windows-1252", 15))))
        assertEquals("UTF-8", EditorEncoding.guess(bytes, emptyList()))
        // 本机不认的名字跳过，取下一个够高的
        assertEquals("Big5", EditorEncoding.guess(bytes, listOf(EncodingCandidate("IBM420_ltr", 100), EncodingCandidate("Big5", 80))))
    }

    @Test
    fun `置信度门槛是 50`() {
        val bytes = "中文".toByteArray(gbk)
        assertEquals(50, EditorEncoding.MIN_CONFIDENCE)
        assertEquals("GBK", EditorEncoding.guess(bytes, listOf(EncodingCandidate("GBK", 50))))
        assertEquals("UTF-8", EditorEncoding.guess(bytes, listOf(EncodingCandidate("GBK", 49))))
    }

    @Test
    fun `NUL 多的字节不当 UTF-8`() {
        assertFalse(EditorEncoding.hasManyNulBytes("abc".toByteArray(Charsets.UTF_8)))
        assertFalse(EditorEncoding.hasManyNulBytes(ByteArray(0)))
        assertFalse(EditorEncoding.hasManyNulBytes(byteArrayOf(0, 'a'.code.toByte(), 'b'.code.toByte(), 'c'.code.toByte(), 'd'.code.toByte(), 'e'.code.toByte())))
        // 没带 BOM 的 UTF-16：ASCII 部分一个字符配一个 0
        val utf16 = "hello".toByteArray(Charsets.UTF_16LE)
        assertTrue(EditorEncoding.isUtf8(utf16))
        assertTrue(EditorEncoding.hasManyNulBytes(utf16))
        assertEquals("UTF-16LE", EditorEncoding.guess(utf16, listOf(EncodingCandidate("UTF-16LE", 100))))
    }

    @Test
    fun `按给定编码编码，解码回来一样`() {
        val encoded = EditorEncoding.encode("中文 abc\n", gbk)
        assertEquals(0, encoded.unmappable)
        assertArrayEquals("中文 abc\n".toByteArray(gbk), encoded.bytes)
        assertEquals("中文 abc\n", EditorEncoding.decode(encoded.bytes, gbk))
        assertFalse("GBK 不是纯 UTF-8", encoded.plainUtf8)
    }

    @Test
    fun `纯 UTF-8 不带 BOM 才算 plainUtf8`() {
        val plain = EditorEncoding.encode("abc", Charsets.UTF_8)
        assertTrue(plain.plainUtf8)
        assertEquals("abc", String(plain.bytes, Charsets.UTF_8))
        val withBom = EditorEncoding.encode("abc", Charsets.UTF_8, bom = true)
        assertFalse("带 BOM 就不能当字符串直接发", withBom.plainUtf8)
        assertArrayEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "abc".toByteArray(), withBom.bytes)
        // 读回来 BOM 会被去掉
        assertEquals("abc", EditorEncoding.decode(withBom.bytes, Charsets.UTF_8))
    }

    @Test
    fun `UTF-16 带 BOM，GBK 不补 BOM`() {
        assertArrayEquals(
            byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "A".toByteArray(Charsets.UTF_16LE),
            EditorEncoding.encode("A", Charsets.UTF_16LE, bom = true).bytes,
        )
        assertArrayEquals(
            byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + "A".toByteArray(Charsets.UTF_16BE),
            EditorEncoding.encode("A", Charsets.UTF_16BE, bom = true).bytes,
        )
        assertArrayEquals("中文".toByteArray(gbk), EditorEncoding.encode("中文", gbk, bom = true).bytes)
        assertNull(EditorEncoding.bomBytes(gbk))
    }

    @Test
    fun `存不下的字符换成替换字节并数出来`() {
        // emoji 存不进 GBK：一个字符（代理对算一个），不是两个
        val encoded = EditorEncoding.encode("中😀文", gbk)
        assertEquals(1, encoded.unmappable)
        assertEquals(5, encoded.bytes.size)
        assertEquals("中?文", EditorEncoding.decode(encoded.bytes, gbk))
        // 能存下的编码不数
        assertEquals(0, EditorEncoding.encode("中😀文", Charsets.UTF_8).unmappable)
        assertEquals(0, EditorEncoding.encode("", gbk).unmappable)
    }

    @Test
    fun `名字认得出来才给编码`() {
        assertEquals(Charsets.UTF_8, EditorEncoding.charsetOrNull("UTF-8"))
        assertEquals(gbk, EditorEncoding.charsetOrNull("GBK"))
        assertNull(EditorEncoding.charsetOrNull("不存在的编码"))
        assertNull(EditorEncoding.charsetOrNull(""))
        assertNull(EditorEncoding.charsetOrNull(null))
        assertTrue(EditorEncoding.isSupported("UTF-8"))
        assertFalse(EditorEncoding.isSupported("不存在的编码"))
        // 常用列表里的每一种本机都认
        EditorEncoding.COMMON.forEach { assertTrue("常用列表里有本机不认的：$it", EditorEncoding.isSupported(it)) }
    }
}
