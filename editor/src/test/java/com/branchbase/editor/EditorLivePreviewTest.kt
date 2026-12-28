package com.branchbase.editor

import java.io.File
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Markdown 实时预览的钉子（versionCode 805）。
 *
 * 拿仓库里的真语法分词，再查「哪一段挂什么样式」。写错不会编译失败、只会「标记没收起来」或「正文被吞掉」，
 * 所以按字面量钉住每一类标记的偏移与样式。
 *
 * JVM 上用 `UNICODE_CASE` 模拟 ICU 的大小写折叠（与正则层的测试同一口径）。
 */
class EditorLivePreviewTest {

    private val engine = JavaUtilRegexEngine(Pattern.UNICODE_CASE)

    private val syntax = EditorSyntaxRegistry.fromSources(
        readSyntaxSources(EditorLanguage.MARKDOWN) { File("src/main/assets/${it.assetPath}").readText() },
        engine,
    ).get(EditorLanguage.MARKDOWN.scopeName)!!

    private val colors = EditorHighlightColors(
        keyword = 0xFFCF222E.toInt(),
        string = 0xFF0A3069.toInt(),
        comment = 0xFF6A737D.toInt(),
        function = 0xFF8250DF.toInt(),
        number = 0xFF0550AE.toInt(),
    )
    private val theme = EditorTheme(colors)

    /** 顺序分词几行（行与行之间的状态接着传）。 */
    private fun tokenize(vararg lines: String): List<List<EditorToken>> {
        val tokenizer = EditorTokenizer(syntax)
        var state: EditorStateStack? = null
        return lines.map { line ->
            val result = tokenizer.tokenize(line, state)
            state = result.state
            result.tokens
        }
    }

    /** 一行的样式段，写成「起-止 样式」。 */
    private fun ranges(line: String, tokens: List<EditorToken>, reveal: Boolean = false, base: Int = 0): List<String> =
        EditorLivePreview.ranges(line, base, tokens, reveal, theme).map { "${it.start}-${it.end} ${label(it.style)}" }

    private fun label(style: EditorLiveStyle): String {
        val marker = when (style.marker) {
            EditorLiveMarker.HIDDEN -> return "hidden"
            EditorLiveMarker.BULLET -> return "bullet"
            EditorLiveMarker.QUOTE -> return "quote"
            EditorLiveMarker.IMAGE -> return "image(${style.label})"
            EditorLiveMarker.NONE -> ""
        }
        val parts = ArrayList<String>()
        when (style.color) {
            null -> Unit
            colors.number -> parts += "blue"
            colors.comment -> parts += "muted"
            colors.keyword -> parts += "keyword"
            colors.string -> parts += "string"
            colors.function -> parts += "function"
            else -> parts += "color"
        }
        if (style.bold) parts += "bold"
        if (style.italic) parts += "italic"
        if (style.strike) parts += "strike"
        if (style.underline) parts += "underline"
        if (style.monospace) parts += "mono"
        if (style.sizeScale != 1f) parts += "x${style.sizeScale}"
        if (style.codeBackground) parts += "bg"
        return if (parts.isEmpty()) marker.ifEmpty { "plain" } else parts.joinToString("+")
    }

    private fun decoration(tokens: List<EditorToken>, reveal: Boolean = false): String? =
        EditorLivePreview.decoration(tokens, reveal)?.let { "${it.kind}@${it.marker}" }

    // ───────────────────── 标题 ─────────────────────

    @Test
    fun `标题：标记与后面的空白收起来，正文加粗放大`() {
        val lines = tokenize("# H1 title", "## 标题二", "### H3 ###", "#### H4", "##### H5", "###### H6")
        assertEquals(listOf("0-2 hidden", "2-10 bold+x1.6"), ranges("# H1 title", lines[0]))
        assertEquals(listOf("0-3 hidden", "3-6 bold+x1.4"), ranges("## 标题二", lines[1]))
        // 收尾的 `###` 也收；它前面那个空格是正文里的空白，不收
        assertEquals(listOf("0-4 hidden", "4-6 bold+x1.2", "6-10 hidden"), ranges("### H3 ###", lines[2]))
        assertEquals(listOf("0-5 hidden", "5-7 bold+x1.1"), ranges("#### H4", lines[3]))
        assertEquals(listOf("0-6 hidden", "6-8 bold"), ranges("##### H5", lines[4]))
        assertEquals(listOf("0-7 hidden", "7-9 bold"), ranges("###### H6", lines[5]))
    }

    @Test
    fun `偏移按整篇正文算`() {
        val tokens = tokenize("# H1")[0]
        val text = " ".repeat(100) + "# H1"
        assertEquals(listOf("100-102 hidden", "102-104 bold+x1.6"), ranges(text, tokens, base = 100))
    }

    // ───────────────────── 行内格式 ─────────────────────

    @Test
    fun `行内格式：标记收起来，正文换字形`() {
        val line = "para **bold** *it* ~~del~~ `code` end"
        assertEquals(
            listOf(
                "5-7 hidden", "7-11 bold", "11-13 hidden",
                "14-15 hidden", "15-17 italic", "17-18 hidden",
                "19-21 hidden", "21-24 strike", "24-26 hidden",
                "27-28 hidden", "28-32 mono+bg", "32-33 hidden",
            ),
            ranges(line, tokenize(line)[0]),
        )
    }

    @Test
    fun `标记挨着标记时各自成段，不相邻的不并`() {
        // 收尾的 `**` 与下一个开头的 `*` 之间隔着一个空格：两段各自收起
        assertEquals(listOf("0-2 hidden", "2-3 bold", "3-5 hidden", "6-7 hidden", "7-8 italic", "8-9 hidden"), ranges("**a** *b*", tokenize("**a** *b*")[0]))
        // 紧挨着的收尾与开头并成一段
        assertEquals(
            listOf("0-1 hidden", "1-2 blue+underline", "2-7 hidden", "7-9 blue+underline", "9-14 hidden"),
            ranges("[t](u)[t2](u2)", tokenize("[t](u)[t2](u2)")[0]),
        )
    }

    // ───────────────────── 围栏代码块 ─────────────────────

    @Test
    fun `围栏代码块：围栏行整行收起，代码按主题上色`() {
        val lines = tokenize("```js", "const x = 1; foo(bar)", "```")
        assertEquals(listOf("0-5 hidden"), ranges("```js", lines[0]))
        assertEquals(
            listOf(
                "0-5 keyword+mono", "5-8 mono", "8-9 keyword+mono", "9-10 mono",
                "10-11 blue+mono", "11-13 mono", "13-16 function+mono", "16-21 mono",
            ),
            ranges("const x = 1; foo(bar)", lines[1]),
        )
        assertEquals(listOf("0-3 hidden"), ranges("```", lines[2]))
        lines.forEach { assertEquals("CODE_BLOCK@0", decoration(it)) }
    }

    @Test
    fun `围栏代码块：没标签的块、波浪线围栏、代码里的注释`() {
        val wave = tokenize("~~~", "plain", "~~~")
        assertEquals(listOf("0-3 hidden"), ranges("~~~", wave[0]))
        assertEquals(listOf("0-5 mono"), ranges("plain", wave[1]))
        assertEquals(listOf("0-3 hidden"), ranges("~~~", wave[2]))
        // 带标签的围栏块：注释跟着主题走（注释色 + 斜体）
        val comment = tokenize("```js", "// c", "```")
        assertEquals(listOf("0-4 muted+italic+mono"), ranges("// c", comment[1]))
    }

    @Test
    fun `围栏代码块：只蹭到围栏块自己的规则的代码按正文画`() {
        // 没有标签的围栏块：整行只有围栏块的作用域，没有嵌别的语种
        val line = "plain fence content"
        assertEquals(listOf("0-19 mono"), ranges(line, tokenize("```", line, "```")[1]))
        // 嵌了 JavaScript 但这一段没命中任何规则：按正文画，不跟着围栏块的字符串色走
        val plain = "x"
        assertEquals(listOf("0-1 mono"), ranges(plain, tokenize("```js", plain, "```")[1]))
    }

    @Test
    fun `围栏代码块的底色在光标行上也照铺`() {
        val lines = tokenize("```js", "const x = 1", "```")
        lines.forEach { assertEquals("CODE_BLOCK@0", decoration(it, reveal = true)) }
        // 光标在围栏行上：标记露出来，不再收起
        assertEquals(listOf("0-5 mono"), ranges("```js", lines[0], reveal = true))
    }

    // ───────────────────── 引用 ─────────────────────

    @Test
    fun `引用：第一个标记留出竖线的位置，其余收起`() {
        val one = tokenize("> quote text")[0]
        // 竖线画在第一个标记让出的位置里；引用里的正文变淡
        assertEquals(listOf("0-1 quote", "1-12 muted"), ranges("> quote text", one))
        assertEquals("QUOTE@0", decoration(one))
        val nested = tokenize("> > nested")[0]
        assertEquals(listOf("0-1 quote", "1-2 muted", "2-3 hidden", "3-10 muted"), ranges("> > nested", nested))
        assertEquals("QUOTE@0", decoration(nested))
    }

    // ───────────────────── 列表 ─────────────────────

    @Test
    fun `列表：无序画成圆点，有序照常`() {
        assertEquals(listOf("0-1 bullet"), ranges("- item one", tokenize("- item one")[0]))
        assertEquals(listOf("0-1 bullet"), ranges("* star", tokenize("* star")[0]))
        assertEquals(listOf("2-3 bullet"), ranges("  - sub", tokenize("  - sub")[0]))
        assertEquals(emptyList<String>(), ranges("1. first", tokenize("1. first")[0]))
    }

    @Test
    fun `任务清单的勾选框是源码`() {
        // `[ ]` 语法认不出引用（引用名是空的），本来就是源码
        assertEquals(listOf("0-1 bullet"), ranges("- [ ] todo", tokenize("- [ ] todo")[0]))
        // `[x]` 会被认成引用式链接：认出来不收，按源码显示（与「代码」视图同一套颜色：
        // 方括号跟着列表项走关键字色，`x` 是链接色）
        val done = "- [x] done"
        assertEquals(listOf("0-1 bullet", "2-3 keyword", "3-4 blue", "4-5 keyword"), ranges(done, tokenize(done)[0]))
        val upper = "- [X] done"
        assertEquals(listOf("0-1 bullet", "2-3 keyword", "3-4 blue", "4-5 keyword"), ranges(upper, tokenize(upper)[0]))
        // 列表里真正的引用式链接照常收起
        val reference = "- [ref] text"
        assertEquals(listOf("0-1 bullet", "2-3 hidden", "3-6 blue+underline", "6-7 hidden"), ranges(reference, tokenize(reference)[0]))
        val full = "- see [docs][ref] here"
        assertEquals(listOf("0-1 bullet", "6-7 hidden", "7-11 blue+underline", "11-17 hidden"), ranges(full, tokenize(full)[0]))
    }

    // ───────────────────── 链接、图片、引用定义 ─────────────────────

    @Test
    fun `行内链接：只留标题文字`() {
        val simple = "[text](http://u.rl)"
        assertEquals(listOf("0-1 hidden", "1-5 blue+underline", "5-19 hidden"), ranges(simple, tokenize(simple)[0]))
        val angle = "[t2](<http://a.b>)"
        assertEquals(listOf("0-1 hidden", "1-3 blue+underline", "3-18 hidden"), ranges(angle, tokenize(angle)[0]))
        val titled = "[t3](http://x \"Title\")"
        assertEquals(listOf("0-1 hidden", "1-3 blue+underline", "3-22 hidden"), ranges(titled, tokenize(titled)[0]))
    }

    @Test
    fun `自动链接与引用式链接：网址留下，括号收起`() {
        val auto = "<https://auto.link>"
        assertEquals(listOf("1-18 blue+underline"), ranges(auto, tokenize(auto)[0]))
        // 邮箱链接要前面有正文才认得出来（单独一行 `<mail@x.y>` 语法不当它是链接）：按语法给的来
        val mail = "and <mail@x.y>"
        assertEquals(listOf("5-13 blue+underline"), ranges(mail, tokenize(mail)[0]))
        val reference = "[text][ref]"
        assertEquals(listOf("0-1 hidden", "1-5 blue+underline", "5-11 hidden"), ranges(reference, tokenize(reference)[0]))
        val shortcut = "[shortcut]"
        assertEquals(listOf("0-1 hidden", "1-9 blue+underline", "9-10 hidden"), ranges(shortcut, tokenize(shortcut)[0]))
    }

    @Test
    fun `图片整段收成占位，引用定义按源码显示`() {
        // 813：图片收成一枚占位小牌（替代文字在标签里），不再把网址摊在正文里
        val images = "![alt](img.png) and ![alt2][ref]"
        assertEquals(listOf("0-15 image(alt)", "20-32 image(alt2)"), ranges(images, tokenize(images)[0]))
        // 没有替代文字：小牌上只有图标
        val empty = "![](u)"
        assertEquals(listOf("0-6 image()"), ranges(empty, tokenize(empty)[0]))
        // 链接里包着图片（README 的徽章）：外层链接的括号与网址照常收起，只剩占位
        val badge = "[![Release](https://img.shields.io/x)](https://github.com/z)"
        assertEquals(listOf("0-1 hidden", "1-37 image(Release)", "37-60 hidden"), ranges(badge, tokenize(badge)[0]))
        // 光标所在的行露出源码：与「代码」视图同一套颜色（图片的说明与网址是链接色，其余是正文）
        assertEquals(listOf("2-5 blue", "7-14 blue", "22-26 blue", "28-31 blue"), ranges(images, tokenize(images)[0], reveal = true))
        val definition = "[name]: http://def.url \"Title\""
        assertEquals(
            listOf("1-5 blue", "8-22 blue", "23-24 string", "24-29 blue", "29-30 string"),
            ranges(definition, tokenize(definition)[0]),
        )
        assertNull(decoration(tokenize(images)[0]))
    }

    // ───────────────────── 分隔线、表格、其它 ─────────────────────

    @Test
    fun `分隔线：正文收起，画一条横线`() {
        val lines = tokenize("", "---")
        assertEquals(listOf("0-3 hidden"), ranges("---", lines[1]))
        assertEquals("RULE@0", decoration(lines[1]))
        assertNull("露出源码时不画横线", decoration(lines[1], reveal = true))
    }

    @Test
    fun `文件开头的横线是 frontmatter 的界标，不是分隔线`() {
        // 语法把文件第一行的 `---` 当成 frontmatter 的界标（不认成分隔线）：照常显示、不画横线。
        // 界标之间的正文按 YAML 着色，但仍是源码显示（822 之前整块认不出来，正文没有颜色）
        val lines = tokenize("---", "title: x", "---")
        assertEquals(emptyList<String>(), ranges("---", lines[0]))
        assertNull(decoration(lines[0]))
        assertEquals(listOf("0-5 blue+mono", "5-7 mono", "7-8 string+mono"), ranges("title: x", lines[1]))
        assertNull(decoration(lines[1]))
        assertEquals(emptyList<String>(), ranges("---", lines[2]))
        assertNull("收尾的界标也不画横线", decoration(lines[2]))
    }

    @Test
    fun `这一版按源码显示的：缩进代码、HTML、公式、Setext`() {
        val indented = "    indented code"
        assertEquals(listOf("0-17 mono"), ranges(indented, tokenize(indented)[0]))
        val html = "<div>html</div>"
        assertEquals(emptyList<String>(), ranges(html, tokenize(html)[0]))
        val math = "\$x^2\$ math"
        assertEquals(emptyList<String>(), ranges(math, tokenize(math)[0]))
        val setext = tokenize("Setext", "======")
        assertEquals(emptyList<String>(), ranges("Setext", setext[0]))
        assertEquals(emptyList<String>(), ranges("======", setext[1]))
    }

    // ───────────────────── 表格（versionCode 814） ─────────────────────

    /** 几行连成的正文、每行的 token、每行的行首。 */
    private fun document(vararg lines: String): Triple<String, List<List<EditorToken>>, List<Int>> {
        val all = tokenize(*lines)
        val starts = ArrayList<Int>(lines.size)
        var offset = 0
        for (line in lines) {
            starts.add(offset)
            offset += line.length + 1
        }
        return Triple(lines.joinToString("\n"), all, starts)
    }

    private fun block(doc: Triple<String, List<List<EditorToken>>, List<Int>>, line: Int): EditorLiveTableBlock? =
        EditorLivePreview.tableBlock(doc.first, line, { doc.second.getOrNull(it) }, { doc.third[it] }, doc.third.size)

    private fun cells(row: EditorLiveTableRow): List<String> = row.cells.map { it.text }

    private fun spans(row: EditorLiveTableRow): List<Pair<Int, Int>> = row.cells.map { it.spanStart to it.spanEnd }

    @Test
    fun `列表标记：有序与无序都认得出来，位置是行内偏移（820）`() {
        // 语法文件里标记只含符号本身，后面的空格是正文
        assertEquals(EditorLiveListMarker(0, 1, true), EditorLivePreview.listMarker(tokenize("- item")[0]))
        assertEquals(EditorLiveListMarker(0, 2, false), EditorLivePreview.listMarker(tokenize("1. item")[0]))
        assertEquals(EditorLiveListMarker(2, 3, true), EditorLivePreview.listMarker(tokenize("  - item")[0]))
        assertNull("普通段落没有列表标记", EditorLivePreview.listMarker(tokenize("plain text")[0]))
    }

    @Test
    fun `表格行：按竖线拆格子，格子连同两侧竖线盖满整行`() {
        val doc = document("| a | b |", "text", "| a |  | b |", "| a |")
        val (text, tokens, starts) = doc
        assertTrue(EditorLivePreview.isTableLine(tokens[0]))
        assertFalse(EditorLivePreview.isTableLine(tokens[1]))
        assertNull(EditorLivePreview.tableRow(text, starts[1], tokens[1]))

        val row = EditorLivePreview.tableRow(text, starts[0], tokens[0])!!
        assertEquals(EditorLiveTableRole.BODY, row.role)
        assertEquals(listOf("a", "b"), cells(row))
        assertEquals(listOf(0 to 4, 4 to 9), spans(row))
        assertEquals(0, row.start)
        assertEquals(9, row.end)

        // 中间的空格子留着（它有竖线），行首行尾竖线外侧的空白不算格子
        val middle = EditorLivePreview.tableRow(text, starts[2], tokens[2])!!
        assertEquals(listOf("a", "", "b"), cells(middle))
        assertEquals(starts[2], middle.start)
        assertEquals(starts[2] + "| a |  | b |".length, middle.end)
        assertEquals(middle.start, middle.cells.first().spanStart)
        assertEquals(middle.end, middle.cells.last().spanEnd)

        val single = EditorLivePreview.tableRow(text, starts[3], tokens[3])!!
        assertEquals(listOf("a"), cells(single))

        // 表格行走的是另一条路：按段取样式这条路对表格行仍不产出
        assertEquals(emptyList<String>(), ranges("| a | b |", tokens[0]))
        assertNull(decoration(tokens[0]))
    }

    @Test
    fun `整张表：上下连续的表格行，分隔行上面那行是表头`() {
        val doc = document("text", "| a | b |", "| :- | :-: |", "| 1 | 2 |", "", "| x | y |")
        val table = block(doc, 2)!!
        assertEquals(1, table.firstLine)
        assertEquals(3, table.rows.size)
        assertEquals(
            listOf(EditorLiveTableRole.HEADER, EditorLiveTableRole.DELIMITER, EditorLiveTableRole.BODY),
            table.rows.map { it.role },
        )
        assertEquals(3, table.tokens.size)
        // 从表里哪一行进去，拿到的都是同一张表
        assertEquals(1, block(doc, 1)!!.firstLine)
        assertEquals(1, block(doc, 3)!!.firstLine)
        // 空行断开；空行下面那张是新的一表
        assertEquals(5, block(doc, 5)!!.firstLine)
        assertEquals(1, block(doc, 5)!!.rows.size)
        // 不是表格行、越界的行没有表
        assertNull(block(doc, 0))
        assertNull(block(doc, 4))
        assertNull(block(doc, 9))

        // 对齐取分隔行里的冒号
        val aligned = document("| a | b | c | d |", "| :- | :-: | -: | --- |")
        val delimiter = block(aligned, 0)!!.rows[1]
        assertEquals(listOf(":-", ":-:", "-:", "---"), cells(delimiter))
        assertEquals(
            listOf(EditorLiveTableAlign.LEFT, EditorLiveTableAlign.CENTER, EditorLiveTableAlign.RIGHT, EditorLiveTableAlign.LEFT),
            delimiter.cells.map { EditorLivePreview.tableAlign(it.text) },
        )

        // 分隔行在第一行：没有表头
        val headless = block(document("| --- |", "| 1 |"), 1)!!
        assertEquals(listOf(EditorLiveTableRole.DELIMITER, EditorLiveTableRole.BODY), headless.rows.map { it.role })
    }

    @Test
    fun `还没分词的行不往远处扫`() {
        val doc = document("| a |", "| b |", "| c |")
        val (_, tokens, starts) = doc
        val text = doc.first
        // 第 2 行还没分词：只认得第 0、1 行
        val partial = EditorLivePreview.tableBlock(text, 0, { if (it == 2) null else tokens.getOrNull(it) }, { starts[it] }, 3)!!
        assertEquals(0, partial.firstLine)
        assertEquals(2, partial.rows.size)
        // 起点就在没分词的那一行：没有表
        assertNull(EditorLivePreview.tableBlock(text, 2, { if (it == 2) null else tokens.getOrNull(it) }, { starts[it] }, 3))
    }

    @Test
    fun `正文刚改、分词还没跟上：token 伸到正文外面，这一行按源码显示`() {
        val doc = document("| a | b |", "| c | d |")
        val (text, tokens, starts) = doc
        // 正文删掉了一截，第二行的 token 还停在旧位置
        val shorter = "| a | b |\n| c"
        assertNull(EditorLivePreview.tableRow(shorter, starts[1], tokens[1]))
        assertNull(EditorLivePreview.tableBlock(shorter, 1, { tokens.getOrNull(it) }, { starts[it] }, 2))
        // 第一行没被删，仍是表格行
        assertEquals(listOf("a", "b"), cells(EditorLivePreview.tableRow(shorter, starts[0], tokens[0])!!))
    }

    @Test
    fun `格子里显示的文字：链接只留标题，标记不显示，转义的竖线还原`() {
        val line = "| [t](http://x) | **b** | a\\|b |"
        val doc = document(line)
        val row = EditorLivePreview.tableRow(doc.first, 0, doc.second[0])!!
        assertEquals(listOf("t", "b", "a|b"), cells(row))
        assertEquals(3, row.cells.size)
    }

    // ───────────────────── 露出源码 ─────────────────────

    @Test
    fun `露出源码：标记照常显示，不收`() {
        val heading = "# H1 title"
        assertEquals(listOf("0-10 bold+x1.6"), ranges(heading, tokenize(heading)[0], reveal = true))
        val bold = "**bold**"
        assertEquals(listOf("0-8 bold"), ranges(bold, tokenize(bold)[0], reveal = true))
        val list = "- item"
        assertEquals(emptyList<String>(), ranges(list, tokenize(list)[0], reveal = true))
        val quote = "> quote"
        assertEquals(listOf("0-7 muted"), ranges(quote, tokenize(quote)[0], reveal = true))
        assertNull(decoration(tokenize(quote)[0], reveal = true))
        val link = "[text](http://u.rl)"
        assertEquals(listOf("1-5 blue+underline"), ranges(link, tokenize(link)[0], reveal = true))
        val code = "`code`"
        assertEquals(listOf("0-6 mono+bg"), ranges(code, tokenize(code)[0], reveal = true))
    }

    // ───────────────────── 边界 ─────────────────────

    @Test
    fun `空行与越界的行不产出`() {
        assertEquals(emptyList<String>(), ranges("", tokenize("")[0]))
        val tokens = tokenize("# H1")[0]
        assertEquals("正文比 token 短（排版比正文旧）", emptyList<String>(), ranges("#", tokens))
        assertTrue(EditorLivePreview.ranges("# H1", -1, tokens, false, theme).isEmpty())
    }

    @Test
    fun `每一段都在这一行之内、首尾相接不重叠`() {
        val document = listOf(
            "# 标题",
            "正文 **加粗** 与 `代码` 还有 [链接](http://u.rl)。",
            "- [x] 待办",
            "> 引用",
            "```js",
            "const x = 1",
            "```",
            "",
            "---",
        )
        val tokens = tokenize(*document.toTypedArray())
        var base = 0
        document.forEachIndexed { index, line ->
            val ranges = EditorLivePreview.ranges(document.joinToString("\n"), base, tokens[index], false, theme)
            var previousEnd = base
            for (range in ranges) {
                assertTrue("段与段不重叠", range.start >= previousEnd)
                assertTrue("段不出这一行", range.end <= base + line.length)
                assertTrue("段不空", range.end > range.start)
                previousEnd = range.end
            }
            base += line.length + 1
        }
    }
}
