package com.branchbase.core.fonts

/**
 * 极小的**严格 JSON** 解析器（只服务于分发包的 `manifest.json`）。
 *
 * ## 为什么不用 `org.json`
 *
 * `org.json` 在 JVM 单测里是桩实现（调用即抛），而 manifest 的解析恰恰是必须被单测钉住的
 * 安全边界（字段缺失、类型不对、层级过深）。这里只实现数据子集：对象 / 数组 / 字符串 /
 * 数字 / 布尔 / null，够表达 manifest；解析失败一律返回 `null`（调用方按「manifest 不合法」拒绝）。
 *
 * ## 严格在哪
 *
 * - 不允许注释、尾逗号、单引号、`NaN` / `Infinity`；
 * - 字符串里不许出现裸控制字符（`< 0x20`），`\uXXXX` 必须四位十六进制；
 * - 解析完必须恰好消费到结尾（多余内容判失败）；
 * - 嵌套深度上限 32（防递归炸弹）。
 */
internal sealed interface Json {

    data class Obj(val fields: Map<String, Json>) : Json
    data class Arr(val items: List<Json>) : Json
    data class Str(val value: String) : Json
    data class Num(val value: Double) : Json
    data class Bool(val value: Boolean) : Json
    data object Null : Json

    fun asObject(): Map<String, Json>? = (this as? Obj)?.fields
    fun asArray(): List<Json>? = (this as? Arr)?.items
    fun asString(): String? = (this as? Str)?.value
    fun asDouble(): Double? = (this as? Num)?.value
    fun asLong(): Long? = (this as? Num)?.value?.takeIf { it == it.toLong().toDouble() }?.toLong()
}

internal object JsonParser {

    private const val MAX_DEPTH = 32

    /** 最近一次解析失败的原因（只给单测/日志看，不参与业务判断）。 */
    @Volatile
    var lastError: String? = null
        private set

    fun parse(text: String): Json? = try {
        Parser(text).parseDocument()
    } catch (e: Throwable) {
        lastError = "${e.javaClass.simpleName}: ${e.message}"
        null
    }

    private class Parser(private val s: String) {
        private var i = 0

        fun parseDocument(): Json {
            skipWs()
            val value = parseValue(0)
            skipWs()
            require(i == s.length)
            return value
        }

        private fun skipWs() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++
        }

        private fun parseValue(depth: Int): Json {
            require(depth <= MAX_DEPTH)
            // `{"a": 1}` 里冒号后面有空格：值解析必须先吃掉空白，否则数字/字符串会被当成
            // 「以空格开头的非法 token」—— 这是第一版真实踩到的 bug（单测当场红）。
            skipWs()
            require(i < s.length)
            return when (s[i]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> Json.Str(parseString())
                't' -> literal("true", Json.Bool(true))
                'f' -> literal("false", Json.Bool(false))
                'n' -> literal("null", Json.Null)
                else -> parseNumber()
            }
        }

        private fun literal(text: String, value: Json): Json {
            require(s.startsWith(text, i))
            i += text.length
            return value
        }

        private fun parseObject(depth: Int): Json {
            require(s[i] == '{')
            i++
            val fields = LinkedHashMap<String, Json>()
            skipWs()
            if (i < s.length && s[i] == '}') {
                i++
                return Json.Obj(fields)
            }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                require(i < s.length && s[i] == ':')
                i++
                val value = parseValue(depth)
                require(fields.put(key, value) == null) { "duplicate key" }
                skipWs()
                require(i < s.length)
                when (s[i]) {
                    ',' -> i++
                    '}' -> {
                        i++
                        return Json.Obj(fields)
                    }
                    else -> error("expected , or }")
                }
            }
        }

        private fun parseArray(depth: Int): Json {
            require(s[i] == '[')
            i++
            val items = ArrayList<Json>()
            skipWs()
            if (i < s.length && s[i] == ']') {
                i++
                return Json.Arr(items)
            }
            while (true) {
                items += parseValue(depth)
                skipWs()
                require(i < s.length)
                when (s[i]) {
                    ',' -> i++
                    ']' -> {
                        i++
                        return Json.Arr(items)
                    }
                    else -> error("expected , or ]")
                }
            }
        }

        private fun parseString(): String {
            require(i < s.length && s[i] == '"')
            i++
            val out = StringBuilder()
            while (true) {
                require(i < s.length)
                val c = s[i]
                when {
                    c == '"' -> {
                        i++
                        return out.toString()
                    }
                    c == '\\' -> {
                        i++
                        require(i < s.length)
                        when (val esc = s[i]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                require(i + 4 < s.length)
                                val hex = s.substring(i + 1, i + 5)
                                require(hex.all { it in "0123456789abcdefABCDEF" })
                                out.append(hex.toInt(16).toChar())
                                i += 4
                            }
                            else -> error("bad escape $esc")
                        }
                        i++
                    }
                    c.code < 0x20 -> error("raw control char")
                    else -> {
                        out.append(c)
                        i++
                    }
                }
            }
        }

        private fun parseNumber(): Json {
            val start = i
            if (i < s.length && s[i] == '-') i++
            require(i < s.length && s[i].isDigit())
            if (s[i] == '0') {
                // JSON 不允许前导零（`01` 是非法数字）
                i++
                require(i >= s.length || !s[i].isDigit())
            } else {
                while (i < s.length && s[i].isDigit()) i++
            }
            if (i < s.length && s[i] == '.') {
                i++
                require(i < s.length && s[i].isDigit())
                while (i < s.length && s[i].isDigit()) i++
            }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                i++
                if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                require(i < s.length && s[i].isDigit())
                while (i < s.length && s[i].isDigit()) i++
            }
            return Json.Num(s.substring(start, i).toDouble())
        }
    }
}
