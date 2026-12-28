package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 实时预览接线的钉子（versionCode 805，源码级）。
 *
 * 少接一处界面不报错：标记没收起来、光标挪走后源码不露出来、滚一下底纹错位、或者预览态里改了正文。
 * 这些只有真机肉眼能看出来，JVM 单测里没有 Android 运行时，所以按源码钉（套路同 `EditorHighlightWiringTest`）。
 */
class EditorLivePreviewWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `开关只加 span，不改正文`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue("有实时预览开关", view.contains("fun applyLivePreview(enabled: Boolean) {"))
        val apply = view.substringAfter("private fun applyHighlightWindow(").substringBefore("private fun clearHighlightSpans")
        assertTrue("按 token 算样式", apply.contains("EditorLivePreview.ranges(text, base, tokens, revealed, session.theme)"))
        assertTrue("按 token 算底纹", apply.contains("EditorLivePreview.decoration(tokens, revealed)"))
        assertTrue("样式挂成 span", apply.contains("text.setSpan(spans[i], range.start, range.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)"))
        listOf("text.replace(", "text.delete(", "text.insert(", "editText.setText(").forEach {
            assertFalse("实时预览不能改正文：$it", apply.contains(it))
        }
        val toggle = view.substringAfter("fun applyLivePreview(enabled: Boolean) {").substringBefore("private fun applyCursorColor")
        assertTrue("切换时已挂的 span 全部重挂", toggle.contains("clearHighlightSpans()") && toggle.contains("updateHighlightSpans()"))
    }

    @Test
    fun `只对 Markdown 语法生效，光标与选区所在的行露出源码`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "语种不是 Markdown 就不算实时预览",
            view.contains("val live = livePreview && highlightLanguage == EditorLanguage.MARKDOWN"),
        )
        val apply = view.substringAfter("private fun applyHighlightWindow(").substringBefore("private fun clearHighlightSpans")
        assertTrue("选区起点所在的行", apply.contains("session.lineAt(editText.selectionStart.coerceIn(0, length))"))
        assertTrue("选区终点所在的行", apply.contains("session.lineAt(editText.selectionEnd.coerceIn(0, length))"))
        assertTrue("露出源码的段要重挂", apply.contains("current.live == live && current.revealed == revealed"))
        assertTrue(
            "光标一动就重挂新旧两行；框架在刚拿回焦点时摆回光标的那一下不算（807）",
            Regex("""onCaretMoved = \{ fromFocusGain ->[\s\S]{0,200}?if \(livePreview && !fromFocusGain\) scheduleLiveReveal\(\)""")
                .containsMatchIn(view),
        )
        val edit = source("CodeEditText.kt")
        assertTrue("拿回焦点时摆回光标要认得出来", edit.contains("override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?)"))
        assertTrue("选区变化时报给外层", edit.contains("onCaretMoved?.invoke(inFocusChange)"))
        assertTrue("点按抬手后再报一次（带着手指的位置）", edit.contains("if (isTap) onCaretMoved?.invoke(false)"))
    }

    @Test
    fun `点按落在收起标记的那一行：露出源码后按手指位置重摆光标`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue("挪到下一条消息里做，不在选区变化的回调里当场改排版", view.contains("private fun scheduleLiveReveal()"))
        assertTrue("同一帧里只跑一次", view.contains("if (liveRevealScheduled) return"))
        val rehit = view.substringAfter("private fun rehitTap() {").substringBefore("fun applyLivePreview(")
        assertTrue("按手指的位置在新排版里取偏移", rehit.contains("editText.getOffsetForPosition(pendingTapX, pendingTapY)"))
        assertTrue("只在点按（光标是单点）时做", rehit.contains("editText.selectionStart != editText.selectionEnd"))
        assertTrue("重摆出来的位置与原来一样就不动", rehit.contains("offset != editText.selectionEnd"))
    }

    @Test
    fun `收起来的标记是零宽的 span`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "收起来的标记占位宽度为 0",
            Regex("""private class HiddenSpan : ReplacementSpan\(\) \{[\s\S]{0,200}?getSize\([^)]*\): Int = 0""").containsMatchIn(view),
        )
        assertTrue("无序列表画成圆点", view.contains("private class BulletSpan(private val color: Int) : ReplacementSpan()"))
        assertTrue(
            "圆点按字号的比例画（812），不画字体里的 • 字形",
            view.contains("canvas.drawCircle(x + size * BULLET_SLOT / 2f, y - size * BULLET_RISE, size * BULLET_RADIUS, dot)") &&
                !view.contains("drawText(BULLET"),
        )
        assertTrue("引用标记留出竖线的位置", view.contains("private class QuoteMarkSpan(private val width: Int) : ReplacementSpan()"))
        assertTrue(
            "图片收成占位小牌（813）",
            view.contains("EditorLiveMarker.IMAGE -> spans.add(ImageChipSpan(style.label.orEmpty(), palette.text, palette.indentGuide))"),
        )
        listOf("RelativeSizeSpan(style.sizeScale)", "StrikethroughSpan()", "UnderlineSpan()", "monospaceSpan()").forEach {
            assertTrue("BranchbaseEditorView 缺 $it", view.contains(it))
        }
    }

    @Test
    fun `底纹画在正文下面，坐标跟着滚动走`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "onDraw 里先画底纹、再画当前行与行号（正文是子 View，天然压在它们上面）",
            Regex("""drawLiveDecorations\(canvas, layout, text\)[\s\S]{0,200}?drawCurrentLine\(canvas, layout, text\)[\s\S]{0,200}?if \(!showLineNumbers""")
                .containsMatchIn(view),
        )
        val draw = view.substringAfter("private fun drawLiveDecorations(").substringBefore("private fun drawCurrentLine")
        assertTrue("按排版坐标减滚动位置", draw.contains("layout.getLineTop(firstRow) - scrollY"))
        assertTrue("折行时铺满整个逻辑行", draw.contains("!EditorLines.startsLogicalLine(text, layout.getLineStart(lastRow + 1))"))
        assertTrue("行号越界（行已经不存在）就不画", draw.contains("session.startOfOrNull(line)"))
        assertTrue("三种底纹", draw.contains("EditorLiveLineKind.CODE_BLOCK") && draw.contains("EditorLiveLineKind.QUOTE") && draw.contains("EditorLiveLineKind.RULE"))
    }

    @Test
    fun `预览态里不画代码编辑器的东西`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue("不画当前行高亮", view.contains("if (!livePreview) drawCurrentLine(canvas, layout, text)"))
        assertTrue("不画折行箭头", Regex("""private fun drawWrapArrows[\s\S]{0,120}?if \(!wrap \|\| livePreview\) return""").containsMatchIn(view))
        assertTrue("不挂续拍缩进", Regex("""private fun applyWrapIndent[\s\S]{0,400}?if \(!wrap \|\| livePreview\) return""").containsMatchIn(view))
    }

    @Test
    fun `组件把开关交给编辑器`() {
        val editor = source("BranchbaseCodeEditor.kt")
        assertTrue(editor.contains("livePreview: Boolean = false"))
        assertTrue(
            "首次就落",
            Regex("""factory = \{ ctx ->[\s\S]{0,900}?applyLivePreview\(livePreview\)""").containsMatchIn(editor),
        )
        assertTrue(
            "每次重组都问一次（开关变了才真动）",
            Regex("""update = \{ editor ->[\s\S]{0,900}?editor\.applyLivePreview\(livePreview\)""").containsMatchIn(editor),
        )
    }

    @Test
    fun `会话能回答某一行的行首在哪`() {
        val session = source("EditorHighlightSession.kt")
        assertTrue(session.contains("fun startOfOrNull(line: Int): Int = if (line in 0 until knownLines) lineStarts[line] else -1"))
    }
}
