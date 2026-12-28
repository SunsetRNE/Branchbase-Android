package com.branchbase.editor

/**
 * 主题映射（versionCode 773）：一段 token 的作用域栈 → 前景色与字形。
 *
 * ## 沿用 603 的做法
 *
 * 不带主题文件：TextMate 的几十种 scope 归并到**五种令牌色**上（关键字 / 字符串 / 注释 / 函数 / 数字），
 * 颜色由调用方从主题令牌给（App 的 `CodeSyntax`）—— 切明暗、换皮肤都跟着走。
 * 「明暗两套」是调用方给的两组颜色（[EditorHighlightColors]），规则本身只有这一份。
 *
 * 规则是 603 的十二条原样搬过来的（前五条是通用代码，后七条是 609 给 Markdown 补的）：
 *
 * | # | 命中 | 颜色 | 字形 |
 * |---|---|---|---|
 * | 1 | `comment`、`punctuation.definition.comment` | 注释 | 斜体 |
 * | 2 | `string`、`constant.character`、`punctuation.definition.string` | 字符串 | |
 * | 3 | `constant.numeric`、`constant.language`、`constant.other`、`entity.name.tag.yaml` | 数字 | |
 * | 4 | `keyword`、`storage`、`punctuation.definition.keyword` | 关键字 | |
 * | 5 | `entity.name.function`、`support.function`、`meta.function-call`、`variable.function`、`entity.name.type`、`support.type`、`support.class`、`entity.name.class`、`entity.other.attribute-name`、`variable.parameter.function-call` | 函数 | |
 * | 6 | `markup.heading`、`punctuation.definition.heading` | 数字 | 粗体 |
 * | 7 | `markup.list`、`punctuation.definition.list` | 关键字 | |
 * | 8 | `markup.quote`、`punctuation.definition.quote`、`meta.separator`、`markup.strikethrough` | 注释 | |
 * | 9 | `markup.inline.raw`、`markup.raw`、`markup.fenced_code` | 字符串 | |
 * | 10 | `markup.underline.link`、`string.other.link` | 数字 | |
 * | 11 | `markup.bold`、`punctuation.definition.bold` | 正文 | 粗体 |
 * | 12 | `markup.italic`、`punctuation.definition.italic` | 正文 | 斜体 |
 *
 * ## 匹配规矩（与 TextMate 主题一致）
 *
 * - 选择器按**前缀**匹配：`comment` 命中 `comment.line.double-slash.c`，`commentx` 不命中；
 * - 越具体（段数越多）越优先：`string.other.link` 压过 `string`（链接标题因此跟着链接走，不跟着字符串走）；
 * - 一样具体时后写的规则赢；
 * - 一个 token 带着一摞作用域时，**最里层**有规则命中的那个说了算，外层的不再参与
 *   （块注释里的字符串按字符串上色，不按注释上色）。
 *
 * 写错不会编译失败、只会「高亮没颜色」或「颜色串了」，所以按字面量钉在 `EditorThemeTest` 里。
 */

/** 语法令牌的五种颜色（ARGB）。由调用方从主题令牌给（例如 App 的 `CodeSyntax`），模块不自带色值。 */
data class EditorHighlightColors(
    val keyword: Int,
    val string: Int,
    val comment: Int,
    val function: Int,
    val number: Int,
)

/** 一段文字的样式：前景色（null = 跟正文走，不挂前景 span）+ 粗体 / 斜体。 */
internal data class EditorStyle(
    val color: Int?,
    val bold: Boolean = false,
    val italic: Boolean = false,
) {
    /** 什么都不用挂（没颜色、没字形）：正文原样。 */
    val isPlain: Boolean get() = color == null && !bold && !italic
}

/** 一段带样式的文字：在整篇正文里的起止偏移（不含换行符）。 */
internal class EditorStyledRange(val start: Int, val end: Int, val style: EditorStyle)

internal class EditorTheme(val colors: EditorHighlightColors) {

    private class Rule(val selectors: List<String>, val style: EditorStyle)

    /** 一次命中：哪条规则、靠哪个选择器命中的（实时预览靠它认「这条是 Markdown 自己的规则」，见 [matchedSelector]）。 */
    private class Hit(val rule: Rule, val selector: String?)

    private val rules: List<Rule> = listOf(
        Rule(listOf("comment", "punctuation.definition.comment"), EditorStyle(colors.comment, italic = true)),
        Rule(listOf("string", "constant.character", "punctuation.definition.string"), EditorStyle(colors.string)),
        Rule(
            listOf("constant.numeric", "constant.language", "constant.other", "entity.name.tag.yaml"),
            EditorStyle(colors.number),
        ),
        Rule(listOf("keyword", "storage", "punctuation.definition.keyword"), EditorStyle(colors.keyword)),
        Rule(
            listOf(
                "entity.name.function", "support.function", "meta.function-call", "variable.function",
                "entity.name.type", "support.type", "support.class", "entity.name.class",
                "entity.other.attribute-name", "variable.parameter.function-call",
            ),
            EditorStyle(colors.function),
        ),
        Rule(listOf("markup.heading", "punctuation.definition.heading"), EditorStyle(colors.number, bold = true)),
        Rule(listOf("markup.list", "punctuation.definition.list"), EditorStyle(colors.keyword)),
        Rule(
            listOf("markup.quote", "punctuation.definition.quote", "meta.separator", "markup.strikethrough"),
            EditorStyle(colors.comment),
        ),
        Rule(listOf("markup.inline.raw", "markup.raw", "markup.fenced_code"), EditorStyle(colors.string)),
        Rule(listOf("markup.underline.link", "string.other.link"), EditorStyle(colors.number)),
        Rule(listOf("markup.bold", "punctuation.definition.bold"), EditorStyle(null, bold = true)),
        Rule(listOf("markup.italic", "punctuation.definition.italic"), EditorStyle(null, italic = true)),
    )

    /** 没有任何规则命中（查表时拿它占位，免得每次都重算一遍）。 */
    private val none = Hit(Rule(emptyList(), EditorStyle(null)), null)

    /** 作用域名 → 命中的规则（没命中是 [none]）。作用域名在语法里是有限的一批，查一次记一次。 */
    private val byScope = HashMap<String, Hit>()

    /** 一摞作用域（外 → 里）对应的样式：最里层有规则命中的那个说了算。 */
    fun styleFor(scopes: EditorScopeStack): EditorStyle = hitFor(scopes)?.rule?.style ?: none.rule.style

    /**
     * 一摞作用域命中的是哪个选择器（与 [styleFor] 同一条规矩：最里层有规则命中的那个）；没有规则命中返回 null。
     *
     * 实时预览（versionCode 805）用它区分「围栏块里嵌的那段代码自己命中了规则」与「只蹭到外层 Markdown 规则」：
     * 后者按正文画，不跟着 Markdown 的规则上色。
     */
    fun matchedSelector(scopes: EditorScopeStack): String? = hitFor(scopes)?.selector

    private fun hitFor(scopes: EditorScopeStack): Hit? {
        var node: EditorScopeStack? = scopes
        while (node != null) {
            val names = node.names
            for (i in names.indices.reversed()) {
                val hit = byScope.getOrPut(names[i]) { best(names[i]) }
                if (hit !== none) return hit
            }
            node = node.parent
        }
        return null
    }

    /**
     * 一行的 token → 带样式的段（偏移加上 [base] 换算成整篇正文里的位置）。
     *
     * 相邻、样式相同的 token 并成一段（少挂几个 span）；空 token 与正文原样的段不产出。
     */
    fun styledRanges(tokens: List<EditorToken>, base: Int): List<EditorStyledRange> {
        val out = ArrayList<EditorStyledRange>()
        var lastStyle: EditorStyle? = null
        for (token in tokens) {
            if (token.end <= token.start) continue
            val style = styleFor(token.scopes)
            if (style.isPlain) {
                lastStyle = null
                continue
            }
            if (style == lastStyle && out.isNotEmpty() && out[out.size - 1].end == base + token.start) {
                val previous = out.removeAt(out.size - 1)
                out.add(EditorStyledRange(previous.start, base + token.end, style))
            } else {
                out.add(EditorStyledRange(base + token.start, base + token.end, style))
            }
            lastStyle = style
        }
        return out
    }

    /** 这个作用域名上最具体的规则；一样具体时后写的赢。 */
    private fun best(scope: String): Hit {
        var found = none
        var foundSegments = 0
        for (rule in rules) {
            for (selector in rule.selectors) {
                if (!matches(scope, selector)) continue
                val segments = selector.count { it == '.' } + 1
                if (segments >= foundSegments) {
                    found = Hit(rule, selector)
                    foundSegments = segments
                }
            }
        }
        return found
    }

    /** [selector] 是不是 [scope] 的前缀（按点分段：`comment` 命中 `comment.line.c`，不命中 `commentary`）。 */
    private fun matches(scope: String, selector: String): Boolean =
        scope == selector || scope.startsWith(selector) && scope[selector.length] == '.'
}
