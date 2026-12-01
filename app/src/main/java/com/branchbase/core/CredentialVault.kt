package com.branchbase.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * 本机凭据库：AndroidKeyStore 里的 AES/GCM 密钥 + 独立 `vault_secrets.xml`。
 *
 * ## 为什么不是 `EncryptedSharedPreferences`
 *
 * `androidx.security:security-crypto` 已被官方标记弃用，且底层 Tink 在部分国产 ROM 的
 * 备份恢复 / 系统升级后容易抛 `AEADBadTagException`（拖垮主线程）。这里直接用原生
 * `AndroidKeyStore` 生成 256-bit AES-GCM 密钥，不引入额外依赖。
 *
 * ## 落盘格式
 *
 * ```text
 * v1:<Base64(12B IV || Ciphertext || 16B Tag)>
 * ```
 *
 * AAD（附加认证数据）= 槽位 id（`accounts` / `session` / `web_cookie:github.com` …）。
 * 计划里写的是 `{accountId}:{secretType}`；本实现的槽位 id 本身就已经是
 * 「账号 / 用途」的完整限定（`accounts` 内每条账号的 token 不会再被拆成更细的槽位），
 * 效果等价：把 A 槽位的密文挪到 B 槽位会因 AAD 不符而解密失败。
 *
 * ## 降级（**严禁冷启崩溃**）
 *
 * - KeyStore 不可用（部分定制 ROM / 恢复后密钥丢失）→ 读返回 null、写失败，界面按
 *   「没有凭据」处理（回到登录页）；本进程标记 [unavailable]，不再反复重试；
 * - 密文损坏 / `AEADBadTagException` / `KeyPermanentlyInvalidatedException` →
 *   清空凭据库并删除主密钥，本进程标记不可用（等价于「需要重新登录」）。
 *
 * ## 迁移
 *
 * 老版本把凭据明文写在 `branchbase` / `repo_credentials` 里。首次读某个槽位时：
 * 先读密文；没有则读旧明文，加密写入并**校验可解**，然后才删明文。任一步失败都保留明文
 * （读仍可用），不会丢数据；`branchbase.xml` 已不在备份白名单里，失败也不会进云备份。
 */
object CredentialVault {

    // ── 槽位 id（也是 AAD 与 vault_secrets 里的键） ──

    /** 多账号 JSON（`AccountStore` 的 `accounts`；内含所有 session/token）。 */
    const val ID_ACCOUNTS = "accounts"

    /**
     * **已退役**的单账号会话（旧 `session` 键）。
     *
     * 2.0.0 / 401 起登录态的唯一真源是账号表（`ID_ACCOUNTS` → `SessionRepository`）。
     * 这个槽位只剩两件事：
     * 1. 升级迁移源：`AccountStore.migrateIfNeeded` 在账号表还没建立时读它，迁完即删；
     * 2. 清理入口：删号 / 登出时显式清掉，防止它作为「第二份当前会话」把账号复活。
     *
     * **不要再往这里写** —— 写了就又有了两份真源（切号脑裂 / 删号复活的来源）。
     */
    const val ID_SESSION = "session"

    /** 仓库级凭据 JSON（`RepoCredentialStore` 的 `items`）。 */
    const val ID_REPO_CREDENTIALS = "repo_credentials:items"

    /** 沉浸式翻译的 API Key（`translate.deepseek.key`）。 */
    const val ID_TRANSLATE_KEY = "translate.deepseek.key"

    /** Git 代理地址（可能含 `user:pass@`）。 */
    const val ID_GIT_PROXY = "git_proxy"

    /** 网页会话 Cookie 的槽位前缀；完整 id 就是旧的 prefs 键（`web_cookie:<host>`）。 */
    const val WEB_COOKIE_PREFIX = "web_cookie:"

    private const val PREFS = "vault_secrets"
    private const val KEY_ALIAS = "branchbase_vault_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    private val lock = Any()

    /**
     * 本进程内凭据库是否不可用（KeyStore 异常 / 密文损坏 / 恢复后密钥丢失）。
     *
     * 只影响「凭据」：读不到就回到登录页；**不要**据此崩溃或清空用户数据。
     */
    @Volatile
    var unavailable: Boolean = false
        private set

    /**
     * 读一个槽位。密文优先；没有则尝试把旧明文迁移过来。
     *
     * @return null = 没有该凭据 / 凭据库不可用（调用方按「未登录」处理）
     */
    fun get(context: Context, id: String): String? = synchronized(lock) {
        if (unavailable) return null
        val key = secretKey() ?: return null
        val value = resolveVaultValue(
            vaultRead = { decryptOrNull(context, key, id) },
            legacyRead = {
                val ref = legacyRefFor(id) ?: return@resolveVaultValue null
                readLegacy(context, ref)
            },
            migrate = { legacy -> migrateLocked(context, key, id, legacy) },
        )
        // 解密失败时 handleCorrupt 已把整库标记为不可用：即使上一次镜像里有明文，也不再用。
        if (unavailable) null else value
    }

    /** 写一个槽位（空值等价于删除）。返回是否成功写入 / 删除。 */
    fun put(context: Context, id: String, value: String?): Boolean = synchronized(lock) {
        if (unavailable) return false
        if (value.isNullOrEmpty()) return removeLocked(context, id)
        val key = secretKey() ?: return false
        return runCatching { migrateLocked(context, key, id, value) }.isSuccess
    }

    /** 删除一个槽位（密文与旧明文一起删）。 */
    fun remove(context: Context, id: String): Boolean = synchronized(lock) {
        removeLocked(context, id)
    }

    /** 清空整个凭据库（登出全部账号 / 用户主动「清除登录」时用）。 */
    fun clear(context: Context) {
        synchronized(lock) {
            vaultPrefs(context).edit().clear().commit()
            val plain = branchbasePrefs(context)
            plain.all.keys
                .filter { it == ID_ACCOUNTS || it == ID_SESSION || it == ID_TRANSLATE_KEY || it == ID_GIT_PROXY || it.startsWith(WEB_COOKIE_PREFIX) }
                .forEach { plain.edit().remove(it).apply() }
            legacyRefFor(ID_REPO_CREDENTIALS)?.let { removeLegacy(context, it) }
        }
    }

    /**
     * 后台预热：把已知槽位与所有旧 Cookie 迁进密文库。
     *
     * 读路径本身是懒迁移的；这里只是让启动后第一屏之前把旧数据搬完，避免用户第一次
     * 打开账号页/翻译页时在主线程做一次 KeyStore 加解密。
     */
    fun warmUp(context: Context) {
        if (unavailable) return
        val ids = buildList {
            add(ID_ACCOUNTS)
            add(ID_SESSION)
            add(ID_REPO_CREDENTIALS)
            add(ID_TRANSLATE_KEY)
            add(ID_GIT_PROXY)
            branchbasePrefs(context).all.keys
                .filter { it.startsWith(WEB_COOKIE_PREFIX) }
                .forEach { add(it) }
        }
        ids.forEach { runCatching { get(context, it) } }
    }

    // ───────────────────────── AndroidKeyStore ─────────────────────────

    private fun secretKey(): SecretKey? {
        if (unavailable) return null
        return try {
            val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
                ?: generateKey()
        } catch (t: Throwable) {
            markUnavailable("AndroidKeyStore 不可用（${t.javaClass.simpleName}）")
            null
        }
    }

    private fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                // GCM 必须随机 IV；AndroidKeyStore 会替我们生成
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(key: SecretKey, id: String, plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(id.toByteArray(Charsets.UTF_8))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return encodeVaultEnvelope(cipher.iv, ciphertext)
    }

    private fun decrypt(key: SecretKey, id: String, value: String): String {
        val (iv, ciphertext) = decodeVaultEnvelope(value)
            ?: throw GeneralSecurityException("凭据信封格式不认识")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(id.toByteArray(Charsets.UTF_8))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun decryptOrNull(context: Context, key: SecretKey, id: String): String? {
        val stored = vaultPrefs(context).getString(id, null) ?: return null
        return try {
            decrypt(key, id, stored)
        } catch (t: Throwable) {
            if (t is AEADBadTagException || t is KeyPermanentlyInvalidatedException ||
                t is GeneralSecurityException || t is IllegalArgumentException
            ) {
                // 恢复后密钥丢失 / 密文被改：清库并让本进程回到「需要重新登录」，
                // 绝不能把异常抛到启动路径上。
                resetCorruptedVault(context, t)
                null
            } else {
                throw t
            }
        }
    }

    private fun migrateLocked(context: Context, key: SecretKey, id: String, plaintext: String): Boolean {
        val encrypted = encrypt(key, id, plaintext)
        // commit()：必须确保密文落盘后才能删明文，否则崩溃会同时丢两边
        if (!vaultPrefs(context).edit().putString(id, encrypted).commit()) return false
        // 写后校验：解密得回原文才删明文（防止「加密成功但布局写坏」）
        if (runCatching { decrypt(key, id, encrypted) }.getOrNull() != plaintext) {
            // 校验失败的密文不能留着，否则下次读取会被当成「密文损坏」清空整库
            vaultPrefs(context).edit().remove(id).commit()
            return false
        }
        legacyRefFor(id)?.let { removeLegacy(context, it) }
        return true
    }

    private fun removeLocked(context: Context, id: String): Boolean {
        val removed = vaultPrefs(context).edit().remove(id).commit()
        legacyRefFor(id)?.let { removeLegacy(context, it) }
        return removed
    }

    private fun resetCorruptedVault(context: Context, cause: Throwable) {
        unavailable = true
        runCatching {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(KEY_ALIAS)
        }
        vaultPrefs(context).edit().clear().commit()
        // 只记异常类型，不记密文 / 明文
        Logger.error(
            LogCategory.LOCAL_TASK,
            "凭据库",
            "解密失败（${cause.javaClass.simpleName}）：已清空凭据库并删除主密钥，需要重新登录",
        )
    }

    private fun markUnavailable(reason: String) {
        unavailable = true
        Logger.error(LogCategory.LOCAL_TASK, "凭据库", "$reason：本次会话按「需要重新登录」处理")
    }

    // ───────────────────────── 旧明文迁移 ─────────────────────────

    /**
     * 旧明文的来源文件与键。
     *
     * `repo_credentials` 是独立 prefs 文件；其余都在 `branchbase`。键名必须与旧代码逐字一致，
     * 否则迁移会「以为没有旧数据」—— 这是本单最容易被改坏的一处，钉子见
     * `CredentialMigrationTest` 的 `legacy_refs_match_old_writers`。
     */
    internal data class LegacyRef(val prefs: String, val key: String)

    internal fun legacyRefFor(id: String): LegacyRef? = when {
        id == ID_ACCOUNTS -> LegacyRef("branchbase", "accounts")
        id == ID_SESSION -> LegacyRef("branchbase", "session")
        id == ID_REPO_CREDENTIALS -> LegacyRef("repo_credentials", "items")
        id == ID_TRANSLATE_KEY -> LegacyRef("branchbase", "translate.deepseek.key")
        id == ID_GIT_PROXY -> LegacyRef("branchbase", "git_proxy")
        id.startsWith(WEB_COOKIE_PREFIX) -> LegacyRef("branchbase", id)
        else -> null
    }

    private fun readLegacy(context: Context, ref: LegacyRef): String? =
        context.applicationContext
            .getSharedPreferences(ref.prefs, Context.MODE_PRIVATE)
            .getString(ref.key, null)

    private fun removeLegacy(context: Context, ref: LegacyRef) {
        context.applicationContext
            .getSharedPreferences(ref.prefs, Context.MODE_PRIVATE)
            .edit().remove(ref.key).commit()
    }

    private fun vaultPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun branchbasePrefs(context: Context) =
        context.applicationContext.getSharedPreferences("branchbase", Context.MODE_PRIVATE)
}

/**
 * 凭据读取策略（纯函数，可 JVM 单测）：密文优先，没有则读旧明文并尝试迁移。
 *
 * 迁移失败不丢数据：返回旧明文，明文仍留在原处（[CredentialVault] 只在写后校验通过时删）。
 */
internal fun resolveVaultValue(
    vaultRead: () -> String?,
    legacyRead: () -> String?,
    migrate: (String) -> Boolean,
): String? {
    runCatching { vaultRead() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
    val legacy = runCatching { legacyRead() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null
    runCatching { migrate(legacy) }
    return legacy
}

// ── 信封格式（纯函数，JVM 可测） ──

internal const val VAULT_ENVELOPE_PREFIX = "v1:"
private const val VAULT_GCM_IV_BYTES = 12

@OptIn(ExperimentalEncodingApi::class)
internal fun encodeVaultEnvelope(iv: ByteArray, ciphertext: ByteArray): String =
    VAULT_ENVELOPE_PREFIX + Base64.Default.encode(iv + ciphertext)

/** 拆信封：返回 (IV, 密文+Tag)；前缀不对 / Base64 坏 / 长度不足一律 null。 */
@OptIn(ExperimentalEncodingApi::class)
internal fun decodeVaultEnvelope(value: String): Pair<ByteArray, ByteArray>? {
    if (!value.startsWith(VAULT_ENVELOPE_PREFIX)) return null
    val bytes = runCatching {
        Base64.Default.decode(value.removePrefix(VAULT_ENVELOPE_PREFIX))
    }.getOrNull() ?: return null
    if (bytes.size <= VAULT_GCM_IV_BYTES) return null
    return bytes.copyOfRange(0, VAULT_GCM_IV_BYTES) to
        bytes.copyOfRange(VAULT_GCM_IV_BYTES, bytes.size)
}
