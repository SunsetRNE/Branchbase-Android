package com.branchbase.editor

import android.content.Context
import android.text.Spannable
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.EditText
import android.widget.OverScroller
import kotlin.math.abs
import kotlin.math.max

/**
 * 打底的 [EditText]：只加三件 `TextView` 自己没有对外接口的事。
 *
 * 1. **把变化告诉外层**：滚动 / 文本 / 选区 / 布局变了就回调，[BranchbaseEditorView] 据此重画行号栏；
 *    光标动了另外回调一次，外层把横向滚动条带到光标处。
 * 2. **括号配对高亮**：光标紧挨括号时给这一对挂背景色（[BracketMatcher] 算位置）。
 * 3. **纵向甩动**：EditText 只能拖动滚动、没有惯性；这里补一个最朴素的 `OverScroller`。
 *
 * 选区手柄、放大镜、输入法（含合成）、剪贴板、滚动全是 EditText 自带的，这里不碰。
 */
internal class CodeEditText(context: Context) : EditText(context) {

    /** 内容 / 选区 / 滚动 / 布局变了：外层要重画行号栏。 */
    var onContentInvalidated: (() -> Unit)? = null

    /** 光标移动了：外层据此把横向滚动条带到光标处（不换行排版用）。 */
    var onCaretMoved: (() -> Unit)? = null

    /** 括号配对高亮是否开启（代码排版开、纯文本排版关）。 */
    var bracketHighlightEnabled: Boolean = false

    /** 括号配对的背景色（ARGB）。 */
    var bracketColor: Int = 0

    private val bracketSpans = ArrayList<BackgroundColorSpan>(2)

    private val flingScroller = OverScroller(context)
    private var velocityTracker: VelocityTracker? = null
    private var trackingTouch = false

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        onContentInvalidated?.invoke()
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        updateBracketHighlight()
        onCaretMoved?.invoke()
        onContentInvalidated?.invoke()
    }

    override fun onTextChanged(text: CharSequence?, start: Int, lengthBefore: Int, lengthAfter: Int) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)
        updateBracketHighlight()
        onContentInvalidated?.invoke()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // 只通知重画行号栏。这里**不**报「光标动了」：键盘弹出 / 收起也会重新布局，
        // 每次都把横向滚动条拉回光标处，会把用户手动滚到别处看的那一段弹回去。
        onContentInvalidated?.invoke()
    }

    // ───────────────────── 括号配对 ─────────────────────

    /**
     * 重新算一次配对并挂上背景色。
     *
     * 每次都先把上一对摘掉再挂新的：文本一变，旧 span 的位置会被 `Spannable` 跟着挪，
     * 留着就是「高亮停在错的地方」。选区不是光标（有选区）时不画。
     */
    private fun updateBracketHighlight() {
        val editable = text ?: return
        if (editable !is Spannable) return
        bracketSpans.forEach { editable.removeSpan(it) }
        bracketSpans.clear()
        if (!bracketHighlightEnabled) return
        if (selectionStart != selectionEnd) return
        val pair = BracketMatcher.match(editable, selectionEnd) ?: return
        pair.forEach { position ->
            val span = BackgroundColorSpan(bracketColor)
            editable.setSpan(span, position, position + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            bracketSpans.add(span)
        }
    }

    // ───────────────────── 纵向甩动 ─────────────────────

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                flingScroller.forceFinished(true)
                trackingTouch = true
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
            }
            MotionEvent.ACTION_MOVE -> if (trackingTouch) velocityTracker?.addMovement(event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (trackingTouch) {
                    trackingTouch = false
                    velocityTracker?.let { tracker ->
                        tracker.addMovement(event)
                        tracker.computeCurrentVelocity(VELOCITY_UNITS_PX_PER_SECOND)
                        startFling(tracker.yVelocity)
                        tracker.recycle()
                    }
                    velocityTracker = null
                }
            }
        }
        return super.onTouchEvent(event)
    }

    /**
     * 抬手时按纵向速度起甩。
     *
     * 有选区时不甩：那一下拖的多半是选区手柄（手柄拖到边缘时框架自己在滚），给惯性只会失控。
     */
    private fun startFling(velocityY: Float) {
        if (abs(velocityY) <= ViewConfiguration.get(context).scaledMinimumFlingVelocity) return
        if (selectionStart != selectionEnd) return
        val maxScroll = maxScrollY()
        if (maxScroll <= 0) return
        flingScroller.fling(0, scrollY.coerceIn(0, maxScroll), 0, -velocityY.toInt(), 0, 0, 0, maxScroll)
        postInvalidateOnAnimation()
    }

    override fun computeScroll() {
        if (flingScroller.computeScrollOffset()) {
            scrollTo(scrollX, flingScroller.currY)
            postInvalidateOnAnimation()
        }
    }

    /** 纵向最多能滚多远（像素）；内容不足一屏时是 0。 */
    private fun maxScrollY(): Int {
        val layout = layout ?: return 0
        return max(0, layout.height + paddingTop + paddingBottom - height)
    }

    private companion object {
        const val VELOCITY_UNITS_PX_PER_SECOND = 1000
    }
}
