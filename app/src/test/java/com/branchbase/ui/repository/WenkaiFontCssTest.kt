package com.branchbase.ui.repository

import com.branchbase.ui.theme.WENKAI_WEB_URL
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 正文 `@font-face` CSS 的语义钉子。
 *
 * 这段 CSS 有三个「静默失效」的风险点，任何一个错了都不会报错 —— 字体就是不生效：
 * ① 没有排在 GitHub 的 markdown CSS 之后（被 `.markdown-body` 的系统字体栈覆盖）；
 * ② URL 用了 `file://`（正文页 `allowFileAccess=false`，子资源直接失败）；
 * ③ 把等宽文本也一起换掉（代码块 / `kbd` 的字形宽度参与对齐）。
 */
class WenkaiFontCssTest {

    private val css = wenkaiFontCss()

    @Test
    fun `声明真字体并指向被拦截的 https 资产地址`() {
        assertTrue(css.contains("@font-face"))
        assertTrue(css.contains(WENKAI_WEB_URL))
        assertTrue(css.contains("format(\"truetype\")"))
        assertTrue(css.contains("font-display: swap"))
        assertFalse(css.contains("file://"))
    }

    @Test
    fun `正文与 markdown 容器都改字族`() {
        assertTrue(css.contains("body, .markdown-body"))
        assertTrue(css.contains("LXGW WenKai Screen"))
    }

    @Test
    fun `等宽文本仍走系统等宽栈`() {
        assertTrue(css.contains("code, pre, kbd, samp, tt"))
        assertTrue(css.contains("monospace"))
    }
}
