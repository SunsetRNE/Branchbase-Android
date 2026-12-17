package com.branchbase.core

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `:translate` 设置端口的壳接线钉子（versionCode 657）。
 *
 * 模块不再自带首选项文件（见 `:translate` 的 `TranslatePrefsPortTest`）；壳必须启动时把端口
 * 接到 `ui_settings.xml` 上 —— 漏接不会崩，只会让翻译设置永远停在进程内兜底、不落盘。
 */
class TranslatePrefsWiringTest {

    private fun source(path: String) = File(path).readText()

    @Test
    fun `启动时给_translate_注入设置落盘实现`() {
        val app = source("src/main/java/com/branchbase/BranchbaseApp.kt")
        assertTrue("启动时必须给 :translate 注入设置落盘实现", app.contains("TranslateSettings.installPrefs("))
    }

    @Test
    fun `壳实现落到_ui_settings`() {
        val impl = source("src/main/java/com/branchbase/translate/AppTranslatePrefs.kt")
        assertTrue("端口实现必须经 AppPrefs（ui_settings.xml）", impl.contains("AppPrefs.get(context)"))
        assertTrue(impl.contains(": TranslatePrefs"))
        assertFalse("端口实现不得绕过 AppPrefs 自开首选项文件", impl.contains("getSharedPreferences("))
    }

    @Test
    fun `翻译设置键在迁移白名单里_旧文件里的同名键会被清掉`() {
        // 这两条正是缺陷的成因：壳会把这批键复制进 ui_settings 再从旧文件删掉，
        // 所以模块**不能**再从旧文件读它们（只能经端口读 ui_settings）。
        assertTrue(AppPrefs.shouldMigrateKey("translate.enabled"))
        assertTrue(AppPrefs.shouldCleanLegacyKey("translate.enabled"))
        // API Key 是凭据：不复制、不清理，由 CredentialVault 迁进密文库
        assertFalse(AppPrefs.shouldMigrateKey("translate.deepseek.key"))
        assertFalse(AppPrefs.shouldCleanLegacyKey("translate.deepseek.key"))
    }
}
