package com.branchbase.core

import android.content.Context
import com.branchbase.ui.auth.OAuthCredentials
import com.branchbase.ui.log.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * 用 **refresh token** 换一枚新的 access token —— 按账号**单飞**。
 *
 * ## 为什么需要它（1.1.6）
 *
 * GitHub App 的 user token 是有期限的（到期后 `/user` 一律回 `401 Bad credentials`），
 * 但它**同时给了一枚 refresh token**：这枚 401 与「令牌被吊销」在表面上完全一样，
 * 而结论却完全相反 —— 前者用户什么都不用做（甚至不该被打扰），后者必须重新登录。
 *
 * ## 为什么必须单飞（2.0.0 / 401）
 *
 * GitHub 的 refresh token 是**一次性**的：用一次就作废，响应里给一枚新的。
 * 401 之前有**两条**续期入口各拿一份会话快照：
 *
 * - `LoginViewModel.init` 启动时续一次；
 * - `AccountChecks` 在 `/user` 返回 401 后再续一次（首页取数与账号检查经常同时发生）。
 *
 * 两边并发时，同一枚 refresh token 会被 POST 两次：先到的那次成功并拿到新令牌，
 * 后到的那次 400/401 失败 —— 而失败方往往**后写**账号表，把旧会话（含已作废的
 * refresh token）又写回去。下一次冷启动就再也续不出来，只能重新登录。
 *
 * 现在同一 `accountId` 的续期串行化，并且排队者在拿到锁之后**先看令牌有没有已经被换掉**：
 * 换掉了就直接返回新令牌，不再发第二个请求（也就不再消耗第二枚 refresh token）。
 * 不同账号各有一把锁，互不阻塞。
 *
 * ## 这里只做三件事
 *
 * 1. 记录里有 refresh token → 换一枚新的（`POST /login/oauth/access_token`，`grant_type=refresh_token`）；
 * 2. 把新会话**比较后**写回账号表（表里仍是这次续期所基于的那枚令牌才写）并通过 [SessionRepository] 发布
 *    （原先还要同步旧单账号键，401 起旧键退役）；
 * 3. 把成功 / 跳过 / 失败都写进日志 —— 这一条以前是**黑洞**，日志里连「试过续期」都看不到。
 *
 * ## 什么时候**主动**续期（2.2.8 / 638）
 *
 * 启动那条路以前是**无条件**续的：每次冷启动都消耗一枚一次性 refresh token，并把当前
 * access token 立刻作废 —— 与首页并行取数的请求落在那个窗口里就撞 401（消息模块的注释
 * 直接写着「撞 401 是常态」），而 POST 成功到落盘之间进程若被杀，新 refresh token 就丢了。
 * 现在令牌段里记着**绝对到期时刻** `expires_at`（拿到令牌那一刻由 `expires_in` 折算）：
 * 没到期就不续（[renewIfNeeded]）。撞 401 之后的被动续期不受影响 —— 两条路共用同一个单飞。
 *
 * 钉子：`SingleFlightRefreshTest`（并发 N 次只发一个请求、不同账号互不阻塞、
 * 已被别人换新时零请求直接返回）、`AccountRenewalTest`（`needsRenewal` / `stampExpiry` / `swapToken`）。
 */
object AccountRenewal {

    /** 日志里原文截断长度（与 `AccountChecks` 的 RAW_MAX 同口径：够定位，不至于刷屏）。 */
    private const val RAW_MAX = 200

    /**
     * 临期窗口：离到期不足这么久就当作「该续了」。
     *
     * 覆盖两样：设备时钟的误差（`expires_at` 与现在的比较用的是同一只钟，但中途可能被校准），
     * 以及一次续期请求本身的往返 —— 等到真的过期再续，会让这段时间里的请求先吃一轮 401。
     */
    const val SKEW_MS: Long = 5 * 60 * 1000L

    private const val EXPIRES_IN = "expires_in"
    private const val EXPIRES_AT = "expires_at"

    /**
     * 每个账号一把续期锁。
     *
     * 用 `accountId` 而不是 `login`：同一 login 可能同时存在 OAuth 与 PAT 两条记录
     * （见 [AccountStore.indexOfSameIdentity]），它们的 token 是两枚，不能共用一把锁。
     */
    private val locks = ConcurrentHashMap<String, Mutex>()

    internal fun lockFor(accountId: String): Mutex = locks.computeIfAbsent(accountId) { Mutex() }

    /**
     * 续期所需的「外部世界」：账号表 / 网络 / 写回。
     *
     * 抽成接口是为了让单飞逻辑能在**纯 JVM 单测**里驱动（本机跑不了 Android 的
     * RustBridge / KeyStore，见 `SingleFlightRefreshTest`）。
     */
    internal interface IO {
        fun account(accountId: String): Account?
        suspend fun request(host: String, refreshToken: String): String

        /**
         * 把新会话写回账号表，**只在这枚令牌仍是表里那一枚时才写**（比较后写入）。
         *
         * @param expectedToken 这次续期所基于的 access token
         * @return false = 没写：账号已不在表里，或表里已经是另一枚令牌（续期在途时用户重新登录了）
         */
        fun save(accountId: String, session: String, expectedToken: String): Boolean
    }

    /** 生产实现：账号表 + Rust 引擎 + 发布。 */
    private class AndroidIO(context: Context) : IO {
        private val app = context.applicationContext

        override fun account(accountId: String): Account? = AccountStore.byId(app, accountId)

        override suspend fun request(host: String, refreshToken: String): String {
            val credentials = OAuthCredentials(host = host)
            // RustBridge 是阻塞调用：必须离开主线程（旧实现在 viewModelScope 里直接调，是主线程网络）
            return withContext(Dispatchers.IO) {
                RustBridge.refreshToken(
                    clientId = credentials.clientId,
                    host = host,
                    refreshToken = refreshToken,
                )
            }
        }

        override fun save(accountId: String, session: String, expectedToken: String): Boolean {
            val written = AccountStore.updateSession(app, accountId, session, expectedToken)
            // 活动会话的发布方只此一处：界面/缓存/单飞都从 SessionRepository 读同一份。
            // 没写进去就不发布 —— 表里的变化是别人做的，那个人自己会发布。
            if (written) SessionRepository.onSessionUpdated(app, accountId)
            return written
        }
    }

    /**
     * 尝试续期。成功返回**新的 access token**（同时已把会话写回账号表），失败返回 null。
     *
     * 绝不抛出：续期是「顺手救一下」，它失败不该让一次账号检查崩掉 —— 调用方拿到 null
     * 就照原结论走（并能在日志里看到为什么没救回来）。
     *
     * @param account 调用方手里的账号快照（它的 `token` 就是「调用方以为的当前令牌」；
     *                若账号表里已经是另一枚，说明别人刚续过，这里不会再发请求）
     */
    suspend fun renew(context: Context, account: Account): String? =
        renewWith(AndroidIO(context), account.id, account.token)

    /**
     * 只在**该续的时候**续（冷启动用）：令牌已到期 / 临期 / 到期时间未知才发请求。
     *
     * 返回值与 [renew] 相同（null = 没续：不需要，或续不了）。
     */
    suspend fun renewIfNeeded(context: Context, account: Account, nowMs: Long = System.currentTimeMillis()): String? {
        if (!needsRenewal(account.session, nowMs)) {
            // 每次冷启动一行：让人能在日志里回答「这次启动到底续没续、为什么」
            val why = when (val expiry = AccountStore.tokenExpiryOf(account.session)) {
                is AccountStore.TokenExpiry.At -> "令牌未到期（还剩 ${(expiry.atMs - nowMs) / 60_000L} 分钟）"
                else -> "令牌签发时没有有效期"
            }
            Logger.net("续期跳过：${account.login}@${account.host} $why", "Account")
            return null
        }
        return renew(context, account)
    }

    /**
     * 这份会话现在该不该**主动**续期（纯函数，有单测）。
     *
     * | 会话 | 结论 | 为什么 |
     * |---|---|---|
     * | 没有 refresh token（PAT / 旧会话） | 不续 | 续不了，只能重新登录 |
     * | 没有 `expires_at`（升级前的老会话） | **续** | 到期时间未知；续一次就把时间学回来了 |
     * | `expires_at` 是 `null`（签发时没有 `expires_in`） | 不续 | 令牌不过期 |
     * | `expires_at` 在临期窗口内 / 已过去 | **续** | [SKEW_MS] |
     */
    internal fun needsRenewal(session: String, nowMs: Long): Boolean {
        if (AccountStore.refreshTokenOf(session).isBlank()) return false
        return when (val expiry = AccountStore.tokenExpiryOf(session)) {
            AccountStore.TokenExpiry.Unknown -> true
            AccountStore.TokenExpiry.Never -> false
            is AccountStore.TokenExpiry.At -> nowMs >= expiry.atMs - SKEW_MS
        }
    }

    /**
     * 给**刚签发**的会话记上绝对到期时刻（纯函数，有单测）；已有 `expires_at` 的原样返回。
     *
     * 只用于登录 / 重新授权拿到的会话。启动恢复手里的快照**不能**过这里：
     * 它早就签发了，按「现在 + expires_in」补算会把一枚快过期的令牌说成还能再活 8 小时。
     */
    internal fun stampExpiry(session: String, nowMs: Long): String = runCatching {
        val root = JSONObject(session)
        val token = root.optJSONObject("token") ?: return@runCatching session
        if (token.has(EXPIRES_AT)) return@runCatching session
        token.put(EXPIRES_AT, expiryValue(token, nowMs))
        root.toString()
    }.getOrDefault(session)

    /** `expires_in`（秒）→ `expires_at`（epoch 毫秒）；没有 `expires_in` 就是「不过期」（JSON null）。 */
    private fun expiryValue(token: JSONObject, nowMs: Long): Any =
        if (token.has(EXPIRES_IN) && !token.isNull(EXPIRES_IN)) nowMs + token.optLong(EXPIRES_IN) * 1000L
        else JSONObject.NULL

    /**
     * 单飞续期的核心（**可单测**）：先查「是否已被别人换新」，再在**该账号的锁**里做二次检查与续期。
     *
     * @param seenToken 调用方快照里的令牌（空串 = 不知道，退化成「排队后直接续」）
     */
    internal suspend fun renewWith(io: IO, accountId: String, seenToken: String): String? {
        // 快路径（无锁）：别人已经续完，直接给新令牌 —— 一次网络都不发
        val fresh = io.account(accountId) ?: return null
        alreadyRenewed(fresh, seenToken)?.let { token ->
            Logger.net(
                "续期跳过：${fresh.login}@${fresh.host} 的令牌已被并发续期换新（单飞，未再消耗 refresh token）",
                "Account",
            )
            return token
        }
        return lockFor(accountId).withLock {
            // 二次检查：排队期间先到的那次可能已经把令牌换了
            val latest = io.account(accountId) ?: return@withLock null
            alreadyRenewed(latest, seenToken)?.let { token ->
                Logger.net(
                    "续期跳过：${latest.login}@${latest.host} 排到锁时令牌已被换新（单飞）",
                    "Account",
                )
                return@withLock token
            }
            val renewed = doRenew(io, latest)
            // 旧令牌被换掉了：记一笔，闸门（AuthGate）据此把「界面里 remember 住的那份旧令牌」
            // 映射到账号表现在那枚，而不必再发一次请求。
            if (renewed != null && renewed != latest.token) SupersededTokens.note(latest.token, accountId)
            renewed
        }
    }

    /**
     * 「调用方看到的令牌」与「账号表里现在的令牌」不一致时，返回表里的那枚（纯函数）。
     *
     * 两者相同 = 没有别人续过，需要真正去换；表里为空 = 会话本身有问题，交给后续判定。
     */
    private fun alreadyRenewed(current: Account, seenToken: String): String? {
        val now = current.token
        if (seenToken.isBlank() || now.isBlank() || now == seenToken) return null
        return now
    }

    /** 真正去换一次（调用方必须已持有该账号的锁）。 */
    private suspend fun doRenew(io: IO, account: Account): String? {
        // 428 曾在这里加过「debug 包早退、不自动续期」的临时护栏，用来绕开过期 `jniLibs`
        // 触发的 JNI SIGABRT。432 撤掉：根因是本地 .so 过期（已换回 CI 构建），护栏只覆盖
        // debug/dev/trial（release / perfBeta 一直在续期），还让单测里的续期路径全部变成 0 请求。
        // 缺符号的风险由 `RustBridge` 的 `UnsatisfiedLinkError → ENGINE_UNAVAILABLE` 兜住。
        val refresh = AccountStore.refreshTokenOf(account.session)
        if (refresh.isBlank()) {
            // 这一条也要打：日志里连「为什么没续期」都查不到的话，下次还是只能靠猜
            Logger.net(
                "续期跳过：${account.login}@${account.host} 没有 refresh token（PAT 或旧会话），只能重新登录",
                "Account",
            )
            return null
        }

        val raw = io.request(account.host, refresh)
        if (raw.startsWith("ERROR:") || raw.isBlank()) {
            Logger.net(
                "POST /login/oauth/access_token（refresh_token）→ 失败：${raw.removePrefix("ERROR:").take(RAW_MAX)}",
                "Account",
            )
            return null
        }

        // GitHub 的续期响应就是一份 token JSON（`{"access_token":…,"refresh_token":…,"expires_in":…}`），
        // 形状与交换授权码时一致 —— 所以能直接换掉会话里的 token 段，user / host 全留着。
        val session = swapToken(account.session, raw)
        if (session == null) {
            Logger.net("续期响应装不进会话（形状不认识）：${raw.take(RAW_MAX)}", "Account")
            return null
        }
        val token = AccountStore.accessTokenOf(session)
        if (token.isBlank()) {
            Logger.net("续期响应里没有 access_token：${raw.take(RAW_MAX)}", "Account")
            return null
        }

        if (!io.save(account.id, session, account.token)) {
            // 写回落空：续期在途时用户重新登录了同一个账号（表里已是另一枚令牌），或账号被删。
            // 以表里现在那枚为准 —— 绝不把旧令牌链上续出来的令牌盖到刚登录的会话上。
            val now = io.account(account.id)?.token?.takeIf { it.isNotBlank() && it != account.token }
            Logger.net(
                "续期成功但未写回：${account.login}@${account.host} 的会话在途被换过" +
                    "（表里 tok=${now?.let { AccountChecks.fingerprint(it) } ?: "无"}），以表里为准",
                "Account",
            )
            return now
        }
        Logger.net(
            "POST /login/oauth/access_token（refresh_token）→ 200，新 tok=${AccountChecks.fingerprint(token)}" +
                "（旧 tok=${AccountChecks.fingerprint(account.token)}）",
            "Account",
        )
        return token
    }

    /**
     * 把续期拿到的 token JSON 装回会话（纯函数，有单测）。
     *
     * 形状：保留会话里的一切（`host` / `user` / `scopes`…），只替换 `token` 段 ——
     * 与 `LoginViewModel` 的登录成功分支同一套做法。
     *
     * 拿到的 JSON 里没有 `access_token` 就返回 null（宁可当作没续成，也不写一份空 token 进账号表）。
     *
     * 顺手把响应里的 `expires_in` 折成绝对到期时刻 `expires_at`（[stampExpiry] 同一套）——
     * 续期是唯一「现在就知道这枚新令牌什么时候到期」的地方。
     */
    internal fun swapToken(session: String, tokenJson: String, nowMs: Long = System.currentTimeMillis()): String? {
        val token = runCatching { JSONObject(tokenJson) }.getOrNull() ?: return null
        if (token.optNonNullString("access_token").isBlank()) return null
        token.put(EXPIRES_AT, expiryValue(token, nowMs))
        val root = runCatching { JSONObject(session) }.getOrNull() ?: JSONObject()
        return runCatching { root.put("token", token).toString() }.getOrNull()
    }
}
