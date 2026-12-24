package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「转到指定行」**接线**的钉子（versionCode 752）：算术由 `EditorScrollTest` 钉，
 * 这里钉它与编辑器、输入框、句柄之间那几处「忘了接也照样编译」的环节。
 *
 * 少接一处，真机上就是「点了没反应」「跳过去那一行不在屏上」或者「刚跳过去又被甩走」——
 * 编译不报、JVM 单测里没有 View，只有真机肉眼能看出来，所以按源码钉。
 */
class EditorGoToLineWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `跳过去要停掉甩动、摆光标、滚进视口、横向跟上`() {
        val view = source("BranchbaseEditorView.kt")
        listOf(
            // 甩动没停的话，下一帧又被甩回去
            "editText.stopFling()",
            "editText.setSelection(offset)",
            "revealRow(layout.getLineForOffset(offset))",
            // 不换行档：横向滚动条要跟到光标处
            "ensureCaretVisible()",
            // 行号从 1 起，越界夹到第一行 / 最后一行
            "val target = line.coerceIn(1, EditorLines.lineCount(text))",
            "EditorLines.offsetOfLine(text, target - 1)",
            // 纵向自己算（框架那条路被 computeScroll 的覆写挡着）
            "EditorScroll.revealScrollY(",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", view.contains(it)) }
        assertTrue(
            "输入框要提供停甩动的方法",
            source("CodeEditText.kt").contains("fun stopFling()"),
        )
    }

    @Test
    fun `句柄把行数与跳转露给页面`() {
        val controller = source("EditorController.kt")
        listOf(
            "var lineCount by mutableIntStateOf(1)",
            "fun goToLine(line: Int)",
            "view?.goToLine(line)",
            // 接上时先报一次行数（否则范围提示停在 1）
            "view.publishLineCount()",
        ).forEach { assertTrue("EditorController 缺 $it", controller.contains(it)) }
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "文本变了要重报行数",
            Regex("""override fun afterTextChanged[\s\S]{0,200}?publishLineCount\(\)""").containsMatchIn(view),
        )
        assertTrue(
            "调用方整段换文本后也要重报行数",
            Regex("""fun setTextFromCaller[\s\S]{0,900}?publishLineCount\(\)""").containsMatchIn(view),
        )
    }
}
