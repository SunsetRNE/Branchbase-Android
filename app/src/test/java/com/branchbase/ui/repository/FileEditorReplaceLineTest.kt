package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「替换行」（versionCode 834）在应用侧的接线钉子（源码级，套路同 [FileEditorReadOnlyModeTest]）。
 *
 * 工具弹窗里多一项「替换行」，排在「清空行」与「重复行」之间（清单 §3.4 的顺序）；只读模式下整个弹窗置灰（830 已钉）。
 */
class FileEditorReplaceLineTest {

    private fun code(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    @Test
    fun `工具弹窗里有替换行，排在清空行与重复行之间`() {
        val view = code("src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt")
        val items = view.substringAfter("private val EditorToolMenuItems: List<Pair<LineOp, Int>> = listOf(").substringBefore(")")
        val clear = items.indexOf("LineOp.CLEAR_LINE to R.string.editor_op_clear_line")
        val replace = items.indexOf("LineOp.REPLACE_LINE to R.string.editor_op_replace_line")
        val duplicate = items.indexOf("LineOp.DUPLICATE_LINE to R.string.editor_op_duplicate_line")
        assertTrue("有清空行", clear >= 0)
        assertTrue("替换行排在清空行之后", replace > clear)
        assertTrue("替换行排在重复行之前", duplicate > replace)
    }

    @Test
    fun `文案键在十份 strings 与抽取表里都在`() {
        val key = "editor_op_replace_line"
        listOf("", "-en", "-ja", "-ko", "-fr", "-es", "-ru", "-ar", "-id", "-b+zh+Hant").forEach { suffix ->
            val file = File("src/main/res/values$suffix/strings.xml")
            assertTrue("${file.path} 里缺 $key", file.readText().contains("""<string name="$key">"""))
        }
        assertTrue("抽取表里缺 $key", File("../tools/i18n/strings.tsv").readText().contains("\t$key"))
    }
}
