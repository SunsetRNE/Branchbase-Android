package com.branchbase.core

/**
 * `nativeGitInitSsl` 的三种结果（Rust `CertStoreState` 的 Kotlin 半边）。
 *
 * ## 为什么不是 Boolean
 *
 * Android 上 vendored OpenSSL 被 `openssl-src` 强制 `no-stdio` 编译，
 * `GIT_OPT_SET_SSL_CERT_LOCATIONS` **必然**失败（根因与真机证据见
 * `docs/specs/git-tls-ca-NOTES.md` §3 / §10）；而真正生效的信任是 Rust 侧 `check_cert`
 * 用内存里的内置 bundle 自验链。把这件事折成 `false` 会让启动日志既说谎又埋掉真失败。
 *
 * ## 状态串契约（`core/src/bridge/jni.rs` 的 `nativeGitInitSsl`）
 *
 * | 原生返回 | 含义 |
 * |---|---|
 * | `""` | CA 已装进 OpenSSL store（host / 桌面平台；旧 `.so` 的成功形状也是空串） |
 * | `"callback-only:<libgit2 原文>"` | store 装不上（Android `no-stdio`），信任走证书回调；**不是失败** |
 * | `"ERROR:<CODE>:<message>"` | 真失败（证书文件写不进 / 引擎不可用），与既有错误约定一致 |
 *
 * 解析是**纯函数**（[parse]），单测钉在 [GitSslInitTest]。
 */
sealed interface GitSslInit {

    /** CA 已装进 libgit2/OpenSSL 的全局 store。 */
    data object StoreApplied : GitSslInit

    /**
     * store 不可用，信任改由 Rust 侧证书回调校验。
     *
     * [detail] 是 libgit2 原文（例如 `OpenSSL error: failed to load certificates: …`），
     * 只进日志；它曾经在 Rust 侧被 `.is_ok()` 丢掉，导致这条旧账多年无法归因。
     */
    data class CallbackOnly(val detail: String) : GitSslInit

    /** 真失败（证书文件写不进等）。[message] 不含 `ERROR:` 前缀，可能带稳定码。 */
    data class Failed(val message: String) : GitSslInit

    companion object {
        const val CALLBACK_ONLY_PREFIX = "callback-only:"

        /**
         * 解析原生状态串。**未知形状按失败处理，不猜**（猜成成功会让「证书没准备好」
         * 变成静默的运行时故障）。
         */
        fun parse(raw: String?): GitSslInit = when {
            raw.isNullOrEmpty() -> StoreApplied
            raw.startsWith("ERROR:") ->
                Failed(raw.removePrefix("ERROR:").ifBlank { "引擎返回了错误" })
            raw.startsWith(CALLBACK_ONLY_PREFIX) ->
                CallbackOnly(
                    raw.removePrefix(CALLBACK_ONLY_PREFIX).ifBlank { "libgit2 未给出原因" },
                )
            else -> Failed("无法识别的证书初始化状态: $raw")
        }
    }
}
