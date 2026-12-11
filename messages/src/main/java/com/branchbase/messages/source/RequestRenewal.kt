package com.branchbase.messages.source

import com.branchbase.messages.HttpResult
import com.branchbase.messages.MessageSession

/**
 * 一次请求 + 401 时的自愈（规格 `docs/specs/messages-module-design.md` §4 第一行）。
 *
 * ## 为什么六类数据源共用这一份
 *
 * 令牌 8 小时过期，而每次冷启动的无条件续期会让旧令牌立刻作废 —— 与首页并行取数的请求落在
 * 那个窗口里就会撞 401。M3 之前只有主列表那一路会「按账号单飞续期 → 重试一次」，
 * 预览 / 富化 / 安全告警 / run 解析各自直连引擎，撞上就各自失败，而 `消息守护` 日志里看不到。
 * 现在它们都经过这里：**同一个策略实现只有一份**，401 自愈不再只对 `/notifications` 成立。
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
