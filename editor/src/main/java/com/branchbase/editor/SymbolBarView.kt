package com.branchbase.editor

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 符号栏本体：一个自绘背景、带着 18 个键视图与一个标签视图的 [ViewGroup]。
 *
 * ## 为什么是 ViewGroup 而不是一排 Compose 按钮
 *
 * 栏顶要跟手走、拖到一半要取消按键 —— 手势与布局是一体的，交给一层 View 最好算；
 * 键仍然用子视图（`TextView`），按下高亮走 `RippleDrawable`，读屏也能逐个摸到它们。
 *
 * ## 触摸
 *
 * 所有触摸都由本层拦下（[onInterceptTouchEvent] 恒为 true），子视图收不到手指事件：
 * 按下、移动、抬手都交给 [SymbolBarGesture] 判「点按 / 拖动 / 作废」，命中测试走 [SymbolBarGeometry]。
 * 读屏双击某个键走子视图自己的点击监听，不经过触摸。
 *
 * 本层不可聚焦：手指按在栏上不会把输入焦点从编辑框里拿走，键盘不会收。
 */
internal class SymbolBarView(context: Context) : ViewGroup(context) {

    /** 栏高（页面那侧按它定高；拖动 / 吸附时由本层改写）。 */
    var state: SymbolBarState? = null

    /** 标签栏上的名字（「默认」）。 */
    var tabLabel: String = ""
        set(value) {
            if (field == value) return
            field = value
            tabView.text = value
            // 标签变宽变窄了：下一轮要重新量（量过的那一档只认栏宽）
            measuredForWidth = -1
            requestLayout()
            invalidate()
        }

    /** 一个键被按下（手指点按，或读屏激活）。 */
    var onKey: ((SymbolKey) -> Unit)? = null

    /** 当前落在本层上的明暗（Compose 的 update 据此判要不要重设配色）。 */
    var appliedDark: Boolean? = null
        private set

    private val density = resources.displayMetrics.density
    private val geometry = SymbolBarGeometry(density)
    private val gesture = SymbolBarGesture(geometry, ViewConfiguration.get(context).scaledTouchSlop.toFloat())
    private val keys = SymbolKeys.DefaultKeys
    private val rows = SymbolKeys.DefaultRows

    private val indicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val tabView = TextView(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        includeFontPadding = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, TAB_TEXT_SIZE_SP)
        isFocusable = false
    }

    private val keyViews = keys.map { key ->
        TextView(context).apply {
            text = key.label
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, KEY_TEXT_SIZE_SP)
            isFocusable = false
            isClickable = true
            contentDescription = key.label
            // 手指触摸到不了这里（被本层拦下）；这个监听只给读屏的「双击激活」用
            setOnClickListener { onKey?.invoke(key) }
        }
    }

    /** 栏高（像素）：拖动 / 吸附时每一帧改写，页面那侧据此重新定高。 */
    private var currentHeight = geometry.collapsedHeight
    private var snapAnimator: ValueAnimator? = null
    private var pressedIndex = -1
    private var measuredForWidth = -1
    private var laidOutWidth = -1
    private var laidOutStackTop = Int.MIN_VALUE
    private var released = false

    init {
        setWillNotDraw(false)
        isFocusable = false
        isFocusableInTouchMode = false
        addView(tabView)
        keyViews.forEach { addView(it) }
    }

    /** 落配色：栏底、键面文字、按下高亮、标签与分隔线一起走。 */
    fun applyPalette(dark: Boolean) {
        if (appliedDark == dark) return
        appliedDark = dark
        val palette = EditorPalette.forDark(dark)
        setBackgroundColor(palette.symbolBar)
        tabView.setTextColor(palette.symbolTab)
        indicatorPaint.color = palette.symbolTab
        dividerPaint.color = palette.symbolDivider
        keyViews.forEach { view ->
            view.setTextColor(palette.symbolKey)
            view.background = keyBackground(palette.symbolKeyPressed)
        }
        invalidate()
    }

    /** 释放：停掉动画、摘掉回调。AndroidView 卸载时调用。 */
    fun release() {
        if (released) return
        released = true
        snapAnimator?.cancel()
        snapAnimator = null
        onKey = null
        state = null
        keyViews.forEach { it.setOnClickListener(null) }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        snapAnimator?.cancel()
        syncPressed()
    }

    // ───────────────────── 触摸 ─────────────────────

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (released) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                snapAnimator?.cancel()
                val key = geometry.keyAt(event.x, event.y, width, currentHeight)
                // 纵向用屏幕坐标：栏自己跟着手指长高，顶边在动，栏内坐标算不出真实位移
                gesture.down(key, event.x, event.rawY, currentHeight)
            }
            MotionEvent.ACTION_MOVE -> gesture.move(event.x, event.rawY)?.let { publishHeight(it) }
            MotionEvent.ACTION_UP -> when (val release = gesture.up()) {
                is SymbolBarGesture.Release.Tap -> onKey?.invoke(keys[release.keyIndex])
                is SymbolBarGesture.Release.DragEnd -> animateTo(release.height)
                SymbolBarGesture.Release.Nothing -> Unit
            }
            // 系统把手势收走、或第二根手指落下：这次手势作废，栏回到起拖时的高度
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN ->
                gesture.cancel()?.let { publishHeight(it) }
            else -> return true
        }
        syncPressed()
        return true
    }

    /** 把「哪个键按着」同步到子视图上：按下高亮由子视图自己的背景画。 */
    private fun syncPressed() {
        val pressed = gesture.pressedKey
        if (pressed == pressedIndex) return
        if (pressedIndex >= 0) keyViews[pressedIndex].isPressed = false
        if (pressed >= 0) keyViews[pressed].isPressed = true
        pressedIndex = pressed
    }

    private fun publishHeight(heightPx: Float) {
        currentHeight = heightPx
        val state = state
        if (state != null) {
            state.heightDp = heightPx / density
        } else {
            // 没接上页面（不该发生）：退回到自己请求重新布局
            requestLayout()
        }
        invalidate()
    }

    /** 松手后滑到吸附的那一档（与拖动走同一条路径：只是把高度一步步送过去）。 */
    private fun animateTo(target: Float) {
        val start = currentHeight
        if (abs(target - start) < 1f) {
            publishHeight(target)
            return
        }
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofFloat(start, target).apply {
            duration = SNAP_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { publishHeight(it.animatedValue as Float) }
            start()
        }
    }

    // ───────────────────── 测量与布局 ─────────────────────

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = resolveSize(currentHeight.roundToInt(), heightMeasureSpec)
        if (width != measuredForWidth) {
            measuredForWidth = width
            val keyWidth = max(0, (geometry.cellWidth(width) - geometry.keyInset * 2).roundToInt())
            val keyHeight = max(0, (geometry.keyHeight - geometry.keyInset * 2).roundToInt())
            keyViews.forEach { view ->
                view.measure(
                    MeasureSpec.makeMeasureSpec(keyWidth, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(keyHeight, MeasureSpec.EXACTLY),
                )
            }
            tabView.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(geometry.tabHeight.roundToInt(), MeasureSpec.EXACTLY),
            )
        }
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), height)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val width = r - l
        val stackTop = geometry.stackTop((b - t).toFloat()).roundToInt()
        // 栏高变了但这一摞键的顶边没动（拖动的前半段）时不必重排子视图
        if (width == laidOutWidth && stackTop == laidOutStackTop) return
        laidOutWidth = width
        laidOutStackTop = stackTop
        val inset = geometry.keyInset.roundToInt()
        val rowHeight = geometry.keyHeight.roundToInt()
        // 标签名字居中（2026-12-25 裁决）；名字比栏还宽时退回左留白
        val tabLeft = max(TAB_PADDING_DP.dp, (width - tabView.measuredWidth) / 2)
        tabView.layout(tabLeft, stackTop - tabView.measuredHeight, tabLeft + tabView.measuredWidth, stackTop)
        var index = 0
        rows.forEachIndexed { row, rowKeys ->
            rowKeys.indices.forEach { column ->
                val view = keyViews[index++]
                val cellLeft = (geometry.cellWidth(width) * column).roundToInt() + inset
                val top = stackTop + row * rowHeight + inset
                view.layout(cellLeft, top, cellLeft + view.measuredWidth, top + view.measuredHeight)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // 标签栏整条露出来之前不画指示条与分隔线：收起态它整个在栏外，露半截会像一条无主的线
        val height = height.toFloat()
        if (tabLabel.isEmpty() || geometry.tabTop(height) < 0f) return
        val stackTop = geometry.stackTop(height)
        // 指示条跟着名字走（名字居中，不再从左边起）
        canvas.drawRect(tabView.left.toFloat(), stackTop - INDICATOR_HEIGHT_DP.dp, tabView.right.toFloat(), stackTop, indicatorPaint)
        canvas.drawRect(0f, stackTop, width.toFloat(), stackTop + DIVIDER_HEIGHT_DP.dp, dividerPaint)
    }

    /**
     * 子视图只画在栏里。
     *
     * 收起态标签栏整条落在栏的上沿之外（[SymbolBarGeometry.tabTop] 为负），按设计应当看不见；
     * 实测画到栏外的部分并没有被裁掉，「默认」就压在了编辑器最后一行上（742 真机所见）。
     * 自己裁一刀：收起态看不见，拖动时标签栏从顶边滑进滑出。
     */
    override fun dispatchDraw(canvas: Canvas) {
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        super.dispatchDraw(canvas)
        canvas.restore()
    }

    // ───────────────────── 内部 ─────────────────────

    /** 键面的按下高亮：圆角矩形里的水波纹。 */
    private fun keyBackground(rippleColor: Int): RippleDrawable = RippleDrawable(
        ColorStateList.valueOf(rippleColor),
        null,
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = KEY_RADIUS_DP * density
            setColor(Color.WHITE)
        },
    )

    private val Float.dp: Int get() = (this * density).roundToInt()

    private companion object {
        const val KEY_TEXT_SIZE_SP = 16f
        const val TAB_TEXT_SIZE_SP = 13f
        const val KEY_RADIUS_DP = 6f
        const val TAB_PADDING_DP = 16f
        const val INDICATOR_HEIGHT_DP = 2f
        const val DIVIDER_HEIGHT_DP = 0.5f

        /** 松手后吸附到某一档的动画时长（毫秒）。 */
        const val SNAP_DURATION_MS = 160L
    }
}
