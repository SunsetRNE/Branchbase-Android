package com.branchbase.ui.theme

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主题层的**接线**钉子（B4c2 起：`Theme.kt` / `ThemeRuntime.kt` 搬进 `:ui-kit`）。
 *
 * 纯函数判定（`ThemeMode.next` / `resolveDark` / `fromKey`）随代码搬进模块的 `ThemeModeTest`；
 * 这里只钉 `:app` 这一侧：启动时先装两个注入接口再 `init`、根组合 provide 模块的文案入口、
 * 设置页的三档单选与太阳图标开关、壳侧提供的落盘 / 显示名 / 字体家族、以及模块不碰的那些符号。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class ThemeWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun `启动时初始化_并在 setContent 之前`() {
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        val initAt = main.indexOf("ThemeRuntime.init(applicationContext)")
        val contentAt = main.indexOf("setContent {")
        assertTrue("MainActivity 必须初始化 ThemeRuntime", initAt >= 0)
        assertTrue(
            "ThemeRuntime 必须在 setContent 之前初始化（首帧就按存档档位画，别先闪一次跟随系统）",
            contentAt > initAt,
        )
    }

    @Test
    fun `注入接口必须在 init 之前装上`() {
        // B4c2：档位落盘与字体家族都是注入的（模块不碰偏好存储、不碰字体字节）。没装就 init 会读到
        // 内存兜底 —— 启动时按跟随系统画、设置页的写也落不到盘；顺序错了不会崩，只会「设置不生效」。
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        val settingsAt = main.indexOf("ThemeRuntime.settings = AppThemeSettings")
        val fontsAt = main.indexOf("ThemeRuntime.fonts = AppThemeFonts")
        val initAt = main.indexOf("ThemeRuntime.init(applicationContext)")
        assertTrue("MainActivity 必须把 AppThemeSettings 装进 ThemeRuntime", settingsAt >= 0)
        assertTrue("MainActivity 必须把 AppThemeFonts 装进 ThemeRuntime", fontsAt >= 0)
        assertTrue("必须先装注入接口再 init", settingsAt < initAt && fontsAt < initAt)
    }

    @Test
    fun `文案入口 provide 在根组合_且高于主题层`() {
        // 模块组合函数读文案靠 `LocalBrowseStrings`；provide 必须在 `BranchbaseTheme` **外面** ——
        // 登录引导（BrandMoment）里那两份嵌套的 `BranchbaseTheme` 也要读得到同一份。
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        val provideAt = main.indexOf("LocalBrowseStrings provides AppBrowseStrings")
        val themeAt = main.indexOf("BranchbaseTheme(mode = themeMode)")
        assertTrue("根组合必须 provide 模块的文案入口", provideAt >= 0)
        assertTrue("provide 必须在 BranchbaseTheme 之外（嵌套的主题层也要读得到）", provideAt < themeAt)
    }

    @Test
    fun `设置页用单选行_太阳图标走循环开关`() {
        val theme = source("src/main/java/com/branchbase/ui/settings/ThemeScreen.kt")
        assertTrue("主题必须是三档单选", theme.contains("ThemeMode.entries.forEachIndexed"))
        assertTrue("选中项必须来自运行时状态", theme.contains("ThemeRuntime.mode.collectAsState()"))
        assertTrue("写入口必须走 ThemeRuntime.set", theme.contains("ThemeRuntime.set(context, entry)"))
        val welcome = source("src/main/java/com/branchbase/ui/auth/WelcomeScreen.kt")
        assertTrue("登录页的太阳图标必须走循环开关", welcome.contains("ThemeRuntime.cycle(context)"))
    }

    // ── 壳侧提供的三件事（B4c2） ──

    @Test
    fun `壳提供档位落盘与显示名`() {
        val shell = source("src/main/java/com/branchbase/ui/theme/ThemeShell.kt")
        assertTrue("壳必须实现注入接口", shell.contains("object AppThemeSettings : ThemeSettings"))
        assertTrue("落盘键不变（老配置继续有效）", shell.contains("\"ui.theme.mode\""))
        assertTrue("读写走 AppPrefs 那一处", shell.contains("AppPrefs.get(context)"))
        assertTrue("显示名是壳侧扩展属性（枚举搬进模块后不带资源）", shell.contains("val ThemeMode.labelRes: Int"))
        // 三个档位各映射到一个资源
        listOf(
            "ThemeMode.SYSTEM -> R.string.theme_mode_system",
            "ThemeMode.LIGHT -> R.string.theme_mode_light",
            "ThemeMode.DARK -> R.string.theme_mode_dark",
        ).forEach { assertTrue("缺映射：$it", shell.contains(it)) }
    }

    @Test
    fun `壳提供字体家族`() {
        val shell = source("src/main/java/com/branchbase/ui/theme/ThemeShell.kt")
        assertTrue("壳必须实现注入接口", shell.contains("object AppThemeFonts : ThemeFonts"))
        assertTrue("家族按当前档位现取（初值同步）", shell.contains("FontRuntime.pick.value.composeFamily(context)"))
        assertTrue("档位变化流只当重算信号", shell.contains("FontRuntime.pick.map { }"))
    }

    @Test
    fun `中英两版字符串都齐`() {
        val ids = listOf(
            "theme_mode_system",
            "theme_mode_light",
            "theme_mode_dark",
            "theme_follow_system_desc",
        )
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")
        ids.forEach { id ->
            assertTrue("values/strings.xml 缺 $id", zh.contains("name=\"$id\""))
            assertTrue("values-en/strings.xml 缺 $id", en.contains("name=\"$id\""))
        }
    }

    // ── 模块边界（B4c2） ──

    @Test
    fun `模块侧的枚举不含资源`() {
        // 枚举在 :ui-kit（不带 labelRes）；:app 这边不许再出现第二份 ThemeMode 声明。
        val module = source("../ui-kit/src/main/java/com/branchbase/uikit/theme/Theme.kt")
        assertFalse("枚举不许再带 labelRes（模块不引用 R）", module.contains("val labelRes"))
        assertTrue("落盘读写走注入接口", module.contains("interface ThemeSettings"))
        assertTrue("字体家族走注入接口", module.contains("interface ThemeFonts"))
        assertFalse(
            ":app 里不许再有第二份 ThemeMode 声明（同包同名会撞 facade 类）",
            File("src/main/java/com/branchbase/ui/theme/Theme.kt").exists(),
        )
    }

    @Test
    fun `模块不碰资源类_偏好存储_字体字节与上层模块`() {
        // 主题层搬进 :ui-kit 时带了 `@StringRes labelRes`、`AppPrefs` 与 `FontRuntime` 三处耦合；
        // B4c2 把它们换成壳侧的扩展属性 + `ThemeSettings` / `ThemeFonts` 注入接口。
        // 源码扫描按字面量命中，KDoc 里也不能写（443 / 448 / 452 都踩过）—— 所以这条钉子留在 :app。
        listOf(
            "../ui-kit/src/main/java/com/branchbase/uikit/theme/Theme.kt",
            "../ui-kit/src/main/java/com/branchbase/uikit/theme/ThemeRuntime.kt",
            "../ui-kit/src/main/java/com/branchbase/uikit/theme/TypographyFamily.kt",
        ).forEach { path ->
            val module = source(path)
            listOf(
                "com.branchbase.R",
                "AppPrefs",
                "SessionRepository",
                "RustBridge",
                "ui.settings",
                "FontRuntime",
                "BuiltinFont",
                "UserFonts",
                "SettingsKeys",
                "com.branchbase.browse",
                "LocalBrowseStrings",
            ).forEach { forbidden ->
                assertFalse("$path 不许出现 $forbidden（模块只认注入接口）", module.contains(forbidden))
            }
        }
    }
}
