package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主题映射的钉子（versionCode 773）：十二条规则、五种令牌色、匹配规矩。
 *
 * 主题是运行时算出来的 —— 写错不会编译失败，只会「高亮没颜色」或「颜色串了」，所以按字面量钉住。
 * 颜色用 603 单测里的那组浅色值（App 的 `CodeSyntax` 浅色档）。
 */
class EditorThemeTest {

    private val colors = EditorHighlightColors(
        keyword = 0xFFCF222E.toInt(),
        string = 0xFF0A3069.toInt(),
        comment = 0xFF6A737D.toInt(),
        function = 0xFF8250DF.toInt(),
        number = 0xFF0550AE.toInt(),
    )
    private val theme = EditorTheme(colors)

    private fun scopes(vararg names: String): EditorScopeStack =
        names.fold(EditorScopeStack.EMPTY) { stack, name -> stack.push(listOf(name)) }

    private fun style(vararg names: String): EditorStyle = theme.styleFor(scopes(*names))

    @Test
    fun `五种令牌色各归各的规则`() {
        assertEquals(EditorStyle(colors.keyword), style("source.kotlin", "keyword.control.flow.kotlin"))
        assertEquals(EditorStyle(colors.keyword), style("source.c", "storage.type.c"))
        assertEquals(EditorStyle(colors.keyword), style("source.c", "punctuation.definition.keyword.c"))
        assertEquals(EditorStyle(colors.string), style("source.c", "string.quoted.double.c"))
        assertEquals(EditorStyle(colors.string), style("source.c", "constant.character.escape.c"))
        assertEquals(EditorStyle(colors.string), style("source.c", "punctuation.definition.string.begin.c"))
        assertEquals(EditorStyle(colors.comment, italic = true), style("source.c", "comment.line.double-slash.c"))
        assertEquals(EditorStyle(colors.comment, italic = true), style("source.c", "punctuation.definition.comment.c"))
        assertEquals(EditorStyle(colors.number), style("source.c", "constant.numeric.decimal.c"))
        assertEquals(EditorStyle(colors.number), style("source.c", "constant.language.c"))
        assertEquals(EditorStyle(colors.number), style("source.c", "constant.other.placeholder.c"))
        assertEquals(EditorStyle(colors.number), style("source.yaml", "entity.name.tag.yaml"))
        assertEquals(EditorStyle(colors.function), style("source.rust", "entity.name.function.rust"))
        assertEquals(EditorStyle(colors.function), style("source.js", "support.function.js"))
        assertEquals(EditorStyle(colors.function), style("source.js", "meta.function-call.js"))
        assertEquals(EditorStyle(colors.function), style("source.js", "variable.function.js"))
        assertEquals(EditorStyle(colors.function), style("source.java", "entity.name.type.java"))
        assertEquals(EditorStyle(colors.function), style("source.c", "support.type.posix-reserved.c"))
        assertEquals(EditorStyle(colors.function), style("source.c", "support.class.c"))
        assertEquals(EditorStyle(colors.function), style("source.java", "entity.name.class.java"))
        assertEquals(EditorStyle(colors.function), style("text.html.basic", "entity.other.attribute-name.html"))
        assertEquals(EditorStyle(colors.function), style("source.js", "variable.parameter.function-call.js"))
    }

    @Test
    fun `Markdown 的标记各有颜色`() {
        // 609 给 Markdown 补的七条：标题蓝色加粗、列表符号关键字色、引用与分隔线注释色、
        // 行内代码与围栏块字符串色、链接蓝色；加粗 / 斜体只换字形、不换颜色
        assertEquals(EditorStyle(colors.number, bold = true), style("text.html.markdown", "markup.heading.markdown"))
        assertEquals(EditorStyle(colors.number, bold = true), style("text.html.markdown", "punctuation.definition.heading.markdown"))
        assertEquals(EditorStyle(colors.keyword), style("text.html.markdown", "markup.list.markdown"))
        assertEquals(EditorStyle(colors.keyword), style("text.html.markdown", "punctuation.definition.list.begin.markdown"))
        assertEquals(EditorStyle(colors.comment), style("text.html.markdown", "markup.quote.markdown"))
        assertEquals(EditorStyle(colors.comment), style("text.html.markdown", "punctuation.definition.quote.begin.markdown"))
        assertEquals(EditorStyle(colors.comment), style("text.html.markdown", "meta.separator.markdown"))
        assertEquals(EditorStyle(colors.comment), style("text.html.markdown", "markup.strikethrough.markdown"))
        assertEquals(EditorStyle(colors.string), style("text.html.markdown", "markup.inline.raw.string.markdown"))
        assertEquals(EditorStyle(colors.string), style("text.html.markdown", "markup.raw.block.markdown"))
        assertEquals(EditorStyle(colors.string), style("text.html.markdown", "markup.fenced_code.block.markdown"))
        assertEquals(EditorStyle(colors.number), style("text.html.markdown", "markup.underline.link.markdown"))
        assertEquals(EditorStyle(null, bold = true), style("text.html.markdown", "markup.bold.markdown"))
        assertEquals(EditorStyle(null, bold = true), style("text.html.markdown", "punctuation.definition.bold.markdown"))
        assertEquals(EditorStyle(null, italic = true), style("text.html.markdown", "markup.italic.markdown"))
        assertEquals(EditorStyle(null, italic = true), style("text.html.markdown", "punctuation.definition.italic.markdown"))
    }

    @Test
    fun `前缀按点分段匹配`() {
        assertEquals(EditorStyle(colors.keyword), style("keyword"))
        assertEquals(EditorStyle(colors.keyword), style("keyword.operator.new"))
        // 不是按字符串开头算的：`commentary` 不是 `comment`，`stringx` 不是 `string`
        assertTrue(style("commentary.line.x").isPlain)
        assertTrue(style("stringx.quoted.x").isPlain)
        assertTrue(style("keywords.control.x").isPlain)
    }

    @Test
    fun `越具体越优先`() {
        // `string.other.link`（三段）压过 `string`（一段）：链接标题跟着链接走，不跟着字符串走
        assertEquals(EditorStyle(colors.number), style("text.html.markdown", "string.other.link.title.markdown"))
        // 同样式里更具体的那个也在：`punctuation.definition.comment` 与 `comment` 同色同字形
        assertEquals(EditorStyle(colors.comment, italic = true), style("punctuation.definition.comment.begin.c"))
        assertEquals(EditorStyle(colors.comment, italic = true), style("comment.block.documentation.cs"))
    }

    @Test
    fun `最里层有规则命中的作用域说了算`() {
        // 块注释里的字符串按字符串上色，不按注释上色
        assertEquals(EditorStyle(colors.string), style("source.c", "comment.block.c", "string.quoted.double.c"))
        assertEquals(EditorStyle(colors.string), style("source.c", "string.quoted.double.c", "punctuation.definition.string.begin.c"))
        // 里层没有规则命中的，用外层
        assertEquals(EditorStyle(colors.comment, italic = true), style("source.c", "comment.block.c", "meta.block.c"))
        assertEquals(EditorStyle(colors.function), style("source.cs", "meta.method.cs", "entity.name.function.cs"))
        // 同一层里一次压上去好几个名字：后写的（更里层的）先问
        val pushed = scopes("source.c").push(listOf("string.quoted.c", "keyword.control.c"))
        assertEquals(EditorStyle(colors.keyword), theme.styleFor(pushed))
    }

    @Test
    fun `没有规则命中就按正文画`() {
        assertTrue(style("source.c").isPlain)
        assertTrue(style("source.c", "meta.class.c", "entity.name.scope-resolution.c").isPlain)
        assertTrue(style("source.c", "punctuation.section.block.begin.c").isPlain)
        assertNull(style("source.c").color)
    }

    @Test
    fun `明暗两套只是换一组颜色`() {
        val dark = EditorTheme(
            EditorHighlightColors(
                keyword = 0xFFFF7B72.toInt(),
                string = 0xFFA5D6FF.toInt(),
                comment = 0xFF8B949E.toInt(),
                function = 0xFFD2A8FF.toInt(),
                number = 0xFF79C0FF.toInt(),
            ),
        )
        assertEquals(0xFFFF7B72.toInt(), dark.styleFor(scopes("source.c", "keyword.control.c")).color)
        assertEquals(0xFFA5D6FF.toInt(), dark.styleFor(scopes("source.c", "string.quoted.c")).color)
        assertEquals(0xFF8B949E.toInt(), dark.styleFor(scopes("source.c", "comment.line.c")).color)
        assertEquals(0xFFD2A8FF.toInt(), dark.styleFor(scopes("source.c", "entity.name.function.c")).color)
        assertEquals(0xFF79C0FF.toInt(), dark.styleFor(scopes("source.c", "constant.numeric.c")).color)
        // 加粗 / 斜体不换颜色：深色下也还是 null（跟正文走）
        assertNull(dark.styleFor(scopes("text.html.markdown", "markup.bold.markdown")).color)
        assertTrue(dark.styleFor(scopes("text.html.markdown", "markup.bold.markdown")).bold)
    }

    @Test
    fun `命中的选择器与样式是同一条规矩`() {
        // 实时预览（805）靠它认「围栏块里的代码只蹭到了外层 Markdown 的规则」
        assertEquals("keyword", theme.matchedSelector(scopes("source.c", "keyword.control.c")))
        assertEquals("string.other.link", theme.matchedSelector(scopes("text.html.markdown", "string.other.link.title.markdown")))
        assertEquals("markup.fenced_code", theme.matchedSelector(scopes("text.html.markdown", "markup.fenced_code.block.markdown")))
        assertEquals("comment", theme.matchedSelector(scopes("text.html.markdown", "comment.frontmatter")))
        // 里层没有规则命中的用外层；整摞都没有规则命中是 null
        assertEquals("comment", theme.matchedSelector(scopes("source.c", "comment.block.c", "meta.block.c")))
        assertNull(theme.matchedSelector(scopes("source.c", "meta.class.c")))
        assertNull(theme.matchedSelector(scopes("text.html.markdown", "markup.table.markdown")))
    }

    @Test
    fun `相邻同样式的 token 并成一段`() {
        fun token(start: Int, end: Int, vararg names: String) = EditorToken(start, end, scopes(*names))
        val tokens = listOf(
            token(0, 2, "source.c", "keyword.control.c"),
            token(2, 3, "source.c"),
            token(3, 6, "source.c", "keyword.operator.c"),
            token(6, 10, "source.c", "string.quoted.c"),
            token(10, 10, "source.c", "keyword.control.c"),
            token(10, 12, "source.c", "keyword.other.c"),
            token(12, 14, "source.c", "comment.line.c"),
            token(14, 16, "source.c", "keyword.control.c"),
        )
        val ranges = theme.styledRanges(tokens, base = 100)
        assertEquals(
            listOf(
                100 to 102,
                103 to 106,
                106 to 110,
                110 to 112,
                112 to 114,
                114 to 116,
            ),
            ranges.map { it.start to it.end },
        )
        assertEquals(colors.keyword, ranges[0].style.color)
        assertEquals(colors.string, ranges[2].style.color)
        assertTrue(ranges[4].style.italic)
        // 空 token 不产出；被正文原样的 token 隔开的两段关键字不并（103 起的那一段没有并进 100–102）
        assertEquals(colors.keyword, ranges[5].style.color)
    }
}
