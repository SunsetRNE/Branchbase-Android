package com.branchbase.uikit.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主题档位的单测（B4c2 起随 `Theme.kt` 搬进 `:ui-kit`）。
 *
 * 三档（跟随系统 / 浅色 / 深色）里最容易写错的三件事：
 * 1. `SYSTEM` 必须**真的**跟随系统，而不是被当成浅色；
 * 2. 循环顺序要让「太阳图标」每次点击都有可预期的变化；
 * 3. 脏值要能容错（老版本没有这个键、或被手改过）。
 *
 * 接线部分（`MainActivity` 先装注入接口再 `init`、壳侧落盘与显示名、模块不碰资源类 / 偏好存储 /
 * 字体字节）留在 `:app` 的 `ThemeWiringTest` —— 那些钉子读的是 `:app` 的源码与资源。
 */
class ThemeModeTest {

    @Test
    fun `跟随系统时结果取决于系统`() {
        assertTrue(ThemeMode.SYSTEM.resolveDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.resolveDark(systemDark = false))
    }

    @Test
    fun `强制档位忽略系统`() {
        assertFalse(ThemeMode.LIGHT.resolveDark(systemDark = true))
        assertTrue(ThemeMode.DARK.resolveDark(systemDark = false))
    }

    @Test
    fun `图标开关的循环顺序是系统到浅色到深色`() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.SYSTEM.next())
        assertEquals(ThemeMode.DARK, ThemeMode.LIGHT.next())
        assertEquals(ThemeMode.SYSTEM, ThemeMode.DARK.next())
    }

    @Test
    fun `脏值与老配置回落到跟随系统`() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(""))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("天知道"))
        // 存的是 storageKey 而不是枚举名：将来改枚举名不会让已存配置失效
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("light"))
    }

    // ── 模块边界（B4c2） ──

    @Test
    fun `落盘读写与字体家族都走注入接口`() {
        // 「模块不许碰资源类 / 偏好存储 / 字体字节」那条源码扫描钉子留在 `:app`（`ThemeWiringTest`）——
        // 扫描钉子按字面量命中，钉子自己写在被扫的模块里就会自触发。
        val theme = java.io.File("src/main/java/com/branchbase/uikit/theme/Theme.kt").readText()
        val runtime = java.io.File("src/main/java/com/branchbase/uikit/theme/ThemeRuntime.kt").readText()
        assertTrue(theme.contains("interface ThemeSettings"))
        assertTrue(theme.contains("interface ThemeFonts"))
        assertTrue(runtime.contains("var settings: ThemeSettings"))
        assertTrue(runtime.contains("var fonts: ThemeFonts"))
        assertTrue(runtime.contains("settings.read(context)"))
        assertTrue(runtime.contains("settings.write(context, mode)"))
    }
}
