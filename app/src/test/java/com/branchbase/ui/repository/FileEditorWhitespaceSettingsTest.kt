package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空白符可视化（versionCode 832）在应用侧的接线钉子（源码级，套路同 [FileEditorReadOnlyModeTest]）。
 *
 * 设置页「辅助显示」里的两行开关 → 落盘 → 文件页传给编辑器；「隐藏单个空格」依赖上一项，上一项关着时置灰。
 */
class FileEditorWhitespaceSettingsTest {

    private fun code(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    @Test
    fun `设置页辅助显示分组里有两行开关`() {
        val screen = code("src/main/java/com/branchbase/ui/repository/EditorSettingsScreen.kt")
        val group = screen.substringAfter("stringResource(R.string.editor_settings_group_display)")
            .substringBefore("stringResource(R.string.editor_settings_group_tools)")
        assertTrue(
            "显示空白符号",
            group.contains("name = stringResource(R.string.editor_settings_show_whitespace)") &&
                group.contains("checked = settings.showWhitespace") &&
                group.contains("it.copy(showWhitespace = v)"),
        )
        assertTrue(
            "隐藏单个空格",
            group.contains("name = stringResource(R.string.editor_settings_hide_single_spaces)") &&
                group.contains("checked = settings.hideSingleSpaces") &&
                group.contains("it.copy(hideSingleSpaces = v)"),
        )
        assertTrue("依赖上一项：上一项关着时置灰", group.contains("enabled = settings.showWhitespace"))
    }

    @Test
    fun `文件页把两项传给编辑器`() {
        val view = code("src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt")
        assertTrue(
            view.contains("showWhitespace = editorSettings.showWhitespace,") &&
                view.contains("hideSingleSpaces = editorSettings.hideSingleSpaces,"),
        )
    }

    @Test
    fun `文案键在十份 strings 与抽取表里都在`() {
        listOf("editor_settings_show_whitespace", "editor_settings_hide_single_spaces").forEach { key ->
            listOf("", "-en", "-ja", "-ko", "-fr", "-es", "-ru", "-ar", "-id", "-b+zh+Hant").forEach { suffix ->
                val file = File("src/main/res/values$suffix/strings.xml")
                assertTrue("${file.path} 里缺 $key", file.readText().contains("""<string name="$key">"""))
            }
            assertTrue("抽取表里缺 $key", File("../tools/i18n/strings.tsv").readText().contains("\t$key"))
        }
    }
}
