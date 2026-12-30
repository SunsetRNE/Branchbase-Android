package com.branchbase.editor

import kotlin.math.max
import kotlin.math.min

/**
 * 表格列宽怎么给（versionCode 839）。
 *
 * 814 按「每列最宽的整格」等比例缩，819 换成网页表格那套两档分配 —— 都是把整张表挤进给定的宽度里。
 * 手机上表格比页宽是常态，列被压到几个字宽、词中间折行（2026-12-30 用户截图：表头「义务跟 / 着谁走」）。
 * 839 起表格不再挤进页宽：每列按「最宽的整格」给，只有比页宽还宽的那一列在页宽处折行（[cap]，
 * 免得一格要滑一整屏才看得完）。整张表比页宽时，换行档靠表格自己的横向偏移看，非换行档靠整页横滚。
 *
 * 纯函数，不碰 Android：单测直接测。
 */
internal fun tableColumnWidths(widest: IntArray, cap: Int): IntArray {
    val limit = max(1, cap)
    return IntArray(widest.size) { max(1, min(widest[it], limit)) }
}

/**
 * 表格底下那条横条里的滑块（versionCode 839）：左缘与宽度（像素）。
 *
 * 宽度按「页宽 : 表宽」算（[viewport] : [viewport] + [max]），不比 [minWidth] 窄、也不比页宽宽；
 * [max] 为 0（表不比页宽宽）时整条都是滑块。
 */
internal fun tableScrollThumb(offset: Int, max: Int, viewport: Int, minWidth: Float): Pair<Float, Float> {
    val span = max(1, viewport).toFloat()
    val limit = max(0, max)
    val width = max(minWidth, span * span / (span + limit)).coerceAtMost(span)
    val left = if (limit == 0) 0f else (span - width) * offset.coerceIn(0, limit) / limit
    return left to width
}
