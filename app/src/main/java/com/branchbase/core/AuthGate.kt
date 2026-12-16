package com.branchbase.core

import com.branchbase.ui.log.Logger
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * 凭据闸门：带令牌的一次调用撞到「凭据被拒」时，按账号**单飞续期**，再用新令牌**重试一次**。
 *
 * ## 为什么需要它（2.2.8 / 639）
 *
 * GitHub App 的 user token 8 小时就过期。此前只有三处会续期：冷启动（到期时才续，见
 * `AccountRenewal.renewIfNeeded`）、账号健康检查（`AccountChecks`）、消息与首页的读路径
 * （`messages/source/RequestRenewal.kt`）。其余全部直连引擎 —— 仓库、搜索、个人页、下载、
 * git 推拉、消息的**写**操作撞上 401 就直接失败，用户得重启 App 或进一次账号页才能整体恢复。
 *
 * 闸门放在 `RustBridge` 里所有带令牌的调用**下面一层**（`api()` 包装），于是「401 → 续期 → 重试」
 * 对每一个调用方都成立，而调用方一行都不用改。
 *
 * ## 什么算「凭据被拒」
 *
 * - **401 且响应像 GitHub 的**（[isGitHubUnauthorized]）。代理 / 门户回的 401 不算 ——
 *   续期救不了它，重试也只是再撞一次（与 `AccountChecks` 同一条纪律）。
 * - **git 的 `AUTH_FAILED`**（[isGitAuthFailure]）：libgit2 不给 HTTP 响应体，只有这一个稳定码。
 *
 * 403 / 404 / 5xx 一律不算：403 是权限或限流，续期换不出权限。
 *
 * ## 边界
 *
 * - **最多重试一次**：续期后仍被拒就是令牌真被吊销了，再打只是 hammering。
 * - **续期按账号单飞**（`AccountRenewal`）：并发撞 401 的调用方排队等同一枚新令牌，不会把一次性
 *   refresh token 消耗两次。
 * - **续期失败后退避** [FAILURE_BACKOFF_MS]：refresh token 已死 / 断网时，后续调用不再逐个去续。
 * - **找不到账号就不续**（[Refresher] 的实现）：仓库级凭据、被删账号的令牌都不是账号会话，
 *   不该被换成别人的令牌。
 * - **写操作也重试**：401 是「没通过认证」，请求一定没有被执行，重放没有副作用。
 *   （5xx / 超时 / 网络类失败仍然不重试 —— 那些可能已经执行过了。）
 * - 调用方被取消时**不续、不重试**，原样交回第一次的结果。
 */
object AuthGate {

    /** 续期端口：给 (host, token) 找一枚可用的新令牌；给不出返回 null。 */
    fun interface Refresher {
        /**
         * @param host 账号的 host；git 操作拿不到 host 时为 null
         * @param token 这次调用实际用的那枚令牌
         * @return 新令牌（与 [token] 不同才作数）；null = 续不了 / 这枚令牌不该续
         */
        suspend fun refresh(host: String?, token: String): String?
    }

    @Volatile
    private var refresher: Refresher? = null

    /** 装上续期端口（`BranchbaseApp.onCreate` 装一次；没装时闸门只做「不重试」）。 */
    fun install(refresher: Refresher) {
        this.refresher = refresher
    }

    /**
     * 续期失败后的退避窗口：同一枚令牌在这段时间内不再尝试续期。
     *
     * 没有它，refresh token 已死（或断网）时，每一个撞 401 的调用都会去 POST 一次
     * `/login/oauth/access_token` —— 页面一次要发四五个请求，就是四五个无谓的请求。
     */
    internal const val FAILURE_BACKOFF_MS: Long = 30_000L

    /** 时钟（单测可换）。 */
    internal var now: () -> Long = { System.currentTimeMillis() }

    /** 令牌指纹 → 上一次续期失败的时刻。 */
    private val failures = ConcurrentHashMap<String, Long>()

    /** 复位（单测用）。 */
    internal fun reset() {
        refresher = null
        failures.clear()
        SupersededTokens.clear()
    }

    /**
     * 给这枚令牌换一枚新的（经 [Refresher]）；拿不到 / 退避期内返回 null。
     *
     * 「续期」本身由 `AccountRenewal` 按账号单飞完成，这里只管**什么时候不该再试**。
     */
    suspend fun refresh(host: String?, token: String): String? {
        if (token.isBlank()) return null
        val port = refresher ?: return null
        val key = AccountChecks.fingerprint(token)
        val failedAt = failures[key]
        if (failedAt != null && now() - failedAt < FAILURE_BACKOFF_MS) return null
        val fresh = port.refresh(host, token)
        if (fresh == null || fresh == token) {
            val first = failedAt == null
            failures[key] = now()
            if (first) {
                Logger.net(
                    "凭据被拒后续期未果（${AccountChecks.fingerprint(token)}），" +
                        "${FAILURE_BACKOFF_MS / 1000} 秒内不再尝试",
                    "Account",
                )
            }
            return null
        }
        failures.remove(key)
        return fresh
    }

    /** 引擎的原始返回是否说明「凭据被拒」（纯函数）。 */
    internal fun isCredentialRejected(raw: String?): Boolean =
        isGitHubUnauthorized(raw) || isGitAuthFailure(raw)

    /** 401，且响应体像 GitHub 自己回的（纯函数）。 */
    internal fun isGitHubUnauthorized(raw: String?): Boolean =
        engineErrorStatus(raw) == 401 && AccountStore.looksLikeGitHub(raw.orEmpty())

    /** git 引擎给的稳定码 `AUTH_FAILED`（纯函数）。 */
    internal fun isGitAuthFailure(raw: String?): Boolean =
        (parseEngineErrorCode(raw) as? EngineErrorCode.Coded)?.code == EngineCodes.AUTH_FAILED

    /**
     * 闸门本体：发一次；被拒就续期，用新令牌**再发一次**。
     *
     * @param rejected 第一次的结果算不算「凭据被拒」
     * @param request 真正发请求的那一段，参数是这次该用的令牌
     */
    internal suspend fun <T> call(
        host: String?,
        token: String,
        rejected: (T) -> Boolean,
        request: suspend (String) -> T,
    ): T {
        val first = request(token)
        if (token.isBlank() || !rejected(first)) return first
        // 续期要读账号表（KeyStore 解密）并发网络：离开调用方的线程；调用方被取消时不等它，
        // 原样交回第一次的结果 —— 与「阻塞的 JNI 调用在取消后照样返回」一致。
        val fresh = try {
            withContext(NonCancellable + Dispatchers.IO) { refresh(host, token) }
        } catch (_: CancellationException) {
            null
        }
        if (fresh == null || fresh == token || !currentCoroutineContext().isActive) return first
        return request(fresh)
    }
}

/**
 * 本进程里**被换掉的旧令牌** → 账号 id。
 *
 * 界面上的令牌常常是 `remember` 住的一份：`val token = remember { AccountStore.currentToken(context) }`。
 * 续期之后账号表里换了新令牌，这些地方手里的旧令牌会一直 401 到页面重建为止。闸门拿到一枚
 * 「表里已经没有了」的令牌时来这里问：它是不是本进程刚换掉的？是的话直接给账号表现在那枚，
 * **不发请求**（旧令牌对应的 refresh token 早被消费了，再续只会失败）。
 *
 * 只认本进程换掉的：重启之后表里没有的令牌就是不相干的令牌（仓库级凭据、已删账号），不碰。
 * 键用完整 SHA-256 —— 撞键会把一次调用换成**另一个账号**的身份，宁可多花几个字节。
 */
internal object SupersededTokens {

    private const val MAX_ENTRIES = 64

    private val map = ConcurrentHashMap<String, String>()

    /** 记一笔：[oldToken] 已被 [accountId] 这个账号换掉。 */
    fun note(oldToken: String, accountId: String) {
        if (oldToken.isBlank()) return
        // 只为在途的调用方服务，条目本身没有保留价值：满了就整体清掉
        if (map.size >= MAX_ENTRIES) map.clear()
        map[keyOf(oldToken)] = accountId
    }

    /** 这枚令牌是被哪个账号换掉的（不是本进程换掉的返回 null）。 */
    fun accountIdOf(token: String): String? = map[keyOf(token)]

    fun clear() = map.clear()

    private fun keyOf(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }
}
