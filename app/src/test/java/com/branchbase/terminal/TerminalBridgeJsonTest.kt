package com.branchbase.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 能力桥的 JSON 写入器：转义、键序、空值、缩进、JSON Lines。
 *
 * 这些形状是脚本与 Agent 的契约（字段名、每行一个对象），所以逐条钉住。
 */
class TerminalBridgeJsonTest {

    @Test
    fun scalarsEncodeAsJson() {
        assertEquals("null", BridgeJson.encode(null))
        assertEquals("true", BridgeJson.encode(true))
        assertEquals("false", BridgeJson.encode(false))
        assertEquals("12", BridgeJson.encode(12))
        assertEquals("9007199254740993", BridgeJson.encode(9007199254740993L))
        assertEquals("\"hi\"", BridgeJson.encode("hi"))
    }

    @Test
    fun stringsEscapeQuotesBackslashesAndControlCharacters() {
        assertEquals("\"a\\\"b\\\\c\"", BridgeJson.encode("a\"b\\c"))
        assertEquals("\"\\n\\r\\t\\b\\f\"", BridgeJson.encode("\n\r\t\b\u000C"))
        // 其余控制字符走 \u00XX；裸的 ESC 会把终端弄乱，绝不能原样出去
        assertEquals("\"\\u0001\\u001b\\u007f\"", BridgeJson.encode("\u0001\u001B\u007F"))
        // 非 ASCII 原样（UTF-8）
        assertEquals("\"中文 ✓\"", BridgeJson.encode("中文 ✓"))
    }

    @Test
    fun objectsKeepInsertionOrderAndNullValues() {
        val json = BridgeJson.encode(
            linkedMapOf(
                "b" to 1,
                "a" to null,
                "c" to listOf(1, "x", false),
                "d" to emptyMap<String, Any?>(),
                "e" to emptyList<Any?>(),
            ),
        )
        assertEquals("""{"b":1,"a":null,"c":[1,"x",false],"d":{},"e":[]}""", json)
    }

    @Test
    fun prettyPrintsWithTwoSpaceIndent() {
        val json = BridgeJson.pretty(
            linkedMapOf(
                "name" to "x",
                "tags" to listOf("a", "b"),
                "nested" to linkedMapOf("k" to null),
                "empty" to emptyList<Any?>(),
            ),
        )
        assertEquals(
            """
            {
              "name": "x",
              "tags": [
                "a",
                "b"
              ],
              "nested": {
                "k": null
              },
              "empty": []
            }
            """.trimIndent(),
            json,
        )
    }

    @Test
    fun linesPrintOneObjectPerLineWithoutTrailingNewline() {
        val lines = BridgeJson.lines(
            listOf(
                linkedMapOf("n" to 1),
                linkedMapOf("n" to 2, "t" to "a\nb"),
            ),
        )
        assertEquals("{\"n\":1}\n{\"n\":2,\"t\":\"a\\nb\"}", lines)
        assertEquals("", BridgeJson.lines(emptyList()))
    }

    @Test
    fun quoteWrapsASingleString() {
        assertEquals("\"a\\nb\"", BridgeJson.quote("a\nb"))
    }

    @Test
    fun unsupportedValuesAreRejected() {
        val failure = runCatching { BridgeJson.encode(1.5) }.exceptionOrNull()
        assertTrue("浮点数不该被悄悄编码", failure is IllegalArgumentException)
        val keyFailure = runCatching { BridgeJson.encode(mapOf(1 to "x")) }.exceptionOrNull()
        assertTrue("键必须是字符串", keyFailure is IllegalArgumentException)
    }
}
