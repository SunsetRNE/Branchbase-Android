package com.branchbase.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * JSON `null` 约定的模块侧钉子（versionCode 445）。
 *
 * 真源搬进 `:core-json` 之后，`:app` 的 `JsonNullConventionTest` 仍然从 `:app` 一侧钉同一张表
 * （含「全仓 0 处裸 `optString`」的扫描，扫描根已加上本模块与 `:feature-browse`）。
 * 这里钉的是**模块自己的**口径：`:appLite` 之类的新壳只依赖 `:core-json` 时也要有这一层。
 */
class JsonExtTest {

    @Test
    fun `缺字段返回默认值`() {
        val o = JSONObject("""{"a":1}""")
        assertEquals("", o.optNonNullString("missing"))
        assertEquals("fallback", o.optNonNullString("missing", "fallback"))
    }

    @Test
    fun `JSON_null_不返回字面量 null`() {
        val o = JSONObject("""{"a":null,"b":"x"}""")
        assertEquals("", o.optNonNullString("a"))
        assertEquals("fallback", o.optNonNullString("a", "fallback"))
        assertEquals("x", o.optNonNullString("b"))
    }

    @Test
    fun `空串保持空串_真实内容 null 原样保留`() {
        assertEquals("", JSONObject("""{"a":""}""").optNonNullString("a"))
        assertEquals("null", JSONObject("""{"a":"null"}""").optNonNullString("a"))
    }

    @Test
    fun `数字与布尔按 optString 口径`() {
        val o = JSONObject("""{"n":42,"b":true}""")
        assertEquals("42", o.optNonNullString("n"))
        assertEquals("true", o.optNonNullString("b"))
    }

    @Test
    fun `数组版口径一致_越界视为缺字段`() {
        val arr = JSONArray("""["x",null]""")
        assertEquals("x", arr.optNonNullString(0))
        assertEquals("", arr.optNonNullString(1))
        assertEquals("", arr.optNonNullString(9))
        assertEquals("fallback", arr.optNonNullString(9, "fallback"))
    }
}
