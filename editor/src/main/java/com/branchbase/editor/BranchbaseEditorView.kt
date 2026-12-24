package com.branchbase.editor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Layout
import android.text.TextPaint
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.HorizontalScrollView
import androidx.annotation.RequiresApi
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 编辑器本体：**一个 [EditText] 打底**，外面套一层只负责「行号栏 + 滚动条」的 [ViewGroup]。
 *
 * ## 结构
 *
 * ```
 * BranchbaseEditorView            ← 画背景与行号栏（onDraw）、滚动条滑块（dispatchDraw）
 * └─ HorizontalScrollView         ← 只管横向滚动；纵向滚动是 EditText 自己的
 *    └─ CodeEditText              ← 文本、选区、输入法、光标
 * ```
 *
 * - **不换行**（代码排版）：EditText 的宽度是 `WRAP_CONTENT`，`HorizontalScrollView` 给它不设上限的
 *   宽度，于是每一行都排在一拍里，横向滚动交给外层。行号栏画在本层、**不跟着横向滚**，
 *   它的宽度就是 EditText 的左内边距。
 * - **换行**（纯文本排版）：EditText 的宽度是 `MATCH_PARENT`，按视口宽度折行，没有行号栏。
 *
 * 两种排版切换时只换字体、字号、行距与宽度，**不重建任何 View** —— 光标与滚动位置都留着。
 *
 * ## 行号栏
 *
 * 右对齐、左侧留白 8dp、**不画竖线**（与换内核前一致）。只给每个逻辑行的第一拍画号：
 * 自动换行折出来的续拍留空。行号栏与画布是同一块背景（本层一次画完），不会出现色带。
 */
internal class BranchbaseEditorView(context: Context) : ViewGroup(context) {

    /** 打底的输入框（包内可见：滚动锚点与后续功能直接操作它）。 */
    val editText = CodeEditText(context)

    private val horizontalScroller = HorizontalScrollView(context)

    /** 用户输入让文本变了（调用方主动换文本不会触发）。 */
    var onUserTextChanged: ((String) -> Unit)? = null

    /** 当前落在这层上的明暗 / 表面色（Compose 的 update 据此判要不要重设配色）。 */
    var appliedDark: Boolean = false
        private set
    var appliedSurface: Int? = null
        private set

    private var appliedReadOnly: Boolean? = null
    private var palette = EditorPalette.Light
    private var showLineNumbers = true
    private var wrap = false
    private var gutterWidth = 0
    private var suppressUserChange = false
    private var released = false

    private val gutterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }
    private val scrollThumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * 行号栏的续数缓存：从第 0 排数到第一个可见排要扫过前面所有排，滚动时每一帧都重数一遍太浪费。
     * 记下「上一次画到第几排、那时是第几个逻辑行」，下一次同一份排版且第一排在它之后就从那里接着数。
     * 文本一变就作废（`DynamicLayout` 可能原地重排，对象还是同一个）。
     */
    private var gutterCacheLayout: Layout? = null
    private var gutterCacheRow = -1
    private var gutterCacheLine = 0

    private val textWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            gutterCacheLayout = null
        }

        override fun afterTextChanged(s: Editable?) {
            updateGutterWidth()
            if (!suppressUserChange) onUserTextChanged?.invoke(s?.toString().orEmpty())
        }
    }

    init {
        setWillNotDraw(false)
        setBackgroundColor(palette.background)
        editText.apply {
            // 背景由本层画（行号栏要与画布同色）；输入框自身保持透明
            setBackgroundColor(Color.TRANSPARENT)
            gravity = Gravity.TOP or Gravity.START
            // 多行、不弹候选词（代码里拼写建议是噪音）；横屏不切成全屏输入框
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            // 纵向滚动条由本层画（不换行时输入框比视口宽，它自己的那条在视口外看不见）
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
        }
        horizontalScroller.apply {
            isVerticalScrollBarEnabled = false
            addView(editText, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        }
        addView(horizontalScroller, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        editText.addTextChangedListener(textWatcher)
        editText.onContentInvalidated = { invalidate() }
        editText.onCaretMoved = { ensureCaretVisible() }
    }

    // ───────────────────── 对外：配色 / 排版 / 只读 / 文本 ─────────────────────

    /**
     * 落配色。[surfaceOverride] 非空时整块画布（含行号栏）刷成它 —— 调用方把它设成页面自己的表面色，
     * 编辑器就不会在页面里贴一块颜色不同的砖。
     */
    fun applyPalette(dark: Boolean, surfaceOverride: Int?) {
        appliedDark = dark
        appliedSurface = surfaceOverride
        palette = EditorPalette.forDark(dark)
        setBackgroundColor(surfaceOverride ?: palette.background)
        editText.setTextColor(palette.text)
        editText.setHighlightColor(palette.selection)
        editText.bracketColor = palette.bracketPair
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) applyAccentColors()
        gutterPaint.color = palette.lineNumber
        scrollThumbPaint.color = palette.scrollBar
        editText.invalidate()
        invalidate()
    }

    /** 光标与选区手柄的颜色（API 29 起才有对外接口；更早的版本走系统主题的强调色）。 */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun applyAccentColors() {
        editText.setTextCursorDrawable(palette.cursor)
        editText.setTextSelectHandle(palette.handle)
    }

    /**
     * 落排版。代码：等宽 + 行号 + 不换行；纯文本：比例字体 + 无行号 + 自动换行。
     * 只换外观，不重建任何 View。
     */
    fun applyAppearance(appearance: EditorAppearance) {
        val code = appearance == EditorAppearance.CODE
        showLineNumbers = code
        wrap = !code
        editText.typeface = if (code) Typeface.MONOSPACE else Typeface.DEFAULT
        editText.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (code) CODE_TEXT_SIZE_SP else PLAIN_TEXT_SIZE_SP)
        // 行距用倍数而不是固定 dp：不同 ROM 的字体上下行高不同，倍数跟着字体走
        editText.setLineSpacing(0f, if (code) CODE_LINE_SPACING_MULTIPLIER else PLAIN_LINE_SPACING_MULTIPLIER)
        editText.bracketHighlightEnabled = code
        gutterPaint.typeface = editText.typeface
        gutterPaint.textSize = editText.textSize
        applyWrap()
        updateGutterWidth()
        editText.invalidate()
        invalidate()
    }

    /**
     * 只读：不画光标、**不抢焦点**（拿不到焦点的输入框建不了输入连接，键盘不会弹回来）。
     * 编辑：恢复可聚焦与光标。只读态仍然可以拖动滚动。
     *
     * 不去摘按键监听器 —— 焦点一丢输入法自己就收摊，摘监听器反而要小心装回去时拿到的是哪一个。
     */
    fun applyReadOnly(readOnly: Boolean) {
        if (appliedReadOnly == readOnly) return
        appliedReadOnly = readOnly
        if (readOnly) {
            editText.isCursorVisible = false
            editText.isLongClickable = false
            if (editText.isFocused) editText.clearFocus()
            editText.isFocusable = false
            editText.isFocusableInTouchMode = false
        } else {
            editText.isFocusable = true
            editText.isFocusableInTouchMode = true
            editText.isLongClickable = true
            editText.isCursorVisible = true
        }
        editText.invalidate()
    }

    /** 调用方主动换整段文本：回灌、回到开头，并且**不**当作用户输入上报。 */
    fun setTextFromCaller(text: String) {
        suppressUserChange = true
        try {
            editText.setText(text)
        } finally {
            suppressUserChange = false
        }
        editText.setSelection(0)
        editText.scrollTo(0, 0)
        horizontalScroller.scrollTo(0, 0)
        updateGutterWidth()
        invalidate()
    }

    /** 释放：摘掉监听与回调。AndroidView 卸载时调用。 */
    fun release() {
        if (released) return
        released = true
        editText.removeTextChangedListener(textWatcher)
        editText.onContentInvalidated = null
        editText.onCaretMoved = null
        onUserTextChanged = null
    }

    // ───────────────────── 对外：按行滚动（EditorScrollAnchor 用） ─────────────────────

    /** 当前最上面那一行（逻辑行，0 起）；还没布局时是 0。 */
    fun firstVisibleLine(): Int {
        val layout = editText.layout ?: return 0
        val text = editText.text ?: return 0
        if (layout.lineCount == 0) return 0
        val row = layout.getLineForVertical(editText.scrollY).coerceIn(0, layout.lineCount - 1)
        return EditorLines.logicalLineAt(text, layout.getLineStart(row))
    }

    /**
     * 把第 [line] 个逻辑行摆到最上面。返回 false = 还没布局好，调用方过一会儿再试。
     * 那一行已经在最上面时不动。
     */
    fun scrollToLineNow(line: Int): Boolean {
        // 排版刚换（代码 ⇄ 纯文本）还没量过：现在按旧排版算出来的位置是错的，等它量完
        if (editText.isLayoutRequested) return false
        val layout = editText.layout ?: return false
        val text = editText.text ?: return false
        if (layout.lineCount == 0 || editText.height == 0) return false
        if (line == firstVisibleLine()) return true
        val offset = EditorLines.offsetOfLine(text, line)
        editText.scrollTo(0, layout.getLineTop(layout.getLineForOffset(offset)))
        return true
    }

    // ───────────────────── 测量与布局 ─────────────────────

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = resolveSize(MeasureSpec.getSize(widthMeasureSpec), widthMeasureSpec)
        val height = resolveSize(MeasureSpec.getSize(heightMeasureSpec), heightMeasureSpec)
        horizontalScroller.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
        )
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        horizontalScroller.layout(0, 0, r - l, b - t)
    }

    // ───────────────────── 绘制：行号栏与滚动条 ─────────────────────

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val layout = editText.layout ?: return
        val text = editText.text ?: return
        if (!showLineNumbers || gutterWidth <= 0) return
        val viewport = editText.height
        if (viewport <= 0 || layout.lineCount == 0) return
        val scrollY = editText.scrollY
        val firstRow = layout.getLineForVertical(scrollY).coerceIn(0, layout.lineCount - 1)
        val lastRow = layout.getLineForVertical(scrollY + viewport).coerceIn(firstRow, layout.lineCount - 1)
        // 缓存记的是「画到第 gutterCacheRow 排时是第 gutterCacheLine 个逻辑行」，所以接着数要从下一排开始
        val continueFromCache = gutterCacheLayout === layout && gutterCacheRow in 0..firstRow
        val fromRow = if (continueFromCache) gutterCacheRow + 1 else 0
        var line = if (continueFromCache) gutterCacheLine else 0
        val right = (gutterWidth - GUTTER_GAP_DP.dp).toFloat()
        for (row in fromRow..lastRow) {
            if (row > 0 && EditorLines.startsLogicalLine(text, layout.getLineStart(row))) line++
            if (row < firstRow) continue
            canvas.drawText((line + 1).toString(), right, (layout.getLineBaseline(row) - scrollY).toFloat(), gutterPaint)
        }
        gutterCacheLayout = layout
        gutterCacheRow = lastRow
        gutterCacheLine = line
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        drawScrollThumb(canvas)
    }

    /** 纵向滚动条滑块（轨道透明）：内容不足一屏时不画。 */
    private fun drawScrollThumb(canvas: Canvas) {
        val layout = editText.layout ?: return
        val viewport = editText.height
        if (viewport <= 0) return
        val content = layout.height + editText.paddingTop + editText.paddingBottom
        if (content <= viewport) return
        val thumb = max(SCROLL_THUMB_MIN_DP.dp, viewport.toFloat() * viewport / content)
        val track = viewport - thumb
        val top = track * editText.scrollY / (content - viewport)
        val width = SCROLL_THUMB_WIDTH_DP.dp
        val right = getWidth() - SCROLL_THUMB_MARGIN_DP.dp
        canvas.drawRoundRect(right - width, top, right, top + thumb, width / 2f, width / 2f, scrollThumbPaint)
    }

    // ───────────────────── 内部 ─────────────────────

    /**
     * 换行与否只由 EditText 的宽度决定：`WRAP_CONTENT` 排成一行行不折，`MATCH_PARENT` 按视口折。
     *
     * `setHorizontallyScrolling` 自己会把宽度改成 `WRAP_CONTENT`（框架的实现如此），所以必须**先**调它、
     * **后**定宽度，否则换行那一档会被它改回不换行。
     */
    private fun applyWrap() {
        editText.setHorizontallyScrolling(!wrap)
        val width = if (wrap) LayoutParams.MATCH_PARENT else LayoutParams.WRAP_CONTENT
        val params = editText.layoutParams
        if (params.width != width) {
            params.width = width
            editText.requestLayout()
        }
    }

    /** 行号栏的宽度 = 左侧留白 + 位数 × 数字宽 + 与正文的间距；它就是 EditText 的左内边距。 */
    private fun updateGutterWidth() {
        val text = editText.text
        val width = if (showLineNumbers && text != null) {
            val digits = EditorLines.digitsFor(EditorLines.lineCount(text))
            (GUTTER_MARGIN_DP.dp + digits * gutterPaint.measureText("0") + GUTTER_GAP_DP.dp).roundToInt()
        } else {
            0
        }
        if (width == gutterWidth) return
        gutterWidth = width
        editText.setPadding(width, 0, 0, 0)
        invalidate()
    }

    /**
     * 不换行时把横向滚动条带到光标处。
     *
     * `TextView` 自己的「把光标滚进视口」只在它比内容窄时横向滚，而这里它与内容一样宽，
     * 横向滚动是外层 `HorizontalScrollView` 的事 —— 光标跑出视口就没人管了，所以这里补上。
     */
    private fun ensureCaretVisible() {
        if (wrap) return
        val layout = editText.layout ?: return
        val viewport = horizontalScroller.width
        if (viewport <= 0) return
        val text = editText.text ?: return
        val offset = editText.selectionEnd.coerceIn(0, text.length)
        val x = editText.paddingLeft + layout.getPrimaryHorizontal(offset)
        val margin = CARET_MARGIN_DP.dp
        val scrollX = horizontalScroller.scrollX
        when {
            x < scrollX + margin -> horizontalScroller.scrollTo(max(0, (x - margin).roundToInt()), 0)
            x > scrollX + viewport - margin -> horizontalScroller.scrollTo((x - viewport + margin).roundToInt(), 0)
        }
    }

    private val Float.dp: Float get() = this * resources.displayMetrics.density

    private companion object {
        /**
         * 正文字号（sp）与行距倍数。
         *
         * 代码（12 / 16）：编辑态与只读预览用同一个字号与行高。纯文本（14 / 22）：与文件页纯文本只读正文同一套。
         * 行距用倍数：等宽字体 12sp 的上下行高约 14sp，×1.15 ≈ 16sp；比例字体 14sp ≈ 16.4sp，×1.35 ≈ 22sp。
         */
        const val CODE_TEXT_SIZE_SP = 12f
        const val CODE_LINE_SPACING_MULTIPLIER = 1.15f
        const val PLAIN_TEXT_SIZE_SP = 14f
        const val PLAIN_LINE_SPACING_MULTIPLIER = 1.35f

        /** 行号栏左侧留白（dp）。 */
        const val GUTTER_MARGIN_DP = 8f

        /** 行号与正文之间的间距（dp）。 */
        const val GUTTER_GAP_DP = 8f

        /** 光标离视口边缘至少这么远（dp），免得贴着边看不清。 */
        const val CARET_MARGIN_DP = 24f

        const val SCROLL_THUMB_WIDTH_DP = 3f
        const val SCROLL_THUMB_MIN_DP = 24f
        const val SCROLL_THUMB_MARGIN_DP = 2f
    }
}
