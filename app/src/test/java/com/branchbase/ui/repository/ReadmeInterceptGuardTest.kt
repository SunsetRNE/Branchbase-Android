package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * README 主文档放行的源码级钉子（2026-12-02 / versionCode 411）。
 *
 * 现场：`WebView.loadDataWithBaseURL(...)` 的正文由 WebView 自己解析，但
 * `ReadmeWebViewClient.shouldInterceptRequest` 会以 `isForMainFrame=true` 收到
 * `https://readme.branchbase.local/`，落到末尾的 `blockedResponse(204)` 后
 * `document.body.innerHTML` 为 0 —— 正文整块空白（高度只剩 1dp/8px）。
 * 实测：WebView 157、Android 16；R8 与否无关，408 同样会中。
 *
 * 这条钉子只守「主文档必须先放行」：`isForMainFrame` / `documentUrl` 的判断必须出现在
 * `blockedResponse` 之前，否则再把主文档拦掉时编译与其它单测都不会红。
 */
class ReadmeInterceptGuardTest {

    private val source = File("src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt").readText()

    @Test
    fun `shouldInterceptRequest 先放行主文档`() {
        val start = source.indexOf("override fun shouldInterceptRequest")
        assertTrue("找不到 shouldInterceptRequest", start >= 0)
        val body = source.substring(start)
        val guard = body.indexOf("request.isForMainFrame")
        val documentGuard = body.indexOf("request.url.toString() == documentUrl")
        val blocked = body.indexOf("return blockedResponse(204)")
        assertTrue("缺少 isForMainFrame 放行", guard >= 0)
        assertTrue("缺少 documentUrl 放行", documentGuard >= 0)
        assertTrue(
            "主文档放行必须出现在 blockedResponse(204) 之前",
            guard in 0 until blocked && documentGuard in 0 until blocked,
        )
    }

    @Test
    fun `主文档放行必须返回 null 交给 WebView`() {
        val start = source.indexOf("request.isForMainFrame")
        assertTrue("找不到主文档放行", start >= 0)
        val line = source.substring(start, source.indexOf('\n', start))
        assertTrue("放行分支必须是 `return null`，否则 WebView 仍拿不到正文：$line", line.contains("return null"))
    }
}
