package com.branchbase.translate

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `:translate` 模块里 JSON `null` 约定的钉子（与 `:app` 的 `JsonNullConventionTest` 同表）。
 *
 * 这个模块不依赖 `:app`（单向依赖 `:app → :translate`，模块内不引用任何 App 类型），
 * 所以 `JsonExt.kt` 是权威实现的一份镜像。两份口径必须逐字一致 —— 这里的断言和
 * `app/src/test/java/com/branchbase/core/JsonNullConventionTest.kt` 是同一张表。
 *
 * 方法名用 ASCII：本模块的中文测试方法名在增量编译下偶发 `NoClassDefFoundError: wrong name`
 * （本机已知噪声，干净构建不受影响），不给它再加燃料。
 */
class JsonNullConventionTest {

    @Test
    fun missing_key_uses_fallback() {
        val o = JSONObject("""{"a":1}""")
        assertEquals("", o.optNonNullString("missing"))
        assertEquals("fallback", o.optNonNullString("missing", "fallback"))
    }

    @Test
    fun json_null_does_not_become_literal_null() {
        val o = JSONObject("""{"a":null}""")
        assertEquals("", o.optNonNullString("a"))
        assertEquals("fallback", o.optNonNullString("a", "fallback"))
    }

    @Test
    fun literal_null_string_is_preserved() {
        val o = JSONObject("""{"a":"null"}""")
        assertEquals("null", o.optNonNullString("a"))
        assertEquals("null", o.optNonNullString("a", "fallback"))
    }

    @Test
    fun array_version_matches_object_version() {
        val arr = JSONArray("""["x",null]""")
        assertEquals("x", arr.optNonNullString(0))
        assertEquals("", arr.optNonNullString(1))
        assertEquals("fallback", arr.optNonNullString(1, "fallback"))
        assertEquals("fallback", arr.optNonNullString(99, "fallback"))
    }

    @Test
    fun source_has_no_bare_optstring() {
        // 单测工作目录是 :translate 模块根。允许的唯一一处是 JsonExt.kt 自己的包装实现。
        val bareCall = "." + "optString("
        val offenders = mutableListOf<String>()
        File("src/main/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "JsonExt.kt" }
            .forEach { f ->
                f.readLines().forEachIndexed { i, line ->
                    if (line.contains(bareCall)) offenders += "${f.path}:${i + 1}: ${line.trim()}"
                }
            }
        assertTrue("发现裸 optString，改用 optNonNullString：\n${offenders.joinToString("\n")}", offenders.isEmpty())
        // JsonExt.kt 的两个实现（JSONObject / JSONArray）各调用一次底层 optString —— 白名单不是空的
        assertEquals(
            "JsonExt.kt 应仍是本模块 optString 的唯一包装实现",
            2,
            File("src/main/java/com/branchbase/translate/JsonExt.kt").readText()
                .lines()
                .count { it.contains("this." + "optString(") },
        )
    }
}
