package com.branchbase.editor

import io.github.rosemoe.sora.lang.analysis.IncrementalAnalyzeManager
import io.github.rosemoe.sora.lang.styling.Span
import io.github.rosemoe.sora.langs.textmate.MyState
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.text.ContentLine
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.GrammarDefinition
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import java.io.ByteArrayInputStream
import java.io.File
import java.time.Duration
import org.eclipse.tm4e.core.grammar.IGrammar
import org.eclipse.tm4e.core.grammar.IStateStack
import org.eclipse.tm4e.core.internal.grammar.tokenattrs.EncodedTokenAttributes
import org.eclipse.tm4e.core.registry.IGrammarSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语法高亮的**真跑**钉子：把仓库里的语法文件与运行时拼出的主题交给 Sora / tm4e 真分一遍词，
 * 断言每个 token 拿到的颜色。
 *
 * 为什么要有这一条：603 的钉子（[EditorThemeTest] / [EditorLanguageTest] / app 的 `HighlightWiringTest`）
 * 都是按源码文本与 JSON 字面量钉的，「主题有没有真的送到语法注册表」没人验 —— 603 起 24 个语种
 * 一个颜色都不出，正是漏了这一步（见 [EditorHighlighting.prepare]）。
 *
 * 主题那一步走的是生产路径 [EditorHighlighting.prepare]；语法加载与 [EditorGrammarCache.load] 同形
 * （它要 `Context.assets`，单测里给不了），这里改用文件读。
 */
class EditorHighlightPipelineTest {

    private val assets = File("src/main/assets")

    private val colors = EditorHighlightColors(
        keyword = 0xFFCF222E.toInt(),
        string = 0xFF0A3069.toInt(),
        comment = 0xFF6E7781.toInt(),
        function = 0xFF8250DF.toInt(),
        number = 0xFF0550AE.toInt(),
    )

    /** 与 [EditorGrammarCache.load] 同形：每个语种一份注册表，先带它 include 的、再带本体。 */
    private fun load(language: EditorLanguage): EditorGrammar {
        val registry = GrammarRegistry(GrammarRegistry.getInstance())
        val loaded = LinkedHashSet<EditorLanguage>()
        fun loadWithIncludes(target: EditorLanguage): IGrammar? {
            if (!loaded.add(target)) return null
            target.includes.forEach { loadWithIncludes(it) }
            val bytes = File(assets, target.assetPath).readBytes()
            return registry.loadGrammar(
                object : GrammarDefinition {
                    override fun getName(): String = target.label
                    override fun getLanguageConfiguration(): String? = null
                    override fun getScopeName(): String = target.scopeName
                    override fun getGrammar(): IGrammarSource =
                        IGrammarSource.fromInputStream(ByteArrayInputStream(bytes), target.assetPath, Charsets.UTF_8)
                },
            )
        }
        return EditorGrammar(language, registry, loadWithIncludes(language) ?: error("语法没加载出来"))
    }

    private data class Token(val text: String, val color: String, val italic: Boolean)

    /** 真分一遍词：每个 token 的文本、主题里查到的前景色、是否斜体。 */
    private fun tokenize(grammar: EditorGrammar, model: ThemeModel, vararg lines: String): List<Token> {
        val out = mutableListOf<Token>()
        var state: IStateStack? = null
        for (line in lines) {
            val result = grammar.grammar.tokenizeLine2(line, state, Duration.ofSeconds(2))
            state = result.ruleStack
            val tokens = result.tokens as IntArray
            val count = tokens.size / 2
            for (i in 0 until count) {
                val start = tokens[2 * i]
                val end = if (i + 1 < count) tokens[2 * (i + 1)] else line.length
                val metadata = tokens[2 * i + 1]
                out += Token(
                    line.substring(start, end),
                    model.theme.getColor(EncodedTokenAttributes.getForeground(metadata)),
                    (EncodedTokenAttributes.getFontStyle(metadata) and 1) != 0,
                )
            }
        }
        return out
    }

    @Test
    fun `主题交给语法注册表后，关键字、函数、数字、注释各拿各的颜色`() {
        val grammar = load(EditorLanguage.KOTLIN)
        val model = EditorHighlighting.prepare(grammar, colors, dark = false)
        val tokens = tokenize(grammar, model, "fun main() { val x = 42 // comment")
        fun token(text: String) = tokens.single { it.text == text }
        assertEquals("关键字", "#CF222E", token("fun").color)
        assertEquals("函数名", "#8250DF", token("main").color)
        assertEquals("数字", "#0550AE", token("42").color)
        assertEquals("注释", "#6E7781", token("// comment").color)
        assertTrue("注释是斜体", token("// comment").italic)
    }

    @Test
    fun `主题没交给注册表时一个 token 都拿不到颜色`() {
        val grammar = load(EditorLanguage.KOTLIN)
        // 只建主题、不交给注册表 —— 603 起线上就是这副样子：分词照常，一个颜色都没有
        val model = EditorThemeRegistry.apply(colors, dark = false)
        val tokens = tokenize(grammar, model, "fun main() { val x = 42 // comment")
        assertTrue("没有主题时所有 token 都是默认色：$tokens", tokens.all { it.color.equals("@default", ignoreCase = true) })
    }

    @Test
    fun `挂高亮时走的是 prepare`() {
        val source = File("src/main/java/com/branchbase/editor/EditorHighlighting.kt").readText()
        assertTrue("attach 应经 prepare 把主题交给语法注册表", source.contains("val model = prepare(grammar, colors, dark)"))
        assertTrue("prepare 里应显式 setTheme", source.contains("grammar.registry.setTheme(model)"))
    }

    // ───────────────── XML 的 comments 规则（623） ─────────────────
    //
    // 上游 atom/language-xml 把 `end` / `name` 误放进了 `captures`，tm4e 的 `RawCaptures.getCapture`
    // 把字符串强转成规则，第一次分词就抛 `ClassCastException`；Ruby / PHP / Markdown 因 `includes`
    // 带了 XML 被连坐 —— 四个语种一打开就降级成无高亮。

    @Test
    fun `XML 注释拿到注释色`() {
        val grammar = load(EditorLanguage.XML)
        val model = EditorHighlighting.prepare(grammar, colors, dark = false)
        listOf("<!-- c -->", "<%-- c --%>").forEach { line ->
            val tokens = tokenize(grammar, model, line)
            assertTrue("$line 应整行是注释色：$tokens", tokens.isNotEmpty() && tokens.all { it.color == "#6E7781" })
        }
    }

    @Test
    fun `Ruby、PHP、Markdown 不再被 XML 连坐`() {
        listOf(
            EditorLanguage.RUBY to "def f(x) # c",
            EditorLanguage.PHP to "<?php function f(\$x) { return 1; } // c",
            EditorLanguage.MARKDOWN to "# Title",
        ).forEach { (language, line) ->
            val grammar = load(language)
            val model = EditorHighlighting.prepare(grammar, colors, dark = false)
            val tokens = tokenize(grammar, model, line)
            assertTrue("${language.name} 应有带颜色的 token：$tokens", tokens.any { it.color.startsWith("#") })
        }
    }

    // ───────────────── YAML（624） ─────────────────
    //
    // 603 打包的 YAML 语法只是个分发器：它 include 的 `source.yaml.1.2` / `source.yaml.embedded` 没随包，
    // 每个 token 只有 `source.yaml` 一个 scope；换成 Red Hat 的自包含语法。

    @Test
    fun `YAML 的键、值、数字、注释与块标量各有各的颜色`() {
        val grammar = load(EditorLanguage.YAML)
        val model = EditorHighlighting.prepare(grammar, colors, dark = false)
        val tokens = tokenize(
            grammar, model,
            "key: value # c", "num: 42", "flag: true", "block: |", "  line1", "  line2", "next: 1",
        )
        fun token(text: String) = tokens.single { it.text == text }
        assertEquals("键", "#0550AE", token("key").color)
        assertEquals("值", "#0A3069", token("value").color)
        assertEquals("注释", "#6E7781", token("# c").color)
        assertEquals("数字", "#0550AE", token("42").color)
        assertEquals("布尔", "#0550AE", token("true").color)
        assertEquals("块标量指示符", "#CF222E", token("|").color)
        assertEquals("块标量内容", "#0A3069", token("  line2").color)
        assertEquals("块标量之后的键仍是键色", "#0550AE", token("next").color)
    }

    // ───────────────── joni 不接受的 look-behind（625） ─────────────────
    //
    // Sora 的 tm4e 用 joni：look-behind 只能是定长的（各分支等长、不带变长量词、不带反向引用）。
    // 不满足的规则整条编译失败、被跳过，每次分词还往 logcat 打一条堆栈。下列规则原先都因此失效。

    // 注意：tm4e 的二进制 token 会把**相邻且颜色相同**的片段并成一个（`.cls`、`:hover`、`x.use` 各是一个），
    // 所以下面按并完之后的文本断言。

    @Test
    fun `C# 的 await 是关键字，点后面的 await 不是`() {
        val grammar = load(EditorLanguage.CSHARP)
        val model = EditorHighlighting.prepare(grammar, colors, dark = false)
        val tokens = tokenize(grammar, model, "var x = await Task.Delay(1);", "var y = t.await;")
        assertEquals("await 关键字", "#CF222E", tokens.single { it.text == "await" }.color)
        assertEquals("点后面的是成员、整段默认色（要是被当成关键字会单独切出来）", " t.await;", tokens.last().text)
        assertEquals("点后面的是成员，不是关键字", "@DEFAULT", tokens.last().color)
    }

    @Test
    fun `CSS 选择器拿到选择器 scope，属性与值不受影响`() {
        val grammar = load(EditorLanguage.CSS)
        val model = EditorHighlighting.prepare(grammar, colors, dark = false)
        val tokens = tokenize(grammar, model, ".cls > a:hover { margin: 0 }", "  color: blue;")
        fun token(text: String) = tokens.single { it.text == text }
        assertEquals("类选择器", "#8250DF", token(".cls").color)
        assertEquals("组合符", "#CF222E", token(">").color)
        assertEquals("伪类", "#8250DF", token(":hover").color)
        assertEquals("属性名", "#8250DF", token("margin").color)
        assertEquals("属性值", "#0550AE", token("0").color)
        assertEquals("没有选择器的属性行整行是默认色", "@DEFAULT", token("  color: blue;").color)
    }

    @Test
    fun `JS 与 TS 的 using 声明在分号处结束`() {
        listOf(EditorLanguage.JAVASCRIPT, EditorLanguage.TYPESCRIPT).forEach { language ->
            val grammar = load(language)
            val model = EditorHighlighting.prepare(grammar, colors, dark = false)
            val tokens = tokenize(grammar, model, "using x = getResource();", "x.use();")
            // 改前 end 编译失败（退化成 ^$），规则一路吃到空行，第二行的函数调用被吞进声明里、整行默认色
            assertEquals("${language.name} 第二行的函数调用", "#8250DF", tokens.single { it.text == "x.use" }.color)
        }
    }

    @Test
    fun `Markdown 的删除线拿到注释色`() {
        val grammar = load(EditorLanguage.MARKDOWN)
        val model = EditorHighlighting.prepare(grammar, colors, dark = false)
        val tokens = tokenize(grammar, model, "~~gone~~ here")
        assertEquals("删除线", "#6E7781", tokens.single { it.text == "~~gone~~" }.color)
        assertEquals("删除线之后的正文", "@DEFAULT", tokens.last().color)
    }

    @Test
    fun `挂高亮时调用方的表面色在 setColorScheme 之后给`() {
        // 配色方案要用 android.util.SparseIntArray，单测里造不出来，只能按源码钉住这两处（626）：
        // Sora 的 setColorScheme → attachEditor 会 colors.clear() 重铺，表面色必须在那之后给、且每次重铺都重刷。
        val source = File("src/main/java/com/branchbase/editor/EditorHighlighting.kt").readText()
        assertTrue(
            "表面色应在 setColorScheme 之后给",
            Regex("""editor\.setColorScheme\(scheme\)[\s\S]{0,160}?scheme\.applySurface\(it\)""").containsMatchIn(source),
        )
        assertTrue("换主题重铺时要重刷表面色", source.contains("surface?.let { applySurface(it) }"))
    }

    // ───────────────── 分析器泄漏（627） ─────────────────

    private class CountingThemeRegistry : ThemeRegistry() {
        var added = 0
        var removed = 0
        override fun addListener(listener: ThemeRegistry.ThemeChangeListener) {
            added++
            super.addListener(listener)
        }
        override fun removeListener(listener: ThemeRegistry.ThemeChangeListener) {
            removed++
            super.removeListener(listener)
        }
    }

    @Test
    fun `挂一次高亮只在主题注册表上登记一个分析器，销毁时摘掉`() {
        val grammar = load(EditorLanguage.KOTLIN)
        EditorHighlighting.prepare(grammar, colors, dark = false)
        val themes = CountingThemeRegistry()
        val language = SafeTextMateLanguage(grammar.grammar, grammar.registry, themes) {}
        // 父类构造器自建的那个分析器不登记（没人用、也没人销毁）；登记的只有安全分析器
        assertEquals("登记的监听者", 1, themes.added)
        language.destroy()
        assertEquals("销毁时摘掉的监听者", 1, themes.removed)
    }

    // ───────────────── 分析器真跑（632） ─────────────────

    @Test
    fun `分析器从空状态开始逐行分词，每行都出带颜色的 span`() {
        val grammar = load(EditorLanguage.KOTLIN)
        val model = EditorHighlighting.prepare(grammar, colors, dark = false)
        val language = SafeTextMateLanguage(grammar.grammar, grammar.registry, EditorThemeRegistry.registry()) {}
        // 经基类调用：基类的 state 是平台类型，传 null 编译得过；覆写里声明成非空的话这里当场抛 NPE
        val analyzer = language.getAnalyzeManager() as IncrementalAnalyzeManager<MyState, Span>
        // Sora 的 getInitialState() 返回 null：第一行就是带着空状态进来的
        var state: MyState? = null
        val spans = mutableListOf<Span>()
        listOf("fun main() {", "    val answer = 42 // 注释", "}").forEachIndexed { i, line ->
            // Sora 的分析循环喂进来的是它自己的行对象（ContentLine），不是 String
            val result = analyzer.tokenizeLine(ContentLine(line), state, i)
            state = result.state
            spans += result.spans ?: analyzer.generateSpansForLine(result)
        }
        assertTrue("三行都应分出 span", spans.isNotEmpty())
        // span 里带的是主题色号（前景色 id = 主题色号 + 255），不是颜色值
        val first = spans.first { it.column == 0 }
        assertEquals("fun 是关键字", "#CF222E", model.theme.getColor(first.foregroundColorId - 255))
        assertTrue("数字也带着色号", spans.any { it.foregroundColorId >= 256 })
    }
}
