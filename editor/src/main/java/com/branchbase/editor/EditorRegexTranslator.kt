package com.branchbase.editor

import java.util.Locale

/**
 * 正则翻译层（versionCode 768）。
 *
 * TextMate 语法里的正则都是 Oniguruma 写法，而本工程跑在 `java.util.regex` 上：安卓底下是 ICU，
 * JVM 单测里是 JDK。两边各有各的方言 —— ICU 的 `\w` `\d` `\s` `\b` 按 Unicode 算（汉字算 `\w`、
 * 全角数字算 `\d`）、不认 `\G`、命名组名不许带下划线、后顾必须有上限、裸 `}` 直接报错；
 * JDK 把 `[[:alpha:]]` 当普通字符、`\{,2}` 当字面量、默认的 `(?i)` 只折 ASCII 大小写。
 * 把原文直接喂进去，要么编不过，要么编过了但匹配的东西不是一回事。
 *
 * 所以这里把原文翻成两边都认、语义与 Oniguruma（TextMate 用的正则库）一致的写法。要点：
 *
 * 1. **字符类不依赖引擎的方言**：`\w` `\d` `\s` `\b` 与 POSIX 类都换成显式的 Unicode 属性写法
 *    （Oniguruma 与 ICU 按 Unicode 算，JDK 默认只认 ASCII）；`.` 换成 `[^\n]`、`$` 换成 `(?=\n?\z)`、
 *    `^` 换成「行首或换行之后、且后面还有字符」—— 与引擎无关地钉死语义。
 * 2. **命名组全部换成数字**：`(?<名字>…)` → `(…)`，`\k<名字>` / `\g<名字>` 按开括号顺序解析成 `\N`。
 *    ICU 与 JDK 对「引用还没定义的命名组」态度相反，数字反向引用则两边一致。
 * 3. **子表达式调用就地展开**：Oniguruma 的 `\g<名字>` / `\g<N>` 是把那个组再执行一遍（可递归），
 *    `java.util.regex` 没有这东西。翻译时把组的正文原样贴到调用处、组号不变 —— 与 Oniguruma 一样，
 *    调用里的捕获会覆盖原来的捕获；递归按 [MAX_CALL_DEPTH] 层封顶，超出的那层换成永不匹配。
 * 4. **锚点按变体编译**：`\A` 只在首行成立、`\G` 只在「当前位置正好是上次匹配结束处」成立，
 *    同一份原文最多有六份变体（见 [EditorTranslatedRegex.variant]），由扫描器按位置挑。
 * 5. **翻不出来的式子不硬翻**：标成 [EditorTranslatedRegex.unsupported]，规则永不匹配，
 *    其余规则照常工作（Oniguruma 自己编不过的式子也在这里面）。
 *
 * `end` / `while` 用 [EditorRegexKind.TEMPLATE]：式子里的 `\N` 指 begin 那次匹配捕获到的文本，
 * 翻译时原样留成占位符，运行时再把捕获文本填进去（见 `EditorRegex`）。
 */
internal object EditorRegexTranslator {

    /** 递归调用最多再展开几层。再深就换成永不匹配 —— 真实代码里括号嵌套很少超过五层。 */
    private const val MAX_CALL_DEPTH = 5

    /** 内联展开后的译文长度上限，超过就整条放弃（防止调用链互相套着把式子撑爆）。 */
    private const val MAX_EXPANDED_LENGTH = 64_000

    /**
     * 「永不匹配」的写法。
     *
     * 不能写 `(?!)`：ICU 不许零宽断言带量词（`(?!)?`、`(?!)*+` 一律是语法错），
     * 而这些占位常常正好被量词限定（递归封顶的 `\g<1>?`、不成立的 `\G*`）。
     * `[^\s\S]` 是「哪个字符都不匹配」的字符类，带任何量词在 ICU / JDK / joni / Oniguruma 上都合法，
     * 语义也与 `(?!)` 一样：下限为 0 的量词匹配空，其余永远匹配不上。
     */
    private const val NEVER = "[^\\s\\S]"

    private const val FLAG_I = 1
    private const val FLAG_M = 2
    private const val FLAG_S = 4
    private const val FLAG_X = 8

    private const val GROUP_CAPTURE = 0
    private const val GROUP_NON_CAPTURE = 1
    private const val GROUP_LOOKAHEAD = 2
    private const val GROUP_NEG_LOOKAHEAD = 3
    private const val GROUP_LOOKBEHIND = 4
    private const val GROUP_NEG_LOOKBEHIND = 5
    private const val GROUP_ATOMIC = 6
    private const val GROUP_SCOPED_FLAGS = 7
    private const val GROUP_FLAGS = 8
    private const val GROUP_ABSENT = 9

    private const val ANCHOR_START = 0
    private const val ANCHOR_END = 1
    private const val ANCHOR_A = 2
    private const val ANCHOR_G = 3
    private const val ANCHOR_Z = 4
    private const val ANCHOR_END_INPUT = 5

    /**
     * Oniguruma 的 `\w`：Alphabetic ∪ M ∪ Nd ∪ Pc，再加 Latin-1 的六个「其他数字」（² ³ ¹ ¼ ½ ¾）。
     * 写法用 Oniguruma 6.9.10 逐码点核对过 —— JDK 认得的码点上与它完全一致。
     */
    private const val WORD = "\\p{IsAlphabetic}\\p{M}\\p{Nd}\\p{Pc}\\xB2\\xB3\\xB9\\xBC-\\xBE"

    /** Oniguruma 的 `\s`：White_Space（含 NBSP、全角空格、NEL、LS），不是 JDK 默认的 ASCII 空白。 */
    private const val SPACE = "\\p{IsWhite_Space}"

    private const val WORD_BOUNDARY = "(?:(?<![$WORD])(?=[$WORD])|(?<=[$WORD])(?![$WORD]))"
    private const val NON_WORD_BOUNDARY = "(?:(?<=[$WORD])(?=[$WORD])|(?<![$WORD])(?![$WORD]))"

    private val EMPTY_VARIANTS = arrayOf("", "", "", "", "", "")

    private class Unsupported(val reason: String) : RuntimeException(reason)

    private fun fail(reason: String): Nothing = throw Unsupported(reason)

    // ───────────────── 语法树 ─────────────────

    private sealed class Node

    private object EmptyNode : Node()

    private class AltNode(val branches: List<Node>) : Node()

    private class SeqNode(val items: List<Node>) : Node()

    /** [max] 为 -1 表示无上限；[mode]：0 贪婪、1 懒惰、2 占有。 */
    private class RepeatNode(val child: Node, val min: Int, val max: Int, val mode: Int) : Node()

    private class GroupNode(
        val type: Int,
        val index: Int,
        val body: Node,
        val flags: Int,
    ) : Node()

    /** 单个字符（转义的或没转义的），[codePoint] 供字符类范围用。 */
    private class LiteralNode(val text: String, val codePoint: Int) : Node()

    private class ClassNode(val text: String) : Node()

    private class DotNode(val dotAll: Boolean) : Node()

    private class AnchorNode(val type: Int) : Node()

    private class WordBoundaryNode(val negated: Boolean) : Node()

    private class BackrefNode(val index: Int) : Node()

    /** 数字转义：等整条式子解析完、知道总组数后才能定是反向引用还是八进制。 */
    private class NumberNode(val digits: String) : Node()

    /** `end` / `while` 里留给运行时填的 `\N`。 */
    private class PlaceholderNode(val index: Int) : Node()

    /** 子表达式调用；[index] 为 0 时按 [name] 找。 */
    private class CallNode(val name: String?, val index: Int) : Node()

    /**
     * POSIX 类：Oniguruma 按 Unicode 算（`[[:alpha:]]` 匹配汉字、`[[:upper:]]` 匹配 Ⅰ），所以翻成
     * Unicode 属性而不是 ASCII 范围；每一条的取值都用 Oniguruma 6.9.10 逐码点核对过。
     * `alpha` / `alnum` / `upper` / `lower` 是 Unicode 的 Alphabetic / Uppercase / Lowercase 属性
     * （不只是字母类别：带「其他字母」属性的组合记号、罗马数字、带圈字母都算）。
     * `\p{Alpha}` 这类首字母大写的写法与 `[[:alpha:]]` 同义。
     * 值是塞进字符类里的写法；单独当一个原子用时外面再套一层方括号。
     */
    private val POSIX: Map<String, String> = mapOf(
        "alpha" to "\\p{IsAlphabetic}",
        "alnum" to "\\p{IsAlphabetic}\\p{Nd}",
        "digit" to "\\p{Nd}",
        "upper" to "\\p{IsUppercase}",
        "lower" to "\\p{IsLowercase}",
        "space" to SPACE,
        "blank" to "\\p{Zs}\\t",
        "punct" to "\\p{P}\\p{S}",
        "cntrl" to "\\p{Cc}",
        "xdigit" to "0-9A-Fa-f",
        "word" to "\\p{IsAlphabetic}\\p{M}\\p{Nd}\\p{Pc}",
        "graph" to "\\p{L}\\p{M}\\p{N}\\p{P}\\p{S}\\p{Cf}\\p{Co}",
        "print" to "\\p{L}\\p{M}\\p{N}\\p{P}\\p{S}\\p{Cf}\\p{Co}\\p{Zs}",
        "ascii" to "\\x00-\\x7F",
    )

    // ───────────────── 入口 ─────────────────

    fun translate(source: String, kind: EditorRegexKind): EditorTranslatedRegex {
        val parser = try {
            Parser(source, kind).also { it.parse() }
        } catch (e: Unsupported) {
            return unsupported(source, kind, e.reason)
        }
        return try {
            // 变体下标 = (allowA ? 1 : 0) + 2 * 模式；没用到的不编（留空串）
            val variants = arrayOfNulls<String>(6)
            var slots = IntArray(0)
            var depthCapped = false
            if (!parser.hasA && !parser.hasG) {
                val emitter = Emitter(parser, allowA = false, mode = EditorRegexMode.FREE)
                val text = emitter.emit()
                for (i in variants.indices) variants[i] = text
                slots = emitter.slots.toIntArray()
                depthCapped = emitter.depthCapped
            } else {
                for (allowA in booleanArrayOf(false, true)) {
                    for (mode in EditorRegexMode.entries) {
                        if (mode == EditorRegexMode.START && !parser.gInLeadingLookbehind) continue
                        val emitter = Emitter(parser, allowA, mode)
                        variants[(if (allowA) 1 else 0) + 2 * mode.ordinal] = emitter.emit()
                        // 各变体只差锚点，组号表与递归封顶以第一份为准
                        if (slots.isEmpty() && emitter.slots.isNotEmpty()) slots = emitter.slots.toIntArray()
                        if (emitter.depthCapped) depthCapped = true
                    }
                }
            }
            EditorTranslatedRegex(
                source, kind, null, parser.groupCount,
                hasStartAnchor = parser.hasA, hasMatchAnchor = parser.hasG,
                gInLeadingLookbehind = parser.gInLeadingLookbehind,
                depthCapped = depthCapped,
                volatileGroups = parser.volatileGroups,
                variants = Array(variants.size) { variants[it] ?: "" },
                slots = slots,
            )
        } catch (e: Unsupported) {
            unsupported(source, kind, e.reason)
        }
    }

    private fun unsupported(source: String, kind: EditorRegexKind, reason: String) =
        EditorTranslatedRegex(
            source, kind, reason, 0,
            hasStartAnchor = false, hasMatchAnchor = false, gInLeadingLookbehind = false,
            depthCapped = false, volatileGroups = IntArray(0), variants = EMPTY_VARIANTS, slots = IntArray(0),
        )

    // ───────────────── 解析 ─────────────────

    private class Parser(private val src: String, private val kind: EditorRegexKind) {
        private var pos = 0
        private var flags = 0

        var groupCount = 0
            private set

        /** 捕获组；解析完按组号排好，下标 = 组号 - 1。 */
        val groups = ArrayList<GroupNode>()

        /** 命名组，按开括号顺序；重名时反向引用取「此位置之前最后开的那一个」。 */
        val namedGroups = ArrayList<Pair<String, Int>>()

        var hasA = false
            private set
        var hasG = false
            private set

        var root: Node = EmptyNode
            private set

        /** 负向前瞻（与 `(?~…)`）里的捕获组：这种组即使匹配成功也报「没参与」，见 [volatileGroups]。 */
        val volatile = ArrayList<Int>()

        private var volatileDepth = 0

        /** 式首的后顾（匹配起点处就会求值的那几个）里带 `\G` 的；引擎要为它们多编一份「起点变体」。 */
        val leadingLookbehinds = ArrayList<GroupNode>()

        var gInLeadingLookbehind = false
            private set

        /** 负向前瞻里的组号（升序、去重）。 */
        val volatileGroups: IntArray get() = volatile.distinct().sorted().toIntArray()

        fun parse() {
            root = parseAlternation()
            if (pos < src.length) fail("多余的右括号")
            // 嵌套组是内层先闭合、所以先记进来；按组号排好，调用时才取得到对的那个组
            groups.sortBy { it.index }
            leadingLookbehinds += leadingLookbehinds(root)
            checkLookbehinds(root)
            gInLeadingLookbehind = leadingLookbehinds.any { containsAnchor(it.body, ANCHOR_G) }
        }

        /**
         * 匹配起点处就会求值的后顾：式首那一串「不消耗字符」的原子里的后顾
         * （`^`、`\b`、前瞻、普通分组都挡不住它）。遇到第一个可能消耗字符的原子就停；分支里各算各的。
         */
        private fun leadingLookbehinds(node: Node): List<GroupNode> = when (node) {
            is SeqNode -> {
                val out = ArrayList<GroupNode>()
                for (item in node.items) {
                    out += leadingLookbehinds(item)
                    if (consumes(item)) break
                }
                out
            }
            is AltNode -> node.branches.flatMap { leadingLookbehinds(it) }
            is GroupNode -> when (node.type) {
                GROUP_LOOKBEHIND, GROUP_NEG_LOOKBEHIND -> listOf(node)
                GROUP_CAPTURE, GROUP_NON_CAPTURE, GROUP_SCOPED_FLAGS, GROUP_ATOMIC,
                GROUP_LOOKAHEAD, GROUP_NEG_LOOKAHEAD, GROUP_FLAGS,
                -> leadingLookbehinds(node.body)
                else -> emptyList()
            }
            else -> emptyList()
        }

        /** 这个原子有没有可能消耗字符（零宽断言与标志组不算）。 */
        private fun consumes(node: Node): Boolean = when (node) {
            is EmptyNode, is AnchorNode, is WordBoundaryNode -> false
            is GroupNode -> when (node.type) {
                // 前瞻、后顾、标志组都是零宽的，不管正文里有什么
                GROUP_LOOKAHEAD, GROUP_NEG_LOOKAHEAD, GROUP_LOOKBEHIND, GROUP_NEG_LOOKBEHIND, GROUP_FLAGS -> false
                GROUP_CAPTURE, GROUP_NON_CAPTURE, GROUP_SCOPED_FLAGS, GROUP_ATOMIC -> consumes(node.body)
                else -> true // (?~X)：一路吞到吞不动
            }
            is SeqNode -> node.items.any { consumes(it) }
            is AltNode -> node.branches.any { consumes(it) }
            else -> true
        }

        private fun containsAnchor(node: Node, type: Int): Boolean = when (node) {
            is AnchorNode -> node.type == type
            is GroupNode -> containsAnchor(node.body, type)
            is SeqNode -> node.items.any { containsAnchor(it, type) }
            is AltNode -> node.branches.any { containsAnchor(it, type) }
            is RepeatNode -> containsAnchor(node.child, type)
            else -> false
        }

        /** ICU 要求后顾的每个分支长度有上限（JDK 21 肯编译但语义不明；Oniguruma 认得一部分无上限的写法，但 24 个语法里那条 Ruby 的它也不认），超限的整条不认。 */
        private fun checkLookbehinds(node: Node) {
            when (node) {
                is GroupNode -> {
                    if (node.type == GROUP_LOOKBEHIND || node.type == GROUP_NEG_LOOKBEHIND) {
                        if (maxLength(node.body) < 0) fail("后顾长度无上限")
                        // 后顾在克隆出来的匹配器里求值，那里的 ^ 认的是整段文本的开头而不是搜索起点，
                        // 所以后顾里的 \G 只有「贴着匹配起点求值」的那一个翻得出来（引擎另编起点变体）
                        if (node !in leadingLookbehinds && containsAnchor(node.body, ANCHOR_G)) {
                            fail("后顾里的 \\G 不在式首")
                        }
                    }
                    checkLookbehinds(node.body)
                }
                is SeqNode -> node.items.forEach { checkLookbehinds(it) }
                is AltNode -> node.branches.forEach { checkLookbehinds(it) }
                is RepeatNode -> checkLookbehinds(node.child)
                else -> {}
            }
        }

        private fun parseAlternation(): Node {
            val branches = ArrayList<Node>()
            branches += parseSequence()
            while (pos < src.length && src[pos] == '|') {
                pos++
                branches += parseSequence()
            }
            return if (branches.size == 1) branches[0] else AltNode(branches)
        }

        private fun parseSequence(): Node {
            val items = ArrayList<Node>()
            while (pos < src.length) {
                val c = src[pos]
                if (c == '|' || c == ')') break
                if (flags and FLAG_X != 0) {
                    if (isXSpace(c)) {
                        pos++
                        continue
                    }
                    if (c == '#') {
                        while (pos < src.length && src[pos] != '\n') pos++
                        continue
                    }
                }
                val atom = parseAtom() ?: continue
                items += parseQuantifier(atom)
            }
            return when (items.size) {
                0 -> EmptyNode
                1 -> items[0]
                else -> SeqNode(items)
            }
        }

        private fun parseQuantifier(atom: Node): Node {
            var node = atom
            while (true) {
                val save = pos
                skipXSpace()
                if (pos >= src.length) {
                    pos = save
                    break
                }
                var min: Int
                var max: Int
                when (val c = src[pos]) {
                    '*' -> { pos++; min = 0; max = -1 }
                    '+' -> { pos++; min = 1; max = -1 }
                    '?' -> { pos++; min = 0; max = 1 }
                    '{' -> {
                        val braces = readBraces()
                        if (braces == null) {
                            pos = save
                            break
                        }
                        min = braces.first
                        max = braces.second
                    }
                    else -> {
                        pos = save
                        break
                    }
                }
                val mode = when {
                    pos < src.length && src[pos] == '+' -> { pos++; 2 }
                    pos < src.length && src[pos] == '?' -> { pos++; 1 }
                    else -> 0
                }
                node = RepeatNode(node, min, max, mode)
            }
            return node
        }

        /** 读 `{n}` `{n,}` `{n,m}` `{,m}`，认得出就把 pos 推到 `}` 之后；不是量词就返回 null（当字面 `{`）。 */
        private fun readBraces(): Pair<Int, Int>? {
            val close = src.indexOf('}', pos)
            if (close < 0) return null
            val body = src.substring(pos + 1, close)
            if (body.isEmpty()) return null
            val comma = body.indexOf(',')
            val bounds = if (comma < 0) {
                val n = body.toIntOrNull() ?: return null
                n to n
            } else {
                val lo = body.substring(0, comma)
                val hi = body.substring(comma + 1)
                if (lo.isEmpty() && hi.isEmpty()) return null
                if (lo.isEmpty()) {
                    val m = hi.toIntOrNull() ?: return null
                    0 to m
                } else {
                    val n = lo.toIntOrNull() ?: return null
                    if (hi.isEmpty()) {
                        n to -1
                    } else {
                        val m = hi.toIntOrNull() ?: return null
                        if (m < n) fail("量词上限小于下限")
                        n to m
                    }
                }
            }
            pos = close + 1
            return bounds
        }

        private fun parseAtom(): Node? {
            val c = src[pos]
            return when (c) {
                '(' -> parseGroup()
                '[' -> parseClass()
                '\\' -> parseEscape()
                '.' -> { pos++; DotNode(flags and FLAG_S != 0) }
                '^' -> { pos++; AnchorNode(ANCHOR_START) }
                '$' -> { pos++; AnchorNode(ANCHOR_END) }
                '*', '+', '?' -> fail("量词前没有可重复的内容")
                '{' -> { pos++; charNode('{'.code) }
                '}' -> { pos++; charNode('}'.code) }
                ']' -> { pos++; charNode(']'.code) }
                else -> {
                    val cp = src.codePointAt(pos)
                    pos += Character.charCount(cp)
                    charNode(cp)
                }
            }
        }

        private fun parseGroup(): Node? {
            pos++ // '('
            if (pos < src.length && src[pos] == '?') {
                when {
                    src.startsWith("?:", pos) -> return plainGroup(GROUP_NON_CAPTURE, 2)
                    src.startsWith("?=", pos) -> return plainGroup(GROUP_LOOKAHEAD, 2)
                    src.startsWith("?!", pos) -> return plainGroup(GROUP_NEG_LOOKAHEAD, 2)
                    src.startsWith("?>", pos) -> return plainGroup(GROUP_ATOMIC, 2)
                    src.startsWith("?<=", pos) -> return lookbehind(false, 3)
                    src.startsWith("?<!", pos) -> return lookbehind(true, 3)
                    src.startsWith("?#", pos) -> {
                        val end = src.indexOf(')', pos)
                        if (end < 0) fail("注释组没有闭合")
                        pos = end + 1
                        return null
                    }
                    src.startsWith("?~", pos) -> {
                        pos += 2
                        volatileDepth++
                        val inner = parseAlternation()
                        volatileDepth--
                        expect(')')
                        return GroupNode(GROUP_ABSENT, 0, inner, flags)
                    }
                    src.startsWith("?<", pos) && pos + 2 < src.length &&
                        src[pos + 2] != '=' && src[pos + 2] != '!' -> {
                        val end = src.indexOf('>', pos + 2)
                        if (end < 0) fail("命名组没有闭合")
                        val name = src.substring(pos + 2, end)
                        pos = end + 1
                        return capturing(name)
                    }
                    src.startsWith("?'", pos) -> {
                        val end = src.indexOf('\'', pos + 2)
                        if (end < 0) fail("命名组没有闭合")
                        val name = src.substring(pos + 2, end)
                        pos = end + 1
                        return capturing(name)
                    }
                    src.startsWith("?P<", pos) -> {
                        val end = src.indexOf('>', pos + 3)
                        if (end < 0) fail("命名组没有闭合")
                        val name = src.substring(pos + 3, end)
                        pos = end + 1
                        return capturing(name)
                    }
                    src.startsWith("?(", pos) -> fail("条件组")
                    else -> return flagsGroup()
                }
            }
            return capturing(null)
        }

        private fun plainGroup(type: Int, openerLength: Int): Node {
            pos += openerLength
            val volatileBody = type == GROUP_NEG_LOOKAHEAD
            if (volatileBody) volatileDepth++
            val body = parseAlternation()
            if (volatileBody) volatileDepth--
            expect(')')
            return GroupNode(type, 0, body, flags)
        }

        private fun lookbehind(negated: Boolean, openerLength: Int): Node {
            pos += openerLength
            val body = parseAlternation()
            expect(')')
            return GroupNode(if (negated) GROUP_NEG_LOOKBEHIND else GROUP_LOOKBEHIND, 0, body, flags)
        }

        private fun capturing(name: String?): Node {
            val index = ++groupCount
            if (volatileDepth > 0) volatile += index
            if (name != null) {
                if (name.isEmpty()) fail("命名组的名字是空的")
                namedGroups += name to index
            }
            val entryFlags = flags
            val body = parseAlternation()
            expect(')')
            val node = GroupNode(GROUP_CAPTURE, index, body, entryFlags)
            groups += node
            return node
        }

        private fun flagsGroup(): Node {
            var i = pos + 1
            val start = i
            while (i < src.length && (src[i].isLetter() || src[i] == '-')) i++
            if (i >= src.length) fail("标志组没有闭合")
            val text = src.substring(start, i)
            val next = applyFlags(flags, text)
            return when (src[i]) {
                ')' -> {
                    pos = i + 1
                    flags = next
                    GroupNode(GROUP_FLAGS, 0, EmptyNode, next)
                }
                ':' -> {
                    pos = i + 1
                    val saved = flags
                    flags = next
                    val body = parseAlternation()
                    flags = saved
                    expect(')')
                    GroupNode(GROUP_SCOPED_FLAGS, 0, body, next)
                }
                else -> fail("无法识别的分组 (?" + text + src[i])
            }
        }

        private fun applyFlags(current: Int, text: String): Int {
            var result = current
            var on = true
            for (c in text) {
                if (c == '-') {
                    on = false
                    continue
                }
                val bit = when (c) {
                    'i' -> FLAG_I
                    'm' -> FLAG_M
                    's' -> FLAG_S
                    'x' -> FLAG_X
                    else -> fail("未知的标志 $c")
                }
                result = if (on) result or bit else result and bit.inv()
            }
            return result
        }

        private fun expect(c: Char) {
            if (pos >= src.length || src[pos] != c) fail("分组没有闭合")
            pos++
        }

        private fun skipXSpace() {
            if (flags and FLAG_X == 0) return
            while (pos < src.length) {
                val c = src[pos]
                if (isXSpace(c)) {
                    pos++
                } else if (c == '#') {
                    while (pos < src.length && src[pos] != '\n') pos++
                } else {
                    break
                }
            }
        }

        private fun parseEscape(): Node {
            pos++ // 反斜杠
            if (pos >= src.length) fail("行尾孤立的反斜杠")
            val c = src[pos]
            pos++
            return when (c) {
                'A' -> { hasA = true; AnchorNode(ANCHOR_A) }
                'G' -> { hasG = true; AnchorNode(ANCHOR_G) }
                'Z' -> AnchorNode(ANCHOR_Z)
                'z' -> AnchorNode(ANCHOR_END_INPUT)
                'b' -> WordBoundaryNode(false)
                'B' -> WordBoundaryNode(true)
                'w' -> ClassNode("[$WORD]")
                'W' -> ClassNode("[^$WORD]")
                'd' -> ClassNode("[\\p{Nd}]")
                'D' -> ClassNode("[^\\p{Nd}]")
                's' -> ClassNode("[$SPACE]")
                'S' -> ClassNode("[^$SPACE]")
                'h' -> ClassNode("[0-9a-fA-F]")
                'H' -> ClassNode("[^0-9a-fA-F]")
                'n' -> charNode('\n'.code)
                'r' -> charNode('\r'.code)
                't' -> charNode('\t'.code)
                'f' -> charNode(0x0C)
                'v' -> charNode(0x0B)
                'e' -> charNode(0x1B)
                'a' -> charNode(0x07)
                // Oniguruma 把这三个当字面：\N 当字面 N，\Q…\E 当字面 Q…E
                'N' -> charNode('N'.code)
                'Q' -> charNode('Q'.code)
                'E' -> charNode('E'.code)
                'k' -> namedBackref()
                'g' -> call()
                'p', 'P' -> property(c == 'P')
                'x' -> hexEscape()
                'u' -> {
                    val hex = readHex(4) ?: fail("\\u 后面不是 4 位十六进制")
                    LiteralNode("\\u$hex", hex.toInt(16))
                }
                'c' -> {
                    if (pos >= src.length || !src[pos].isLetter()) fail("\\c 后面不是字母")
                    val letter = src[pos]
                    pos++
                    LiteralNode("\\c$letter", letter.uppercaseChar().code - 'A'.code + 1)
                }
                'o' -> octalBrace()
                in '0'..'9' -> number(c)
                else -> {
                    if (c.isLetterOrDigit() && c.code < 128) fail("未知的转义 \\$c")
                    val cp = src.codePointAt(pos - 1)
                    pos += Character.charCount(cp) - 1
                    charNode(cp)
                }
            }
        }

        private fun namedBackref(): Node {
            if (pos >= src.length || (src[pos] != '<' && src[pos] != '\'')) fail("\\k 后面不是 <")
            val close = if (src[pos] == '<') '>' else '\''
            val end = src.indexOf(close, pos + 1)
            if (end < 0) fail("\\k<…> 没有闭合")
            val name = src.substring(pos + 1, end)
            pos = end + 1
            if (kind == EditorRegexKind.TEMPLATE) fail("end / while 里出现命名反向引用")
            var found = 0
            for ((candidate, index) in namedGroups) {
                if (candidate == name && index <= groupCount) found = index
            }
            if (found == 0) fail("反向引用了不存在的命名组 $name")
            return BackrefNode(found)
        }

        private fun call(): Node {
            if (pos >= src.length || (src[pos] != '<' && src[pos] != '\'')) fail("\\g 后面不是 <")
            val close = if (src[pos] == '<') '>' else '\''
            val end = src.indexOf(close, pos + 1)
            if (end < 0) fail("\\g<…> 没有闭合")
            val body = src.substring(pos + 1, end)
            pos = end + 1
            if (kind == EditorRegexKind.TEMPLATE) fail("end / while 里出现子表达式调用")
            if (body.isEmpty()) fail("\\g<> 里是空的")
            if (body[0] == '-') {
                val n = body.substring(1).toIntOrNull() ?: fail("无法识别的相对调用 \\g<$body>")
                if (n < 1) fail("无法识别的相对调用 \\g<$body>")
                // \g<-1> = 此位置之前最后开的那个捕获组
                val index = groupCount - (n - 1)
                if (index < 1) fail("相对调用 \\g<$body> 指向不存在的组")
                return CallNode(null, index)
            }
            if (body[0] == '+') fail("前向相对调用 \\g<$body>")
            val n = body.toIntOrNull()
            if (n != null) {
                if (n < 1) fail("调用了不存在的组 $n")
                return CallNode(null, n)
            }
            return CallNode(body, 0)
        }

        private fun property(upper: Boolean): ClassNode {
            if (pos >= src.length || src[pos] != '{') fail("\\p 后面不是 {")
            val end = src.indexOf('}', pos)
            if (end < 0) fail("\\p{…} 没有闭合")
            var name = src.substring(pos + 1, end)
            pos = end + 1
            var negate = upper
            if (name.startsWith("^")) {
                negate = !negate
                name = name.substring(1)
            }
            // Oniguruma 的 POSIX 属性名首字母大写（\p{Print}、\p{Alpha}），字符类里的 [:alpha:] 是小写
            val posix = POSIX[name.lowercase(Locale.ROOT)]
            if (posix != null) return ClassNode(if (negate) "[^$posix]" else "[$posix]")
            val known = when {
                name.length in 1..2 && name[0] in "LMNPSZC" &&
                    (name.length == 1 || name[1].isLowerCase()) -> true
                name.startsWith("Is") || name.startsWith("In") -> true
                name.startsWith("sc=") || name.startsWith("scx=") ||
                    name.startsWith("gc=") || name.startsWith("blk=") -> true
                // 裸的脚本名（\p{Greek}）：JDK 只认 \p{IsGreek}
                name[0].isUpperCase() && name.all { it.isLetter() } -> {
                    name = "Is$name"
                    true
                }
                else -> false
            }
            if (!known) fail("不认识的属性 \\p{$name}")
            return ClassNode((if (negate) "\\P" else "\\p") + "{$name}")
        }

        private fun octalBrace(): LiteralNode {
            if (pos >= src.length || src[pos] != '{') fail("\\o 后面不是 {")
            val end = src.indexOf('}', pos)
            if (end < 0) fail("\\o{…} 没有闭合")
            val digits = src.substring(pos + 1, end)
            if (digits.isEmpty() || !digits.all { it in '0'..'7' }) fail("\\o{…} 里不是八进制")
            val value = digits.toLong(8)
            if (value > 0x10FFFF) fail("\\o{…} 超出字符范围")
            pos = end + 1
            return LiteralNode(hexText(value.toInt()), value.toInt())
        }

        private fun hexEscape(): LiteralNode {
            if (pos < src.length && src[pos] == '{') {
                val end = src.indexOf('}', pos)
                if (end < 0) fail("\\x{…} 没有闭合")
                val hex = src.substring(pos + 1, end)
                if (hex.isEmpty() || !hex.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) {
                    fail("\\x{…} 里不是十六进制")
                }
                val value = hex.toLong(16)
                if (value > 0x10FFFF) fail("\\x{…} 超出字符范围")
                pos = end + 1
                return LiteralNode(hexText(value.toInt()), value.toInt())
            }
            var i = pos
            while (i < src.length && i - pos < 2 && isHex(src[i])) i++
            if (i == pos) fail("\\x 后面不是十六进制")
            val value = src.substring(pos, i).toInt(16)
            pos = i
            return LiteralNode(hexText(value), value)
        }

        private fun number(first: Char): Node {
            val digits = StringBuilder().append(first)
            while (pos < src.length && digits.length < 3 && src[pos].isDigit()) {
                digits.append(src[pos++])
            }
            val text = digits.toString()
            if (kind == EditorRegexKind.TEMPLATE && first != '0') return PlaceholderNode(text.toInt())
            return NumberNode(text)
        }

        private fun readHex(count: Int): String? {
            if (pos + count > src.length) return null
            val hex = src.substring(pos, pos + count)
            if (!hex.all { isHex(it) }) return null
            pos += count
            return hex
        }

        // ── 字符类 ──

        private class ClassAtom(
            val text: String,
            val single: Boolean,
            val codePoint: Int,
            val spaceKind: Int = 0,
        )

        private fun parseClass(): ClassNode {
            pos++ // '['
            var negated = false
            if (pos < src.length && src[pos] == '^') {
                negated = true
                pos++
            }
            val atoms = ArrayList<ClassAtom>()
            val outerLast = lastAtom
            lastAtom = null
            while (true) {
                if (pos >= src.length) fail("字符类没有闭合")
                if (src[pos] == ']' && atoms.isNotEmpty()) {
                    pos++
                    break
                }
                // 类里第一个字符就是 ]：按字面算（[^]] 是「不是 ] 的字符」）。
                // [] 这种没有收尾的，Oniguruma 报 empty char-class，这里落到下面「字符类没有闭合」。
                val atom = classAtom()
                val item = if (atom.single && pos + 1 < src.length && src[pos] == '-' &&
                    src[pos + 1] != ']' && !(src[pos + 1] == '-' && src.startsWith("--", pos))
                ) {
                    pos++ // '-'
                    val high = classAtom()
                    if (!high.single) fail("字符类里的范围端点不是单个字符")
                    if (high.codePoint < atom.codePoint) fail("字符类里的范围端点顺序颠倒")
                    ClassAtom(hexText(atom.codePoint) + "-" + hexText(high.codePoint), false, 0)
                } else {
                    atom
                }
                atoms += item
                // 范围之后的 `-` 按字面算（[a-z-0]），只有「\w / POSIX 这类多字符项 + - + 单字符」才报错
                lastAtom = if (item !== atom) atom else item
            }
            lastAtom = outerLast
            // [\s\S] 是「任意字符」的惯用写法：两边都展开成 Unicode 属性会变成两层嵌套类，不如原样留着
            val text = if (!negated && atoms.size == 2 &&
                atoms[0].spaceKind + atoms[1].spaceKind == 3
            ) {
                "[\\s\\S]"
            } else {
                buildString {
                    append('[')
                    if (negated) append('^')
                    for (atom in atoms) append(atom.text)
                    append(']')
                }
            }
            return ClassNode(text)
        }

        private fun classAtom(): ClassAtom {
            val c = src[pos]
            if (c == '\\') return classEscape()
            if (c == '[') {
                if (src.startsWith("[:", pos)) {
                    val end = src.indexOf(":]", pos + 2)
                    if (end < 0) fail("POSIX 类没有闭合")
                    val raw = src.substring(pos + 2, end)
                    val negated = raw.startsWith("^")
                    val posix = POSIX[if (negated) raw.substring(1) else raw]
                        ?: fail("不认识的 POSIX 类 [:$raw:]")
                    pos = end + 2
                    return ClassAtom(if (negated) "[^$posix]" else posix, false, 0)
                }
                val nested = parseClass()
                return ClassAtom(nested.text, false, 0)
            }
            if (c == '&' && src.startsWith("&&", pos)) fail("字符类里的 &&（集合交）")
            if (c == '-' && src.startsWith("--", pos)) fail("字符类里的 --（集合差）")
            if (c == '~' && src.startsWith("~~", pos)) fail("字符类里的 ~~（对称差）")
            if (c == '-') {
                // 「多字符项 + - + 单字符」Oniguruma 报 unmatched range specifier；这里同样不认
                val previous = lastAtom
                if (previous != null && !previous.single && pos + 1 < src.length && src[pos + 1] != ']') {
                    fail("字符类里 - 的左边不是单个字符")
                }
            }
            val cp = src.codePointAt(pos)
            pos += Character.charCount(cp)
            return singleAtom(cp, classLiteralText(cp))
        }

        /** 字符类里上一个项（`-` 的左边）；嵌套类在 [parseClass] 里保存 / 恢复。 */
        private var lastAtom: ClassAtom? = null

        private fun classEscape(): ClassAtom {
            pos++ // 反斜杠
            if (pos >= src.length) fail("行尾孤立的反斜杠")
            val c = src[pos]
            pos++
            return when (c) {
                'w' -> multiAtom(WORD)
                'W' -> multiAtom("[^$WORD]")
                'd' -> multiAtom("\\p{Nd}")
                'D' -> multiAtom("[^\\p{Nd}]")
                's' -> ClassAtom(SPACE, false, 0, spaceKind = 1)
                'S' -> ClassAtom("[^$SPACE]", false, 0, spaceKind = 2)
                'h' -> multiAtom("0-9a-fA-F")
                'H' -> multiAtom("[^0-9a-fA-F]")
                'b' -> singleAtom(0x08, "\\x08") // 类里的 \b 是退格
                'n' -> singleAtom('\n'.code, "\\n")
                'r' -> singleAtom('\r'.code, "\\r")
                't' -> singleAtom('\t'.code, "\\t")
                'f' -> singleAtom(0x0C, "\\f")
                'v' -> singleAtom(0x0B, "\\x0B")
                'e' -> singleAtom(0x1B, "\\x1B")
                'a' -> singleAtom(0x07, "\\x07")
                'N' -> singleAtom('N'.code, "N")
                'Q' -> singleAtom('Q'.code, "Q")
                'E' -> singleAtom('E'.code, "E")
                'p', 'P' -> {
                    val node = property(c == 'P')
                    ClassAtom(node.text, false, 0)
                }
                'x' -> {
                    val node = hexEscape()
                    singleAtom(node.codePoint, node.text)
                }
                'u' -> {
                    val hex = readHex(4) ?: fail("\\u 后面不是 4 位十六进制")
                    singleAtom(hex.toInt(16), "\\u$hex")
                }
                'c' -> {
                    if (pos >= src.length || !src[pos].isLetter()) fail("\\c 后面不是字母")
                    val letter = src[pos]
                    pos++
                    singleAtom(letter.uppercaseChar().code - 'A'.code + 1, "\\c$letter")
                }
                'o' -> {
                    val node = octalBrace()
                    singleAtom(node.codePoint, node.text)
                }
                in '0'..'9' -> {
                    val digits = StringBuilder().append(c)
                    while (pos < src.length && digits.length < 3 && src[pos] in '0'..'7') {
                        digits.append(src[pos++])
                    }
                    val value = digits.toString().toInt(8)
                    if (value > 0xFF) fail("八进制转义超出范围")
                    singleAtom(value, hexText(value))
                }
                else -> {
                    if (c.isLetterOrDigit() && c.code < 128) fail("未知的转义 \\$c")
                    val cp = src.codePointAt(pos - 1)
                    pos += Character.charCount(cp) - 1
                    singleAtom(cp, classLiteralText(cp))
                }
            }
        }

        private fun singleAtom(codePoint: Int, text: String): ClassAtom = ClassAtom(text, true, codePoint)

        private fun multiAtom(text: String): ClassAtom = ClassAtom(text, false, 0)

    }

    /** 节点能匹配的最长长度；-1 表示无上限。只用来核后顾。 */
    private fun maxLength(node: Node): Int = when (node) {
        is EmptyNode, is AnchorNode, is WordBoundaryNode -> 0
        is LiteralNode, is ClassNode, is DotNode -> 1
        // 后顾里的反向引用两边引擎都不认；调用贴进来的是什么长度事先不知道
        is BackrefNode, is NumberNode, is CallNode -> -1
        // 占位符运行时填的是字面文本
        is PlaceholderNode -> 1
        is SeqNode -> {
            var sum = 0
            for (item in node.items) {
                val length = maxLength(item)
                if (length < 0) return -1
                sum += length
            }
            sum
        }
        is AltNode -> {
            var longest = 0
            for (branch in node.branches) {
                val length = maxLength(branch)
                if (length < 0) return -1
                if (length > longest) longest = length
            }
            longest
        }
        is RepeatNode -> {
            val length = maxLength(node.child)
            when {
                length < 0 -> -1
                length == 0 -> 0
                node.max < 0 -> -1
                else -> length * node.max
            }
        }
        is GroupNode -> when (node.type) {
            GROUP_LOOKAHEAD, GROUP_NEG_LOOKAHEAD, GROUP_LOOKBEHIND, GROUP_NEG_LOOKBEHIND, GROUP_FLAGS -> 0
            GROUP_ABSENT -> -1
            else -> maxLength(node.body)
        }
    }

    // ───────────────── 输出 ─────────────────

    private class Emitter(
        private val parser: Parser,
        private val allowA: Boolean,
        private val mode: EditorRegexMode,
    ) {
        private val out = StringBuilder()

        /** 正在输出负向前瞻（与 `(?~…)`）的正文：里面的反向引用还能用本前瞻刚捕获的文本。 */
        private var negativeDepth = 0

        /** 正在输出「式首的后顾」的正文：起点变体里那里的 `\G` 恒成立。 */
        private var inLeadingLookbehind = false

        /** 正在执行的捕获组（原文里的和内联出来的），用来认递归。 */
        private val active = ArrayList<Int>()

        /** 译文里第 i 个捕获组（从 1 数）对应原文的第几组 —— 内联出来的副本与原组同号。 */
        val slots = ArrayList<Int>()

        /** 当前生效的大小写标志（x / m / s 在解析时就地消化，输出里只剩 i）。 */
        private var caseInsensitive = false

        var depthCapped = false
            private set

        fun emit(): String {
            visit(parser.root)
            return out.toString()
        }

        private fun visit(node: Node) {
            when (node) {
                is EmptyNode -> {}
                is AltNode -> node.branches.forEachIndexed { i, branch ->
                    if (i > 0) out.append('|')
                    visit(branch)
                }
                is SeqNode -> node.items.forEach { visit(it) }
                is RepeatNode -> {
                    atom(node.child)
                    out.append(quantifier(node))
                }
                is GroupNode -> visitGroup(node)
                is LiteralNode -> out.append(node.text)
                is ClassNode -> out.append(node.text)
                is DotNode -> out.append(if (node.dotAll) "[\\s\\S]" else "[^\\n]")
                is AnchorNode -> out.append(anchorText(node.type))
                is WordBoundaryNode -> out.append(if (node.negated) NON_WORD_BOUNDARY else WORD_BOUNDARY)
                is BackrefNode -> out.append(backrefText(node.index))
                is NumberNode -> out.append(numberText(node))
                is PlaceholderNode -> out.append('\\').append(node.index)
                is CallNode -> visitCall(node)
            }
        }

        /** 当作「一个可加量词的原子」输出：分支、序列、空的要先包一层。 */
        private fun atom(node: Node) {
            val wrap = when (node) {
                is AltNode -> true
                is SeqNode -> node.items.size != 1
                is EmptyNode, is RepeatNode -> true
                else -> false
            }
            if (wrap) out.append("(?:")
            visit(node)
            if (wrap) out.append(')')
        }

        private fun visitGroup(node: GroupNode) {
            when (node.type) {
                GROUP_CAPTURE -> {
                    val outer = caseInsensitive
                    caseInsensitive = node.flags and FLAG_I != 0
                    active.add(node.index)
                    slots += node.index
                    out.append('(')
                    visit(node.body)
                    out.append(')')
                    active.removeAt(active.size - 1)
                    caseInsensitive = outer
                }
                GROUP_NON_CAPTURE -> surround("(?:", node.body)
                GROUP_LOOKAHEAD -> surround("(?=", node.body)
                GROUP_NEG_LOOKAHEAD -> surroundNegative("(?!", node.body)
                GROUP_LOOKBEHIND -> surroundLeading("(?<=", node)
                GROUP_NEG_LOOKBEHIND -> surroundLeading("(?<!", node)
                GROUP_ATOMIC -> surround("(?>", node.body)
                GROUP_SCOPED_FLAGS -> {
                    val outer = caseInsensitive
                    caseInsensitive = node.flags and FLAG_I != 0
                    surround(
                        when {
                            caseInsensitive -> "(?i:"
                            outer -> "(?-i:"
                            else -> "(?:"
                        },
                        node.body,
                    )
                    caseInsensitive = outer
                }
                GROUP_FLAGS -> {
                    val outer = caseInsensitive
                    caseInsensitive = node.flags and FLAG_I != 0
                    if (caseInsensitive) out.append("(?i)") else if (outer) out.append("(?-i)")
                }
                GROUP_ABSENT -> {
                    // (?~X)：余下的文本里不含 X —— 「不含 X 的任意文本」= (?![\s\S]*X)[\s\S]*
                    out.append("(?![\\s\\S]*")
                    negativeDepth++
                    atom(node.body)
                    negativeDepth--
                    out.append(")[\\s\\S]*")
                }
                else -> fail("未知的分组")
            }
        }

        private fun surround(opener: String, body: Node) {
            out.append(opener)
            visit(body)
            out.append(')')
        }

        private fun surroundLeading(opener: String, node: GroupNode) {
            out.append(opener)
            val outer = inLeadingLookbehind
            inLeadingLookbehind = node in parser.leadingLookbehinds
            visit(node.body)
            inLeadingLookbehind = outer
            out.append(')')
        }

        private fun surroundNegative(opener: String, body: Node) {
            out.append(opener)
            negativeDepth++
            visit(body)
            negativeDepth--
            out.append(')')
        }

        /**
         * 反向引用到「负向前瞻里的组」：Oniguruma 在前瞻失败后把捕获恢复成没参与（-1），
         * `java.util.regex` 的负向前瞻失败时却把里面刚捕获的东西留着。不处理的话，
         * 后面拿这个组去比对会命中本不该有的陈旧文本 —— 所以式子外面一律当成永不匹配。
         */
        private fun backrefText(index: Int): String =
            if (negativeDepth == 0 && index in parser.volatile) NEVER else "\\$index"

        private fun visitCall(node: CallNode) {
            val target = if (node.name != null) {
                val matches = parser.namedGroups.filter { it.first == node.name }
                if (matches.isEmpty()) fail("调用了不存在的命名组 ${node.name}")
                if (matches.size > 1) fail("调用了重名的命名组 ${node.name}")
                matches[0].second
            } else {
                if (node.index > parser.groupCount) fail("调用了不存在的组 ${node.index}")
                node.index
            }
            val group = parser.groups[target - 1]
            if (active.count { it == target } >= MAX_CALL_DEPTH) {
                depthCapped = true
                out.append(NEVER)
                return
            }
            // 调用 = 把组的正文原样再执行一遍，组号不变（Oniguruma 就是这样：调用里的捕获会覆盖原来的）
            val outer = caseInsensitive
            caseInsensitive = group.flags and FLAG_I != 0
            val wrapped = caseInsensitive != outer
            if (wrapped) out.append(if (caseInsensitive) "(?i:" else "(?-i:")
            active.add(target)
            slots += target
            out.append('(')
            visit(group.body)
            out.append(')')
            active.removeAt(active.size - 1)
            if (wrapped) out.append(')')
            caseInsensitive = outer
            if (out.length > MAX_EXPANDED_LENGTH) fail("内联展开后超过 $MAX_EXPANDED_LENGTH 个字符")
        }

        private fun numberText(node: NumberNode): String {
            val digits = node.digits
            val value = digits.toInt()
            // Oniguruma：一位 / 两位数字优先当反向引用（组存在），否则当八进制；三位数字总是八进制。
            // 一位数字不是八进制（\8 没有第 8 组就是错），\0 开头的一律是八进制。
            if (digits[0] != '0' && digits.length <= 2 && value <= parser.groupCount) {
                return backrefText(value)
            }
            if ((digits[0] == '0' || digits.length >= 2) && digits.all { it in '0'..'7' }) {
                val octal = digits.toInt(8)
                if (octal <= 0xFF) return hexText(octal)
            }
            fail("反向引用了不存在的组 \\$digits")
        }

        private fun anchorText(type: Int): String = when (type) {
            // 行首：输入开头，或换行之后 —— 且后面还有字符（Oniguruma 在文本末尾不认 ^）
            ANCHOR_START -> "(?=[\\s\\S])(?:(?<![\\s\\S])|(?<=\\n))"
            // 行尾：输入结尾，或最后一个换行之前（Oniguruma 的 $ / \Z 不认 \r）
            ANCHOR_END, ANCHOR_Z -> "(?=\\n?\\z)"
            ANCHOR_END_INPUT -> "\\z"
            ANCHOR_A -> when {
                !allowA -> NEVER
                // 带锚点的变体里 region 的起点是搜索位置，那时的 \A 只能认输入真正的开头
                mode != EditorRegexMode.FREE -> "(?<![\\s\\S])"
                else -> "\\A"
            }
            ANCHOR_G -> when {
                mode == EditorRegexMode.FREE -> NEVER
                // 起点变体只在搜索起点处求值：式首后顾里的 \G 恒成立，别的 \G 钉在起点
                mode == EditorRegexMode.START && inLeadingLookbehind -> "(?:)"
                else -> "^"
            }
            else -> fail("未知的锚点")
        }

        private fun quantifier(node: RepeatNode): String {
            val base = when {
                node.min == 0 && node.max == -1 -> "*"
                node.min == 1 && node.max == -1 -> "+"
                node.min == 0 && node.max == 1 -> "?"
                node.max == -1 -> "{${node.min},}"
                node.min == node.max -> "{${node.min}}"
                else -> "{${node.min},${node.max}}"
            }
            return when (node.mode) {
                1 -> "$base?"
                2 -> "$base+"
                else -> base
            }
        }
    }

    // ───────────────── 小工具 ─────────────────

    private fun isXSpace(c: Char): Boolean =
        c == ' ' || c == '\t' || c == '\n' || c == '\u000B' || c == '\u000C' || c == '\r'

    private fun isHex(c: Char): Boolean = c.isDigit() || c in 'a'..'f' || c in 'A'..'F'

    /** 码点写成 `\xHH` / `\x{HHHH}` —— 范围端点与八进制都用它，免得两边引擎对 `-` 与八进制的理解不同。 */
    private fun hexText(codePoint: Int): String {
        val hex = Integer.toHexString(codePoint).uppercase()
        return if (codePoint < 0x100) "\\x" + hex.padStart(2, '0') else "\\x{$hex}"
    }

    private fun charNode(codePoint: Int): LiteralNode {
        val text = when {
            codePoint == ' '.code -> "\\x20"
            codePoint == '\n'.code -> "\\n"
            codePoint == '\r'.code -> "\\r"
            codePoint == '\t'.code -> "\\t"
            codePoint == 0x0C -> "\\f"
            codePoint < 0x20 || codePoint == 0x7F -> hexText(codePoint)
            codePoint in 0x21..0x7E && !Character.isLetterOrDigit(codePoint) ->
                "\\" + codePoint.toChar()
            else -> String(Character.toChars(codePoint))
        }
        return LiteralNode(text, codePoint)
    }

    private fun classLiteralText(codePoint: Int): String = when {
        codePoint == ' '.code -> "\\x20"
        codePoint == '\n'.code -> "\\n"
        codePoint == '\r'.code -> "\\r"
        codePoint == '\t'.code -> "\\t"
        codePoint == 0x0C -> "\\f"
        codePoint < 0x20 || codePoint == 0x7F -> hexText(codePoint)
        codePoint in 0x21..0x7E && !Character.isLetterOrDigit(codePoint) ->
            "\\" + codePoint.toChar()
        else -> String(Character.toChars(codePoint))
    }
}

/** 正则的用途：`match` / `begin` 还是 `end` / `while`。 */
internal enum class EditorRegexKind {
    /** `match` / `begin`：式子里的 `\N`、`\k<名字>` 指本式自己的捕获组。 */
    MATCH,

    /** `end` / `while`：式子里的 `\N` 指 begin 那次匹配捕获到的文本，运行时再填。 */
    TEMPLATE,
}

/** `\G` 在一次搜索里的状态：决定用哪一份译文。 */
internal enum class EditorRegexMode {
    /** `\G` 不成立：普通的往后搜。 */
    FREE,

    /** `\G` 在搜索起点成立：起点处 `\G` 算真，别的分支照常往后搜。 */
    ANCHORED,

    /** 只在搜索起点处求值，且式首后顾里的 `\G` 恒成立（后顾在克隆的匹配器里求值，认不出搜索起点）。 */
    START,
}

/**
 * 一条原文的翻译结果。
 *
 * [variants] 按 `(allowA ? 1 : 0) + 2 * 模式` 取（见 [variant]）：不含 `\A` / `\G` 的式子六份是同一份文本。
 * 扫描器按「是不是首行」决定 allowA、按「当前位置是不是上次匹配结束处」决定模式。
 *
 * [slots]：译文里第 i 个捕获组（从 1 数）对应原文的第几组。子表达式调用是「把组的正文原样再执行一遍」，
 * 贴进来的副本在 `java.util.regex` 里会拿到新的组号，匹配完要按这张表并回原组号（见 `EditorRegex`）。
 *
 * [volatileGroups]：负向前瞻里的组，匹配成功后也报「没参与」（Oniguruma 在前瞻失败后恢复捕获，JDK 不恢复）。
 */
internal class EditorTranslatedRegex internal constructor(
    val source: String,
    val kind: EditorRegexKind,
    val unsupported: String?,
    val groupCount: Int,
    val hasStartAnchor: Boolean,
    val hasMatchAnchor: Boolean,
    val gInLeadingLookbehind: Boolean,
    val depthCapped: Boolean,
    val volatileGroups: IntArray,
    private val variants: Array<String>,
    val slots: IntArray,
) {
    /** [allowA]：当前是不是首行（`\A` 成不成立）；[mode]：见 [EditorRegexMode]。没用到的组合是空串。 */
    fun variant(allowA: Boolean, mode: EditorRegexMode): String =
        variants[(if (allowA) 1 else 0) + 2 * mode.ordinal]
}
