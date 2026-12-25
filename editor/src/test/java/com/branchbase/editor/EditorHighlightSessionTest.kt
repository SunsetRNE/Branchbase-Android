package com.branchbase.editor

import java.io.File
import java.util.Random
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮会话的钉子（versionCode 773）：行索引、状态缓存、改动后重算到收敛、时间预算。
 *
 * 基准是「拿分词器从头逐行算一遍」。会话是增量算的，两条路只要有一处不一致，
 * 真机上就是「颜色停在错的地方」或「某一段突然没颜色」—— 编译不报、只有肉眼能看出来，所以拿小语法逐条钉。
 */
class EditorHighlightSessionTest {

    private val syntax: EditorSyntax = EditorSyntaxRegistry
        .fromSources(listOf(MINI_GRAMMAR), JavaUtilRegexEngine(Pattern.UNICODE_CASE))
        .get("source.mini")!!

    private val theme = EditorTheme(
        EditorHighlightColors(
            keyword = 0xFFCF222E.toInt(),
            string = 0xFF0A3069.toInt(),
            comment = 0xFF6A737D.toInt(),
            function = 0xFF8250DF.toInt(),
            number = 0xFF0550AE.toInt(),
        ),
    )

    private fun session(text: CharSequence): EditorHighlightSession =
        EditorHighlightSession(syntax, theme).also { it.reset(text) }

    /** 改动：[text] 的 [start] 起删掉 [removed] 个字符、插入 [inserted]，并把这件事告诉会话。 */
    private fun edit(text: StringBuilder, session: EditorHighlightSession, start: Int, removed: Int, inserted: String) {
        val removedText = text.substring(start, start + removed)
        text.replace(start, start + removed, inserted)
        session.onTextChanged(
            text, start, removed, inserted.length,
            removedText.count { it == '\n' }, inserted.count { it == '\n' },
        )
    }

    /** 会话算出来的某几行，摊成 `起-止 颜色 粗 斜` 的清单。 */
    private fun render(session: EditorHighlightSession, window: EditorHighlightWindow): List<String> {
        val ready = window.ready ?: return emptyList()
        val out = ArrayList<String>()
        for (line in ready) {
            val tokens = window.tokensOf(line) ?: continue
            for (range in session.theme.styledRanges(tokens, window.startOf(line))) {
                out += "${range.start}-${range.end} ${range.style.color} ${range.style.bold} ${range.style.italic}"
            }
        }
        return out
    }

    /** 基准：分词器从头逐行算，不经过会话。 */
    private fun reference(text: String): List<String> {
        val tokenizer = EditorTokenizer(syntax)
        val out = ArrayList<String>()
        var state: EditorStateStack? = null
        var base = 0
        for (line in text.split('\n')) {
            val result = tokenizer.tokenize(line, state)
            state = result.state
            for (range in theme.styledRanges(result.tokens, base)) {
                out += "${range.start}-${range.end} ${range.style.color} ${range.style.bold} ${range.style.italic}"
            }
            base += line.length + 1
        }
        return out
    }

    private fun all(session: EditorHighlightSession): EditorHighlightWindow =
        session.highlight(0, Int.MAX_VALUE / 2, Long.MAX_VALUE)

    private val KEYWORD = "keyword"
    private val STRING = "string"
    private val COMMENT = "comment"
    private val NUMBER = "number"

    private fun colorName(color: Int?): String = when (color) {
        0xFFCF222E.toInt() -> KEYWORD
        0xFF0A3069.toInt() -> STRING
        0xFF6A737D.toInt() -> COMMENT
        0xFF0550AE.toInt() -> NUMBER
        null -> "正文"
        else -> "别的"
    }

    private fun styles(session: EditorHighlightSession, window: EditorHighlightWindow): List<String> =
        render(session, window).map { colorName(it.substringAfter(' ').substringBefore(' ').toLongOrNull()?.toInt()) }

    @Test
    fun `整篇算一遍与逐行分词一致`() {
        val text = "fun main() {\n    val n = 42\n    println(\"hi ${'$'}n\") // 注释\n}\n/* 块注释\n   第二行\n   42 结束 */\nfun again() = 7\n"
        val session = session(text)
        val window = all(session)
        assertTrue(window.complete)
        assertEquals(0..8, window.ready)
        assertEquals(reference(text), render(session, window))
        // 五种颜色都出过：fun 是关键字、"hi $n" 是字符串、// 与块注释是注释（斜体）、42 与 7 是数字
        val styles = styles(session, window)
        for (name in listOf(KEYWORD, STRING, COMMENT, NUMBER)) assertTrue("缺 $name：$styles", name in styles)
        assertTrue(render(session, window).any { it.endsWith("false true") })
    }

    @Test
    fun `从中间取窗口要先补齐前面的状态`() {
        val text = "val a = 1\n/* 开头\n   第二行\n   第三行\n   第四行 42 */\nval b = 2\n"
        val session = session(text)
        // 只要第 3、4 行：会话得先把 0–2 行的状态补上，块注释才带得进来
        val window = session.highlight(3, 4, Long.MAX_VALUE)
        assertTrue(window.complete)
        assertEquals(3..4, window.ready)
        val from = text.indexOf("   第三行")
        val to = text.indexOf("val b = 2")
        assertEquals(reference(text).filter { it.substringBefore('-').toInt() in from until to }, render(session, window))
        assertTrue(styles(session, window).all { it == COMMENT })
        // 第 5 行已经出了块注释
        assertEquals(listOf(NUMBER), styles(session, session.highlight(5, 5, Long.MAX_VALUE)))
    }

    @Test
    fun `行内改动只重算那一行`() {
        val text = StringBuilder("fun a() = 1\nval s = \"x\"\n// 注释\nval n = 2\n")
        val session = session(text)
        val before = all(session)
        val old = (0..3).map { before.tokensOf(it) }
        // 第 1 行里把 x 改成 yy：行数没变，后面几行正文没动
        edit(text, session, start = text.indexOf("\"x\"") + 1, removed = 1, inserted = "yy")
        val after = all(session)
        assertEquals(reference(text.toString()), render(session, after))
        assertNotSame("改动的那一行要重算", old[1], after.tokensOf(1))
        for (line in listOf(0, 2, 3)) assertSame("第 $line 行不该重算", old[line], after.tokensOf(line))
    }

    @Test
    fun `改动打开块注释会往下重算到块结束`() {
        val text = StringBuilder("val a = 1\nval b = 2\nval c = 3\nval d = 4 */\nval e = 5\nval f = 6\n")
        val session = session(text)
        val before = all(session)
        val old = (0..5).map { before.tokensOf(it) }
        // 第 0 行敲进一个没闭合的块注释：0–3 行都进了块注释，第 3 行末尾的 */ 把它关掉
        edit(text, session, start = 0, removed = 0, inserted = "/* ")
        val after = all(session)
        assertEquals(reference(text.toString()), render(session, after))
        for (line in 0..3) assertNotSame("第 $line 行在块注释里，要重算", old[line], after.tokensOf(line))
        for (line in 4..5) assertSame("第 $line 行在块注释之后，不该重算", old[line], after.tokensOf(line))
        assertTrue(styles(session, after).take(4).all { it == COMMENT })
    }

    @Test
    fun `块注释里的改动只重算到块结束`() {
        val text = StringBuilder("val a = 1\n/* 开头\n   中间\n   结尾 */\nval b = 2\nval c = 3\n")
        val session = session(text)
        val before = all(session)
        val old = (0..4).map { before.tokensOf(it) }
        // 在块注释中间打字：起始状态就是那个块注释的栈，行末状态还是它 → 只算这一行
        edit(text, session, start = text.indexOf("   中间") + 3, removed = 0, inserted = "xyz")
        val after = all(session)
        assertEquals(reference(text.toString()), render(session, after))
        assertNotSame(old[2], after.tokensOf(2))
        for (line in listOf(0, 1, 3, 4)) assertSame("第 $line 行不该重算", old[line], after.tokensOf(line))
    }

    @Test
    fun `加行与删行后行号与偏移都对`() {
        val text = StringBuilder("val a = 1\nval b = 2\nval c = 3\nval d = 4\n")
        val session = session(text)
        all(session)
        // 中间插两行（第二行带一个没闭合的字符串）
        edit(text, session, start = text.indexOf("val b"), removed = 0, inserted = "// 新的一行\nval s = \"没闭合\n")
        assertEquals(reference(text.toString()), render(session, all(session)))
        // 删掉带字符串的那一行：后面几行的字符串状态没了
        val stringLine = text.indexOf("val s")
        edit(text, session, start = stringLine, removed = text.indexOf("val c") - stringLine, inserted = "")
        assertEquals(reference(text.toString()), render(session, all(session)))
        // 在最后一行后面加一行
        edit(text, session, start = text.length, removed = 0, inserted = "val e = 5")
        val window = all(session)
        assertEquals(reference(text.toString()), render(session, window))
        assertEquals(text.toString().count { it == '\n' }, window.ready!!.last)
    }

    @Test
    fun `空正文与越界的行号`() {
        val empty = session("")
        val window = all(empty)
        assertTrue(window.complete)
        assertEquals(0..0, window.ready)
        assertEquals(emptyList<String>(), render(empty, window))
        // 要的那几行都不存在：一行都没有
        val one = session("val a = 1\n")
        assertEquals(null, one.highlight(5, 9, Long.MAX_VALUE).ready)
        // 负的行号按 0 算
        assertEquals(0..0, one.highlight(-3, 0, Long.MAX_VALUE).ready)
        assertEquals(null, one.highlight(3, 2, Long.MAX_VALUE).ready)
    }

    @Test
    fun `预算用完时先给算好的行`() {
        val text = (0 until 20).joinToString("\n") { "val v$it = $it" }
        val session = session(text)
        // 时间已经过了：每次调用至少算一行，所以不会卡死，但一次算不完
        val first = session.highlight(5, 10, System.nanoTime() - 1)
        assertFalse(first.complete)
        assertEquals(null, first.ready)
        var window = first
        var rounds = 1
        while (!window.complete) {
            window = session.highlight(5, 10, System.nanoTime() - 1)
            rounds++
            assertTrue("每次至少算一行", rounds <= 20)
        }
        assertEquals(5..10, window.ready)
        val from = text.indexOf("val v5")
        val to = text.indexOf("val v11")
        assertEquals(reference(text).filter { it.substringBefore('-').toInt() in from until to }, render(session, window))
        // 已经算好的窗口再要一次：马上给
        val again = session.highlight(5, 10, System.nanoTime() - 1)
        assertTrue(again.complete)
        assertEquals(5..10, again.ready)
    }

    @Test
    fun `随机改动后与从头算一致`() {
        val random = Random(20261226L)
        val fragments = listOf(
            "fun ", "val ", "42", "\"", "/* ", "*/", "// ", "\n", "\n\n", "x", " ", "*/\n", "/*\n", "\"\n", "7",
        )
        val text = StringBuilder("fun main() {\n    val n = 42\n    println(\"hi\") // 注释\n}\n/* 块\n   注释 */\nval tail = 1\n")
        val session = session(text)
        assertEquals(reference(text.toString()), render(session, all(session)))
        repeat(400) { round ->
            val start = random.nextInt(text.length + 1)
            val removed = if (text.isEmpty()) 0 else random.nextInt(minOf(6, text.length - start + 1))
            val inserted = if (random.nextInt(4) == 0) "" else fragments[random.nextInt(fragments.size)]
            edit(text, session, start, removed, inserted)
            val window = all(session)
            val expected = reference(text.toString())
            assertEquals("第 $round 轮改动后不一致（start=$start removed=$removed inserted=${inserted.replace("\n", "\\n")}）", expected, render(session, window))
            assertEquals("第 $round 轮窗口没算完", text.toString().count { it == '\n' }, window.ready!!.last)
            // 偶尔从头再来一遍（切文件）：之后同样要对
            if (round % 97 == 96) session.reset(text)
        }
    }

    @Test
    fun `真实语法冒烟`() {
        val kotlin = EditorSyntaxRegistry
            .fromSources(listOf(File("src/main/assets/${EditorLanguage.KOTLIN.assetPath}").readText()))
            .get(EditorLanguage.KOTLIN.scopeName)!!
        val text = StringBuilder(
            "package demo\n\n" +
                "// 入口\n" +
                "fun main() {\n" +
                "    val answer = 42\n" +
                "    println(\"hello ${'$'}answer\")\n" +
                "}\n",
        )
        val session = EditorHighlightSession(kotlin, theme)
        session.reset(text)
        val window = all(session)
        assertTrue(window.complete)
        val styles = styles(session, window)
        for (name in listOf(KEYWORD, STRING, COMMENT, NUMBER)) assertTrue("Kotlin 样本缺 $name：$styles", name in styles)
        // 在字符串里打一个字：只影响那一行
        val before = (0..6).map { window.tokensOf(it) }
        edit(text, session, start = text.indexOf("hello") + 2, removed = 0, inserted = "X")
        val after = all(session)
        assertNotSame(before[5], after.tokensOf(5))
        for (line in listOf(0, 1, 2, 3, 4, 6)) assertSame("第 $line 行不该重算", before[line], after.tokensOf(line))
        // 与一份全新的会话一致
        val fresh = EditorHighlightSession(kotlin, theme)
        fresh.reset(text)
        assertEquals(render(fresh, all(fresh)), render(session, after))
    }

    private companion object {
        val MINI_GRAMMAR = """
            {
              "scopeName": "source.mini",
              "patterns": [
                { "match": "//.*${'$'}", "name": "comment.line.mini" },
                { "match": "\\b\\d+\\b", "name": "constant.numeric.mini" },
                { "match": "\\bfun\\b", "name": "keyword.other.mini" },
                { "begin": "/\\*", "end": "\\*/", "name": "comment.block.mini" },
                { "begin": "\"", "end": "\"", "name": "string.quoted.mini" }
              ]
            }
        """.trimIndent()
    }
}
