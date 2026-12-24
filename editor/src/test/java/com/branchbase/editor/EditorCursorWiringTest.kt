package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 光标行列接线的钉子（versionCode 731）：副栏上的「行」「列」从哪来。
 *
 * 少接一处，界面不报错，只是副栏的数字不动或者从 0 起 —— 只有真机上看得到，所以按源码钉。
 */
class EditorCursorWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `光标动了与文本变了都要重算行列`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "光标移动时上报",
            Regex("""onCaretMoved = \{[\s\S]{0,160}?publishCursor\(\)""").containsMatchIn(view),
        )
        assertTrue(
            "文本变了（光标没动，行列也可能变）也要上报",
            Regex("""override fun afterTextChanged[\s\S]{0,200}?publishCursor\(\)""").containsMatchIn(view),
        )
        assertTrue("行列从 1 起算", view.contains("EditorLines.lineAndColumnAt(text, offset)"))
        assertTrue(
            "句柄接上时先报一次（否则副栏停在 1:1 直到光标第一次动）",
            source("EditorController.kt").contains("view.publishCursor()"),
        )
    }

    @Test
    fun `句柄把行列露给页面`() {
        val controller = source("EditorController.kt")
        listOf(
            "var cursorLine by mutableIntStateOf(1)",
            "var cursorColumn by mutableIntStateOf(1)",
        ).forEach { assertTrue("EditorController 缺 $it", controller.contains(it)) }
    }
}
