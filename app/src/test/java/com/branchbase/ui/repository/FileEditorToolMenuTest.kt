package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 工具弹窗自定义（versionCode 836）在应用侧的接线钉子（源码级，套路同 [FileEditorReadOnlyModeTest]；清单 §7.2 – §7.4）。
 *
 * 注册表 → 落盘 → 工具弹窗每次打开现算；「自定义」固定垫底；「编辑工具菜单」页从弹窗与设置页两处进。
 */
class FileEditorToolMenuTest {

    private fun code(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    private val store = code("src/main/java/com/branchbase/ui/repository/EditorToolMenuStore.kt")
    private val view = code("src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt")
    private val screen = code("src/main/java/com/branchbase/ui/repository/EditorToolMenuScreen.kt")
    private val settings = code("src/main/java/com/branchbase/ui/repository/EditorSettingsScreen.kt")

    @Test
    fun `注册表：id 不重复，顺序对齐清单，条件项只有切换注释`() {
        val ids = Regex("""^\s+[A-Z_]+\("([a-z.]+)",""", RegexOption.MULTILINE).findAll(store).map { it.groupValues[1] }.toList()
        assertEquals("每个功能一个 id", ids.size, ids.toSet().size)
        assertTrue(
            "清单 §7.3 的可选功能都在",
            ids.containsAll(
                listOf(
                    "line.copy", "line.cut", "line.delete", "line.clear", "line.replace", "line.duplicate",
                    "line.uppercase", "line.lowercase", "line.indent", "line.outdent", "comment.toggle",
                    "action.search", "goto.line",
                ),
            ),
        )
        assertTrue(
            "替换行排在清空行与重复行之间",
            store.indexOf("CLEAR_LINE(\"line.clear\"") < store.indexOf("REPLACE_LINE(\"line.replace\"") &&
                store.indexOf("REPLACE_LINE(\"line.replace\"") < store.indexOf("DUPLICATE_LINE(\"line.duplicate\""),
        )
        assertTrue("切换注释排在行操作之后", store.indexOf("OUTDENT(\"line.outdent\"") < store.indexOf("TOGGLE_COMMENT(\"comment.toggle\""))
        assertEquals("条件项只有切换注释", 1, Regex("""conditional = true""").findAll(store).count())
        assertTrue(
            "搜索与转到指定行默认不上弹窗",
            store.contains("SEARCH(\"action.search\", R.string.action_search, BranchbaseIcons.Filled.Search, defaultOnMenu = false)") &&
                store.contains("GO_TO_LINE(\"goto.line\", R.string.editor_go_to_line, BranchbaseIcons.Filled.Bookmark, defaultOnMenu = false)"),
        )
        assertTrue("落盘键", code("../app/src/main/java/com/branchbase/ui/settings/SettingsKeys.kt").contains("const val EDITOR_TOOL_MENU = \"editor.tool_menu\""))
    }

    @Test
    fun `工具弹窗每次打开按注册表现算，自定义固定垫底`() {
        assertTrue("按修订号读落盘", view.contains("val onMenu = remember(revision) { EditorToolMenuStore.load(context) }"))
        assertTrue(
            "只画放上弹窗的，再过滤条件不满足的",
            view.contains(".filter { onMenu[it] == true }") && view.contains(".filter { !it.conditional || commentSupported }"),
        )
        assertTrue(
            "自定义固定垫底、不参与开关",
            view.contains("Text(stringResource(R.string.editor_tool_menu_customize))") &&
                view.contains("BranchbaseIcons.Filled.Settings") &&
                view.contains("onCustomize()"),
        )
        assertTrue(
            "入口进「编辑工具菜单」页",
            view.contains("onCustomize = { page = FilePage.ToolMenu }") &&
                view.contains("is FilePage.ToolMenu -> {") &&
                view.contains("EditorToolMenuScreen(onBack = { page = FilePage.None })"),
        )
    }

    @Test
    fun `编辑工具菜单页：每行图标加名称加开关，条件项带问号，底部恢复默认`() {
        assertTrue(
            "每行：左图标 + 名称 + 右开关",
            screen.contains("ToolMenuFunction.entries.forEachIndexed") &&
                screen.contains("Icon(function.icon,") &&
                screen.contains("Switch("),
        )
        assertTrue("条件项常驻显示、名称后带问号", screen.contains("if (function.conditional) {") && screen.contains("\"?\","))
        assertTrue("点问号是一句说明", screen.contains("R.string.editor_tool_menu_condition_hint"))
        assertTrue("恢复默认", screen.contains("R.string.editor_tool_menu_reset") && screen.contains("EditorToolMenuStore.reset(context)"))
    }

    @Test
    fun `设置页里有编辑工具菜单入口`() {
        assertTrue(
            settings.contains("R.string.editor_settings_tool_menu") &&
                settings.contains("toolMenuPage = true") &&
                settings.contains("EditorToolMenuScreen(onBack = { toolMenuPage = false })"),
        )
    }

    @Test
    fun `文案键在十份 strings 与抽取表里都在`() {
        listOf(
            "editor_settings_tool_menu",
            "editor_tool_menu_customize",
            "editor_tool_menu_reset",
            "editor_tool_menu_condition_hint",
        ).forEach { key ->
            listOf("", "-en", "-ja", "-ko", "-fr", "-es", "-ru", "-ar", "-id", "-b+zh+Hant").forEach { suffix ->
                val file = File("src/main/res/values$suffix/strings.xml")
                assertTrue("${file.path} 里缺 $key", file.readText().contains("""<string name="$key">"""))
            }
            assertTrue("抽取表里缺 $key", File("../tools/i18n/strings.tsv").readText().contains("\t$key"))
        }
    }
}
