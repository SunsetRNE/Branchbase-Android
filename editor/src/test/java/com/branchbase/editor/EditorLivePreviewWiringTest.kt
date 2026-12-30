package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertEquals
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
            Regex("""onCaretMoved = \{ fromFocusGain ->[\s\S]{0,400}?if \(livePreview && !fromFocusGain\) scheduleLiveReveal\(\)""")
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
        assertTrue("横向按手指的位置在新排版里取偏移", rehit.contains("editText.getOffsetForPosition(pendingTapX, y)"))
        assertTrue("只在点按（光标是单点）时做", rehit.contains("editText.selectionStart != editText.selectionEnd"))
        assertTrue("重摆出来的位置与原来一样就不动", rehit.contains("offset != caret"))
    }

    @Test
    fun `重摆光标只在光标所在的那一排里找落点（829）`() {
        // 露出源码让这一行上面的内容变了高，手指原来的位置落到别的行上：纵向改取光标这一排的中间
        assertEquals(360f, rehitRowY(lineTop = 400, lineBottom = 480, scrollY = 100, paddingTop = 20), 0f)
        assertEquals(440f, rehitRowY(lineTop = 400, lineBottom = 480, scrollY = 0, paddingTop = 0), 0f)
        assertEquals(420f, rehitRowY(lineTop = 400, lineBottom = 480, scrollY = 100, paddingTop = 80), 0f)
        // 落点夹回这一排：落到这一排前面的行、后面的行都不算
        assertEquals(15, rehitOffset(hit = 15, rowStart = 10, rowEnd = 20))
        assertEquals(10, rehitOffset(hit = 3, rowStart = 10, rowEnd = 20))
        assertEquals(20, rehitOffset(hit = 57, rowStart = 10, rowEnd = 20))
        val view = source("BranchbaseEditorView.kt")
        val rehit = view.substringAfter("private fun rehitTap() {").substringBefore("fun applyLivePreview(")
        assertTrue("取光标所在的那一排", rehit.contains("val row = layout.getLineForOffset(caret)"))
        assertTrue(
            "纵向走这一排的中间（换算成输入框坐标）",
            rehit.contains("rehitRowY(layout.getLineTop(row), layout.getLineBottom(row), editText.scrollY, editText.totalPaddingTop)"),
        )
        assertTrue(
            "落点夹回这一排",
            rehit.contains("rehitOffset(editText.getOffsetForPosition(pendingTapX, y), layout.getLineStart(row), layout.getLineEnd(row))"),
        )
        assertFalse("不再按手指原来的纵坐标重摆", rehit.contains("editText.getOffsetForPosition(pendingTapX, pendingTapY)"))
        assertFalse("视图里不留已经没人用的点按纵坐标", view.contains("pendingTapY"))
        val edit = source("CodeEditText.kt")
        assertTrue("输入框只报横向位置", edit.contains("tapX = event.x") && !edit.contains("tapY"))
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
    fun `表格行画成真表格（814）`() {
        val view = source("BranchbaseEditorView.kt")
        val apply = view.substringAfter("private fun applyHighlightWindow(").substringBefore("private fun clearHighlightSpans")
        assertTrue("表格行不走按段取样式那条路", apply.contains("val tableRow = if (live && !revealed) tableRowLayout(session, text, line, tokens)"))
        assertTrue("整行挂成 span", apply.contains("addTableSpans(text, tableRow, tableOpen, spans)"))
        assertTrue("光标所在的那一行仍露出源码", apply.contains("val tableRow = if (live && !revealed) tableRowLayout("))
        assertTrue(
            "整行一枚 span，自己画边框与文字（839）",
            view.contains("private class TableRowSpan(") &&
                view.contains("canvas.translate(cellLeft + block.padH, lineTop + (lineBottom - lineTop - layout.height) / 2f") &&
                view.contains("layout.draw(canvas)"),
        )
        assertTrue(
            "边框贴着这一行的上下沿（行距多出来的那截也算进去），行与行之间不留缝",
            view.contains("val lineTop = top.toFloat()") && view.contains("val lineBottom = bottom.toFloat()"),
        )
        assertTrue(
            "列宽按整张表算：每列量「最宽的整格」，比页宽还宽的那一列在页宽处折行（839）",
            view.contains("widest[i] = max(widest[i], cellPaint.measureText(cell.text).roundToInt() + padH * 2)") &&
                view.contains("val widths = tableColumnWidths(widest, page)"),
        )
        assertTrue(
            "格子里的文字裁在格子里，不许溢到邻列（819）；整行裁在页宽里（839）",
            view.contains("canvas.clipRect(cellLeft, lineTop, cellRight, lineBottom)") &&
                view.contains("if (row.height > 0) canvas.clipRect(left, lineTop, right, lineBottom)"),
        )
        assertTrue(
            "分隔行接着表头往下画：零高度，不画上边框，只画落在表头下沿的那条下边框（839 起与普通行同一枚 span）",
            view.contains("if (row.height > 0) canvas.drawLine(cellLeft + inset, lineTop + inset, cellRight - inset, lineTop + inset, border)") &&
                view.contains("if (!openBottom) canvas.drawLine(cellLeft + inset, lineBottom - inset, cellRight - inset, lineBottom - inset, border)"),
        )
        assertTrue(
            "表头露出源码时，分隔行也露出源码；没有表头时整行收起",
            view.contains("if (row.continuation && isRevealed(line - 1)) return null") &&
                view.contains("spans.add(HiddenSpan())"),
        )
        assertTrue(
            "token 与正文对不上时这一行按源码显示，不挂半行的格子",
            view.contains("if (!fits) return"),
        )
    }

    @Test
    fun `行内代码的底色占满整行行高（824）`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "行内代码的底色走自定义的行背景 span，不再用框架的 BackgroundColorSpan",
            view.contains("if (style.codeBackground) spans.add(InlineCodeBackgroundSpan(palette.indentGuide) { editText.layout })") &&
                !view.contains("if (style.codeBackground) spans.add(BackgroundColorSpan("),
        )
        assertTrue(
            "从这一行的行顶画到行底（含行距），相邻两行连成一片",
            view.contains("private class InlineCodeBackgroundSpan(") &&
                view.contains("canvas.drawRect(min(x0, x1), top.toFloat(), max(x0, x1), bottom.toFloat(), paint)"),
        )
        assertTrue(
            "横向按 span 自己的起止量（框架给行背景 span 的是这一行的范围）",
            view.contains("val from = max(spanned.getSpanStart(this), lineStart)") &&
                view.contains("val to = min(spanned.getSpanEnd(this), lineEnd)"),
        )
        assertTrue(
            "Android 16 起接口只有 drawBackground，36 以下是 draw：两个都实现",
            view.contains(") : LineBackgroundSpan {") &&
                view.contains("override fun drawBackground(") &&
                view.contains("fun draw("),
        )
    }

    @Test
    fun `行内代码的底色贴到行尾时右边界用行尾位置（827）`() {
        // 行尾偏移就是下一视觉行的起点，框架会把它量到下一行行首；贴到行尾的那一截改用行尾位置
        assertEquals(400f, inlineCodeStripEnd(to = 50, lineEnd = 50, offsetX = 0f, lineEndX = 400f), 0f)
        assertEquals(400f, inlineCodeStripEnd(to = 51, lineEnd = 50, offsetX = 0f, lineEndX = 400f), 0f)
        assertEquals(120f, inlineCodeStripEnd(to = 20, lineEnd = 50, offsetX = 120f, lineEndX = 400f), 0f)
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "右边界走这一条，不直接拿行尾偏移去量",
            view.contains("val x1 = inlineCodeStripEnd(to, lineEnd, layout.getPrimaryHorizontal(to), lineEndX(layout, line))"),
        )
        assertTrue(
            "行尾位置：LTR 取整行的横向宽度，RTL 从右缘往左量",
            view.contains("layout.width - layout.getLineWidth(line)") && view.contains("else layout.getLineWidth(line)"),
        )
    }

    @Test
    fun `分隔行不占高度，表头灰带只剩表头那一行（825）`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "接着表头往下画的分隔行挂一枚把行高压到 0 的 span",
            view.contains("if (source.role == EditorLiveTableRole.DELIMITER && row.continuation) {") &&
                view.contains("spans.add(CollapsedLineSpan())"),
        )
        assertTrue(
            "上下沿都钉在这一行的行顶；带 UpdateLayout 标记，框架挂上它时才重排",
            view.contains("private class CollapsedLineSpan : LineHeightSpan, UpdateLayout {") &&
                Regex("""override fun chooseHeight\([\s\S]{0,300}?fm\.ascent = v[\s\S]{0,200}?fm\.bottom = v""").containsMatchIn(view),
        )
        assertTrue(
            "光标落在表头或分隔行那一行时照旧露出源码，不压高度",
            view.contains("if (row.continuation && isRevealed(line - 1)) return null") &&
                view.contains("val tableRow = if (live && !revealed) tableRowLayout(session, text, line, tokens)"),
        )
    }

    @Test
    fun `同一张表的各行用同一份列宽：列宽变了整张表一起重画（838）`() {
        // 2026-12-30 真机截图：表头与 vendored 行是一代列宽、依赖行是另一代，竖线上下对不齐。
        // 根因是「这一行自己的 token 没变就不重挂」，而列宽按整张表算 —— 各行先后画好，列宽重算了，前面的行不跟着重画。
        val view = source("BranchbaseEditorView.kt")
        val apply = view.substringAfter("private fun applyHighlightWindow(").substringBefore("private fun clearHighlightSpans")
        assertTrue(
            "跳过之前先算这一行的表格排版",
            apply.contains("val tableRow = if (live && !revealed) tableRowLayout(session, text, line, tokens)") &&
                apply.indexOf("tableRowLayout(session, text, line, tokens)") < apply.indexOf("val current = highlightGroups[line]"),
        )
        assertTrue(
            "自己那行的 token 没变、但整张表的排版变了也要重挂",
            apply.contains("current.tableLayout === tableRow?.block && current.tableOpen == tableOpen"),
        )
        assertTrue(
            "挂的时候记下用的是哪张表的排版",
            apply.contains("HighlightGroup(tokens, session.theme, live, revealed, spans, decoration, tableRow?.block, tableOpen)"),
        )
        assertTrue(
            "分组里留着表格排版与表头下边框的开关",
            view.contains("val tableLayout: EditorLiveTableBlockLayout?,") && view.contains("val tableOpen: Boolean,"),
        )
        assertTrue(
            "每张表的各行拿到同一个排版对象",
            view.contains("rows.forEach { it.block = out }") && view.contains("lateinit var block: EditorLiveTableBlockLayout"),
        )
        assertTrue("表格块每趟重算", view.contains("tableBlocks.clear()") && view.contains("tableLineCount = -1"))
        assertTrue(
            "排好的表多记几张，只清没人用的",
            view.contains("private val tableLayouts = LinkedHashMap<TableCacheKey, EditorLiveTableBlockLayout>()") &&
                view.contains("val stale = tableLayouts.entries.firstOrNull { it.value !in used } ?: return"),
        )
        assertFalse("单张缓存的写法已经不在", view.contains("tableCacheKey"))
    }

    @Test
    fun `表格拆出来单独渲染：列宽按内容、溢出页宽可左右滑动（839）`() {
        // 2026-12-30 用户裁决：表格不靠自动换行压进页宽，列宽按内容给，整张表可以溢出页宽、左右滑动看全。
        val view = source("BranchbaseEditorView.kt")
        val block = view.substringAfter("private fun tableBlockLayout(").substringBefore("private fun trimTableLayouts(")
        assertTrue("每列按最宽的整格给，不往页宽里挤", block.contains("val widths = tableColumnWidths(widest, page)"))
        assertTrue(
            "换行档里这一行只占页宽；非换行档占整张表的宽度",
            block.contains("val viewport = if (wrap) min(total, page) else total"),
        )
        assertTrue(
            "每张表有自己的横向偏移",
            block.contains("val scroll = tableScrollFor(block.firstLine, block.firstLine + block.rows.size - 1, max(0, total - viewport))") &&
                view.contains("private fun tableScrollFor(firstLine: Int, lastLine: Int, max: Int): TableScroll {"),
        )
        assertTrue(
            "整行一枚 span：占页宽、按表格自己的偏移平移、裁到页宽",
            view.contains("private class TableRowSpan(") &&
                view.contains("return row.block.viewport") &&
                view.contains("canvas.translate(left - offset, 0f)") &&
                view.contains("if (row.height > 0) canvas.clipRect(left, lineTop, right, lineBottom)"),
        )
        assertTrue(
            "整行挂成一枚 span",
            view.contains("spans.add(TableRowSpan(row, openBottom, palette.wrapArrow, palette.symbolBar, palette.background))") &&
                view.contains("text.setSpan(spans.last(), source.start, source.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)"),
        )
        assertTrue(
            "没到头的那一侧渐隐，最后一行底下画横条",
            view.contains("private fun drawScrollHints(") &&
                view.contains("if (scroll.offset < scroll.max) {") &&
                view.contains("if (scroll.offset > 0) {") &&
                view.contains("if (!row.last) return") &&
                view.contains("tableScrollThumb(scroll.offset, scroll.max, block.viewport, paint.textSize * 2f)"),
        )
        assertTrue(
            "手势：换行档里起手落在可滑的表里、横向为主就归那张表",
            view.contains("panTable = if (wrap) tableScrollAt(ev.x, ev.y) else null") &&
                view.contains("panTable != null -> {") &&
                view.contains("if (panning) return true") &&
                view.contains("if (dx != 0) panTableBy(table, dx)") &&
                view.contains("private fun tableScrollAt(x: Float, y: Float): TableScroll? {"),
        )
        assertTrue(
            "滚出视野的表不带回偏移；整段换正文时清空",
            view.contains("if (tableScrolls.removeAll { it.lastLine < nearFirst || it.firstLine > nearLast }) tableLayouts.clear()") &&
                view.contains("tableScrolls.clear()"),
        )
        listOf("TableCellSpan", "TableDelimiterSpan", "fitTableColumns", "narrowestWordWidth", "tableAvailableWidth").forEach {
            assertFalse("旧写法已经不在：$it", view.contains(it))
        }
    }

    @Test
    fun `表格滑动：偏移变了就作废文字绘制缓存（840）`() {
        // 2026-12-30 真机（839 的包）：换行档里溢出的表格滑不动。偏移只改 span 画在哪、不改排版，
        // 框架按块缓存文字的绘制指令（828），单叫 invalidate() 不会重画这些块，画面停在旧的偏移上。
        val view = source("BranchbaseEditorView.kt")
        val pan = view.substringAfter("private fun panTableBy(table: TableScroll, dx: Int) {").substringBefore("private class TableRowSpan(")
        assertTrue("偏移真的变了才动", pan.contains("if (next == table.offset) return") && pan.contains("table.offset = next"))
        assertTrue(
            "先作废文字绘制缓存，再重画",
            pan.contains("invalidateTextRenderCache()") && pan.contains("editText.invalidate()") && pan.contains("invalidate()"),
        )
        assertTrue("入口是 setShadowLayer(0, 0, 0, 0)", view.contains("editText.setShadowLayer(0f, 0f, 0f, 0)"))
    }

    @Test
    fun `页面被盖住时收掉选中的工具条与手柄（841）`() {
        // 2026-12-30 真机：提交页盖在编辑器上面，编辑器的浮动工具条与选中手柄是框架另开的弹窗，漏到了提交页上。
        val view = source("BranchbaseEditorView.kt")
        val dismiss = view.substringAfter("fun dismissSelectionUi() {").substringBefore("fun setTextFromCaller(text: String) {")
        assertTrue("结束选区的浮动工具条（记下的句柄）", dismiss.contains("selectionActionMode?.finish()"))
        assertTrue(
            "工具条创建时记下句柄（stopTextActionMode 不是公开 API）",
            view.contains("customSelectionActionModeCallback = object : ActionMode.Callback {") &&
                view.contains("selectionActionMode = mode") &&
                view.contains("if (selectionActionMode === mode) selectionActionMode = null"),
        )
        assertTrue("选区收成光标，落在靠前的那一端", dismiss.contains("editText.setSelection(min(start, end))"))
        assertTrue("交出焦点（手柄随焦点消失）", dismiss.contains("editText.clearFocus()"))
        listOf("setText(", "editableText", "delete(", "insert(").forEach {
            assertFalse("收选区不能改正文：$it", dismiss.contains(it))
        }
        val controller = source("EditorController.kt")
        assertTrue("页面经句柄调它", controller.contains("fun dismissSelectionUi() {") && controller.contains("view?.dismissSelectionUi()"))
    }

    @Test
    fun `打开文件时不露出光标所在的行，用户挪过光标之后才露（821）`() {
        val view = source("BranchbaseEditorView.kt")
        val apply = view.substringAfter("private fun applyHighlightWindow(").substringBefore("private fun clearHighlightSpans")
        assertTrue(
            "露出源码以「用户挪过光标」为前提",
            apply.contains("if (live && caretReveals && appliedReadOnly == false) session.lineAt(editText.selectionStart.coerceIn(0, length))"),
        )
        val caret = view.substringAfter("editText.onCaretMoved = { fromFocusGain ->").substringBefore("editText.onTabKey")
        assertTrue("用户挪的光标才算（拿回焦点、整段回灌都不算）", caret.contains("if (!fromFocusGain && !settingText) caretReveals = true"))
        val setText = view.substringAfter("fun setTextFromCaller(text: String) {").substringBefore("/** 释放：摘掉监听与回调")
        assertTrue("整段回灌时复位", setText.contains("caretReveals = false"))
        assertTrue("回灌里的选区变化不算用户挪的", setText.contains("settingText = true") && setText.contains("editText.setSelection(0)"))
    }

    @Test
    fun `只读态不露出光标所在的行，撤销重做与行操作也不动正文（830）`() {
        val view = source("BranchbaseEditorView.kt")
        val apply = view.substringAfter("private fun applyHighlightWindow(").substringBefore("private fun clearHighlightSpans")
        assertTrue(
            "只读态没有光标：哪一行都不露源码",
            apply.contains("if (live && caretReveals && appliedReadOnly == false) session.lineAt(editText.selectionStart.coerceIn(0, length))") &&
                apply.contains("if (live && caretReveals && appliedReadOnly == false) session.lineAt(editText.selectionEnd.coerceIn(0, length))"),
        )
        val readOnly = view.substringAfter("fun applyReadOnly(readOnly: Boolean) {").substringBefore("fun setTextFromCaller(")
        assertTrue("只读开关一变就重挂一遍（露源码的那一行跟着变）", readOnly.contains("updateHighlightSpans()"))
        val undo = view.substringAfter("fun undo() {").substringBefore("fun redo() {")
        val redo = view.substringAfter("fun redo() {").substringBefore("fun applyLineOp(")
        val lineOp = view.substringAfter("fun applyLineOp(op: LineOp) {").substringBefore("private fun copyToClipboard(")
        listOf(undo to "撤销", redo to "重做", lineOp to "行操作").forEach { (body, name) ->
            assertTrue("只读态下$name 不改正文", body.contains("if (appliedReadOnly != false) return"))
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
