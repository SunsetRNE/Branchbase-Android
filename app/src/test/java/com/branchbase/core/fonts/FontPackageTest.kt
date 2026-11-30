package com.branchbase.core.fonts

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `.zip` 分发包的**静态检查**（纯 JVM）。
 *
 * 这些用例对应的就是规范里的拒绝条件：白名单、路径穿越、schema、sha256、预览图魔数。
 * 包内字体**不要求是真字体** —— 这一层只做「包结构与对账」，字体结构由 `FontInspector`
 * 在下一层校验（真字体验证在 `FontInspectorTest`）。
 */
class FontPackageTest {

    private val fontBytes = "NOT-A-REAL-FONT-BUT-BYTES-ARE-VERIFIED".toByteArray()
    private val png = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
    )

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun manifest(
        font: ByteArray = fontBytes,
        fontPath: String = "font/a.ttf",
        name: String = "Test Pack",
        version: String = "1.0",
        schema: Int = 1,
        licenseFile: String? = "LICENSE.txt",
        previews: List<Pair<String, ByteArray>> = emptyList(),
    ): ByteArray {
        val previewJson = previews.joinToString(",") { (path, bytes) ->
            """{"path":"$path","bytes":${bytes.size},"sha256":"${sha256(bytes)}"}"""
        }
        val licensePart = licenseFile?.let { ""","license":{"id":"OFL-1.1","file":"$it"}""" } ?: ""
        val json = """{"schema":$schema,"kind":"${FontPackage.KIND}","name":"$name",""" +
            """"version":"$version","font":{"path":"$fontPath","bytes":${font.size},""" +
            """"sha256":"${sha256(font)}"}$licensePart,"previews":[$previewJson]}"""
        return json.toByteArray()
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            entries.forEach { (name, bytes) ->
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun read(bytes: ByteArray): FontPackage.Result {
        val work = File.createTempFile("pack", "dir").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        return FontPackage.read(ByteArrayInputStream(bytes), work)
    }

    @Test
    fun `有效包解析出元数据与预览图`() {
        val bytes = zip(
            "manifest.json" to manifest(previews = listOf("preview/01.png" to png)),
            "font/a.ttf" to fontBytes,
            "LICENSE.txt" to "SIL OFL 1.1".toByteArray(),
            "preview/01.png" to png,
        )
        val result = read(bytes)
        assertTrue("期望 Ok，实际 $result", result is FontPackage.Result.Ok)
        val packed = (result as FontPackage.Result.Ok).packed
        assertEquals("Test Pack", packed.manifest.name)
        assertEquals("1.0", packed.manifest.version)
        assertEquals("OFL-1.1", packed.manifest.licenseId)
        assertEquals(1, packed.previewFiles.size)
        assertEquals(sha256(fontBytes).take(12), packed.id)
        assertEquals("SIL OFL 1.1", packed.licenseText)
    }

    @Test
    fun `schema 大于支持版本时拒绝并提示升级`() {
        val result = read(zip("manifest.json" to manifest(schema = 2), "font/a.ttf" to fontBytes))
        assertEquals(
            FontPackage.Problem.SCHEMA_UNSUPPORTED,
            (result as FontPackage.Result.Bad).problem,
        )
    }

    @Test
    fun `缺 manifest 拒绝`() {
        val result = read(zip("font/a.ttf" to fontBytes))
        assertEquals(FontPackage.Problem.MANIFEST_MISSING, (result as FontPackage.Result.Bad).problem)
    }

    @Test
    fun `白名单之外的条目整包拒绝`() {
        val result = read(
            zip(
                "manifest.json" to manifest(),
                "font/a.ttf" to fontBytes,
                "readme.html" to "<script>alert(1)</script>".toByteArray(),
            ),
        )
        assertEquals(
            FontPackage.Problem.ENTRY_NOT_ALLOWED,
            (result as FontPackage.Result.Bad).problem,
        )
    }

    @Test
    fun `路径穿越条目被拒绝`() {
        val result = read(zip("manifest.json" to manifest(), "font/../../evil.ttf" to fontBytes))
        assertEquals(
            FontPackage.Problem.ENTRY_NOT_ALLOWED,
            (result as FontPackage.Result.Bad).problem,
        )
    }

    @Test
    fun `字体与 manifest 对不上时拒绝`() {
        val wrongManifest = manifest(font = "other".toByteArray(), licenseFile = null)
        val result = read(zip("manifest.json" to wrongManifest, "font/a.ttf" to fontBytes))
        // manifest 里记录的大小/哈希与实际字体不一致
        assertEquals(FontPackage.Problem.SIZE_MISMATCH, (result as FontPackage.Result.Bad).problem)
    }

    @Test
    fun `哈希一致但内容不同也会被拒绝`() {
        val sameSize = ByteArray(fontBytes.size) { 'x'.code.toByte() }
        val bad = manifest(font = sameSize, licenseFile = null)
        val result = read(zip("manifest.json" to bad, "font/a.ttf" to fontBytes))
        assertEquals(FontPackage.Problem.HASH_MISMATCH, (result as FontPackage.Result.Bad).problem)
    }

    @Test
    fun `包里没有字体`() {
        val result = read(zip("manifest.json" to manifest()))
        assertEquals(FontPackage.Problem.FONT_MISSING, (result as FontPackage.Result.Bad).problem)
    }

    @Test
    fun `假图片按魔数被拒绝`() {
        val fake = "i am not a png".toByteArray()
        val result = read(
            zip(
                "manifest.json" to manifest(previews = listOf("preview/01.png" to fake), licenseFile = null),
                "font/a.ttf" to fontBytes,
                "preview/01.png" to fake,
            ),
        )
        assertEquals(FontPackage.Problem.PREVIEW_INVALID, (result as FontPackage.Result.Bad).problem)
    }

    @Test
    fun `未列出的预览图也算不合规`() {
        val result = read(
            zip(
                "manifest.json" to manifest(licenseFile = null),
                "font/a.ttf" to fontBytes,
                "preview/01.png" to png,
            ),
        )
        assertEquals(FontPackage.Problem.PREVIEW_INVALID, (result as FontPackage.Result.Bad).problem)
    }

    @Test
    fun `manifest 语法错误拒绝`() {
        val result = read(zip("manifest.json" to "{oops".toByteArray(), "font/a.ttf" to fontBytes))
        assertEquals(FontPackage.Problem.MANIFEST_INVALID, (result as FontPackage.Result.Bad).problem)
    }
}
