package com.branchbase.messages

/**
 * 一次 GET / GraphQL 的结果（规格 `docs/specs/messages-module-design.md` §2）。
 *
 * 模块只看 [status] / [body] / [headers]，不认凭据语义 —— 请求是谁发的、用的哪枚令牌，
 * 都在壳注入的 [MessageHttp] 里。
 *
 * @param status `null` = 没发出去 / 没回来（传输层失败）；
 * @param body 2xx 的原文；304 与失败时为 `null`；
 * @param headers 响应头白名单（字段语义与缺失时的处理见 `docs/specs/github-api-ports.md` §3）。
 */
data class HttpResult(
    val status: Int?,
    val body: String?,
    val headers: HttpHeaders = HttpHeaders.EMPTY,
) {
    /** 304：条件请求命中、零 body —— **正常结局**，不是错误。 */
    val notModified: Boolean get() = status == 304
}

/**
 * 响应头白名单（十个头；`docs/specs/github-api-ports.md` §3）。
 *
 * 缺失的头一律是 `null`（不是空串、不是 0）—— 上层要分得清「缺失」与「空」：
 * 例如 `x-oauth-scopes` 缺失 = 细粒度 PAT 不报这个头 / 网关滤掉了，**不等于没有权限**。
 */
data class HttpHeaders(
    val etag: String? = null,
    val lastModified: String? = null,
    val retryAfterSec: Int? = null,
    val rateLimit: Int? = null,
    val rateRemaining: Int? = null,
    val rateResetEpochSec: Long? = null,
    /** 配额桶：`core` / `search` / `graphql`；缺失按 `core` 算。 */
    val rateResource: String? = null,
    val pollIntervalSec: Int? = null,
    /** `x-oauth-scopes` 原文；`null` = 头缺失。 */
    val scopes: String? = null,
    val requestId: String? = null,
) {
    companion object {
        val EMPTY = HttpHeaders()
    }
}

/**
 * 条件请求头（304 语义见 `docs/specs/github-api-ports.md` §4）。
 *
 * 有 `etag` 用 `If-None-Match`，否则 `If-Modified-Since`；两个都没有就不带（[NONE]）。
 */
data class Conditional(
    val ifNoneMatch: String? = null,
    val ifModifiedSince: String? = null,
) {
    companion object {
        val NONE = Conditional()
    }
}

/**
 * 网络**读**端口：模块不发 HTTP，只描述「要哪个路径 / 哪条查询」。
 *
 * 401 续期重试、限流退避、有限重试都是模块的策略；这个端口只负责把一次请求的结果如实带回来
 * （包括 304 与 4xx / 5xx —— 它们都是**结局**，不是异常）。
 */
interface MessageHttp {
    suspend fun get(path: String, conditional: Conditional = Conditional.NONE): HttpResult

    suspend fun graphQl(query: String): HttpResult
}
