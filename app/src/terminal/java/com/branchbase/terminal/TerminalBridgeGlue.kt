package com.branchbase.terminal

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.branchbase.core.EngineCodes
import com.branchbase.core.RustBridge
import com.branchbase.core.SessionRepository
import com.branchbase.core.engineErrorStatus
import com.branchbase.core.parseEngineErrorCode
import com.branchbase.ui.profile.RepoItem
import com.branchbase.ui.profile.parseRepos
import com.branchbase.ui.repository.IssueDetail
import com.branchbase.ui.repository.IssueItem
import com.branchbase.ui.repository.PullDetail
import com.branchbase.ui.repository.PullItem
import com.branchbase.ui.repository.RepoInfo
import com.branchbase.ui.repository.isSafeExternalUrl
import com.branchbase.ui.repository.parseIssueDetail
import com.branchbase.ui.repository.parseIssues
import com.branchbase.ui.repository.parsePullDetail
import com.branchbase.ui.repository.parsePulls
import com.branchbase.ui.repository.parseRepoInfo
import com.branchbase.ui.repository.sessionInfo
import com.branchbase.ui.task.TaskRecord
import com.branchbase.ui.task.TaskStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 能力桥的壳侧接线：把界面背后的同一套实现（`RustBridge` + 同一批解析器、`TaskStore`、外跳守卫）
 * 交给 `:terminal` 的命令层。**只读** —— 没有任何一条会写远端。
 *
 * ## 为什么在这个源集里
 *
 * 本目录（`app/src/terminal/java`）只加进带 `:terminal` 的通道：这里在编译期引用 `:terminal` 的类型，
 * 放进 `src/main` 的话不带终端的正式版编不过。由 `TerminalTaskGlue.install` 装进来（`BranchbaseApp` 按类名调它）。
 *
 * 令牌只在内存里传给引擎（与界面同一条 `RustBridge` 通道，含 401 续期），**不进环境变量、不进日志、不进响应**。
 */
internal object TerminalBridgeGlue : TerminalBridgeHost {

    @Volatile
    private var app: Context? = null

    @JvmStatic
    fun install(context: Context) {
        app = context.applicationContext
        // 本机动作要先挂上：它数「界面在不在前台」，第一条会话是在终端页首帧里建的，那时页面早已 onResume
        TerminalBridge.install(context)
        TerminalBridge.host = this
    }

    override suspend fun repoList(limit: Int): List<BridgeRepo> {
        val session = session()
        // 引擎一次给 100 个（`/user/repos?per_page=100`，没有翻页入口），顺序就是界面仓库列表的顺序。
        val json = bridgeEngineResult(RustBridge.getMyRepos(session.host, session.token))
        return parseRepos(json, me = session.login).take(limit).map { it.toBridgeRepo() }
    }

    override suspend fun repoView(owner: String, name: String): BridgeRepoDetail {
        val session = session()
        val info = parseRepoInfo(bridgeEngineResult(RustBridge.getRepoInfo(session.host, session.token, owner, name)))
            ?: throw unexpectedResponse()
        return info.toBridgeRepoDetail(session.host)
    }

    override suspend fun issueList(owner: String, name: String, state: BridgeListState, limit: Int): List<BridgeIssue> {
        val session = session()
        val path = "/repos/$owner/$name/issues?state=${state.wire}&per_page=$limit"
        return parseIssues(bridgeEngineResult(RustBridge.getJson(session.host, session.token, path))).map { it.toBridgeIssue() }
    }

    override suspend fun issueView(owner: String, name: String, number: Long): BridgeIssueDetail {
        val session = session()
        val path = "/repos/$owner/$name/issues/$number"
        val detail = parseIssueDetail(bridgeEngineResult(RustBridge.getJson(session.host, session.token, path)))
            ?: throw unexpectedResponse()
        return detail.toBridgeIssueDetail(session.host, owner, name)
    }

    override suspend fun pullList(owner: String, name: String, state: BridgeListState, limit: Int): List<BridgePull> {
        val session = session()
        val path = "/repos/$owner/$name/pulls?state=${state.wire}&per_page=$limit"
        return parsePulls(bridgeEngineResult(RustBridge.getJson(session.host, session.token, path))).map { it.toBridgePull() }
    }

    override suspend fun pullView(owner: String, name: String, number: Long): BridgePullDetail {
        val session = session()
        val path = "/repos/$owner/$name/pulls/$number"
        val detail = parsePullDetail(bridgeEngineResult(RustBridge.getJson(session.host, session.token, path)))
            ?: throw unexpectedResponse()
        return detail.toBridgePullDetail(session.host, owner, name)
    }

    override suspend fun taskList(): List<BridgeTask> {
        val context = app ?: throw notInstalled()
        return TaskStore.list(context).map { it.toBridgeTask() }
    }

    override suspend fun open(url: String) {
        val context = app ?: throw notInstalled()
        if (!isSafeExternalUrl(url)) {
            throw TerminalBridgeException(
                TerminalBridgeErrorCode.UNSAFE_URL,
                "only http(s) URLs can be opened",
                TerminalBridgeExit.USAGE,
            )
        }
        withContext(Dispatchers.Main) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                // 从拿到焦点的 Activity 发起（命令层已确认它在）：用应用上下文 + NEW_TASK 发起时，
                // 这台机的系统会弹「应用启动确认」而不是直接打开浏览器（真机）。
                val activity = TerminalBridge.focusedActivity()
                if (activity != null) {
                    activity.startActivity(intent)
                } else {
                    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }.getOrElse {
                throw TerminalBridgeException(
                    TerminalBridgeErrorCode.UNAVAILABLE,
                    "no app on this device can open the link",
                    TerminalBridgeExit.UNAVAILABLE,
                )
            }
        }
    }

    /** 当前账号的会话（host / token / login）；没登录就是 `NOT_SIGNED_IN`。 */
    private suspend fun session(): BridgeSession {
        val context = app ?: throw notInstalled()
        // 平时主界面早已装载过（幂等）；这里兜底走主线程，与界面那条路一致。
        withContext(Dispatchers.Main) { SessionRepository.ensureLoaded(context) }
        val active = SessionRepository.active.value
            ?: throw TerminalBridgeException(
                TerminalBridgeErrorCode.NOT_SIGNED_IN,
                "no account is signed in",
                TerminalBridgeExit.AUTH,
            )
        val (host, token, login) = sessionInfo(active.session)
        if (token.isBlank()) {
            throw TerminalBridgeException(
                TerminalBridgeErrorCode.NOT_SIGNED_IN,
                "the signed-in account has no access token",
                TerminalBridgeExit.AUTH,
            )
        }
        return BridgeSession(host, token, login)
    }

    private fun notInstalled(): TerminalBridgeException = TerminalBridgeException(
        TerminalBridgeErrorCode.UNAVAILABLE,
        "the bridge is not installed",
        TerminalBridgeExit.BRIDGE,
    )

    private fun unexpectedResponse(): TerminalBridgeException = TerminalBridgeException(
        TerminalBridgeErrorCode.ENGINE,
        "the engine returned a response this app cannot read",
    )
}

/** 一次调用要用的会话三元组。 */
private data class BridgeSession(val host: String, val token: String, val login: String)

/** 引擎的返回：成功是 JSON，失败是 `ERROR:<CODE>[:<detail>]`（或空）。 */
internal fun bridgeEngineResult(raw: String?): String {
    if (raw == null) throw TerminalBridgeException(TerminalBridgeErrorCode.ENGINE, "the engine returned no response")
    if (!raw.startsWith("ERROR:")) return raw
    throw bridgeEngineFailure(raw)
}

/** 引擎失败串 → 桥的错误码 / 退出码（HTTP 状态码只认 `engineErrorStatus` 这一处）。 */
internal fun bridgeEngineFailure(raw: String): TerminalBridgeException {
    val status = engineErrorStatus(raw)
    val code = parseEngineErrorCode(raw)?.code
    return when {
        status == 401 -> TerminalBridgeException(TerminalBridgeErrorCode.UNAUTHORIZED, "authentication failed (HTTP 401)", TerminalBridgeExit.AUTH)
        status == 404 -> TerminalBridgeException(TerminalBridgeErrorCode.NOT_FOUND, "not found (HTTP 404)", TerminalBridgeExit.NOT_FOUND)
        status == 403 -> TerminalBridgeException(TerminalBridgeErrorCode.FORBIDDEN, "forbidden or rate limited (HTTP 403)")
        status == 429 -> TerminalBridgeException(TerminalBridgeErrorCode.RATE_LIMITED, "rate limited (HTTP 429)")
        status != null -> TerminalBridgeException(TerminalBridgeErrorCode.ENGINE, "GitHub returned HTTP $status")
        code == EngineCodes.NETWORK -> TerminalBridgeException(TerminalBridgeErrorCode.NETWORK, "the request could not be sent or received")
        code == EngineCodes.ENGINE_UNAVAILABLE -> TerminalBridgeException(TerminalBridgeErrorCode.ENGINE, "the engine is not available")
        else -> TerminalBridgeException(
            TerminalBridgeErrorCode.ENGINE,
            "the engine failed: " + raw.removePrefix("ERROR:").take(160),
        )
    }
}

internal fun RepoItem.toBridgeRepo(): BridgeRepo = BridgeRepo(
    fullName = fullName,
    description = description,
    isPrivate = isPrivate,
    language = language,
    stars = stars,
    forks = forks,
)

internal fun RepoInfo.toBridgeRepoDetail(host: String): BridgeRepoDetail = BridgeRepoDetail(
    fullName = fullName,
    description = description.takeIf { it.isNotBlank() },
    owner = ownerLogin,
    ownerType = ownerType,
    isPrivate = isPrivate,
    isFork = isFork,
    archived = archived,
    parent = parentFullName,
    defaultBranch = defaultBranch,
    license = license,
    stars = stars,
    forks = forks,
    watchers = watchers,
    canPush = canPush,
    url = "https://$host/$fullName",
)

internal fun IssueItem.toBridgeIssue(): BridgeIssue = BridgeIssue(
    number = number,
    title = title,
    state = state,
    author = author,
    createdAt = createdAt,
    labels = labels.map { it.name },
)

internal fun IssueDetail.toBridgeIssueDetail(host: String, owner: String, name: String): BridgeIssueDetail = BridgeIssueDetail(
    number = number,
    title = title,
    state = state,
    stateReason = stateReason,
    body = body,
    author = author,
    createdAt = createdAt,
    labels = labels.map { it.name },
    assignees = assignees,
    milestone = milestone,
    comments = commentsCount,
    url = "https://$host/$owner/$name/issues/$number",
)

internal fun PullItem.toBridgePull(): BridgePull = BridgePull(
    number = number,
    title = title,
    state = displayState,
    author = author,
    createdAt = createdAt,
)

internal fun PullDetail.toBridgePullDetail(host: String, owner: String, name: String): BridgePullDetail = BridgePullDetail(
    number = number,
    title = title,
    state = state,
    merged = merged,
    mergeable = mergeable,
    author = author,
    createdAt = createdAt,
    base = baseRef,
    head = headRef,
    headRepo = headRepoFullName,
    body = body,
    url = "https://$host/$owner/$name/pull/$number",
)

internal fun TaskRecord.toBridgeTask(): BridgeTask = BridgeTask(
    id = id,
    title = title,
    kind = kind.name,
    status = status.name,
    createdAt = createdAt,
    updatedAt = updatedAt,
    finishedAt = finishedAt,
    progress = progress,
    detail = detail,
)
