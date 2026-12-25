package com.branchbase.editor

import java.nio.charset.StandardCharsets
import org.jcodings.specific.NonStrictUTF8Encoding
import org.joni.Option
import org.joni.Regex
import org.joni.Syntax
import org.joni.WarnCallback

/**
 * joni（Oniguruma 的 Java 移植）的「从 [from] 起搜一次」—— 翻译层拿它做逐条对照。
 *
 * 构造时原文编不过就抛异常（调用方记进跳过清单）。joni 的位置是 UTF-8 字节偏移，这里换算成
 * 与 `java.util.regex` 一致的 UTF-16 字符偏移；joni 的 `\G` 就是搜索起点，所以起点要跟着 [from] 走。
 */
internal class JoniRegex(source: String) {

    private val regex: Regex
    private val groupCount: Int

    init {
        val bytes = source.toByteArray(StandardCharsets.UTF_8)
        regex = Regex(
            bytes, 0, bytes.size, Option.CAPTURE_GROUP,
            NonStrictUTF8Encoding.INSTANCE, Syntax.RUBY, WarnCallback.NONE,
        )
        groupCount = regex.numberOfCaptures()
    }

    fun find(text: String, from: Int = 0): IntArray? {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        val matcher = regex.matcher(bytes)
        val start = text.substring(0, from).toByteArray(StandardCharsets.UTF_8).size
        if (matcher.search(start, bytes.size, Option.NONE) < 0) return null
        val region = matcher.getEagerRegion()
        val map = byteToChar(text, bytes.size)
        val out = IntArray((groupCount + 1) * 2)
        for (i in 0..groupCount) {
            val begin = region.getBeg(i)
            val end = region.getEnd(i)
            if (begin < 0) {
                out[i * 2] = -1
                out[i * 2 + 1] = -1
            } else {
                out[i * 2] = map[begin]
                out[i * 2 + 1] = map[end]
            }
        }
        return out
    }

    private fun byteToChar(text: String, byteLength: Int): IntArray {
        val map = IntArray(byteLength + 1)
        var byteIndex = 0
        var charIndex = 0
        while (charIndex < text.length) {
            val codePoint = text.codePointAt(charIndex)
            val byteCount = when {
                codePoint < 0x80 -> 1
                codePoint < 0x800 -> 2
                codePoint < 0x10000 -> 3
                else -> 4
            }
            for (k in 1 until byteCount) map[byteIndex + k] = charIndex
            byteIndex += byteCount
            charIndex += Character.charCount(codePoint)
            map[byteIndex] = charIndex
        }
        return map
    }
}

/**
 * 按正则的词法走一遍 [source]：认得 x 模式的行注释、`(?#…)` 注释组、字符类（含嵌套类、类里第一个 `]` 按字面），
 * 对每个反斜杠转义回调 [onEscape]（参数是转义的那个字符、它在不在字符类里），返回要替换成的文本、null 表示原样保留。
 * [dropComments] 为真时把 `(?#…)` 注释组整段删掉。
 *
 * 对照用的三处改写（[onigurumaCompat]、去掉注释组、把 `\G` 换成永不匹配）都走这里 ——
 * 语法里有不少 x 模式的注释，注释里的方括号不能当字符类。
 */
internal fun rewriteEscapes(
    source: String,
    dropComments: Boolean = false,
    onEscape: (Char, Boolean) -> String?,
): String {
    val out = StringBuilder(source.length + 16)
    val saved = ArrayList<Boolean>()
    var x = false
    var i = 0
    var depth = 0
    var firstClose = -1
    while (i < source.length) {
        val c = source[i]
        if (c == '\\' && i + 1 < source.length) {
            val text = onEscape(source[i + 1], depth > 0)
            if (text != null) out.append(text) else out.append(c).append(source[i + 1])
            i += 2
            continue
        }
        if (depth > 0) {
            out.append(c)
            when {
                c == '[' -> depth++
                c == ']' && i != firstClose -> if (--depth == 0) firstClose = -1
            }
            i++
            continue
        }
        when {
            x && c == '#' -> {
                val end = source.indexOf('\n', i)
                val stop = if (end < 0) source.length else end
                out.append(source, i, stop)
                i = stop
            }
            c == '[' -> {
                out.append(c)
                depth = 1
                firstClose = i + if (i + 1 < source.length && source[i + 1] == '^') 2 else 1
                i++
            }
            source.startsWith("(?#", i) -> {
                val end = source.indexOf(')', i + 3)
                val newline = source.indexOf('\n', i + 3)
                if (end >= 0 && (newline < 0 || end < newline)) {
                    if (!dropComments) out.append(source, i, end + 1)
                    i = end + 1
                } else {
                    out.append(c)
                    i++
                }
            }
            c == '(' -> {
                // (?x) / (?x-i) 改全局标志，(?x: …) 只管这一组；别的分组原样进出
                val end = flagGroupEnd(source, i)
                when {
                    end == null -> {
                        saved.add(x)
                        out.append(c)
                        i++
                    }
                    source[end] == ')' -> {
                        x = applyFlags(source, i, end, x)
                        out.append(source, i, end + 1)
                        i = end + 1
                    }
                    else -> {
                        saved.add(x)
                        x = applyFlags(source, i, end, x)
                        out.append(source, i, end + 1)
                        i = end + 1
                    }
                }
            }
            c == ')' -> {
                if (saved.isNotEmpty()) x = saved.removeAt(saved.size - 1)
                out.append(c)
                i++
            }
            else -> {
                out.append(c)
                i++
            }
        }
    }
    return out.toString()
}

/** `(` 在 [start] 处、后面是 `?标志…` 形式时，返回标志串之后那个位置（`)` 或 `:`）；否则返回 null。 */
private fun flagGroupEnd(source: String, start: Int): Int? {
    if (!source.startsWith("(?", start)) return null
    var k = start + 2
    var any = false
    while (k < source.length && source[k] in "smix-") {
        if (source[k] != '-') any = true
        k++
    }
    if (!any) return null
    return if (k < source.length && (source[k] == ')' || source[k] == ':')) k else null
}

private fun applyFlags(source: String, start: Int, end: Int, current: Boolean): Boolean {
    var x = current
    var negate = false
    for (k in start + 2 until end) {
        when (source[k]) {
            '-' -> negate = true
            'x' -> x = !negate
        }
    }
    return x
}

/**
 * joni 的 `\w` `\d` `\s` `\b` 只认 ASCII，Oniguruma 按 Unicode 算（汉字算 `\w`、全角数字算 `\d`）。
 * 对照前把原文里这几个记号改写成 joni 的 POSIX 类 —— `[[:word:]]` `[[:digit:]]` `[[:space:]]` 与 Oniguruma
 * 的取值逐码点核对过（JDK 认得的码点上完全一致，`\w` 另加 Latin-1 的 ²³¹¼½¾）；`\b` / `\B` 展开成显式的零宽断言。
 * 字符类里的写法同样处理（`\W` 之类换成嵌套的补集类）。
 */
internal fun onigurumaCompat(source: String): String {
    val word = "[[:word:]²³¹¼-¾]"
    val inner = word.substring(1, word.length - 1)
    return rewriteEscapes(source) { c, inClass ->
        when (c) {
            'w' -> if (inClass) inner else word
            'W' -> "[^$inner]"
            'd' -> if (inClass) "[:digit:]" else "[[:digit:]]"
            'D' -> "[^[:digit:]]"
            's' -> if (inClass) "[:space:]" else "[[:space:]]"
            'S' -> "[^[:space:]]"
            'b' -> if (inClass) null else "(?:(?<!$word)(?=$word)|(?<=$word)(?!$word))"
            'B' -> if (inClass) null else "(?:(?<=$word)(?=$word)|(?<!$word)(?!$word))"
            else -> null
        }
    }
}

/**
 * 对照用的辅助：把 24 个语法里每条正则的每个用得到的变体都编译一遍，返回编不过的条目。
 * `end` / `while` 的占位符统一填 `x`。
 */
internal object EditorRegexCompileCheck {

    fun failures(engine: EditorRegexEngine): List<String> {
        val out = ArrayList<String>()
        for (ref in EditorRegexFixtures.uniquePatterns) {
            val translated = EditorRegexTranslator.translate(ref.source, ref.kind)
            if (translated.unsupported != null) continue
            for (allowA in listOf(true, false)) {
                for (mode in EditorRegexMode.entries) {
                    if (mode != EditorRegexMode.FREE && !translated.hasMatchAnchor) continue
                    if (mode == EditorRegexMode.START && !translated.gInLeadingLookbehind) continue
                    if (!allowA && !translated.hasStartAnchor) continue
                    val variant = translated.variant(allowA, mode)
                    val source = if (ref.kind == EditorRegexKind.TEMPLATE) {
                        fillEditorRegexTemplate(variant) { "x" }
                    } else {
                        variant
                    }
                    try {
                        engine.compile(source)
                    } catch (e: RuntimeException) {
                        out += "${ref.scope} ${ref.kind} A=$allowA $mode：${e.message?.take(200)} ← ${ref.source.take(160)}"
                    }
                }
            }
        }
        return out
    }
}
