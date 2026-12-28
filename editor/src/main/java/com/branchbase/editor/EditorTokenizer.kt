package com.branchbase.editor

import java.util.Locale

/**
 * 行分词器（versionCode 769）：一行文本 + 上一行留下的状态 → 这一行的 token + 留给下一行的状态。
 *
 * 规矩按 TextMate 的来：
 * - 每一步在当前层的候选规则里找**最靠左**的匹配（一样靠左时取排在前面的）；`end` 默认排在最前，
 *   `applyEndPatternLast` 的规则排在最后；
 * - `match` 命中就出一段 token；begin-end 命中就压一层，begin 与 end 之间另挂 `contentName`，
 *   `end` 命中就弹一层；begin-while 命中也压一层，这一层没有 `end`，每行开头拿 `while` 问一次
 *   （从外到里逐层问），不中就退出来；
 * - 捕获组（`captures` / `beginCaptures` / `endCaptures`）按组号把作用域叠在那一段上，捕获里挂了
 *   `patterns` 的把那一段交给子规则再分一遍；
 * - `\G` 只在「当前位置正好是锚点」时成立，`\A` 只在文件的第一行行首成立。锚点跟着 begin 匹配走：begin
 *   命中后锚点是它的结束处；行首一般没有锚点，但上一行的 begin 匹配把行尾的换行也吃掉了时，锚点落在行首
 *   （多行规则的开头写在行尾，下一行从它后面接着扫）；`end` 弹层之后，锚点回到被弹掉的那一层压栈时的锚点
 *   （不是 end 的结束处）；`match` 规则命中后锚点不动（它不改变「上一段是谁结束的」）。栈帧里记的锚点只在
 *   压栈的那一行里算数：每行开头都从零开始，别的行压的层弹掉之后不留锚点。
 *
 * 行尾：每行按「行文本 + 一个换行」去匹配，换行本身不产出 token。这样 `$`、`(?=\n)`、`(?<=\n)`
 * 这些「到行尾为止」的写法能在行尾成立（24 个语法里 C 的 `#define` 续行、C++ 的宏续行就是这么写的）；
 * 起点落在行尾之后的匹配按行尾算。
 *
 * 零长度：`end` 命中零长度也弹层；`begin` 命中零长度也压层（`(?=…)`、`(?<=…)` 开头的规则靠它），
 * 但同一条规则在同一个位置上只许零长度压一次（否则 begin 零长度、end 零长度会在原地来回）；
 * `match` 命中零长度不选 —— 选了位置不动，会原地打转。
 *
 *
 * 捕获里挂子规则：那一段的作用域从外层算起、只叠这个捕获自己的名字，不带包着它的那些捕获的作用域
 * （与 TextMate 引擎一致：C++ 类头的 `meta.head.class.cpp` 因此只盖住 `class` 那个词）。
 *
 * 已知边界：
 * - 单行最多 [MAX_STEPS] 步，超过就把剩下的按当前作用域输出（防语法写错导致死循环）。
 * - 捕获里挂的子规则里打开的 begin-end 到捕获结束为止，不跨行。
 */
internal class EditorTokenizer(private val syntax: EditorSyntax) {

    /** 分词一行。[state] 是上一行留下的状态；第一行传 null。 */
    fun tokenize(line: String, state: EditorStateStack? = null): EditorTokenizeResult {
        val stack = state ?: syntax.rootState
        val out = LineTokens(line.length)
        // 标记「这一行」：栈帧里记的锚点只在压栈的那一行里算数（见 [scan]）
        val lineMark = Any()
        val text = line + "\n"
        // 每行开头先把还开着的 begin-while 层问一遍（第一行没有状态，无从问起）
        val start = if (state == null) WhileStart(stack, 0, -1, true) else checkWhile(text, line.length, stack, out, lineMark)
        val end = scan(text, start.pos, line.length, start.stack, start.isFirstLine, out, 0, lineMark, start.anchor)
        // 空行没有字符可画，还是给一个零长度的 token：这一行的作用域（块注释里的空行仍是注释）
        val tokens = if (out.tokens.isEmpty()) listOf(EditorToken(0, 0, end.scopes)) else out.tokens
        return EditorTokenizeResult(tokens, end)
    }

    /**
     * 在 [text] 的 [from]..[to] 上跑扫描循环，返回结束时的状态栈。
     *
     * [to] 之前的文本产出 token；`to` 之后的内容（主扫描里是那个虚拟换行）只用来让行尾的断言成立。
     */
    private fun scan(
        text: String,
        from: Int,
        to: Int,
        initial: EditorStateStack,
        isFirstLine: Boolean,
        out: LineTokens,
        depth: Int,
        lineMark: Any,
        anchor: Int,
    ): EditorStateStack {
        var stack = initial
        var pos = from
        // 锚点：`\G` 只在这里成立。行首一般没有锚点（-1）；上一行的 begin 匹配把换行也吃掉了时，
        // 这一行从那次匹配的结束处接着扫，锚点落在行首（0）；while 检查里中了的话是那次匹配的结束处。
        var anchor = anchor
        // 在本轮起点上已经零长度压过层的规则；匹配一旦越过起点就清空
        //（只在起点上记：零长度的 begin 出现在起点右边时不算数 —— TextMate 引擎里没有这道闸，
        //  它在那个位置上还能再压一次；真来回个没完由步数上限兜底）
        var zeroBegun: MutableSet<EditorCompiledRule>? = null
        var steps = 0
        while (true) {
            if (++steps > MAX_STEPS) {
                out.produce(stack.scopes, pos, to)
                return stack
            }
            val top = stack
            val found = findBest(text, pos, to, top, isFirstLine, anchor, zeroBegun)
            if (found == null) {
                out.produce(stack.scopes, pos, to)
                return stack
            }
            val groups = found.groups
            // 匹配可以吃到行尾之后（把那个虚拟换行也吃掉）：token 只到行尾为止，但扫描位置与锚点跟着匹配走
            val rawEnd = groups[1]
            val start = minOf(groups[0], to)
            val end = minOf(rawEnd, to)
            if (start > pos) out.produce(stack.scopes, pos, start)
            if (rawEnd > pos) zeroBegun = null

            if (found.isEnd) {
                // `end` 命中：end 那一下用这一层不含 contentName 的作用域（规则名里的 `$N` 按 begin 那次匹配算），然后弹层
                emitCaptures(top.endRule!!.endCaptures, groups, top.nameScopes, start, end, text, isFirstLine, out, depth, lineMark)
                stack = top.parent!!
                // 弹层之后锚点回到被弹掉的那一层压栈时的锚点（不是 end 的结束处）：C 的函数规则靠
                // `(?<!\G)(?<=\))` 在参数表右括号后面收尾，Swift 的继承子句靠 `(?<!\G)` 在类型名后面收尾。
                // 那一层是别的行压的：它记的锚点早就不算了
                anchor = if (top.lineMark === lineMark) top.anchorPos else -1
                pos = rawEnd
                continue
            } else when (val rule = found.rule) {
                is EditorMatchRule -> {
                    val scopes = stack.scopes.push(substitute(rule.name, text, groups)).push(substitute(rule.contentName, text, groups))
                    emitCaptures(rule.captures, groups, scopes, start, end, text, isFirstLine, out, depth, lineMark)
                }
                is EditorBeginEndRule -> {
                    val nameScopes = stack.scopes.push(substitute(rule.name, text, groups))
                    emitCaptures(rule.beginCaptures, groups, nameScopes, start, end, text, isFirstLine, out, depth, lineMark)
                    val contentScopes = nameScopes.push(substitute(rule.contentName, text, groups))
                    stack = EditorStateStack.frame(
                        stack, rule, endCapturesOf(rule, groups, text), contentScopes, nameScopes,
                        anchor, rawEnd == text.length, lineMark,
                    )
                    if (rawEnd <= pos) {
                        val begun = zeroBegun ?: HashSet<EditorCompiledRule>().also { zeroBegun = it }
                        begun += rule
                    }
                    anchor = rawEnd
                }
                is EditorBeginWhileRule -> {
                    val nameScopes = stack.scopes.push(substitute(rule.name, text, groups))
                    emitCaptures(rule.beginCaptures, groups, nameScopes, start, end, text, isFirstLine, out, depth, lineMark)
                    val contentScopes = nameScopes.push(substitute(rule.contentName, text, groups))
                    stack = EditorStateStack.whileFrame(
                        stack, rule, capturesOf(rule.whileRegex, rule.begin.groupCount, groups, text), contentScopes, nameScopes,
                        anchor, rawEnd == text.length, lineMark,
                    )
                    if (rawEnd <= pos) {
                        val begun = zeroBegun ?: HashSet<EditorCompiledRule>().also { zeroBegun = it }
                        begun += rule
                    }
                    anchor = rawEnd
                }
            }
            pos = rawEnd
        }
    }

    private class Found(val rule: EditorCompiledRule, val groups: IntArray, val isEnd: Boolean)

    /** 每行开头 while 检查之后的状态：从哪儿接着扫、锚点在哪、还算不算首行。 */
    private class WhileStart(val stack: EditorStateStack, val pos: Int, val anchor: Int, val isFirstLine: Boolean)

    /**
     * 每行开头：栈里还开着的 begin-while 层从外到里各拿 `while` 问一次（从当前位置往后搜）。
     *
     * 中了：这一段按该层的作用域出 token（`whileCaptures` 照常叠），位置挪到匹配结束处，锚点也在那儿；
     * 不中：这一层连同它里面的层一起退出来，剩下的行从它的外一层接着扫。
     */
    private fun checkWhile(
        text: String,
        to: Int,
        initial: EditorStateStack,
        out: LineTokens,
        lineMark: Any,
    ): WhileStart {
        // 行首一般没有锚点（-1）；上一行的 begin 匹配把换行也吃掉了时，锚点落在行首（0）
        var anchor = if (initial.beginCapturedEol) 0 else -1
        val frames = ArrayList<EditorStateStack>()
        var node: EditorStateStack? = initial
        while (node != null) {
            if (node.whileRule != null) frames.add(node)
            node = node.parent
        }
        if (frames.isEmpty()) return WhileStart(initial, 0, anchor, false)
        var stack = initial
        var pos = 0
        var isFirstLine = false
        for (i in frames.indices.reversed()) {
            val frame = frames[i]
            val rule = frame.whileRule!!
            val captures = frame.whileCaptures
            val groups = if (captures != null) {
                rule.whileRegex.findWithCaptures(text, pos, isFirstLine, pos == anchor, captures)
            } else {
                rule.whileRegex.find(text, pos, isFirstLine, pos == anchor)
            }
            if (groups == null) {
                stack = frame.parent!!
                break
            }
            val start = minOf(groups[0], to)
            val end = minOf(groups[1], to)
            if (start > pos) out.produce(frame.scopes, pos, start)
            emitCaptures(rule.whileCaptures, groups, frame.scopes, start, end, text, isFirstLine, out, 0, lineMark)
            anchor = groups[1]
            if (groups[1] > pos) {
                pos = groups[1]
                isFirstLine = false
            }
        }
        return WhileStart(stack, pos, anchor, isFirstLine)
    }

    /**
     * 当前层的候选里最靠左的匹配（一样靠左取排在前面的）。
     *
     * 一格一格往右试：每一格上按候选顺序各试一次，第一个试中的就是结果。这与「每条规则各搜一遍、再比谁靠左」
     * 是同一个答案，但省掉了「搜了半行没搜到」的那一大截 —— 一条没命中的规则要把剩下的整行试遍才肯罢休。
     * `\G` 只在 [anchor] 那一格成立（[pos] 往右的格子不是搜索起点）。
     */
    private fun findBest(
        text: String,
        pos: Int,
        to: Int,
        top: EditorStateStack,
        isFirstLine: Boolean,
        anchor: Int,
        zeroBegun: Set<EditorCompiledRule>?,
    ): Found? {
        var at = pos
        while (at <= text.length) {
            val found = findAt(text, at, to, top, isFirstLine, at == anchor, zeroBegun, at == pos)
            if (found != null) return found
            at++
        }
        return null
    }

    /** 在 [at] 这一格上按候选顺序试一遍：`end` 默认最前，`applyEndPatternLast` 的最后。 */
    private fun findAt(
        text: String,
        at: Int,
        to: Int,
        top: EditorStateStack,
        isFirstLine: Boolean,
        allowG: Boolean,
        zeroBegun: Set<EditorCompiledRule>?,
        isStart: Boolean,
    ): Found? {
        val endRule = top.endRule
        if (endRule != null && !endRule.applyEndPatternLast) {
            matchEnd(endRule, top, text, at, isFirstLine, allowG)?.let { return it }
        }
        for (rule in top.patterns) {
            matchRule(rule, text, at, to, isFirstLine, allowG, zeroBegun, isStart)?.let { return it }
        }
        if (endRule != null && endRule.applyEndPatternLast) {
            matchEnd(endRule, top, text, at, isFirstLine, allowG)?.let { return it }
        }
        return null
    }

    private fun matchRule(
        rule: EditorCompiledRule,
        text: String,
        at: Int,
        to: Int,
        isFirstLine: Boolean,
        allowG: Boolean,
        zeroBegun: Set<EditorCompiledRule>?,
        isStart: Boolean,
    ): Found? {
        when (rule) {
            is EditorMatchRule -> {
                // 起点在行尾之后的 match 不选（只会吃掉那个虚拟换行，位置不动）
                if (at >= to) return null
                val groups = rule.regex.matchHere(text, at, isFirstLine, allowG) ?: return null
                // 零长度的 match 不选
                if (groups[1] <= at) return null
                return Found(rule, groups, false)
            }
            is EditorBeginEndRule, is EditorBeginWhileRule -> {
                val groups = rule.regex.matchHere(text, at, isFirstLine, allowG) ?: return null
                // 零长度的 begin：同一个位置上同一条规则只许压一次
                if (isStart && groups[1] <= at && zeroBegun != null && rule in zeroBegun) return null
                return Found(rule, groups, false)
            }
        }
    }

    private fun matchEnd(
        rule: EditorBeginEndRule,
        top: EditorStateStack,
        text: String,
        at: Int,
        isFirstLine: Boolean,
        allowG: Boolean,
    ): Found? {
        val regex = rule.end ?: return null
        val groups = if (top.endCaptures != null) {
            regex.matchHereWithCaptures(text, at, isFirstLine, allowG, top.endCaptures)
        } else {
            regex.matchHere(text, at, isFirstLine, allowG)
        }
        return groups?.let { Found(rule, it, true) }
    }

    /** `end` 里的 `\N` 要用的捕获文本（begin 那次匹配捕获到的）；`end` 没有反向引用时返回 null。 */
    private fun endCapturesOf(rule: EditorBeginEndRule, groups: IntArray, text: String): ((Int) -> String?)? =
        capturesOf(rule.end ?: return null, rule.begin.groupCount, groups, text)

    /** `end` / `while` 里的 `\N` 要用的捕获文本（begin 那次匹配捕获到的）；没有反向引用时返回 null。 */
    private fun capturesOf(regex: EditorRegex, groupCount: Int, groups: IntArray, text: String): ((Int) -> String?)? {
        if (!regex.hasBackrefs) return null
        val texts = arrayOfNulls<String>(groupCount + 1)
        for (i in texts.indices) {
            val start = groups[i * 2]
            if (start >= 0) texts[i] = text.substring(start, groups[i * 2 + 1])
        }
        return { group -> texts.getOrNull(group) }
    }

    private class Open(val scopes: EditorScopeStack, val start: Int, val end: Int)

    /**
     * 作用域名里可以嵌 `$N`：换成同一次匹配第 N 组捕获到的文本；`${N:/downcase}`、`${N:/upcase}`
     * 换成那一组文本并折大小写（CSS 的 `keyword.other.unit.${2:/downcase}.css`）。规则名与捕获名都适用
     * （C 的 `storage.type.$1.c`、HTML 的 `meta.attribute.$1.html`、shell 的 `string.quoted.heredoc.indent.$3`）；
     * begin-end 规则的 `name` / `contentName` 按 begin 那次匹配算，`end` 那一下沿用 begin 时算好的规则名。
     * 那一组没参与匹配时原样留着。
     *
     * 换完之后再按空格拆一次（versionCode 823）：捕获文本里带空格时它就是几个作用域（与 TextMate 引擎
     * 「先替换、再拆」的顺序一致）；编译时已经拆过的名字（[EditorSyntax] 的 `scopes`）在这里不受影响。
     */
    private fun substitute(names: List<String>, text: String, groups: IntArray): List<String> {
        if (names.isEmpty() || names.none { '$' in it }) return names
        return names.flatMap { name ->
            if ('$' !in name) return@flatMap listOf(name)
            val out = StringBuilder(name.length)
            var i = 0
            while (i < name.length) {
                val c = name[i]
                if (c != '$' || i + 1 >= name.length) {
                    out.append(c)
                    i++
                    continue
                }
                // `$N` 或 `${N:/downcase}`、`${N:/upcase}`
                val braced = name[i + 1] == '{'
                if (!braced && !name[i + 1].isDigit()) {
                    out.append(c)
                    i++
                    continue
                }
                var j = i + if (braced) 2 else 1
                val digitsStart = j
                while (j < name.length && name[j].isDigit()) j++
                if (j == digitsStart) {
                    out.append(c)
                    i++
                    continue
                }
                val index = name.substring(digitsStart, j).toInt()
                var transform = ""
                if (braced) {
                    if (name.startsWith(":/", j)) {
                        val end = name.indexOf('}', j + 2)
                        if (end < 0) {
                            out.append(c)
                            i++
                            continue
                        }
                        transform = name.substring(j + 2, end)
                        j = end + 1
                    } else if (j < name.length && name[j] == '}') {
                        j++
                    } else {
                        out.append(c)
                        i++
                        continue
                    }
                }
                val start = if (index * 2 + 1 < groups.size) groups[index * 2] else -1
                if (start < 0) {
                    out.append(name, i, j)
                } else {
                    val captured = text.substring(start, groups[index * 2 + 1])
                    out.append(
                        when (transform) {
                            "downcase" -> captured.lowercase(Locale.ROOT)
                            "upcase" -> captured.uppercase(Locale.ROOT)
                            else -> captured
                        }
                    )
                }
                i = j
            }
            out.toString().split(' ').filter { it.isNotEmpty() }
        }
    }

    /**
     * 把一次匹配的 [from]..[to] 产出成 token：按组号把捕获的作用域叠上去。
     *
     * 捕获可以嵌套（组 1 包着组 2），不嵌套的按先后各出一段；没参与匹配的组跳过。
     */
    private fun emitCaptures(
        captures: Array<EditorCompiledCapture?>?,
        groups: IntArray,
        base: EditorScopeStack,
        from: Int,
        to: Int,
        text: String,
        isFirstLine: Boolean,
        out: LineTokens,
        depth: Int,
        lineMark: Any,
    ) {
        var cursor = from
        if (captures != null) {
            val open = ArrayDeque<Open>()
            val count = minOf(captures.size, groups.size / 2)
            for (i in 0 until count) {
                val capture = captures[i] ?: continue
                val rawStart = groups[i * 2]
                if (rawStart < 0) continue
                val start = minOf(rawStart, to)
                val end = minOf(groups[i * 2 + 1], to)
                // 落在已经输出过的范围里（前面带子规则的捕获把那一段整个分过了）：不再叠
                if (start < cursor) continue
                while (open.isNotEmpty() && open.last().end <= start) {
                    val inner = open.removeLast()
                    out.produce(inner.scopes, maxOf(cursor, inner.start), inner.end)
                    cursor = maxOf(cursor, inner.end)
                }
                val under = open.lastOrNull()?.scopes ?: base
                if (start > cursor) {
                    out.produce(under, cursor, start)
                    cursor = start
                }
                if (!capture.patterns.isEmpty && depth < MAX_CAPTURE_DEPTH && end > start) {
                    // 捕获里挂了子规则：那一段交给子规则再分一遍（只看得到这一段，结束时不留状态）。
                    // 这一段的作用域从外层算起，只叠这个捕获自己的名字 —— 不带包着它的那些捕获的作用域
                    // （C++ 的类头 `meta.head.class.cpp` 在 TextMate 引擎里因此只盖住 `class` 那个词）。
                    val nestedScopes = base.push(substitute(capture.name, text, groups)).push(substitute(capture.contentName, text, groups))
                    val nested = EditorStateStack.capture(capture.patterns.get(), nestedScopes)
                    scan(text.substring(0, end), start, end, nested, isFirstLine, out, depth + 1, lineMark, -1)
                    cursor = end
                } else {
                    val captureScopes = under.push(substitute(capture.name, text, groups)).push(substitute(capture.contentName, text, groups))
                    open.addLast(Open(captureScopes, start, end))
                }
            }
            while (open.isNotEmpty()) {
                val inner = open.removeLast()
                out.produce(inner.scopes, maxOf(cursor, inner.start), inner.end)
                cursor = maxOf(cursor, inner.end)
            }
        }
        if (cursor < to) out.produce(base, cursor, to)
    }

    /** 一行的 token 缓冲：首尾相接、同作用域的相邻段并成一段。 */
    private class LineTokens(private val limit: Int) {
        private val list = ArrayList<EditorToken>()
        private var lastEnd = 0

        val tokens: List<EditorToken> get() = list

        fun produce(scopes: EditorScopeStack, start: Int, end: Int) {
            val from = start.coerceIn(lastEnd, limit)
            val to = end.coerceIn(from, limit)
            if (to <= from) return
            val last = list.lastOrNull()
            if (last != null && last.scopes === scopes && last.end == from) {
                last.end = to
            } else {
                list.add(EditorToken(from, to, scopes))
            }
            lastEnd = to
        }
    }

    private companion object {
        /** 单行最多扫这么多步。 */
        const val MAX_STEPS = 4096

        /** 捕获里挂的子规则最多再套几层。 */
        const val MAX_CAPTURE_DEPTH = 8
    }
}

/**
 * 作用域栈的一个节点：父节点 + 这一层新加的作用域。
 *
 * 不可变；两个 token 的作用域栈是同一个对象就说明作用域完全一样（[EditorToken] 靠这个合并相邻段）。
 */
internal class EditorScopeStack private constructor(
    val parent: EditorScopeStack?,
    val names: List<String>,
    val size: Int,
) {

    fun push(names: List<String>): EditorScopeStack =
        if (names.isEmpty()) this else EditorScopeStack(this, names, size + names.size)

    /** 从外到里的完整作用域列表。 */
    fun toList(): List<String> {
        if (parent == null) return names
        val nodes = ArrayList<EditorScopeStack>()
        var node: EditorScopeStack? = this
        while (node != null) {
            nodes.add(node)
            node = node.parent
        }
        val out = ArrayList<String>(size)
        for (i in nodes.indices.reversed()) out.addAll(nodes[i].names)
        return out
    }

    companion object {
        val EMPTY = EditorScopeStack(null, emptyList(), 0)
    }
}

/** 一段 token：在这一行里的起止位置 + 这段的作用域栈。 */
internal class EditorToken(val start: Int, var end: Int, val scopes: EditorScopeStack)

/** 一行的分词结果：token 列表 + 留给下一行的状态。 */
internal class EditorTokenizeResult(val tokens: List<EditorToken>, val state: EditorStateStack)

/**
 * 状态栈：根 + 逐层打开的 begin-end 规则。
 *
 * 不可变，跨行缓存时按引用比较（同一个对象 = 同一个状态）。
 */
internal class EditorStateStack private constructor(
    val parent: EditorStateStack?,
    val depth: Int,
    /** 这一层是哪条规则打开的；根与「捕获里挂的子规则」那一层是 null。 */
    val rule: EditorCompiledRule?,
    /** 这一层要扫的候选规则。 */
    val patterns: List<EditorCompiledRule>,
    /** 离开这一层要匹配的 `end`；没有 `end`（根、捕获、进去就出不来的规则）是 null。 */
    val endRule: EditorBeginEndRule?,
    /** `end` 里的 `\N` 要用的捕获文本；`end` 没有反向引用时是 null。 */
    val endCaptures: ((Int) -> String?)?,
    /** begin-while 层：每行开头要拿 `while` 问一次；别的层是 null。 */
    val whileRule: EditorBeginWhileRule?,
    /** `while` 里的 `\N` 要用的捕获文本；`while` 没有反向引用时是 null。 */
    val whileCaptures: ((Int) -> String?)?,
    /** 这一层正文的作用域。 */
    val scopes: EditorScopeStack,
    /** 这一层 begin 那一下的作用域（父层 + 规则名）；`end` 那一下也用它（不含 `contentName`）。 */
    val nameScopes: EditorScopeStack,
    /** 压这一层时的锚点；这一层弹掉之后 `\G` 回到这里（根与捕获层是 -1）。只在 [lineMark] 那一行里算数。 */
    val anchorPos: Int,
    /** 压这一层的 begin 匹配把行尾的换行也吃掉了：下一行行首的锚点落在 0。 */
    val beginCapturedEol: Boolean,
    /** 压这一层时所在的那一行（[EditorTokenizer.tokenize] 每次调用新建一个标记）。 */
    val lineMark: Any?,
) {
    companion object {

        fun root(syntax: EditorSyntax): EditorStateStack =
            EditorStateStack(
                null, 0, null, syntax.rootPatterns.get(), null, null, null, null,
                syntax.rootScopes, syntax.rootScopes, -1, false, null,
            )

        /** 捕获里挂的子规则：独立的一层，扫完就丢。 */
        fun capture(patterns: List<EditorCompiledRule>, scopes: EditorScopeStack): EditorStateStack =
            EditorStateStack(null, 0, null, patterns, null, null, null, null, scopes, scopes, -1, false, null)

        fun frame(
            parent: EditorStateStack,
            rule: EditorBeginEndRule,
            endCaptures: ((Int) -> String?)?,
            scopes: EditorScopeStack,
            nameScopes: EditorScopeStack,
            anchorPos: Int,
            beginCapturedEol: Boolean,
            lineMark: Any?,
        ): EditorStateStack = EditorStateStack(
            parent, parent.depth + 1, rule, rule.patterns.get(), rule, endCaptures, null, null,
            scopes, nameScopes, anchorPos, beginCapturedEol, lineMark,
        )

        /** begin-while 压的一层：没有 `end`，每行开头拿 `while` 问一次。 */
        fun whileFrame(
            parent: EditorStateStack,
            rule: EditorBeginWhileRule,
            whileCaptures: ((Int) -> String?)?,
            scopes: EditorScopeStack,
            nameScopes: EditorScopeStack,
            anchorPos: Int,
            beginCapturedEol: Boolean,
            lineMark: Any?,
        ): EditorStateStack = EditorStateStack(
            parent, parent.depth + 1, rule, rule.patterns.get(), null, null, rule, whileCaptures,
            scopes, nameScopes, anchorPos, beginCapturedEol, lineMark,
        )
    }
}
