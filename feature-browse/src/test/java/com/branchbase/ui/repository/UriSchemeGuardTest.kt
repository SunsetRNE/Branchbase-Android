package com.branchbase.ui.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 外跳守卫的**纯函数**钉子。
 *
 * B3 起 `UriSchemeGuard.kt`（`isSafeExternalUrl`）搬进 `:feature-browse`，这条跟着搬。
 * 原 `UriSchemeGuardTest` 里另外 5 条是按路径扫 `:app` 的 `ReadmeWebView.kt` 的**接线**钉子
 * （虚拟源 / CSP / 子资源拦截 / 外跳分支 / 第三方 Cookie），它们留在 `:app`
 * （现名 `ReadmeWebViewGuardSourceTest`）—— 扫的是 `:app` 源码，跟模块无关。
 */
class UriSchemeGuardTest {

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
}
