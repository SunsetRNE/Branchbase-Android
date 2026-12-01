package com.branchbase.core

import com.branchbase.cache.MemoryCache
import com.branchbase.cache.PageCache
import com.branchbase.cache.SearchCacheManager
import com.branchbase.cache.FakeSearchCacheDao
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多账号「单一真源」的钉子（2.0.0 / 401）。
 *
 * ## 401 之前的三处脑裂
 *
 * 1. **登录态有两份**：`CredentialVault.ID_SESSION`（旧单账号键）与账号表。切号写旧键、
 *    启动读旧键，而其它地方（续期、账号检查、下载鉴权）读账号表 —— 两边一旦不同步，
 *    界面显示的账号与真正拿去请求的 token 就不是同一个；
 * 2. **删号会复活**：`remove()` 只删账号表，旧键还留着那枚会话；下次冷启动
 *    `LoginViewModel` 从旧键恢复 → 又把账号加回去（真机现象：「删了，重启自己回来了」）；
 * 3. **缓存没有账号维度**：`detail:pull:o/r#1` 这类 key 在两个账号间共用，
 *    切号后可能先看到上一个账号的私有仓库数据。
 *
 * 这三条全部收敛到 [SessionRepository]：账号表是持久化真源，[SessionRepository.active]
 * 是它在进程内的唯一投影。**纯逻辑**（选哪个账号、删了之后是谁）用 [AccountStore.pickCurrent]
 * 与 [activeSessionOf] 钉住；缓存隔离用两个不同 scope 的 [SearchCacheManager] 钉住；
 * 再加一条源码扫描，防止有人再把旧单账号键写成第二份真源。
 */
class MultiAccountSessionTest {

    // ───────────────────────── 夹具 ─────────────────────────

    private fun account(
        id: String,
        login: String,
        session: String = """{"token":{"access_token":"tok-$id"},"user":{"login":"$login"}}""",
    ) = Account(id = id, login = login, host = "github.com", session = session, addedAt = 1L)

    private val a = account("acc-a", "alice")
    private val b = account("acc-b", "bob")
    private val c = account("acc-c", "carol")

    // ───────────────────────── 选哪个账号 ─────────────────────────

    @Test
    fun `一个账号都没有时没有活动会话`() {
        assertNull(AccountStore.pickCurrent(emptyList(), null))
        assertNull(AccountStore.pickCurrent(emptyList(), "acc-a"))
        assertNull(activeSessionOf(emptyList(), null))
    }

    @Test
    fun `currentId 命中时就是那个账号`() {
        assertEquals("acc-b", AccountStore.pickCurrent(listOf(a, b, c), "acc-b")?.id)
        assertEquals("bob", activeSessionOf(listOf(a, b, c), "acc-b")?.login)
    }

    /** 老数据 / 首次升级时 `current_account` 还没写过：回落到第一条（与历史行为一致）。 */
    @Test
    fun `currentId 缺失时回落到第一条`() {
        assertEquals("acc-a", AccountStore.pickCurrent(listOf(a, b), null)?.id)
    }

    /**
     * 空串 = 用户**显式登出**：账号还在表里，但不再被当成登录态。
     *
     * 这条与上一条必须分开：否则登出后重启，`pickCurrent` 会把第一条账号又选回来 ——
     * 和「删号复活」是同一类错。
     */
    @Test
    fun `显式登出后没有活动会话但账号都还在`() {
        assertNull(AccountStore.pickCurrent(listOf(a, b), ""))
        assertNull(activeSessionOf(listOf(a, b), ""))
    }

    @Test
    fun `currentId 指向已删除的账号时回落到第一条_且绝不返回被删的那个`() {
        val remaining = listOf(a, b)
        assertEquals("acc-a", AccountStore.pickCurrent(remaining, "acc-c")?.id)
        val session = activeSessionOf(remaining, "acc-c")
        assertEquals("acc-a", session?.accountId)
        assertFalse("被删的账号不得复活", session?.accountId == "acc-c")
    }

    // ───────────────────────── 切号 / 删号 ─────────────────────────

    @Test
    fun `切号后活动会话跟着当前 id 走`() {
        val accounts = listOf(a, b)
        assertEquals("acc-a", activeSessionOf(accounts, "acc-a")?.accountId)
        assertEquals("acc-b", activeSessionOf(accounts, "acc-b")?.accountId)
    }

    /**
     * 删掉**当前账号**且还有别的账号：落到第一条（与 `AccountStore.remove` 的写回一致）。
     *
     * 注意 `remove` 里写回的是 `all.firstOrNull()?.id`，所以这里用「剩余列表 + 被删 id」
     * 就能表达完整语义：被删 id 不在列表里 → `pickCurrent` 不会被它命中。
     */
    @Test
    fun `删掉当前账号后落到剩下的第一条`() {
        val remaining = listOf(b, c)
        assertEquals("acc-b", activeSessionOf(remaining, "acc-a")?.accountId)
    }

    @Test
    fun `删掉最后一个账号后没有活动会话`() {
        assertNull(activeSessionOf(emptyList(), ""))
    }

    // ───────────────────────── 缓存按账号隔离 ─────────────────────────

    /**
     * 同一个原始 key，在两个账号的命名空间下互不可见。
     *
     * 401 之前这里会是同一个 key —— 「切号后先看到上一个账号的私有 PR」就是它。
     */
    @Test
    fun cache_namespaces_are_isolated() = runBlocking {
        val dao = FakeSearchCacheDao()
        val key = PageCache.pullKey("owner", "repo", 7L)
        val alice = SearchCacheManager(dao, MemoryCache(), scope = { "acc-a" })
        val bob = SearchCacheManager(dao, MemoryCache(), scope = { "acc-b" })

        alice.put(key, PageCache.TYPE_DETAIL, """{"title":"alice-secret"}""")
        assertEquals("""{"title":"alice-secret"}""", alice.get(key, PageCache.TYPE_DETAIL))
        assertNull("另一个账号绝不能读到同一个 key", bob.get(key, PageCache.TYPE_DETAIL))
        assertNull(bob.getStale(key, PageCache.TYPE_DETAIL))

        // 落库的 key 确实带了前缀（而不是「都写进同一个 key、只是内存层碰巧隔开」）
        assertTrue(dao.rows.keys.any { it == "acc-a:$key" })
        assertFalse("不得写不带命名空间的 key", dao.rows.containsKey(key))
    }

    @Test
    fun cache_scope_empty_falls_back_to_raw_key() = runBlocking {
        // `scope = { "" }` 是单测/迁移期的口径（不加前缀），不能悄悄变成 "guest:..."
        val dao = FakeSearchCacheDao()
        val mgr = SearchCacheManager(dao, MemoryCache(), scope = { "" })
        mgr.put("k", PageCache.TYPE_DETAIL, "v")
        assertTrue(dao.rows.containsKey("k"))
    }

    @Test
    fun cache_scope_reports_guest_when_signed_out() {
        // 未加载时 active 为 null（本进程没有登录过）——命名空间必须是显式的 guest，
        // 而不是空串（空串 = 不加前缀，会把游客数据与账号数据混在同一片 key 空间）
        assertEquals(SessionRepository.GUEST_SCOPE, SessionRepository.cacheScope())
    }

    // ───────────────────────── 唯一性（源码扫描） ─────────────────────────

    /**
     * 旧单账号键只能出现在三个地方：`AccountStore`（迁移读 + 删号/迁移后清）、
     * `SessionRepository.signOut`（登出清）、`CredentialVault`（槽位定义本身）。
     *
     * 任何一处**写入**都会让它重新变成第二份「当前会话」—— 那就是切号脑裂与删号复活的老路。
     */
    @Test
    fun `旧单账号键不得被任何地方重新写入`() {
        val roots = listOf("src/main/java")
        val offenders = mutableListOf<String>()
        for (root in roots) {
            File(root).walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { f ->
                    f.readLines().forEachIndexed { i, line ->
                        val t = line.trim()
                        val isComment = t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
                        if (!isComment && t.contains("CredentialVault.put(") && t.contains("ID_SESSION")) {
                            offenders += "${f.path}:${i + 1}: $t"
                        }
                    }
                }
        }
        assertTrue("旧单账号键（ID_SESSION）已被 SessionRepository 取代，不得再写：\n${offenders.joinToString("\n")}", offenders.isEmpty())
    }

    /** 登录态的唯一发布点：`SessionRepository`（避免又长出一份「各自持有一份快照」的副本）。 */
    @Test
    fun `LoginViewModel_不再自己持有一份会话真源`() {
        val vm = File("src/main/java/com/branchbase/ui/auth/LoginViewModel.kt").readText()
        assertTrue("登录态必须从 SessionRepository 读", vm.contains("SessionRepository.ensureLoaded("))
        assertTrue("切号/续期后的会话由 SessionRepository 推送", vm.contains("SessionRepository.active.collect"))
        assertFalse("不得再定义第二份续期实现", vm.contains("private fun refreshSession("))
        assertFalse("不得再直接调用 RustBridge.refreshToken（续期只能走 AccountRenewal 单飞）",
            vm.contains("RustBridge.refreshToken("))
    }

    /** 账号表里没有任何 `syncLegacySession` 残留（那是一份会自我复活的镜像）。 */
    @Test
    fun `AccountStore_不再维护旧单账号键镜像`() {
        val store = File("src/main/java/com/branchbase/core/AccountStore.kt").readText()
        assertFalse(store.contains("fun syncLegacySession"))
        assertTrue("删号必须清掉旧键", store.contains("CredentialVault.remove(context, CredentialVault.ID_SESSION)"))
    }
}
