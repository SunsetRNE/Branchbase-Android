package com.branchbase.terminal

/**
 * 补画被 shell 擦掉的提示符那一行。
 *
 * ## 为什么需要它
 *
 * Android 的 `/system/bin/sh`（mksh）在**列数变化**（我们改窗口尺寸 → SIGWINCH）时会把提示符那一行擦掉。
 * 真机实测（本机 Python 伪终端实验）：首屏布局把 80 列改成 55 列后，shell 只吐了 109 字节的擦除序列，
 * 于是终端页首屏空着、光标在左上角，敲第一条命令才第一次看到提示符；每次旋转屏幕都一样。
 * 只变行数时 shell 什么都不做。
 *
 * ## 两种序列（读 mksh `edit.c` 的 `x_init_prompt` / `x_redraw` 核实的含义）
 *
 * - **纯擦除**：`\r` + N 个空格 + N 个退格，整行被擦空、光标回到行首。mksh 只在**提示符比新宽度宽**时这么发
 *   （宽度 > 列数 − 10，见 [PROMPT_TOO_WIDE_MARGIN]）：它有意把提示符挤掉，输入行从第 0 列开始，
 *   提示符留到下一次新提示符才另起一行印出来。846 起由这里把擦除前那一行补画回来。
 * - **先重画再擦**：`\r` + 行尾 + N 个空格 + N 个退格。提示符放得下时 mksh 自己重画了提示符（连同已输入的内容），
 *   退格只退掉那 N 个空格，重画的那截留在屏幕上、光标停在它末尾 —— 这时**不补画**，
 *   只把行跟踪记成那一截（否则下一次擦除时「擦除前那一行」会是这段序列本身，放不进列数）。
 *
 * ## 补画时带不带换行
 *
 * 纯擦除（提示符过宽）时 mksh 心里想的输入行是第 0 列起的那一行。846 的补画把提示符原样印回光标处，
 * 模拟器的光标就比 shell 想的超前了一整个提示符：短命令看不出来，敲到第 54 个字符 mksh 开始单行横向滚动
 * （行尾那个 `<` 是它写的「左边还有内容」标记），重画落在下一行，看上去像错位。
 * 所以补画的那一行比 `列数 − 10` 宽时，补画字节末尾带一个换行：提示符独占一行，光标落在下一行行首。
 *
 * ## 上一行那条多余的提示符
 *
 * 提示符过宽时（竖屏）提示符独占一行、输入在下一行。转成放得下提示符的宽度（横屏）后，mksh 会在输入行
 * 自己重画一遍提示符（连同已输入的内容），上一行那条就成了多余的（849 真机验证：横屏里两行提示符）。
 * 所以认出「先重画再擦」、且重画的那截以上一行开头时，把上一行整行删掉（[REMOVE_ABOVE]：光标上移一行 →
 * 擦空 → 删除该行，下面的行整体上移一行；光标落在重画的那一行上、列不变）。成立条件缺一不可（宁可留着也不删错行）：
 *
 * 1. 重画之前这一行里的内容、重画的那截都放得进一行（光标就在上一行的正下方，没有折到别的行）；
 * 2. 重画的那截以上一行开头（上一行那条提示符被原样重画了）。
 *
 * 删掉之后「上一行」变成了别的内容，记成空（[lineBefore]）。转回提示符过宽的宽度（竖屏）时 mksh 把这一行擦掉，
 * 补画带换行：提示符独占一行、输入在下一行，和刚印出新提示符时一样。转多少圈，屏幕上始终只有一条提示符。
 * （已经输入过内容时 mksh 自己会把内容重画在输入行上，不走补画。）
 *
 * 没能删掉上一行时（序列断在退格中间没数完、确认窗口里又来了输出），退回保守做法：补画带换行前先看上一行
 * （[lineBefore]，按字节相同），已经是同一条提示符就不补。
 *
 * 「上一行」按字节流推：上一个换行结束的那一行就是当前行上面那一行（回车只是回到行首，行没变）。
 * 推错的情形（输出里夹了移动光标的转义序列）极少见，还要碰巧字节相同才会误判。
 *
 * ## 三条保守规则（宁可漏补，不可错补）
 *
 * 1. **只在刚改过列数的窗口里认**（[match] 为真，由 `TerminalSession` 给）：
 *    mksh 的 Ctrl-U 之类编辑动作发出的也是「回车 + 空格 + 退格」，但那是要把输入清掉，补画就错了；
 * 2. 擦除之后 [CONFIRM_MS] 毫秒内又有输出就作废 —— 那是进度条之类的正常擦除，后面紧跟着新内容；
 *    由调用方（读线程）用 `poll` 的超时来确认，见 `TerminalSession.readLoop`；
 * 3. 只补画「整行放得进当前列数、擦除用的空格数也不超过列数」的行（两者都不会折行），且行里没有退格、制表符这类
 *    会让宽度算不准的控制字符。放不下就不补，维持原样：下一次按键时 shell 自己会重画。
 *
 * 宽度都按**可见列数**算（[visibleWidth]）：861 起提示符带颜色转义（见 `terminal_mkshrc`），字节数远大于列数。
 *
 * 纯 Kotlin、无 Android 依赖，只在读线程里用，不做同步。
 */
class PromptEraseRestorer {

    /** 擦除之前那一行的原始字节（遇到回车 / 换行时定格）。 */
    private var previousLine = EMPTY
    private var previousOverflow = false

    /** 自上一个回车 / 换行以来收到的字节。 */
    private var line = EMPTY
    private var lineLength = 0
    private var lineOverflow = false

    /**
     * 上一个换行结束的那一行 —— 也就是当前行上面那一行。只在换行时更新：回车只是回到行首，行还是同一行。
     * 见类说明的「上一行那条多余的提示符」。
     */
    private var lineBefore = EMPTY

    /** 上一个收到的字节是不是回车（CRLF 的换行处要靠它取回车定格的那一行）。 */
    private var afterCarriageReturn = false

    /** 正在跟踪一段擦除序列（上一个字节是回车，或退格还没数完）。 */
    private var tracking = false

    /** 行尾连续空格的个数（中间夹过别的字节就重数）。 */
    private var runSpaces = 0

    /** 第一个退格到来时定下的擦除宽度（它前面那一串空格的长度）。 */
    private var eraseSpaces = 0

    /** 第一个退格到来时行内容的长度（含那一串空格；退格之后光标就停在这里减去退格数的位置）。 */
    private var eraseContentEnd = 0

    /** 已经数到的退格数。 */
    private var backspaces = 0

    /**
     * 喂一段刚从 PTY 读到的输出。行内容始终要跟踪（[previousLine] 得是最新的），认不认擦除序列由 [match] 决定。
     *
     * @param match 是否处在「刚改过列数」的窗口里。
     * @param columns 模拟器当前的列数。
     * @return 需要补画的字节（确认窗口内没有新输出时由调用方喂给模拟器）；这一段里没有补画内容时为 `null`。
     */
    fun feed(data: ByteArray, length: Int, columns: Int, match: Boolean): ByteArray? {
        var restore: ByteArray? = null
        for (index in 0 until length) {
            val byte = data[index].toInt() and 0xff
            if (byte == CR || byte == LF) {
                // 上一段「先重画再擦」还没数完退格就断了：先收尾，行内容才是重画的那截。
                if (backspaces > 0) finishErase(columns)
                val finished = line.copyOf(lineLength)
                // 换行结束时这一行就是上一行。CRLF 的行内容在回车处已经定格（[previousLine]），换行这里拿到的是空串。
                if (byte == LF) lineBefore = if (finished.isEmpty() && afterCarriageReturn) previousLine else finished
                previousLine = finished
                previousOverflow = lineOverflow
                line = EMPTY
                lineLength = 0
                lineOverflow = false
                tracking = match && byte == CR
                runSpaces = 0
                eraseSpaces = 0
                eraseContentEnd = 0
                backspaces = 0
                afterCarriageReturn = byte == CR
                continue
            }
            append(byte)
            if (!tracking) continue
            if (byte == BACKSPACE) {
                when {
                    backspaces == 0 && runSpaces == 0 -> tracking = false
                    backspaces == 0 -> {
                        eraseSpaces = runSpaces
                        // 这个退格本身已经追加进 [line] 了，内容长度要减掉它。
                        eraseContentEnd = lineLength - 1
                        backspaces = 1
                    }
                    backspaces < eraseSpaces -> backspaces++
                    // 退格比空格还多：不是擦除。
                    else -> tracking = false
                }
                if (tracking && backspaces == eraseSpaces) {
                    restore = finishErase(columns)
                }
                continue
            }
            if (backspaces > 0) {
                // 退格还没数完就来了别的字节：这段擦除到此为止（行尾留下的是重画的那截），后面不再跟踪。
                finishErase(columns)
                continue
            }
            if (byte == SPACE) runSpaces++ else runSpaces = 0
        }
        return restore
    }

    /**
     * 这一段读完之后还有没数完的退格（先重画再擦、而这一段正好断在退格中间）：等输出静下来再收尾。
     * 纯擦除在最后一个退格处就收尾了，不会走到这里。
     */
    val awaitingQuiet: Boolean
        get() = tracking && backspaces > 0

    /** 输出静下来之后调用：把没数完的退格收尾。返回需要补画的字节（通常没有，只是把行跟踪记成重画的那截）。 */
    fun settle(columns: Int): ByteArray? = if (awaitingQuiet) finishErase(columns) else null

    /**
     * 补画真的写进模拟器之后调用：屏幕上那一行现在是 [restored] 这些字节，行跟踪要跟上。
     *
     * 不跟的话，下一次擦除时「擦除前那一行」记的是上一段擦除序列本身（一百多个空格加退格），
     * 会被判成「放不进当前列数」而不再补画。
     *
     * [restored] 末尾带换行时（提示符过宽，见类说明）：补画的是上一行，光标已经在下一行行首，
     * 所以上一行记成 [previousLine] 与 [lineBefore]、当前行记成空行。
     * [restored] 是「删掉上一行」的序列时（[isRemoveAbove]）：上一行已经没了，记成空行。
     */
    fun onRestored(restored: ByteArray) {
        when {
            isRemoveAbove(restored) -> lineBefore = EMPTY
            endsWithNewline(restored) -> {
                val above = restored.copyOf(restored.size - CRLF.size)
                previousLine = above
                previousOverflow = above.size > MAX_LINE_BYTES
                lineBefore = above
                line = EMPTY
                lineLength = 0
                lineOverflow = false
            }
            else -> {
                // 补画不带换行：光标还停在 shell 以为的那一行上，它上面那一行没变。
                line = restored.copyOf()
                lineLength = restored.size
                lineOverflow = restored.size > MAX_LINE_BYTES
            }
        }
        tracking = false
        runSpaces = 0
        eraseSpaces = 0
        eraseContentEnd = 0
        backspaces = 0
    }

    /** 退格数够了（或被打断）：算出光标停在哪、那一行现在是什么。纯擦除返回要补画的字节。 */
    private fun finishErase(columns: Int): ByteArray? {
        val prefixLength = eraseContentEnd - backspaces
        val width = eraseSpaces
        tracking = false
        runSpaces = 0
        eraseSpaces = 0
        eraseContentEnd = 0
        backspaces = 0
        if (prefixLength > 0) {
            // 先重画再擦：留在屏幕上的是重画的那截（光标停在它末尾）。
            lineLength = prefixLength
            lineOverflow = prefixLength > MAX_LINE_BYTES
            return removeStaleAbove(columns)
        }
        return if (width >= MIN_ERASE_WIDTH && canRestore(columns, width)) restore(previousLine, columns) else null
    }

    /**
     * mksh 在自己那一行重画出了上一行的内容（提示符放得下之后）：上一行那条提示符多余了，删掉它。
     * 成立条件见类说明的「上一行那条多余的提示符」；有一条不成立就留着，不删。
     */
    private fun removeStaleAbove(columns: Int): ByteArray? {
        val stale = lineBefore
        if (stale.isEmpty()) return null
        // [previousLine] 是重画之前这一行里的内容；[line] 的前 [lineLength] 字节是重画的那截。
        // 宽度按可见列数算：提示符带颜色转义后字节数远大于列数（见 [visibleWidth]）；
        // 行里有退格这类控制字符时宽度算不准（见 [measurable]），不删。
        if (previousOverflow || !measurable(previousLine) || visibleWidth(previousLine) >= columns) return null
        if (lineOverflow || !measurable(line, lineLength) || visibleWidth(line, lineLength) >= columns) return null
        if (lineLength < stale.size || !startsWith(line, stale)) return null
        return REMOVE_ABOVE.copyOf()
    }

    /**
     * 要补画的字节：提示符比新宽度宽时末尾带一个换行（见类说明的「补画时带不带换行」）；
     * 上一行已经是同一条时不补画（返回 `null`，见类说明的「上一行那条多余的提示符」）。
     */
    private fun restore(line: ByteArray, columns: Int): ByteArray? {
        if (visibleWidth(line) <= columns - PROMPT_TOO_WIDE_MARGIN) return line
        if (line.contentEquals(lineBefore)) return null
        return line + CRLF
    }

    /** [line] 的开头是不是 [prefix]（[prefix] 为空时恒为真）。 */
    private fun startsWith(line: ByteArray, prefix: ByteArray): Boolean {
        if (line.size < prefix.size) return false
        for (index in prefix.indices) {
            if (line[index] != prefix[index]) return false
        }
        return true
    }

    private fun endsWithNewline(bytes: ByteArray): Boolean =
        bytes.size >= CRLF.size &&
            (bytes[bytes.size - 2].toInt() and 0xff) == CR &&
            (bytes[bytes.size - 1].toInt() and 0xff) == LF

    private fun canRestore(columns: Int, eraseWidth: Int): Boolean =
        previousLine.isNotEmpty() && !previousOverflow && measurable(previousLine) &&
            visibleWidth(previousLine) <= columns && eraseWidth <= columns

    private fun append(byte: Int) {
        if (lineOverflow) return
        if (lineLength == line.size) {
            line = line.copyOf(if (line.isEmpty()) INITIAL_CAPACITY else line.size * 2)
        }
        line[lineLength++] = byte.toByte()
        if (lineLength > MAX_LINE_BYTES) lineOverflow = true
    }

    companion object {
        /** 擦除之后静默这么久才算「擦完在等输入」（毫秒）。 */
        const val CONFIRM_MS = 40

        /** 擦除至少这么宽（空格数）：编辑时回显的「退格 空格 退格」只有一个空格，不算。 */
        private const val MIN_ERASE_WIDTH = 2

        /**
         * 提示符宽度超过 `列数 − 这个数` 时 mksh 把提示符挤掉（`edit.c` 的 `x_init_prompt`：`x_cols − 3 − MIN_EDIT_SPACE`，
         * `MIN_EDIT_SPACE` 是 7）。现在的提示符按 `列数 − 20` 缩写（见 `terminal_mkshrc`），正常宽度下不会触发；
         * 只有列数很小（缩写后仍超过 `列数 − 10`）时才会。
         */
        private const val PROMPT_TOO_WIDE_MARGIN = 10

        private const val ESC = 0x1b

        /**
         * [bytes] 的前 [length] 个字节在屏幕上占几列。
         *
         * 跳过转义序列（CSI / OSC / 其余 `ESC` 序列）、mksh 的不打印分隔符（`^A`）与控制字符；
         * 非 ASCII 字符按 2 列算 —— 与 `terminal_mkshrc` 的 `_bb_w`、`TerminalPathPrompt.displayWidth` 同口径。
         * （mksh 自己算提示符宽度时也是这么算的：颜色转义被分隔符包住不计列，UTF 模式下中文算 2 列。）
         */
        fun visibleWidth(bytes: ByteArray, length: Int = bytes.size): Int {
            var width = 0
            var index = 0
            while (index < length) {
                val byte = bytes[index].toInt() and 0xff
                when {
                    byte == ESC -> index = skipEscape(bytes, index, length)
                    byte < 0x20 || byte == 0x7f -> index++
                    byte < 0x80 -> {
                        width++
                        index++
                    }
                    else -> {
                        width += 2
                        index += utf8Length(bytes, index, length)
                    }
                }
            }
            return width
        }

        /** 从 [start]（一个 `ESC`）起跳过整个转义序列，返回序列之后的下标。 */
        private fun skipEscape(bytes: ByteArray, start: Int, limit: Int): Int {
            var index = start + 1
            if (index >= limit) return limit
            when (bytes[index].toInt() and 0xff) {
                '['.code -> {
                    // CSI：参数字节（0x30–0x3f）与中间字节（0x20–0x2f）之后跟一个终字节（0x40–0x7e）。
                    index++
                    while (index < limit) {
                        val byte = bytes[index].toInt() and 0xff
                        index++
                        if (byte in 0x40..0x7e) break
                    }
                }
                ']'.code -> {
                    // OSC：到 BEL 或 ST（`ESC \`）为止。
                    index++
                    while (index < limit) {
                        val byte = bytes[index].toInt() and 0xff
                        if (byte == 0x07) return index + 1
                        if (byte == ESC && index + 1 < limit && (bytes[index + 1].toInt() and 0xff) == '\\'.code) return index + 2
                        index++
                    }
                }
                else -> {
                    // 其余：`ESC` + 中间字节（0x20–0x2f）* + 终字节（0x30–0x7e），如 `ESC ( B`。
                    while (index < limit && (bytes[index].toInt() and 0xff) in 0x20..0x2f) index++
                    if (index < limit) index++
                }
            }
            return index
        }

        /**
         * [bytes] 的前 [length] 个字节里有没有让「可见宽度」算不准的控制字符（退格、制表符等；ESC 开头的转义序列不算）。
         *
         * 有的话这一行既不补画、也不拿来判断「重画的那截」—— 宁可漏补，不可错补。
         * 典型情形：补画后没调 [onRestored]，行跟踪记的就是「空格 + 退格」那段擦除序列本身 ——
         * 按可见宽度它只有几十个空格、放得进列数，不挡一下就会把那段序列当成一行补回去。
         */
        private fun measurable(bytes: ByteArray, length: Int = bytes.size): Boolean {
            for (index in 0 until length) {
                val byte = bytes[index].toInt() and 0xff
                if ((byte < 0x20 && byte != ESC) || byte == 0x7f) return false
            }
            return true
        }

        /** 从 [start] 起的 UTF-8 字符占几个字节（2..4）；不是合法的多字节序列时返回 1。 */
        private fun utf8Length(bytes: ByteArray, start: Int, limit: Int): Int {
            val lead = bytes[start].toInt() and 0xff
            val needed = when {
                lead and 0xe0 == 0xc0 -> 2
                lead and 0xf0 == 0xe0 -> 3
                lead and 0xf8 == 0xf0 -> 4
                else -> return 1
            }
            if (start + needed > limit) return 1
            for (offset in 1 until needed) {
                if ((bytes[start + offset].toInt() and 0xc0) != 0x80) return 1
            }
            return needed
        }

        /**
         * 删掉光标上一行：光标上移一行（`CSI A`）→ 擦空该行（`CSI 2 K`）→ 删除该行（`CSI M`），下面的行整体上移一行、
         * 底部补空行。光标留在原来的行号与列上 —— 那一行现在就是 mksh 重画的那一行。
         *
         * 为什么要先擦空：被删的那一行正好是屏幕第 0 行时，libvterm 会把它推进回滚缓冲（`moverect_internal`：整行宽、
         * 从左上角移出主屏的行），行数变多（转回竖屏）时又从回滚缓冲取回屏幕顶部 —— 850 真机验证时那条提示符就这样
         * 回来了。擦空后再删，回滚缓冲里存的就只是一条空行。
         */
        private val REMOVE_ABOVE = byteArrayOf(
            0x1b, '['.code.toByte(), 'A'.code.toByte(),
            0x1b, '['.code.toByte(), '2'.code.toByte(), 'K'.code.toByte(),
            0x1b, '['.code.toByte(), 'M'.code.toByte(),
        )

        /** [bytes] 是不是「删掉上一行」的序列（[REMOVE_ABOVE]）。 */
        fun isRemoveAbove(bytes: ByteArray): Boolean = bytes.contentEquals(REMOVE_ABOVE)

        private const val CR = '\r'.code
        private const val LF = '\n'.code
        private val CRLF = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte())
        private const val SPACE = ' '.code
        private const val BACKSPACE = 0x08
        private const val MAX_LINE_BYTES = 4096
        private const val INITIAL_CAPACITY = 64
        private val EMPTY = ByteArray(0)
    }
}
