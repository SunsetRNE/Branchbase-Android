package com.branchbase.ui.auth

import com.branchbase.core.AccountStore
import com.branchbase.core.EngineCodes
import com.branchbase.core.EngineError
import com.branchbase.core.engineErrorStatus
import com.branchbase.core.parseEngineError
import org.json.JSONObject

/**
 * 密钥登录（PAT）的纯逻辑部分：权限清单、网页端链接、会话组装、返回目标。
 *
 * 单独成文件是为了**可单测**：这几项都是「换一行就可能悄悄坏掉」的契约 ——
 * 会话 JSON 的字段名必须与 `sessionInfo()` / `AccountStore.accessTokenOf()` 对得上，
 * 链接里预填的权限必须与 `OAuthCredentials.scopes` 一致。放进 ViewModel 就只能靠真机验证了。
 */

/**
 * 密钥需要勾选的权限（与 OAuth 申请的范围保持一致，见 [OAuthCredentials.scopes]）。
 *
 * 少勾 `read:user` 会导致登录校验直接失败；少勾 `repo` 则「能登录但提交/开 PR 报错」——
 * 后者最难排查，所以在介绍页里把这八项显式列出来。
 */
internal val KEY_LOGIN_SCOPES = listOf(
    "repo",
    "read:user",
    "read:org",
    "notifications",
    "user",
    "read:project",
    "delete_repo",
    "workflow",
)

/**
 * 网页端「新建经典密钥」页面地址：**预填权限与用途**。
 *
 * 与其让用户自己去 Settings → Developer settings 里翻、再逐项猜要勾什么，
 * 不如一键打开已填好的页面 —— 这也是密钥登录最容易劝退人的一步。
 */
internal fun keyTokenCreateUrl(scopes: List<String> = KEY_LOGIN_SCOPES): String =
    "https://github.com/settings/tokens/new" +
        "?scopes=${scopes.joinToString(",")}" +
        "&description=Branchbase"

/**
 * 组装与 OAuth **同构**的会话 JSON。
 *
 * 结构必须与 `sessionInfo()`（读 `host` / `token.access_token` / `user.login`）和
 * `AccountStore.accessTokenOf()` 兼容，这样账号健康检查、多账号表、各业务页全都无需特判。
 */
internal fun buildKeySession(host: String, token: String, user: JSONObject): String = JSONObject()
    .put("host", host)
    .put("token", JSONObject().put("access_token", token))
    .put("user", user)
    .toString()

/**
 * 登录失败发生在**哪一步**。
 *
 * 失败页上的「重试」必须重做**失败的那一步**，而不是一律回欢迎页：
 * 用户刚走完介绍页、点完授权，把他扔回欢迎页等于让他从头再来一遍。
 * 所以失败原因与失败步骤一起进 [LoginState.Error]（payload 变了不算换页，
 * 见 `LoginFlow` 的 `contentKey = { it::class }`）。
 *
 * 这个枚举是 `public` 的，因为它是公开的 [LoginState.Error] 的构造参数类型。
 */
enum class LoginFailStep {
    /** 还没拉起浏览器：申请设备码失败（通常是网络或 OAuth App 配置问题）。 */
    OAUTH_START,

    /** 已经在 GitHub 网页端确认过、但轮询 token 失败（设备码过期 / 被拒绝 / 网络）。 */
    OAUTH_EXCHANGE,

}

/**
 * 登录流程里「返回上一步」的目标状态。
 *
 * 只有密钥填写页有上一级（它从密钥介绍页进来）；其余中间态都直接回欢迎页。
 * 欢迎页本身不在拦截范围内 —— 那一步交给系统默认行为（退出 App）。
 */
internal fun loginBackTarget(current: LoginState, addingAccount: Boolean = false): LoginState = when (current) {
    is LoginState.KeyInput -> LoginState.KeyIntro
    // 授权进度（授权中 / 换 token）的「上一页」是**授权登录的流程要点页**，
    // 而不是欢迎页（2026-11-24 决策）：用户刚看过那一页才点的「开始授权」，
    // 退回去应当能看到同一套说明 + 重新开始，而不是被扔回两种方式的选择屏。
    // 新增账号流程仍回新增欢迎页（下面两支各自处理）。
    is LoginState.DeviceAuthorizing, is LoginState.ExchangingToken ->
        if (addingAccount) LoginState.AddAccountWelcome else LoginState.OAuthIntro
    // 介绍页 / 出错页 / 权限拦截页按返回 → 回欢迎页（未登录）或新增欢迎页（新增流程）。
    // 少了 `addingAccount` 这一支就会掉到未登录的 Idle 欢迎页：用户本来登录着，却看到一个
    // 「去登录」的界面，而且 Idle 不拦返回键 —— 再按一下直接退出 App。
    // 权限拦截页（ScopeGate）回欢迎页 = **丢弃这份还没落库的会话**：用户不想「继续使用」，
    // 也不想重新授权，那就回到起点换一种登录方式。
    is LoginState.OAuthIntro, is LoginState.KeyIntro, is LoginState.Error, is LoginState.ScopeGate,
    -> if (addingAccount) LoginState.AddAccountWelcome else LoginState.Idle
    // 「新增账号」的欢迎页在这里只交回 Idle，**真实会话由 [LoginViewModel.back] 走 endAddAccount 补上**；
    // 纯函数读不到 prefs，若在这里写 `LoggedIn("")` 会把一个空会话送进 LoggedInGate。
    is LoginState.AddAccountWelcome -> LoginState.Idle
    else -> LoginState.Idle
}

/**
 * OAuth 换 token 失败时，Rust 侧给的是**原始报文**（`GitHub 错误 (status): {"error":...}`）。
 * 直接贴给用户等于没说 —— 这里把它分成三类「能照着做的事」，其余原样保留。
 *
 * 为什么单独成纯函数：分类规则要能单测（文案与判定分开），而且错分一次就会把
 * 「凭据没配」说成「网络问题」，用户会一直重试。
 */
internal sealed interface OAuthFailure {
    /** client_id 无效（安装包被改坏 / OAuth App 已删除）—— 换安装包，重试无用。 */
    data object ClientCredentials : OAuthFailure

    /** 授权码 / 设备码无效或已用过（只能用一次）—— 重新发起即可。 */
    data object BadCode : OAuthFailure

    /** 旧授权码流程的回调地址不匹配（Device Flow 不再产生，保留给迁移期旧文案）。 */
    data object RedirectMismatch : OAuthFailure

    /** OAuth App 没启用 Device Flow —— 需要应用维护者在 GitHub 设置里打开。 */
    data object DeviceFlowDisabled : OAuthFailure

    /** 设备码到期（15 分钟）或本地 10 分钟上限已到 —— 重新发起。 */
    data object DeviceExpired : OAuthFailure

    /** 用户在 GitHub 页面点了取消 —— 重新发起即可。 */
    data object DeviceDenied : OAuthFailure

    /** 其它（网络 / 未知）—— 原样展示，便于贴日志。 */
    data class Other(val raw: String) : OAuthFailure
}

internal fun classifyOAuthFailure(raw: String): OAuthFailure {
    // ① 先看稳定码（1.4.24 起引擎会发）；未知码 / 没码再走正文关键词（迁移期双读）
    (parseEngineError(raw) as? EngineError.Coded)?.code?.let { code ->
        when (code) {
            EngineCodes.AUTH_CLIENT_CREDENTIALS -> return OAuthFailure.ClientCredentials
            EngineCodes.AUTH_BAD_CODE -> return OAuthFailure.BadCode
            EngineCodes.AUTH_REDIRECT_MISMATCH -> return OAuthFailure.RedirectMismatch
            EngineCodes.AUTH_DEVICE_FLOW_DISABLED -> return OAuthFailure.DeviceFlowDisabled
            EngineCodes.AUTH_DEVICE_EXPIRED -> return OAuthFailure.DeviceExpired
            EngineCodes.AUTH_DEVICE_DENIED -> return OAuthFailure.DeviceDenied
        }
    }
    return when {
        raw.contains("incorrect_client_credentials") -> OAuthFailure.ClientCredentials
        raw.contains("bad_verification_code") || raw.contains("invalid_grant") -> OAuthFailure.BadCode
        raw.contains("redirect_uri_mismatch") -> OAuthFailure.RedirectMismatch
        raw.contains("device_flow_disabled") -> OAuthFailure.DeviceFlowDisabled
        raw.contains("expired_token") || raw.contains("token_expired") -> OAuthFailure.DeviceExpired
        raw.contains("access_denied") -> OAuthFailure.DeviceDenied
        else -> OAuthFailure.Other(raw)
    }
}

// ───────────────────────── 瞬时失败的重试（2.1.5 / 552） ─────────────────────────

/**
 * 登录链路上「瞬时失败」的自动重试：共 [LOGIN_RETRY_ATTEMPTS] 次（首次 + 2 次重试），
 * 退避见 [LOGIN_RETRY_BACKOFF_MS]。
 *
 * 只对「原样再发一次多半就好了」的失败生效（网络 / 限流 / 5xx）。密钥真的不能用（401 / 403）
 * 立刻返回，不让用户对着转圈多等。
 *
 * 为什么需要它：两条登录链路原先都把一次瞬时失败当**终局** —— 授权登录会因此丢掉一轮已经
 * 授权过的设备流，密钥登录会把「这次没连上」说成「密钥无效」。用户只能自己再点一次，
 * 第二次网络正常就成功了，看起来就像「必须重试才能登录」。
 */
internal const val LOGIN_RETRY_ATTEMPTS = 3
internal val LOGIN_RETRY_BACKOFF_MS = longArrayOf(1_000L, 2_000L)

/**
 * 引擎失败是否「原样重试一次多半就好了」：网络 / 429 / 5xx（纯函数）。
 *
 * 认不出码、引擎不可用、其余 4xx 一律不算 —— 那些重试也不会变好。
 */
internal fun isRetryableEngineError(raw: String?): Boolean {
    if (raw.isNullOrBlank()) return false
    val coded = parseEngineError(raw) as? EngineError.Coded ?: return false
    if (coded.code == EngineCodes.NETWORK) return true
    val status = engineErrorStatus(raw) ?: return false
    return status == 429 || status in 500..599
}

/** 密钥校验（`GET /user`）失败时的处置。 */
internal enum class KeyVerifyFailure {
    /** 密钥真的不能用（GitHub 形状的 401 / 403）：重试无意义，提示「密钥无效或权限不足」。 */
    INVALID,

    /** 瞬时失败（网络 / 限流 / 5xx / 引擎没给任何东西）：可以原样重试。 */
    TRANSIENT,

    /** 其它（引擎不可用、认不出的错）：不重试，把引擎文案原样给用户。 */
    OTHER,
}

/**
 * 把密钥校验的失败串归到 [KeyVerifyFailure]（纯函数）。
 *
 * 401 / 403 只有在**响应像 GitHub 的**时候才判成「密钥无效」（与 `AccountChecks` 同一条纪律：
 * 代理 / 门户回的 403 说成「密钥无效」会让人白折腾）；带 `rate limit` 的 403 按限流处理。
 */
internal fun classifyKeyVerifyFailure(raw: String?): KeyVerifyFailure {
    if (raw.isNullOrBlank()) return KeyVerifyFailure.TRANSIENT
    if (!raw.startsWith("ERROR:")) return KeyVerifyFailure.OTHER
    val coded = parseEngineError(raw) as? EngineError.Coded ?: return KeyVerifyFailure.OTHER
    if (coded.code == EngineCodes.ENGINE_UNAVAILABLE) return KeyVerifyFailure.OTHER
    if (coded.code == EngineCodes.NETWORK) return KeyVerifyFailure.TRANSIENT
    val status = engineErrorStatus(raw) ?: return KeyVerifyFailure.OTHER
    return when (status) {
        429, in 500..599 -> KeyVerifyFailure.TRANSIENT
        401, 403 -> if (AccountStore.looksLikeGitHub(raw) && !raw.contains("rate limit", ignoreCase = true)) {
            KeyVerifyFailure.INVALID
        } else {
            KeyVerifyFailure.TRANSIENT
        }
        else -> KeyVerifyFailure.OTHER
    }
}
