package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缩写标记（versionCode 833）**接线**的钉子（源码级，套路同 [EditorGoToLineWiringTest]）。
 *
 * 逻辑本身由 [SpecialCharsTest] 钉；这里钉它与编辑器、组件之间那几处「忘了接也照样编译」的环节：
 * 开关只决定标不标、只给可见范围附近挂、文本变了只补挂新插进来的那一段、挂摘之后作废文字绘制缓存。
 */
class SpecialCharsWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    private val view = source("BranchbaseEditorView.kt")
    private val composable = source("BranchbaseCodeEditor.kt")

    @Test
    fun `开关只决定标不标`() {
        val fn = view.substringAfter("fun applySpecialCharMarks(ascii: Boolean, unicode: Boolean) {")
            .substringBefore("private fun updateAbbrevSpans")
        assertTrue("变了才动", fn.contains("if (showAsciiControls == ascii && showUnicodeSpecials == unicode) return"))
        assertTrue("开关一变整窗重挂", fn.contains("abbrevFrom = -1") && fn.contains("abbrevTo = -1") && fn.contains("updateAbbrevSpans()"))
    }

    @Test
    fun `只给可见范围附近挂，不整篇挂`() {
        val fn = view.substringAfter("private fun updateAbbrevSpans() {").substringBefore("private fun attachAbbrevSpans(")
        assertTrue("可见范围还在已挂的范围内就不动", fn.contains("if (visibleFrom >= abbrevFrom && visibleTo <= abbrevTo) return"))
        assertTrue("上下各多挂半屏", fn.contains("val pad = viewport / 2"))
        assertTrue("一段里最多挂这么多", fn.contains("if (attached >= ABBREV_MAX_SPANS) break"))
        assertTrue(
            "牌子挂在那个字符上",
            fn.contains("text.setSpan(AbbrevSpan(label, palette.text, palette.indentGuide, abbrevPaint), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)"),
        )
    }

    @Test
    fun `文本变了只给新插进来的那一段补挂，不整窗重挂`() {
        val fn = view.substringAfter("private fun attachAbbrevSpans(start: Int, inserted: Int, removed: Int) {")
            .substringBefore("private fun clearAbbrevSpans()")
        assertTrue("窗口跟着正文挪", fn.contains("abbrevFrom += delta") && fn.contains("abbrevTo += delta"))
        assertTrue("只扫新插进来的那一段", fn.contains("val end = (start + inserted).coerceAtMost(text.length)"))
        assertTrue("已经挂过的不重复挂", fn.contains("text.getSpans(i, i + 1, AbbrevSpan::class.java).isEmpty()"))
        assertTrue(
            "整段回灌的不扫全文",
            view.contains("if (settingText) {") &&
                view.contains("attachAbbrevSpans(highlightChangeStart, highlightChangeInserted, highlightChangeRemoved)"),
        )
    }

    @Test
    fun `挂上或摘掉牌子之后作废文字绘制缓存`() {
        val clear = view.substringAfter("private fun clearAbbrevSpans() {").substringBefore("private class AbbrevSpan(")
        assertTrue(
            "摘牌子",
            clear.contains("text.getSpans(0, text.length, AbbrevSpan::class.java)") &&
                clear.contains("spans.forEach { text.removeSpan(it) }") &&
                clear.contains("invalidateTextRenderCache()"),
        )
        val span = view.substringAfter("private class AbbrevSpan(").substringBefore("private val Float.dp")
        assertTrue("牌子是 ReplacementSpan", span.contains(": ReplacementSpan()") && span.contains("override fun getSize("))
        assertFalse("不动行高（不改 fm）", span.contains("fm."))
        assertTrue("滚出来的范围补挂", view.contains("updateSearchSpans(); updateHighlightSpans(); updateAbbrevSpans()"))
        assertTrue(
            "开关变了、换了配色都整窗重挂",
            Regex("""abbrevFrom = -1\s+abbrevTo = -1\s+updateAbbrevSpans\(\)""").findAll(view).count() >= 2,
        )
    }

    @Test
    fun `组件把两项开关落到编辑器上`() {
        listOf(
            "showAsciiControls: Boolean = false,",
            "showUnicodeSpecials: Boolean = true,",
            "applySpecialCharMarks(showAsciiControls, showUnicodeSpecials)",
            "wire.appliedShowAsciiControls != showAsciiControls || wire.appliedShowUnicodeSpecials != showUnicodeSpecials",
        ).forEach { assertTrue("BranchbaseCodeEditor 缺 $it", composable.contains(it)) }
    }
}
