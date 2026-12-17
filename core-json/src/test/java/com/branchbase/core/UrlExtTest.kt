package com.branchbase.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * URL 编码的模块侧钉子（versionCode 660 从 `:feature-browse` 的 `ReadmeRenderUrlTest` 挪来）。
 *
 * 路径那三个断言与搬迁前逐字一致；`encodeRef` 此前没有单测，这里补上「`/` → `%2F`、空格 → `%20`」
 * —— 分支名带斜杠（`feature/x`）是常态，编错了请求会 404。
 */
class UrlExtTest {

    @Test
    fun `路径段编码保留斜杠与常规字符`() {
        assertEquals("feature/html-parser", encodePath("feature/html-parser"))
        assertEquals("docs/my%20dir/", encodePath("docs/my dir/"))
        assertEquals("", encodePath(""))
    }

    @Test
    fun `ref 编码把斜杠与空格都转义`() {
        assertEquals("feature%2Fhtml-parser", encodeRef("feature/html-parser"))
        assertEquals("my%20branch", encodeRef("my branch"))
        assertEquals("", encodeRef(""))
    }
}
