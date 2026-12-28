package com.branchbase.editor

import kotlin.math.max
import kotlin.math.min

/**
 * 高亮会话（versionCode 773；780 起分词挪到后台）：一份正文 + 某几行的 token。
 *
 * 分词器是一行一行往下算的：第 N 行要接着第 N−1 行留下的状态。直接「要哪几行算哪几行」做不到，
 * 会话替调用方把中间那段补上，并记住算过的结果：
 *
 * - **行索引**：每个逻辑行的起始偏移（只记到扫过的位置，按需往前扫）；
 * - **行末状态**：前 [computed] 行的行末状态。状态栈是不可变的，跨行缓存按引用比较；
 * - **token 缓存**：只留最近问过的那一段窗口附近的行（不整篇留）；
 * - **改动后重算到收敛**：正文变了只从改动所在的行起重算；算到某一行发现它的行末状态与改动前
 *   同一行的状态「是同一个」，后面那些行就不用再算了（它们的正文没动、起始状态也没变，结果必然一样）。
 *   打字时绝大多数改动只影响当前这一行。
 *
 * 分词本身不在这里算（780）：会话只管「账」，一行一行攒成一批交给后台（[nextBatch]），
 * 后台算完把状态与 token 带回来（[EditorHighlightWorker.run]），再由会话并进去（[integrate]）。
 * 任何时刻 [window] 都能给出「手头已经算好的是哪几行」—— 颜色是慢慢补上的，主线程不卡。
 *
 * 只在主线程上用（读的是调用方那份可编辑文本，不另存一份）；交给后台的各行正文是另拷的字符串。
 * 出过错由调用方兜：这个类里的方法不自己吞异常。
 */
internal class EditorHighlightSession(theme: EditorTheme) {

    /** 主题：明暗切换时调用方换掉它，token 缓存不用动。 */
    var theme: EditorTheme = theme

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

    /** 改动之后还没派过批：下一批只带一行（打字时改动通常就落在那一行里，带多了是白算）。 */
    private var editProbe = false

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
        editProbe = false
    }

    /**
     * 正文变了：[start] 处删掉 [removed] 个字符、插入 [inserted] 个字符；删掉 / 插入的文本里各有几个换行符一并给。
     * [text] 是变化之后的那份正文。
     *
     * 改动点之前的行起点、状态、token 全部照旧；之后的先作废，等下一批再算。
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
        editProbe = true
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
     * 要第 [firstLine]..[lastLine] 行（都从 0 起，含两端）的 token：攒出**下一批**交给后台分词的活。
     *
     * - 行末状态还没算到 [lastLine]：从「已算到的那一行」接着往下攒（[EditorHighlightBatch.advance] 为真，
     *   算回来的状态要并进会话）；
     * - 状态都算到了、只是窗口里有哪几行的 token 被清掉了：从那一行起攒一段（状态现成，只要 token）。
     *
     * 一批最多 [maxLines] 行；改动之后的第一批只带一行（见 [editProbe]）。返回 null = 这个窗口手头已经全算好了。
     */
    fun nextBatch(firstLine: Int, lastLine: Int, maxLines: Int): EditorHighlightBatch? {
        val first = max(0, firstLine)
        var last = lastLine
        if (last < first) return null
        if (lineStart(last) < 0) {
            while (lineStart(knownLines) >= 0) Unit
            last = knownLines - 1
            if (last < first) return null
        }
        val limit = if (editProbe) 1 else max(1, maxLines)
        if (computed <= last) {
            val lines = ArrayList<String>(min(limit, last - computed + 1))
            val ends = ArrayList<Int>(lines.size)
            var line = computed
            while (line <= last && lines.size < limit) {
                val start = lineStart(line)
                if (start < 0) break
                val end = nextNewline(start).let { if (it < 0) text.length else it }
                lines.add(text.subSequence(start, end).toString())
                ends.add(end)
                line++
            }
            if (lines.isEmpty()) return null
            editProbe = false
            return EditorHighlightBatch(computed, stateBefore(computed), lines, ends.toIntArray(), advance = true)
        }
        var line = first
        while (line <= last && tokens.containsKey(line)) line++
        if (line > last) return null
        val from = line
        val lines = ArrayList<String>(min(limit, last - from + 1))
        val ends = ArrayList<Int>(lines.size)
        while (line <= last && lines.size < limit && !tokens.containsKey(line)) {
            val start = lineStart(line)
            val end = nextNewline(start).let { if (it < 0) text.length else it }
            lines.add(text.subSequence(start, end).toString())
            ends.add(end)
            line++
        }
        editProbe = false
        return EditorHighlightBatch(from, stateBefore(from), lines, ends.toIntArray(), advance = false)
    }

    /**
     * 后台算回来的一批并进会话（[EditorHighlightBatchResult.states] / [EditorHighlightBatchResult.tokens]
     * 与 [EditorHighlightBatch.lines] 一一对应；被取消或时间用完时只带着前面几行）。
     *
     * 推进状态的那一批逐行并入，每并一行做一次收敛检查：收敛之后后面那些行已经照搬，就不用再并了。
     */
    fun integrate(result: EditorHighlightBatchResult) {
        val batch = result.batch
        if (batch.advance) {
            for (i in result.states.indices) {
                if (batch.firstLine + i != computed) break
                if (computed == endStates.size) endStates = endStates.copyOf(endStates.size * 2)
                endStates[computed] = result.states[i]
                tokens[computed] = result.tokens[i]
                computed++
                converge(computed - 1, batch.ends[i])
            }
        } else {
            for (i in result.tokens.indices) {
                val line = batch.firstLine + i
                if (line < computed) tokens[line] = result.tokens[i]
            }
        }
    }

    /**
     * 第 [firstLine]..[lastLine] 行（都从 0 起，含两端）里，手头**已经算好**的是哪些。
     *
     * [EditorHighlightWindow.ready] 是从 [firstLine] 起 token 连续都在的那一段（null = 一行都没算好）；
     * [EditorHighlightWindow.complete] 为真表示整个窗口都算好了。顺手把离窗口太远的 token 清掉。
     */
    fun window(firstLine: Int, lastLine: Int): EditorHighlightWindow {
        val first = max(0, firstLine)
        var last = lastLine
        if (last < first) return EditorHighlightWindow(null, null, true, this)
        if (lineStart(last) < 0) {
            while (lineStart(knownLines) >= 0) Unit
            last = knownLines - 1
            if (last < first) return EditorHighlightWindow(null, null, true, this)
        }
        val readyTo = min(last, computed - 1)
        var line = first
        while (line <= readyTo && tokens.containsKey(line)) line++
        val ready = if (line > first) first..(line - 1) else null
        prune(first, last)
        return EditorHighlightWindow(first..last, ready, ready != null && ready.last >= last, this)
    }

    /** 窗口里第 [line] 行的 token（只有 [EditorHighlightWindow.ready] 里的行保证有）。 */
    fun tokensOf(line: Int): List<EditorToken>? = tokens[line]

    /** 第 [line] 行的起始偏移。 */
    fun startOf(line: Int): Int = lineStarts[line]

    /** 第 [line] 行的起始偏移；这一行还不存在（行号越界）返回 -1。 */
    fun startOfOrNull(line: Int): Int = if (line in 0 until knownLines) lineStarts[line] else -1

    // ───────────────────── 内部 ─────────────────────

    /** 第 [line] 行之前那一行的行末状态；第 0 行是 null。 */
    private fun stateBefore(line: Int): EditorStateStack? = if (line <= 0) null else endStates[line - 1]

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

    /**
     * 第 [k] 行并入之后的收敛检查（[end] 是这一行结束处的偏移：它的换行符，或正文末尾）。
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
 * 一批交给后台分词的行（versionCode 780）。
 *
 * [firstLine] 是这批第一行的行号，[previousState] 是它之前那一行的行末状态（第 0 行是 null）；
 * [lines] 是各行的正文（不含换行符），[ends] 是各行结束处的偏移（换行符的位置，或正文末尾）。
 * [advance] 为真 = 这些行的行末状态要并进会话（推进「已算到第几行」）；为假 = 状态早已算过、只要 token。
 */
internal class EditorHighlightBatch(
    val firstLine: Int,
    val previousState: EditorStateStack?,
    val lines: List<String>,
    val ends: IntArray,
    val advance: Boolean,
)

/**
 * 后台算回来的一批（versionCode 780）。
 *
 * [states] / [tokens] 与 [EditorHighlightBatch.lines] 前几行一一对应；
 * [complete] 为假 = 没算完（被取消，或这一片的时间用完了）；[error] 非空 = 分词出错，调用方退回无高亮。
 */
internal class EditorHighlightBatchResult(
    val batch: EditorHighlightBatch,
    val states: List<EditorStateStack>,
    val tokens: List<List<EditorToken>>,
    val complete: Boolean,
    val error: Throwable?,
)

/**
 * 一次 [EditorHighlightSession.window] 的结果。
 *
 * [requested] 是这次要的窗口；[ready] 是其中已经算好的行（null = 一行都没算好）；
 * [complete] 为真表示整个窗口都算好了。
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
