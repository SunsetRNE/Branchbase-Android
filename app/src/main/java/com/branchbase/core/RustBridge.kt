package com.branchbase.core

import com.branchbase.ui.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Rust 核心桥接层。
 *
 * 对应 Rust 侧 `core/src/bridge/jni.rs` 的 JNI 导出函数。
 * 约定：所有 native 函数返回 JSON 字符串，出错时返回空串（判空处理）。
 * 网络类操作会阻塞，需在 IO 线程调用。
 */
/**
 * Git 写操作包装的**错误约定**：`null` = 成功，非空 = 失败原因（截到 300 字符）。
 *
 * 为什么要有这个东西：native 侧成功返回空串、失败返回 `ERROR:…`
 * （`core/src/bridge/jni.rs` 的 `into_jstring`）。早期包装把它折成 `Boolean`，
 * **错误文本就此消失** —— 决策页只能说「失败（原因见日志）」，而日志里并没有那条原因。
 * 现在统一成「原因可透传」，由 `failureMessage(action, reason)` 拼进用户看到的那一行。
 *
 * 与 [RustBridge.gitPullDetailed] / [RustBridge.gitPushDetailed] / [RustBridge.gitPushSetUpstream]
 * 的既有约定一致。钉子：`GitErrorConventionTest`。
 */
internal fun engineErrorOrNull(raw: String): String? =
    if (raw.startsWith("ERROR:")) raw.removePrefix("ERROR:").take(300) else null

/**
 * 本地 git 写操作的**三态**：`null` = 成功、`"nff"` = 分叉（要开分叉决策页）、其他 = 失败原因。
 *
 * 分叉的判据是**稳定码** `ERROR:NFF`（引擎在 pull 的分叉分支与 `map_push_error` 里发的）。
 *
 * ⚠️ 这里修的是一个**一直没生效的判定**：旧实现判 `startsWith("ERROR:nff")`，而引擎吐的是
 * `ERROR:未知错误: nff: …`（`CoreError::Other` 的 Display 带「未知错误: 」前缀）——
 * 前缀永远对不上，分叉被当成普通失败，「推送被拒 → 分叉决策页」这条链路从来没走通过。
 * 旧写法保留一档，只为兼容还没重编的 `.so`（正常发版 APK 里不会有这种组合）。
 *
 * 纯函数，钉子：`GitErrorConventionTest`。
 */
/**
 * 本地写操作（commit / revert）的**两态结果**。
 *
 * 为什么不用 `String?`：`gitCommit` / `gitRevert` 曾把「sha」和「失败」挤在一个可空字符串里，
 * 失败原因就此丢掉 —— 界面只剩一句「引擎没有返回结果」，日志里也没有原因。
 * 这个类型让**失败必带原因**（`error` 非空；空白返回时两者都空，调用方按「未知失败」处理）。
 */
data class GitWriteResult(val sha: String? = null, val error: String? = null)

/**
 * `gitPushToFork` 的结果。
 *
 * 为什么不是 `String?` 三态：这次推送要如实告诉用户 **upstream 到底留没留成** 与
 * **分支上游设没设上** —— 两者都是「成功之后才知道」的事实，塞进可空字符串里表达不了。
 */
sealed interface GitPushToForkResult {

    /** 推送成功（`origin` 现在指向复刻）。 */
    data class Pushed(val upstream: UpstreamOutcome, val upstreamSet: Boolean) : GitPushToForkResult

    /** 远端领先（非快进）：`origin` 已回滚，进分叉决策页。 */
    data object Diverged : GitPushToForkResult

    /** 失败（`origin` 已回滚）。`raw` 是不带 `ERROR:` 前缀的 `<CODE>:<msg>`。 */
    data class Failed(val raw: String) : GitPushToForkResult

    /** 原远端留作 `upstream` 的结局。 */
    enum class UpstreamOutcome {
        /** `upstream` 原本不存在，这一趟建出来的（= 原 `origin` 地址）。 */
        Created,

        /** `upstream` 原本就指向原 `origin`。 */
        Same,

        /** `upstream` 已存在且指向别处 —— **没动它**，原远端**没有**被保留下来。 */
        Conflict,

        /** 原本没有 `origin`（或它已经指向复刻），没有可保留的东西。 */
        None,
    }
}

/** 引擎侧 `push_to_fork` 成功时回传串的前缀（`FORKPUSH upstream=… upstream_set=…`）。 */
private const val FORK_PUSH_MARKER = "FORKPUSH"

internal const val GIT_DIVERGED = "nff"

internal fun gitTriState(raw: String): String? = when {
    raw.isBlank() -> null
    raw.startsWith("ERROR:NFF") || raw.startsWith("ERROR:nff") -> GIT_DIVERGED
    else -> raw.removePrefix("ERROR:").take(300)
}

object RustBridge {

    /**
     * native 符号缺失（`.so` 未重编译 / 加载失败）时的统一原因串。
     *
     * 按引擎错误约定写成 `ERROR:<CODE>`：**界面文案由 [`engineErrorText`] 在提示边界解析**，
     * 不在这一层写中文 —— 旧实现是 `"引擎不可用"`，英文界面下那句中文会原样弹出来
     * （见 `docs/specs/i18n-migration.md` §14）。
     *
     * 调用方照旧判 `!= null` / `startsWith("ERROR:")`；两者对 `ERROR:` 前缀的语义不变。
     */
    private const val ENGINE_UNAVAILABLE = "ERROR:ENGINE_UNAVAILABLE"

    init {
        System.loadLibrary("branchbase_core")
    }

    // ── native 声明（与 Rust JNI 函数一一对应） ──

    private external fun nativeCoreVersion(): String

    private external fun nativeRequestDeviceCode(
        clientId: String,
        host: String,
        scopes: String
    ): String

    private external fun nativePollDeviceToken(
        clientId: String,
        host: String,
        deviceCode: String
    ): String

    private external fun nativeGetCurrentUser(host: String, token: String): String

    private external fun nativeGetMyRepos(host: String, token: String): String

    private external fun nativeGetStarredRepos(host: String, token: String): String

    private external fun nativeGetMyPackages(host: String, token: String): String

    private external fun nativeGetMyProjects(host: String, token: String): String

    private external fun nativeGetReceivedEvents(host: String, token: String, login: String): String

    private external fun nativeSearchRepositories(host: String, token: String, query: String, sort: String, page: Int): String

    private external fun nativeSearchUsers(host: String, token: String, query: String, page: Int): String

    private external fun nativeSearchIssues(host: String, token: String, query: String, page: Int): String

    private external fun nativeSearchCode(host: String, token: String, query: String, page: Int): String

    private external fun nativeSearchCommits(host: String, token: String, query: String, page: Int): String

    private external fun nativeSearchTopics(host: String, token: String, query: String, page: Int): String

    private external fun nativeTrending(host: String, options: String): String


    private external fun nativeRefreshToken(
        clientId: String,
        host: String,
        refreshToken: String
    ): String

    private external fun nativeResolveLink(
        url: String,
        host: String,
        owner: String,
        repo: String,
        branch: String,
        baseDir: String,
        currentUser: String
    ): String

    private external fun nativeReadmeHtml(host: String, token: String, owner: String, repo: String, branch: String): String

    private external fun nativeListBranches(host: String, token: String, owner: String, repo: String): String

    private external fun nativeGetRepoInfo(host: String, token: String, owner: String, repo: String): String

    /** 读取当前令牌已被授予的 scopes（`x-oauth-scopes` 响应头原文；空串 = 该头缺失）。 */
    private external fun nativeOauthScopes(host: String, token: String): String

    private external fun nativeGetRepoLanguages(host: String, token: String, owner: String, repo: String): String

    private external fun nativeGetRepoContributors(host: String, token: String, owner: String, repo: String): String

    private external fun nativeGetJson(host: String, token: String, path: String): String

    /** 通用 GET（自定义 Accept）：timeline 等端点需要特定 media type。 */
    private external fun nativeGetJsonAccept(host: String, token: String, path: String, accept: String): String

    /** 通用 GET（条件请求 + 响应头元数据）：返回 JSON 信封（`docs/specs/github-api-ports.md` §2.1）。 */
    private external fun nativeGetJsonWithMeta(host: String, token: String, path: String, options: String): String

    /** 通用 POST：reactions 等尚未专门封装的小接口。 */
    private external fun nativePostJson(host: String, token: String, path: String, body: String): String

    /**
     * 沉浸式翻译：翻译一段文本（一次请求一段，分片在 :translate 模块里做）。
     *
     * `optionsJson` 由 `TranslateConfig.engineOptionsJson()` 生成，携带后端与凭据。
     * **ABI 提示**：这个符号的形参在「接入 DeepSeek」时由 3 个变成 4 个；
     * 若设备上还是旧 `.so`，调用会抛 UnsatisfiedLinkError 而被 [translateOrError] 兜住
     * （表现为「翻译服务无响应」），重新编译 core 即可，不会崩。
     */
    private external fun nativeTranslate(
        text: String,
        fromLang: String,
        toLang: String,
        optionsJson: String,
    ): String

    /**
     * 上一次翻译是否因为「服务商不认思维深度字段」而走了兜底（去掉字段重试）。
     *
     * 读完即清（原生侧 `swap(false)`）。老 `.so` 没有这个符号 → 视为 false：
     * 宁可不标灰，也不能因为探测能力缺失把翻译链路弄崩。
     */
    fun takeThinkingDropped(): Boolean =
        runCatching { nativeTakeThinkingDropped() }.getOrDefault(false)

    private external fun nativeTakeThinkingDropped(): Boolean

    /** 通用 PATCH：编辑评论正文 / 勾选任务清单等。 */
    private external fun nativePatchJson(host: String, token: String, path: String, body: String): String

    /**
     * 通用 PUT（空 body = 发空体）。
     *
     * 星标与关注都只有 PUT/DELETE，没有 POST —— 这是本函数存在的唯一原因。
     */
    private external fun nativePutJson(host: String, token: String, path: String, body: String): String

    /**
     * 取仓库页的判定数据（`react-app.embeddedData` 的 JSON，网页版关系态的唯一真源）。
     * cookie 来自内嵌 WebView 的登录会话；未登录时网页只会给 `not_logged_in`。
     */
    private external fun nativeWebRepoEmbedded(host: String, cookie: String, owner: String, repo: String): String

    /** 调网页内部 POST 端点（`formJson` 为 `[[k,v],…]`，支持同名多值）。 */
    private external fun nativeWebPostForm(
        host: String,
        cookie: String,
        pagePath: String,
        postPath: String,
        formJson: String,
    ): String

    /** 通用 DELETE：取消反应等撤回操作。 */
    private external fun nativeDeleteJson(host: String, token: String, path: String): String

    private external fun nativeGraphQL(host: String, token: String, query: String, variables: String): String

    private external fun nativeContributionCalendar(host: String, token: String, login: String, from: String, to: String): String

    private external fun nativeMarkNotificationRead(host: String, token: String, threadId: String): String

    private external fun nativeMarkAllNotificationsRead(host: String, token: String): String

    private external fun nativeMarkNotificationDone(host: String, token: String, threadId: String): String

    private external fun nativeUnsubscribeThread(host: String, token: String, threadId: String): String

    private external fun nativeRenderMarkdown(host: String, token: String, text: String): String

    private external fun nativeGitClone(url: String, into: String, branch: String, token: String): String

    private external fun nativeGitCloneProgress(): String

    private external fun nativeGitCloneCancel(): String

    private external fun nativeGitPull(dir: String, token: String): String

    private external fun nativeGitCommit(dir: String, message: String, authorName: String, authorEmail: String): String

    private external fun nativeGitPush(dir: String, token: String, branch: String): String

    private external fun nativeGitFetchDeepen(dir: String, depth: Int, token: String): String

    private external fun nativeLocalBranches(dir: String): String

    private external fun nativeFetchRemote(dir: String, token: String, prune: Boolean): String

    private external fun nativeRemoteBranches(dir: String): String

    private external fun nativeCheckoutBranch(dir: String, name: String): String

    private external fun nativeCreateBranchLocal(dir: String, name: String, from: String): String

    private external fun nativeDeleteBranchLocal(dir: String, name: String): String

    private external fun nativeDiscardAllChanges(dir: String): String

    // ── 工作台的本地读接口（阶段 3：全部只读） ──

    private external fun nativeGitLogGraph(dir: String, limit: Int, skip: Int): String

    private external fun nativeGitListTags(dir: String): String

    private external fun nativeGitLogFile(dir: String, path: String, limit: Int, skip: Int): String

    private external fun nativeGitDiffWorktree(dir: String): String

    private external fun nativeGitDiffCommit(dir: String, sha: String): String

    // ── 本地合并与冲突解决（阶段 5：D-g 允许 merge / D-h 冲突流程） ──

    private external fun nativeGitMerge(
        dir: String,
        branch: String,
        token: String,
        authorName: String,
        authorEmail: String
    ): String

    private external fun nativeGitMergeState(dir: String): String

    private external fun nativeGitAnalyzeConflicts(dir: String): String

    private external fun nativeGitResolveConflict(dir: String, path: String, side: String): String

    private external fun nativeGitWriteResolved(dir: String, path: String, content: String): String

    private external fun nativeGitMergeContinue(
        dir: String,
        message: String,
        authorName: String,
        authorEmail: String
    ): String

    private external fun nativeGitMergeAbort(dir: String): String

    private external fun nativeLatestReleaseSignature(host: String, token: String, owner: String, repo: String): String

    private external fun nativeRepoSignature(host: String, token: String, owner: String, repo: String): String

    private external fun nativePutContents(
        host: String,
        token: String,
        owner: String,
        repo: String,
        path: String,
        message: String,
        content: String,
        sha: String,
        branch: String
    ): String

    private external fun nativeCommitFiles(
        host: String,
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        filesJson: String
    ): String

    // 下面两个是 versionCode 760 才有的：正文按所选编码出字节后已经是 base64（GBK 之类塞不进 JNI 字符串）。
    // 本机编的 debug 包带的还是 CI 上一次产出的 `.so`，里面没有这两个符号 —— 包装里接住，别崩。
    private external fun nativePutContentsB64(
        host: String,
        token: String,
        owner: String,
        repo: String,
        path: String,
        message: String,
        contentB64: String,
        sha: String,
        branch: String
    ): String

    private external fun nativeCommitFilesB64(
        host: String,
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        filesJson: String
    ): String

    // ── 决策页面支持（PR 对比 / 提交准备 / 同步决策） ──

    private external fun nativeGitStatus(dir: String): String

    private external fun nativeGitResetSoft(dir: String): String

    private external fun nativeGitResetHardRemote(dir: String, branch: String): String

    private external fun nativeGitResetHardPrevious(dir: String): String

    private external fun nativeGitAmend(dir: String, message: String): String

    private external fun nativeGitRevert(dir: String, sha: String, message: String, authorName: String, authorEmail: String): String

    private external fun nativeGitPushSetUpstream(dir: String, remoteUrl: String, branch: String, token: String): String

    private external fun nativeGitPushToFork(dir: String, forkUrl: String, branch: String, token: String): String?

    private external fun nativeScanSensitive(text: String): String

    private external fun nativeGitInitSsl(dir: String): String

    private external fun nativeSetGitProxy(dir: String, proxy: String): String

    /** 丢弃共享 HTTP 连接池（返回空串=成功）。网络路径变化后调用，见 [NetworkWatch]。 */
    private external fun nativeResetHttpClient(): String

    private external fun nativeUpdateProfile(host: String, token: String, body: String): String

    // ── 协作与仓库管理（PR 一条龙 / 合并 / 仓库设置执行层） ──

    private external fun nativeGetRefSha(host: String, token: String, owner: String, repo: String, branch: String): String

    private external fun nativeCreateBranch(host: String, token: String, owner: String, repo: String, branch: String, sha: String): String

    private external fun nativeCreatePullRequest(host: String, token: String, owner: String, repo: String, title: String, body: String, head: String, base: String, draft: String): String

    private external fun nativeMergePullRequest(host: String, token: String, owner: String, repo: String, number: String, mergeMethod: String): String

    private external fun nativeMergeBranch(host: String, token: String, owner: String, repo: String, base: String, head: String, message: String): String

    private external fun nativeCompareBranches(host: String, token: String, owner: String, repo: String, base: String, head: String): String

    private external fun nativeUpdateRef(host: String, token: String, owner: String, repo: String, branch: String, sha: String, force: String): String

    private external fun nativeDeleteBranch(host: String, token: String, owner: String, repo: String, branch: String): String

    private external fun nativeCreateRelease(host: String, token: String, owner: String, repo: String, tag: String, name: String, body: String, draft: String, prerelease: String, targetCommitish: String, makeLatest: String): String

    private external fun nativeUpdateRelease(host: String, token: String, owner: String, repo: String, id: String, tag: String, name: String, body: String, draft: String, prerelease: String, makeLatest: String): String

    private external fun nativeDeleteRelease(host: String, token: String, owner: String, repo: String, id: String): String

    private external fun nativeUploadReleaseAsset(host: String, token: String, owner: String, repo: String, releaseId: String, name: String, filePath: String, contentType: String, label: String): String

    /** 仓库当前「最新发布」的 id（空串 = 没有正式发布）。 */
    private external fun nativeLatestReleaseId(host: String, token: String, owner: String, repo: String): String

    /** 生成发布说明，返回 `{"name":…,"body":…}`。 */
    private external fun nativeGenerateReleaseNotes(host: String, token: String, owner: String, repo: String, tag: String, targetCommitish: String): String

    private external fun nativeCreateIssueComment(host: String, token: String, owner: String, repo: String, number: String, body: String): String

    private external fun nativeUpdateIssue(host: String, token: String, owner: String, repo: String, number: String, state: String): String

    /** 关闭/重新打开 issue 并指定 `state_reason`（completed / not_planned）。 */
    private external fun nativeUpdateIssueState(host: String, token: String, owner: String, repo: String, number: String, state: String, stateReason: String): String

    private external fun nativeListLabels(host: String, token: String, owner: String, repo: String): String

    private external fun nativeParseWorkflowInputs(yaml: String): String

    private external fun nativeDispatchWorkflow(host: String, token: String, owner: String, repo: String, workflowId: String, gitRef: String, inputsJson: String): String

    private external fun nativeUpdateDefaultBranch(host: String, token: String, owner: String, repo: String, branch: String): String

    private external fun nativeDeleteRepo(host: String, token: String, owner: String, repo: String): String

    // ── 高层 API（suspend，切 IO 线程） ──

    /**
     * 带令牌的一次引擎调用，统一过 [AuthGate]：凭据被拒（GitHub 形状的 401 / git 的 `AUTH_FAILED`）
     * → 按账号单飞续期 → 用新令牌**重试一次**。
     *
     * **原始串进、原始串出**（`ERROR:` 前缀原样保留）：各包装自己的折叠（`ifBlank` / `engineErrorOrNull` /
     * `takeIf` / `try`）一律留在外面 —— 闸门必须看到引擎原话才认得出 401。
     *
     * **成功时给 [ApiEvidence] 记一笔**（非空、且不是 `ERROR:` 开头），记的是**这一次实际用的**令牌 ——
     * 重试时是新令牌。账号健康检查在下「令牌已失效」这种重结论之前会查这份证据（见 `AccountChecks`）。
     * git 操作在桥接层拿不到 host，而证据按 host + token 隔离，所以它们不记。
     *
     * @param host 账号的 host；git 操作拿不到 host 时省略（按令牌找账号）
     */
    private suspend fun api(host: String? = null, token: String, call: suspend (String) -> String): String =
        AuthGate.call(host, token, AuthGate::isCredentialRejected) { t ->
            withContext(Dispatchers.IO) { call(t) }
                .also { raw ->
                    if (host != null && raw.isNotBlank() && !raw.startsWith("ERROR:")) {
                        ApiEvidence.noteSuccess(host, t)
                    }
                }
        }

    fun coreVersion(): String = nativeCoreVersion()

    /**
     * Device Flow 的设备码（`POST /login/device/code` 的响应）。
     *
     * [deviceCode] 是轮询凭证：只在内存里传到 [pollDeviceToken]，**不展示、不写日志**。
     * [userCode] 展示给用户输入；[verificationUri] 是浏览器打开的页面。
     */
    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val expiresIn: Long,
        val interval: Long,
    )

    /** 申请设备码；返回 JSON 或 `ERROR:<CODE>:…`（错误码要留给界面分类，不能折成 null）。 */
    suspend fun requestDeviceCode(
        clientId: String,
        host: String,
        scopes: List<String>,
    ): String = withContext(Dispatchers.IO) {
        try {
            nativeRequestDeviceCode(clientId, host, scopes.joinToString(" "))
        } catch (_: UnsatisfiedLinkError) {
            // 428：旧 `jniLibs` 缺这个符号时登录页会直接闪退；换成可展示的稳定错误码。
            ENGINE_UNAVAILABLE
        }
    }

    /** 把 [requestDeviceCode] 的 JSON 解析成 [DeviceCode]（纯函数，形状不认识时返回 null）。 */
    fun parseDeviceCode(json: String): DeviceCode? = runCatching {
        val obj = org.json.JSONObject(json)
        DeviceCode(
            deviceCode = obj.getString("device_code"),
            userCode = obj.getString("user_code"),
            verificationUri = obj.getString("verification_uri"),
            expiresIn = obj.optLong("expires_in", 900L),
            interval = obj.optLong("interval", 5L),
        )
    }.getOrNull()?.takeIf { it.deviceCode.isNotBlank() && it.userCode.isNotBlank() }

    /**
     * 轮询一次设备授权结果。
     *
     * 返回 `ERROR:AUTH_DEVICE_PENDING` / `ERROR:AUTH_DEVICE_SLOW_DOWN` 表示「继续等」，
     * 其余 `ERROR:` 是终止性失败，非 `ERROR:` 开头是一份 Session JSON。
     */
    suspend fun pollDeviceToken(
        clientId: String,
        host: String,
        deviceCode: String,
    ): String = withContext(Dispatchers.IO) {
        try {
            nativePollDeviceToken(clientId, host, deviceCode)
        } catch (_: UnsatisfiedLinkError) {
            ENGINE_UNAVAILABLE
        }
    }

    suspend fun getCurrentUser(host: String, token: String): String? =
        api(host, token) { t -> nativeGetCurrentUser(host, t) }.ifBlank { null }

    suspend fun getMyRepos(host: String, token: String): String? =
        api(host, token) { t -> nativeGetMyRepos(host, t) }.ifBlank { null }

    suspend fun getStarredRepos(host: String, token: String): String? =
        api(host, token) { t -> nativeGetStarredRepos(host, t) }.ifBlank { null }

    suspend fun getMyPackages(host: String, token: String): String? =
        api(host, token) { t -> nativeGetMyPackages(host, t) }.ifBlank { null }

    suspend fun getMyProjects(host: String, token: String): String? =
        api(host, token) { t -> nativeGetMyProjects(host, t) }.ifBlank { null }

    suspend fun getReceivedEvents(host: String, token: String, login: String): String? =
        api(host, token) { t -> nativeGetReceivedEvents(host, t, login) }.ifBlank { null }

    /**
     * 搜索仓库。
     *
     * @param page 分页页码（从 1 开始）。**必须在 Rust 侧拼成 URL 参数**：
     *   `page` 是 URL 参数而不是搜索关键字，拼进 `q` 会被当成搜索词（search 语法里没有 page 限定符）。
     */
    suspend fun searchRepositories(
        host: String,
        token: String,
        query: String,
        sort: String = "",
        page: Int = 1,
    ): String? =
        api(host, token) { t -> nativeSearchRepositories(host, t, query, sort, page) }.ifBlank { null }

    suspend fun searchUsers(host: String, token: String, query: String, page: Int = 1): String? =
        api(host, token) { t -> nativeSearchUsers(host, t, query, page) }.ifBlank { null }

    suspend fun searchIssues(host: String, token: String, query: String, page: Int = 1): String? =
        api(host, token) { t -> nativeSearchIssues(host, t, query, page) }.ifBlank { null }

    suspend fun searchCode(host: String, token: String, query: String, page: Int = 1): String? =
        api(host, token) { t -> nativeSearchCode(host, t, query, page) }.ifBlank { null }

    suspend fun searchCommits(host: String, token: String, query: String, page: Int = 1): String? =
        api(host, token) { t -> nativeSearchCommits(host, t, query, page) }.ifBlank { null }

    suspend fun searchTopics(host: String, token: String, query: String, page: Int = 1): String? =
        api(host, token) { t -> nativeSearchTopics(host, t, query, page) }.ifBlank { null }

    /**
     * GitHub Trending（**解析 `github.com/trending` 网页**：官方没有 Trending 接口）。
     *
     * 不带 token：页面是公开的，网页端也不认 OAuth token。
     *
     * @param since `daily` / `weekly` / `monthly`（其它值按日报，与网页一致）。
     * @return 仓库数组 JSON；`null` = **老 `.so` 没有这个符号**或引擎回空串；
     *   失败回 `ERROR:…`（网络 / HTTP 状态 / 「网页结构变化」）。
     */
    suspend fun trending(host: String, since: String): String? =
        withContext(Dispatchers.IO) {
            try {
                // 入参走 JSON 字段而不是形参：以后加语言等条件不改签名（旧 `.so` 不会因此炸）
                nativeTrending(host, """{"since":"$since"}""").ifBlank { null }
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                null // 新增符号：设备上还是旧 .so 时抛 UnsatisfiedLinkError，优雅降级成「加载失败」
            }
        }

    suspend fun refreshToken(
        clientId: String,
        host: String,
        refreshToken: String
    ): String = withContext(Dispatchers.IO) {
        nativeRefreshToken(clientId, host, refreshToken)
    }

    /**
     * 解析单个链接为内部跳转目标（返回 Destination JSON）。
     * @param baseDir 当前文件所在目录（"" = 仓库根）
     */
    fun resolveLink(
        url: String,
        host: String,
        owner: String,
        repo: String,
        branch: String,
        baseDir: String = "",
        currentUser: String
    ): String = nativeResolveLink(url, host, owner, repo, branch, baseDir, currentUser)

    /**
     * 获取仓库 README 渲染 HTML（返回 HTML 字符串；无 README 时返回 "ERROR:..." 前缀）。
     * @param branch 目标分支（空串 = 默认分支）
     */
    suspend fun readmeHtml(host: String, token: String, owner: String, repo: String, branch: String = ""): String? =
        api(host, token) { t -> nativeReadmeHtml(host, t, owner, repo, branch) }.ifBlank { null }

    /** 获取仓库分支列表（返回 Branch 数组 JSON）。 */
    suspend fun listBranches(host: String, token: String, owner: String, repo: String): String? =
        api(host, token) { t -> nativeListBranches(host, t, owner, repo) }.ifBlank { null }

    /** 获取单个仓库信息（返回原始 JSON）。 */
    suspend fun getRepoInfo(host: String, token: String, owner: String, repo: String): String? =
        api(host, token) { t -> nativeGetRepoInfo(host, t, owner, repo) }.ifBlank { null }

    /**
     * 读取当前令牌**已被授予**的 scopes（`x-oauth-scopes` 原文，例如 `"repo,read:user"`）。
     *
     * ## 为什么单独一个入口
     * GitHub 对**当前授权看不到的私有仓库**也返回 **404**（和「不存在」一模一样），
     * 唯一能区分的信号就是这个**响应头** —— 而 [getJson] 只把 body 带回来，头被丢掉了。
     *
     * ## 返回约定
     * 成功 = 归一后的原文（Rust 侧已去空白、丢空项）。**null = 拿不到 scope 信息**
     * （细粒度 PAT 不报这个头 / 探测请求失败 / 旧 `.so` 里还没有这个符号），
     * 与「令牌一个 scope 都没有」是两回事，调用方**不能**把 null 当成没权限。
     *
     * **刻意不在这里判成布尔**：怎么解读（有没有 `repo`、要不要重新授权、是不是 SSO）
     * 属于界面层的判断，见 `com.branchbase.ui.repository.scopeVerdict`；这里只负责把事实原样带回来。
     *
     * `ERROR:` 前缀（引擎侧失败，如 401）也收敛成 null：那不是 scope 原文，若原样交出去，
     * 界面层按 `,` 切分后会把 `ERROR:HTTP 401…` 当成一个 scope，进而判成「没有 repo 权限」。
     */
    suspend fun oauthScopes(host: String, token: String): String? =
        try {
            // 空串 = 这个令牌不报 scope（细粒度 PAT）；`ERROR:` = 探测本身失败。
            // 两者都是「拿不到信息」，与「令牌真的没有 scope」必须区分开。
            api(host, token) { t -> nativeOauthScopes(host, t) }
                .takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null // 新增符号：设备上还是旧 .so 时抛 UnsatisfiedLinkError，优雅降级成「拿不到」
        }

    /** 获取仓库语言统计（返回 {语言:字节数} JSON）。 */
    suspend fun getRepoLanguages(host: String, token: String, owner: String, repo: String): String? =
        api(host, token) { t -> nativeGetRepoLanguages(host, t, owner, repo) }.ifBlank { null }

    /** 获取仓库贡献者（返回 JSON 数组）。 */
    suspend fun getRepoContributors(host: String, token: String, owner: String, repo: String): String? =
        api(host, token) { t -> nativeGetRepoContributors(host, t, owner, repo) }.ifBlank { null }

    /**
     * 通用 GET（列表等任意路径，返回原始 JSON）。
     *
     * 成功时 [ApiEvidence] 会记一笔 —— 但**不在这里记**，在 [api] 里：以前只有本函数与
     * [getJsonWithMeta] 记证据，注释写着「这是全 App 请求的必经之路」，而 `getMyRepos`、
     * `searchRepositories`、GraphQL、`postJson` 等几十个具名导出并不经过这里，
     * 交叉验证常常因此拿不到证据。现在所有带令牌的 API 调用都由闸门统一记。
     */
    suspend fun getJson(host: String, token: String, path: String): String? =
        api(host, token) { t -> nativeGetJson(host, t, path) }.ifBlank { null }

    /**
     * 通用 GET（自定义 `Accept`）。
     *
     * 与 [getJson] 的唯一差别是 media type：GitHub 的部分端点（issue timeline 等）
     * 只在特定 `Accept` 下返回所需的 JSON 结构，用默认的 `application/json`
     * 会拿到一个字段缺失的兼容响应。
     */
    suspend fun getJsonAccept(host: String, token: String, path: String, accept: String): String? =
        api(host, token) { t -> nativeGetJsonAccept(host, t, path, accept) }.ifBlank { null }

    /**
     * 通用 GET（**条件请求 + 响应头元数据**）：[getJson] 的平行新入口，老函数一个字节都不改。
     *
     * 与 [getJson] 的差别：
     * - 拿得到**响应头白名单**（`etag` / `last-modified` / `x-ratelimit-*` / `retry-after` /
     *   `x-poll-interval` / `x-oauth-scopes` / `x-github-request-id`）—— 条件请求、限流退避、能力发现都靠它；
     * - **304 是正常结局**（`notModified`、零 body），4xx / 5xx 带状态码与稳定码回来，不再折成一句 `ERROR:` 文案。
     *
     * @param ifNoneMatch 上一次响应的 `etag`；[ifModifiedSince] 上一次的 `last-modified`。
     * @return `null` = **老 `.so` 没有这个符号**（`UnsatisfiedLinkError`）或引擎回空串 —— 调用方回退 [getJson]。
     *   引擎失败（401 / 404 / 网络 / panic）**不是** `null`，而是带 `code` 的 [HttpMetaResult]。
     *
     * 契约真源：`docs/specs/github-api-ports.md` §2.2；信封解析在 `:core-json`（[httpMetaOf]）。
     */
    suspend fun getJsonWithMeta(
        host: String,
        token: String,
        path: String,
        ifNoneMatch: String? = null,
        ifModifiedSince: String? = null,
        accept: String? = null,
    ): HttpMetaResult? {
        // 信封里的 401 不带 body（错误体只进日志），没法验「像不像 GitHub」，只能按状态码认
        val raw = AuthGate.call(
            host,
            token,
            { r -> r != null && httpMetaOf(r)?.status == 401 },
        ) { t ->
            withContext(Dispatchers.IO) {
                try {
                    nativeGetJsonWithMeta(host, t, path, metaOptionsJson(ifNoneMatch, ifModifiedSince, accept))
                } catch (e: Throwable) {
                    if (e is CancellationException) throw e
                    null // 老 `.so`：UnsatisfiedLinkError → 优雅降级，调用方回退 getJson
                }
            }?.also { r ->
                // 与 api() 同一口径：2xx 才给「这个 token 现在能用」记一笔，记这次实际用的令牌
                if (httpMetaOf(r)?.isSuccess == true) ApiEvidence.noteSuccess(host, t)
            }
        } ?: return null
        return httpMetaOf(raw)
    }

    /**
     * 通用 POST（返回原始 JSON，null = 失败）。
     * 用于 reactions 这类「一个端点一个动作」的小接口，避免为每条动作都加一个 native 函数。
     */
    suspend fun postJson(host: String, token: String, path: String, bodyJson: String): String? =
        api(host, token) { t -> nativePostJson(host, t, path, bodyJson) }.ifBlank { null }

    /**
     * 翻译一段文本，**保留失败原因**（成功 = 译文；失败 = `ERROR:` 开头的错误文本）。
     *
     * 与其它 JNI 方法同形态（见 [getJson] / [postJson]）。这里刻意不像旧实现那样
     * 直接折叠成 null：翻译失败的**类别**决定后续行为 —— Key 无效要提示去设置里改、
     * 额度用尽要熔断、网络类失败才值得退避重试（分类逻辑在 :translate 模块的
     * `TranslateEngine.classify`，有单测钉住）。
     *
     * @param optionsJson 后端与凭据：`{"provider":"mymemory|deepseek","apiKey":"…","model":"…","baseUrl":"…"}`。
     *   走 JSON 而不是继续加形参，是因为后端选项以后还会长（提示词、术语表、超时），
     *   加字段不必再动 JNI 签名；字段缺失/损坏在 Rust 侧会退化成默认后端。
     *
     * 只翻一段、不做分片：单次长度上限由服务端决定（MyMemory 为 500 字符，DeepSeek 不限），
     * 分片、缓存、串行与重试都属于「跨段落」的策略，放在 `:translate` 模块里。
     */
    suspend fun translateOrError(
        text: String,
        fromLang: String,
        toLang: String,
        optionsJson: String = "{}",
    ): String =
        withContext(Dispatchers.IO) {
            runCatching { nativeTranslate(text, fromLang, toLang, optionsJson) }.getOrDefault("")
        }

    /**
     * 通用 PATCH（返回原始 JSON，null = 无响应；失败时是 `ERROR:` 开头的串）。
     *
     * 与 [postJson] 同一形态：调用方关心响应体时用它（编辑评论会回传更新后的评论对象）。
     */
    suspend fun patchJson(host: String, token: String, path: String, bodyJson: String): String? =
        api(host, token) { t -> nativePatchJson(host, t, path, bodyJson) }.ifBlank { null }

    /**
     * 通用 PUT（null = 成功，非 null = 失败原因）。
     *
     * [bodyJson] 传空串会发**空体**（星标端点要求 `Content-Length: 0`）；
     * 关注订阅则传 `{"subscribed":…,"ignored":…}`。
     */
    suspend fun putJson(
        host: String,
        token: String,
        path: String,
        bodyJson: String = "",
    ): String? = try {
        engineErrorOrNull(api(host, token) { t -> nativePutJson(host, t, path, bodyJson) })
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        ENGINE_UNAVAILABLE
    }

    /** 仓库页判定数据（`react-app.embeddedData`）的三种结局。 */
    sealed interface WebEmbedded {
        /** 拿到了判定数据（JSON 文本）。 */
        data class Data(val json: String) : WebEmbedded

        /** 带了 Cookie 但页面没登录：网页会话已失效（引擎稳定码 `WEB_SESSION_EXPIRED`）。 */
        data object SessionExpired : WebEmbedded

        /** 没带 Cookie / 网络失败 / 网页结构变化 / 旧 `.so`。 */
        data object Unavailable : WebEmbedded
    }

    /**
     * 仓库页判定数据（`react-app.embeddedData`）。
     *
     * 这是**网页版关系态的唯一真源**：星标 / 复刻 / 关注三者的真实状态、
     * 复刻被禁的具体原因（`forkabilityError`）、Custom 通知的可选项都在里面。
     * 没有网页会话（[cookie] 为空）时只会拿到未登录数据，调用方应回退到 API 判定。
     *
     * 2.2.8 / 642 起**读路径也校验登录态**：带了 Cookie 却拿到未登录页面 = 会话已失效，
     * 如实返回 [WebEmbedded.SessionExpired]（以前是静默返回游客视角的数据）。
     */
    suspend fun webRepoEmbedded(host: String, cookie: String, owner: String, repo: String): WebEmbedded =
        withContext(Dispatchers.IO) {
            val raw = try {
                nativeWebRepoEmbedded(host, cookie, owner, repo)
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                null // .so 未重编译时优雅降级
            }
            when {
                raw.isNullOrBlank() -> WebEmbedded.Unavailable
                (parseEngineErrorCode(raw) as? EngineErrorCode.Coded)?.code == EngineCodes.WEB_SESSION_EXPIRED ->
                    WebEmbedded.SessionExpired
                raw.startsWith("ERROR:") -> WebEmbedded.Unavailable
                else -> WebEmbedded.Data(raw)
            }
        }

    /**
     * 调网页内部端点，返回**原始响应体**（空 = 无响应；失败时是 `ERROR:` 开头的串）。
     *
     * 为什么不像其它写操作那样折叠成「null = 成功」：网页端点的成败写在响应体里
     * （`{"ok":true}` / `{"error":"limit_exceeded"}`），HTTP 状态两种都是 200 ——
     * 折叠掉 body 就没法区分「写成功」与「被限制」了。解析放调用方（见 `RepoActions`）。
     *
     * 仅用于公开 API 覆盖不到的能力（当前是仓库级「自定义通知」）：
     * 必须带**已登录**的浏览器会话 cookie，`X-Fetch-Nonce` 等防伪头由 Rust 侧
     * 从 [pagePath] 现场抓取（每次页面加载都变，不能缓存）。
     *
     * @param fields `[[k,v],…]`：同名多值（`thread_types[]`）靠数组顺序表达
     */
    suspend fun webPostForm(
        host: String,
        cookie: String,
        pagePath: String,
        postPath: String,
        fields: List<Pair<String, String>>,
    ): String? = withContext(Dispatchers.IO) {
        try {
            val json = org.json.JSONArray().apply {
                fields.forEach { (k, v) -> put(org.json.JSONArray().put(k).put(v)) }
            }.toString()
            nativeWebPostForm(host, cookie, pagePath, postPath, json).ifBlank { null }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }
    }

    /**
     * 编辑 issue 评论正文（null = 成功，非 null = 错误消息）。
     *
     * 任务清单勾选、改错别字都走它：GitHub 没有「只改一个勾」的接口，
     * 必须把整段 Markdown 正文 PATCH 回去。
     */
    suspend fun updateIssueComment(
        host: String,
        token: String,
        owner: String,
        repo: String,
        commentId: Long,
        body: String,
    ): String? = try {
        val payload = org.json.JSONObject().put("body", body).toString()
        engineErrorOrNull(api(host, token) { t -> nativePatchJson(host, t, "/repos/$owner/$repo/issues/comments/$commentId", payload) })
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        ENGINE_UNAVAILABLE
    }

    /** 编辑 issue 主帖正文（null = 成功，非 null = 错误消息）。 */
    suspend fun updateIssueBody(
        host: String,
        token: String,
        owner: String,
        repo: String,
        number: Long,
        body: String,
    ): String? = try {
        val payload = org.json.JSONObject().put("body", body).toString()
        engineErrorOrNull(api(host, token) { t -> nativePatchJson(host, t, "/repos/$owner/$repo/issues/$number", payload) })
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        ENGINE_UNAVAILABLE
    }

    /** 删除 issue 评论（null = 成功，非 null = 错误消息）。 */
    suspend fun deleteIssueComment(
        host: String,
        token: String,
        owner: String,
        repo: String,
        commentId: Long,
    ): String? = try {
        engineErrorOrNull(api(host, token) { t -> nativeDeleteJson(host, t, "/repos/$owner/$repo/issues/comments/$commentId") })
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        ENGINE_UNAVAILABLE
    }

    /**
     * 通用 DELETE（null = 成功，非 null = 错误消息）。
     *
     * 与 [postJson] 配对使用：GitHub 的 reactions 是「POST 添加 / DELETE 撤销」两步，
     * 只有 POST 的话误触无法挽回。
     */
    suspend fun deleteJson(host: String, token: String, path: String): String? =
        try {
            // 成功时 204 无响应体（空串）→ engineErrorOrNull 返回 null
            engineErrorOrNull(api(host, token) { t -> nativeDeleteJson(host, t, path) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }

    /**
     * 通用 GraphQL 查询（返回 `data` 部分 JSON；null = 失败）。
     *
     * 与 [getJson] 共用 ApiClient，差别只在端点与鉴权前缀（`bearer`）。
     * 失败时返回 `ERROR:` 开头的串（含 HTTP 状态码与响应体），可用
     * [com.branchbase.core.AccountStore.statusFromResponse] 之类的方式解析。
     */
    suspend fun graphQL(
        host: String,
        token: String,
        query: String,
        variablesJson: String = "",
    ): String? = api(host, token) { t -> nativeGraphQL(host, t, query, variablesJson) }.ifBlank { null }

    /**
     * 贡献日历（GraphQL `contributionsCollection.contributionCalendar`，52 周）。
     *
     * @param from ISO8601（如 `2025-09-08T00:00:00Z`），GitHub 要求跨度 ≤ 1 年
     */
    suspend fun contributionCalendar(
        host: String,
        token: String,
        login: String,
        from: String,
        to: String,
    ): String? = api(host, token) { t -> nativeContributionCalendar(host, t, login, from, to) }.ifBlank { null }

    /** 标记单条通知已读（PATCH /notifications/threads/{id}），返回是否成功。 */
    suspend fun markNotificationRead(host: String, token: String, threadId: String): Boolean =
        try {
            val result = api(host, token) { t -> nativeMarkNotificationRead(host, t, threadId) }
            if (result.startsWith("ERROR:")) {
                Logger.net("PATCH /notifications/threads/$threadId 失败：$result", "GitHubAPI")
                false
            } else {
                true
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            Logger.net("PATCH /notifications/threads/$threadId 异常：${e.message}", "GitHubAPI")
            false // native 符号缺失（.so 未重编译）时优雅降级
        }

    /** 标记全部通知已读（PUT /notifications），返回是否成功。 */
    suspend fun markAllNotificationsRead(host: String, token: String): Boolean =
        try {
            val result = api(host, token) { t -> nativeMarkAllNotificationsRead(host, t) }
            if (result.startsWith("ERROR:")) {
                Logger.net("PUT /notifications 失败：$result", "GitHubAPI")
                false
            } else {
                true
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            Logger.net("PUT /notifications 异常：${e.message}", "GitHubAPI")
            false // native 符号缺失（.so 未重编译）时优雅降级
        }

    /**
     * 把通知线程标记为「完成」（`DELETE /notifications/threads/{id}`）。
     *
     * 与「已读」的区别：完成后从收件箱移除（对齐网页版收件箱的 Done）。
     */
    suspend fun markNotificationDone(host: String, token: String, threadId: String): Boolean =
        try {
            !api(host, token) { t -> nativeMarkNotificationDone(host, t, threadId) }.startsWith("ERROR:")
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            Logger.net("DELETE /notifications/threads 异常：${e.message}", "GitHubAPI")
            false // native 符号缺失（.so 未重编译）时优雅降级
        }

    /**
     * 静音通知线程（`DELETE /notifications/threads/{id}/subscription`）。
     *
     * 之后该线程的新动态不再产生通知（对齐网页版的 Unsubscribe）。
     */
    suspend fun unsubscribeThread(host: String, token: String, threadId: String): Boolean =
        try {
            !api(host, token) { t -> nativeUnsubscribeThread(host, t, threadId) }.startsWith("ERROR:")
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            Logger.net("DELETE /notifications/threads/subscription 异常：${e.message}", "GitHubAPI")
            false // native 符号缺失（.so 未重编译）时优雅降级
        }

    /**
     * 将 markdown 渲染为 HTML（POST /markdown）。
     *
     * 空串是**合法结果**（例如正文只有 HTML 注释）：这里只在 `ERROR:` 前缀时判失败。
     * 原来用 `ifBlank { null }` 把「没有内容」与「渲染失败」混成一件事，
     * 于是 release 的「更新内容」整块消失，用户无法区分两者。
     */
    suspend fun renderMarkdown(host: String, token: String, text: String): String? =
        api(host, token) { t -> nativeRenderMarkdown(host, t, text) }.takeIf { !it.startsWith("ERROR:") }

    /** 浅 clone 仓库到本地目录（返回是否成功）。 */
    suspend fun gitClone(url: String, into: String, branch: String = "", token: String = ""): Boolean {
        awaitReady()
        return !api(token = token) { t -> nativeGitClone(url, into, branch, t) }.startsWith("ERROR:")
    }

    /**
     * clone 三态（决策页/反馈用）：null=成功，其他=具体失败原因（透出 ERROR: 后文本）。
     *
     * 截断口径与其它写操作一致（`engineErrorOrNull` = 300 字符）。这里曾经是 **120**：
     * 真机日志里那条 `failed to lock file '<路径>' for writing` 正好被截在
     * `.../repos/SunsetRNE/Branchbase-An` —— **被截掉的正是锁文件的文件名**，
     * 也就是唯一能定位问题的线索。失败原因是要给人看的，宁可长一点。
     */
    suspend fun gitCloneDetailed(url: String, into: String, branch: String = "", token: String = ""): String? {
        awaitReady()
        return try {
            engineErrorOrNull(api(token = token) { t -> nativeGitClone(url, into, branch, t) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }
    }

    /**
     * 当前 clone 进度（没有 clone 在跑时 `phase` 是 `idle`）。
     *
     * 解析失败返回 `null`：调用方保持上一次的界面状态，而不是把进度打回 0%。
     */
    suspend fun gitCloneProgress(): CloneProgress? = withContext(Dispatchers.IO) {
        runCatching { CloneProgress.parse(nativeGitCloneProgress()) }.getOrNull()
    }

    /**
     * 请求取消正在进行的 clone（没有 clone 在跑时是空操作）。
     *
     * 引擎没有「立刻掐断」的句柄：取消在下一次回调里生效（传输进度 / side-band / 检出，见
     * `git/mod.rs` 的 `CANCEL_REQUESTED`）；连接已经静默时最迟在读超时（60 秒）后返回。所以 UI 要
     * 先进入「正在取消…」再等结果，不能假装已经停了；等太久就给用户一条退路（见 `CloneProgressDialog`）。
     */
    fun gitCloneCancel() {
        runCatching { nativeGitCloneCancel() }
    }

    /** pull（fetch + fast-forward）本地仓库（返回是否成功）。 */
    suspend fun gitPull(dir: String, token: String = ""): Boolean {
        awaitReady()
        return !api(token = token) { t -> nativeGitPull(dir, t) }.startsWith("ERROR:")
    }

    /** 本地 git commit（暂存 + 提交，返回 commit sha 或 null）。 */
    suspend fun gitCommit(dir: String, message: String, authorName: String, authorEmail: String): GitWriteResult =
        withContext(Dispatchers.IO) {
            try {
                val r = nativeGitCommit(dir, message, authorName, authorEmail)
                when {
                    r.isBlank() -> GitWriteResult()
                    r.startsWith("ERROR:") -> GitWriteResult(error = r.removePrefix("ERROR:").take(300))
                    else -> GitWriteResult(sha = r.trim())
                }
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                GitWriteResult(error = ENGINE_UNAVAILABLE)
            }
        }

    /** 本地 git push（推送到 origin，返回是否成功）。 */
    suspend fun gitPush(dir: String, token: String = "", branch: String = "main"): Boolean {
        awaitReady()
        return !api(token = token) { t -> nativeGitPush(dir, t, branch) }.startsWith("ERROR:")
    }

    /**
     * 加深克隆（unshallow）：把远端历史取到本地。`null` = 成功；其他 = 失败原因。
     *
     * - `depth <= 0` = **全量**（等价 `git fetch --unshallow`），当前 UI 只有这一档；
     * - 只动 `.git` 里的对象与远端跟踪引用：**不改工作区、不动本地提交**，
     *   所以它是安全动作，但可能是长任务 —— 进度走 [gitCloneProgress]（与 clone 同一个通道），
     *   取消走 [gitCloneCancel]。
     *
     * 为什么必须单独一条而不是「再 pull 一次」：`pull` / `fetch` 不设 depth，
     * 在浅仓库上不会撤销浅边界（git 自己也要 `--unshallow`），于是本地永远只有 HEAD 一条提交。
     */
    suspend fun gitFetchDeepen(dir: String, depth: Int = 0, token: String = ""): String? {
        awaitReady()
        return runCatching {
            engineErrorOrNull(api(token = token) { t -> nativeGitFetchDeepen(dir, depth, t) })
        }.getOrElse { if (it is CancellationException) throw it; ENGINE_UNAVAILABLE }
    }

    /** pull 三态（决策页用）：null=成功、"nff"=本地与远端分叉、其他=失败原因。 */
    suspend fun gitPullDetailed(dir: String, token: String = ""): String? {
        awaitReady()
        return try {
            gitTriState(api(token = token) { t -> nativeGitPull(dir, t) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }
    }

    /** push 三态（决策页用）：null=成功、"nff"=远端领先被拒、其他=失败原因。 */
    suspend fun gitPushDetailed(dir: String, token: String = "", branch: String = "main"): String? {
        awaitReady()
        return try {
            gitTriState(api(token = token) { t -> nativeGitPush(dir, t, branch) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }
    }

    // ── 本地分支管理（列表 / 切换 / 新建 / 删除） ──

    /** 本地分支列表（JSON 数组：name / isHead / upstream / ahead / behind）。 */
    suspend fun localBranches(dir: String): String? = withContext(Dispatchers.IO) {
        runCatching { nativeLocalBranches(dir).takeIf { it.isNotBlank() && !it.startsWith("ERROR:") } }.getOrNull()
    }

    /**
     * 只刷新远端跟踪引用（fetch，不合并、不动工作区）。
     * @param prune 是否顺带清理远端已删除的跟踪引用
     * @return null = 成功；其他 = 失败原因
     */
    suspend fun fetchRemote(dir: String, token: String = "", prune: Boolean = true): String? =
        runCatching {
            engineErrorOrNull(api(token = token) { t -> nativeFetchRemote(dir, t, prune) })
        }.getOrElse { if (it is CancellationException) throw it; ENGINE_UNAVAILABLE }

    /** 远端分支清单（JSON 数组：name / local / has_local / ahead / behind）。 */
    suspend fun remoteBranches(dir: String): String? = withContext(Dispatchers.IO) {
        runCatching { nativeRemoteBranches(dir).takeIf { it.isNotBlank() && !it.startsWith("ERROR:") } }.getOrNull()
    }

    /**
     * 提交图（本地）：JSON 数组（新的在前，带 `parents`）。null = 读不到。
     *
     * 与 REST 那份**同字段不同形状**：本地是扁平的 `{sha, parents, subject, author, date}`，
     * 由 `parseLocalGraphCommits` 解析 —— 不假装成 GitHub 的响应体，省掉一层无意义的嵌套。
     * 空仓库返回 `[]`（不是 null）：「还没有提交」是正常状态，界面要说的是这句，不是「读取失败」。
     */
    suspend fun gitLogGraph(dir: String, limit: Int = 100, skip: Int = 0): String? =
        withContext(Dispatchers.IO) {
            runCatching { nativeGitLogGraph(dir, limit, skip).takeIf { !it.startsWith("ERROR:") } }.getOrNull()
        }

    /** tag 清单（本地，D-f 全字段）。null = 读不到（仓库不存在 / 引擎不可用）。 */
    suspend fun gitListTags(dir: String): String? = withContext(Dispatchers.IO) {
        runCatching { nativeGitListTags(dir).takeIf { it.isNotBlank() && !it.startsWith("ERROR:") } }.getOrNull()
    }

    /** 文件历史（本地）：JSON 数组（新的在前）。null = 读不到。 */
    suspend fun gitLogFile(dir: String, path: String, limit: Int = 50, skip: Int = 0): String? =
        withContext(Dispatchers.IO) {
            runCatching { nativeGitLogFile(dir, path, limit, skip).takeIf { !it.startsWith("ERROR:") } }.getOrNull()
        }

    /**
     * 工作区 diff（相对 HEAD）：JSON `{ patch, files, truncated }`。
     *
     * `truncated = true` 表示 patch 超过上限被截断 —— **上层必须如实显示**，
     * 悄悄少画几行会让人以为「改动就这么点」。
     */
    suspend fun gitDiffWorktree(dir: String): String? = withContext(Dispatchers.IO) {
        runCatching { nativeGitDiffWorktree(dir).takeIf { !it.startsWith("ERROR:") } }.getOrNull()
    }

    /** 某个提交相对第一父的 diff（根提交与空树比）：同 [gitDiffWorktree] 的结构。 */
    suspend fun gitDiffCommit(dir: String, sha: String): String? = withContext(Dispatchers.IO) {
        runCatching { nativeGitDiffCommit(dir, sha).takeIf { !it.startsWith("ERROR:") } }.getOrNull()
    }

    // ── 本地合并与冲突解决（阶段 5：D-g 允许 merge / D-h 冲突流程） ──

    /**
     * 合并一个分支到当前分支。返回**引擎原始输出**：成功是 JSON
     * （`{ outcome, branch, head_sha, message, conflicts }`），失败是 `"ERROR: 原因"`。
     *
     * ## 这一组为什么不吞 `ERROR:` 前缀
     *
     * 合并的失败原因（工作区脏 / 浅克隆 / 上一次合并没结束 / 找不到分支）**是界面必须如实显示的
     * 一句话**，压成 `null` 就只剩「失败」两个字，而每一种原因的出路都不同。
     * 调用方用 [engineErrorOrNull] 取原因（与 `gitPullDetailed` 的 nff 三态同一思路，
     * 只是这里的三态在 JSON 的 `outcome` 里）。
     *
     * `outcome = "conflict"` **不是失败**：仓库停在合并中，`conflicts` 是还没解决的文件。
     */
    suspend fun gitMerge(
        dir: String,
        branch: String,
        token: String = "",
        authorName: String,
        authorEmail: String,
    ): String {
        awaitReady()
        return runCatching { api(token = token) { t -> nativeGitMerge(dir, branch, t, authorName, authorEmail) } }
            .getOrElse { if (it is CancellationException) throw it; "ERROR: $ENGINE_UNAVAILABLE" }
    }

    /**
     * 当前合并状态（只读）：JSON `{ merging, branch, head_sha, merge_head_sha, message, conflicts }`。
     * null = 读不到（仓库不存在 / 引擎不可用）。
     */
    suspend fun gitMergeState(dir: String): String? = withContext(Dispatchers.IO) {
        runCatching { nativeGitMergeState(dir).takeIf { !it.startsWith("ERROR:") } }.getOrNull()
    }

    /**
     * 预解析冲突（**只读、不落盘**）：JSON `{ files: [...], truncated }`。
     *
     * 触发点是冲突弹窗出现那一刻 —— 所以它不许有副作用：用户还没点任何按钮，
     * 仓库不该有任何变化（引擎侧有 cargo 钉子对着工作区内容查这件事）。
     */
    suspend fun gitAnalyzeConflicts(dir: String): String? = withContext(Dispatchers.IO) {
        runCatching { nativeGitAnalyzeConflicts(dir).takeIf { !it.startsWith("ERROR:") } }.getOrNull()
    }

    /** 用某一侧解决一个冲突文件（`side` = `"ours"` / `"theirs"`）。null = 成功；其他 = 原因。 */
    suspend fun gitResolveConflict(dir: String, path: String, side: String): String? =
        withContext(Dispatchers.IO) {
            runCatching { engineErrorOrNull(nativeGitResolveConflict(dir, path, side)) }
                .getOrElse { if (it is CancellationException) throw it; ENGINE_UNAVAILABLE }
        }

    /** 手工解决一个冲突文件（写入内容并登记索引）。null = 成功；其他 = 原因。 */
    suspend fun gitWriteResolved(dir: String, path: String, content: String): String? =
        withContext(Dispatchers.IO) {
            runCatching { engineErrorOrNull(nativeGitWriteResolved(dir, path, content)) }
                .getOrElse { if (it is CancellationException) throw it; ENGINE_UNAVAILABLE }
        }

    /**
     * 提交合并：把解决完的索引落成两父合并提交并清掉合并状态。
     *
     * 返回值与 [gitMerge] 同一约定：成功是新提交 sha，失败是 `"ERROR: 原因"`
     * （「还有 N 个文件没解决」这类原因要原样到界面上）。
     * `message` 为空 = 用 `.git/MERGE_MSG`（合并提交必须有信息）。
     */
    suspend fun gitMergeContinue(
        dir: String,
        message: String = "",
        authorName: String,
        authorEmail: String,
    ): String = withContext(Dispatchers.IO) {
        runCatching { nativeGitMergeContinue(dir, message, authorName, authorEmail) }
            .getOrElse { if (it is CancellationException) throw it; "ERROR: $ENGINE_UNAVAILABLE" }
    }

    /** 放弃合并：回到合并前（hard reset 到 HEAD）。null = 成功；其他 = 原因。 */
    suspend fun gitMergeAbort(dir: String): String? = withContext(Dispatchers.IO) {
        runCatching { engineErrorOrNull(nativeGitMergeAbort(dir)) }.getOrElse { if (it is CancellationException) throw it; ENGINE_UNAVAILABLE }
    }

    /** 切换本地分支（safe checkout）。null = 成功；其他 = 失败原因（含冲突提示）。 */
    suspend fun checkoutBranch(dir: String, name: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            engineErrorOrNull(nativeCheckoutBranch(dir, name))
        }.getOrElse { if (it is CancellationException) throw it; ENGINE_UNAVAILABLE }
    }

    /** 新建本地分支并切换过去（from 为空 = 当前 HEAD）。null = 成功。 */
    suspend fun createBranchLocal(dir: String, name: String, from: String = ""): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                engineErrorOrNull(nativeCreateBranchLocal(dir, name, from))
            }.getOrElse { if (it is CancellationException) throw it; ENGINE_UNAVAILABLE }
        }

    /** 删除本地分支（当前分支会被拒绝）。null = 成功。 */
    suspend fun deleteBranchLocal(dir: String, name: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            engineErrorOrNull(nativeDeleteBranchLocal(dir, name))
        }.getOrElse { if (it is CancellationException) throw it; ENGINE_UNAVAILABLE }
    }

    /** 撤销工作区所有改动（恢复已跟踪文件 + 删除未跟踪文件）。null = 成功。 */
    suspend fun discardAllChanges(dir: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            engineErrorOrNull(nativeDiscardAllChanges(dir))
        }.getOrElse { if (it is CancellationException) throw it; ENGINE_UNAVAILABLE }
    }

    /** 拉取 latest release 的 signature.txt 校验文件内容（返回文本或 null）。 */
    suspend fun latestReleaseSignature(host: String, token: String, owner: String, repo: String): String? =
        try {
            api(host, token) { t -> nativeLatestReleaseSignature(host, t, owner, repo) }.ifBlank { null }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null  // native 符号缺失（.so 未重编译）时优雅降级，不崩溃
        }

    /** 拉取仓库 verify/signature.txt 校验文件内容（返回文本或 null）。 */
    suspend fun repoSignature(host: String, token: String, owner: String, repo: String): String? =
        try {
            api(host, token) { t -> nativeRepoSignature(host, t, owner, repo) }.ifBlank { null }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null  // native 符号缺失（.so 未重编译）时优雅降级，不崩溃
        }

    /** 更新/新建单文件（PUT /contents，返回响应 JSON 或 null）。 */
    suspend fun putContents(
        host: String,
        token: String,
        owner: String,
        repo: String,
        path: String,
        message: String,
        content: String,
        sha: String = "",
        branch: String = ""
    ): String? = api(host, token) { t -> nativePutContents(host, t, owner, repo, path, message, content, sha, branch) }.ifBlank { null }

    /**
     * 批量提交多个文件（Git Data API），只产生一个 commit。
     *
     * 与 [putContents] 的差别：后者每个文件一个 commit，本方法把多个文件改动
     * 合成一次提交（blobs → tree → commit → 移动 ref）。
     *
     * @param files `(仓库内相对路径, 新内容)`
     * @return 新 commit sha；失败返回 `ERROR:` 开头的串
     */
    suspend fun commitFiles(
        host: String,
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        files: List<Pair<String, String>>,
    ): String? {
        val json = org.json.JSONArray().apply {
            files.forEach { (path, content) ->
                put(org.json.JSONObject().put("path", path).put("content", content))
            }
        }.toString()
        return api(host, token) { t -> nativeCommitFiles(host, t, owner, repo, branch, message, json) }.ifBlank { null }
    }

    /**
     * 旧 `.so` 里没有「正文按字节」那两个符号时，[putContentsB64] / [commitFilesB64] 的返回串。
     *
     * 调用方据此给一句人话（「这个安装包的内核还不能按所选编码保存」），别把 `UnsatisfiedLinkError` 抛给用户。
     */
    const val NATIVE_MISSING = "ERROR:NATIVE_MISSING"

    /**
     * 同 [putContents]，但正文是**已经编好的 base64**（Kotlin 侧按所选编码出的字节）。
     *
     * 旧 `.so` 没有这个符号：返回 [NATIVE_MISSING]。
     */
    suspend fun putContentsB64(
        host: String,
        token: String,
        owner: String,
        repo: String,
        path: String,
        message: String,
        contentB64: String,
        sha: String = "",
        branch: String = ""
    ): String? = try {
        api(host, token) { t ->
            nativePutContentsB64(host, t, owner, repo, path, message, contentB64, sha, branch)
        }.ifBlank { null }
    } catch (e: UnsatisfiedLinkError) {
        NATIVE_MISSING
    }

    /**
     * 同 [commitFiles]，但每个文件的内容是**已经编好的 base64**。
     *
     * 旧 `.so` 没有这个符号：返回 [NATIVE_MISSING]。
     */
    suspend fun commitFilesB64(
        host: String,
        token: String,
        owner: String,
        repo: String,
        branch: String,
        message: String,
        files: List<Pair<String, String>>,
    ): String? {
        val json = org.json.JSONArray().apply {
            files.forEach { (path, contentB64) ->
                put(org.json.JSONObject().put("path", path).put("contentB64", contentB64))
            }
        }.toString()
        return try {
            api(host, token) { t -> nativeCommitFilesB64(host, t, owner, repo, branch, message, json) }.ifBlank { null }
        } catch (e: UnsatisfiedLinkError) {
            NATIVE_MISSING
        }
    }

    // ── 决策页面支持（PR 对比 / 提交准备 / 同步决策；native 符号缺失时优雅降级） ──

    /** 仓库状态（JSON：branch/ahead/behind/hasUpstream/remoteUrl/dirty/unpushed）。 */
    suspend fun gitStatus(dir: String): String? = withContext(Dispatchers.IO) {
        try {
            nativeGitStatus(dir).takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null // .so 未重编译时优雅降级
        }
    }

    /**
     * 撤销最近一次提交保留改动（reset --soft HEAD~1）。
     *
     * 返回 **null = 成功，其他 = 失败原因** —— 与 [gitPullDetailed] / [gitPushDetailed] /
     * [gitPushSetUpstream] 同一约定。此前返回 `Boolean` 把错误文本吞掉了，
     * 调用方（决策页）只能说「失败（原因见日志）」，而日志里并没有那条原因。
     */
    suspend fun gitResetSoft(dir: String): String? = withContext(Dispatchers.IO) {
        try {
            engineErrorOrNull(nativeGitResetSoft(dir))
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }
    }

    /** 放弃本地提交：reset --hard origin/{branch}（危险，UI 需二次确认）。返回 null = 成功。 */
    suspend fun gitResetHardRemote(dir: String, branch: String): String? = withContext(Dispatchers.IO) {
        try {
            engineErrorOrNull(nativeGitResetHardRemote(dir, branch))
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }
    }

    /**
     * 撤销最近一次提交并丢弃改动：reset --hard HEAD~1。返回 null = 成功。
     *
     * 与 [gitResetHardRemote] 是**两件事**：那个是分叉页的「放弃本地提交、回到 origin/x」，
     * 这里是撤销页的「把最近这一提交连同改动一起丢掉」—— 与远端无关，本地没有
     * `refs/remotes/origin/{branch}` 也能用。撤销页曾经错调 `gitResetHardRemote`，于是
     * 确认卡只披露「这一个提交」，实际把 HEAD..origin 之间全部未推送提交一起删掉。
     */
    suspend fun gitResetHardPrevious(dir: String): String? = withContext(Dispatchers.IO) {
        try {
            engineErrorOrNull(nativeGitResetHardPrevious(dir))
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }
    }

    /** 修改最近一次提交信息（amend）。返回 null = 成功。 */
    suspend fun gitAmend(dir: String, message: String): String? = withContext(Dispatchers.IO) {
        try {
            engineErrorOrNull(nativeGitAmend(dir, message))
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }
    }


    /** 对已推送提交创建 revert 提交（返回新 sha 或 null）。 */
    suspend fun gitRevert(dir: String, sha: String, message: String, authorName: String, authorEmail: String): GitWriteResult =
        withContext(Dispatchers.IO) {
            try {
                val r = nativeGitRevert(dir, sha, message, authorName, authorEmail)
                when {
                    r.isBlank() -> GitWriteResult()
                    r.startsWith("ERROR:") -> GitWriteResult(error = r.removePrefix("ERROR:").take(300))
                    else -> GitWriteResult(sha = r.trim())
                }
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                GitWriteResult(error = ENGINE_UNAVAILABLE)
            }
        }

    /** 首次 push：确保 origin + 推送 + 设置上游。返回 null=成功、"nff"=远端领先被拒、其他=失败原因。 */
    suspend fun gitPushSetUpstream(dir: String, remoteUrl: String, branch: String, token: String = ""): String? {
        awaitReady()
        return try {
            gitTriState(api(token = token) { t -> nativeGitPushSetUpstream(dir, remoteUrl, branch, t) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }
    }

    /**
     * 复刻补全推送（`push_to_fork`）：**原远端保留为 `upstream`**、`origin` 改指向复刻、推送当前分支；
     * **推送失败时把 `origin` 改回原样**（`upstream` 保留）。
     *
     * 与 [gitPushSetUpstream] 各管各的：那个是「首次推送」（只保证 `origin` 指向给定地址），
     * 这个是「建完复刻之后的那一次推送」—— 用户点的是「推送」，不是「把我的远端改掉」。
     *
     * 结果是 [GitPushToForkResult]（不再用 `gitTriState`）：成功时引擎回传
     * `FORKPUSH upstream=<created|same|conflict|none> upstream_set=<ok|failed>` ——
     * **`conflict`（`upstream` 已指向别处，原远端**没有**被保留）与 `none`（原本没有 `origin`）
     * 不许说「原远端已保留为 upstream」**；`upstream_set=failed` = 推送已成功、只是本地没设上上游
     * （不回滚 `origin`，用户不会看到「成功却报失败」）。失败时 `raw` 是不带 `ERROR:` 前缀的
     * `<CODE>:<msg>`（`REMOTE_DENIED` = 远端以 403 拒绝；`NFF` 单独折成 [GitPushToForkResult.Diverged]）。
     *
     * ⚠️ 旧 `.so` 没有这个符号（本地 `assembleDebug` 带的是旧库）：调用会 `UnsatisfiedLinkError`，
     * 这里折成 `ENGINE_UNAVAILABLE` —— 真机验收一律装 CI 的 beta 包。
     */
    suspend fun gitPushToFork(
        dir: String,
        forkUrl: String,
        branch: String,
        token: String = "",
    ): GitPushToForkResult {
        awaitReady()
        // JNI 侧 `new_string` 失败会回一个 null jstring：声明成 `String?`，别让 NPE 掀掉协程。
        // 所以这里不走 `api()`（它收的是非空串），直接过闸门本体。
        val raw: String? = try {
            AuthGate.call(null, token, { r -> r != null && AuthGate.isCredentialRejected(r) }) { t ->
                withContext(Dispatchers.IO) { nativeGitPushToFork(dir, forkUrl, branch, t) }
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null
        }
        return when {
            // 空串 / blank / 旧 `.so` 没有这个符号：统一按「引擎不可用」，不给出「推送失败：」这种空原因
            raw.isNullOrBlank() -> GitPushToForkResult.Failed(ENGINE_UNAVAILABLE.removePrefix("ERROR:"))
            raw.startsWith(FORK_PUSH_MARKER) -> {
                val fields = raw.removePrefix(FORK_PUSH_MARKER).trim().split(" ")
                    .associate { it.substringBefore("=") to it.substringAfter("=", "") }
                val upstream = when (fields["upstream"]) {
                    "created" -> GitPushToForkResult.UpstreamOutcome.Created
                    "same" -> GitPushToForkResult.UpstreamOutcome.Same
                    "conflict" -> GitPushToForkResult.UpstreamOutcome.Conflict
                    "none" -> GitPushToForkResult.UpstreamOutcome.None
                    // 未知结局：**不许静默落 None**（那会让文案说「没有 upstream」而事实未知）——
                    // 按失败处理并原样带出引擎串
                    else -> null
                }
                if (upstream == null) {
                    GitPushToForkResult.Failed(raw.take(300))
                } else {
                    GitPushToForkResult.Pushed(upstream, upstreamSet = fields["upstream_set"] == "ok")
                }
            }
            raw.startsWith("ERROR:NFF") || raw.startsWith("ERROR:nff") -> GitPushToForkResult.Diverged
            else -> GitPushToForkResult.Failed(raw.removePrefix("ERROR:").take(300))
        }
    }

    /** 敏感信息本地扫描（返回 JSON 数组文本或 null）。 */
    fun scanSensitive(text: String): String? = try {
        nativeScanSensitive(text).takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        null
    }

    /**
     * 初始化 git 引擎 TLS 证书信任（App 启动时调用一次）。
     *
     * 把内置 Mozilla CA bundle 写入 `{dir}/branchbase-cacert.pem`，再尝试交给 libgit2 的
     * `GIT_OPT_SET_SSL_CERT_LOCATIONS`（进程级全局，只做一次），之后所有 HTTPS 连接都用它。
     * **Android 上这份 store 装不上**（vendored OpenSSL 被强制 `no-stdio`），信任实际由
     * Rust 侧 `check_cert` 回调完成 —— 所以这里返回三态，而不是 Boolean：
     * 见 [GitSslInit]（`StoreApplied` / `CallbackOnly` / `Failed`）与
     * `docs/specs/git-tls-ca-NOTES.md` §3 / §11。
     *
     * 2.0.0 / 403 起**不再改环境变量**：多线程下 `setenv` 是 UB，而且旧写法真正生效的只有
     * `SSL_CERT_FILE`（vendored libgit2 1.7.2 / 1.9.8 都不读 `http.sslCAInfo`）。
     */
    fun gitInitSsl(dir: String): GitSslInit = try {
        GitSslInit.parse(nativeGitInitSsl(dir))
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        // .so 未重编译 / 加载失败：按「真失败」处理（旧行为是返回 false），原因写进日志
        GitSslInit.Failed("引擎不可用（native 库未加载或调用失败：${e.javaClass.simpleName}）")
    }

    /**
     * 轻量门闩：等 [RustRuntime] 的后台单飞把 `.so` / CA / 代理准备好。
     *
     * 只给「需要 CA 与代理已就位」的 git 网络操作用（clone / pull / push / merge / unshallow）。
     * 从未启动时返回 `true`（按需加载的旧行为），单测与旧入口不会被卡住。
     */
    suspend fun awaitReady(): Boolean = RustRuntime.awaitReady()

    // ── 协作与仓库管理（分支 / 发布 / issue 的执行层） ──
    // 统一约定：返回 null = 成功；其他 = 失败原因（透出 ERROR: 后文本，截断 300 字符）。
    //
    // ⚠️ 归一化只能用 [engineErrorOrNull]：它按 `ERROR:` **前缀**判定，不看「是否为空」。
    // 这里曾经有一份私有副本，把「空串」当成成功的唯一形状，于是所有返回 JSON 体的成功写操作
    // （POST/PATCH 200/201：建分支、开 PR、合并、评论、关 issue、改默认分支、改资料…）都被
    // 当成失败，界面弹被截断的原始 JSON。空串只是 204 的形状，不是「成功的唯一形状」。

    /** 读取分支 ref 的 sha（失败返回 null）。 */
    suspend fun getRefSha(host: String, token: String, owner: String, repo: String, branch: String): String? =
        try {
            val r = api(host, token) { t -> nativeGetRefSha(host, t, owner, repo, branch) }
            r.takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null
        }

    /** 创建分支（null = 成功）。 */
    suspend fun createBranch(host: String, token: String, owner: String, repo: String, branch: String, sha: String): String? =
        try {
            engineErrorOrNull(api(host, token) { t -> nativeCreateBranch(host, t, owner, repo, branch, sha) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }

    /** 创建 PR（null = 成功）。 */
    suspend fun createPullRequest(
        host: String, token: String, owner: String, repo: String,
        title: String, body: String, head: String, base: String, draft: Boolean,
    ): String? = try {
        engineErrorOrNull(api(host, token) { t -> nativeCreatePullRequest(host, t, owner, repo, title, body, head, base, if (draft) "1" else "0") })
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        ENGINE_UNAVAILABLE
    }

    /** 合并 PR（null = 成功）。mergeMethod: merge / squash / rebase */
    suspend fun mergePullRequest(
        host: String, token: String, owner: String, repo: String, number: Int, mergeMethod: String,
    ): String? = try {
        engineErrorOrNull(api(host, token) { t -> nativeMergePullRequest(host, t, owner, repo, number.toString(), mergeMethod) })
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        ENGINE_UNAVAILABLE
    }

    // ── 分支同步（服务端合并，无需本地 clone） ──

    /**
     * 服务端合并分支：把 [head]（源）合并进 [base]（目标）。
     *
     * @return null = 合并成功；"uptodate" = 已是最新（GitHub 204）；其他 = 失败原因（含冲突）
     */
    suspend fun mergeBranch(
        host: String, token: String, owner: String, repo: String,
        base: String, head: String, message: String = "",
    ): String? = try {
        val r = api(host, token) { t -> nativeMergeBranch(host, t, owner, repo, base, head, message) }
        when {
            r.startsWith("ERROR:") -> r.removePrefix("ERROR:").take(300)
            r.isBlank() -> "uptodate"
            else -> null
        }
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        ENGINE_UNAVAILABLE
    }

    /** 比较两个分支（返回原始 JSON，含 ahead_by / behind_by / status）。 */
    suspend fun compareBranches(
        host: String, token: String, owner: String, repo: String, base: String, head: String,
    ): String? = try {
        api(host, token) { t -> nativeCompareBranches(host, t, owner, repo, base, head) }
            .takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        null
    }

    /** 更新分支引用（force=true 为「覆盖」模式，会丢目标分支独有提交）。null = 成功。 */
    suspend fun updateRef(
        host: String, token: String, owner: String, repo: String, branch: String, sha: String, force: Boolean,
    ): String? = try {
        engineErrorOrNull(api(host, token) { t -> nativeUpdateRef(host, t, owner, repo, branch, sha, if (force) "true" else "false") })
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        ENGINE_UNAVAILABLE
    }

    /** 删除远端分支（null = 成功）。 */
    suspend fun deleteBranch(host: String, token: String, owner: String, repo: String, branch: String): String? =
        try {
            engineErrorOrNull(api(host, token) { t -> nativeDeleteBranch(host, t, owner, repo, branch) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }

    // ── 发布（Releases）写操作 ──

    /**
     * 创建 release（返回原始 JSON；null 表示失败）。
     *
     * [makeLatest] 走 GitHub 的 `make_latest`：`"true"` / `"false"` / `"legacy"`。
     * 草稿与预发布**不能**设为 latest（官方限制），此时传空串让底层直接不发这个字段。
     */
    suspend fun createRelease(
        host: String, token: String, owner: String, repo: String,
        tag: String, name: String, body: String,
        draft: Boolean = false, prerelease: Boolean = false, targetCommitish: String = "",
        makeLatest: String = "",
    ): String? = try {
        api(host, token) { t ->
            nativeCreateRelease(
                host, t, owner, repo, tag, name, body,
                if (draft) "true" else "false", if (prerelease) "true" else "false", targetCommitish,
                makeLatest,
            )
        }.takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        null
    }

    /**
     * 上传一个 release 资产（返回资产 JSON；null 表示失败）。
     *
     * **必须先有 release**：资产挂在 release 上，所以调用方要先用 [createRelease] / [updateRelease]
     * 拿到 id。失败重试要复用同一个 id —— 重新 create 同名 tag 会 422 already_exists。
     *
     * [filePath] 是 App 私有暂存区里的绝对路径（见 `ReleaseAttachmentStore`），
     * [contentType] 按扩展名给（`ReleaseAttachmentStore.mimeOf`）。
     */
    suspend fun uploadReleaseAsset(
        host: String, token: String, owner: String, repo: String,
        releaseId: Long, name: String, filePath: String, contentType: String, label: String? = null,
    ): String? = try {
        api(host, token) { t ->
            nativeUploadReleaseAsset(
                host, t, owner, repo, releaseId.toString(), name, filePath, contentType,
                label.orEmpty(),
            )
        }.takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        null
    }

    /** 编辑 release（返回原始 JSON；null 表示失败）。 */
    suspend fun updateRelease(
        host: String, token: String, owner: String, repo: String, id: Long,
        tag: String, name: String, body: String,
        draft: Boolean = false, prerelease: Boolean = false,
        makeLatest: String = "",
    ): String? = try {
        api(host, token) { t ->
            nativeUpdateRelease(
                host, t, owner, repo, id.toString(), tag, name, body,
                if (draft) "true" else "false", if (prerelease) "true" else "false",
                makeLatest,
            )
        }.takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        null
    }

    /**
     * 仓库当前「最新发布」的 id。
     *
     * 一次正式发布都没有、或引擎不可用时返回 null —— 两种情况下界面上都不该出现「最新发布」徽章，
     * 所以调用方不必区分（真要有区别也只是有没有徽章）。
     */
    suspend fun latestReleaseId(host: String, token: String, owner: String, repo: String): Long? =
        try {
            api(host, token) { t -> nativeLatestReleaseId(host, t, owner, repo) }
                .takeIf { !it.startsWith("ERROR:") }
                ?.trim()
                ?.toLongOrNull()
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null
        }

    /**
     * 生成发布说明（`{"name":…,"body":…}`；null 表示失败）。
     *
     * 自动起草依赖两件事，缺一不可：已填写的 tag，以及（可选的）目标分支 ——
     * 底层会把 `target_commitish` 一并送上去，GitHub 按「分支…tag」之间的合并记录起草。
     */
    suspend fun generateReleaseNotes(
        host: String, token: String, owner: String, repo: String,
        tag: String, targetCommitish: String = "",
    ): String? = try {
        api(host, token) { t -> nativeGenerateReleaseNotes(host, t, owner, repo, tag, targetCommitish) }
            .takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        null
    }

    /** 删除 release（null = 成功）。 */
    suspend fun deleteRelease(host: String, token: String, owner: String, repo: String, id: Long): String? =
        try {
            engineErrorOrNull(api(host, token) { t -> nativeDeleteRelease(host, t, owner, repo, id.toString()) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }

    /** 发表 issue 评论（null = 成功，非 null = 错误消息）。 */
    suspend fun createIssueComment(host: String, token: String, owner: String, repo: String, number: Long, body: String): String? =
        try {
            engineErrorOrNull(api(host, token) { t -> nativeCreateIssueComment(host, t, owner, repo, number.toString(), body) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }

    /**
     * 关闭 / 重新打开 issue 并指定原因（null = 成功，非 null = 错误消息）。
     *
     * `stateReason` 取 `completed` / `not_planned` / `reopened`；
     * 只传 `state=closed` 时 GitHub 一律按 `completed` 归档，因此「不计划实施」必须走这里。
     */
    suspend fun updateIssueState(
        host: String,
        token: String,
        owner: String,
        repo: String,
        number: Long,
        state: String,
        stateReason: String,
    ): String? =
        try {
            engineErrorOrNull(api(host, token) { t -> nativeUpdateIssueState(host, t, owner, repo, number.toString(), state, stateReason) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }

    /** 关闭 / 重新打开 issue（null = 成功，非 null = 错误消息）。 */
    suspend fun updateIssue(host: String, token: String, owner: String, repo: String, number: Long, state: String): String? =
        try {
            engineErrorOrNull(api(host, token) { t -> nativeUpdateIssue(host, t, owner, repo, number.toString(), state) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }

    /** 仓库标签列表（返回原始 JSON；null = 失败）。 */
    suspend fun listLabels(host: String, token: String, owner: String, repo: String): String? =
        try {
            api(host, token) { t -> nativeListLabels(host, t, owner, repo) }.takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null
        }

    /** 修改仓库默认分支（null = 成功）。 */
    suspend fun updateDefaultBranch(host: String, token: String, owner: String, repo: String, branch: String): String? =
        try {
            engineErrorOrNull(api(host, token) { t -> nativeUpdateDefaultBranch(host, t, owner, repo, branch) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }

    /**
     * 设置 libgit2 HTTP 代理（立即对之后的 fetch / push / clone 生效）。
     *
     * 值由**密文库**持久化（可能含 `user:pass@`），App 启动时重放一次 —— Rust 侧不落盘。
     * 形如 `http://127.0.0.1:7890`；空串清除。注意 libgit2（1.7.2 / 1.9.8）的 HTTP 传输只支持
     * http(s) 代理，`socks5://` 会被当成 HTTP 代理连（失败），不支持 SOCKS。
     */
    fun setGitProxy(dir: String, proxy: String): Boolean = try {
        !nativeSetGitProxy(dir, proxy).startsWith("ERROR:")
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        false
    }

    /**
     * 丢弃进程内共享的 HTTP 客户端（连接池 / TLS 会话随之释放），下一次请求重建。
     *
     * 两份都丢（共享 + 上传专用）：网络路径变了才需要（VPN 接入 / 断开、换网）——
     * 池里的连接是在**切换前的网络**上握手完成的，新路径上复用它们只会一路超时。
     * 判定与调用时机见 [NetworkWatch]。
     *
     * 在途请求不受影响 —— 它们各自持有客户端的引用计数，这里丢的是「以后新建请求要用的那一份」。
     */
    fun resetHttpClient(): Boolean = try {
        !nativeResetHttpClient().startsWith("ERROR:")
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        false
    }

    /** 更新当前用户资料（PATCH /user，body 为 JSON；null = 成功）。 */
    suspend fun updateProfile(host: String, token: String, body: String): String? =
        try {
            engineErrorOrNull(api(host, token) { t -> nativeUpdateProfile(host, t, body) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }

    /** 删除仓库（null = 成功）。 */
    suspend fun deleteRepo(host: String, token: String, owner: String, repo: String): String? =
        try {
            engineErrorOrNull(api(host, token) { t -> nativeDeleteRepo(host, t, owner, repo) })
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            ENGINE_UNAVAILABLE
        }

    // ── 工作流手动触发（workflow_dispatch） ──

    /**
     * 解析工作流 YAML 的 `on.workflow_dispatch`（返回 JSON：`{enabled, inputs[]}`）。
     *
     * 纯本地解析（yaml-rust2），不走网络；失败返回 null。
     */
    fun parseWorkflowInputs(yaml: String): String? = try {
        nativeParseWorkflowInputs(yaml).takeIf { it.isNotBlank() && !it.startsWith("ERROR:") }
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        null
    }

    /**
     * 手动触发工作流（`POST /actions/workflows/{id}/dispatches`）。
     * @param workflowId 工作流 id（数字以字符串传递，沿用现有 JNI 约定）
     * @param ref 分支或标签名
     * @param inputsJson 输入参数 JSON 对象字符串（如 `{"version":"1.0.13"}`）
     * @return null = 成功（GitHub 返回 204）；其他 = 失败原因
     */
    suspend fun dispatchWorkflow(
        host: String,
        token: String,
        owner: String,
        repo: String,
        workflowId: Long,
        ref: String,
        inputsJson: String,
    ): String? = try {
        engineErrorOrNull(api(host, token) { t -> nativeDispatchWorkflow(host, t, owner, repo, workflowId.toString(), ref, inputsJson) })
    } catch (e: Throwable) {
        if (e is CancellationException) throw e
        ENGINE_UNAVAILABLE
    }
}