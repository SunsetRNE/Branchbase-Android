package com.branchbase.editor

/**
 * Markdown 实时预览（versionCode 805）：一行的 token → 「渲染出来的样子」。
 *
 * ## 只加样式，不改正文
 *
 * 标记（`#`、`**`、反引号、链接的括号与网址……）原样留在正文里，只是用**零宽的 span** 收起来；
 * 光标所在的行（以及选区跨到的各行）整行露出源码 —— 所见即所得的 Markdown 编辑器都是这套做法。
 * 所以撤销、复制、保存、比对草稿看到的都是原文，不会因为「预览」而改写任何字符。
 *
 * 图片（versionCode 813）整段收成一枚占位小牌：左边一个图片图标，右边是替代文字 —— 不下载图片，
 * 也不把长长的网址摊在正文里。表格（814）按列对齐画成真表格。
 * 仍按源码显示的（与「代码」视图同一套颜色，不做假渲染）：HTML、数学公式、任务清单的勾选框、
 * 引用式链接的定义、Setext 标题。行内格式（加粗、斜体、删除线、行内代码）、ATX 标题、
 * 引用（竖线 + 变淡）、无序列表、链接（文字加下划线）、围栏代码块、分隔线按渲染后的样子显示。
 *
 * ## 纯函数
 *
 * 输入一行正文与它的 token，输出「哪一段挂什么样式」（[ranges]）与「这一行画什么底纹」（[decoration]），
 * 不碰 Android 运行时 —— 样式怎么落到 span 上由 [BranchbaseEditorView] 负责，单测直接钉这里的规矩。
 */

/** 标记怎么画。 */
internal enum class EditorLiveMarker {
    /** 照常显示。 */
    NONE,

    /** 收起来：占位宽度为 0、什么都不画。 */
    HIDDEN,

    /** 画成项目符号 `•`。 */
    BULLET,

    /** 引用标记：收起来，但留出一条竖线的位置（竖线由行底纹画）。 */
    QUOTE,

    /** 图片：整段 `![alt](url)` 收成一枚占位小牌（[EditorLiveStyle.label] 是替代文字）。 */
    IMAGE,
}

/** 一段文字在实时预览里的样式。 */
internal data class EditorLiveStyle(
    /** 前景色（ARGB）；null = 跟正文走。 */
    val color: Int? = null,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val strike: Boolean = false,
    /** 下划线（链接）。 */
    val underline: Boolean = false,
    /** 等宽字体（行内代码、围栏块、缩进代码块）。 */
    val monospace: Boolean = false,
    /** 字号倍数（标题）；1 = 不变。 */
    val sizeScale: Float = 1f,
    /** 行内代码的底色（围栏块的底色是整行的，见 [EditorLiveLineKind.CODE_BLOCK]）。 */
    val codeBackground: Boolean = false,
    val marker: EditorLiveMarker = EditorLiveMarker.NONE,
    /** [EditorLiveMarker.IMAGE] 的替代文字（没有就是空串，小牌上只画图标）。 */
    val label: String? = null,
) {
    /** 什么都不用挂：正文原样。 */
    val isPlain: Boolean
        get() = color == null && !bold && !italic && !strike && !underline && !monospace && sizeScale == 1f &&
            !codeBackground && marker == EditorLiveMarker.NONE
}

/** 一段带样式的文字：在整篇正文里的起止偏移（不含换行符）。 */
internal class EditorLiveRange(val start: Int, val end: Int, val style: EditorLiveStyle)

/** 表格一行的角色（versionCode 814）。 */
internal enum class EditorLiveTableRole {
    /** 表头：分隔行上面那一行。 */
    HEADER,

    /** 分隔行（`|---|:-:|`）：整行收起来。 */
    DELIMITER,

    /** 数据行。 */
    BODY,
}

/** 分隔行里一列的对齐（`:---` 靠左、`---:` 靠右、`:---:` 居中）。 */
internal enum class EditorLiveTableAlign { LEFT, CENTER, RIGHT }

/**
 * 表格行里的一个格子。
 *
 * [spanStart]..[spanEnd] 是它连同两侧竖线一起盖住的正文范围（整行由各格首尾相接盖满，不留缝）；
 * [text] 是显示用的文字（去掉两端的空白与行内格式标记，正文本身不动）。
 */
internal class EditorLiveTableCell(val spanStart: Int, val spanEnd: Int, val text: String)

/** 表格的一行：角色 + 格子。[start]..[end] 是这一行正文在整篇里的范围。 */
internal class EditorLiveTableRow(val role: EditorLiveTableRole, val cells: List<EditorLiveTableCell>, val start: Int, val end: Int)

/** 一张表：连续的表格行（[rows]），[tokens] 是各行对应的 token（换排版时用它认有没有变）。 */
internal class EditorLiveTableBlock(val firstLine: Int, val rows: List<EditorLiveTableRow>, val tokens: List<List<EditorToken>>)

/** 行底纹的种类。 */
internal enum class EditorLiveLineKind {
    /** 围栏代码块：整行铺底色（光标在这一行时也铺）。 */
    CODE_BLOCK,

    /** 引用：行首一条竖线。 */
    QUOTE,

    /** 分隔线：整行一条横线（正文收起来）。 */
    RULE,
}

/**
 * 一行的底纹。[marker] 是行内偏移：引用竖线画在哪个标记的位置上（其余种类不看它）。
 */
internal class EditorLiveDecoration(val kind: EditorLiveLineKind, val marker: Int)

/**
 * 一行的列表标记（versionCode 820）。[start]..[end] 是标记在行内的范围；
 * [unordered] 为真时标记被换成圆点（无序列表），否则是源码里的字（`1.`）。
 */
internal data class EditorLiveListMarker(val start: Int, val end: Int, val unordered: Boolean)

internal object EditorLivePreview {

    // ── 作用域名（按点分段做前缀匹配）──
    private const val HEADING = "markup.heading.markdown"
    private const val BOLD = "markup.bold.markdown"
    private const val ITALIC = "markup.italic.markdown"
    private const val STRIKE = "markup.strikethrough.markdown"
    private const val INLINE_RAW = "markup.inline.raw.string.markdown"
    private const val RAW_BLOCK = "markup.raw.block.markdown"
    private const val FENCED = "markup.fenced_code.block.markdown"
    private const val EMBEDDED = "meta.embedded"
    private const val QUOTE = "markup.quote.markdown"
    private const val TABLE = "markup.table.markdown"
    private const val TABLE_PIPE = "punctuation.definition.table.markdown"
    private const val TABLE_DELIMITER = "punctuation.separator.table.markdown"
    private const val SEPARATOR = "meta.separator.markdown"
    private const val LIST_UNORDERED = "markup.list.unnumbered.markdown"
    private const val LIST_MARKER = "punctuation.definition.list.begin.markdown"
    private const val QUOTE_MARKER = "punctuation.definition.quote.begin.markdown"
    private const val HEADING_MARKER = "punctuation.definition.heading.markdown"
    private const val BOLD_MARKER = "punctuation.definition.bold.markdown"
    private const val ITALIC_MARKER = "punctuation.definition.italic.markdown"
    private const val STRIKE_MARKER = "punctuation.definition.strikethrough.markdown"
    private const val RAW_MARKER = "punctuation.definition.raw.markdown"
    private const val LINK_INLINE = "meta.link.inline.markdown"
    private const val LINK_INET = "meta.link.inet.markdown"
    private const val LINK_EMAIL = "meta.link.email.lt-gt.markdown"
    private const val LINK_REFERENCE = "meta.link.reference.markdown"
    private const val LINK_REFERENCE_DEF = "meta.link.reference.def.markdown"
    private const val LINK_TITLE = "string.other.link.title.markdown"
    private const val LINK_URL = "markup.underline.link.markdown"
    private const val TITLE_BEGIN = "punctuation.definition.link.title.begin.markdown"
    private const val TITLE_END = "punctuation.definition.link.title.end.markdown"
    private const val CONSTANT_BEGIN = "punctuation.definition.constant.begin.markdown"
    private const val CONSTANT_END = "punctuation.definition.constant.end.markdown"
    private const val CONSTANT_REFERENCE = "constant.other.reference.link.markdown"
    private const val IMAGE_INLINE = "meta.image.inline.markdown"
    private const val IMAGE_REFERENCE = "meta.image.reference.markdown"
    private const val IMAGE_DESCRIPTION = "string.other.link.description.markdown"
    private const val FRONTMATTER = "comment.frontmatter"

    /** Markdown 自己那几条主题规则的选择器：围栏块里的代码只蹭到它们时按正文画，不跟着上色。 */
    private val MARKDOWN_SELECTORS = setOf(
        "markup.heading", "punctuation.definition.heading", "markup.list", "punctuation.definition.list",
        "markup.quote", "punctuation.definition.quote", "meta.separator", "markup.strikethrough",
        "markup.inline.raw", "markup.raw", "markup.fenced_code", "markup.underline.link", "string.other.link",
        "markup.bold", "punctuation.definition.bold", "markup.italic", "punctuation.definition.italic",
    )

    private val HIDDEN = EditorLiveStyle(marker = EditorLiveMarker.HIDDEN)
    private val BULLET = EditorLiveStyle(marker = EditorLiveMarker.BULLET)
    private val QUOTE_MARK = EditorLiveStyle(marker = EditorLiveMarker.QUOTE)

    /**
     * 一行的 token → 带样式的段（偏移加上 [base] 换算成整篇正文里的位置）。
     *
     * [text] 是整篇正文（按 `base + 行内偏移` 取字符），[reveal] 为真时这一行露出源码：标记照常显示、不收。
     * 相邻、样式相同的段并成一段；空 token 不产出。
     */
    fun ranges(
        text: CharSequence,
        base: Int,
        tokens: List<EditorToken>,
        reveal: Boolean,
        theme: EditorTheme,
    ): List<EditorLiveRange> {
        val out = ArrayList<EditorLiveRange>()
        if (base < 0 || tokens.isEmpty()) return out
        val length = tokens.maxOf { it.end }
        if (length <= 0 || base + length > text.length) return out
        val task = taskItem(text, base, tokens)
        val fenceLine = isFenceLine(text, base, length) && tokens.any { it.scopes.has(FENCED) }
        var quoteMarks = 0
        // 标题标记之后的那一段空白（`# `）跟着标记一起收起来；遇到正文就作废
        var blankFrom = -1
        // 图片整段收成一枚占位：这一段里的 token 已经处理过，轮到它们时跳过
        var imageSkip = 0
        for ((index, token) in tokens.withIndex()) {
            if (token.end <= token.start || index < imageSkip) continue
            val scopes = token.scopes
            if (!reveal && isImage(scopes)) {
                var last = index
                while (last + 1 < tokens.size && isImage(tokens[last + 1].scopes)) last++
                emit(
                    out,
                    base,
                    token.start,
                    tokens[last].end,
                    EditorLiveStyle(marker = EditorLiveMarker.IMAGE, label = imageLabel(text, base, tokens, index, last)),
                )
                imageSkip = last + 1
                continue
            }
            val heading = scopes.has(HEADING)
            val inTask = task != null && token.start >= task.first && token.end <= task.last
            var visibleStart = token.start
            if (reveal) {
                // 露源码：标记照常显示
            } else if (scopes.has(HEADING_MARKER)) {
                emit(out, base, token.start, token.end, HIDDEN)
                blankFrom = token.end
                continue
            } else if (heading && closesHeading(tokens.getOrNull(index + 1)) && isBlank(text, base, token.start, token.end)) {
                // 收尾的 `###` 前面那个空格跟着收（`### 标题 ###` 只剩标题）
                emit(out, base, token.start, token.end, HIDDEN)
                continue
            } else if (heading && blankFrom >= 0) {
                var i = maxOf(token.start, blankFrom)
                while (i < token.end && text[base + i].isWhitespace()) i++
                emit(out, base, token.start, i, HIDDEN)
                visibleStart = i
                if (i < token.end) blankFrom = -1
            }
            val marker = if (reveal) {
                EditorLiveMarker.NONE
            } else {
                markerOf(scopes, fenceLine, inTask, quoteMarks)
            }
            if (marker == EditorLiveMarker.QUOTE) quoteMarks++
            if (marker != EditorLiveMarker.NONE) {
                emit(out, base, visibleStart, token.end, styleOf(marker))
                continue
            }
            val style = styleOf(scopes, inTask, theme)
            if (!style.isPlain) emit(out, base, visibleStart, token.end, style)
        }
        return out
    }

    /** 这一行是不是表格行（语法认出来的）。 */
    fun isTableLine(tokens: List<EditorToken>): Boolean = tokens.any { it.end > it.start && it.scopes.has(TABLE) }

    /**
     * 一行表格：按竖线拆成格子（versionCode 814）。
     *
     * 竖线是 `punctuation.definition.table.markdown`，格子是竖线之间的那段正文；
     * 行首 / 行尾竖线外侧那段是空的，不算格子；中间的空格子里有竖线，算一格。
     * 每一格连同它左边那条竖线一起盖住，最后一格盖到行尾（行尾那条竖线也归它）。
     * 不是表格行返回 null。
     */
    fun tableRow(text: CharSequence, base: Int, tokens: List<EditorToken>): EditorLiveTableRow? {
        if (!isTableLine(tokens)) return null
        val pipes = tokens.filter { it.end > it.start && it.scopes.has(TABLE_PIPE) }
        val rowStart = tokens.filter { it.end > it.start }.minOf { it.start }
        val rowEnd = tokens.maxOf { it.end }
        // 正文刚改、分词还没跟上：token 伸到正文外面去了，这一行先按源码显示（不然后面取字会越界）
        if (base < 0 || rowStart < 0 || base + rowEnd > text.length) return null
        // 第 g 段：第 g-1 条竖线之后、第 g 条竖线之前（g 从 0 到竖线数）
        val gaps = ArrayList<IntRange>(pipes.size + 1)
        var from = rowStart
        for (pipe in pipes) {
            gaps.add(from until pipe.start)
            from = pipe.end
        }
        gaps.add(from until rowEnd)
        val cells = ArrayList<EditorLiveTableCell>()
        for ((g, gap) in gaps.withIndex()) {
            if (gap.isEmpty() && (g == 0 || g == pipes.size)) continue
            val spanStart = if (g == 0) rowStart else pipes[g - 1].start
            val spanEnd = if (g == pipes.size) rowEnd else pipes[g].start
            val from2 = skipSpaces(text, base, gap.first, gap.last + 1, forward = true)
            val to2 = maxOf(from2, skipSpaces(text, base, gap.first, gap.last + 1, forward = false))
            cells.add(EditorLiveTableCell(base + spanStart, base + spanEnd, displayText(text.subSequence(base + from2, base + to2).toString())))
        }
        if (cells.isNotEmpty()) {
            val last = cells.last()
            cells[cells.lastIndex] = EditorLiveTableCell(last.spanStart, base + rowEnd, last.text)
        }
        val delimiter = tokens.any { it.end > it.start && it.scopes.has(TABLE_DELIMITER) }
        return EditorLiveTableRow(if (delimiter) EditorLiveTableRole.DELIMITER else EditorLiveTableRole.BODY, cells, base + rowStart, base + rowEnd)
    }

    /**
     * [line] 所在的那张表：上下连续的表格行（versionCode 814）。
     *
     * [tokensOf] 给某一行的 token（那一行还没分词 / 超出正文返回 null，扫描到那里就停）；
     * 分隔行上面那一行是表头。不是表格行返回 null。
     */
    fun tableBlock(
        text: CharSequence,
        line: Int,
        tokensOf: (Int) -> List<EditorToken>?,
        startOf: (Int) -> Int,
        lineCount: Int,
    ): EditorLiveTableBlock? {
        if (line !in 0 until lineCount) return null
        if (!isTableLine(tokensOf(line) ?: return null)) return null
        var first = line
        while (first > 0) {
            val previous = tokensOf(first - 1) ?: break
            if (!isTableLine(previous)) break
            first--
        }
        var last = line
        while (last + 1 < lineCount) {
            val next = tokensOf(last + 1) ?: break
            if (!isTableLine(next)) break
            last++
        }
        val rows = ArrayList<EditorLiveTableRow>(last - first + 1)
        val tokens = ArrayList<List<EditorToken>>(last - first + 1)
        for (l in first..last) {
            val lineTokens = tokensOf(l) ?: break
            tokens.add(lineTokens)
            rows.add(tableRow(text, startOf(l), lineTokens) ?: break)
        }
        if (rows.size != tokens.size || rows.isEmpty()) return null
        val delimiter = rows.indexOfFirst { it.role == EditorLiveTableRole.DELIMITER }
        if (delimiter > 0) {
            val header = rows[delimiter - 1]
            rows[delimiter - 1] = EditorLiveTableRow(EditorLiveTableRole.HEADER, header.cells, header.start, header.end)
        }
        return EditorLiveTableBlock(first, rows, tokens)
    }

    /** 分隔行里一格的对齐。 */
    fun tableAlign(delimiterCell: String): EditorLiveTableAlign {
        val cell = delimiterCell.trim()
        return when {
            cell.startsWith(":") && cell.endsWith(":") -> EditorLiveTableAlign.CENTER
            cell.endsWith(":") -> EditorLiveTableAlign.RIGHT
            else -> EditorLiveTableAlign.LEFT
        }
    }

    /** 去掉 [from]..[to] 一端（或两端）的空白后剩下的位置；[forward] 为真去的是开头的空白。 */
    private fun skipSpaces(text: CharSequence, base: Int, from: Int, to: Int, forward: Boolean): Int {
        var i = if (forward) from else to - 1
        while (i in from until to && text[base + i].isWhitespace()) i += if (forward) 1 else -1
        return if (forward) i else i + 1
    }

    private val CELL_LINK = Regex("""\[([^\]]*)\]\([^)]*\)""")
    private val CELL_MARK = Regex("""(\*\*|__|~~|`)""")

    /** 格子里显示用的文字：链接只留标题文字，行内格式标记（`**`、`__`、`~~`、反引号）与转义的竖线不显示。 */
    private fun displayText(raw: String): String = CELL_MARK.replace(CELL_LINK.replace(raw, "$1"), "").replace("\\|", "|")

    /**
     * 这一行的列表标记（有序或无序，位置是行内偏移）；不是列表项返回 null。
     * 续拍悬挂缩进要缩到标记后面（versionCode 820）。
     */
    fun listMarker(tokens: List<EditorToken>): EditorLiveListMarker? {
        for (token in tokens) {
            val scopes = token.scopes
            if (scopes.has(LIST_MARKER)) return EditorLiveListMarker(token.start, token.end, scopes.has(LIST_UNORDERED))
        }
        return null
    }

    /**
     * 这一行画什么底纹；不画返回 null。
     *
     * 围栏代码块的底色在光标行上也照铺（否则代码块中间会白一条）；引用竖线与分隔线只在这一行收起标记时画。
     */
    fun decoration(tokens: List<EditorToken>, reveal: Boolean): EditorLiveDecoration? {
        var quoteMarker = -1
        for (token in tokens) {
            val scopes = token.scopes
            if (scopes.has(FENCED)) return EditorLiveDecoration(EditorLiveLineKind.CODE_BLOCK, 0)
            if (quoteMarker < 0 && scopes.has(QUOTE_MARKER)) quoteMarker = token.start
            if (!reveal && scopes.has(SEPARATOR)) return EditorLiveDecoration(EditorLiveLineKind.RULE, 0)
        }
        return if (quoteMarker >= 0 && !reveal) EditorLiveDecoration(EditorLiveLineKind.QUOTE, quoteMarker) else null
    }

    /** 这段 token 的标记怎么画（[quoteMarks] 是这一行里已经见过几个引用标记）。 */
    private fun markerOf(
        scopes: EditorScopeStack,
        fenceLine: Boolean,
        inTask: Boolean,
        quoteMarks: Int,
    ): EditorLiveMarker = when {
        scopes.has(BOLD_MARKER) || scopes.has(ITALIC_MARKER) || scopes.has(STRIKE_MARKER) -> EditorLiveMarker.HIDDEN
        scopes.has(INLINE_RAW) && scopes.has(RAW_MARKER) -> EditorLiveMarker.HIDDEN
        fenceLine -> EditorLiveMarker.HIDDEN
        scopes.has(SEPARATOR) -> EditorLiveMarker.HIDDEN
        scopes.has(LIST_MARKER) && scopes.has(LIST_UNORDERED) -> EditorLiveMarker.BULLET
        scopes.has(QUOTE_MARKER) -> if (quoteMarks == 0) EditorLiveMarker.QUOTE else EditorLiveMarker.HIDDEN
        // 行内链接：只留标题文字，括号、网址、标题（title）都收起来
        scopes.has(LINK_INLINE) && !scopes.has(LINK_TITLE) -> EditorLiveMarker.HIDDEN
        // 引用式链接：两对括号与引用名收起来；任务清单的勾选框是源码，不收
        scopes.has(LINK_REFERENCE) && !scopes.has(LINK_REFERENCE_DEF) && !inTask &&
            (scopes.has(TITLE_BEGIN) || scopes.has(TITLE_END) || scopes.has(CONSTANT_BEGIN) ||
                scopes.has(CONSTANT_END) || scopes.has(CONSTANT_REFERENCE)) -> EditorLiveMarker.HIDDEN
        else -> EditorLiveMarker.NONE
    }

    private fun styleOf(marker: EditorLiveMarker): EditorLiveStyle = when (marker) {
        EditorLiveMarker.HIDDEN -> HIDDEN
        EditorLiveMarker.BULLET -> BULLET
        EditorLiveMarker.QUOTE -> QUOTE_MARK
        // 图片在 [ranges] 里整段处理，走不到这里
        EditorLiveMarker.IMAGE -> EditorLiveStyle(marker = EditorLiveMarker.IMAGE)
        EditorLiveMarker.NONE -> EditorLiveStyle()
    }

    /** 这段 token 收起标记之后的样子。 */
    private fun styleOf(scopes: EditorScopeStack, inTask: Boolean, theme: EditorTheme): EditorLiveStyle {
        // 围栏块里嵌的那段代码：跟着主题走（关键字、字符串、注释……）
        if (scopes.has(EMBEDDED)) return codeStyle(scopes, theme)
        // 这一版按源码显示的：与「代码」视图同一套颜色，不做假渲染
        if (scopes.has(IMAGE_INLINE) || scopes.has(IMAGE_REFERENCE) || scopes.has(LINK_REFERENCE_DEF) ||
            scopes.has(TABLE) || scopes.has(FRONTMATTER) || inTask
        ) {
            val style = theme.styleFor(scopes)
            return EditorLiveStyle(color = style.color, bold = style.bold, italic = style.italic)
        }
        val heading = scopes.has(HEADING)
        val link = when {
            scopes.has(LINK_INLINE) -> scopes.has(LINK_TITLE)
            scopes.has(LINK_INET) || scopes.has(LINK_EMAIL) -> scopes.has(LINK_URL)
            scopes.has(LINK_REFERENCE) -> true
            else -> false
        }
        return EditorLiveStyle(
            // 引用变淡；链接用主题里链接那一档颜色
            color = when {
                link -> theme.colors.number
                scopes.has(QUOTE) -> theme.colors.comment
                else -> null
            },
            bold = heading || scopes.has(BOLD),
            italic = scopes.has(ITALIC),
            strike = scopes.has(STRIKE),
            underline = link,
            monospace = scopes.has(INLINE_RAW) || scopes.has(FENCED) || scopes.has(RAW_BLOCK),
            sizeScale = if (heading) headingScale(scopes.headingLevel()) else 1f,
            codeBackground = scopes.has(INLINE_RAW),
        )
    }

    /** 围栏块里嵌的代码：自己命中了规则就按主题上色，只蹭到外层 Markdown 规则（围栏块本身）的按正文画。 */
    private fun codeStyle(scopes: EditorScopeStack, theme: EditorTheme): EditorLiveStyle {
        val selector = theme.matchedSelector(scopes)
        if (selector == null || selector in MARKDOWN_SELECTORS) return EditorLiveStyle(monospace = true)
        val style = theme.styleFor(scopes)
        return EditorLiveStyle(color = style.color, bold = style.bold, italic = style.italic, monospace = true)
    }

    /** 标题的字号倍数（`heading.N.markdown` 里的 N）；认不出来按正文。 */
    private fun headingScale(level: Int): Float = when (level) {
        1 -> 1.6f
        2 -> 1.4f
        3 -> 1.2f
        4 -> 1.1f
        else -> 1f
    }

    /** 标题是第几级（`heading.N.markdown`）；不是标题返回 0。 */
    private fun EditorScopeStack.headingLevel(): Int {
        var node: EditorScopeStack? = this
        while (node != null) {
            for (name in node.names) {
                if (!name.startsWith(HEADING_LEVEL_PREFIX) || !name.endsWith(HEADING_LEVEL_SUFFIX)) continue
                val level = name.substring(HEADING_LEVEL_PREFIX.length, name.length - HEADING_LEVEL_SUFFIX.length).toIntOrNull()
                if (level != null) return level
            }
            node = node.parent
        }
        return 0
    }

    /**
     * 任务清单的勾选框：紧跟在列表标记后面的 `[ ]`、`[x]`、`[X]`（`- [ ] 待办`）。
     * 返回它占的行内偏移范围；这一行没有返回 null。
     *
     * 语法把 `[x]` 认成一条引用式链接（`[ ]` 因为引用名是空的认不出来，本来就是源码）；
     * 不认出来的话勾选框会被当成链接收掉，所以这里按位置与内容把它摘出来。
     */
    private fun taskItem(text: CharSequence, base: Int, tokens: List<EditorToken>): IntRange? {
        var markerEnd = -1
        var open: EditorToken? = null
        for (token in tokens) {
            val scopes = token.scopes
            if (markerEnd < 0) {
                if (scopes.has(LIST_MARKER)) markerEnd = token.end
                continue
            }
            if (!scopes.has(LINK_REFERENCE)) continue
            if (open == null) {
                if (!scopes.has(TITLE_BEGIN)) continue
                if (!isBlank(text, base, markerEnd, token.start)) return null
                open = token
                continue
            }
            if (!scopes.has(TITLE_END)) continue
            val inner = text.subSequence(base + open.end, base + token.start)
            if (inner.length != 1) return null
            val mark = inner[0]
            return if (mark == ' ' || mark == 'x' || mark == 'X') open.start..token.end else null
        }
        return null
    }

    private fun isImage(scopes: EditorScopeStack): Boolean = scopes.has(IMAGE_INLINE) || scopes.has(IMAGE_REFERENCE)

    /** 图片的替代文字（`![alt](url)` 里的 `alt`）；没有替代文字返回空串。 */
    private fun imageLabel(text: CharSequence, base: Int, tokens: List<EditorToken>, from: Int, to: Int): String {
        val out = StringBuilder()
        for (i in from..to) {
            val token = tokens[i]
            if (token.scopes.has(IMAGE_DESCRIPTION)) out.append(text, base + token.start, base + token.end)
        }
        return out.toString()
    }

    /** 下一段是不是标题的收尾标记（`### 标题 ###` 的后半个 `###`）。 */
    private fun closesHeading(next: EditorToken?): Boolean = next != null && next.scopes.has(HEADING_MARKER)

    /** 围栏行：行首（允许缩进与引用标记）以 ```` ``` ```` 或 `~~~` 开头。 */
    private fun isFenceLine(text: CharSequence, base: Int, length: Int): Boolean {
        var i = base
        val end = base + length
        while (i < end && (text[i] == ' ' || text[i] == '\t' || text[i] == '>')) i++
        return text.startsWith("```", i) || text.startsWith("~~~", i)
    }

    private fun isBlank(text: CharSequence, base: Int, from: Int, to: Int): Boolean {
        for (i in from until to) if (!text[base + i].isWhitespace()) return false
        return true
    }

    /** 记一段；与上一段相邻且样式相同就并成一段（少挂几个 span）。 */
    private fun emit(out: ArrayList<EditorLiveRange>, base: Int, start: Int, end: Int, style: EditorLiveStyle) {
        if (end <= start) return
        val last = out.lastOrNull()
        if (last != null && last.end == base + start && last.style == style) {
            out[out.size - 1] = EditorLiveRange(last.start, base + end, style)
        } else {
            out.add(EditorLiveRange(base + start, base + end, style))
        }
    }

    /** 这一摞作用域里有没有 [prefix]（按点分段：`markup.bold` 命中 `markup.bold.markdown`）。 */
    private fun EditorScopeStack.has(prefix: String): Boolean {
        var node: EditorScopeStack? = this
        while (node != null) {
            for (name in node.names) {
                if (name == prefix || name.startsWith(prefix) && name[prefix.length] == '.') return true
            }
            node = node.parent
        }
        return false
    }

    private const val HEADING_LEVEL_PREFIX = "heading."
    private const val HEADING_LEVEL_SUFFIX = ".markdown"
}

/**
 * 行内代码底色的右边界（versionCode 827）：贴到视觉行行尾的那一截用行尾位置。
 *
 * 行尾偏移就是下一视觉行的起点，`Layout.getPrimaryHorizontal` 按「起点 ≤ 偏移的最后一行」找行，
 * 会把它量到下一行行首。拿它当右边界，底色就从下一行行首反着盖到这段代码的起点。
 *
 * @param to 这一行里属于本 span 的那一截的终点
 * @param lineEnd 这一视觉行的行尾偏移
 * @param offsetX `getPrimaryHorizontal(to)`
 * @param lineEndX 这一视觉行行尾的横向位置
 */
internal fun inlineCodeStripEnd(to: Int, lineEnd: Int, offsetX: Float, lineEndX: Float): Float =
    if (to >= lineEnd) lineEndX else offsetX
