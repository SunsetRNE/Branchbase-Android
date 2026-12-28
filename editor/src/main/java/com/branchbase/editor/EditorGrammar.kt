package com.branchbase.editor

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * 一条捕获（`captures` / `beginCaptures` / `endCaptures` / `whileCaptures` 里的一项）。
 *
 * [patterns] 是捕获里挂的子规则：24 个语法里有 1266 处这么写（例如 TOML 的表头、Ruby 的方法参数），
 * 少了它那一段就没有高亮。
 */
internal data class EditorCapture(
    /** 第几组：`0` 是整个匹配。 */
    val index: Int,
    /** 作用域名；没写就是 null。 */
    val name: String?,
    /** 捕获上的 `contentName`（罕见）。 */
    val contentName: String?,
    /** 捕获里挂的子规则；没写就是空表。 */
    val patterns: List<EditorRule>,
)

/**
 * TextMate 语法里的一条规则（versionCode 767）。
 *
 * 五种形态对应语法文件里的五种写法：
 * - [Match]：只有 `match`；
 * - [BeginEnd]：有 `begin`（`end` 可缺省）；
 * - [BeginWhile]：有 `begin` 与 `while`；
 * - [Include]：只有 `include`；
 * - [Group]：只有 `patterns`（「只装子规则」的容器）。
 */
internal sealed class EditorRule {
    /** 规则名（作用域）；没写就是 null。 */
    abstract val name: String?

    /** `contentName`：begin 与 end 之间的那截正文另挂的作用域。 */
    abstract val contentName: String?

    /** 规则自己的 `patterns`；[Match] 与 [Include] 没有。 */
    abstract val patterns: List<EditorRule>

    /** `{"match": …}`。 */
    internal data class Match(
        val regex: String,
        override val name: String?,
        override val contentName: String?,
        val captures: List<EditorCapture>,
    ) : EditorRule() {
        override val patterns: List<EditorRule> get() = emptyList()
    }

    /** `{"begin": …, "end": …}`。 */
    internal data class BeginEnd(
        val begin: String,
        /**
         * `end`；语法文件里 `begin` 后面既没有 `end` 也没有 `while` 时是 null（24 个语法里只有 XML 注释里那一条），
         * 意思是「进去就出不来」—— 分词器按「永远匹配不上」处理。
         */
        val end: String?,
        override val name: String?,
        override val contentName: String?,
        val beginCaptures: List<EditorCapture>,
        val endCaptures: List<EditorCapture>,
        override val patterns: List<EditorRule>,
        /** `applyEndPatternLast`：先试子规则，都不中才试 `end`（24 个语法里 8 处）。 */
        val applyEndPatternLast: Boolean,
    ) : EditorRule()

    /** `{"begin": …, "while": …}`：每行开头拿 `while` 问一次，不中就退出来（24 个语法里 90 条）。 */
    internal data class BeginWhile(
        val begin: String,
        val whileRegex: String,
        override val name: String?,
        override val contentName: String?,
        val beginCaptures: List<EditorCapture>,
        val whileCaptures: List<EditorCapture>,
        override val patterns: List<EditorRule>,
    ) : EditorRule()

    /**
     * `{"include": …}`：引用串原样留着（`#仓库项` / `$self` / `$base` / 外部 scope），
     * 解不解析得动是分词器的事 —— 这一层不做解释。
     */
    internal data class Include(val reference: String) : EditorRule() {
        override val name: String? get() = null
        override val contentName: String? get() = null
        override val patterns: List<EditorRule> get() = emptyList()
    }

    /**
     * `{"patterns": […]}`：只装子规则的容器（仓库项写成数组时也归成这一种）。
     *
     * [repository]：容器自己又套的那层 `repository`（versionCode 826；24 个语法里只有 HTML 的 math / svg 与 Ruby 的
     * method_parameters 三处）。这一层的子规则里 `#名字` 先在这里找，找不到再回落到外层（与 TextMate 引擎一致）。
     */
    internal data class Group(
        override val patterns: List<EditorRule>,
        val repository: Map<String, EditorRule> = emptyMap(),
    ) : EditorRule() {
        override val name: String? get() = null
        override val contentName: String? get() = null
    }
}

/**
 * 一个语法的规则树（**纯数据**，不碰 Android 运行时）。
 *
 * 语法文件解析成这棵树之后，分词器才在树上做 include 解析与正则编译。
 */
internal class EditorGrammar(
    /** 语法文件里声明的 `scopeName` —— 别的语法按它引用这个语法。 */
    val scopeName: String,
    val name: String?,
    val fileTypes: List<String>,
    /** 顶层 `patterns`。 */
    val patterns: List<EditorRule>,
    /** 顶层 `repository`：名字 → 规则（`#名字` 引用的是这里）。 */
    val repository: Map<String, EditorRule>,
    /** `injections`：选择器 → 规则。这批不实现（清单 §5.2），解析出来留着。 */
    val injections: Map<String, EditorRule>,
)

/**
 * 语法文件 → [EditorGrammar]（versionCode 767）。
 *
 * 只管「文件里写了什么」原样搬进来：正则还是 Oniguruma 写法，`include` 还是引用串。
 * 三处按 TextMate 的惯例处理，都是 24 个语法里真实存在的写法：
 * - `begin` 没有 `end` 也没有 `while`：[EditorRule.BeginEnd.end] 为 null；
 * - 仓库项的名字可以叫 `include`（C++ 里 `#include` 指令那条规则就叫这个）：仓库的键是名字，不是引用；
 * - 仓库项里再套一层 `repository`（HTML 的 math / svg、Ruby 的 method_parameters）：套的那层也加载（versionCode 826），
 *   这一层的子规则里 `#名字` 先在套的那层里找，找不到再回落到外层（与 TextMate 引擎一致）。
 *
 * 加载器写错不报错、只是那一段不高亮，所以 `EditorGrammarTest` 按语法逐个钉住条数。
 */
internal object EditorGrammarLoader {

    /**
     * 把一个语法文件的全文解析成规则树。
     *
     * 不是 JSON、或没有 `scopeName` 时抛 [JSONException]（调用方按「这个语种加载失败」处理）。
     */
    fun parse(text: String): EditorGrammar {
        val root = JSONObject(text)
        return EditorGrammar(
            scopeName = root.getString("scopeName"),
            name = string(root, "name"),
            fileTypes = strings(root.optJSONArray("fileTypes")),
            patterns = rules(root.optJSONArray("patterns")),
            repository = namedRules(root.optJSONObject("repository")),
            injections = namedRules(root.optJSONObject("injections")),
        )
    }

    /** 一个对象里的每个键 → 一条规则；认不出形态的项（空对象、只有 `name` 的）丢掉。 */
    private fun namedRules(obj: JSONObject?): Map<String, EditorRule> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, EditorRule>(obj.length())
        for (key in obj.keys()) {
            val rule = rule(obj.opt(key)) ?: continue
            out[key] = rule
        }
        return out
    }

    private fun rules(array: JSONArray?): List<EditorRule> {
        if (array == null) return emptyList()
        val out = ArrayList<EditorRule>(array.length())
        for (i in 0 until array.length()) {
            val rule = rule(array.opt(i)) ?: continue
            out += rule
        }
        return out
    }

    /** 一个 JSON 值 → 一条规则；不是对象 / 数组、或认不出形态时返回 null。 */
    private fun rule(value: Any?): EditorRule? {
        if (value is JSONArray) return EditorRule.Group(rules(value))
        val obj = value as? JSONObject ?: return null
        string(obj, "include")?.let { return EditorRule.Include(it) }
        string(obj, "match")?.let {
            return EditorRule.Match(it, string(obj, "name"), string(obj, "contentName"), captures(obj, "captures").orEmpty())
        }
        val begin = string(obj, "begin")
        if (begin != null) {
            val name = string(obj, "name")
            val contentName = string(obj, "contentName")
            // begin 上的捕获：写了 beginCaptures 用它，没写就用 captures（TextMate 的规矩）
            val beginCaptures = (captures(obj, "beginCaptures") ?: captures(obj, "captures")).orEmpty()
            val patterns = rules(obj.optJSONArray("patterns"))
            val whileRegex = string(obj, "while")
            if (whileRegex != null) {
                val whileCaptures = (captures(obj, "whileCaptures") ?: captures(obj, "captures")).orEmpty()
                return EditorRule.BeginWhile(begin, whileRegex, name, contentName, beginCaptures, whileCaptures, patterns)
            }
            val endCaptures = (captures(obj, "endCaptures") ?: captures(obj, "captures")).orEmpty()
            return EditorRule.BeginEnd(
                begin = begin,
                end = string(obj, "end"),
                name = name,
                contentName = contentName,
                beginCaptures = beginCaptures,
                endCaptures = endCaptures,
                patterns = patterns,
                applyEndPatternLast = truthy(obj.opt("applyEndPatternLast")),
            )
        }
        if (obj.has("patterns")) {
            return EditorRule.Group(rules(obj.optJSONArray("patterns")), namedRules(obj.optJSONObject("repository")))
        }
        return null
    }

    /** 一个捕获表 → 按组号排好的列表；键不是数字的项丢掉（24 个语法里没有这种）。没这个键时返回 null。 */
    private fun captures(obj: JSONObject, key: String): List<EditorCapture>? {
        val caps = obj.optJSONObject(key) ?: return null
        val out = ArrayList<EditorCapture>(caps.length())
        for (name in caps.keys()) {
            val index = name.toIntOrNull() ?: continue
            val cap = caps.optJSONObject(name) ?: continue
            out += EditorCapture(index, string(cap, "name"), string(cap, "contentName"), rules(cap.optJSONArray("patterns")))
        }
        out.sortBy { it.index }
        return out
    }

    private fun strings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return List(array.length()) { array.optString(it) }
    }

    /**
     * JSON 里的「真」：布尔 true、数字非 0、字符串 `true`。
     *
     * `applyEndPatternLast` 在语法文件里写的是数字 1（markdown / cpp / shell / sql），`optBoolean` 读数字会退回 false ——
     * 那条规则就变成「结束规则先试」，Markdown 的 frontmatter 第一行 `---` 会被结束规则吃掉（822）。
     *
     * 引擎之间对字符串的读法不统一（vscode-textmate 9.2.0 直接按 JS 真值，字符串 `false` 也算真），这里只认 `true`。
     */
    private fun truthy(value: Any?): Boolean = when (value) {
        is Boolean -> value
        is Number -> value.toDouble() != 0.0
        is String -> value == "true"
        else -> false
    }

    /** 键存在、且值不是 JSON null 时取字符串；否则 null。 */
    private fun string(obj: JSONObject, key: String): String? =
        if (obj.has(key) && !obj.isNull(key)) obj.getString(key) else null
}
