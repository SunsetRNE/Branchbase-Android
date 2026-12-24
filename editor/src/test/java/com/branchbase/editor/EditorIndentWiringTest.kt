package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 自动缩进与 Tab **接线**的钉子（versionCode 735）：算法由 `EditorIndentTest` 钉，
 * 这里钉它与编辑器、输入框、符号栏之间那几处「忘了接也照样编译」的环节。
 */
class EditorIndentWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    private fun view() = source("BranchbaseEditorView.kt")

    @Test
    fun `软键盘递进来的换行符在输入连接上换成补好缩进的版本`() {
        val edit = source("CodeEditText.kt")
        listOf(
            "override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection?",
            "InputConnectionWrapper(base, true)",
            // 两条递文字的路都要换
            "override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean",
            "override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean",
            "return super.commitText(expanded, newCursorPosition)",
            "return super.setComposingText(expanded, newCursorPosition)",
            "return \"\\n\" + EditorIndent.leadingIndent(current, offset)",
        ).forEach { assertTrue("CodeEditText 缺 $it", edit.contains(it)) }
    }

    @Test
    fun `Tab 与回车由输入框拦下并驱动缩进`() {
        val edit = source("CodeEditText.kt")
        listOf(
            "override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean",
            "keyCode == KeyEvent.KEYCODE_TAB",
            "KeyEvent.KEYCODE_ENTER",
            "tab(event.isShiftPressed)",
            "enter()",
        ).forEach { assertTrue("CodeEditText 缺 $it", edit.contains(it)) }
        val view = view()
        listOf(
            "editText.onTabKey = ::applyTab",
            "editText.onTabKey = null",
            "editText.onEnterKey = ::applyEnter",
            "editText.onEnterKey = null",
            "EditorIndent.tab(text, editText.selectionStart, editText.selectionEnd, outdent)",
            // 回车：换行与缩进一次替换，光标落在末尾 —— 撤销栈里只记一条
            "val replacement = \"\\n\" + EditorIndent.leadingIndent(editable, start)",
            "editText.setSelection(start + replacement.length)",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", view.contains(it)) }
    }

    @Test
    fun `符号栏的 Tab 键走同一套规矩`() {
        assertTrue(
            "符号栏的 → 与键盘上的 Tab 必须是同一个算法",
            source("SymbolKeys.kt").contains(
                "if (key.insert == TAB) return EditorIndent.tab(text, selectionStart, selectionEnd, outdent = false)",
            ),
        )
    }
}
