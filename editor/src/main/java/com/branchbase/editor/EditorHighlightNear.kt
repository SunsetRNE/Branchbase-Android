package com.branchbase.editor

import kotlin.math.max

/**
 * 高亮窗口的边界（versionCode 817）。
 *
 * 窗口 = 视口顶上 / 底上那两条逻辑行，往外各扩 [NEAR_LINES] 行。**按逻辑行算，不按像素**：
 * 按像素算的话，摘掉上方行的样式会让那些行变高，同一批行下一次滚动事件又落回窗口里被重新挂上，
 * 来回翻转 —— 滑动时整篇内容上下跳（817 真机录屏：偶数帧比奇数帧高出两三个徽章行的高度）。
 */
internal object EditorHighlightNear {

    /** 视口上下各多挂这么多行的样式：滚过去之前样式已经挂好，滚出去之后才摘。 */
    const val NEAR_LINES = 24

    /**
     * [visibleFirst]..[visibleLast] 是视口顶上 / 底上的逻辑行（都从 0 起，含两端）时，窗口覆盖的逻辑行范围。
     * 上面最多扩到第 0 行；下面不夹 —— 正文有多少行由会话自己知道。
     */
    fun near(visibleFirst: Int, visibleLast: Int): IntRange =
        max(0, visibleFirst - NEAR_LINES)..(max(visibleFirst, visibleLast) + NEAR_LINES)
}
