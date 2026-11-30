package com.branchbase.core.fonts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 严格 JSON 解析器（只服务 `manifest.json`）。
 *
 * 钉住两类东西：**能读**（对象/数组/转义/Unicode/数字）与**必须拒绝**（尾逗号、单引号、
 * 重复键、尾随内容、裸控制字符、过深嵌套）。后一类才是安全边界：宽松解析会让
 * 「看起来像 manifest、实际不是」的输入混进来。
 */
class JsonTest {

    @Test
    fun `对象与嵌套`() {
        val json = JsonParser.parse("""{"a": 1, "b": {"c": [true, false, null]}}""")
        assertNotNull("解析失败：${JsonParser.lastError}", json)
        val obj = json!!.asObject()!!
        assertEquals(1.0, obj["a"]!!.asDouble()!!, 0.0)
        val arr = obj["b"]!!.asObject()!!["c"]!!.asArray()!!
        assertEquals(3, arr.size)
        assertEquals(true, (arr[0] as Json.Bool).value)
        assertEquals(Json.Null, arr[2])
    }

    @Test
    fun `字符串转义与 Unicode`() {
        val json = JsonParser.parse("""{"s":"a\tb\nc\"d\\e\u4E2D"}""")!!.asObject()!!
        assertEquals("a\tb\nc\"d\\e中", json["s"]!!.asString())
    }

    @Test
    fun `冒号与逗号后的空格被忽略`() {
        val obj = JsonParser.parse("""{ "a" : [ 1 , 2 ] , "b" : true }""")
            ?: error("解析失败：${JsonParser.lastError}")
        val map = obj.asObject()!!
        assertEquals(2, map["a"]!!.asArray()!!.size)
        assertEquals(Json.Bool(true), map["b"])
    }

    @Test
    fun `整数与浮点`() {
        val parsed = JsonParser.parse("""{"i": 42, "f": -1.5e2, "zero": 0}""")
        assertNotNull("解析失败：${JsonParser.lastError}", parsed)
        val obj = parsed!!.asObject()!!
        assertEquals(42L, obj["i"]!!.asLong())
        assertEquals(-150.0, obj["f"]!!.asDouble()!!, 0.0)
        assertNull("1.5 不是整数", JsonParser.parse("""{"x": 1.5}""")!!.asObject()!!["x"]!!.asLong())
    }

    @Test
    fun `非法输入一律拒绝`() {
        listOf(
            """{"a": 1,}""",            // 尾逗号
            """{'a': 1}""",             // 单引号
            """{"a": 1} extra""",       // 尾随内容
            """{"a": 1, "a": 2}""",     // 重复键
            """{"a": "raw
control"}""",                      // 裸控制字符
            """{"a": 01}""",            // 前导零
            """{"a": NaN}""",           // 非 JSON 数字
        ).forEach { text ->
            assertNull("应拒绝：$text", JsonParser.parse(text))
        }
    }

    @Test
    fun `嵌套过深被拒绝`() {
        val deep = "[".repeat(80) + "]".repeat(80)
        assertNull(JsonParser.parse(deep))
    }
}
