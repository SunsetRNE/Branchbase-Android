package com.branchbase.terminal

/**
 * 能力桥输出的 JSON 写入器（纯 Kotlin，不依赖 `org.json`）。
 *
 * 为什么自己写一个：`org.json` 在 JVM 单测里是 android.jar 的空壳（要另外补依赖才跑得动），
 * 而且 `JSONObject.put(key, null)` 会**删掉**那个键、`toString(2)` 的缩进在嵌套数组里不好控。
 * 桥的输出要能被脚本按行处理（列表 = 每行一个对象），所以形状完全由这里定。
 *
 * 只支持 `null` / `Boolean` / 整数 / `String` / `Map` / `Iterable`；其它类型直接抛异常 ——
 * 宁可测试里就红，也不要在真机上吐出一段不合法的 JSON。
 */
object BridgeJson {

    /** 紧凑编码（单行）。 */
    fun encode(value: Any?): String = StringBuilder().also { write(it, value, null, 0) }.toString()

    /** 两格缩进。 */
    fun pretty(value: Any?): String = StringBuilder().also { write(it, value, "  ", 0) }.toString()

    /**
     * 列表：每个对象一行（JSON Lines），行间用 `\n` 连起来、末尾**不带**换行。
     *
     * 空列表得到空串 —— 客户端只在有内容时补一个换行，所以「没有结果」在终端里就是什么都不打印。
     */
    fun lines(items: List<Map<String, Any?>>): String = items.joinToString("\n") { encode(it) }

    /** 单个字符串的 JSON 形式（带引号与转义）。 */
    fun quote(text: String): String = StringBuilder().also { writeString(it, text) }.toString()

    private fun write(out: StringBuilder, value: Any?, indent: String?, depth: Int) {
        when (value) {
            null -> out.append("null")
            is Boolean -> out.append(if (value) "true" else "false")
            is Int, is Long, is Short, is Byte -> out.append(value.toString())
            is Map<*, *> -> writeObject(out, value, indent, depth)
            is Iterable<*> -> writeArray(out, value, indent, depth)
            is String -> writeString(out, value)
            else -> throw IllegalArgumentException("unsupported JSON value: ${value.javaClass.name}")
        }
    }

    private fun writeObject(out: StringBuilder, value: Map<*, *>, indent: String?, depth: Int) {
        if (value.isEmpty()) {
            out.append("{}")
            return
        }
        out.append('{')
        var first = true
        for ((key, item) in value) {
            if (key !is String) throw IllegalArgumentException("JSON object keys must be strings")
            if (!first) out.append(',')
            first = false
            newline(out, indent, depth + 1)
            writeString(out, key)
            out.append(':')
            if (indent != null) out.append(' ')
            write(out, item, indent, depth + 1)
        }
        newline(out, indent, depth)
        out.append('}')
    }

    private fun writeArray(out: StringBuilder, value: Iterable<*>, indent: String?, depth: Int) {
        val iterator = value.iterator()
        if (!iterator.hasNext()) {
            out.append("[]")
            return
        }
        out.append('[')
        var first = true
        while (iterator.hasNext()) {
            if (!first) out.append(',')
            first = false
            newline(out, indent, depth + 1)
            write(out, iterator.next(), indent, depth + 1)
        }
        newline(out, indent, depth)
        out.append(']')
    }

    private fun newline(out: StringBuilder, indent: String?, depth: Int) {
        if (indent == null) return
        out.append('\n')
        repeat(depth) { out.append(indent) }
    }

    /** 控制字符（C0 与 DEL）全部转义成 `\u00XX`：JSON 字符串里不允许裸的 C0，终端输出里更不能有裸的 ESC。 */
    private fun writeString(out: StringBuilder, text: String) {
        out.append('"')
        for (ch in text) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20 || ch.code == 0x7f) {
                    out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(ch)
                }
            }
        }
        out.append('"')
    }
}
