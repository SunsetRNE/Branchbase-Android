package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 位置历史（versionCode 831）**接线**的钉子（源码级，套路同 [EditorGoToLineWiringTest]）。
 *
 * 逻辑本身由 [EditorJumpHistoryTest] 钉；这里钉它与编辑器、句柄之间那几处「忘了接也照样编译」的环节：
 * 跳转前记一笔、回退 / 前进只挪光标不改文本、自己挪光标 / 打字 / 换正文时历史跟着变、句柄拿得到能不能回退。
 */
class EditorJumpHistoryWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    private val view = source("BranchbaseEditorView.kt")
    private val controller = source("EditorController.kt")

    @Test
    fun `转到指定行与搜索定位跳走之前先记一笔`() {
        assertTrue(
            "转到指定行：摆光标之前记",
            Regex("""val offset = EditorLines\.offsetOfLine\(text, target - 1\)\s+recordJump\(offset\)\s+editText\.stopFling\(\)""")
                .containsMatchIn(view),
        )
        val next = view.substringAfter("fun findNext() {").substringBefore("fun findPrevious() {")
        val previous = view.substringAfter("fun findPrevious() {").substringBefore("/**")
        assertTrue("搜索的下一处算一次跳转", next.contains("selectCurrentMatch(jump = true)"))
        assertTrue("搜索的上一处算一次跳转", previous.contains("selectCurrentMatch(jump = true)"))
        assertTrue(
            "刚开始查找才算一次跳转（之后每敲一个字重找一遍不再各记一笔）",
            view.contains("rerunSearch(searchOrigin, select = true, jump = !wasSearching)"),
        )
        assertTrue("选中的那一处：摆选区之前记", view.contains("if (jump) recordJump(start)"))
        assertTrue("文本变化引起的重找不算跳转", view.contains("rerunSearch(searchOrigin, select = false)"))
        assertTrue(
            "与当前位置相同就不记",
            Regex("""private fun recordJump\(to: Int\) \{\s+val from = editText\.selectionStart\s+if \(from == to\) return""")
                .containsMatchIn(view),
        )
    }

    @Test
    fun `回退与前进只挪光标与滚动位置，不改文本`() {
        val nav = view.substringAfter("private fun navigateHistory(back: Boolean) {").substringBefore("internal fun publishJumpState()")
        assertTrue("两摞各走各的", nav.contains("if (back) jumpHistory.back(current) else jumpHistory.forward(current)"))
        assertTrue("没得走时只刷新置灰状态", nav.contains("publishJumpState()") && nav.contains("return"))
        assertTrue("停掉甩动", nav.contains("editText.stopFling()"))
        assertTrue("挪光标", nav.contains("editText.setSelection(offset)"))
        assertTrue("滚进视口", nav.contains("revealRow(layout.getLineForOffset(offset))") && nav.contains("ensureCaretVisible()"))
        assertTrue("按历史挪的这一下不算用户自己挪的", nav.contains("navigatingHistory = true"))
        assertTrue(
            "越界的位置夹回正文范围",
            nav.contains("target.coerceIn(0, text.length)") && nav.contains("editText.selectionStart.coerceIn(0, text.length)"),
        )
        listOf("editable.replace(", "editText.setText(", "text.replace(", "text.delete(", "text.insert(", "undo()", "redo()").forEach {
            assertFalse("位置历史不改文本、不进撤销栈：$it", nav.contains(it))
        }
    }

    @Test
    fun `自己挪光标、打字、换正文时历史跟着变`() {
        assertTrue(
            "自己挪的光标（点按、打字）：往前那一摞作废",
            view.contains("if (!fromFocusGain && !settingText && !navigatingHistory) jumpHistory.branch()"),
        )
        assertTrue(
            "正文变了：记着的偏移跟着挪",
            view.contains("jumpHistory.shift(highlightChangeStart, highlightChangeRemoved, highlightChangeInserted)"),
        )
        assertTrue("换正文：两摞清空", view.contains("jumpHistory.clear()"))
        assertTrue(
            "换正文之后刷新置灰状态",
            Regex("""settingText = false\s+\}\s+publishJumpState\(\)""").containsMatchIn(view),
        )
        assertTrue(
            "光标一动就刷新置灰状态",
            view.contains("navigatingHistory) jumpHistory.branch()") && view.contains("publishJumpState()"),
        )
    }

    @Test
    fun `句柄上能回退与前进，并拿到能不能回退`() {
        listOf(
            "var canGoBack by mutableStateOf(false)",
            "var canGoForward by mutableStateOf(false)",
            "fun goBack() {",
            "fun goForward() {",
            "view?.goBack()",
            "view?.goForward()",
            "view.publishJumpState()",
            "internal fun publishJump(canGoBack: Boolean, canGoForward: Boolean)",
        ).forEach { assertTrue("EditorController 缺 $it", controller.contains(it)) }
        val detach = controller.substringAfter("internal fun detach(view: BranchbaseEditorView) {").substringBefore("internal fun publish(")
        assertTrue("拆下时复位", detach.contains("canGoBack = false") && detach.contains("canGoForward = false"))
    }
}
