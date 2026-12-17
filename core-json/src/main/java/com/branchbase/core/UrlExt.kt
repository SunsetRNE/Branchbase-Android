package com.branchbase.core

import java.net.URLEncoder

/**
 * GitHub REST 路径与 ref 的 **URL 编码**：唯一入口（versionCode 660 从 `:feature-browse` 挪来）。
 *
 * ## 为什么住在这里
 *
 * 这两个纯函数原先在 `:feature-browse` 的 `RepositoryModels.kt` 里，却被 `:app` 的缓存层
 * （`cache/RepoPrefetcher.kt`）与协作页（`ui/decision/CollabScreens.kt`）直接 import ——
 * 非 UI 的缓存层反过来依赖浏览 UI 模块。`:core-json` 本来就是 `:app` 与 `:feature-browse` 都依赖的
 * 最底层小模块（`optNonNullString` / `engineErrorStatus` 的单一真源），URL 编码是同一类东西：
 * 纯函数、无资源、无 Context、两边都要用。
 *
 * 口径与搬迁前逐字一致（`URLEncoder` 把空格编成 `+`，而路径里的 `+` 是字面加号，所以换成 `%20`）。
 */

/** URL 编码路径（逐段编码，保留 '/' 分隔；空格编码为 `%20` 而非 `+`，路径里 `+` 是字面加号） */
fun encodePath(path: String): String = path.split("/").joinToString("/") {
    URLEncoder.encode(it, "UTF-8").replace("+", "%20")
}

/** URL 编码 ref/branch 参数（`/` → `%2F`，空格 → `%20`），供 `?ref=`/`?sha=`/`?base=`/`?branch=` 使用 */
fun encodeRef(ref: String): String =
    URLEncoder.encode(ref, "UTF-8").replace("+", "%20")
