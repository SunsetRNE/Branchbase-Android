package com.branchbase.core

import android.content.Context
import com.branchbase.cache.sharedMemoryCache
import com.branchbase.ui.notification.NotifSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 当前活动账号的会话快照 —— **全进程唯一真源**。
 *
 * @param accountId 账号表里的稳定 id（缓存命名空间、单飞续签的锁键都用它）
 * @param login 登录名（只用于显示 / 日志；**不要**拿它当隔离键，同一 login 可能有两枚账号）
 * @param host 企业版域名（拼 API / 网页地址）
 * @param session 会话 JSON（`{"host":…,"token":{…},"user":{…}}`）
 */
data class ActiveSession(
    val accountId: String,
    val login: String,
    val host: String,
    val session: String,
) {
    /** 会话里的 access token（空串 = 会话损坏 / 已登出）。 */
    val token: String get() = AccountStore.accessTokenOf(session)
}

/**
 * 从账号表 + 当前 id 推出活动会话（**纯函数，有单测**）。
 *
 * 注意这里**不读** 401 之前的 `CredentialVault.ID_SESSION`：那份单账号会话是登录态的第二份
 * 真源，正是「切号脑裂 / 删号复活」的来源。旧键只在 [`AccountStore.migrateIfNeeded`] 里
 * 作为一次性的升级迁移源，迁移完即删。
 *
 * 判据见 [`AccountStore.pickCurrent`]。钉子：`MultiAccountSessionTest`。
 */
internal fun activeSessionOf(accounts: List<Account>, currentId: String?): ActiveSession? =
    AccountStore.pickCurrent(accounts, currentId)?.let { account ->
        ActiveSession(
            accountId = account.id,
            login = account.login,
            host = account.host,
            session = account.session,
        )
    }

/**
 * 活动会话的**发布者**：账号表是持久化真源，这里是它在进程内的唯一投影。
 *
 * ## 401 之前是什么样
 *
 * - 登录态有两份：`CredentialVault.ID_SESSION`（旧单账号键）与账号表；
 * - 切号靠 `Activity.recreate()` 让 `LoginViewModel` 从旧键重新读一遍；
 * - 续期散落在 `LoginViewModel.refreshSession`（启动时一次）与 `AccountRenewal`
 *   （401 时一次），两边各拿一份会话快照，并发时会把**一次性 refresh token 消耗两次**；
 * - 缓存键里没有账号维度，切号后可能读到上一个账号的私有仓库数据。
 *
 * 现在：**状态一变，[active] 变一次**。`LoginViewModel` 只做观察者，根组合按
 * `key(accountId)` 重建 UI 树，缓存按 `accountId` 命名空间隔离，续期按 `accountId` 单飞
 * （见 `AccountRenewal`）。
 *
 * ## 调用约定
 *
 * - 启动 / 首次组合：`ensureLoaded(context)`（幂等）；
 * - 登录成功：`refresh(context)`（`AccountStore.add` 已写完账号表）；
 * - 切号：`switchTo(context, id)`；删号：`removeAccount(context, id)`；
 * - 续期 / 资料回写等「同一账号的会话换了」：`onSessionUpdated(context, id)`；
 * - 登出：`signOut(context)`（把 `current_account` 写成空串 = 显式不选，账号记录保留）。
 *
 * 钉子：`MultiAccountSessionTest`。
 */
object SessionRepository {

    /** 未登录 / 已登出时的缓存命名空间（与任何 `acc-*` id 都不冲突）。 */
    const val GUEST_SCOPE = "guest"

    private val _active = MutableStateFlow<ActiveSession?>(null)

    /** 当前活动会话（`null` = 未登录 / 已登出）。 */
    val active: StateFlow<ActiveSession?> = _active.asStateFlow()

    @Volatile
    private var loaded = false

    /** 幂等初始化：首次组合时把账号表读成活动会话，并顺手退役旧单账号键。 */
    fun ensureLoaded(context: Context) {
        if (loaded) return
        refresh(context)
        // 升级期一次性清理：老版本每次切号都会把当前会话镜像进 ID_SESSION。账号表已经存在时
        // 它只是第二份 token（还可能被误当成「还有登录」）—— 读到就删，只做一次。
        if (AccountStore.accounts(context).isNotEmpty() &&
            CredentialVault.get(context, CredentialVault.ID_SESSION) != null
        ) {
            CredentialVault.remove(context, CredentialVault.ID_SESSION)
        }
    }

    /**
     * 重读账号表并发布（会触发 `AccountStore.migrateIfNeeded`：升级期把旧单账号会话迁成账号）。
     *
     * 兜底结果写回 `current_account`：账号表里有账号而 `current_account` 指向失效 id 时，
     * 不走这一步的话「界面显示的账号」与「下次启动选中的账号」会长期不一致。
     */
    fun refresh(context: Context) {
        loaded = true
        val accounts = AccountStore.accounts(context)
        val currentId = AccountStore.currentId(context)
        val next = activeSessionOf(accounts, currentId)
        if (next != null && next.accountId != currentId) {
            AccountStore.setCurrentId(context, next.accountId)
        }
        _active.value = next
    }

    /** 切号：写 `current_account` → 清账号相关的内存态 → 重新发布。 */
    fun switchTo(context: Context, accountId: String): Boolean {
        val previous = _active.value
        if (!AccountStore.switchTo(context, accountId)) return false
        if (previous?.accountId != accountId) invalidateAccountScoped(context, previous?.host)
        refresh(context)
        return true
    }

    /** 续期 / 资料回写：只有当前账号的会话变化才需要重新发布。 */
    fun onSessionUpdated(context: Context, accountId: String) {
        if (_active.value?.accountId != accountId) return
        refresh(context)
    }

    /**
     * 删号：删账号表记录 + 清旧单账号键（[AccountStore.remove] 内）→ 重新发布活动会话。
     *
     * 删掉的是当前账号时，还要清掉它留在进程内的缓存（否则下一个账号可能先看到
     * 上一个账号的私有数据一瞬）。
     */
    fun removeAccount(context: Context, accountId: String): Boolean {
        val previous = _active.value
        if (!AccountStore.remove(context, accountId)) return false
        if (previous?.accountId == accountId) invalidateAccountScoped(context, previous.host)
        refresh(context)
        return true
    }

    /**
     * 登出：**不选任何账号**（账号记录仍留在账号表里，用户再登录时更新那一条）。
     *
     * `current_account` 写空串而不是删键 —— 见 [`AccountStore.currentId`] 的两种空值语义。
     */
    fun signOut(context: Context) {
        val previous = _active.value
        AccountStore.setCurrentId(context, "")
        CredentialVault.remove(context, CredentialVault.ID_SESSION)
        if (previous != null) invalidateAccountScoped(context, previous.host)
        _active.value = null
    }

    /**
     * 缓存命名空间：当前账号 id（未登录 = [GUEST_SCOPE]）。
     *
     * 缓存层（`SearchCacheManager`）用它给每个 key 加前缀：切号后**旧的私有数据不会再命中**，
     * 不需要逐页清缓存，也不会因为「忘了清」而串号。
     */
    fun cacheScope(): String = _active.value?.accountId ?: GUEST_SCOPE

    /**
     * 切号 / 删号 / 登出时清掉**进程内**与账号绑定的状态。
     *
     * - 通知快照：里面是上一个账号的未读列表（`NotifSnapshot.clear()` 此前 0 调用）；
     * - L1 缓存：key 已按账号命名空间隔离，这里再清一次只是让旧账号的数据立刻离开内存；
     * - 网页会话 Cookie：GitHub 网页端点认 Cookie 而不认 token，不清就会「新账号看到旧会话」。
     *
     * 磁盘 L2 不清：key 带命名空间，旧账号的数据读不到，留着还能在该账号切回来时命中。
     */
    private fun invalidateAccountScoped(context: Context, host: String?) {
        NotifSnapshot.clear()
        sharedMemoryCache.clear()
        val cleanHost = host?.takeIf { it.isNotBlank() } ?: "github.com"
        // CookieManager 在纯 JVM 单测里不可用（android.jar 空壳）；生产路径不该因为清 Cookie 失败而崩
        runCatching { GithubWebSession.clear(context, cleanHost) }
    }
}
