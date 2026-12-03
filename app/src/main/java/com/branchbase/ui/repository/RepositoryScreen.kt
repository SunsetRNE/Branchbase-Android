package com.branchbase.ui.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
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
import com.branchbase.ui.FloatCardShape
import com.branchbase.ui.FloatingCardButton
import com.branchbase.ui.LoadState
import com.branchbase.ui.adaptive.AdaptiveLayoutPolicy
import com.branchbase.ui.adaptive.LocalLayoutPlan
import com.branchbase.ui.auth.keyTokenCreateUrl
import com.branchbase.ui.decision.AuthorIdentityScreen
import com.branchbase.ui.decision.DeleteRepoWarningScreen
import com.branchbase.ui.decision.PatInputScreen
import com.branchbase.ui.decision.StageCommitScreen
import com.branchbase.ui.decision.StageFile
import com.branchbase.ui.decision.UndoCommitScreen
import com.branchbase.ui.decision.UnpushedCommit
import com.branchbase.ui.decision.UpstreamSetupScreen
import com.branchbase.ui.decision.parseGitStatus
import com.branchbase.ui.icons.BranchbaseIcons
import com.branchbase.ui.loadStateOf
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.GlassBar
import com.branchbase.ui.navigation.GlassBarItem
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.navigation.MoreBubbleHandle
import com.branchbase.ui.navigation.MoreBubbleItem
import com.branchbase.ui.navigation.NavigationShell
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.PageLevel
import com.branchbase.ui.navigation.PageSwitcher
import com.branchbase.ui.navigation.TabSwitcher
import com.branchbase.ui.profile.CommitMode
import com.branchbase.ui.profile.CommitModePickerDialog
import com.branchbase.ui.profile.SubPage
import com.branchbase.ui.profile.commitMode
import com.branchbase.ui.profile.saveCommitMode
import com.branchbase.ui.resolve
import com.branchbase.ui.settings.GlassNavigationRuntime
import com.branchbase.ui.settings.workflowDefaultHistory
import com.branchbase.ui.theme.CardShadowLevel
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.SkeletonRows
import com.branchbase.ui.theme.TintRole
import com.branchbase.ui.theme.iconTap
import com.branchbase.ui.theme.rememberPressFeedback
import com.branchbase.ui.theme.selectionColor
import com.branchbase.ui.theme.skeletonRowsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 仓库详情页容器：顶部返回 + 内容区（分页切换）+ 底部导航（5 项 + ⋮ 气泡）。
 *
 * 底部导航：
 * 底部 5 项（项目页/代码/issue/工作流/发布）+ ⋮ 气泡（拉取请求/提交/设置）。
 * README 链接与星标/复刻/关注按钮的回调在此统一路由。
 *
 * [labelRes] 是**显示**文案，跟随界面语言；[logLabel] 是**日志**专用的中文名。
 * 两者不能合并：日志按约定固定中文，界面语言一换，日志侧就对不上了（同 `ProfileTab`）。
 */
enum class RepoPage(@param:StringRes val labelRes: Int, val logLabel: String) {
    Overview(R.string.repo_page_overview, "项目页"),
    Code(R.string.repo_page_code, "代码"),
    Issues(R.string.repo_page_issues, "issue"),
    Workflows(R.string.repo_page_workflows, "工作流"),
    Releases(R.string.repo_page_releases, "发布"),
    PullRequests(R.string.repo_page_pull_requests, "拉取请求"),
    Commits(R.string.repo_page_commits, "提交"),
    Settings(R.string.repo_page_settings, "设置"),
}

/**
 * 仓库深链接目标：从通知等外部入口直达仓库的某个子页/详情页。
 * 仅用于初始化 `RepositoryScreen` 的状态（后续用户操作覆盖）。
 */
data class RepoDeepLink(
    val owner: String,
    val repo: String,
    val page: RepoPage? = null,       // 初始 tab（默认 Overview）
    val issueNumber: Long? = null,    // 直达 issue 详情
    val pullNumber: Long? = null,     // 直达 PR 详情
    val commitSha: String? = null,    // 直达提交详情
    val runId: Long? = null,          // 直达 Run 详情
    val path: String? = null,         // 直达文件查看页（代码搜索结果用）
    /**
     * 进页就把 Git 面板展开到**视图档**（工作台）。
     *
     * 唯一的出发点是「设置 → 本地仓库」那一行的进入入口：用户在那里看到的是一排本地副本，
     * 点进去要的是**工作台**（分支 / 改动 / 引用），不是仓库首页。
     * 它**隐式带上代码页**（见 [initialRepoPage]）—— 气泡只长在代码页上。
     */
    val openGitPanel: Boolean = false,
)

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
 * 深链接落在哪个 tab。
 *
 * `openGitPanel` 只在代码页有意义，所以**隐式带上代码页**：谁要是只传了它而漏了 `page`，
 * 表现就是「点了『进入』什么都没发生」—— 深链接的字段之间不该有这种暗坑。
 * 显式传了 `page` 的一律以显式为准（将来的入口可能要把面板和别的 tab 组合）。
 */
internal fun initialRepoPage(openGitPanel: Boolean, explicit: RepoPage?): RepoPage = when {
    explicit != null -> explicit
    openGitPanel -> RepoPage.Code
    else -> RepoPage.Overview
}

/**
 * 代码页按返回键该落到哪个目录（纯函数，便于单测）。
 *
 * - 在子目录里 → 上一层目录（`"core/src"` → `"core"`）；
 * - 已经在根目录 / 不在代码页 / 不在 Tab 骨架（全屏子页自会消费）→ `null`，**放手给宿主**。
 *
 * 「按返回跳层」这类问题只有真机连按才试得出来，回归时最难发现，所以按
 * `NAVIGATION-NOTES.md` 规则 2 钉成纯函数：**左上角返回箭头与系统返回键必须走同一个目标**。
 * 旧表现：在 `core/src` 按系统返回直接跳出整个仓库页（左上角箭头也一样），
 * 只能在面包屑上点那截 24dp 宽的蓝字才能回上一层 —— 用户报的「点进文件夹没有返回上一层」。
 */
internal fun codeFolderBackTarget(page: RepoPage, tabRoute: Boolean, path: String): String? = when {
    !tabRoute || page != RepoPage.Code -> null
    path.isBlank() -> null
    else -> parentPath(path)
}

@Composable
fun RepositoryScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    onBack: () -> Unit,
    onOpenRepo: (owner: String, repo: String) -> Unit,
    initial: RepoDeepLink? = null,
    /**
     * 跳个人页的设置子页（对比页 0 文件入口：提交模式 / 本地仓库）。
     *
     * 这两个入口本来就是设置里的两页；仓库页不在这里重写一份配置，宿主负责把
     * `showRepo` 收起、`showProfile` 打开并把目标子页交过去。
     */
    onOpenProfileSubPage: (SubPage) -> Unit = {},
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
    var page by rememberSaveable { mutableStateOf(initialRepoPage(initial?.openGitPanel == true, initial?.page)) }
    var peoplePage by rememberSaveable { mutableStateOf<String?>(null) } // "star"/"fork"/"watch"
    // 贡献者完整列表（概览卡只列前 8 位）：独立全屏页，行是浮层卡
    var contributorsPage by rememberSaveable { mutableStateOf(false) }
    // (文件路径, 高亮行号)；代码搜索结果会带 path 直达文件页
    var filePage by rememberSaveable { mutableStateOf<Pair<String, String?>?>(initial?.path?.let { it to null }) }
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
    var bubbleExpanded by remember { mutableStateOf(false) }
    // 悬浮玻璃导航栏（设置 → 外观）：与主界面**同一个开关、同一份运行时状态**，
    // 开关一动这里立刻跟着换栏，不需要退出重进。
    val glassNavigation by GlassNavigationRuntime.enabled.collectAsState()
    // 分支切换弹窗（原先是一条占满整行的分支横条，现收进顶部栏胶囊）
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

    // 代码页当前所在的目录（面包屑 / 「上一层」/ 返回键）。
    // **必须住在页面级**，两个理由：
    // ① 打开文件会切到全屏文件页，PageSwitcher 的 Tab 那一支离开组合 —— 目录状态留在
    //    `RepositoryCodeContent` 里面的话，从文件页返回时目录就丢了（悄悄回到仓库根目录）；
    // ② 返回键要按层级分派（`NAVIGATION-NOTES.md` 规则 2）：系统返回键与左上角返回箭头
    //    必须走同一个目标，而**宿主**是唯一同时看得见两者的地方。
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
    // 面板那一族源码里不出现任何 git 写方法（`GitWorkbenchWiringTest` 执法）：面板画胶囊，
    // **宿主**负责「先说清后果、再送进决策页」。弹窗住在这边是有理由的 —— 提交页要的
    // message、撤销页要的 sha / 已推送与否、上游页要的 token，全都在页面上；在弹窗里把它们
    // 收齐等于把决策页重写一遍（§3.6 ③）。
    //
    // 面板档位（§8 阶段 2 剩余 ③）**上提到这里**：面板长在 PageSwitcher 的 Tab 分支里，
    // 进决策页时那一支离开组合，`remember` 在面板内部的话档位就丢了 —— 用户从「提交…」回来，
    // 面板又躺平成收起的球。放在页面级能穿过这些决策页（文件页早就是这么做的）
    var gitPanelStage by remember { mutableStateOf(initialGitPanelStage(initial?.openGitPanel == true)) }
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
                    Toast.makeText(
                        context,
                        context.getString(R.string.error_nothing_to_commit),
                        Toast.LENGTH_SHORT,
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
    // 只读账号全程看不到球，写账号在 info 回来那一帧才出现。判定见 showGitBubble。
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
                if (acting.path.isNotBlank()) filePage = acting.path to null
            },
            onOpenBrowser = {
                workflowAction = null
                acting.htmlUrl.takeIf { it.isNotBlank() }?.let { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }
            },
        )
    }

    // ── 唯一路由 ──
    // 条件顺序与原先的「提前 return」完全一致（前者优先），语义等价。
    // 路由**把页面数据也带上**（而不是让页面现读状态变量）：退场动画期间状态可能已被清空，
    // AnimatedContent 会把旧路由原样交回，页面才不会在退场途中变成空白或换内容。
    val route: RepoRoute = when {
        showPatInput -> RepoRoute.PatInput
        showReleaseEdit -> RepoRoute.ReleaseEdit(releaseEditTarget)
        releaseDetail != null -> RepoRoute.ReleaseDetail(releaseDetail!!)
        showWebLogin -> RepoRoute.WebLogin
        showBranchSync -> RepoRoute.BranchSync
        showBranchManage -> RepoRoute.BranchManage
        comparePair != null -> RepoRoute.BranchCompare(comparePair!!)
        diffTarget != null -> diffTarget!!
        showMergeConflict -> RepoRoute.MergeConflict
        showMerge -> RepoRoute.Merge
        showLocalSync -> RepoRoute.LocalSync
        // 四个写出口的目的地（§3.6）：身份页压在最上面 —— 它只在「提交」那条路上出现，
        // 回退（返回键）时落回提交页，用户写好的信息还在 `outletIdentityMessage` 里
        outletIdentityMessage != null -> RepoRoute.OutletIdentity
        outletDeleteUnpushed != null -> RepoRoute.OutletDeleteWarn(outletDeleteUnpushed!!)
        showOutletCommit -> RepoRoute.OutletCommit
        showOutletUndo -> RepoRoute.OutletUndo
        showOutletUpstream -> RepoRoute.OutletUpstream
        peoplePage != null -> RepoRoute.People(peoplePage!!)
        contributorsPage -> RepoRoute.Contributors
        filePage != null -> RepoRoute.File(filePage!!)
        issuePage != null -> RepoRoute.Issue(issuePage!!)
        pullPage != null -> RepoRoute.Pull(pullPage!!)
        commitPage != null -> RepoRoute.Commit(commitPage!!)
        jobDetailPage != null -> RepoRoute.JobDetail(jobDetailPage!!, jobDetailStep)
        runDetailPage != null -> RepoRoute.RunDetail(runDetailPage!!)
        dispatchTarget != null -> RepoRoute.Dispatch(dispatchTarget!!)
        workflowRunsPage != null -> RepoRoute.WorkflowRuns(workflowRunsPage!!)
        else -> RepoRoute.Tab
    }

    // 代码页在子目录里时，返回键先「上一层目录」（`codeFolderBackTarget` 是纯函数 + 单测）。
    // 注册在气泡之后：气泡铺着全屏遮罩时先收气泡，收完再退目录 —— 这是返回键的层级顺序
    //（面板档位 → 气泡 → 上一层目录 → 宿主），每一层都比上一层**更靠近用户当下看的东西**。
    val folderUp: String? = codeFolderBackTarget(page, tabRoute = route == RepoRoute.Tab, path = codePath)

    // 底部 ⋮ 气泡展开时同样铺了一层全屏遮罩：返回键先收起它，而不是关掉整个仓库页。
    // 注册顺序：在按路由分派的 handler 之后、各子页的 handler 之前 ——
    // 子页打开时气泡是收起的，两者不会同时启用。
    PageBackHandler(bubbleExpanded || folderUp != null) {
        if (bubbleExpanded) {
            bubbleExpanded = false
        } else {
            folderUp?.let { codePath = it }
        }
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
            if (glassNavigation) {
                GlassRepoBar(
                    selected = page,
                    canPush = repoCanPush,
                    onSelect = {
                        page = it
                        Logger.ui("切换到「${it.logLabel}」", "Compose")
                    },
                    bubbleExpanded = bubbleExpanded,
                    onBubbleToggle = {
                        bubbleExpanded = it
                        Logger.ui(if (it) "展开 ⋮ 气泡菜单" else "关闭 ⋮ 气泡菜单", "Compose")
                    },
                    onBubbleItem = {
                        bubbleExpanded = false
                        page = it
                        Logger.ui("打开「${it.logLabel}」", "Compose")
                    },
                    onBubbleAction = { key ->
                        bubbleExpanded = false
                        when (key) {
                            BUBBLE_ACTION_BRANCH_SYNC -> {
                                showBranchSync = true
                                Logger.ui("打开「分支同步」", "Compose")
                            }
                        }
                    },
                )
            } else {
                RepoBottomBar(
                    selected = page,
                    canPush = repoCanPush,
                    onSelect = {
                        page = it
                        Logger.ui("切换到「${it.logLabel}」", "Compose")
                    },
                    bubbleExpanded = bubbleExpanded,
                    onBubbleToggle = {
                        bubbleExpanded = it
                        Logger.ui(if (it) "展开 ⋮ 气泡菜单" else "关闭 ⋮ 气泡菜单", "Compose")
                    },
                    onBubbleItem = {
                        bubbleExpanded = false
                        page = it
                        Logger.ui("打开「${it.logLabel}」", "Compose")
                    },
                    onBubbleAction = { key ->
                        bubbleExpanded = false
                        when (key) {
                            BUBBLE_ACTION_BRANCH_SYNC -> {
                                showBranchSync = true
                                Logger.ui("打开「分支同步」", "Compose")
                            }
                        }
                    },
                )
            }
        },
        // 只有 Tab 骨架有底部导航；详情 / 文件 / 决策页都是全屏页
        barVisible = route is RepoRoute.Tab,
        // 玻璃形态用覆盖层（内容铺到栏下方才有背景可采）；关掉开关就回到占位形态
        floating = glassNavigation,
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
                    RepoRoute.LocalSync -> showLocalSync = false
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
                    is RepoRoute.File -> filePage = null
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
                            onOpenLocalRepo = { onOpenProfileSubPage(SubPage.LocalRepo) },
                            onBack = { comparePair = null },
                            onOpenFile = { p ->
                                comparePair = null
                                filePage = p to null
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

                    // 贡献者完整列表（概览卡只列前 8 位，其余的人在这里）
                    is RepoRoute.Contributors -> {
                        ContributorsScreen(
                            sessionJson = session,
                            owner = owner,
                            repo = repo,
                            onBack = { contributorsPage = false },
                        )
                    }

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
                            defaultBranch = branch ?: "main",
                            branches = branches.map { it.name },
                            // 文件页那枚球与代码页同一套账号门控（2026-09-26 规则）
                            gitBallRelation = gitBallRelation,
                            onOpenBranchManage = { showBranchManage = true },
                            onOpenLocalSync = { showLocalSync = true },
                            onBack = { filePage = null },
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
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Primer.BackgroundPrimary)
                                // 底部「手势条」内边距由导航栏自己负责（见 RepoBottomBar），
                                // 这里只管状态栏 —— 两处都取会叠成两层
                                .statusBarsPadding(),
                        ) {
                            RepoHeaderRow(
                                title = "$owner/$repo",
                                branch = branch,
                                showBranch = page in branchPages,
                                // 左上角返回箭头与系统返回键**同一个目标**（folderUp）：在子目录里
                                // 先回上一层，根目录才真的离开这个仓库页 —— 两条路径不许给出两个结果。
                                onBack = { if (folderUp != null) codePath = folderUp else onBack() },
                                onOpenBranches = { showBranchDialog = true },
                                onRefresh = {
                                    // 强制刷新（bypass cache）：清除分支缓存 + README 缓存，再触发重载
                                    scope.launch {
                                        val cacheManager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
                                        cacheManager.delete("$owner/$repo")                 // 分支缓存
                                        cacheManager.delete("$owner/$repo@${branch ?: ""}") // README 缓存
                                    }
                                    refreshTick++
                                },
                            )

                            // 身份可见性：回退 / 覆盖后，这个仓库里的**写操作**不再以当前账号执行。
                            //
                            // 它必须占**自己的一行**（Column 的直接子项），不能和被切换的页共用
                            // 同一个 Box：那样两者是同级兄弟，`fillMaxSize()` 的页后画、把先画的横幅
                            // 整条盖住 —— 用户看不到「正在用独立凭据」，等于静默换身份（issue #3 P1-2）。
                            // 也不用 `zIndex` 把它抬成浮窗：横幅是状态，不该遮住页内容。
                            if (activeToken != null) {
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
                                    // 分支选择器已移到顶部栏（刷新按钮左侧），不再占用一整行
                                    CompositionLocalProvider(LocalRepoAccessActions provides repoAccessActions) {
                                        when (p) {
                                            RepoPage.Overview -> RepositoryOverviewContent(
                                                sessionJson = session, owner = owner, repo = repo, branch = branch, refreshTick = refreshTick,
                                                sharedInfo = repoInfo,
                                                relation = relation,
                                                starCount = repoInfo?.stars?.plus(starDelta),
                                                forkDecision = forkDecision,
                                                starBusy = starBusy,
                                                onLinkClick = { dest -> handleLink(dest, context, onOpenRepo, { path, lines -> filePage = path to lines }) { page = it } },
                                                // 点击做动作、长按看列表（与网页版的两层交互一致）
                                                onStarClick = { toggleStar() },
                                                onStarLongClick = { peoplePage = "star" },
                                                onWatchClick = { showWatchPanel = true },
                                                onWatchLongClick = { peoplePage = "watch" },
                                                onForkClick = { onForkClick() },
                                                onOpenContributors = { contributorsPage = true },
                                                // 分支同步入口在底部栏 ⋮ 气泡里（见 bubbleEntries）
                                            )
                                            // 目录状态在页面级（codePath）：进/退目录都走这里，
                                            // 打开文件再回来也还在同一个目录
                                            RepoPage.Code -> RepositoryCodeContent(
                                                sessionJson = session,
                                                owner = owner,
                                                repo = repo,
                                                branch = branch,
                                                refreshTick = refreshTick,
                                                path = codePath,
                                                onNavigate = { codePath = it },
                                                onOpenFile = { filePage = it to null },
                                            )
                                            RepoPage.Issues -> IssueListContent(session, owner, repo, refreshTick, onItemClick = { issuePage = it.number })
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
                                            )
                                            RepoPage.Releases -> ReleaseListContent(
                                                sessionJson = session, owner = owner, repo = repo, refreshTick = refreshTick,
                                                onOpenDetail = { releaseDetail = it },
                                                onCreate = { releaseEditTarget = null; showReleaseEdit = true },
                                            )
                                            RepoPage.PullRequests -> PullListContent(session, owner, repo, branch, refreshTick, onItemClick = { pullPage = it.number })
                                            RepoPage.Commits -> CommitListContent(session, owner, repo, branch, refreshTick, onItemClick = { commitPage = it.sha })
                                            RepoPage.Settings -> RepositorySettingsContent(
                                                sessionJson = session,
                                                owner = owner,
                                                repo = repo,
                                                branches = branches.map { it.name },
                                                defaultBranch = branch ?: "main",
                                            )
                                        }
                                    }
                                }

                                // Git 悬浮球（代码页覆盖层）：**模式 + 账号关系**双重门控 ——
                                // 只在「本地仓库（Git）」模式，且账号与仓库有关系时显示
                                // （非团队 / 非协同 / 非仓库管理员看不到，判定见 showGitBubble）。
                                if (page == RepoPage.Code && showGitBubble(mode, gitBallRelation)) {
                                    CodePageGitPanel(
                                        repo = repo,
                                        owner = owner,
                                        host = sessionInfo(sessionJson).first,
                                        token = sessionInfo(sessionJson).second,
                                        branches = branches.map { it.name },
                                        defaultBranch = branch ?: branches.firstOrNull()?.name ?: "main",
                                        refreshTick = refreshTick,
                                        // 档位住在页面级（§8 剩余 ③）：进决策页回来还是原来那一档
                                        stage = gitPanelStage,
                                        onStageChange = { gitPanelStage = it },
                                        modeLabel = mode?.let { stringResource(it.labelRes) },
                                        onPickMode = { showCommitMode = true },
                                        onOpenBranchManage = { showBranchManage = true },
                                        onOpenCompare = { b, h -> comparePair = b to h },
                                        onOpenLocalSync = { showLocalSync = true },
                                        onRefresh = { refreshTick++ },
                                        // 面板里的出口：分支管理（有后果的动作在那边走决策流程）、
                                        // 加深历史（长任务）、以及两个**只读**的 diff 入口 ——
                                        // 改动清单的一行 → 那个文件的本地 diff；提交图的一行 → 那次提交的 diff
                                        onOpenBranches = { showBranchManage = true },
                                        onOpenDiff = { path -> diffTarget = RepoRoute.LocalDiff(path = path) },
                                        onOpenCommitDiff = { sha -> diffTarget = RepoRoute.LocalDiff(sha = sha) },
                                        // 合并（阶段 5）：面板只给三枚出口，动作全在宿主 ——
                                        // 「合并分支…」去决策页；合并中时「继续 / 放弃」两条出路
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
                                        // 四个写出口（§3.6）：面板只画胶囊，点下去是**这里的**后果弹窗，
                                        // 确认之后才由 openOutletDestination 送进对应的决策页
                                        onCommit = { outletFlow.pending = GitOutlet.Commit },
                                        onUndo = { outletFlow.pending = GitOutlet.Undo },
                                        // 自持仓库没有「上游」这件事：传 null 整枚不画（1.1.5 起自动探测，
                                        // 结论见 upstreamRel 与 UpstreamRelation.showsEntry）。
                                        // 面板的约定正是 null = 不画那枚胶囊，而不是「点了给一句提示」。
                                        onUpstream = if (upstreamRel?.showsEntry == false) {
                                            null
                                        } else {
                                            ({ outletFlow.pending = GitOutlet.Upstream })
                                        },
                                        // 上游探测结果也管工作区那行「未设置上游」：自持仓库不画那行
                                        upstream = upstreamRel,
                                    )
                                }
                            }
                        }

                    }
                }
            }
        }
    }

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

    // 分支切换弹窗（顶部栏分支胶囊触发）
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

    data object LocalSync : RepoRoute {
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
    // 无载荷的 data object（Tab / BranchSync / Merge / OutletCommit…）：类名即身份
    else -> javaClass.simpleName
}

/**
 * 代码页 Git 悬浮球（**仅本地仓库模式**，调用点已按提交模式门控）。
 *
 * 把原本只在「设置 → 本地仓库」里才有的入口挂到代码页：
 * 提交模式（就地切换，可切到别的模式后球自动收起）、分支管理、分支对比、
 * 本地分支同步、刷新。
 * 徽标显示当前本地仓库的待推送/待拉取/改动数，一眼看出是否需要同步。
 */
@Composable
private fun CodePageGitPanel(
    repo: String,
    owner: String,
    host: String,
    token: String,
    branches: List<String>,
    defaultBranch: String,
    refreshTick: Int,
    // 档位由调用方持有（§8 阶段 2 剩余 ③）：面板自己 `remember` 的话，进出决策页
    // （那一支离开组合）会把它丢掉，用户回来看到的是收起的球
    stage: GitPanelStage,
    onStageChange: (GitPanelStage) -> Unit,
    modeLabel: String?,
    onPickMode: () -> Unit,
    onOpenBranchManage: () -> Unit,
    onOpenCompare: (String, String) -> Unit,
    onOpenLocalSync: () -> Unit,
    onRefresh: () -> Unit,
    onOpenBranches: (() -> Unit)? = null,
    onOpenDiff: ((String) -> Unit)? = null,
    onOpenCommitDiff: ((String) -> Unit)? = null,
    onMerge: (() -> Unit)? = null,
    onResumeMerge: (() -> Unit)? = null,
    onAbortMerge: (() -> Unit)? = null,
    onCommit: (() -> Unit)? = null,
    onUndo: (() -> Unit)? = null,
    onUpstream: (() -> Unit)? = null,
    upstream: UpstreamRelation? = null,
) {
    val localGit = rememberLocalRepoGitState(owner, repo, refreshTick)
    val otherBranch = branches.firstOrNull { it != defaultBranch }
    // 「加深历史」（提交图档底部的出口）：长任务在**这里**跑（任务中心 + 进度弹窗），
    // 面板只拿到一个 onDeepen 回调 —— 面板这一族源码里不许出现任何 git 写操作
    val deepen = rememberLocalDeepenRunner(
        repo = repo,
        repoDir = localRepoDir(LocalContext.current, owner, repo),
        token = token,
        // 加深成功后刷新：refreshTick 一变，提交图重读一遍（含重新判定浅克隆）→ 换回本地来源
        onDone = onRefresh,
    )

    // 提交图预缓存（1.1.7）：本地副本是**浅克隆**时，提交图注定退回 REST —— 可此前是「用户点开
    // 那一档」才第一次发请求，于是每次打开都在等一次网络（观感：本地明明有副本，提交图还是慢）。
    // 仓库页一打开就先把首页暖进 PageCache（与提交图自己取数用的是同一把键），点开即直出。
    // 只在浅克隆时暖：完整副本由本地引擎回答，那比网络快，无脑预热只是多打一次没用的请求。
    val graphWarmContext = LocalContext.current
    LaunchedEffect(host, token, owner, repo, refreshTick, localGit.exists, localGit.branch) {
        if (!localGit.exists || host.isBlank() || token.isBlank()) return@LaunchedEffect
        val dir = localRepoDir(graphWarmContext, owner, repo)
        if (!withContext(Dispatchers.IO) { isShallowClone(dir) }) return@LaunchedEffect
        CommitGraphCache.warm(graphWarmContext, host, token, owner, repo, localGit.branch)
    }

    // 展开态铺了一层全屏透明遮罩（点空白收起）：返回键要消费的是「收起面板」，
    // 而不是把整个仓库页关掉（遮罩挡着正文时，用户按返回的意图一定是不看了）。
    // 面板三档的返回：视图 → 动作列表 → 收起（与文件页同一条规则，见 panelBack）
    PageBackHandler(stage != GitPanelStage.Collapsed) {
        val next = panelBack(stage)
        Logger.ui(
            "Git 工作台 ▸ 返回退档 ${gitPanelStageLogName(stage)} → ${gitPanelStageLogName(next)}",
            GIT_WORKBENCH_LOG_TAG,
        )
        onStageChange(next)
    }

    // 动作条：3 枚宿主动作 + 固定的「更多」（D-u）。提交模式进头部徽标、工作区成默认段、
    // 刷新进状态卡与「更多」—— 原来那 6 枚一枚不少，只是各归其位。
    val barActions = listOf(
        GitBubbleAction(
            key = "branch",
            label = stringResource(R.string.nav_branch_manage),
            icon = BranchbaseIcons.Filled.AccountTree,
            onClick = onOpenBranchManage,
        ),
        GitBubbleAction(
            key = "compare",
            label = stringResource(R.string.action_compare_branches),
            icon = BranchbaseIcons.Filled.CompareArrows,
            enabled = otherBranch != null,
            onClick = { otherBranch?.let { onOpenCompare(defaultBranch, it) } },
        ),
        GitBubbleAction(
            key = "sync",
            // 动作条只有一格宽：这里永远用短标签，缺副本时靠置灰表达（长句留给状态卡）
            label = when {
                localGit.exists && localGit.needsPush -> stringResource(R.string.action_push_local_branch)
                localGit.exists && localGit.needsPull -> stringResource(R.string.action_pull_remote_branch)
                else -> stringResource(R.string.nav_local_branch_sync)
            },
            icon = BranchbaseIcons.Filled.Sync,
            enabled = localGit.exists,
            onClick = onOpenLocalSync,
        ),
    )

    val moreActions = listOf(
        GitBubbleAction(
            key = "refresh",
            label = stringResource(R.string.action_refresh),
            icon = BranchbaseIcons.Filled.Refresh,
            onClick = onRefresh,
        ),
    )

    // 抽屉底部要让开多少：**读壳子量出来的值**，不再按「悬浮 / 占位」写死 72 / 8（issue #3 P1-5）。
    //
    // 悬浮形态下栏是覆盖层（页面铺到屏底），抽屉贴底时动作条会落在栏后面。写死 72dp 的
    // 那份账和实际差一截：栏自己带着 `navigationBarsPadding()`（手势条 24dp 上下）+
    // 上下各 8dp 留白 + 48dp 栏高 ≈ 88dp（360dp 机 / 三键导航下还会变），
    // 于是动作条永远被压住最后十几 dp。现在改读 `LocalFloatingBarReservedHeight`
    // （栏实测高度，首帧退回名义值；**占位形态下发 0**），与消息页多选条 / 撤销条、
    // 决策页贴底按钮是同一个数。
    //
    // 占位形态下抽屉本来就止于栏上方，仍留 [NonFloatingSheetGap] 的贴边留白，
    // 与改动前视觉一致。
    val barReserved = LocalFloatingBarReservedHeight.current
    val sheetBottomInset = if (barReserved > 0.dp) barReserved else NonFloatingSheetGap

    GitWorkbenchSheet(
        stage = stage,
        onStageChange = onStageChange,
        git = localGit,
        subtitle = "$owner/$repo",
        modeLabel = modeLabel ?: stringResource(R.string.state_not_set),
        onOpenMode = onPickMode,
        onRefresh = onRefresh,
        actions = barActions,
        more = moreActions,
        bottomInset = sheetBottomInset,
        content = { kind, height ->
            GitPanelContent(
                kind = kind,
                onSelect = { onStageChange(GitPanelStage.Expanded(it)) },
                git = localGit,
                refreshTick = refreshTick,
                host = host,
                token = token,
                owner = owner,
                repo = repo,
                onRefresh = onRefresh,
                onOpenSync = onOpenLocalSync,
                onOpenBranches = onOpenBranches,
                onDeepen = deepen::start,
                onOpenDiff = onOpenDiff,
                onOpenCommitDiff = onOpenCommitDiff,
                onMerge = onMerge,
                onResumeMerge = onResumeMerge,
                onAbortMerge = onAbortMerge,
                onCommit = onCommit,
                onUndo = onUndo,
                onUpstream = onUpstream,
                upstream = upstream,
                height = height,
            )
        },
    )

    // 加深的进度弹窗：与 clone 同一只（同一套进度与终态），标题是「加深历史」
    LocalDeepenDialog(runner = deepen, repoFullName = "$owner/$repo")
}

/** README 链接路由（blob 直接打开文件 + 行号高亮；tree 进代码页；issue/pull/commit 映射到列表页） */
private fun handleLink(
    dest: Destination,
    context: Context,
    onOpenRepo: (String, String) -> Unit,
    onOpenFile: (String, String?) -> Unit,
    onNavigate: (RepoPage) -> Unit,
) {
    when (dest.type) {
        "repo" -> dest.owner?.let { o -> dest.repo?.let { r -> onOpenRepo(o, r) } }
        // blob → 打开对应文件（带行号高亮）；无 path 则回退到代码页
        "blob" -> dest.path?.let { onOpenFile(it, dest.lines) } ?: onNavigate(RepoPage.Code)
        "tree" -> onNavigate(RepoPage.Code)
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

@Composable
private fun RepoHeaderRow(
    title: String,
    branch: String?,
    showBranch: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenBranches: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.action_back),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(24.dp).iconTap { onBack() },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (showBranch) {
            BranchChip(branch = branch, onClick = onOpenBranches)
            Spacer(Modifier.width(2.dp))
        }
        Icon(
            BranchbaseIcons.Filled.Refresh,
            contentDescription = stringResource(R.string.action_refresh),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(22.dp).iconTap { onRefresh() },
        )
    }
}

/**
 * 当前分支胶囊（顶部栏，刷新按钮左侧）。
 *
 * 取代了原先占满整行的灰色横条：横条把内容整体下压一行、下拉菜单与横条同宽，
 * 分支名长了会截断、分支多了只能滚。现在入口是一枚可点胶囊，点开走 [BranchSwitchDialog]。
 * 名称限宽 96dp（超出省略），避免长分支名把刷新按钮挤出去。
 */
@Composable
private fun BranchChip(branch: String?, onClick: () -> Unit) {
    // 1.4.95：`Gray150` 灰底胶囊 → 28dp 浮层小卡（9dp 圆角 / 3dp 阴影）。
    // 「这是一块可点的面」由阴影与圆角表达，与编辑资料页右上角那颗小卡同一形状；
    // 灰底只解决浅色，深色下它与卡面同色，读不出边界。
    FloatingCardButton(
        onClick = onClick,
        modifier = Modifier.height(28.dp),
        shape = FloatCardShape,
        level = CardShadowLevel.Subtle,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                BranchbaseIcons.AutoMirrored.Filled.CallSplit,
                contentDescription = null,
                tint = Primer.IconSecondary,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                branch?.takeIf { it.isNotBlank() } ?: stringResource(R.string.label_default_branch),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 96.dp),
            )
            Spacer(Modifier.width(3.dp))
            Text("\u2304", fontSize = 11.sp, color = Primer.TextTertiary)
        }
    }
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

/**
 * **占位形态**（非悬浮底栏）下 Git 抽屉的贴边留白。
 *
 * 占位形态的页面本来就止于栏上方，抽屉不需要躲栏；这 8dp 只是「抽屉底边不贴死屏幕底」的呼吸位，
 * 与改动前的观感一致。悬浮形态不用它 —— 那时让位高度由壳子量出来
 * （见 `GitWorkbenchSheet(bottomInset = …)` 调用点）。
 */
private val NonFloatingSheetGap = 8.dp

private val branchPages = setOf(
    RepoPage.Overview, RepoPage.Code, RepoPage.Workflows,
    RepoPage.Commits, RepoPage.PullRequests,
)

// ── 底部导航（5 项 + ⋮ 气泡） ──

private val bottomTabs = listOf(
    RepoPage.Overview to BranchbaseIcons.Filled.Info,
    RepoPage.Code to BranchbaseIcons.Filled.Code,
    RepoPage.Issues to BranchbaseIcons.Filled.ErrorOutline,
    RepoPage.Workflows to BranchbaseIcons.Filled.PlayArrow,
    RepoPage.Releases to BranchbaseIcons.Filled.Sell,
)

/**
 * ⋮ 气泡里的一项：要么切到某个 Tab 页，要么触发一个动作。
 *
 * 为什么不用 `List<Pair<RepoPage, Icon>>`：分支同步**不是** `RepoPage` —— 它不进 Tab 骨架
 * （`when (page)` 里渲染不到），而是像其它全屏页一样盖上来（`RepoRoute.BranchSync`）。
 * 硬塞进 `RepoPage` 会让那个 `when` 多出一条永远走不到的支路。
 */
private sealed interface BubbleEntry {
    /** 显示文案。气泡项是**界面**，语言切换要跟着变，所以带资源 ID 而不是字符串。 */
    @get:StringRes val labelRes: Int
    val icon: ImageVector

    data class Page(val page: RepoPage, override val icon: ImageVector) : BubbleEntry {
        override val labelRes: Int get() = page.labelRes
    }

    /** [key] 由 [RepoBottomBar] 的 `onBubbleAction` 分派。 */
    data class Action(@get:StringRes override val labelRes: Int, override val icon: ImageVector, val key: String) : BubbleEntry
}

/** 气泡动作 key：分支同步（服务端合并，需要写权限）。 */
private const val BUBBLE_ACTION_BRANCH_SYNC = "branchSync"

/**
 * 气泡项（顺序即菜单顺序）。分支同步放最后 —— 它是动作，不是页面。
 *
 * 它以前是概览页里一整行描边入口，压在 README 之上、视觉重量和星标/复刻同级；
 * 收进 ⋮ 之后首屏不再被它占掉一行，且天然落在「次要入口」的语境里。
 *
 * `canPush=false`（别人的仓库）时**不显示**而不是点进去再失败 —— 与
 * [BranchManageScreen] 对新建/删除的处理一致（那里也是隐藏，只留只读的对比）。
 */
private fun bubbleEntries(canPush: Boolean): List<BubbleEntry> = listOfNotNull(
    BubbleEntry.Page(RepoPage.PullRequests, BranchbaseIcons.AutoMirrored.Filled.CallSplit),
    BubbleEntry.Page(RepoPage.Commits, BranchbaseIcons.Filled.History),
    BubbleEntry.Page(RepoPage.Settings, BranchbaseIcons.Filled.Settings),
    BubbleEntry.Action(R.string.bubble_branch_sync, BranchbaseIcons.Filled.Sync, BUBBLE_ACTION_BRANCH_SYNC).takeIf { canPush },
)

/**
 * More 气泡里的条目：颜色按「去哪」分，而不是一排中性灰 ——
 * PR = 紫（`DONE`）、提交 = 蓝（`ACCENT`）、设置 = 中性、分支同步 = 绿（动作类）。
 * 视觉与按钮渲染来自共用的 [MoreBubbleHandle]（与个人页同一份），这里只做路由映射。
 */
private fun repoMoreItems(
    entries: List<BubbleEntry>,
    onItem: (RepoPage) -> Unit,
    onAction: (String) -> Unit,
): List<MoreBubbleItem> = entries.map { entry ->
    val tint = when (entry) {
        is BubbleEntry.Page -> when (entry.page) {
            RepoPage.PullRequests -> TintRole.DONE
            RepoPage.Commits -> TintRole.ACCENT
            else -> TintRole.NEUTRAL
        }
        is BubbleEntry.Action -> TintRole.SUCCESS
    }
    MoreBubbleItem(entry.labelRes, entry.icon, tint) {
        when (entry) {
            is BubbleEntry.Page -> onItem(entry.page)
            is BubbleEntry.Action -> onAction(entry.key)
        }
    }
}

@Composable
private fun RepoBottomBar(
    selected: RepoPage,
    canPush: Boolean,
    onSelect: (RepoPage) -> Unit,
    bubbleExpanded: Boolean,
    onBubbleToggle: (Boolean) -> Unit,
    onBubbleItem: (RepoPage) -> Unit,
    onBubbleAction: (String) -> Unit,
) {
    val entries = remember(canPush) { bubbleEntries(canPush) }
    // 栏高 / 内容宽度都由布局判定引擎给：5 个 Tab + ⋮ = 6 个槽位，手机上正好铺满、
    // 平板上封顶 560dp 后居中（不再把图标摊到 1280dp 宽的两端）。
    val nav = LocalLayoutPlan.current.nav
    val metrics = AdaptiveLayoutPolicy.metrics(nav, bottomTabs.size + 1)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Primer.BackgroundSecondary)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(nav.height),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .width(metrics.barWidth)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                bottomTabs.forEach { (p, icon) ->
                    BottomTab(p, icon, p == selected, onSelect, iconSize = nav.iconSize, modifier = Modifier.weight(1f))
                }
                // 手柄占满一格（与玻璃栏的尾部槽位同构）
                Box(
                    modifier = Modifier
                        .width(metrics.cellWidth)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    MoreBubbleHandle(
                        expanded = bubbleExpanded,
                        items = repoMoreItems(entries, onBubbleItem, onBubbleAction),
                        onExpandedChange = onBubbleToggle,
                        highlighted = entries.any { it is BubbleEntry.Page && it.page == selected },
                    )
                }
            }
        }
    }
}

/**
 * 仓库页的悬浮玻璃导航栏 —— 只在设置里开了「悬浮玻璃导航栏」时用它（关着时用 [RepoBottomBar]）。
 *
 * 5 个 Tab + 右侧 ⋮ 手柄 = **6 个槽位**，与主界面、个人页共用 [GlassBar] 那一份实现：
 * 形状、折射、透镜拉长、API 降级都在那边，这里只负责「有哪些项、哪个选中」。
 *
 * 有一处是本页特有的：**页面落在 ⋮ 菜单里时手柄要高亮**（议题/流程/发布之外的
 * PR / 提交 / 设置都从菜单进）。不这么办，那些页面上会出现「一个都不高亮」的空档。
 */
@Composable
private fun GlassRepoBar(
    selected: RepoPage,
    canPush: Boolean,
    onSelect: (RepoPage) -> Unit,
    bubbleExpanded: Boolean,
    onBubbleToggle: (Boolean) -> Unit,
    onBubbleItem: (RepoPage) -> Unit,
    onBubbleAction: (String) -> Unit,
) {
    val entries = remember(canPush) { bubbleEntries(canPush) }
    val inBubble = entries.any { it is BubbleEntry.Page && it.page == selected }

    GlassBar(
        items = bottomTabs.map { (p, icon) ->
            GlassBarItem(
                icon = icon,
                labelRes = p.labelRes,
                selected = p == selected,
                onClick = { onSelect(p) },
            )
        },
        trailing = {
            MoreBubbleHandle(
                expanded = bubbleExpanded,
                items = repoMoreItems(entries, onBubbleItem, onBubbleAction),
                onExpandedChange = onBubbleToggle,
                highlighted = inBubble,
            )
        },
    )
}

/**
 * 底栏主项：**只有图标**（+ 选中主蓝）。文字是读屏名，不上屏。
 */
@Composable
private fun RowScope.BottomTab(
    page: RepoPage,
    icon: ImageVector,
    selected: Boolean,
    onSelect: (RepoPage) -> Unit,
    iconSize: Dp,
    modifier: Modifier = Modifier,
) {
    val press = rememberPressFeedback()
    Column(
        modifier = modifier
            // 整格高都可点：48dp 栏高里点偏一点也不会落空（图标只有 22dp）
            .fillMaxHeight()
            .clickable(
                interactionSource = press.interaction,
                // 整格仍是点击目标，但**不画**整格的 ripple（见下方图标胶囊）
                indication = null,
                onClick = { onSelect(page) },
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 按压反馈只画在 44×30 的透明胶囊里，与主界面 M3 指示器 / 个人页选中胶囊同构；
        // 画在整格上会在 48dp 栏里变成一块灰色方块，看起来像「选中的阴影」。
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 30.dp)
                .clip(CircleShape)
                .indication(press.interaction, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            // 选中态用 180ms 渐变而不是硬切：底部 Tab 是最高频的点击目标
            Icon(
                icon,
                contentDescription = stringResource(page.labelRes),
                tint = selectionColor(selected, on = Primer.Blue500, off = Primer.IconPrimary),
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * 「这个仓库正在用独立凭据」横幅。
 *
 * 为什么必须有：回退到仓库凭据后，这个仓库里的**提交 / 开 PR / 合并**都是以那条令牌的身份执行的，
 * 而导航栏上的账号仍是当前账号 —— 不提示就是**静默换身份**。右侧给一条「改用账号」的退路。
 */
@Composable
private fun RepoCredentialBanner(login: String?, onUseAccount: () -> Unit) {
    Row(
        Modifier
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
