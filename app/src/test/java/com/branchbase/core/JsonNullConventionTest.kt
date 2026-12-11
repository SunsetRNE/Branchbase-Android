package com.branchbase.core

import com.branchbase.ui.search.isPullMerged
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JSON `null` 约定的钉子：**唯一口径是 `optNonNullString`**。
 *
 * ## 背景（真机上看得见的那种坏）
 *
 * `org.json` 的 `optString` 在值是 **JSON `null`** 时返回的是**字符串 `"null"`**
 * （AOSP 的 `JSONObject.NULL.toString()` 就是 `"null"`），不是缺失值。于是：
 *
 * - 搜索结果的 PR **全部显示已合并** —— `"merged_at": null` → `"null"` → `isNotBlank()` 为真；
 * - `"description": null` 在界面上原样印出 `null`；
 * - 全仓已有 15+ 处 `takeIf { it != "null" }` 补丁各自为政，仍漏了 6 处。
 *
 * 这是「同一约定有多个实现」的典型后果（issue #2 的共性病根之一）。本文件钉住三件事：
 *
 * 1. **[JSONObject.optNonNullString] / [JSONArray.optNonNullString] 的口径**（缺字段 / JSON null /
 *    空串 / 真实内容 `"null"` / 非字符串值）；
 * 2. **PR 搜索的合并判定**（issue #2 B-4 的回归钉子，走 [isPullMerged]）；
 * 3. **唯一性**：全仓（`:app` + `:translate`）不得再出现裸 `optString` ——
 *    新增解析代码漏用会被这条扫描抓住，而不是等真机上再看见一列「已合并」。
 *
 * 真源住在 `:core-json`（`:app` 与 `:feature-browse` 共用，versionCode 445 起）；
 * `:translate` 是独立模块（不依赖 `:core-json`），它的镜像实现在
 * `translate/src/main/java/com/branchbase/translate/JsonExt.kt`，同文件另有
 * `TranslateJsonNullConventionTest` 钉同一张表。
 */
class JsonNullConventionTest {

    // ── ① JSONObject 口径 ────────────────────────────────────────────

    @Test
    fun `缺字段返回默认值`() {
        val o = JSONObject("""{"a":1}""")
        assertEquals("", o.optNonNullString("missing"))
        assertEquals("fallback", o.optNonNullString("missing", "fallback"))
    }

    /** 核心：JSON `null` 与「缺字段」同口径（旧实现返回字符串 "null"）。 */
    @Test
    fun `JSON_null_不返回字面量 null`() {
        val o = JSONObject("""{"a":null,"b":"x"}""")
        assertEquals("", o.optNonNullString("a"))
        assertEquals("fallback", o.optNonNullString("a", "fallback"))
        assertEquals("x", o.optNonNullString("b"))
        // 根因：`JSONObject.NULL` 的 toString 就是 "null"，裸 optString 于是把它当内容
        assertEquals("null", JSONObject.NULL.toString())
    }

    @Test
    fun `空串保持空串`() {
        val o = JSONObject("""{"a":""}""")
        assertEquals("", o.optNonNullString("a"))
        assertEquals("", o.optNonNullString("a", "fallback"))
    }

    /** 内容真的是字符串 `"null"` 时照旧返回 —— 不能为了修 JSON null 而吞掉真实内容。 */
    @Test
    fun `真实内容为 null 字符串时原样保留`() {
        val o = JSONObject("""{"a":"null"}""")
        assertEquals("null", o.optNonNullString("a"))
        assertEquals("null", o.optNonNullString("a", "fallback"))
    }

    /** 非字符串值沿用 `optString` 的 `String.valueOf` 口径，不改变既有行为。 */
    @Test
    fun `数字与布尔保持 optString 口径`() {
        val o = JSONObject("""{"n":42,"t":true,"f":false}""")
        assertEquals("42", o.optNonNullString("n", "fallback"))
        assertEquals("true", o.optNonNullString("t", "fallback"))
        assertEquals("false", o.optNonNullString("f", "fallback"))
    }

    // ── ② JSONArray 口径（同表） ──────────────────────────────────────

    @Test
    fun `数组版同口径_越界视为缺字段`() {
        val arr = JSONArray("""["x",null,""]""")
        assertEquals("x", arr.optNonNullString(0))
        assertEquals("", arr.optNonNullString(1))
        assertEquals("fallback", arr.optNonNullString(1, "fallback"))
        assertEquals("", arr.optNonNullString(2))
        assertEquals("", arr.optNonNullString(99))
        assertEquals("fallback", arr.optNonNullString(99, "fallback"))
    }

    @Test
    fun `数组里的真实 null 字符串保留`() {
        val arr = JSONArray("""["null"]""")
        assertEquals("null", arr.optNonNullString(0))
    }

    // ── ③ PR 搜索：合并判定（issue #2 B-4 的回归钉子） ────────────────

    /**
     * 真机形状：搜索 `type:pr` 时 GitHub 给未合并的 PR 返回 `"merged_at": null`。
     * 旧实现 `optString("merged_at").isNotBlank()` 把它读成字符串 `"null"` ⇒ 非空 ⇒ 已合并，
     * 于是整列结果都挂着紫色 Merged 徽章。
     */
    @Test
    fun `未合并的 PR 不标已合并`() {
        val item = JSONObject(
            """{"number":1,"title":"t","state":"closed",
                "pull_request":{"merged_at":null,"html_url":"https://github.com/o/r/pull/1"}}""",
        )
        assertFalse("merged_at 为 JSON null 时不得判成已合并", isPullMerged(item.optJSONObject("pull_request")))
    }

    @Test
    fun `已合并的 PR 标已合并`() {
        val item = JSONObject(
            """{"number":2,"title":"t","state":"closed",
                "pull_request":{"merged_at":"2026-11-30T12:00:00Z"}}""",
        )
        assertTrue(isPullMerged(item.optJSONObject("pull_request")))
    }

    @Test
    fun `没有 pull_request 对象的搜索结果不算已合并且不崩`() {
        assertFalse(isPullMerged(null))
        assertFalse(isPullMerged(JSONObject("""{"url":"x"}""")))
    }

    // ── ④ 唯一性：全仓不得再有裸 optString ────────────────────────────

    /**
     * 执法者。扫描范围：`:app`、`:core-json`、`:feature-browse`、`:translate`、`:messages` 的 main/test 源码
     * （versionCode 445 起 `JsonExt.kt` 住在 `:core-json`，`RepositoryModels` / `SearchQuery`
     * 搬进了 `:feature-browse` —— 扫描根跟着搬，否则新模块会成为盲区）。
     *
     * 允许出现的只有 `JsonExt.kt`（`:core-json` 的真源与 `:translate` 的镜像，它们**就是**
     * `optString` 的包装实现）。
     * 搜索串用拼接写出来，避免这个测试把自己当成违规命中。
     */
    @Test
    fun `源码里不得再出现裸 optString`() {
        // 单测工作目录是 app 模块根（同 JniSignatureTest / GitErrorConventionTest 的约定）
        val roots = listOf(
            "src/main/java", "src/test/java",
            "../core-json/src/main/java", "../core-json/src/test/java",
            "../feature-browse/src/main/java", "../feature-browse/src/test/java",
            "../translate/src/main/java", "../translate/src/test/java",
            // 510 / M3 起通知的解析代码住在 `:messages` —— 不加根就是扫描盲区
            "../messages/src/main/java", "../messages/src/test/java",
        )
        val bareCall = "." + "optString("
        val allowed = setOf("JsonExt.kt")
        val offenders = mutableListOf<String>()
        for (root in roots) {
            val dir = File(root)
            assertTrue("找不到源码目录：${dir.absolutePath}（单测工作目录应为 app 模块根）", dir.isDirectory)
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "kt" && it.name !in allowed }
                .forEach { f ->
                    f.readLines().forEachIndexed { i, line ->
                        if (line.contains(bareCall)) offenders += "${f.path}:${i + 1}: ${line.trim()}"
                    }
                }
        }
        // `JsonExt.kt` 里唯一的调用是 this 上的 optString（下一行用拼接断言）—— 确认白名单不是空的
        val ext = File("../core-json/src/main/java/com/branchbase/core/JsonExt.kt").readText()
        assertTrue("JsonExt.kt 应当仍是 optString 的唯一包装实现", ext.contains("this." + "optString("))
        assertTrue(
            "发现裸 optString（JSON null 会变成字符串 \"null\"）。改用 optNonNullString：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
