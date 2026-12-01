package com.branchbase.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凭据库与迁移的钉子（2.0.0 / versionCode 398）。
 *
 * AndroidKeyStore 在 JVM 单测里不存在，所以这里钉的是**纯逻辑**：
 * - 信封格式（IV + 密文 + Tag 的拼接 / 拆分，坏数据不崩）；
 * - 「密文优先、旧明文懒迁移、迁移失败保留明文」的读取策略；
 * - 旧明文槽位与旧代码写入口径逐字一致（键改名 = 静默丢凭据）；
 * - 备份规则是严格白名单；
 * - 运行时调用点不再绕过 [CredentialVault] 直接读写明文。
 *
 * 真正的 AES-GCM 加密 / 解密只能真机验证；它被隔离在 `CredentialVault` 的私有方法里，
 * 公开面（get/put/remove）在单测里以「没有 Android 环境」为前提不直接调用。
 */
class CredentialMigrationTest {

    private fun source(path: String) = File(path).readText()

    // ── 信封 ──────────────────────────────────────────────────────────

    @Test
    fun `信封往返保持 IV 与密文`() {
        val iv = ByteArray(12) { it.toByte() }
        val ciphertext = ByteArray(32) { (it + 100).toByte() }
        val encoded = encodeVaultEnvelope(iv, ciphertext)
        assertTrue("信封必须以 v1: 开头：$encoded", encoded.startsWith("v1:"))

        val (gotIv, gotCipher) = decodeVaultEnvelope(encoded)!!
        assertEquals(iv.toList(), gotIv.toList())
        assertEquals(ciphertext.toList(), gotCipher.toList())
    }

    @Test
    fun `坏信封一律返回 null 而不是抛异常`() {
        assertNull(decodeVaultEnvelope(""))
        assertNull(decodeVaultEnvelope("v2:AAAA"))
        assertNull(decodeVaultEnvelope("v1:不是 base64"))
        // 只有 IV、没有密文 / Tag
        assertNull(decodeVaultEnvelope("v1:AAAAAAAAAAAAAAAA"))
    }

    // ── 读取策略 ──────────────────────────────────────────────────────

    @Test
    fun `密文优先_旧明文不再参与`() {
        var legacyReads = 0
        val value = resolveVaultValue(
            vaultRead = { "from-vault" },
            legacyRead = { legacyReads++; "from-legacy" },
            migrate = { error("不该迁移") },
        )
        assertEquals("from-vault", value)
        assertEquals("有密文时不应再碰旧明文", 0, legacyReads)
    }

    @Test
    fun `没有密文时迁移一次并仍返回旧值`() {
        var vault: String? = null
        var legacy: String? = "token-xyz"
        val value = resolveVaultValue(
            vaultRead = { vault },
            legacyRead = { legacy },
            migrate = { v -> vault = v; legacy = null; true },
        )
        assertEquals("token-xyz", value)
        assertEquals("token-xyz", vault)
        assertNull("迁移成功后旧明文应被删", legacy)
    }

    @Test
    fun `迁移失败时保留旧明文并继续可用`() {
        var legacy: String? = "token-xyz"
        val value = resolveVaultValue(
            vaultRead = { null },
            legacyRead = { legacy },
            // 模拟 Keystore 写失败：既不写密文，也不删明文
            migrate = { false },
        )
        assertEquals("token-xyz", value)
        assertEquals("迁移失败不能丢凭据", "token-xyz", legacy)
    }

    @Test
    fun `密文损坏时回退旧明文`() {
        val value = resolveVaultValue(
            vaultRead = { throw IllegalStateException("AEADBadTag") },
            legacyRead = { "from-legacy" },
            migrate = { true },
        )
        assertEquals("from-legacy", value)
    }

    // ── 槽位与旧写入口径 ──────────────────────────────────────────────

    @Test
    fun `旧明文槽位与旧写入键逐字一致`() {
        // 这些字面量必须与 397 及更早版本的落盘键一致；改一个就是「移动后读不到」
        assertEquals(CredentialVault.LegacyRef("branchbase", "accounts"), CredentialVault.legacyRefFor(CredentialVault.ID_ACCOUNTS))
        assertEquals(CredentialVault.LegacyRef("branchbase", "session"), CredentialVault.legacyRefFor(CredentialVault.ID_SESSION))
        assertEquals(CredentialVault.LegacyRef("repo_credentials", "items"), CredentialVault.legacyRefFor(CredentialVault.ID_REPO_CREDENTIALS))
        assertEquals(CredentialVault.LegacyRef("branchbase", "translate.deepseek.key"), CredentialVault.legacyRefFor(CredentialVault.ID_TRANSLATE_KEY))
        assertEquals(CredentialVault.LegacyRef("branchbase", "git_proxy"), CredentialVault.legacyRefFor(CredentialVault.ID_GIT_PROXY))
        assertEquals(
            CredentialVault.LegacyRef("branchbase", "web_cookie:github.com"),
            CredentialVault.legacyRefFor("web_cookie:github.com"),
        )
        assertNull("未知槽位不应猜旧键", CredentialVault.legacyRefFor("whatever"))
    }

    @Test
    fun `槽位互不相同_避免 AAD 串槽`() {
        val ids = listOf(
            CredentialVault.ID_ACCOUNTS,
            CredentialVault.ID_SESSION,
            CredentialVault.ID_REPO_CREDENTIALS,
            CredentialVault.ID_TRANSLATE_KEY,
            CredentialVault.ID_GIT_PROXY,
        )
        assertEquals("槽位 id 必须唯一", ids.size, ids.toSet().size)
    }

    // ── 调用点不再绕过密文库 ──────────────────────────────────────────

    @Test
    fun `登录会话与账号表不再直接读写明文`() {
        val vm = source("src/main/java/com/branchbase/ui/auth/LoginViewModel.kt")
        // 401 起登录态的唯一真源是 SessionRepository（底层是账号表，走密文库）。
        // 旧单账号键已退役：LoginViewModel 既不能再读它（删号复活的来源），也不能再写它。
        assertTrue(vm.contains("SessionRepository.ensureLoaded("))
        assertTrue(vm.contains("SessionRepository.signOut("))
        assertFalse(
            "LoginViewModel 不得再读写已退役的单账号键（登录态只能来自 SessionRepository）",
            vm.lines().filterNot { isCommentOnly(it) }.any { it.contains("CredentialVault.ID_SESSION") },
        )
        assertFalse(
            "LoginViewModel 不得再直接 prefs.putString(KEY_SESSION)（会绕过密文库）",
            vm.contains("prefs.edit().putString(KEY_SESSION"),
        )

        val store = source("src/main/java/com/branchbase/core/AccountStore.kt")
        assertTrue(store.contains("CredentialVault.put(context, CredentialVault.ID_ACCOUNTS"))
        assertFalse(
            "AccountStore 不得再把账号 JSON 明文写进 branchbase",
            store.contains("putString(KEY_ACCOUNTS"),
        )
        // 旧单账号键只允许「迁移时读」与「删号/迁移后清」两个动作 —— 任何一次写入都会
        // 让它重新变成第二份真源（切号脑裂 / 删号复活的老路）
        assertFalse(
            "AccountStore 不得再往旧单账号键写会话（401 起它已退役）",
            store.contains("CredentialVault.put(context, CredentialVault.ID_SESSION"),
        )
    }

    /** 行是不是纯注释（`//` 或 KDoc 续行）；用来允许「注释里提到旧键名」。 */
    private fun isCommentOnly(line: String): Boolean {
        val t = line.trim()
        return t.isEmpty() || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
    }

    @Test
    fun `仓库凭据与网页_Cookie_不再明文落盘`() {
        val repo = source("src/main/java/com/branchbase/core/RepoCredentialStore.kt")
        assertTrue(repo.contains("CredentialVault.get(context, CredentialVault.ID_REPO_CREDENTIALS)"))
        assertTrue(repo.contains("CredentialVault.put(context, CredentialVault.ID_REPO_CREDENTIALS"))
        assertFalse("不得再直接写 repo_credentials prefs", repo.contains("getSharedPreferences(PREFS"))

        val web = source("src/main/java/com/branchbase/core/GithubWebSession.kt")
        assertTrue(web.contains("CredentialVault.get(context, KEY_COOKIE + host)"))
        assertTrue(web.contains("CredentialVault.put(context, KEY_COOKIE + host"))
    }

    @Test
    fun `代理密码与翻译_Key_走密文库`() {
        val keys = source("src/main/java/com/branchbase/ui/settings/SettingsKeys.kt")
        assertTrue(keys.contains("CredentialVault.get(context, CredentialVault.ID_GIT_PROXY)"))
        assertTrue(keys.contains("CredentialVault.put(context, CredentialVault.ID_GIT_PROXY"))
        assertFalse(
            "GitProxyScreen 不得再直接 putString 明文代理（含 user:pass）",
            source("src/main/java/com/branchbase/ui/settings/GitProxyScreen.kt")
                .contains("putString(SettingsKeys.GIT_PROXY"),
        )

        val app = source("src/main/java/com/branchbase/BranchbaseApp.kt")
        assertTrue("启动时必须给 :translate 注入密文库实现", app.contains("TranslateSettings.installSecretStore("))
        assertTrue(app.contains("CredentialVault.ID_TRANSLATE_KEY"))

        // :translate 侧的字面量必须与 vault 的旧键一致（跨模块无法引用 internal 常量）
        val translate = source("../translate/src/main/java/com/branchbase/translate/TranslateConfig.kt")
        assertTrue(translate.contains("translate.deepseek.key"))
        assertTrue(
            "CredentialVault 的旧键字面量必须与 :translate 一致",
            source("src/main/java/com/branchbase/core/CredentialVault.kt").contains("translate.deepseek.key"),
        )
    }

    // ── 备份白名单 ────────────────────────────────────────────────────

    @Test
    fun `备份规则只允许纯设置白名单`() {
        val manifest = source("src/main/AndroidManifest.xml")
        assertTrue("清单仍要引用两份规则", manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))
        assertTrue(manifest.contains("android:fullBackupContent=\"@xml/backup_rules\""))

        val backup = source("src/main/res/xml/backup_rules.xml")
        val extraction = source("src/main/res/xml/data_extraction_rules.xml")

        listOf(backup, extraction).forEach { xml ->
            assertTrue("必须包含 ui_settings.xml 白名单", xml.contains("path=\"ui_settings.xml\""))
            listOf("branchbase.xml", "repo_credentials.xml", "vault_secrets.xml", "app_webview", "databases")
                .forEach { forbidden ->
                    assertFalse("备份规则不得再包含 $forbidden", xml.contains("path=\"$forbidden\""))
                }
            assertTrue("不能整目录放行（domain 级 include）", xml.contains("domain=\"sharedpref\""))
        }
        assertTrue("API 31+ 的云备份也要收紧", extraction.contains("<cloud-backup>"))
        assertTrue("设备迁移同样只允许白名单", extraction.contains("<device-transfer>"))
    }
}
