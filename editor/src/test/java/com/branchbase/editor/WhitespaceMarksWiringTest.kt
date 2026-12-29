package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空白符可视化（versionCode 832）**接线**的钉子（源码级，套路同 [EditorGoToLineWiringTest]）。
 *
 * 逻辑本身由 [WhitespaceMarksTest] 钉；这里钉它与编辑器、组件之间那几处「忘了接也照样编译」的环节：
 * 开关只决定画不画、标记叠在正文上面、每一排量一次就进缓存、位置先走快路再走慢路。
 */
class WhitespaceMarksWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    private val view = source("BranchbaseEditorView.kt")
    private val composable = source("BranchbaseCodeEditor.kt")

    @Test
    fun `开关只决定画不画，不动排版`() {
        val fn = view.substringAfter("fun applyWhitespaceMarks(show: Boolean, hideSingle: Boolean) {")
            .substringBefore("private fun drawWhitespaceMarks")
        assertTrue("变了才重画", fn.contains("if (showWhitespace == show && hideSingleSpaces == hideSingle) return"))
        assertTrue("缓存作废 + 重画", fn.contains("whitespaceCache.clear()") && fn.contains("invalidate()"))
        listOf("setSpan(", "setText(", "requestLayout()", "applyAppearance(").forEach {
            assertFalse("空白标记不改排版：$it", fn.contains(it))
        }
    }

    @Test
    fun `标记叠在正文上面，实时预览里不画`() {
        assertTrue(
            "画在孩子之后（正文上面）",
            Regex("""override fun dispatchDraw\(canvas: Canvas\) \{\s+super\.dispatchDraw\(canvas\)\s+drawWhitespaceMarks\(canvas\)""")
                .containsMatchIn(view),
        )
        assertTrue("实时预览里不画", view.contains("if (!showWhitespace || livePreview) return"))
        assertTrue(
            "空格画点、制表符画横线",
            view.contains("canvas.drawPoint(x0 + width / 2f, y, whitespacePaint)") &&
                view.contains("canvas.drawLine(x0 + inset, y, x0 + width - inset, y, whitespacePaint)"),
        )
    }

    @Test
    fun `每一排量一次就进缓存，文本或排版一变就清空`() {
        assertTrue(
            "量过的排直接查表",
            view.contains("val boxes = whitespaceCache.get(row) ?: computeWhitespaceMarks(layout, text, row).also { whitespaceCache.put(row, it) }"),
        )
        assertEquals(
            "文本变化、排版变化、排版重落、开关变化四处都清",
            4,
            Regex("""whitespaceCache\.clear\(\)""").findAll(view).count(),
        )
    }

    @Test
    fun `位置先走快路，与排版对得上才认；对不上走慢路`() {
        val fn = view.substringAfter("private fun computeWhitespaceMarks(layout: Layout, text: CharSequence, row: Int): FloatArray {")
            .substringBefore("/**")
        assertTrue(
            "快路：画笔的宽度表一趟量完",
            fn.contains("editText.paint.getTextWidths(text, start, end, widths)") && fn.contains("WhitespaceMarks.measure("),
        )
        assertTrue(
            "与排版对账（最后一个字符的右缘）",
            fn.contains("abs(fast.endX - layout.getSecondaryHorizontal(end - 1)) <= WHITESPACE_VERIFY_TOLERANCE_PX"),
        )
        assertTrue("对不上走慢路", fn.contains("WhitespaceMarks.measureEach("))
        assertTrue("方向不是从左往右的一排不画", fn.contains("layout.getParagraphDirection(row) != Layout.DIR_LEFT_TO_RIGHT"))
        assertTrue("折行处被折掉的行尾空白不算", fn.contains("layout.getLineVisibleEnd(row)"))
    }

    @Test
    fun `组件把两项开关落到编辑器上`() {
        listOf(
            "showWhitespace: Boolean = false,",
            "hideSingleSpaces: Boolean = false,",
            "applyWhitespaceMarks(showWhitespace, hideSingleSpaces)",
            "wire.appliedShowWhitespace != showWhitespace || wire.appliedHideSingleSpaces != hideSingleSpaces",
        ).forEach { assertTrue("BranchbaseCodeEditor 缺 $it", composable.contains(it)) }
    }
}
