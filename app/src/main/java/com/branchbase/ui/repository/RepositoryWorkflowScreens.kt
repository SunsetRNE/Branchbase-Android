package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.branchbase.R
import com.branchbase.core.encodeRef
import com.branchbase.core.engineErrorText
import com.branchbase.cache.PageCache
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.RustBridge
import com.branchbase.joblogs.JobLogStore
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.uikit.resolve
import com.branchbase.ui.settings.workflowDefaultHistory
import com.branchbase.theme.CodeSyntax
import com.branchbase.uikit.theme.ElementMotion
import kotlinx.coroutines.launch
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.iconTap
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * 工作流（Actions）四级页面：工作流列表 → 运行历史 → Run 详情（jobs）→ Job 详情（steps+日志）。
 */

/**
 * 运行 / 任务 / 步骤的状态点颜色。
 *
 * 必须读主题角色：以前这里写死的是**浅色色板**的 `success` / `danger` / `warning` 取值
 * （`#28A745` / `#D73A49` / `#F66A0A`），深色下那些色偏暗，状态点会糊在深色底上。
 * 中性态用 `Gray500`（浅色 `#6A6D7C`，深色 `#8B949E`）—— 取值与改前的 `#6A6D7C` 完全一致。
 */
@Composable
@ReadOnlyComposable
private fun runStatusColor(status: String, conclusion: String?): Color = when (conclusion) {
    "success" -> Primer.Green500
    "failure" -> Primer.Red500
    "cancelled", "skipped" -> Primer.Gray500
    else -> when (status) {
        "queued", "in_progress" -> Primer.Orange500
        else -> Primer.Gray500
    }
}

@Composable
fun WorkflowRunsContent(
    sessionJson: String,
    owner: String,
    repo: String,
    workflowId: Long,
    workflowName: String,
    branch: String? = null,
    refreshTick: Int = 0,
    onBack: () -> Unit,
    onOpenRun: (Long) -> Unit,
    onOpenActions: (() -> Unit)? = null,
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    // 缓存键先于状态声明：切工作流/分支时列表自动清空，避免显示上一页内容
    val cacheKey = PageCache.runsKey(owner, repo, workflowId, branch.orEmpty())
    var runs by remember(cacheKey) { mutableStateOf<List<WorkflowRun>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    var page by remember(cacheKey) { mutableStateOf(1) }
    var hasMore by remember(cacheKey) { mutableStateOf(false) }
    var loadingMore by remember(cacheKey) { mutableStateOf(false) }
    var pagingError by remember(cacheKey) { mutableStateOf<String?>(null) }

    // 回到前台对一次：运行历史是最需要「切回来就是新的」的页面之一（CI 在后台跑完了）
    val lifecycleOwner = LocalLifecycleOwner.current
    var seenStart by remember { mutableStateOf(false) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (RunPollPolicy.resumeShouldForceRefresh(seenStart)) retryTick++ else seenStart = true
        }
    }

    LaunchedEffect(owner, repo, workflowId, branch, refreshTick, retryTick) {
        loading = true
        error = null
        // 手动刷新/重试必须真的回源
        val force = refreshTick > 0 || retryTick > 0
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        // 分支筛选：runs 接口 ?branch={branch}（空串=全部/默认分支）
        val br = branch?.takeIf { it.isNotBlank() }?.let { b -> "?branch=${encodeRef(b)}" } ?: ""
        var shown = false

        // ① 先直出缓存（含过期）：运行历史是最高频的往返页面之一
        PageCache.cachedFirst(manager, cacheKey, PageCache.TYPE_DETAIL, force)?.let { cached ->
            parseWorkflowRuns(cached).takeIf { it.isNotEmpty() }?.let {
                runs = it
                shown = true
                loading = false
                hasMore = pageMayHaveNext(pageItemCount(cached))
            }
        }

        // ② 回源并写回
        val json = PageCache.refresh(manager, cacheKey, PageCache.TYPE_DETAIL, force) {
            RustBridge.getJson(host, token, "/repos/$owner/$repo/actions/workflows/$workflowId/runs$br")
        }
        if (json == null) {
            if (!shown && runs.isEmpty()) error = context.getString(R.string.error_load_failed)
        } else {
            runs = parseWorkflowRuns(json)
            page = 1
            pagingError = null
            hasMore = pageMayHaveNext(pageItemCount(json))
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || loading || !hasMore) return
        val next = page + 1
        val br = branch?.takeIf { it.isNotBlank() }?.let { b -> "?branch=${encodeRef(b)}" } ?: ""
        loadingMore = true
        pagingError = null
        scope.launch {
            val json = RustBridge.getJson(
                host,
                token,
                pagedPath("/repos/$owner/$repo/actions/workflows/$workflowId/runs$br", next),
            )
            loadingMore = false
            if (json == null || json.startsWith("ERROR:")) {
                pagingError = engineErrorText(context, json?.removePrefix("ERROR:"))
                    ?: context.getString(R.string.error_load_failed)
                return@launch
            }
            runs = appendUnique(runs, parseWorkflowRuns(json)) { it.id }
            page = next
            hasMore = pageMayHaveNext(pageItemCount(json))
        }
    }

    FullScreen(
        title = workflowName,
        onBack = onBack,
        actions = if (onOpenActions != null) {
            {
                // 右上角操作入口：召唤工作流操作抽屉（执行工作流 / 查看文件 / 浏览器打开）
                Icon(
                    BranchbaseIcons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.label_workflow_actions),
                    tint = Primer.IconPrimary,
                    modifier = Modifier.size(22.dp).iconTap { onOpenActions() },
                )
            }
        } else {
            {}
        },
    ) { pv ->
        when {
            loading -> Box(Modifier.fillMaxSize().padding(pv)) { CenterLoading() }
            error != null -> Box(Modifier.fillMaxSize().padding(pv)) { ListError(error!!) { retryTick++ } }
            runs.isEmpty() -> Box(Modifier.fillMaxSize().padding(pv)) { CenterText(stringResource(R.string.state_no_runs)) }
            else -> BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = pv) {
                items(runs) { run -> WorkflowRunRow(run) { onOpenRun(run.id) } }
                item(key = "paging-footer") {
                    ListPagingFooter(
                        shown = runs.size,
                        hasMore = hasMore,
                        loadingMore = loadingMore,
                        error = pagingError,
                        onLoadMore = { loadMore() },
                    )
                }
            }
        }
    }
}

/**
 * 运行行：卡片面 + 状态图标牌（决策七）。
 *
 * 原来是一行裸文本 + 14dp 状态圆点。圆点只说「有状态」，图标牌能说「什么状态」：
 * 进行中/排队 `PlayArrow`（`ACCENT`）、成功 `Check`（`SUCCESS`）、失败 `Close`（`DANGER`）、
 * 取消/跳过 `Remove`（`NEUTRAL`）—— 与任务页同一套映射，颜色沿用 [runStatusColor] 的语义。
 */
@Composable
private fun WorkflowRunRow(run: WorkflowRun, onClick: () -> Unit) {
    val (statusRole, statusIcon) = when (run.conclusion) {
        "success" -> TintRole.SUCCESS to BranchbaseIcons.Filled.Check
        "failure" -> TintRole.DANGER to BranchbaseIcons.Filled.Close
        "cancelled", "skipped" -> TintRole.NEUTRAL to BranchbaseIcons.Filled.Remove
        else -> when (run.status) {
            "queued", "in_progress" -> TintRole.WARNING to BranchbaseIcons.Filled.PlayArrow
            else -> TintRole.NEUTRAL to BranchbaseIcons.Filled.Remove
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintChip(statusIcon, statusRole)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(run.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            Text(
                buildString {
                    append("#").append(run.runNumber)
                    if (run.runAttempt > 1) append(stringResource(R.string.label_attempt, run.runAttempt))
                    if (run.event.isNotBlank()) append(" · ").append(eventLabel(run.event))
                    if (run.headBranch.isNotBlank()) append(" · ").append(run.headBranch)
                    append(" · ").append(runStatusLabel(run.status, run.conclusion))
                    val d = formatDuration(durationMillis(run.runStartedAt.ifBlank { run.createdAt }, run.updatedAt))
                    if (d != "—") append(" · ").append(d)
                    append(" · ").append(shortTime(run.createdAt).resolve())
                },
                fontSize = 11.5.sp,
                color = Primer.TextTertiary,
            )
        }
    }
}

/**
 * 运行详情：委托给 `WorkflowRunDetailScreen`（卡片流重绘版）。
 *
 * 取数链路与日志 store 都不变，调用方按新形参补两个回调：点步骤进日志页、重跑。
 */
@Composable
fun RunDetailContent(
    sessionJson: String,
    owner: String,
    repo: String,
    runId: Long,
    logStore: JobLogStore,
    onBack: () -> Unit,
    onOpenLog: (Long, Long?) -> Unit,
) {
    WorkflowRunDetailScreen(
        sessionJson = sessionJson,
        owner = owner,
        repo = repo,
        runId = runId,
        logStore = logStore,
        onBack = onBack,
        onOpenLog = onOpenLog,
    )
}

@Composable
private fun RunJobRow(job: RunJob, onClick: () -> Unit) {
    val jobTone = stateTone(job.status, job.conclusion)
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(12.dp, 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(jobTone.dot))
        Spacer(Modifier.width(10.dp))
        Text(job.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
        // 文案走 runStatusLabel（多状态：进行中 / 排队中 / 已取消 / 超时…），颜色走 stateTone。
        // 之前这里显示的是 `conclusion ?: status` 的**裸值** —— 运行中的 job 会显示成 `null`
        // （conclusion 被 org.json 解析成字符串 "null"），既不是中文也不分状态。
        Text(
            runStatusLabel(job.status, job.conclusion),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = jobTone.text,
        )
    }
}


@Composable
private fun JobStepRow(step: JobStep) {
    val stepTone = stateTone(step.status, step.conclusion)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(stepTone.dot))
        Spacer(Modifier.width(10.dp))
        Text("${step.number}. ${step.name}", fontSize = 13.5.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
        // 步骤也要有多状态显示：只有色点的话，「跳过 / 取消 / 失败」在色盲或小尺寸下分不出来
        Text(
            runStatusLabel(step.status, step.conclusion),
            fontSize = 11.sp,
            color = stepTone.text,
        )
    }
}

// ── 通用全屏容器 ──

@Composable
private fun FullScreen(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        PageHeaderScaffold(
            title = title,
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
            actions = actions,
            content = content,
        )
    }
}

@Composable
private fun CenterLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Primer.Blue500)
    }
}

@Composable
private fun CenterText(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 13.sp, color = Primer.TextTertiary)
    }
}
/**
 * Actions 页的「全部运行」列表（决策：历史 / 工作流 两段切换的默认段）。
 *
 * 与 [WorkflowRunsContent] 的区别只有一个：那个按 `workflowId` 取某条工作流的运行，
 * 这个走 `GET /actions/runs`（仓库级，GitHub 原生按 `created_at desc`），
 * 也就是「最近这个仓库跑了什么」。
 *
 * 没有自带的顶栏与返回键 —— 它挂在 Tab 里，顶栏由仓库页给。
 */
@Composable
fun WorkflowAllRunsContent(
    sessionJson: String,
    owner: String,
    repo: String,
    branch: String?,
    refreshTick: Int,
    onOpenRun: (Long) -> Unit,
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    // workflowId 是 Long（runsKey 的签名）；用 -1 作为「仓库级全部运行」的哨兵，
    // 与任何真实 workflowId（正整数）都不撞。
    val cacheKey = PageCache.runsKey(owner, repo, -1L, branch.orEmpty())
    var runs by remember(cacheKey) { mutableStateOf<List<WorkflowRun>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    var page by remember(cacheKey) { mutableStateOf(1) }
    var hasMore by remember(cacheKey) { mutableStateOf(false) }
    var loadingMore by remember(cacheKey) { mutableStateOf(false) }
    var pagingError by remember(cacheKey) { mutableStateOf<String?>(null) }

    LaunchedEffect(owner, repo, branch, refreshTick, retryTick) {
        loading = true
        error = null
        val force = refreshTick > 0 || retryTick > 0
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        val br = branch?.takeIf { it.isNotBlank() }?.let { "?branch=${encodeRef(it)}&per_page=50" } ?: "?per_page=50"
        var shown = false

        PageCache.cachedFirst(manager, cacheKey, PageCache.TYPE_DETAIL, force)?.let { cached ->
            parseWorkflowRuns(cached).takeIf { it.isNotEmpty() }?.let {
                runs = it
                shown = true
                loading = false
                hasMore = pageMayHaveNext(pageItemCount(cached), ALL_RUNS_PAGE_SIZE)
            }
        }

        val json = PageCache.refresh(manager, cacheKey, PageCache.TYPE_DETAIL, force) {
            RustBridge.getJson(host, token, "/repos/$owner/$repo/actions/runs$br")
        }
        if (json == null) {
            if (!shown && runs.isEmpty()) error = context.getString(R.string.error_load_failed)
        } else {
            runs = parseWorkflowRuns(json)
            page = 1
            pagingError = null
            hasMore = pageMayHaveNext(pageItemCount(json), ALL_RUNS_PAGE_SIZE)
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || loading || !hasMore) return
        val next = page + 1
        val br = branch?.takeIf { it.isNotBlank() }?.let { "?branch=${encodeRef(it)}&per_page=$ALL_RUNS_PAGE_SIZE" }
            ?: "?per_page=$ALL_RUNS_PAGE_SIZE"
        loadingMore = true
        pagingError = null
        scope.launch {
            val json = RustBridge.getJson(
                host,
                token,
                // 首屏就是 per_page=50，翻页必须沿用同一页大小，否则第 2 页会漏掉 30..50 这段
                pagedPath("/repos/$owner/$repo/actions/runs$br", next, perPage = ALL_RUNS_PAGE_SIZE),
            )
            loadingMore = false
            if (json == null || json.startsWith("ERROR:")) {
                pagingError = engineErrorText(context, json?.removePrefix("ERROR:"))
                    ?: context.getString(R.string.error_load_failed)
                return@launch
            }
            runs = appendUnique(runs, parseWorkflowRuns(json)) { it.id }
            page = next
            hasMore = pageMayHaveNext(pageItemCount(json), ALL_RUNS_PAGE_SIZE)
        }
    }

    when {
        loading -> CenterLoading()
        error != null -> ListError(error!!) { retryTick++ }
        runs.isEmpty() && !hasMore -> CenterText(stringResource(R.string.state_no_runs))
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) {
            items(runs) { run -> WorkflowRunRow(run) { onOpenRun(run.id) } }
            item(key = "paging-footer") {
                ListPagingFooter(
                    shown = runs.size,
                    hasMore = hasMore,
                    loadingMore = loadingMore,
                    error = pagingError,
                    onLoadMore = { loadMore() },
                )
            }
        }
    }
}

/** 仓库级「全部运行」列表的页大小（首屏就有 `per_page=50`，翻页必须与它一致）。 */
private const val ALL_RUNS_PAGE_SIZE = 50

/**
 * Actions 页：顶部一张**浮层卡分段**（历史 / 工作流），下面挂对应的列表。
 *
 * 为什么是卡片而不是裸胶囊：这一屏其余部分全是卡片行，裸胶囊会变成第三种顶部样式
 * （任务页的分段是胶囊行，但那一页本身没有卡片列表，两者不冲突）。
 *
 * 初始段读设置「默认行为管理」的 `workflowDefaultHistory`（缺失 = 历史）；
 * 页内切换**不写盘** —— 它只管这一次进入，改默认值要去设置页。
 */
@Composable
fun WorkflowTabContent(
    sessionJson: String,
    owner: String,
    repo: String,
    branch: String?,
    refreshTick: Int,
    history: Boolean,
    onSelectHistory: (Boolean) -> Unit,
    onOpenRun: (Long) -> Unit,
    onOpenWorkflow: (WorkflowItem) -> Unit,
    onLongPressWorkflow: (WorkflowItem) -> Unit,
    /** 顶栏让出的顶部留白（仓库页宿主是 `PageHeaderScaffold` 时给）：首条落在顶栏下面，滚起来从卡片底下穿过去。 */
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    Column(Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        WorkflowTabSwitch(history, onSelectHistory)
        if (history) {
            WorkflowAllRunsContent(sessionJson, owner, repo, branch, refreshTick, onOpenRun)
        } else {
            WorkflowListContent(
                sessionJson, owner, repo, branch, refreshTick,
                onItemClick = onOpenWorkflow,
                onLongPress = onLongPressWorkflow,
            )
        }
    }
}

/**
 * 两段浮层卡：与列表行同一张面（16dp 外距 + 12dp 圆角 + 4dp 阴影），内嵌一枚**会滑动的选中块**。
 *
 * 选中块用 `animateDpAsState` + `spring(ζ=0.72, stiffness=420)` 位移，不是"换哪段就给哪段描边"——
 * 后者切换时两块同时变色、没有方向感，读起来像"跳了一下"（用户原话「没有弹性动画，体感怪」）。
 * 文字颜色同步做 180ms 过渡（`ElementMotion.COLOR_MS` 同档），避免滑块到了而字还没过来。
 */
@Composable
private fun WorkflowTabSwitch(history: Boolean, onSelect: (Boolean) -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .padding(3.dp),
    ) {
        val gap = 3.dp
        val segWidth = (maxWidth - gap) / 2
        val offset by androidx.compose.animation.core.animateDpAsState(
            targetValue = if (history) 0.dp else segWidth + gap,
            animationSpec = androidx.compose.animation.core.spring(
                dampingRatio = 0.72f,
                stiffness = 420f,
            ),
            label = "workflow-segment",
        )
        // 与 `CardSegments` 同一条：胶囊和文字行都只定下限，系统字体放大后一起长高，
        // 不让 34dp 的定高把 13sp 的标签上下切掉。
        Box {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .offset(x = offset)
                        .width(segWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(Primer.Blue500),
                )
            }
            Row(
                Modifier.heightIn(min = 34.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(R.string.label_run_history to true, R.string.label_workflows to false).forEachIndexed { index, (res, isHistory) ->
                    if (index > 0) Spacer(Modifier.width(gap))
                    val on = isHistory == history
                    val color by androidx.compose.animation.animateColorAsState(
                        targetValue = if (on) Color.White else Primer.TextSecondary,
                        animationSpec = androidx.compose.animation.core.tween(ElementMotion.COLOR_MS),
                        label = "workflow-segment-text",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSelect(isHistory) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(res),
                            fontSize = 13.sp,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            color = color,
                        )
                    }
                }
            }
        }
    }
}
