package com.branchbase.ui.theme

import com.branchbase.uikit.theme.iconTap
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 源码级钉子：profile 必须在 `setContent` 之前初始化，并在根组合下发。
 * 少任何一处，`accessible` 构建都会退回标准版而不报错。
 */
class UiProfileWiringTest {

    private fun source(path: String) = File(path).readText()

    @Test
    fun `入口初始化 profile 并在根组合下发`() {
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        assertTrue(main.contains("UiProfileRuntime.init(BuildConfig.UI_PROFILE)"))
        assertTrue(main.contains("LocalDensity provides"))
        assertTrue(main.contains("LocalUiProfile provides"))
    }

    @Test
    fun `iconTap 在 accessible 下补最小触控目标`() {
        // B5b（versionCode 455）：iconTap 搬进 :ui-kit（共享 UI 底座；B7c 起包名收敛到 `com.branchbase.uikit.theme`），
        // 源码扫描的路径跟着搬
        val iconTap = source("../ui-kit/src/main/java/com/branchbase/uikit/theme/IconTap.kt")
        assertTrue(iconTap.contains("minimumInteractiveComponentSize"))
        assertTrue(iconTap.contains("minTouchTargetDp >= 48"))
    }

    @Test
    fun `主题按 profile 选择高对比板`() {
        // B4c2：主题层搬进 `:ui-kit`（B7c 起包名收敛到 `com.branchbase.uikit.theme`），源码扫描的路径跟着搬
        val theme = source("../ui-kit/src/main/java/com/branchbase/uikit/theme/Theme.kt")
        assertTrue(theme.contains("UiProfileRuntime.current.tokens.highContrast"))
        assertTrue(theme.contains("LightHighContrastPalette"))
        assertTrue(theme.contains("DarkHighContrastPalette"))
    }
}
