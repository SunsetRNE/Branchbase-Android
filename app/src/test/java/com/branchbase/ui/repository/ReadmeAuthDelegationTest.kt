package com.branchbase.ui.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * B4b（448）回归：README 正文的鉴权委派必须**真的转发**给顶层判据，不能递归成自己。
 *
 * ## 现场
 *
 * 2026-12-06 真机（VC 464）：进仓库详情页、正文装载后 `main` 线程 `StackOverflowError`，
 * 栈顶反复是 `AppBrowseServices.authorizationFor(ReadmeShell.kt:107)` —— 方法体写成不带限定名的
 * `authorizationFor(url, accountHost, token)`；同名成员优先于文件顶部
 * `import com.branchbase.core.authorizationFor`，于是调用自身无限递归。
 * 正文里有图片 / 鉴权请求（README 图片每一跳都过一次鉴权）就必现。
 *
 * ## 为什么是行为测试
 *
 * 顶层 `authorizationFor` 是纯函数（只碰 `java.net.URI`），`AppBrowseServices.authorizationFor`
 * 的方法体也只碰这个纯函数；对象初始化只建了 [AppBrowseFonts]（`FontRuntime.pick` 是
 * `MutableStateFlow`，纯 JVM）。所以 JVM 单测能直接调壳的实现，把「递归」以
 * `StackOverflowError` 暴露出来 —— 比源码字符串钉子强：后者只能钉住「写了什么」，
 * 钉不住「调用解析到谁」。
 *
 * 本测试与顶层判据**对拍**，同时钉住四条业务判据（受控域发 token / 跨域不带 / 只走 https / 空 token）。
 */
class ReadmeAuthDelegationTest {

    /** 壳的鉴权委派必须与顶层判据逐字一致（同一输入 → 同一头值）。 */
    @Test
    fun `壳的鉴权委派与顶层判据一致`() {
        val cases = listOf(
            // https + 当前账号 host → 发 token
            Triple("https://github.com/o/r", "github.com", "t0k"),
            // 跨域（GitHub 附件域的每一跳都要重新判）→ 不带 token
            Triple("https://objects.githubusercontent.com/x", "github.com", "t0k"),
            // 只走 https：明文 http 即使域名对也不发
            Triple("http://github.com/o/r", "github.com", "t0k"),
            // 空 token → null
            Triple("https://github.com/o/r", "github.com", ""),
        )
        for ((url, host, token) in cases) {
            val expected = com.branchbase.core.authorizationFor(url, host, token)
            val actual = AppBrowseServices.authorizationFor(url, host, token)
            assertEquals(
                "壳的鉴权委派没有转发给顶层判据（url=$url host=$host token=${token.ifEmpty { "<empty>" }}）",
                expected,
                actual,
            )
        }
    }

    /** 逐条钉住四条判据的字面结果（对拍之外的独立证据，防止两侧一起被改歪）。 */
    @Test
    fun `壳的鉴权判据四条`() {
        assertEquals("token t0k", AppBrowseServices.authorizationFor("https://github.com/o/r", "github.com", "t0k"))
        assertNull(AppBrowseServices.authorizationFor("https://objects.githubusercontent.com/x", "github.com", "t0k"))
        assertNull(AppBrowseServices.authorizationFor("http://github.com/o/r", "github.com", "t0k"))
        assertNull(AppBrowseServices.authorizationFor("https://github.com/o/r", "github.com", ""))
    }
}
