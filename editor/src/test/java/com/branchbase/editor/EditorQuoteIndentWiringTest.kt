package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 引用行悬挂缩进的接线钉子（versionCode 818，源码级）。
 *
 * 816 真机录屏里引用行的折行续拍从左内边距起排，压在引用竖线上。修法是给整条引用逻辑行挂一个悬挂缩进：
 * 第一拍不缩、续拍缩进等于引用标记让出的宽度。少接一处界面不报错，只有真机肉眼能看出来，所以按源码钉。
 */
class EditorQuoteIndentWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `引用行整条逻辑行挂悬挂缩进，续拍对齐标记后面的正文`() {
        val view = source("BranchbaseEditorView.kt")
        val apply = view.substringAfter("private fun applyHighlightWindow(").substringBefore("实时预览：表格（versionCode 814）")
        assertTrue("只挂在引用行上（光标所在的行露出源码，不挂）", apply.contains("if (decoration?.kind == EditorLiveLineKind.QUOTE) {"))
        assertTrue("续拍缩进等于引用标记让出的宽度", apply.contains("QuoteIndentSpan(QUOTE_MARK_WIDTH_DP.dp.roundToInt())"))
        assertTrue("整条逻辑行挂，不含换行符", apply.contains("text.setSpan(indent, base, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)"))
        assertTrue("行尾取换行符之前", apply.contains("val lineEnd = text.indexOf('\\n', base).let { if (it < 0) text.length else it }"))
    }

    @Test
    fun `悬挂缩进自己会让排版重排`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "既是悬挂缩进、又是「影响度量」的 span：框架只对后者重排",
            view.contains("private class QuoteIndentSpan(private val rest: Int) : MetricAffectingSpan(), LeadingMarginSpan {"),
        )
        assertTrue("第一拍不缩、续拍缩进", view.contains("override fun getLeadingMargin(first: Boolean): Int = if (first) 0 else rest"))
    }
}
