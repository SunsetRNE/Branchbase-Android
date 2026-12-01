package com.branchbase.ui.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 日志脱敏的钉子（2.0.0 / versionCode 399）。
 *
 * 每条规则都同时钉「该藏的藏了」与「不该动的一个字没动」：脱敏最常见的坏法不是漏，
 * 而是把排障信息一起洗掉（错误码、状态码、页面名、条数），或者把普通英文误判成凭据。
 * 纯函数，不依赖 Android / 文件 / 线程。
 */
class LogRedactorTest {

    @Test
    fun `GitHub_token_与_Authorization_头`() {
        val text = """
            14:00:00.000 [网络] [OAuth] INFO token ghp_abcdefghijklmnopqrstuvwxyz0123456789
            14:00:01.000 [网络] [API] INFO Authorization: Bearer gho_abcdefghijklmnopqrstuvwxyz
        """.trimIndent()
        val out = LogRedactor.redact(text)

        assertFalse("PAT 不能留在日志里：$out", out.contains("ghp_abcdefghij"))
        assertFalse("OAuth token 不能留在日志里：$out", out.contains("gho_abcdefghij"))
        assertTrue(out.contains("token <REDACTED:TOKEN>"))
        assertTrue(out.contains("Authorization: Bearer <REDACTED:TOKEN>"))
    }

    @Test
    fun `JSON_里的凭据字段逐个替换_其它字段保留`() {
        val line = """14:00:00.000 [网络] [OAuth] INFO {"access_token":"gho_secret_value", "refresh_token":"ghr_secret_value", "scope":"repo", "token_type":"bearer"}"""
        val out = LogRedactor.redact(line)

        assertFalse("access_token 值不能留：$out", out.contains("gho_secret_value"))
        assertFalse("refresh_token 值不能留：$out", out.contains("ghr_secret_value"))
        assertTrue("字段名要保留，才知道这里本来有值：$out", out.contains("\"access_token\":\"<REDACTED>\""))
        assertTrue(out.contains("\"refresh_token\":\"<REDACTED>\""))
        assertTrue("scope 是排障信息，不能洗掉：$out", out.contains("\"scope\":\"repo\""))
        assertTrue("token_type 不是凭据，不能被当成 token 字段：$out", out.contains("\"token_type\":\"bearer\""))
    }

    @Test
    fun `query_与_Cookie_头`() {
        val line = "14:00:00.000 [网络] [API] INFO GET /x?access_token=abc123&page=2 Cookie: user_session=xyz; _gh_sess=abc"
        val out = LogRedactor.redact(line)
        assertFalse(out.contains("abc123"))
        assertFalse(out.contains("user_session=xyz"))
        assertFalse(out.contains("_gh_sess=abc"))
        assertTrue(out.contains("access_token=<REDACTED>&page=2"))
        assertTrue(out.contains("Cookie: <REDACTED>"))
    }

    @Test
    fun `user_响应体整段替换`() {
        val line = """14:00:00.000 [网络] [OAuth] INFO GET /user → 200 {"login":"octocat","email":"o@example.com"}"""
        val out = LogRedactor.redact(line)
        assertFalse("登录名与邮箱都在响应体里，整段替换：$out", out.contains("octocat"))
        assertTrue(out.endsWith("GET /user → 200 <REDACTED:USER>"))
        // 不带 JSON 的 /user 日志原样保留（排障要看登录名）
        assertEquals(
            "14:00:00.000 [网络] [OAuth] INFO GET /user → 会话补全 user（octocat）",
            LogRedactor.redact("14:00:00.000 [网络] [OAuth] INFO GET /user → 会话补全 user（octocat）"),
        )
    }

    @Test
    fun `刷新失败响应体整段替换`() {
        val line = """14:00:00.000 [网络] [OAuth] INFO POST /login/oauth/access_token（refresh_token）→ 失败：{"error":"bad_refresh_token","error_description":"The refresh token passed is incorrect"}"""
        val out = LogRedactor.redact(line)
        assertFalse("刷新响应体不落日志：$out", out.contains("bad_refresh_token"))
        assertTrue(out.endsWith("失败：<REDACTED:BODY>"))
        assertTrue("失败这一步本身要保留：$out", out.contains("POST /login/oauth/access_token（refresh_token）→ 失败："))
    }

    @Test
    fun `本机绝对路径与私有仓库_slug`() {
        val path = "14:00:00.000 [本地] [Repos] INFO 打开 /data/user/0/com.branchbase/files/repos/alice/secret-repo 失败"
        val out = LogRedactor.redact(path)
        assertFalse("私有仓库的本地路径不能留：$out", out.contains("/data/user/0/com.branchbase"))
        assertFalse(out.contains("secret-repo"))
        assertTrue(out.contains("<REDACTED:PATH>"))

        val privateRepo = "14:00:00.000 [网络] [私有仓库] INFO 私有仓库 alice/secret-repo 打不开（404）"
        val out2 = LogRedactor.redact(privateRepo)
        assertFalse(out2.contains("alice/secret-repo"))
        assertTrue(out2.contains("私有仓库 <REDACTED:REPO> 打不开（404）"))
    }

    @Test
    fun `搜索词脱敏_中英两种写法`() {
        val q = "14:00:00.000 [网络] [Search] INFO GET /search/repositories?q=my+private+query&page=2"
        val out = LogRedactor.redact(q)
        assertFalse(out.contains("my+private+query"))
        assertTrue(out.contains("q=<REDACTED:SEARCH>&page=2"))

        val cn = "14:00:00.000 [网络] [Search] INFO 搜索「公司内部仓库」→ 3 条"
        val out2 = LogRedactor.redact(cn)
        assertFalse(out2.contains("公司内部仓库"))
        assertTrue(out2.contains("搜索「<REDACTED:SEARCH>」→ 3 条"))

        val body = """14:00:00.000 [网络] [Search] INFO {"query":"secret term","total_count":3}"""
        val out3 = LogRedactor.redact(body)
        assertFalse(out3.contains("secret term"))
        assertTrue(out3.contains("\"query\":\"<REDACTED:SEARCH>\""))
        assertTrue(out3.contains("\"total_count\":3"))
    }

    @Test
    fun `普通日志一个字不改`() {
        listOf(
            "10:38:38.448 [UI] [System] INFO App 启动",
            "10:38:41.435 [UI] [帧] INFO 慢帧 69.3ms（等待 0.5 / 绘制 44.7*） · 页面「进入消息页」",
            "10:39:00.000 [网络] [GitHubAPI] INFO GET /user/repos → 200（56 个仓库）",
            "10:39:01.000 [网络] [OAuth] INFO GET /user → 会话补全 user（octocat）",
            "10:39:02.000 [本地] [Git] INFO 推送成功：main → origin（1 个提交）",
        ).forEach { line -> assertEquals(line, LogRedactor.redact(line)) }
    }

    @Test
    fun `重复脱敏结果不变`() {
        val once = LogRedactor.redact(
            """token ghp_abcdefghijklmnopqrstuvwxyz0123456789 Cookie: user_session=abc {"refresh_token":"ghr_x"}""",
        )
        assertEquals("脱敏必须是幂等的（导出会再跑一次）", once, LogRedactor.redact(once))
    }

    @Test
    fun `写入内存缓冲时已脱敏`() {
        LogManager.clear()
        LogManager.log(
            LogCategory.NETWORK,
            LogLevel.INFO,
            "OAuth",
            "POST /login/oauth/access_token?access_token=ghp_abcdefghijklmnopqrstuvwxyz0123456789",
        )
        val message = LogManager.all().first().message
        assertFalse("内存 / 文件 / 导出共用同一份副本：$message", message.contains("ghp_abcdefghij"))
        assertTrue(message.contains("<REDACTED"))
        LogManager.clear()
    }
}
