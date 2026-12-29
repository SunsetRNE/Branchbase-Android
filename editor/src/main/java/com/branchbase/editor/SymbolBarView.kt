package com.branchbase.editor

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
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
 * 符号栏本体：一个自绘背景、带着标签视图（每个标签页一个）与当前页键视图的 [ViewGroup]。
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
 * 按在标签上没拖就抬手 = 切到那一页（837）。读屏双击某个键或标签走子视图自己的点击监听，不经过触摸。
 *
 * 本层不可聚焦：手指按在栏上不会把输入焦点从编辑框里拿走，键盘不会收。
 */
internal class SymbolBarView(context: Context) : ViewGroup(context) {

    /** 栏高（页面那侧按它定高；拖动 / 吸附时由本层改写）。 */
    var state: SymbolBarState? = null

    /** 整套布局（标签页与键位；837）：变了就重建标签视图与键视图。 */
    var layout: SymbolBarLayout = SymbolBarLayout.default("")
        set(value) {
            if (field == value) return
            field = value
            rebuild()
        }

    /** 当前标签页的下标（越界收进范围内）；变了就换掉键视图。 */
    var activeTab: Int = 0
        set(value) {
            val clamped = value.coerceIn(0, (layout.tabs.size - 1).coerceAtLeast(0))
            if (field == clamped) return
            field = clamped
            rebuild()
        }

    /** 一个键被按下（手指点按，或读屏激活）。 */
    var onKey: ((SymbolKey) -> Unit)? = null

    /** 点了某个标签（手指点按，或读屏激活）。 */
    var onTab: ((Int) -> Unit)? = null

    /** 当前落在本层上的明暗（Compose 的 update 据此判要不要重设配色）。 */
    var appliedDark: Boolean? = null
        private set

    private val density = resources.displayMetrics.density
    private val geometry = SymbolBarGeometry(density)
    private val gesture = SymbolBarGesture(geometry, ViewConfiguration.get(context).scaledTouchSlop.toFloat())

    /** 当前标签页的键（摊平）与每排的键数（按 7 列折行，不足 21 个时后面的排空着、不画）。 */
    private var keys: List<SymbolKey> = emptyList()
    private var rows: List<Int> = emptyList()
    private var keyViews: List<TextView> = emptyList()
    private var tabViews: List<TextView> = emptyList()

    private var palette = EditorPalette.forDark(false)
    private val indicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 栏高（像素）：拖动 / 吸附时每一帧改写，页面那侧据此重新定高。 */
    private var currentHeight = geometry.collapsedHeight
    private var snapAnimator: ValueAnimator? = null
    private var pressedIndex = -1
    private var pressedTab = -1
    private var measuredForWidth = -1
    private var laidOutWidth = -1
    private var laidOutStackTop = Int.MIN_VALUE
    private var released = false

    init {
        setWillNotDraw(false)
        isFocusable = false
        isFocusableInTouchMode = false
        rebuild()
    }

    /** 按 [layout] 与 [activeTab] 重建子视图：每个标签页一个标签视图，当前页每个键一个键视图。 */
    private fun rebuild() {
        removeAllViews()
        tabViews = layout.tabs.mapIndexed { index, tab ->
            TextView(context).apply {
                text = tab.name
                gravity = Gravity.CENTER_VERTICAL
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, TAB_TEXT_SIZE_SP)
                setPadding(TAB_GAP_DP.dp, 0, TAB_GAP_DP.dp, 0)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                isFocusable = false
                isClickable = true
                contentDescription = tab.name
                // 手指触摸到不了这里（被本层拦下）；这个监听只给读屏的「双击激活」用
                setOnClickListener { onTab?.invoke(index) }
            }
        }
        keys = layout.tabs.getOrNull(activeTab)?.keys ?: emptyList()
        rows = SymbolBarGeometry.rowSizes(keys.size)
        keyViews = keys.map { key ->
            TextView(context).apply {
                text = key.label
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, KEY_TEXT_SIZE_SP)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                isFocusable = false
                isClickable = true
                contentDescription = key.label
                // 手指触摸到不了这里（被本层拦下）；这个监听只给读屏的「双击激活」用
                setOnClickListener { onKey?.invoke(key) }
            }
        }
        tabViews.forEach { addView(it) }
        keyViews.forEach { addView(it) }
        paintViews()
        pressedIndex = -1
        pressedTab = -1
        // 子视图换了：下一轮要重新量与排
        measuredForWidth = -1
        laidOutWidth = -1
        requestLayout()
        invalidate()
    }

    /** 落配色：栏底、键面文字、按下高亮、标签与分隔线一起走。 */
    fun applyPalette(dark: Boolean) {
        if (appliedDark == dark) return
        appliedDark = dark
        palette = EditorPalette.forDark(dark)
        setBackgroundColor(palette.symbolBar)
        indicatorPaint.color = palette.symbolTab
        dividerPaint.color = palette.symbolDivider
        paintViews()
        invalidate()
    }

    /** 把当前配色落到子视图上（刚建好或换了配色时）。 */
    private fun paintViews() {
        tabViews.forEachIndexed { index, view ->
            view.setTextColor(palette.symbolTab)
            // 当前页全亮，其余的压暗
            view.alpha = if (index == activeTab) 1f else TAB_INACTIVE_ALPHA
        }
        keyViews.forEach { view ->
            view.setTextColor(palette.symbolKey)
            view.background = keyBackground(palette.symbolKeyPressed)
        }
    }

    /** 释放：停掉动画、摘掉回调。AndroidView 卸载时调用。 */
    fun release() {
        if (released) return
        released = true
        snapAnimator?.cancel()
        snapAnimator = null
        onKey = null
        onTab = null
        state = null
        keyViews.forEach { it.setOnClickListener(null) }
        tabViews.forEach { it.setOnClickListener(null) }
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
                val key = geometry.keyAt(event.x, event.y, width, currentHeight, rows)
                pressedTab = if (key < 0) tabIndexAt(event.x, event.y) else -1
                // 纵向用屏幕坐标：栏自己跟着手指长高，顶边在动，栏内坐标算不出真实位移
                gesture.down(key, event.x, event.rawY, currentHeight)
            }
            MotionEvent.ACTION_MOVE -> gesture.move(event.x, event.rawY)?.let { publishHeight(it) }
            MotionEvent.ACTION_UP -> {
                val tappedTab = pressedTab
                pressedTab = -1
                when (val release = gesture.up()) {
                    // 点按才插入字符（布局在手指按着的时候换过：下标对不上就不插）
                    is SymbolBarGesture.Release.Tap -> if (release.keyIndex in keys.indices) onKey?.invoke(keys[release.keyIndex])
                    // 拖动只决定栏停在哪一档
                    is SymbolBarGesture.Release.DragEnd -> animateTo(release.height)
                    // 按在标签上没拖就抬手：切到那一页；按在标签栏空白处什么都不发生
                    SymbolBarGesture.Release.Nothing -> if (tappedTab >= 0) onTab?.invoke(tappedTab)
                }
            }
            // 系统把手势收走、或第二根手指落下：这次手势作废，栏回到起拖时的高度
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                pressedTab = -1
                gesture.cancel()?.let { publishHeight(it) }
            }
            else -> return true
        }
        syncPressed()
        return true
    }

    /** 命中测试：按在哪个标签上（标签栏整条露出来才算）；没按在标签上返回 -1。 */
    private fun tabIndexAt(x: Float, y: Float): Int {
        if (tabViews.isEmpty() || geometry.tabTop(currentHeight) < 0f) return -1
        if (y < geometry.tabTop(currentHeight) || y >= geometry.stackTop(currentHeight)) return -1
        return tabViews.indexOfFirst { x >= it.left && x < it.right }
    }

    /** 把「哪个键按着」同步到子视图上：按下高亮由子视图自己的背景画。 */
    private fun syncPressed() {
        val pressed = gesture.pressedKey
        if (pressed == pressedIndex) return
        if (pressedIndex in keyViews.indices) keyViews[pressedIndex].isPressed = false
        if (pressed in keyViews.indices) keyViews[pressed].isPressed = true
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
            // 标签均分栏宽：页数多、名字长时不会把整排撑出栏外（名字太长就省略）
            val tabShare = max(0, (width - TAB_PADDING_DP.dp * 2) / max(1, tabViews.size))
            tabViews.forEach { view ->
                view.measure(
                    MeasureSpec.makeMeasureSpec(tabShare, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(geometry.tabHeight.roundToInt(), MeasureSpec.EXACTLY),
                )
            }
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
        // 标签整排居中（2026-12-25 裁决）；整排比栏还宽时退回左留白
        val tabsWidth = tabViews.sumOf { it.measuredWidth }
        val tabLeft = max(TAB_PADDING_DP.dp, (width - tabsWidth) / 2)
        var left = tabLeft
        tabViews.forEach { view ->
            view.layout(left, stackTop - view.measuredHeight, left + view.measuredWidth, stackTop)
            left += view.measuredWidth
        }
        var index = 0
        rows.forEachIndexed { row, count ->
            for (column in 0 until count) {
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
        val tabView = tabViews.getOrNull(activeTab) ?: return
        if (geometry.tabTop(height) < 0f) return
        val stackTop = geometry.stackTop(height)
        // 指示条跟着当前页的名字走（名字居中，不再从左边起）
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

        /** 标签名字左右各留这么多（dp），相邻的标签不至于贴在一起。 */
        const val TAB_GAP_DP = 8f

        /** 不是当前页的标签压到这么亮。 */
        const val TAB_INACTIVE_ALPHA = 0.5f
        const val INDICATOR_HEIGHT_DP = 2f
        const val DIVIDER_HEIGHT_DP = 0.5f

        /** 松手后吸附到某一档的动画时长（毫秒）。 */
        const val SNAP_DURATION_MS = 160L
    }
}
