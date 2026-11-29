package com.branchbase.ui.theme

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
}
