package com.branchbase.ui.home

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.branchbase.ui.search.SearchType
import com.branchbase.cache.PrefsJsonCache
import com.branchbase.R
import com.branchbase.cache.PageCache
import com.branchbase.cache.RepoPrefetcher
import com.branchbase.core.AccountStore
import com.branchbase.core.RustBridge
import com.branchbase.core.optNonNullString
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.BuildConfig
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.PageResumeEffect
import com.branchbase.ui.notification.MessageGuardian
import com.branchbase.messages.model.NotifList
import com.branchbase.messages.model.Notification
import com.branchbase.ui.notification.NotifSnapshot
import com.branchbase.ui.notification.reasonLabelResOf
import com.branchbase.ui.repository.RepoDeepLink
import com.branchbase.ui.theme.Avatar
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.PlaceholderSwap
import com.branchbase.uikit.theme.iconTap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import org.json.JSONObject

/* 卡片容器语言见 `ui/CardSurface.kt`（1.4.63 抽成共用：首页 + 常用仓库管理页）。 */

/**
 * 整行搜索的两个尺寸：顶距 10dp + 卡高 48dp。
 *
 * 两者之和 [HomeSearchRowHeight] 就是**折叠行程**：内容上抬多少像素，搜索行就让出多少像素
 * （见 [HomeScreen] 里的 `searchCollapseConnection`），所以行程必须等于这一行真实占的高度。
 */
private val HomeSearchRowTopPadding = 10.dp
private val HomeSearchRowMinHeight = 48.dp
private val HomeSearchRowHeight = HomeSearchRowTopPadding + HomeSearchRowMinHeight

/** 待处理的一路：这一路一共多少条 + 已解析出来的条目（两者同源同请求）。 */
internal data class TodoWay(val count: Int, val items: List<TodoItem>)

/**
 * 首页上一次**显示过**的数据（671）。
 *
 * 个人页是外层 `PageSwitcher` 的另一条路由：切过去时整个主界面（含首页）被移出组合，回来时首页是**从零重建**的 ——
 * `reposLoading` / `todoLoading` 初值都是 true，于是先出一屏骨架、取完数再换内容。
 * 670 真机基线（`.local-plan/baseline-670-ops.md`）：个人主页返回卡点按 45 次，首帧中位 143ms、1 秒内合计 204ms。
 *
 * 这里把上一次显示过的那一份留在内存里，重进时直接当初值用。几条边界：
 * - 按「账号桶 + 常用仓库的数据源」分键：换账号、或改了置顶，就不命中（退回骨架，不拿别的数据源的列表来显示）；
 * - 只在两栏都取完数之后才写 —— 首进还没取完时不能把「空」存成结论；
 * - 只在内存里，进程被杀就没了 —— 冷启动照旧从骨架开始。
 */
internal object HomeSnapshot {
    data class Data(
        val repos: List<RepoSummary>,
        val reposFailed: Boolean,
        val unread: TodoWay?,
        val review: TodoWay?,
        val assigned: TodoWay?,
        val runningTasks: List<com.branchbase.ui.task.TaskRecord>,
    )

    @Volatile private var last: Pair<String, Data>? = null

    fun read(key: String): Data? = last?.takeIf { it.first == key }?.second

    fun write(key: String, data: Data) { last = key to data }
}

/** 重进时「常用仓库」该不该从骨架开始（纯函数）：没有快照、或上一次是失败态（手里没数据）→ 骨架。 */
internal fun reposLoadingAtStart(snapshot: HomeSnapshot.Data?): Boolean = snapshot == null || snapshot.reposFailed

/** 重进时「待处理」该不该从骨架开始（纯函数）：没有快照、或三路一条都没取到 → 骨架。 */
internal fun todoLoadingAtStart(snapshot: HomeSnapshot.Data?): Boolean =
    snapshot == null || (snapshot.unread == null && snapshot.review == null && snapshot.assigned == null)

/** 通知 → 待处理条目（标题 / 原因码 / 仓库 / 编号 / 时间都已在快照里）。 */
private fun Notification.toTodoItem(): TodoItem = TodoItem(
    kind = TodoKind.NOTIFICATION,
    title = title,
    why = reason,
    repo = repoFullName,
    number = targetNumber ?: 0L,
    updatedAt = updatedAt,
    updatedAtMs = updatedAtMs,
)

/**
 * 首页。
 *
 * 结构：大标题 + 头像 / 整行搜索 / 待处理（条目）/ 进行中 / 我的工作 / 本机 / 常用仓库（清单）。
 *
 * 「待处理」是三路条目（通知 / 待我审查的 PR / 分配给我的议题）合并后按时间倒序取前 3 条，
 * 其余收成一行「还有 N 个…」；判定与合并都在模块的纯函数里，这里只接状态与取数。
 *
 * 「常用仓库」有两种形态：**没自定义过** → 接口顺序取前 5（与 1.1.7 一致）；
 * **自定义过** → 按用户在管理页点选的先后排（长按标题行或点右侧管理图标进入）。
 * 判定与排序都在 [FrequentRepoRules] 里（纯函数、有单测），这里只负责把状态接上。
 */
@Composable
fun HomeScreen(
    sessionJson: String,
    onProfileClick: () -> Unit,
    onSearchClick: () -> Unit,
    onRepoClick: (String) -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onEditFrequent: () -> Unit = {},
    /** 带预填查询词的站内搜索（「待我审查 / 分配给我」用；空词入口仍走 [onSearchClick]）。 */
    onOpenSearch: (String, SearchType) -> Unit = { _, _ -> },
    /** 待处理条目：按深链接进仓库页（PR 或 issue）。 */
    onOpenRepoDeepLink: (RepoDeepLink) -> Unit = {},
    /** 「本机 · 本地仓库」：个人页的本地仓库子页。 */
    onOpenLocalRepos: () -> Unit = {},
    /** 「我的工作 · 我的仓库」：个人页的仓库列表。 */
    onOpenMyRepos: () -> Unit = {},
    /** 「我的工作」跳进消息页顶栏轨道上的某个列表（应用它，不再落到搜索页）。 */
    onOpenNotifList: (NotifList) -> Unit = {},
) {
    val context = LocalContext.current
    val user = runCatching { JSONObject(sessionJson).getJSONObject("user") }.getOrNull()
    // login 兜底：session.user → 当前账号（多账号表）→ 占位
    val login = user?.optNonNullString("login")?.takeIf { it.isNotBlank() }
        ?: AccountStore.currentLogin(context).takeIf { it.isNotBlank() }
        ?: stringResource(R.string.label_user)
    val avatarUrl = user?.optNonNullString("avatar_url")?.takeIf { it.isNotBlank() }

    // 解析 token 与 host，用于拉取数据
    val token = runCatching { JSONObject(sessionJson).getJSONObject("token").optNonNullString("access_token") }.getOrNull() ?: ""
    val host = runCatching { JSONObject(sessionJson).optNonNullString("host", "github.com") }.getOrDefault("github.com")
    val scope = rememberCoroutineScope()

    // 置顶选择（本地、按账号）：`null` = 从没自定义过 → 走接口顺序。
    // 初始值在组合期读一次盘（prefs 已加载过，代价可忽略），effect 里每次回前台再重读。
    val bucket = remember(sessionJson, context) { frequentRepoBucket(context, sessionJson) }
    var pinned by remember(bucket) { mutableStateOf(FrequentRepoStore.selection(context, bucket)) }

    // 671：重进时直接用上一次显示过的数据（见 [HomeSnapshot]）；没有快照（首进 / 换账号 / 改了置顶）才从骨架开始。
    val snapshotKey = remember(bucket, pinned) { "$bucket|${FrequentRepoSource.cacheKeyFor(pinned)}" }
    val snapshot = remember(snapshotKey) { HomeSnapshot.read(snapshotKey) }

    var repos by remember { mutableStateOf(snapshot?.repos ?: emptyList()) }
    // 首轮取数完成前**不许**把「空」当成结论：旧实现直接看 `isEmpty()`，
    // 冷启动首帧会先写一句「暂无星标仓库」，0.94 s 后仓库卡才出现
    // （2026-12-05 录屏 228–237 帧）。骨架 vs 空态是两件事。
    var reposLoading by remember { mutableStateOf(reposLoadingAtStart(snapshot)) }
    // 首轮取数**失败且手里没有可显示的数据**：与「确实为空」是两件事（见 [homeListStateOf]）。
    // 475 之前失败也落「暂无…」，断网时首页会同时说「网络似乎不通」和「暂无最近活动」。
    var reposFailed by remember { mutableStateOf(snapshot?.reposFailed ?: false) }

    // 待处理三路：`null` = 这一路没取到（失败且手里没有已知条目）；计数与条目同源同请求。
    var unreadWay by remember { mutableStateOf(snapshot?.unread) }
    var reviewWay by remember { mutableStateOf(snapshot?.review) }
    var assignedWay by remember { mutableStateOf(snapshot?.assigned) }

    // 加载首页「常用仓库」这一栏的数据（先读缓存，再网络刷新）
    //
    // **两个数据源，看有没有置顶**（规则集中在 [FrequentRepoSource]，这里只是照它取数）：
    // - 没置顶过（或把置顶全取消）→ 默认态：星标（收藏）仓库，服务端按最近星标倒序，取前 5
    //   （[STARRED_RECENT_PATH]，与 1.1.8 及以前一致）；
    // - 置顶过 → 只显示常用仓库：候选集是「我能用的仓库」= 自己持有的 + 有权限/被协作的 +
    //   所属组织与团队里的（[MY_REPOS_PATH]），服务端按最近推送排序。
    // 两个源各有一份缓存键：共用键会让切源后第一帧拿错数据渲染（见 [FrequentRepoSource.cacheKeyFor]）。
    //
    // 这里没有 `refresh` 参数了：管理页出现之前，首页「常用仓库」右上角有个刷新按钮，
    // 走的是 `refresh = true`（跳过缓存直接联网）。现在那个位置换成了管理入口，
    // 而**回前台本来就会重新联网**（这个 effect 在「重新可见」时重跑），
    // 于是「跳缓存」这条路径再没有调用方 —— 留着它就是一段没人走的死代码。
    // 真要强制刷新：进管理页，那里右上角有刷新按钮。
    suspend fun loadRepos(): List<RepoSummary> {
        // 这一轮有没有拿到**可显示的数据**（缓存直出、回源成功都算）。失败不再静默成空态。
        // 671：重进时手里已经有上一次的数据（[HomeSnapshot]）—— 这一轮失败不该把能显示的列表换成「取不到」。
        var gotData = repos.isNotEmpty()
        try {
            val cacheKey = FrequentRepoSource.cacheKeyFor(pinned)
            // 大 JSON 缓存：文件读写与解析都不在主线程（417 起从 SharedPreferences 拆出）。
            // 新鲜（5 分钟内）就跳过网络；过期仍先直出，再回源覆盖。
            val cached = PrefsJsonCache.readEntry(context, cacheKey)
            if (cached != null) {
                repos = withContext(Dispatchers.Default) { parseRepoList(cached.json) }
                gotData = true
                if (PrefsJsonCache.isFresh(cached.savedAtMs, System.currentTimeMillis())) return repos
            }
            RustBridge.getJson(host, token, FrequentRepoSource.pathFor(pinned))?.let { json ->
                if (!json.startsWith("ERROR:")) {
                    repos = withContext(Dispatchers.Default) { parseRepoList(json) }
                    PrefsJsonCache.write(context, cacheKey, json)
                    gotData = true
                }
            }
            return repos
        } finally {
            reposLoading = false
            // 没有缓存、回源又失败 → 这一栏显示「暂时取不到 + 重试」，不是「暂无…」。
            reposFailed = !gotData
        }
    }

    // 待处理三路的状态在上面的 `unreadWay` / `reviewWay` / `assignedWay`。
    // 只在**首轮**取数期间为 true。之后每次回前台重算都不再置 true ——
    // 否则切一次 Tab 就闪一屏骨架，比「数字晚 100ms 更新」难受得多。
    var todoLoading by remember { mutableStateOf(todoLoadingAtStart(snapshot)) }
    var runningTasks by remember {
        mutableStateOf<List<com.branchbase.ui.task.TaskRecord>>(snapshot?.runningTasks ?: emptyList())
    }

    // 进行中任务：本地 Room，零网络请求。**跟着库走**（852）：会话在后台被结束（空闲自动结束、
    // 通知栏结束）、或从终端页返回，库里一变这里就重发 —— 以前只在「首页重新可见」时读一次，
    // 应用在后台待久了会一直显示早已结束的任务（2026-12-31 真机：两条会话 20:06 就已空闲自动结束，
    // 首页 20:58 还写着「运行中」）。
    //
    // 只在 Activity 处于 STARTED 时收集：退到后台不读库（与任务页同一个口径）；回前台重新收集时
    // Room 会先发一份当前值，所以不会停在后台期间的状态。账号变了（[bucket] 变）就重启收集。
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(bucket, context, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            com.branchbase.ui.task.TaskStore.observeRunning(context).collect { runningTasks = it }
        }
    }

    // 671：把这一份留给下一次重进（[HomeSnapshot]）。两栏都不在加载时才写 ——
    // 首进还没取完数时不能把「空」存成快照，否则下一次重进会拿它当结论。
    LaunchedEffect(
        snapshotKey, reposLoading, todoLoading, repos, reposFailed,
        unreadWay, reviewWay, assignedWay, runningTasks,
    ) {
        if (!reposLoading && !todoLoading) {
            HomeSnapshot.write(
                snapshotKey,
                HomeSnapshot.Data(repos, reposFailed, unreadWay, reviewWay, assignedWay, runningTasks),
            )
        }
    }

    // 待处理三路的缓存（TTL 5 分钟）由 `MessageGuardian` 自己持有（按 type 建 manager），
    // 479 起壳里不再另建一份。常用仓库走 PrefsJsonCache（文件 + 5 分钟 TTL），互不影响。

    /**
     * 搜索那一路（待我审查 / 分配给我）：**同一份缓存 JSON** 里读 `total_count` 与 `items` 前几条。
     *
     * 479 起取数交给 [MessageGuardian.fetchSearch]（与消息那一路**同口径**）：401 → 按账号单飞续期 →
     * 重试一次；回源失败用**过期缓存兜底**（**首页「重试」也兜底** —— 与通知那一路一致：首页宁可给旧数据，
     * 也不因为一次抖动把整块打进失败态）；每轮结局一行日志（tag 见 `MessageGuardian.LOG_TAG`）。
     *
     * 不新增请求：计数与条目走同一个 [PageCache] 键与 TTL（`PageCache.homeKey(name)` / 5 分钟）；
     * 未过期时守护直接返回缓存、一次网络都不发。
     */
    suspend fun loadSearchTodo(name: String, kind: TodoKind, query: String, force: Boolean): TodoWay? {
        val json = MessageGuardian.fetchSearch(
            context = context,
            host = host,
            token = token,
            query = query,
            key = PageCache.homeKey(name),
            type = PageCache.TYPE_HOME,
            force = force,
            // 首页三路一致：回源失败都允许过期兜底（含「重试」）；不兜底的只有消息页的手动刷新。
            staleOnFailure = true,
        ).json ?: return null
        val count = runCatching { JSONObject(json).optInt("total_count", 0) }.getOrNull() ?: return null
        val items = withContext(Dispatchers.Default) { parseTodoItems(json, kind) }
        return TodoWay(count, items)
    }

    /**
     * 通知那一路：交给 [MessageGuardian]（消息首屏取数的唯一入口），首页**不新增请求** ——
     * 它与消息页首屏共用同一个缓存键。
     *
     * 守护返回的 `source` 决定这一路的口径：**拿到了一份可下结论的数据**（快照 / 缓存 / 回源 /
     * 401 续期重试 / 过期兜底）就是「明确为空或有条目」；只是跳过或失败、且手里一条已知条目都没有，
     * 才算「这一路没取到」（`null`）—— 477 起失败不许冒充空态。
     */
    suspend fun loadUnreadTodo(force: Boolean): TodoWay? {
        val fetched = MessageGuardian.refreshFirstScreen(context, host, token, force)
        val unread = NotifSnapshot.value.filter { it.unread }
        if (!fetched.source.authoritative && unread.isEmpty()) return null
        return TodoWay(count = unread.size, items = unread.map { it.toTodoItem() })
    }

    /**
     * 待处理三路并行取数（失败各自为 `null`，互不影响）。
     *
     * 单独抽成函数，是为了让「失败态的重试」能只重跑这一段，不必连带重拉常用仓库。
     * 某一轮失败时**保留上一轮已知的条目**（`?: way`）—— 只有手里一条都没有才算没取到。
     *
     * @param force 「重试」按钮：三路都跳过缓存 / 开关 / 窗口 / 快照直奔回源
     *              （否则刚失败 5 秒内点重试只会再读一遍缓存；搜索两路在 5 分钟 TTL 内也一样）
     */
    suspend fun loadTodoCounts(force: Boolean = false) {
        coroutineScope {
            launch { unreadWay = loadUnreadTodo(force) ?: unreadWay }
            launch {
                reviewWay = loadSearchTodo("review", TodoKind.REVIEW, "review-requested:@me state:open type:pr", force)
                    ?: reviewWay
            }
            launch {
                assignedWay = loadSearchTodo("assigned", TodoKind.ASSIGNED, "assignee:@me state:open", force)
                    ?: assignedWay
            }
        }
        // M5：手动「重试」撞上限流退避窗口时三路**一个请求都不发**（尊重 `Retry-After`）——
        // 说清「约 N 秒后再试」，而不是让用户对着旧数字干点。
        if (force) {
            MessageGuardian.backoffRemainingSec()?.let {
                Toast.makeText(context, context.getString(R.string.error_messages_rate_limited, it), Toast.LENGTH_SHORT).show()
            }
        }
        todoLoading = false
    }

    // Tab 保活（`TabSwitcher` 不再销毁切走的页）⇒ `LaunchedEffect(Unit)` 一辈子只跑一次，
    // 计数会静默变旧。挂上「重新可见」的 effect：切回首页时重新校验一遍
    // （三路各自走缓存：TTL 内直接命中，不联网）。
    // 可见性只在 [PageResumeEffect] 的 effect 里读 —— 不再返回组合期状态，切页不会让首页重组。
    //
    // `sessionJson` 是键（478）：令牌续期 / 资料回写会换掉会话，**换完必须重跑一轮** ——
    // 之前没有这个键，冷启动时用过期令牌取数失败的那三路，在续期成功之后不会自己补回来。
    // 479 起三路都走 `MessageGuardian`：撞 401 的那一路自己会单飞续期后重试一次。
    PageResumeEffect(sessionJson) {
        // 阶段标记：首帧取数这一段（L2 缓存冷开 + 星标 13.8KB / 通知归档 12.3KB 的 JSON 解析）
        // 与启动慢帧的「等待」段同刻发生，但此前在日志里完全看不见（见 frame-perf-design.md §9）。
        //
        // ⚠️ **每个进程只打一次**。这里踩过两次：
        // 1.0.65 无条件打 —— 这个 effect 在每次「重新可见」时重跑，日志里
        // 它在 +20s / +22s / +27s 各出现一次；1.0.67 改成「首轮才打」，
        // 但那个首轮标记是 remember 出来的、页面一被重建就从 1 重来
        // （1.0.67 真机：+116s 又打了一次，那时用户在仓库页）。两次的后果一样：
        // 之后几帧的慢帧注脚变成「启动 ▸ …」，`^启动` 场景桶把它们算成启动帧。
        // 进程级的闸门不受页面生命周期影响，见 [Logger.startupOnce]。
        Logger.startupOnce("home-first-paint", "启动 ▸ 首页首帧取数（L2 缓存 + 星标/通知解析）")
        // 4 个互不依赖的请求并行（原来是串行：星标 → 活动 → 通知 → 评审 → 指派）
        //
        // `loaded` 是「这一轮真正拿到的仓库」：`repos` 是 state，effect 闭包读到的是**启动那一刻**
        // 的旧值，直接拿它做预加载会预热上一轮的那几个仓库。
        var loaded: List<RepoSummary> = emptyList()
        coroutineScope {
            launch { loaded = loadRepos() }
            // 待处理三路：并行取数（细节见 loadTodoCounts；失败各自为 null）
            launch { loadTodoCounts() }
        }
        // 进行中任务不在这里读：见上面跟着库走的那段（852）
        // 置顶选择每次回前台重读：管理页是点一下就写盘（没有保存按钮），
        // 而 Tab 保活时首页**不会被重建**（切回首页不重跑 remember），只在组合期读一次会读到旧值。
        // 键无变化时 `pinned` 的写回是同一个 List 实例，Compose 跳过重组，代价为零。
        pinned = FrequentRepoStore.selection(context, bucket)
        // 预加载：首页「常用仓库」首屏那几个仓库的详情，点进去直接命中缓存（计费网络下自动跳过）
        RepoPrefetcher.warmList(
            context = context,
            host = host,
            token = token,
            entries = FrequentRepoRules.visibleOnHome(loaded, pinned, key = { it.fullName }).map {
                it.fullName.substringBefore('/') to it.fullName.substringAfter('/', "")
            },
        )
    }

    // 首页实际要渲染的「常用仓库」（顺序 = 用户点选先后；没自定义过时 = 接口顺序前 5）
    val shownRepos = FrequentRepoRules.visibleOnHome(repos, pinned, key = { it.fullName })

    // 待处理：四态 + 折叠 + 条目合并（判定都在模块的纯函数里，这里只接状态）
    val todoState = todoStateOf(todoLoading, unreadWay?.items, reviewWay?.items, assignedWay?.items)
    val visibleTodo = todoVisibleItems(unreadWay?.items, reviewWay?.items, assignedWay?.items)
    val hiddenTodo = todoHiddenCounts(unreadWay?.count, reviewWay?.count, assignedWay?.count, visibleTodo)
    // 折叠记忆按账号（键 home_todo_collapsed，见 TodoFoldStore）；`null` = 没手动切过 → 走状态默认
    var todoRemembered by remember(bucket) { mutableStateOf(TodoFoldStore.collapsed(context, bucket)) }
    val todoFolded = todoCollapsed(todoState, todoRemembered)

    // 搜索行折叠：**内容上抬时搜索行先吃这段位移（1:1），吃完列表才开始滚**；下拉时反过来 ——
    // 列表先回到顶，剩下的位移才把搜索行放回来。折叠量是手势位移的函数，所以收缩跟手、不用补间。
    //
    // 折叠量只在这个连接里读写；读取点都在布局 / 绘制阶段（[HomeSearchRow] 的 `layout`、
    // [HomeCompactSearchCard] 的 `layout` + `graphicsLayer`），滚动时**零重组**。
    val searchRowHeightPx = with(LocalDensity.current) { HomeSearchRowHeight.roundToPx() }
    var searchCollapsedPx by remember { mutableFloatStateOf(0f) }
    val searchCollapseConnection = remember(searchRowHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f) return Offset.Zero
                val room = searchRowHeightPx - searchCollapsedPx
                if (room <= 0f) return Offset.Zero
                val consumed = (-available.y).coerceAtMost(room)
                searchCollapsedPx += consumed
                return Offset(0f, -consumed)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f || searchCollapsedPx <= 0f) return Offset.Zero
                val give = available.y.coerceAtMost(searchCollapsedPx)
                searchCollapsedPx -= give
                return Offset(0f, give)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary),
    ) {
        // 顶部：大标题 + 头像（收起态的 32dp 小搜索卡也落在这一行）+ 整行搜索（随内容上抬收进顶栏）
        HomeScaffold(
            login = login,
            avatarUrl = avatarUrl,
            searchProgress = { (searchCollapsedPx / searchRowHeightPx).coerceIn(0f, 1f) },
            onProfileClick = onProfileClick,
            onSearchClick = onSearchClick,
        ) { pv ->
            Column(Modifier.fillMaxSize()) {
                // 整行搜索排在顶栏下面（offset）：折叠机制不变 —— 内容上抬时它先收进顶栏；
                // 列表的视口从它下沿开始、顶部留出顶栏的高度，滚起来从顶栏小卡底下穿过去
                //
                // zIndex（664，真机反馈「灰色大搜索框点不进去」）：offset 只挪位置 —— 这一行的布局槽
                // 还在顶栏底下，列表的命中区从槽的下沿就开始，正好整段盖在挪下来的这一行上面；同层里
                // 后写的兄弟先测命中，滚动手势把这一行的点击整个吃掉。抬到列表之上，让它先测。
                HomeSearchRow(
                    collapsePx = { searchCollapsedPx },
                    onSearchClick = onSearchClick,
                    modifier = Modifier.zIndex(1f).offset(y = pv.calculateTopPadding()),
                )

                // 内容：待处理 → 进行中 → 我的工作 → 本机 → 常用仓库
                BranchbaseLazyColumn(
                    modifier = Modifier.fillMaxSize().nestedScroll(searchCollapseConnection),
                    contentPadding = pv,
                ) {
                // ① 待处理：需要你动手的（折叠头 + 展开体在同一个容器里，头就是原来的区块标题）
                item {
                    TodoGroup(
                        state = todoState,
                        collapsed = todoFolded,
                        unread = unreadWay?.count,
                        reviews = reviewWay?.count,
                        assigned = assignedWay?.count,
                        items = visibleTodo,
                        hidden = hiddenTodo,
                        onToggle = {
                            val next = !todoFolded
                            todoRemembered = next
                            TodoFoldStore.save(context, bucket, next)
                        },
                        onRetry = {
                            // 只重跑三路（不连带重拉常用仓库）；先置 loading 让展开体给骨架。
                            // 同时把本轮记忆钉成「展开」：加载中默认是折叠的，不这么做会把用户
                            // 刚点开的「重试」顺手收起来。只影响本轮会话，不改盘上的记忆。
                            todoRemembered = false
                            todoLoading = true
                            scope.launch { loadTodoCounts(force = true) }
                        },
                        onOpenNotifications = onOpenNotifications,
                        onOpenSearch = onOpenSearch,
                        onOpenItem = { item ->
                            when (item.kind) {
                                TodoKind.NOTIFICATION -> onOpenNotifications()
                                TodoKind.REVIEW, TodoKind.ASSIGNED -> {
                                    val owner = item.repo.substringBefore('/')
                                    val repo = item.repo.substringAfter('/')
                                    when {
                                        // 解析不出仓库 / 编号：退回那一路的预填搜索
                                        owner.isBlank() || repo.isBlank() || item.number <= 0L -> {
                                            val entry = if (item.kind == TodoKind.REVIEW) reviewSearchEntry() else assignedSearchEntry()
                                            onOpenSearch(entry.first, entry.second)
                                        }
                                        item.kind == TodoKind.REVIEW -> onOpenRepoDeepLink(RepoDeepLink(owner, repo, pullNumber = item.number))
                                        else -> onOpenRepoDeepLink(RepoDeepLink(owner, repo, issueNumber = item.number))
                                    }
                                }
                            }
                        },
                    )
                }

                // ② 进行中：本地任务（零网络）。与「待处理」共用无框分组容器；
                // 两块之间留 10dp，避免两个浅底块贴在一起。
                if (runningTasks.isNotEmpty()) {
                    item { Spacer(Modifier.height(10.dp)) }
                    item { RunningGroup(runningTasks) }
                }

                // ③ 我的工作：三行目的地
                item {
                    SectionHeader(
                        title = stringResource(R.string.label_my_work),
                        icon = BranchbaseIcons.Filled.Dashboard,
                        tint = TintRole.NEUTRAL,
                    )
                }
                item {
                    HomeGroupCard {
                        DestRow(BranchbaseIcons.Filled.RateReview, TintRole.SUCCESS, stringResource(R.string.label_awaiting_review_pr)) {
                            // 落到消息页轨道上的「待我审查 PR」列表（收件箱里现在还等我审批的 PR），不再跳搜索页
                            onOpenNotifList(NotifList.REVIEW_PR)
                        }
                        TodoDivider()
                        DestRow(BranchbaseIcons.Filled.Checklist, TintRole.WARNING, stringResource(R.string.label_assigned_issues)) {
                            // 落到消息页轨道上的「被分派给我的议题」列表（搜索 `assignee:@me type:issue state:open`，
                            // 与「待处理」里这一路同源），不再跳预填搜索页
                            onOpenNotifList(NotifList.ASSIGNED_ISSUE)
                        }
                        TodoDivider()
                        DestRow(BranchbaseIcons.Filled.Book, TintRole.ACCENT, stringResource(R.string.label_my_repos), onClick = onOpenMyRepos)
                    }
                }

                // ④ 本机：一行，单独一块（不另起小标题，靠 10dp 留白与卡片边界分组）
                item { Spacer(Modifier.height(10.dp)) }
                item {
                    HomeGroupCard {
                        DestRow(BranchbaseIcons.Filled.AccountTree, TintRole.DONE, stringResource(R.string.label_local_repos), onClick = onOpenLocalRepos)
                    }
                }

                // ⑤ 常用仓库（置顶过 = 只放用户选的常用仓库；没置顶过 = 收藏仓库最近 5 个）
                //
                // 图标：1.1.8 及以前这里是 Star。这一栏现在有**两种来源**（默认态是收藏仓库、
                // 置顶态是「我能用的仓库」），Star 只在默认态说得通、置顶态就是错的，
                // 所以用被整个 App 当作「仓库」的中性图标 Folder（个人页「仓库」tab 与仓库列表页都是它）。
                //
                // 右侧图标从「刷新」换成「管理」（Tune）：刷新在这个位置是冗余的 ——
                // 每次回到前台这个 effect 都会联网重拉仓库，刷新按钮只是让它早 0.1 秒；
                // 而「自定义置顶」没有别的入口。
                item {
                    SectionHeader(
                        title = stringResource(R.string.label_frequent_repos),
                        icon = BranchbaseIcons.Filled.Folder,
                        tint = TintRole.DONE,
                        onAction = onEditFrequent,
                        actionIcon = BranchbaseIcons.Filled.Tune,
                        actionLabel = stringResource(R.string.label_manage_frequent_repos),
                        onLongClick = onEditFrequent,
                    )
                }
                // 清单行整块装进一张卡（不再是每条一张卡）；四态都在这张卡里，容器不跳。
                item {
                    HomeGroupCard {
                        when (homeListStateOf(reposLoading, reposFailed, repos.isNotEmpty())) {
                            // 没缓存、回源又失败：给原因与出口，不冒充「暂无…」
                            HomeListState.Failed -> HomeListFailRow(
                                onRetry = {
                                    reposLoading = true
                                    scope.launch { loadRepos() }
                                },
                            )
                            // 是哪个源空了就说哪个源的话：默认态（收藏仓库为空）和「置顶了但候选集为空」不是一回事
                            HomeListState.Empty -> EmptyState(
                                stringResource(
                                    if (pinned.isNullOrEmpty()) R.string.state_no_starred_repos
                                    else R.string.state_no_my_repos,
                                ),
                            )
                            HomeListState.Loading, HomeListState.Ready -> PlaceholderSwap(
                                loading = reposLoading,
                                // 骨架不延迟：冷启动首帧就要是骨架（见 HomeListSkeleton 的注释）
                                skeletonDelayMs = 0L,
                                skeleton = { HomeListSkeleton(rows = 3, horizontalPadding = 12.dp) },
                                content = {
                                    if (shownRepos.isEmpty()) {
                                        // 勾过、但勾的那些都不在候选集里了（被移出协作者、组织权限变更、仓库转移）：空态 + 说明书。
                                        // **不要**在这里回落收藏仓库 —— 用户确实置顶了，静默换成另一份列表等于选择被无声覆盖；
                                        // 回落只发生在「一个都没置顶」（含把置顶全取消）时，规则见 [FrequentRepoSource]。
                                        EmptyState(stringResource(R.string.state_no_pinned_repos))
                                        EmptyState(stringResource(R.string.note_frequent_repos_empty_hint))
                                    } else {
                                        shownRepos.forEachIndexed { i, repo ->
                                            if (i > 0) TodoDivider()
                                            RepoListRow(repo, onClick = { onRepoClick(repo.fullName) })
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

/**
 * 首页的壳：统一顶栏（标题小卡）+ 头像（32dp，与小卡一行同高），浮在搜索行与列表之上、背后不画底色。
 *
 * 中间槽放的是**收起态的小搜索卡**（[HomeCompactSearchCard]）：整行搜索被内容顶进顶栏之后，
 * 它在这一行里长出来，与标题小卡、头像同高（32dp）。进度 0 时宽度为 0，顶栏与以前一样。
 * [content] 拿到顶栏让出的顶部留白。
 */
@Composable
private fun HomeScaffold(
    login: String,
    avatarUrl: String?,
    searchProgress: () -> Float,
    onProfileClick: () -> Unit,
    onSearchClick: () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    PageHeaderScaffold(
        title = stringResource(R.string.nav_home),
        center = {
            HomeCompactSearchCard(progress = searchProgress, onClick = onSearchClick)
        },
        actions = {
            // 终端命令行模拟（实验性）：只有 Beta 类通道的包带（`TERMINAL_ENABLED` 与 `:terminal` 依赖同进同出），
            // 正式版不画这枚图标 —— 能力缺席不留痕。
            if (BuildConfig.TERMINAL_ENABLED) {
                val context = LocalContext.current
                Icon(
                    BranchbaseIcons.Filled.Terminal,
                    contentDescription = stringResource(R.string.label_terminal),
                    tint = Primer.IconSecondary,
                    modifier = Modifier.size(24.dp).iconTap { openTerminal(context) },
                )
                Spacer(Modifier.width(8.dp))
            }
            // 头像（32dp 圆）—— 统一组件：本地缓存优先 + 按尺寸取图 + 首字母占位
            Avatar(
                url = avatarUrl,
                login = login,
                size = 32.dp,
                // 反馈必须是圆形：Avatar 内部的 clip 在调用方 modifier **之后**，
                // 直接传 clickable 会让水波纹溢成正方形（iconTap 把 clip 提到点击之前）
                modifier = Modifier.iconTap { onProfileClick() },
            )
        },
        content = content,
    )
}

/**
 * 打开终端页（`:terminal` 模块的 `TerminalActivity`），全屏盖在首页之上。
 *
 * 按**类名**启动：壳在编译期不依赖 `:terminal`，所以正式版不带这个模块时这段代码照样编得过；
 * 真缺了只会抛 `ActivityNotFoundException`（入口本身由 `TERMINAL_ENABLED` 挡住，正常不会出现），记一条日志。
 */
private fun openTerminal(context: Context) {
    runCatching {
        context.startActivity(Intent().setClassName(context, "com.branchbase.terminal.TerminalActivity"))
    }.onFailure {
        Logger.warn(LogCategory.UI_RENDER, "终端", "终端页启动失败：${it.javaClass.simpleName} ${it.message}")
    }
}

/**
 * 收起态的小搜索卡：**与标题小卡、头像同一行、同样 32dp 高**（[FloatCardRowHeight] / [FloatCardShape]）。
 *
 * 宽度吃满「首页」小卡与头像之间的空位（两侧各留 8dp，与顶栏其它卡距一致）；
 * 宽度与不透明度都跟着折叠进度走（0 → 1），进度在**布局与绘制阶段**读，滚动时零重组。
 * 卡面与搜索页那枚搜索卡同构：语义图标牌（蓝）+ 占位文案 13sp。
 */
@Composable
private fun HomeCompactSearchCard(progress: () -> Float, onClick: () -> Unit) {
    FloatingCardButton(
        onClick = onClick,
        modifier = Modifier
            .layout { measurable, constraints ->
                val p = progress().coerceIn(0f, 1f)
                val target = if (constraints.hasBoundedWidth) (constraints.maxWidth * p).roundToInt() else 0
                val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = target))
                layout(target, placeable.height) { placeable.place(0, 0) }
            }
            // 卡面自己也要吃满这段宽度：只给上限的话，卡会按内容收缩、右边留一条空白带
            .fillMaxWidth()
            .graphicsLayer { alpha = progress().coerceIn(0f, 1f) },
        shape = FloatCardShape,
        level = CardShadowLevel.Subtle,
        contentPadding = PaddingValues(horizontal = 9.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(FloatCardRowHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintChip(BranchbaseIcons.Filled.Search, role = TintRole.ACCENT, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
            Spacer(Modifier.width(7.dp))
            Text(
                stringResource(R.string.hint_search_github),
                fontSize = 13.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 整行搜索入口：48dp、圆角 12dp、中性填充底、占位 15sp（不再像一个列表行）。
 *
 * 折叠：`collapsePx` 是「已经被内容顶上去多少像素」。容器高度 = 整行高度 − 折叠量，
 * 内容**跟着底边一起往上走**（被内容顶着滑进顶栏下面），容器按自己的边界裁切；
 * 同时整体按进度淡出，末段只剩一条细边时不至于像被硬切。
 * 折叠量在布局 / 绘制阶段读，滚动时零重组。
 */
@Composable
private fun HomeSearchRow(collapsePx: () -> Float, onSearchClick: () -> Unit, modifier: Modifier = Modifier) {
    val fullPx = with(LocalDensity.current) { HomeSearchRowHeight.roundToPx() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .graphicsLayer { alpha = 1f - (collapsePx() / fullPx).coerceIn(0f, 1f) }
            .layout { measurable, constraints ->
                val shown = (fullPx - collapsePx()).roundToInt().coerceIn(0, fullPx)
                // 内容按**整行**量（不压扁），只把容器收矮并裁掉上半
                val placeable = measurable.measure(constraints)
                layout(placeable.width, shown) { placeable.place(0, shown - placeable.height) }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = HomeSearchRowTopPadding)
                .heightIn(min = HomeSearchRowMinHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(Primer.Gray100)
                .clickable { onSearchClick() }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                BranchbaseIcons.Filled.Search,
                contentDescription = stringResource(R.string.action_search),
                tint = Primer.IconSecondary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.hint_search_github), fontSize = 15.sp, color = Primer.TextTertiary)
        }
    }
}

/**
 * 首页分区容器：**中性白面 + 4dp 阴影、圆角 12dp**（与 [RepoCard] 同一套，见 `ui/CardSurface.kt`）。
 *
 * 「待处理」与「进行中」共用同一套容器语言 —— 两块并排时不能一个是无框分组、
 * 一个是 1dp 纯黑描边卡片（浅色板里 `BorderEmphasis` 就是纯黑，是页面上最重的线）。
 * 头部与展开体之间、行与行之间都用同一条 `TodoDivider()`。
 *
 * 2026-11-27：`Gray100` 灰底换成白面 + 阴影。灰底在浅色下是「一块被染灰的白」，
 * 分组全靠明度硬造，比同层级的内容还重；白面 + 阴影才是更轻的分组方式。
 * 深色下阴影不可见，分组由 `canvasSubtle`（#161B22）与 canvas（#0D1117）的明度差承担。
 */
@Composable
private fun HomeGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .cardSurface(),
        content = content,
    )
}

/**
 * 待处理分组：**折叠头 + 展开体在同一个容器里**，头就是原来的区块标题。
 *
 * 展开体是三路条目合并后按时间倒序的前 3 条（[items]），其余按路计数收成一行（[hidden]）。
 * 四态与折叠判定都在模块的纯函数里；这里只把状态画出来。
 */
@Composable
private fun TodoGroup(
    state: TodoState,
    collapsed: Boolean,
    unread: Int?,
    reviews: Int?,
    assigned: Int?,
    items: List<TodoItem>,
    hidden: List<Pair<TodoKind, Int>>,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSearch: (String, SearchType) -> Unit,
    onOpenItem: (TodoItem) -> Unit,
) {
    HomeGroupCard {
        TodoHead(
            state = state,
            collapsed = collapsed,
            unread = unread,
            reviews = reviews,
            assigned = assigned,
            onToggle = onToggle,
        )
        AnimatedVisibility(
            visible = !collapsed,
            enter = expandVertically(
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = tween(120)),
            exit = shrinkVertically(animationSpec = tween(260)) + fadeOut(animationSpec = tween(150)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                // 头与展开体之间也要一条：否则「标题 + 条目」读起来像一段连续文本，
                // 而不是「一个可折叠的块」。
                TodoDivider()
                when (state) {
                    TodoState.Failed -> TodoFailRow(onRetry)
                    TodoState.Empty -> Unit
                    TodoState.Loading, TodoState.Ready -> PlaceholderSwap(
                        loading = state == TodoState.Loading,
                        skeletonDelayMs = 0L,
                        skeleton = { TodoSkeleton() },
                        content = {
                            items.forEachIndexed { i, item ->
                                if (i > 0) TodoDivider()
                                TodoItemRow(
                                    item = item,
                                    whyText = stringResource(reasonLabelResOf(item.why)),
                                    onClick = { onOpenItem(item) },
                                )
                            }
                            if (hidden.isNotEmpty()) {
                                if (items.isNotEmpty()) TodoDivider()
                                TodoMoreRow(
                                    hidden = hidden,
                                    onOpenNotifications = onOpenNotifications,
                                    onOpenSearch = onOpenSearch,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

/** 收起的那几路：44dp 一行「还有 N 个…」，点它落到第一路的去处。 */
@Composable
private fun TodoMoreRow(
    hidden: List<Pair<TodoKind, Int>>,
    onOpenNotifications: () -> Unit,
    onOpenSearch: (String, SearchType) -> Unit,
) {
    val separator = stringResource(R.string.home_todo_more_separator)
    // 先逐路取文案（`map` 是内联的，可以调 @Composable），再拼：joinToString 的 lambda 不是组合上下文。
    val parts = hidden.map { (kind, n) ->
        when (kind) {
            TodoKind.NOTIFICATION -> pluralStringResource(R.plurals.home_todo_more_notifications, n, n)
            TodoKind.REVIEW -> pluralStringResource(R.plurals.home_todo_more_reviews, n, n)
            TodoKind.ASSIGNED -> pluralStringResource(R.plurals.home_todo_more_assigned, n, n)
        }
    }
    val text = parts.joinToString(separator)
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable {
                when (hidden.first().first) {
                    TodoKind.NOTIFICATION -> onOpenNotifications()
                    TodoKind.REVIEW -> {
                        val entry = reviewSearchEntry()
                        onOpenSearch(entry.first, entry.second)
                    }
                    TodoKind.ASSIGNED -> {
                        val entry = assignedSearchEntry()
                        onOpenSearch(entry.first, entry.second)
                    }
                }
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.home_todo_more_prefix, text),
            fontSize = 13.sp,
            color = Primer.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            BranchbaseIcons.Filled.ChevronRight,
            contentDescription = null,
            tint = Primer.IconSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * 折叠头：铃铛 + 「待处理」+ 摘要 + 箭头。
 *
 * 摘要承担状态（N 项待办 / 都处理完了 / 读取中… / 暂时取不到），折叠时它是唯一信息，
 * 所以数字用 `TextPrimary` 加粗、短语用 `TextTertiary`——两者都能读出来，但轻重不同。
 *
 * 读屏：整行是一个 `Role.Button` 节点，带 `expanded` 语义与「展开/收起」动作标签，
 * TalkBack 会念「待处理，1 项待办，已折叠，双击展开」。
 */
@Composable
private fun TodoHead(
    state: TodoState,
    collapsed: Boolean,
    unread: Int?,
    reviews: Int?,
    assigned: Int?,
    onToggle: () -> Unit,
) {
    val actionLabel = stringResource(if (collapsed) R.string.home_todo_expand else R.string.home_todo_collapse)
    // Compose 1.10.3 的 SemanticsProperties 里**没有** `expanded`，可用的等价物是
    // `stateDescription`（读屏念「已折叠/已展开」）+ `expand`/`collapse` 动作（读屏菜单里可触发）。
    val stateText = stringResource(
        if (collapsed) R.string.home_todo_state_collapsed else R.string.home_todo_state_expanded,
    )
    val chevron by animateFloatAsState(
        targetValue = if (collapsed) -90f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
        label = "todo-chevron",
    )
    val summary = when (state) {
        TodoState.Loading -> stringResource(R.string.home_todo_loading)
        TodoState.Empty -> stringResource(R.string.home_todo_empty)
        TodoState.Failed -> stringResource(R.string.home_todo_failed)
        TodoState.Ready -> {
            val n = todoSummaryCount(unread, reviews, assigned)
            pluralStringResource(R.plurals.home_todo_pending, n, n)
        }
    }
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(onClickLabel = actionLabel) { onToggle() }
            .semantics {
                stateDescription = stateText
                if (collapsed) {
                    expand(actionLabel) { onToggle(); true }
                } else {
                    collapse(actionLabel) { onToggle(); true }
                }
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.Notifications, TintRole.WARNING)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.label_todo), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
        Spacer(Modifier.weight(1f))
        Text(
            summary,
            fontSize = 13.sp,
            color = Primer.TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            BranchbaseIcons.Filled.ExpandMore,
            contentDescription = null,
            tint = Primer.IconSecondary,
            modifier = Modifier.size(16.dp).rotate(chevron),
        )
    }
}

/**
 * 目的地行（我的工作 / 本机）：22dp 图标牌 + 名称 15sp + 箭头，48dp。
 */
@Composable
private fun DestRow(
    icon: ImageVector,
    tint: TintRole,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(icon, tint)
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            fontSize = 15.sp,
            color = Primer.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            BranchbaseIcons.Filled.ChevronRight,
            contentDescription = null,
            tint = Primer.IconSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * 卡内分隔线（折叠头与展开体之间、展开体各行之间）。
 *
 * 2026-11-27：`BorderEmphasis × 40%` 换成 `Primer.Border`。
 * `BorderEmphasis` 在浅色板里是**纯黑**，压在原本的灰底上 40% 刚好；卡片换成白面之后，
 * 同样一条线成了整页对比度最高的东西 —— 用户第一眼看到的就是它，而不是「待处理」这几个字。
 * 描边色（#BFC1C9 / 深色 #30363D）才是"分组"该有的重量：看得见，但不抢读。
 */
@Composable
private fun TodoDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Primer.Border))
}

/** 取数中：3 行骨架，行高照实（44dp），取数完成前后不跳。 */
@Composable
private fun TodoSkeleton() {
    repeat(3) { index ->
        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(Primer.Gray150))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(92.dp).height(11.dp).clip(RoundedCornerShape(3.dp)).background(Primer.Gray150))
        }
        if (index < 2) TodoDivider()
    }
}

/**
 * 取数失败：**不冒充空态**。
 *
 * 摘要已经说了「暂时取不到」，这里给原因与出口（重试只重跑计数，不连带重拉星标与活动）。
 * 这一态会被 [todoCollapsed] 强制展开 —— 把唯一的恢复入口藏在折叠里，等于让用户没有出路。
 */
@Composable
private fun TodoFailRow(onRetry: () -> Unit) = HomeFailRow(
    title = stringResource(R.string.home_todo_failed),
    hint = stringResource(R.string.home_todo_failed_hint),
    onRetry = onRetry,
)

/**
 * 「常用仓库 / 最近活动」两栏的失败行：同一套视觉，只是不带那句「数字可能不是最新的」
 * （那句话说给计数听，对列表不成立）。文案复用 [R.string.home_todo_failed]（「暂时取不到」）——
 * 首页三处失败态说同一句话，不为同一句字面量另起资源名（i18n 表以字面量为键）。
 */
@Composable
private fun HomeListFailRow(onRetry: () -> Unit) = HomeFailRow(
    title = stringResource(R.string.home_todo_failed),
    onRetry = onRetry,
)

/** 失败行本体：警示图标 + 一句话（+ 可选原因）+ 重试。首页三处失败态共用。 */
@Composable
private fun HomeFailRow(title: String, hint: String? = null, onRetry: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(BranchbaseIcons.Filled.Warning, contentDescription = null, tint = Primer.Red500, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextSecondary,
            )
            if (hint != null) {
                Text(
                    hint,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = Primer.TextTertiary,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.action_retry),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.Link,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, Primer.Border, RoundedCornerShape(6.dp))
                .clickable { onRetry() }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

/**
 * 进行中分组（数据来自本地 TaskStore，零网络）。
 *
 * 与「待处理」同一套容器：浅底、无描边、44dp 头 + 分隔线。区别只有两点 ——
 * 头不可点（最多 3 条，收起没有收益，所以不给箭头），行高由内容决定（有进度条与详情）。
 */
@Composable
private fun RunningGroup(tasks: List<com.branchbase.ui.task.TaskRecord>) {
    val shown = tasks.take(3)
    HomeGroupCard {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(BranchbaseIcons.Filled.Timeline, contentDescription = null, tint = Primer.IconPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.label_in_progress),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
            )
        }
        TodoDivider()
        shown.forEachIndexed { index, t ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t.title,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextPrimary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (t.progress in 0..100) "${t.progress}%" else stringResource(R.string.label_running),
                        fontSize = 12.sp,
                        color = Primer.Blue500,
                    )
                }
                if (t.progress in 0..100) {
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Primer.Gray150),
                    ) {
                        Box(
                            Modifier.fillMaxWidth(t.progress / 100f).height(5.dp)
                                .clip(RoundedCornerShape(3.dp)).background(Primer.Blue500),
                        )
                    }
                }
                if (t.detail.isNotBlank()) {
                    Text(
                        t.detail,
                        fontSize = 11.sp,
                        color = Primer.TextTertiary,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            if (index < shown.lastIndex) TodoDivider()
        }
    }
}

/**
 * 区块标题（图标 + 文字 + 可选右侧操作 + 可选长按）。
 *
 * `onLongClick` 目前只有「常用仓库」用（长按 = 进自定义置顶页），并且**只挂在标题行**：
 * 需求明确说了「只让标题行长按」，卡片区要留给将来的「长按快捷操作」（打开仓库 /
 * 复制链接那类），现在把长按占掉的话以后就是两者的手势打架。
 *
 * 长按不配点击反馈：`indication = null` —— 点这一行本来什么都不做，
 * 给一个「有反馈但没反应」的水波纹比没有反馈更让人困惑。
 */
@Composable
private fun SectionHeader(
    title: String,
    icon: ImageVector,
    /** 区块图标的语义色：牌底由它派生（同色 12%），调用处不传色值。 */
    tint: TintRole,
    onAction: (() -> Unit)? = null,
    actionIcon: ImageVector = BranchbaseIcons.Filled.Refresh,
    actionLabel: String = stringResource(R.string.action_refresh),
    onLongClick: (() -> Unit)? = null,
) {
    val press = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp)
            .combinedClickable(
                interactionSource = press,
                indication = null,
                onClick = {},
                onLongClick = onLongClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(icon, tint)
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
        Spacer(Modifier.weight(1f))
        if (onAction != null) {
            Icon(
                actionIcon,
                contentDescription = actionLabel,
                tint = Primer.IconSecondary,
                modifier = Modifier.size(18.dp).iconTap { onAction() },
            )
        }
    }
}

/**
 * 常用仓库清单行：owner 12sp + name 15sp SemiBold + 右侧语言色点与星数。
 *
 * 不再是每条一张卡（整块装进一张卡，行与行之间一条分隔线）；名称用 `TextPrimary`，不用链接蓝。
 */
@Composable
private fun RepoListRow(repo: RepoSummary, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                repo.fullName.substringBefore('/'),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    repo.fullName.substringAfter('/'),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                RepoBadges(repo)
            }
        }
        Spacer(Modifier.width(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repo.language?.let { lang ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(langColor(lang)))
                    Spacer(Modifier.width(4.dp))
                    Text(lang, fontSize = 12.sp, color = Primer.TextSecondary, maxLines = 1)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    BranchbaseIcons.Filled.Star,
                    contentDescription = stringResource(R.string.label_stars),
                    tint = Primer.IconSecondary,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(repo.stars, fontSize = 12.sp, color = Primer.TextSecondary, maxLines = 1)
            }
        }
    }
}

/**
 * 首页列表骨架（常用仓库清单用）。
 *
 * 只在**首轮取数**期间出现：旧实现拿 `isEmpty()` 当判据，首帧先断言「暂无…」，
 * 数据回来再换成内容 —— 冷启动那 0.94 s 是一句假话（2026-12-05 录屏 228–237 帧）。
 * 与 `TodoSkeleton` 同一套 22dp 图标牌 + 两行条，尺寸对齐行卡，数据到达时不跳。
 */
@Composable
private fun HomeListSkeleton(rows: Int, horizontalPadding: Dp = 16.dp) {
    repeat(rows) { index ->
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(Primer.Gray150))
            Spacer(Modifier.width(10.dp))
            Column {
                Box(Modifier.width(150.dp).height(11.dp).clip(RoundedCornerShape(3.dp)).background(Primer.Gray150))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.width(92.dp).height(9.dp).clip(RoundedCornerShape(3.dp)).background(Primer.Gray150))
            }
        }
        if (index < rows - 1) {
            Box(Modifier.fillMaxWidth().height(1.dp).padding(horizontal = horizontalPadding).background(Primer.Gray100))
        }
    }
}

/** 空态 */
@Composable
private fun EmptyState(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Primer.TextTertiary, fontSize = 13.sp)
    }
}
