package com.branchbase.messages

/**
 * 会话 / 凭据端口（规格 `docs/specs/messages-module-design.md` §2）。
 *
 * 模块只见到「这一轮用的那枚令牌」：**不读账号表、不落盘、不记日志**。
 */
interface MessageSession {
    /** 缓存命名空间 / 单飞锁键（= 账号 id）。 */
    val accountKey: String

    val host: String

    /** 这一轮用的那枚；模块不持久化、不记日志。 */
    val token: String

    /**
     * 按账号单飞续期，返回**新的 access token**；续不了返回 `null`（PAT / 失败 / 没有账号）。
     *
     * [seenToken] 是这一轮请求实际用的那枚：账号表里已经是另一枚时直接返回那一枚，
     * 不再消耗一次性的 refresh token。
     */
    suspend fun renew(seenToken: String): String?

    /** `x-oauth-scopes` 原文；`null` = 拿不到（细粒度 PAT / 网关滤掉 / 探测失败）—— **不等于没有权限**。 */
    suspend fun scopes(): String?
}
