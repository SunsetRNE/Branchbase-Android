package com.branchbase.editor

/**
 * 逻辑行（按 `\n` 切）与排版行（`Layout` 的 row）之间的换算 —— **纯函数**，不碰 Android 运行时。
 *
 * 两种排版下这两个概念不一样：
 * - 不换行（代码排版）：一个逻辑行就是一拍；
 * - 自动换行（纯文本排版）：一个逻辑行可能折成好几拍。
 *
 * 行号栏只给「逻辑行的第一拍」画号、其余续拍留空；按行滚动锚点要把「第 N 个逻辑行」换回某一拍。
 * 两件事都要在正文里数换行符，所以收在这里，单测直接钉（`EditorLinesTest`）。
 */
internal object EditorLines {

    /** 逻辑行数：换行符个数 + 1（末尾的空行也算一行）。 */
    fun lineCount(text: CharSequence): Int {
        var count = 1
        for (i in 0 until text.length) {
            if (text[i] == '\n') count++
        }
        return count
    }

    /** 行号栏要留几位（至少 1 位）。 */
    fun digitsFor(lineCount: Int): Int = maxOf(1, lineCount).toString().length

    /**
     * 排版行 [row] 是不是某个逻辑行的第一拍 —— 起点之前紧挨着换行符（或它就是全文开头）才是。
     * 自动换行折出来的续拍不是。
     */
    fun startsLogicalLine(text: CharSequence, lineStart: Int): Boolean =
        lineStart <= 0 || text[lineStart - 1] == '\n'

    /** 偏移 [lineStart] 之前有多少个换行符 —— 即它属于第几个逻辑行（0 起）。 */
    fun logicalLineAt(text: CharSequence, lineStart: Int): Int {
        val end = lineStart.coerceIn(0, text.length)
        var line = 0
        for (i in 0 until end) {
            if (text[i] == '\n') line++
        }
        return line
    }

    /**
     * 偏移 [offset] 所在的逻辑行与列，**都从 1 起**（列按字符数算，不按显示宽度）。
     * 偏移在行首时列是 1；越界按文本末尾算。
     */
    fun lineAndColumnAt(text: CharSequence, offset: Int): Pair<Int, Int> {
        val end = offset.coerceIn(0, text.length)
        var line = 1
        var lineStart = 0
        for (i in 0 until end) {
            if (text[i] == '\n') {
                line++
                lineStart = i + 1
            }
        }
        return line to (end - lineStart + 1)
    }

    /**
     * 第 [line] 个逻辑行的起始偏移（0 起）；越界时夹到最后一个逻辑行的起点。
     *
     * 负数按 0 处理。全文没有换行符时永远返回 0。
     */
    fun offsetOfLine(text: CharSequence, line: Int): Int {
        if (line <= 0) return 0
        var seen = 0
        var lastStart = 0
        for (i in 0 until text.length) {
            if (text[i] != '\n') continue
            seen++
            lastStart = i + 1
            if (seen == line) return lastStart
        }
        return lastStart
    }
}
