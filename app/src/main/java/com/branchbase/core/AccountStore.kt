package com.branchbase.core

import android.content.Context
import androidx.annotation.StringRes
import com.branchbase.R
import org.json.JSONArray
import org.json.JSONObject

/**
 * 账号健康状态（检查结果）。
 *
 * 判定来源见 [AccountStore.checkStatusFromResponse]：
 * - [OK] 200；[INVALID] 401；[SUSPENDED] 403 且含 suspended；
 * - [FORBIDDEN] 403（其余：缺 scope / 细粒度密钥没给权限 / SAML 强制）；[LIMITED] 403/429 且含 rate limit；
 * - [UNREACHABLE] 网络异常（保留上一次结果）。
 */
enum class AccountStatus(
    @StringRes val labelRes: Int,
    /** **日志**专用的中文名（`AccountChecks` 的探测日志按约定固定中文，见 i18n 规范 §7）。 */
    val logLabel: String,
) {
    UNKNOWN(R.string.workflow_status_unknown, "未检查"),
    OK(R.string.account_status_ok, "正常"),
    INVALID(R.string.account_status_token_invalid, "令牌已失效"),
    SUSPENDED(R.string.account_status_suspended, "账号已被封禁"),

    /**
     * 令牌没问题、但**这个动作没权限**（GitHub 回 403）。
     *
     * 与 [INVALID] 必须分开：令牌过期 / 被吊销一律是 401；403 是缺 scope、细粒度密钥没给权限、
     * 组织 SAML 强制这类「重新登录也未必有用」的事 —— 把它说成「令牌已失效」，用户会去反复重登。
     */
    FORBIDDEN(R.string.account_status_forbidden, "权限不足"),
    LIMITED(R.string.account_status_rate_limited, "触发限流"),
    UNREACHABLE(R.string.account_status_unreachable, "无法连接"),
}

/** 认证方式。 */
enum class AuthKind(@StringRes val labelRes: Int) {
    OAUTH(R.string.auth_kind_oauth),
    PAT(R.string.auth_kind_pat),
    UNKNOWN(R.string.workflow_status_unknown),
}

/**
 * 本地账号。
 *
 * @param id 稳定标识（新增时生成，删除后不复用）
 * @param login GitHub 登录名 —— 本地仓库目录与任务记录都按它隔离
 * @param session 原始会话 JSON（OAuth 的 token 对象，或 PAT 包装），保持与既有代码兼容
 */
data class Account(
    val id: String,
    val login: String,
    val host: String = "github.com",
    val avatar: String? = null,
    val auth: AuthKind = AuthKind.OAUTH,
    val session: String = "",
    val addedAt: Long = 0L,
    val lastCheck: Long = 0L,
    val status: AccountStatus = AccountStatus.UNKNOWN,
) {
    /** 会话里的 access token（供 API 调用）。 */
    val token: String get() = AccountStore.accessTokenOf(session)

    /**
     * **实际用于渲染**的头像地址：快照优先，缺失时回落会话里的 `user.avatar_url`。
     *
     * [avatar] 是登录时抓下的快照，但它**不一定存在** —— 老版本单会话迁移成的账号
     * （见 `migrateIfNeeded`）没有这个字段，早期 PAT 登录也可能没写。会话里的
     * `user.avatar_url` 通常还在，所以这里必须兜一层：否则设置页账户卡、启动预热
     * 都拿不到地址，用户明明有头像却永远只看到首字母。
     */
    val avatarUrl: String?
        get() = avatar ?: AccountStore.avatarUrlOfSession(session)
}

/**
 * 多账号存储。
 *
 * 数据布局：
 * - `accounts`：JSON 数组，元素见 [Account]，**存 [CredentialVault]**（含全部 token）；
 * - `current_account`：当前账号 id（非凭据，留在 `branchbase` 首选项；空串 = 显式登出）；
 * - 旧单账号 `session`（[CredentialVault.ID_SESSION]）：**已退役**，只剩迁移与清理两个用途，
 *   见该常量的注释。登录态的唯一真源是账号表 + [SessionRepository]。
 *
 * 兼容迁移：首次读取时若 `accounts` 不存在（或还是空数组）而旧的单账号 `session` 还在，
 * 自动把它迁移成第一条账号，迁移完即删旧键。
 *
 * 删除语义：**只移除账号记录**。该账号的本地仓库（`repos/{login}/…`）与任务记录
 * 一律保留 —— 重新添加同 login 的账号后自动重新可见，其他账号始终看不到；
 * 但旧单账号键会被清掉（否则它会在下一次冷启动把账号「复活」）。
 */
object AccountStore {

    private const val KEY_CURRENT = "current_account"

    /** 未登录时的占位账号名，用于让任务/仓库在登录前也能落盘。 */
    const val GUEST_LOGIN = ""

    /**
     * 账号表是「读整表 → 改一条 → 写整表」，并发写会互相吞更新。
     *
     * 这不是理论风险：续期（`AccountRenewal`，401 起可能来自启动与账号检查两条路）与
     * 状态检查（`AccountChecks`）经常同时在跑 —— 一个写新 token、一个写 status，
     * 后写的那个把前者的整表快照盖回去，结果就是「续期成功了但 token 还是旧的」。
     * 锁只圈住读改写这几段（都是内存 + 一次密文库写的短临界区），不圈网络。
     */
    private val writeLock = Any()

    // ───────────────────────── 读取 ─────────────────────────

    /** 全部账号（按添加时间正序）。 */
    fun accounts(context: Context): List<Account> {
        migrateIfNeeded(context)
        // 账号 JSON 里有所有 token / refresh token —— 走 CredentialVault（旧明文会被迁移并删掉）
        val raw = CredentialVault.get(context, CredentialVault.ID_ACCOUNTS)
        val parsed = raw?.let { runCatching { JSONArray(it) }.getOrNull() }
        val out = ArrayList<Account>(parsed?.length() ?: 0)
        if (parsed != null) {
            for (i in 0 until parsed.length()) {
                val o = parsed.optJSONObject(i) ?: continue
                out += fromJson(o)
            }
        }
        val sorted = out.sortedBy { it.addedAt }
        snapshot = stripSessions(sorted) // 668：每次读都刷新主线程快照
        return sorted
    }

    /**
     * 当前账号（未登录 / 已登出返回 null）。
     *
     * 与 [SessionRepository] 用同一条判据（[pickCurrent]），所以「界面上的登录态」与
     * 「取 token 的那个人」不会各说各话 —— 这正是 401 之前脑裂的一半。
     */
    fun current(context: Context): Account? = pickCurrent(accounts(context), currentId(context))

    // ───────────────────────── 主线程快照（668） ─────────────────────────

    /**
     * 最近一次读 / 写账号表留下的快照，**不含会话**（token / refresh token 不留在内存里）。
     *
     * 设置页组合期要判断「是不是令牌登录」，原来直接 [current]：每次都把整张账号表从密文库解一遍
     * （KeyStore），返回首帧被拖到 100–199ms。界面改读这份快照（[cachedCurrent]），组合期不再碰
     * 凭据库；还没有快照时由调用方在 IO 线程补一次 [current]。
     *
     * [accounts] 每次读都刷新它，[save] 每次写成功都替换它 —— 账号表变了一定跟着变；当前账号 id
     * （[currentId]）不进快照，[cachedCurrent] 现读。
     */
    @Volatile private var snapshot: List<Account>? = null

    /** 主线程可读：账号表快照（**不含会话**）；没读过 / 凭据库已不可用时为 null。不碰凭据库。 */
    fun cachedAccounts(): List<Account>? = if (CredentialVault.unavailable) null else snapshot

    /** 主线程可读的当前账号（判据同 [current]，**不含会话**）；没有快照时为 null。不碰凭据库。 */
    fun cachedCurrent(context: Context): Account? = cachedAccounts()?.let { pickCurrent(it, currentId(context)) }

    /** 去掉会话的账号表（纯函数）：快照里不留 token / refresh token。 */
    internal fun stripSessions(accounts: List<Account>): List<Account> = accounts.map { it.copy(session = "") }

    /**
     * 当前账号 id（`null` = 从未写过 / 老数据；**空串 = 用户显式登出**）。
     *
     * 这两种「没有 id」必须分开：`null` 时 [pickCurrent] 回落到第一条账号（升级兜底），
     * 空串时表示「一个都不选」—— 否则登出后重启会把账号又选回来（删号复活同族问题）。
     */
    fun currentId(context: Context): String? = prefs(context).getString(KEY_CURRENT, null)

    /** 写当前账号 id（`""` = 显式登出；见 [currentId] 的两种空值语义）。 */
    fun setCurrentId(context: Context, id: String) {
        prefs(context).edit().putString(KEY_CURRENT, id).apply()
    }

    /** 按 id 取账号（不存在返回 null）。 */
    fun byId(context: Context, id: String): Account? = accounts(context).firstOrNull { it.id == id }

    /**
     * 当前账号的 login —— 仓库目录与任务隔离键。
     *
     * 未登录时返回 [GUEST_LOGIN]（空串），调用方无需判空即可拼路径。
     */
    fun currentLogin(context: Context): String = current(context)?.login ?: GUEST_LOGIN

    /** 当前账号的 access token（未登录返回空串）。 */
    fun currentToken(context: Context): String = current(context)?.token ?: ""

    // ───────────────────────── 写入 ─────────────────────────

    /**
     * 新增账号（**同 host + 同 login + 同登录方式**才算同一个账号，更新其 session；否则另记一条）。
     *
     * ## 为什么登录方式要参与身份判定（1.0.77 修）
     *
     * 原来只按 `login + host` 匹配，于是「已经用 OAuth 登录过，再用密钥登录同一个账号」会
     * **原地覆盖**那一条记录的 session —— 实测后果（用户报的「伪覆盖」）：
     *
     * - 账号列表里 OAuth 记录消失，只剩一条「PAT 令牌」，看起来像切换了登录方式；
     * - 但 OAuth 的 token 已经被丢掉，而下一次覆盖（比如刷新后再走一遍密钥登录）会把
     *   密钥那条也换掉 —— **两种登录方式无法共存**，且切换不可逆；
     * - 同一账号的本地仓库与任务按 **login** 隔离（不是按账号 id），所以两条记录指向同一份
     *   数据，共存不会把数据切成两半。
     *
     * 现在 [shouldReuse] 把 `auth` 也算进身份：同方式 = 同一条（token 刷新/重新授权走更新），
     * 不同方式 = **两条**，各自独立，用户可以在账号页切换或删除。
     *
     * ## 为什么不再重置检查结果
     *
     * 原来每次 add 都把 `lastCheck = 0 / status = UNKNOWN` 写死。而 [AccountChecks.isStale]
     * 以 `lastCheck` 判「结论是否陈旧」—— 于是**每次登录都会让「刚查过」的记录作废**，
     * 下次进设置页必然重探一遍（真机日志：启动探测 → 93 秒后再探一次）。现在保留原有的
     * `lastCheck` 与 `status`：token 若真失效，下一次探测/过期扫描自然会纠偏；
     * 只是换了登录方式这种「换了一枚 token」的情形由 [AccountChecks.isStale] 的时间窗口兜住。
     *
     * ## [baseToken]：这份会话是「刚拿到手的」还是「手里的一份快照」
     *
     * 登录 / 重新授权拿到的会话是**权威**的（[baseToken] 传 null）：表里是什么都该被它覆盖。
     * 而启动恢复时 `persistAccount` 手里那份是**读表那一刻的快照** —— 它在路上（补 `user` 要发一次
     * `/user`，最多 3 次）时，账号健康检查那一条路可能刚好续期成功并写回了新令牌；快照再写回去
     * 就把新 access token 连同新 refresh token 一起盖掉，而旧 refresh token 已被消费，
     * 下一次续期必然失败，用户只能重新登录。所以快照必须带 [baseToken]：
     * **表里的令牌已经不是它基于的那一枚，就整条不写**（见 [planUpsert] 的 `stale`）。
     *
     * @param baseToken 这份会话基于的那枚 access token；null = 权威写入，不做比较
     * @return 新账号；null = 不登记（login 为空，或快照过时且表里已没有对应记录）
     */
    fun add(
        context: Context,
        login: String,
        session: String,
        host: String = "github.com",
        avatar: String? = null,
        auth: AuthKind = AuthKind.OAUTH,
        makeCurrent: Boolean = true,
        baseToken: String? = null,
    ): Account? = synchronized(writeLock) {
        val currentId = prefs(context).getString(KEY_CURRENT, null)
        val planned = planUpsert(
            existing = accounts(context),
            login = login,
            session = session,
            host = host,
            avatar = avatar,
            auth = auth,
            now = System.currentTimeMillis(),
            makeCurrent = makeCurrent,
            currentId = currentId,
            baseToken = baseToken,
        ) ?: return null
        // 过时的快照：一个字节都不写（连 `current_account` 也不动），把表里现在那条原样交回去
        if (planned.stale) return planned.account
        save(context, planned.accounts)
        val account = planned.account
        // 首次登录取决于 plan；一个账号都没有时（首登）无条件成为当前，否则会「登录成功但没有当前账号」
        if (planned.makeCurrent || currentId == null) {
            setCurrentId(context, account.id)
        }
        return account
    }

    /**
     * [planUpsert] 的产物。
     *
     * @param added true = **新增了一条**，false = 更新了已有那条
     * @param makeCurrent 这次登录是否应当成为当前账号 —— 见 [planUpsert] 的「刷新态」说明
     * @param stale true = 这份会话是**过时的快照**（[planUpsert] 的 [baseToken] 与表里对不上）：
     *   [accounts] 原样返回、一个字节都不改，[account] 是表里现在那条
     */
    data class UpsertPlan(
        val account: Account,
        val accounts: List<Account>,
        val added: Boolean,
        val makeCurrent: Boolean,
        val stale: Boolean = false,
    )

    /**
     * 「这次登录该更新哪一条、列表变成什么样」（**纯函数，不碰 Context，有单测**）。
     *
     * 抽出来的理由：这是整个「伪覆盖」修复的**决策本体** —— 判错的代价是不可逆的
     * （旧 session 被丢掉就找不回来），而它原先埋在 `add` 的 I/O 之间，只能靠真机发现。
     * 现在 `add` 只剩「读 → [planUpsert] → 写」三件事。
     *
     * ## 「新增」与「刷新」的区分（[added] / [makeCurrent]）
     *
     * 同一个入口有两种意图，**不能混为一谈**（1.0.79 修「添加账号把用户登出」时立的规矩）：
     *
     * - **刷新态**（`makeCurrent = false`）：从账号页点「添加账号」进来，用户只想再登一个号，
     *   并不想离开当前账号。此时若把新号设为当前，会把用户从正在用的账号上顶下来；
     * - **首登态**（`makeCurrent = true`）：正常的登录入口，登完就该进主界面。
     *
     * 并且**刷新态下若这次登录命中的是「当前账号那条记录」，一律不切换** ——
     * 否则会出现「我只是重新授权一下，结果被切到另一个账号」这种莫名其妙的行为。
     *
     * ## [baseToken]：过时快照的闸门
     *
     * 非 null 时这次写入是「基于 [baseToken] 这枚令牌做了一件事，现在把结果写回去」。
     * 表里那条记录**不在了**（并发删号）或**已经是另一枚令牌**（并发续期 / 重新登录），
     * 就说明这份快照过时了：返回 `stale = true`（或表里没有记录时返回 null），**不写**。
     * 判据只比 access token：补 `user`、换头像这类字段变化与令牌是否有效无关。
     *
     * @param makeCurrent 调用方的意图（首登 true / 账号页新增 false）
     * @param currentId 当前账号 id（判断命中记录是不是当前那条）
     * @param baseToken 这份会话基于的那枚 access token；null = 权威写入，不做比较
     * @return null 表示不登记（login 为空；或带 [baseToken] 的快照过时且表里已没有对应记录）
     */
    fun planUpsert(
        existing: List<Account>,
        login: String,
        session: String,
        host: String,
        avatar: String?,
        auth: AuthKind,
        now: Long,
        makeCurrent: Boolean = true,
        currentId: String? = null,
        baseToken: String? = null,
    ): UpsertPlan? {
        if (login.isBlank()) return null
        val all = existing.toMutableList()
        val exist = indexOfSameIdentity(all, login, host, auth)
        if (baseToken != null) {
            val current = all.getOrNull(exist)
            // 表里没有这条记录了（并发删号）：快照不得把账号「复活」—— 与删号复活同族
            if (current == null) return null
            if (accessTokenOf(current.session) != baseToken) {
                return UpsertPlan(account = current, accounts = all, added = false, makeCurrent = false, stale = true)
            }
        }
        if (exist >= 0) {
            // 换过令牌就作废旧结论 —— 结论是关于某一枚 token 的，见 [tokenChanged]
            val changed = tokenChanged(all[exist], session)
            val account = all[exist].copy(
                session = session,
                avatar = avatar ?: all[exist].avatar,
                // auth 用**实际登录方式**写回：老记录是 UNKNOWN（字段缺失）时，
                // 这次登录正好把它升级成具体值 —— 否则它会一直是通配，看不出用的是哪种方式
                auth = auth,
                // lastCheck / status 在**同一枚令牌**下保持不变 —— 见 add 的注释
                //（重置它会让「刚查过」作废）；换了令牌则必须作废，见 [tokenChanged]
                status = if (changed) AccountStatus.UNKNOWN else all[exist].status,
                lastCheck = if (changed) 0L else all[exist].lastCheck,
            )
            all[exist] = account
            return UpsertPlan(
                account = account,
                accounts = all,
                added = false,
                // 刷新态更新到「当前那条」时保持不动；更新到别的记录（例如补一条 PAT）也不夺权
                makeCurrent = makeCurrent && account.id != currentId,
            )
        }
        val account = Account(
            id = newAccountId(now, all.map { it.id }.toSet()),
            login = login,
            host = host,
            avatar = avatar,
            auth = auth,
            session = session,
            addedAt = now,
        )
        all += account
        return UpsertPlan(account = account, accounts = all, added = true, makeCurrent = makeCurrent)
    }

    /**
     * 从账号列表 + 当前 id 选出「当前账号」（**纯函数，有单测**）。
     *
     * 三种「没有命中」分开处理，混在一起就是真机上见过的那几种脑裂：
     *
     * | currentId | 含义 | 结果 |
     * |---|---|---|
     * | `null` | 老数据 / 从未写过 | 第一条（升级兜底，与历史行为一致） |
     * | `""` | 用户**显式登出** | `null` —— 账号还在列表里，但不再被当成登录态 |
     * | 失效的 id | 账号被删 / 导入 | 第一条（仍然可用，不把用户卡在空态） |
     *
     * 钉子：`MultiAccountSessionTest`。
     */
    fun pickCurrent(accounts: List<Account>, currentId: String?): Account? = when {
        accounts.isEmpty() -> null
        currentId == null -> accounts.first()
        currentId.isEmpty() -> null
        else -> accounts.firstOrNull { it.id == currentId } ?: accounts.first()
    }

    /**
     * 身份判定：同一账号 = **同 host + 同 login（忽略大小写）+ 同登录方式**（纯函数，有单测）。
     *
     * 抽出来的理由：这是「两条记录还是更新一条」的**唯一**判据，
     * 判错的后果不可逆（旧 session 被丢掉就找不回来），不该埋在 I/O 里靠真机才发现。
     *
     * ## 两轮匹配：精确优先，通配兜底
     *
     * [AuthKind.UNKNOWN] 是通配 —— 老记录（`auth` 字段缺失或损坏）在 [fromJson] 里回落成它。
     * 若把 UNKNOWN 当普通值参与相等判断，那种记录永远匹配不上，每次登录都会新增一条重复账号。
     *
     * 但**不能**简单地把 UNKNOWN 混进同一次 `indexOfFirst`：那样只要老记录排在前面，
     * 它就会抢走本该命中「具体方式」那条的机会 —— 用户明明有 OAuth 记录，登录却去更新了一条
     * 身份不明的老记录。所以分两轮：先找**精确匹配**（同 host + 同 login + 同 auth），
     * 找不到才退回 UNKNOWN 那条（并在复用时就地把 auth 升级成实际登录方式）。
     */
    fun indexOfSameIdentity(list: List<Account>, login: String, host: String, auth: AuthKind): Int {
        fun sameWho(it: Account) = it.login.equals(login, ignoreCase = true) && it.host == host
        val exact = list.indexOfFirst { sameWho(it) && it.auth == auth }
        if (exact >= 0) return exact
        return list.indexOfFirst { sameWho(it) && it.auth == AuthKind.UNKNOWN }
    }

    /**
     * 生成不与他人冲突的账号 id。
     *
     * 随机后缀可能撞（原实现是 `acc-<36进制时间>-<0..999 随机>`），而 id 一变，
     * `current_account` 就指不到任何记录（表现为「登录了但当前账号为空」）。
     * 显式让开已占用的 id，比事后兜底便宜。
     */
    private fun newAccountId(now: Long, taken: Set<String>): String {
        val base = "acc-" + now.toString(36)
        if (base !in taken) return base
        var i = 2
        while ("$base-$i" in taken) i++
        return "$base-$i"
    }

    /**
     * 删除账号记录（保留其本地仓库与任务）。
     *
     * ## 必须同时清掉旧的单账号键 `session`（删号复活）
     *
     * 401 之前登录态的真源是 `CredentialVault.ID_SESSION`：删号只删账号表，旧键还留着上一枚
     * 会话；下一次冷启动 `LoginViewModel` 从旧键恢复 → `persistAccount` 把账号**又加回去**。
     * 真机现象是「删了，重启自己回来了」。现在旧键已退役（只作升级期迁移源），
     * 任何一次删号都把它清掉 —— 宁可多删一次，也不要留一份能自我复活的会话。
     */
    fun remove(context: Context, id: String): Boolean = synchronized(writeLock) {
        val all = accounts(context).toMutableList()
        val target = all.firstOrNull { it.id == id } ?: return false
        all.remove(target)
        save(context, all)
        CredentialVault.remove(context, CredentialVault.ID_SESSION)
        if (currentId(context) == target.id) {
            setCurrentId(context, all.firstOrNull()?.id ?: "")
        }
        return true
    }

    /** 切换当前账号（只写 `current_account`；活跃会话由 [SessionRepository] 统一发布）。 */
    fun switchTo(context: Context, id: String): Boolean = synchronized(writeLock) {
        val all = accounts(context)
        if (all.none { it.id == id }) return false
        setCurrentId(context, id)
        return true
    }

    /** 更新账号的检查结果。 */
    fun updateStatus(context: Context, id: String, status: AccountStatus, at: Long = System.currentTimeMillis()): Unit =
        synchronized(writeLock) {
            val all = accounts(context).toMutableList()
            val i = all.indexOfFirst { it.id == id }
            if (i < 0) return
            all[i] = all[i].copy(status = status, lastCheck = at)
            save(context, all)
        }

    /**
     * 更新账号的会话（登录成功 / 令牌续期后调用）。
     *
     * 换过令牌就把上次的检查结论一并作废（[tokenChanged]：续期成功却继续挂
     * 「令牌已失效」是本仓库真机上出现过的误报）。
     *
     * @param expectedToken 非 null 时只在这枚令牌**仍是表里那一枚**时才写（比较后写入）：
     *   续期在途时用户重新登录了同一个账号，写回就会把刚登录的会话换成旧令牌链上续出来的另一枚。
     *   对不上就整条不写，调用方以表里现在那枚为准。
     * @return 是否真的写了（账号不存在 / [expectedToken] 对不上 → false）
     */
    fun updateSession(context: Context, id: String, session: String, expectedToken: String? = null): Boolean =
        synchronized(writeLock) {
            val all = accounts(context).toMutableList()
            val i = all.indexOfFirst { it.id == id }
            if (i < 0) return false
            if (expectedToken != null && accessTokenOf(all[i].session) != expectedToken) return false
            val changed = tokenChanged(all[i], session)
            all[i] = all[i].copy(
                session = session,
                status = if (changed) AccountStatus.UNKNOWN else all[i].status,
                lastCheck = if (changed) 0L else all[i].lastCheck,
            )
            save(context, all)
            return true
        }

    // ───────────────────────── 会话解析 ─────────────────────────

    /** 从会话 JSON 里取 access token（结构：`{"token":{"access_token":"…"}}`）。 */
    fun accessTokenOf(session: String): String = runCatching {
        val root = JSONObject(session)
        root.optJSONObject("token")?.optNonNullString("access_token")
            ?: root.optNonNullString("access_token")
    }.getOrNull().orEmpty()

    /** 从会话 JSON 里取 refresh token（PAT 通常没有）。 */
    fun refreshTokenOf(session: String): String = runCatching {
        JSONObject(session).optJSONObject("token")?.optNonNullString("refresh_token")
    }.getOrNull().orEmpty()

    /** 会话里 access token 的到期情况（谁该主动续期见 `AccountRenewal.needsRenewal`）。 */
    sealed interface TokenExpiry {
        /** 老会话：令牌段里没有 `expires_at` 这个键，到期时间**未知**。 */
        data object Unknown : TokenExpiry

        /** 签发时没有 `expires_in`（PAT、不过期的 OAuth 令牌）：明确记了「不过期」。 */
        data object Never : TokenExpiry

        /** 到期时刻（epoch 毫秒；按设备时钟在拿到令牌的那一刻算出）。 */
        data class At(val atMs: Long) : TokenExpiry
    }

    /**
     * 读会话里 access token 的到期情况（纯函数）。
     *
     * `expires_at` 由 `AccountRenewal.stampExpiry`（登录）/ `swapToken`（续期）在**拿到令牌的那一刻**写入：
     * 有 `expires_in` → `now + expires_in × 1000`；没有 → 显式 `null`（[TokenExpiry.Never]）。
     *
     * 键缺失 = 升级前就存在的会话（[TokenExpiry.Unknown]）。**不能**按「现在 + expires_in」补算 ——
     * 那是把一枚早就签发的令牌说成还能再活 8 小时。
     */
    fun tokenExpiryOf(session: String): TokenExpiry = runCatching {
        val token = JSONObject(session).optJSONObject("token") ?: return@runCatching TokenExpiry.Unknown
        if (!token.has("expires_at")) return@runCatching TokenExpiry.Unknown
        if (token.isNull("expires_at")) TokenExpiry.Never else TokenExpiry.At(token.optLong("expires_at"))
    }.getOrDefault(TokenExpiry.Unknown)

    /**
     * 这次写入的会话是不是**换了一枚 access token**（纯函数，有单测）。
     *
     * ## 为什么结论必须跟着令牌一起过期（1.1.6）
     *
     * [Account.status] 记的是「上次拿**那枚** token 去探，GitHub 说 …」—— 结论是关于
     * 某一枚令牌的，不是关于这个账号的。而 [planUpsert] 原本刻意保留 `status` / `lastCheck`
     * （理由：重置它会让「刚查过」作废），那条理由只对**同一枚令牌**成立。换过令牌还留着
     * 旧判决书，真机上的表现正是用户报的那一种：**明确能登录（新令牌好好的），账号页却挂着
     * 「令牌已失效」**；而 [AccountChecks.isStale] 在 5 分钟内不会自动重查，用户以为这次登录
     * 没生效，就去反复重新登录 —— 越重登越乱。
     *
     * 判据取「access token 变了」而不是「session 变了」：登录成功时会话里还会补 `user`、
     * 头像等字段，那些变化与令牌是否有效无关，拿它们作废结论只会白白丢掉「刚查过」。
     *
     * 新会话解析不出 token（空串）时**不算换过**：那说明这次写进来的会话本身有问题，
     * 留着旧结论信息量更大，而且 [AccountChecks] 会把空 token 直接判成「令牌已失效」。
     */
    internal fun tokenChanged(existing: Account, session: String): Boolean {
        val next = accessTokenOf(session)
        return next.isNotBlank() && next != accessTokenOf(existing.session)
    }

    /** 从会话 JSON 里尽力取 login（部分导入路径会写入 user 信息）。 */
    fun loginOf(session: String): String? = runCatching {
        val root = JSONObject(session)
        root.optJSONObject("user")?.optNonNullString("login")?.takeIf { it.isNotBlank() }
            ?: root.optNonNullString("login").takeIf { it.isNotBlank() }
    }.getOrNull()

    /**
     * 从会话 JSON 里取头像地址（`user.avatar_url`）。
     *
     * 账号记录里的 `avatar` 快照缺失时由 [Account.avatarUrl] 兜底 —— 老版本迁移的账号
     * 只有会话，没有快照；只要会话里有 `user`，头像就还能渲染出来。
     */
    fun avatarUrlOfSession(session: String): String? = runCatching {
        JSONObject(session).optJSONObject("user")?.optNonNullString("avatar_url")?.takeIf { it.isNotBlank() }
    }.getOrNull()

    /**
     * 依据一次 `/user` 探测结果判定账号状态。
     *
     * @param httpCode 0 表示网络异常（连接失败/超时）
     * @param body 响应体（用于识别 suspended / rate limit 文案，以及**判断这是不是 GitHub 在回话**）
     */
    fun checkStatusFromResponse(httpCode: Int, body: String): AccountStatus = when {
        httpCode == 0 -> AccountStatus.UNREACHABLE
        httpCode in 200..299 -> AccountStatus.OK
        // ⚠️ 401/403 只有在**响应像 GitHub 的**时候才算「令牌/账号问题」。
        // 真 GitHub 的错误体是 JSON（含 message，通常还有 documentation_url）；代理、门户、
        // 加速网关回给你的 403 往往是 HTML 或空体。把后者写成「令牌已失效」是**有害的误导**：
        // 用户会去重新登录（没用），而真正该做的是检查代理/网络。
        // 真机上出现过：同一次会话里 `/user` 报失效，而 `/user/repos`、`/notifications`、
        // GraphQL 全是 200 —— 令牌显然是好的。
        httpCode == 401 -> if (looksLikeGitHub(body)) AccountStatus.INVALID else AccountStatus.UNREACHABLE
        body.contains("suspended", ignoreCase = true) -> AccountStatus.SUSPENDED
        body.contains("rate limit", ignoreCase = true) -> AccountStatus.LIMITED
        // 403 是**权限**问题，不是令牌问题：令牌过期 / 被吊销一律回 401。缺 scope、细粒度密钥没给
        // 权限、SAML 强制都落这里 —— 重新登录未必有用，要去补权限（2.2.8 / 641）。
        httpCode == 403 -> if (looksLikeGitHub(body)) AccountStatus.FORBIDDEN else AccountStatus.UNREACHABLE
        httpCode == 429 -> AccountStatus.LIMITED
        else -> AccountStatus.UNREACHABLE
    }

    /**
     * 这个错误响应是否**像 GitHub 自己回的**（纯函数，便于单测）。
     *
     * 判据取两条里任一：`documentation_url`（GitHub 错误体几乎必有）或 JSON 形状的 `"message"`。
     * 代理/门户的 HTML 403、空体 403 都不满足 —— 它们该被判成「无法连接」。
     */
    internal fun looksLikeGitHub(body: String): Boolean =
        body.contains("documentation_url") ||
            (body.contains("\"message\"") && body.contains('{') && body.contains('}'))

    /**
     * 从 [RustBridge.getJson] 的返回判定状态。
     *
     * 引擎成功时返回原始 JSON；失败时返回形如
     * `ERROR: HTTP 403 Forbidden: {"message":"…"}`（见 core/src/api/client.rs），
     * 状态码与响应体都在同一个串里，因此直接解析即可。
     */
    fun statusFromResponse(result: String?): AccountStatus {
        if (result == null) return AccountStatus.UNREACHABLE
        if (!result.startsWith("ERROR:")) return AccountStatus.OK
        // 状态码只解析一处（`engineErrorStatus` 同时认 `HTTP_401` 新码与 `HTTP 401` 旧文案）。
        // 认不出 → 0，`checkStatusFromResponse` 按「无法连接」处理。
        val code = engineErrorStatus(result) ?: 0
        return checkStatusFromResponse(code, result)
    }

    /** 从 `/user` 的成功响应里取 login（新增账号时用于补全登录名）。 */
    fun loginFromUserResponse(result: String?): String? = runCatching {
        if (result == null || result.startsWith("ERROR:")) null
        else JSONObject(result).optNonNullString("login").takeIf { it.isNotBlank() }
    }.getOrNull()

    // ───────────────────────── 内部 ─────────────────────────

    private fun prefs(context: Context) = AppPrefs.get(context)

    private fun save(context: Context, list: List<Account>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        // 668：写成功才换快照 —— 写失败时表里还是旧的，快照也不该抢先
        if (CredentialVault.put(context, CredentialVault.ID_ACCOUNTS, arr.toString())) {
            snapshot = stripSessions(list)
        }
    }

    private fun toJson(a: Account): JSONObject = JSONObject().apply {
        put("id", a.id)
        put("login", a.login)
        put("host", a.host)
        put("avatar", a.avatar ?: JSONObject.NULL)
        put("auth", a.auth.name)
        put("session", a.session)
        put("addedAt", a.addedAt)
        put("lastCheck", a.lastCheck)
        put("status", a.status.name)
    }

    private fun fromJson(o: JSONObject): Account = Account(
        id = o.optNonNullString("id"),
        login = o.optNonNullString("login"),
        host = o.optNonNullString("host", "github.com"),
        avatar = o.optNonNullString("avatar").takeIf { it.isNotBlank() },
        auth = runCatching { AuthKind.valueOf(o.optNonNullString("auth")) }.getOrDefault(AuthKind.UNKNOWN),
        session = o.optNonNullString("session"),
        addedAt = o.optLong("addedAt"),
        lastCheck = o.optLong("lastCheck"),
        status = runCatching { AccountStatus.valueOf(o.optNonNullString("status")) }.getOrDefault(AccountStatus.UNKNOWN),
    )

    /**
     * 单账号 → 多账号的一次性迁移。
     *
     * 旧版本只存 `session`；这里把它变成第一条账号，login 优先取会话里
     * 已写入的 user.login，取不到就用 `legacy`（后续登录成功时会自动纠正）。
     */
    private fun migrateIfNeeded(context: Context) {
        synchronized(writeLock) {
            // get() 会把旧明文 accounts 迁进密文库
            val raw = CredentialVault.get(context, CredentialVault.ID_ACCOUNTS)
            if (raw != null && raw.trim() != "[]") return
            val legacy = CredentialVault.get(context, CredentialVault.ID_SESSION)
            if (legacy.isNullOrBlank()) {
                if (raw == null) CredentialVault.put(context, CredentialVault.ID_ACCOUNTS, "[]")
                return
            }
            val login = loginOf(legacy) ?: "legacy"
            val acc = Account(
                id = "legacy-" + login,
                login = login,
                session = legacy,
                addedAt = System.currentTimeMillis(),
                auth = if (refreshTokenOf(legacy).isBlank()) AuthKind.PAT else AuthKind.OAUTH,
            )
            save(context, listOf(acc))
            setCurrentId(context, acc.id)
            // 迁移完成即退役旧键：再留着它就是第二份「当前会话」，删号 / 登出时会自己复活
            CredentialVault.remove(context, CredentialVault.ID_SESSION)
        }
    }
}
