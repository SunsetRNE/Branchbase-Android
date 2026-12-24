package com.branchbase.ui.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.cache.PageCache
import com.branchbase.cache.PrefetchReason
import com.branchbase.cache.PreloadStore
import com.branchbase.cache.RepoPrefetcher
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.GithubWebSession
import com.branchbase.core.RepoCredentialStore
import com.branchbase.core.RustBridge
import com.branchbase.core.engineErrorText
import com.branchbase.core.optNonNullString
import com.branchbase.uikit.LoadState
import com.branchbase.uikit.PageHeaderGap
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.ui.auth.keyTokenCreateUrl
import com.branchbase.ui.decision.AuthorIdentityScreen
import com.branchbase.ui.decision.DeleteRepoWarningScreen
import com.branchbase.ui.decision.ForkDecisionScreen
import com.branchbase.ui.decision.PatInputScreen
import com.branchbase.ui.decision.PrCommitToBranchScreen
import com.branchbase.ui.decision.PrDraftsScreen
import com.branchbase.ui.decision.PrFlowFunction
import com.branchbase.ui.decision.PrFlowScreen
import com.branchbase.ui.decision.PrNewBranchScreen
import com.branchbase.ui.decision.PrOnestopScreen
import com.branchbase.ui.decision.PrOpenPrScreen
import com.branchbase.ui.decision.PrPullsScreen
import com.branchbase.ui.decision.prFlowCompareHead
import com.branchbase.ui.decision.RepoSettingScreen
import com.branchbase.ui.decision.StageCommitScreen
import com.branchbase.ui.decision.StageFile
import com.branchbase.ui.decision.UndoCommitScreen
import com.branchbase.ui.decision.UnpushedCommit
import com.branchbase.ui.decision.UpstreamSetupScreen
import com.branchbase.ui.decision.parseGitStatus
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.icons.CustomIcons
import com.branchbase.uikit.icons.LucideIcons
import com.branchbase.uikit.loadStateOf
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.GlassBar
import com.branchbase.ui.navigation.FloatingBar
import com.branchbase.ui.navigation.GlassBarItem
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.navigation.LocalPageActive
import com.branchbase.ui.navigation.NavigationShell
import com.branchbase.ui.navigation.layeredBelow
import com.branchbase.ui.navigation.layeredRoute
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.PageLevel
import com.branchbase.ui.navigation.PageSwitcher
import com.branchbase.ui.navigation.TabSwitcher
import com.branchbase.ui.profile.CommitMode
import com.branchbase.ui.profile.CommitModePickerDialog
import com.branchbase.ui.profile.SubPage
import com.branchbase.ui.profile.commitMode
import com.branchbase.ui.profile.CommitModeStore
import com.branchbase.ui.profile.saveCommitMode
import com.branchbase.uikit.resolve
import com.branchbase.ui.settings.GlassNavigationRuntime
import com.branchbase.ui.settings.workflowDefaultHistory
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.SkeletonRows
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.skeletonRowsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * [RepoDeepLink] 的 `rememberSaveable` 表示。
 *
 * 仓库页现在挂在宿主的返回栈里（`BackStackController<RepoDeepLink>`，见 `ui/navigation`）：
 * 从仓库 A 点开仓库 B 时，A 会离开组合，返回时要能恢复成同一个深链接 —— 否则栈里只剩
 * 「owner/repo」两个字符串，A 当初直达的 issue / 文件页就丢了。
 *
 * 只存**路由字段**（都是 Bundle 能放的基本类型）；对象型的页面数据本来就不进路由。
 * `null` 用哨兵值（空串 / -1）表示，`listSaver` 的元素类型保持 `Any`（可存进 Bundle）。
 */
internal val RepoDeepLinkSaver: Saver<RepoDeepLink, Any> = listSaver(
    save = { link ->
        listOf(
            link.owner,
            link.repo,
            link.page?.name ?: "",
            link.issueNumber ?: -1L,
            link.pullNumber ?: -1L,
            link.commitSha ?: "",
            link.runId ?: -1L,
            link.path ?: "",
            link.openGitPanel,
        )
    },
    restore = { saved ->
        RepoDeepLink(
            owner = saved[0] as String,
            repo = saved[1] as String,
            page = (saved[2] as String).takeIf { it.isNotEmpty() }
                ?.let { name -> RepoPage.entries.firstOrNull { it.name == name } },
            issueNumber = (saved[3] as Long).takeIf { it >= 0 },
            pullNumber = (saved[4] as Long).takeIf { it >= 0 },
            commitSha = (saved[5] as String).takeIf { it.isNotEmpty() },
            runId = (saved[6] as Long).takeIf { it >= 0 },
            path = (saved[7] as String).takeIf { it.isNotEmpty() },
            openGitPanel = saved[8] as Boolean,
        )
    },
)

/**
 * Tab 骨架当前该显示哪一页（纯函数，便于单测）。
 *
 * 文件列表拆成独立页面之后 `Code` 不再是 Tab（679）：深链接与**旧存档**里还可能带着它，
 * 两种来源都归到概览 —— 文件列表页由宿主另外打开（`showCodePage`）。
 *
 * PR / 提交是「更多」的子页（694）：它们也不再是 Tab，深链接与旧存档里的落点归到「更多」，
 * 具体子页由 `moreChild` 记。
 *
 * 设置从 695 起既不是 Tab 也不是「更多」的子页（它是独立全屏页），但深链接与旧存档里的落点
 * 仍然归到「更多」这一格 —— 用户落在列表上，再自己点「设置」进去。
 */
internal fun tabPageOf(page: RepoPage): RepoPage = when {
    page == RepoPage.Code -> RepoPage.Overview
    page == RepoPage.Settings -> RepoPage.More
    page in moreSubPages -> RepoPage.More
    else -> page
}

/**
 * 深链接进来时是否直接落在文件列表页（纯函数，便于单测）。
 *
 * `openGitPanel` 只在文件列表页有意义（「设置 → 本地仓库」的「进入」要的是工作台），
 * 所以**隐式带上这一页**：谁要是只传了它而漏了 `page`，表现就是「点了『进入』什么都没发生」。
 */
internal fun initialCodePageOpen(openGitPanel: Boolean, explicit: RepoPage?): Boolean = when (explicit) {
    // 显式指定的 Tab 优先（与旧 `initialRepoPage` 同一条口径）：只有显式要「代码」才落到文件列表页
    null -> openGitPanel
    RepoPage.Code -> true
    else -> false
}

/**
 * 仓库详情页容器：顶部返回 + 内容区（分页切换）+ 底部导航（5 项）。
 *
 * 底部导航：
 * 底部 5 项：项目页 / issue / 工作流 / 发布 / 更多（拉取请求 / PR 行为流程 / 提交 / 分支同步 / 设置）。
 * 文件列表是独立页面（679），入口在概览页（680 起；此前是底栏的一格）。
 * README 链接与星标/复刻/关注按钮的回调在此统一路由。
 *
 * （这段说明原先挂在 `RepoPage` 枚举上；versionCode 445 把 `RepoPage` / `RepoDeepLink` 搬进
 * `:feature-browse` 时把它归位到本函数 —— 它描述的是这个容器，不是 tab 枚举。）
 */
@Composable
fun RepositoryScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    onBack: () -> Unit,
    onOpenRepo: (owner: String, repo: String) -> Unit,
    initial: RepoDeepLink? = null,
    /**
     * 跳个人页的设置子页（对比页 0 文件入口：提交模式）。
     *
     * 这个入口本来就是设置里的一页；仓库页不在这里重写一份配置，宿主负责把
     * `showRepo` 收起、`showProfile` 打开并把目标子页交过去。
     */
    onOpenProfileSubPage: (SubPage) -> Unit = {},
    /**
     * 打开「本地仓库」独立页（对比页 0 文件入口）。
     *
     * 2026-12-24 起本地仓库不再是个人页的子页，宿主把它压在仓库详情之上：返回回到对比页。
     */
    onOpenLocalRepo: () -> Unit = {},
) {

    val loggedRepo = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!loggedRepo.value) {
            loggedRepo.value = true
            Logger.ui("进入仓库详情页 $owner/$repo", "Compose")
            // 深链接进来的那一条单记一行：出问题时能一眼分清「用户自己点进来的」
            // 与「从设置 → 本地仓库的『进入』过来的」（后者才会带 openGitPanel）
            if (initial?.openGitPanel == true) {
                Logger.ui(
                    "Git 工作台 ▸ 深链接进入：$owner/$repo → 代码页 + 面板开到 View(Workspace)",
                    GIT_WORKBENCH_LOG_TAG,
                )
            }
        }
    }
    // 路由状态用 rememberSaveable：从仓库 A 点进仓库 B 再返回时，A 的当前 tab 与子页要能
    // 原样回来（PageSwitcher 的 SaveableStateHolder 负责把这里的值存进 A 那一格）。
    // 对象型的页面数据仍然用 remember —— 它们不该进 Bundle，重建后回退到根页。
    var pageState by rememberSaveable { mutableStateOf(initial?.page ?: RepoPage.Overview) }
    // 旧存档里可能停在「代码」Tab：它已经不是 Tab 了，归到概览（见 tabPageOf）
    val page = tabPageOf(pageState)
    // issue 列表的筛选（2026-12-23 用户裁决）：右上角入口 + 浮窗。条件跨 Tab 保住、跨进程重建后也还在
    var issueFilter by rememberSaveable(owner, repo, stateSaver = IssueFilterSaver) { mutableStateOf(IssueFilter()) }
    // 列表里出现过的作者（筛选面板「按作者」的候选；面板再并上贡献者）
    var issueAuthors by remember(owner, repo) { mutableStateOf(emptyList<IssueAuthor>()) }
    // 发布页顶栏的「新建发布」入口（2026-12-23 用户裁决：加号从列表标题行挪进顶栏）：有写权限才出现，
    // 写权限由发布列表判定后报上来
    var releaseCanPush by remember(owner, repo) { mutableStateOf(false) }
    // 发布页顶栏右端的数量卡（2026-12-23 用户裁决：「发布数量」挪到右上角）：当前视图已加载的条数，由发布列表报上来
    var releaseCount by remember(owner, repo) { mutableIntStateOf(0) }
    // 数量卡浮窗选中的视图（2026-12-23 用户裁决：全部 / 发行版 / 预发行版 / 标签）：跨 Tab 保住、跨进程重建后也还在
    var releaseView by rememberSaveable(owner, repo, stateSaver = ReleaseViewSaver) { mutableStateOf(ReleaseView.ALL) }
    // 仓库设置页（独立全屏页，695）：「更多」列表的「设置」直接进这里，不再经过二级入口列表
    var showRepoSettings by rememberSaveable { mutableStateOf(false) }
    // PR 行为流程（独立全屏页，695）：功能面板；点开其中的功能再进三步向导（深一层）
    var showPrFlow by rememberSaveable { mutableStateOf(false) }
    var prFlowWizardOpen by rememberSaveable { mutableStateOf(false) }
    // 「PR 行为流程」面板上打开的独立功能（697）；null = 停在面板上
    var prFlowPage by rememberSaveable { mutableStateOf<PrFlowFunction?>(null) }
    // 本次会话里刚建 / 刚提交过的分支：分支对比默认拿它当对比分支，各功能页的分支选择器也补上它
    var prFlowLastBranch by remember(owner, repo) { mutableStateOf<String?>(null) }
    // 「更多」页里的子页（PR / 提交）；null = 停在「更多」列表本身。
    // 切到别的 Tab 会清掉它：子页是「更多」这一格里的层级页，留在后台会继续注册返回处理器、抢返回键。
    var moreChild by rememberSaveable { mutableStateOf(initial?.page?.takeIf { it in moreSubPages }) }
    val moreRoute: MoreRoute = moreChild?.let { MoreRoute.Child(it) } ?: MoreRoute.List

    /** 打开某个页面：PR / 提交进「更多」的子页，设置盖成全屏页（695），其余切 Tab。 */
    fun openRepoPage(target: RepoPage) {
        when {
            target in moreSubPages -> {
                pageState = RepoPage.More
                moreChild = target
            }
            target == RepoPage.Settings -> {
                pageState = RepoPage.More
                moreChild = null
                showRepoSettings = true
            }
            else -> {
                pageState = target
                moreChild = null
            }
        }
    }

    /** 从「更多」的子页退回列表（系统返回 / 手势 / 左上角箭头都走它）。 */
    fun leaveMore() {
        if (moreChild == null) return
        moreChild = null
        Logger.ui("返回「更多」", "Compose")
    }
    // 文件列表页（独立全屏页，679）：深链接「进入」与 `page = Code` 进来时一上来就在这一页
    var showCodePage by rememberSaveable {
        mutableStateOf(initialCodePageOpen(initial?.openGitPanel == true, initial?.page))
    }
    var peoplePage by rememberSaveable { mutableStateOf<String?>(null) } // "star"/"fork"/"watch"
    // 贡献者完整列表（概览卡只列前 5 位）：独立全屏页，行是浮层卡
    var contributorsPage by rememberSaveable { mutableStateOf(false) }
    // (文件路径, 高亮行号)；代码搜索结果会带 path 直达文件页
    var filePage by rememberSaveable { mutableStateOf<Pair<String, String?>?>(initial?.path?.let { it to null }) }
    // 代码页路径条零命中时点「创建」的那条**全新路径**（文件页据此直接进编辑态）。
    // 与 filePage 一起存：进程被杀后回来仍然是「尚未存在的新文件」，不会去远端白取一次 404。
    var newFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    // 文件页的后退栈（605）：Markdown 预览里点了仓库里的另一个文件（604）是**就地换页**，
    // 换页前把当前这一页压栈；返回时先弹栈回到上一个文件，栈空了才退出文件页 ——
    // 与网页端「后退回到上一个文件」一致。604 那版返回会直接退出文件页，等于跳一次就回不去。
    // 每一项带着离开时的落点（看哪一段、第几行，606）：返回时回到原处，不只是回到那个文件。
    var fileBackStack by rememberSaveable { mutableStateOf<List<FileVisit>>(emptyList()) }
    // 当前这一页的落点（返回上一个文件时才有）：文件页按它选段、摆位置
    var fileVisit by remember { mutableStateOf<FileVisit?>(null) }

    /** 打开文件页：已经在文件页里（预览跳到另一个文件）就把当前这一页连同落点压栈；从别处进来则栈清空。 */
    fun openFilePage(target: String, lines: String?, leaving: FileVisit? = null) {
        val current = filePage
        fileBackStack = if (current != null) fileBackStack + FileVisit(current.first, current.second, leaving?.viewMode, leaving?.line ?: 0) else emptyList()
        fileVisit = null
        filePage = target to lines
    }

    /** 离开文件页：有后退栈就回到上一个文件（连同落点），没有才退出。 */
    fun leaveFilePage() {
        val previous = fileBackStack.lastOrNull()
        if (previous != null) {
            fileBackStack = fileBackStack.dropLast(1)
            fileVisit = previous
            filePage = previous.path to previous.lines
        } else {
            fileVisit = null
            filePage = null
        }
        // 回到的那一页若正是刚创建的新文件：它已经落定，按普通文件对待
        newFilePath = null
    }
    var issuePage by rememberSaveable { mutableStateOf(initial?.issueNumber) }
    var pullPage by rememberSaveable { mutableStateOf(initial?.pullNumber) }
    var commitPage by rememberSaveable { mutableStateOf(initial?.commitSha) }
    var workflowRunsPage by rememberSaveable { mutableStateOf<Pair<Long, String>?>(null) } // (workflowId, name)
    // 工作流：当前运行历史所属的完整条目（操作抽屉需要 path/htmlUrl）+ 抽屉/执行页目标
    var runsWorkflow by remember { mutableStateOf<WorkflowItem?>(null) }
    var workflowAction by remember { mutableStateOf<WorkflowItem?>(null) }
    var dispatchTarget by remember { mutableStateOf<WorkflowItem?>(null) }
    var runDetailPage by rememberSaveable { mutableStateOf(initial?.runId) }
    // Actions 页的分段（历史 / 工作流）住在页面级：进运行详情或工作流历史再返回时，
    // 内容会被重组，状态留在 Tab 里就会掉回默认段。初值取设置「默认行为管理」，
    // 仓页一进来是「历史」，离开仓库页才重置。
    val segmentContext = LocalContext.current
    val workflowHistoryDefault = remember(segmentContext) { workflowDefaultHistory(segmentContext) }
    var workflowHistorySegment by remember(owner, repo) { mutableStateOf(workflowHistoryDefault) }
    var jobDetailPage by rememberSaveable { mutableStateOf<Long?>(null) }
    // 从运行详情点某一步进来时带上步骤号，日志页据此落在对应分段
    var jobDetailStep by rememberSaveable { mutableStateOf<Long?>(null) }
    var showBranchSync by rememberSaveable { mutableStateOf(false) }
    // 功能面板扫到的待提交草稿（仓库内相对路径）：面板重新可见时重扫，向导直接用这一份
    var prFlowDrafts by remember(owner, repo) { mutableStateOf<List<String>>(emptyList()) }
    // 向导带回来的结果（「PR 已创建 · x → y」）：显示在功能面板顶部，再开一次向导时清掉
    var prFlowFeedback by remember(owner, repo) { mutableStateOf<String?>(null) }
    // 悬浮玻璃导航栏（设置 → 外观）：与主界面**同一个开关、同一份运行时状态**，
    // 开关一动这里立刻跟着换栏，不需要退出重进。
    val glassNavigation by GlassNavigationRuntime.enabled.collectAsState()
    // 分支切换弹窗（入口在侧边导轨的动作段「分支切换」；原先是顶部栏的分支胶囊）
    var showBranchDialog by remember { mutableStateOf(false) }
    // 改分支：null = 默认分支；分支列表懒加载；refreshTick 触发强制刷新
    var branch by rememberSaveable { mutableStateOf<String?>(null) }
    var branches by remember { mutableStateOf<List<BranchItem>>(emptyList()) }
    var branchCached by remember { mutableStateOf(false) }
    // 分支列表**读完了没有**：必须与「列表是空的」分开 ——
    // 拿 `branches.isEmpty()` 当加载判据时，一个真的没有分支的仓库会永远显示「加载中」
    var branchesLoaded by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableStateOf(0) }
    // 发布（Releases）：详情 / 编辑（null 目标 = 新建）/ 当前用户是否有写权限
    var releaseDetail by remember { mutableStateOf<ReleaseItem?>(null) }
    var releaseEditTarget by remember { mutableStateOf<ReleaseItem?>(null) }
    var showReleaseEdit by remember { mutableStateOf(false) }
    var repoCanPush by remember { mutableStateOf(false) }
    // 仓库信息的完整对象：项目页头部与三个计数都用它，**不再让项目页自己再取一次**
    var repoInfo by remember { mutableStateOf<RepoInfo?>(null) }
    // ── 星标 / 关注 / 复刻（三个按钮的判定与交互状态） ──
    // relation = 当前用户与仓库的关系（星标双向态 / Watch 档位 / 复刻能力）
    var relation by remember { mutableStateOf<RepoViewerRelation?>(null) }
    // 网页会话变化后要重新判定（登录成功 / 会话失效都会走这里）
    var webSessionTick by remember { mutableStateOf(0) }
    var starBusy by remember { mutableStateOf(false) }
    // 乐观更新：请求发出前先改界面，失败回滚。这里记的是相对服务端计数的增量
    var starDelta by remember { mutableStateOf(0L) }
    var showWatchPanel by remember { mutableStateOf(false) }
    var showForkDialog by remember { mutableStateOf(false) }
    var showWebLogin by rememberSaveable { mutableStateOf(false) }
    // 分支管理 / 分支对比 / 本地分支同步（全屏页）
    var showBranchManage by rememberSaveable { mutableStateOf(false) }
    var comparePair by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }

    // 本地 diff 页的目标（1.0.99）：`path` = 工作区某个改动文件，`sha` = 提交图里某条提交。
    // 直接复用路由类型当状态：路由是由它推出来的，两处各写一份字段迟早会漂
    var diffTarget by remember { mutableStateOf<RepoRoute.LocalDiff?>(null) }
    var showLocalSync by rememberSaveable { mutableStateOf(false) }
    // 动作段「拉取 / 推送」走 A 链路：拒推（`nff`）与上游缺失要进**既有**的分叉决策页 /
    // 上游引导页（§7.8 第 3 条）。它们原本只长在「设置 → 本地仓库」的子页状态机里，
    // 仓库页宿主经这两条新增路由打开同一批页面（不另写一份）。
    var showForkDecision by rememberSaveable { mutableStateOf(false) }
    var showUpstreamSetup by rememberSaveable { mutableStateOf(false) }
    // 分叉页里「合并远端」返回冲突后自增：那一页据此重读事实（与设置那条路同一个键）
    var mergeReloadKey by remember { mutableIntStateOf(0) }

    // 文件列表页当前所在的目录（路径条 / 「上一层」/ 侧滑返回）。
    // **必须住在页面级**：打开文件会切到全屏文件页，文件列表那一支离开组合 —— 目录状态留在
    // `RepositoryCodeContent` 里面的话，从文件页返回时目录就丢了（悄悄回到仓库根目录）。
    // 键选 `repo`：换仓库从根目录开始（换个仓库还停在 `core/src` 只会 404 或看错目录）。
    var codePath by rememberSaveable(repo) { mutableStateOf("") }

    // 合并（阶段 5 的 UI 那半）：决策页 / 冲突详情页两屏，加上「正在进行的那次合并」的状态。
    // 路由由这两个 boolean 推出来（与 LocalDiff 同一条规矩：状态与路由不许各写一份）
    var showMerge by rememberSaveable { mutableStateOf(false) }
    var showMergeConflict by rememberSaveable { mutableStateOf(false) }
    // 合并决策页要**预选**的分支（入口 ② 的 PR head；null = 从面板进来的，不预选）。
    // 预选只在“这一次打开”有效：合并页返回时清掉，免得下一次从面板进来还选着上一个 PR 的分支
    var mergePreselect by remember { mutableStateOf<String?>(null) }
    val mergeFlow = rememberMergeFlowState()
    // 提交模式（代码页气泡面板直接切换，不必再进「设置」）
    var showCommitMode by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ── 四个写出口：后果弹窗 + 四个目的地（`git-mode-design.md` §3.6） ──────────
    //
    // 侧栏那一族源码里不出现任何 git 写方法（`GitWorkbenchWiringTest` 执法）：侧栏只给出口，
    // **宿主**负责「先说清后果、再送进决策页」。弹窗住在这边是有理由的 —— 提交页要的
    // message、撤销页要的 sha / 已推送与否、上游页要的 token，全都在页面上；在弹窗里把它们
    // 收齐等于把决策页重写一遍（§3.6 ③）。
    //
    // 侧栏档位（收起 / 展开 / 组件页 / 子页）由**根层宿主**持有（§6.2.1 ⑦）：侧栏挂在根层，
    // 进决策页时那一支不离开组合，档位不会丢。
    val outletFlow = rememberGitOutletFlowState()
    // 「提交」出口要用哪几行改动：在**弹窗确认之后**现读一次快照，而不是吃面板里那份
    // （面板那份可能已经过期几十秒 —— 拿它去提交，用户看到的清单与实际提交的不是一回事）
    var outletStageFiles by remember(repo) { mutableStateOf<List<StageFile>>(emptyList()) }
    var showOutletCommit by rememberSaveable(repo) { mutableStateOf(false) }
    var showOutletUndo by rememberSaveable(repo) { mutableStateOf(false) }
    var showOutletUpstream by rememberSaveable(repo) { mutableStateOf(false) }
    // 身份没填过时先停一页补身份：把用户**已经写好的**提交信息带过去（回来时不必重写）
    var outletIdentityMessage by rememberSaveable(repo) { mutableStateOf<String?>(null) }
    // 「回退 Git 化」选到「删除整个仓库」时的收尾页：null = 这一页没开
    // （回退页的选项 ② 只是把**后果**交接过来，真正动手删除的是这一页 —— 与设置那条路同形）
    var outletDeleteUnpushed by remember(repo) { mutableStateOf<List<UnpushedCommit>?>(null) }

    /** 送进目的地；四个出口都从这里走，避免四段几乎一样的 when 各自漏一条。 */
    fun openOutletDestination(outlet: GitOutlet) {
        when (outlet) {
            GitOutlet.Commit -> scope.launch {
                val dir = localRepoDir(context, owner, repo)
                val status = withContext(Dispatchers.IO) {
                    RustBridge.gitStatus(dir)?.let { parseGitStatus(it) }
                }
                val files = status?.dirty.orEmpty().map { StageFile(it.path, it.status) }
                // 弹窗说完后果、清单却是空的：这一趟没有可提交的东西，说实话比进一个空页面好。
                // 这里不调下面的局部 `toast()`：局部函数只能先声明后使用，而出口的状态与处理
                // 必须跟其他状态声明在一起（它们在 toast 之前）
                if (files.isEmpty()) {
                    // 只建了空文件夹时工作区是「干净」的：这时要说清为什么什么都没有，
                    // 而不是只丢一句「没有可提交的东西」让人以为新建没生效。
                    val empties = withContext(Dispatchers.IO) { emptyFoldersIn(dir) }
                    Toast.makeText(
                        context,
                        if (empties.isEmpty()) {
                            context.getString(R.string.error_nothing_to_commit)
                        } else {
                            emptyFoldersNote(context, empties)
                        },
                        if (empties.isEmpty()) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
                    ).show()
                } else {
                    outletStageFiles = files
                    showOutletCommit = true
                }
            }
            GitOutlet.Undo -> showOutletUndo = true
            GitOutlet.Upstream -> showOutletUpstream = true
        }
    }

    /** 四个目的地全部关掉（提交/撤销/上游/回退跑完后的统一收口）。 */
    fun closeOutletPages() {
        showOutletCommit = false
        showOutletUndo = false
        showOutletUpstream = false
        outletIdentityMessage = null
        outletDeleteUnpushed = null
    }


    // ── 仓库凭据（D）：账号优先，账号打不开这个仓库时才回退 ──────────────────
    // 规则（产品口径）：① 账号能访问就一律用账号；② 回退后**读与写都用**这条令牌 ——
    // 因此这个仓库里的动作身份可能与当前账号不同，页面上必须有可见提示（横幅见下）；
    // ③ 凭据的增删在「设置 → 仓库凭据」（只在令牌登录模式显示）。
    val accountHost = remember(sessionJson) { sessionInfo(sessionJson).first }
    var credentialTick by remember { mutableStateOf(0) }
    val repoCredential = remember(owner, repo, accountHost, credentialTick) {
        RepoCredentialStore.find(context, accountHost, owner, repo)
    }
    /** 账号被拒后是否已回退到仓库凭据。 */
    var credentialFallback by remember(owner, repo) { mutableStateOf(false) }
    /** 用户显式点了「改用账号」：本次不再自动回退（否则会来回打架）。 */
    var accountOnly by remember(owner, repo) { mutableStateOf(false) }
    /** 「用访问令牌打开」本次会话的覆盖（不落盘；勾了「记住」才会进仓库凭据）。 */
    var tokenOverride by remember { mutableStateOf<String?>(null) }
    var overrideLogin by remember { mutableStateOf<String?>(null) }
    var showPatInput by rememberSaveable { mutableStateOf(false) }
    /** 本次会话真正生效的令牌：手动输入 > 仓库凭据回退 >（null = 用账号）。 */
    val activeToken = tokenOverride ?: repoCredential?.takeIf { credentialFallback }?.token
    val activeCredentialLogin = overrideLogin ?: repoCredential?.takeIf { credentialFallback }?.login
    /** 传给子页面的会话：有覆盖就用覆盖令牌重建的那份（子页面零改动）。 */
    val session = remember(sessionJson, activeToken) {
        activeToken?.let { sessionWithToken(sessionJson, it) } ?: sessionJson
    }
    // 本地 git 相关动作（分支同步页）需要 token
    val sessionToken = remember(session) { sessionInfo(session).second }
    // 作业日志：在仓库页这一层建**一个**，Run 详情与 Job 详情共用 ——
    // 两个页面切来切去不会重复下载、也不会重复切段（取数逻辑在 :joblogs 模块）
    val jobLogStore = rememberJobLogStore(session, owner, repo)
    // 当前提交模式：**它同时是「Git 悬浮球是否出现」的判据**（只有本地仓库模式才显示），
    // 所以必须是随切换更新的状态；只存 label 字符串就没法参与这个判断了。
    var mode by remember { mutableStateOf<CommitMode?>(commitMode(context)) }

    // 打开弹窗时重读一次（模式也可能是在「设置 → 提交模式」里改的）
    LaunchedEffect(showCommitMode) {
        if (showCommitMode) mode = commitMode(context)
    }
    // 567：别处改了模式（文件页的选择器 / 设置页 / 提交准备页）也重读 ——
    // 否则从那一页回来时，这一页的侧栏还按旧模式亮着或置灰着。
    LaunchedEffect(CommitModeStore.revision) {
        mode = commitMode(context)
    }

    /**
     * 进入仓库页：分支列表 + 仓库信息**并行**加载（原来是两个串行请求），
     * 分支列表先直出缓存（含过期）再回源，最后触发项目页/其他 tab 的预加载。
     */
    LaunchedEffect(owner, repo) {
        val (h, t, _) = sessionInfo(session)
        val cacheManager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        val branchKey = PreloadStore.branchKey(owner, repo)
        val branchType = PreloadStore.TYPE_BRANCH

        // ① 分支列表缓存直出（含过期）——切 tab/返回时分支选择器不再空一下
        cacheManager.getStale(branchKey, branchType)
            ?.let { parseBranches(it) }
            ?.takeIf { it.isNotEmpty() }
            ?.let { branches = it; branchCached = true }

        // ② 并行回源
        coroutineScope {
            val branchJob = async {
                val fresh = cacheManager.get(branchKey, branchType)
                if (fresh != null) {
                    parseBranches(fresh) to true
                } else {
                    RustBridge.listBranches(h, t, owner, repo)
                        ?.takeIf { !it.startsWith("ERROR:") }
                        ?.also { cacheManager.put(branchKey, branchType, it) }
                        ?.let { parseBranches(it) to false }
                }
            }
            val infoJob = async {
                val infoKey = PreloadStore.infoKey(owner, repo)
                val cached = cacheManager.get(infoKey, PreloadStore.TYPE_INFO)
                val json = cached ?: RustBridge.getRepoInfo(h, t, owner, repo)
                    ?.takeIf { !it.startsWith("ERROR:") }
                    ?.also { cacheManager.put(infoKey, PreloadStore.TYPE_INFO, it) }
                json?.let { parseRepoInfo(it) }
            }

            // 分支列表单独落地：**各等各的**。
            // 原来是顺序 await（先 branchJob 再 infoJob），于是「这个仓库是不是我的、能不能写」
            // 要排队等在分支列表后面 —— info 命中缓存当帧就能定的事，被一次分支往返拖住
            // （发布页的「+」、⋮ 气泡、编辑/删除按钮都吃这个结论）。
            launch {
                branchJob.await()?.let { (list, fromCache) ->
                    if (list.isNotEmpty()) {
                        branches = list
                        branchCached = fromCache
                    }
                }
            }
            // 默认分支 + 当前用户写权限（发布页的编辑/删除、⋮ 气泡里的分支同步都依赖 canPush）
            infoJob.await()?.let { info ->
                if (branch == null) branch = info.defaultBranch
                repoCanPush = info.canPush
                repoInfo = info
            }
        }
        // 无论拿到没有，这一轮都算「问过了」：弹窗据此把「加载中」与「这个仓库没有分支」分开
        branchesLoaded = true

        // ③ 预加载：项目页四件套（进入页面必然要看）+ 其他 tab（策略决定是否投机）
        RepoPrefetcher.prefetch(
            context = context,
            reason = PrefetchReason.EnterRepo,
            host = h,
            token = t,
            owner = owner,
            repo = repo,
            branch = branch,
        )
    }

    // ── 星标 / 关注 / 复刻：判定与动作 ──
    //
    // 判定规则全部收在 [RepoRelationRules]（纯函数），这里只做「取数 → 落地状态 → 反馈」。
    // token 复用上面已解好的 sessionToken（本地 git 动作也要它）
    val sessionHost = remember(session) { sessionInfo(session).first }
    val sessionLogin = remember(session) { sessionInfo(session).third }
    // 「Git 工具气泡球」的账号门控（2026-09-26 规则）：非团队、非协同、非仓库管理员 → 不显示。
    // 判定与星标 / 发布页的写权限同一套口径（owner / permissions.push，见 repoRelationOf）；
    // 仓库信息还没到（repoCanPush 默认 false、repoInfo 为 null）时按「无写权限」保守处理 ——
    // 只读账号也看得见侧栏（§5.3）：这个关系态只决定「写动作给不给提示」，不再决定出不出现。
    val gitBallRelation = repoRelationOf(
        ownerLogin = owner,
        me = sessionLogin,
        canPush = repoCanPush,
        canPull = repoInfo?.canPull ?: true,
        isPrivate = repoInfo?.isPrivate ?: false,
    )
    // 提示边界：引擎错误（`ERROR:<CODE>…` 与旧文案）在这里翻成当前界面语言。
    // 成功提示走 [engineErrorText] 的 Raw 分支原样返回，不受影响。
    fun toast(text: String) =
        Toast.makeText(context, engineErrorText(context, text) ?: text, Toast.LENGTH_SHORT).show()

    /**
     * 关系态与仓库信息**并行**取。
     *
     * 判定输入越早到，按钮越早显示正确形态；它同时提供复刻的 `forkabilityError`
     * 与 Custom 的当前勾选（两样都是 API 拿不到的，见 [RepoActions.loadRelation]）。
     */
    LaunchedEffect(owner, repo, webSessionTick) {
        // ① 先直出（含过期）：星标 / Watch 的形态当帧就位。判定本身要走
        //    「网页会话 → GraphQL」两条腿，冷的一次实测 ~800ms（真机日志 22:52:52.519 → 53.320），
        //    这段时间按钮此前一直是空的 —— 页面先渲染一遍、结论到了再重画一遍。
        RepoActions.cachedRelation(context, owner, repo, sessionLogin)?.let { relation = it }
        // ② 再回源复核：拿到新值覆盖；拿不到就保留旧值（总比空着强）
        RepoActions.loadRelation(context, sessionHost, sessionToken, owner, repo, sessionLogin)
            ?.let { relation = it }
    }
    // 刷新后服务端计数会重来一遍，乐观增量必须归零，否则数字会越刷越离谱
    LaunchedEffect(owner, repo, refreshTick) { starDelta = 0L }

    /**
     * 上游关系（1.1.5）：**自动探测**，不是让用户填。
     *
     * 判定输入这一页本来就有：`repoInfo`（是不是复刻、复刻自谁）优先，`relation`
     * （GraphQL 里一直查着、以前被丢掉的那两项）兜底；两者都没有才多发一次仓库详情。
     *
     * 三条纪律：
     * - `repoInfo` 到齐之前不探 —— 否则会先画一帧「未知」，再重画成结论；
     * - 令牌没到也不探（会得出「读不到 = 已私有化」这个假结论，见 [UpstreamProbe]）；
     * - `refreshTick` 是 key：上游被归档 / 被删 / 转私有，用户下一次刷新就跟上。
     *
     * 结论是 [UpstreamState.SELF_OWNED] 时**整枚出口不画**（[UpstreamRelation.showsEntry]）——
     * 自持仓库没有上游可设，摆一枚点进去只能说「你没有上游」的胶囊，就是本仓库一直在删的那种入口。
     */
    var upstreamRel by remember(owner, repo) { mutableStateOf<UpstreamRelation?>(null) }
    LaunchedEffect(owner, repo, refreshTick, repoInfo, sessionToken) {
        val info = repoInfo ?: return@LaunchedEffect
        upstreamRel = RepoActions.loadUpstream(
            host = sessionHost,
            token = sessionToken,
            owner = owner,
            repo = repo,
            info = info,
            relation = relation,
        )
    }

    val forkDecision = RepoRelationRules.forkDecision(relation, repoInfo, owner, sessionLogin)

    /** 星标：收藏 ↔ 取消收藏（双向态）。乐观更新 + 失败回滚。 */
    fun toggleStar() {
        if (sessionToken.isBlank()) {
            toast(context.getString(R.string.error_sign_in_first))
            return
        }
        if (starBusy) return
        val target = RepoRelationRules.starredAfterToggle(relation?.starred == true)
        relation = (relation ?: RepoViewerRelation()).copy(starred = target)
        starDelta += RepoRelationRules.starDelta(target)
        starBusy = true
        scope.launch {
            val error = RepoActions.setStar(sessionHost, sessionToken, owner, repo, target)
            starBusy = false
            if (error != null) {
                relation = (relation ?: RepoViewerRelation()).copy(starred = !target)
                starDelta -= RepoRelationRules.starDelta(target)
                toast(error)
            } else {
                // 写回缓存：否则 5 分钟内再进这个仓库，按钮又变回切换前的样子
                relation?.let { RepoActions.cacheRelation(context, owner, repo, sessionLogin, it) }
            }
        }
    }

    /** 关注：写入档位。有网页会话时四档都走网页端点（Custom 只有它有）。 */
    fun applyWatch(level: WatchLevel, threads: List<String>) {
        showWatchPanel = false
        scope.launch {
            val error = RepoActions.setWatch(
                context = context,
                host = sessionHost,
                token = sessionToken,
                owner = owner,
                repo = repo,
                relation = relation,
                level = level,
                threadTypes = threads,
            )
            if (error == null) {
                relation = (relation ?: RepoViewerRelation()).copy(subscription = level)
                relation?.let { RepoActions.cacheRelation(context, owner, repo, sessionLogin, it) }
            } else {
                toast(error)
            }
        }
    }

    /** 复刻：按持有者分流 —— 自己的仓库进列表，他人走网页版流程，被禁用则明说。 */
    fun onForkClick() {
        when (forkDecision.mode) {
            ForkMode.LIST_ONLY -> peoplePage = "fork"
            ForkMode.DISABLED -> toast(forkDecision.reason?.resolve(context) ?: context.getString(R.string.state_fork_disabled))
            ForkMode.DIALOG -> showForkDialog = true
        }
    }

    // 工作流操作抽屉（长按工作流 / 运行历史右上角按钮召唤）。
    // 放在所有全屏页分支之前：运行历史/执行页都是「提前 return」的，放尾部会渲染不到。
    val acting = workflowAction
    if (acting != null) {
        WorkflowActionSheet(
            sessionJson = session,
            owner = owner,
            repo = repo,
            workflow = acting,
            onDismiss = { workflowAction = null },
            onDispatch = {
                workflowAction = null
                dispatchTarget = acting
            },
            onOpenFile = {
                workflowAction = null
                if (acting.path.isNotBlank()) openFilePage(acting.path, null)
            },
            onOpenBrowser = {
                workflowAction = null
                acting.htmlUrl.takeIf { it.isNotBlank() }?.let { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }
            },
        )
    }

    // 「PR 行为流程」各功能页拿到的分支清单：宿主读到的 + 本次会话里刚建的（宿主那份要等下次进页面才更新）
    val prFlowBranchNames = remember(branches, prFlowLastBranch) {
        (branches.map { it.name } + listOfNotNull(prFlowLastBranch)).distinct()
    }

    // ── 唯一路由 ──
    // 条件顺序与原先的「提前 return」完全一致（前者优先），语义等价。
    // 路由**把页面数据也带上**（而不是让页面现读状态变量）：退场动画期间状态可能已被清空，
    // 退场格拿的是上一刻的路由原样，页面才不会在退场途中变成空白或换内容。
    //
    // 每一层 = 「这一层在不在」：null = 不成立。上面那层赢了，下面仍然成立的层就是按返回会落到的页
    // （`leavePage` 就是把当前页那一层关掉），所以返回缓存的链直接由这份层序推出来（见 backCache）。
    val layers: List<RepoRoute?> = listOf(
        RepoRoute.PatInput.takeIf { showPatInput },
        RepoRoute.ReleaseEdit(releaseEditTarget).takeIf { showReleaseEdit },
        releaseDetail?.let { RepoRoute.ReleaseDetail(it) },
        RepoRoute.WebLogin.takeIf { showWebLogin },
        RepoRoute.BranchSync.takeIf { showBranchSync },
        RepoRoute.BranchManage.takeIf { showBranchManage },
        RepoRoute.RepoSettings.takeIf { showRepoSettings },
        comparePair?.let { RepoRoute.BranchCompare(it) },
        diffTarget,
        RepoRoute.MergeConflict.takeIf { showMergeConflict },
        RepoRoute.Merge.takeIf { showMerge },
        RepoRoute.LocalSync.takeIf { showLocalSync },
        RepoRoute.ForkDecision.takeIf { showForkDecision },
        RepoRoute.UpstreamSetup.takeIf { showUpstreamSetup },
        // 四个写出口的目的地（§3.6）：身份页压在最上面 —— 它只在「提交」那条路上出现，
        // 回退（返回键）时落回提交页，用户写好的信息还在 `outletIdentityMessage` 里
        outletIdentityMessage?.let { RepoRoute.OutletIdentity },
        outletDeleteUnpushed?.let { RepoRoute.OutletDeleteWarn(it) },
        RepoRoute.OutletCommit.takeIf { showOutletCommit },
        RepoRoute.OutletUndo.takeIf { showOutletUndo },
        RepoRoute.OutletUpstream.takeIf { showOutletUpstream },
        peoplePage?.let { RepoRoute.People(it) },
        RepoRoute.Contributors.takeIf { contributorsPage },
        filePage?.let { RepoRoute.File(it) },
        // 文件列表页排在文件页**下面**（条件写在文件页之后）：从列表点开文件盖在上面，返回时落回列表的同一目录
        RepoRoute.Code.takeIf { showCodePage },
        issuePage?.let { RepoRoute.Issue(it) },
        pullPage?.let { RepoRoute.Pull(it) },
        // PR 行为流程排在文件页 / 文件列表 / PR 详情**下面**（697）：草稿箱点开文件、PR 列表点开 PR
        // 都要盖在它之上，返回时落回 PR 行为流程而不是直接回「更多」。上面那些路由条件与它两两不会同时成立。
        if (showPrFlow) {
            when {
                prFlowWizardOpen -> RepoRoute.PrFlowWizard
                prFlowPage != null -> RepoRoute.PrFlowPage(prFlowPage!!)
                else -> RepoRoute.PrFlow
            }
        } else {
            null
        },
        commitPage?.let { RepoRoute.Commit(it) },
        jobDetailPage?.let { RepoRoute.JobDetail(it, jobDetailStep) },
        runDetailPage?.let { RepoRoute.RunDetail(it) },
        dispatchTarget?.let { RepoRoute.Dispatch(it) },
        workflowRunsPage?.let { RepoRoute.WorkflowRuns(it) },
    )
    val route: RepoRoute = layeredRoute(layers, RepoRoute.Tab)

    /**
     * 返回缓存：当前页按返回会依次落到的页（近的在前）。
     *
     * 仓库页没有返回栈对象 —— 它是「一层层条件谁先成立谁赢」，关掉当前页那一层（`leavePage`）之后
     * 下一条成立的条件就是返回落点（[layeredBelow]）。文件页自己另有一摞后退栈（605）：
     * 返回先回上一个文件，栈空了才落到下面那层。
     */
    val backCache: (RepoRoute) -> List<RepoRoute> = { current ->
        val under = layeredBelow(layers, current, RepoRoute.Tab)
        val files = if (current is RepoRoute.File) {
            fileBackStack.asReversed().map { RepoRoute.File(it.path to it.lines) }
        } else {
            emptyList()
        }
        files + under
    }

    // 打不开仓库时的「出路」：失败卡（ListError）从这里取 —— 见 LocalRepoAccessActions 的说明
    val repoAccessActions = remember(owner, repo, session) {
        RepoAccessActions(
            useToken = { showPatInput = true },
            reauth = { openInBrowser(context, keyTokenCreateUrl()) },
            openInBrowser = { openInBrowser(context, "https://${sessionInfo(session).first}/$owner/$repo") },
            probeScopes = { RustBridge.oauthScopes(sessionInfo(session).first, sessionInfo(session).second) },
            onAccessDenied = { msg ->
                val cred = repoCredential
                when {
                    // 用户明确要求「只用账号」时不自动回退
                    accountOnly -> Logger.local("账号打不开 $owner/$repo（用户已选「改用账号」）：${msg.take(80)}", "私有仓库")
                    cred != null && !credentialFallback && tokenOverride == null -> {
                        credentialFallback = true
                        refreshTick++
                        Logger.local(
                            "账号打不开 $owner/$repo，回退到仓库凭据 @${cred.login}（读与写都用它）：${msg.take(80)}",
                            "私有仓库",
                        )
                    }
                    // 覆盖令牌也打不开：要说出来（否则用户只看到「又失败了」，不知道用的是哪条令牌）
                    tokenOverride != null ->
                        Logger.warn(
                            com.branchbase.ui.log.LogCategory.NETWORK,
                            "私有仓库",
                            "本次输入的令牌也打不开 $owner/$repo（身份 @${overrideLogin ?: "未知"}）：${msg.take(80)}",
                        )
                    cred == null -> Logger.local("账号打不开 $owner/$repo，且未配仓库凭据：${msg.take(80)}", "私有仓库")
                }
            },
        )
    }

    // 底部导航栏由 [NavigationShell] 持有（**不在**下面的 PageSwitcher 里）。
    // 放进切换器里的话，切 Tab 会被同级动效连着整条栏一起播（2026-09 之前那 2% 垂直位移就是这样
    // 把「切页面时导航栏上下跳」带出来的：旧栏上移、新栏上浮、两栏错位叠着；顶部栏也被同一个动效带着动）。
    // 现在栏只在该出现时进出（进子页自己收起），页面切换只动页面内容。
    NavigationShell(
        bar = {
            // 同一个版式的两种材质（玻璃开 = 液态玻璃胶囊；关 = 实心悬浮胶囊 + 凸起滑块），
            // 槽位只有一份，在 RepoBar 里按材质分叉。
            RepoBar(
                selected = page,
                onSelect = {
                    pageState = it
                    moreChild = null
                    Logger.ui("切换到「${it.logLabel}」", "Compose")
                },
                glass = glassNavigation,
            )
        },
        // 只有 Tab 骨架有底部导航；详情 / 文件 / 决策页都是全屏页
        barVisible = route is RepoRoute.Tab,
        // 侧滑返回时跟着露出来的栏：按返回会落到的上一页是 Tab 骨架才露
        barVisibleBelow = backCache(route).firstOrNull() == RepoRoute.Tab,
        modifier = Modifier.fillMaxSize(),
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            /**
             * 子页的**默认返回**：一条规则，不再每个分支各挂一个 `PageBackHandler`。
             *
             * `when` 是穷尽的（`RepoRoute` 是 sealed）⇒ **新增路由时编译器会强制在这里表态** ——
             * 旧的写法漏挂一个分支只会静默「返回时跳掉一层」（网页登录页就这么漏过一版：
             * 在那个页面按系统返回会直接退出整个仓库页）。
             */
            fun leavePage() {
                when (route) {
                    RepoRoute.Tab -> Unit
                    // 合并两屏（阶段 5）：退场也要把状态清掉 —— 漏一个分支的表现是
                    // 「返回时跳掉一层」（这个 when 的注释里就记着网页登录页漏过一版）
                    RepoRoute.Merge -> showMerge = false
                    RepoRoute.MergeConflict -> showMergeConflict = false
                    RepoRoute.BranchSync -> showBranchSync = false
                    RepoRoute.BranchManage -> showBranchManage = false
                    RepoRoute.RepoSettings -> showRepoSettings = false
                    // 功能面板退场时向导也一并关掉：它只可能从面板进来，不该在面板没了之后还留着
                    RepoRoute.PrFlow -> { showPrFlow = false; prFlowWizardOpen = false; prFlowPage = null }
                    RepoRoute.PrFlowWizard -> prFlowWizardOpen = false
                    is RepoRoute.PrFlowPage -> prFlowPage = null
                    RepoRoute.LocalSync -> showLocalSync = false
                    RepoRoute.ForkDecision -> showForkDecision = false
                    RepoRoute.UpstreamSetup -> showUpstreamSetup = false
                    RepoRoute.WebLogin -> showWebLogin = false
                    RepoRoute.PatInput -> showPatInput = false
                    // 四个写出口（§3.6）：身份页的返回落回**提交页**而不是面板 ——
                    // 用户是在补身份的路上被打断的，提交信息还在 `outletIdentityMessage` 里
                    RepoRoute.OutletIdentity -> outletIdentityMessage = null
                    is RepoRoute.OutletDeleteWarn -> outletDeleteUnpushed = null
                    RepoRoute.OutletCommit -> showOutletCommit = false
                    RepoRoute.OutletUndo -> showOutletUndo = false
                    RepoRoute.OutletUpstream -> showOutletUpstream = false
                    is RepoRoute.BranchCompare -> comparePair = null
                    is RepoRoute.LocalDiff -> diffTarget = null
                    is RepoRoute.ReleaseDetail -> releaseDetail = null
                    is RepoRoute.ReleaseEdit -> showReleaseEdit = false
                    is RepoRoute.People -> peoplePage = null
                    RepoRoute.Contributors -> contributorsPage = false
                    RepoRoute.Code -> showCodePage = false
                    is RepoRoute.File -> leaveFilePage()
                    is RepoRoute.Issue -> issuePage = null
                    is RepoRoute.Pull -> pullPage = null
                    is RepoRoute.Commit -> commitPage = null
                    is RepoRoute.JobDetail -> { jobDetailPage = null; jobDetailStep = null }
                    is RepoRoute.RunDetail -> runDetailPage = null
                    is RepoRoute.Dispatch -> dispatchTarget = null
                    is RepoRoute.WorkflowRuns -> workflowRunsPage = null
                }
            }

            PageSwitcher(
                state = route,
                onBack = ::leavePage,
                modifier = Modifier.fillMaxSize(),
                label = "repo-page",
                // 路由的 toString 带整段数据（发布正文 / 分支列表…）：只取身份字段做 key
                saveableKey = { it.saveableKey() },
                // 返回缓存（708）：返回时上一页原地变当前页，不再从零组合（见 PageBackCache.kt）
                backCache = backCache,
            ) { r ->
                when (r) {
                    // 发布编辑页（全屏；target == null 表示新建）
                    is RepoRoute.ReleaseEdit -> {
                        val releaseTarget = r.target
                        ReleaseEditScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            existing = releaseTarget,
                            defaultBranch = branch ?: "main",
                            onBack = { showReleaseEdit = false },
                            onSaved = {
                                showReleaseEdit = false
                                releaseEditTarget = null
                                refreshTick++
                            },
                        )
                    }

                    // 发布详情页（全屏）
                    is RepoRoute.ReleaseDetail -> {
                        val currentRelease = r.release
                        ReleaseDetailScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            release = currentRelease,
                            canEdit = repoCanPush,
                            onBack = { releaseDetail = null },
                            onEdit = { releaseEditTarget = currentRelease; showReleaseEdit = true },
                            onDeleted = { releaseDetail = null; refreshTick++ },
                        )
                    }

                    // 分支同步页（全屏）
                    RepoRoute.BranchSync -> {
                        BranchSyncScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            onBack = { showBranchSync = false },
                        )
                    }

                    // 分支管理页（全屏）
                    RepoRoute.BranchManage -> {
                        BranchManageScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            defaultBranch = branch ?: "main",
                            canPush = repoCanPush,
                            onBack = { showBranchManage = false },
                            onOpenCompare = { b, h ->
                                showBranchManage = false
                                comparePair = b to h
                            },
                        )
                    }

                    // 仓库设置页（全屏，695）：默认分支 / 分支管理 / 危险区
                    RepoRoute.RepoSettings -> {
                        RepoSettingScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            branches = branches.map { it.name },
                            defaultBranch = branch ?: "main",
                            onBack = { showRepoSettings = false },
                        )
                    }

                    // PR 行为流程（全屏，695）：功能面板。697 起面板上是七个功能，不再只有一条龙
                    RepoRoute.PrFlow -> {
                        PrFlowScreen(
                            owner = owner,
                            repo = repo,
                            baseBranch = branch ?: "main",
                            branches = prFlowBranchNames,
                            lastBranch = prFlowLastBranch,
                            feedback = prFlowFeedback,
                            onBack = { showPrFlow = false; prFlowWizardOpen = false; prFlowPage = null },
                            onOpenWizard = { prFlowFeedback = null; prFlowWizardOpen = true },
                            onOpenFunction = { prFlowFeedback = null; prFlowPage = it },
                            onDrafts = { prFlowDrafts = it },
                        )
                    }

                    // PR 行为流程 · 独立功能（697）：每个环节的兜底入口，从面板再进一层
                    is RepoRoute.PrFlowPage -> {
                        val base = branch ?: "main"
                        when (r.target) {
                            PrFlowFunction.DRAFTS -> PrDraftsScreen(
                                sessionJson = session,
                                owner = owner,
                                repo = repo,
                                baseBranch = base,
                                onBack = { prFlowPage = null },
                                onOpenFile = { path, isNew ->
                                    // 远端还没有的新文件：文件页据此直接进编辑态（草稿从盘上读）
                                    newFilePath = if (isNew) path else null
                                    openFilePage(path, null)
                                },
                                onOpenFileList = { showCodePage = true },
                            )
                            PrFlowFunction.NEW_BRANCH -> PrNewBranchScreen(
                                sessionJson = session,
                                owner = owner,
                                repo = repo,
                                baseBranch = base,
                                branches = prFlowBranchNames,
                                onBack = { prFlowPage = null },
                                onCreated = { created ->
                                    prFlowLastBranch = created
                                    if (branches.none { it.name == created }) branches = branches + BranchItem(created)
                                    // 两处分支缓存都失效（仓库页自己一份、分支管理 / 对比页一份），下次进页面不看到改动前的列表
                                    scope.launch {
                                        val cacheManager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
                                        cacheManager.delete(PreloadStore.branchKey(owner, repo))
                                        cacheManager.delete(PageCache.branchListKey(owner, repo))
                                    }
                                    prFlowFeedback = context.getString(R.string.state_branch_created, created)
                                    prFlowPage = null
                                },
                            )
                            PrFlowFunction.COMMIT -> PrCommitToBranchScreen(
                                sessionJson = session,
                                owner = owner,
                                repo = repo,
                                baseBranch = base,
                                branches = prFlowBranchNames,
                                lastBranch = prFlowLastBranch,
                                changedFiles = prFlowDrafts,
                                commitMessage = context.getString(R.string.pr_default_commit_message),
                                onBack = { prFlowPage = null },
                                onCommitted = { committed ->
                                    prFlowLastBranch = committed
                                    prFlowFeedback = context.getString(R.string.state_pr_flow_committed, committed)
                                    prFlowPage = null
                                },
                            )
                            PrFlowFunction.COMPARE -> BranchCompareScreen(
                                sessionJson = session,
                                owner = owner,
                                repo = repo,
                                initialBase = base,
                                // 面板上那一行没有别的分支可比时是置灰的；真进来了（进程恢复等）就停在基准分支上
                                initialHead = prFlowCompareHead(prFlowBranchNames, base, prFlowLastBranch) ?: base,
                                localCommitMode = mode == CommitMode.LOCAL_REPO,
                                onOpenCommitMode = { onOpenProfileSubPage(SubPage.CommitMode) },
                                onOpenLocalRepo = onOpenLocalRepo,
                                onBack = { prFlowPage = null },
                                onOpenFile = { path -> openFilePage(path, null) },
                            )
                            PrFlowFunction.OPEN_PR -> PrOpenPrScreen(
                                sessionJson = session,
                                owner = owner,
                                repo = repo,
                                baseBranch = base,
                                branches = prFlowBranchNames,
                                lastBranch = prFlowLastBranch,
                                onBack = { prFlowPage = null },
                                onCreated = { msg ->
                                    prFlowFeedback = msg
                                    prFlowPage = null
                                },
                            )
                            PrFlowFunction.PULLS -> PrPullsScreen(
                                sessionJson = session,
                                owner = owner,
                                repo = repo,
                                branch = branch,
                                refreshTick = refreshTick,
                                onBack = { prFlowPage = null },
                                onOpenPull = { pullPage = it },
                            )
                        }
                    }

                    // PR 行为流程 · 三步向导（全屏，再深一层）：新建分支 → 提交 → 开 PR
                    RepoRoute.PrFlowWizard -> {
                        PrOnestopScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            baseBranch = branch ?: "main",
                            // 默认提交信息是**用户可见文案**（会进提交历史），所以走资源而不是常量：
                            // 英文界面下应该提交英文说明，而不是把中文写进别人的仓库历史。
                            commitMessage = context.getString(R.string.pr_default_commit_message),
                            // 真实改动只能来自文件页草稿；一个都没有时向导第②步会明确拦住（不假装能开 PR）
                            changedFiles = prFlowDrafts,
                            // 分支清单来自仓库页（同一份 branches），第①步据此查重名
                            branches = branches.map { it.name },
                            onBack = { prFlowWizardOpen = false },
                            onCreated = { msg ->
                                prFlowFeedback = msg
                                prFlowWizardOpen = false
                            },
                            onBranchCommitted = { prFlowLastBranch = it },
                        )
                    }

                    // 分支对比页（全屏）：显示两个分支的代码片段差异
                    is RepoRoute.BranchCompare -> {
                        val comparing = r.pair
                        BranchCompareScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            initialBase = comparing.first,
                            initialHead = comparing.second,
                            localCommitMode = mode == CommitMode.LOCAL_REPO,
                            onOpenCommitMode = { onOpenProfileSubPage(SubPage.CommitMode) },
                            onOpenLocalRepo = onOpenLocalRepo,
                            onBack = { comparePair = null },
                            onOpenFile = { p ->
                                comparePair = null
                                openFilePage(p, null)
                            },
                        )
                    }

                    // 本地仓库分支同步页（全屏）
                    RepoRoute.LocalSync -> {
                        LocalBranchSyncScreen(
                            dir = localRepoDir(context, owner, repo),
                            repoName = repo,
                            token = sessionToken,
                            onBack = { showLocalSync = false },
                            onChanged = { refreshTick++ },
                        )
                    }

                    // 分叉决策页（动作段「拉取 / 推送」被远端拒推后进这里）：与设置那条路同一个页面
                    RepoRoute.ForkDecision -> {
                        ForkDecisionScreen(
                            repoName = repo,
                            repoDir = localRepoDir(context, owner, repo),
                            token = sessionToken,
                            onBack = { showForkDecision = false },
                            onResolved = { msg ->
                                msg?.takeIf { it.isNotBlank() }?.let { toast(it) }
                                refreshTick++
                                showForkDecision = false
                            },
                            // 第三条出口「合并远端」：跑动作的是宿主（同一个运行器）
                            onMergeRemote = { target ->
                                scope.runMerge(
                                    context = context,
                                    flow = mergeFlow,
                                    repoDir = localRepoDir(context, owner, repo),
                                    repoName = repo,
                                    target = target,
                                    token = sessionToken,
                                    onFeedback = { text, ok ->
                                        toast(text)
                                        if (ok) showForkDecision = false
                                    },
                                    onChanged = {
                                        refreshTick++
                                        mergeReloadKey++
                                    },
                                )
                            },
                            mergeRunning = mergeFlow.running,
                            reloadKey = mergeReloadKey,
                        )
                    }

                    // 上游引导页（当前分支没有上游时，推送先进这里）：与设置那条路同一个页面
                    RepoRoute.UpstreamSetup -> {
                        UpstreamSetupScreen(
                            repoName = repo,
                            repoDir = localRepoDir(context, owner, repo),
                            token = sessionToken,
                            upstream = upstreamRel,
                            repoFullName = repoInfo?.fullName,
                            onBack = { showUpstreamSetup = false },
                            onResolved = { msg, fork ->
                                // 推上去被拒（远端领先）→ 进分叉决策页（仓库页宿主有这一页）
                                if (fork) showForkDecision = true
                                else msg?.takeIf { it.isNotBlank() }?.let { toast(it) }
                                refreshTick++
                                showUpstreamSetup = false
                            },
                        )
                    }

                    // 本地 diff 页（全屏）：工作区改动 / 单条提交，共用同一页
                    is RepoRoute.LocalDiff -> {
                        LocalDiffScreen(
                            repoDir = localRepoDir(context, owner, repo),
                            path = r.path,
                            commitSha = r.sha,
                            // 本地读不出来时换远端提交详情（1.1.7）：浅克隆里这次提交的父对象不在本地
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            onBack = { diffTarget = null },
                        )
                    }

                    // 合并决策页（全屏）：选一个分支合到当前分支。
                    // 本地仓库状态在**这一屏自己读**（`repo_status` 一次）：外层读的话，
                    // 只要人在代码页上就会平白多一次引擎调用
                    RepoRoute.Merge -> {
                        val git = rememberLocalRepoGitState(owner, repo, refreshTick)
                        MergeDecisionScreen(
                            repoDir = localRepoDir(context, owner, repo),
                            repoName = repo,
                            git = git,
                            token = sessionToken,
                            flow = mergeFlow,
                            // 入口 ②（PR 冲突）打开时预选 PR 的 head；从面板那条路进来时是 null
                            initialPick = mergePreselect,
                            onBack = { showMerge = false; mergePreselect = null },
                            onFeedback = { text, _ -> toast(text) },
                            onChanged = { refreshTick++ },
                        )
                    }

                    // 冲突详情对比页（全屏）：逐文件解决 → 提交合并 / 放弃合并
                    RepoRoute.MergeConflict -> {
                        MergeConflictScreen(
                            repoDir = localRepoDir(context, owner, repo),
                            repoName = repo,
                            startedWith = mergeFlow.startedWith,
                            flow = mergeFlow,
                            onBack = { showMergeConflict = false },
                            onFeedback = { text, _ -> toast(text) },
                            onChanged = { refreshTick++ },
                        )
                    }

                    // ── 四个写出口的目的地（`git-mode-design.md` §3.6） ──
                    //
                    // 共同形状：**改完就收**（`closeOutletPages()`）+ 让面板重读一次快照。
                    // 不刷新的话，「提交完了面板还写着 3 个改动」会原样发生在工作区档上。
                    //
                    // 提交（本地仓库模式）：清单只作展示，不按文件勾选 —— 引擎 `commit_repo`
                    // 先 `add_all(".")`，勾选框在这一档只会变成「取消了勾选、提交照样带上」的静默失效
                    RepoRoute.OutletCommit -> {
                        StageCommitScreen(
                            repoName = repo,
                            files = outletStageFiles,
                            mode = CommitMode.LOCAL_REPO,
                            // 本地仓库档：提交前扫一遍「没有内容的文件夹」并提示（git 不会带上它们）
                            repoDir = localRepoDir(context, owner, repo),
                            onBack = { showOutletCommit = false },
                            // 出口本身就是「本地仓库」这一档：不再问模式（问一遍也只是同一个答案）
                            onPickMode = { },
                            onCommit = { message, _ ->
                                if (commitIdentityReady(context)) {
                                    scope.runLocalRepoCommit(
                                        context = context,
                                        repoDir = localRepoDir(context, owner, repo),
                                        repoName = repo,
                                        message = message,
                                        onFeedback = { text, _ -> toast(text) },
                                        onChanged = { refreshTick++; closeOutletPages() },
                                    )
                                } else {
                                    // 第一次提交：先补身份。用户写好的信息跟着过去，回来不必重写
                                    outletIdentityMessage = message
                                }
                            },
                        )
                    }

                    // 提交身份（只在「提交」那条路上出现，压在最上层）
                    RepoRoute.OutletIdentity -> {
                        AuthorIdentityScreen(
                            suggestedName = sessionLogin.ifBlank { "Branchbase" },
                            suggestedEmail = "${sessionLogin.ifBlank { "branchbase" }}@users.noreply.github.com",
                            onBack = { outletIdentityMessage = null },
                            onConfirm = { name, email, save ->
                                if (save) {
                                    com.branchbase.core.AppPrefs.get(context)
                                        .edit()
                                        .putString("commit.author.name", name)
                                        .putString("commit.author.email", email)
                                        .apply()
                                }
                                // 选了「仅本次使用」时 prefs 里没有这两个值 —— 那就这一次用它们
                                scope.runLocalRepoCommit(
                                    context = context,
                                    repoDir = localRepoDir(context, owner, repo),
                                    repoName = repo,
                                    message = outletIdentityMessage.orEmpty(),
                                    onFeedback = { text, _ -> toast(text) },
                                    onChanged = { refreshTick++; closeOutletPages() },
                                    authorName = name,
                                    authorEmail = email,
                                )
                            },
                        )
                    }

                    // 撤销最近一次提交（未推送 amend/soft/hard · 已推送只走 revert）
                    RepoRoute.OutletUndo -> {
                        UndoCommitScreen(
                            repoName = repo,
                            repoDir = localRepoDir(context, owner, repo),
                            onBack = { showOutletUndo = false },
                            onResolved = { msg ->
                                msg?.takeIf { it.isNotBlank() }?.let { toast(it) }
                                refreshTick++
                                closeOutletPages()
                            },
                        )
                    }

                    // 上游设置（首次 push）：token 来自当前会话 —— 与面板别的出口同一份凭据
                    RepoRoute.OutletUpstream -> {
                        UpstreamSetupScreen(
                            repoName = repo,
                            repoDir = localRepoDir(context, owner, repo),
                            token = sessionToken,
                            // 上游状态随页带去：这一页要让人填地址，而「上游已归档 / 已删除 /
                            // 已私有化」会改变这件事的意义（见 UpstreamSetupScreen 的注释）
                            upstream = upstreamRel,
                            // 全名给上：没有它，页面拼出来的默认地址缺 owner（老毛病，1.1.5 修）
                            repoFullName = repoInfo?.fullName,
                            onBack = { showOutletUpstream = false },
                            onResolved = { msg, fork ->
                                // fork 这一步有自己的页面（设置 → 本地仓库那条路）：代码页没有这一页，
                                // 那就**如实说去哪**，而不是在这里假装设好了上游
                                if (fork) toast(context.getString(R.string.note_fork_entry_settings))
                                else msg?.takeIf { it.isNotBlank() }?.let { toast(it) }
                                refreshTick++
                                closeOutletPages()
                            },
                        )
                    }

                    // 删仓收尾页（回退的选项 ②）
                    is RepoRoute.OutletDeleteWarn -> {
                        DeleteRepoWarningScreen(
                            repoName = repo,
                            unpushed = r.unpushed,
                            // stats 留在 null：它要一次额外的网络请求（设置那一版是进页前取的）。
                            // 即便没有它，这一页该列的「会丢什么」一条不少 —— 少的只是一行远端统计
                            stats = null,
                            onBack = { outletDeleteUnpushed = null },
                            // 「先推送」：这就是「本地分支同步」页面的活，把人送过去（不在这里重写一遍推送）
                            onPushFirst = {
                                outletDeleteUnpushed = null
                                closeOutletPages()
                                showLocalSync = true
                            },
                            onDelete = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        com.branchbase.core.LocalRepos.delete(
                                            context,
                                            com.branchbase.core.AccountStore.currentLogin(context),
                                            com.branchbase.core.LocalRepos.key(owner, repo),
                                        )
                                    }
                                    toast(context.getString(R.string.toast_deleted, repo))
                                    refreshTick++
                                    closeOutletPages()
                                }
                            },
                        )
                    }

                    // 星标/复刻/关注列表页（全屏，覆盖底部导航）
                    is RepoRoute.People -> {
                        val people = r.type
                        PeopleListScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            type = people,
                            onBack = { peoplePage = null },
                        )
                    }

                    // 贡献者完整列表（概览卡只列前 5 位，其余的人在这里）
                    is RepoRoute.Contributors -> {
                        ContributorsScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            onBack = { contributorsPage = false },
                        )
                    }

                    // 文件列表页（独立全屏页，679）：没有顶栏，返回只靠系统手势
                    RepoRoute.Code -> RepositoryCodePage(
                        sessionJson = session,
                        owner = owner,
                        repo = repo,
                        branch = branch,
                        refreshTick = refreshTick,
                        // 目录状态在页面级（codePath）：进/退目录都走这里，打开文件再回来也还在同一个目录
                        path = codePath,
                        onNavigate = { codePath = it },
                        onOpenFile = { filePage = it to null },
                        // 「文件即路径」：零命中时点「创建」，这条路径交给文件页开成新文件
                        onCreateFile = { newFilePath = it; filePage = it to null },
                        // 侧滑返回的两档：近处松手回上一层目录，远处松手退出本页
                        onUp = { codePath = parentPath(codePath) },
                        onExit = { showCodePage = false },
                        onCreated = { created ->
                            refreshTick++
                            toast(context.getString(R.string.state_created_local_entry, created))
                        },
                    )

                    // 私有仓库「用访问令牌打开」：输入的 token 只在本次会话内覆盖，不落盘、不进日志
                    RepoRoute.PatInput -> {
                        PatInputScreen(
                            onBack = { showPatInput = false },
                            // 先校验：输错当场可见（顺带拿到 @login，用于凭据清单）
                            validate = { t ->
                                RustBridge.getCurrentUser(accountHost, t)
                                    ?.takeIf { !it.startsWith("ERROR:") }
                                    ?.let { json -> runCatching { JSONObject(json).optNonNullString("login") }.getOrNull() }
                                    ?.takeIf { it.isNotBlank() }
                            },
                            rememberLabel = stringResource(R.string.label_remember_repo_credentials),
                            onConfirm = { token, login, remember ->
                                tokenOverride = token
                                overrideLogin = login
                                credentialFallback = false
                                showPatInput = false
                                if (remember) {
                                    RepoCredentialStore.save(context, accountHost, owner, repo, token, login)
                                    credentialTick++
                                }
                                refreshTick++
                                // 锚点：`私有仓库` —— 只记「谁在哪用了令牌」，绝不记 token 本身
                                Logger.local("已用访问令牌打开 $owner/$repo（身份 @$login · 记住=$remember）", "私有仓库")
                            },
                        )
                    }

                    // 网页会话登录（只有自定义通知需要）。
                    // 返回键由登录页自己处理（先在网页里后退，退不动才离开本页），
                    // 这里不再注册第二个 BackHandler，免得两处抢同一次返回。
                    RepoRoute.WebLogin -> {
                        GithubWebLoginScreen(
                            host = sessionHost,
                            repoPath = "/$owner/$repo",
                            onBack = { showWebLogin = false },
                            onLoggedIn = { login ->
                                showWebLogin = false
                                webSessionTick++ // 触发关系态重判：网页版能给出最准的判定
                                toast(context.getString(R.string.state_web_session_login, login))
                            },
                        )
                    }

                    // 文件查看页（全屏）
                    is RepoRoute.File -> {
                        val file = r.page
                        FileViewerScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            path = file.first,
                            highlightLines = file.second,
                            // 返回上一个文件时带着落点：回到原来那一段、原来那一行
                            visit = fileVisit,
                            defaultBranch = branch ?: "main",
                            branches = branches.map { it.name },
                            // 关系态只用于「写动作给不给提示」（§5.3），不再决定侧栏出不出现
                            gitBallRelation = gitBallRelation,
                            onOpenBranchManage = { showBranchManage = true },
                            onOpenLocalSync = { showLocalSync = true },
                            // 无写权限提示的两个补全出口：导航到自己的复刻 / 打开既有的复刻弹窗
                            onOpenRepo = onOpenRepo,
                            onForkToMyAccount = { onForkClick() },
                            // 路径条零命中时点「创建」进来的：这条路径还不存在，文件页直接进编辑态
                            newFile = newFilePath == file.first,
                            // 新文件真正落定（提交成功）之后才刷新代码页：列表要看到多出来的这一条
                            onCreated = { refreshTick++ },
                            // Markdown 预览里点了仓库里的另一个文件：把本页换成它（带行号锚点），当前页进后退栈
                            onOpenFile = { target, lines, mode, line ->
                                val current = filePage
                                openFilePage(target, lines, current?.let { FileVisit(it.first, it.second, mode, line) })
                            },
                            onBack = { leaveFilePage() },
                        )
                    }

                    // Issue 详情页
                    is RepoRoute.Issue -> {
                        val issue = r.number
                        IssueDetailScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            number = issue,
                            onBack = { issuePage = null },
                        )
                    }

                    // PR 详情页
                    is RepoRoute.Pull -> {
                        val pull = r.number
                        PullDetailScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            number = pull,
                            onBack = { pullPage = null },
                            // 入口 ②：PR 判冲突时把 head 拉进本地解决 —— 打开合并决策页并**预选**它。
                            // 这一页不自己执行合并（有后果的动作落决策页，§6.1）
                            onResolveLocally = { head ->
                                mergePreselect = head
                                showMerge = true
                            },
                        )
                    }

                    // 提交详情页
                    is RepoRoute.Commit -> {
                        val commit = r.sha
                        CommitDetailScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            sha = commit,
                            onBack = { commitPage = null },
                        )
                    }

                    // 日志页（最深；原「Job 详情页」演进而来）
                    is RepoRoute.JobDetail -> {
                        val job = r.id
                        JobLogScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            jobId = job,
                            initialStepNumber = r.step,
                            logStore = jobLogStore,
                            onBack = { jobDetailPage = null; jobDetailStep = null },
                        )
                    }

                    // Run 详情（jobs）
                    is RepoRoute.RunDetail -> {
                        val run = r.id
                        RunDetailContent(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            runId = run,
                            logStore = jobLogStore,
                            onBack = { runDetailPage = null },
                            onOpenLog = { jobId, step -> jobDetailPage = jobId; jobDetailStep = step },
                        )
                    }

                    // 手动触发工作流（全屏）
                    is RepoRoute.Dispatch -> {
                        val dispatching = r.workflow
                        WorkflowDispatchScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            workflow = dispatching,
                            defaultRef = branch ?: "main",
                            onBack = { dispatchTarget = null },
                            onDispatched = {
                                dispatchTarget = null
                                // 回到运行历史并刷新，让新触发的记录尽快出现
                                refreshTick++
                            },
                        )
                    }

                    // 工作流运行历史
                    is RepoRoute.WorkflowRuns -> {
                        val runs = r.pair
                        WorkflowRunsContent(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            workflowId = runs.first,
                            workflowName = runs.second,
                            branch = branch,
                            refreshTick = refreshTick,
                            onBack = { workflowRunsPage = null },
                            onOpenRun = { runDetailPage = it },
                            onOpenActions = { runsWorkflow?.let { workflowAction = it } },
                        )
                    }

                    // ── 基础内容：仓库页骨架（Tab） ──
                    RepoRoute.Tab -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Primer.BackgroundPrimary)
                                // 底部「手势条」内边距由导航栏自己负责（见 RepoBottomBar），
                                // 这里只管状态栏 —— 两处都取会叠成两层
                                .statusBarsPadding(),
                        ) {
                            RepoScaffold(
                                repo = repo,
                                onBack = { if (moreChild != null) leaveMore() else onBack() },
                                // 顶栏右端：issue 页一枚筛选入口；发布页一枚「新建发布」+ 一枚数量卡（2026-12-23 用户裁决）。
                                // 其余 Tab 仍是返回卡 + 标题卡
                                actions = {
                                    if (page == RepoPage.Issues) {
                                        IssueFilterButton(
                                            sessionJson = session,
                                            owner = owner,
                                            repo = repo,
                                            filter = issueFilter,
                                            onFilterChange = { issueFilter = it },
                                            knownAuthors = issueAuthors,
                                        )
                                    }
                                    if (page == RepoPage.Releases) {
                                        if (releaseCanPush) {
                                            NewReleaseButton(onClick = { releaseEditTarget = null; showReleaseEdit = true })
                                            // 两枚卡之间留顶栏自己的那道缝（8dp）：actions 槽是紧挨着排的，不留缝两枚方块会粘成一块。
                                            // 缝放在「有写权限」里面 —— 没有加号时数量卡仍然贴右缘。
                                            Spacer(Modifier.width(PageHeaderGap))
                                        }
                                        ReleaseFilterButton(count = releaseCount, view = releaseView, onViewChange = { releaseView = it })
                                    }
                                },
                            ) { pv ->
                                // 凭据横幅是固定条：有它时排在顶栏下面，列表从它下沿开始（顶部不再重复留白）；
                                // 没有它时内容区铺到页面顶边，列表从顶栏小卡底下穿过去
                                val tabPadding = if (activeToken != null) PaddingValues(0.dp) else pv
                                // 横幅下沿到页面顶边的距离（有横幅时 > 0）：Actions 页的收束态按钮要落在
                                // 顶栏那一行（与返回小卡平齐），不能被横幅挤到下面去。
                                var tabTopPx by remember { mutableIntStateOf(0) }
                                val tabDensity = LocalDensity.current
                                val tabTopOffset: Dp = if (activeToken != null) with(tabDensity) { tabTopPx.toDp() } else 0.dp
                                Column(Modifier.fillMaxSize()) {
                                    if (activeToken != null) {
                                        Spacer(Modifier.height(pv.calculateTopPadding()))
                                        RepoCredentialBanner(
                                            login = activeCredentialLogin,
                                            onUseAccount = {
                                                accountOnly = true
                                                credentialFallback = false
                                                tokenOverride = null
                                                overrideLogin = null
                                                refreshTick++
                                                Logger.local("用户选择改用账号：$owner/$repo", "私有仓库")
                                            },
                                            modifier = Modifier.onGloballyPositioned { tabTopPx = it.boundsInParent().bottom.toInt() },
                                        )
                                    }

                                    Box(Modifier.weight(1f).fillMaxWidth()) {
                                        // 切 Tab 的淡入淡出放在**内容区**自己身上：顶部栏与底部导航栏
                                        // 都不参与这个动效 —— 之前把 page 放进外层路由时，整个骨架（含栏）
                                        // 被同级动效一起播，栏就在切页面时上下跳
                                        TabSwitcher(
                                            state = page,
                                            modifier = Modifier.fillMaxSize(),
                                            label = "repo-tab",
                                        ) { p ->
                                            CompositionLocalProvider(LocalRepoAccessActions provides repoAccessActions) {
                                                val overview: @Composable () -> Unit = {
                                                    RepositoryOverviewContent(
                                                        sessionJson = session, owner = owner, repo = repo, branch = branch, refreshTick = refreshTick,
                                                        sharedInfo = repoInfo,
                                                        relation = relation,
                                                        starCount = repoInfo?.stars?.plus(starDelta),
                                                        forkDecision = forkDecision,
                                                        starBusy = starBusy,
                                                        onLinkClick = { dest -> handleLink(dest, context, onOpenRepo, { path, lines -> filePage = path to lines }, ::openRepoPage, { showCodePage = true }) },
                                                        // 点击做动作、长按看列表（与网页版的两层交互一致）
                                                        onStarClick = { toggleStar() },
                                                        onStarLongClick = { peoplePage = "star" },
                                                        onWatchClick = { showWatchPanel = true },
                                                        onWatchLongClick = { peoplePage = "watch" },
                                                        onForkClick = { onForkClick() },
                                                        onOpenContributors = { contributorsPage = true },
                                                        // 文件列表入口行（680 起）：打开独立的文件列表页
                                                        onOpenFiles = { showCodePage = true },
                                                        // 分支同步入口在底栏「更多」页里（见 RepositoryMoreContent）
                                                        contentPadding = tabPadding,
                                                    )
                                                }
                                                // 「更多」这一格自己再分一层：列表（0）与 PR / 提交 两个子页（1）。
                                                // 用的是与其它子页同一套层级切换器 —— 前进从右侧盖上来、返回整页向右滑走、
                                                // 预测性返回跟手；系统返回与左上角箭头都回到列表，而不是退出仓库页。
                                                // 设置与 PR 行为流程（695）不在这一层：它们盖成全屏页（见 RepoRoute）。
                                                val morePages: @Composable () -> Unit = {
                                                    PageSwitcher(
                                                        state = moreRoute,
                                                        onBack = ::leaveMore,
                                                        modifier = Modifier.fillMaxSize(),
                                                        label = "repo-more",
                                                        saveableKey = { it.page?.name ?: "list" },
                                                        // 返回缓存：子页的上一页就是「更多」列表
                                                        backCache = { if (it is MoreRoute.Child) listOf(MoreRoute.List) else emptyList() },
                                                    ) { child ->
                                                        when (val childPage = child.page) {
                                                            null -> RepositoryMoreContent(
                                                                canPush = repoCanPush,
                                                                onOpenPage = {
                                                                    openRepoPage(it)
                                                                    Logger.ui("打开「${it.logLabel}」", "Compose")
                                                                },
                                                                onOpenBranchSync = {
                                                                    showBranchSync = true
                                                                    Logger.ui("打开「分支同步」", "Compose")
                                                                },
                                                                onOpenPrFlow = {
                                                                    prFlowFeedback = null
                                                                    showPrFlow = true
                                                                    Logger.ui("打开「PR 行为流程」", "Compose")
                                                                },
                                                                onOpenSettings = {
                                                                    showRepoSettings = true
                                                                    Logger.ui("打开「仓库设置」", "Compose")
                                                                },
                                                                contentPadding = tabPadding,
                                                            )
                                                            RepoPage.PullRequests -> PullListContent(session, owner, repo, branch, refreshTick, onItemClick = { pullPage = it.number }, contentPadding = tabPadding)
                                                            RepoPage.Commits -> CommitListContent(session, owner, repo, branch, refreshTick, onItemClick = { commitPage = it.sha }, contentPadding = tabPadding)
                                                            else -> error("「更多」里没有这一页：$childPage")
                                                        }
                                                    }
                                                }
                                                when (p) {
                                                    // 「代码」已经不是 Tab（679）：它只可能来自旧存档的退场格，按概览画
                                                    RepoPage.Overview, RepoPage.Code -> overview()
                                                    RepoPage.Issues -> IssueListContent(
                                                        session, owner, repo, refreshTick,
                                                        filter = issueFilter,
                                                        onItemClick = { issuePage = it.number },
                                                        contentPadding = tabPadding,
                                                        onAuthors = { issueAuthors = it },
                                                    )
                                                    // Actions：历史（全部运行）/ 工作流 两段，控件是浮层卡分段
                                                    RepoPage.Workflows -> WorkflowTabContent(
                                                        sessionJson = session,
                                                        owner = owner,
                                                        repo = repo,
                                                        branch = branch,
                                                        refreshTick = refreshTick,
                                                        history = workflowHistorySegment,
                                                        onSelectHistory = { workflowHistorySegment = it },
                                                        onOpenRun = { runDetailPage = it },
                                                        onOpenWorkflow = { runsWorkflow = it; workflowRunsPage = it.id to it.name },
                                                        onLongPressWorkflow = { workflowAction = it },
                                                        contentPadding = tabPadding,
                                                        pageTopOffset = tabTopOffset,
                                                    )
                                                    RepoPage.Releases -> ReleaseListContent(
                                                        sessionJson = session, owner = owner, repo = repo, refreshTick = refreshTick,
                                                        view = releaseView,
                                                        onOpenDetail = { releaseDetail = it },
                                                        onOpenCommit = { commitPage = it },
                                                        onCanPush = { releaseCanPush = it },
                                                        onCount = { releaseCount = it },
                                                        contentPadding = tabPadding,
                                                    )
                                                    // PR / 提交 / 设置 也不是 Tab（694 / 695）：tabPageOf 会把它们归到「更多」，
                                                    // 与 More 并列只是为了让 when 穷尽。
                                                    RepoPage.More, RepoPage.PullRequests, RepoPage.Commits, RepoPage.Settings -> morePages()
                                                }
                                            }
                                        }

                                    }
                                }
                            }
                        }

                    }
                }
            }
        }
    }

    // ── Git 侧栏宿主上报（§6.2.1 ⑦）：页面 → 根层 ────────────────────────────────
    //
    // 侧栏挂在根层：这里把「我是哪一页、现在什么状态、这些出口往哪走」报给宿主对象，
    // 根层的 `GitRailContribution` 按它算声明。文件页（`RepoRoute.File`）自己报 ——
    // 它有 `filePath` 与自己的编辑 / diff 状态，这一层不重复报。
    val gitRailHost = LocalGitRailHost.current
    // 加深历史的长任务运行器：动作段「推送」的二级展开里那枚出口（与 clone 同一套进度弹窗）
    val deepen = rememberLocalDeepenRunner(
        repo = repo,
        repoDir = localRepoDir(context, owner, repo),
        token = sessionToken,
        onDone = { refreshTick++ },
    )
    // 身份**必须含仓库**（`owner/repo`）：否则 A 仓库的代码页与 B 仓库的代码页 token 相同 ——
    // 根层不会收起、组件页带着 A 的选中态留在 B 上；换页过渡期旧页的 `onDispose` 还会把新页
    // 刚报上来的上下文清成 null（侧栏整体消失）。
    val railToken = "$owner/$repo|" + if (route is RepoRoute.Tab) {
        "tab:${page.name}" + (moreChild?.let { "/${it.name}" } ?: "")
    } else {
        route.saveableKey()
    }
    val railPresence = route.gitRailPresence()
    // 「这一页是不是可见」：宿主一层读切换器下发的值（拿不到时它默认为 true）
    val railActive = LocalPageActive.current
    // 强制刷新（bypass cache）：清除分支缓存 + README 缓存，再触发重载。
    // 原先是顶部栏的刷新按钮；按钮砍掉后由侧边导轨的动作段「刷新」触发（`GitRailPage.onForceRefresh`）。
    val forceRefresh: () -> Unit = {
        scope.launch {
            val cacheManager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
            cacheManager.delete("$owner/$repo")                 // 分支缓存
            cacheManager.delete("$owner/$repo@${branch ?: ""}") // README 缓存
        }
        refreshTick++
    }
    // 深链接只武装一次（566）：`initial.openGitPanel` 是常驻的 initial，页面离开组合再回来（切 Tab /
    // 进程内重建）时宿主那边的武装状态会被 `clear` 复位，页面再报一次就把「工作区」组件页又弹开 ——
    // 用户并没有第二次按「进入」。所以第一次「在场」上报带 true，之后恒 false。
    // `rememberSaveable`：同一页重建时它还活着（不重复武装）；新的一次「进入」是新的一页，从 true 开始。
    var deepLinkPending by rememberSaveable { mutableStateOf(initial?.openGitPanel == true) }
    val railPage = if (railPresence == GitRailPresence.Present) {
        GitRailPage(
            pageToken = railToken,
            owner = owner,
            repo = repo,
            host = sessionHost,
            token = sessionToken,
            login = sessionLogin,
            mode = mode,
            // 关系态只用于「写动作给不给提示」：参数没有默认值，漏传编不过
            relation = gitBallRelation,
            active = railActive,
            openGitPanel = deepLinkPending,
            refreshTick = refreshTick,
            viewerRelation = relation,
            repoInfo = repoInfo,
            upstream = upstreamRel,
            defaultBranch = branch ?: branches.firstOrNull()?.name ?: "main",
            otherBranch = branches.firstOrNull { it.name != branch }?.name,
            onRefresh = { refreshTick++ },
            // 导轨动作段的两枚页面级动作：分支切换（开既有的分支切换弹层）与强制刷新
            onOpenBranchSwitch = { showBranchDialog = true },
            onForceRefresh = forceRefresh,
            onPickMode = { showCommitMode = true },
            onOpenBranchManage = { showBranchManage = true },
            onOpenCompare = { b, h -> comparePair = b to h },
            onOpenLocalSync = { showLocalSync = true },
            // 「提交」只是入口：后果弹窗 → StageCommitScreen（不直发）
            onCommit = { outletFlow.pending = GitOutlet.Commit },
            onOpenForkDecision = { showForkDecision = true },
            onOpenUpstreamSetup = { showUpstreamSetup = true },
            onOpenRepo = onOpenRepo,
            // 无写权限时的补全出口：打开既有的复刻弹窗（它自己会做重名校验与改名）
            onForkToMyAccount = { onForkClick() },
            // 只读的 diff 入口：改动清单的一行 / 提交图的一行
            onOpenDiff = { path -> diffTarget = RepoRoute.LocalDiff(path = path) },
            onOpenCommitDiff = { sha -> diffTarget = RepoRoute.LocalDiff(sha = sha) },
            // 合并（阶段 5）：侧栏只给三枚出口，动作全在宿主
            onMerge = { mergePreselect = null; showMerge = true },
            onResumeMerge = { showMergeConflict = true },
            onAbortMerge = {
                scope.launch {
                    runMergeAbort(
                        context = context,
                        flow = mergeFlow,
                        repoDir = localRepoDir(context, owner, repo),
                        repoName = repo,
                        onFeedback = { text, _ -> toast(text) },
                        onChanged = { refreshTick++ },
                    )
                }
            },
            onUndo = { outletFlow.pending = GitOutlet.Undo },
            // 自持仓库没有「上游」这件事：传 null 整枚不画（1.1.5 起自动探测）
            onUpstream = if (upstreamRel?.showsEntry == false) {
                null
            } else {
                ({ outletFlow.pending = GitOutlet.Upstream })
            },
            onDeepen = deepen::start,
        )
    } else {
        null
    }
    // 「这一页上一次上报的身份」：Absent 路由上要**按身份**退场 —— 不比身份的话，换页过渡期旧页
    // 再重组一次会把新页刚报上来的上下文清成 null（侧栏整体消失）。
    val lastReported = remember { RailTokenHolder() }
    // 每次重组都把**最新**的上下文报给宿主（回调闭包必须是最新的）；宿主按摘要判断要不要写 state，
    // 上下文没变时根层不会因此重组。
    SideEffect {
        val host = gitRailHost ?: return@SideEffect
        when (railPresence) {
            GitRailPresence.Present -> railPage?.let {
                lastReported.value = it.pageToken
                host.report(it)
            }
            // 决策 / 登录类路由：这一层自己不再报任何东西，按上次上报的身份退场
            GitRailPresence.Absent -> host.absent(lastReported.value)
            GitRailPresence.Delegated -> Unit
        }
    }
    // 宿主只在「在场」时才武装（本地仓库模式 + 页面活跃）：第一次在场上报之后就不许再武装。
    SideEffect {
        if (deepLinkPending && railPresence == GitRailPresence.Present && railActive &&
            mode == CommitMode.LOCAL_REPO
        ) {
            deepLinkPending = false
        }
    }
    // 路由变化：只收声明（不复位深链接武装、不清提示、不取消在途流程）
    DisposableEffect(gitRailHost, railToken) {
        onDispose { gitRailHost?.release(railToken) }
    }
    // 页面离开组合：连深链接武装状态 / 提示 / 在途的推送流程一起清
    val leavingToken = rememberUpdatedState(railToken)
    DisposableEffect(gitRailHost) {
        onDispose { gitRailHost?.clear(lastReported.value ?: leavingToken.value) }
    }
    // 加深的进度弹窗：与 clone 同一只（同一套进度与终态），标题是「加深历史」
    LocalDeepenDialog(runner = deepen, repoFullName = "$owner/$repo")

    // Watch 控制面板（点击「关注」）——四档 + Watch settings，与网页版下拉一一对应
    if (showWatchPanel) {
        WatchPanelSheet(
            current = relation?.subscription ?: WatchLevel.PARTICIPATING,
            watchersCount = relation?.watchersCount ?: repoInfo?.watchers,
            hasWebSession = GithubWebSession.has(context, sessionHost),
            threadTypes = relation?.threadTypes.orEmpty(),
            onLoadThreadTypes = { RepoActions.loadWatchThreadTypes(context, sessionHost, owner, repo) },
            onSelect = { level, threads -> applyWatch(level, threads) },
            onOpenSettings = {
                showWatchPanel = false
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(RepoActions.watchSettingsUrl(sessionHost))))
                }
            },
            onLoginWeb = {
                showWatchPanel = false
                showWebLogin = true
            },
            onDismiss = { showWatchPanel = false },
        )
    }

    // 四个写出口的「后果弹窗」（§3.6）。与合并冲突弹窗同一个位置、同一个理由：
    // 它是在工作区档里点出来的，而那一档随时可能因为换页而不在组合里 ——
    // 弹窗挂在外层，就不会在「刚点完、页面正在切」的那一帧消失。
    //
    // 弹窗只负责**说清后果**：确认之后交给 openOutletDestination 送去决策页，
    // 真正的动作（message / sha / token / 预检）都在那边（§3.6 ③）。
    outletFlow.pending?.let { outlet ->
        GitOutletDialog(
            outlet = outlet,
            onConfirm = {
                openOutletDestination(outlet)
                outletFlow.settle()
            },
            onDismiss = { outletFlow.settle() },
            upstream = upstreamRel,
        )
    }

    // 合并冲突弹窗（D-h：合并一返回冲突就出现）。
    // 渲染在**外层**而不是面板里：合并是从全屏的决策页发起的，那一屏在的时候面板并没有被组合 ——
    // 放在面板里的话，弹窗会在最需要它的那一刻不出现。
    mergeFlow.conflict?.let { notice ->
        MergeConflictDialog(
            notice = notice,
            onOpenDetail = {
                mergeFlow.conflict = null
                showMerge = false
                showMergeConflict = true
            },
            onLater = { mergeFlow.conflict = null },
        )
    }

    // 复刻对话框（他人仓库才进这里；自己的仓库走的是「复刻列表」）
    if (showForkDialog) {
        ForkSheet(
            sourceOwner = owner,
            repoName = repo,
            login = sessionLogin,
            // 分支数直接用已经加载好的分支列表，不再为弹窗多发一个请求
            branchCount = branches.size.takeIf { it > 0 },
            defaultBranch = branch ?: repoInfo?.defaultBranch ?: "main",
            onLoadTargets = { RepoActions.forkTargets(sessionHost, sessionToken, sessionLogin) },
            onCheckExists = { target, name -> RepoActions.repoExists(sessionHost, sessionToken, target, name) },
            onCreate = { organization, name, defaultBranchOnly ->
                RepoActions.createFork(
                    context = context,
                    host = sessionHost,
                    token = sessionToken,
                    owner = owner,
                    repo = repo,
                    organization = organization,
                    name = name,
                    defaultBranchOnly = defaultBranchOnly,
                )
            },
            onCreated = { full ->
                showForkDialog = false
                if (full.isBlank()) {
                    toast(context.getString(R.string.state_fork_submitted))
                } else {
                    toast(context.getString(R.string.state_forked_to, full))
                    val (newOwner, newRepo) = full.split("/", limit = 2).let { it.first() to it.getOrElse(1) { repo } }
                    onOpenRepo(newOwner, newRepo)
                }
            },
            onDismiss = { showForkDialog = false },
        )
    }

    // 分支切换弹窗（侧边导轨的动作段「分支切换」触发）
    if (showBranchDialog) {        BranchSwitchDialog(
            branches = branches,
            current = branch,
            cached = branchCached,
            loading = !branchesLoaded,
            onDismiss = { showBranchDialog = false },
            onSelect = { name ->
                branch = name
                showBranchDialog = false
                Logger.ui("切换分支为 $name", "Compose")
            },
        )
    }

    // 提交模式选择（代码页 Git 悬浮球里直接切换，无需再进「设置」）
    if (showCommitMode) {
        CommitModePickerDialog(
            onDismiss = { showCommitMode = false },
            onConfirm = { picked ->
                saveCommitMode(context, picked)
                mode = picked
                showCommitMode = false
                Logger.ui("提交模式改为 ${picked.logLabel}", "Compose")
            },
        )
    }
}

/**
 * 「更多」页里的层级（694）：列表本身是 0，PR / 提交是它的子页（1）。
 *
 * 放在 [TabSwitcher] 里面再套一层 [PageSwitcher]：子页因此拿到与其它子页同一套行为 ——
 * 前进从右侧盖上来、返回整页向右滑走、预测性返回跟手，且返回落在「更多」而不是退出仓库页。
 *
 * 设置与 PR 行为流程（695）不在这一层：它们是全屏页，走 [RepoRoute]。
 */
private sealed interface MoreRoute : PageLevel {
    /** 当前是哪一页；列表本身为 null。 */
    val page: RepoPage?

    data object List : MoreRoute {
        override val depth: Int get() = 0
        override val page: RepoPage? get() = null
    }

    data class Child(override val page: RepoPage) : MoreRoute {
        override val depth: Int get() = 1
    }
}

/**
 * 仓库页路由（唯一页面状态的真源）。
 *
 * 原来是 15 个「`if (状态 != null) { 页面(); return }`」依次判断：谁先满足谁显示，
 * 状态一变整棵树直接换掉、**没有任何过渡**。现在压成一条 `when` 得到唯一路由，
 * 交给 [PageSwitcher] 按 [depth] 做位移动画（进子页从右滑入、返回向右滑出）。
 *
 * 层级决定方向：
 * - `0` Tab 骨架；`1` 从任一 Tab 直接打开的详情（Issue / PR / 提交 / 文件 / 列表…）；
 * - `2` 由 1 再深入一层（发布详情 → 发布编辑、运行历史 → Run 详情/手动触发）；
 * - `3` 最深一层（Run 详情 → Job 详情）。
 *
 * 路由**携带页面数据**：退场动画期间旧状态可能已被清空（例如 `releaseDetail = null`），
 * 由 `AnimatedContent` 把旧路由原样交回，页面才不会在退场途中变成空白或换了内容。
 */
private sealed interface RepoRoute : PageLevel {

    /** Tab 骨架（基础内容）。**刻意不带「当前页」**：切 Tab 是内容区自己的维度（见 `repo-tab` 那层 [TabSwitcher]），不是换页。 */
    data object Tab : RepoRoute {
        override val depth: Int get() = 0
    }

    // ── 第 1 层：Tab 直接打开的全屏页 ──
    data object BranchSync : RepoRoute {
        override val depth: Int get() = 1
    }

    data object BranchManage : RepoRoute {
        override val depth: Int get() = 1
    }

    /** 仓库设置页（695）：默认分支 / 分支管理 / 危险区。「更多」列表的「设置」直接进这里。 */
    data object RepoSettings : RepoRoute {
        override val depth: Int get() = 1
    }

    /** PR 行为流程（695）：功能面板。「更多」列表里那一行进这里。 */
    data object PrFlow : RepoRoute {
        override val depth: Int get() = 1
    }

    /** PR 行为流程里的功能「新建分支 + 开 PR」（695）：三步向导，从功能面板再进一层。 */
    data object PrFlowWizard : RepoRoute {
        override val depth: Int get() = 2
    }

    /** PR 行为流程里的一个独立功能（697）：草稿箱 / 新建分支 / 提交到已有分支 / 分支对比 / 为已有分支开 PR / PR 列表。 */
    data class PrFlowPage(val target: PrFlowFunction) : RepoRoute {
        override val depth: Int get() = 2
    }

    data object LocalSync : RepoRoute {
        override val depth: Int get() = 1
    }

    /**
     * 分叉决策页（动作段「拉取 / 推送」的 `nff` 出路）：与「设置 → 本地仓库」那条路同一个页面，
     * 仓库页宿主经这条路由打开它（§7.8 第 3 条）。
     */
    data object ForkDecision : RepoRoute {
        override val depth: Int get() = 1
    }

    /** 上游引导页（当前分支没有上游时推送先进这里）：与「设置 → 本地仓库」那条路同一个页面。 */
    data object UpstreamSetup : RepoRoute {
        override val depth: Int get() = 1
    }

    /**
     * GitHub 网页会话登录页。
     *
     * 只有「自定义通知」需要它 —— 这类能力只有网页端有，而网页端只认浏览器 Cookie
     * （OAuth token 会被 302 到登录页）。其余能力一律走官方 API，不打扰用户。
     */
    data object WebLogin : RepoRoute {
        override val depth: Int get() = 1
    }

    /** 私有仓库打不开时的「用访问令牌打开」（P0-5）。 */
    data object PatInput : RepoRoute {
        override val depth: Int get() = 1
    }

    data class BranchCompare(val pair: Pair<String, String>) : RepoRoute {
        override val depth: Int get() = 1
    }

    /**
     * 本地 diff 页（`diff_worktree` / `diff_commit`）。
     *
     * 两个字段互斥：`path` 从工作区档的改动清单进来（看那个文件相对 HEAD 改了什么），
     * `sha` 从提交图的一条提交进来（看这次提交改了什么）。同一个页面、同一份渲染 ——
     * 引擎那两条接口的输出结构本来就是同一套（`{patch, files, truncated}`）。
     */
    data class LocalDiff(val path: String? = null, val sha: String? = null) : RepoRoute {
        override val depth: Int get() = 1
    }

    /**
     * 合并决策页（本地合并：选分支 → 看事实 → 合并）。
     *
     * 与提交 / 撤销 / 分支切换同一条口径：**有后果的动作走决策页**，面板只给出口。
     */
    data object Merge : RepoRoute {
        override val depth: Int get() = 1
    }

    /**
     * 冲突详情对比页（逐文件解决 → 提交合并 / 放弃合并）。
     *
     * 第 2 层而不是第 1 层：它要么从合并决策页深入（刚合出冲突），要么从面板的
     * 「继续」进来 —— 两种都是「在合并这件事里面」，返回时该回到进来之前那一屏。
     */
    data object MergeConflict : RepoRoute {
        override val depth: Int get() = 2
    }

    // ── 四个写出口的五个目的地（`git-mode-design.md` §3.6） ──
    //
    // 全是第 2 层：它们都从工作区档的一枚胶囊进来（面板 = 第 1 层的那一档），
    // 返回时该落回面板，而不是把整个仓库页也退掉。身份页压在最上面（见路由顺序）。

    /** 提交（`CommitMode.LOCAL_REPO`）：整个工作区一起提交。 */
    data object OutletCommit : RepoRoute {
        override val depth: Int get() = 2
    }

    /** 第一次提交前的身份页。信息本身由宿主的 `outletIdentityMessage` 带着。 */
    data object OutletIdentity : RepoRoute {
        override val depth: Int get() = 2
    }

    /** 撤销最近一次提交（未推送 amend / soft / hard · 已推送 revert）。 */
    data object OutletUndo : RepoRoute {
        override val depth: Int get() = 2
    }

    /** 上游设置（首次 push）。 */
    data object OutletUpstream : RepoRoute {
        override val depth: Int get() = 2
    }

    /** 回退 Git 化（保留 `.git` / 移除 `.git` / 删除整个仓库）。 */
    /**
     * 「删除整个仓库」的收尾页（回退的选项 ②）。
     *
     * 带上 `unpushed`：这一页存在的理由就是先把「会丢哪几条提交」摊开（与设置那条路同形）。
     * 远端统计（`stats`）不在路由里 —— 它要一次额外的网络请求，代码页这边先不取。
     */
    data class OutletDeleteWarn(val unpushed: List<UnpushedCommit>) : RepoRoute {
        override val depth: Int get() = 2
    }

    data class ReleaseDetail(val release: ReleaseItem) : RepoRoute {
        override val depth: Int get() = 1
    }

    data class People(val type: String) : RepoRoute {
        override val depth: Int get() = 1
    }

    /** 贡献者完整列表（从概览卡底部的「查看全部」进入）。 */
    data object Contributors : RepoRoute {
        override val depth: Int get() = 1
    }

    /**
     * 文件列表页（679 起独立成页）：路径条 + 目录 / 文件行，没有顶栏。
     *
     * 目录层级不在路由里 —— 它是页面级的 `codePath`（同页换目录不换路由）。
     */
    data object Code : RepoRoute {
        override val depth: Int get() = 1
    }

    data class File(val page: Pair<String, String?>) : RepoRoute {
        override val depth: Int get() = 1
    }

    data class Issue(val number: Long) : RepoRoute {
        override val depth: Int get() = 1
    }

    data class Pull(val number: Long) : RepoRoute {
        override val depth: Int get() = 1
    }

    data class Commit(val sha: String) : RepoRoute {
        override val depth: Int get() = 1
    }

    data class WorkflowRuns(val pair: Pair<Long, String>) : RepoRoute {
        override val depth: Int get() = 1
    }

    // ── 第 2 层：由上一层再深入 ──
    data class ReleaseEdit(val target: ReleaseItem?) : RepoRoute {
        override val depth: Int get() = 2
    }

    data class Dispatch(val workflow: WorkflowItem) : RepoRoute {
        override val depth: Int get() = 2
    }

    data class RunDetail(val id: Long) : RepoRoute {
        override val depth: Int get() = 2
    }

    // ── 第 3 层：Run 详情 → Job 详情 ──
    data class JobDetail(val id: Long, val step: Long? = null) : RepoRoute {
        override val depth: Int get() = 3
    }
}

/**
 * 仓库页路由 → `SaveableStateHolder` 的 key。
 *
 * **不能**直接用 `RepoRoute.toString()`：`ReleaseDetail` / `Dispatch` 这类路由携带整段数据
 * （发布正文可到几十 KB），把它当 key 既会撑大保存状态，也会让每次重组都拼一遍长字符串。
 * 这里只取**身份字段**：同类页面的不同对象（issue #1 / #2、不同文件…）必须分开存，
 * 无载荷的路由用类名即可。key 是 Bundle 能存的 String。
 */
private fun RepoRoute.saveableKey(): String = when (this) {
    is RepoRoute.BranchCompare -> "BranchCompare:${pair.first}:${pair.second}"
    is RepoRoute.LocalDiff -> "LocalDiff:${path.orEmpty()}:${sha.orEmpty()}"
    is RepoRoute.ReleaseDetail -> "ReleaseDetail:${release.id}"
    is RepoRoute.ReleaseEdit -> "ReleaseEdit:${target?.id ?: "new"}"
    is RepoRoute.People -> "People:$type"
    is RepoRoute.File -> "File:${page.first}"
    is RepoRoute.Issue -> "Issue:$number"
    is RepoRoute.Pull -> "Pull:$number"
    is RepoRoute.Commit -> "Commit:$sha"
    is RepoRoute.WorkflowRuns -> "WorkflowRuns:${pair.first}"
    is RepoRoute.Dispatch -> "Dispatch:${workflow.id}"
    is RepoRoute.RunDetail -> "RunDetail:$id"
    is RepoRoute.JobDetail -> "JobDetail:$id:${step ?: -1}"
    is RepoRoute.OutletDeleteWarn -> "OutletDeleteWarn:${unpushed.hashCode()}"
    is RepoRoute.PrFlowPage -> "PrFlowPage:${target.name}"
    // 无载荷的 data object（Tab / BranchSync / Merge / OutletCommit…）：类名即身份
    else -> javaClass.simpleName
}


/** README 链接路由（blob 直接打开文件 + 行号高亮；tree 进文件列表页；issue/pull/commit 映射到列表页） */
private fun handleLink(
    dest: Destination,
    context: Context,
    onOpenRepo: (String, String) -> Unit,
    onOpenFile: (String, String?) -> Unit,
    onNavigate: (RepoPage) -> Unit,
    onOpenCode: () -> Unit,
) {
    when (dest.type) {
        "repo" -> dest.owner?.let { o -> dest.repo?.let { r -> onOpenRepo(o, r) } }
        // blob → 打开对应文件（带行号高亮）；无 path 则回退到文件列表页
        "blob" -> dest.path?.let { onOpenFile(it, dest.lines) } ?: onOpenCode()
        "tree" -> onOpenCode()
        "issue" -> onNavigate(RepoPage.Issues)
        "pull" -> onNavigate(RepoPage.PullRequests)
        "commit" -> onNavigate(RepoPage.Commits)
        "external" -> dest.url.takeIf { it.isNotBlank() }?.let { url ->
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }
        else -> { /* anchor/user/raw 待扩展 */ }
    }
}

// ── 顶部导航 ──

/**
 * 仓库页顶部：统一顶栏（[PageHeaderScaffold]）—— 返回小卡 + **只显示仓库名**的标题小卡。
 *
 * 495 的裁决在这里定稿：通栏白底顶栏砍掉，返回与仓库名各自成块、浮在页面上；
 * 持有者名在仓库身份卡里仍然可见，所以标题不再拼 `owner/repo`。
 * 分支切换与刷新是**页面级动作**，在侧边导轨的动作段（见 [GitRailContribution]）。
 *
 * 679 起顶栏只有返回与仓库名两枚卡：代码页的「新建」随文件列表一起拆出去，成了那一页的悬浮球。
 *
 * 2026-12-23 用户裁决：issue 页右上角加一枚筛选入口（[IssueFilterButton]），所以 [actions] 槽重新接上；
 * 同日裁决发布页的「新建发布」加号也挪进顶栏（[NewReleaseButton]）。调用点只在这两页往里放东西，
 * 其余 Tab 传空、仍是两枚卡。
 */
@Composable
private fun RepoScaffold(
    repo: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    PageHeaderScaffold(
        title = repo,
        onBack = onBack,
        backLabel = stringResource(R.string.action_back),
        actions = actions,
        content = content,
    )
}

/**
 * 分支切换弹窗。
 *
 * 三个此前缺失的能力：
 * 1. **可搜索** —— 分支动辄上百个，长列表靠滚不现实；
 * 2. **可滚动** —— 弹窗内固定最大高度，不吃满整屏；
 * 3. **状态可见** —— 当前分支打勾、受保护分支有标记、列表来自缓存时在标题里说明。
 */
@Composable
private fun BranchSwitchDialog(
    branches: List<BranchItem>,
    current: String?,
    cached: Boolean,
    /**
     * 分支列表**还在取**（不是「列表是空的」）。
     *
     * 这个参数是 1.1.2 加的：此前这一页拿 `branches.isEmpty()` 当加载判据，
     * 于是「真的没有分支的空仓库」会永远显示「分支列表加载中」——
     * 而两种状态该说的话完全不同（一个等待、一个如实说仓库里没有分支）。
     */
    loading: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val keyword = query.trim()
    val filtered = remember(branches, keyword) {
        if (keyword.isEmpty()) branches else branches.filter { it.name.contains(keyword, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.action_switch_branch), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        append(stringResource(R.string.label_branch_total, branches.size))
                        if (cached) append(stringResource(R.string.suffix_from_local_cache))
                    },
                    fontSize = 11.5.sp,
                    color = Primer.TextTertiary,
                )
            }
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Primer.Gray100)
                        .border(1.dp, Primer.Gray200, RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(BranchbaseIcons.Filled.Search, contentDescription = null, tint = Primer.TextTertiary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(7.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(stringResource(R.string.hint_search_branches), fontSize = 12.5.sp, color = Primer.TextTertiary)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 12.5.sp, color = Primer.TextPrimary),
                            cursorBrush = SolidColor(Primer.Blue500),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                // 列表区**等高**（≈6 行）：加载中 / 空 / 有内容都占同一个高度 ——
                // 一行「分支列表加载中…」变成 360dp 的列表，弹窗会当着用户的面长高。
                // 判据也不再是 `branches.isEmpty()`：那会把「真的没有分支」永远显示成「加载中」
                Box(Modifier.fillMaxWidth().height(BRANCH_LIST_HEIGHT)) {
                    when {
                        loadStateOf(loading, branches.size) == LoadState.Loading -> SkeletonRows(
                            rows = skeletonRowsFor(areaDp = BRANCH_LIST_HEIGHT_DP, rowDp = BRANCH_ROW_HEIGHT_DP),
                            rowHeight = BRANCH_ROW_HEIGHT,
                        )
                        // 读完了、但一个分支都没有（空仓库）—— 与「搜不到」分开说
                        branches.isEmpty() -> Text(
                            stringResource(R.string.state_no_branch_in_repo),
                            fontSize = 12.5.sp,
                            color = Primer.TextTertiary,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                        filtered.isEmpty() -> Text(
                            stringResource(R.string.state_no_branch_match, keyword),
                            fontSize = 12.5.sp,
                            color = Primer.TextTertiary,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                        else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) {
                            items(filtered, key = { it.name }) { b ->
                                BranchRow(
                                    item = b,
                                    selected = b.name == current,
                                    onClick = { onSelect(b.name) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close), color = Primer.Blue500) }
        },
    )
}

/** 弹窗里的一行分支：图标 + 名称 +（受保护标记）+ 当前分支勾选 */
@Composable
private fun BranchRow(item: BranchItem, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.CallSplit,
            contentDescription = null,
            tint = if (selected) Primer.Blue500 else Primer.IconSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            item.name,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) Primer.Blue500 else Primer.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (item.protected) {
            Text(
                stringResource(R.string.state_protected),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Primer.Gray150)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        if (selected) {
            Icon(BranchbaseIcons.Filled.Check, contentDescription = stringResource(R.string.label_current_branch_marker), tint = Primer.Blue500, modifier = Modifier.size(16.dp))
        }
    }
}

// 分支选择弹窗的列表区：固定高度（≈6 行），加载中 / 空 / 有内容都是它 —— 弹窗不随取数长高。
// 行高 40 = 13sp 名字 + 上下各 10dp 内边距（与 `BranchRow` 一致）。
private val BRANCH_LIST_HEIGHT = 240.dp
private const val BRANCH_LIST_HEIGHT_DP = 240
private val BRANCH_ROW_HEIGHT = 40.dp
private const val BRANCH_ROW_HEIGHT_DP = 40

// ── 底部导航（5 项） ──

// 文件列表不在这里（680）：它是独立页面，入口在概览页「星标 / 复刻 / 关注」下面那一整行。
private val bottomTabs = listOf(
    RepoPage.Overview to LucideIcons.House,
    RepoPage.Issues to BranchbaseIcons.Filled.ErrorOutline,
    RepoPage.Workflows to BranchbaseIcons.Filled.PlayArrow,
    RepoPage.Releases to BranchbaseIcons.Filled.Sell,
    RepoPage.More to CustomIcons.Parcel,
)

/** 「更多」页里的去处（只有这两个是这一格的子页；设置与 PR 行为流程是全屏页、分支同步是动作，都不在这里）。 */
private val moreSubPages = setOf(RepoPage.PullRequests, RepoPage.Commits)

/**
 * 仓库页底栏的单格上限：引擎的手机档是 72dp（5 格整条栏 366dp），这里收到 56dp（286dp）。
 * 只动仓库页这一条，主界面与个人页不传这个值。
 */
private val RepoBarCellWidth = 56.dp

/**
 * 仓库页的底部导航：5 个 Tab（691 起；第五格「更多」此前是 ⋮ 手柄弹出的面板）。
 *
 * 两种材质共用同一份槽位，只在最后一步分叉：
 * - `glass = true`（设置 → 外观开了「悬浮玻璃导航栏」）：[GlassBar] —— 液态玻璃 + 折射滑块；
 * - `glass = false`（默认）：[FloatingBar] —— 实心悬浮胶囊 + 凸起滑块包裹选中项。
 *
 * 栏宽 / 格宽 / 图标尺寸由布局判定引擎给，单格上限由 [RepoBarCellWidth] 收窄（692）。
 *
 * PR / 提交 / 设置 是「更多」这一格里的子页（694）：进了子页，第五格自然还选着；
 * 底栏不参与它们的返回（那由「更多」页里那层切换器管）。
 */
@Composable
private fun RepoBar(
    selected: RepoPage,
    onSelect: (RepoPage) -> Unit,
    glass: Boolean,
) {
    val items = bottomTabs.map { (p, icon) ->
        GlassBarItem(
            icon = icon,
            labelRes = p.labelRes,
            selected = p == selected,
            onClick = { onSelect(p) },
        )
    }

    if (glass) {
        GlassBar(items = items, maxCellWidth = RepoBarCellWidth)
    } else {
        FloatingBar(items = items, maxCellWidth = RepoBarCellWidth)
    }
}

/**
 * 「这个仓库正在用独立凭据」横幅。
 *
 * 为什么必须有：回退到仓库凭据后，这个仓库里的**提交 / 开 PR / 合并**都是以那条令牌的身份执行的，
 * 而导航栏上的账号仍是当前账号 —— 不提示就是**静默换身份**。右侧给一条「改用账号」的退路。
 */
@Composable
private fun RepoCredentialBanner(login: String?, onUseAccount: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Primer.WarningSurface)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.label_repo_uses_own_credentials) + (login?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.suffix_at_login, it) } ?: "") +
                stringResource(R.string.suffix_own_credentials_note),
            fontSize = 11.5.sp,
            color = Primer.WarningText,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.action_use_account_instead),
            fontSize = 11.5.sp,
            color = Primer.Blue500,
            modifier = Modifier
                .padding(start = 10.dp)
                .clickable { onUseAccount() },
        )
    }
}

/**
 * Git 侧栏在一条路由上是**在场**、**不在场**还是**由子页自己报**。
 *
 * `when` 穷尽（`RepoRoute` 是 sealed）⇒ 新增路由时编译器会强制在这里表态 ——
 * 与 `leavePage` 同一条规矩，漏表态的表现是「进了新页面侧栏还挂着上一页的状态」。
 */
private enum class GitRailPresence { Present, Absent, Delegated }

/** 记住「这一页上一次上报的身份」（非 state：只在 `SideEffect` / `onDispose` 里读写）。 */
private class RailTokenHolder {
    var value: String? = null
}

private fun RepoRoute.gitRailPresence(): GitRailPresence = when (this) {
    // 仓库页（概览 / 代码 / Issue / PR / 发布说明 / 分支对比…）：侧栏在场
    RepoRoute.Tab,
    RepoRoute.Code,
    is RepoRoute.BranchCompare,
    is RepoRoute.ReleaseDetail,
    is RepoRoute.ReleaseEdit,
    is RepoRoute.People,
    RepoRoute.Contributors,
    is RepoRoute.Issue,
    is RepoRoute.Pull,
    is RepoRoute.Commit,
    is RepoRoute.WorkflowRuns,
    is RepoRoute.Dispatch,
    is RepoRoute.RunDetail,
    is RepoRoute.JobDetail,
    -> GitRailPresence.Present

    // 文件页自己报（它有 filePath 与自己的编辑 / diff 状态）
    is RepoRoute.File -> GitRailPresence.Delegated

    // 决策 / 登录类全屏页：不是仓库页，侧栏不在场（页面切换时整体收起，§4.13）。
    // 分支同步 / 分支管理 / 本地分支同步 / 分叉决策 / 上游引导都属于这一类 —— 进全屏决策页时
    // 侧栏整体退场（否则动作段的「推送」在分叉决策页上仍可点，确认弹窗会压在决策页上）。
    RepoRoute.BranchSync,
    RepoRoute.BranchManage,
    RepoRoute.RepoSettings,
    RepoRoute.PrFlow,
    RepoRoute.PrFlowWizard,
    is RepoRoute.PrFlowPage,
    RepoRoute.LocalSync,
    RepoRoute.ForkDecision,
    RepoRoute.UpstreamSetup,
    RepoRoute.PatInput,
    RepoRoute.WebLogin,
    is RepoRoute.LocalDiff,
    RepoRoute.Merge,
    RepoRoute.MergeConflict,
    RepoRoute.OutletCommit,
    RepoRoute.OutletIdentity,
    RepoRoute.OutletUndo,
    RepoRoute.OutletUpstream,
    is RepoRoute.OutletDeleteWarn,
    -> GitRailPresence.Absent
}
