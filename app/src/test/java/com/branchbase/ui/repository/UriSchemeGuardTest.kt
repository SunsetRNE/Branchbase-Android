package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * README WebView 的边界钉子（2.0.0 / versionCode 400）。
 *
 * 三件事：
 * 1. **外跳只放行 http(s)**：`intent:` 能拉起任意 Activity、`javascript:` 在正文 WebView 里
 *    执行、`file:` / `content:` 读本机文件 —— 都不该由一段 README 决定；
 * 2. **虚拟文档源 + CSP**：页面 origin 是不可路由的 `readme.branchbase.local`，脚本只认
 *    本次加载的 nonce；
 * 3. **子资源由拦截器代取**：非图片一律空响应，图片自己取（不带 Cookie），
 *    相对 URL 先绝对化（否则在虚拟源下没有意义）。
 */
class UriSchemeGuardTest {

    private fun source(path: String) = File(path).readText()

    private val readmePath = "src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt"

    @Test
    fun `外跳只放行_http_与_https`() {
        assertTrue(isSafeExternalUrl("https://github.com/o/r"))
        assertTrue(isSafeExternalUrl("http://example.com/page"))
        assertTrue(isSafeExternalUrl("HTTPS://GitHub.com/x"))

        assertFalse("javascript: 会在正文 WebView 里执行", isSafeExternalUrl("javascript:alert(1)"))
        assertFalse("intent: 可以拉起任意 Activity", isSafeExternalUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(isSafeExternalUrl("file:///data/data/com.branchbase/files/x"))
        assertFalse(isSafeExternalUrl("content://com.android.providers.media/documents/1"))
        assertFalse(isSafeExternalUrl("branchbase://oauth/callback?code=x"))
        assertFalse(isSafeExternalUrl("mailto:a@b.com"))
        assertFalse(isSafeExternalUrl("https://"))
        assertFalse(isSafeExternalUrl(null))
    }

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
    fun `相对_url_按_README_所在目录绝对化`() {
        val base = "https://github.com/o/r/raw/main/docs/"
        val html = """
            <img src="images/logo.png">
            <a href="../guide.md">guide</a>
            <img srcset="a.png 1x, ../b.png 2x">
            <a href="#install">anchor</a>
            <a href="javascript:alert(1)">bad</a>
            <a href="https://example.com/x">abs</a>
        """.trimIndent()
        val out = absolutizeHtmlUrls(html, base)

        assertTrue(out.contains("src=\"https://github.com/o/r/raw/main/docs/images/logo.png\""))
        assertTrue(out.contains("href=\"https://github.com/o/r/raw/main/guide.md\""))
        assertTrue(out.contains("srcset=\"https://github.com/o/r/raw/main/docs/a.png 1x, https://github.com/o/r/raw/main/b.png 2x\""))
        assertTrue("锚点原样保留", out.contains("href=\"#install\""))
        assertTrue("javascript: 原样保留，交给导航守卫拦", out.contains("href=\"javascript:alert(1)\""))
        assertTrue("已是绝对的地址不重复拼接", out.contains("href=\"https://example.com/x\""))
    }

    @Test
    fun `WebView_不再开启第三方_Cookie_与混合内容`() {
        val src = source(readmePath)
        assertTrue(src.contains("setAcceptThirdPartyCookies(this, false)"))
        assertTrue(src.contains("MIXED_CONTENT_NEVER_ALLOW"))
        assertTrue(src.contains("setJavaScriptCanOpenWindowsAutomatically(false)"))
        assertTrue("外跳守卫必须走 http(s) 判定", isSafeExternalUrl("https://github.com"))
    }
}
