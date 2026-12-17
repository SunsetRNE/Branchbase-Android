package com.branchbase.core.fonts

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内置字体「按需下载」的钉子（versionCode 408，issue #4 P0-1 的 (d)）。
 *
 * ## 钉什么
 *
 * 1. **下载规格**（URL / 字节数 / SHA-256）—— 这三者与 release 资产必须逐字节一致，
 *    改了其中任何一个而没同步 release，用户侧就是「下载完成但校验失败」；
 * 2. **落盘协议**：成功才 rename，失败删临时文件（四种失败面各有分支，见 [installFromStream]）。
 *
 * 「基础包里没有字体字节」「许可仍随包」「规格与文档一致」「Web 路径与落盘文件名对得上」
 * 四条钉的是 `:app` 的打包与接线，versionCode 658 起留在 `:app` 的 `BuiltinFontPackagingTest`。
 */
class BuiltinFontTest {

    // ── 下载规格 ─────────────────────────────────────────────────────────────

    @Test
    fun `下载规格被钉住`() {
        assertEquals("LXGWWenKaiScreen.ttf", BuiltinFont.FILE_NAME)
        assertEquals(26_095_590L, BuiltinFont.BYTES)
        assertTrue(
            "SHA-256 必须是小写 64 位十六进制：${BuiltinFont.SHA256}",
            Regex("^[0-9a-f]{64}$").matches(BuiltinFont.SHA256),
        )
        assertTrue(
            "下载地址必须是 https（明文 http 会被中间人改写字体）",
            BuiltinFont.DOWNLOAD_URL.startsWith("https://"),
        )
        assertTrue(
            "下载地址末段必须就是文件名：${BuiltinFont.DOWNLOAD_URL}",
            BuiltinFont.DOWNLOAD_URL.endsWith("/" + BuiltinFont.FILE_NAME),
        )
        // release tag 是长期地址，改名 / 删除会让已装用户的下载失效
        assertTrue(BuiltinFont.DOWNLOAD_URL.contains("font-lxgw-wenkai-v1.530"))
        assertTrue(BuiltinFont.DOWNLOAD_URL.startsWith("https://github.com/SunsetRNE/Branchbase-Android/"))
    }

    @Test
    fun `未安装时 isInstalled 为假`() {
        val root = createTempDir()
        assertFalse(BuiltinFont.isInstalled(root))
        val file = BuiltinFont.file(root)
        file.parentFile?.mkdirs()
        // 字节数不对（截断 / 占位）也不算装好
        file.writeBytes(ByteArray(8))
        assertFalse(BuiltinFont.isInstalled(root))
    }

    // ── 落盘协议 ─────────────────────────────────────────────────────────────

    @Test
    fun `成功时落盘并可识别为已安装`() {
        val payload = "branchbase-font-payload".toByteArray()
        val root = createTempDir()
        val temp = File(root, "font.part")
        val target = BuiltinFont.file(root)

        val outcome = BuiltinFont.installFromStream(
            input = ByteArrayInputStream(payload),
            temp = temp,
            target = target,
            expectedBytes = payload.size.toLong(),
            expectedSha256 = sha256(payload),
        )

        assertEquals(InstallOutcome.Installed, outcome)
        assertTrue("目标文件应存在", target.isFile)
        assertTrue("字节应逐字一致", target.readBytes().contentEquals(payload))
        assertFalse("临时文件必须清掉", temp.exists())
    }

    @Test
    fun `字节数不符时拒绝且不留残片`() {
        val payload = "short".toByteArray()
        val root = createTempDir()
        val temp = File(root, "font.part")
        val target = BuiltinFont.file(root)

        val outcome = BuiltinFont.installFromStream(
            input = ByteArrayInputStream(payload),
            temp = temp,
            target = target,
            expectedBytes = payload.size + 10L,
            expectedSha256 = sha256(payload),
        )

        assertEquals(InstallOutcome.Failed(BuiltinFont.Reason.SIZE), outcome)
        assertFalse("失败不能留下半截文件", target.exists())
        assertFalse("临时文件必须清掉", temp.exists())
    }

    @Test
    fun `摘要不符时拒绝且不留残片`() {
        val payload = "branchbase-font-payload".toByteArray()
        val root = createTempDir()
        val temp = File(root, "font.part")
        val target = BuiltinFont.file(root)

        val outcome = BuiltinFont.installFromStream(
            input = ByteArrayInputStream(payload),
            temp = temp,
            target = target,
            expectedBytes = payload.size.toLong(),
            expectedSha256 = sha256("another payload".toByteArray()),
        )

        assertEquals(InstallOutcome.Failed(BuiltinFont.Reason.CHECKSUM), outcome)
        assertFalse(target.exists())
        assertFalse(temp.exists())
    }

    @Test
    fun `读流中断归 NETWORK`() {
        val root = createTempDir()
        val temp = File(root, "font.part")
        val target = BuiltinFont.file(root)
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("boom")
            override fun read(b: ByteArray, off: Int, len: Int): Int = throw IOException("boom")
        }

        val outcome = BuiltinFont.installFromStream(
            input = broken,
            temp = temp,
            target = target,
            expectedBytes = 1024L,
            expectedSha256 = sha256(ByteArray(1024)),
        )

        assertEquals(InstallOutcome.Failed(BuiltinFont.Reason.NETWORK), outcome)
        assertFalse(target.exists())
        assertFalse(temp.exists())
    }

    @Test
    fun `写不进去归 STORAGE`() {
        val root = createTempDir()
        // 让 dir 的父级是个普通文件：mkdirs 失败 → rename / copy 都落不下来
        val blocker = File(root, "fonts")
        blocker.parentFile?.mkdirs()
        blocker.writeText("not a directory")
        val temp = File(root, "font.part")
        val payload = "branchbase-font-payload".toByteArray()

        val outcome = BuiltinFont.installFromStream(
            input = ByteArrayInputStream(payload),
            temp = temp,
            target = BuiltinFont.file(root),
            expectedBytes = payload.size.toLong(),
            expectedSha256 = sha256(payload),
        )

        assertEquals(InstallOutcome.Failed(BuiltinFont.Reason.STORAGE), outcome)
        assertFalse(temp.exists())
    }

    @Test
    fun `进度回调从 0 递增到总字节`() {
        val payload = ByteArray(200_000) { (it % 251).toByte() }
        val root = createTempDir()
        val seen = mutableListOf<Long>()

        val outcome = BuiltinFont.installFromStream(
            input = ByteArrayInputStream(payload),
            temp = File(root, "font.part"),
            target = BuiltinFont.file(root),
            expectedBytes = payload.size.toLong(),
            expectedSha256 = sha256(payload),
            onProgress = { done, _ -> seen += done },
        )

        assertEquals(InstallOutcome.Installed, outcome)
        assertTrue("至少要汇报一次进度", seen.isNotEmpty())
        assertEquals("最后一次进度应等于总字节", payload.size.toLong(), seen.last())
        assertTrue("进度必须单调递增", seen.zipWithNext().all { (a, b) -> b > a })
    }

    // ── 工具 ────────────────────────────────────────────────────────────────

    private fun createTempDir(): File =
        File.createTempFile("branchbase-font", "").let { it.delete(); it.mkdirs(); it }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
