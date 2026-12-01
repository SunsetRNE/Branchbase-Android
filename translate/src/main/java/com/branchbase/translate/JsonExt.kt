package com.branchbase.translate

import org.json.JSONArray
import org.json.JSONObject

/**
 * `org.json` 的 **JSON `null` 约定**：`:translate` 模块的镜像实现。
 *
 * ## 为什么这里有一份副本
 *
 * 权威定义在 `:app` 的 `com.branchbase.core.JsonExt.kt`。`:translate` 的模块约束是
 * **单向依赖 `:app → :translate`、模块内不引用任何 App 类型**（见 build.gradle.kts 头注释），
 * 所以这里没法 import 那一份。两份的口径必须逐字一致 —— 同一张表在两个模块各有单测
 * （`:app` 的 `JsonNullConventionTest`、本模块的 `JsonNullConventionTest`）。
 *
 * ## 口径
 *
 * | 输入 | `optNonNullString` |
 * |---|---|
 * | 缺字段 / 越界 | `fallback`（默认 `""`） |
 * | 值是 JSON `null` | `fallback`（默认 `""`） |
 * | 值是字符串 `"null"`（真实内容） | `"null"` —— 内容照旧，不伪造 |
 */
fun JSONObject.optNonNullString(name: String, fallback: String = ""): String =
    if (isNull(name)) fallback else this.optString(name, fallback)

/** 数组版，口径与 [JSONObject.optNonNullString] 完全一致（越界视为缺字段）。 */
fun JSONArray.optNonNullString(index: Int, fallback: String = ""): String =
    if (isNull(index)) fallback else this.optString(index, fallback)
