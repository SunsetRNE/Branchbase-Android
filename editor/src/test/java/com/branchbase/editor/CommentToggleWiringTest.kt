package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 切换注释（versionCode 835）**接线**的钉子（源码级，套路同 [EditorGoToLineWiringTest]）。
 *
 * 逻辑本身由 [CommentToggleTest] 钉；这里钉它与编辑器、组件之间那几处「忘了接也照样编译」的环节：
 * 视图按调用方给的语种走纯函数、只读态拦下、组件把语种落到编辑器上。
 */
class CommentToggleWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    private val view = source("BranchbaseEditorView.kt")
    private val composable = source("BranchbaseCodeEditor.kt")

    @Test
    fun `视图里切换注释按调用方给的语种走纯函数`() {
        val fn = view.substringAfter("fun applyLineOp(op: LineOp) {").substringBefore("private fun copyToClipboard(")
        assertTrue("只读态拦下", fn.contains("if (appliedReadOnly != false) return"))
        assertTrue(
            "按语种切换",
            fn.contains("CommentToggle.toggle(commentLanguage, editable.toString(), editText.selectionStart, editText.selectionEnd)"),
        )
        assertTrue("纯函数说不用改就不动正文", fn.contains("if (toggled.changed) {"))
        assertTrue("记成一条可撤销的编辑", fn.contains("programmaticEditPending = true"))
        assertTrue(
            "语种由调用方给",
            view.contains("fun applyCommentLanguage(language: EditorLanguage?) {") && view.contains("commentLanguage = language"),
        )
    }

    @Test
    fun `组件把语种落到编辑器上`() {
        listOf("commentLanguage: EditorLanguage? = null,", "applyCommentLanguage(commentLanguage)").forEach {
            assertTrue("BranchbaseCodeEditor 缺 $it", composable.contains(it))
        }
    }
}
