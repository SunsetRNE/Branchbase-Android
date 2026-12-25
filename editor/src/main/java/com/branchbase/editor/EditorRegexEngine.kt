package com.branchbase.editor

import java.util.regex.Matcher
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * 正则引擎接缝（versionCode 768）。
 *
 * 翻译层（[EditorRegexTranslator]）把 Oniguruma 写法翻成 `java.util.regex` 能编译的文本，
 * 真正编译和匹配在这里。留这层接缝的原因：安卓的 `java.util.regex` 底下是 ICU，JVM 单测里是 JDK，
 * 两者对同一份文本的行为不完全一样（大小写折叠、命名组、嵌套类……），接缝让单测能换引擎对照，
 * 将来真嫌慢也能在这里换别的实现（选型见 `docs/specs/editor-feature-list.md` §5.2），上层不用动。
 */
internal interface EditorCompiledRegex {
    /** 捕获组数（不含整个匹配）。 */
    val groupCount: Int

    /**
     * 从 [from] 起找最靠左的匹配。返回扁平的 `[起, 止, 组1起, 组1止, …]`，没参与的组是 -1 -1。
     *
     * 语义钉死成 Oniguruma 的 `search`：锚点相对整段文本（`^` 只在开头），后顾能看见 [from] 之前的内容。
     */
    fun find(text: String, from: Int): IntArray?

    /**
     * 从 [pos] 起找最靠左的匹配，且 `\G` 在 [pos] 处成立（`\G` 之外的写法照常往后搜）。
     *
     * Oniguruma 的 `\G` 就是「搜索起点」：式子里只有走 `\G` 的那一条分支被钉在起点，
     * 别的分支照样能在后面匹配上 —— 所以这是「带锚点的搜索」，不是「只看起点」。
     */
    fun findAt(text: String, pos: Int): IntArray?

    /** 只在 [pos] 处试一次（式首后顾里的 `\G` 在那里恒成立）。 */
    fun matchAt(text: String, pos: Int): IntArray?
}

/** 编译正则文本；编不过抛 [IllegalArgumentException]（`PatternSyntaxException` 是它的子类）。 */
internal fun interface EditorRegexEngine {
    fun compile(source: String): EditorCompiledRegex
}

/**
 * `java.util.regex` 实现 —— 生产与单测都用它。
 *
 * [flags] 只在 JVM 单测里传 [Pattern.UNICODE_CASE]：JDK 的 `(?i)` 默认只折 ASCII 大小写，
 * ICU 的 `(?i)` 折全 Unicode（`ſ` 能匹配 `s`）。安卓上传 0 —— ICU 本来就是 Unicode 语义，
 * 而 Android 的 `Pattern` 会把 `UNICODE_CASE` 映射成「Unicode 词边界」，不能乱传。
 */
internal class JavaUtilRegexEngine(private val flags: Int = 0) : EditorRegexEngine {
    override fun compile(source: String): EditorCompiledRegex =
        JavaUtilCompiledRegex(Pattern.compile(source, flags))
}

private class JavaUtilCompiledRegex(private val pattern: Pattern) : EditorCompiledRegex {

    override val groupCount: Int = pattern.matcher("").groupCount()

    override fun find(text: String, from: Int): IntArray? {
        val matcher = pattern.matcher(text)
        // 锚点跟整段文本走（不让 region 的起点当行首），后顾与词边界看得穿 region 的起点
        matcher.region(from, text.length)
        matcher.useAnchoringBounds(false)
        matcher.useTransparentBounds(true)
        return if (matcher.find()) matcher.groups() else null
    }

    override fun findAt(text: String, pos: Int): IntArray? {
        val matcher = pattern.matcher(text)
        // region 的起点就是 \G 的位置（译文里的 \G 翻成了 ^），其余锚点仍认整段文本
        matcher.region(pos, text.length)
        matcher.useAnchoringBounds(true)
        matcher.useTransparentBounds(true)
        return if (matcher.find()) matcher.groups() else null
    }

    override fun matchAt(text: String, pos: Int): IntArray? {
        val matcher = pattern.matcher(text)
        matcher.region(pos, text.length)
        matcher.useAnchoringBounds(true)
        matcher.useTransparentBounds(true)
        return if (matcher.lookingAt()) matcher.groups() else null
    }

    private fun Matcher.groups(): IntArray {
        val out = IntArray((groupCount + 1) * 2)
        for (i in 0..groupCount) {
            val start = start(i)
            if (start < 0) {
                out[i * 2] = -1
                out[i * 2 + 1] = -1
            } else {
                out[i * 2] = start
                out[i * 2 + 1] = end(i)
            }
        }
        return out
    }
}

/**
 * 一条语法正则（原文 + 译文 + 按变体缓存的编译结果）。
 *
 * 变体按需编译：绝大多数式子不含 `\A` / `\G`，只有一份文本；含的那一千来条最多六份，
 * 而且只有真被用到的才编译（一份 C++ 的大式子编译一次要几毫秒）。
 *
 * `end` / `while` 走 [findWithCaptures]：译文里的 `\N` 是占位符，运行时换成 begin 捕获到的文本
 * （[Pattern.quote] 包起来，未参与匹配的组换成空串 —— 与 TextMate 引擎的做法一致），
 * 同一份填好的文本只编译一次。
 */
internal class EditorRegex(
    val translated: EditorTranslatedRegex,
    private val engine: EditorRegexEngine,
) {
    private val lock = Any()
    private val compiled = arrayOfNulls<EditorCompiledRegex>(6)
    private val attempted = BooleanArray(6)
    private val templateCache = HashMap<String, EditorCompiledRegex?>()

    val groupCount: Int get() = translated.groupCount

    /** 翻不出来或编译失败的原因；可用时为 null。 */
    @Volatile
    var unsupported: String? = translated.unsupported
        private set

    fun find(text: String, from: Int, allowA: Boolean, allowG: Boolean): IntArray? {
        if (translated.unsupported != null) return null
        return search(text, from, allowA, allowG) { mode -> variant(allowA, mode) }
    }

    fun findWithCaptures(
        text: String,
        from: Int,
        allowA: Boolean,
        allowG: Boolean,
        captures: (Int) -> String?,
    ): IntArray? {
        if (translated.kind != EditorRegexKind.TEMPLATE) return find(text, from, allowA, allowG)
        if (translated.unsupported != null) return null
        return search(text, from, allowA, allowG) { mode ->
            template(fillEditorRegexTemplate(translated.variant(allowA, mode), captures))
        }
    }

    /**
     * 按 `\G` 的状态挑译文再搜：
     * - 不成立：从 [from] 起普通的搜；
     * - 在 [from] 处成立：带锚点的搜（`\G` 钉在 [from]，别的分支照常往后找）；
     * - 式首的后顾里也有 `\G`：`java.util.regex` 在克隆出来的匹配器里求后顾，那里的 `^` 认的是
     *   整段文本的开头而不是搜索起点。所以先只在 [from] 处试一次（「起点处 `\G` 成立」这一种），
     *   不中再用「`\G` 不成立」的译文从 [from] 起搜，跳过起点在 [from] 的匹配（那一种已经试过了）。
     */
    private inline fun search(
        text: String,
        from: Int,
        allowA: Boolean,
        allowG: Boolean,
        compile: (EditorRegexMode) -> EditorCompiledRegex?,
    ): IntArray? {
        val start = from.coerceIn(0, text.length)
        if (translated.gInLeadingLookbehind && allowG) {
            compile(EditorRegexMode.START)?.matchAt(text, start)?.let { return finish(it) }
            val free = compile(EditorRegexMode.FREE) ?: return null
            var pos = start
            while (pos <= text.length) {
                val raw = free.find(text, pos) ?: return null
                if (raw[0] > start) return finish(raw)
                pos = raw[0] + 1
            }
            return null
        }
        val anchored = translated.hasMatchAnchor && allowG
        val regex = compile(if (anchored) EditorRegexMode.ANCHORED else EditorRegexMode.FREE) ?: return null
        val raw = if (anchored) regex.findAt(text, start) else regex.find(text, start)
        return raw?.let { finish(it) }
    }

    /** 并回原组号，再把「负向前瞻里的组」抹成没参与。 */
    private fun finish(raw: IntArray): IntArray {
        val out = merge(raw)
        for (group in translated.volatileGroups) {
            out[group * 2] = -1
            out[group * 2 + 1] = -1
        }
        return out
    }

    /**
     * 把引擎报的捕获组并回原文的组号。
     *
     * 内联出来的调用副本与原组同号，但 `java.util.regex` 给副本发了新组号。Oniguruma 的行为是「后写的覆盖先写的」：
     * 同一组号被多次执行时，最后执行的那次说了算 —— 这里取结束位置最靠后的那个（一样靠后时取靠后的副本）。
     */
    private fun merge(raw: IntArray): IntArray {
        val slots = translated.slots
        if (slots.isEmpty() || raw.size == (translated.groupCount + 1) * 2) return raw
        val out = IntArray((translated.groupCount + 1) * 2) { -1 }
        out[0] = raw[0]
        out[1] = raw[1]
        for (slot in slots.indices) {
            val original = slots[slot]
            val start = raw[(slot + 1) * 2]
            val end = raw[(slot + 1) * 2 + 1]
            if (start < 0) continue
            val currentEnd = out[original * 2 + 1]
            if (currentEnd < 0 || end >= currentEnd) {
                out[original * 2] = start
                out[original * 2 + 1] = end
            }
        }
        return out
    }

    private fun variant(allowA: Boolean, mode: EditorRegexMode): EditorCompiledRegex? {
        val slot = (if (allowA) 1 else 0) + 2 * mode.ordinal
        synchronized(lock) {
            if (!attempted[slot]) {
                attempted[slot] = true
                compiled[slot] = try {
                    engine.compile(translated.variant(allowA, mode))
                } catch (e: IllegalArgumentException) {
                    if (unsupported == null) unsupported = "编译失败：" + e.message
                    null
                }
            }
            return compiled[slot]
        }
    }

    private fun template(source: String): EditorCompiledRegex? = synchronized(lock) {
        if (templateCache.size > TEMPLATE_CACHE_LIMIT) templateCache.clear()
        templateCache.getOrPut(source) {
            try {
                engine.compile(source)
            } catch (e: IllegalArgumentException) {
                null
            }
        }
    }

    private companion object {
        const val TEMPLATE_CACHE_LIMIT = 128
    }
}

/**
 * 把 `end` / `while` 译文里的 `\N` 换成捕获文本（[Pattern.quote] 包起来；没参与的组换成空串）。
 *
 * 译文里反斜杠后面跟数字只可能是占位符（八进制已翻成 `\xHH`），`\\` 成对跳过。
 */
internal fun fillEditorRegexTemplate(source: String, captures: (Int) -> String?): String {
    if (source.indexOf('\\') < 0) return source
    val out = StringBuilder(source.length + 16)
    var i = 0
    while (i < source.length) {
        val c = source[i]
        if (c != '\\' || i + 1 >= source.length) {
            out.append(c)
            i++
            continue
        }
        val next = source[i + 1]
        if (next == '\\') {
            out.append("\\\\")
            i += 2
        } else if (next.isDigit()) {
            var j = i + 1
            while (j < source.length && source[j].isDigit()) j++
            val text = captures(source.substring(i + 1, j).toInt())
            if (!text.isNullOrEmpty()) out.append(Pattern.quote(text))
            i = j
        } else {
            out.append(c).append(next)
            i += 2
        }
    }
    return out.toString()
}
