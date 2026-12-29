package com.branchbase.editor

/**
 * 切换注释（versionCode 835）的纯逻辑：按语种认注释符，给选中的各行加 / 去注释。
 *
 * - 行注释：每行在自己缩进后面加 `// `（或 `# `、`-- `）；有内容的行**全部**已注释时改为去掉（连记号后面跟着的那一个空格）。
 *   空行不加也不去。
 * - 块注释（只有块注释的语种，如 HTML / CSS）：整段用 `<!--` / `-->` 包起来；整段已包着就拆掉。
 * - 认不出语种、或这个语种没有注释语法（JSON）时不支持 —— 工具弹窗里那一项也就不出现（[supports]）。
 *
 * 选区覆盖到的各行；选区正好停在某一行的行首时那一行不算；没有选区时是当前行（同 [LineOps]）。
 */
object CommentToggle {

    /** 一个语种的注释写法。 */
    sealed interface Syntax {
        /** 行注释：记号（`//`、`#`、`--`）。 */
        data class Line(val token: String) : Syntax

        /** 块注释：开头与结尾（`<!--` / `-->`、`/*` / `*/`）。 */
        data class Block(val open: String, val close: String) : Syntax
    }

    /** [language] 的注释写法；没有注释语法（JSON）或认不出语种（null）时是 null。 */
    fun syntaxOf(language: EditorLanguage?): Syntax? = when (language) {
        EditorLanguage.KOTLIN, EditorLanguage.JAVA, EditorLanguage.RUST, EditorLanguage.C, EditorLanguage.CPP,
        EditorLanguage.JAVASCRIPT, EditorLanguage.TYPESCRIPT, EditorLanguage.GO, EditorLanguage.SWIFT,
        EditorLanguage.CSHARP, EditorLanguage.PHP,
        -> Syntax.Line("//")
        EditorLanguage.SHELL, EditorLanguage.PYTHON, EditorLanguage.RUBY, EditorLanguage.YAML,
        EditorLanguage.TOML, EditorLanguage.DOCKERFILE,
        -> Syntax.Line("#")
        EditorLanguage.LUA, EditorLanguage.SQL -> Syntax.Line("--")
        EditorLanguage.HTML, EditorLanguage.XML, EditorLanguage.MARKDOWN -> Syntax.Block("<!--", "-->")
        EditorLanguage.CSS -> Syntax.Block("/*", "*/")
        EditorLanguage.JSON, null -> null
    }

    /** 这个语种能不能切换注释（工具弹窗里那一项出不出现）。 */
    fun supports(language: EditorLanguage?): Boolean = syntaxOf(language) != null

    /**
     * 一次切换的结果。
     *
     * @param start / end / replacement 把 `[start, end)` 换成 [replacement]；[changed] 为 false 时三样都不必动。
     * @param selectionStart / selectionEnd 换完之后的选区。
     */
    data class Result(
        val start: Int,
        val end: Int,
        val replacement: String,
        val selectionStart: Int,
        val selectionEnd: Int,
        val changed: Boolean,
    )

    /** 一处改动：在块内的 [pos] 处删掉 [removed] 个字符、插上 [inserted] 个（用来把选区两端映射过去）。 */
    private data class Edit(val pos: Int, val removed: Int, val inserted: Int)

    /** 切换 [text] 里选区覆盖到的各行的注释。 */
    fun toggle(language: EditorLanguage?, text: String, selectionStart: Int, selectionEnd: Int): Result {
        val start = selectionStart.coerceIn(0, text.length)
        val end = selectionEnd.coerceIn(start, text.length)
        val syntax = syntaxOf(language) ?: return unchanged(start, end)
        val blockStart = lineStart(text, start)
        val lastOffset = if (end > start && end == lineStart(text, end)) end - 1 else end
        val blockEnd = lineEnd(text, lastOffset)
        val block = text.substring(blockStart, blockEnd)
        val (replacement, edits) = when (syntax) {
            is Syntax.Line -> toggleLines(block, syntax.token)
            is Syntax.Block -> toggleBlock(block, syntax)
        }
        if (replacement == block) return unchanged(start, end)
        return Result(
            blockStart,
            blockEnd,
            replacement,
            blockStart + mapOffset(start - blockStart, edits),
            blockStart + mapOffset(end - blockStart, edits),
            changed = true,
        )
    }

    private fun unchanged(start: Int, end: Int) = Result(start, start, "", start, end, changed = false)

    /** 行注释：全部已注释就去掉，否则每行都加。 */
    private fun toggleLines(block: String, token: String): Pair<String, List<Edit>> {
        val lines = block.split('\n')
        val commented = lines.filter { it.isNotBlank() }.map { isCommented(it, token) }
        val uncomment = commented.isNotEmpty() && commented.all { it }
        val edits = ArrayList<Edit>()
        val out = StringBuilder()
        var pos = 0
        lines.forEachIndexed { index, line ->
            if (index > 0) {
                out.append('\n')
                pos++
            }
            val indent = line.indexOfFirst { !it.isWhitespace() }
            if (indent >= 0) {
                if (uncomment) {
                    val after = indent + token.length
                    val space = if (after < line.length && (line[after] == ' ' || line[after] == '\t')) 1 else 0
                    edits.add(Edit(pos + indent, token.length + space, 0))
                    out.append(line.removeRange(indent, after + space))
                } else {
                    edits.add(Edit(pos + indent, 0, token.length + 1))
                    out.append(line, 0, indent).append(token).append(' ').append(line, indent, line.length)
                }
            } else {
                out.append(line)
            }
            pos += line.length
        }
        return out.toString() to edits
    }

    /** 这一行（去掉缩进后）是不是以 [token] 开头。 */
    private fun isCommented(line: String, token: String): Boolean {
        val indent = line.indexOfFirst { !it.isWhitespace() }
        return indent >= 0 && line.startsWith(token, indent)
    }

    /** 块注释：整段已包着就拆掉，否则包起来。整段只有空白时不动。 */
    private fun toggleBlock(block: String, syntax: Syntax.Block): Pair<String, List<Edit>> {
        val first = block.indexOfFirst { !it.isWhitespace() }
        val last = block.indexOfLast { !it.isWhitespace() }
        if (first < 0) return block to emptyList()
        val open = syntax.open
        val close = syntax.close
        val innerStart = first + open.length
        val innerEnd = last + 1 - close.length
        // 结尾记号要正好落在最后一个非空白字符处（endsWith 没有「从哪个偏移算起」的重载，用 regionMatches）
        if (innerEnd >= innerStart && block.startsWith(open, first) && block.regionMatches(innerEnd, close, 0, close.length)) {
            // 拆掉：记号后面 / 前面跟着的那一个空格也去掉
            var from = innerStart
            var to = innerEnd
            if (from < to && (block[from] == ' ' || block[from] == '\t')) from++
            if (to > from && (block[to - 1] == ' ' || block[to - 1] == '\t')) to--
            val edits = listOf(Edit(first, from - first, 0), Edit(to, last + 1 - to, 0))
            return block.substring(0, first) + block.substring(from, to) + block.substring(last + 1) to edits
        }
        val edits = listOf(Edit(first, 0, open.length + 1), Edit(last + 1, 0, close.length + 1))
        val wrapped = block.substring(0, first) + open + " " + block.substring(first, last + 1) + " " + close + block.substring(last + 1)
        return wrapped to edits
    }

    /** 块内的 [offset] 换完之后落在哪：改动点之前的不动，落在被删掉的那一段里的夹到删除点。 */
    private fun mapOffset(offset: Int, edits: List<Edit>): Int {
        var delta = 0
        for (edit in edits) {
            if (offset <= edit.pos) break
            if (offset < edit.pos + edit.removed) return edit.pos + delta
            delta += edit.inserted - edit.removed
        }
        return offset + delta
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
}
