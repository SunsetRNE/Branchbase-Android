package com.branchbase.core

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凭据闸门（[AuthGate]）的钉子（2.2.8 / 639）。
 *
 * ## 防的是什么
 *
 * 令牌 8 小时过期。此前只有冷启动、账号健康检查、消息与首页的读路径会续期；仓库、搜索、
 * 个人页、下载、git 推拉、消息的写操作撞上 401 直接失败。闸门放在 `RustBridge` 所有带令牌
 * 调用的下面一层，于是「401 → 按账号单飞续期 → 重试一次」对每个调用方都成立。
 *
 * 这里钉三件事：
 * 1. **什么算凭据被拒**：只有 GitHub 形状的 401 与 git 的 `AUTH_FAILED`；403 / 404 / 5xx /
 *    代理与门户回的 401 都不算 —— 续期换不出权限，重试也只是再撞一次；
 * 2. **最多重试一次**，续期失败 / 续回同一枚 / 没装续期端口时原样交回第一次的结果；
 * 3. **续期失败后退避**：refresh token 已死或断网时，后续调用不再逐个去续。
 *
 * ⚠️ 用 `runBlocking` 的用例一律 ASCII 方法名（中文名 + lambda 在本机会写出含中文的 class 文件，
 * 见 `SearchCacheManagerTest` 文件头的说明）。
 */
class AuthGateTest {

    private val gh401 =
        """ERROR:HTTP_401:未知错误: HTTP 401: {"message":"Bad credentials","documentation_url":"https://docs.github.com/rest"}"""
    private val portal401 = "ERROR:HTTP_401:未知错误: HTTP 401: <html><body>Sign in</body></html>"
    private val gh403 =
        """ERROR:HTTP_403:未知错误: HTTP 403: {"message":"Resource not accessible by integration","documentation_url":"…"}"""
    private val gitAuth = "ERROR:AUTH_FAILED:authentication required"
    private val ok = """{"ok":true}"""

    @After
    fun tearDown() {
        AuthGate.reset()
        AuthGate.now = { System.currentTimeMillis() }
    }

    /** 假的续期端口：记下每次被问到的 (host, token)，按给定规则作答。 */
    private class FakeRefresher(private val answer: (String) -> String?) : AuthGate.Refresher {
        val seen = mutableListOf<Pair<String?, String>>()

        override suspend fun refresh(host: String?, token: String): String? {
            seen += host to token
            return answer(token)
        }
    }

    // ───────────────────────── ① 什么算「凭据被拒」 ─────────────────────────

    @Test
    fun `只有 GitHub 形状的 401 与 git 的 AUTH_FAILED 算凭据被拒`() {
        assertTrue(AuthGate.isCredentialRejected(gh401))
        assertTrue(AuthGate.isCredentialRejected(gitAuth))
        assertFalse("代理 / 门户的 401：续期救不了", AuthGate.isCredentialRejected(portal401))
        assertFalse("403 是权限或限流，续期换不出权限", AuthGate.isCredentialRejected(gh403))
        assertFalse(AuthGate.isCredentialRejected("ERROR:HTTP_404:未知错误: HTTP 404: {\"message\":\"Not Found\"}"))
        assertFalse(AuthGate.isCredentialRejected("ERROR:HTTP_500:未知错误: HTTP 500: upstream"))
        assertFalse(AuthGate.isCredentialRejected("ERROR:NETWORK:连接超时"))
        assertFalse(AuthGate.isCredentialRejected(""))
        assertFalse(AuthGate.isCredentialRejected(null))
        assertFalse("git 的 403（没有写权限）不算", AuthGate.isCredentialRejected("ERROR:REMOTE_DENIED:403"))
    }

    // ───────────────────────── ② 续期 + 重试一次 ─────────────────────────

    @Test
    fun github_401_refreshes_and_retries_once_with_the_new_token() = runBlocking {
        val refresher = FakeRefresher { "tok-new" }
        AuthGate.install(refresher)
        val used = mutableListOf<String>()
        val out = AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { t ->
            used += t
            if (t == "tok-old") gh401 else ok
        }
        assertEquals(ok, out)
        assertEquals(listOf("tok-old", "tok-new"), used)
        assertEquals("续期端口按 (host, token) 找账号", listOf("github.com" to "tok-old"), refresher.seen)
    }

    @Test
    fun git_auth_failed_refreshes_too() = runBlocking {
        AuthGate.install(FakeRefresher { "tok-new" })
        val used = mutableListOf<String>()
        val out = AuthGate.call(null, "tok-old", AuthGate::isCredentialRejected) { t ->
            used += t
            if (t == "tok-old") gitAuth else ""
        }
        assertEquals("push 成功回空串", "", out)
        assertEquals(listOf("tok-old", "tok-new"), used)
    }

    @Test
    fun portal_401_and_403_never_refresh() = runBlocking {
        val refresher = FakeRefresher { "tok-new" }
        AuthGate.install(refresher)
        var calls = 0
        val portal = AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { calls++; portal401 }
        val forbidden = AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { calls++; gh403 }
        assertEquals(portal401, portal)
        assertEquals(gh403, forbidden)
        assertEquals("各只发一次", 2, calls)
        assertTrue("一次续期都不该发", refresher.seen.isEmpty())
    }

    @Test
    fun success_never_refreshes() = runBlocking {
        val refresher = FakeRefresher { "tok-new" }
        AuthGate.install(refresher)
        var calls = 0
        assertEquals(ok, AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { calls++; ok })
        assertEquals(1, calls)
        assertTrue(refresher.seen.isEmpty())
    }

    @Test
    fun blank_token_never_refreshes() = runBlocking {
        val refresher = FakeRefresher { "tok-new" }
        AuthGate.install(refresher)
        assertEquals(gh401, AuthGate.call("github.com", "", AuthGate::isCredentialRejected) { gh401 })
        assertTrue("匿名调用（公开仓库 clone）没有令牌可续", refresher.seen.isEmpty())
    }

    // ───────────────────────── ③ 续不了就原样交回 ─────────────────────────

    @Test
    fun refresh_failure_returns_the_first_result() = runBlocking {
        AuthGate.install(FakeRefresher { null })
        var calls = 0
        val out = AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { calls++; gh401 }
        assertEquals(gh401, out)
        assertEquals("不重试", 1, calls)
    }

    @Test
    fun same_token_from_refresher_does_not_retry() = runBlocking {
        AuthGate.install(FakeRefresher { "tok-old" })
        var calls = 0
        val out = AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { calls++; gh401 }
        assertEquals(gh401, out)
        assertEquals("续回同一枚令牌时再发一次只会再 401 一次", 1, calls)
    }

    @Test
    fun no_refresher_installed_just_returns_the_first_result() = runBlocking {
        var calls = 0
        val out = AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { calls++; gh401 }
        assertEquals(gh401, out)
        assertEquals(1, calls)
    }

    @Test
    fun retry_happens_at_most_once_even_if_still_rejected() = runBlocking {
        val refresher = FakeRefresher { "tok-new" }
        AuthGate.install(refresher)
        var calls = 0
        val out = AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { calls++; gh401 }
        assertEquals("续期后仍 401 = 令牌被吊销，原样交回", gh401, out)
        assertEquals("最多两次（首次 + 重试一次）", 2, calls)
        assertEquals("只续一次", 1, refresher.seen.size)
    }

    // ───────────────────────── ④ 失败退避 ─────────────────────────

    @Test
    fun failed_refresh_backs_off_then_tries_again_after_the_window() = runBlocking {
        var clock = 1_000_000L
        AuthGate.now = { clock }
        val refresher = FakeRefresher { null }
        AuthGate.install(refresher)
        AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { gh401 }
        clock += AuthGate.FAILURE_BACKOFF_MS - 1
        AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { gh401 }
        assertEquals("退避窗口内不再尝试", 1, refresher.seen.size)
        clock += 1
        AuthGate.call("github.com", "tok-old", AuthGate::isCredentialRejected) { gh401 }
        assertEquals("窗口过后再试一次", 2, refresher.seen.size)
    }

    @Test
    fun backoff_is_per_token() = runBlocking {
        AuthGate.now = { 1_000_000L }
        val refresher = FakeRefresher { null }
        AuthGate.install(refresher)
        AuthGate.call("github.com", "tok-a", AuthGate::isCredentialRejected) { gh401 }
        AuthGate.call("github.com", "tok-b", AuthGate::isCredentialRejected) { gh401 }
        assertEquals("另一枚令牌的失败不该连累这一枚", 2, refresher.seen.size)
    }

    @Test
    fun successful_refresh_does_not_arm_the_backoff() = runBlocking {
        AuthGate.now = { 1_000_000L }
        AuthGate.install(FakeRefresher { "tok-new" })
        assertEquals("tok-new", AuthGate.refresh("github.com", "tok-old"))
        val failing = FakeRefresher { null }
        AuthGate.install(failing)
        assertNull(AuthGate.refresh("github.com", "tok-old"))
        assertEquals("上一次成功不该让这一次的失败被退避吞掉", 1, failing.seen.size)
    }

    // ───────────────────────── ⑤ 被换掉的旧令牌 ─────────────────────────

    @Test
    fun `被换掉的旧令牌记着账号_不相干的令牌查不到`() {
        SupersededTokens.note("tok-old", "acc-1")
        assertEquals("acc-1", SupersededTokens.accountIdOf("tok-old"))
        assertNull("仓库级凭据 / 已删账号的令牌不该被映射到任何账号", SupersededTokens.accountIdOf("tok-other"))
        SupersededTokens.note("", "acc-2")
        assertNull("空令牌不记", SupersededTokens.accountIdOf(""))
        SupersededTokens.clear()
        assertNull(SupersededTokens.accountIdOf("tok-old"))
    }

    /** 假的账号表 + 一次成功的续期响应。 */
    private class RenewIo(private val accounts: MutableMap<String, Account>) : AccountRenewal.IO {
        override fun account(accountId: String): Account? = accounts[accountId]

        override suspend fun request(host: String, refreshToken: String): String =
            """{"access_token":"tok-new","refresh_token":"rt-new","expires_in":28800}"""

        override fun save(accountId: String, session: String, expectedToken: String): Boolean {
            val old = accounts[accountId] ?: return false
            if (AccountStore.accessTokenOf(old.session) != expectedToken) return false
            accounts[accountId] = old.copy(session = session)
            return true
        }
    }

    @Test
    fun `续期成功后旧令牌被登记`() = runBlocking {
        val account = Account(
            id = "sf-z",
            login = "alice",
            host = "github.com",
            session = """{"host":"github.com","token":{"access_token":"tok-old","refresh_token":"rt-one"}}""",
            addedAt = 1L,
        )
        val io = RenewIo(mutableMapOf("sf-z" to account))
        assertEquals("tok-new", AccountRenewal.renewWith(io, "sf-z", "tok-old"))
        assertEquals("界面里 remember 住的旧令牌据此映射到账号", "sf-z", SupersededTokens.accountIdOf("tok-old"))
    }

    // ───────────────────────── ⑥ 源码钉子：带令牌的调用必须过闸门 ─────────────────────────

    @Test
    fun `RustBridge 里带令牌的 native 调用一个都不许绕过闸门`() {
        val text = File("src/main/java/com/branchbase/core/RustBridge.kt").readText()
        // 闸门的 lambda 一律长这样：去掉前缀后，native 调用里不该再出现裸的 token
        val stripped = text
            .replace("api(host, token) { t -> ", "")
            .replace("api(token = token) { t -> ", "")
        val nativeCall = Regex("""\bnative\w+\(""")
        val rawToken = Regex("""\bnative\w+\([^\n]*?(?<![:\w.])token\b""")
        val offenders = stripped.lineSequence()
            .filter { nativeCall.containsMatchIn(it) && !it.contains("external fun") }
            .filter { rawToken.containsMatchIn(it) }
            .toList()
        assertTrue("带令牌的 native 调用必须走 api() 闸门：$offenders", offenders.isEmpty())
        val gated = Regex("""\bapi\((host, token|token = token)\) \{ t -> """).findAll(text).count()
        assertTrue("闸门包装不应少于 60 处（实际 $gated）—— 是不是有调用被误删了", gated >= 60)
        assertTrue("getJsonWithMeta 走 AuthGate.call", text.contains("AuthGate.call("))

        // 闸门接进来之后，各包装的 try / runCatching 位于 withContext 之上：协程被取消时
        // withContext 抛的 CancellationException 会被它们吞掉，调用方被取消后还会继续往下跑。
        val lines = text.lines()
        val unguarded = lines.mapIndexedNotNull { i, line ->
            if (!line.contains("catch (e: Throwable) {")) return@mapIndexedNotNull null
            val next = lines.getOrNull(i + 1)
            if (next != null && next.contains("if (e is CancellationException) throw e")) null else "第 ${i + 1} 行"
        }
        assertTrue("catch 之后必须先放行 CancellationException：$unguarded", unguarded.isEmpty())
        val swallowing = lines.filter { it.contains(".getOrElse {") && !it.contains("CancellationException") }
        assertTrue("runCatching 的 getOrElse 同样要放行：$swallowing", swallowing.isEmpty())
    }

    // ───────────────────────── ⑦ 源码钉子：成功证据记在闸门 ─────────────────────────
    //
    // 以前只有 getJson / getJsonWithMeta 两个入口记证据，注释却写着「全 App 请求的必经之路」；
    // getMyRepos、searchRepositories、GraphQL、postJson 等几十个具名导出都不经过它们。

    @Test
    fun `成功证据由闸门包装统一记_不再散落在个别函数里`() {
        val text = File("src/main/java/com/branchbase/core/RustBridge.kt").readText()
        val atGate = Regex("""ApiEvidence\.noteSuccess\(host, t\)""").findAll(text).count()
        assertTrue("api() 与 getJsonWithMeta 都要记证据，记这次实际用的令牌（实际 $atGate 处）", atGate >= 2)
        val stray = text.lineSequence().filter { it.contains("ApiEvidence.noteSuccess(host, token)") }.toList()
        assertTrue("个别包装自己记证据会漏掉重试时用的新令牌：$stray", stray.isEmpty())
    }
}
