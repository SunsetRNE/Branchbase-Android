package com.branchbase.ui.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 运行时动效档位的钉子。
 *
 * JVM 单测里没有 `Context`（`MotionRuntime.init` 调不了），所以把**判定**抽成纯函数
 * [resolveMotionLevel] 测住；接线部分用源码级钉子（与本仓其它 `*WiringTest` 同一套路）。
 */
class MotionLevelTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    // ── 存档值 ──

    @Test
    fun `档位按 storageKey 解析_缺失或脏值回落标准`() {
        assertEquals(MotionLevel.STANDARD, MotionLevel.fromKey(null))
        assertEquals(MotionLevel.STANDARD, MotionLevel.fromKey(""))
        assertEquals(MotionLevel.STANDARD, MotionLevel.fromKey("STANDARD"))
        assertEquals(MotionLevel.STANDARD, MotionLevel.fromKey("turbo"))
        assertEquals(MotionLevel.REDUCED, MotionLevel.fromKey("reduced"))
        assertEquals(MotionLevel.OFF, MotionLevel.fromKey("off"))
    }

    @Test
    fun `存的是短名不是 ordinal_顺序变了也不串档`() {
        // `SettingsKeys` 文件头 §8.2：枚举落盘存 name / storageKey，不存 ordinal。
        // 这里钉住「档位名是显示顺序无关的短名」：将来插入第四档、调整顺序都不会改变老存档的含义。
        assertEquals("standard", MotionLevel.STANDARD.storageKey)
        assertEquals("reduced", MotionLevel.REDUCED.storageKey)
        assertEquals("off", MotionLevel.OFF.storageKey)
    }

    // ── 三源取最严 ──

    @Test
    fun `accessible profile 恒关_用户档位不解除`() {
        MotionLevel.entries.forEach { saved ->
            assertEquals(
                "profile 不允许动效时，$saved 也不该让动效回来",
                MotionLevel.OFF,
                resolveMotionLevel(profileAllowsMotion = false, saved = saved, systemScale = 1f),
            )
        }
    }

    @Test
    fun `系统移除动画时恒关_否则是「我明明关了还在动」`() {
        MotionLevel.entries.forEach { saved ->
            assertEquals(
                MotionLevel.OFF,
                resolveMotionLevel(profileAllowsMotion = true, saved = saved, systemScale = 0f),
            )
        }
    }

    @Test
    fun `系统动画缩放小于 1 时落到减弱档`() {
        assertEquals(
            MotionLevel.REDUCED,
            resolveMotionLevel(profileAllowsMotion = true, saved = MotionLevel.STANDARD, systemScale = 0.5f),
        )
    }

    @Test
    fun `正常时档位就是用户选的那一档`() {
        assertEquals(
            MotionLevel.STANDARD,
            resolveMotionLevel(profileAllowsMotion = true, saved = MotionLevel.STANDARD, systemScale = 1f),
        )
        assertEquals(
            MotionLevel.REDUCED,
            resolveMotionLevel(profileAllowsMotion = true, saved = MotionLevel.REDUCED, systemScale = 1f),
        )
        assertEquals(
            MotionLevel.OFF,
            resolveMotionLevel(profileAllowsMotion = true, saved = MotionLevel.OFF, systemScale = 1f),
        )
    }

    // ── 接线（源码级） ──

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
}
