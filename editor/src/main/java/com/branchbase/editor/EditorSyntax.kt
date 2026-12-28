package com.branchbase.editor

import java.util.Collections
import java.util.IdentityHashMap
import org.json.JSONException

/**
 * 编译过的语法（versionCode 769）：`include` 解析 + 正则编译，分词器在这上面跑。
 *
 * 767 的 [EditorGrammar] 是纯数据（正则还是原文、`include` 还是引用串）；这一层把它变成能直接匹配的结构：
 * - 每条实体规则一个 [EditorCompiledRule]：正则翻好（[EditorRegexTranslator]），按变体惰性编译（[EditorRegex]）；
 * - `include` 在「要扫这一层的子规则」时才展开（[EditorPatternList]），环在展开处截断；
 * - 别的语法按 `scopeName` 引用（HTML 里的 `source.js`、Markdown 围栏块里的 `source.python`……），
 *   清单里没带的引用展开成空 —— 那一段只是不高亮。
 *
 * 两条边界：
 * - `injections` 不实现（清单 §5.2 明确不在这一批）。
 * - 规则里的子规则全展开成空时（引用的语法没带），规则本身照常留着 —— begin-end 仍然成对，只是里面没有子规则。
 */
internal class EditorSyntax internal constructor(
    val scopeName: String,
    internal val grammar: EditorGrammar,
    internal val registry: EditorSyntaxRegistry,
    /** 引用这个语法的那一个（`$base`）；顶层加载时为 null。 */
    private val base: EditorSyntax?,
    val engine: EditorRegexEngine,
) {

    private val compiled = IdentityHashMap<EditorRule, EditorCompiledRule>()

    /** 顶层 `patterns`。 */
    val rootPatterns = EditorPatternList(this, grammar.patterns, grammar.repository)

    /** 每个 token 最外层的作用域：语法自己的 `scopeName`。 */
    val rootScopes: EditorScopeStack = EditorScopeStack.EMPTY.push(listOf(scopeName))

    /** 文件第一行的起始状态。第一次分词时才展开顶层规则 —— 构造时不能展开：互相引用的两个语法会来回构造个没完。 */
    val rootState: EditorStateStack by lazy { EditorStateStack.root(this) }

    private val rootKey = Any()

    /**
     * 展开一组原始规则：容器（只有 `patterns` 的）与 `include` 就地摊平，实体规则编译成 [EditorCompiledRule]。
     *
     * 只在 [EditorPatternList.get] 里调（拿着注册表的锁）。
     */
    internal fun expand(rules: List<EditorRule>, repository: Map<String, EditorRule>): List<EditorCompiledRule> {
        val out = ArrayList<EditorCompiledRule>(rules.size)
        val visiting = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        for (rule in rules) expandRule(rule, out, visiting, repository)
        return out
    }

    private fun expandRule(rule: EditorRule, out: MutableList<EditorCompiledRule>, visiting: MutableSet<Any>, repository: Map<String, EditorRule>) {
        when (rule) {
            is EditorRule.Include -> expandReference(rule.reference, out, visiting, repository)
            is EditorRule.Group -> if (visiting.add(rule)) {
                try {
                    // 容器自己又套的那层 repository 先查，查不到再回落到外层（versionCode 826，与 TextMate 引擎一致）。
                    // 合并顺序：外层在前、套的那层在后 —— `Map.plus` 是右边的覆盖左边的，同名时套的那层说了算。
                    val scope = if (rule.repository.isEmpty()) repository else repository + rule.repository
                    for (child in rule.patterns) expandRule(child, out, visiting, scope)
                } finally {
                    visiting.remove(rule)
                }
            }
            else -> out += compile(rule, repository)
        }
    }

    private fun expandReference(reference: String, out: MutableList<EditorCompiledRule>, visiting: MutableSet<Any>, repository: Map<String, EditorRule>) {
        when {
            reference == "\$self" -> expandRoot(this, out, visiting)
            reference == "\$base" -> expandRoot(base ?: this, out, visiting)
            reference.startsWith("#") -> expandEntry(this, reference.substring(1), out, visiting, repository)
            else -> {
                val hash = reference.indexOf('#')
                val scope = if (hash < 0) reference else reference.substring(0, hash)
                val external = registry.syntaxFor(scope, this) ?: return
                if (hash < 0) {
                    expandRoot(external, out, visiting)
                } else {
                    expandEntry(external, reference.substring(hash + 1), out, visiting, external.grammar.repository)
                }
            }
        }
    }

    private fun expandRoot(syntax: EditorSyntax, out: MutableList<EditorCompiledRule>, visiting: MutableSet<Any>) {
        if (!visiting.add(syntax.rootKey)) return
        try {
            for (rule in syntax.grammar.patterns) syntax.expandRule(rule, out, visiting, syntax.grammar.repository)
        } finally {
            visiting.remove(syntax.rootKey)
        }
    }

    private fun expandEntry(syntax: EditorSyntax, name: String, out: MutableList<EditorCompiledRule>, visiting: MutableSet<Any>, repository: Map<String, EditorRule>) {
        val target = repository[name] ?: return
        // 仓库项本身只是个 include 时（`#a` 指向 `{"include": "#b"}`）要防环；容器与实体规则在 expandRule 里处理
        if (target is EditorRule.Include) {
            if (!visiting.add(target)) return
            try {
                syntax.expandRule(target, out, visiting, repository)
            } finally {
                visiting.remove(target)
            }
        } else {
            syntax.expandRule(target, out, visiting, repository)
        }
    }

    /**
     * 一条实体规则 → 编译结果（按规则对象缓存：同一个仓库项被引用十处也只编译一次）。
     *
     * [repository]：这条规则所在那层的 `repository` —— 它的子规则与捕获里挂的子规则里 `#名字` 就按这一层解析
     * （容器自己又套的那层先查，再回落到外层；versionCode 826）。一条规则在语法树里只占一个位置，所在的那层是固定的。
     */
    private fun compile(rule: EditorRule, repository: Map<String, EditorRule>): EditorCompiledRule {
        compiled[rule]?.let { return it }
        val result = when (rule) {
            is EditorRule.Match -> EditorMatchRule(
                syntax = this,
                regex = regex(rule.regex, EditorRegexKind.MATCH),
                name = scopes(rule.name),
                contentName = scopes(rule.contentName),
                captures = captures(rule.captures, repository),
            )
            is EditorRule.BeginEnd -> EditorBeginEndRule(
                syntax = this,
                begin = regex(rule.begin, EditorRegexKind.MATCH),
                end = rule.end?.let { regex(it, EditorRegexKind.TEMPLATE) },
                name = scopes(rule.name),
                contentName = scopes(rule.contentName),
                beginCaptures = captures(rule.beginCaptures, repository),
                endCaptures = captures(rule.endCaptures, repository),
                patterns = EditorPatternList(this, rule.patterns, repository),
                applyEndPatternLast = rule.applyEndPatternLast,
            )
            is EditorRule.BeginWhile -> EditorBeginWhileRule(
                syntax = this,
                begin = regex(rule.begin, EditorRegexKind.MATCH),
                whileRegex = regex(rule.whileRegex, EditorRegexKind.TEMPLATE),
                name = scopes(rule.name),
                contentName = scopes(rule.contentName),
                beginCaptures = captures(rule.beginCaptures, repository),
                whileCaptures = captures(rule.whileCaptures, repository),
                patterns = EditorPatternList(this, rule.patterns, repository),
            )
            is EditorRule.Include, is EditorRule.Group -> error("容器与 include 在展开时就地摊平，不进编译缓存")
        }
        compiled[rule] = result
        return result
    }

    private fun regex(source: String, kind: EditorRegexKind): EditorRegex =
        EditorRegex(EditorRegexTranslator.translate(source, kind), engine)

    private companion object {

        /**
         * 作用域名可以写成 `a, b`（逗号分隔的几个）；一个名字里用空格隔开的几个作用域（`a.b.c x.y.z`）
         * 各自压一层（versionCode 823，与 TextMate 引擎一致）；空串当没有。
         */
        fun scopes(text: String?): List<String> = when {
            text.isNullOrEmpty() -> emptyList()
            ',' !in text && ' ' !in text -> listOf(text)
            else -> text.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        }

        val EMPTY_CAPTURES: Array<EditorCompiledCapture?> = arrayOfNulls(0)
    }

    /** 捕获表 → 按组号排的数组（没写的组是 null）。 */
    private fun captures(list: List<EditorCapture>, repository: Map<String, EditorRule>): Array<EditorCompiledCapture?> {
        if (list.isEmpty()) return EMPTY_CAPTURES
        val out = arrayOfNulls<EditorCompiledCapture>(list.maxOf { it.index } + 1)
        for (capture in list) {
            out[capture.index] = EditorCompiledCapture(
                index = capture.index,
                name = scopes(capture.name),
                contentName = scopes(capture.contentName),
                patterns = EditorPatternList(this, capture.patterns, repository),
            )
        }
        return out
    }
}

/**
 * 一组子规则（规则的 `patterns`、捕获里挂的 `patterns`、语法的顶层 `patterns`），第一次用到时才展开。
 *
 * 展开结果按「原始规则对象」缓存；同一条规则被多处引用时拿到的是同一份编译结果。
 * 展开时遇到的环（`a` 的子规则里套着 `b`、`b` 的子规则里又套着 `a`，或 `$self` 套着自己）在
 * [EditorSyntax.expand] 里按对象截断。一组只展开一次：展开过程中不会再问到别的组
 * （`expand` 只摊平容器与 `include`、编译实体规则，不调用 [get]）。
 */
internal class EditorPatternList(
    private val owner: EditorSyntax,
    private val raw: List<EditorRule>,
    /** 这一组子规则所在那层的 `repository`（`#名字` 按它解析；versionCode 826）。 */
    private val repository: Map<String, EditorRule> = emptyMap(),
) {

    @Volatile
    private var resolved: List<EditorCompiledRule>? = null

    val isEmpty: Boolean get() = raw.isEmpty()

    fun get(): List<EditorCompiledRule> {
        if (raw.isEmpty()) return emptyList()
        resolved?.let { return it }
        // 所有语法的展开共用注册表上的一把锁：互相引用的两个语法不会各拿一把锁互相等
        synchronized(owner.registry.lock) {
            resolved?.let { return it }
            val out = owner.expand(raw, repository)
            resolved = out
            return out
        }
    }
}

/** 编译过的捕获：自己的作用域 + 可能挂着的子规则。 */
internal class EditorCompiledCapture(
    val index: Int,
    val name: List<String>,
    val contentName: List<String>,
    val patterns: EditorPatternList,
)

/** 编译过的规则（[EditorSyntax] 产出的三种形态）。 */
internal sealed class EditorCompiledRule {
    abstract val syntax: EditorSyntax
    abstract val name: List<String>
    abstract val contentName: List<String>

    /** 规则自己的正则：`match` 或 `begin`。 */
    abstract val regex: EditorRegex

    /** 规则里的子规则。 */
    abstract val patterns: EditorPatternList
}

/** `{"match": …}`。 */
internal class EditorMatchRule(
    override val syntax: EditorSyntax,
    override val regex: EditorRegex,
    override val name: List<String>,
    override val contentName: List<String>,
    val captures: Array<EditorCompiledCapture?>,
) : EditorCompiledRule() {
    override val patterns: EditorPatternList = EditorPatternList(syntax, emptyList())
}

/** `{"begin": …, "end": …}`。 */
internal class EditorBeginEndRule(
    override val syntax: EditorSyntax,
    val begin: EditorRegex,
    /** `end`；语法文件里没写时是 null —— 进去就出不来。 */
    val end: EditorRegex?,
    override val name: List<String>,
    override val contentName: List<String>,
    val beginCaptures: Array<EditorCompiledCapture?>,
    val endCaptures: Array<EditorCompiledCapture?>,
    override val patterns: EditorPatternList,
    /** 先试子规则，都不中才试 `end`。 */
    val applyEndPatternLast: Boolean,
) : EditorCompiledRule() {
    override val regex: EditorRegex get() = begin
}

/** `{"begin": …, "while": …}`：每行开头拿 `while` 问一次，不中就退出来。 */
internal class EditorBeginWhileRule(
    override val syntax: EditorSyntax,
    val begin: EditorRegex,
    val whileRegex: EditorRegex,
    override val name: List<String>,
    override val contentName: List<String>,
    val beginCaptures: Array<EditorCompiledCapture?>,
    val whileCaptures: Array<EditorCompiledCapture?>,
    override val patterns: EditorPatternList,
) : EditorCompiledRule() {
    override val regex: EditorRegex get() = begin
}

/**
 * 语法注册表：按 `scopeName` 找编译过的语法。
 *
 * 一个语法被别的语法引用时（HTML 里的 `source.js`），按「被谁引用」再开一个实例 —— 只有语法自己用到
 * `$base` 时才需要（24 个语法里一个都没有），用不到就共用不带 `base` 的那一份。
 */
internal class EditorSyntaxRegistry(
    grammars: Map<String, EditorGrammar>,
    val engine: EditorRegexEngine = JavaUtilRegexEngine(),
) {

    internal val lock = Any()

    private val grammars = LinkedHashMap(grammars)
    private val plain = HashMap<String, EditorSyntax>()
    private val based = HashMap<String, EditorSyntax>()
    private val usesBase = HashMap<String, Boolean>()

    /** 顶层加载一个语法；清单里没有这个 `scopeName` 时返回 null。 */
    fun get(scopeName: String): EditorSyntax? = syntaxFor(scopeName, null)

    internal fun syntaxFor(scopeName: String, includer: EditorSyntax?): EditorSyntax? = synchronized(lock) {
        val grammar = grammars[scopeName] ?: return null
        if (includer == null || !usesBase(grammar)) {
            plain.getOrPut(scopeName) { EditorSyntax(scopeName, grammar, this, null, engine) }
        } else {
            based.getOrPut("$scopeName|${includer.scopeName}") { EditorSyntax(scopeName, grammar, this, includer, engine) }
        }
    }

    private fun usesBase(grammar: EditorGrammar): Boolean = usesBase.getOrPut(grammar.scopeName) {
        val pending = ArrayDeque<EditorRule>()
        pending.addAll(grammar.patterns)
        pending.addAll(grammar.repository.values)
        while (pending.isNotEmpty()) {
            when (val rule: EditorRule = pending.removeLast()) {
                is EditorRule.Include -> if (rule.reference == "\$base") return@getOrPut true
                is EditorRule.Group -> {
                    pending.addAll(rule.patterns)
                    pending.addAll(rule.repository.values)
                }
                is EditorRule.Match -> rule.captures.forEach { pending.addAll(it.patterns) }
                is EditorRule.BeginEnd -> {
                    pending.addAll(rule.patterns)
                    rule.beginCaptures.forEach { pending.addAll(it.patterns) }
                    rule.endCaptures.forEach { pending.addAll(it.patterns) }
                }
                is EditorRule.BeginWhile -> {
                    pending.addAll(rule.patterns)
                    rule.beginCaptures.forEach { pending.addAll(it.patterns) }
                    rule.whileCaptures.forEach { pending.addAll(it.patterns) }
                }
            }
        }
        false
    }

    companion object {

        /** 一批语法文件的全文 → 注册表；解析不了的（不是 JSON、没有 `scopeName`）跳过。 */
        fun fromSources(sources: Iterable<String>, engine: EditorRegexEngine = JavaUtilRegexEngine()): EditorSyntaxRegistry {
            val grammars = LinkedHashMap<String, EditorGrammar>()
            for (text in sources) {
                val grammar = try {
                    EditorGrammarLoader.parse(text)
                } catch (e: JSONException) {
                    continue
                }
                grammars[grammar.scopeName] = grammar
            }
            return EditorSyntaxRegistry(grammars, engine)
        }
    }
}
