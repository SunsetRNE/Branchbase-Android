package com.branchbase.editor

/**
 * 括号配对（`()` `[]` `{}`）—— **纯函数**，不碰 Android 运行时。
 *
 * 光标紧挨着一个括号时（光标后面那个字符优先，其次是前面那个），找出与它配对的另一个括号，
 * 两个位置一起高亮。嵌套按深度计数：`(a(b)c)` 里光标在中间的 `(` 前，配对的是它自己那一层。
 *
 * 扫描有上限（[MAX_SCAN] 个字符）：超大文件里光标每动一下都全文扫一遍会拖慢主线程，
 * 超出上限就当作没有配对（不高亮），不报错。
 */
internal object BracketMatcher {

    /** 单侧扫描上限（字符数）。 */
    const val MAX_SCAN: Int = 20_000

    private const val OPEN = "([{"
    private const val CLOSE = ")]}"

    /**
     * 光标在 [cursor] 时配对的那一对括号的位置 `[开, 闭]`；没有配对返回 `null`。
     *
     * [cursor] 等于文本长度（光标在末尾）也合法，只看前一个字符。
     */
    fun match(text: CharSequence, cursor: Int): IntArray? {
        if (cursor < 0 || cursor > text.length) return null
        if (cursor < text.length) matchAt(text, cursor)?.let { return it }
        if (cursor > 0) matchAt(text, cursor - 1)?.let { return it }
        return null
    }

    /** [index] 处是一个括号时，返回它那一对的位置；不是括号或找不到配对返回 `null`。 */
    private fun matchAt(text: CharSequence, index: Int): IntArray? {
        val char = text[index]
        val openIndex = OPEN.indexOf(char)
        if (openIndex >= 0) {
            val close = CLOSE[openIndex]
            var depth = 0
            val end = minOf(text.length, index + 1 + MAX_SCAN)
            for (i in index until end) {
                val current = text[i]
                if (current == char) {
                    depth++
                } else if (current == close) {
                    depth--
                    if (depth == 0) return intArrayOf(index, i)
                }
            }
            return null
        }
        val closeIndex = CLOSE.indexOf(char)
        if (closeIndex >= 0) {
            val open = OPEN[closeIndex]
            var depth = 0
            val start = maxOf(0, index - MAX_SCAN)
            for (i in index downTo start) {
                val current = text[i]
                if (current == char) {
                    depth++
                } else if (current == open) {
                    depth--
                    if (depth == 0) return intArrayOf(i, index)
                }
            }
            return null
        }
        return null
    }
}
