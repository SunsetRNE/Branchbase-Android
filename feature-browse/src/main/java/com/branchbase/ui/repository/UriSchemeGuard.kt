package com.branchbase.ui.repository

import java.net.URI

/**
 * 外跳守卫：正文里的链接只允许交给系统处理 `http(s)`。
 *
 * 其余 scheme 一律拦下 —— `intent:`（可拉起任意 Activity、带 extras）、`javascript:`
 * （在正文 WebView 里执行）、`file:` / `content:`（读本机文件）、`branchbase:`（应用自己的
 * 深链）都不该由一段 README 决定。返回 false 的链接会被 `shouldOverrideUrlLoading` 吃掉。
 *
 * ## 为什么是 public（B3）
 *
 * 它原本是 `:app` 内的 `internal`。搬进 `:feature-browse` 之后，`:app` 的两处调用点
 * （`ReadmeWebView.kt` 的 `"external"` 与 `"raw"` 分支）跨模块看不到 `internal`，
 * 而本批要求 `:app` 源码不动 —— 所以转 public。它是纯函数（只解析 URI，不读设置、不碰 `R`、
 * 不碰动效运行时），公开它不引入第二种外跳判定。
 */
fun isSafeExternalUrl(raw: String?): Boolean {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty()) return false
    val uri = runCatching { URI(value) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    if (scheme != "http" && scheme != "https") return false
    return !uri.host.isNullOrBlank()
}
