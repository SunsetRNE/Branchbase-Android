package com.branchbase.editor

/**
 * 位置历史（versionCode 831）：跳转（转到指定行、搜索定位）之前的光标位置记下来，供「上个位置 / 下个位置」回退 / 前进。
 *
 * 两摞：往回走的那一摞、往前走的那一摞。新跳一次就清掉往前那一摞（历史从这里分叉）；
 * 用户自己挪了光标（点按、打字）也清掉往前那一摞。正文变了，记着的位置跟着挪。
 *
 * 纯逻辑，不碰 Android 运行时（`EditorJumpHistoryTest` 直接钉）。
 */
internal class EditorJumpHistory(private val capacity: Int = CAPACITY) {

    private val back = ArrayList<Int>()
    private val forward = ArrayList<Int>()

    /** 有没有可回退的位置。 */
    val canGoBack: Boolean get() = back.isNotEmpty()

    /** 有没有可前进的位置。 */
    val canGoForward: Boolean get() = forward.isNotEmpty()

    /** 跳走之前记下 [from]（光标偏移）。与最近一次记下的相同就不重复记；往前那一摞清空。 */
    fun record(from: Int) {
        if (back.lastOrNull() != from) {
            back.add(from)
            while (back.size > capacity) back.removeAt(0)
        }
        forward.clear()
    }

    /** 往回走一步：返回要去的位置，当前位置 [current] 压进往前那一摞。没有可回退的返回 null。 */
    fun back(current: Int): Int? {
        if (back.isEmpty()) return null
        val target = back.removeAt(back.lastIndex)
        forward.add(current)
        return target
    }

    /** 往前走一步：返回要去的位置，当前位置 [current] 压进往回那一摞。没有可前进的返回 null。 */
    fun forward(current: Int): Int? {
        if (forward.isEmpty()) return null
        val target = forward.removeAt(forward.lastIndex)
        back.add(current)
        return target
    }

    /** 用户自己挪了光标（点按、打字）：往前那一摞作废。 */
    fun branch() {
        forward.clear()
    }

    /** 正文在 [start] 处删了 [removed] 个字符、插了 [inserted] 个：记着的位置跟着挪。 */
    fun shift(start: Int, removed: Int, inserted: Int) {
        val delta = inserted - removed
        fun moved(offset: Int): Int = when {
            offset <= start -> offset
            offset >= start + removed -> offset + delta
            // 落在被删掉的那一段里：夹到新内容之后
            else -> start + inserted
        }
        for (i in back.indices) back[i] = moved(back[i])
        for (i in forward.indices) forward[i] = moved(forward[i])
    }

    /** 换了一篇正文（整段回灌）：两摞都清空。 */
    fun clear() {
        back.clear()
        forward.clear()
    }

    private companion object {
        /** 每一摞最多记这么多个位置。 */
        const val CAPACITY = 50
    }
}
