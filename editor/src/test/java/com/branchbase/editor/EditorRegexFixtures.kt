package com.branchbase.editor

import java.io.File

/** 24 个语法里的一条正则：哪个语法、什么用途、原文是什么。 */
internal data class EditorPatternRef(
    val scope: String,
    val kind: EditorRegexKind,
    val source: String,
)

/**
 * 正则翻译层的测试共用：把语法里的正则摊平、给每个语种取样本行。
 *
 * 样本行有两个来源：仓库自己的源码（Kotlin / Rust / Python / JS / Shell / YAML / Markdown / XML / JSON /
 * HTML / CSS / TOML），以及 `src/test/resources/highlight-samples` 里手写的小片段（其余 12 个语种）。
 * 不入库别处的代码。
 */
internal object EditorRegexFixtures {

    val grammars: Map<EditorLanguage, EditorGrammar> by lazy {
        EditorLanguage.entries.associateWith {
            EditorGrammarLoader.parse(File("src/main/assets/${it.assetPath}").readText())
        }
    }

    /** 全部正则，按语法文件里出现的顺序（6790 条）。 */
    val patterns: List<EditorPatternRef> by lazy {
        val out = ArrayList<EditorPatternRef>()
        for ((language, grammar) in grammars) {
            collect(grammar.patterns, language.scopeName, out)
            grammar.repository.values.forEach { collect(listOf(it), language.scopeName, out) }
            grammar.injections.values.forEach { collect(listOf(it), language.scopeName, out) }
        }
        out
    }

    /** 去重后的正则（同一份原文在语法里平均出现两次）。 */
    val uniquePatterns: List<EditorPatternRef> by lazy { patterns.distinctBy { it.kind to it.source } }

    private fun collect(rules: List<EditorRule>, scope: String, out: MutableList<EditorPatternRef>) {
        for (rule in rules) {
            when (rule) {
                is EditorRule.Match -> {
                    out += EditorPatternRef(scope, EditorRegexKind.MATCH, rule.regex)
                    rule.captures.forEach { collect(it.patterns, scope, out) }
                }
                is EditorRule.BeginEnd -> {
                    out += EditorPatternRef(scope, EditorRegexKind.MATCH, rule.begin)
                    rule.end?.let { out += EditorPatternRef(scope, EditorRegexKind.TEMPLATE, it) }
                    rule.beginCaptures.forEach { collect(it.patterns, scope, out) }
                    rule.endCaptures.forEach { collect(it.patterns, scope, out) }
                    collect(rule.patterns, scope, out)
                }
                is EditorRule.BeginWhile -> {
                    out += EditorPatternRef(scope, EditorRegexKind.MATCH, rule.begin)
                    out += EditorPatternRef(scope, EditorRegexKind.TEMPLATE, rule.whileRegex)
                    rule.beginCaptures.forEach { collect(it.patterns, scope, out) }
                    rule.whileCaptures.forEach { collect(it.patterns, scope, out) }
                    collect(rule.patterns, scope, out)
                }
                is EditorRule.Include -> {}
                is EditorRule.Group -> collect(rule.patterns, scope, out)
            }
        }
    }

    /** 每个语种取 [limit] 行不空的样本（太长的行截到 300 字符）。 */
    fun sampleLines(language: EditorLanguage, limit: Int): List<String> {
        val files = sampleFiles(language)
        if (files.isEmpty()) return emptyList()
        val perFile = (limit + files.size - 1) / files.size
        val lines = ArrayList<String>()
        for (file in files) {
            if (!file.isFile) continue
            val all = file.readLines().filter { it.isNotBlank() }
            // 在文件里等距取，而不是只取开头 —— 开头多是 package / import
            val step = (all.size / perFile).coerceAtLeast(1)
            all.filterIndexed { index, _ -> index % step == 0 }
                .take(perFile)
                .mapTo(lines) { if (it.length > 300) it.substring(0, 300) else it }
            if (lines.size >= limit) break
        }
        return lines.take(limit)
    }

    private fun sampleFiles(language: EditorLanguage): List<File> = when (language) {
        EditorLanguage.KOTLIN -> filesUnder("src/main/java/com/branchbase/editor", "kt", 6)
        EditorLanguage.RUST -> filesUnder("../core/src", "rs", 6)
        EditorLanguage.PYTHON -> filesUnder("../tools", "py", 4)
        EditorLanguage.JAVASCRIPT -> filesUnder("../translate/src/main/assets/translate", "js", 3)
        EditorLanguage.SHELL -> filesUnder("../tools", "sh", 4)
        EditorLanguage.JSON -> listOf(File("src/main/assets/textmate/grammars/cpp.tmLanguage.json"))
        EditorLanguage.YAML -> filesUnder("../.github/workflows", "yml", 4)
        EditorLanguage.TOML -> listOf(File("../gradle/libs.versions.toml"))
        EditorLanguage.HTML -> listOf(
            File("../site/index.html"),
            File("../docs/specs/prototypes/frequent-repos-card.html"),
        )
        EditorLanguage.CSS -> filesUnder("../translate/src/main/assets/translate", "css", 2)
        EditorLanguage.XML -> listOf(File("../app/src/main/res/values/strings.xml"))
        EditorLanguage.MARKDOWN -> filesUnder("../docs/specs", "md", 4)
        EditorLanguage.C -> snippet("c")
        EditorLanguage.CPP -> snippet("cpp")
        EditorLanguage.CSHARP -> snippet("cs")
        EditorLanguage.GO -> snippet("go")
        EditorLanguage.JAVA -> snippet("java")
        EditorLanguage.LUA -> snippet("lua")
        EditorLanguage.PHP -> snippet("php")
        EditorLanguage.RUBY -> snippet("ruby")
        EditorLanguage.SQL -> snippet("sql")
        EditorLanguage.SWIFT -> snippet("swift")
        EditorLanguage.TYPESCRIPT -> snippet("ts")
        EditorLanguage.DOCKERFILE -> snippet("dockerfile")
    }

    private fun snippet(name: String): List<File> = listOf(File("src/test/resources/highlight-samples/$name.txt"))

    private fun filesUnder(dir: String, extension: String, limit: Int): List<File> =
        File(dir).walkTopDown()
            .filter { it.isFile && it.extension == extension }
            .sortedBy { it.path }
            .take(limit)
            .toList()
}
