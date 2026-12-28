package com.branchbase.editor

import java.io.File
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语法加载与规则模型的钉子（versionCode 767）。
 *
 * 加载器写错不报错、只是那一段不高亮，所以这里按语法逐个钉住条数：
 * - 24 个语法都解析得出来，`scopeName` 与 [EditorLanguage] 表一致；
 * - 每种规则的条数与语法文件一致 —— 期望值是一份独立的 Python 脚本按同一口径数出来的，不是从加载器里抄的。
 *   口径里有两处与「语法文件里出现几次」不同，都是加载器的本意：begin / end / while 的捕获没单独写时回落到 `captures`
 *   （一份 `captures` 算两处）；`match` 规则自己带的 `patterns` 不加载（Rust 有两条这么写）；
 * - `include` 的形态统计，以及「仓库里没有的 `#` 引用」「引用了但清单里没带的 scope」两张清单。
 *
 * 两张清单里的条目都是语法文件里真实存在的：悬空的 `#` 引用是上游自己的疏漏（826 起，指向套在仓库项里那层
 * `repository` 的引用已经能解析，不再算悬空）；缺的那些 scope 是清单没带的语种。
 */
class EditorGrammarTest {

    private fun grammar(language: EditorLanguage): EditorGrammar =
        EditorGrammarLoader.parse(File("src/main/assets/${language.assetPath}").readText())

    // ───────────────── 条数 ─────────────────

    private class Counts {
        var match = 0
        var beginEnd = 0
        var beginWhile = 0
        var include = 0
        var group = 0
        var captures = 0
        var capturesWithPatterns = 0
    }

    private fun count(grammar: EditorGrammar): Counts {
        val c = Counts()
        count(grammar.patterns, c)
        grammar.repository.values.forEach { count(listOf(it), c) }
        grammar.injections.values.forEach { count(listOf(it), c) }
        return c
    }

    private fun count(rules: List<EditorRule>, c: Counts) {
        for (rule in rules) {
            when (rule) {
                is EditorRule.Match -> {
                    c.match++
                    countCaptures(rule.captures, c)
                }
                is EditorRule.BeginEnd -> {
                    c.beginEnd++
                    countCaptures(rule.beginCaptures, c)
                    countCaptures(rule.endCaptures, c)
                    count(rule.patterns, c)
                }
                is EditorRule.BeginWhile -> {
                    c.beginWhile++
                    countCaptures(rule.beginCaptures, c)
                    countCaptures(rule.whileCaptures, c)
                    count(rule.patterns, c)
                }
                is EditorRule.Include -> c.include++
                is EditorRule.Group -> {
                    c.group++
                    count(rule.patterns, c)
                }
            }
        }
    }

    private fun countCaptures(captures: List<EditorCapture>, c: Counts) {
        for (capture in captures) {
            c.captures++
            if (capture.patterns.isNotEmpty()) {
                c.capturesWithPatterns++
                count(capture.patterns, c)
            }
        }
    }

    @Test
    fun `24 个语法都解析得出来，scopeName 与表一致`() {
        EditorLanguage.entries.forEach { language ->
            val grammar = grammar(language)
            assertEquals("${language.name} 的 scopeName 与表不符", language.scopeName, grammar.scopeName)
        }
    }

    @Test
    fun `每个语法的规则条数`() {
        EditorLanguage.entries.forEach { language ->
            val c = count(grammar(language))
            assertEquals(
                "${language.name}：match / begin-end / begin-while / include / group / 捕获 / 挂子规则的捕获",
                EXPECTED_COUNTS.getValue(language.scopeName),
                listOf(c.match, c.beginEnd, c.beginWhile, c.include, c.group, c.captures, c.capturesWithPatterns),
            )
        }
        assertEquals("24 个语法的规则条数表要写全", EditorLanguage.entries.size, EXPECTED_COUNTS.size)
    }

    @Test
    fun `仓库项与注入规则的总数`() {
        var repository = 0
        var injections = 0
        EditorLanguage.entries.forEach { language ->
            val grammar = grammar(language)
            repository += grammar.repository.size
            injections += grammar.injections.size
        }
        assertEquals(1580, repository)
        assertEquals("只有 HTML 带 injections", 1, injections)
    }

    @Test
    fun `仓库项里又套了一层的 repository 也加载进来（826）`() {
        // 24 个语法里只有三处：HTML 的 math / svg、Ruby 的 method_parameters
        val html = grammar(EditorLanguage.HTML)
        val math = html.repository["math"]
        val svg = html.repository["svg"]
        assertTrue("math 是带 repository 的容器", math is EditorRule.Group)
        assertEquals(setOf("attribute", "tags"), (math as EditorRule.Group).repository.keys)
        assertEquals(setOf("attribute", "tags"), (svg as EditorRule.Group).repository.keys)
        val params = grammar(EditorLanguage.RUBY).repository["method_parameters"]
        assertTrue("method_parameters 是带 repository 的容器", params is EditorRule.Group)
        assertEquals(setOf("params", "braces", "brackets", "parens"), (params as EditorRule.Group).repository.keys)
        assertTrue("params 是 match 规则", params.repository["params"] is EditorRule.Match)
        // 顶层仓库的条数不变
        assertEquals(1580, EditorLanguage.entries.sumOf { grammar(it).repository.size })
    }

    // ───────────────── include ─────────────────

    private class References {
        var hash = 0
        var self = 0
        var base = 0
        var scope = 0
        val dangling = mutableMapOf<String, Int>()
        val missing = mutableMapOf<String, Int>()
    }

    private fun references(grammar: EditorGrammar): References {
        val r = References()
        val have = EditorLanguage.entries.mapTo(mutableSetOf()) { it.scopeName }
        // nested：所在容器自己又套的那层 repository 里的名字（826）；`#名字` 先在那层里找，再回落到顶层仓库
        fun walk(rules: List<EditorRule>, nested: Set<String> = emptySet()) {
            for (rule in rules) {
                when (rule) {
                    is EditorRule.Include -> {
                        val ref = rule.reference
                        when {
                            ref.startsWith("#") -> {
                                r.hash++
                                val name = ref.substring(1)
                                if (!grammar.repository.containsKey(name) && name !in nested) {
                                    r.dangling[ref] = (r.dangling[ref] ?: 0) + 1
                                }
                            }
                            ref == "\$self" -> r.self++
                            ref == "\$base" -> r.base++
                            else -> {
                                r.scope++
                                val scope = ref.substringBefore('#')
                                if (scope !in have) r.missing[scope] = (r.missing[scope] ?: 0) + 1
                            }
                        }
                    }
                    is EditorRule.Match -> walkCaptures(rule.captures) { walk(it, nested) }
                    is EditorRule.BeginEnd -> {
                        walkCaptures(rule.beginCaptures) { walk(it, nested) }
                        walkCaptures(rule.endCaptures) { walk(it, nested) }
                        walk(rule.patterns, nested)
                    }
                    is EditorRule.BeginWhile -> {
                        walkCaptures(rule.beginCaptures) { walk(it, nested) }
                        walkCaptures(rule.whileCaptures) { walk(it, nested) }
                        walk(rule.patterns, nested)
                    }
                    is EditorRule.Group -> walk(rule.patterns, nested + rule.repository.keys)
                }
            }
        }
        walk(grammar.patterns)
        grammar.repository.values.forEach { walk(listOf(it)) }
        grammar.injections.values.forEach { walk(listOf(it)) }
        return r
    }

    private fun walkCaptures(captures: List<EditorCapture>, walk: (List<EditorRule>) -> Unit) {
        for (capture in captures) walk(capture.patterns)
    }

    @Test
    fun `include 的四种形态各有几条`() {
        var hash = 0
        var self = 0
        var base = 0
        var scope = 0
        EditorLanguage.entries.forEach { language ->
            val r = references(grammar(language))
            hash += r.hash
            self += r.self
            base += r.base
            scope += r.scope
        }
        assertEquals("#仓库项（Rust 有两条 match 规则还带着 patterns，按 match 规则处理，那两处不算）", 5239, hash)
        assertEquals("\$self", 123, self)
        assertEquals("24 个语法里没有 \$base", 0, base)
        assertEquals("外部 scope（都不带 #仓库项 后缀）", 129, scope)
    }

    @Test
    fun `仓库里没有的井号引用`() {
        val dangling = mutableMapOf<String, Map<String, Int>>()
        EditorLanguage.entries.forEach { language ->
            val r = references(grammar(language))
            if (r.dangling.isNotEmpty()) dangling[language.scopeName] = r.dangling
        }
        assertEquals(
            mapOf(
                "source.c" to mapOf("#string_context" to 1),
                "source.kotlin" to mapOf("#type-constraint" to 1),
                "source.shell" to mapOf("#arithmetic_dollar" to 1, "#line_continuation_character" to 1),
                "source.swift" to mapOf("#constraint" to 1, "#member-references" to 1),
            ),
            dangling,
        )
    }

    @Test
    fun `引用了但清单里没带的 scope`() {
        val missing = mutableMapOf<String, Map<String, Int>>()
        EditorLanguage.entries.forEach { language ->
            val r = references(grammar(language))
            if (r.missing.isNotEmpty()) missing[language.scopeName] = r.missing
        }
        assertEquals(
            mapOf(
                "source.c" to mapOf("source.arm" to 1, "source.asm" to 1, "source.x86" to 1, "source.x86_64" to 1),
                "source.cpp" to mapOf(
                    "source.arm" to 1, "source.asm" to 1, "source.cpp.embedded.macro" to 1, "source.glsl" to 1,
                    "source.regexp.python" to 1, "source.x86" to 1, "source.x86_64" to 1,
                ),
                "source.ruby" to mapOf("source.graphql" to 1, "source.js.jquery" to 1, "text.haml" to 1, "text.slim" to 1),
                "text.html.markdown" to mapOf(
                    "source.abap" to 1, "source.asp.vb.net" to 1, "source.batchfile" to 1, "source.clojure" to 1,
                    "source.coffee" to 1, "source.css.less" to 1, "source.css.scss" to 1, "source.dart" to 1,
                    "source.diff" to 1, "source.elixir" to 1, "source.erlang" to 1, "source.fsharp" to 1,
                    "source.groovy" to 1, "source.ignore" to 1, "source.ini" to 1, "source.js.regexp" to 1,
                    "source.json.comments" to 1, "source.json.lines" to 1, "source.julia" to 1, "source.makefile" to 1,
                    "source.objc" to 1, "source.perl" to 1, "source.perl.6" to 1, "source.powershell" to 1,
                    "source.r" to 1, "source.regexp.python" to 1, "source.rst" to 1, "source.scala" to 1,
                    "source.tsx" to 1, "source.twig" to 1, "source.yang" to 1, "text.bibtex" to 1,
                    "text.git-commit" to 1, "text.git-rebase" to 1, "text.html.derivative" to 15,
                    "text.html.handlebars" to 1, "text.log" to 1, "text.pug" to 1, "text.tex.latex" to 1,
                    "text.xml.xsl" to 1,
                ),
            ),
            missing,
        )
    }

    // ───────────────── 两处边界 ─────────────────

    @Test
    fun `没有 end 的 begin 只有 XML 那一条`() {
        val withoutEnd = mutableListOf<String>()
        EditorLanguage.entries.forEach { language ->
            val grammar = grammar(language)
            fun walk(rules: List<EditorRule>) {
                for (rule in rules) {
                    when (rule) {
                        is EditorRule.BeginEnd -> {
                            if (rule.end == null) withoutEnd += "${language.scopeName} ${rule.name}"
                            walk(rule.patterns)
                        }
                        is EditorRule.BeginWhile -> walk(rule.patterns)
                        is EditorRule.Group -> walk(rule.patterns)
                        is EditorRule.Match -> rule.captures.forEach { walk(it.patterns) }
                        is EditorRule.Include -> Unit
                    }
                }
            }
            walk(grammar.patterns)
            grammar.repository.values.forEach { walk(listOf(it)) }
        }
        assertEquals(listOf("text.xml null"), withoutEnd)
    }

    @Test
    fun `C++ 的仓库里有一项叫 include`() {
        val rule = grammar(EditorLanguage.CPP).repository["include"]
        assertTrue("C++ 的 #include 指令那条规则就叫 include", rule is EditorRule.Match)
    }

    // ───────────────── 手写的小语法 ─────────────────

    @Test
    fun `手写的小语法每个字段都搬进来`() {
        val grammar = EditorGrammarLoader.parse(
            """
            {
              "scopeName": "source.demo",
              "name": "Demo",
              "fileTypes": ["demo", "dm"],
              "patterns": [
                {"include": "#keywords"},
                {"include": "${'$'}self"},
                {"include": "source.other"},
                {"match": "\\bfoo\\b", "name": "entity.name.function.demo", "contentName": "meta.match.demo",
                 "captures": {"1": {"name": "y", "patterns": [{"match": "z", "name": "z"}]}, "0": {"name": "x"}}},
                {"begin": "\"", "end": "\"", "name": "string.quoted.double.demo", "contentName": "meta.string.demo",
                 "beginCaptures": {"0": {"name": "punctuation.begin"}}, "endCaptures": {"0": {"name": "punctuation.end"}},
                 "applyEndPatternLast": true,
                 "patterns": [{"include": "#escape"}]},
                {"begin": "#", "while": "^(?!#)", "name": "comment.line.demo",
                 "beginCaptures": {"0": {"name": "punctuation.definition.comment"}},
                 "whileCaptures": {"0": {"name": "punctuation.definition.comment"}},
                 "patterns": []},
                {"begin": "<!--", "name": "comment.block.demo", "captures": {"0": {"name": "punctuation.definition.comment"}}},
                {"patterns": [{"match": "a"}]},
                {"name": "没有形态的规则"},
                {}
              ],
              "repository": {
                "keywords": {"match": "\\b(if|else)\\b", "name": "keyword.control.demo"},
                "escape": {"match": "\\\\.", "name": "constant.character.escape.demo"},
                "many": [{"match": "1"}, {"match": "2"}],
                "empty": {},
                "nested": {"patterns": [{"match": "n"}], "repository": {"inner": {"match": "never"}}}
              },
              "injections": {"L:source.demo": {"patterns": [{"match": "inj"}]}}
            }
            """.trimIndent(),
        )

        assertEquals("source.demo", grammar.scopeName)
        assertEquals("Demo", grammar.name)
        assertEquals(listOf("demo", "dm"), grammar.fileTypes)

        // 顶层 10 项里，认不出形态的两项（只有 name 的、空对象）丢掉
        val top = grammar.patterns
        assertEquals(8, top.size)
        assertEquals(listOf("#keywords", "\$self", "source.other"), top.filterIsInstance<EditorRule.Include>().map { it.reference })

        val match = top[3] as EditorRule.Match
        assertEquals("\\bfoo\\b", match.regex)
        assertEquals("entity.name.function.demo", match.name)
        assertEquals("meta.match.demo", match.contentName)
        assertEquals("捕获按组号排：0 在 1 前面", listOf(0, 1), match.captures.map { it.index })
        assertEquals("x", match.captures[0].name)
        assertEquals(listOf("z"), match.captures[1].patterns.map { (it as EditorRule.Match).name })

        val string = top[4] as EditorRule.BeginEnd
        assertEquals("\"", string.begin)
        assertEquals("\"", string.end)
        assertEquals("string.quoted.double.demo", string.name)
        assertEquals("meta.string.demo", string.contentName)
        assertEquals("punctuation.begin", string.beginCaptures.single().name)
        assertEquals("punctuation.end", string.endCaptures.single().name)
        assertTrue(string.applyEndPatternLast)
        assertEquals(listOf("#escape"), string.patterns.map { (it as EditorRule.Include).reference })

        val comment = top[5] as EditorRule.BeginWhile
        assertEquals("#", comment.begin)
        assertEquals("^(?!#)", comment.whileRegex)
        assertEquals("punctuation.definition.comment", comment.beginCaptures.single().name)
        assertEquals("punctuation.definition.comment", comment.whileCaptures.single().name)

        // begin 没有 end 也没有 while：end 是 null；beginCaptures 缺省时用 captures
        val block = top[6] as EditorRule.BeginEnd
        assertNull(block.end)
        assertEquals("punctuation.definition.comment", block.beginCaptures.single().name)

        assertTrue(top[7] is EditorRule.Group)

        // 仓库：空对象丢掉；数组归成 Group；套着的那层 repository 不加载
        assertEquals(setOf("keywords", "escape", "many", "nested"), grammar.repository.keys)
        assertEquals("keyword.control.demo", (grammar.repository["keywords"] as EditorRule.Match).name)
        assertEquals(2, (grammar.repository["many"] as EditorRule.Group).patterns.size)
        assertEquals(1, (grammar.repository["nested"] as EditorRule.Group).patterns.size)

        assertEquals(setOf("L:source.demo"), grammar.injections.keys)
        assertEquals(1, (grammar.injections.getValue("L:source.demo") as EditorRule.Group).patterns.size)
    }

    @Test
    fun `applyEndPatternLast 写成数字 1 也认`() {
        // markdown / cpp / shell / sql 里写的是数字 1；`optBoolean` 读数字会退回 false（822）
        fun flag(value: String): Boolean =
            (
                EditorGrammarLoader.parse(
                    """{"scopeName": "source.demo", "patterns": [{"begin": "a", "end": "b", "applyEndPatternLast": $value}]}""",
                ).patterns.single() as EditorRule.BeginEnd
                ).applyEndPatternLast
        assertTrue("数字 1", flag("1"))
        assertTrue("布尔 true", flag("true"))
        assertTrue("字符串 true", flag("\"true\""))
        assertFalse("数字 0", flag("0"))
        assertFalse("布尔 false", flag("false"))
        assertFalse("字符串 yes", flag("\"yes\""))
        assertFalse("null", flag("null"))
        val missing = EditorGrammarLoader.parse(
            """{"scopeName": "source.demo", "patterns": [{"begin": "a", "end": "b"}]}""",
        ).patterns.single() as EditorRule.BeginEnd
        assertFalse("没写这个键", missing.applyEndPatternLast)
    }

    @Test
    fun `没有 patterns 与 repository 的语法是空树`() {
        val grammar = EditorGrammarLoader.parse("""{"scopeName": "source.empty"}""")
        assertEquals("source.empty", grammar.scopeName)
        assertNull(grammar.name)
        assertEquals(emptyList<String>(), grammar.fileTypes)
        assertEquals(emptyList<EditorRule>(), grammar.patterns)
        assertEquals(emptyMap<String, EditorRule>(), grammar.repository)
        assertEquals(emptyMap<String, EditorRule>(), grammar.injections)
    }

    @Test
    fun `不是 JSON 或没有 scopeName 就抛`() {
        assertThrows(JSONException::class.java) { EditorGrammarLoader.parse("不是 JSON") }
        assertThrows(JSONException::class.java) { EditorGrammarLoader.parse("""{"patterns": []}""") }
        assertThrows(JSONException::class.java) { EditorGrammarLoader.parse("") }
    }

    private companion object {
        /** scopeName → `match` / begin-end / begin-while / include / group / 捕获 / 挂子规则的捕获。 */
        val EXPECTED_COUNTS: Map<String, List<Int>> = mapOf(
            "source.c" to listOf(152, 102, 0, 239, 30, 360, 46),
            "source.cpp" to listOf(751, 167, 0, 1270, 23, 3372, 955),
            "source.cs" to listOf(177, 216, 3, 688, 50, 558, 62),
            "source.css" to listOf(74, 74, 0, 153, 17, 184, 12),
            "source.dockerfile" to listOf(5, 2, 0, 3, 0, 13, 0),
            "source.go" to listOf(250, 43, 0, 227, 34, 250, 96),
            "text.html.basic" to listOf(19, 74, 0, 65, 9, 195, 5),
            "source.java" to listOf(84, 66, 0, 140, 22, 133, 4),
            "source.js" to listOf(172, 181, 0, 491, 80, 605, 0),
            "source.json" to listOf(9, 7, 0, 13, 3, 15, 0),
            "source.kotlin" to listOf(43, 11, 0, 54, 6, 35, 6),
            "source.lua" to listOf(60, 46, 0, 32, 5, 74, 0),
            "text.html.markdown" to listOf(27, 70, 72, 236, 6, 373, 12),
            "source.php" to listOf(262, 107, 0, 184, 32, 433, 28),
            "source.python" to listOf(140, 106, 0, 393, 58, 372, 0),
            "source.ruby" to listOf(85, 107, 15, 215, 5, 283, 1),
            "source.rust" to listOf(73, 15, 0, 100, 14, 115, 0),
            "source.shell" to listOf(85, 55, 0, 203, 36, 215, 13),
            "source.sql" to listOf(53, 11, 0, 11, 3, 79, 0),
            "source.swift" to listOf(222, 113, 0, 231, 40, 448, 22),
            "source.toml" to listOf(30, 7, 0, 13, 2, 28, 3),
            "source.ts" to listOf(169, 173, 0, 468, 77, 576, 0),
            "text.xml" to listOf(6, 14, 0, 20, 2, 68, 0),
            "source.yaml" to listOf(20, 21, 0, 42, 15, 51, 1),
        )
    }
}
