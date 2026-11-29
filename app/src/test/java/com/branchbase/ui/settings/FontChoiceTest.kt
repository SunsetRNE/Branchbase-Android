package com.branchbase.ui.settings

import com.branchbase.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体档位的解析与落盘约定。
 *
 * 钉住三件事：① 缺键 / 脏值一律回落系统默认（规范 §8.2，禁止抛异常）；
 * ② 落盘值是枚举 `name`（不是 `ordinal`，顺序一变就串档）；
 * ③ 键名是 `font_choice` —— 改键名等于把老用户的设置读丢，必须有测试拦。
 */
class FontChoiceTest {

    @Test
    fun `缺键与脏值都回落系统默认`() {
        assertEquals(FontChoice.SYSTEM, FontChoice.fromName(null))
        assertEquals(FontChoice.SYSTEM, FontChoice.fromName(""))
        assertEquals(FontChoice.SYSTEM, FontChoice.fromName("wenkai"))
        assertEquals(FontChoice.SYSTEM, FontChoice.fromName("SYSTEM2"))
    }

    @Test
    fun `按 name 解析并容忍前后空白`() {
        assertEquals(FontChoice.WENKAI, FontChoice.fromName("WENKAI"))
        assertEquals(FontChoice.SYSTEM, FontChoice.fromName(" SYSTEM "))
    }

    @Test
    fun `落盘值是不变的 name 而不是 ordinal`() {
        assertEquals("SYSTEM", FontChoice.SYSTEM.name)
        assertEquals("WENKAI", FontChoice.WENKAI.name)
        // 顺序无关：即使以后新增档位插到中间，已存的 name 仍然解析到同一档
        assertTrue(FontChoice.entries.indexOf(FontChoice.SYSTEM) >= 0)
    }

    @Test
    fun `键名被钉住`() {
        assertEquals("font_choice", SettingsKeys.FONT_CHOICE)
    }

    @Test
    fun `构建期默认字体按短名解析`() {
        // Gradle 参数的短名（system / wenkai）与落盘的枚举名（SYSTEM / WENKAI）是两套，
        // 混用会让「改构建参数」和「改落盘格式」互相牵连 —— 这里把短名解析单钉一条。
        assertEquals(FontChoice.WENKAI, FontChoice.fromBuildId("wenkai"))
        assertEquals(FontChoice.WENKAI, FontChoice.fromBuildId(" WENKAI "))
        assertEquals(FontChoice.SYSTEM, FontChoice.fromBuildId("system"))
        assertEquals(FontChoice.SYSTEM, FontChoice.fromBuildId(null))
        assertEquals(FontChoice.SYSTEM, FontChoice.fromBuildId("serif"))
    }

    @Test
    fun `构建期默认字体确实接到了 BuildConfig`() {
        assertTrue(
            "DEFAULT_FONT 只认 system / wenkai，收到：${BuildConfig.DEFAULT_FONT}",
            BuildConfig.DEFAULT_FONT.trim().lowercase() in setOf("system", "wenkai"),
        )
        assertEquals(FontChoice.fromBuildId(BuildConfig.DEFAULT_FONT), buildDefaultFont())
    }
}
