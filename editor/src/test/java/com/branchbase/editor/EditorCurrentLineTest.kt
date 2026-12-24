package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 当前行高亮的钉子（versionCode 730）。
 *
 * 画错的地方编译都不报、只有真机肉眼能看见：铺不满整行（只盖住正文那一段、行号栏露着）、
 * 折行时只铺光标那一排、只读预览里也画一条、或者画在正文上面把字盖住。所以按源码钉住。
 */
class EditorCurrentLineTest {

    private fun view(): String {
        val file = File("src/main/java/com/branchbase/editor/BranchbaseEditorView.kt")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `高亮画在行号与正文下面`() {
        val text = view()
        assertTrue(
            "onDraw 里必须先画当前行、再画行号（正文是子 View，天然压在两者上面）",
            Regex("""drawCurrentLine\(canvas, layout, text\)[\s\S]{0,200}?if \(!showLineNumbers""").containsMatchIn(text),
        )
    }

    @Test
    fun `铺满整行宽`() {
        assertTrue(
            "左缘从 0 起、右缘到编辑器宽度（行号栏也在里面）",
            Regex("""canvas\.drawRect\(0f, top, width\.toFloat\(\), bottom, currentLinePaint\)""").containsMatchIn(view()),
        )
    }

    @Test
    fun `折行时铺满整个逻辑行`() {
        val text = view()
        assertTrue("向上找到逻辑行的第一排", Regex("""while \(firstRow > 0 && !EditorLines\.startsLogicalLine""").containsMatchIn(text))
        assertTrue("向下找到逻辑行的最后一排", Regex("""while \(lastRow < layout\.lineCount - 1 && !EditorLines\.startsLogicalLine""").containsMatchIn(text))
    }

    @Test
    fun `只读与有选区时不画`() {
        val text = view()
        assertTrue("只读态不画", Regex("""if \(appliedReadOnly != false\) return""").containsMatchIn(text))
        assertTrue("有选区不画", Regex("""if \(editText\.selectionStart != offset\) return""").containsMatchIn(text))
    }
}
