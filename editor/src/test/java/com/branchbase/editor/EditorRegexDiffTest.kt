package com.branchbase.editor

import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻译层与 joni 的差分（versionCode 768）。
 *
 * joni 是 Oniguruma 的 Java 移植 —— 翻译层按 Oniguruma 的语义对齐，joni 拿来做逐条对照
 * （joni 的 `\w` `\d` `\s` `\b` 只认 ASCII，对照前按 [onigurumaCompat] 改写）。
 * 每个语种取 [LINES_PER_LANGUAGE] 行样本，语法里的每条正则（去重后）在每行上从三个起点各搜一次，
 * 比对「匹不匹配、从哪到哪、每个捕获组从哪到哪」。
 *
 * 含 `\G` 的式子比两遍：
 * - `\G` 在搜索起点成立（本工程的锚定变体 / 起点变体）—— 对 joni 从同一起点搜；
 * - `\G` 不成立（本工程的自由变体）—— 对 joni 把原文里的 `\G` 换成永不匹配后从同一起点搜。
 *
 * joni 编不过的 15 条不在比对之列：6 条是后顾里带 `\G` 或反向引用（其中 5 条 Oniguruma 自己认，`\G` = 搜索起点；
 * 剩下 1 条 Oniguruma 也编不过），9 条是后顾里带 `\b`（joni 不认后顾里再套后顾，Oniguruma 认）。
 * 这 15 条的期望值用 Oniguruma 6.9.10 实测核对过。
 */
class EditorRegexDiffTest {

    private val jdk = JavaUtilRegexEngine(Pattern.UNICODE_CASE)

    @Test
    fun `与 joni 在样本行上逐条对照`() {
        val skipped = LinkedHashSet<String>()
        val report = diff { ref, translated ->
            try {
                val source = onigurumaCompat(
                    stripComments(if (ref.kind == EditorRegexKind.TEMPLATE) substitute(ref.source) else ref.source),
                )
                val anchored = JoniRegex(source)
                val free = if (translated.hasMatchAnchor) JoniRegex(withoutMatchAnchor(source)) else null
                Baseline(anchored, free)
            } catch (e: Throwable) {
                skipped += "${ref.scope} ${ref.kind}：${e.javaClass.simpleName} ${e.message?.take(80)} ← ${ref.source.take(120)}"
                null
            }
        }
        println("joni 编不过而跳过 ${skipped.size} 条：")
        skipped.forEach { println("  $it") }
        assertEquals(
            "与 joni 不一致 ${report.mismatches.size} 处，前 40 处：\n" + report.mismatches.take(40).joinToString("\n"),
            0,
            report.mismatches.size,
        )
        assertEquals(15, skipped.size)
        assertTrue(skipped.all { it.contains("invalid pattern in look-behind") })
    }

    private class Baseline(val anchored: JoniRegex, val free: JoniRegex?)

    private class Report(val mismatches: List<String>)

    private fun diff(
        baseline: (EditorPatternRef, EditorTranslatedRegex) -> Baseline?,
    ): Report {
        val started = System.currentTimeMillis()
        val mismatches = ArrayList<String>()
        var pairs = 0
        var matched = 0
        var compared = 0
        val hit = HashSet<String>()
        for ((language, _) in EditorRegexFixtures.grammars) {
            val lines = EditorRegexFixtures.sampleLines(language, LINES_PER_LANGUAGE).map { it + "\n" }
            assertTrue("${language.label} 没有样本行", lines.isNotEmpty())
            val refs = EditorRegexFixtures.patterns
                .filter { it.scope == language.scopeName }
                .distinctBy { it.kind to it.source }
            for (ref in refs) {
                val translated = EditorRegexTranslator.translate(ref.source, ref.kind)
                if (translated.unsupported != null) continue
                val mine = ours(ref, translated)
                val theirs = baseline(ref, translated) ?: continue
                for (line in lines) {
                    for (from in starts(line)) {
                        pairs++
                        val a = mine(line, from, true)
                        val b = theirs.anchored.find(line, from)
                        compared++
                        if (a != null) {
                            matched++
                            hit += ref.source
                        }
                        if (!same(a, b)) mismatches += entry(ref, line, from, "G 成立", a, b)
                        val free = theirs.free ?: continue
                        pairs++
                        val c = mine(line, from, false)
                        val d = free.find(line, from)
                        compared++
                        if (c != null) {
                            matched++
                            hit += ref.source
                        }
                        if (!same(c, d)) mismatches += entry(ref, line, from, "G 不成立", c, d)
                    }
                }
            }
        }
        println(
            "joni：${EditorRegexFixtures.patterns.size} 条正则 × 样本行 × 起点 = $pairs 次搜索（实际比对 $compared 次），" +
                "匹配上 $matched 次，命中过样本的正则 ${hit.size} 条，" +
                "不一致 ${mismatches.size} 处，用时 ${System.currentTimeMillis() - started} ms",
        )
        return Report(mismatches)
    }

    private fun ours(
        ref: EditorPatternRef,
        translated: EditorTranslatedRegex,
    ): (String, Int, Boolean) -> IntArray? {
        val regex = EditorRegex(translated, jdk)
        return if (ref.kind == EditorRegexKind.TEMPLATE) {
            { line, from, allowG -> regex.findWithCaptures(line, from, true, allowG) { "x" } }
        } else {
            { line, from, allowG -> regex.find(line, from, true, allowG) }
        }
    }

    /** 三个起点：行首、行中间、 行尾（行尾是「文本末尾」，`^` 在那里不成立）。不落在代理对中间。 */
    private fun starts(line: String): List<Int> {
        var middle = line.length / 2
        if (middle > 0 && middle < line.length &&
            Character.isHighSurrogate(line[middle - 1]) && Character.isLowSurrogate(line[middle])
        ) {
            middle++
        }
        return listOf(0, middle, line.length).distinct()
    }

    private fun entry(
        ref: EditorPatternRef,
        line: String,
        from: Int,
        label: String,
        mine: IntArray?,
        theirs: IntArray?,
    ): String = "${ref.scope} ${ref.kind} /${ref.source.take(110)}/ on \"${line.trim().take(70)}\" from=$from（$label）" +
        "\n      本工程=${fmt(mine)}\n      joni=${fmt(theirs)}"

    private fun same(a: IntArray?, b: IntArray?): Boolean = when {
        a == null && b == null -> true
        a == null || b == null -> false
        else -> a.contentEquals(b)
    }

    private fun fmt(a: IntArray?): String {
        if (a == null) return "不匹配"
        val sb = StringBuilder()
        for (i in a.indices step 2) {
            if (i > 0) sb.append(' ')
            if (a[i] < 0) sb.append("(-)") else sb.append(a[i]).append('-').append(a[i + 1])
        }
        return sb.toString()
    }

    /** `end` / `while` 给 joni 的原文：把 `\N` 换成与本工程相同的占位文本 `x`（`\\` 成对跳过）。 */
    private fun substitute(source: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < source.length) {
            val c = source[i]
            if (c != '\\' || i + 1 >= source.length) {
                out.append(c)
                i++
                continue
            }
            val next = source[i + 1]
            when {
                next == '\\' -> { out.append("\\\\"); i += 2 }
                next == '0' -> { out.append(c).append(next); i += 2 }
                next.isDigit() -> {
                    var j = i + 1
                    while (j < source.length && source[j].isDigit()) j++
                    out.append('x')
                    i = j
                }
                else -> { out.append(c).append(next); i += 2 }
            }
        }
        return out.toString()
    }

    /**
     * 给 joni 的原文去掉 `(?#…)` 注释组：Oniguruma 在 x 模式里也认它，joni 的词法器却把 `(?#` 当成
     * `(?` 加一条行注释、报「多余的右括号」。
     */
    private fun stripComments(source: String): String = rewriteEscapes(source, dropComments = true) { _, _ -> null }

    /** 把原文里的 `\G` 换成永不匹配 —— joni 没有「`\G` 不成立」的开关，只能这样模拟。 */
    private fun withoutMatchAnchor(source: String): String =
        rewriteEscapes(source) { c, _ -> if (c == 'G') "(?!)" else null }

    private companion object {
        const val LINES_PER_LANGUAGE = 40
    }
}
