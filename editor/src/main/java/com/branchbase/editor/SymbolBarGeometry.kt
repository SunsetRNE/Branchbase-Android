package com.branchbase.editor

import kotlin.math.floor
import kotlin.math.max

/**
 * 符号栏的几何 —— **纯计算**，不碰 Android 运行时（`SymbolBarGeometryTest` 直接钉）。
 *
 * ## 两档
 *
 * - 收起态：上下留白 + 第 1 排键（7 个），标签栏整个在栏外、看不见。
 * - 展开态：上下留白 + 标签栏 + 三排键。
 *
 * ## 拖动时键怎么摆
 *
 * 栏的底边不动（贴着键盘上沿），顶边跟手上下走，夹在两档之间。键位按「三排键这一摞」定位：
 * 摞的顶边 = `max(留白, 栏高 - 留白 - 三排键高)`。于是拖动分两段 ——
 * 栏从收起态往上长时，第 1 排键一直贴着顶边（也就是一直在手指下面），第 2、3 排从底边露出来；
 * 三排都露出来之后摞被底边带着往下让，标签栏从上面滑进来。
 *
 * 这套定位只看栏高，所以松手后的吸附动画与拖动是同一条路径，不会跳。
 */
internal class SymbolBarGeometry(density: Float) {

    /** 上下留白。 */
    val padding = PADDING_DP * density

    /** 标签栏高度。 */
    val tabHeight = TAB_HEIGHT_DP * density

    /** 一排键的高度。 */
    val keyHeight = KEY_HEIGHT_DP * density

    /** 键面比格子四周各缩进这么多（键与键之间留缝）。 */
    val keyInset = KEY_INSET_DP * density

    /** 排数（出厂 3）。 */
    val rowCount = SymbolKeys.DefaultRows.size

    /** 列数（出厂 7）。 */
    val columnCount = SymbolKeys.DefaultRows.maxOf { it.size }

    /** 收起态栏高。 */
    val collapsedHeight = padding * 2 + keyHeight

    /** 展开态栏高。 */
    val expandedHeight = padding * 2 + tabHeight + keyHeight * rowCount

    /** 把任意高度收进两档之间。 */
    fun clampHeight(height: Float): Float = height.coerceIn(collapsedHeight, expandedHeight)

    /**
     * 松手后停在哪一档：**离哪一档近就停在哪一档**；正好在正中时保持起拖时的那一档。
     *
     * 参考材料里两次抬手都已经在档位上，吸附规则没有依据可抄，这是本项目的口径。
     */
    fun snapHeight(height: Float, wasExpanded: Boolean): Float {
        val clamped = clampHeight(height)
        val toCollapsed = clamped - collapsedHeight
        val toExpanded = expandedHeight - clamped
        return when {
            toCollapsed < toExpanded -> collapsedHeight
            toExpanded < toCollapsed -> expandedHeight
            else -> if (wasExpanded) expandedHeight else collapsedHeight
        }
    }

    /** 这个高度算不算展开态（过半即算）。 */
    fun isExpanded(height: Float): Boolean = height >= (collapsedHeight + expandedHeight) / 2f

    /** 三排键这一摞的顶边。 */
    fun stackTop(height: Float): Float = max(padding, height - padding - keyHeight * rowCount)

    /** 第 [row] 排键的顶边。 */
    fun rowTop(row: Int, height: Float): Float = stackTop(height) + row * keyHeight

    /** 标签栏的顶边（收起态是负数：整条在栏外）。 */
    fun tabTop(height: Float): Float = stackTop(height) - tabHeight

    /** 一列的宽度（栏宽均分）。 */
    fun cellWidth(width: Int): Float = width / columnCount.toFloat()

    /** 摊平下标 [index] 的键在第几排（[rowSizes] 是每排的键数）；下标越界返回 -1。 */
    fun rowOf(index: Int, rowSizes: List<Int> = SymbolKeys.DefaultRows.map { it.size }): Int {
        var remaining = index
        for (row in rowSizes.indices) {
            val size = rowSizes[row]
            if (remaining < size) return row
            remaining -= size
        }
        return -1
    }

    /** 摊平下标 [index] 的键在第几列（[rowSizes] 是每排的键数）；下标越界返回 -1。 */
    fun columnOf(index: Int, rowSizes: List<Int> = SymbolKeys.DefaultRows.map { it.size }): Int {
        var remaining = index
        for (row in rowSizes.indices) {
            val size = rowSizes[row]
            if (remaining < size) return remaining
            remaining -= size
        }
        return -1
    }

    /**
     * 命中测试：返回按下的键的摊平下标；没按在键上（留白、标签栏、第 3 排右侧的空位、栏外）返回 -1。
     *
     * 整个格子都算键面（键与键之间的缝也算），手指偏一点不至于按空。
     *
     * [rowSizes] 是每排的键数（837：每个标签页的键位由用户自己排，按 7 列折行、不满 21 个时后面的排空着）。
     */
    fun keyAt(x: Float, y: Float, width: Int, height: Float, rowSizes: List<Int> = SymbolKeys.DefaultRows.map { it.size }): Int {
        if (width <= 0 || x < 0f || x >= width || y < 0f || y >= height) return -1
        val column = floor(x / cellWidth(width)).toInt()
        if (column !in 0 until columnCount) return -1
        val row = floor((y - stackTop(height)) / keyHeight).toInt()
        if (row !in 0 until rowCount) return -1
        // 这一排没有整排露在栏里（收起态的第 2、3 排）：手指落的地方其实是留白
        if (rowTop(row, height) + keyHeight > height) return -1
        val rowKeys = rowSizes.getOrNull(row) ?: return -1
        if (column !in 0 until rowKeys) return -1
        var firstIndex = 0
        for (r in 0 until row) firstIndex += rowSizes[r]
        return firstIndex + column
    }

    companion object {
        /** 上下留白（dp）。 */
        const val PADDING_DP = 4f

        /** 标签栏高度（dp）。 */
        const val TAB_HEIGHT_DP = 32f

        /** 一排键的高度（dp）。 */
        const val KEY_HEIGHT_DP = 40f

        /** 键面四周的缩进（dp）。 */
        const val KEY_INSET_DP = 2f

        /** 收起态栏高（dp）。 */
        const val COLLAPSED_HEIGHT_DP = PADDING_DP * 2 + KEY_HEIGHT_DP

        /** 展开态栏高（dp）：留白 + 标签栏 + 三排键。 */
        const val EXPANDED_HEIGHT_DP = PADDING_DP * 2 + TAB_HEIGHT_DP + KEY_HEIGHT_DP * 3

        /**
         * [keyCount] 个键按 7 列折行后每排的键数：固定 [SymbolBarLayout.ROWS] 排，不足 21 个时后面的排空着
         * （栏高不随标签页的键数变，切页时不跳）。
         */
        fun rowSizes(keyCount: Int): List<Int> = List(SymbolBarLayout.ROWS) { row ->
            (keyCount - row * SymbolBarLayout.COLUMNS).coerceIn(0, SymbolBarLayout.COLUMNS)
        }
    }
}
