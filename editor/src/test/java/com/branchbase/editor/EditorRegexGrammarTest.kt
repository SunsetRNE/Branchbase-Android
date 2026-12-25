package com.branchbase.editor

import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 24 个语法里全部正则的翻译与编译（versionCode 768）。
 *
 * 数字都钉死：语料不变就不会动；哪天对不上，说明语法文件或翻译层变了。
 */
class EditorRegexGrammarTest {

    private val engine = JavaUtilRegexEngine(Pattern.UNICODE_CASE)

    @Test
    fun `只有 Ruby 那一条后顾长度无上限的式子翻不出来`() {
        val unsupported = EditorRegexFixtures.patterns.mapNotNull { ref ->
            EditorRegexTranslator.translate(ref.source, ref.kind).unsupported
                ?.let { "${ref.scope} ${ref.kind}：$it ← ${ref.source.take(120)}" }
        }
        assertEquals(
            listOf(
                "source.ruby MATCH：后顾长度无上限 ← " +
                    "(?<={|{\\s+|[^A-Za-z0-9_:@$]do|^do|[^A-Za-z0-9_:@$]do\\s+|^do\\s+)(\\|)",
            ),
            unsupported,
        )
    }

    @Test
    fun `全部变体在 JDK 上编译通过`() {
        assertEquals(emptyList<String>(), EditorRegexCompileCheck.failures(engine))
    }

    @Test
    fun `译文里没有 ICU 不认的写法`() {
        val bad = ArrayList<String>()
        for (ref in EditorRegexFixtures.uniquePatterns) {
            val translated = EditorRegexTranslator.translate(ref.source, ref.kind)
            if (translated.unsupported != null) continue
            for (allowA in listOf(true, false)) {
                for (mode in EditorRegexMode.entries) {
                    val text = translated.variant(allowA, mode)
                    if (text.isEmpty()) continue
                    val problem = icuProblem(text)
                    if (problem != null) bad += "${ref.scope} ${ref.kind} A=$allowA $mode：$problem ← ${ref.source.take(120)}"
                }
            }
        }
        assertEquals(emptyList<String>(), bad)
    }

    @Test
    fun `统计`() {
        val all = EditorRegexFixtures.patterns
        val unique = EditorRegexFixtures.uniquePatterns
        val translated = unique.map { EditorRegexTranslator.translate(it.source, it.kind) }
        // 6723 = 加载器口径（match 2968 + begin-end 1788×2 − XML 那条没有 end 的 + begin-while 90×2）；
        // 语法文件里另有 67 条正则藏在加载器不读的嵌套仓库项里
        assertEquals(6723, all.size)
        assertEquals(3188, unique.size)
        assertEquals(113, translated.count { it.hasStartAnchor })
        assertEquals(211, translated.count { it.hasMatchAnchor })
        assertEquals(89, translated.count { it.depthCapped })
        assertEquals(912, translated.maxOf { it.groupCount })
        assertEquals(11987, unique.maxOf { it.source.length })
        assertEquals(31737, translated.maxOf { t -> EditorRegexMode.entries.maxOf { t.variant(true, it).length } })
    }

    /**
     * 译文里不该有的写法；没有就返回 null。
     *
     * 真机 ICU 的编译核对在 771 的「高亮自检」里（JVM 上没有 ICU 可用），这里只做静态守卫：
     * 命名组、POSIX 类、`\G` / `\h`、i 以外的行内标志、没配对的 `}` —— 都是 ICU 编不过或语义与 JDK 不同的。
     */
    private fun icuProblem(text: String): String? {
        var i = 0
        var braces = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\') {
                val next = text.getOrNull(i + 1) ?: return "行尾孤立的反斜杠"
                if (next == 'G' || next == 'h' || next == 'H') return "不该有 \\$next"
                if (next == 'k') return "命名反向引用"
                i += 2
                continue
            }
            when (c) {
                '{' -> braces++
                '}' -> if (--braces < 0) return "裸的 }"
                '[' -> if (text.getOrNull(i + 1) == ':') return "POSIX 类"
                '(' -> if (text.getOrNull(i + 1) == '?') {
                    when (val next = text.getOrNull(i + 2)) {
                        '<' -> if (text.getOrNull(i + 3)?.let { it != '=' && it != '!' } == true) {
                            return "命名组"
                        } else if (quantified(text, i)) {
                            return "零宽断言带量词"
                        }
                        '\'', 'P' -> return "命名组"
                        's', 'm', 'x' -> return "行内标志 (?$next"
                        '-' -> if (text.getOrNull(i + 3) != 'i') return "行内标志 (?-"
                        '=', '!' -> if (quantified(text, i)) return "零宽断言带量词"
                        null -> return "空分组"
                    }
                }
            }
            i++
        }
        return null
    }

    /**
     * [start] 处的分组后面是不是直接跟了量词。
     *
     * ICU 不许零宽断言带量词（`(?!)?`、`(?=a)*` 都是语法错，JDK 肯编），772 之前递归封顶的占位
     * `(?!)` 就栽在这上面（真机自检：20008 份译文里 24 份编不过）。
     */
    private fun quantified(text: String, start: Int): Boolean {
        var depth = 0
        var i = start
        while (i < text.length) {
            when (text[i]) {
                '\\' -> i++
                '[' -> {
                    i++
                    while (i < text.length && text[i] != ']') {
                        if (text[i] == '\\') i++
                        i++
                    }
                }
                '(' -> depth++
                ')' -> if (--depth == 0) {
                    return text.getOrNull(i + 1)?.let { it == '*' || it == '+' || it == '?' || it == '{' } == true
                }
            }
            i++
        }
        return false
    }
}
