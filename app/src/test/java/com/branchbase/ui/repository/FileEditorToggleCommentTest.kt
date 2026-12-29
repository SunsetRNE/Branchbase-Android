package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「切换注释」（versionCode 835）在应用侧的接线钉子（源码级，套路同 [FileEditorReadOnlyModeTest]）。
 *
 * 「切换注释」是按语法条件出现的工具项：文件匹配到的语种有注释语法才出现（JSON、认不出语种、「纯文本」时没有），
 * 排在行操作之后；设置页关掉这个语种的高亮不影响它。
 */
class FileEditorToggleCommentTest {

    private fun code(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    private val view = code("src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt")
    private val store = code("src/main/java/com/branchbase/ui/repository/EditorToolMenuStore.kt")

    @Test
    fun `切换注释是按语种条件出现的工具项，排在行操作之后`() {
        assertTrue(
            "注册表里标成条件项",
            store.contains("TOGGLE_COMMENT(\"comment.toggle\", R.string.editor_op_toggle_comment, BranchbaseIcons.AutoMirrored.Filled.Comment, conditional = true)"),
        )
        assertTrue("排在行操作之后", store.indexOf("OUTDENT(\"line.outdent\"") < store.indexOf("TOGGLE_COMMENT(\"comment.toggle\""))
        assertTrue("对应行操作", store.contains("TOGGLE_COMMENT -> LineOp.TOGGLE_COMMENT"))
        assertTrue("弹窗里按条件过滤", view.contains(".filter { !it.conditional || commentSupported }"))
        assertTrue("条件", view.contains("val canToggleComment = commentLanguage != null && CommentToggle.supports(commentLanguage)"))
        assertTrue("传给弹窗", view.contains("commentSupported = canToggleComment,"))
    }

    @Test
    fun `语种按文件后缀认，不受高亮开关牵连`() {
        assertTrue(
            "按后缀认语种，再过「语法选择」那一档",
            view.contains("if (viewMode.group == FileViewGroup.EDIT) syntaxChoice.resolve(EditorLanguage.forPath(path)) else null"),
        )
        assertTrue("传给编辑器", view.contains("commentLanguage = commentLanguage,"))
    }

    @Test
    fun `文案键在十份 strings 与抽取表里都在`() {
        val key = "editor_op_toggle_comment"
        listOf("", "-en", "-ja", "-ko", "-fr", "-es", "-ru", "-ar", "-id", "-b+zh+Hant").forEach { suffix ->
            val file = File("src/main/res/values$suffix/strings.xml")
            assertTrue("${file.path} 里缺 $key", file.readText().contains("""<string name="$key">"""))
        }
        assertTrue("抽取表里缺 $key", File("../tools/i18n/strings.tsv").readText().contains("\t$key"))
    }
}
