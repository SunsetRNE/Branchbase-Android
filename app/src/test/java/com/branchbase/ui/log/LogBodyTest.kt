package com.branchbase.ui.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 日志正文解析：慢帧明细 / 每分钟小结 / 网络请求三种形状 + 全部「认不出就原样」的兜底。
 *
 * 输入样例直接抄 `FrameWatch.formatSlowFrame` / `formatSummary` 的**真机输出**（见
 * `docs/specs/frame-perf-design.md` 与用户回传的日志包），所以这两处一旦改文案，这里会先红。
 */
class LogBodyTest {

    @Test
    fun `慢帧明细_解析总耗时_分段_最长段_页面`() {
        val body = parseLogBody(
            "慢帧 62.1ms（等待 0.9 / 输入 0.0 / 动画 26.7 / 布局 0.1 / 绘制 31.5* / 上传 0.1 / 下发 0.6 / 交换 0.7）· 页面「进入设置页」",
        ) as LogBody.SlowFrame
        assertEquals(62.1, body.totalMs, 0.001)
        assertEquals(8, body.segments.size)
        assertEquals("等待", body.segments.first().label)
        assertEquals(31.5, body.segments.first { it.dominant }.ms, 0.001)
        assertEquals("绘制", body.segments.first { it.dominant }.label)
        assertEquals("进入设置页", body.page)
        assertNull(body.dropped)
    }

    @Test
    fun `慢帧明细_没有页面时记录漏采`() {
        val body = parseLogBody("慢帧 20.0ms（等待 10.0* / 动画 10.0）· 漏采 3") as LogBody.SlowFrame
        assertNull(body.page)
        assertEquals(3, body.dropped)
        assertEquals(2, body.segments.size)
    }

    @Test
    fun `每分钟小结_带最慢页面`() {
        val body = parseLogBody(
            "近 60s 慢帧 18 次（最慢 158.7ms，进入沉浸式翻译设置页）；超 16ms 55/743 帧",
        ) as LogBody.Summary
        assertEquals(60L, body.windowSec)
        assertEquals(18, body.count)
        assertEquals(158.7, body.worstMs, 0.001)
        assertEquals("进入沉浸式翻译设置页", body.worstPage)
        assertEquals(55, body.overBudget)
        assertEquals(743, body.frames)
    }

    @Test
    fun `每分钟小结_没有页面`() {
        val body = parseLogBody("近 373s 慢帧 17 次（最慢 130.0ms）；超 16ms 33/900 帧") as LogBody.Summary
        assertEquals(373L, body.windowSec)
        assertNull(body.worstPage)
        assertEquals(33, body.overBudget)
    }

    @Test
    fun `网络请求_方法_路径_状态_说明`() {
        val body = parseLogBody("GET /user/repos → 200（20 个仓库）") as LogBody.Http
        assertEquals("GET", body.method)
        assertEquals("/user/repos", body.path)
        assertEquals(200, body.status)
        assertEquals("20 个仓库", body.detail)
    }

    @Test
    fun `网络请求_没有说明`() {
        val body = parseLogBody("POST /login/oauth/access_token → 201") as LogBody.Http
        assertEquals("POST", body.method)
        assertEquals(201, body.status)
        assertNull(body.detail)
    }

    @Test
    fun `账号复核_方法_路径_上下文_中文结论_原始JSON`() {
        val body = parseLogBody(
            "GET /user (SunsetRNE@github.com id=acc-mxp61uiy 方式=OAuth tok=427f675c @2026-11-29 09:39:43) → 正常｜原始 {\"login\":\"SunsetRNE\"}",
        ) as LogBody.Request
        assertEquals("GET", body.method)
        assertEquals("/user", body.path)
        assertEquals("SunsetRNE@github.com id=acc-mxp61uiy 方式=OAuth tok=427f675c @2026-11-29 09:39:43", body.context)
        assertEquals("正常", body.status)
        assertEquals("原始 {\"login\":\"SunsetRNE\"}", body.detail)
    }

    @Test
    fun `账号复核_没有原始JSON`() {
        val body = parseLogBody("GET /user (a@b tok=1) → 令牌已失效") as LogBody.Request
        assertEquals("令牌已失效", body.status)
        assertNull(body.detail)
    }

    @Test
    fun `校验拉取行_中文前缀_路径_状态码`() {
        val body = parseLogBody("拉取校验文件 verify/signature.txt → 200") as LogBody.Resource
        assertEquals("拉取校验文件", body.prefix)
        assertEquals("verify/signature.txt", body.path)
        assertEquals(200, body.status)
        assertNull(body.detail)
    }

    @Test
    fun `校验拉取行_带括号说明`() {
        val body = parseLogBody("拉取校验文件 verify/signature.txt → 404（文件不存在）") as LogBody.Resource
        assertEquals(404, body.status)
        assertEquals("文件不存在", body.detail)
    }

    @Test
    fun `英文前缀的三位数行不抢HTTP解析`() {
        // 没有 HTTP 动词、也不是中文动作前缀：原样保留
        val raw = "Verify verify/signature.txt → 200"
        assertTrue(parseLogBody(raw) is LogBody.Plain)
    }

    @Test
    fun `普通正文与多行栈原样保留`() {
        val plain = "进入设置页"
        assertEquals(LogBody.Plain(plain), parseLogBody(plain))
        val stack = "异常退出\njava.lang.IllegalStateException: boom\n\tat com.branchbase.Main"
        assertEquals(LogBody.Plain(stack), parseLogBody(stack))
        // 缓存行的 path 里带 `→` 也不能误判成请求（方法名必须是大写 HTTP 动词）
        assertEquals(LogBody.Plain("L1 命中 profile:SunsetRNE:repos"), parseLogBody("L1 命中 profile:SunsetRNE:repos"))
    }

    @Test
    fun `形状不完整的慢帧退回原文`() {
        val raw = "慢帧 abc（等待 x）"
        val body = parseLogBody(raw)
        assertTrue(body is LogBody.Plain)
        assertEquals(raw, (body as LogBody.Plain).text)
    }
}
