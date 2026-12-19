package com.branchbase.ui.repository

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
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
import com.branchbase.uikit.CardShape
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.PageHeaderPadding
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.morphingCardSurface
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
 *
 * [state] / [contentPadding] 由 [WorkflowTabContent] 给：滚动位置提到外面，切段不丢；
 * 顶部留白 = 顶栏 + 展开态分段卡的占位，滚起来从它们底下穿过去。
 */
@Composable
fun WorkflowAllRunsContent(
    sessionJson: String,
    owner: String,
    repo: String,
    branch: String?,
    refreshTick: Int,
    onOpenRun: (Long) -> Unit,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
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
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = contentPadding) {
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

// ── 分段卡（展开态 ⇄ 收束态）的版式常量 ──

/** 展开态：浮层卡左右外距（与列表行同一张面）。 */
private val SegmentMargin = 16.dp
/** 分段卡的内外衬：外圈上下左右各一份、内衬一份 —— 展开态占位高 = 行高 + 4 × 本值。 */
private val SegmentInset = 3.dp
/** 一段的下限高度：行高与胶囊都只定下限，系统字体放大后一起长高（`LargeTextLayoutTest` 钉着）。 */
private val SegmentRowMinHeight = 34.dp
/** 段名与收束态按钮的字号。 */
private val SegmentFontSize = 13.sp
/** 展开态卡片的圆角（= [CardShape]）。 */
private val SegmentCardRadius = 12.dp
/** 收束态按钮的圆角（= [FloatCardShape]）。 */
private val SegmentButtonRadius = 9.dp
/** 收束态按钮的左右内边距。 */
private val CollapsedButtonPadding = 12.dp

/** 展开态占位高度：列表的顶部留白与「收束完成的滚动距离」都用它。 */
private fun segmentSlotHeight(rowHeight: Dp): Dp = rowHeight + SegmentInset * 4

/**
 * 分段卡用的矩形（dp）。自带一个：两种形态之间要按边插值，而 `DpRect` 没有现成的 `lerp`。
 */
private data class SegmentRect(val left: Dp, val top: Dp, val right: Dp, val bottom: Dp) {
    val width: Dp get() = right - left
    val height: Dp get() = bottom - top
    val centerX: Dp get() = left + width / 2
    val centerY: Dp get() = top + height / 2
}

private fun lerpRect(start: SegmentRect, stop: SegmentRect, fraction: Float): SegmentRect = SegmentRect(
    left = lerp(start.left, stop.left, fraction),
    top = lerp(start.top, stop.top, fraction),
    right = lerp(start.right, stop.right, fraction),
    bottom = lerp(start.bottom, stop.bottom, fraction),
)

/**
 * Actions 页：顶部一枚**会收束的分段卡**（历史 / 工作流），下面挂对应的列表。
 *
 * 为什么是卡片而不是裸胶囊：这一屏其余部分全是卡片行，裸胶囊会变成第三种顶部样式
 * （任务页的分段是胶囊行，但那一页本身没有卡片列表，两者不冲突）。
 *
 * ## 收束
 *
 * 手指上滑、列表往上走时，分段卡**跟手**收成顶栏右上角的一枚蓝色卡片按钮（[WorkflowTabSwitch]）：
 * 与左侧返回小卡同一行，按钮上是**当前所在段**的名字，点一下在历史与工作流之间切换。
 * 进度是列表滚动距离的纯函数 —— 滚过「展开态占位高度」正好收完，往回滚到顶部就原样展开。
 *
 * ## 收束态下切换：保持收束
 *
 * 两段各自记住滚动位置（`LazyListState` 提到这里），切过去后控件仍是右上角按钮；
 * 只有把**当前**列表滚回顶部才展开 —— 另一段若本来就在顶部，得先上滑再滑回顶部。
 * 保持收束期间列表顶部**不留占位**：首条顶到顶栏下面，解除保持时占位跟着控件一起长回来。
 *
 * ## 控件不在列表里
 *
 * 列表的顶部留白 = 顶栏 + 展开态占位：首条落在控件下面，滚起来从控件与顶栏小卡底下穿过去。
 * 控件自己浮在列表之上，所以收束后它还在顶栏那一行。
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
    /** 本页内容顶边到页面顶边的距离（有凭据横幅时 > 0）：收束态按钮要落在顶栏那一行，而不是横幅下面。 */
    pageTopOffset: Dp = 0.dp,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labels = listOf(stringResource(R.string.label_run_history), stringResource(R.string.label_workflows))
    // 段名的实测尺寸：展开态行高与收束态按钮的宽高都从它算，字体放大后一起长高、不切字。
    val labelStyle = LocalTextStyle.current.copy(fontSize = SegmentFontSize, fontWeight = FontWeight.SemiBold)
    val labelSizes = remember(labels, labelStyle, measurer, density) {
        labels.map { label ->
            val result = measurer.measure(AnnotatedString(label), style = labelStyle)
            with(density) { DpSize(result.size.width.toDp(), result.size.height.toDp()) }
        }
    }
    val rowHeight = maxOf(SegmentRowMinHeight, labelSizes.maxOf { it.height })
    val slotHeight = segmentSlotHeight(rowHeight)
    val collapseDistancePx = with(density) { slotHeight.toPx() }

    // 两段各自记住滚动位置：状态提到这里，切段不丢。
    val historyState = rememberLazyListState()
    val workflowState = rememberLazyListState()
    // 每段已经滚过的距离（px，封顶在收束距离）：列表实际消费掉的滚动量记在这里。
    var historyScrollPx by remember { mutableFloatStateOf(0f) }
    var workflowScrollPx by remember { mutableFloatStateOf(0f) }
    val scrollTracker = remember(history, collapseDistancePx) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y != 0f) {
                    // 嵌套滚动的位移与手指同向：列表往前滚（内容往上走）时 consumed.y 为负。
                    val next = ((if (history) historyScrollPx else workflowScrollPx) - consumed.y)
                        .coerceIn(0f, collapseDistancePx)
                    if (history) historyScrollPx = next else workflowScrollPx = next
                }
                return Offset.Zero
            }
        }
    }

    // 收束态切段后保持收束，直到当前列表滚回顶部。
    var keepCollapsed by remember { mutableStateOf(false) }
    // 解除保持的过渡中：占位跟着进度一起长回来（收束态下占位是收掉的）。
    var releasing by remember { mutableStateOf(false) }
    // 这次的进度变化是离散事件（切段 / 解除保持）而不是滚动：补一段过渡，否则直接贴到新值。
    var discrete by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val target = if (keepCollapsed) 1f else
        ((if (history) historyScrollPx else workflowScrollPx) / collapseDistancePx).coerceIn(0f, 1f)

    LaunchedEffect(history) {
        var previous = if (history) historyScrollPx else workflowScrollPx
        snapshotFlow { if (history) historyScrollPx else workflowScrollPx }.collect { px ->
            if (keepCollapsed && previous > 0f && px <= 0f) {
                // 保持收束期间滚回了顶部：解除保持，控件与占位一起补一段过渡。
                discrete = true
                releasing = true
                keepCollapsed = false
            }
            previous = px
        }
    }
    LaunchedEffect(target, history) {
        if (discrete) {
            discrete = false
            progress.animateTo(target, tween(ElementMotion.REVEAL_MS))
            releasing = false
        } else {
            releasing = false
            progress.snapTo(target)
        }
    }

    val onSelect: (Boolean) -> Unit = { wantHistory ->
        if (wantHistory != history) {
            keepCollapsed = progress.value >= 0.999f
            releasing = false
            discrete = true
            onSelectHistory(wantHistory)
        }
    }

    // 列表顶部给控件留的占位比例：平时整段留着；保持收束期间收掉（首条顶到顶栏下面，不留空条），
    // 解除保持时跟着进度一起长回来。
    val slotFraction = when {
        keepCollapsed -> 0f
        releasing -> 1f - progress.value
        else -> 1f
    }

    Box(Modifier.fillMaxSize().nestedScroll(scrollTracker)) {
        // 记住：收束过程中本页每帧重组，不能每帧给列表换一份新的留白对象。
        val listPadding = remember(contentPadding, slotHeight, slotFraction) {
            PaddingValues(top = contentPadding.calculateTopPadding() + slotHeight * slotFraction)
        }
        if (history) {
            WorkflowAllRunsContent(
                sessionJson, owner, repo, branch, refreshTick, onOpenRun,
                state = historyState,
                contentPadding = listPadding,
            )
        } else {
            WorkflowListContent(
                sessionJson, owner, repo, branch, refreshTick,
                onItemClick = onOpenWorkflow,
                onLongPress = onLongPressWorkflow,
                state = workflowState,
                contentPadding = listPadding,
            )
        }
        WorkflowTabSwitch(
            progress = progress.value,
            history = history,
            onSelect = onSelect,
            topInset = contentPadding.calculateTopPadding(),
            headerTop = -pageTopOffset,
            rowHeight = rowHeight,
            labelSizes = labelSizes,
        )
    }
}

/**
 * 分段卡的两种形态与它们之间的连续变形（[progress]：0 = 展开、1 = 收束）。
 *
 * - **展开态**：与列表行同一张面（16dp 外距 + 12dp 圆角 + 卡片阴影），两段等宽，选中块是蓝色胶囊。
 *   切换时胶囊用 `spring(ζ=0.72, stiffness=420)` 滑过去，不是"换哪段就给哪段描边"——
 *   后者切换时两块同时变色、没有方向感，读起来像"跳了一下"（用户原话「没有弹性动画，体感怪」）。
 *   文字颜色同步做 180ms 过渡（`ElementMotion.COLOR_MS` 同档），避免滑块到了而字还没过来。
 * - **收束态**：顶栏右上角的蓝色卡片按钮，与返回小卡同一行（[FloatCardRowHeight] 高、右缘取
 *   [PageHeaderPadding]），按钮上是当前所在段的名字。
 *
 * 变形是矩形插值：卡片从展开态矩形收到收束态矩形，蓝色块从「选中胶囊」涨到「整张按钮」，
 * 段名跟着蓝色块走 —— 看起来是选中块涨满卡片、卡片缩进角落。圆角 12 → 9dp 同步插值；
 * 两端各自用共享的 [CardShape] / [FloatCardShape]（阴影缓存按 shape 身份取，静止时命中）。
 *
 * 行高与按钮高都只定**下限**（[SegmentRowMinHeight] / [FloatCardRowHeight]）：按段名的实测尺寸算，
 * 系统字体放大后一起长高，不把文字切掉（`LargeTextLayoutTest` 钉着）。
 *
 * 控件浮在列表之上、不占布局：只有点击区接收触摸，滚动照常落到下面的列表。
 */
@Composable
private fun WorkflowTabSwitch(
    progress: Float,
    history: Boolean,
    onSelect: (Boolean) -> Unit,
    /** 展开态压在顶栏下面：顶栏让出的高度。 */
    topInset: Dp,
    /** 顶栏那一行的顶边（相对本页内容的顶边；有凭据横幅时为负）。 */
    headerTop: Dp,
    /** 一段的高度（只定下限）。 */
    rowHeight: Dp,
    /** 两段段名的实测尺寸（与 [rowHeight] 同一处量出）。 */
    labelSizes: List<DpSize>,
) {
    val p = progress.coerceIn(0f, 1f)
    val segments = listOf(R.string.label_run_history, R.string.label_workflows)
    val selected = if (history) 0 else 1
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 展开态：浮层卡（左右 16dp 外距、内外各 3dp），两段等宽。
        val expanded = SegmentRect(
            left = SegmentMargin,
            top = topInset + SegmentInset,
            right = maxWidth - SegmentMargin,
            bottom = topInset + SegmentInset * 3 + rowHeight,
        )
        val segmentWidth = (expanded.width - SegmentInset * 3) / 2
        fun segmentLeft(index: Int): Dp = expanded.left + SegmentInset + (segmentWidth + SegmentInset) * index

        // 收束态：顶栏右上角的蓝色卡片按钮，与返回小卡同一行。
        val labelSize = labelSizes[selected]
        val buttonHeight = maxOf(FloatCardRowHeight, labelSize.height + SegmentInset * 2)
        val buttonCenterY = headerTop + PageHeaderPadding.calculateTopPadding() + FloatCardRowHeight / 2
        val buttonRight = maxWidth - PageHeaderPadding.calculateEndPadding(LayoutDirection.Ltr)
        val collapsed = SegmentRect(
            left = buttonRight - labelSize.width - CollapsedButtonPadding * 2,
            top = buttonCenterY - buttonHeight / 2,
            right = buttonRight,
            bottom = buttonCenterY + buttonHeight / 2,
        )

        // 卡片：展开态矩形 → 收束态矩形。两端用共享的卡面（阴影命中缓存）；变形中尺寸每帧都变，走不缓存的那条。
        val card = lerpRect(expanded, collapsed, p)
        Box(
            Modifier
                .offset(card.left, card.top)
                .size(card.width, card.height)
                .then(
                    when {
                        p <= 0f -> Modifier.cardSurface(shape = CardShape)
                        p >= 1f -> Modifier.cardSurface(shape = FloatCardShape)
                        else -> Modifier.morphingCardSurface(shape = RoundedCornerShape(lerp(SegmentCardRadius, SegmentButtonRadius, p)))
                    },
                ),
        )

        // 展开态的点击区：两段各自一块（收束过半后交棒给蓝色块）。
        segments.indices.forEach { index ->
            Box(
                Modifier
                    .offset(segmentLeft(index), expanded.top + SegmentInset)
                    .size(segmentWidth, rowHeight)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(enabled = p < 0.5f) { onSelect(index == 0) },
            )
        }

        // 蓝色块：展开态是选中胶囊（切换时弹过去），收束态涨满整张按钮并接管点击。
        val pillOffset by animateDpAsState(
            targetValue = if (history) 0.dp else segmentWidth + SegmentInset,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
            label = "workflow-segment",
        )
        val blue = lerpRect(
            SegmentRect(
                left = expanded.left + SegmentInset + pillOffset,
                top = expanded.top + SegmentInset,
                right = expanded.left + SegmentInset + pillOffset + segmentWidth,
                bottom = expanded.bottom - SegmentInset,
            ),
            collapsed,
            p,
        )
        Box(
            Modifier
                .offset(blue.left, blue.top)
                .size(blue.width, blue.height)
                .clip(RoundedCornerShape(lerp(rowHeight / 2, SegmentButtonRadius, p)))
                .background(Primer.Blue500)
                .clickable(enabled = p >= 0.5f) { onSelect(!history) },
        )

        // 段名：展开态各在自己的段里，收束态都汇到按钮中心 —— 选中的那枚留在按钮上。
        segments.forEachIndexed { index, res ->
            val on = index == selected
            val color by animateColorAsState(
                targetValue = if (on) Color.White else Primer.TextSecondary,
                animationSpec = tween(ElementMotion.COLOR_MS),
                label = "workflow-segment-text",
            )
            // 未选中段随收束淡出；收束态下切换时两段交叉淡入淡出。
            val labelAlpha by animateFloatAsState(
                targetValue = if (on) 1f else (1f - p * 2.5f).coerceAtLeast(0f),
                animationSpec = tween(ElementMotion.COLOR_MS),
                label = "workflow-segment-alpha",
            )
            val centerX = lerp(segmentLeft(index) + segmentWidth / 2, collapsed.centerX, p)
            val centerY = lerp(expanded.top + SegmentInset + rowHeight / 2, collapsed.centerY, p)
            val size = labelSizes[index]
            Text(
                stringResource(res),
                modifier = Modifier
                    .offset(centerX - size.width / 2, centerY - size.height / 2)
                    .size(size)
                    .graphicsLayer { this.alpha = labelAlpha },
                fontSize = SegmentFontSize,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                color = color,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
