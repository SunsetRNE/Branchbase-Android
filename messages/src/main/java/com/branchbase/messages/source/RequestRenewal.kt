package com.branchbase.messages.source

import com.branchbase.messages.HttpResult
import com.branchbase.messages.MessageSession

/**
 * 一次请求 + 401 时的自愈（规格 `docs/specs/messages-module-design.md` §4 第一行）。
 *
 * ## 为什么六类数据源共用这一份
 *
 * 令牌 8 小时过期；冷启动续期的那一刻旧令牌立刻作废 —— 与首页并行取数的请求落在
 * 那个窗口里就会撞 401（2.2.8 起冷启动按到期时间续期，这个窗口小得多，但仍在）。M3 之前只有主列表那一路会「按账号单飞续期 → 重试一次」，
 * 预览 / 富化 / 安全告警 / run 解析各自直连引擎，撞上就各自失败，而 `消息守护` 日志里看不到。
 * 现在它们都经过这里：**同一个策略实现只有一份**，401 自愈不再只对 `/notifications` 成立。
 *
 * 2.2.8 / 639 起引擎桥接层下面还有一道闸门（`AuthGate`）：401 先在那里续期重试一次，
 * 成功的话这里看到的已经是 200。这里保留原样作为第二道 —— 闸门续不了时（退避期内 / 找不到账号）再试一次。
 *
 * ## 边界
 *
 * - 只在 401 时续期，**最多重试一次**（续期后仍 401 = 令牌被吊销，再打只是 hammering）；
 * - 续回来的还是同一枚令牌时不重试（那只会再 401 一次）；
 * - 写操作不走这里（重放有副作用 —— 规格 §4「写操作不重试」）；
 * - 5xx / 传输层的有限重试也不在这里：它在 [ReadPolicy] 里、且**只对幂等 GET** 生效（401 不走那条）。
 */
internal data class RenewedRequest(val result: HttpResult, val retried: Boolean)

/** [seenToken] 是这一轮实际用的那枚；端口按账号单飞续期，续不了返回 `null`。 */
internal suspend fun requestWithRenew(
    session: MessageSession,
    request: suspend () -> HttpResult,
): RenewedRequest {
    val seenToken = session.token
    var result = request()
    if (result.status == 401) {
        val renewed = session.renew(seenToken)
        if (renewed != null && renewed != seenToken) {
            result = request()
            return RenewedRequest(result, retried = true)
        }
    }
    return RenewedRequest(result, retried = false)
}
