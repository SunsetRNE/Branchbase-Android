package com.branchbase.editor

import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 高亮自检（versionCode 771，只在调试包里）：把 24 个语种在这台设备的正则引擎上跑一遍，回答三个问题。
 *
 * 1. 语法里的正则翻出来的译文，这台设备编不编得过（安卓底下是 ICU；768 只在 JDK 上编过）；
 * 2. 同样的样本，分出来的 token 与 JVM 上是不是逐行一致（每行一个摘要，对照 [EXPECTED_PATH]）；
 * 3. 每行多少微秒（冷一遍、热一遍）。
 *
 * 入口在壳的调试源集里（编辑器设置页的「高亮自检」）；这里只管跑与出报告，不碰界面。
 */
object EditorSelfCheck {

    /** 样本在调试资产里的目录：`<语种名小写>.txt`，逐行分词。 */
    const val SAMPLES_DIR = "textmate/samples"

    /** JVM 上录下来的每行摘要：每行一条 `<scopeName>\t<8 位十六进制> …`，`#` 开头的是说明。 */
    const val EXPECTED_PATH = "textmate/selfcheck-expected.txt"

    /**
     * [readAsset]：按路径读调试资产里的文本（设备上是 `AssetManager`，单测里是文件）。
     * [onProgress]：每换一个语种报一次进度，在调用线程上同步回调。
     */
    fun run(readAsset: (String) -> String, onProgress: (String) -> Unit = {}): EditorSelfCheckReport {
        val engine = JavaUtilRegexEngine()
        val expected = readExpected(readAsset)
        val languages = ArrayList<EditorSelfCheckLanguage>()
        val failures = ArrayList<EditorSelfCheckCompileFailure>()
        for (language in EditorLanguage.values()) {
            onProgress(language.label)
            // 与生产同一个口径（EditorSyntaxCache.load）：只把这个语种和它 include 的那几个语种放进注册表。
            // 以前 24 个全放进去，includes 表漏带一个语种时这里照样「一致」，真机上那一段却没有高亮。
            val registry = EditorSyntaxRegistry.fromSources(readSyntaxSources(language) { readAsset(it.assetPath) }, engine)
            val syntax = registry.get(language.scopeName)
            if (syntax == null) {
                languages += EditorSelfCheckLanguage(
                    language, 0, 0, 0, 0, 0, 0, emptyList(), expected[language.scopeName], null,
                    "注册表里没有 ${language.scopeName}",
                )
                continue
            }
            // 1) 这个语种用得到的每条正则、每份译文都在这台设备上编一遍
            val regexes = collectRegexes(syntax)
            var variants = 0
            for (regex in regexes) variants += checkRegex(language, regex, engine, failures)
            // 2) + 3) 样本冷一遍（连着正则编译）、热一遍
            val lines = splitLines(readAsset("$SAMPLES_DIR/${language.name.lowercase()}.txt"))
            try {
                val tokenizer = EditorTokenizer(syntax)
                val digests = ArrayList<Int>(lines.size)
                var tokens = 0
                var state: EditorStateStack? = null
                val coldStart = System.nanoTime()
                for (line in lines) {
                    val result = tokenizer.tokenize(line, state)
                    state = result.state
                    tokens += result.tokens.size
                    digests += digest(result)
                }
                val coldNanos = System.nanoTime() - coldStart
                state = null
                val warmStart = System.nanoTime()
                for (line in lines) state = tokenizer.tokenize(line, state).state
                val warmNanos = System.nanoTime() - warmStart
                val report = EditorSelfCheckLanguage(
                    language, regexes.size, variants, lines.size, tokens, coldNanos, warmNanos,
                    digests, expected[language.scopeName], null, null,
                )
                languages += report.copy(firstMismatchDump = report.firstMismatch?.let { dumpLine(tokenizer, lines, it) })
            } catch (e: RuntimeException) {
                languages += EditorSelfCheckLanguage(
                    language, regexes.size, variants, lines.size, 0, 0, 0, emptyList(),
                    expected[language.scopeName], null, "${e.javaClass.simpleName}: ${e.message}",
                )
            }
        }
        return EditorSelfCheckReport(languages, failures)
    }

    /** 一行分词结果（token + 行末状态深度）的摘要：FNV-1a 32 位。 */
    internal fun digest(result: EditorTokenizeResult): Int {
        var hash = -0x7ee3623b // 0x811c9dc5
        fun feed(text: String) {
            for (c in text) hash = (hash xor c.code) * 0x01000193
            hash = (hash xor 10) * 0x01000193
        }
        for (token in result.tokens) feed("${token.start}-${token.end} ${token.scopes.toList().joinToString(" ")}")
        feed("depth=${result.state.depth}")
        return hash
    }

    /** 把这次跑出来的每行摘要写成 [EXPECTED_PATH] 的格式（改了语法或分词器之后用它重新生成）。 */
    fun renderExpected(report: EditorSelfCheckReport): String {
        val out = StringBuilder()
        out.append("# 高亮自检的期望摘要：JVM 上用同一批样本录下来的每行 token 摘要（FNV-1a 32 位，8 位十六进制）。\n")
        out.append("# 改了语法或分词器之后，用 EditorSelfCheck.renderExpected 重新生成。\n")
        for (language in report.languages) {
            if (language.digests.isEmpty()) continue
            out.append(language.language.scopeName).append('\t')
            out.append(language.digests.joinToString(" ") { "%08x".format(it) })
            out.append('\n')
        }
        return out.toString()
    }

    // ───────────────── 内部 ─────────────────

    /** 分词器从这个语法里用得到的全部正则（`match` / `begin` / `end` / `while`），按对象去重。 */
    private fun collectRegexes(syntax: EditorSyntax): List<EditorRegex> = RegexCollector().apply { collect(syntax) }.regexes

    /** 沿展开后的规则树走一遍（规则、规则列表、捕获各自按对象去重，环不会来回走）。 */
    private class RegexCollector {
        private val seenRegexes = Collections.newSetFromMap(IdentityHashMap<EditorRegex, Boolean>())
        private val seenRules = Collections.newSetFromMap(IdentityHashMap<EditorCompiledRule, Boolean>())
        private val seenLists = Collections.newSetFromMap(IdentityHashMap<EditorPatternList, Boolean>())
        private val seenCaptures = Collections.newSetFromMap(IdentityHashMap<EditorCompiledCapture, Boolean>())

        val regexes = ArrayList<EditorRegex>()

        fun collect(syntax: EditorSyntax) = visitList(syntax.rootPatterns)

        private fun add(regex: EditorRegex?) {
            if (regex != null && seenRegexes.add(regex)) regexes.add(regex)
        }

        private fun visitList(list: EditorPatternList) {
            if (!seenLists.add(list)) return
            for (rule in list.get()) visitRule(rule)
        }

        private fun visitCaptures(captures: Array<EditorCompiledCapture?>?) {
            for (capture in captures ?: return) {
                if (capture != null && seenCaptures.add(capture)) visitList(capture.patterns)
            }
        }

        private fun visitRule(rule: EditorCompiledRule) {
            if (!seenRules.add(rule)) return
            add(rule.regex)
            when (rule) {
                is EditorMatchRule -> visitCaptures(rule.captures)
                is EditorBeginEndRule -> {
                    add(rule.end)
                    visitCaptures(rule.beginCaptures)
                    visitCaptures(rule.endCaptures)
                }
                is EditorBeginWhileRule -> {
                    add(rule.whileRegex)
                    visitCaptures(rule.beginCaptures)
                    visitCaptures(rule.whileCaptures)
                }
            }
            visitList(rule.patterns)
        }
    }

    /** 一条正则的每份译文都编一遍；编不过的记进 [failures]。返回编过的份数（同一份文本只编一次）。 */
    private fun checkRegex(
        language: EditorLanguage,
        regex: EditorRegex,
        engine: EditorRegexEngine,
        failures: MutableList<EditorSelfCheckCompileFailure>,
    ): Int {
        val translated = regex.translated
        val role = if (translated.kind == EditorRegexKind.TEMPLATE) "end/while" else "match/begin"
        if (translated.unsupported != null) {
            failures += EditorSelfCheckCompileFailure(language, translated.source, role, "", "翻不出来：" + translated.unsupported)
            return 0
        }
        val compiled = HashSet<String>()
        for (allowA in listOf(false, true)) {
            for (mode in EditorRegexMode.values()) {
                val text = translated.variant(allowA, mode)
                if (text.isEmpty() || !compiled.add(text)) continue
                // `end` / `while` 的译文里 `\N` 是占位符，运行时才换成捕获文本；这里换成一个占位值再编
                val source = if (translated.kind == EditorRegexKind.TEMPLATE) fillEditorRegexTemplate(text) { "x" } else text
                try {
                    engine.compile(source)
                } catch (e: RuntimeException) {
                    failures += EditorSelfCheckCompileFailure(
                        language, translated.source, role, text,
                        "编译失败（${if (allowA) "首行" else "非首行"}，${mode.name}）：" + (e.message ?: e.javaClass.simpleName),
                    )
                }
            }
        }
        return compiled.size
    }

    private fun readExpected(readAsset: (String) -> String): Map<String, List<Int>> {
        val text = try {
            readAsset(EXPECTED_PATH)
        } catch (e: RuntimeException) {
            return emptyMap()
        }
        val out = HashMap<String, List<Int>>()
        for (line in text.split('\n')) {
            if (line.isBlank() || line.startsWith("#")) continue
            val tab = line.indexOf('\t')
            if (tab <= 0) continue
            val digests = line.substring(tab + 1).split(' ').filter { it.isNotEmpty() }.map { it.toLong(16).toInt() }
            out[line.substring(0, tab)] = digests
        }
        return out
    }

    private fun splitLines(text: String): List<String> {
        val lines = text.replace("\r\n", "\n").split('\n')
        return if (lines.isNotEmpty() && lines.last().isEmpty()) lines.dropLast(1) else lines
    }

    /** 重放到第 [index] 行（0 起），把那一行这台设备分出来的 token 摊成一行字。 */
    private fun dumpLine(tokenizer: EditorTokenizer, lines: List<String>, index: Int): String {
        var state: EditorStateStack? = null
        var result: EditorTokenizeResult? = null
        for (i in 0..index) {
            result = tokenizer.tokenize(lines[i], state)
            state = result.state
        }
        val tokens = result?.tokens ?: return ""
        return tokens.joinToString("；") { "${it.start}-${it.end} ${it.scopes.toList().joinToString(" ")}" }
    }
}

/** 自检报告：每个语种一行结果 + 编不过 / 翻不出来的正则清单。 */
data class EditorSelfCheckReport(
    val languages: List<EditorSelfCheckLanguage>,
    val compileFailures: List<EditorSelfCheckCompileFailure>,
) {
    val regexCount: Int get() = languages.sumOf { it.regexCount }
    val variantCount: Int get() = languages.sumOf { it.variantCount }
    val totalLines: Int get() = languages.sumOf { it.lines }
    val totalTokens: Int get() = languages.sumOf { it.tokens }

    /** 有没有期望摘要可比（调试资产里带着 [EditorSelfCheck.EXPECTED_PATH] 才有）。 */
    val hasExpected: Boolean get() = languages.any { it.expected != null }

    /** 与 JVM 上对不上的行数。 */
    val mismatchedLines: Int get() = languages.sumOf { it.mismatches }

    val coldMicrosPerLine: Long get() = micros(languages.sumOf { it.coldNanos })
    val warmMicrosPerLine: Long get() = micros(languages.sumOf { it.warmNanos })

    private fun micros(nanos: Long): Long = if (totalLines == 0) 0 else nanos / 1000 / totalLines

    /** 摊成给人看的文字（界面直接显示这一份）。 */
    fun render(): String {
        val out = StringBuilder()
        out.append("高亮自检：").append(languages.size).append(" 个语种\n")
        val untranslatable = compileFailures.count { it.error.startsWith("翻不出来") }
        val broken = compileFailures.size - untranslatable
        out.append("正则 ").append(regexCount).append(" 条（分词器用得到的），译文 ").append(variantCount)
            .append(" 份；编不过 ").append(broken).append(" 条，翻不出来 ").append(untranslatable).append(" 条\n")
        out.append("样本 ").append(totalLines).append(" 行 / ").append(totalTokens).append(" 个 token：冷 ")
            .append(coldMicrosPerLine).append(" µs/行，热 ").append(warmMicrosPerLine).append(" µs/行\n")
        out.append(
            when {
                !hasExpected -> "没有期望摘要可比（资产里缺 ${EditorSelfCheck.EXPECTED_PATH}）\n"
                mismatchedLines == 0 -> "与 JVM 上逐行比对：$totalLines 行全对\n"
                else -> "与 JVM 上逐行比对：$mismatchedLines 行对不上\n"
            },
        )
        out.append('\n')
        for (language in languages) {
            val verdict = when {
                language.error != null -> "出错"
                language.expected == null -> "未比对"
                language.mismatches == 0 -> "一致"
                else -> "不一致 " + language.mismatches + " 行"
            }
            out.append('[').append(verdict).append("] ").append(language.language.label)
                .append("（").append(language.language.scopeName).append("）")
                .append("  正则 ").append(language.regexCount)
                .append("  行 ").append(language.lines)
                .append("  token ").append(language.tokens)
                .append("  冷 ").append(language.coldMicrosPerLine).append(" µs/行")
                .append("  热 ").append(language.warmMicrosPerLine).append(" µs/行\n")
            if (language.error != null) out.append("    ").append(language.error).append('\n')
        }
        if (compileFailures.isNotEmpty()) {
            out.append("\n编不过 / 翻不出来的正则：\n")
            for (failure in compileFailures) {
                out.append("  ").append(failure.language.scopeName).append("  ").append(failure.role).append("  ")
                    .append(oneLine(failure.source)).append('\n')
                out.append("    ").append(oneLine(failure.error)).append('\n')
                if (failure.variant.isNotEmpty()) out.append("    译文：").append(oneLine(failure.variant)).append('\n')
            }
        }
        val mismatched = languages.filter { it.firstMismatch != null }
        if (mismatched.isNotEmpty()) {
            out.append("\n与 JVM 上对不上的行（这台设备分出来的 token）：\n")
            for (language in mismatched) {
                out.append("  ").append(language.language.scopeName).append(" 第 ").append(language.firstMismatch!! + 1)
                    .append(" 行：").append(oneLine(language.firstMismatchDump ?: "")).append('\n')
            }
        }
        return out.toString()
    }

    private fun oneLine(text: String): String {
        val flat = text.replace('\n', ' ').replace('\r', ' ')
        return if (flat.length <= 300) flat else flat.take(300) + "…"
    }
}

/** 一个语种的自检结果。 */
data class EditorSelfCheckLanguage(
    val language: EditorLanguage,
    /** 分词器用得到的正则条数。 */
    val regexCount: Int,
    /** 编译过的译文份数。 */
    val variantCount: Int,
    val lines: Int,
    val tokens: Int,
    val coldNanos: Long,
    val warmNanos: Long,
    /** 每一行的 token 摘要。 */
    val digests: List<Int>,
    /** JVM 上录下来的每行摘要；没有可比时是 null。 */
    val expected: List<Int>?,
    /** 第一个对不上的行上这台设备分出来的 token；没有对不上的行时是 null。 */
    val firstMismatchDump: String?,
    /** 这个语种跑的时候抛了什么；跑完了是 null。 */
    val error: String?,
) {
    val coldMicrosPerLine: Long get() = if (lines == 0) 0 else coldNanos / 1000 / lines
    val warmMicrosPerLine: Long get() = if (lines == 0) 0 else warmNanos / 1000 / lines

    /** 与 JVM 上对不上的行数；没有期望摘要可比时是 0。 */
    val mismatches: Int
        get() {
            val want = expected ?: return 0
            val common = min(digests.size, want.size)
            var count = abs(digests.size - want.size)
            for (i in 0 until common) if (digests[i] != want[i]) count++
            return count
        }

    /** 第一个对不上的行（0 起）；全都对得上或没有期望摘要时是 null。 */
    val firstMismatch: Int?
        get() {
            val want = expected ?: return null
            for (i in 0 until max(digests.size, want.size)) {
                if (digests.getOrNull(i) != want.getOrNull(i)) return i
            }
            return null
        }
}

/** 一条编不过（或翻不出来）的正则。 */
data class EditorSelfCheckCompileFailure(
    val language: EditorLanguage,
    /** 语法文件里的原文。 */
    val source: String,
    /** `match/begin` 还是 `end/while`。 */
    val role: String,
    /** 出问题的那份译文；翻不出来时是空串。 */
    val variant: String,
    val error: String,
)
