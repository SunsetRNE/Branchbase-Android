package com.branchbase.editor

import java.util.Locale

/**
 * 行操作的算法 —— **纯函数**，不碰 Android 运行时（`LineOpsTest` 直接钉）。
 *
 * 输入是整段文本与选区，输出是「把哪一段换成什么、换完光标在哪、要不要写剪贴板」。
 * 视图只负责按结果改 `Editable`，所以同一套算法在单测里就能验，不用真机。
 *
 * 行的范围：选区覆盖到的各行；选区正好停在某一行的行首时，那一行不算（它只是光标的落点）。
 * 没有选区时就是当前行。
 */
internal object LineOps {

    /** 缩进单位：四个空格（清单 §3.7：使用制表符进行缩进 = 关、制表符大小 = 4）。 */
    const val INDENT: String = "    "

    /**
     * 一次行操作的结果。
     *
     * @param replaceStart / replaceEnd / replacement 把 `[replaceStart, replaceEnd)` 换成 [replacement]；
     *   不改文本时两端相等、替换为空串。
     * @param selectionStart / selectionEnd 换完之后的光标 / 选区。
     * @param clipboard 要写进剪贴板的文本（复制 / 剪切）；没有就是 null。
     */
    data class Result(
        val replaceStart: Int,
        val replaceEnd: Int,
        val replacement: String,
        val selectionStart: Int,
        val selectionEnd: Int,
        val clipboard: String? = null,
    )

    /**
     * @param clipboard 剪贴板里的文本（「替换行」用）；其余操作不看它。
     */
    fun apply(op: LineOp, text: String, selectionStart: Int, selectionEnd: Int, clipboard: String? = null): Result {
        val start = selectionStart.coerceIn(0, text.length)
        val end = selectionEnd.coerceIn(start, text.length)
        val blockStart = lineStart(text, start)
        val lastOffset = if (end > start && end == lineStart(text, end)) end - 1 else end
        val blockEnd = lineEnd(text, lastOffset)
        val block = text.substring(blockStart, blockEnd)
        return when (op) {
            // 复制不动文本：替换区间留空（两端相等），只把那些行交给剪贴板
            LineOp.COPY_LINE -> Result(blockStart, blockStart, "", start, end, clipboard = block)

            LineOp.CUT_LINE, LineOp.DELETE_LINE -> {
                val clipboard = if (op == LineOp.CUT_LINE) block else null
                when {
                    // 后面还有行：连同后面那个换行符一起删
                    blockEnd < text.length -> Result(blockStart, blockEnd + 1, "", blockStart, blockStart, clipboard)
                    // 已经是末行：连同前面那个换行符一起删
                    blockStart > 0 -> Result(blockStart - 1, blockEnd, "", blockStart - 1, blockStart - 1, clipboard)
                    // 全文只有这一行（块就是全文）：删完是空文本
                    else -> Result(0, text.length, "", 0, 0, clipboard)
                }
            }

            LineOp.CLEAR_LINE ->
                Result(blockStart, blockEnd, block.split('\n').joinToString("\n") { "" }, blockStart, blockStart)

            // 切换注释由 [CommentToggle] 按语种算（835），不走这里：什么都不改
            LineOp.TOGGLE_COMMENT -> Result(start, start, "", start, end)

            LineOp.REPLACE_LINE -> {
                // 换行符统一成 \n（正文里只有 \n）；末尾多带的那一个换行去掉（别的应用复制一行常带着它）
                val pasted = clipboard?.replace("\r\n", "\n")?.replace('\r', '\n')?.removeSuffix("\n")
                // 剪贴板里没有文本就什么都不做（不把这一行换成一个空块）
                if (pasted.isNullOrEmpty()) Result(blockStart, blockStart, "", start, end)
                else Result(blockStart, blockEnd, pasted, blockStart + pasted.length, blockStart + pasted.length)
            }

            LineOp.DUPLICATE_LINE -> {
                val copyStart = blockEnd + 1
                Result(blockStart, blockEnd, "$block\n$block", copyStart, copyStart + block.length)
            }

            LineOp.UPPERCASE, LineOp.LOWERCASE -> {
                val replaced = if (op == LineOp.UPPERCASE) block.uppercase(Locale.ROOT) else block.lowercase(Locale.ROOT)
                // 个别字符转换后长度会变（ß → SS）：选区夹在块内
                fun clamp(offset: Int) = blockStart + (offset - blockStart).coerceIn(0, replaced.length)
                Result(blockStart, blockEnd, replaced, clamp(start), clamp(end))
            }

            LineOp.INDENT -> {
                val replacement = block.split('\n').joinToString("\n") { INDENT + it }
                fun shift(offset: Int): Int {
                    val rel = offset - blockStart
                    if (rel <= 0) return 0
                    if (rel > block.length) return INDENT.length * (block.count { it == '\n' } + 1)
                    val before = block.substring(0, rel)
                    val linesBefore = before.count { it == '\n' }
                    // 不在行首 → 自己这一行也缩进了
                    val ownLine = if (before.endsWith("\n")) 0 else 1
                    return INDENT.length * (linesBefore + ownLine)
                }
                Result(blockStart, blockEnd, replacement, start + shift(start), end + shift(end))
            }

            LineOp.OUTDENT -> {
                val lines = block.split('\n')
                val removed = lines.map { removableIndent(it) }
                val replacement = lines.mapIndexed { index, line -> line.substring(removed[index]) }.joinToString("\n")
                fun shift(offset: Int): Int {
                    val rel = offset - blockStart
                    if (rel <= 0) return 0
                    if (rel > block.length) return removed.sum()
                    var lineIndex = 0
                    for (i in 0 until rel) if (block[i] == '\n') lineIndex++
                    var gone = removed.take(lineIndex).sum()
                    // 不在行首 → 自己这一行去掉的缩进也在偏移之前
                    if (block[rel - 1] != '\n') gone += removed[lineIndex]
                    return gone
                }
                Result(blockStart, blockEnd, replacement, start - shift(start), end - shift(end))
            }
        }
    }

    /** [offset] 所在行的行首偏移。 */
    private fun lineStart(text: String, offset: Int): Int {
        var index = offset
        while (index > 0 && text[index - 1] != '\n') index--
        return index
    }

    /** [offset] 所在行的行尾偏移（不含换行符）。 */
    private fun lineEnd(text: String, offset: Int): Int {
        var index = offset
        while (index < text.length && text[index] != '\n') index++
        return index
    }

    /** 行首能去掉几个缩进字符：一个制表符算一个；否则最多四个空格。 */
    private fun removableIndent(line: String): Int {
        if (line.startsWith("\t")) return 1
        var count = 0
        while (count < INDENT.length && count < line.length && line[count] == ' ') count++
        return count
    }
}
