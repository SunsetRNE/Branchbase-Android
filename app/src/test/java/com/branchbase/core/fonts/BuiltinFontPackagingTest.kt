package com.branchbase.core.fonts

import com.branchbase.ui.theme.WENKAI_WEB_HOST
import com.branchbase.ui.theme.WENKAI_WEB_PATH
import com.branchbase.ui.theme.WENKAI_WEB_URL
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内置字体的**打包与接线**钉子（versionCode 658 起；此前是 `BuiltinFontTest` 的一部分）。
 *
 * 字体引擎搬进 `:fonts` 之后，「下载规格 / 落盘协议」由模块的 `BuiltinFontTest` 钉；
 * 这里钉的是只有 `:app` 才有的东西：基础包里没有字体字节、`noCompress` 没留后门、
 * OFL 许可原文仍随包、下载规格与 `BUILD-NOTES.md` 一致、正文页的 Web 路径与落盘文件名对得上。
 */
class BuiltinFontPackagingTest {

    @Test
    fun `存档位置在 filesDir 下且与 Web 路径末段同名`() {
        val files = File("/tmp/branchbase-test-files")
        assertEquals(
            File(files, "fonts/builtin/LXGWWenKaiScreen.ttf").path,
            BuiltinFont.file(files).path,
        )
        assertEquals("/fonts/${BuiltinFont.FILE_NAME}", WENKAI_WEB_PATH)
        assertTrue(WENKAI_WEB_URL.startsWith("https://"))
        assertTrue(WENKAI_WEB_URL.contains(WENKAI_WEB_HOST))
        assertFalse("file:// 会被正文页的 allowFileAccess=false 拦掉", WENKAI_WEB_URL.startsWith("file:"))
    }

    @Test
    fun `基础包里没有任何字体字节`() {
        val offenders = File("src/main/assets").walkTopDown()
            .filter { it.isFile }
            .filter { it.extension.lowercase() in setOf("ttf", "otf", "woff", "woff2") }
            .map { it.path }
            .toList()
        assertTrue("assets 里又出现字体文件了（25MB 会重新进每个渠道的基础包）：$offenders", offenders.isEmpty())
    }

    @Test
    fun `构建脚本不再把 ttf 设为不压缩`() {
        val gradle = File("build.gradle.kts").readText()
        assertFalse(
            "APK 里已经没有 ttf 资产，noCompress += \"ttf\" 只会给以后误放回来的字体留后门",
            gradle.contains("noCompress += \"ttf\""),
        )
    }

    @Test
    fun `许可原文仍随包分发`() {
        val license = File("src/main/assets/${BuiltinFont.LICENSE_ASSET}")
        assertTrue("缺少 ${BuiltinFont.LICENSE_ASSET}：OFL 要求随字体分发许可原文", license.isFile)
        val text = license.readText()
        assertTrue(text.contains("SIL OPEN FONT LICENSE"))
        assertTrue("许可证里应有上游版权行（LXGW）", text.contains("LXGW"))
    }

    @Test
    fun `下载规格与文档一致`() {
        val buildNotes = File("../docs/specs/BUILD-NOTES.md").readText()
        assertTrue("BUILD-NOTES §10.8 应写明下载地址", buildNotes.contains(BuiltinFont.DOWNLOAD_URL))
        assertTrue("BUILD-NOTES §10.8 应写明字节数", buildNotes.contains(BuiltinFont.BYTES.toString()))
        assertTrue("BUILD-NOTES §10.8 应写明 SHA-256", buildNotes.contains(BuiltinFont.SHA256))
    }
}
