package com.branchbase.ui.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.branchbase.R
import com.branchbase.core.engineErrorText
import com.branchbase.core.AccountRenewal
import com.branchbase.core.AccountStore
import com.branchbase.core.AuthKind
import com.branchbase.core.CredentialVault
import com.branchbase.core.AvatarCache
import com.branchbase.core.RustBridge
import com.branchbase.core.SessionRepository
import com.branchbase.core.parseEngineError
import com.branchbase.ui.navigation.PageLevel
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.task.TaskStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.branchbase.core.optNonNullString

/**
 * 登录状态机。
 *
 * 状态流转（Idle → DeviceAuthorizing → LoggedIn / Error）：
 * ```
 * Idle ──startOAuth──▶ DeviceAuthorizing ──轮询拿到 token──▶ LoggedIn
 *                                           └──过期 / 拒绝 / 网络──▶ Error
 * LoggedIn ──logout──▶ Idle
 * ```
 *
 * 走的是 GitHub **Device Flow**（不再有浏览器回跳 / 深链）：开始流程后显示 8 位设备码，
 * 用户在浏览器里输入，后台按 `interval` 轮询。流程的 TTL / 单次消费 / 意图绑定都在
 * [OAuthStateMachine] 里。
 *
 * 说明：原「游客浏览（Guest）」只有占位页（`待接入主界面`），已随占位页一并移除。
 *
 * 会话持久化：sessionJson 存入 SharedPreferences，启动时自动恢复登录态。
 */

/**
 * 登录状态。
 *
 * 实现 [PageLevel] 是为了让登录流程内部的切换也有方向：欢迎页(0) → 模式介绍页(1) →
 * 授权中 / 密钥填写(2) → 进入主界面(3)。前进从右滑入、返回向右滑出，
 * 与 App 其它页面同一套动效规则（见 `ui/navigation/PageTransitions.kt`）。
 */
sealed interface LoginState : PageLevel {
    /** 初始状态（欢迎页：两个入口 —— 授权登录 / 密钥登录） */
    data object Idle : LoginState {
        override val depth: Int get() = 0
    }

    /**
     * 「为已有账号**新增**一个登录」的欢迎页（1.0.83）。
     *
     * ## 为什么它是一个独立状态，而不是根布局里的一个 if
     *
     * 前三次都栽在同一件事上：用户本来就登录着（`state == LoggedIn`），
     * 而我试图在**同一个状态格子里**把主界面换成登录界面 —— 先撞 `AnimatedContent`
     * 的 `contentKey` 不变（1.0.81），再撞「标记置上了但根布局没重组」（1.0.82）。
     *
     * 换页这件事本来就有现成机制：**状态一变，[com.branchbase.ui.navigation.PageSwitcher]
     * 必然换页**（`contentKey = it::class`）。所以让状态机自己表达「正在新增」，
     * 页面切换就回到那条已经被验证过无数次的路径上，不再需要对组合机制做任何假设。
     *
     * depth = 0 与 [Idle] 同档：它同样是「欢迎页」，只是出口不同。
     */
    data object AddAccountWelcome : LoginState {
        override val depth: Int get() = 0
    }

    /** 「授权登录」流程要点介绍页（含口令验证说明 + 渲染动画） */
    data object OAuthIntro : LoginState {
        override val depth: Int get() = 1
    }

    /** 「密钥登录」流程要点介绍页（含网页端生成密钥 / 勾选权限说明 + 渲染动画） */
    data object KeyIntro : LoginState {
        override val depth: Int get() = 1
    }

    /**
     * 填写访问密钥（**纯页面身份**）。
     *
     * 校验中的转圈与失败原因**不放在这里**，而是 [LoginViewModel.keyBusy] / [LoginViewModel.keyError]：
     * 这一页的「请求态」如果进了页面状态，提交时状态值一变就会被当成换页 ——
     * 既会多播一次切换动画，又会重建内容、把用户刚粘贴的密钥丢掉。
     */
    data object KeyInput : LoginState {
        override val depth: Int get() = 2
    }

    /**
     * 正在等待用户在浏览器里输入设备码。
     *
     * [expiresAtMs] 用于界面提示「还剩多久」，轮询本身由 ViewModel 按状态机时钟收口。
     */
    data class DeviceAuthorizing(
        val userCode: String,
        val verificationUri: String,
        val expiresAtMs: Long,
    ) : LoginState {
        override val depth: Int get() = 2
    }

    /** 正在交换 token */
    data object ExchangingToken : LoginState {
        override val depth: Int get() = 2
    }

    /**
     * 权限拦截页：登录成功，但**缺必需权限**（会话尚未落库）。
     *
     * 两条登录路径成功后都会先过一遍 [checkLoginScopes]：只有缺必需项才停在这里，
     * 齐全（或拿不到权限信息）时照旧进 [LoggedIn]。
     *
     * [sessionJson] 是**还没落库**的会话 —— 「继续使用」才落库；按返回 = 丢弃它。
     * [viaKey] 决定主按钮：授权登录是「重新授权」（重新发起设备流），密钥登录是「更换密钥」（回填写页）。
     * [check] 是判定结果（逐项三态 + 缺了哪些）；它属于 payload，变了不算换页（`contentKey = it::class`）。
     */
    data class ScopeGate(
        val sessionJson: String,
        val viaKey: Boolean,
        val check: ScopeCheck,
    ) : LoginState {
        override val depth: Int get() = 2
    }

    /** 已登录（sessionJson 为 Rust 返回的会话 JSON） */
    data class LoggedIn(val sessionJson: String) : LoginState {
        override val depth: Int get() = 3
    }

    /**
     * 出错（异步链的失败端）。
     *
     * [failedAt] 决定失败页上「重试」重做哪一步（见 [LoginFailStep]）——
     * 它区分「还没拉起浏览器」与「换 token 失败」—— 失败页的重试文案据此变化。
     *
     * 它属于 payload：同一页里失败原因 / 步骤变了只换内容，不换页（`contentKey = it::class`）。
     */
    data class Error(
        val message: String,
        /** 失败发生在哪一步（**必填**：漏了它，「重试」就只能猜，见 [LoginFailStep]）。 */
        val failedAt: LoginFailStep,
    ) : LoginState {
        override val depth: Int get() = 2
    }
}

/**
 * OAuth 应用配置。
 *
 * **只有公开信息**：Device Flow 不需要 `client_secret`，也不需要回调地址。`clientId`
 * 本来就是每个安装包都会带的公开标识（GitHub 也把它当作非机密）。
 */
data class OAuthCredentials(
    val clientId: String = "Ov23lizD94xBmHkhyyG6",
    val host: String = "github.com",
    // 432 起补齐「功能已实现、但当初没申请」的四个 scope（433）：
    //   user         编辑资料 PATCH /user
    //   read:project 项目页 GET /user/projects
    //   delete_repo  删除仓库 DELETE /repos/…
    //   workflow     提交 .github/workflows/* 的改动（否则 GitHub 拒绝 push）
    val scopes: List<String> = listOf(
        "repo",
        "read:user",
        "read:org",
        "notifications",
        "user",
        "read:project",
        "delete_repo",
        "workflow",
    ),
)

/**
 * 这个安装包能不能走 OAuth？
 *
 * Device Flow 只依赖公开的 `clientId`；空 clientId 只可能出现在被改坏的构建里，
 * 此时不要发起（否则用户会拿到一个 GitHub 的 `incorrect_client_credentials`）。
 */
internal fun oauthConfigured(credentials: OAuthCredentials): Boolean =
    credentials.clientId.isNotBlank()

class LoginViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow<LoginState>(LoginState.Idle)
    val state: StateFlow<LoginState> = _state.asStateFlow()

    /**
     * 「正在为已有账号新增一个登录」。
     *
     * 它**不是**登录态（登录态只有 `session` 键与 [state]），只回答「当前这个登录界面
     * 是为了新增，还是因为本来就没登录」。真源仍是 [AddAccountFlow]，这里只是把它的变化
     * 转成一条 ViewModel 自己发的事件流 —— 原因见 [addAccount]。
     */
    private val _addingAccount = MutableStateFlow(false)
    val addingAccount: StateFlow<Boolean> = _addingAccount.asStateFlow()

    /** 密钥校验中（按钮转圈 / 输入框锁定）。 */
    private val _keyBusy = MutableStateFlow(false)
    val keyBusy: StateFlow<Boolean> = _keyBusy.asStateFlow()

    /** 密钥校验失败原因（null = 无错误）。 */
    private val _keyError = MutableStateFlow<String?>(null)
    val keyError: StateFlow<String?> = _keyError.asStateFlow()

    /**
     * 正在发起授权（申请设备码 / 拉起浏览器）。
     *
     * 与 [keyBusy] 同一条纪律：**请求态不进页面状态**（进了就会被当成换页）。
     * 没有挂起态时，连点「开始授权登录」会申请两个设备码、开两个浏览器标签页 ——
     * 而轮询只有后一组是活的。
     */
    private val _oauthBusy = MutableStateFlow(false)
    val oauthBusy: StateFlow<Boolean> = _oauthBusy.asStateFlow()

    private val credentials = OAuthCredentials()

    /** 当前（或最近一次）Device Flow 的本地事务状态机。 */
    private val oauthFlow = OAuthStateMachine()

    /** 后台轮询协程；取消流程 / 返回 / 登出时必须停掉。 */
    private var pollJob: Job? = null

    companion object {
        /** 旧单账号会话的 prefs 键；凭据已迁进 [CredentialVault]，这里只留给迁移/文档对照。 */
        const val KEY_SESSION = "session"
    }

    init {
        // 启动时从**唯一真源**恢复登录态：账号表 → SessionRepository。
        // 旧单账号键（CredentialVault.ID_SESSION）只在 AccountStore.migrateIfNeeded 里
        // 作为一次性的升级迁移源（迁移完即删）—— 这里不再读它，否则它就成了第二份真源，
        // 删号 / 登出之后会从它「复活」（issue #2 B-2）。
        val app = getApplication<Application>()
        // 冷启动观测：这一步会在主线程做 KeyStore 解密 + 账号表 JSON 解析（首帧前）。
        // 417 把它从「设置文件 283KB」里拆出来之后，这里成了首帧前唯一的大同步点；
        // 留一条 DEBUG 耗时，下一次启动性能回归能直接看到是它还是组合吃掉了时间。
        val restoreStartedAt = System.nanoTime()
        SessionRepository.ensureLoaded(app)
        Logger.debug(
            LogCategory.LOCAL_TASK,
            "Account",
            "会话恢复 ${(System.nanoTime() - restoreStartedAt) / 1_000_000}ms（KeyStore + 账号表）",
        )
        SessionRepository.active.value?.let { active ->
            _state.value = LoginState.LoggedIn(active.session)
            viewModelScope.launch {
                // 顺序不能反：先补全 user、再续期。反过来（或两条并行）时，补全那条拿着
                // **旧会话**去写账号表，会把刚续到的新令牌连同新 refresh token 一起盖回去 ——
                // 那正是「续了一次反而再也续不出来」的形状。
                // 这个顺序只管得住本协程：启动检查（`AccountChecks.checkAll`）在另一条协程里，
                // 它撞 401 后的续期同样会写账号表。所以恢复用的那份会话按**快照**处理（带 baseToken），
                // 表里已经换过令牌就不写 —— 见 persistAccount 的注释。
                // 补全会话里的 user：老会话或 OAuth 直登时缺失 → 首页/个人页/动态页退化为占位
                persistAccount(active.session, baseToken = AccountStore.accessTokenOf(active.session))
                // 静默续期：按账号单飞（与 AccountChecks 的 401 续期共用同一个飞行任务）
                renewActiveSession(active.accountId)
            }
        }
        viewModelScope.launch {
            // 切号 / 删号 / 登出 / 续期之后，活动会话由 SessionRepository 统一发布到这里。
            // 只在「主界面」「欢迎页」这两个格子跟随：登录流程中间的页面（密钥填写 / 授权中 /
            // 新增账号欢迎页）各自有导航语义，不能被会话变化拽走。
            SessionRepository.active.collect { active ->
                val s = _state.value
                when {
                    active == null -> if (s is LoginState.LoggedIn) _state.value = LoginState.Idle
                    s is LoginState.LoggedIn ->
                        if (s.sessionJson != active.session) _state.value = LoginState.LoggedIn(active.session)
                    s is LoginState.Idle -> _state.value = LoginState.LoggedIn(active.session)
                }
            }
        }
    }

    /**
     * 静默续期：**只在令牌该续的时候**用 refresh token 换一枚新的（没到期 / 续不了则保持原会话）。
     *
     * 401 之前这里自己拿一份会话快照去 POST，而 [com.branchbase.core.AccountRenewal]
     * （401 时那条兜底）也有一份 —— 两边并发会把**一次性** refresh token 消耗两次，
     * 后写的一方还会把旧会话写回去。现在统一交给 `AccountRenewal` 的按账号单飞：
     * 同一账号同一时间只有一个请求，排队者拿到新令牌后直接返回、不再发请求。
     *
     * 以前每次冷启动都无条件续一次：消耗一枚一次性 refresh token，还把当前 access token
     * 立刻作废，与首页并行取数的请求落在那个窗口里就撞 401。现在按令牌段里的 `expires_at` 判断
     * （`renewIfNeeded`）；撞 401 之后的被动续期仍由 `AccountChecks` / 消息模块触发。
     */
    private suspend fun renewActiveSession(accountId: String) {
        val app = getApplication<Application>()
        val account = AccountStore.byId(app, accountId) ?: return
        // 成功时账号表已写回、SessionRepository 会把新会话推给 init 里的 collector；
        // 没到期 / 失败保持原会话，原因在日志里（PAT / 旧会话没有 refresh token 也会记一条）。
        AccountRenewal.renewIfNeeded(app, account)
    }

    // ───────────────────────── 两种登录模式的入口 ─────────────────────────

    /**
     * 账号页点「添加账号」→ 进入新增流程。
     *
     * ## 为什么标记要由 ViewModel 转发一次
     *
     * 原来只有 [AddAccountFlow] 一个进程内单例，根布局直接读它的 `mutableStateOf`。
     * 真机日志显示：标记**确实置上了**（`新增流程标记 = true`），但根布局那条诊断
     * **一次都没重放** —— 也就是根布局根本没有因它重组，界面不动。
     *
     * 而根布局对 [state] 的变化是**确定会重组**的（冷启动 `Idle → LoggedIn` 每次都重绘）。
     * 所以这里把同一个事实**再经 [addingAccount] 这条已被验证的通道发一次**：
     * 真源仍只有 [AddAccountFlow] 一处，根布局改听这条流。
     * 这是绕开「某个旁路 state 在真实组合树里没被订阅」的务实做法，不是双写。
     */
    fun addAccount() {
        AddAccountFlow.begin()
        _addingAccount.value = true
        // 状态机自己表达「正在新增」—— 页面切换交给 PageSwitcher（见 AddAccountWelcome 的注释）
        _state.value = LoginState.AddAccountWelcome
    }

    /**
     * 只收「新增流程」这个标记，**不动登录状态**。
     *
     * 用在「登录成功」那条路径上：账号页 `persistAccount` 已把 state 置成 [LoginState.LoggedIn]，
     * 这里只要把两条通道一起清干净即可。少了它，`AddAccountFlow` 清了而 `_addingAccount`
     * 还挂着 true —— 下次进账号页判定就不一致了。
     */
    fun finishAddAccount() {
        AddAccountFlow.finish()
        _addingAccount.value = false
    }

    /** 结束新增流程，回到已登录的主界面。 */
    fun endAddAccount() {
        finishAddAccount()
        // 已登录就回主界面（会话取自唯一真源）；没登录（理论上不会发生）回欢迎页
        val active = SessionRepository.active.value
        _state.value = if (active == null) {
            LoginState.Idle
        } else {
            LoginState.LoggedIn(active.session)
        }
    }

    /** 新增流程中、且当前停在「新增欢迎页」——根布局据此决定返回键交给谁。 */
    val inAddAccountWelcome: Boolean get() = _state.value is LoginState.AddAccountWelcome

    /** 欢迎页「授权登录」→ 流程要点介绍页 */
    fun showOAuthIntro() {
        _state.value = LoginState.OAuthIntro
    }

    /** 欢迎页「密钥登录」→ 流程要点介绍页 */
    fun showKeyIntro() {
        _state.value = LoginState.KeyIntro
    }

    /** 介绍页「填写密钥」→ 密钥输入页（进入时清掉上一轮的失败提示） */
    fun showKeyInput() {
        _keyError.value = null
        _keyBusy.value = false
        _state.value = LoginState.KeyInput
    }

    /**
     * 密钥（PAT）登录。
     *
     * ## 为什么用 `GET /user` 校验而不是「填了就信」
     *
     * 密钥可能：过期、被撤销、权限勾少了（比如没勾 `read:user`）。这三种都会让 App 登录后
     * 一路报错，用户却以为是 App 的问题。这里用一次 `/user` 把不可用的情况**挡在登录前**，
     * 并把原因（无效 / 权限不足）直接显示在输入页上。
     *
     * 成功后会组装一份与 OAuth **同构**的会话 JSON（`host` / `token.access_token` / `user`），
     * 这样 `sessionInfo()`、`AccountStore.accessTokenOf()`、账号健康检查等既有链路全都不用改。
     *
     * ## 权限核对（`x-oauth-scopes`）
     *
     * 令牌有效 ≠ 权限给全：经典密钥的权限是用户在网页端自己勾的。校验通过后再读一次
     * `x-oauth-scopes` 头，缺必需项时停在 [LoginState.ScopeGate]（会话先不落库）。
     * 细粒度密钥不报这个头 → `null` = 无法核对，照常登录。
     */
    fun loginWithKey(rawToken: String) {
        val token = rawToken.trim()
        if (token.isBlank()) {
            _keyError.value = getApplication<Application>().getString(R.string.error_pat_required)
            return
        }
        _keyError.value = null
        _keyBusy.value = true

        viewModelScope.launch {
            val host = credentials.host
            val userJson = fetchKeyUser(host, token)
            val user = userJson
                ?.takeIf { !it.startsWith("ERROR:") }
                ?.let { runCatching { JSONObject(it) }.getOrNull() }
            val login = user?.optNonNullString("login").orEmpty()

            // 用户在等待期间按了返回：结果直接丢弃，不要把他"拉回"这一页
            if (_state.value !is LoginState.KeyInput) {
                _keyBusy.value = false
                return@launch
            }

            if (user == null || login.isBlank()) {
                _keyBusy.value = false
                val app = getApplication<Application>()
                // 原始错误必须进日志：以前这里只写「无效或权限不足」，一次网络抖动和一枚真的
                // 失效的密钥在日志里长得一模一样，下次再报「要重试一次才能登录」仍然只能靠猜。
                val detail = userJson?.removePrefix("ERROR:")?.take(300).orEmpty()
                if (classifyKeyVerifyFailure(userJson) == KeyVerifyFailure.INVALID) {
                    // 措辞避开 `UiTextResourcesTest` 钉住的那句用户可见文案：日志里只说结论，界面文案走资源
                    Logger.net("GET /user（密钥校验）→ 令牌被 GitHub 拒绝（401 / 403）：$detail", "密钥登录")
                    _keyError.value = app.getString(R.string.error_key_invalid)
                } else {
                    // 网络 / 限流 / 5xx / 引擎不可用：原样把引擎文案给用户。
                    // 不能再说「密钥无效」—— 那会让人去重新生成一枚根本没问题的密钥。
                    Logger.net("GET /user（密钥校验）→ 失败（瞬时失败已自动重试）：$detail", "密钥登录")
                    _keyError.value = engineErrorText(app, userJson)
                        ?: app.getString(R.string.engine_error_network)
                }
                return@launch
            }

            val session = runCatching { buildKeySession(host, token, user) }.getOrNull()
            if (session == null) {
                _keyBusy.value = false
                _keyError.value = getApplication<Application>().getString(R.string.error_session_write_failed)
                return@launch
            }

            // 权限核对仍算「校验中」：挂起态保持到拿到结果，按钮 / 覆盖层不会闪一下。
            val granted = RustBridge.oauthScopes(host, token)
            if (_state.value !is LoginState.KeyInput) {
                _keyBusy.value = false
                return@launch
            }
            _keyBusy.value = false

            val check = checkLoginScopes(granted)
            if (check.needsGate) {
                _state.value = LoginState.ScopeGate(sessionJson = session, viaKey = true, check = check)
                Logger.ui("密钥登录成功，但缺必需权限：${check.missingRequired.joinToString()}", "密钥登录")
                return@launch
            }
            if (check.unknown) {
                Logger.ui("密钥登录成功，但拿不到已授予的 scope（无法核对）", "密钥登录")
            }

            _state.value = LoginState.LoggedIn(session)
            Logger.ui("密钥登录成功：$login", "密钥登录")
            // 与 OAuth 同一条落库路径，只是认证方式标记为 PAT（账号管理页按它显示「PAT 令牌」）
            persistAccount(session, auth = AuthKind.PAT)
        }
    }

    /**
     * 点击「开始授权登录」→ 申请设备码 → 进入等待态 → 后台轮询。
     *
     * [oauthBusy] 把「申请设备码」这一段包起来：按钮在**点下的同一帧**就换成挂起态，
     * 挡住连点（否则会申请两个设备码、开两个浏览器标签页）。
     *
     * 已登录时只允许「添加账号」发起新流程（`canBegin`）—— 这是「拒绝已登录态无意图登录」
     * 在 Device Flow 下的落点。
     */
    fun startOAuth() {
        if (_oauthBusy.value) return
        if (!oauthConfigured(credentials)) {
            Logger.net("OAuth 未发起：client_id 为空（构建配置被改坏）", "OAuth")
            _state.value = LoginState.Error(
                getApplication<Application>().getString(R.string.error_oauth_not_configured),
                LoginFailStep.OAUTH_START,
            )
            return
        }

        val intent = if (_addingAccount.value) OAuthIntent.ADD_ACCOUNT else OAuthIntent.SIGN_IN
        // 已登录 = 有活动会话（唯一真源），不再看旧单账号键
        val loggedIn = SessionRepository.active.value != null
        if (!oauthFlow.canBegin(intent, loggedIn)) {
            Logger.net("OAuth 未发起：已登录且不是「添加账号」意图", "OAuth")
            _state.value = LoginState.Error(
                getApplication<Application>().getString(R.string.error_oauth_already_signed_in),
                LoginFailStep.OAUTH_START,
            )
            return
        }

        _oauthBusy.value = true
        viewModelScope.launch {
            try {
                val raw = requestDeviceCode()
                if (raw.isBlank() || raw.startsWith("ERROR:")) {
                    val detail = raw.removePrefix("ERROR:")
                    Logger.net("POST /login/device/code → 失败：${detail.take(300)}", "OAuth")
                    _state.value = LoginState.Error(
                        if (raw.isBlank()) {
                            getApplication<Application>().getString(R.string.error_oauth_device_failed)
                        } else {
                            oauthErrorMessage(detail)
                        },
                        LoginFailStep.OAUTH_START,
                    )
                    return@launch
                }
                val code = RustBridge.parseDeviceCode(raw) ?: run {
                    Logger.net("POST /login/device/code → 响应形状不认识：${raw.take(200)}", "OAuth")
                    _state.value = LoginState.Error(
                        getApplication<Application>().getString(R.string.error_oauth_device_failed),
                        LoginFailStep.OAUTH_START,
                    )
                    return@launch
                }

                val pending = oauthFlow.begin(
                    intent = intent,
                    deviceCode = code.deviceCode,
                    userCode = code.userCode,
                    verificationUri = code.verificationUri,
                    expiresInSec = code.expiresIn,
                    intervalSec = code.interval,
                )
                Logger.net(
                    "POST /login/device/code → 200，设备码 ${pending.userCode}，${pending.intervalSec}s 轮询一次",
                    "OAuth",
                )
                _state.value = LoginState.DeviceAuthorizing(
                    userCode = pending.userCode,
                    verificationUri = pending.verificationUri,
                    expiresAtMs = pending.expiresAtMs,
                )
                startPolling(pending.flowId, pending.intervalSec)
            } finally {
                // 状态已经切走（DeviceAuthorizing / Error）也要关掉，否则再进介绍页按钮永远是挂起态
                _oauthBusy.value = false
            }
        }
    }

    /**
     * 后台轮询设备授权结果。
     *
     * 轮询间隔取 GitHub 返回的 `interval`；收到 `slow_down` 时 +5s（官方文档的退避规则）。
     * 网络 / 限流 / 5xx 留在 10 分钟窗口里重试（[isRetryableEngineError]），其余失败才是终态。
     * 每一轮都从 [oauthFlow] 重新取设备码：取消 / 过期 / 被替换后这里立刻拿不到，
     * 迟到的 token 不会被写进会话。
     */
    private fun startPolling(flowId: String, intervalSec: Long) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            var interval = intervalSec.coerceAtLeast(OAuthStateMachine.MIN_INTERVAL_SEC)
            var transientFailures = 0
            while (isActive) {
                if (oauthFlow.remainingMs(flowId) == null) {
                    Logger.net("设备码已过期（本地 10 分钟上限），停止轮询", "OAuth")
                    oauthFlow.cancel(flowId)
                    _state.value = LoginState.Error(
                        getApplication<Application>().getString(R.string.error_oauth_device_expired),
                        LoginFailStep.OAUTH_EXCHANGE,
                    )
                    return@launch
                }
                val deviceCode = oauthFlow.deviceCodeFor(flowId) ?: return@launch
                val raw = RustBridge.pollDeviceToken(
                    clientId = credentials.clientId,
                    host = credentials.host,
                    deviceCode = deviceCode,
                )

                val code = parseEngineError(raw)?.code
                when {
                    raw.isNotBlank() && !raw.startsWith("ERROR:") -> {
                        // 成功：先单次消费本地事务，再落会话 —— 迟到的结果（已被取消 / 替换）直接丢弃
                        val consumed = oauthFlow.consume(flowId) ?: return@launch
                        Logger.net("POST /login/oauth/access_token（device_code）→ 200", "OAuth")
                        _state.value = LoginState.ExchangingToken
                        // 引擎侧拉 `/user` 失败时会把**令牌原样带回来**（`user` 缺失）而不是丢进错误里：
                        // 设备码已被消费，丢了用户就得重走一整轮。这里补全（带重试）后再往下走，
                        // 免得主界面先拿一份没有 user 的会话画一遍占位。
                        val session = enrichSessionUser(raw)
                        // 权限核对：换令牌响应自带 `scope`，不发额外请求。缺必需项 → 拦截页（会话先不落库）。
                        val check = checkLoginScopes(grantedScopesIn(session))
                        if (check.needsGate) {
                            _state.value = LoginState.ScopeGate(sessionJson = session, viaKey = false, check = check)
                            Logger.ui(
                                "OAuth 设备流登录成功，但缺必需权限：${check.missingRequired.joinToString()}",
                                "OAuth",
                            )
                            return@launch
                        }
                        if (check.unknown) {
                            Logger.ui("OAuth 设备流登录成功，但拿不到已授予的 scope（无法核对）", "OAuth")
                        }
                        _state.value = LoginState.LoggedIn(session)
                        Logger.ui("OAuth 设备流登录成功（intent=${consumed.intent}）", "OAuth")
                        persistAccount(session)
                        return@launch
                    }
                    code == "AUTH_DEVICE_PENDING" -> {
                        delay(interval * 1000L)
                    }
                    code == "AUTH_DEVICE_SLOW_DOWN" -> {
                        interval += 5L
                        Logger.net("设备流轮询过快（slow_down），间隔改为 ${interval}s", "OAuth")
                        delay(interval * 1000L)
                    }
                    // 浏览器在前台授权时，App 在后台。ColorOS / VPN 下后台请求可能失败一次，
                    // 旧实现把它当终态直接取消设备流 —— 用户授完权回来只看到「连不上服务器」。
                    // 网络 / 限流 / 5xx 都是**可重试**的：留在设备流的 10 分钟窗口里，
                    // 回前台后的下一轮就能拿到 token（429 / 5xx 是 552 起才归到这一档）。
                    isRetryableEngineError(raw) -> {
                        transientFailures++
                        if (transientFailures == 1 || transientFailures % 6 == 0) {
                            Logger.net(
                                "设备流轮询暂时失败（网络 / 限流 / 5xx，第 $transientFailures 次，${interval}s 后重试）：" +
                                    raw.removePrefix("ERROR:").take(200),
                                "OAuth",
                            )
                        }
                        delay(interval * 1000L)
                    }
                    else -> {
                        val detail = raw.removePrefix("ERROR:")
                        Logger.net("POST /login/oauth/access_token（device_code）→ 失败：${detail.take(300)}", "OAuth")
                        oauthFlow.cancel(flowId)
                        val message = when (code) {
                            "AUTH_DEVICE_EXPIRED" ->
                                getApplication<Application>().getString(R.string.error_oauth_device_expired)
                            "AUTH_DEVICE_DENIED" ->
                                getApplication<Application>().getString(R.string.error_oauth_device_denied)
                            "AUTH_DEVICE_FLOW_DISABLED" ->
                                getApplication<Application>().getString(R.string.error_oauth_device_flow_disabled)
                            else -> if (detail.isBlank()) {
                                getApplication<Application>().getString(R.string.error_oauth_device_failed)
                            } else {
                                oauthErrorMessage(detail)
                            }
                        }
                        _state.value = LoginState.Error(message, LoginFailStep.OAUTH_EXCHANGE)
                        return@launch
                    }
                }
            }
        }
    }

    /** 把引擎错误串翻成登录页可行动的文案（分类见 [classifyOAuthFailure]）。 */
    private fun oauthErrorMessage(raw: String): String {
        val app = getApplication<Application>()
        return when (val failure = classifyOAuthFailure(raw)) {
            OAuthFailure.ClientCredentials -> app.getString(R.string.error_oauth_client_credentials)
            OAuthFailure.BadCode -> app.getString(R.string.error_oauth_bad_code)
            OAuthFailure.RedirectMismatch -> app.getString(R.string.error_oauth_redirect_mismatch)
            OAuthFailure.DeviceFlowDisabled -> app.getString(R.string.error_oauth_device_flow_disabled)
            OAuthFailure.DeviceExpired -> app.getString(R.string.error_oauth_device_expired)
            OAuthFailure.DeviceDenied -> app.getString(R.string.error_oauth_device_denied)
            // 有码时就地翻成当前界面语言（旧文案 / 未知码原样透出）
            is OAuthFailure.Other -> engineErrorText(app, failure.raw) ?: failure.raw
        }
    }

    /**
     * 失败页的「重试」：重新发起一轮设备流。
     *
     * 不能复用上一轮的设备码：它要么已经过期，要么已经被本轮成功消费（GitHub 侧一次性）。
     */
    fun retry() {
        if (_state.value is LoginState.Error) startOAuth()
    }

    /**
     * 会话 JSON 里「已授予的 scope」原文（换令牌响应带的 `token.scope`）。
     *
     * 零额外请求：Rust 的 `Token.scope` 本来就在会话里。缺字段 / `null` / 空串 = 拿不到
     * （旧 `.so` 不带这个字段、GitHub 没报），交给 [checkLoginScopes] 判成「无法核对」。
     */
    private fun grantedScopesIn(sessionJson: String): String? =
        runCatching {
            JSONObject(sessionJson).optJSONObject("token")?.optNonNullString("scope")
        }.getOrNull()?.takeIf { it.isNotBlank() }

    /**
     * 权限拦截页的「继续使用」：这份会话照常落库并进主界面。
     *
     * 缺权限不等于不让用 —— 有人就是不想给 `delete_repo` / `workflow`。
     * 拦截页只负责把「缺了什么、会怎样」说清楚，不负责把人挡在门外。
     */
    fun continueWithMissingScopes() {
        val gate = _state.value as? LoginState.ScopeGate ?: return
        _state.value = LoginState.LoggedIn(gate.sessionJson)
        viewModelScope.launch {
            persistAccount(gate.sessionJson, auth = if (gate.viaKey) AuthKind.PAT else AuthKind.OAUTH)
        }
    }

    /**
     * 权限拦截页的主按钮：授权登录 → 重新发起设备流；密钥登录 → 回密钥填写页换一枚。
     *
     * 两种都从「怎么补权限」出发，而不是把人扔回欢迎页重新选一遍。
     */
    fun reauthorize() {
        val gate = _state.value as? LoginState.ScopeGate ?: return
        if (gate.viaKey) showKeyInput() else startOAuth()
    }

    /**
     * 申请设备码（`POST /login/device/code`）：瞬时失败自动重试。
     *
     * 这一步什么都没消耗（设备码还没发出去），重试很便宜 —— 原来一次网络抖动就要用户
     * 回到失败页再点一次「重试」。
     *
     * @return 引擎原始串（成功 = 设备码 JSON；失败 = `ERROR:…` 或空串）
     */
    private suspend fun requestDeviceCode(): String {
        var raw = ""
        for (attempt in 0 until LOGIN_RETRY_ATTEMPTS) {
            raw = RustBridge.requestDeviceCode(
                clientId = credentials.clientId,
                host = credentials.host,
                scopes = credentials.scopes,
            )
            if (raw.isNotBlank() && !raw.startsWith("ERROR:")) return raw
            if (attempt == LOGIN_RETRY_ATTEMPTS - 1 || !isRetryableEngineError(raw)) return raw
            val wait = LOGIN_RETRY_BACKOFF_MS[attempt]
            Logger.net(
                "POST /login/device/code 第 ${attempt + 1} 次失败，${wait}ms 后重试：" +
                    raw.removePrefix("ERROR:").take(200),
                "OAuth",
            )
            delay(wait)
        }
        return raw
    }

    /**
     * 密钥校验用的 `GET /user`：瞬时失败（网络 / 限流 / 5xx）自动重试。
     *
     * 密钥真的不能用（401 / 403）立刻返回，不让用户对着转圈多等。
     *
     * @return 引擎原始串（成功 = 用户 JSON；失败 = `ERROR:…` 或 null）
     */
    private suspend fun fetchKeyUser(host: String, token: String): String? {
        var raw: String? = null
        for (attempt in 0 until LOGIN_RETRY_ATTEMPTS) {
            raw = RustBridge.getCurrentUser(host, token)
            if (raw != null && !raw.startsWith("ERROR:")) return raw
            if (attempt == LOGIN_RETRY_ATTEMPTS - 1 || classifyKeyVerifyFailure(raw) != KeyVerifyFailure.TRANSIENT) {
                return raw
            }
            val wait = LOGIN_RETRY_BACKOFF_MS[attempt]
            Logger.net(
                "GET /user（密钥校验）第 ${attempt + 1} 次失败，${wait}ms 后重试：" +
                    raw?.removePrefix("ERROR:")?.take(200),
                "密钥登录",
            )
            delay(wait)
        }
        return raw
    }

    /**
     * 补全会话里的 `user`（带重试）。已有 `user` 时零网络直接返回。
     *
     * 两种情况会真的发请求：OAuth 换令牌成功后引擎拉 `/user` 失败（令牌已留下、`user` 缺失，
     * 见 `core/src/auth/oauth.rs` 的 `poll_device_token`），以及冷启动时老会话缺 `user`。
     * 补不上就原样返回 —— 令牌仍然有效，页面退化成占位，好过把一次已经成功的登录判成失败。
     */
    private suspend fun enrichSessionUser(session: String): String {
        val hasUser = runCatching { JSONObject(session).optJSONObject("user") }.getOrNull() != null
        if (hasUser) return session
        val token = AccountStore.accessTokenOf(session)
        if (token.isBlank()) return session
        val host = runCatching { JSONObject(session).optNonNullString("host", "github.com") }.getOrDefault("github.com")
        for (attempt in 0 until LOGIN_RETRY_ATTEMPTS) {
            val userJson = RustBridge.getJson(host, token, "/user")
            val userObj = userJson
                ?.takeIf { !it.startsWith("ERROR:") }
                ?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (userObj != null) {
                val enriched = runCatching { JSONObject(session).put("user", userObj).toString() }
                    .getOrDefault(session)
                Logger.net("GET /user → 会话补全 user（${userObj.optNonNullString("login")}）", "OAuth")
                return enriched
            }
            val detail = userJson?.removePrefix("ERROR:")?.take(200)
            if (attempt == LOGIN_RETRY_ATTEMPTS - 1 || !isRetryableEngineError(userJson)) {
                Logger.net("GET /user 补全会话失败，令牌已保留（页面将缺用户信息）：$detail", "OAuth")
                return session
            }
            val wait = LOGIN_RETRY_BACKOFF_MS[attempt]
            Logger.net("GET /user 补全会话第 ${attempt + 1} 次失败，${wait}ms 后重试：$detail", "OAuth")
            delay(wait)
        }
        return session
    }

    /**
     * 登录成功后的账号登记 + 会话补全。
     *
     * **补全 `session.user` 是这里的关键**：首页 / 个人页 / 仓库页 / 编辑资料页都从
     * `session.user` 取 login / name / avatar / 关注数 —— 不补全的话这些页面全部退化成占位
     * （个人页显示「用户」+ 0 关注，动态页请求 `/users/用户/received_events` 必然为空）。
     *
     * 幂等：会话里已有 `user` 时不发请求，直接登记（OAuth 成功路径在进主界面之前就补过了）。
     * 另外把 login 写入多账号表并设为当前账号，并认领登录前的孤儿任务。
     *
     * @param baseToken 非 null = 这份 [session] 是启动恢复时手里的**快照**，不是刚登录拿到的：
     *   账号表里已经不是它基于的那枚令牌（并发续期 / 重新登录）或记录已被删，就整条不写
     *   （见 [AccountStore.add]）。登录 / 重新授权走默认的 null —— 那份会话是权威的。
     */
    private suspend fun persistAccount(session: String, auth: AuthKind = AuthKind.OAUTH, baseToken: String? = null) {
        // 整段都是阻塞活（RustBridge / 密文库 / 头像落盘）：旧实现在 viewModelScope（主线程）里跑
        withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val host = runCatching { JSONObject(session).optNonNullString("host", "github.com") }.getOrDefault("github.com")

            // 1) 补全 session.user（OAuth 换令牌后引擎拉取失败 / 老会话缺失时才会真的发请求）
            val enriched = enrichSessionUser(session)
            if (enriched != session) {
                _state.value = LoginState.LoggedIn(enriched)
            }

            // 2) 登记到多账号表
            val login = AccountStore.loginOf(enriched) ?: return@withContext
            val avatar = runCatching {
                JSONObject(enriched).optJSONObject("user")?.optNonNullString("avatar_url")?.takeIf { it.isNotBlank() }
            }.getOrNull()
            // 权威写入（baseToken == null）= 刚签发的会话：把到期时刻记进令牌段。
            // 快照（启动恢复）不记：它早就签发了，按「现在 + expires_in」补算会把快过期的令牌说成还能再活 8 小时。
            val toStore = if (baseToken == null) AccountRenewal.stampExpiry(enriched, System.currentTimeMillis()) else enriched
            val added = AccountStore.add(app, login, toStore, host, avatar, auth = auth, baseToken = baseToken)
            if (baseToken != null && added?.session != enriched) {
                // 快照过时（add 没写：表里已是另一枚令牌，或账号被删）。写回去会把并发续期拿到的新
                // 令牌连同新 refresh token 盖掉，而旧 refresh token 已被消费 —— 下次续期必然失败。
                Logger.net("启动恢复：会话快照已过时（账号表已被并发更新或删号），不写回", "Account")
                return@withContext
            }
            // 账号表是持久化真源：登记完之后把活动会话重新发布一次（首登会成为当前账号，
            // 「新增账号」流程则保持原来的当前账号）
            SessionRepository.refresh(app)

            // 2.5) 头像预热：登录即落盘，之后所有页面渲染头像都命中本地文件（零闪烁）
            if (avatar != null && !AvatarCache.has(app, login)) {
                val cached = AvatarCache.refresh(app, login, avatar)
                Logger.net("头像缓存 @$login → ${if (cached) "已落盘" else "失败"}", "Avatar")
            }

            // 3) 认领登录前的孤儿任务
            val claimed = TaskStore.claimOrphans(app)
            Logger.debug(LogCategory.LOCAL_TASK, "Account", "已登记账号 @$login（认领孤儿任务 $claimed 条）")
        }
    }

    /**
     * 登出（清除活动会话 + 任何未完成的 OAuth 流程）。
     *
     * 账号记录仍留在账号表里（下次登录更新同一条），但「当前不选任何账号」——
     * 见 `SessionRepository.signOut` 与 `AccountStore.currentId` 的两种空值语义。
     */
    fun logout() {
        pollJob?.cancel()
        pollJob = null
        oauthFlow.clear()
        SessionRepository.signOut(getApplication<Application>())
        _state.value = LoginState.Idle
    }

    /**
     * 返回上一步（按状态层级，而不是一律回欢迎页）。
     *
     * - 密钥填写页 → 密钥介绍页（用户刚看过的那一页，返回应回到那里，而不是跳出整个流程）；
     * - 授权中 / 换 token → 授权登录的流程要点页；介绍页 / 出错 → 欢迎页；
     * - 欢迎页本身不拦截返回（由系统的默认行为退出 App）。
     */
    fun back() {
        // 设备流等待页返回 = 放弃这一轮：停轮询、清设备码。迟到的 token 不会再落库。
        if (_state.value is LoginState.DeviceAuthorizing) {
            pollJob?.cancel()
            pollJob = null
            oauthFlow.cancel()
        }
        // 从「新增账号」的欢迎页返回 = 放弃新增，回**已登录的主界面**。
        // 不能直接退到 Idle：未登录的欢迎页不拦返回键，用户会莫名其妙退出 App；
        // 而且用户本来就是登录着的，退到未登录的界面与真实状态不符。
        if (_state.value is LoginState.AddAccountWelcome) {
            endAddAccount()
            return
        }
        _state.value = loginBackTarget(_state.value, addingAccount = _addingAccount.value)
    }


}
