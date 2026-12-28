package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折行箭头与续拍缩进的钉子（versionCode 745）。
 *
 * 「自动换行处画灰色箭头、折行处的两端各一个」是参考项目实拍；JVM 单测里没有 Android 运行时，
 * View 实例造不出来，所以按源码钉：箭头画在哪、续拍缩进挂没挂、拍尾留没留位置。
 */
class EditorWrapArrowTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    private fun view() = source("BranchbaseEditorView.kt")

    @Test
    fun `折行处两端各一枚箭头`() {
        val text = view()
        listOf(
            "drawWrapArrows(canvas)",
            // 续拍的开头：这一拍的起点前面不是换行符
            "!EditorLines.startsLogicalLine(text, layout.getLineStart(row))",
            // 这一拍被折断：下一拍的起点前面也不是换行符
            "!EditorLines.startsLogicalLine(text, layout.getLineStart(row + 1))",
            // 拍尾那枚紧跟最后一个可见字符：主 / 副横坐标在从左往右的正文里都落在字符左缘，得自己量上这个字的宽度
            "layout.getPrimaryHorizontal(last) + editText.paint.measureText(text, last, visibleEnd)",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", text.contains(it)) }
    }

    @Test
    fun `续拍不画行号`() {
        // 745 真机：换行真的折下来之后，每个逻辑行的每一拍都画了号（3、3、3、4、4、4、4……）
        val text = view()
        listOf(
            "val startsLine = EditorLines.startsLogicalLine(text, layout.getLineStart(row))",
            "if (row < firstRow || !startsLine) continue",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", text.contains(it)) }
    }

    @Test
    fun `箭头只在换行档画`() {
        val text = view()
        assertTrue(
            "不换行档不画；实时预览里也不画（805）",
            Regex("""private fun drawWrapArrows\(canvas: Canvas\) \{[\s\S]{0,80}?if \(!wrap \|\| livePreview\) return""")
                .containsMatchIn(text),
        )
        assertTrue(
            "换行档右侧留出拍尾箭头的位置",
            text.contains("val right = if (wrap) WRAP_END_RESERVE_DP.dp.roundToInt() else if (gutter > 0) 0 else edge"),
        )
    }

    @Test
    fun `续拍缩进挂在正文上`() {
        val text = view()
        listOf(
            "editable.setSpan(span, 0, editable.length, Spannable.SPAN_INCLUSIVE_INCLUSIVE)",
            // 实时预览里不挂续拍缩进（805）：那是给折行箭头让位置的
            "if (!wrap || livePreview) return",
            // 拍头那枚画在量出来的缩进里：缩进没生效就不画，免得压到字上
            "val rowLeft = layout.getPrimaryHorizontal(layout.getLineStart(row))",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", text.contains(it)) }
        assertTrue(
            "换行档切换时挂",
            Regex("""private fun applyWrap\(\)[\s\S]{0,600}?applyWrapIndent\(\)""").containsMatchIn(text),
        )
        assertTrue(
            "整段换过之后重新挂",
            Regex("""editText\.setText\(text\)[\s\S]{0,300}?applyWrapIndent\(\)""").containsMatchIn(text),
        )
        assertTrue(
            "第一拍不缩、续拍缩进",
            source("WrapIndentSpan.kt").contains("override fun getLeadingMargin(first: Boolean): Int = if (first) 0 else indent"),
        )
    }

    @Test
    fun `箭头位置按拍缓存`() {
        // 746 真机：每一帧给可见的几十拍各量一遍文字，滚动卡。排版不变时每一拍只量一次。
        val text = view()
        assertTrue(
            "画的时候先查缓存，没有才量",
            text.contains("val arrows = wrapArrowCache.get(row) ?: computeWrapArrows(layout, text, row)"),
        )
        listOf(
            // 文本变了
            Regex("""override fun onTextChanged[\s\S]{0,300}?wrapArrowCache\.clear\(\)"""),
            // 重新布局了（尺寸 / 内边距 / 字体）
            Regex("""editText\.onLayoutChanged = \{[\s\S]{0,300}?wrapArrowCache\.clear\(\)"""),
            // 换排版 / 换行档
            Regex("""fun applyAppearance[\s\S]{0,1600}?wrapArrowCache\.clear\(\)"""),
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", it.containsMatchIn(text)) }
    }

    @Test
    fun `箭头是灰色的`() {
        assertTrue("配色里有折行箭头", source("EditorPalette.kt").contains("val wrapArrow: Int"))
        assertTrue("画笔跟着配色走", view().contains("wrapArrowPaint.color = palette.wrapArrow"))
    }
}
