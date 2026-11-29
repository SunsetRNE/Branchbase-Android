package com.branchbase.core.fonts

import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体结构校验器（纯 JVM，合成 sfnt 字节）。
 *
 * 这里**不读真实字体**：测试要能离线、毫秒级跑，而且真实字体覆盖不到「表目录越界」「缺 cmap」
 * 这类坏文件。合成一份最小 sfnt（表目录 + name + cmap + maxp）就足够钉住每一类拒绝原因。
 */
class FontInspectorTest {

    // ───────────────────────── 合成 sfnt ─────────────────────────

    private class Buf {
        private val out = ByteArrayOutputStream()
        fun u8(v: Int) { out.write(v and 0xFF) }
        fun u16(v: Int) { u8(v shr 8); u8(v) }
        fun u32(v: Int) { u16(v shr 16); u16(v) }
        fun bytes(b: ByteArray) { out.write(b) }
        fun size(): Int = out.size()
        fun toByteArray(): ByteArray = out.toByteArray()
    }

    private fun nameTable(family: String?, license: String?): ByteArray {
        data class Rec(val id: Int, val text: ByteArray)

        val records = ArrayList<Rec>()
        family?.let { records += Rec(1, it.toByteArray(Charsets.UTF_16BE)) }
        license?.let { records += Rec(13, it.toByteArray(Charsets.UTF_16BE)) }
        val strings = Buf()
        val offsets = records.map { rec -> strings.size().also { strings.bytes(rec.text) } }

        val header = Buf().apply {
            u16(0)
            u16(records.size)
            u16(6 + records.size * 12)
        }
        val table = Buf().apply {
            records.forEachIndexed { index, rec ->
                u16(3); u16(1); u16(0x409); u16(rec.id)
                u16(rec.text.size); u16(offsets[index])
            }
        }
        return header.toByteArray() + table.toByteArray() + strings.toByteArray()
    }

    /** `mappings` 里每个 (码位, 字形 id) 生成一个单码位段，末尾补 0xFFFF 终止段。 */
    private fun cmapTable(mappings: List<Pair<Int, Int>>): ByteArray {
        val segments = mappings.map { (cp, glyph) -> intArrayOf(cp, cp, glyph - cp) } +
            intArrayOf(0xFFFF, 0xFFFF, 1)
        val segCount = segments.size
        val subtable = Buf().apply {
            u16(4)
            u16(16 + segCount * 8)   // 14 字节头 + 8*segCount + reservedPad 2
            u16(0)
            u16(segCount * 2)
            u16(0); u16(0); u16(0)
            segments.forEach { u16(it[0]) }      // endCode
            u16(0)                               // reservedPad
            segments.forEach { u16(it[1]) }      // startCode
            segments.forEach { u16(it[2] and 0xFFFF) } // idDelta
            segments.forEach { u16(0) }          // idRangeOffset
        }.toByteArray()
        return Buf().apply {
            u16(0)
            u16(1)
            u16(3); u16(1); u32(12)
            bytes(subtable)
        }.toByteArray()
    }

    private fun assemble(tables: Map<String, ByteArray>, version: ByteArray = byteArrayOf(0, 1, 0, 0)): ByteArray {
        val header = Buf().apply {
            bytes(version)
            u16(tables.size)
            u16(0); u16(0); u16(0)
        }
        var offset = 12 + 16 * tables.size
        val directory = Buf()
        val data = Buf()
        tables.forEach { (tag, bytes) ->
            directory.bytes(tag.toByteArray(Charsets.US_ASCII))
            directory.u32(0)
            directory.u32(offset)
            directory.u32(bytes.size)
            data.bytes(bytes)
            val pad = (4 - bytes.size % 4) % 4
            repeat(pad) { data.u8(0) }
            offset += bytes.size + pad
        }
        return header.toByteArray() + directory.toByteArray() + data.toByteArray()
    }

    private fun font(
        family: String? = "Test Font",
        license: String? = null,
        mappings: List<Pair<Int, Int>> = DEFAULT_MAPPINGS,
        numGlyphs: Int = 4,
        includeCmap: Boolean = true,
        cff: Boolean = false,
    ): ByteArray {
        val tables = LinkedHashMap<String, ByteArray>()
        tables["head"] = ByteArray(54)
        tables["hhea"] = ByteArray(36)
        tables["hmtx"] = ByteArray(8)
        tables["maxp"] = Buf().apply { u32(0x00005000); u16(numGlyphs) }.toByteArray()
        tables["name"] = nameTable(family, license)
        tables["OS/2"] = ByteArray(96)
        tables["post"] = ByteArray(32)
        if (cff) {
            tables["CFF "] = ByteArray(8)
        } else {
            tables["glyf"] = ByteArray(8)
            tables["loca"] = ByteArray(4)
        }
        if (includeCmap) tables["cmap"] = cmapTable(mappings)
        return assemble(tables)
    }

    private companion object {
        /** 正常字体：同时具备大写 A 与小写 a（正文混排的最低要求）。 */
        val DEFAULT_MAPPINGS = listOf(0x41 to 1, 0x61 to 2)
    }

    private fun inspect(bytes: ByteArray): FontInspector.Result {
        val file = File.createTempFile("font", ".ttf").apply {
            writeBytes(bytes)
            deleteOnExit()
        }
        return FontInspector.inspect(file)
    }

    // ───────────────────────── 用例 ─────────────────────────

    @Test
    fun `正常字体解析出族名与字形数`() {
        val result = inspect(font(family = "Test Font", license = "SIL OFL 1.1"))
        assertTrue("期望 Ok，实际 $result", result is FontInspector.Result.Ok)
        val info = (result as FontInspector.Result.Ok).info
        assertEquals("Test Font", info.family)
        assertEquals("SIL OFL 1.1", info.license)
        assertEquals(4, info.numGlyphs)
        assertEquals(true, info.hasBasicLatin)
    }

    @Test
    fun `没有拉丁字形时标记为可疑图标字体`() {
        val result = inspect(font(mappings = emptyList()))
        assertEquals(false, (result as FontInspector.Result.Ok).info.hasBasicLatin)
    }

    @Test
    fun `只有大写拉丁也算可疑（正文大小写混排）`() {
        val result = inspect(font(mappings = listOf(0x41 to 1)))
        assertEquals(false, (result as FontInspector.Result.Ok).info.hasBasicLatin)
    }

    @Test
    fun `没有 name 表族名时返回 null`() {
        val result = inspect(font(family = null))
        assertNull((result as FontInspector.Result.Ok).info.family)
    }

    @Test
    fun `WOFF 与字体集合被明确拒绝`() {
        assertEquals(
            FontInspector.Problem.WOFF,
            (inspect("wOFF".toByteArray() + ByteArray(40)) as FontInspector.Result.Bad).problem,
        )
        assertEquals(
            FontInspector.Problem.COLLECTION,
            (inspect("ttcf".toByteArray() + ByteArray(40)) as FontInspector.Result.Bad).problem,
        )
    }

    @Test
    fun `不是字体文件`() {
        val bad = inspect("hello world, definitely not a font".toByteArray())
        assertEquals(FontInspector.Problem.NOT_SFNT, (bad as FontInspector.Result.Bad).problem)
    }

    @Test
    fun `截断文件被拒绝`() {
        val truncated = font().copyOf(20)
        val bad = inspect(truncated)
        assertEquals(FontInspector.Problem.BAD_TABLE_DIR, (bad as FontInspector.Result.Bad).problem)
    }

    @Test
    fun `缺必需表时指出表名`() {
        val bad = inspect(font(includeCmap = false)) as FontInspector.Result.Bad
        assertEquals(FontInspector.Problem.MISSING_TABLE, bad.problem)
        assertEquals("cmap", bad.detail)
    }

    @Test
    fun `字形数为零的空壳字体`() {
        val bad = inspect(font(numGlyphs = 0)) as FontInspector.Result.Bad
        assertEquals(FontInspector.Problem.NO_GLYPHS, bad.problem)
    }

    @Test
    fun `太小的文件`() {
        val bad = inspect(byteArrayOf(0, 1, 0)) as FontInspector.Result.Bad
        assertEquals(FontInspector.Problem.TOO_SMALL, bad.problem)
    }

    @Test
    fun `CFF 轮廓（OTF）也能通过`() {
        val result = inspect(font(cff = true))
        assertTrue(result is FontInspector.Result.Ok)
    }
}
