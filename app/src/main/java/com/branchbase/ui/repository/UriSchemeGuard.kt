package com.branchbase.ui.repository

import java.net.URI

/**
 * 外跳守卫：正文里的链接只允许交给系统处理 `http(s)`。
 *
 * 其余 scheme 一律拦下 —— `intent:`（可拉起任意 Activity、带 extras）、`javascript:`
 * （在正文 WebView 里执行）、`file:` / `content:`（读本机文件）、`branchbase:`（应用自己的
 * 深链）都不该由一段 README 决定。返回 false 的链接会被 `shouldOverrideUrlLoading` 吃掉。
 */
internal fun isSafeExternalUrl(raw: String?): Boolean {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty()) return false
    val uri = runCatching { URI(value) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    if (scheme != "http" && scheme != "https") return false
    return !uri.host.isNullOrBlank()
}
