package com.branchbase.ui.theme

import android.app.UiModeManager
import com.branchbase.uikit.theme.ThemeMode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 应用级夜间模式（`AppNightMode.kt`）的钉子。
 *
 * 为什么钉它：启动窗口由系统在进程启动前解析，只有把 App 档位同步成
 * `UiModeManager.setApplicationNightMode`，下一次冷启动才不会白闪
 * （2026-12-05 录屏：深色档 + 系统浅色白屏 ≈1.8 s）。三件事各一条：
 *
 * 1. 三档映射到正确的系统常量；
 * 2. 启动时（`BranchbaseApp`）按已存档位同步一次；
 * 3. 改档位时（`AppThemeSettings.write`）同步一次。
 */
class AppNightModeTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun `三档映射到系统夜间模式`() {
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, nightModeFor(ThemeMode.SYSTEM))
        assertEquals(UiModeManager.MODE_NIGHT_NO, nightModeFor(ThemeMode.LIGHT))
        assertEquals(UiModeManager.MODE_NIGHT_YES, nightModeFor(ThemeMode.DARK))
    }

    @Test
    fun `启动时按已存档位同步一次`() {
        val src = source("src/main/java/com/branchbase/BranchbaseApp.kt")
        assertTrue(
            "BranchbaseApp.onCreate 必须在任何 Activity 之前同步应用级夜间模式" +
                "（否则深色档 + 系统浅色每次冷启动都白一下）",
            src.contains("AppNightMode.apply(this, AppThemeSettings.read(this))"),
        )
    }

    @Test
    fun `改档位时同步下一次启动窗口`() {
        val src = source("src/main/java/com/branchbase/ui/theme/ThemeShell.kt")
        assertTrue(
            "AppThemeSettings.write 必须把新档位同步给系统（下一次启动窗口才按它解析）",
            src.contains("AppNightMode.apply(context, mode)"),
        )
    }

    @Test
    fun `交接帧期间不组合品牌名遮罩`() {
        val src = source("src/main/java/com/branchbase/ui/auth/WelcomeScreen.kt")
        assertTrue(
            "品牌名块必须在 name 进度 > 0 后才组合 —— 它的 58dp 同色遮罩会盖住 160dp 交接图标中段" +
                "（2026-12-05 录屏 193–227 帧）",
            src.contains("if (progress.name > 0f)"),
        )
    }
}
