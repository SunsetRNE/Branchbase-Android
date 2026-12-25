package com.branchbase.editor

import java.util.regex.Pattern
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 正则翻译层的写法钉子（versionCode 768）。
 *
 * 两类：
 * - 译文长什么样 —— 逐条钉住，一个记号翻错后面全错；
 * - 翻完匹配得对不对 —— 用 JDK 引擎跑（传 `UNICODE_CASE`，让 `(?i)` 与 ICU 一样折全 Unicode）。
 */
class EditorRegexTranslatorTest {

    private val engine = JavaUtilRegexEngine(Pattern.UNICODE_CASE)

    private fun text(
        source: String,
        kind: EditorRegexKind = EditorRegexKind.MATCH,
        allowA: Boolean = true,
        allowG: Boolean = false,
    ): String = EditorRegexTranslator.translate(source, kind)
        .variant(allowA, if (allowG) EditorRegexMode.ANCHORED else EditorRegexMode.FREE)

    private fun reason(source: String, kind: EditorRegexKind = EditorRegexKind.MATCH): String? =
        EditorRegexTranslator.translate(source, kind).unsupported

    private fun regex(source: String, kind: EditorRegexKind = EditorRegexKind.MATCH) =
        EditorRegex(EditorRegexTranslator.translate(source, kind), engine)

    private fun find(source: String, text: String, from: Int = 0, allowA: Boolean = true, allowG: Boolean = false): IntArray? =
        regex(source).find(text, from, allowA, allowG)

    // ───────────────── 译文 ─────────────────

    @Test
    fun `字符类换成显式的 Unicode 写法`() {
        assertEquals("[\\p{IsAlphabetic}\\p{M}\\p{Nd}\\p{Pc}\\xB2\\xB3\\xB9\\xBC-\\xBE]+", text("\\w+"))
        assertEquals("[^\\p{IsAlphabetic}\\p{M}\\p{Nd}\\p{Pc}\\xB2\\xB3\\xB9\\xBC-\\xBE]", text("\\W"))
        assertEquals("[\\p{Nd}]", text("\\d"))
        assertEquals("[^\\p{Nd}]", text("\\D"))
        assertEquals("[\\p{IsWhite_Space}]", text("\\s"))
        assertEquals("[^\\p{IsWhite_Space}]", text("\\S"))
        assertEquals("[0-9a-fA-F]", text("\\h"))
        assertEquals("[^0-9a-fA-F]", text("\\H"))
        // POSIX 类按 Unicode 算（[[:alpha:]] 匹配汉字、[[:upper:]] 匹配 Ⅰ）
        assertEquals("[\\p{IsAlphabetic}]", text("[[:alpha:]]"))
        assertEquals("[[^\\p{IsAlphabetic}]]", text("[[:^alpha:]]"))
        assertEquals("[\\_\\p{IsAlphabetic}\\p{Nd}]", text("[_[:alnum:]]"))
        assertEquals("[^\\n]", text("."))
        // 类里的补集简写要套一层嵌套类，否则 [^…] 会把补集再取反一次
        assertEquals("[[^\\p{IsWhite_Space}]]", text("[\\S]"))
        assertEquals("[\\p{IsAlphabetic}\\p{M}\\p{Nd}\\p{Pc}\\xB2\\xB3\\xB9\\xBC-\\xBE[^\\p{IsWhite_Space}]]", text("[\\w\\S]"))
        // [\s\S] 是「任意字符」，原样留着
        assertEquals("[\\s\\S]", text("[\\s\\S]"))
    }

    @Test
    fun `词边界换成两个零宽断言`() {
        val word = "\\p{IsAlphabetic}\\p{M}\\p{Nd}\\p{Pc}\\xB2\\xB3\\xB9\\xBC-\\xBE"
        assertEquals("(?:(?<![$word])(?=[$word])|(?<=[$word])(?![$word]))", text("\\b"))
        assertEquals("(?:(?<=[$word])(?=[$word])|(?<![$word])(?![$word]))", text("\\B"))
    }

    @Test
    fun `行首行尾不依赖引擎的标志`() {
        // 行首后面还得有字符（joni 在文本末尾不认 ^）
        assertEquals("(?=[\\s\\S])(?:(?<![\\s\\S])|(?<=\\n))", text("^"))
        assertEquals("(?=\\n?\\z)", text("$"))
        assertEquals("(?=\\n?\\z)", text("\\Z"))
        assertEquals("\\z", text("\\z"))
    }

    @Test
    fun `A 与 G 按变体给`() {
        val g = EditorRegexTranslator.translate("\\G", EditorRegexKind.MATCH)
        assertTrue(g.hasMatchAnchor)
        assertEquals("[^\\s\\S]", g.variant(allowA = true, mode = EditorRegexMode.FREE))
        assertEquals("^", g.variant(allowA = true, mode = EditorRegexMode.ANCHORED))
        val a = EditorRegexTranslator.translate("\\A", EditorRegexKind.MATCH)
        assertTrue(a.hasStartAnchor)
        assertEquals("\\A", a.variant(allowA = true, mode = EditorRegexMode.FREE))
        assertEquals("[^\\s\\S]", a.variant(allowA = false, mode = EditorRegexMode.FREE))
        assertEquals("(?<![\\s\\S])", a.variant(allowA = true, mode = EditorRegexMode.ANCHORED))
        assertEquals("[^\\s\\S]", a.variant(allowA = false, mode = EditorRegexMode.ANCHORED))
        // 锚定变体里 region 的起点是 \G，真正的行首与 \A 只能认输入真正的开头
        assertEquals(
            "(?=[\\s\\S])(?:(?<![\\s\\S])|(?<=\\n))(?<![\\s\\S])^",
            text("^\\A\\G", allowA = true, allowG = true),
        )
        // 式首后顾里的 \G：多一份「只在起点求值」的起点变体
        val lead = EditorRegexTranslator.translate("(?<=\\G|\\.)x", EditorRegexKind.MATCH)
        assertTrue(lead.gInLeadingLookbehind)
        assertEquals("(?<=[^\\s\\S]|\\.)x", lead.variant(allowA = true, mode = EditorRegexMode.FREE))
        assertEquals("(?<=^|\\.)x", lead.variant(allowA = true, mode = EditorRegexMode.ANCHORED))
        assertEquals("(?<=(?:)|\\.)x", lead.variant(allowA = true, mode = EditorRegexMode.START))
        // 不在式首的后顾里带 \G：翻不出来
        assertEquals("后顾里的 \\G 不在式首", reason("a(?<=\\G)x"))
        assertEquals("后顾里的 \\G 不在式首", reason("(?<=\\G)*x"))
    }

    @Test
    fun `ICU 与 JDK 都不认的写法`() {
        assertEquals("a{0,2}", text("a{,2}"))
        assertEquals("\\{", text("{"))
        assertEquals("\\}", text("}"))
        assertEquals("\\]", text("]"))
        assertEquals("a{2,3}", text("a{2,3}"))
        assertEquals("a{2,}", text("a{2,}"))
    }

    @Test
    fun `字符类里的范围与连字符`() {
        assertEquals("[\\x61-\\x7A]", text("[a-z]"))
        assertEquals("[\\x00-\\x7F]", text("[\\x00-\\x7F]"))
        assertEquals("[\\x2B-\\x2D]", text("[+-\\-]"))
        assertEquals("[a\\-]", text("[a-]"))
        assertEquals("[\\-a]", text("[-a]"))
        assertEquals("[^\\x61-\\x7A]", text("[^a-z]"))
        assertEquals("[\\\\\\]]", text("[\\\\\\]]"))
        // 类里第一个字符就是 ]：按字面算
        assertEquals("[^\\]]", text("[^]]"))
        assertEquals("[\\]]", text("[]]"))
        assertEquals("[\\]a]", text("[]a]"))
    }

    @Test
    fun `命名组换成数字`() {
        assertEquals("(x)\\1", text("(?<a>x)\\k<a>"))
        assertEquals("(x)\\1", text("(?'a'x)\\k'a'"))
        assertEquals("(x)\\1", text("(?P<a>x)\\k<a>"))
        // 自引用：组已经开了，引用的是它自己
        assertEquals("(\\<(?:[^\\<\\>]|\\1)*\\>)", text("(?<a><(?:[^<>]|\\k<a>)*>)"))
        // 重名：取引用位置之前最后开的那个
        assertEquals("(x)(y)\\2", text("(?<a>x)(?<a>y)\\k<a>"))
        assertEquals("反向引用了不存在的命名组 a", reason("\\k<a>(?<a>x)"))
        assertEquals("反向引用了不存在的命名组 b", reason("(?<a>x)\\k<b>"))
    }

    @Test
    fun `数字转义`() {
        assertEquals("(a)\\1", text("(a)\\1"))
        assertEquals("\\x41", text("\\101"))
        assertEquals("\\x00", text("\\0"))
        assertEquals("\\x0A", text("\\12"))
        assertEquals("反向引用了不存在的组 \\2", reason("(a)\\2"))
        assertEquals("反向引用了不存在的组 \\8", reason("(a)\\8"))
    }

    @Test
    fun `子表达式调用就地展开`() {
        assertEquals("(x|y)(x|y)", text("(?<a>x|y)\\g<a>"))
        assertEquals("(x)(y)(x)", text("(x)(y)\\g<1>"))
        assertEquals("(a)(b)(b)", text("(a)(b)\\g<2>"))
        // 前向调用：组写在后面也行
        assertEquals("(x)(x)", text("\\g<a>(?<a>x)"))
        // 相对调用：\g<-1> 是此位置之前最后开的那个组
        assertEquals("(a)(b)(b)", text("(a)(b)\\g<-1>"))
        assertEquals("调用了不存在的组 9", reason("(a)\\g<9>"))
        assertEquals("调用了重名的命名组 a", reason("(?<a>x)(?<a>y)\\g<a>"))
        assertEquals("调用了不存在的命名组 b", reason("(?<a>x)\\g<b>"))
    }

    @Test
    fun `递归调用按层数封顶`() {
        val translated = EditorRegexTranslator.translate("(?<a>\\((?:[^()]|\\g<a>)*\\))", EditorRegexKind.MATCH)
        assertTrue(translated.depthCapped)
        assertEquals(1, translated.groupCount)
        val regex = EditorRegex(translated, engine)
        // 五层括号从行首一路匹配到行尾；第六层起只能从第二个括号开始（里面那五层）
        assertArrayEquals(intArrayOf(0, 11, 0, 11), regex.find("(((((x)))))", 0, true, false))
        assertArrayEquals(intArrayOf(1, 12, 1, 12), regex.find("((((((x))))))", 0, true, false))
        // 没有递归的式子不该被标成封顶
        assertTrue(!EditorRegexTranslator.translate("(a)\\g<1>", EditorRegexKind.MATCH).depthCapped)
    }

    @Test
    fun `永不匹配的占位不带零宽断言`() {
        // ICU 不许零宽断言带量词（(?!)?、(?!)*+ 一律是语法错），占位一律用「什么都不匹配」的字符类：
        // 带下限为 0 的量词时匹配空，其余永远匹配不上 —— 与 (?!) 的语义一样
        val capped = EditorRegexTranslator.translate("(a\\g<1>?)", EditorRegexKind.MATCH)
        assertTrue(capped.depthCapped)
        assertEquals("(a(a(a(a(a[^\\s\\S]?)?)?)?)?)", capped.variant(allowA = true, mode = EditorRegexMode.FREE))
        // 外层一组加四层内联：五个 a 之后是封顶的占位
        // 量词是 ?：占位匹配空，五个 a 吃完就完
        assertArrayEquals(intArrayOf(0, 5, 4, 5), regex("(a\\g<1>?)").find("aaaaaa", 0, true, false))
        // 量词是 *：占位匹配空，最里那层就等于一个 a，外面套着 * 时照样一个一个 a 地吃下去
        assertArrayEquals(intArrayOf(0, 6, 5, 6), regex("(a\\g<1>*)").find("aaaaaa", 0, true, false))
        assertArrayEquals(intArrayOf(0, 5, 4, 5), regex("(a\\g<1>*)").find("aaaaa", 0, true, false))
        // 下限为 1：封顶的那一层要吃一个不存在的字符，整条匹配不上
        assertNull(regex("(a\\g<1>+)").find("aaaaaa", 0, true, false))
        // 不成立的 \G 与 \A、负向前瞻里的组：后面跟量词也是同一个占位
        assertEquals("[^\\s\\S]b?", text("\\Gb?"))
        assertNull(find("\\Gb?", "ab", 1, allowG = false))
        assertEquals("[^\\s\\S]", text("\\A", allowA = false))
        assertEquals("(?!(a)b)c[^\\s\\S]*", text("(?!(a)b)c\\1*"))
        assertArrayEquals(intArrayOf(1, 2, -1, -1), find("(?!(a)b)c\\1*", "aca"))
        // 译文里不该再出现 (?!)：它是零宽断言，后面一旦跟量词 ICU 就编不过
        for (source in listOf("(a\\g<1>?)", "\\Gb?", "\\A", "(?!(a)b)c\\1*")) {
            assertTrue(source, !text(source).contains("(?!)"))
        }
    }

    @Test
    fun `x 模式自己展开`() {
        assertEquals("abd", text("(?x) a b # c\n d"))
        assertEquals("a\\x20b", text("(?x) a\\ b"))
        // 类里的空白与 # 是字面
        assertEquals("[a\\x20b\\#c]", text("(?x) [a b#c]"))
        // 注释里的右括号不算数
        assertEquals("ab", text("(?x)a#)\nb"))
        assertEquals("(?i)ab", text("(?xi) a b"))
        assertEquals("(?:ab)", text("(?x:a b)"))
        // 量词与原子之间的空白也吃掉
        assertEquals("a+b", text("(?x) a + b"))
    }

    @Test
    fun `标志`() {
        assertEquals("(?i)abc", text("(?i)abc"))
        assertEquals("(?i:a)b", text("(?i:a)b"))
        assertEquals("(?:ab)", text("(?-mix:ab)"))
        assertEquals("(?i)a(?-i)b", text("(?i)a(?-i)b"))
        assertEquals("x", text("(?#c)x"))
    }

    @Test
    fun `量词`() {
        assertEquals("a*+", text("a*+"))
        assertEquals("a+?", text("a+?"))
        assertEquals("a{2,3}+", text("a{2,3}+"))
        assertEquals("(?:a*)*", text("a**"))
        assertEquals("()*", text("()*"))
        assertEquals("(?>a|b)", text("(?>a|b)"))
        assertEquals("量词上限小于下限", reason("a{2,1}"))
        assertEquals("量词前没有可重复的内容", reason("*a"))
    }

    @Test
    fun `转义`() {
        assertEquals("\\n\\r\\t\\f", text("\\n\\r\\t\\f"))
        assertEquals("\\x0B\\x1B\\x07", text("\\v\\e\\a"))
        assertEquals("\\x41\\x0B\\x{10FFFF}", text("\\x41\\xB\\x{10FFFF}"))
        assertEquals("\\u200B\\cA\\x41", text("\\u200B\\cA\\o{101}"))
        assertEquals("\\.\\-\\/\\<\\>", text("\\.\\-\\/\\<\\>"))
        assertEquals("\\x20", text("\\ "))
        // joni 把这三个当字面
        assertEquals("N", text("\\N"))
        assertEquals("Q", text("\\Q"))
        assertEquals("E", text("\\E"))
        assertEquals("未知的转义 \\q", reason("\\q"))
    }

    @Test
    fun `属性`() {
        assertEquals("\\p{L}", text("\\p{L}"))
        assertEquals("\\P{L}", text("\\P{L}"))
        assertEquals("\\P{L}", text("\\p{^L}"))
        // POSIX 属性名（首字母大写）与 [[:print:]] / [[:alpha:]] 同义
        assertEquals("[\\p{L}\\p{M}\\p{N}\\p{P}\\p{S}\\p{Cf}\\p{Co}\\p{Zs}]", text("\\p{Print}"))
        assertEquals("[\\p{IsAlphabetic}]", text("\\p{Alpha}"))
        assertEquals("\\p{IsGreek}", text("\\p{Greek}"))
        assertEquals("\\p{sc=Han}", text("\\p{sc=Han}"))
    }

    @Test
    fun `absent 运算符`() {
        assertEquals("(?![\\s\\S]*(?:\\*\\/))[\\s\\S]*", text("(?~\\*/)"))
        // C# 的文档注释续行：\G + 「到行尾都不含 */」
        assertEquals(
            "[^\\s\\S]" + "(?=" + "(?![\\s\\S]*(?:\\*\\/))[\\s\\S]*" + "(?=\\n?\\z)" + ")",
            text("\\G(?=(?~\\*/)$)"),
        )
    }

    @Test
    fun `后顾里的字符类`() {
        // C# 语法里的真实写法：类里是转义的 ]，后面没有量词
        assertEquals("(?<=[\\_\\p{IsAlphabetic}\\p{Nd}\\>\\?\\]\\*])", text("(?<=[_[:alnum:]>?\\]*])"))
        // 量词没有上限的一律不认：Oniguruma 自己也不认「类* + 与类不相交的字符」这种写法
        assertEquals("后顾长度无上限", reason("(?<=[a-z]*]x)"))
        assertEquals("后顾长度无上限", reason("(?<=[a-z]*a)"))
    }

    @Test
    fun `end 与 while 的占位符`() {
        val template = text("((?<=\\1)|^)", EditorRegexKind.TEMPLATE)
        assertEquals("((?<=\\1)|(?=[\\s\\S])(?:(?<![\\s\\S])|(?<=\\n)))", template)
        assertEquals(
            "((?<=\\Q'''\\E)|(?=[\\s\\S])(?:(?<![\\s\\S])|(?<=\\n)))",
            fillEditorRegexTemplate(template) { if (it == 1) "'''" else null },
        )
        assertEquals(
            "((?<=)|(?=[\\s\\S])(?:(?<![\\s\\S])|(?<=\\n)))",
            fillEditorRegexTemplate(template) { null },
        )
        // \\1 是「反斜杠 + 1」，不是占位符
        assertEquals("\\\\1", fillEditorRegexTemplate(text("\\\\1", EditorRegexKind.TEMPLATE)) { "x" })
        assertEquals("end / while 里出现命名反向引用", reason("\\k<a>", EditorRegexKind.TEMPLATE))
        assertEquals("end / while 里出现子表达式调用", reason("\\g<1>", EditorRegexKind.TEMPLATE))
    }

    @Test
    fun `翻不出来的式子`() {
        assertEquals("条件组", reason("(?(1)a|b)"))
        assertEquals("字符类没有闭合", reason("[a"))
        assertEquals("字符类没有闭合", reason("[]"))
        assertEquals("字符类没有闭合", reason("[^]"))
        assertEquals("字符类里 - 的左边不是单个字符", reason("[\\w-z]"))
        assertEquals("字符类里的 &&（集合交）", reason("[a&&b]"))
        assertEquals("字符类里的 --（集合差）", reason("[a--b]"))
        assertEquals("多余的右括号", reason("a)"))
        assertEquals("分组没有闭合", reason("(a"))
        assertEquals("行尾孤立的反斜杠", reason("a\\"))
    }

    // ───────────────── 匹配 ─────────────────

    @Test
    fun `字符类按 Unicode 匹配`() {
        // 与 Oniguruma 一致：汉字算 \w、全角数字算 \d、NBSP 与全角空格算 \s
        assertArrayEquals(intArrayOf(0, 1), find("\\w", "é"))
        assertArrayEquals(intArrayOf(0, 1), find("\\w", "中"))
        assertArrayEquals(intArrayOf(0, 1), find("\\d", "１"))
        assertArrayEquals(intArrayOf(0, 1), find("\\s", "\u00A0"))
        assertArrayEquals(intArrayOf(0, 1), find("\\s", "\u3000"))
        assertNull(find("\\s", "\u200B"))
        assertNull(find("\\w", "©"))
        assertArrayEquals(intArrayOf(0, 1), find("\\w", "a"))
        assertArrayEquals(intArrayOf(0, 1), find("\\s", "\t"))
        // 词边界跟着 \w 走：汉字与字母都是「词字符」，中间没有边界
        assertArrayEquals(intArrayOf(2, 3), find("\\bx\\b", "é x é"))
        assertNull(find("\\bx\\b", "éxé"))
        assertNull(find("\\bx", "中x"))
        assertArrayEquals(intArrayOf(0, 1), find("\\b中", "中x"))
        // POSIX 类按 Unicode 算（与 Oniguruma 一致）
        assertArrayEquals(intArrayOf(0, 1), find("[[:alpha:]]", "é"))
        assertArrayEquals(intArrayOf(0, 1), find("[[:alpha:]]", "中"))
        assertArrayEquals(intArrayOf(0, 1), find("[[:upper:]]", "Ⅰ"))
        assertArrayEquals(intArrayOf(0, 1), find("[[:space:]]", "\u3000"))
        assertNull(find("[[:space:]]", "\u200B"))
        assertArrayEquals(intArrayOf(0, 1), find("[[:word:]]", "中"))
        assertArrayEquals(intArrayOf(0, 1), find("[[:punct:]]", "+"))
        assertArrayEquals(intArrayOf(0, 1), find("[[:punct:]]", "©"))
        assertNull(find("[[:print:]]", "\u007F"))
    }

    @Test
    fun `行首行尾与换行`() {
        assertArrayEquals(intArrayOf(0, 0), find("^", "a\nb"))
        assertArrayEquals(intArrayOf(2, 2), find("^", "a\nb", 2))
        assertArrayEquals(intArrayOf(2, 2), find("^", "a\nb", 1))
        assertNull(find("^", "ab", 1))
        // 文本末尾不算行首（joni 的 ^ 在末尾不成立）
        assertNull(find("^", "a\n", 2))
        assertNull(find("^$", "a\n"))
        assertNull(find("^", ""))
        assertArrayEquals(intArrayOf(2, 2), find("$", "ab\n"))
        assertArrayEquals(intArrayOf(3, 3), find("$", "ab\n", 3))
        // \r 不算行尾（Oniguruma 的 $ 只认 \n）
        assertArrayEquals(intArrayOf(3, 3), find("$", "ab\r\n"))
        // . 匹配 \r
        assertArrayEquals(intArrayOf(0, 1), find(".", "\r"))
        // 后顾看得穿搜索起点
        assertArrayEquals(intArrayOf(1, 2), find("(?<=a)b", "ab", 1))
        // 搜索起点不是行首
        assertNull(find("^b", "ab", 1))
    }

    @Test
    fun `G 只在锚定变体里成立`() {
        assertNull(find("\\Gb", "ab", 1, allowG = false))
        assertArrayEquals(intArrayOf(1, 2), find("\\Gb", "ab", 1, allowG = true))
        assertNull(find("\\Gb", "ab", 0, allowG = true))
        assertNull(find("\\A", "ab", 0, allowA = false))
        assertArrayEquals(intArrayOf(0, 0), find("\\A", "ab", 0, allowA = true))
        assertArrayEquals(intArrayOf(0, 0), find("\\A", "ab", 0, allowA = true, allowG = true))
        assertNull(find("\\A", "ab", 1, allowA = true, allowG = true))
        // \G 之外的分支照样能在后面匹配上：(?<!\G) 在起点不成立，往后一格就成立
        assertNull(find("(?<!\\G)x", "ax", 1, allowG = true))
        assertArrayEquals(intArrayOf(2, 3), find("(?<!\\G)x", "axx", 1, allowG = true))
        // \G 不成立时用「\G 永不匹配」的变体照常搜，不是整条跳过
        assertArrayEquals(intArrayOf(1, 2), find("\\Gx|b", "ab", 0, allowG = false))
        assertArrayEquals(intArrayOf(1, 2), find("\\Gx|b", "ab", 0, allowG = true))
        // 式首后顾里的 \G：起点处成立、往后一格就不成立
        assertArrayEquals(intArrayOf(1, 2), find("(?<=\\G)x", "axx", 1, allowG = true))
        assertArrayEquals(intArrayOf(2, 3), find("(?<=\\G)x", "axx", 2, allowG = true))
        assertNull(find("(?<=\\G)x", "axx", 0, allowG = true))
        assertNull(find("(?<=\\G)x", "axx", 1, allowG = false))
        assertArrayEquals(intArrayOf(2, 3), find("(?<=\\G|\\.)x", "a.xx", 1, allowG = true))
        assertArrayEquals(intArrayOf(3, 4), find("(?<=\\G|\\.)x", "a.xx", 3, allowG = true))
        // 只含后顾的式子：起点不成立、往后一格成立（空匹配）
        assertArrayEquals(intArrayOf(2, 2), find("(?<!\\G)", "ab", 1, allowG = true))
    }

    @Test
    fun `负向前瞻里的组报没参与`() {
        // joni 在负向前瞻失败后把捕获恢复成没参与；JDK 把里面刚捕获的留着
        assertNull(find("(?!(a)b)c\\1", "aca"))
        assertArrayEquals(intArrayOf(0, 1, -1, -1, 0, 1), find("(?!(a)b)c|(a)", "ac"))
        // 前瞻里面自己引用自己照常能用（若里面的 \1 被误伤成永不匹配，这条会在位置 0 就匹配上）
        assertArrayEquals(intArrayOf(2, 3, -1, -1), find("(?!(b)x\\1)b", "bxb"))
    }

    @Test
    fun `调用的捕获覆盖原来的捕获`() {
        assertArrayEquals(intArrayOf(0, 3, 2, 3, 1, 2), find("(x)(y)\\g<1>", "xyx"))
        assertArrayEquals(intArrayOf(0, 3, 1, 2, 0, 1), find("((a)|b)\\g<1>\\2", "abaa"))
        assertArrayEquals(intArrayOf(0, 2, 0, 1), find("(?<a>x|y)\\k<a>", "xx"))
        assertNull(find("(?<a>x|y)\\k<a>", "xy"))
    }

    @Test
    fun `end 与 while 填捕获文本`() {
        val regex = regex("((?<=\\1)|^)", EditorRegexKind.TEMPLATE)
        // 后顾里是捕获文本：从位置 1 起搜，填 b 就只在 b 之后的那一处成立（位置 2），填 c 在位置 3；
        // 没参与的组当空串（位置 1 成立）。行首那条分支在位置 0 就成立，所以从 1 起搜
        assertArrayEquals(intArrayOf(2, 2, 2, 2), regex.findWithCaptures("abc", 1, true, false) { if (it == 1) "b" else null })
        assertArrayEquals(intArrayOf(3, 3, 3, 3), regex.findWithCaptures("abc", 1, true, false) { if (it == 1) "c" else null })
        assertArrayEquals(intArrayOf(1, 1, 1, 1), regex.findWithCaptures("abc", 1, true, false) { null })
        // 捕获文本按字面匹配
        val literal = regex("\\1", EditorRegexKind.TEMPLATE)
        assertArrayEquals(intArrayOf(1, 4), literal.findWithCaptures("xa.by", 0, true, false) { "a.b" })
    }

    @Test
    fun `后顾长度无上限的式子整条放弃`() {
        // joni 与 ICU 都要求后顾的每个分支长度有上限；JDK 21 肯编译但语义不明，所以翻译层直接不认
        assertEquals("后顾长度无上限", reason("(?<={|{\\s+|^do\\s+)(\\|)"))
        assertEquals("后顾长度无上限", reason("(?<=\\s+)b"))
        val regex = regex("(?<={|{\\s+|^do\\s+)(\\|)")
        assertNull(regex.find("x { |", 0, true, false))
        assertEquals("后顾长度无上限", regex.unsupported)
        // 有上限的（哪怕长度可变）照常
        assertArrayEquals(intArrayOf(2, 3), find("(?<=a|bc)d", "bcd"))
    }
}
