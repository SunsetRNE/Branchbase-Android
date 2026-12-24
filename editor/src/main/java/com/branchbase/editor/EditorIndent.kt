package com.branchbase.editor

/**
 * 缩进的两件小事 —— **纯函数**，不碰 Android 运行时（`EditorIndentTest` 直接钉）。
 *
 * 口径来自清单 §3.7 的三项设置，这一批写成固定值、不进设置页：
 * 自动缩进开（回车沿用上一行的缩进）、不用制表符缩进（Tab 插四个空格）、制表符大小 4。
 */
internal object EditorIndent {

    /** 一个缩进单位：四个空格（与行操作的缩进同一个常量）。 */
    const val INDENT: String = LineOps.INDENT

    /**
     * [offset] 所在那一行行首的空白（空格与制表符原样照抄）—— 回车之后要补的缩进。
     *
     * 那一行在 [offset] 之前只有空白时不补（返回空串）：否则空行上会留一串尾随空白。
     * [offset] 越界时按正文长度算。
     */
    fun leadingIndent(text: CharSequence, offset: Int): String {
        val end = offset.coerceIn(0, text.length)
        var lineStart = end - 1
        while (lineStart >= 0 && text[lineStart] != '\n') lineStart--
        lineStart++
        var index = lineStart
        while (index < end && (text[index] == ' ' || text[index] == '\t')) index++
        return if (index == end) "" else text.substring(lineStart, index)
    }

    /**
     * Tab / Shift+Tab。
     *
     * - 没有选区：Tab 在光标处插一个缩进单位；Shift+Tab 把当前行的缩进去掉一档。
     * - 选区在一行之内：Tab 用一个缩进单位替换选区；Shift+Tab 按当前行处理。
     * - 选区跨行：给选中的每一行加 / 减一档缩进，选区跟着挪（与行操作的增加 / 减小缩进同一套算法）。
     *
     * 减缩进时没有可减的（那一行本来就没有缩进）就原样返回，调用方据此判断「什么都不做」。
     */
    fun tab(text: String, selectionStart: Int, selectionEnd: Int, outdent: Boolean): SymbolKeys.Result {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(start, text.length)
        val spansLines = text.substring(start, end).contains('\n')
        if (outdent || spansLines) {
            val result = LineOps.apply(if (outdent) LineOp.OUTDENT else LineOp.INDENT, text, start, end)
            return SymbolKeys.Result(
                result.replaceStart,
                result.replaceEnd,
                result.replacement,
                result.selectionStart,
                result.selectionEnd,
            )
        }
        val caret = start + INDENT.length
        return SymbolKeys.Result(start, end, INDENT, caret, caret)
    }
}
