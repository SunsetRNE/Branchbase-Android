package com.branchbase.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鉴权头发放策略的钉子（2.0.0 / versionCode 400）。
 *
 * 两个真实会泄露 token 的形状：
 * 1. GitHub 附件 / raw 图片 302 到 `objects.githubusercontent.com` / S3 —— 下一跳必须重新判；
 * 2. 域名后缀攻击：`evilgithub.com` / `github.com.evil.com` 不能被当成 GitHub。
 *
 * 这里只测纯函数；「引擎每一跳都重新问」由源码级断言钉住（`HttpURLConnection` 的
 * `instanceFollowRedirects=true` 会把 Authorization 一路带过去）。
 */
class AuthHeaderRedirectTest {

    @Test
    fun `https 的 GitHub 与其子域允许带 token`() {
        assertEquals("token T", authorizationFor("https://github.com/o/r", "github.com", "T"))
        assertEquals("token T", authorizationFor("https://api.github.com/user", "github.com", "T"))
        assertEquals("token T", authorizationFor("https://raw.githubusercontent.com/o/r/main/a.png", "github.com", "T"))
        assertEquals("token T", authorizationFor("https://uploads.github.com/x", "github.com", "T"))
        assertEquals("token T", authorizationFor("https://foo.github.com/x", "github.com", "T"))
        // 大小写不敏感
        assertEquals("token T", authorizationFor("HTTPS://GitHub.COM/o/r", "GitHub.com", "T"))
    }

    @Test
    fun `明文 http 一律不带 token`() {
        assertNull(authorizationFor("http://github.com/o/r", "github.com", "T"))
        assertNull("http 的 raw 图片也不行", authorizationFor("http://raw.githubusercontent.com/o/r/a.png", "github.com", "T"))
    }

    @Test
    fun `跨域重定向目标不再带 token`() {
        // 这就是 GitHub 附件 / 图片 302 之后的真实域名
        assertNull(authorizationFor("https://objects.githubusercontent.com/x", "github.com", "T"))
        assertNull(authorizationFor("https://s3.amazonaws.com/bucket/x", "github.com", "T"))
        assertNull(authorizationFor("https://blob.core.windows.net/x", "github.com", "T"))
    }

    @Test
    fun `camo 签名地址不需要 token`() {
        assertNull(authorizationFor("https://camo.githubusercontent.com/abc/def", "github.com", "T"))
    }

    @Test
    fun `域名后缀攻击不命中`() {
        assertNull(authorizationFor("https://evilgithub.com/x", "github.com", "T"))
        assertNull(authorizationFor("https://github.com.evil.com/x", "github.com", "T"))
        assertNull(authorizationFor("https://evil.com/github.com", "github.com", "T"))
        assertFalse(isAllowedAuthHost("evilgithub.com", "github.com"))
        assertFalse(isAllowedAuthHost("github.com.evil.com", "github.com"))
    }

    @Test
    fun `企业版 host 与其子域允许`() {
        assertEquals(
            "token T",
            authorizationFor("https://github.corp.example.com/api/v3/user", "github.corp.example.com", "T"),
        )
        assertEquals(
            "token T",
            authorizationFor("https://uploads.github.corp.example.com/x", "github.corp.example.com", "T"),
        )
        assertNull(authorizationFor("https://github.corp.example.com.evil.com/x", "github.corp.example.com", "T"))
    }

    @Test
    fun `空 token 与坏 URL 返回 null`() {
        assertNull(authorizationFor("https://github.com/o/r", "github.com", ""))
        assertNull(authorizationFor("不是 URL", "github.com", "T"))
        assertNull(authorizationFor("", "github.com", "T"))
    }

    @Test
    fun `下载引擎每一跳重新问策略且手动跟重定向`() {
        // HttpURLConnection 的 instanceFollowRedirects=true 会把 Authorization 带到新 host；
        // 引擎必须自己跟，并在 open() 里按**这一跳**的 URL 调 provider。
        val src = File("../downloader/src/main/java/com/branchbase/downloader/DownloadEngine.kt").readText()
        assertTrue("必须手动跟重定向（否则 Authorization 会被带到站外）", src.contains("instanceFollowRedirects = false"))
        assertTrue("每一跳都要重新问 auth provider", src.contains("auth.authorizationFor(url)"))
        assertTrue("redirect 循环要在 open 之前更新 current", src.contains("current = URL(URL(current), location).toString()"))
    }

    @Test
    fun `README 图片缓存同样逐跳判鉴权`() {
        val src = File("../feature-browse/src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt").readText()
        assertTrue("图片缓存必须手动跟重定向", src.contains("instanceFollowRedirects = false"))
        assertTrue(
            "每一跳按当前 URL 决定 Authorization",
            src.contains("authorizationFor(current, accountHost, token)"),
        )
        assertTrue("跨域跳不能把 token 带过去", src.contains("current = URL(URL(current), location).toString()"))
    }
}
