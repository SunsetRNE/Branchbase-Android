package com.branchbase.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「换过令牌就作废旧结论」（[AccountStore.tokenChanged]）与「续期把新 token 装回会话」
 * （[AccountRenewal.swapToken]）的单测（1.1.6）。
 *
 * 防的是用户报的那句话：**「明确能够登录，但校验令牌异常」**。
 *
 * 结论（`Account.status`）是关于**某一枚 token** 的，不是关于这个账号的。而
 * [AccountStore.planUpsert] 原本刻意保留 `status` / `lastCheck`（理由：重置会让「刚查过」作废），
 * 那条理由只对同一枚令牌成立 —— 于是刚重新授权 / 刚续期拿到的新令牌，账号页仍然挂着上一枚
 * 死令牌的判决书「令牌已失效」；[AccountChecks.isStale] 又规定 5 分钟内不自动重查，
 * 用户以为登录没生效，就去反复重新登录。
 *
 * 这两条规则判错的代价都是**用户被误导**（一个让他白重登，一个让新令牌静默失效），
 * 所以抽成纯函数钉在这里。
 */
class AccountRenewalTest {

    // ───────────────────────── 夹具 ─────────────────────────

    /** 造一份会话 JSON（结构必须与 `sessionInfo()` 同构：`host` / `token.access_token` / `user.login`）。 */
    private fun sessionJson(
        access: String,
        refresh: String? = null,
        login: String = "XK-Pro",
    ): String {
        val token = JSONObject().put("access_token", access)
        if (refresh != null) token.put("refresh_token", refresh)
        return JSONObject()
            .put("host", "github.com")
            .put("token", token)
            .put("user", JSONObject().put("login", login).put("avatar_url", "https://avatars/x.png"))
            .toString()
    }

    private fun acc(
        session: String,
        status: AccountStatus = AccountStatus.INVALID,
        lastCheck: Long = 123L,
        login: String = "XK-Pro",
        auth: AuthKind = AuthKind.OAUTH,
    ) = Account(
        id = "a1",
        login = login,
        host = "github.com",
        auth = auth,
        session = session,
        addedAt = 1L,
        lastCheck = lastCheck,
        status = status,
    )

    // ────────────────── tokenChanged：结论的适用范围 ──────────────────

    @Test
    fun `换了一枚 access_token 算换过`() {
        assertTrue(AccountStore.tokenChanged(acc(sessionJson("tok-old")), sessionJson("tok-new")))
    }

    @Test
    fun `同一枚令牌只是补了 user 字段_不算换过_别把刚查过的结论丢掉`() {
        // 登录成功后 persistAccount 会往会话里补 user —— 那种变化与令牌是否有效无关
        val before = JSONObject().put("host", "github.com")
            .put("token", JSONObject().put("access_token", "tok-same"))
            .toString()
        assertFalse(AccountStore.tokenChanged(acc(before), sessionJson("tok-same")))
    }

    @Test
    fun `新会话解析不出 token_不算换过_别把旧结论丢了`() {
        // 写进来的会话本身有问题时，留着旧结论信息量更大（空 token 会被判成「令牌已失效」）
        assertFalse(AccountStore.tokenChanged(acc(sessionJson("tok-old")), "{}"))
        assertFalse(AccountStore.tokenChanged(acc(sessionJson("tok-old")), "不是 JSON"))
    }

    @Test
    fun `旧会话本来没有 token_新会话有_算换过`() {
        assertTrue(AccountStore.tokenChanged(acc("{}"), sessionJson("tok-new")))
    }

    // ────────────────── planUpsert：换令牌即作废结论 ──────────────────

    @Test
    fun `planUpsert 换过令牌就作废旧结论_并保留身份与登录方式`() {
        val plan = AccountStore.planUpsert(
            existing = listOf(acc(sessionJson("tok-old", refresh = "r-old"))),
            login = "XK-Pro",
            session = sessionJson("tok-new", refresh = "r-new"),
            host = "github.com",
            avatar = null,
            auth = AuthKind.OAUTH,
            now = 999L,
            makeCurrent = true,
            currentId = "a1",
        )!!
        assertFalse("同一账号应更新原记录，而不是新增一条", plan.added)
        assertEquals("结论是关于旧令牌的，换了令牌必须重新探", AccountStatus.UNKNOWN, plan.account.status)
        assertEquals("lastCheck 一并清零，否则 5 分钟内不会被重查", 0L, plan.account.lastCheck)
        assertEquals("a1", plan.account.id)
        assertEquals("tok-new", AccountStore.accessTokenOf(plan.account.session))
        assertEquals("r-new", AccountStore.refreshTokenOf(plan.account.session))
    }

    @Test
    fun `planUpsert 同一枚令牌只补字段_保留刚查过的结论`() {
        val before = JSONObject().put("host", "github.com")
            .put("token", JSONObject().put("access_token", "tok-same"))
            .toString()
        val plan = AccountStore.planUpsert(
            existing = listOf(acc(before)),
            login = "XK-Pro",
            session = sessionJson("tok-same"),
            host = "github.com",
            avatar = null,
            auth = AuthKind.OAUTH,
            now = 999L,
        )!!
        assertEquals("令牌没变就不该把「刚查过」作废", AccountStatus.INVALID, plan.account.status)
        assertEquals(123L, plan.account.lastCheck)
    }

    // ────────────────── planUpsert：过时的快照不写 ──────────────────
    //
    // 启动恢复写回的是「读表那一刻的快照」。它在路上时账号健康检查那条路可能刚好续期成功，
    // 快照再写回去就把新令牌连同新 refresh token 盖掉，而旧 refresh token 已被消费。

    @Test
    fun `planUpsert 快照基于的令牌与表里一致_照常更新`() {
        val plan = AccountStore.planUpsert(
            existing = listOf(acc(sessionJson("tok-old", refresh = "r-old"))),
            login = "XK-Pro",
            session = sessionJson("tok-old", refresh = "r-old"),
            host = "github.com",
            avatar = null,
            auth = AuthKind.OAUTH,
            now = 999L,
            baseToken = "tok-old",
        )!!
        assertFalse("基于的令牌没变，不算过时", plan.stale)
        assertFalse(plan.added)
    }

    @Test
    fun `planUpsert 快照基于的令牌已被并发续期换掉_整条不写`() {
        val stored = acc(sessionJson("tok-new", refresh = "r-new"), status = AccountStatus.OK)
        val plan = AccountStore.planUpsert(
            existing = listOf(stored),
            login = "XK-Pro",
            session = sessionJson("tok-old", refresh = "r-old"),
            host = "github.com",
            avatar = null,
            auth = AuthKind.OAUTH,
            now = 999L,
            makeCurrent = true,
            currentId = "a1",
            baseToken = "tok-old",
        )!!
        assertTrue("表里已是另一枚令牌：这份快照过时了", plan.stale)
        assertFalse("过时快照不得夺取当前账号", plan.makeCurrent)
        assertEquals("表里那条原样返回", stored, plan.account)
        assertEquals("新令牌必须留着", "tok-new", AccountStore.accessTokenOf(plan.accounts.single().session))
        assertEquals("新 refresh token 必须留着", "r-new", AccountStore.refreshTokenOf(plan.accounts.single().session))
    }

    @Test
    fun `planUpsert 快照对应的账号已被并发删除_不复活`() {
        assertNull(
            "表里没有这条记录了：快照不得把删掉的账号加回来",
            AccountStore.planUpsert(
                existing = emptyList(),
                login = "XK-Pro",
                session = sessionJson("tok-old"),
                host = "github.com",
                avatar = null,
                auth = AuthKind.OAUTH,
                now = 999L,
                baseToken = "tok-old",
            ),
        )
    }

    @Test
    fun `planUpsert 不带 baseToken 的权威写入_表里换了令牌也照写`() {
        // 登录 / 重新授权拿到的是全新的会话：它不受快照规则约束
        val plan = AccountStore.planUpsert(
            existing = listOf(acc(sessionJson("tok-old", refresh = "r-old"))),
            login = "XK-Pro",
            session = sessionJson("tok-login", refresh = "r-login"),
            host = "github.com",
            avatar = null,
            auth = AuthKind.OAUTH,
            now = 999L,
        )!!
        assertFalse(plan.stale)
        assertEquals("tok-login", AccountStore.accessTokenOf(plan.account.session))
    }

    // ────────────────── swapToken：续期响应装回会话 ──────────────────

    @Test
    fun `swapToken 保留 host 与 user_只换 token 段`() {
        val swapped = AccountRenewal.swapToken(
            sessionJson("tok-old", refresh = "r-old"),
            JSONObject().put("access_token", "tok-new").put("refresh_token", "r-new").put("expires_in", 28800).toString(),
        )!!
        val root = JSONObject(swapped)
        assertEquals("github.com", root.optNonNullString("host"))
        assertEquals("XK-Pro", root.optJSONObject("user")?.optNonNullString("login"))
        assertEquals("tok-new", AccountStore.accessTokenOf(swapped))
        assertEquals("refresh token 是一次性的，必须换成响应里那枚新的", "r-new", AccountStore.refreshTokenOf(swapped))
    }

    @Test
    fun `swapToken 响应里没有 access_token_返回 null_别把空令牌写进账号表`() {
        assertNull(AccountRenewal.swapToken(sessionJson("tok-old"), JSONObject().put("error", "bad_refresh_token").toString()))
    }

    @Test
    fun `swapToken 响应不是 JSON_返回 null`() {
        assertNull(AccountRenewal.swapToken(sessionJson("tok-old"), "<html>502</html>"))
    }

    @Test
    fun `swapToken 会话本身不是 JSON_也照样能装出一份会话`() {
        // 账号表里会话坏掉时，续期仍应产出一份可用的新会话（host 由调用方从账号记录里带）
        val swapped = AccountRenewal.swapToken("坏会话", JSONObject().put("access_token", "tok-new").toString())!!
        assertEquals("tok-new", AccountStore.accessTokenOf(swapped))
    }

    @Test
    fun `续期前后是两枚不同的令牌_指纹必须不同`() {
        assertNotEquals(AccountChecks.fingerprint("tok-old"), AccountChecks.fingerprint("tok-new"))
    }

    // ────────────────── 到期时刻：什么时候**主动**续期 ──────────────────
    //
    // 冷启动以前无条件续期：每次都消耗一枚一次性 refresh token，并把当前 access token 立刻作废。
    // 现在令牌段里记着绝对到期时刻 `expires_at`，没到期就不续。

    private val now = 1_700_000_000_000L

    /** 只给令牌段放指定字段的会话（`expires_at` 用 `JSONObject.NULL` 表示「不过期」）。 */
    private fun tokenSession(vararg tokenFields: Pair<String, Any?>): String = JSONObject()
        .put("host", "github.com")
        .put(
            "token",
            JSONObject().apply { tokenFields.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } },
        )
        .put("user", JSONObject().put("login", "XK-Pro"))
        .toString()

    @Test
    fun `没有 refresh token 一律不主动续期`() {
        val expired = tokenSession("access_token" to "tok", "expires_at" to now - 1)
        assertFalse(AccountRenewal.needsRenewal(expired, now))
    }

    @Test
    fun `到期时间未知的老会话_续一次把时间学回来`() {
        // 升级前的会话：令牌段里没有 expires_at 这个键
        val legacy = sessionJson("tok-old", refresh = "r-old")
        assertEquals(AccountStore.TokenExpiry.Unknown, AccountStore.tokenExpiryOf(legacy))
        assertTrue(AccountRenewal.needsRenewal(legacy, now))
    }

    @Test
    fun `签发时没有有效期的令牌_不主动续期`() {
        val never = tokenSession("access_token" to "tok", "refresh_token" to "r", "expires_at" to JSONObject.NULL)
        assertEquals(AccountStore.TokenExpiry.Never, AccountStore.tokenExpiryOf(never))
        assertFalse(AccountRenewal.needsRenewal(never, now))
    }

    @Test
    fun `离到期还远_不主动续期`() {
        val fresh = tokenSession("access_token" to "tok", "refresh_token" to "r", "expires_at" to now + 7 * 3_600_000L)
        assertFalse(AccountRenewal.needsRenewal(fresh, now))
    }

    @Test
    fun `进了临期窗口_主动续期`() {
        val due = tokenSession(
            "access_token" to "tok",
            "refresh_token" to "r",
            "expires_at" to now + AccountRenewal.SKEW_MS - 1,
        )
        assertTrue(AccountRenewal.needsRenewal(due, now))
    }

    @Test
    fun `已过期_主动续期`() {
        val expired = tokenSession("access_token" to "tok", "refresh_token" to "r", "expires_at" to now - 1)
        assertTrue(AccountRenewal.needsRenewal(expired, now))
    }

    @Test
    fun `stampExpiry 把 expires_in 折成签发时刻起的绝对时间`() {
        val issued = tokenSession("access_token" to "tok", "refresh_token" to "r", "expires_in" to 28800)
        val stamped = AccountRenewal.stampExpiry(issued, now)
        assertEquals(AccountStore.TokenExpiry.At(now + 28_800_000L), AccountStore.tokenExpiryOf(stamped))
        assertEquals("其余字段原样", "r", AccountStore.refreshTokenOf(stamped))
    }

    @Test
    fun `stampExpiry 没有 expires_in_记成不过期`() {
        val stamped = AccountRenewal.stampExpiry(sessionJson("tok-pat"), now)
        assertEquals(AccountStore.TokenExpiry.Never, AccountStore.tokenExpiryOf(stamped))
    }

    @Test
    fun `stampExpiry 已有 expires_at_原样返回`() {
        val already = tokenSession("access_token" to "tok", "expires_in" to 28800, "expires_at" to now + 1)
        assertEquals(already, AccountRenewal.stampExpiry(already, now))
    }

    @Test
    fun `swapToken 把续期响应的 expires_in 折成绝对时间`() {
        val swapped = AccountRenewal.swapToken(
            sessionJson("tok-old", refresh = "r-old"),
            """{"access_token":"tok-new","refresh_token":"r-new","expires_in":28800}""",
            now,
        )!!
        assertEquals(AccountStore.TokenExpiry.At(now + 28_800_000L), AccountStore.tokenExpiryOf(swapped))
    }

    @Test
    fun `swapToken 响应没有 expires_in_记成不过期`() {
        val swapped = AccountRenewal.swapToken(
            sessionJson("tok-old", refresh = "r-old"),
            """{"access_token":"tok-new","refresh_token":"r-new"}""",
            now,
        )!!
        assertEquals(AccountStore.TokenExpiry.Never, AccountStore.tokenExpiryOf(swapped))
    }
}
