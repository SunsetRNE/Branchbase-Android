package com.branchbase.editor

import java.io.File
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行分词器的钉子（versionCode 769）。
 *
 * 前半用几行手写的小语法把每条规矩单独钉住（最靠左 / 排在前面的优先、begin-end、捕获、`$N`、`\G`、`\A`、
 * 行尾、零长度、include、翻不出来的正则、步数上限）；后半拿仓库里的 24 个真语法跑一遍，
 * 查 token 首尾相接、作用域以 `scopeName` 开头，并钉住 12 份手写样本的 token 条数。
 *
 * JVM 上用 `UNICODE_CASE` 模拟 ICU 的大小写折叠（与正则层的测试同一口径）。
 */
class EditorTokenizerTest {

    private val engine = JavaUtilRegexEngine(Pattern.UNICODE_CASE)

    private fun tokenizer(vararg grammars: String): EditorTokenizer =
        EditorTokenizer(EditorSyntaxRegistry.fromSources(grammars.toList(), engine).get("source.t")!!)

    /** 顺序分词几行，返回每行的 token（`起-止 作用域…`）与行末的状态深度。 */
    private fun EditorTokenizer.run(vararg lines: String): Pair<List<List<String>>, List<Int>> {
        var state: EditorStateStack? = null
        val tokens = ArrayList<List<String>>()
        val depths = ArrayList<Int>()
        for (line in lines) {
            val result = tokenize(line, state)
            state = result.state
            tokens += result.tokens.map { "${it.start}-${it.end} ${it.scopes.toList().joinToString(" ")}" }
            depths += result.state.depth
        }
        return tokens to depths
    }

    private fun grammar(patterns: String, repository: String = ""): String {
        val repo = if (repository.isEmpty()) "" else "," + "\"repository\":{" + repository + "}"
        return """{"scopeName":"source.t","patterns":[$patterns]$repo}"""
    }

    // ───────────────── match 与候选顺序 ─────────────────

    @Test
    fun `match 规则出一段 token，名字叠在语法作用域上`() {
        val tokens = tokenizer(grammar("""{"match":"\\bfoo\\b","name":"keyword.foo"}""")).run("a foo b").first
        assertEquals(
            listOf("0-2 source.t", "2-5 source.t keyword.foo", "5-7 source.t"),
            tokens[0],
        )
    }

    @Test
    fun `最靠左的匹配优先，一样靠左时取排在前面的`() {
        val byOrder = tokenizer(
            grammar("""{"match":"ab","name":"first"},{"match":"a","name":"second"},{"match":"b","name":"third"}"""),
        ).run("xaby").first
        assertEquals(listOf("0-1 source.t", "1-3 source.t first", "3-4 source.t"), byOrder[0])

        val byPosition = tokenizer(grammar("""{"match":"b","name":"late"},{"match":"a","name":"early"}""")).run("ab").first
        assertEquals(listOf("0-1 source.t early", "1-2 source.t late"), byPosition[0])
    }

    // ───────────────── begin-end ─────────────────

    private val blockComment = grammar(
        """
        {"begin":"/\\*","end":"\\*/","name":"comment.block","contentName":"comment.body",
         "beginCaptures":{"0":{"name":"punct.begin"}},"endCaptures":{"0":{"name":"punct.end"}},
         "patterns":[{"match":"TODO","name":"keyword.todo"}]}
        """.trimIndent(),
    )

    @Test
    fun `begin-end：begin 与 end 挂规则名，中间挂 contentName，状态跨行`() {
        val (tokens, depths) = tokenizer(blockComment).run("a /* x", " TODO */ b")
        assertEquals(
            listOf("0-2 source.t", "2-4 source.t comment.block punct.begin", "4-6 source.t comment.block comment.body"),
            tokens[0],
        )
        assertEquals(
            listOf(
                "0-1 source.t comment.block comment.body",
                "1-5 source.t comment.block comment.body keyword.todo",
                "5-6 source.t comment.block comment.body",
                "6-8 source.t comment.block punct.end",
                "8-10 source.t",
            ),
            tokens[1],
        )
        assertEquals(listOf(1, 0), depths)
    }

    @Test
    fun `空行给一个零长度的 token，带着这一行的作用域`() {
        val (tokens, depths) = tokenizer(blockComment).run("/*", "", "*/")
        assertEquals(listOf("0-2 source.t comment.block punct.begin"), tokens[0])
        assertEquals(listOf("0-0 source.t comment.block comment.body"), tokens[1])
        assertEquals(listOf("0-2 source.t comment.block punct.end"), tokens[2])
        assertEquals(listOf(1, 1, 0), depths)
    }

    @Test
    fun `end 默认先试，applyEndPatternLast 的排在最后`() {
        val first = tokenizer(grammar("""{"begin":"<","end":">","name":"tag","patterns":[{"match":">","name":"inner"}]}""")).run("<a>").first
        assertEquals(listOf("0-3 source.t tag"), first[0])

        val last = tokenizer(
            grammar("""{"begin":"<","end":">","name":"tag","applyEndPatternLast":true,"patterns":[{"match":">","name":"inner"}]}"""),
        ).run("<a>").first
        assertEquals(listOf("0-2 source.t tag", "2-3 source.t tag inner"), last[0])
    }

    @Test
    fun `没有 end 的规则进去就出不来`() {
        val (tokens, depths) = tokenizer(grammar("""{"begin":"<!--","name":"comment"}""")).run("<!-- x", "y")
        assertEquals(listOf("0-6 source.t comment"), tokens[0])
        assertEquals(listOf("0-1 source.t comment"), tokens[1])
        assertEquals(listOf(1, 1), depths)
    }

    // ───────────────── 捕获 ─────────────────

    @Test
    fun `捕获按组号叠作用域，嵌套的叠在里面，没参与的跳过`() {
        val nested = tokenizer(
            grammar("""{"match":"((a)b)(c)","captures":{"0":{"name":"c0"},"1":{"name":"c1"},"2":{"name":"c2"},"3":{"name":"c3"}}}"""),
        ).run("abc").first
        assertEquals(listOf("0-1 source.t c0 c1 c2", "1-2 source.t c0 c1", "2-3 source.t c0 c3"), nested[0])

        val alternative = tokenizer(grammar("""{"match":"(a)|(b)","captures":{"1":{"name":"one"},"2":{"name":"two"}}}""")).run("b").first
        assertEquals(listOf("0-1 source.t two"), alternative[0])
    }

    @Test
    fun `捕获里挂子规则：那一段交给子规则再分，外层捕获的作用域不带进来`() {
        val tokens = tokenizer(
            grammar(
                """{"match":"(a(b)c)","captures":{"0":{"name":"c0"},"1":{"name":"c1","patterns":[{"match":"b","name":"sub"}]},"2":{"name":"c2"}}}""",
            ),
        ).run("abc").first
        assertEquals(listOf("0-1 source.t c1", "1-2 source.t c1 sub", "2-3 source.t c1"), tokens[0])
    }

    @Test
    fun `作用域名里的 $N 换成那一组的文本，$N 折大小写，没参与的组原样留着`() {
        val tokens = tokenizer(
            grammar("""{"match":"(\\w+)\\s+(\\w+)","name":"call.${'$'}1","captures":{"2":{"name":"arg.${'$'}{1:/downcase}"}}}"""),
        ).run("FOO Bar").first
        assertEquals(listOf("0-4 source.t call.FOO", "4-7 source.t call.FOO arg.foo"), tokens[0])

        val missing = tokenizer(grammar("""{"match":"(a)|(b)","name":"n.${'$'}2"}""")).run("a").first
        assertEquals(listOf("0-1 source.t n.\$2"), missing[0])
    }

    @Test
    fun `一个名字里空格隔开的几个作用域各自压一层，$N 换出来的空格也算`() {
        // 规则名、contentName、捕获名都拆（versionCode 823）；主题按最里层命中，拆开后最里层是最后一个名字
        val rule = tokenizer(grammar("""{"match":"ab","name":"first.a second.b","contentName":"third.c"}""")).run("ab").first
        assertEquals(listOf("0-2 source.t first.a second.b third.c"), rule[0])

        val capture = tokenizer(
            grammar("""{"match":"(a)(b)","name":"outer","captures":{"1":{"name":"one.x two.y"},"2":{"name":"three.z"}}}"""),
        ).run("ab").first
        assertEquals(listOf("0-1 source.t outer one.x two.y", "1-2 source.t outer three.z"), capture[0])

        // `$N` 换出来的文本带空格：先替换、再拆（与 TextMate 引擎同一个顺序）
        val substituted = tokenizer(grammar("""{"match":"(\\w+ \\w+)","name":"pair.${'$'}1 tail"}""")).run("foo bar").first
        assertEquals(listOf("0-7 source.t pair.foo bar tail"), substituted[0])

        // 逗号分隔照旧；空串丢掉
        val commas = tokenizer(grammar("""{"match":"a","name":"x, y , "}""")).run("a").first
        assertEquals(listOf("0-1 source.t x y"), commas[0])
    }

    @Test
    fun `仓库项里又套了一层的 repository：井号引用先在那一层里找，找不到再回落到外层`() {
        // versionCode 826：容器自己带的 repository 也加载（Ruby 的 method_parameters、HTML 的 math / svg 是这么写的）。
        // 同名时套的那层说了算（HTML 顶层有通用的 attribute，math / svg 各有自己的 attribute）
        val tokens = tokenizer(
            grammar(
                """{"include":"#box"}""",
                """"box":{"patterns":[{"include":"#inner"},{"include":"#shadow"},{"include":"#outer"},{"include":"#deep"}],
                          "repository":{"inner":{"match":"a","name":"box.inner"},
                                        "shadow":{"match":"b","name":"box.shadow"},
                                        "deep":{"begin":"\\[","end":"\\]","name":"box.deep","patterns":[{"include":"#inner"},{"include":"#shadow"},{"include":"#outer"}]}}},
                   "outer":{"match":"c","name":"outer.c"},
                   "shadow":{"match":"b","name":"outer.shadow"}""",
            ),
        ).run("a b c [a b c]").first
        assertEquals(
            listOf(
                // 只在套的那层里有：命中内层；两层都有：内层说了算；只在顶层有：回落
                "0-1 source.t box.inner", "1-2 source.t", "2-3 source.t box.shadow", "3-4 source.t", "4-5 source.t outer.c", "5-6 source.t",
                "6-7 source.t box.deep", "7-8 source.t box.deep box.inner", "8-9 source.t box.deep", "9-10 source.t box.deep box.shadow",
                "10-11 source.t box.deep", "11-12 source.t box.deep outer.c", "12-13 source.t box.deep",
            ),
            tokens[0],
        )
    }

    // ───────────────── \G 与 \A ─────────────────

    @Test
    fun `G 只在锚点上成立：begin 之后成立，match 规则之后与行首都不成立`() {
        // begin 匹配的结束处是锚点
        val afterBegin = tokenizer(
            grammar("""{"begin":"a","end":"c","name":"ab","patterns":[{"match":"\\Gb","name":"gb"}]}"""),
        ).run("ab").first
        assertEquals(listOf("0-1 source.t ab", "1-2 source.t ab gb"), afterBegin[0])

        // match 规则命中后锚点不动，行首也没有锚点
        val (tokens, depths) = tokenizer(grammar("""{"match":"a","name":"a"},{"match":"\\Gb","name":"gb"}""")).run("ab", "xb")
        assertEquals(listOf("0-1 source.t a", "1-2 source.t"), tokens[0])
        assertEquals(listOf("0-2 source.t"), tokens[1])
        assertEquals(listOf(0, 0), depths)
    }

    @Test
    fun `end 弹层之后 G 回到被弹掉那一层压栈时的锚点`() {
        // 子层零长度压层、原地零长度弹层：弹完锚点还在原地（不是 end 的结束处，也不是父层压栈处）。
        // 对照基准在这里判定「压了又弹、位置没动」，直接放弃这一行、把这层留到下一行；这里按 TextMate 的规矩接着扫。
        val atChild = tokenizer(
            grammar(
                """{"begin":"\\[","end":"\\]","name":"paren","patterns":[{"begin":"(?=a)","end":"(?=a)","name":"peek"},{"match":"\\Ga","name":"ga"}]}""",
            ),
        ).run("[a]").first
        assertEquals(listOf("0-1 source.t paren", "1-2 source.t paren ga", "2-3 source.t paren"), atChild[0])

        // 子层在别处压栈：弹完锚点回到那里，end 的结束处不算锚点
        val afterPop = tokenizer(
            grammar(
                """{"begin":"\\(","end":"\\)","name":"paren","patterns":[{"match":"\\w","name":"word"}]},{"match":"\\Gx","name":"gx"}""",
            ),
        ).run("(a)x").first
        assertEquals(
            listOf("0-1 source.t paren", "1-2 source.t paren word", "2-3 source.t paren", "3-4 source.t"),
            afterPop[0],
        )
    }

    @Test
    fun `栈帧里记的锚点只在这一行里算数`() {
        // 外层的 begin 吃到换行，第二行行首是锚点，内层压栈时记下锚点 0；
        // 第三行内层弹掉之后没有锚点（栈帧记的锚点不跨行），`\\Gb` 在行首不成立
        val (tokens, depths) = tokenizer(
            grammar("""{"begin":"\\[(.*\\n?)","end":"\\]","name":"paren","patterns":[{"begin":"a","end":"(?=b)","name":"inner"},{"match":"\\Gb","name":"gb"}]}"""),
        ).run("[", "a", "b")
        assertEquals(listOf("0-1 source.t paren"), tokens[0])
        assertEquals(listOf("0-1 source.t paren inner"), tokens[1])
        assertEquals(listOf("0-1 source.t paren"), tokens[2])
        assertEquals(listOf(1, 2, 1), depths)
    }

    @Test
    fun `begin 匹配把换行也吃掉时，下一行行首是锚点`() {
        // `(?<!\\G)`：begin 吃到换行，下一行行首 `\\G` 成立，弹不掉；到第 1 格才弹
        val (tokens, depths) = tokenizer(grammar("""{"begin":"\\|(.*\\n?)","end":"(?!\\G)","name":"outer"}""")).run("run: |", "abc", "def")
        assertEquals(listOf("0-5 source.t", "5-6 source.t outer"), tokens[0])
        assertEquals(listOf("0-1 source.t outer", "1-3 source.t"), tokens[1])
        assertEquals(listOf("0-3 source.t"), tokens[2])
        assertEquals(listOf(1, 0, 0), depths)
    }

    @Test
    fun `begin 匹配把换行也吃掉后，扫描位置在换行之后`() {
        // 换行已经被 begin 吃掉，行尾的 `(?=\\n)` 在这一行再也成立不了：这一层留到下一行才弹
        val lookahead = tokenizer(grammar("""{"begin":"x\\n","end":"(?=\\n)","name":"outer"}""")).run("x", "y")
        assertEquals(listOf("0-1 source.t outer"), lookahead.first[0])
        assertEquals(listOf("0-1 source.t outer"), lookahead.first[1])
        assertEquals(listOf(1, 0), lookahead.second)

        // `(?<=\\n)` 在换行之后成立：begin 吃完换行，同一行就弹层
        val lookbehind = tokenizer(grammar("""{"begin":"x\\n","end":"(?<=\\n)","name":"outer"}""")).run("x", "y")
        assertEquals(listOf("0-1 source.t outer"), lookbehind.first[0])
        assertEquals(listOf("0-1 source.t"), lookbehind.first[1])
        assertEquals(listOf(0, 0), lookbehind.second)
    }

    @Test
    fun `A 只在第一行成立`() {
        val (tokens, _) = tokenizer(grammar("""{"match":"\\Ax","name":"first"}""")).run("x", "x")
        assertEquals(listOf("0-1 source.t first"), tokens[0])
        assertEquals(listOf("0-1 source.t"), tokens[1])
    }

    // ───────────────── while ─────────────────

    @Test
    fun `while 规则：每行开头问一次，不中就退出来`() {
        val (tokens, depths) = tokenizer(
            grammar("""{"begin":"///","while":"^///","name":"comment.doc","patterns":[{"match":"TODO","name":"keyword.todo"}]}"""),
        ).run("/// a", "/// b TODO", "x")
        assertEquals(listOf("0-5 source.t comment.doc"), tokens[0])
        assertEquals(
            listOf("0-6 source.t comment.doc", "6-10 source.t comment.doc keyword.todo"),
            tokens[1],
        )
        assertEquals(listOf("0-1 source.t"), tokens[2])
        assertEquals(listOf(1, 1, 0), depths)
    }

    @Test
    fun `while 匹配的那一段按该层的作用域出 token，whileCaptures 叠在上面`() {
        val (tokens, depths) = tokenizer(
            grammar("""{"begin":"#","while":"\\s*(\\w+)","name":"block","whileCaptures":{"1":{"name":"tag"}},"patterns":[{"match":"end","name":"keyword.end"}]}"""),
        ).run("#", "  abc x", "  ", "  def")
        assertEquals(listOf("0-1 source.t block"), tokens[0])
        assertEquals(listOf("0-2 source.t block", "2-5 source.t block tag", "5-7 source.t block"), tokens[1])
        // 这一行 `while` 不中：退出来，后面的行从头按外层扫
        assertEquals(listOf("0-2 source.t"), tokens[2])
        assertEquals(listOf("0-5 source.t"), tokens[3])
        assertEquals(listOf(1, 1, 0, 0), depths)
    }

    @Test
    fun `while 里的 N 用 begin 捕获的文本`() {
        val (tokens, depths) = tokenizer(
            grammar("""{"begin":"(?=(>+)x)","while":"^\\1","name":"quote","patterns":[{"match":"\\w","name":"word"}]}"""),
        ).run(">x a", "> b", " c")
        assertEquals(
            listOf("0-1 source.t quote", "1-2 source.t quote word", "2-3 source.t quote", "3-4 source.t quote word"),
            tokens[0],
        )
        assertEquals(listOf("0-2 source.t quote", "2-3 source.t quote word"), tokens[1])
        assertEquals(listOf("0-2 source.t"), tokens[2])
        assertEquals(listOf(1, 1, 0), depths)
    }

    @Test
    fun `嵌套的 while 层从外到里问：外层不中就全退，内层不中只退内层`() {
        val (tokens, depths) = tokenizer(
            grammar("""{"begin":"A","while":"^A","name":"outer","patterns":[{"begin":"B","while":"^B","name":"inner"}]}"""),
        ).run("A B", "A B", "A", "B", "A B")
        assertEquals(listOf("0-2 source.t outer", "2-3 source.t outer inner"), tokens[0])
        assertEquals(tokens[0], tokens[1])
        assertEquals(listOf("0-1 source.t outer"), tokens[2])
        assertEquals(listOf("0-1 source.t"), tokens[3])
        assertEquals(tokens[0], tokens[4])
        assertEquals(listOf(2, 2, 1, 0, 2), depths)
    }

    @Test
    fun `begin 吃到换行的 while 层，下一行行首的 G 成立`() {
        val eaten = tokenizer(grammar("""{"begin":"x\\n","while":"\\G","name":"outer"}""")).run("x", "y")
        assertEquals(listOf("0-1 source.t outer"), eaten.first[0])
        assertEquals(listOf("0-1 source.t outer"), eaten.first[1])
        assertEquals(listOf(1, 1), eaten.second)

        val notEaten = tokenizer(grammar("""{"begin":"x","while":"\\G","name":"outer"}""")).run("x", "y")
        assertEquals(listOf("0-1 source.t outer"), notEaten.first[0])
        assertEquals(listOf("0-1 source.t"), notEaten.first[1])
        assertEquals(listOf(1, 0), notEaten.second)
    }

    // ───────────────── 行尾 ─────────────────

    @Test
    fun `end 写成行尾断言时在行尾弹层`() {
        for (end in listOf("\$", "(?=\\\\n)", "(?<=\\\\n)", "\\\\n")) {
            val (tokens, depths) = tokenizer(grammar("""{"begin":"//","end":"$end","name":"comment.line"}""")).run("a // c", "b")
            assertEquals("end=$end", listOf("0-2 source.t", "2-6 source.t comment.line"), tokens[0])
            assertEquals("end=$end", listOf("0-1 source.t"), tokens[1])
            assertEquals("end=$end", listOf(0, 0), depths)
        }
    }

    // ───────────────── 零长度 ─────────────────

    @Test
    fun `零长度的 begin 也压层，零长度的 match 不选`() {
        val tokens = tokenizer(
            grammar("""{"begin":"(?=x)","end":"y","name":"look"},{"match":"\\b","name":"empty"}"""),
        ).run("xy").first
        assertEquals(listOf("0-2 source.t look"), tokens[0])
    }

    @Test
    fun `同一条规则在同一个位置上只零长度压一次`() {
        val tokens = tokenizer(grammar("""{"begin":"(?=a)","end":"(?=a)","name":"twice"}""")).run("ab").first
        assertEquals(listOf("0-2 source.t"), tokens[0])
    }

    // ───────────────── include ─────────────────

    @Test
    fun `include：仓库项、容器、环、$self、$base、别的语法、悬空引用`() {
        val a = """
            {"scopeName":"source.t","patterns":[
              {"include":"#kw"},{"include":"#group"},{"include":"#cyc"},{"include":"#selfref"},
              {"include":"#missing"},{"include":"source.b"},{"include":"source.missing"}],
             "repository":{
              "kw":{"match":"k","name":"kw"},
              "group":{"patterns":[{"match":"g","name":"g"}]},
              "cyc":{"patterns":[{"include":"#cyc"},{"match":"c","name":"c"}]},
              "selfref":{"patterns":[{"include":"${'$'}self"},{"match":"s","name":"s"}]}}}
        """.trimIndent()
        val b = """{"scopeName":"source.b","patterns":[{"include":"${'$'}base"},{"match":"b","name":"bee"}]}"""
        val tokens = tokenizer(a, b).run("kgcsbk").first
        assertEquals(
            listOf(
                "0-1 source.t kw",
                "1-2 source.t g",
                "2-3 source.t c",
                "3-4 source.t s",
                "4-5 source.t bee",
                // source.b 里的 `$base` 指的是引用它的 source.t：最后那个 k 走的是 source.t 的 #kw
                "5-6 source.t kw",
            ),
            tokens[0],
        )
    }

    @Test
    fun `跨组的互相引用：每组各展开一次，分词时按文本递归`() {
        // source.t 的根带 source.b；source.b 的括号规则里又带 source.t 的根 —— 两组互相引用
        val a = """{"scopeName":"source.t","patterns":[{"include":"source.b"},{"match":"x","name":"x"}]}"""
        val b = """{"scopeName":"source.b","patterns":[{"begin":"\\[","end":"\\]","name":"br","patterns":[{"include":"source.t"}]}]}"""
        val (tokens, depths) = tokenizer(a, b).run("[x]", "[[x]]", "x")
        // 被 include 的语法的规则就地摊进这一组，作用域叠在引用它的 source.t 上（不另起 source.b）
        assertEquals(
            listOf(
                "0-1 source.t br",
                "1-2 source.t br x",
                "2-3 source.t br",
            ),
            tokens[0],
        )
        // 括号套两层：内层那一组是同一份展开结果，不是「正在展开时又问到这一组」
        assertEquals(
            listOf(
                "0-1 source.t br",
                "1-2 source.t br br",
                "2-3 source.t br br x",
                "3-4 source.t br br",
                "4-5 source.t br",
            ),
            tokens[1],
        )
        assertEquals(listOf("0-1 source.t x"), tokens[2])
        assertEquals(listOf(0, 0, 0), depths)
    }

    @Test
    fun `规则里的子规则全展开成空时，规则本身照常留着`() {
        val tokens = tokenizer(
            grammar("""{"begin":"<","end":">","name":"tag","patterns":[{"include":"source.nope"}]}"""),
        ).run("<a>").first
        assertEquals(listOf("0-3 source.t tag"), tokens[0])
    }

    // ───────────────── 翻不出来与步数上限 ─────────────────

    @Test
    fun `翻不出来的正则永不匹配，其余规则照常`() {
        val tokens = tokenizer(grammar("""{"match":"(?<=a+)b","name":"bad"},{"match":"b","name":"good"}""")).run("ab").first
        assertEquals(listOf("0-1 source.t", "1-2 source.t good"), tokens[0])
    }

    @Test
    fun `单行步数到上限就把剩下的按当前作用域输出`() {
        val line = "a".repeat(5000)
        val tokens = tokenizer(grammar("""{"begin":"a","end":"(?=a)","name":"n"}""")).run(line).first[0]
        assertEquals("0-1 source.t n", tokens.first())
        assertEquals("2048-5000 source.t", tokens.last())
        assertEquals(2049, tokens.size)
    }

    // ───────────────── 24 个真语法 ─────────────────

    private val registry: EditorSyntaxRegistry by lazy {
        EditorSyntaxRegistry.fromSources(
            EditorLanguage.entries.map { File("src/main/assets/${it.assetPath}").readText() },
            engine,
        )
    }

    private fun checkTiling(language: EditorLanguage, lines: List<String>) {
        val tokenizer = EditorTokenizer(registry.get(language.scopeName)!!)
        var state: EditorStateStack? = null
        for (line in lines) {
            val result = tokenizer.tokenize(line, state)
            state = result.state
            val tokens = result.tokens
            assertTrue("${language.scopeName}：空 token 列表", tokens.isNotEmpty())
            var end = 0
            for (token in tokens) {
                assertEquals("${language.scopeName}：token 不首尾相接", end, token.start)
                assertTrue("${language.scopeName}：token 长度为负", token.end >= token.start)
                assertEquals("${language.scopeName}：最外层作用域", language.scopeName, token.scopes.toList().first())
                end = token.end
            }
            assertEquals("${language.scopeName}：没铺满整行", line.length, end)
        }
    }

    @Test
    fun `24 个语法：token 首尾相接、铺满整行、作用域以 scopeName 开头`() {
        for (language in EditorLanguage.entries) {
            checkTiling(language, EditorRegexFixtures.sampleLines(language, 60))
        }
    }

    /** 手写样本的文件名（与 [EditorRegexFixtures] 里的一致）。 */
    private fun snippetName(language: EditorLanguage): String = when (language) {
        EditorLanguage.CSHARP -> "cs"
        EditorLanguage.TYPESCRIPT -> "ts"
        else -> language.name.lowercase()
    }

    @Test
    fun `12 份手写样本的 token 条数`() {
        val expected = mapOf(
            EditorLanguage.C to 186,
            EditorLanguage.CPP to 381,
            EditorLanguage.CSHARP to 251,
            EditorLanguage.DOCKERFILE to 45,
            EditorLanguage.GO to 216,
            EditorLanguage.JAVA to 312,
            EditorLanguage.LUA to 155,
            EditorLanguage.PHP to 203,
            EditorLanguage.RUBY to 179,
            EditorLanguage.SQL to 137,
            EditorLanguage.SWIFT to 229,
            EditorLanguage.TYPESCRIPT to 313,
        )
        val actual = expected.keys.associateWith { language ->
            val file = File("src/test/resources/highlight-samples/${snippetName(language)}.txt")
            val tokenizer = EditorTokenizer(registry.get(language.scopeName)!!)
            var state: EditorStateStack? = null
            var count = 0
            for (line in file.readLines()) {
                val result = tokenizer.tokenize(line, state)
                state = result.state
                count += result.tokens.size
            }
            count
        }
        assertEquals(expected, actual)
    }

    @Test
    fun `HTML 的 script 块里带 source_js 的作用域`() {
        val tokenizer = EditorTokenizer(registry.get(EditorLanguage.HTML.scopeName)!!)
        val scopes = tokenizer.tokenize("<script>var x = 1;</script>").tokens.flatMap { it.scopes.toList() }
        assertTrue("没拿到 source.js：$scopes", "source.js" in scopes)
    }
}
