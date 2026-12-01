package com.branchbase.ui.auth

import java.security.SecureRandom

/**
 * OAuth 流程意图。
 *
 * 它回答「这次登录是为了什么」，而不是「登录成功没有」：同一个 `LoggedIn` 结果落到
 * 不同入口时的收尾不同（新增账号要把标记清掉、普通登录要进入主界面）。
 */
enum class OAuthIntent {
    /** 未登录时的正常登录。 */
    SIGN_IN,

    /** 已登录账号页的「添加账号」。 */
    ADD_ACCOUNT,
}

/**
 * 一次 OAuth Device Flow 的**本地事务**。
 *
 * [deviceCode] 是轮询凭证，只在内存里；[userCode] 展示给用户；[expiresAtMs] 由
 * GitHub 的 `expires_in` 与本机 10 分钟上限取小。
 */
data class PendingOAuth(
    val flowId: String,
    val intent: OAuthIntent,
    val userCode: String,
    val verificationUri: String,
    val intervalSec: Long,
    val expiresAtMs: Long,
)

/**
 * OAuth Device Flow 的状态机（纯 Kotlin，可 JVM 单测）。
 *
 * ## 它防的是什么
 *
 * Device Flow 没有浏览器回跳，所以「`state` 参数防 CSRF」在形式上不适用；但同一类
 * 问题换了个入口：
 *
 * 1. **过期仍在轮询** —— 设备码 15 分钟后失效，旧实现会一直拿一个死码打 GitHub；
 * 2. **取消后的迟到结果** —— 用户返回上一步，上一轮协程的下一次轮询才成功；若不加
 *    流标识，它会把用户在一个已经放弃的流程里登录进去；
 * 3. **重复消费** —— 同一个设备码只应换一次 token（GitHub 侧也是一次性）；
 * 4. **无意图的登录** —— 已登录时只有「添加账号」能开新流程，否则拒绝。
 *
 * `flowId` 是本地 256-bit 随机数：不发给 GitHub，只用来把「用户当前看到的这一轮」与
 * 「后台协程手里的那一轮」对上。它不是 `state` 的替代品（Device Flow 不需要 `state`），
 * 而是它的等价物 —— 单次消费、过期即弃、取消即清。
 *
 * ## 线程模型
 *
 * ViewModel 在主线程调用；轮询协程也在主线程恢复，但 JNI 调用在 IO 线程。所有读写
 * 都走同一把锁，`deviceCode` 在消费 / 取消 / 过期时立即从状态机里抹掉，避免它被
 * 后续轮询继续使用。
 */
class OAuthStateMachine(
    private val now: () -> Long = System::currentTimeMillis,
    private val randomBytes: () -> ByteArray = {
        ByteArray(32).also { SecureRandom().nextBytes(it) }
    },
) {

    companion object {
        /** 本机对一次登录流程的硬上限：GitHub 的设备码是 15 分钟，这里取更短的 10 分钟。 */
        const val TTL_MS: Long = 10 * 60 * 1000L

        /** 轮询最小间隔（GitHub 返回的 `interval` 通常就是 5s）。 */
        const val MIN_INTERVAL_SEC: Long = 5L
    }

    private val lock = Any()
    private var pending: PendingOAuth? = null
    private var deviceCode: String? = null

    /**
     * 已登录时是否允许开新流程。
     *
     * 已登录还发起登录，只有一种合法解释：用户在账号页点了「添加账号」。其余情况
     * （例如某个残留界面 / 深链重新拉起登录）一律拒绝 —— 这正是「拒绝已登录态无意图回调」
     * 在 Device Flow 下的落法。
     */
    fun canBegin(intent: OAuthIntent, loggedIn: Boolean): Boolean =
        !loggedIn || intent == OAuthIntent.ADD_ACCOUNT

    /**
     * 开始一轮流程。已有未完成流程时**替换**它（用户点「重试」就是重新开一轮）。
     *
     * @param expiresInSec GitHub 返回的设备码有效期
     */
    fun begin(
        intent: OAuthIntent,
        deviceCode: String,
        userCode: String,
        verificationUri: String,
        expiresInSec: Long,
        intervalSec: Long,
    ): PendingOAuth = synchronized(lock) {
        val ttlFromServer = (expiresInSec.coerceAtLeast(1L)) * 1000L
        val flow = PendingOAuth(
            flowId = newFlowId(),
            intent = intent,
            userCode = userCode,
            verificationUri = verificationUri,
            intervalSec = intervalSec.coerceAtLeast(MIN_INTERVAL_SEC),
            expiresAtMs = now() + minOf(TTL_MS, ttlFromServer),
        )
        pending = flow
        this.deviceCode = deviceCode
        flow
    }

    /**
     * 这一轮是否仍可继续（未过期、未被替换、未被取消）。
     *
     * 纯查询：过期时会顺手清理，因此调用方看到 null 就应停止轮询并给「已过期」结论。
     */
    fun active(flowId: String): PendingOAuth? = synchronized(lock) {
        expireIfNeeded()
        pending?.takeIf { constantTimeEquals(it.flowId, flowId) }
    }

    /**
     * 取当前轮的轮询凭证（只在流程仍有效时返回）。
     *
     * 轮询协程每一轮都重新取一次，而不是把设备码拷进闭包 —— 注销 / 取消后这里立刻
     * 返回 null，下一次请求不会再用旧码。
     */
    fun deviceCodeFor(flowId: String): String? = synchronized(lock) {
        expireIfNeeded()
        val flow = pending ?: return null
        if (!constantTimeEquals(flow.flowId, flowId)) return null
        deviceCode
    }

    /** 距离过期的剩余毫秒；流程不在 / 已过期时为 null。 */
    fun remainingMs(flowId: String): Long? = synchronized(lock) {
        expireIfNeeded()
        val flow = pending ?: return null
        if (!constantTimeEquals(flow.flowId, flowId)) return null
        (flow.expiresAtMs - now()).coerceAtLeast(0L)
    }

    /**
     * 单次消费：只有持有当前 `flowId` 的调用方能拿到结果，且只能拿一次。
     *
     * 成功返回本轮事务并立即清掉设备码；返回 null 表示「这轮已过期 / 被取消 / 已被消费」，
     * 调用方**不得**把迟到的 token 写进会话。
     */
    fun consume(flowId: String): PendingOAuth? = synchronized(lock) {
        expireIfNeeded()
        val flow = pending ?: return null
        if (!constantTimeEquals(flow.flowId, flowId)) return null
        pending = null
        deviceCode = null
        flow
    }

    /** 取消（用户返回 / 退出登录 / 请求失败）。返回是否确实清掉了一轮流程。 */
    fun cancel(flowId: String? = null): Boolean = synchronized(lock) {
        val flow = pending
        val matched = flow != null && (flowId == null || constantTimeEquals(flow.flowId, flowId))
        if (matched) {
            pending = null
            deviceCode = null
        }
        matched
    }

    /** 无条件清空（登出 / 进程级重置）。 */
    fun clear() {
        synchronized(lock) {
            pending = null
            deviceCode = null
        }
    }

    private fun expireIfNeeded() {
        val flow = pending ?: return
        if (now() >= flow.expiresAtMs) {
            pending = null
            deviceCode = null
        }
    }

    /** 32 字节 = 256 bit，hex 编码 64 字符。 */
    private fun newFlowId(): String {
        val bytes = randomBytes()
        require(bytes.size >= 32) { "OAuth flowId 至少需要 256 bit" }
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** 常数时间比较：不因为前缀相同提前返回（flowId 不是密码，但同一类写法只该有一处）。 */
    private fun constantTimeEquals(a: String, b: String): Boolean {
        val x = a.toByteArray(Charsets.UTF_8)
        val y = b.toByteArray(Charsets.UTF_8)
        var diff = x.size xor y.size
        val n = minOf(x.size, y.size)
        for (i in 0 until n) {
            diff = diff or (x[i].toInt() xor y[i].toInt())
        }
        return diff == 0
    }
}
