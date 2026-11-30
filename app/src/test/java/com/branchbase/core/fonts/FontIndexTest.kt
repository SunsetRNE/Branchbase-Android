package com.branchbase.core.fonts

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 索引文件的读写（纯 Kotlin，临时目录）。
 *
 * 为什么单独测：索引是「用户资产」的唯一清单 —— 它写坏一条，用户的字体就等于丢了
 * （文件还在，但列表里没有）。转义规则（`\t` / `\n` / `\`）必须能往返，否则字体名里
 * 一个制表符就能让整行解析错位。
 */
class FontIndexTest {

    private fun tempIndex(): File {
        val dir = File.createTempFile("fonts", "idx").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        return File(dir, "index.json")
    }

    @Test
    fun `读写往返保留特殊字符`() {
        val file = tempIndex()
        val fonts = listOf(
            ImportedFont(
                id = "0123456789ab",
                displayName = "字体\t名\n称\\x",
                sizeBytes = 1234,
                license = "SIL OFL 1.1",
                licenseUrl = "https://example.com/ofl",
                importedAt = 42L,
            ),
            ImportedFont("aabbccddeeff", "Plain", 2, null, null, 7L),
        )
        FontIndex.write(file, fonts)
        assertEquals(fonts, FontIndex.read(file))
    }

    @Test
    fun `缺失索引返回空列表`() {
        assertEquals(emptyList<ImportedFont>(), FontIndex.read(File("/tmp/does-not-exist-branchbase")))
    }

    @Test
    fun `坏行被忽略而不是让整份索引失效`() {
        val file = tempIndex()
        file.writeText(
            """
            # branchbase.user.fonts v1
            abc123456789	10	1	Good	OFL	https://x
            broken-line
            def123456789	not-a-number	1	Bad		https://y
            """.trimIndent(),
        )
        val fonts = FontIndex.read(file)
        assertEquals(1, fonts.size)
        assertEquals("Good", fonts.first().displayName)
    }

    @Test
    fun `v2 往返保留版本 来源与许可 id`() {
        val file = tempIndex()
        val fonts = listOf(
            ImportedFont(
                id = "0123456789ab",
                displayName = "Pack Font",
                sizeBytes = 99,
                license = null,
                licenseUrl = "https://example.com/ofl",
                importedAt = 7L,
                version = "1.530",
                source = "lxgw/LxgwWenKai-Screen",
                licenseId = "OFL-1.1",
            ),
        )
        FontIndex.write(file, fonts)
        assertEquals(fonts, FontIndex.read(file))
        assertTrue(file.readText().startsWith("# branchbase.user.fonts v2"))
    }

    @Test
    fun `v1 旧索引仍可读`() {
        val file = tempIndex()
        file.writeText(
            "# branchbase.user.fonts v1\n" +
                "abc123456789\t10\t1\tOld Font\tSIL OFL 1.1 text\thttps://x\n",
        )
        val font = FontIndex.read(file).single()
        assertEquals("Old Font", font.displayName)
        assertEquals("SIL OFL 1.1 text", font.license)
        assertEquals("https://x", font.licenseUrl)
        assertEquals(null, font.version)
    }

    @Test
    fun `写入不留下临时文件`() {
        val file = tempIndex()
        FontIndex.write(file, listOf(ImportedFont("0123456789ab", "A", 1, null, null, 1)))
        assertTrue(file.isFile)
        assertTrue(file.parentFile!!.listFiles()!!.none { it.name.endsWith(".tmp") })
    }
}
