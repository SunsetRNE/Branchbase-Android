package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 只读模式（versionCode 830）的接线钉子（源码级，套路同 [FileEditorWiringTest]）。
 *
 * 「更多」列表里的开关 → 编辑器只读；会改正文的入口（撤销 / 重做 / 工具弹窗 / 搜索里的替换 / 符号栏）一起关掉。
 * 少接一处编译不报、测试不红，只有真机上手指点下去才知道。
 */
class FileEditorReadOnlyModeTest {

    private fun code(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    private val viewerPath = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"
    private val sheetPath = "src/main/java/com/branchbase/ui/repository/FileViewerViewModes.kt"

    @Test
    fun `只读锁接进编辑器`() {
        val view = code(viewerPath)
        assertTrue("开关按文件记，换文件复位", view.contains("var readOnlyLock by remember(path) { mutableStateOf(false) }"))
        assertTrue("能不能改 = 编辑两段且没上锁", view.contains("val editable = viewMode.group == FileViewGroup.EDIT && !readOnlyLock"))
        assertTrue("编辑器只读", view.contains("readOnly = !editable"))
    }

    @Test
    fun `会改正文的入口在只读模式下一起关掉`() {
        val view = code(viewerPath)
        assertTrue("撤销", view.contains("val canUndo = editorController.canUndo && editable"))
        assertTrue("重做", view.contains("val canRedo = editorController.canRedo && editable"))
        assertTrue("工具弹窗", view.contains("EditorToolMenu(onRun = { editorController.runLineOp(it) }, enabled = canAct && editable, showToggleComment = canToggleComment)"))
        assertTrue("搜索里的替换", view.contains("canReplace = editable"))
        assertTrue("符号栏不画", view.contains("if (editable && editorSettings.symbolBar)"))
        assertTrue("收起键盘", view.contains("LaunchedEffect(editable) {") && view.contains("if (!editable) keyboard?.hide()"))
    }

    @Test
    fun `更多列表里的开关带着勾`() {
        val view = code(viewerPath)
        assertTrue(
            "动作项：文案键 + 锁图标 + 勾跟着开关",
            view.contains("labelRes = R.string.editor_read_only") &&
                view.contains("icon = BranchbaseIcons.Filled.Lock") &&
                view.contains("checked = readOnlyLock") &&
                view.contains("{ readOnlyLock = !readOnlyLock }"),
        )
        val sheet = code(sheetPath)
        assertTrue("动作项带勾字段", sheet.contains("val checked: Boolean = false"))
        assertTrue("行尾画勾", sheet.contains("if (action.checked) {") && sheet.contains("BranchbaseIcons.Filled.Check"))
    }

    @Test
    fun `文案键在十份 strings 与抽取表里都在`() {
        listOf("", "-en", "-ja", "-ko", "-fr", "-es", "-ru", "-ar", "-id", "-b+zh+Hant").forEach { suffix ->
            val file = File("src/main/res/values$suffix/strings.xml")
            assertTrue("${file.path} 里缺 editor_read_only", file.readText().contains("""<string name="editor_read_only">"""))
        }
        assertTrue("抽取表里缺 editor_read_only", File("../tools/i18n/strings.tsv").readText().contains("\teditor_read_only"))
    }
}
