package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 悬挂缩进的接线钉子（versionCode 818 引用行、820 列表项，源码级）。
 *
 * 816 真机录屏里引用行的折行续拍从左内边距起排，压在引用竖线上；818 录屏里列表项的续拍顶在项目符号那一列，
 * 没有对齐到正文。修法都是给整条逻辑行挂一个悬挂缩进：第一拍不缩、续拍缩进到标记后面。
 * 少接一处界面不报错，只有真机肉眼能看出来，所以按源码钉。
 */
class EditorHangingIndentWiringTest {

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
        assertTrue("引用行缩进等于引用标记让出的宽度", apply.contains("decoration?.kind == EditorLiveLineKind.QUOTE -> QUOTE_MARK_WIDTH_DP.dp.roundToInt()"))
        assertTrue("整条逻辑行挂，不含换行符", apply.contains("text.setSpan(indent, base, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)"))
        assertTrue("行尾取换行符之前", apply.contains("val lineEnd = text.indexOf('\\n', base).let { if (it < 0) text.length else it }"))
    }

    @Test
    fun `列表项整条逻辑行挂悬挂缩进，续拍对齐标记后面的正文（820）`() {
        val view = source("BranchbaseEditorView.kt")
        val apply = view.substringAfter("private fun applyHighlightWindow(").substringBefore("实时预览：表格（versionCode 814）")
        assertTrue(
            "列表项（非引用行、光标不在这一行）才量缩进",
            apply.contains("live && !revealed -> EditorLivePreview.listMarker(tokens)?.let { listIndentWidth(text, base, it) } ?: 0"),
        )
        assertTrue("无序列表按圆点的占位算", view.contains("if (marker.unordered) return (lead + afterMarker + paint.textSize * BULLET_SLOT).roundToInt()"))
        assertTrue("标记后面跟着的空格也算进去", view.contains("while (end < text.length && text[end] == ' ') end++"))
    }

    @Test
    fun `悬挂缩进自己会让排版重排`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "既是悬挂缩进、又是「影响度量」的 span：框架只对后者重排",
            view.contains("private class HangingIndentSpan(private val rest: Int) : MetricAffectingSpan(), LeadingMarginSpan {"),
        )
        assertTrue("第一拍不缩、续拍缩进", view.contains("override fun getLeadingMargin(first: Boolean): Int = if (first) 0 else rest"))
    }
}
