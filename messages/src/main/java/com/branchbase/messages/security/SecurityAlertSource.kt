package com.branchbase.messages.security

import com.branchbase.messages.CacheEntry
import com.branchbase.messages.Conditional
import com.branchbase.messages.HttpResult
import com.branchbase.messages.MessageCache
import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageHttp
import com.branchbase.messages.MessageSession
import com.branchbase.messages.capability.Capability
import com.branchbase.messages.model.SecurityDetail
import com.branchbase.messages.model.parseSecurityDetail
import com.branchbase.messages.source.ReadOutcome
import com.branchbase.messages.source.ReadPolicy
import com.branchbase.messages.source.SkipReason

/**
 * 安全告警详情取数（规格 `docs/specs/messages-module-design.md` §1「`SecurityAlertScreen.kt` 的取数段」→ `messages/security/`）。
 *
 * ## 为什么搬
 *
 * 这一路原先是页面里的一段 `LaunchedEffect`：直出缓存 → 回源 → 写回，**401 不自愈、失败不记日志**。
 * 冷启动无条件续期撞 401 时，别的路有按账号单飞续期后的重试，这一路只会静默回退成骨架页，
 * 而 `消息守护` 日志里一个字都看不到。现在它与主列表共用同一份读策略（[ReadPolicy]：
 * 401 自愈 / 有限重试 / 限流退避 / 按 key 单飞 / 条件请求），每一轮记一行。
 *
 * ## 键与落库口径（一个字没改）
 *
 * 键仍由调用方给：`profile:<login>:security:<path>`（壳的 `PageCache.profileKey(login, "security:<path>")`），
 * 落库类型仍是通知那一档（2 分钟 TTL）。选 `profile` 而不是通知键是因为同一告警路径的结果受**令牌权限**影响
 * （私有仓库的 Dependabot / code scanning 告警对无权限账号会返回骨架或 404），而通知键只按 path 建键，
 * 会让两个账号在同设备上互相污染缓存。
 *
 * ## 两步而不是一步
 *
 * 页面要「先直出缓存（含过期）再后台回源」—— 从通知列表点同一条告警不该空转一帧。
 * 所以这里给两个入口：[cached] 只读缓存（零请求），[refresh] 未过期时零请求、过期才回源并写回。
 * **回源失败不覆盖旧缓存**（与壳里 `PageCache.refresh` 的口径一致）；304 命中则只续期。
 *
 * 解析（`extractPathFromUrl` / `parseSecurityDetail` / [SecurityDetail]）在 `model/SecurityDetail.kt`，
 * 不在这里重复一份。
 */
class SecurityAlertSource(
    http: MessageHttp,
    private val cache: MessageCache,
    private val session: MessageSession,
    private val env: MessageEnv,
    private val policy: ReadPolicy = ReadPolicy(http, session, env),
) {

    /** ① 直出缓存（**含过期**）：零请求；没有缓存时返回 `null`。 */
    suspend fun cached(key: String): SecurityDetail? =
        cache.stale(key)?.body?.takeIf { it.isNotBlank() }?.let(::parseSecurityDetail)

    /**
     * ② 回源：未过期时直接吃缓存（零请求）；过期才发请求（带条件头），成功写回缓存。
     *
     * @return 解析后的详情；失败（凭据不全 / 401 续期后仍失败 / 限流 / 断网）一律 `null`，
     *   且**不覆盖**已有缓存 —— 调用方没有缓存可直出时据此回退骨架。
     */
    suspend fun refresh(path: String, key: String): SecurityDetail? {
        if (session.host.isBlank() || session.token.isBlank()) {
            env.log("安全告警 ▸ $path ▸ 没取到（凭据不全，不发请求）")
            return null
        }
        val out = runCatching {
            cache.fresh(key)?.body?.takeIf { it.isNotBlank() }?.let { fresh ->
                env.log("安全告警 ▸ $path ▸ 缓存未过期，零请求")
                return@runCatching fresh
            }
            val staleEntry = cache.stale(key)
            val conditional = Conditional(
                ifNoneMatch = staleEntry?.etag,
                ifModifiedSince = staleEntry?.lastModified,
            )
            var outcome = policy.get(path, conditional, Capability.SECURITY_ALERTS)
            if (outcome.sent && outcome.result.notModified && staleEntry == null) {
                // 304 但缓存行已被淘汰：无从续期，当 miss 处理，无条件重取一次
                outcome = policy.get(path, Conditional.NONE, Capability.SECURITY_ALERTS)
            }
            if (!outcome.sent) {
                val why = if (outcome.skip == SkipReason.CAPABILITY) "能力降级退避中" else "限流退避中"
                env.log(
                    "安全告警 ▸ $path ▸ 没取到（$why，未发请求）" +
                        outcome.result.statusSuffix() + outcome.retrySuffix(),
                )
                return@runCatching null
            }
            finish(path, key, outcome.result, outcome.retried, staleEntry?.body)
        }.getOrElse { e ->
            env.log("安全告警 ▸ $path ▸ 取数异常：${e.message}")
            null
        }
        return out?.let(::parseSecurityDetail)
    }

    /** 304 → 续期并返回缓存那份；2xx → 写回；其余 → 不动缓存、返回 `null`。 */
    private suspend fun finish(
        path: String,
        key: String,
        result: HttpResult,
        retried: Boolean,
        staleBody: String? = null,
    ): String? {
        if (result.notModified) {
            val body = staleBody ?: cache.stale(key)?.body
            if (body != null) {
                cache.touch(key, env.nowMs())
                env.log("安全告警 ▸ $path ▸ 条件请求命中 304，未变（缓存续期）" + result.statusSuffix())
                return body
            }
        }
        val json = result.body?.takeIf { it.isNotBlank() }
        if (json == null) {
            env.log("安全告警 ▸ $path ▸ 没取到" + result.statusSuffix())
            return null
        }
        cache.put(
            key,
            CacheEntry(
                body = json,
                etag = result.headers.etag,
                lastModified = result.headers.lastModified,
                storedAtMs = env.nowMs(),
            ),
        )
        env.log(
            "安全告警 ▸ $path ▸ " +
                (if (retried) "401 → 单飞续期 → 重试成功" else "回源成功") +
                result.statusSuffix(),
        )
        return json
    }

    private fun HttpResult.statusSuffix(): String = status?.let { "｜HTTP $it" } ?: ""

    private fun ReadOutcome.retrySuffix(): String = retryAfterSec?.let { "｜约 $it 秒后再试" } ?: ""
}
