package com.branchbase.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * `org.json` 的 **JSON `null` 约定**：唯一入口。
 *
 * ## 为什么要这个扩展
 *
 * `JSONObject.optString(key)` / `JSONArray.optString(i)` 在值是 **JSON `null`** 时返回的是
 * 字符串 `"null"`（AOSP 的 `JSONObject.NULL.toString()` 就是 `"null"`），而不是缺失值。
 * 于是「服务端给了 null」和「服务端给了一个内容叫 null 的字符串」在解析层分不开：
 *
 * - `"merged_at": null` 的 PR 被判成**已合并**（`isNotBlank()` 拦不住 `"null"`）；
 * - `"description": null` 会以字面量 `"null"` 显示在界面上；
 * - 已有 15+ 处 `takeIf { it != "null" }` 补丁各自为政，仍漏了 6 处 —— 这是同一个约定
 *   有多个实现的典型后果（见 `review/issues-2-4-verification-2026-11-30.md` §四.1）。
 *
 * ## 口径
 *
 * | 输入 | `optNonNullString` |
 * |---|---|
 * | 缺字段 | `fallback`（默认 `""`） |
 * | 值是 JSON `null` | `fallback`（默认 `""`） |
 * | 值是空串 | `""` |
 * | 值是字符串 `"null"`（真实内容） | `"null"` —— 内容照旧，不伪造 |
 * | 数字 / 布尔 | 与 `optString` 相同（`String.valueOf`） |
 *
 * 全仓**不再使用裸 `optString`**：调用点一律走这里。执法者：`:app` 的 `JsonNullConventionTest`
 * （含「源码里 0 处裸 `optString`」的扫描），新增字段漏用会被它抓住。
 *
 * ## 位置（versionCode 445 / D6 裁决 ②）
 *
 * 本文件原先在 `:app`；现在住在 `:core-json` —— `:app` 与 `:feature-browse` 都依赖它，
 * 单一真源不变（`:feature-browse` 的解析代码不能反过来依赖 `:app`）。
 * Kotlin 包名仍是 `com.branchbase.core`，所以 507 处 `import com.branchbase.core.optNonNullString`
 * 一行未改；baseline profile 里的 `Lcom/branchbase/core/JsonExtKt;` 条目也仍然有效（FQN 未变）。
 *
 * 注：`:translate` 是独立模块（不依赖 `:core-json`），有一份同名同语义的镜像
 * `translate/.../JsonExt.kt`，两侧各有一组单测钉住同一张表。
 */
fun JSONObject.optNonNullString(name: String, fallback: String = ""): String =
    // isNull 同时覆盖「缺字段」与「值是 NULL」；其余情况交给 optString，行为与旧调用一致。
    if (isNull(name)) fallback else this.optString(name, fallback)

/** 数组版，口径与 [JSONObject.optNonNullString] 完全一致（越界视为缺字段）。 */
fun JSONArray.optNonNullString(index: Int, fallback: String = ""): String =
    if (isNull(index)) fallback else this.optString(index, fallback)
