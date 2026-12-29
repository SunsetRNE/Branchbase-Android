package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 符号栏标签页与编辑页（versionCode 837）在应用侧的接线钉子（源码级，套路同 [FileEditorToolMenuTest]；清单 §7.5 / §7.7）。
 *
 * 落盘 → 「编辑快捷功能栏」页 → 文件页按修订号重读，把布局、当前页与切页回调交给符号栏。
 */
class FileEditorSymbolBarTest {

    private fun code(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    private val store = code("src/main/java/com/branchbase/ui/repository/EditorSymbolBarStore.kt")
    private val view = code("src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt")
    private val screen = code("src/main/java/com/branchbase/ui/repository/EditorSymbolBarScreen.kt")
    private val settings = code("src/main/java/com/branchbase/ui/repository/EditorSettingsScreen.kt")
    private val settingsKeys = code("src/main/java/com/branchbase/ui/settings/SettingsKeys.kt")

    @Test
    fun `落盘在 ui_settings 的 editor_symbol_bar 键里，读失败回落出厂默认`() {
        listOf(
            "SettingsKeys.prefs(context).getString(SettingsKeys.EDITOR_SYMBOL_BAR, null)",
            "SymbolBarCodec.parse(",
            "?: default(context)",
            "SymbolBarLayout.default(context.getString(R.string.label_default))",
            "putString(SettingsKeys.EDITOR_SYMBOL_BAR, SymbolBarCodec.toJson(layout))",
            "revision++",
        ).forEach { assertTrue("EditorSymbolBarStore 缺 $it", store.contains(it)) }
        assertTrue("落盘键名", settingsKeys.contains("const val EDITOR_SYMBOL_BAR = \"editor.symbol_bar\""))
    }

    @Test
    fun `编辑页：标签页横排、3 × 7 网格、键位弹窗、恢复默认二次确认`() {
        listOf(
            "EditorSymbolBarStore.revision",
            "EditorSymbolBarStore.load(context)",
            // 标签页：新建（到上限为止）、重命名（不超过 4 个字）、删除（最后一个不许删）
            "if (layout.tabs.size < SymbolBarLayout.MAX_TABS)",
            "SymbolBarTab(context.getString(R.string.editor_symbol_bar_new_tab), emptyList())",
            "enabled = layout.tabs.size > 1",
            "it.take(SymbolBarLayout.MAX_NAME_LENGTH)",
            // 网格：固定 3 排 × 7 列，紧接在最后一个键后面的空位是「+」
            "for (row in 0 until SymbolBarLayout.ROWS)",
            "for (column in 0 until SymbolBarLayout.COLUMNS)",
            "key?.label ?: if (index == tab.keys.size) \"+\" else \"\"",
            // 键位弹窗：显示文本、插入内容、成对、删除
            "R.string.editor_symbol_bar_key_label",
            "R.string.editor_symbol_bar_key_insert",
            "R.string.editor_symbol_bar_key_paired",
            // 恢复默认要二次确认
            "R.string.editor_symbol_bar_reset_confirm",
            "EditorSymbolBarStore.reset(context)",
        ).forEach { assertTrue("EditorSymbolBarScreen 缺 $it", screen.contains(it)) }
    }

    @Test
    fun `每次改动都整份落盘`() {
        assertTrue(
            "改标签页 / 改键位 / 删除键位都走同一个写入口",
            screen.contains("fun saveTabs(tabs: List<SymbolBarTab>) = EditorSymbolBarStore.save(context, SymbolBarLayout(tabs))"),
        )
    }

    @Test
    fun `设置页入口在符号栏总开关关掉时置灰`() {
        assertTrue(settings.contains("EditorSymbolBarScreen(onBack = { symbolBarPage = false })"))
        assertTrue(
            "入口行要跟着总开关置灰",
            settings.contains(
                "name = stringResource(R.string.editor_settings_symbol_bar_edit),\n                        enabled = settings.symbolBar,",
            ),
        )
    }

    @Test
    fun `文件页把布局、当前页与切页回调交给符号栏`() {
        listOf(
            "val symbolBarLayout = remember(EditorSymbolBarStore.revision) { EditorSymbolBarStore.load(context) }",
            "var symbolBarTab by remember { mutableIntStateOf(0) }",
            "layout = symbolBarLayout,",
            "activeTab = symbolBarTab.coerceIn(0, symbolBarLayout.tabs.lastIndex),",
            "onTabChange = { symbolBarTab = it },",
        ).forEach { assertTrue("文件页漏接了：$it", view.contains(it)) }
    }

    @Test
    fun `新文案十份语言与抽取表都有`() {
        val keys = listOf(
            "editor_settings_symbol_bar_edit",
            "editor_symbol_bar_new_tab",
            "editor_symbol_bar_rename",
            "editor_symbol_bar_tab_name",
            "editor_symbol_bar_keys",
            "editor_symbol_bar_key_edit",
            "editor_symbol_bar_key_new",
            "editor_symbol_bar_key_label",
            "editor_symbol_bar_key_insert",
            "editor_symbol_bar_key_paired",
            "editor_symbol_bar_key_paired_hint",
            "editor_symbol_bar_reset_confirm",
        )
        val tsv = File("../tools/i18n/strings.tsv").readText()
        keys.forEach { key ->
            listOf("", "-en", "-ja", "-ko", "-fr", "-es", "-ru", "-ar", "-id", "-b+zh+Hant").forEach { suffix ->
                val file = File("src/main/res/values$suffix/strings.xml")
                assertTrue("${file.name} 里缺 $key（$suffix）", file.readText().contains("name=\"$key\""))
            }
            assertTrue("抽取表里缺 $key", tsv.contains("\t$key"))
        }
    }
}
