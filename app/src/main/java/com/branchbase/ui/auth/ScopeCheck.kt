package com.branchbase.ui.auth

/**
 * 登录成功后的**权限核对**（纯函数，可单测）。
 *
 * ## 为什么要有这一步
 *
 * 登录成功只说明「令牌有效」，不说明「权限给全了」：
 * - 授权登录：换令牌的响应里本来就带 `scope`（已授予的范围），而它一直只被解析、没人读；
 * - 密钥登录：经典密钥的权限是用户在网页端自己勾的（App 只是预填八项），漏勾很常见。
 *
 * 缺了权限 App 不会立刻报错 —— 用户要等到用那个功能才撞上 403 / 404，错误信息还常常
 * 指不到「权限没给全」。这里把「已授予」与「需要的八项」比一遍，缺必需项时由
 * [LoginState.ScopeGate] 在进主界面之前拦一下。
 *
 * ## 三条判定规则
 *
 * 1. **必需 4 项**：`repo` / `read:user` / `read:org` / `notifications`
 *    （最初申请的四项，缺了主界面直接少一块）；其余 4 项为可选，各自只对应一个功能。
 * 2. **拿不到 ≠ 没权限**：`granted` 为 `null` 或空串（细粒度密钥不报 `x-oauth-scopes` 头 /
 *    探测失败 / 响应里没有 `scope`）时一律 [ScopeRowState.UNKNOWN]，绝不判成缺失。
 * 3. **逐项精确匹配**：`public_repo` 不算 `repo`（与 `ui/repository/RepoAccessHint.kt` 的
 *    `scopeVerdict` 同一条教训 —— `"public_repo".contains("repo")` 为真，所以必须先切分再比较）。
 *
 * 与 `scopeVerdict` 是两回事：那一处只认 `repo`、服务于仓库失败卡；这里服务于登录流程，
 * **不改它**。
 */

/** 必需的四项权限（缺任何一项都要在登录流程里拦一下）。 */
private val REQUIRED_LOGIN_SCOPES = setOf("repo", "read:user", "read:org", "notifications")

/**
 * 一次权限核对的结果。
 *
 * @param granted 已授予的原文（`token.scope` 或 `x-oauth-scopes` 头）；`null` = 拿不到。
 * @param states 与 [KEY_LOGIN_SCOPES] 同序的逐项状态（界面按它画清单）。
 * @param missingRequired 缺失的必需项（空 = 不需要拦截）。
 * @param missingOptional 缺失的可选项（不拦，只展示）。
 */
data class ScopeCheck(
    val granted: String?,
    val states: List<ScopeRowState>,
    val missingRequired: List<String>,
    val missingOptional: List<String>,
) {
    /** 拿不到权限信息（`null` / 空串 / 纯空白）—— 与「一个权限都没给」是两回事。 */
    val unknown: Boolean get() = granted.isNullOrBlank()

    /** 缺必需项：登录流程要停在 [LoginState.ScopeGate]。 */
    val needsGate: Boolean get() = missingRequired.isNotEmpty()

    /** 已授予的项数（拿不到时为 0）。 */
    val grantedCount: Int get() = states.count { it == ScopeRowState.GRANTED }
}

/**
 * 覆盖关系：持有右边的任意一个，就视为持有左边的。
 *
 * GitHub 发令牌时会把**被其它 scope 隐含**的那些归一掉（文档「Normalized scopes」：
 * 请求 `user,gist,user:email` 得到的令牌只有 `user` 与 `gist`）。所以授权登录明明八项都申请了，
 * 拿回来的列表里没有 `read:user` —— 它被 `user` 覆盖了。真机上第一版就是按字面逐项比，
 * 把这种令牌误判成「缺必需权限」。
 *
 * 层级取自 GitHub「Scopes for OAuth apps」的表格（缩进即包含）；`notifications` 那一条取自
 * 通知接口的 OAuth scopes 一栏（接受 `notifications` 或 `repo`）。
 * `public_repo` **不**覆盖 `repo`（与 `scopeVerdict` 同一条教训）。
 */
private val SCOPE_COVERED_BY: Map<String, List<String>> = mapOf(
    "read:user" to listOf("user"),
    "read:org" to listOf("write:org", "admin:org"),
    "read:project" to listOf("project"),
    "notifications" to listOf("repo"),
)

/**
 * 把「已授予的 scope 原文」判成 [ScopeCheck]。
 *
 * 原文按逗号 / 空白切分、逐项小写后精确匹配（`x-oauth-scopes` 是逗号分隔，
 * 换令牌响应里的 `scope` 也可能用空格分隔，两种都认）；再按 [SCOPE_COVERED_BY] 认覆盖关系。
 */
fun checkLoginScopes(granted: String?): ScopeCheck {
    val known = !granted.isNullOrBlank()
    val have = granted.orEmpty()
        .split(',', ' ', '\t', '\n')
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
        .toSet()
    val states = KEY_LOGIN_SCOPES.map { scope ->
        val name = scope.lowercase()
        val covered = SCOPE_COVERED_BY[name].orEmpty().any { it in have }
        when {
            !known -> ScopeRowState.UNKNOWN
            name in have || covered -> ScopeRowState.GRANTED
            name in REQUIRED_LOGIN_SCOPES -> ScopeRowState.MISSING_REQUIRED
            else -> ScopeRowState.MISSING_OPTIONAL
        }
    }
    return ScopeCheck(
        granted = granted,
        states = states,
        missingRequired = KEY_LOGIN_SCOPES.filterIndexed { i, _ -> states[i] == ScopeRowState.MISSING_REQUIRED },
        missingOptional = KEY_LOGIN_SCOPES.filterIndexed { i, _ -> states[i] == ScopeRowState.MISSING_OPTIONAL },
    )
}
