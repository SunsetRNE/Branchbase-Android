package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 撤销 / 重做**接线**的钉子（versionCode 729）：编辑栈本身由 `EditorHistoryTest` 钉，
 * 这里钉它与编辑器、组件、页面之间那几处「忘了接也照样编译」的环节。
 */
class EditorHistoryWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    private fun view() = source("BranchbaseEditorView.kt")

    private fun composable() = source("BranchbaseCodeEditor.kt")

    @Test
    fun `写回编辑栈时不能再记一条`() {
        // 撤销 / 重做自己改文本，文本监听照常触发 —— 不挡住的话，撤销一次反而多记一条「撤销」，
        // 下一次撤销就把它撤掉（看起来没反应），再下一次才退真正的内容。
        assertTrue(
            "写回必须包在 applyingHistory 闸门里",
            Regex("applyingHistory = true[\\s\\S]{0,900}?applyingHistory = false").containsMatchIn(view()),
        )
        assertTrue(
            "文本监听的三个回调都要看这道闸门",
            Regex("if \\(suppressUserChange \\|\\| applyingHistory( \\|\\| s == null)?\\) return").findAll(view()).count() >= 3,
        )
    }

    @Test
    fun `撤销与重做也要把文本变化上报给调用方`() {
        // 调用方拿着草稿：撤销了却不上报，页面里的草稿还是撤销前的内容，一保存又把撤销掉的东西写回去。
        assertTrue(
            "上报必须在「记不记栈」的判据之前",
            Regex("""onUserTextChanged\?\.invoke[\s\S]{0,240}?if \(suppressUserChange \|\| applyingHistory""")
                .containsMatchIn(view()),
        )
    }

    @Test
    fun `输入法合成要等合成标记消失再归并`() {
        // 框架是先改文本、后挂合成标记：afterTextChanged 里看不到标记，必须 post 出去再看。
        assertTrue(
            "归并前必须查合成标记",
            Regex("""BaseInputConnection\.getComposingSpanStart\(text\) != -1""").containsMatchIn(view()),
        )
        assertTrue("归并要 post 出去", Regex("post \\{ flushPendingEdits\\(\\) \\}").containsMatchIn(view()))
    }

    @Test
    fun `调用方换文本会清空撤销历史`() {
        assertTrue("整段换文本后旧历史作废", Regex("history\\.clear\\(\\)").containsMatchIn(view()))
    }

    @Test
    fun `组件把句柄接上并断开`() {
        val text = composable()
        assertTrue("工厂里接上", text.contains("controller.attach(this)"))
        assertTrue("释放时断开", text.contains("controller.detach(editor)"))
        assertTrue("句柄换实例时重新接", text.contains("editor.controller !== controller"))
    }
}
