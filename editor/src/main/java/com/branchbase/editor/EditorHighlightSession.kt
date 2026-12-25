package com.branchbase.editor

import kotlin.math.max
import kotlin.math.min

/**
 * 高亮会话（versionCode 773）：一份正文 + 一个语法 → 某几行的 token。
 *
 * 分词器是一行一行往下算的：第 N 行要接着第 N−1 行留下的状态。直接「要哪几行算哪几行」做不到，
 * 会话替调用方把中间那段补上，并记住算过的结果：
 *
 * - **行索引**：每个逻辑行的起始偏移（只记到扫过的位置，按需往前扫）；
 * - **行末状态**：前 [computed] 行的行末状态。状态栈是不可变的，跨行缓存按引用比较；
 * - **token 缓存**：只留最近问过的那一段窗口附近的行（不整篇留）；
 * - **改动后重算到收敛**：正文变了只从改动所在的行起重算；算到某一行发现它的行末状态与改动前
 *   同一行的状态「是同一个」，后面那些行就不用再算了（它们的正文没动、起始状态也没变，结果必然一样）。
 *   打字时绝大多数改动只影响当前这一行；
 * - **时间预算**：一次 [highlight] 最多算到 [deadline]，算不完就返回 `complete = false`，调用方过一会儿再来。
 *   跳进一个大文件时不会把主线程卡死 —— 颜色是慢慢补上的。
 *
 * 只在主线程上用（读的是调用方那份可编辑文本，不另存一份）。
 * 出过错由调用方兜：这个类里的方法不自己吞异常。
 */
internal class EditorHighlightSession(syntax: EditorSyntax, theme: EditorTheme) {

    /** 主题：明暗切换时调用方换掉它，token 缓存不用动。 */
    var theme: EditorTheme = theme

    private val tokenizer = EditorTokenizer(syntax)

    /** 正文：调用方那份可编辑文本（它的 `indexOf` 会按 span 逐段拷贝，这里只按字符读）。 */
    private var text: CharSequence = ""

    /** 行索引：第 i 个逻辑行的起始偏移。 */
    private var lineStarts = IntArray(INITIAL_CAPACITY)

    /** [lineStarts] 的有效条数（至少 1）。 */
    private var knownLines = 0

    /** 最后一行已经找到：后面没有换行符了。 */
    private var scanDone = false

    /** 前 [computed] 行的行末状态（`endStates[0 until computed]`）。 */
    private var endStates = arrayOfNulls<EditorStateStack>(INITIAL_CAPACITY)
    private var computed = 0

    /** 行号 → 那一行的 token（只留窗口附近的）。 */
    private val tokens = HashMap<Int, List<EditorToken>>()

    /** 上一次改动；还没收敛。 */
    private var pendingEdit: PendingEdit? = null

    private class PendingEdit(
        val start: Int,
        val end: Int,
        val deltaChars: Int,
        val deltaLines: Int,
        val oldStarts: IntArray,
        val oldStates: Array<EditorStateStack?>,
        val oldTokens: Map<Int, List<EditorToken>>,
        val oldComputed: Int,
        val oldKnown: Int,
        val oldScanDone: Boolean,
        val oldLength: Int,
    )

    /** 换了一整段正文（切文件、回灌草稿）：之前算的全不算。 */
    fun reset(text: CharSequence) {
        this.text = text
        lineStarts[0] = 0
        knownLines = 1
        scanDone = false
        computed = 0
        tokens.clear()
        pendingEdit = null
    }

    /**
     * 正文变了：[start] 处删掉 [removed] 个字符、插入 [inserted] 个字符；删掉 / 插入的文本里各有几个换行符一并给。
     * [text] 是变化之后的那份正文。
     *
     * 改动点之前的行起点、状态、token 全部照旧；之后的先作废，等 [highlight] 再算。
     */
    fun onTextChanged(
        text: CharSequence,
        start: Int,
        removed: Int,
        inserted: Int,
        removedNewlines: Int,
        insertedNewlines: Int,
    ) {
        val edit = PendingEdit(
            start = start,
            end = start + inserted,
            deltaChars = inserted - removed,
            deltaLines = insertedNewlines - removedNewlines,
            oldStarts = lineStarts.copyOf(knownLines),
            oldStates = endStates.copyOf(computed),
            oldTokens = HashMap(tokens),
            oldComputed = computed,
            oldKnown = knownLines,
            oldScanDone = scanDone,
            oldLength = text.length - (inserted - removed),
        )
        this.text = text
        val line = lineAt(start)
        knownLines = line + 1
        scanDone = false
        computed = min(computed, line)
        tokens.keys.filter { it >= line }.forEach { tokens.remove(it) }
        pendingEdit = edit
    }

    /** [offset] 所在的逻辑行（0 起）。 */
    fun lineAt(offset: Int): Int {
        val target = offset.coerceIn(0, text.length)
        // 还没扫到：把行起点补到 target 之后
        while (!scanDone && lineStarts[knownLines - 1] <= target) {
            if (lineStart(knownLines) < 0) break
        }
        var low = 0
        var high = knownLines - 1
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (lineStarts[mid] <= target) low = mid else high = mid - 1
        }
        return low
    }

    /**
     * 要第 [firstLine]..[lastLine] 行（都从 0 起，含两端）的 token。
     *
     * 返回的窗口里 [EditorHighlightWindow.ready] 是**已经算好**的行：算到 [deadline]（`System.nanoTime()` 口径）
     * 还没算完就是 `complete = false`，一行都没算好时 `ready` 是 null —— 调用方该过一会儿再来。
     */
    fun highlight(firstLine: Int, lastLine: Int, deadline: Long): EditorHighlightWindow {
        val first = max(0, firstLine)
        var last = lastLine
        if (last < first) return EditorHighlightWindow(null, null, true, this)
        if (lineStart(last) < 0) {
            while (lineStart(knownLines) >= 0) Unit
            last = knownLines - 1
            if (last < first) return EditorHighlightWindow(null, null, true, this)
        }
        var complete = advance(last, deadline)
        var readyTo = min(last, computed - 1)
        if (complete && readyTo >= first) {
            // 行末状态都在，但 token 只留窗口附近的：滚回去时要重新分词这一段（状态是现成的）
            var line = first
            while (line <= readyTo) {
                if (!tokens.containsKey(line)) {
                    if (line > first && System.nanoTime() - deadline >= 0) {
                        complete = false
                        break
                    }
                    tokens[line] = tokenizeLine(line)
                }
                line++
            }
            readyTo = line - 1
        }
        val ready = if (readyTo >= first) first..readyTo else null
        prune(first, last)
        return EditorHighlightWindow(first..last, ready, complete, this)
    }

    /** 第 [line] 行的 token（行末状态已经算过；只用于 token 被清掉之后重新取）。 */
    private fun tokenizeLine(line: Int): List<EditorToken> {
        val start = lineStart(line)
        val end = nextNewline(start).let { if (it < 0) text.length else it }
        val previous = if (line == 0) null else endStates[line - 1]
        return tokenizer.tokenize(text.subSequence(start, end).toString(), previous).tokens
    }

    /** 窗口里第 [line] 行的 token（只有 [EditorHighlightWindow.ready] 里的行保证有）。 */
    fun tokensOf(line: Int): List<EditorToken>? = tokens[line]

    /** 第 [line] 行的起始偏移。 */
    fun startOf(line: Int): Int = lineStarts[line]

    // ───────────────────── 内部 ─────────────────────

    /** 第 [line] 行的起始偏移；这一行不存在返回 -1。 */
    private fun lineStart(line: Int): Int {
        if (line < knownLines) return lineStarts[line]
        if (scanDone) return -1
        var from = lineStarts[knownLines - 1]
        while (knownLines <= line) {
            val newline = nextNewline(from)
            if (newline < 0) {
                scanDone = true
                return -1
            }
            from = newline + 1
            if (knownLines == lineStarts.size) lineStarts = lineStarts.copyOf(lineStarts.size * 2)
            lineStarts[knownLines++] = from
        }
        return from
    }

    private fun nextNewline(from: Int): Int {
        var i = max(from, 0)
        val length = text.length
        while (i < length) {
            if (text[i] == '\n') return i
            i++
        }
        return -1
    }

    /** 把行末状态往前算到第 [line] 行（含）；[deadline] 到了就提前收手，返回 false。 */
    private fun advance(line: Int, deadline: Long): Boolean {
        var progressed = false
        while (computed <= line) {
            val start = lineStart(computed)
            if (start < 0) return true
            // 每次调用至少算一行（否则时间一到就永远没有进展）；之后每行之前看一眼时间
            if (progressed && System.nanoTime() - deadline >= 0) return false
            val end = nextNewline(start).let { if (it < 0) text.length else it }
            val previous = if (computed == 0) null else endStates[computed - 1]
            val result = tokenizer.tokenize(text.subSequence(start, end).toString(), previous)
            if (computed == endStates.size) endStates = endStates.copyOf(endStates.size * 2)
            endStates[computed] = result.state
            tokens[computed] = result.tokens
            computed++
            progressed = true
            converge(computed - 1, end)
        }
        return true
    }

    /**
     * 第 [k] 行算完之后的收敛检查（[end] 是这一行结束处的偏移：它的换行符，或正文末尾）。
     *
     * 改动只落在这一行里（[end] 不在改动结束之前），而且改动前的那一行 —— 第 `k − deltaLines` 行 ——
     * 正好结束在同一个位置（之后的内容才逐行对得上）时，拿这一行的行末状态与改动前那一行的行末状态比：
     * 「是同一个」就说明改动没有漏到后面去，后面那些行的状态、行起点、token 全都可以照搬
     * （行号按 `deltaLines` 平移、偏移按 `deltaChars` 平移）。打字那一行本身就够：通常只重算这一行。
     */
    private fun converge(k: Int, end: Int) {
        val edit = pendingEdit ?: return
        if (end < edit.end) return
        val oldLine = k - edit.deltaLines
        if (oldLine < 0 || oldLine >= edit.oldComputed) return
        val oldEnd = when {
            oldLine + 1 < edit.oldKnown -> edit.oldStarts[oldLine + 1] - 1
            edit.oldScanDone -> edit.oldLength
            else -> return
        }
        if (oldEnd + edit.deltaChars != end) return
        val old = edit.oldStates[oldLine] ?: return
        if (!sameState(endStates[k], old)) return

        val newComputed = edit.oldComputed + edit.deltaLines
        val newKnown = edit.oldKnown + edit.deltaLines
        if (newComputed > endStates.size) endStates = endStates.copyOf(max(newComputed, endStates.size * 2))
        if (newKnown > lineStarts.size) lineStarts = lineStarts.copyOf(max(newKnown, lineStarts.size * 2))
        for (j in k + 1 until newComputed) endStates[j] = edit.oldStates[j - edit.deltaLines]
        for (j in k + 1 until newKnown) lineStarts[j] = edit.oldStarts[j - edit.deltaLines] + edit.deltaChars
        for ((oldIndex, list) in edit.oldTokens) {
            val newIndex = oldIndex + edit.deltaLines
            if (newIndex > k) tokens[newIndex] = list
        }
        computed = newComputed
        knownLines = newKnown
        scanDone = edit.oldScanDone
        pendingEdit = null
    }

    /**
     * 两个行末状态对后续分词是不是「同一个」。
     *
     * 栈是不可变的，同一个对象必然等价；不是同一个对象时逐层比：同一条规则、同样的作用域、
     * 同样的 `end` / `while` 捕获（捕获是闭包，只认同一个对象，认不出就当不同 —— 保守方向）、
     * 同样的「压栈时吃掉了换行」。栈帧里记的锚点不跨行，不参与比较。
     */
    private fun sameState(a: EditorStateStack?, b: EditorStateStack?): Boolean {
        if (a === b) return true
        if (a == null || b == null) return false
        if (a.depth != b.depth || a.rule !== b.rule || a.endRule !== b.endRule || a.whileRule !== b.whileRule) return false
        if (a.endCaptures !== b.endCaptures || a.whileCaptures !== b.whileCaptures) return false
        if (a.beginCapturedEol != b.beginCapturedEol) return false
        if (!sameScopes(a.scopes, b.scopes) || !sameScopes(a.nameScopes, b.nameScopes)) return false
        return sameState(a.parent, b.parent)
    }

    private fun sameScopes(a: EditorScopeStack, b: EditorScopeStack): Boolean {
        if (a === b) return true
        if (a.size != b.size || a.names != b.names) return false
        val parentA = a.parent
        val parentB = b.parent
        return if (parentA == null || parentB == null) parentA == null && parentB == null else sameScopes(parentA, parentB)
    }

    /** token 缓存只留窗口附近：攒得太多时把离窗口远的清掉。 */
    private fun prune(first: Int, last: Int) {
        if (tokens.size <= PRUNE_THRESHOLD) return
        val iterator = tokens.entries.iterator()
        while (iterator.hasNext()) {
            val line = iterator.next().key
            if (line < first - KEEP_LINES || line > last + KEEP_LINES) iterator.remove()
        }
    }

    private companion object {
        const val INITIAL_CAPACITY = 64

        /** 窗口上下各多留这么多行的 token（来回滚一点不用重算）。 */
        const val KEEP_LINES = 400

        /** token 缓存超过这么多行才动手清。 */
        const val PRUNE_THRESHOLD = 1200
    }
}

/**
 * 一次 [EditorHighlightSession.highlight] 的结果。
 *
 * [requested] 是这次要的窗口；[ready] 是其中已经算好的行（null = 一行都没算好）；
 * [complete] 为 false 表示没算完，调用方该过一会儿再来。
 */
internal class EditorHighlightWindow(
    val requested: IntRange?,
    val ready: IntRange?,
    val complete: Boolean,
    private val session: EditorHighlightSession,
) {
    fun tokensOf(line: Int): List<EditorToken>? = session.tokensOf(line)

    fun startOf(line: Int): Int = session.startOf(line)
}
