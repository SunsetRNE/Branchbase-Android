package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * README WebView 的**接线**钉子（2.0.0 / versionCode 400 起）。
 *
 * 三件事：
 * 1. **外跳只放行 http(s)**：`intent:` 能拉起任意 Activity、`javascript:` 在正文 WebView 里
 *    执行、`file:` / `content:` 读本机文件 —— 都不该由一段 README 决定；
 * 2. **虚拟文档源 + CSP**：页面 origin 是不可路由的 `readme.branchbase.local`，脚本只认
 *    本次加载的 nonce；
 * 3. **子资源由拦截器代取**：非图片一律空响应，图片自己取（不带 Cookie），
 *    相对 URL 先绝对化（否则在虚拟源下没有意义）。
 *
 * ## B3 / B4b 的两次拆分
 *
 * - **B3**：原 `UriSchemeGuardTest` 里的**纯函数**那条（「外跳只放行 http(s)」，直接调
 *   `isSafeExternalUrl`）随 `UriSchemeGuard.kt` 搬进 `:feature-browse`；本文件只留按路径扫源码的接线钉子，
 *   类名随之改成 `ReadmeWebViewGuardSourceTest`。
 * - **B4b（versionCode 448）**：渲染器整文件搬进 `:feature-browse`，所以 ① 扫描路径改成
 *   `../feature-browse/src/main/java/...`；② 「相对 url 按 README 所在目录绝对化」那条**纯函数**断言
 *   （直接调 `absolutizeHtmlUrls`）随代码搬进模块的 `ReadmeRenderUrlTest` —— 它现在是模块的 `internal`，
 *   `:app` 的测试读不到。本文件剩 **4 条**接线钉子。
 */
class ReadmeWebViewGuardSourceTest {

    private fun source(path: String) = File(path).readText()

    // B4b：渲染器搬进 :feature-browse，源码扫描的路径跟着搬（接线钉子仍留 :app）
    private val readmePath = "../feature-browse/src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt"

    @Test
    fun `虚拟源与_CSP_只认本次加载的_nonce`() {
        val src = source(readmePath)
        assertTrue("文档必须挂在虚拟源上", src.contains("internal const val README_ORIGIN"))
        assertTrue(src.contains("https://readme.branchbase.local/"))
        assertTrue("必须有 CSP", src.contains("Content-Security-Policy"))
        assertTrue("脚本只认 nonce", src.contains("script-src 'nonce-"))
    }

    @Test
    fun `非图片子资源一律拦截_图片由拦截器自取`() {
        val src = source(readmePath)
        assertTrue("非图片返回空响应而不是 null（null 会让 WebView 自己带 Cookie 发）", src.contains("blockedResponse(204)"))
        assertTrue("图片取不到时也不交回 WebView", src.contains("blockedResponse(404)"))
        assertTrue("图片按每一跳判鉴权", src.contains("authorizationFor(current, accountHost, token)"))
    }

    @Test
    fun `外跳分支必须经过守卫`() {
        val src = source(readmePath)
        val external = src.substringAfter("\"external\" ->").substringBefore("\"anchor\" ->")
        assertTrue("external 分支必须调用 isSafeExternalUrl", external.contains("isSafeExternalUrl(target)"))
        val raw = src.substringAfter("\"raw\" ->").substringBefore("\"站内\"").ifEmpty {
            src.substringAfter("\"raw\" ->").substringBefore("else ->")
        }
        assertTrue("raw 分支必须调用 isSafeExternalUrl", raw.contains("isSafeExternalUrl(target)"))
    }

    @Test
    fun `WebView_不再开启第三方_Cookie_与混合内容`() {
        val src = source(readmePath)
        assertTrue(src.contains("setAcceptThirdPartyCookies(this, false)"))
        assertTrue(src.contains("MIXED_CONTENT_NEVER_ALLOW"))
        assertTrue(src.contains("setJavaScriptCanOpenWindowsAutomatically(false)"))
        // 守卫本身已搬进 :feature-browse（B3），这里仍跨模块调它，确认公开可见
        assertTrue("外跳守卫必须走 http(s) 判定", isSafeExternalUrl("https://github.com"))
    }
}
