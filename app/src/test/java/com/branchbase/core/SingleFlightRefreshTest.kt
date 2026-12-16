package com.branchbase.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「按账号单飞续签」的钉子（2.0.0 / 401）。
 *
 * ## 防的是什么
 *
 * GitHub 的 refresh token 是**一次性**的。401 之前有两处会续期：
 * `LoginViewModel` 启动时续一次、`AccountChecks` 在 401 后再续一次（首页取数与账号检查
 * 经常同时发生）。两边各拿一份会话快照，于是同一枚 refresh token 会被 POST 两次：
 * 先到的成功、后到的失败；失败方**后写**账号表，把旧会话（含已作废的 refresh token）
 * 又写回去。下一次冷启动就再也续不出来，只能重新登录。
 *
 * ## 单飞的正确形状（本文件钉住的三条）
 *
 * 1. 同一账号并发 N 次 → **只发一个请求**，所有调用方拿到同一枚新令牌；
 * 2. 调用方的快照已经过期（别人刚续完）→ **零请求**直接返回新令牌
 *    （「少打一次」不只是省流量：多打一次就多消耗一枚一次性 refresh token）；
 * 3. 不同账号各有各的锁 → 互不阻塞，各自一个请求。
 *
 * 用 [AccountRenewal.IO] 的假实现驱动，不碰 Android / Rust / KeyStore —— 本机跑不了那些。
 * ⚠️ 用 `runBlocking` 的用例一律 ASCII 方法名（中文名 + lambda 在本机会写出含中文的
 * class 文件，见 `SearchCacheManagerTest` 文件头的说明）。
 */
class SingleFlightRefreshTest {

    private fun session(access: String, refresh: String?, login: String = "alice") =
        JSONObject()
            .put("host", "github.com")
            .put(
                "token",
                JSONObject().put("access_token", access).also { if (refresh != null) it.put("refresh_token", refresh) },
            )
            .put("user", JSONObject().put("login", login))
            .toString()

    private fun account(id: String, access: String, refresh: String?, login: String = "alice") = Account(
        id = id,
        login = login,
        host = "github.com",
        session = session(access, refresh, login),
        addedAt = 1L,
    )

    /** 假的外部世界：账号表 + 一次可观察的「POST /login/oauth/access_token」。 */
    private class FakeIo(
        private val accounts: MutableMap<String, Account>,
        private val delayMs: Long = 40,
        private val response: (host: String, refresh: String) -> String = { _, _ ->
            """{"access_token":"tok-new","refresh_token":"rt-new","expires_in":28800}"""
        },
    ) : AccountRenewal.IO {
        // 并发用例会从多个线程同时写这里 —— 普通 MutableList 的 add 会互相覆盖
        //（本文件第一次跑就因此在「两个账号」那条上少记了一次请求）
        val requests: MutableList<Pair<String, String>> =
            java.util.Collections.synchronizedList(mutableListOf())
        val saves = java.util.concurrent.atomic.AtomicInteger(0)

        override fun account(accountId: String): Account? = accounts[accountId]

        override suspend fun request(host: String, refreshToken: String): String {
            requests += host to refreshToken
            delay(delayMs) // 让并发的调用方都进入「排队」，否则测不出单飞
            return response(host, refreshToken)
        }

        override fun save(accountId: String, session: String, expectedToken: String): Boolean {
            val old = accounts[accountId] ?: return false
            // 比较后写入：表里已经不是这次续期所基于的那枚令牌（并发重新登录）就不写
            if (AccountStore.accessTokenOf(old.session) != expectedToken) return false
            saves.incrementAndGet()
            accounts[accountId] = old.copy(session = session)
            return true
        }
    }

    // ───────────────────────── ① 同一账号并发只发一个请求 ─────────────────────────

    @Test
    fun concurrent_refresh_of_one_account_makes_exactly_one_request() = runBlocking {
        val io = FakeIo(mutableMapOf("sf-a" to account("sf-a", "tok-old", "rt-one")))
        val stale = "tok-old"
        val results = coroutineScope {
            (1..4)
                .map { async(Dispatchers.Default) { AccountRenewal.renewWith(io, "sf-a", stale) } }
                .awaitAll()
        }
        assertEquals("4 个并发调用只应发 1 个请求（refresh token 一次性）", 1, io.requests.size)
        assertEquals("所有调用方都应拿到同一枚新令牌", setOf("tok-new"), results.toSet())
        assertEquals("只写回一次", 1, io.saves.get())
        // 写回的会话里必须是**新的** refresh token（旧的那枚已经作废）
        assertEquals("rt-new", AccountStore.refreshTokenOf(io.account("sf-a")!!.session))
    }

    // ───────────────────────── ② 快照过期：零请求 ─────────────────────────

    @Test
    fun stale_snapshot_returns_store_token_without_any_request() = runBlocking {
        // 账号表里已经是别人续过的新令牌，调用方手里还是旧的
        val io = FakeIo(mutableMapOf("sf-b" to account("sf-b", "tok-new", "rt-new")))
        val result = AccountRenewal.renewWith(io, "sf-b", "tok-old")
        assertEquals("tok-new", result)
        assertEquals("令牌已被换新时不得再消耗一次 refresh token", 0, io.requests.size)
        assertEquals(0, io.saves.get())
    }

    @Test
    fun same_token_still_triggers_one_real_refresh() = runBlocking {
        val io = FakeIo(mutableMapOf("sf-c" to account("sf-c", "tok-old", "rt-one")))
        assertEquals("tok-new", AccountRenewal.renewWith(io, "sf-c", "tok-old"))
        assertEquals(1, io.requests.size)
    }

    // ───────────────────────── ③ 不同账号互不阻塞 ─────────────────────────

    @Test
    fun different_accounts_refresh_independently() = runBlocking {
        val io = FakeIo(
            mutableMapOf(
                "sf-d1" to account("sf-d1", "tok-old-1", "rt-1", login = "alice"),
                "sf-d2" to account("sf-d2", "tok-old-2", "rt-2", login = "bob"),
            ),
        )
        coroutineScope {
            listOf(
                async(Dispatchers.Default) { AccountRenewal.renewWith(io, "sf-d1", "tok-old-1") },
                async(Dispatchers.Default) { AccountRenewal.renewWith(io, "sf-d2", "tok-old-2") },
            ).awaitAll()
        }
        assertEquals("两个账号各自续一次，不应互相吞掉", 2, io.requests.size)
        assertEquals(setOf("rt-1", "rt-2"), io.requests.map { it.second }.toSet())
    }

    // ───────────────────────── 失败 / 不可续的路径 ─────────────────────────

    @Test
    fun network_failure_keeps_old_session() = runBlocking {
        val io = FakeIo(
            mutableMapOf("sf-e" to account("sf-e", "tok-old", "rt-one")),
            response = { _, _ -> "ERROR:AUTH_REFRESH_FAILED:bad_refresh_token" },
        )
        assertNull("续期失败返回 null（调用方照原结论走）", AccountRenewal.renewWith(io, "sf-e", "tok-old"))
        assertEquals(1, io.requests.size)
        assertEquals("失败不得写回会话", 0, io.saves.get())
    }

    @Test
    fun pat_without_refresh_token_skips_the_network() = runBlocking {
        val io = FakeIo(mutableMapOf("sf-f" to account("sf-f", "tok-pat", null)))
        assertNull(AccountRenewal.renewWith(io, "sf-f", "tok-pat"))
        assertTrue("PAT 没有 refresh token，一次请求都不该发", io.requests.isEmpty())
    }

    @Test
    fun unknown_account_returns_null() = runBlocking {
        val io = FakeIo(mutableMapOf())
        assertNull(AccountRenewal.renewWith(io, "sf-missing", "tok-old"))
        assertTrue(io.requests.isEmpty())
    }

    // ───────────────────────── ④ 写回是「比较后写入」 ─────────────────────────
    //
    // 单飞只管得住「续期与续期」之间的并发。续期在途时用户**重新登录**同一个账号是另一回事：
    // 登录写进去的是一条全新的令牌链，续期结果（来自旧链）再写回去就把它盖掉了。

    @Test
    fun relogin_during_refresh_wins_and_refresh_result_is_not_written_back() = runBlocking {
        val accounts = mutableMapOf("sf-g" to account("sf-g", "tok-old", "rt-one"))
        val io = FakeIo(
            accounts,
            // 续期请求在途时用户重新登录了同一个账号：表里换成了登录拿到的那份会话
            response = { _, _ ->
                accounts["sf-g"] = account("sf-g", "tok-login", "rt-login")
                """{"access_token":"tok-new","refresh_token":"rt-new","expires_in":28800}"""
            },
        )
        val result = AccountRenewal.renewWith(io, "sf-g", "tok-old")
        assertEquals("以表里（重新登录）那枚为准", "tok-login", result)
        assertEquals("续期结果不得盖掉刚登录的会话", 0, io.saves.get())
        assertEquals("tok-login", AccountStore.accessTokenOf(io.account("sf-g")!!.session))
        assertEquals("rt-login", AccountStore.refreshTokenOf(io.account("sf-g")!!.session))
    }

    @Test
    fun account_removed_during_refresh_returns_null() = runBlocking {
        val accounts = mutableMapOf("sf-h" to account("sf-h", "tok-old", "rt-one"))
        val io = FakeIo(
            accounts,
            response = { _, _ ->
                accounts.remove("sf-h")
                """{"access_token":"tok-new","refresh_token":"rt-new","expires_in":28800}"""
            },
        )
        assertNull("账号已被删：续期结果无处可写", AccountRenewal.renewWith(io, "sf-h", "tok-old"))
        assertEquals(0, io.saves.get())
        assertTrue("不得把删掉的账号写回来", accounts.isEmpty())
    }

    /** 续期响应带 `expires_in` → 写回的会话里必须带着**绝对**到期时刻（冷启动据此决定要不要再续）。 */
    @Test
    fun renewed_session_records_absolute_expiry() = runBlocking {
        val io = FakeIo(mutableMapOf("sf-i" to account("sf-i", "tok-old", "rt-one")))
        val before = System.currentTimeMillis()
        assertEquals("tok-new", AccountRenewal.renewWith(io, "sf-i", "tok-old"))
        val expiry = AccountStore.tokenExpiryOf(io.account("sf-i")!!.session)
        val eightHours = 28_800_000L
        assertTrue(
            "应为「8 小时后到期」，实际：$expiry",
            expiry is AccountStore.TokenExpiry.At &&
                expiry.atMs in (before + eightHours)..(System.currentTimeMillis() + eightHours),
        )
    }

    /** 续期替换的只有 `token` 段：`user` / `host` 必须原样保留。 */
    @Test
    fun refresh_keeps_user_and_host() {
        val merged = AccountRenewal.swapToken(
            session("tok-old", "rt-old", login = "alice"),
            """{"access_token":"tok-new","refresh_token":"rt-new"}""",
        )
        val root = JSONObject(merged!!)
        assertEquals("github.com", root.optNonNullString("host"))
        assertEquals("alice", root.getJSONObject("user").optNonNullString("login"))
        assertEquals("rt-new", root.getJSONObject("token").optNonNullString("refresh_token"))
    }
}
