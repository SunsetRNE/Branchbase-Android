package com.branchbase.ui.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内置字体资产的**存在性与完整性**钉子。
 *
 * 为什么需要它：字体是 25MB 的二进制，`.gitignore`、LFS 配置、打包脚本任何一处出问题，
 * 首帧都不会崩 —— 只会静默退回系统字体（`Font(path)` 解析失败时 Compose 回落到默认族）。
 * 这种「功能没了但没人报错」的退化，只能靠一条廉价测试拦。
 *
 * 顺带钉住两条元数据：许可证必须随资产分发（OFL 义务），以及「资产路径」与
 * 「Web 路径末段」同名 —— 将来换字体文件时，两处名字不一致会让人以为字体没生效。
 */
class WenkaiFontAssetTest {

    private val font = File("src/main/assets/fonts/LXGWWenKaiScreen.ttf")
    private val license = File("src/main/assets/fonts/OFL.txt")

    @Test
    fun `字体资产存在且是完整 TTF`() {
        assertTrue("字体资产缺失：${font.absolutePath}", font.isFile)
        // v1.530 官方资产是 26,095,590 字节；低于 20MB 基本只可能是占位文件或下载截断
        assertTrue("字体资产只有 ${font.length()} 字节，疑似截断", font.length() > 20_000_000L)
        val magic = font.inputStream().use { it.readNBytes(4) }
        // 0x00010000 = TrueType 轮廓；"true" = Apple 旧式 sfnt 头；"OTTO" = CFF 轮廓
        val isSfnt = magic.contentEquals(byteArrayOf(0, 1, 0, 0)) ||
            String(magic, Charsets.US_ASCII) == "true" ||
            String(magic, Charsets.US_ASCII) == "OTTO"
        assertTrue("不是可识别的 TTF/OTF 容器：${magic.joinToString(",")}", isSfnt)
    }

    @Test
    fun `许可证随资产一起分发`() {
        assertTrue("缺少 assets/fonts/OFL.txt —— OFL 要求随字体分发许可证原文", license.isFile)
        val text = license.readText()
        assertTrue(text.contains("SIL OPEN FONT LICENSE"))
        assertTrue("许可证里应有上游版权行（LXGW）", text.contains("LXGW"))
    }

    @Test
    fun `资产路径与 Web 路径末段同名`() {
        assertEquals("fonts/LXGWWenKaiScreen.ttf", WENKAI_FONT_ASSET)
        assertTrue(WENKAI_WEB_PATH.endsWith("/LXGWWenKaiScreen.ttf"))
        assertTrue(WENKAI_WEB_URL.startsWith("https://"))
        assertTrue(WENKAI_WEB_URL.contains(WENKAI_WEB_HOST))
        // file:// 会被正文页的 allowFileAccess=false 拦掉，且跨源字体还要 CORS
        assertTrue(!WENKAI_WEB_URL.startsWith("file:"))
    }
}
