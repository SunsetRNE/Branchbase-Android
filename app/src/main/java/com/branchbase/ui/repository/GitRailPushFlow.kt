package com.branchbase.ui.repository

import android.content.Context
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.EngineError
import com.branchbase.core.EngineCodes
import com.branchbase.core.GitPushToForkResult
import com.branchbase.core.RustBridge
import com.branchbase.core.engineErrorOrRaw
import com.branchbase.core.parseEngineError
import com.branchbase.theme.Primer
import com.branchbase.ui.decision.parseGitStatus
import com.branchbase.ui.log.Logger
import com.branchbase.ui.task.TaskKind
import com.branchbase.ui.task.TaskStore
import com.branchbase.uikit.rail.RailOverlayActions
import com.branchbase.uikit.rail.RailOverlayAnchor
import com.branchbase.uikit.rail.RailOverlayCard
import com.branchbase.uikit.rail.RailOverlayGeometry
import com.branchbase.uikit.rail.RailOverlayTextRow
import com.branchbase.uikit.rail.RailOverlayTitle
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「推送」的链路状态机（§5.3.3）：**二次判定 → 确认弹窗（默认创建 fork）→ 先判同名 →
 * （同名非 fork）改名弹窗 → 建 fork → `gitPushToFork`（原远端保留为 `upstream`、`origin`
 * 改指向、失败回滚）→ 结果反馈**。
 *
 * 四条底线（钉子盯的就是这四条）：
 * 1. **不静默 fork**：无写权限时必经确认弹窗；取消 = 不推送、不创建、不改 `origin`。
 * 2. **取消是真的取消**：协程 `job.cancel()` **之外**还有一道 `@Volatile cancelled` 显式闸门 ——
 *    `myRepoState` / `createFork` / `gitPushToFork` 这些网络 / 引擎调用**不保证可取消**，
 *    闸门在 `createFork()` 与 `pushToFork()` 之前各把一次。
 * 3. **判定失败 / 同名查询失败不弹 fork 框、不当成「可用」**：如实报「无法确认」，给重试。
 * 4. **组织禁用复刻**（`forkDecision` = `DISABLED`）→ 不弹这个框，只给原因；
 *    `LIST_ONLY`（自己的仓库但 `permissions.push = false`）→ **也不弹创建框**（建了也是 422），
 *    如实报无写权限 + 给「打开我的复刻」出口。
 *
 * 二次判定查的是**本地 `origin` 真正指向的那个远端**（由 `gitStatus` 的 `remoteUrl` 反推），
 * 不是页面上的 `owner/repo`：复刻成功后 `origin` 已经指向自己的复刻，再点推送时必须按复刻的权限判。
 * 解析不出地址 = 不可确认（不弹 fork 框）。
 *
 * 「有权限」时走 A 链路直推；**被远端以 403 拒绝时先认稳定码 `REMOTE_DENIED`，再主动查一次权限**
 * —— 确认无写权限才进同一个确认弹窗（§5.3.3 的 ⑥）；查到有权限（多半是限流）或查不到 → 如实报错。
 */
@Stable
internal class GitRailPushFlow(
    private val host: GitRailHost,
    internal val page: GitRailPage,
    private val context: Context,
    private val dir: String,
    private val branch: String,
    private val repoName: String,
) {

    /** 这条链路属于哪一页（宿主据此在换页 / 离开页面时把它停掉）。 */
    internal val pageToken: String get() = page.pageToken

    var step by mutableStateOf<Step>(Step.Checking)
        private set

    /** 正在发请求（确认 / 创建 / 推送）：按钮置灰，避免重复发起。 */
    var busy by mutableStateOf(false)
        private set

    /** 改名弹窗里的名字（预填仓库名；用户自己改，不替用户猜）。 */
    var renameName by mutableStateOf("")
        private set

    var renameCheck by mutableStateOf(RenameCheck.Idle)
        private set

    /** 链路在跑的那一个协程（取消时连它一起 `cancel`）。 */
    private var job: Job? = null

    /**
     * 显式闸门：`job.cancel()` 只保证「没开始的代码不再跑」，**不保证已经在跑的引擎 / 网络调用
     * 会中途停下**。所以在动仓库的两个动作之前各查一次这个标志。
     */
    @Volatile
    private var cancelled = false

    /** 这次推送真正要去的远端（由本地 `origin` 的地址反推）。 */
    private var targetOwner: String = page.owner
    private var targetRepo: String = page.repo

    /** 动 `origin` 之前的地址（结果反馈里要如实写出「原地址」）。 */
    private var originUrl: String = ""

    /** 这次推送真正要去的远端全名（确认弹窗的文案用它，不拿页面上的 `owner/repo` 充数）。 */
    internal val targetFullName: String get() = "$targetOwner/$targetRepo"

    sealed interface Step {
        /** 正在做二次判定（还没有任何弹窗；此时根层提示条写着「正在确认推送权限…」）。 */
        data object Checking : Step

        /** 确认弹窗。[existingFork] 非空 = 「已有自己的复刻」变体（推到它，不重复创建）。 */
        data class Confirm(val existingFork: String?) : Step

        /** 改名弹窗（当前账号下已有同名仓库、且它不是本仓库的 fork）。 */
        data object Rename : Step
    }

    enum class RenameCheck { Idle, Checking, Available, Taken, Invalid, Unknown }

    fun start() {
        // 没有任何一步是静默的：二次判定回来之前根层提示条先说「正在确认推送权限…」
        host.hint = GitRailHint(context.getString(R.string.state_checking_push_permission))
        job = host.scope.launch { checkPermission() }
    }

    /** 取消 = 什么都没发生（不推送、不创建、不改 `origin`）。 */
    fun cancel() {
        cancelled = true
        job?.cancel()
        host.closePushFlow()
    }

    // ── ① 把「这次推送要去哪」钉到本地 `origin` 的地址上 ───────────────────────

    /**
     * 由 `gitStatus` 的 `remoteUrl` 反推 `owner/repo`（`https://host/o/r.git` 与
     * `git@host:o/r.git` 两种形状）。解析不出来 → `false`（调用方按「不可确认」处理）。
     */
    private suspend fun resolveTarget(): Boolean {
        val status = runCatching {
            RustBridge.gitStatus(dir)?.let { parseGitStatus(it) }
        }.getOrNull() ?: return false
        val url = status.remoteUrl.trim()
        if (url.isBlank()) return false
        val parsed = remoteFullName(url) ?: return false
        targetOwner = parsed.first
        targetRepo = parsed.second
        originUrl = url
        return true
    }

    // ── ② 二次判定 ────────────────────────────────────────────────────────────

    private suspend fun checkPermission() {
        if (cancelled) return
        if (!resolveTarget()) {
            unconfirmable()
            return
        }
        val info = RepoActions.repoInfoNow(page.host, page.token, targetOwner, targetRepo)
        if (info == null) {
            unconfirmable()
            return
        }
        if (info.canPush) directPush() else openForkGate(info)
    }

    /** 判定本身失败：不弹 fork 框（避免误建 fork），如实报「无法确认权限」并让用户重试。 */
    private fun unconfirmable() {
        host.closeWithHint(context.getString(R.string.error_cannot_confirm_permission))
    }

    /** 有权限：直推（A 链路：任务中心 + `nff` 进分叉决策页 + 上游缺失先引导）。 */
    private suspend fun directPush() {
        val outcome = runLocalPush(context, dir, repoName, page.token)
        // 568：引擎调用与任务收尾走 NonCancellable（任务中心记真实结果）；页面已经不在了就别再写提示 / 调页面回调
        if (cancelled) return
        when (outcome) {
            LocalSyncOutcome.Success -> {
                host.closeWithHint(
                    context.getString(R.string.toast_pushed, repoName),
                    autoDismissMs = RESULT_HINT_MS,
                )
                page.onRefresh()
            }
            LocalSyncOutcome.Diverged -> {
                host.closePushFlow()
                page.onOpenForkDecision()
            }
            LocalSyncOutcome.NeedsUpstream -> {
                host.closePushFlow()
                page.onOpenUpstreamSetup()
            }
            is LocalSyncOutcome.Failed -> {
                // 状态读不到时沿用原来那句（`error_repo_status_engine_unavailable`），不包成「推送失败」
                val text = if (outcome.raw.isBlank()) outcome.reason
                else context.getString(R.string.error_push_failed, outcome.reason)
                if (outcome.raw.isNotBlank() && isRemoteDenied(outcome.raw)) recheckAfterDenied(text)
                else host.closeWithHint(text)
            }
        }
    }

    /** ⑥ 被远端以 403 拒绝：**再主动查一次权限**；确认无写权限才进同一个确认弹窗。 */
    private suspend fun recheckAfterDenied(reason: String) {
        if (cancelled) return
        if (!resolveTarget()) {
            host.closeWithHint(reason)
            return
        }
        val info = RepoActions.repoInfoNow(page.host, page.token, targetOwner, targetRepo)
        when {
            // 查不到 / 查到有权限（多半是限流）：如实报错，不替用户建 fork
            info == null || info.canPush -> host.closeWithHint(reason)
            else -> openForkGate(info)
        }
    }

    // ── ③ 确认弹窗 ────────────────────────────────────────────────────────────

    private suspend fun openForkGate(info: RepoInfo) {
        val decision = RepoRelationRules.forkDecision(page.viewerRelation, info, targetOwner, page.login)
        when (decision.mode) {
            ForkMode.DISABLED -> {
                // 组织禁用了复刻：没有可创建的 fork → 不弹这个框，如实给原因（不给假出口）
                host.disabledReason = decision.reason?.resolve(context)
                    ?: context.getString(R.string.state_fork_disabled)
                host.closePushFlow()
            }
            ForkMode.LIST_ONLY -> {
                // 不弹创建框（这种情况建 fork 只会被 422 挡回）：如实报无写权限 + 给「打开我的复刻」
                host.closeWithHint(
                    text = context.getString(R.string.note_no_write_permission),
                    actionLabel = context.getString(R.string.action_open_my_fork),
                    onAction = { page.onOpenRepo(page.login, targetRepo) },
                )
            }
            ForkMode.DIALOG -> {
                // 已有自己的复刻？查得到就换成「变体」文案；查不到不影响这一步（④ 会再判一次）
                val state = RepoActions.myRepoState(
                    page.host, page.token, page.login, targetRepo, "$targetOwner/$targetRepo",
                )
                host.dismissHint()
                step = Step.Confirm(existingFork = (state as? RepoActions.MyRepoState.ForkOf)?.fullName)
            }
        }
    }

    /** 用户确认：先判同名（④），再决定创建 / 推到已有复刻 / 改名。 */
    fun confirm() {
        if (busy) return
        busy = true
        job = host.scope.launch {
            try {
                if (cancelled) return@launch
                val state = RepoActions.myRepoState(
                    page.host, page.token, page.login, targetRepo, "$targetOwner/$targetRepo",
                )
                when (state) {
                    // 查询失败：绝不当成「可用」—— 不发起创建，给重试
                    RepoActions.MyRepoState.Unknown ->
                        host.closeWithHint(context.getString(R.string.error_cannot_check_name))
                    is RepoActions.MyRepoState.ForkOf -> pushToFork(state.fullName)
                    RepoActions.MyRepoState.Absent -> createFork(targetRepo)
                    is RepoActions.MyRepoState.Conflict -> {
                        renameName = targetRepo
                        renameCheck = RenameCheck.Idle
                        step = Step.Rename
                    }
                }
            } finally {
                busy = false
            }
        }
    }

    // ── ④′ 改名弹窗 ──────────────────────────────────────────────────────────

    fun onRenameName(value: String) {
        renameName = value
    }

    /**
     * 输入时的防抖校验（450 ms，沿用 `ForkSheet` 的口径）：名字合不合规则、当前账号下有没有同名仓库。
     * 「变绿」= 一次真实查询的结果；**查询失败不绿**（`Unknown`），确认按钮不可点。
     */
    suspend fun recheckRename() {
        val name = renameName.trim()
        if (!RepoRelationRules.isValidRepoName(name)) {
            renameCheck = RenameCheck.Invalid
            return
        }
        renameCheck = RenameCheck.Checking
        delay(RENAME_DEBOUNCE_MS)
        if (cancelled) return
        applyRenameState(
            name,
            RepoActions.myRepoState(page.host, page.token, page.login, name, "$targetOwner/$targetRepo"),
        )
    }

    /** 结果落到弹窗上之前先对一次名字：防抖期间用户又改过字时，旧结果不许落到新名字上。 */
    private fun applyRenameState(name: String, state: RepoActions.MyRepoState) {
        if (name != renameName.trim()) return
        renameCheck = when (state) {
            RepoActions.MyRepoState.Absent -> RenameCheck.Available
            // 同名且它就是本仓库的复刻：不是冲突，确认后直接推它
            is RepoActions.MyRepoState.ForkOf -> RenameCheck.Available
            is RepoActions.MyRepoState.Conflict -> RenameCheck.Taken
            RepoActions.MyRepoState.Unknown -> RenameCheck.Unknown
        }
    }

    /** 点确认：**再查一次**（防竞态）；第二次失败按不可确认处理，不发起创建。 */
    fun confirmRename() {
        if (busy || renameCheck != RenameCheck.Available) return
        busy = true
        job = host.scope.launch {
            try {
                if (cancelled) return@launch
                val name = renameName.trim()
                val state = RepoActions.myRepoState(
                    page.host, page.token, page.login, name, "$targetOwner/$targetRepo",
                )
                applyRenameState(name, state)
                when (state) {
                    // 仍冲突 / 查不到：留在弹窗里，确认按钮重新不可点
                    is RepoActions.MyRepoState.Conflict, RepoActions.MyRepoState.Unknown -> Unit
                    is RepoActions.MyRepoState.ForkOf -> pushToFork(state.fullName)
                    RepoActions.MyRepoState.Absent -> createFork(name)
                }
            } finally {
                busy = false
            }
        }
    }

    // ── ⑤ 创建 fork → origin 改指向（原远端保留为 upstream）→ 推送 ────────────

    private suspend fun createFork(name: String) {
        if (cancelled) return
        // 586：建复刻是网络调用、停不下来；协程一取消，`createFork` 返回后那句 `if (cancelled)` 根本跑不到
        // （挂起点直接抛 CancellationException）—— 复刻已经建出来了却没人告诉用户。整段走 NonCancellable。
        val result = withContext(NonCancellable) {
            RepoActions.createFork(
                context = context,
                host = page.host,
                token = page.token,
                owner = targetOwner,
                repo = targetRepo,
                organization = "",
                name = name,
                defaultBranchOnly = false,
            )
        }
        if (cancelled) {
            // 页面已经不在了：复刻**已经建出来了**（或已提交）。如实说一句，不让它悄悄多一个仓库。
            // 这条提示带 `orphan`：离开页面不清（见 GitRailHost.clear / absent）。
            if (result.error == null) {
                host.showOrphanHint(
                    context.getString(
                        if (result.fullName.isNullOrBlank()) R.string.state_fork_submitted
                        else R.string.state_fork_created_not_pushed,
                    ),
                )
            }
            return
        }
        val error = result.error
        val fullName = result.fullName
        when {
            error != null -> host.closeWithHint(context.getString(R.string.error_fork_failed, error))
            // GitHub 异步创建（202）：复刻还没就绪，这一趟不推、不改 origin
            fullName.isNullOrBlank() -> host.closeWithHint(context.getString(R.string.state_fork_submitted))
            else -> pushToFork(fullName)
        }
    }

    private suspend fun pushToFork(forkFullName: String) {
        if (cancelled) return
        val url = "https://${page.host}/$forkFullName.git"
        // 568：引擎调用是阻塞的、停不下来；协程一取消，任务中心那条就永远停在「运行中」。
        // 所以从建任务到任务收尾整段走 NonCancellable，界面反馈放到后面、由 `cancelled` 闸门挡。
        val result = withContext(NonCancellable) {
            val taskId = TaskStore.start(context, TaskKind.PUSH, context.getString(R.string.action_push_repo, repoName))
            val pushed = RustBridge.gitPushToFork(dir, url, branch, page.token)
            // 日志专用名（固定中文，见 i18n 规范 §7；`I18nUiTextTest` 只放行名字带 logLabel 的行）。
            val logLabel = "git push -u origin $branch → $forkFullName ($repoName) → $pushed"
            Logger.net(logLabel, "LocalGit")
            when (pushed) {
                is GitPushToForkResult.Pushed ->
                    TaskStore.success(context, taskId, context.getString(R.string.toast_pushed_branch, branch))
                // 引擎已回滚 origin（原远端保留为 upstream）；分叉仍走既有决策页
                GitPushToForkResult.Diverged ->
                    TaskStore.fail(context, taskId, context.getString(R.string.state_push_rejected))
                is GitPushToForkResult.Failed ->
                    TaskStore.fail(context, taskId, context.engineErrorOrRaw(pushed.raw))
            }
            pushed
        }
        // 页面已经不在了：任务中心已记下真实结果，提示条与页面回调就别再写了
        if (cancelled) return
        when (result) {
            is GitPushToForkResult.Pushed -> {
                val parts = forkFullName.split("/", limit = 2)
                val forkOwner = parts.first()
                val forkRepo = parts.getOrElse(1) { targetRepo }
                // 结果反馈必须**如实**写清 origin 的去向与 upstream 留没留成（§7.4.1 第 9 条）：
                // `conflict`（upstream 已指向别处）与 `none`（原本没有 origin）时那句话是假的。
                host.closeWithHint(
                    text = pushedText(forkFullName, result),
                    actionLabel = context.getString(R.string.action_open_my_fork),
                    onAction = { page.onOpenRepo(forkOwner, forkRepo) },
                )
                page.onRefresh()
            }
            // 引擎已回滚 origin（原远端保留为 upstream）；分叉仍走既有决策页
            GitPushToForkResult.Diverged -> {
                host.closePushFlow()
                page.onOpenForkDecision()
            }
            is GitPushToForkResult.Failed -> {
                host.closeWithHint(
                    context.getString(R.string.error_push_failed, context.engineErrorOrRaw(result.raw)),
                )
            }
        }
    }

    /** 推送成功后的那句话：按 `upstream` 的结局与「分支上游设没设上」如实说。 */
    private fun pushedText(forkFullName: String, result: GitPushToForkResult.Pushed): String {
        val base = when (result.upstream) {
            GitPushToForkResult.UpstreamOutcome.Created,
            GitPushToForkResult.UpstreamOutcome.Same,
            -> context.getString(R.string.state_origin_now_points_to, forkFullName)
            GitPushToForkResult.UpstreamOutcome.Conflict ->
                context.getString(R.string.state_origin_upstream_conflict, forkFullName, originUrl)
            GitPushToForkResult.UpstreamOutcome.None ->
                context.getString(R.string.state_origin_no_upstream, forkFullName)
        }
        return if (result.upstreamSet) base
        else base + context.getString(R.string.note_upstream_not_set_after_push)
    }

    private companion object {
        /** 改名弹窗的输入防抖（沿用 `ForkSheet` 的 450 ms，不新造数字）。 */
        const val RENAME_DEBOUNCE_MS = 450L

        /** 纯结果反馈的停留时长。 */
        const val RESULT_HINT_MS = 4000L
    }
}

/** 引擎结果是不是「被远端以 403 拒绝」（认**稳定码**，不看错误文本里有没有 "403"）。 */
private fun isRemoteDenied(raw: String): Boolean =
    (parseEngineError(raw) as? EngineError.Coded)?.code == EngineCodes.REMOTE_DENIED

/**
 * 远端地址 → `owner/repo`（`https://host/o/r.git` 与 `git@host:o/r.git` 两种形状）。
 * 解析不出来返回 `null` —— 调用方按「不可确认」处理，不猜。
 */
private fun remoteFullName(url: String): Pair<String, String>? {
    val trimmed = url.trim().removeSuffix(".git").trimEnd('/')
    val path = if (trimmed.contains("://")) {
        trimmed.substringAfter("://").substringAfter('/', "")
    } else {
        trimmed.substringAfter(':', trimmed)
    }
    val parts = path.split('/').filter { it.isNotBlank() }
    if (parts.size < 2) return null
    return parts[parts.size - 2] to parts.last()
}

/**
 * 推送链路的两个弹窗（确认 / 改名）。`Checking` 阶段什么都不画（提示条在根层）。
 *
 * 560 / 561：确认弹窗与改名弹窗都从 `AlertDialog`（独立窗口，盖住侧轨本体、返回键到不了根层那一个处理器）
 * 改成根层自绘的贴轨弹窗卡 `RailOverlayCard(modal = true)` —— 压暗正文但让开侧轨那一列；
 * 返回键由根层宿主交给 `GitRailHost.onModalBack()`。
 */
@Composable
internal fun BoxScope.GitRailPushDialogs(flow: GitRailPushFlow, geometry: RailOverlayGeometry) {
    when (val step = flow.step) {
        GitRailPushFlow.Step.Checking -> Unit
        is GitRailPushFlow.Step.Confirm -> GitRailConfirmCard(flow, step.existingFork, geometry)
        GitRailPushFlow.Step.Rename -> GitRailRenameCard(flow, geometry)
    }
}

/** 确认弹窗：四要素（无写权限 / 将创建复刻 / 取消 = 什么都不发生 / 确认后才执行）一个字不改，只换载体。 */
@Composable
private fun BoxScope.GitRailConfirmCard(
    flow: GitRailPushFlow,
    existing: String?,
    geometry: RailOverlayGeometry,
) {
    val title = stringResource(R.string.confirm_push_fork_title)
    val target = existing ?: "${flow.page.login}/${flow.page.repo}"
    // 弹窗打开时焦点落在确认按钮上（独立窗口的 AlertDialog 原本就做这件事）。
    val confirmFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { confirmFocus.requestFocus() } }
    RailOverlayCard(
        geometry = geometry,
        anchor = RailOverlayAnchor.Bottom,
        paneTitle = title,
        // 请求在途时点外面 / 返回不许关（关了就停不下来）
        onDismiss = { if (!flow.busy) flow.cancel() },
        modal = true,
    ) {
        RailOverlayTitle(title)
        RailOverlayTextRow(
            stringResource(
                if (existing == null) R.string.confirm_push_fork_body
                else R.string.confirm_push_existing_fork_body,
                flow.targetFullName,
                target,
            ),
            divider = false,
        )
        RailOverlayActions {
            TextButton(
                onClick = { flow.confirm() },
                enabled = !flow.busy,
                modifier = Modifier.focusRequester(confirmFocus),
            ) {
                // 文字角色（与设置页说明弹窗的确认按钮同一套），不拿填充色 Blue500 当文字
                Text(
                    stringResource(
                        if (existing == null) R.string.action_push_to_fork
                        else R.string.action_push_to_existing_fork,
                    ),
                    color = Primer.AccentText,
                )
            }
            TextButton(onClick = { flow.cancel() }, enabled = !flow.busy) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    }
}

/**
 * 改名弹窗（同名但**不是**本仓库的 fork）：预填仓库名、红色说清冲突、名字可用时变绿、
 * **确认按钮只在名称可用时可点**。取消 = 不推送、不创建、不改 `origin`。
 *
 * 561：与确认弹窗一样从 `AlertDialog` 换成根层自绘的贴轨弹窗卡。输入框留在 `ImeContentHost` 的组合树里，
 * 键盘让位由根宿主统一做（`imePadding()`），这里不再自己补。
 */
@Composable
private fun BoxScope.GitRailRenameCard(flow: GitRailPushFlow, geometry: RailOverlayGeometry) {
    LaunchedEffect(flow.renameName) { flow.recheckRename() }
    // 提示是**文字**：用文字角色（`SuccessText` / `DangerText`），不拿填充色 `Green500` / `Red500` 顶替
    // —— 后者压在弹窗白底上只有 4.0 左右，低于 WCAG AA 的 4.5（`ui-design.md` §2「文字色 ≠ 填充色」）。
    val (message, color) = when (flow.renameCheck) {
        GitRailPushFlow.RenameCheck.Idle, GitRailPushFlow.RenameCheck.Checking ->
            stringResource(R.string.state_checking_name, flow.page.login) to Primer.TextTertiary
        GitRailPushFlow.RenameCheck.Available ->
            stringResource(R.string.state_name_available, flow.page.login) to Primer.SuccessText
        GitRailPushFlow.RenameCheck.Taken ->
            stringResource(R.string.note_name_taken_not_fork, flow.page.login, flow.renameName.trim()) to Primer.DangerText
        GitRailPushFlow.RenameCheck.Invalid -> stringResource(R.string.error_name_invalid) to Primer.DangerText
        GitRailPushFlow.RenameCheck.Unknown -> stringResource(R.string.error_cannot_check_name) to Primer.DangerText
    }
    val title = stringResource(R.string.rename_fork_title)
    // 弹窗打开时焦点落在输入框上（独立窗口的 AlertDialog 原本就做这件事：打开即可改名）。
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fieldFocus.requestFocus() } }
    RailOverlayCard(
        geometry = geometry,
        anchor = RailOverlayAnchor.Bottom,
        paneTitle = title,
        onDismiss = { if (!flow.busy) flow.cancel() },
        modal = true,
    ) {
        RailOverlayTitle(title)
        Column(Modifier.padding(horizontal = RenameFieldPadH)) {
            OutlinedTextField(
                value = flow.renameName,
                onValueChange = flow::onRenameName,
                singleLine = true,
                label = { Text(stringResource(R.string.fork_sheet_name)) },
                modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus),
            )
            Text(
                message,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = color,
                modifier = Modifier.padding(top = RenameMessageGap),
            )
        }
        RailOverlayActions {
            TextButton(
                onClick = { flow.confirmRename() },
                enabled = flow.renameCheck == GitRailPushFlow.RenameCheck.Available && !flow.busy,
            ) {
                Text(stringResource(R.string.action_push_to_fork), color = Primer.AccentText)
            }
            TextButton(onClick = { flow.cancel() }, enabled = !flow.busy) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    }
}

/** 改名弹窗里输入框块的左右内边距（与弹窗卡行的 16dp 同一档；`:app` 拿不到容器里的 internal 常量）。 */
private val RenameFieldPadH = 16.dp

/** 输入框与下面那行校验提示之间的留白。 */
private val RenameMessageGap = 4.dp
