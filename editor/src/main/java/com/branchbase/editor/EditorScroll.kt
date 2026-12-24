package com.branchbase.editor

import kotlin.math.max

/**
 * 「把某一排滚进视口」的纵向算术 —— **纯函数**，不碰 Android 运行时。
 *
 * 跳到指定行、搜索命中后跳转都要回答同一个问题：这一排现在露不全，纵向该滚到哪。
 * 答案只取决于这一排的上下沿、视口多高、现在滚在哪，所以收在这里，单测直接钉（`EditorScrollTest`）。
 */
internal object EditorScroll {

    /**
     * 要把 [top]..[bottom] 这一排放进高 [viewport] 的视口（现在滚在 [scrollY]），纵向该滚到哪；
     * 不用动时返回 `null`。结果夹在 `0..maxScroll`。
     *
     * - 这一排连同上下各 [margin] 的留白放得进视口：上面露不出来就滚到 `top - margin`，
     *   下面露不出来就滚到 `bottom + margin - viewport`，都露得出来就不动；
     * - 放不进（自动换行折了很多拍的长行）：从行首看起，滚到 `top - margin`；已经在那儿就不动。
     */
    fun revealScrollY(top: Int, bottom: Int, scrollY: Int, viewport: Int, margin: Int, maxScroll: Int): Int? {
        if (viewport <= 0) return null
        val gap = margin.coerceAtLeast(0)
        val limit = max(0, maxScroll)
        val start = (top - gap).coerceIn(0, limit)
        if (bottom - top + 2 * gap > viewport) return if (start == scrollY) null else start
        return when {
            top - gap < scrollY -> start
            bottom + gap > scrollY + viewport -> (bottom + gap - viewport).coerceIn(0, limit)
            else -> null
        }
    }
}
