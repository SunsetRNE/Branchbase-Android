package com.branchbase.core

import java.net.URI

/**
 * 鉴权头的发放策略（纯函数，JVM 可测）。
 *
 * ## 两条硬约束
 *
 * 1. **只走 HTTPS**：明文 HTTP 上的 `Authorization` 等于把 token 交给同一网络里的任何人；
 *    这里连 `http://github.com` 都不放行（GitHub 会 301 到 https，但请求已经带过 token 了）。
 * 2. **只给受控域名**：GitHub 自有域名、当前账号的 host 及其子域。GitHub 附件 / raw 图片会
 *    302 到 `objects.githubusercontent.com` / S3 / Blob —— **每一跳都要重新判**，跨域那跳
 *    不能再带 token。下载引擎与 README 图片缓存都按「每一跳调用一次」使用本函数。
 *
 * 返回完整的头值（`token <token>`），空 token / 不合格 URL 返回 null。
 */
internal fun authorizationFor(url: String, accountHost: String, token: String): String? {
    if (token.isBlank()) return null
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true)) return null
    val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
    if (!isAllowedAuthHost(host, accountHost)) return null
    return "token $token"
}

/**
 * 这个 host 是否允许收 token。
 *
 * - `github.com` 及其子域（`api.` / `raw.` / `uploads.` / `camo.` 等）；
 * - 当前账号的 host（GitHub Enterprise）及其子域。
 *
 * 用 `.github.com` 而不是 `endsWith("github.com")`：`evilgithub.com` 不能命中。
 */
internal fun isAllowedAuthHost(host: String, accountHost: String): Boolean {
    val h = host.lowercase().trimEnd('.')
    if (h.isEmpty()) return false
    // camo 是 GitHub 的**签名**图片代理：URL 本身即授权，不需要也不应该再带 token
    // （旧策略就是「camo 不带凭据」，这里保留，避免把 token 多交给一个组件）。
    if (h == "camo.githubusercontent.com") return false
    // raw 图片直连域（github.com 的 raw 会 302 到这里，直连可避免跨域丢鉴权）
    if (h == "raw.githubusercontent.com") return true
    if (h == "github.com" || h.endsWith(".github.com")) return true
    val client = accountHost.lowercase().trimEnd('.')
    if (client.isEmpty()) return false
    return h == client || h.endsWith(".$client")
}
