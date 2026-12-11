package com.branchbase.messages.capability

import com.branchbase.messages.HttpResult
import com.branchbase.messages.MessageSession
import java.util.EnumMap

/**
 * 能力降级的状态机（规格 `docs/specs/messages-module-design.md` §6「生命周期」）。
 *
 * ## 三条纪律
 *
 * 1. **拿不到 ≠ 没权限**：`x-oauth-scopes` 头缺失（细粒度 PAT / 网关滤掉）时 [MessageCapabilities.scopesKnown]
 *    是 `false`，全部按 `true` 试探 —— 与壳里 `ScopeCheck` 的判据同源；
 * 2. **降级要证据**：只有**连续** [DENY_THRESHOLD] 次 403 / 404 才把一项标成 `PROBED=false` 并退避
 *    [PROBE_BACKOFF_MS]；一次抖动、一条被删的评论（预览的 404）都不算；
 * 3. **不永久拉黑**：退避窗口过去就放**一次**探测请求；成功即恢复。令牌续期 / 权限变更后要能自己回来
 *    —— 401 会把这里全部清空（`resetAll`），续期后的新令牌重新试探。
 *
 * ## 为什么限流不算权限问题
 *
 * 403 里既有「没权限」也有「二级限流」。限流那一类（带 `Retry-After` 或剩余配额为 0）由读策略按**退避**处理，
 * 不进这里 —— 否则一次限流会把整枚令牌的能力判成「没有」，退避窗口过去也不该由能力层说了算。
 */
class CapabilityTracker(private val session: MessageSession) {

    companion object {
        /** 连续多少次 403 / 404 才降级。 */
        const val DENY_THRESHOLD = 2

        /** 降级后的退避窗口：过了就放一次探测请求。 */
        const val PROBE_BACKOFF_MS = 10 * 60_000L

        /** 头里的 scope 原文 → 小写集合。 */
        internal fun parseScopes(raw: String): Set<String> =
            raw.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    }

    private class Probe {
        /** 见过 2xx / 304：实测证据，优先于响应头。 */
        var ok: Boolean = false
        var denied: Int = 0
        var untilMs: Long = 0L
        var lastStatus: Int? = null

        /** 降级来自真实的 403 / 404（而不是 scope 表）。 */
        var byEvidence: Boolean = false
    }

    private val lock = Any()
    private var account: String? = null
    private val probes = EnumMap<Capability, Probe>(Capability::class.java)
    private var scopes: String? = null

    /** 换账号：旧账号的结论不带过去。 */
    private fun sync() {
        val now = session.accountKey
        if (account != now) {
            account = now
            probes.clear()
            scopes = null
        }
    }

    /**
     * 记一次真实响应的结局。
     *
     * @param capability 这一跳属于哪项能力（`null` = 不归能力层管，例如首页两路搜索）；
     * @param rateLimited 这一跳是不是限流（限流由退避处理，不算权限问题）。
     */
    fun note(capability: Capability?, result: HttpResult, nowMs: Long, rateLimited: Boolean) {
        val status = result.status ?: return
        synchronized(lock) {
            sync()
            if (status == 401) {
                resetAllLocked()
                return
            }
            if (capability == null || rateLimited) return
            val probe = probes.getOrPut(capability) { Probe() }
            when {
                status in 200..299 || status == 304 -> {
                    probe.ok = true
                    probe.denied = 0
                    probe.untilMs = 0L
                    probe.byEvidence = false
                }
                // 预览的 404 有歧义（评论被删 / 仓库改名 ≠ 没权限），只有 403 才算降级证据
                status == 403 || (status == 404 && capability != Capability.PREVIEWS) ->
                    denyLocked(probe, status, nowMs, byEvidence = true)
            }
        }
    }

    /** 记一次 `x-oauth-scopes` 原文（`null` = 头缺失，什么都不做）。 */
    fun noteScopes(raw: String?, nowMs: Long) {
        if (raw == null) return
        synchronized(lock) {
            sync()
            if (raw == scopes) return
            scopes = raw
            val granted = parseScopes(raw)
            for (capability in Capability.values()) {
                if (capability.requiredScopes.isEmpty()) continue
                val probe = probes.getOrPut(capability) { Probe() }
                val missing = granted.none { it in capability.requiredScopes }
                when {
                    // 实测成功过：响应头说了不算
                    probe.ok -> Unit
                    missing -> {
                        probe.denied = maxOf(probe.denied, DENY_THRESHOLD)
                        probe.untilMs = nowMs + PROBE_BACKOFF_MS
                    }
                    // 头里现在有了：把「按头推出来的」降级撤掉（证据降级不动）
                    !probe.byEvidence -> {
                        probe.denied = 0
                        probe.untilMs = 0L
                    }
                }
            }
        }
    }

    /** 401 续期之后：结论全部作废，新令牌重新试探。 */
    fun resetAll() = synchronized(lock) { resetAllLocked() }

    /** 这一项现在能不能发请求（退避窗口内为 `false`）。 */
    fun allows(capability: Capability, nowMs: Long): Boolean = synchronized(lock) {
        sync()
        allowsLocked(capability, nowMs)
    }

    /** 退避窗口还剩多少秒（没在退避 = `null`）。 */
    fun retryAfterSec(capability: Capability, nowMs: Long): Int? = synchronized(lock) {
        sync()
        val probe = probes[capability] ?: return null
        val remain = probe.untilMs - nowMs
        if (probe.denied < DENY_THRESHOLD || remain <= 0L) null else ((remain + 999L) / 1000L).toInt()
    }

    /** 最近一次降级证据的状态码（日志 / 结局里带出去）。 */
    fun lastDeniedStatus(capability: Capability): Int? = synchronized(lock) {
        sync()
        probes[capability]?.lastStatus
    }

    /** 对外的能力快照（规格 §6）。 */
    fun snapshot(nowMs: Long): MessageCapabilities = synchronized(lock) {
        sync()
        val known = scopes != null
        val probed = probes.values.any { it.byEvidence && it.denied >= DENY_THRESHOLD && nowMs < it.untilMs }
        MessageCapabilities(
            list = allowsLocked(Capability.LIST, nowMs),
            previews = allowsLocked(Capability.PREVIEWS, nowMs),
            review = allowsLocked(Capability.REVIEW, nowMs),
            securityAlerts = allowsLocked(Capability.SECURITY_ALERTS, nowMs),
            scopesKnown = known,
            source = when {
                probed -> CapabilitySource.PROBED
                known -> CapabilitySource.SCOPES_HEADER
                else -> CapabilitySource.UNKNOWN
            },
        )
    }

    private fun resetAllLocked() {
        probes.clear()
        scopes = null
    }

    private fun allowsLocked(capability: Capability, nowMs: Long): Boolean {
        val probe = probes[capability] ?: return true
        return !(probe.denied >= DENY_THRESHOLD && nowMs < probe.untilMs)
    }

    private fun denyLocked(probe: Probe, status: Int, nowMs: Long, byEvidence: Boolean) {
        probe.denied++
        probe.lastStatus = status
        probe.byEvidence = probe.byEvidence || byEvidence
        if (probe.denied >= DENY_THRESHOLD) probe.untilMs = nowMs + PROBE_BACKOFF_MS
    }
}
