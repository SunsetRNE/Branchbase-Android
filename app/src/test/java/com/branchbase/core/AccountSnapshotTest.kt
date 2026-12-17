package com.branchbase.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 668 的钉子：界面组合期不再同步解密账号表。
 *
 * 背景：设置页组合期 `AccountStore.current(context)` 每次都把账号表从密文库解一遍（KeyStore），
 * 返回首帧被拖到 100–199ms。改法是界面读「不含会话」的内存快照（`cachedCurrent`），没有快照时
 * 在 IO 线程补读。凭据库在 JVM 单测里跑不了（AndroidKeyStore），所以这里钉两件事：
 * 1. 纯函数 [AccountStore.stripSessions]：快照里不留 token / refresh token；
 * 2. 源码级：`accounts` / `save` 一定刷新快照、`cachedCurrent` 不碰凭据库；设置页不再同步读。
 */
class AccountSnapshotTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 只留代码行（去掉整行注释与 import）：注释里引用的旧写法会把源码级钉子打爆。 */
    private fun code(path: String): String = source(path).lines()
        .filterNot { line ->
            val t = line.trimStart()
            t.startsWith("import") || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        .joinToString("\n")

    private val store = code("src/main/java/com/branchbase/core/AccountStore.kt")
    private val settings = code("src/main/java/com/branchbase/ui/profile/SubPageScreens.kt")

    @Test
    fun `快照不含会话`() {
        val a = Account(
            id = "acc-a",
            login = "alice",
            auth = AuthKind.PAT,
            session = """{"token":{"access_token":"tok-a"}}""",
            addedAt = 1L,
        )
        val b = Account(
            id = "acc-b",
            login = "bob",
            session = """{"token":{"access_token":"tok-b","refresh_token":"ref-b"}}""",
            addedAt = 2L,
        )
        val stripped = AccountStore.stripSessions(listOf(a, b))
        assertEquals(listOf("acc-a", "acc-b"), stripped.map { it.id })
        assertEquals(listOf("alice", "bob"), stripped.map { it.login })
        assertEquals(AuthKind.PAT, stripped[0].auth)
        assertTrue("快照里不许留会话", stripped.all { it.session.isEmpty() })
        assertTrue("快照里的 token 必须是空的", stripped.all { it.token.isEmpty() })
        assertTrue("原表不许被改", a.session.isNotEmpty() && b.session.isNotEmpty())
    }

    @Test
    fun `读与写都刷新快照_cachedCurrent 不碰凭据库`() {
        val accountsBody = store
            .substringAfter("fun accounts(context: Context): List<Account> {")
            .substringBefore("\n    }")
        assertTrue("accounts() 每次读都要刷新快照", accountsBody.contains("snapshot = stripSessions(sorted)"))

        val saveBody = store
            .substringAfter("private fun save(context: Context, list: List<Account>) {")
            .substringBefore("\n    }")
        assertTrue(
            "save() 写成功才换快照",
            saveBody.contains("if (CredentialVault.put(") && saveBody.contains("snapshot = stripSessions(list)"),
        )

        val cachedBody = store
            .substringAfter("fun cachedCurrent(context: Context): Account? =")
            .substringBefore("\n")
        assertFalse(
            "cachedCurrent 不许读凭据库",
            cachedBody.contains("accounts(") || cachedBody.contains("CredentialVault.get"),
        )
        assertTrue("cachedCurrent 用与 current 同一条判据", cachedBody.contains("pickCurrent(it, currentId(context))"))
        assertTrue(
            "凭据库不可用时不许给快照",
            store.contains("if (CredentialVault.unavailable) null else snapshot"),
        )
    }

    @Test
    fun `设置页组合期不许同步读账号`() {
        assertFalse(
            "设置页不许再 remember { AccountStore.current(context) }",
            settings.contains("remember { AccountStore.current(context) }"),
        )
        assertTrue(
            "设置页从快照读",
            settings.contains("produceState<Account?>(AccountStore.cachedCurrent(context)"),
        )
        assertTrue(
            "没有快照时在 IO 线程补读",
            settings.contains("withContext(Dispatchers.IO) { AccountStore.current(context) }"),
        )
        assertTrue("patMode 可能晚一拍变真，条数的 remember 要带上它", settings.contains("remember(patMode) {"))
    }
}
