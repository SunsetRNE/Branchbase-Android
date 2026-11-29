package com.branchbase.ui.settings

import com.branchbase.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体档位的解析与落盘约定。
 *
 * 钉住四件事：① 缺键 / 脏值一律回落调用方给的 fallback（规范 §8.2，禁止抛异常）；
 * ② 旧值 `SYSTEM` / `WENKAI` 仍可读（升级不丢用户设置）；③ 导入项只认 `IMPORTED:<12 位十六进制>`
 * 这一种形状；④ 构建期默认的短名（`system` / `wenkai`）与落盘名是两套，不能混用。
 */
class FontPickTest {

    @Test
    fun `缺键与脏值都回落 fallback`() {
        assertEquals(FontPick.Wenkai, FontPick.parse(null, FontPick.Wenkai))
        assertEquals(FontPick.Wenkai, FontPick.parse("", FontPick.Wenkai))
        assertEquals(FontPick.System, FontPick.parse("serif", FontPick.System))
        assertEquals(FontPick.System, FontPick.parse("imported:abc", FontPick.System))
    }

    @Test
    fun `旧值原样可读`() {
        assertEquals(FontPick.System, FontPick.parse("SYSTEM", FontPick.Wenkai))
        assertEquals(FontPick.Wenkai, FontPick.parse("WENKAI", FontPick.System))
        assertEquals(FontPick.Wenkai, FontPick.parse(" WENKAI ", FontPick.System))
    }

    @Test
    fun `导入项按 id 解析且形状不对时回落`() {
        val id = "0123456789ab"
        assertEquals(FontPick.Imported(id), FontPick.parse("IMPORTED:$id", FontPick.System))
        // 大小写/长度/非法字符都不是合法 id：宁可回落，也不要拿它去拼文件路径
        assertEquals(FontPick.System, FontPick.parse("IMPORTED:0123456789AB", FontPick.System))
        assertEquals(FontPick.System, FontPick.parse("IMPORTED:../etc/passwd", FontPick.System))
        assertEquals(FontPick.System, FontPick.parse("IMPORTED:0123", FontPick.System))
    }

    @Test
    fun `落盘串可逆`() {
        listOf(FontPick.System, FontPick.Wenkai, FontPick.Imported("0123456789ab")).forEach { pick ->
            assertEquals(pick, FontPick.parse(pick.storeName(), FontPick.System))
        }
    }

    @Test
    fun `构建期默认按短名解析`() {
        assertEquals(FontPick.Wenkai, FontPick.fromBuildId("wenkai"))
        assertEquals(FontPick.Wenkai, FontPick.fromBuildId(" WENKAI "))
        assertEquals(FontPick.System, FontPick.fromBuildId("system"))
        assertEquals(FontPick.System, FontPick.fromBuildId(null))
        assertEquals(FontPick.System, FontPick.fromBuildId("serif"))
    }

    @Test
    fun `构建期默认确实接到了 BuildConfig`() {
        assertTrue(
            "DEFAULT_FONT 只认 system / wenkai，收到：${BuildConfig.DEFAULT_FONT}",
            BuildConfig.DEFAULT_FONT.trim().lowercase() in setOf("system", "wenkai"),
        )
        assertEquals(FontPick.fromBuildId(BuildConfig.DEFAULT_FONT), buildDefaultFont())
    }

    @Test
    fun `键名被钉住`() {
        assertEquals("font_choice", SettingsKeys.FONT_CHOICE)
    }
}
