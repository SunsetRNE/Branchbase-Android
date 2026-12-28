package com.branchbase.editor

import kotlin.math.max
import kotlin.math.min

/**
 * 表格列宽怎么分（versionCode 819）。
 *
 * 814 按「每列最宽的整格」等比例缩：总宽超了，窄列被挤成一两个字宽（「Sign-in」一字一行），行高跟着被拉得极高。
 * 这里换成网页表格那套：
 *
 * - 每列两档宽度 —— [narrowest]「最宽的一个词」（折行只在这个词之后断）与 [widest]「最宽的整格」；
 * - 都放得下：各列按 [widest]；
 * - 最宽的放不下、最窄的放得下：每列先拿 [narrowest]，剩下的按「整格比词宽出多少」分给各列；
 * - 连最窄的都放不下：按比例缩。
 *
 * 纯函数，不碰 Android：单测直接测。
 */
internal fun fitTableColumns(narrowest: IntArray, widest: IntArray, available: Int): IntArray {
    val columns = widest.size
    if (columns == 0) return IntArray(0)
    val room = max(0, available)
    val want = IntArray(columns) { max(1, widest[it]) }
    val need = IntArray(columns) { min(max(1, narrowest.getOrElse(it) { want[it] }), want[it]) }
    if (want.sum() <= room) return want
    val sumNeed = need.sum()
    if (sumNeed >= room) {
        // 连「最宽的一个词」都放不下：按比例缩，每列至少 1 像素
        return IntArray(columns) { max(1, need[it].toLong() * room / sumNeed).toInt() }
    }
    val slack = (0 until columns).sumOf { want[it] - need[it] }
    val extra = room - sumNeed
    val out = IntArray(columns) { need[it] + ((want[it] - need[it]).toLong() * extra / max(1, slack)).toInt() }
    // 整除剩下的几像素给最宽的那一列，总宽不超过可用宽度
    out[(0 until columns).maxBy { want[it] }] += room - out.sum()
    return out
}
