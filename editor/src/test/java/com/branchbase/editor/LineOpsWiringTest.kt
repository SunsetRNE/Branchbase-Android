package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行操作**接线**的钉子（versionCode 733）：算法本身由 `LineOpsTest` 钉，
 * 这里钉它与编辑器、句柄之间那几处「忘了接也照样编译」的环节。
 */
class LineOpsWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `视图按结果改文本并写剪贴板`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "按纯函数的结果替换那一段",
            view.contains("val result = LineOps.apply(") &&
                view.contains("editable.toString(),") &&
                view.contains("editText.selectionStart,") &&
                view.contains("editText.selectionEnd,"),
        )
        assertTrue(
            "复制 / 剪切要写进剪贴板",
            view.contains("setPrimaryClip(ClipData.newPlainText(CLIP_LABEL, text))"),
        )
        assertTrue(
            "行操作各记一条可撤销的编辑，不与前后的输入并在一起",
            view.contains("programmaticEditPending = true") &&
                view.contains("!programmaticEditPending && now - lastEditAt <= MERGE_WINDOW_MS"),
        )
    }

    @Test
    fun `替换行读剪贴板，其余行操作不读`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue("只有替换行读剪贴板", view.contains("if (op == LineOp.REPLACE_LINE) readClipboard() else null"))
        val read = view.substringAfter("private fun readClipboard(): String? {").substringBefore("private fun ")
        assertTrue(
            "取第一条并 coerceToText",
            read.contains("manager.primaryClip") && read.contains("clip.getItemAt(0).coerceToText(context)?.toString()"),
        )
        assertTrue("剪贴板里没有文本就是 null", read.contains("if (clip.itemCount <= 0) return null"))
    }

    @Test
    fun `句柄把行操作露给页面`() {
        assertTrue(
            "页面经句柄调行操作",
            source("EditorController.kt").contains("fun runLineOp(op: LineOp)"),
        )
    }
}
