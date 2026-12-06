package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 391 收口时漏掉的三处动效（issue #3 P0-5 残留）必须在 `MotionRuntime` 之下。
 *
 * 这三处的共同点是**不在页面切换链上**，所以 391 的页面级/元素级收口没有覆盖到：
 * - `GlassBar` 松手后整条栏滑回原位（`.animateTo(0f, spring(...))`）；
 * - `CountBadge` 未读角标的缩放淡入淡出（`ElementMotion.BADGE_MS`）；
 * - `LiquidGlassDrag` 指针高光的按压淡入与位置跟随（`InteractiveHighlight`）。
 *
 * 它们都只在「用户刚在设置里把动效切到关闭 / 系统移除动画」之后才暴露 ——
 * 编译不报、运行不崩，只有盯着屏幕才发现「明明关了还在动」，所以钉在源码层。
 *
 * 零 `touchSlop` **不在**这里：按下即形变是有意保留的设计取舍（见
 * `review/issues-2-4-verification-2026-11-30.md` #3 P0-5），不是缺陷。
 */
class ResidualMotionRuntimeTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun `玻璃栏面板回位受运行时档位管`() {
        val src = source("src/main/java/com/branchbase/ui/navigation/GlassBar.kt")
        assertTrue(
            "GlassBar 必须读 MotionRuntime（否则关闭档下松手后整条栏还会滑回去）",
            src.contains("MotionRuntime.animates"),
        )
        assertTrue(
            "panelShiftAnimation 的回位规格必须按档位二选一",
            Regex(
                "panelShiftAnimation\\.animateTo\\(\\s*0f,\\s*" +
                    "if \\(MotionRuntime\\.animates\\) spring\\([^)]*\\) else tween\\(0\\)",
            ).containsMatchIn(src),
        )
        assertFalse(
            "不许再出现未接档位的 panelShiftAnimation 回位（旧写法：animateTo(0f, spring(...))）",
            Regex("panelShiftAnimation\\.animateTo\\(\\s*0f,\\s*spring\\(").containsMatchIn(src),
        )
    }

    @Test
    fun `未读角标时长走 MotionRuntime_duration`() {
        // 角标随底栏统一为悬浮形态搬进了自己的文件（CountBadge.kt），两种材质的栏共用这一份。
        val src = source("src/main/java/com/branchbase/ui/navigation/CountBadge.kt")
        assertTrue(
            "角标时长必须由 MotionRuntime.duration 换算（关闭 0ms / 系统缩放按比例）",
            src.contains("val badgeMs = MotionRuntime.duration(ElementMotion.BADGE_MS)"),
        )
        // 四处 enter/exit 都必须是同一个 badgeMs；写回常量就等于绕过档位
        val uses = Regex("(?:scaleIn|scaleOut|fadeIn|fadeOut)\\(tween\\(badgeMs\\)").findAll(src).count()
        assertTrue("角标的四个进出规格都要用 badgeMs，实际 $uses 处", uses == 4)
        assertFalse(
            "不许再直接把常量塞进 tween（旧写法：tween(ElementMotion.BADGE_MS)）",
            Regex("tween\\(ElementMotion\\.BADGE_MS\\)").containsMatchIn(src),
        )
    }

    @Test
    fun `指针高光的两个弹簧都过 motionSpec`() {
        val src = source("src/main/java/com/branchbase/ui/navigation/LiquidGlassDrag.kt")
        assertTrue(
            "InteractiveHighlight 的按压淡入必须过 motionSpec",
            src.contains("get() = motionSpec(spring(0.5f, 300f, 0.001f))"),
        )
        assertTrue(
            "位置跟随的弹簧必须过 motionSpec",
            src.contains("get() = motionSpec(spring(0.5f, 300f, Offset.VisibilityThreshold))"),
        )
        // 这两行是 InteractiveHighlight 里仅剩的裸 spring；再出现就说明有人把它写回去了
        assertFalse(
            "InteractiveHighlight 里不许再有裸 spring(0.5f, 300f, …)",
            Regex("AnimationSpec\\s*=\\s*spring\\(0\\.5f, 300f").containsMatchIn(src),
        )
    }
}
