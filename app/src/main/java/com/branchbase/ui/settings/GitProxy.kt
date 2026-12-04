package com.branchbase.ui.settings

/**
 * Git 代理地址的**纯逻辑**：脱敏显示与格式校验。
 *
 * 单独抽出来是为了能单测 —— 这两件事都是「写错了不报错、真机上才发现」的类型：
 * - 脱敏漏了，代理 URL 里的用户名密码会直接显示在设置列表里（规范 §6.5）；
 * - 校验漏了，用户填错地址后 libgit2 只会静默失效，没有任何提示（规范 §5.5）。
 *
 * ## 为什么校验只返回结论码、不返回文案
 *
 * 这里是不碰 `Context` 的纯函数（JVM 单测直接用），而提示语要跟随界面语言。
 * 因此 [ProxyValidation] 只带 [ProxyCheck]；文案在 `GitProxyScreen` 里用
 * `stringResource` 取。417 之前这里返回中文串，英文界面下整条提示是中文。
 */

/** 校验结论码；文案由调用方按界面语言取。 */
enum class ProxyCheck { EMPTY, OK, BAD_SCHEME, MISSING_PORT }

/** 校验结论。[ok] 为 true 时 [check] 是说明（[ProxyCheck.EMPTY] / [ProxyCheck.OK]），否则是**可执行的错因**。 */
data class ProxyValidation(val ok: Boolean, val check: ProxyCheck)

/** 允许的代理协议（libgit2 支持这三种）。 */
private val PROXY_SCHEMES = listOf("http://", "https://", "socks5://")

/**
 * 校验代理地址（规范 §5.5：结果必须紧贴输入框显示）。
 *
 * 空串是**合法**的，含义是「不使用代理」—— 不是错误。
 */
internal fun validateGitProxy(raw: String): ProxyValidation {
    val s = raw.trim()
    if (s.isEmpty()) {
        return ProxyValidation(true, ProxyCheck.EMPTY)
    }
    if (PROXY_SCHEMES.none { s.startsWith(it, ignoreCase = true) }) {
        return ProxyValidation(false, ProxyCheck.BAD_SCHEME)
    }
    val hostPort = displayGitProxy(s)
    if (!hostPort.contains(':')) {
        return ProxyValidation(false, ProxyCheck.MISSING_PORT)
    }
    return ProxyValidation(true, ProxyCheck.OK)
}

/**
 * 值列与代理页上只显示 `host:port`（规范 §6.5）。
 *
 * 去掉三样东西：协议前缀、路径、以及 `user:pass@` 这段凭据 ——
 * 完整地址不显示在设置列表里。
 *
 * ```
 * "socks5://user:pass@proxy.corp:1080"  ->  "proxy.corp:1080"
 * "http://user:pass@proxy.corp:7890/x"  ->  "proxy.corp:7890"
 * "http://127.0.0.1:7890"               ->  "127.0.0.1:7890"
 * ```
 */
internal fun displayGitProxy(raw: String): String {
    val s = raw.trim()
    if (s.isEmpty()) return ""
    var rest = s.substringAfter("://", s)
    rest = rest.substringBefore('/')
    rest = rest.substringAfterLast('@')
    return rest
}
