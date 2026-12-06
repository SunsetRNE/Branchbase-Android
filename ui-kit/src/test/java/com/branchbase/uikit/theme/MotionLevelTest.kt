package com.branchbase.uikit.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 运行时动效档位的**纯函数**钉子（B4c1 起随 `MotionLevel.kt` 搬进 `:ui-kit`）。
 *
 * JVM 单测里没有 `Context`（`MotionRuntime.init` 调不了），所以把**判定**抽成纯函数
 * [resolveMotionLevel] 测住；接线部分（`MainActivity` / 设置页 / 落盘键 / 字符串）留在 `:app` 的
 * `MotionLevelWiringTest` —— 那些钉子读的是 `:app` 的源码与资源。
 */
class MotionLevelTest {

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
                "系统把动画缩放调成 0 时，$saved 也不该让动效回来",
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

    // ── 模块边界（B4c1） ──

    @Test
    fun `落盘读写走注入接口`() {
        // 「模块不许碰资源类与偏好存储」那条源码扫描钉子留在 `:app`（`MotionLevelWiringTest`）——
        // 扫描钉子按字面量命中，钉子自己写在被扫的模块里就会自触发。
        val src = java.io.File("src/main/java/com/branchbase/uikit/theme/MotionLevel.kt").readText()
        assertEquals(true, src.contains("interface MotionSettings"))
        assertEquals(true, src.contains("var settings: MotionSettings"))
        assertEquals(true, src.contains("saved = settings.read(context)"))
        assertEquals(true, src.contains("settings.write(context, level)"))
    }
}
