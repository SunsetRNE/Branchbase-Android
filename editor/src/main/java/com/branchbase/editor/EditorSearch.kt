package com.branchbase.editor

import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * 查找的三样开关（清单 §3.3 #1）。
 *
 * 界面上没有拍到，选项有哪些是按常规定的：大小写、正则、全词。
 */
data class EditorSearchOptions(
    /** 区分大小写（默认不区分，Unicode 一起折：`É` 命中 `é`）。 */
    val caseSensitive: Boolean = false,
    /** 把查询当正则（默认当普通文字）。 */
    val regex: Boolean = false,
    /** 全词匹配：命中两侧都必须是词边界。 */
    val wholeWord: Boolean = false,
)

/**
 * 查找的纯逻辑 —— 不碰 Android 运行时。
 *
 * 命中用**扁平的 `[起, 止, 起, 止, …]`** 存：一个文件里搜 `e` 能有十万处，`List<IntRange>` 每个命中一个对象，
 * 十万个对象压在堆上不值；扁平数组按起止排好序，「往后 / 往前找下一处」「第一处与某段有交集的」都能二分。
 *
 * `Matcher.find()` 给出的命中不重叠、按位置递增，所以起点与终点各自都是递增的。
 */
internal object EditorSearch {

    /**
     * 把查询编成 [Pattern]；查询为空、或开了正则但写错了，返回 `null`。
     *
     * 写错正则不抛出去：用户每敲一个字符都会重编一次，敲到一半的 `[` 不该让编辑器崩。
     */
    fun compile(query: String, options: EditorSearchOptions): Pattern? {
        if (query.isEmpty()) return null
        val flags = if (options.caseSensitive) 0 else Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        return try {
            when {
                // 普通文字：整条当字面量，查询里的 `.` `[` `(` 不做任何解释
                !options.regex && !options.wholeWord -> Pattern.compile(query, flags or Pattern.LITERAL)
                !options.regex -> Pattern.compile("\\b(?:${Pattern.quote(query)})\\b", flags)
                options.wholeWord -> Pattern.compile("\\b(?:$query)\\b", flags)
                else -> Pattern.compile(query, flags)
            }
        } catch (e: PatternSyntaxException) {
            null
        }
    }

    /** 全文命中，扁平成 `[起, 止, …]`；没有命中时是空数组。零长度的命中（`a*` 之类）不要：没法高亮，也没法当「一处」。 */
    fun findAll(text: CharSequence, pattern: Pattern): IntArray {
        val matcher = pattern.matcher(text)
        var out = IntArray(INITIAL_MATCHES * 2)
        var size = 0
        while (matcher.find()) {
            val start = matcher.start()
            val end = matcher.end()
            if (end == start) continue
            if (size + 2 > out.size) out = out.copyOf(out.size * 2)
            out[size++] = start
            out[size++] = end
        }
        return if (size == out.size) out else out.copyOf(size)
    }

    /** 命中数。 */
    fun count(matches: IntArray): Int = matches.size / 2

    /** 第 [index] 处命中的起点。 */
    fun start(matches: IntArray, index: Int): Int = matches[index * 2]

    /** 第 [index] 处命中的终点（不含）。 */
    fun end(matches: IntArray, index: Int): Int = matches[index * 2 + 1]

    /** 起点不早于 [offset] 的第一处命中；到头了绕回第 0 处。没有命中返回 -1。 */
    fun indexAtOrAfter(matches: IntArray, offset: Int): Int {
        val count = count(matches)
        if (count == 0) return -1
        var lo = 0
        var hi = count - 1
        var answer = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (start(matches, mid) >= offset) {
                answer = mid
                hi = mid - 1
            } else {
                lo = mid + 1
            }
        }
        return if (answer >= 0) answer else 0
    }

    /** 终点不晚于 [offset] 的最后一处命中；到头了绕回最后一处。没有命中返回 -1。 */
    fun indexAtOrBefore(matches: IntArray, offset: Int): Int {
        val count = count(matches)
        if (count == 0) return -1
        var lo = 0
        var hi = count - 1
        var answer = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (end(matches, mid) <= offset) {
                answer = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return if (answer >= 0) answer else count - 1
    }

    /** 第一处与 `[from, to)` 有交集的命中（终点大于 `from`、起点小于 `to`）；没有返回 -1。 */
    fun firstOverlapping(matches: IntArray, from: Int, to: Int): Int {
        val count = count(matches)
        var lo = 0
        var hi = count - 1
        var answer = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (end(matches, mid) > from) {
                answer = mid
                hi = mid - 1
            } else {
                lo = mid + 1
            }
        }
        return if (answer >= 0 && start(matches, answer) < to) answer else -1
    }

    private const val INITIAL_MATCHES = 32
}
