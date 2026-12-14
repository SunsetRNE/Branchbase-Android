package com.branchbase.ui.repository

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.branchbase.R
import com.branchbase.ui.profile.CommitMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 一页报给根层 Git 宿主的**上下文**（页面 → 根层侧栏的单向通道）。
 *
 * 侧栏挂在根层（与应用根上的悬浮球同层），页面只负责「我是谁、现在什么状态、这些出口往哪走」；
 * 组件页内容、动作段、状态胶囊都由 [GitRailContribution] 按这份上下文算出来。
 *
 * 回调都是页面自己的状态写入（`showBranchManage = true` 之类），**没有写设置的通道** ——
 * 与翻译宿主「页面只上报快照、只接受命令」同一条口径。
 *
 * @param pageToken 页面身份（路由 + tab）；变了侧栏整体收起（§4.13）
 * @param relation 当前账号与仓库的关系。**只用于「写动作给不给提示」，不再决定侧栏出不出现**；
 *   参数没有默认值 —— 宿主漏传要编不过，不是静默降级成「可写」
 * @param active 这一页此刻是不是可见（保活 Tab 下隐藏的页不该继续声明）
 * @param openGitPanel 深链接：进来就展开并直接打开「工作区」组件页（设置 → 本地仓库的「进入」）
 * @param refreshTick 宿主的刷新计数（提交 / 推送 / 加深成功后自增）
 * @param otherBranch 「对比分支」要用的另一个分支（没有就不给这一枚）
 */
@Stable
internal class GitRailPage(
    val pageToken: String,
    val owner: String,
    val repo: String,
    val host: String,
    val token: String,
    val login: String,
    val mode: CommitMode?,
    val relation: RepoRelation,
    val filePath: String? = null,
    val active: Boolean = true,
    val openGitPanel: Boolean = false,
    val refreshTick: Int = 0,
    val viewerRelation: RepoViewerRelation? = null,
    val repoInfo: RepoInfo? = null,
    val upstream: UpstreamRelation? = null,
    val defaultBranch: String = "main",
    val otherBranch: String? = null,
    val onRefresh: () -> Unit,
    /**
     * 动作段「刷新」：页面级的**强制刷新**（顶栏那颗刷新按钮挪到导轨后的落点）。
     *
     * 与 [onRefresh] 分开：后者是宿主内部（拉取成功 / 面板里的刷新）只想让页面重载一次，
     * 这一枚要按顶栏按钮的原语义**先清缓存再重载**。参数没有默认值 —— 漏传要编不过。
     */
    val onForceRefresh: () -> Unit,
    /**
     * 动作段「分支切换」：打开既有的分支切换弹层。`null` = 这一页没有分支切换的落点（文件页），
     * 导轨上就不声明这一枚。
     */
    val onOpenBranchSwitch: (() -> Unit)? = null,
    val onPickMode: () -> Unit,
    val onOpenBranchManage: () -> Unit,
    val onOpenCompare: (String, String) -> Unit,
    val onOpenLocalSync: () -> Unit,
    val onCommit: () -> Unit,
    val onOpenForkDecision: () -> Unit,
    val onOpenUpstreamSetup: () -> Unit,
    val onOpenRepo: (String, String) -> Unit,
    val onForkToMyAccount: () -> Unit,
    val onOpenDiff: ((String) -> Unit)? = null,
    val onOpenCommitDiff: ((String) -> Unit)? = null,
    val onMerge: (() -> Unit)? = null,
    val onResumeMerge: (() -> Unit)? = null,
    val onAbortMerge: (() -> Unit)? = null,
    val onUndo: (() -> Unit)? = null,
    val onUpstream: (() -> Unit)? = null,
    val onDeepen: (() -> Unit)? = null,
    val onEditFile: (() -> Unit)? = null,
) {
    /**
     * **声明字段**的摘要（不含回调）：宿主据此判断「上下文变了没有」。
     *
     * 页面每次重组都会重报一份新的 [GitRailPage]（回调闭包要最新的），但声明本身常常没变 ——
     * 写 `host.page` = 根层失效一次，所以只有摘要变了才写。
     * [RepoViewerRelation] / [RepoInfo] / [UpstreamRelation] 都是 data class，`toString()` 是结构化的。
     */
    internal fun digest(): String = listOf(
        pageToken, owner, repo, host, token, login,
        mode?.name.orEmpty(), relation.name, filePath.orEmpty(),
        active.toString(), openGitPanel.toString(), refreshTick.toString(),
        viewerRelation?.toString().orEmpty(), repoInfo?.toString().orEmpty(),
        upstream?.toString().orEmpty(), defaultBranch, otherBranch.orEmpty(),
        // 569：可空回调的**存在性**（不是闭包本身）。文件页加载完成后才接上「编辑」出口 ——
        // 摘要里没有它，宿主就不换 `page`，那一行永远不出现。
        onOpenBranchSwitch != null, onOpenDiff != null, onOpenCommitDiff != null,
        onMerge != null, onResumeMerge != null, onAbortMerge != null,
        onUndo != null, onUpstream != null, onDeepen != null, onEditFile != null,
    ).joinToString("|")
}

/**
 * 根层的一条提示（反馈条）：一句原因 + 可选的一枚主动作。
 *
 * 无写权限的写出口走这里（「复刻到自己的仓库」/「打开我的复刻」），推拉结果也走这里 ——
 * 侧栏在根层，页面自己的 `FeedbackBar` 够不着它，所以提示由宿主对象持有、根层渲染。
 *
 * @param autoDismissMs 非空表示过这么久自动收起（纯结果反馈）；带主动作的不自动收
 * @param orphan 这条提示说的是**页面离开之后**才发生的事（复刻已建出但没推，586）：离开页面时不清它，
 *   也不自动收 —— 用户已经翻到别处，4 秒的提示没人看得见
 */
internal data class GitRailHint(
    val text: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val autoDismissMs: Long? = null,
    val orphan: Boolean = false,
)

/** 深链接请求：根层宿主据此把侧栏直接开到 [componentId]（消费后清掉）。 */
data class GitRailDeepLink(val seq: Int, val componentId: String)

/**
 * 根层的 Git 宿主会话：页面 `report` 上下文，[GitRailContribution] 读它算出侧栏声明。
 *
 * 三个可见状态都是 `MutableState`（页面切换 / 提示出现时根层重组）：
 * - [page]：当前页的上下文；`null` = 此刻不在场
 * - [hint]：根层提示条
 * - [pushFlow]：推送的确认弹窗 / 改名弹窗（**不静默 fork**：弹窗是这条链路的必经一步）
 *
 * 另有 [latestPage]：最新上报的那一份（**不是 state**）。声明读 [page]，**回调一律从它取** ——
 * 页面每次重组都重报（回调闭包必须是最新的），而写 state 会让根层失效、`content()` 重跑、
 * 页面再重组，帧帧循环。所以 [report] 只在摘要（[GitRailPage.digest]）变了时才写 [page]。
 */
@Stable
class GitRailHost internal constructor(internal val scope: CoroutineScope) {

    internal var page by mutableStateOf<GitRailPage?>(null)
        private set

    /** 最新上报的上下文（回调永远从这里取；不是 state ⇒ 重报不会让根层失效）。 */
    @Volatile
    internal var latestPage: GitRailPage? = null
        private set

    private var digest: String? = null

    internal var hint by mutableStateOf<GitRailHint?>(null)

    internal var disabledReason by mutableStateOf<String?>(null)

    internal var pushFlow by mutableStateOf<GitRailPushFlow?>(null)

    /** 深链接请求（`openGitPanel`）：由根层宿主消费，见 [consumeDeepLink]。 */
    var deepLink by mutableStateOf<GitRailDeepLink?>(null)
        private set

    private var deepLinkSeq = 0

    /** 在途的那一趟拉取（579：在途时再点「拉取」直接返回）。完成后 `isActive` 为 false，不必清。 */
    private var pullJob: Job? = null

    /** 已经为哪一页武装过深链接（同一页反复上报不许反复重开「工作区」组件页）。 */
    private var deepLinkArmedToken: String? = null

    /** 页面上报自己的上下文（每次重组都报一次；根层按新值重算声明）。 */
    internal fun report(page: GitRailPage) {
        latestPage = page
        // 上下文没变就不写 state：写一次 = 根层失效一次（`content()` 重跑 → 页面重组 → 再报 → 循环）。
        val next = page.digest()
        if (next != digest) {
            digest = next
            this.page = page
        }
        // 换页时在途的推送链路必须停（否则它会替新页面建 fork / 改 origin，弹窗还压在新页面上）
        pushFlow?.let { if (it.pageToken != page.pageToken) it.cancel() }
        // 深链接只在**这一页第一次报上来、且这一页在场**时武装一次：页面每次状态变化都会重报
        // （刷新 / 关系变化 / tick…），若每次都武装，根层会把用户刚收起的组件页又弹开。
        // 「在场」= 本地仓库模式 **且** 页面活跃 —— 单文件 / 多文件模式下侧栏根本不存在，
        // 武装了也没人接。
        if (page.openGitPanel && page.mode == CommitMode.LOCAL_REPO && page.active &&
            deepLinkArmedToken != page.pageToken
        ) {
            deepLinkArmedToken = page.pageToken
            deepLink = GitRailDeepLink(++deepLinkSeq, GIT_RAIL_WORKSPACE_ID)
        }
    }

    /**
     * **路由变化**（同一页内换路由）：只把声明收起来。
     *
     * 不复位深链接武装状态、不清提示、不取消推送链路 —— 页面还在组合里，`openGitPanel` 又是常驻的
     * `initial`：一旦在这里复位，从决策页返回就会再武装一次、把「工作区」组件页自动弹开。
     */
    internal fun release(token: String) {
        if (page?.pageToken == token) {
            page = null
            digest = null
        }
        if (latestPage?.pageToken == token) latestPage = null
    }

    /** **页面离开组合**时清掉（只清自己那一份：别的页可能已经报上来了）。 */
    internal fun clear(pageToken: String) {
        val owned = page?.pageToken == pageToken || latestPage?.pageToken == pageToken
        if (page?.pageToken == pageToken) {
            page = null
            digest = null
        }
        if (latestPage?.pageToken == pageToken) latestPage = null
        // 武装状态跟着那一页一起复位：否则第二次「进入」不再直达工作区
        if (deepLinkArmedToken == pageToken) deepLinkArmedToken = null
        // 在途的推送链路属于这一页：离开就停（取消语义已有，不会动远端）
        if (pushFlow?.pageToken == pageToken) pushFlow?.cancel()
        // 提示条与「组织禁用复刻」弹层是这一页的：离开仓库页后不许留在根层
        // （586：`orphan` 那条例外 —— 它说的就是离开之后才发生的事）
        if (owned) {
            if (hint?.orphan != true) hint = null
            disabledReason = null
        }
    }

    /**
     * 当前路由不是仓库页（决策 / 登录类全屏页）：宿主不在场。
     *
     * [token] = 这一页上报时用的身份（`null` = 不比身份、直接清）；按身份比对是为了不在
     * 换页过渡期把**新页**刚报上来的上下文清掉。**不复位深链接武装状态**（页面还在，见 [release]）。
     */
    internal fun absent(token: String?) {
        val owned = token == null || page?.pageToken == token || latestPage?.pageToken == token
        if (token == null || page?.pageToken == token) {
            page = null
            digest = null
        }
        if (token == null || latestPage?.pageToken == token) latestPage = null
        if (token == null || pushFlow?.pageToken == token) pushFlow?.cancel()
        // 586：`orphan` 那条提示不清（见 clear）
        if (owned) {
            if (hint?.orphan != true) hint = null
            disabledReason = null
        }
    }

    /** 根层宿主取走深链接请求（取走即清，避免重复触发）。 */
    fun consumeDeepLink(): GitRailDeepLink? {
        val current = deepLink
        deepLink = null
        return current
    }

    internal fun dismissHint() {
        hint = null
    }

    internal fun dismissDisabled() {
        disabledReason = null
    }

    /**
     * 此刻有没有**根层自绘的模态弹窗**开着（560 推送确认弹窗 / 561 改名弹窗 / 562「组织禁用复刻」弹层）。
     *
     * 根层宿主据此做两件事：返回键先给它（[onModalBack]）、正文子树与侧轨本体一起让出读屏与焦点。
     */
    val modalOpen: Boolean
        get() {
            if (disabledReason != null) return true
            return when (pushFlow?.step) {
                is GitRailPushFlow.Step.Confirm, is GitRailPushFlow.Step.Rename -> true
                else -> false
            }
        }

    /**
     * 返回键：模态弹窗开着时先给它。返回 `true` = 这次返回键已经被弹窗吃掉。
     *
     * 请求在途（`busy`）时**只吞不关** —— 关了就停不下来，与「点外面 / 取消按钮在途时不生效」同一条。
     */
    internal fun onModalBack(): Boolean {
        if (disabledReason != null) {
            dismissDisabled()
            return true
        }
        val flow = pushFlow ?: return false
        val step = flow.step
        if (step !is GitRailPushFlow.Step.Confirm && step !is GitRailPushFlow.Step.Rename) return false
        if (!flow.busy) flow.cancel()
        return true
    }

    internal fun closePushFlow() {
        pushFlow = null
        // 「正在确认推送权限…」那条提示属于这个流程：流程关了它也要收
        hint = null
    }

    internal fun closeWithHint(
        text: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        autoDismissMs: Long? = null,
    ) {
        pushFlow = null
        hint = GitRailHint(text, actionLabel, onAction, autoDismissMs)
    }

    /**
     * 复刻已建出、但页面已经离开（586）：只写提示，**不碰** `pushFlow` ——
     * 那一趟在离开时已经被取消（`pushFlow = null`），此时可能已经起了新的一趟。
     * 提示带 `orphan`：[clear] / [absent] 不清它。
     */
    internal fun showOrphanHint(text: String) {
        hint = GitRailHint(text, orphan = true)
    }

    /**
     * 动作段「拉取」：走 **A 链路**（任务中心 + `nff` 进分叉决策页）。
     *
     * 拉取是只读操作，**无写权限也照常拉**；没有本地仓库时这一枚由 `enabled = false` +
     * 读屏可读的原因挡住（[GitRailContribution]），这里不再重复判。
     */
    internal fun pull(page: GitRailPage, context: Context, dir: String, repoName: String) {
        // 579：在途保护 —— 拉取在途时再点直接返回（两趟 fetch 会互相踩，提示条也会被第二趟清掉）
        if (pullJob?.isActive == true) return
        hint = null
        pullJob = scope.launch {
            val outcome = runLocalPull(context, dir, repoName, page.token)
            // 578：离开页面后这次拉取的结果不再落地 —— 协程挂在宿主作用域上、离开页面不会取消；
            // 提示条画在根层，不判身份的话会落到别的页面上，那一页的回调也不再调。
            // （`clear` / `absent` / `release` 会把 latestPage 换掉或清空。）
            if (latestPage?.pageToken != page.pageToken) return@launch
            when (outcome) {
                LocalSyncOutcome.Success -> {
                    hint = GitRailHint(context.getString(R.string.toast_updated, repoName), autoDismissMs = RESULT_HINT_MS)
                    page.onRefresh()
                }
                LocalSyncOutcome.Diverged -> page.onOpenForkDecision()
                LocalSyncOutcome.NeedsUpstream -> Unit
                is LocalSyncOutcome.Failed ->
                    hint = GitRailHint(context.getString(R.string.error_update_failed, outcome.reason))
            }
        }
    }

    /** 动作段「推送」：二次判定 →（无写权限）确认弹窗 → 先判同名 →（同名非 fork）改名弹窗 → 建 fork → 推送。 */
    internal fun startPush(page: GitRailPage, context: Context, dir: String, branch: String, repoName: String) {
        // 重入保护：链路在跑（确认弹窗 / 改名弹窗 / 正在建复刻）时再点一次「推送」不许起第二个流程
        if (pushFlow != null) return
        hint = null
        pushFlow = GitRailPushFlow(this, page, context, dir, branch, repoName).also { it.start() }
    }

    /**
     * **其它写出口**（撤销 / 合并分支 / 设置上游 / 分支管理 / 文件页编辑）的统一门：
     * 有写权限直接走；没有就给**提示 + 补全出口**（「复刻到自己的仓库」/「打开我的复刻」），
     * 组织禁用复刻时用弹层如实给原因。**不做静默置灰、不走自动 fork**（§5.3.4）。
     */
    internal fun requireWrite(page: GitRailPage, context: Context, action: () -> Unit) {
        if (page.relation.canWrite) {
            action()
            return
        }
        scope.launch {
            val decision = RepoRelationRules.forkDecision(page.viewerRelation, page.repoInfo, page.owner, page.login)
            // 578：离开页面后不再写根层（「组织禁用复刻」弹层 / 提示条会落到别的页面上）
            if (latestPage?.pageToken != page.pageToken) return@launch
            if (decision.mode == ForkMode.DISABLED) {
                // 没有可创建的 fork：不给假出口，如实给禁用原因
                disabledReason = decision.reason?.resolve(context)
                    ?: context.getString(R.string.state_fork_disabled)
                return@launch
            }
            val source = "${page.owner}/${page.repo}"
            val state = RepoActions.myRepoState(page.host, page.token, page.login, page.repo, source)
            if (latestPage?.pageToken != page.pageToken) return@launch
            when (state) {
                is RepoActions.MyRepoState.ForkOf -> hint = GitRailHint(
                    text = context.getString(R.string.note_open_my_fork, state.fullName),
                    actionLabel = context.getString(R.string.action_open_my_fork),
                    onAction = { openRepo(page, state.fullName) },
                )
                // 不存在 / 同名冲突 / 查不到：一律给「复刻到自己的仓库」这个出口 ——
                // 既有复刻弹窗自己会做重名校验与改名，查不到时也不会替用户建出冲突的仓库
                else -> hint = GitRailHint(
                    text = context.getString(R.string.note_no_write_permission),
                    actionLabel = context.getString(R.string.action_fork_to_my_account),
                    onAction = page.onForkToMyAccount,
                )
            }
        }
    }

    private fun openRepo(page: GitRailPage, fullName: String) {
        val parts = fullName.split("/", limit = 2)
        page.onOpenRepo(parts.first(), parts.getOrElse(1) { page.repo })
    }

    private companion object {
        /** 纯结果反馈的停留时长（带主动作的提示不自动收）。 */
        const val RESULT_HINT_MS = 4000L
    }
}

/** ② 段「工作区」组件的稳定 id（深链接与注册表共用；与语言无关）。 */
internal const val GIT_RAIL_WORKSPACE_ID = "git.workspace"

/** 根层 Git 宿主会话（页面 `report`、根层 [GitRailContribution] 读）。 */
@Composable
fun rememberGitRailHost(): GitRailHost {
    val scope = rememberCoroutineScope()
    return remember { GitRailHost(scope) }
}

/**
 * 根层把宿主对象下发给各仓库页的通道（页面经它 `report` 自己的上下文）。
 *
 * 根层宿主（`ui/rail/SideRailHost.kt`）用 `CompositionLocalProvider(LocalGitRailHost provides host)`
 * 包住正文；页面拿不到（`null`）时**不报** —— 侧栏整体不在场，而不是拿一份空上下文去渲染。
 */
val LocalGitRailHost = staticCompositionLocalOf<GitRailHost?> { null }
