package com.branchbase.messages.source

import com.branchbase.messages.Conditional
import com.branchbase.messages.HttpHeaders
import com.branchbase.messages.HttpResult
import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageHttp
import com.branchbase.messages.MessageSession
import com.branchbase.messages.capability.Capability
import com.branchbase.messages.capability.CapabilityTracker
import kotlin.random.Random
import kotlinx.coroutines.delay

/** 这一轮为什么**一个请求都没发**。 */
enum class SkipReason {
    /** 403 / 429 限流退避窗口内（按账号全局一个窗口）。 */
    RATE_LIMIT,

    /** 能力降级的退避窗口内（连续 403 / 404，或 scope 表里没有）。 */
    CAPABILITY,
}

/**
 * 一次读请求的结局 + 策略过程。
 *
 * @param result 最后一跳的真实结果；**没发请求**时是一个不带 body 的空结果（状态码带上一次降级 / 限流的那个）；
 * @param retried 401 → 单飞续期 → 重试过一次；
 * @param attempts 实际发出去的次数（没发 = 0）；
 * @param merged 这一轮搭了同一 key 的在飞请求（自己一个请求都没发）；
 * @param skip 没发请求的原因；发过就是 `null`；
 * @param retryAfterSec 还要等多少秒（限流 / 能力退避的剩余窗口）。
 */
data class ReadOutcome(
    val result: HttpResult,
    val retried: Boolean = false,
    val attempts: Int = 0,
    val merged: Boolean = false,
    val skip: SkipReason? = null,
    val retryAfterSec: Int? = null,
) {
    /** 这一轮真的发过请求。 */
    val sent: Boolean get() = skip == null
}

/**
 * 读请求的策略层（规格 `docs/specs/messages-module-design.md` §4「策略口径（重试强化）」）。
 *
 * 六类数据源的读请求都过这里，所以下面四条只有一份实现：
 *
 * 1. **限流退避**（403 / 429）：等待时长 `Retry-After` 优先，否则 `x-ratelimit-reset − now`，
 *    钳在 [[MIN_BACKOFF_MS], [MAX_BACKOFF_MS]]，两个头都没有时按 [DEFAULT_BACKOFF_MS]。
 *    退避窗口按**账号**记一个（用户 2026-12-12 裁决：全读路退避 —— 列表 / 首页两路搜索 / 预览 /
 *    富化 / 安全告警 / run 解析都不发请求；写操作不归这里管）。
 * 2. **有限重试**：只有**幂等 GET** 会在 5xx / 传输层失败后重试，最多再试 [RETRY_DELAYS_MS] 那两次
 *    （1s、3s + 抖动）。写操作不重试（重放有副作用）、401 不走这条（它走续期重试一次）。
 * 3. **401 自愈**：仍是 [requestWithRenew] 那一份（按账号单飞续期 → 重试一次）。
 * 4. **按 key 单飞**：[SingleFlight] —— 同一路径 / 同一线程 id 的并发请求合并成一次。
 *
 * 条件请求（304）不在这里判：策略只负责「带不带条件头、怎么发」，**304 怎么落**（`touch` 续期、
 * 结局 `NOT_MODIFIED`）由调用方按自己的缓存键处理。
 */
class ReadPolicy(
    private val http: MessageHttp,
    private val session: MessageSession,
    private val env: MessageEnv,
    /** 能力降级的状态机（与调用方共享同一份时，退避与探测结论才对得上）。 */
    val capabilities: CapabilityTracker = CapabilityTracker(session),
) {

    companion object {
        /** 退避下限：再短就是 hammering。 */
        internal const val MIN_BACKOFF_MS = 5_000L

        /** 退避上限：设备时钟不可信，`x-ratelimit-reset` 再远也不等超过它（`github-api-ports.md` §3）。 */
        internal const val MAX_BACKOFF_MS = 15 * 60_000L

        /** `Retry-After` 与 `x-ratelimit-reset` 都没有时的默认退避。 */
        internal const val DEFAULT_BACKOFF_MS = 60_000L

        /** 5xx / 传输层失败后的两次重试间隔（毫秒）。 */
        internal val RETRY_DELAYS_MS = longArrayOf(1_000L, 3_000L)

        /** 每次重试额外加的随机抖动上限（毫秒）—— 避免同一时刻一起重试。 */
        internal const val RETRY_JITTER_MS = 500L

        /**
         * 这一跳是不是**限流**。
         *
         * 429 一定是。403 有歧义（没权限 / 二级限流），只有带 `Retry-After` 或剩余配额为 0 才算限流 ——
         * 否则一次「这个仓库你没权限」会把整个账号的读请求退避 15 分钟。
         */
        internal fun isRateLimited(result: HttpResult): Boolean = when (result.status) {
            429 -> true
            403 -> result.headers.retryAfterSec != null || result.headers.rateRemaining == 0
            else -> false
        }

        /** 这一跳值不值得重试：5xx 与传输层失败（`status == null`）。401 / 403 / 404 / 429 都不重试。 */
        internal fun isTransient(result: HttpResult): Boolean =
            result.status == null || result.status in 500..599

        /** 限流要等多久（毫秒，已钳）。 */
        internal fun backoffMsOf(headers: HttpHeaders, nowMs: Long): Long {
            val retryAfter = headers.retryAfterSec?.takeIf { it > 0 }?.times(1_000L)
            val fromReset = headers.rateResetEpochSec
                ?.let { it * 1_000L - nowMs }
                ?.takeIf { it > 0L }
            return (retryAfter ?: fromReset ?: DEFAULT_BACKOFF_MS).coerceIn(MIN_BACKOFF_MS, MAX_BACKOFF_MS)
        }
    }

    /** 测试接缝：重试间隔默认真的等；单测里换成空实现。 */
    internal var sleep: suspend (Long) -> Unit = { delay(it) }

    /** 测试接缝：抖动默认随机；单测里换成 0。 */
    internal var jitter: (Long) -> Long = { max -> if (max <= 0L) 0L else Random.nextLong(0L, max + 1L) }

    private val flight = SingleFlight<ReadOutcome>()

    @Volatile
    private var backoffAccount: String? = null

    @Volatile
    private var backoffUntilMs: Long = 0L

    @Volatile
    private var pollIntervalSec: Int? = null

    /** 限流退避还剩多少秒；不在退避中 = `null`。 */
    fun backoffRemainingSec(): Int? {
        if (session.accountKey != backoffAccount) return null
        val remain = backoffUntilMs - env.nowMs()
        return if (remain > 0L) ((remain + 999L) / 1_000L).toInt() else null
    }

    /** 服务器要求的轮询间隔（`X-Poll-Interval`，毫秒）；没见过 = `null`。 */
    fun pollIntervalMs(): Long? = pollIntervalSec?.takeIf { it > 0 }?.times(1_000L)

    /** 在飞的请求数（钉子用；生产代码不读）。 */
    internal fun inFlightCount(): Int = flight.inFlightCount()

    /** 幂等 GET（带条件头）。 */
    suspend fun get(
        path: String,
        conditional: Conditional = Conditional.NONE,
        capability: Capability? = null,
        flightKey: String = path,
    ): ReadOutcome = read(flightKey, capability, retryable = true) { http.get(path, conditional) }

    /** GraphQL 查询：POST，**不重试**（规格 §4 只有幂等 GET 走有限重试）；单飞键就是查询本身。 */
    suspend fun graphQl(
        query: String,
        capability: Capability? = Capability.REVIEW,
    ): ReadOutcome = read("graphql|$query", capability, retryable = false) { http.graphQl(query) }

    /**
     * 通用读请求（首页两路搜索 / GraphQL 也走这里）。
     *
     * @param retryable 这一跳失败后能不能重发 —— **只有幂等 GET 传 `true`**；GraphQL 是 POST，不重试。
     */
    suspend fun read(
        flightKey: String,
        capability: Capability? = null,
        retryable: Boolean = true,
        request: suspend () -> HttpResult,
    ): ReadOutcome {
        backoffRemainingSec()?.let { return skipped(SkipReason.RATE_LIMIT, it, status = null) }
        if (capability != null && !capabilities.allows(capability, env.nowMs())) {
            return skipped(
                SkipReason.CAPABILITY,
                capabilities.retryAfterSec(capability, env.nowMs()),
                status = capabilities.lastDeniedStatus(capability),
            )
        }
        val (outcome, merged) = flight.run("${session.accountKey}|$flightKey") { attempt(capability, retryable, request) }
        return if (merged) outcome.copy(merged = true) else outcome
    }

    private suspend fun attempt(
        capability: Capability?,
        retryable: Boolean,
        request: suspend () -> HttpResult,
    ): ReadOutcome {
        val renewed = requestWithRenew(session, request)
        var result = renewed.result
        var attempts = if (renewed.retried) 2 else 1
        note(capability, result)
        if (retryable) {
            var index = 0
            while (index < RETRY_DELAYS_MS.size && isTransient(result)) {
                sleep(RETRY_DELAYS_MS[index] + jitter(RETRY_JITTER_MS))
                // 重试**不再续期**：401 已经按「最多一次」处理过了
                result = request()
                attempts++
                note(capability, result)
                index++
            }
        }
        val rateLimited = isRateLimited(result)
        val retryAfterSec = if (rateLimited) registerBackoff(result.headers) else null
        return ReadOutcome(
            result = result,
            retried = renewed.retried,
            attempts = attempts,
            retryAfterSec = retryAfterSec,
        )
    }

    private fun note(capability: Capability?, result: HttpResult) {
        val now = env.nowMs()
        capabilities.note(capability, result, now, rateLimited = isRateLimited(result))
        capabilities.noteScopes(result.headers.scopes, now)
        val status = result.status
        if (status != null && status in 200..299) {
            result.headers.pollIntervalSec?.takeIf { it > 0 }?.let { pollIntervalSec = it }
        }
    }

    /** 记下退避窗口（按账号一个；已有更远的窗口时不缩短）。 */
    private fun registerBackoff(headers: HttpHeaders): Int {
        val now = env.nowMs()
        val until = now + backoffMsOf(headers, now)
        if (session.accountKey != backoffAccount || until > backoffUntilMs) {
            backoffAccount = session.accountKey
            backoffUntilMs = until
        }
        return backoffRemainingSec() ?: 0
    }

    private fun skipped(reason: SkipReason, retryAfterSec: Int?, status: Int?): ReadOutcome = ReadOutcome(
        result = HttpResult(status = status, body = null),
        skip = reason,
        retryAfterSec = retryAfterSec,
    )
}
