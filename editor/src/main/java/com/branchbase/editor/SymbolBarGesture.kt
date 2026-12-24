package com.branchbase.editor

import kotlin.math.abs
import kotlin.math.max

/**
 * 符号栏上的手势 —— **纯状态机**，不碰 Android 运行时（`SymbolBarGestureTest` 直接钉）。
 *
 * 一根手指按下去之后只有三种走向：
 *
 * 1. **点按**：手指没怎么动就抬手 → 按下的那个键生效（[Release.Tap]）。
 * 2. **上下拖**：纵向挪动超过触摸阈值 → 栏顶跟手走，抬手后吸附到最近的一档（[Release.DragEnd]）。
 *    拖动期间那个键一直保持按下高亮，但**不插入字符**。
 * 3. **作废**：横向滑走（多半是想点别的键）、按在标签栏空白处又没拖、或者手势被系统打断 → 什么都不发生。
 *
 * 拖动用的纵坐标是**屏幕坐标**（`MotionEvent.rawY`）：栏自己跟着手指长高，顶边在动，
 * 用栏内坐标算位移会变成「手指走一截、栏只长半截」。
 */
internal class SymbolBarGesture(
    private val geometry: SymbolBarGeometry,
    private val touchSlop: Float,
) {

    /** 一次抬手的结果。 */
    sealed interface Release {
        /** 没拖过：按下时那个键生效。 */
        data class Tap(val keyIndex: Int) : Release

        /** 拖过：栏停在 [height]（已经吸附到某一档）。 */
        data class DragEnd(val height: Float) : Release

        /** 什么都没发生。 */
        data object Nothing : Release
    }

    /** 当前按着高亮的键（摊平下标）；没有就是 -1。 */
    var pressedKey: Int = -1
        private set

    /** 是不是正在拖动。 */
    var isDragging: Boolean = false
        private set

    private var active = false
    private var abandoned = false
    private var downX = 0f
    private var downY = 0f
    private var anchorY = 0f
    private var anchorHeight = 0f
    private var startHeight = 0f
    private var currentHeight = 0f
    private var startedExpanded = false

    /**
     * 手指按下。[keyIndex] 是按下的键（没按在键上是 -1），[x] / [y] 是屏幕坐标，[height] 是栏当前的高度。
     */
    fun down(keyIndex: Int, x: Float, y: Float, height: Float) {
        active = true
        abandoned = false
        isDragging = false
        pressedKey = keyIndex
        downX = x
        downY = y
        anchorY = y
        anchorHeight = geometry.clampHeight(height)
        startHeight = anchorHeight
        currentHeight = anchorHeight
        startedExpanded = geometry.isExpanded(anchorHeight)
    }

    /**
     * 手指移动。返回拖动中栏的新高度；没在拖动时返回 null（栏不动）。
     */
    fun move(x: Float, y: Float): Float? {
        if (!active || abandoned) return null
        if (!isDragging) {
            val dx = abs(x - downX)
            val dy = abs(y - downY)
            if (max(dx, dy) <= touchSlop) return null
            if (dy < dx) {
                // 横着滑走：这次按键作废（也不拖）
                abandoned = true
                pressedKey = -1
                return null
            }
            isDragging = true
        }
        val wanted = anchorHeight + (anchorY - y)
        val clamped = geometry.clampHeight(wanted)
        if (clamped != wanted) {
            // 拖到头了：把锚点挪到当前位置，往回走时栏立刻跟着回，而不是先走完多拖的那一截
            anchorY = y
            anchorHeight = clamped
        }
        currentHeight = clamped
        return clamped
    }

    /** 手指抬起。 */
    fun up(): Release {
        if (!active) return Release.Nothing
        val key = pressedKey
        val dragging = isDragging
        val height = currentHeight
        reset()
        return when {
            dragging -> Release.DragEnd(geometry.snapHeight(height, startedExpanded))
            key >= 0 -> Release.Tap(key)
            else -> Release.Nothing
        }
    }

    /** 手势被打断（系统拦截、第二根手指落下）。拖到一半被打断时返回要恢复成的高度（起拖时那一档），否则返回 null。 */
    fun cancel(): Float? {
        if (!active) return null
        val wasDragging = isDragging
        val height = startHeight
        reset()
        return if (wasDragging) height else null
    }

    private fun reset() {
        active = false
        abandoned = false
        isDragging = false
        pressedKey = -1
    }
}
