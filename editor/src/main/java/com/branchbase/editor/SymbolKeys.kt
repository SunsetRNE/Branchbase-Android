package com.branchbase.editor

/**
 * 符号栏的键位与插入算法 —— **纯函数**，不碰 Android 运行时（`SymbolKeysTest` 直接钉）。
 *
 * 输入是整段文本与选区，输出是「把哪一段换成什么、换完光标在哪」；视图只负责按结果改 `Editable`。
 * 出厂只有「默认」一页三排键（清单 §3.5）；标签页与自定义键位是 M3 的事（§7.5）。
 */
internal object SymbolKeys {

    /**
     * 出厂「默认」页的三排键：第 1 排 7 个、第 2 排 7 个、第 3 排 4 个（只有 4 个，左对齐）。
     *
     * `→` 是 Tab（插入内容是制表符，按下时走 [EditorIndent.tab] 的规矩：四个空格 / 跨行加一档缩进）；
     * `()` `[]` `{}` 一次插一对；`...` 插入三个点。
     */
    val DefaultRows: List<List<SymbolKey>> = listOf(
        listOf(tab(), single("/"), single("+"), single("-"), single("*"), single("="), single("<")),
        listOf(single(">"), single("\""), single("'"), single(";"), single("|"), single("_"), pair("()")),
        listOf(single("\\"), pair("[]"), pair("{}"), single("...")),
    )

    /** 三排键按顺序摊平：命中测试的下标、按键视图的顺序都按这个来。 */
    val DefaultKeys: List<SymbolKey> = DefaultRows.flatten()

    /**
     * 一次插入的结果。
     *
     * @param replaceStart / replaceEnd / replacement 把 `[replaceStart, replaceEnd)` 换成 [replacement]。
     * @param selectionStart / selectionEnd 换完之后的光标 / 选区。
     */
    data class Result(
        val replaceStart: Int,
        val replaceEnd: Int,
        val replacement: String,
        val selectionStart: Int,
        val selectionEnd: Int,
    )

    /**
     * 按下一个键之后正文该怎么变。
     *
     * - Tab 键（`→`）：按 Tab 的规矩办（[EditorIndent.tab]）。
     * - 普通键：有选区就替换选区，没有就插在光标处，光标落到插入内容之后。
     * - 成对键：没有选区时插一对、光标落在两半中间；有选区时把选中的那段包起来，选区原样留在里面。
     *
     * 选区两端顺序颠倒或越界都先收进 `[0, text.length]` 再算。
     */
    fun apply(key: SymbolKey, text: String, selectionStart: Int, selectionEnd: Int): Result {
        if (key.insert == TAB) return EditorIndent.tab(text, selectionStart, selectionEnd, outdent = false)
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(start, text.length)
        if (!key.paired) {
            val caret = start + key.insert.length
            return Result(start, end, key.insert, caret, caret)
        }
        val half = key.insert.length / 2
        val open = key.insert.substring(0, half)
        val close = key.insert.substring(half)
        if (start == end) {
            val caret = start + half
            return Result(start, start, key.insert, caret, caret)
        }
        val wrapped = open + text.substring(start, end) + close
        return Result(start, end, wrapped, start + open.length, end + open.length)
    }

    private fun single(symbol: String) = SymbolKey(label = symbol, insert = symbol)

    private fun pair(pair: String) = SymbolKey(label = pair, insert = pair, paired = true)

    private fun tab() = SymbolKey(label = "→", insert = TAB)

    /** Tab 键的插入内容（制表符）。按「不用制表符缩进、制表符大小 4」的口径，落到正文里是四个空格。 */
    private const val TAB = "\t"
}
