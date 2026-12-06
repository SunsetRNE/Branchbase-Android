package com.branchbase.ui.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 动效档位的**接线**钉子（B4c1 起：`MotionLevel` / `MotionRuntime` 搬进 `:ui-kit`）。
 *
 * 纯函数判定（`resolveMotionLevel`）随代码搬进模块的 `MotionLevelTest`；这里只钉 `:app` 这一侧：
 * 启动时先装注入接口再 `init`、回前台刷新系统缩放、设置页的三档单选、落盘键与中英字符串、
 * 以及壳侧提供的档位落盘与显示名。
 */
class MotionLevelWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun `启动时初始化_并在 setContent 之前`() {
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        val initAt = main.indexOf("MotionRuntime.init(applicationContext)")
        val contentAt = main.indexOf("setContent {")
        assertTrue("MainActivity 必须初始化 MotionRuntime", initAt >= 0)
        assertTrue(
            "MotionRuntime 必须在 setContent 之前初始化（首帧就按存档档位播，别先闪一次标准档）",
            contentAt > initAt,
        )
        assertTrue(
            "profile 必须先 init：effective 要把构建期 profile 一起算进去",
            main.indexOf("UiProfileRuntime.init(BuildConfig.UI_PROFILE)") < initAt,
        )
    }

    @Test
    fun `注入接口必须在 init 之前装上`() {
        // B4c1：档位的落盘读写是注入的（模块不碰偏好存储）。没装就 init 会读到内存兜底，
        // 启动时按标准档播、设置页的写也落不到盘 —— 顺序错了不会崩，只会「设置不生效」。
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        val settingsAt = main.indexOf("MotionRuntime.settings = AppMotionSettings")
        val initAt = main.indexOf("MotionRuntime.init(applicationContext)")
        assertTrue("MainActivity 必须把 AppMotionSettings 装进 MotionRuntime", settingsAt >= 0)
        assertTrue("必须先装注入接口再 init", settingsAt < initAt)
    }

    @Test
    fun `回前台刷新系统动画缩放`() {
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        assertTrue(
            "用户在系统设置里关掉动画后回到 App，必须现读一次 ANIMATOR_DURATION_SCALE",
            main.contains("MotionRuntime.refreshSystemScale(applicationContext)"),
        )
    }

    @Test
    fun `设置页用单选行而不是开关`() {
        val theme = source("src/main/java/com/branchbase/ui/settings/ThemeScreen.kt")
        assertTrue("动效档位必须是三档单选（关掉 / 减弱是两件事）", theme.contains("MotionLevel.entries.forEachIndexed"))
        assertTrue("选中项必须来自运行时状态", theme.contains("MotionRuntime.level.collectAsState()"))
        assertTrue("写入口必须走 MotionRuntime.set", theme.contains("MotionRuntime.set(context, entry)"))
        assertFalse(
            "不许再出现一个布尔动效开关（会与三档单选打架）",
            theme.contains("motionEnabled ="),
        )
    }

    @Test
    fun `存档键在 SettingsKeys 里声明`() {
        val keys = source("src/main/java/com/branchbase/ui/settings/SettingsKeys.kt")
        assertTrue(keys.contains("const val MOTION_LEVEL"))
        assertTrue(keys.contains("fun motionLevel(context: Context)"))
        assertTrue(keys.contains("fun setMotionLevel(context: Context"))
    }

    @Test
    fun `中英两版字符串都齐`() {
        val ids = listOf(
            "label_motion_group",
            "motion_level_standard",
            "motion_level_reduced",
            "motion_level_off",
            "motion_level_reduced_desc",
            "note_motion_system_off",
        )
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")
        ids.forEach { id ->
            assertTrue("values/strings.xml 缺 $id", zh.contains("name=\"$id\""))
            assertTrue("values-en/strings.xml 缺 $id", en.contains("name=\"$id\""))
        }
    }

    // ── 壳侧提供的两件事（B4c1） ──

    @Test
    fun `壳提供档位落盘与显示名`() {
        val shell = source("src/main/java/com/branchbase/ui/theme/MotionShell.kt")
        assertTrue("壳必须实现注入接口", shell.contains("object AppMotionSettings : MotionSettings"))
        assertTrue("读走 SettingsKeys 的唯一读写口", shell.contains("motionLevel(context)"))
        assertTrue("写走 SettingsKeys 的唯一读写口", shell.contains("setMotionLevel(context, level)"))
        assertTrue("显示名是壳侧扩展属性（枚举搬进模块后不带资源）", shell.contains("val MotionLevel.labelRes: Int"))
        // 三个档位各映射到一个资源，且与中英字符串对得上
        listOf(
            "MotionLevel.STANDARD -> R.string.motion_level_standard",
            "MotionLevel.REDUCED -> R.string.motion_level_reduced",
            "MotionLevel.OFF -> R.string.motion_level_off",
        ).forEach { assertTrue("缺映射：$it", shell.contains(it)) }
    }

    @Test
    fun `模块侧的档位不含资源`() {
        // 枚举在 :ui-kit（不带 labelRes）；:app 这边不许再出现第二份 MotionLevel 声明。
        val module = source("../ui-kit/src/main/java/com/branchbase/uikit/theme/MotionLevel.kt")
        assertFalse("枚举不许再带 labelRes（模块不引用 R）", module.contains("val labelRes"))
        assertTrue("落盘读写走注入接口", module.contains("interface MotionSettings"))
    }

    @Test
    fun `模块不碰资源类与偏好存储`() {
        // 枚举搬进 :ui-kit 时带了 `@StringRes labelRes` 与 ui.settings 的两个读写口；B4c1 把它们换成
        // 壳侧的扩展属性 + `MotionSettings` 注入接口。源码扫描按字面量命中，KDoc 里也不能写
        // （443 / 448 都踩过）—— 所以这条钉子留在 :app，扫模块的 main 源。
        val module = source("../ui-kit/src/main/java/com/branchbase/uikit/theme/MotionLevel.kt")
        listOf("com.branchbase.R", "AppPrefs", "SessionRepository", "RustBridge", "ui.settings")
            .forEach { assertFalse("MotionLevel.kt 不许出现 $it（模块只认 MotionSettings 注入接口）", module.contains(it)) }
    }
}
