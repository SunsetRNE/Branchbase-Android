package com.branchbase.editor

import java.io.File
import java.util.Random
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private val MINI_GRAMMAR = """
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

private val MINI_SYNTAX: EditorSyntax = EditorSyntaxRegistry
    .fromSources(listOf(MINI_GRAMMAR), JavaUtilRegexEngine(Pattern.UNICODE_CASE))
    .get("source.mini")!!

private val THEME = EditorTheme(
    EditorHighlightColors(
        keyword = 0xFFCF222E.toInt(),
        string = 0xFF0A3069.toInt(),
        comment = 0xFF6A737D.toInt(),
        function = 0xFF8250DF.toInt(),
        number = 0xFF0550AE.toInt(),
    ),
)

private val MINI_WORKER = EditorHighlightWorker(MINI_SYNTAX)

private const val KEYWORD = "keyword"
private const val STRING = "string"
private const val COMMENT = "comment"
private const val NUMBER = "number"

/**
 * 高亮会话的钉子（versionCode 773；780 起分词在后台）：行索引、状态缓存、改动后重算到收敛、攒批与并回。
 *
 * 基准是「拿分词器从头逐行算一遍」。会话是增量算的，两条路只要有一处不一致，
 * 真机上就是「颜色停在错的地方」或「某一段突然没颜色」—— 编译不报、只有肉眼能看出来，所以拿小语法逐条钉。
 */
class EditorHighlightSessionTest {

    private fun session(text: CharSequence): EditorHighlightSession =
        EditorHighlightSession(THEME).also { it.reset(text) }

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
        val tokenizer = EditorTokenizer(MINI_SYNTAX)
        val out = ArrayList<String>()
        var state: EditorStateStack? = null
        var base = 0
        for (line in text.split('\n')) {
            val result = tokenizer.tokenize(line, state)
            state = result.state
            for (range in THEME.styledRanges(result.tokens, base)) {
                out += "${range.start}-${range.end} ${range.style.color} ${range.style.bold} ${range.style.italic}"
            }
            base += line.length + 1
        }
        return out
    }

    /** 像编辑器里那样：手头没算完的活一批一批交给后台分词器，直到窗口算完。 */
    private fun settle(
        session: EditorHighlightSession,
        firstLine: Int = 0,
        lastLine: Int = Int.MAX_VALUE / 2,
        maxLines: Int = 1_000,
    ): EditorHighlightWindow {
        while (true) {
            val batch = session.nextBatch(firstLine, lastLine, maxLines) ?: break
            val result = MINI_WORKER.run(batch, Long.MAX_VALUE, cancelled = { false }, beat = {})
            assertNull("分词出错", result.error)
            assertTrue("没有取消也没有时间上限，这一批应当算完", result.complete)
            session.integrate(result)
        }
        return session.window(firstLine, lastLine)
    }

    private fun all(session: EditorHighlightSession): EditorHighlightWindow = settle(session)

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
        val window = settle(session, 3, 4)
        assertTrue(window.complete)
        assertEquals(3..4, window.ready)
        val from = text.indexOf("   第三行")
        val to = text.indexOf("val b = 2")
        assertEquals(reference(text).filter { it.substringBefore('-').toInt() in from until to }, render(session, window))
        assertTrue(styles(session, window).all { it == COMMENT })
        // 第 5 行已经出了块注释
        assertEquals(listOf(NUMBER), styles(session, settle(session, 5, 5)))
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
        assertEquals(null, settle(one, 5, 9).ready)
        // 负的行号按 0 算
        assertEquals(0..0, settle(one, -3, 0).ready)
        assertEquals(null, settle(one, 3, 2).ready)
    }

    @Test
    fun `一批最多带那么多行，下一批接着上一批的行末状态`() {
        val text = (0 until 50).joinToString("\n") { "val v$it = $it" }
        val session = session(text)
        val first = session.nextBatch(0, 49, 8)!!
        assertTrue(first.advance)
        assertEquals(0, first.firstLine)
        assertNull(first.previousState)
        assertEquals((0 until 8).map { "val v$it = $it" }, first.lines)
        assertEquals("各行结束处的偏移是它的换行符", text.indexOf("val v8") - 1, first.ends.last())
        val result = MINI_WORKER.run(first, Long.MAX_VALUE, cancelled = { false }, beat = {})
        session.integrate(result)
        val second = session.nextBatch(0, 49, 8)!!
        assertEquals(8, second.firstLine)
        assertSame("第二批接着上一批最后一行留下的状态", result.states.last(), second.previousState)
        assertEquals((8 until 16).map { "val v$it = $it" }, second.lines)
        // 窗口里前 8 行已经算好：只给后面那几行的窗口，手头就够
        assertNull(session.nextBatch(0, 7, 8))
        assertEquals(0..7, session.window(0, 7).ready)
        assertFalse(session.window(0, 49).complete)
    }

    @Test
    fun `改动之后的第一批只带改动那一行`() {
        val text = StringBuilder("val a = 1\nval b = 2\nval c = 3\n")
        val session = session(text)
        all(session)
        edit(text, session, start = text.indexOf("val b") + 4, removed = 0, inserted = "x")
        val probe = session.nextBatch(0, 3, 1_000)!!
        assertTrue(probe.advance)
        assertEquals(1, probe.firstLine)
        assertEquals(listOf("val xb = 2"), probe.lines)
        session.integrate(MINI_WORKER.run(probe, Long.MAX_VALUE, cancelled = { false }, beat = {}))
        assertNull("一行就收敛了，手头已经够", session.nextBatch(0, 3, 1_000))
    }

    @Test
    fun `一行不收敛时下一批恢复满额`() {
        val text = StringBuilder("val a = 1\nval b = 2\nval c = 3\n")
        val session = session(text)
        all(session)
        // 第 0 行敲进一个没闭合的块注释：这一行不收敛，后面的行接着算
        edit(text, session, start = 0, removed = 0, inserted = "/* ")
        val probe = session.nextBatch(0, 3, 1_000)!!
        assertEquals(1, probe.lines.size)
        session.integrate(MINI_WORKER.run(probe, Long.MAX_VALUE, cancelled = { false }, beat = {}))
        val next = session.nextBatch(0, 3, 1_000)!!
        assertEquals(1, next.firstLine)
        assertEquals(3, next.lines.size)
    }

    @Test
    fun `token 被清掉之后按现成的状态重新分词`() {
        val text = (0 until 1500).joinToString("\n") { "val v$it = $it" } + "\n"
        val session = session(text)
        val everything = all(session)
        // 滚到末尾：离得远的 token 被清掉
        assertTrue(session.window(1490, 1499).complete)
        val batch = session.nextBatch(0, 5, 1_000)!!
        assertFalse("状态早已算过，只要 token", batch.advance)
        assertEquals(0, batch.firstLine)
        assertNull(batch.previousState)
        assertEquals((0..5).map { "val v$it = $it" }, batch.lines)
        session.integrate(MINI_WORKER.run(batch, Long.MAX_VALUE, cancelled = { false }, beat = {}))
        val back = session.window(0, 5)
        assertTrue(back.complete)
        assertEquals(0..5, back.ready)
        val to = text.indexOf("val v6")
        assertEquals(reference(text).filter { it.substringBefore('-').toInt() < to }, render(session, back))
        // 状态没被动过：末尾那几行的 token 还是原来那些对象
        assertSame(everything.tokensOf(1495), session.window(1490, 1499).tokensOf(1495))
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
        val worker = EditorHighlightWorker(kotlin)
        val text = StringBuilder(
            "package demo\n\n" +
                "// 入口\n" +
                "fun main() {\n" +
                "    val answer = 42\n" +
                "    println(\"hello ${'$'}answer\")\n" +
                "}\n",
        )
        val session = EditorHighlightSession(THEME)
        session.reset(text)
        fun settle(): EditorHighlightWindow {
            while (true) {
                val batch = session.nextBatch(0, Int.MAX_VALUE / 2, 1_000) ?: break
                val result = worker.run(batch, Long.MAX_VALUE, cancelled = { false }, beat = {})
                assertNull(result.error)
                session.integrate(result)
            }
            return session.window(0, Int.MAX_VALUE / 2)
        }
        val window = settle()
        assertTrue(window.complete)
        val styles = styles(session, window)
        for (name in listOf(KEYWORD, STRING, COMMENT, NUMBER)) assertTrue("Kotlin 样本缺 $name：$styles", name in styles)
        // 在字符串里打一个字：只影响那一行
        val before = (0..6).map { window.tokensOf(it) }
        edit(text, session, start = text.indexOf("hello") + 2, removed = 0, inserted = "X")
        val after = settle()
        assertNotSame(before[5], after.tokensOf(5))
        for (line in listOf(0, 1, 2, 3, 4, 6)) assertSame("第 $line 行不该重算", before[line], after.tokensOf(line))
        // 与一份全新的会话一致
        val fresh = EditorHighlightSession(THEME)
        fresh.reset(text)
        while (true) {
            val batch = fresh.nextBatch(0, Int.MAX_VALUE / 2, 1_000) ?: break
            fresh.integrate(worker.run(batch, Long.MAX_VALUE, cancelled = { false }, beat = {}))
        }
        assertEquals(render(fresh, fresh.window(0, Int.MAX_VALUE / 2)), render(session, after))
    }
}

/**
 * 后台分词的钉子（versionCode 780）：一批算完的结果与逐行分词一致；时间用完把剩下的留给下一批；
 * 被取消时只带着已经算好的那几行。
 */
class EditorHighlightWorkerTest {

    private fun session(text: CharSequence): EditorHighlightSession =
        EditorHighlightSession(THEME).also { it.reset(text) }

    /** 行末状态摊成一行字：深度、规则（同一个语法对象里是同一批实例）、作用域。 */
    private fun describe(state: EditorStateStack?): String = state?.let {
        "${it.depth}|${it.rule}|${it.endRule}|${it.whileRule}|${it.scopes.toList()}|${it.nameScopes.toList()}|${it.beginCapturedEol}"
    } ?: "null"

    @Test
    fun `算完的一批与逐行分词一致`() {
        val text = "fun a() = 1\n/* 块\n   注释 */\nval s = \"x\""
        val batch = session(text).nextBatch(0, 3, 1_000)!!
        val result = MINI_WORKER.run(batch, Long.MAX_VALUE, cancelled = { false }, beat = {})
        assertNull(result.error)
        assertTrue(result.complete)
        assertEquals(4, result.states.size)
        assertEquals(4, result.tokens.size)
        val tokenizer = EditorTokenizer(MINI_SYNTAX)
        var state: EditorStateStack? = null
        text.split('\n').forEachIndexed { i, line ->
            // 后台用的是它自己的分词器：两边是各算一遍，结果按值比（状态栈逐层比，token 比起止与作用域）
            val expected = tokenizer.tokenize(line, state)
            state = expected.state
            assertEquals(describe(expected.state), describe(result.states[i]))
            assertEquals(
                expected.tokens.map { "${it.start}-${it.end} ${it.scopes.toList()}" },
                result.tokens[i].map { "${it.start}-${it.end} ${it.scopes.toList()}" },
            )
        }
        // 最后一行没有换行符：它的结束处就是正文末尾
        assertEquals(text.length, batch.ends.last())
    }

    @Test
    fun `时间用完就把剩下的留给下一批`() {
        val text = (0 until 20).joinToString("\n") { "val v$it = $it" }
        val session = session(text)
        var batches = 0
        var beats = 0
        while (true) {
            val batch = session.nextBatch(5, 10, 1_000) ?: break
            val result = MINI_WORKER.run(batch, budgetNanos = 0L, cancelled = { false }, beat = { beats++ })
            assertNull(result.error)
            assertEquals("预算为 0：算完一行就收手", 1, result.states.size)
            assertEquals("这一批本来就只有一行时，这一行就是算完了", batch.lines.size == 1, result.complete)
            session.integrate(result)
            batches++
            assertTrue("每次至少算一行", batches <= 20)
        }
        assertEquals("第 0–10 行的状态各算一批", 11, batches)
        assertEquals("每行之前打一次心跳", 11, beats)
        val window = session.window(5, 10)
        assertTrue(window.complete)
        assertEquals(5..10, window.ready)
    }

    @Test
    fun `取消之后只带着已经算好的那几行`() {
        val text = (0 until 20).joinToString("\n") { "val v$it = $it" }
        val session = session(text)
        val batch = session.nextBatch(0, 19, 1_000)!!
        var asked = 0
        val result = MINI_WORKER.run(batch, Long.MAX_VALUE, cancelled = { asked++ >= 3 }, beat = {})
        assertNull(result.error)
        assertFalse(result.complete)
        assertEquals(3, result.states.size)
        assertEquals(3, result.tokens.size)
        assertEquals("第 4 行之前问的时候被叫停", 4, asked)
        // 取消之前算好的那几行照常能并进会话
        session.integrate(result)
        val window = session.window(0, 19)
        assertEquals(0..2, window.ready)
        assertFalse(window.complete)
    }
}
