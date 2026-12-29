package com.branchbase.editor

import kotlin.math.abs
import kotlin.math.min

/**
 * 空白符可视化（versionCode 832）的纯逻辑：哪几个字符要画标记、标记画在哪。
 *
 * 标记不改排版：空格画成一个点、制表符画成一条横线，都叠在正文上面、画在字符自己的位置上。
 *
 * 位置两路量：先按画笔给的宽度表一趟量完（[measure]），量到行尾与排版自己说的对不上时再逐个问排版（[measureEach]）。
 * 排版每答一次都要从这一排的开头量起（`Layout.getPrimaryHorizontal` 内部用 `TextLine` 从行首累加），
 * 一排里标记多了就成倍地贵，所以慢路有预算（[MAX_STEPS]），超了就不画这一排。
 */
internal object WhitespaceMarks {

    /** 一个标记占几个数：`[左缘, 宽度, 种类]`。 */
    const val STRIDE = 3

    /** 种类：空格，画点。 */
    const val KIND_SPACE = 0f

    /** 种类：制表符，画横线。 */
    const val KIND_TAB = 1f

    /** 慢路的预算：一排的「标记数 × 2 × 字符数」超过它就不画这一排。 */
    const val MAX_STEPS = 200_000

    /** 没有标记。 */
    val NONE = FloatArray(0)

    /** 一趟量完的结果：每个标记的 `[左缘, 宽度, 种类]`，以及量到行尾的 x（给调用方与排版对账）。 */
    class Measured(val boxes: FloatArray, val endX: Float)

    /**
     * 第 [rowStart]..[rowEnd) 排里要画标记的字符偏移（升序）；没有就返回空数组。
     *
     * [hideSingleSpaces] 为真时不画「前后都没有别的空白符」的空格（两个词之间的那一个）。
     * 行首 / 行尾的单个空格挨着换行符，算挨着空白符，照画。
     */
    fun find(text: CharSequence, rowStart: Int, rowEnd: Int, hideSingleSpaces: Boolean): IntArray {
        val end = rowEnd.coerceAtMost(text.length)
        var count = 0
        var i = rowStart
        while (i < end) {
            if (marks(text, i, hideSingleSpaces)) count++
            i++
        }
        if (count == 0) return IntArray(0)
        val out = IntArray(count)
        var n = 0
        i = rowStart
        while (i < end) {
            if (marks(text, i, hideSingleSpaces)) out[n++] = i
            i++
        }
        return out
    }

    /** [i] 处的字符要不要画标记。 */
    private fun marks(text: CharSequence, i: Int, hideSingleSpaces: Boolean): Boolean {
        val c = text[i]
        if (c == '\t') return true
        if (c != ' ') return false
        if (!hideSingleSpaces) return true
        val aloneBefore = i == 0 || !Character.isWhitespace(text[i - 1])
        val aloneAfter = i + 1 >= text.length || !Character.isWhitespace(text[i + 1])
        return !(aloneBefore && aloneAfter)
    }

    /**
     * 按画笔给的宽度表一趟量出 [marks] 里每个标记的左缘与宽度。
     *
     * [widths] 是 `paint.getTextWidths(text, rowStart, rowEnd, …)` 填的，[widthCount] 是它填了几个：
     * 一个字符一个，或一个码点一个（遇到代理对）。制表符排版按制表位算、宽度表里没有，
     * 它的右缘问 [tabEnd]（参数是制表符后面那个字符的偏移）。
     *
     * 返回 null = 量不了：宽度表不够长、制表符的右缘跑到左缘前面、或标记不在这一排里。调用方改走 [measureEach]。
     */
    fun measure(
        text: CharSequence,
        rowStart: Int,
        rowEnd: Int,
        marks: IntArray,
        widths: FloatArray,
        widthCount: Int,
        rowLeft: Float,
        tabEnd: (Int) -> Float,
    ): Measured? {
        val out = FloatArray(marks.size * STRIDE)
        // 宽度表一个字符一个，还是一个码点一个：按填了几个来认
        val perChar = widthCount == rowEnd - rowStart
        var x = rowLeft
        var next = 0
        var i = rowStart
        var w = 0
        while (i < rowEnd) {
            val c = text[i]
            val chars = if (!perChar && i + 1 < rowEnd && Character.isHighSurrogate(c) && Character.isLowSurrogate(text[i + 1])) 2 else 1
            if (w >= widthCount) return null
            val advance = widths[w]
            if (c == '\t') {
                val end = tabEnd(i + 1)
                if (end < x) return null
                if (next < marks.size && marks[next] == i) {
                    out[next * STRIDE] = x
                    out[next * STRIDE + 1] = end - x
                    out[next * STRIDE + 2] = KIND_TAB
                    next++
                }
                x = end
            } else {
                if (next < marks.size && marks[next] == i) {
                    out[next * STRIDE] = x
                    out[next * STRIDE + 1] = advance
                    out[next * STRIDE + 2] = KIND_SPACE
                    next++
                }
                x += advance
            }
            i += chars
            w += if (perChar) chars else 1
        }
        return if (next == marks.size) Measured(out, x) else null
    }

    /**
     * 逐个问排版量出 [marks] 里每个标记的左缘与宽度：[leading] / [trailing] 是排版给的那个字符的两条边。
     *
     * 这一排太花（标记数 × 2 × 字符数超过 [MAX_STEPS]）时返回 null：不画这一排。
     */
    fun measureEach(
        text: CharSequence,
        rowStart: Int,
        rowEnd: Int,
        marks: IntArray,
        leading: (Int) -> Float,
        trailing: (Int) -> Float,
    ): FloatArray? {
        if (marks.size * 2L * (rowEnd - rowStart) > MAX_STEPS) return null
        val out = FloatArray(marks.size * STRIDE)
        for (n in marks.indices) {
            val offset = marks[n]
            val a = leading(offset)
            val b = trailing(offset)
            out[n * STRIDE] = min(a, b)
            out[n * STRIDE + 1] = abs(a - b)
            out[n * STRIDE + 2] = if (text[offset] == '\t') KIND_TAB else KIND_SPACE
        }
        return out
    }
}
