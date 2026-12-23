package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.branchbase.R
import com.branchbase.browse.res
import com.branchbase.cache.ListCache
import com.branchbase.cache.PreloadStore
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.RustBridge
import com.branchbase.core.encodePath
import com.branchbase.core.encodeRef
import com.branchbase.core.engineErrorStatus
import com.branchbase.core.engineErrorText
import com.branchbase.core.optNonNullString
import com.branchbase.uikit.LocalizedText
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.ui.decision.FeedbackLine
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.PageResumeEffect
import com.branchbase.ui.profile.CommitMode
import com.branchbase.ui.profile.CommitModeStore
import com.branchbase.ui.profile.commitMode
import com.branchbase.theme.Primer
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject

// ── 通用 ──

/**
 * 用**覆盖令牌**重建会话 JSON（私有仓库「用访问令牌打开」用）。
 *
 * 子页面各自解析自己那份 `sessionJson`，所以只要在仓库页这一层换掉传下去的那份，
 * **子页面零改动**；解析失败时原样返回（宁可不变，也不要造一份坏会话）。
 */
internal fun sessionWithToken(sessionJson: String, token: String): String = runCatching {
    val o = JSONObject(sessionJson)
    val t = o.optJSONObject("token") ?: JSONObject()
    t.put("access_token", token)
    o.put("token", t)
    o.toString()
}.getOrDefault(sessionJson)

internal fun sessionInfo(sessionJson: String): Triple<String, String, String> {
    val s = runCatching { JSONObject(sessionJson) }.getOrNull()
    return Triple(
        s?.optNonNullString("host", "github.com") ?: "github.com",
        s?.optJSONObject("token")?.optNonNullString("access_token").orEmpty(),
        s?.optJSONObject("user")?.optNonNullString("login").orEmpty(),
    )
}

/**
 * 仓库打不开时的**出路**：由仓库页提供、失败卡消费。
 *
 * 为什么用 CompositionLocal 而不是加参数：`ListError` 有 6 个调用点（代码/议题/拉取请求/提交/工作流/发布），
 * 把 3 个回调一路穿下去会改 6 个函数签名；而出路只跟「当前在哪个仓库」有关，天然是环境。
 * （`navigation` 包的 `LocalPageActive` 是同一个套路。）
 */
internal data class RepoAccessActions(
    /** 打开访问令牌输入页（PAT 重试）。 */
    val useToken: () -> Unit,
    /** 去建一个带 repo 权限的新令牌（浏览器）。 */
    val reauth: () -> Unit,
    /** 在浏览器里打开这个仓库。 */
    val openInBrowser: () -> Unit,
    /** 探测当前令牌**已授予**的 scopes（拿不到返回 null）。只在失败卡真的要用时才调用。 */
    val probeScopes: suspend () -> String?,
    /**
     * 账号在这个仓库上被拒（404/403）时回调一次（同一 message 只报一次）。
     *
     * 仓库页据此决定**要不要回退到仓库级凭据**（规则：账号优先，打不开才回退）——
     * 判定放在仓库页，失败卡只负责「如实上报」。
     */
    val onAccessDenied: (String) -> Unit,
)

internal val LocalRepoAccessActions = androidx.compose.runtime.staticCompositionLocalOf<RepoAccessActions?> { null }

/** 失败态 + 重试按钮（对应原型「失败」态，与「空态」区分） */
@Composable
internal fun ListError(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.error_load_failed), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
        Spacer(Modifier.height(4.dp))
        // 显示边界：`message` 是引擎/网络的原始错误串（`HTTP 404: …` / 中文 / 稳定码），
        // 在渲染这一帧翻成当前界面语言 —— 上一层的逻辑（日志、onAccessDenied）仍然拿原文。
        Text(
            engineErrorText(LocalContext.current, message) ?: message,
            fontSize = 12.sp,
            color = Primer.TextTertiary,
        )

        // 打不开仓库（404/403）时给「解释 + 出路」：只给原始错误串，用户只能猜
        val actions = LocalRepoAccessActions.current
        val hintText = repoAccessHint(message)
        if (hintText != null && actions != null) {
            val context = LocalContext.current
            val hint = hintText.resolve(context)
            var scopeLine by remember(message) { mutableStateOf<LocalizedText?>(null) }
            LaunchedEffect(message) {
                // 上报一次：账号在这个仓库上被拒 —— 仓库页可能因此回退到仓库级凭据
                actions.onAccessDenied(message)
                // 探测一次令牌权限（失败/细粒度令牌拿不到 → 不额外说明）
                scopeLine = scopeVerdictLine(scopeVerdict(actions.probeScopes()))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                hint,
                fontSize = 12.sp,
                color = Primer.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            scopeLine?.let {
                Spacer(Modifier.height(4.dp))
                Text(
                    it.resolve(context),
                    fontSize = 12.sp,
                    color = Primer.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccessAction(stringResource(R.string.action_open_with_token_short), primary = true) { actions.useToken() }
                AccessAction(stringResource(R.string.action_create_repo_token)) { actions.reauth() }
                AccessAction(stringResource(R.string.action_open_in_browser)) { actions.openInBrowser() }
            }
            Spacer(Modifier.height(12.dp))
        } else {
            Spacer(Modifier.height(12.dp))
        }

        Box(
            Modifier.clip(CircleShape).background(Primer.Blue500).clickable { onRetry() }.padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.action_retry), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

/**
 * ISO-8601 UTC → 相对时间（壳侧形态：资源 ID + 参数）。
 *
 * 逻辑的真源在 `:feature-browse` 的 `relativeTimeOf`（versionCode 458 / B6b 起）：模块里的行卡
 * 自己算相对时间并读键；壳里还需要「资源 ID + 参数」这个形态的调用点（详情页把它作为参数注入
 * 模块的页面、凭据页把它嵌进另一句话里）走这一层薄封装 —— 它只做键 → 壳资源的映射。
 */
internal fun shortTime(iso: String): LocalizedText = when (val t = relativeTimeOf(iso)) {
    RelativeTime.JustNow -> LocalizedText(R.string.relative_just_now)
    is RelativeTime.Plural -> LocalizedText.plural(t.key.res(), t.quantity, t.args)
    is RelativeTime.Raw -> LocalizedText(raw = t.iso)
}

/**
 * `stateColor` 已随 PR 详情页头在 versionCode 455 / B5b 函数级拆到 `:feature-browse` 的
 * `StateColor.kt`（包名与签名不变，本文件的 3 处调用点一行未改）。
 */

/** 将 markdown 正文渲染为 HTML（POST /markdown），套 markdown-body 供 WebView 渲染。 */
internal suspend fun markdownToHtml(
    host: String,
    token: String,
    markdown: String,
): String? {
    val html = RustBridge.renderMarkdown(host, token, markdown) ?: return null
    if (html.startsWith("ERROR:")) return null
    // renderMarkdown 返回的 HTML 无 markdown-body 包装，补一层以复用 WebView 的 CSS
    return "<div class=\"markdown-body\">$html</div>"
}

// ── 代码（文件树，两级导航） ──

/** 代码页文件树的日志锚点（登记在 `ui/log/Logging.kt` 的 `LOG_ANCHORS`，导出包的 report.md 会带上） */
internal const val FILE_TREE_LOG_TAG = "代码页文件树"

/**
 * 插桩：把「这次列表的头几项」写进日志。
 *
 * 排序规则（文件夹优先 / `.` 开头最前 / A→Z）是**只在真机上肉眼才看得出来**的那类改动 ——
 * 设备上 grep 这个锚点就能确认渲染顺序真的换过来了，不必逐目录截图比对；
 * 顺带记下项数与目录数：`0 项` 就是「目录空 or 取数失败」的第一手线索。
 */
private fun logFileTree(owner: String, repo: String, path: String, items: List<FileTreeItem>) {
    val at = if (path.isEmpty()) "$owner/$repo" else "$owner/$repo/$path"
    Logger.ui(
        "$FILE_TREE_LOG_TAG ▸ $at：${items.size} 项（目录 ${items.count { it.type == "dir" }}）· " +
            "顺序 ${items.take(6).joinToString(" / ") { it.name }}",
        FILE_TREE_LOG_TAG,
    )
}

@Composable
fun RepositoryCodeContent(
    sessionJson: String,
    owner: String,
    repo: String,
    branch: String? = null,
    refreshTick: Int = 0,
    // 目录状态由**宿主**持有（页面级）：返回键要按层级分派，而且打开文件会切到全屏文件页、
    // 这一支离开组合 —— 状态留在里面的话，从文件页回来就悄悄回到仓库根目录了。
    path: String,
    onNavigate: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    /** 零命中时点「创建」：把这条全新路径交给宿主开成新文件（此刻它还不存在于任何地方）。 */
    onCreateFile: (String) -> Unit = {},
    /**
     * 顶部那块**空顶栏**的高度（681）：不画任何东西，内容从它底下穿过。
     *
     * 路径条静止时紧跟在它下面；往下滚时路径条与列表一起从它底下穿过。
     */
    topBarHeight: Dp = 0.dp,
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ── 检索的树取决于提交模式 ──
    //
    // 单次提交 / 缓存提交以**远端**为基准；本地管理以**本地工作树**为基准（未提交、未跟踪的文件
    // 同样检索得到）。本地管理但盘上没有克隆时回落远端 —— 与顶栏「新建」同一条口径：不放一个
    // 点了必然失败的入口（此时也不给「创建」）。
    val modeRevision = CommitModeStore.revision
    val localMode = remember(modeRevision) { commitMode(context) == CommitMode.LOCAL_REPO }
    val repoDir = remember(owner, repo) { localRepoDir(context, owner, repo) }
    // null = 还没读到；首帧不能当「没有克隆」
    val cloned by produceState<Boolean?>(null, repoDir, refreshTick) {
        value = withContext(Dispatchers.IO) { File(repoDir, ".git").exists() }
    }
    val localTree = localMode && cloned == true
    val treeReady = !localMode || cloned != null

    // 缓存键先于状态声明：key 变化（切仓库/目录/分支/检索基准）时列表自动清空，
    // 避免新请求失败时静默显示上一页内容
    val cacheKey = ListCache.key(owner, repo, ListCache.PAGE_CODE, ListCache.codeParams(path, branch))
    var items by remember(cacheKey, localTree) { mutableStateOf<List<FileTreeItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }
    // 手动刷新 / 重试是「一次性强制」：refreshTick 是宿主自增的计数器，不是模式位。
    // 419 之前用 `refreshTick == 0` 判断，第一次写操作之后它就永远 > 0，缓存直出与 TTL 命中
    // 全部失效、每次重新可见都回源。这里只把「计数器变了」当成一次 force。
    val forceGate = remember { ListForceGate(refreshTick, retryTick) }

    // Tab 保活 ⇒ 切走再切回不会重跑这个 effect。把「重新可见」的 tick 加进键：
    // 回来时重新校验一次（cachedFirst 命中 L1 就是同帧、TTL 内不联网）。
    // ⚠️ 已有数据时**不置加载态** —— 否则这次重新校验会把列表换成 loading 闪一下。
    PageResumeEffect(owner, repo, path, branch, refreshTick, retryTick, localTree, treeReady) {
        if (!treeReady) return@PageResumeEffect
        val force = forceGate.consume(refreshTick, retryTick)
        if (items.isEmpty()) loading = true
        error = null
        // 本地工作树没有缓存可直出：每次重新可见都重读盘（文件页里刚保存 / 提交的东西回来就在）
        if (localTree) {
            when (val local = localTreeAt(repoDir, path)) {
                is LocalTree.Entries -> items = local.items
                LocalTree.NoRepo -> error = context.getString(R.string.error_local_repo_missing_clone)
                LocalTree.NoDir -> error = context.getString(R.string.error_local_dir_missing)
            }
            loading = false
            logFileTree(owner, repo, path, items)
            return@PageResumeEffect
        }
        // 只有「本次确实直出了缓存」才在回源失败时静默保留旧内容；否则照常报错
        var shownStale = false
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        // 目录与分支都会影响结果，两者都参与缓存键（codeParams 对 null 分支用空串占位）

        // ① 先直出缓存（含过期数据）：切目录/分支或重进页面立即有内容；手动刷新与重试时跳过
        if (!force) {
            ListCache.readCached(manager, cacheKey)?.let { cached ->
                val parsed = parseFileTree(cached.data)
                if (parsed.isNotEmpty() || cached.fresh) {
                    items = parsed
                    shownStale = !cached.fresh
                    loading = false
                }
                // TTL 内：直出后直接收工，不再发网络请求（419）
                if (cached.fresh) {
                    logFileTree(owner, repo, path, items)
                    return@PageResumeEffect
                }
            }
        }

        // ② 回源刷新
        val encoded = if (path.isEmpty()) "" else "/${encodePath(path)}"
        val ref = branch?.takeIf { it.isNotBlank() }?.let { b -> "?ref=${encodeRef(b)}" } ?: ""
        val json = RustBridge.getJson(host, token, "/repos/$owner/$repo/contents$encoded$ref")
        if (json == null || json.startsWith("ERROR:")) {
            if (!shownStale) error = loadFailure(context, context.getString(R.string.nav_code), json?.removePrefix("ERROR:"), owner, repo)
        } else {
            items = parseFileTree(json)
            ListCache.write(manager, cacheKey, json)
        }
        loading = false
        // 插桩：列表定下来之后再记一条 —— 两条路径（缓存直出 / 回源）只留**最终**这一个顺序，
        // 免得日志里出现两条互相矛盾的顺序、还得猜哪条上了屏。
        logFileTree(owner, repo, path, items)
    }

    // ── 每个条目最后一次提交的时间（文件树右列）──
    //
    // 远端：一个目录一次 GraphQL（[fetchTreeTimes]），与列表同一套口径 —— 先直出缓存、过期再回源、
    // 手动刷新时强制；本地管理：工作树里读不到提交时间，退而显示文件自己的修改时间。
    // 拿不到就留空：这一列是补充信息，不值得为它弹错误。
    var treeTimes by remember(cacheKey, localTree) { mutableStateOf<Map<String, Long>>(emptyMap()) }
    val timesGate = remember { ListForceGate(refreshTick, retryTick) }
    PageResumeEffect(owner, repo, path, branch, refreshTick, retryTick, localTree, treeReady, items.isNotEmpty()) {
        if (!treeReady || localTree || items.isEmpty()) return@PageResumeEffect
        val force = timesGate.consume(refreshTick, retryTick)
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        val timesKey = ListCache.key(owner, repo, ListCache.PAGE_CODE_TIMES, ListCache.codeParams(path, branch))
        // ① 先直出缓存（含过期数据）；手动刷新与重试时跳过
        if (!force) {
            ListCache.readCached(manager, timesKey)?.let { cached ->
                treeTimes = parseTreeTimes(cached.data)
                if (cached.fresh) return@PageResumeEffect
            }
        }
        // ② 回源：按名字取回这一层每个条目的最后一次提交时间
        val fetched = fetchTreeTimes(host, token, owner, repo, branch, path, items.map { it.name })
        if (fetched.isEmpty()) return@PageResumeEffect
        treeTimes = fetched
        ListCache.write(manager, timesKey, JSONObject(fetched).toString())
    }

    // ── 路径输入 / 列表匹配 ──
    //
    // 输入框的文本、档位与「解析到哪」是这一页的状态；解析要逐级取数，所以留在壳里
    // （模块只出纯函数 `drillStep` / `filterBySegment` 与那张路径条）。
    var focused by remember(owner, repo) { mutableStateOf(false) }
    var query by remember(owner, repo) { mutableStateOf(pathDisplay(path)) }
    var mode by remember(owner, repo) { mutableStateOf(PathMatchMode.STRICT) }
    var match by remember(owner, repo) { mutableStateOf<PathMatch?>(null) }
    var drill by remember(owner, repo) { mutableStateOf<Job?>(null) }
    /**
     * 整条输入零命中时对应的**全新路径**（给输入框右边的「创建」用）。
     *
     * 输入一变就先清空：解析是异步的，上一条输入的结论不能挂在下一条输入上。
     */
    var newPath by remember(owner, repo) { mutableStateOf<String?>(null) }
    // 下钻是异步的：协程里要比对的「当前目录」必须是最新那一帧的，否则会把同一目录再导航一次
    val currentPath by rememberUpdatedState(path)

    /** 某一层目录的条目（远端）：先读缓存（新鲜或过期都先用），没有再回源；取不到返回 null。 */
    suspend fun remoteEntriesAt(dir: String): List<FileTreeItem>? {
        val key = ListCache.key(owner, repo, ListCache.PAGE_CODE, ListCache.codeParams(dir, branch))
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        ListCache.readCached(manager, key)?.let { cached ->
            val parsed = parseFileTree(cached.data)
            if (parsed.isNotEmpty() || cached.fresh) return parsed
        }
        val encoded = if (dir.isEmpty()) "" else "/${encodePath(dir)}"
        val ref = branch?.takeIf { it.isNotBlank() }?.let { b -> "?ref=${encodeRef(b)}" } ?: ""
        val json = RustBridge.getJson(host, token, "/repos/$owner/$repo/contents$encoded$ref")
        if (json == null || json.startsWith("ERROR:")) return null
        ListCache.write(manager, key, json)
        return parseFileTree(json)
    }

    /** 某一层目录的条目：检索基准按模式选（本地管理读工作树，其余读远端）；取不到返回 null。 */
    suspend fun entriesAt(dir: String): List<FileTreeItem>? =
        if (localTree) localEntriesAt(repoDir, dir) else remoteEntriesAt(dir)

    /**
     * 把输入解析成「下钻到哪个目录 + 停在那一层时用哪一段过滤」：从仓库根起逐级取数，
     * 每一段唯一命中目录就进去（`drillStep`），否则停在那层。取不到数就整个作废（返回 null）——
     * 宁可停在原地，也不要把用户带进一个没取到内容的目录。
     */
    suspend fun resolve(text: String): PathMatch? {
        var dir = ""
        var rest = pathSegments(text)
        while (rest.isNotEmpty()) {
            val entries = entriesAt(dir) ?: return null
            when (val step = drillStep(entries, rest, mode)) {
                is DrillStep.Into -> {
                    dir = joinPath(dir, step.name)
                    rest = step.rest
                }
                is DrillStep.Stop -> return PathMatch(dir, step.segment)
                // 一格都没走进去（第一段在根就全不命中）⇒ 标记「什么都没命中」，由调用方决定不导航；
                // 整条输入零命中 ⇒ 顺带算出它对应的全新路径（只打到目录时为 null，不给创建入口）
                is DrillStep.None -> return PathMatch(
                    dir,
                    step.segment,
                    nothingMatched = dir.isEmpty(),
                    newPath = newPathOf(joinPath(dir, rest.joinToString("/"))),
                )
            }
        }
        return PathMatch(dir, null)
    }

    /** 输入变了：重新解析；解析出的目录与当前不同就自动下钻过去。 */
    fun onQueryChange(next: String) {
        query = next
        drill?.cancel()
        newPath = null
        // 空 = 不过滤、留在当前目录（不回到根）
        if (pathSegments(next).isEmpty()) {
            match = null
            return
        }
        drill = scope.launch {
            val result = resolve(next) ?: return@launch
            // 第一段在仓库根就一个都没命中：**不导航**（输错一个字不该把用户踢回根目录），
            // 留在当前目录按这一段过滤 —— 照样显示「没有匹配」。
            val target = if (result.nothingMatched) currentPath else result.dir
            match = result.copy(dir = target)
            // 本地管理：落在被忽略的范围里的全新路径不给创建入口 —— 建了也提交不上去
            newPath = result.newPath?.takeIf { candidate ->
                !localTree || !localNewPathIgnored(repoDir, candidate)
            }
            if (target != currentPath) onNavigate(target)
        }
    }

    /** 点了列表里的目录 / 「上一层」：这是用户明确的选择，已解析的过滤作废。 */
    fun go(target: String) {
        drill?.cancel()
        match = null
        newPath = null
        query = pathDisplay(target)
        onNavigate(target)
    }

    // 过滤只对「解析出来的那个目录」生效：目录被别处改掉（返回键、「上一层」）时过滤自动失效
    val segment = match?.takeIf { it.dir == path }?.segment
    val visible = remember(items, segment, mode) { filterBySegment(items, segment.orEmpty(), mode) }
    // 右列时间：本地管理读文件修改时间，远端读 GraphQL 取回的提交时间（名字 → 毫秒）
    val rowTimes = remember(items, localTree, treeTimes) {
        if (localTree) items.associate { it.name to it.lastModifiedMs } else treeTimes
    }

    // 路径条是滚动内容的**首项**：静止时紧跟在顶栏下面，往下滚时跟着上抬，顶到状态栏下沿就停、
    // 列表从它底下穿过（见 [pathBarScrolledPx]）。
    // 做成列表的兄弟、用 offset 跟着列表的滚动量走，而不是塞进 LazyColumn 的 item ——
    // 滚出视口的 item 会被卸载，输入框聚焦时一滚就丢焦点、过滤随之清空。
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    var pathBarHeightPx by remember { mutableIntStateOf(0) }
    val pathBarHeight = with(density) { pathBarHeightPx.toDp() }
    val topBarPx = with(density) { topBarHeight.roundToPx() }
    Box(Modifier.fillMaxSize()) {
        when {
            loading -> Box(Modifier.fillMaxSize().padding(top = topBarHeight + pathBarHeight)) { ListLoading() }
            error != null -> Box(Modifier.fillMaxSize().padding(top = topBarHeight + pathBarHeight)) { ListError(error!!) { retryTick++ } }
            items.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = topBarHeight + pathBarHeight)) {
                ListEmpty(stringResource(R.string.state_empty_directory))
            }
            visible.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = topBarHeight + pathBarHeight)) {
                ListEmpty(stringResource(R.string.state_no_path_match, segment.orEmpty()))
            }
            // 这一页没有悬浮底栏：走裸 LazyColumn，尾部只留 16dp 呼吸位
            // （`BranchbaseLazyColumn` 会按底栏占高补一大段，这一页底栏不在场）
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = topBarHeight + pathBarHeight, bottom = 16.dp),
            ) {
                // 「上一层」是列表首行的 `..`（不是只靠路径条那段文字）：点进任意子目录后总有一个
                // 明确、整行可点的回退入口 —— 侧滑返回的「近」档也走同一个目标（见 TieredPredictiveBackHandler）。
                // 过滤时不画它：它不是匹配项。
                if (path.isNotBlank() && segment == null) {
                    item(key = PARENT_ROW_KEY) { ParentFolderRow { go(parentPath(path)) } }
                }
                // 同一目录内文件名唯一（GitHub contents API 保证），name 可作稳定 key
                items(visible, key = { it.name }) { f ->
                    FileTreeRow(f, rowTimes[f.name] ?: 0L) {
                        if (f.type == "dir") go(joinPath(path, f.name))
                        else onOpenFile(joinPath(path, f.name))
                    }
                }
            }
        }
        PathFilterBar(
            text = if (focused) query else pathDisplay(path),
            onTextChange = { onQueryChange(it) },
            mode = mode,
            onModeChange = { picked ->
                mode = picked
                // 换档位要按新档位重新解析一次，否则列表还是上一档的结果
                if (focused) onQueryChange(query)
            },
            onFocusChange = { nowFocused ->
                focused = nowFocused
                // 进出输入框都回到「当前路径」：进来时接着当前路径往下打，离开时文本自动填回当前路径
                drill?.cancel()
                match = null
                newPath = null
                query = pathDisplay(path)
            },
            // 零命中 → 整条输入是一条全新路径，「创建」出现在输入框最右边。
            // 本地管理但没有克隆时不出现：保存时落不进工作树，不放一个点了必然失败的入口。
            onCreate = newPath
                ?.takeIf { focused && (!localMode || cloned == true) }
                ?.let { target -> { onCreateFile(target) } },
            // zIndex：offset 只挪位置 —— 这一行的布局槽仍在列表顶上，列表的命中区从槽的下沿就开始，
            // 正好整段盖在挪下来的这一行上面（同层里后写的兄弟先测命中，滚动手势把点击吃掉）。抬到列表之上让它先测。
            // offset 在布局期读列表的滚动量：滚动时不重组。
            modifier = Modifier
                .zIndex(1f)
                .offset {
                    IntOffset(
                        0,
                        topBarPx - pathBarScrolledPx(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, pathBarHeightPx, topBarPx),
                    )
                }
                .onGloballyPositioned { pathBarHeightPx = it.size.height },
        )
    }
}

/**
 * 路径条已经被内容顶上去多少像素（纯函数，便于单测）。
 *
 * 列表首项还在视口里时 = 首项的滚动偏移；首项已经滚出视口 = 上限。
 * 上限是 [maxTravelPx]（调用方给的是空顶栏的高度）与路径条自身高度里的小者：路径条顶到**状态栏下沿**就停，
 * 之后列表从它底下穿过。2026-12-21 的第一版没有这个上限，它会一路顶进状态栏里 16dp、下面还露 24dp
 * —— 用户真机看后：「列表往上跑时检索框会跑到其底部，需要向下微调」。
 * 首项的滚动偏移可以超过上限（那一段是首行自己在滚），所以要夹住。
 */
internal fun pathBarScrolledPx(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    pathBarHeightPx: Int,
    maxTravelPx: Int = pathBarHeightPx,
): Int {
    if (pathBarHeightPx <= 0) return 0
    val cap = minOf(pathBarHeightPx, maxTravelPx)
    return if (firstVisibleItemIndex > 0) cap else firstVisibleItemScrollOffset.coerceIn(0, cap)
}

// ── 文件树右列：每个条目最后一次提交的时间 ──

/** 一次查询最多带多少条路径（一条路径一个别名；条目更多的目录分批）。 */
private const val TREE_TIMES_CHUNK = 100

/**
 * 取 [count] 条路径最后一次提交时间的 GraphQL 查询。
 *
 * GraphQL 的 `Blob` / `Tree` 上没有提交历史可查（2026-12-21 用 schema 内省确认），
 * 逐条 REST `/commits?path=` 又是一个目录几十个请求；这里走 `Commit.history(path:, first: 1)`：
 * 一个目录一次查询，每条路径一个别名（`h0` / `h1` / …），路径本身走变量（`$p0` …），不拼进查询串。
 */
internal fun treeTimesQuery(count: Int): String = buildString {
    append("query(${'$'}owner: String!, ${'$'}name: String!, ${'$'}expr: String!")
    repeat(count) { append(", ${'$'}p").append(it).append(": String!") }
    append(") { repository(owner: ${'$'}owner, name: ${'$'}name) { object(expression: ${'$'}expr) { ... on Commit {")
    repeat(count) {
        append(" h").append(it).append(": history(path: ${'$'}p").append(it).append(", first: 1) { nodes { committedDate } }")
    }
    append(" } } } }")
}

/** GitHub 的 ISO-8601 UTC 时间戳 → 毫秒；解析失败返回 0（那一格留空）。 */
internal fun parseIsoMs(iso: String): Long {
    for (pattern in arrayOf("yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")) {
        val ms = runCatching {
            java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                .parse(iso)?.time
        }.getOrNull()
        if (ms != null) return ms
    }
    return 0L
}

/**
 * 一个目录里每个条目最后一次提交的时间：名字 → 毫秒（拿不到的条目不在结果里）。
 *
 * 任何一批失败（没有权限 / GHE 上没有这个字段 / 限流）就到此为止，不把几十个请求接着打出去。
 */
private suspend fun fetchTreeTimes(
    host: String,
    token: String,
    owner: String,
    repo: String,
    branch: String?,
    path: String,
    names: List<String>,
): Map<String, Long> {
    val result = LinkedHashMap<String, Long>()
    for (chunk in names.chunked(TREE_TIMES_CHUNK)) {
        val variables = JSONObject()
            .put("owner", owner)
            .put("name", repo)
            .put("expr", branch?.takeIf { it.isNotBlank() } ?: "HEAD")
        chunk.forEachIndexed { i, name -> variables.put("p$i", joinPath(path, name)) }
        val raw = RustBridge.graphQL(host, token, treeTimesQuery(chunk.size), variables.toString())
        if (raw == null || raw.startsWith("ERROR:")) break
        val obj = runCatching { JSONObject(raw) }.getOrNull()
            ?.optJSONObject("repository")
            ?.optJSONObject("object")
            ?: break
        chunk.forEachIndexed { i, name ->
            val iso = obj.optJSONObject("h$i")?.optJSONArray("nodes")?.optJSONObject(0)?.optNonNullString("committedDate")
            val ms = iso?.takeIf { it.isNotBlank() }?.let(::parseIsoMs) ?: 0L
            if (ms > 0L) result[name] = ms
        }
    }
    return result
}

/** 缓存里那份「名字 → 毫秒」的 JSON → Map（坏 JSON 当作没有）。 */
internal fun parseTreeTimes(json: String): Map<String, Long> = runCatching {
    val obj = JSONObject(json)
    buildMap {
        obj.keys().forEach { name ->
            val ms = obj.optLong(name)
            if (ms > 0L) put(name, ms)
        }
    }
}.getOrDefault(emptyMap())

// ── Issue 列表 ──

@Composable
fun IssueListContent(
    sessionJson: String,
    owner: String,
    repo: String,
    refreshTick: Int = 0,
    /** 筛选（默认 = 全部状态、按创建时间、最新在前，与筛选存在之前逐字同一条路径与缓存键）。 */
    filter: IssueFilter = IssueFilter(),
    onItemClick: (IssueItem) -> Unit,
    /** 顶栏让出的顶部留白（仓库页宿主是 `PageHeaderScaffold` 时给）：首条落在顶栏下面，滚起来从卡片底下穿过去。 */
    contentPadding: PaddingValues = PaddingValues(0.dp),
    /** 已加载条目里出现过的作者（筛选面板「按作者」的候选，面板再并上贡献者）。 */
    onAuthors: (List<IssueAuthor>) -> Unit = {},
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    // 缓存键先于状态声明：key 变化（切仓库/目录/分支/筛选）时列表自动清空，
    // 避免新请求失败时静默显示上一页内容。筛选条件进键：筛过的结果不能覆盖未筛的缓存，反之亦然。
    val cacheKey = ListCache.key(owner, repo, ListCache.PAGE_ISSUES, issueFilterCacheParams(filter))
    // 筛选变了就是另一页数据：加载态跟着键走，否则新的一页还没发请求就先闪一下「暂无讨论」
    var items by remember(cacheKey) { mutableStateOf<List<IssueItem>>(emptyList()) }
    var loading by remember(cacheKey) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }
    // 分页：首屏 30 条之后还有没有下一页 / 这一页有没有失败（失败只进页脚）
    val scope = rememberCoroutineScope()
    var page by remember(cacheKey) { mutableStateOf(1) }
    var hasMore by remember(cacheKey) { mutableStateOf(false) }
    var loadingMore by remember(cacheKey) { mutableStateOf(false) }
    var pagingError by remember(cacheKey) { mutableStateOf<String?>(null) }
    // 一次性强制：计数器变了才算 force（见代码页同一段注释）
    val forceGate = remember { ListForceGate(refreshTick, retryTick) }
    // 第一页的路径（不含分页参数；翻页在它后面追加）。默认筛选 = `/repos/{o}/{r}/issues?state=all`
    val base = issueFilterPath(owner, repo, filter)

    LaunchedEffect(items) {
        onAuthors(
            items.map { IssueAuthor(it.author, it.authorAvatar) }
                .filter { it.login.isNotBlank() }
                .distinctBy { it.login.lowercase() },
        )
    }

    // Tab 保活 ⇒ 切走再切回不会重跑这个 effect。把「重新可见」的 tick 加进键：
    // 回来时重新校验一次（cachedFirst 命中 L1 就是同帧、TTL 内不联网）。
    // 缓存键也在键里：筛选一变就是另一页数据，这个 effect 必须重跑。
    // ⚠️ 已有数据时**不置加载态** —— 否则这次重新校验会把列表换成 loading 闪一下。
    PageResumeEffect(owner, repo, refreshTick, retryTick, cacheKey) {
        val force = forceGate.consume(refreshTick, retryTick)
        if (items.isEmpty()) loading = true
        error = null
        // 只有「本次确实直出了缓存」才在回源失败时静默保留旧内容；否则照常报错
        var shownStale = false
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())

        // ① 先直出缓存（含过期数据）
        if (!force) {
            ListCache.readCached(manager, cacheKey)?.let { cached ->
                val parsed = parseIssues(cached.data)
                if (parsed.isNotEmpty() || cached.fresh) {
                    items = parsed
                    shownStale = !cached.fresh
                    loading = false
                    // 缓存里存的是第 1 页：按原始条数恢复「还有没有下一页」
                    page = 1
                    pagingError = null
                    hasMore = pageMayHaveNext(pageItemCount(cached.data))
                }
                // TTL 内：直出后不再回源（419）
                if (cached.fresh) return@PageResumeEffect
            }
        }

        // ② 回源刷新
        val json = RustBridge.getJson(host, token, base)
        if (json == null || json.startsWith("ERROR:")) {
            if (!shownStale) error = loadFailure(context, context.getString(R.string.label_issues), json?.removePrefix("ERROR:"), owner, repo)
        } else {
            items = parseIssues(json)
            page = 1
            pagingError = null
            // ⚠️ 用**原始条数**判到底：本页 30 条可能全是 PR（parseIssues 会过滤掉），
            // 按过滤后的条数判会得出「没有下一页」——issue 就永远被 PR 占满首屏
            hasMore = pageMayHaveNext(pageItemCount(json))
            ListCache.write(manager, cacheKey, json)
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || loading || !hasMore) return
        val next = page + 1
        loadingMore = true
        pagingError = null
        scope.launch {
            val json = RustBridge.getJson(
                host,
                token,
                pagedPath(base, next),
            )
            loadingMore = false
            if (json == null || json.startsWith("ERROR:")) {
                pagingError = engineErrorText(context, json?.removePrefix("ERROR:"))
                    ?: context.getString(R.string.error_load_failed)
                return@launch
            }
            items = appendUnique(items, parseIssues(json)) { it.number }
            page = next
            hasMore = pageMayHaveNext(pageItemCount(json))
        }
    }

    when {
        loading -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListLoading() }
        error != null -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListError(error!!) { retryTick++ } }
        items.isEmpty() && !hasMore -> Box(Modifier.fillMaxSize().padding(contentPadding)) {
            // 筛空了要说清是「筛选下没有」，不是仓库里一条都没有
            ListEmpty(stringResource(if (filter.isDefault) R.string.state_no_issues else R.string.state_no_issues_in_filter))
        }
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            if (items.isEmpty() && hasMore) {
                item(key = "all-pulls-hint") {
                    Text(
                        stringResource(R.string.state_issues_page_all_pulls),
                        fontSize = 12.sp,
                        color = Primer.TextTertiary,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
            // issue number 在仓库内唯一
            items(items, key = { it.number }) { IssueRow(it) { onItemClick(it) } }
            item(key = "paging-footer") {
                ListPagingFooter(
                    shown = items.size,
                    hasMore = hasMore,
                    loadingMore = loadingMore,
                    error = pagingError,
                    onLoadMore = { loadMore() },
                )
            }
        }
    }
}

// ── PR 列表 ──

@Composable
fun PullListContent(
    sessionJson: String,
    owner: String,
    repo: String,
    branch: String? = null,
    refreshTick: Int = 0,
    onItemClick: (PullItem) -> Unit,
    /** 顶栏让出的顶部留白（仓库页宿主是 `PageHeaderScaffold` 时给）：首条落在顶栏下面，滚起来从卡片底下穿过去。 */
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    // 缓存键先于状态声明：key 变化（切仓库/目录/分支）时列表自动清空，
    // 避免新请求失败时静默显示上一页内容
    val cacheKey = ListCache.key(owner, repo, ListCache.PAGE_PULLS, branch ?: "")
    var items by remember(cacheKey) { mutableStateOf<List<PullItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    var page by remember(cacheKey) { mutableStateOf(1) }
    var hasMore by remember(cacheKey) { mutableStateOf(false) }
    var loadingMore by remember(cacheKey) { mutableStateOf(false) }
    var pagingError by remember(cacheKey) { mutableStateOf<String?>(null) }
    // 一次性强制：计数器变了才算 force（见代码页同一段注释）
    val forceGate = remember { ListForceGate(refreshTick, retryTick) }

    // Tab 保活 ⇒ 切走再切回不会重跑这个 effect。把「重新可见」的 tick 加进键：
    // 回来时重新校验一次（cachedFirst 命中 L1 就是同帧、TTL 内不联网）。
    // ⚠️ 已有数据时**不置加载态** —— 否则这次重新校验会把列表换成 loading 闪一下。
    PageResumeEffect(owner, repo, branch, refreshTick, retryTick) {
        val force = forceGate.consume(refreshTick, retryTick)
        if (items.isEmpty()) loading = true
        error = null
        // 只有「本次确实直出了缓存」才在回源失败时静默保留旧内容；否则照常报错
        var shownStale = false
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        // base 分支影响结果，参与缓存键

        // ① 先直出缓存（含过期数据）
        if (!force) {
            ListCache.readCached(manager, cacheKey)?.let { cached ->
                val parsed = parsePulls(cached.data)
                if (parsed.isNotEmpty() || cached.fresh) {
                    items = parsed
                    shownStale = !cached.fresh
                    loading = false
                    page = 1
                    pagingError = null
                    hasMore = pageMayHaveNext(pageItemCount(cached.data))
                }
                // TTL 内：直出后不再回源（419）
                if (cached.fresh) return@PageResumeEffect
            }
        }

        // ② 回源刷新
        val base = branch?.takeIf { it.isNotBlank() }?.let { b -> "&base=${encodeRef(b)}" } ?: ""
        val path = "/repos/$owner/$repo/pulls?state=all$base"
        val json = RustBridge.getJson(host, token, path)
        if (json == null || json.startsWith("ERROR:")) {
            if (!shownStale) error = loadFailure(context, context.getString(R.string.label_pull_requests), json?.removePrefix("ERROR:"), owner, repo)
        } else {
            items = parsePulls(json)
            page = 1
            pagingError = null
            hasMore = pageMayHaveNext(pageItemCount(json))
            ListCache.write(manager, cacheKey, json)
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || loading || !hasMore) return
        val next = page + 1
        val base = branch?.takeIf { it.isNotBlank() }?.let { b -> "&base=${encodeRef(b)}" } ?: ""
        loadingMore = true
        pagingError = null
        scope.launch {
            val json = RustBridge.getJson(
                host,
                token,
                pagedPath("/repos/$owner/$repo/pulls?state=all$base", next),
            )
            loadingMore = false
            if (json == null || json.startsWith("ERROR:")) {
                pagingError = engineErrorText(context, json?.removePrefix("ERROR:"))
                    ?: context.getString(R.string.error_load_failed)
                return@launch
            }
            items = appendUnique(items, parsePulls(json)) { it.number }
            page = next
            hasMore = pageMayHaveNext(pageItemCount(json))
        }
    }

    when {
        loading -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListLoading() }
        error != null -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListError(error!!) { retryTick++ } }
        items.isEmpty() && !hasMore -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListEmpty(stringResource(R.string.state_no_pull_requests)) }
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            // PR number 在仓库内唯一
            items(items, key = { it.number }) { PullRow(it) { onItemClick(it) } }
            item(key = "paging-footer") {
                ListPagingFooter(
                    shown = items.size,
                    hasMore = hasMore,
                    loadingMore = loadingMore,
                    error = pagingError,
                    onLoadMore = { loadMore() },
                )
            }
        }
    }
}

// ── 提交列表 ──

@Composable
fun CommitListContent(
    sessionJson: String,
    owner: String,
    repo: String,
    branch: String? = null,
    refreshTick: Int = 0,
    onItemClick: (CommitItem) -> Unit,
    /** 顶栏让出的顶部留白（仓库页宿主是 `PageHeaderScaffold` 时给）：首条落在顶栏下面，滚起来从卡片底下穿过去。 */
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    // 缓存键先于状态声明：key 变化（切仓库/目录/分支）时列表自动清空，
    // 避免新请求失败时静默显示上一页内容
    val cacheKey = ListCache.key(owner, repo, ListCache.PAGE_COMMITS, branch ?: "")
    var items by remember(cacheKey) { mutableStateOf<List<CommitItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    var page by remember(cacheKey) { mutableStateOf(1) }
    var hasMore by remember(cacheKey) { mutableStateOf(false) }
    var loadingMore by remember(cacheKey) { mutableStateOf(false) }
    var pagingError by remember(cacheKey) { mutableStateOf<String?>(null) }
    // 一次性强制：计数器变了才算 force（见代码页同一段注释）
    val forceGate = remember { ListForceGate(refreshTick, retryTick) }

    // Tab 保活 ⇒ 切走再切回不会重跑这个 effect。把「重新可见」的 tick 加进键：
    // 回来时重新校验一次（cachedFirst 命中 L1 就是同帧、TTL 内不联网）。
    // ⚠️ 已有数据时**不置加载态** —— 否则这次重新校验会把列表换成 loading 闪一下。
    PageResumeEffect(owner, repo, branch, refreshTick, retryTick) {
        val force = forceGate.consume(refreshTick, retryTick)
        if (items.isEmpty()) loading = true
        error = null
        // 只有「本次确实直出了缓存」才在回源失败时静默保留旧内容；否则照常报错
        var shownStale = false
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        // 分支影响结果，参与缓存键

        // ① 先直出缓存（含过期数据）
        if (!force) {
            ListCache.readCached(manager, cacheKey)?.let { cached ->
                val parsed = parseCommits(cached.data)
                if (parsed.isNotEmpty() || cached.fresh) {
                    items = parsed
                    shownStale = !cached.fresh
                    loading = false
                    page = 1
                    pagingError = null
                    hasMore = pageMayHaveNext(pageItemCount(cached.data))
                }
                // TTL 内：直出后不再回源（419）
                if (cached.fresh) return@PageResumeEffect
            }
        }

        // ② 回源刷新
        val sha = branch?.takeIf { it.isNotBlank() }?.let { b -> "?sha=${encodeRef(b)}" } ?: ""
        val path = "/repos/$owner/$repo/commits$sha"
        val json = RustBridge.getJson(host, token, path)
        if (json == null || json.startsWith("ERROR:")) {
            if (!shownStale) error = loadFailure(context, context.getString(R.string.action_commit), json?.removePrefix("ERROR:"), owner, repo)
        } else {
            items = parseCommits(json)
            page = 1
            pagingError = null
            hasMore = pageMayHaveNext(pageItemCount(json))
            ListCache.write(manager, cacheKey, json)
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || loading || !hasMore) return
        val next = page + 1
        val sha = branch?.takeIf { it.isNotBlank() }?.let { b -> "?sha=${encodeRef(b)}" } ?: ""
        loadingMore = true
        pagingError = null
        scope.launch {
            val json = RustBridge.getJson(
                host,
                token,
                pagedPath("/repos/$owner/$repo/commits$sha", next),
            )
            loadingMore = false
            if (json == null || json.startsWith("ERROR:")) {
                pagingError = engineErrorText(context, json?.removePrefix("ERROR:"))
                    ?: context.getString(R.string.error_load_failed)
                return@launch
            }
            items = appendUnique(items, parseCommits(json)) { it.sha }
            page = next
            hasMore = pageMayHaveNext(pageItemCount(json))
        }
    }

    when {
        loading -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListLoading() }
        error != null -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListError(error!!) { retryTick++ } }
        items.isEmpty() && !hasMore -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListEmpty(stringResource(R.string.state_no_commits)) }
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            // commit sha 唯一
            items(items, key = { it.sha }) { CommitRow(it) { onItemClick(it) } }
            item(key = "paging-footer") {
                ListPagingFooter(
                    shown = items.size,
                    hasMore = hasMore,
                    loadingMore = loadingMore,
                    error = pagingError,
                    onLoadMore = { loadMore() },
                )
            }
        }
    }
}

// ── 工作流列表 ──

@Composable
fun WorkflowListContent(
    sessionJson: String,
    owner: String,
    repo: String,
    branch: String? = null,
    refreshTick: Int = 0,
    onItemClick: (WorkflowItem) -> Unit,
    onLongPress: (WorkflowItem) -> Unit = {},
    /** 滚动状态与顶部留白由 `WorkflowTabContent` 给：切段不丢位置，首条落在展开态分段卡下面。 */
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    // 缓存键先于状态声明：key 变化（切仓库/目录/分支）时列表自动清空，
    // 避免新请求失败时静默显示上一页内容
    val cacheKey = ListCache.key(owner, repo, ListCache.PAGE_WORKFLOWS)
    var items by remember(cacheKey) { mutableStateOf<List<WorkflowItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    var page by remember(cacheKey) { mutableStateOf(1) }
    var hasMore by remember(cacheKey) { mutableStateOf(false) }
    var loadingMore by remember(cacheKey) { mutableStateOf(false) }
    var pagingError by remember(cacheKey) { mutableStateOf<String?>(null) }
    // 一次性强制：计数器变了才算 force（见代码页同一段注释）
    val forceGate = remember { ListForceGate(refreshTick, retryTick) }

    // Tab 保活 ⇒ 切走再切回不会重跑这个 effect。把「重新可见」的 tick 加进键：
    // 回来时重新校验一次（cachedFirst 命中 L1 就是同帧、TTL 内不联网）。
    // ⚠️ 已有数据时**不置加载态** —— 否则这次重新校验会把列表换成 loading 闪一下。
    PageResumeEffect(owner, repo, branch, refreshTick, retryTick) {
        val force = forceGate.consume(refreshTick, retryTick)
        if (items.isEmpty()) loading = true
        error = null
        // 只有「本次确实直出了缓存」才在回源失败时静默保留旧内容；否则照常报错
        var shownStale = false
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        // 工作流列表接口不带分支参数，无需 params

        // ① 先直出缓存（含过期数据）
        if (!force) {
            ListCache.readCached(manager, cacheKey)?.let { cached ->
                val parsed = parseWorkflows(cached.data)
                if (parsed.isNotEmpty() || cached.fresh) {
                    items = parsed
                    shownStale = !cached.fresh
                    loading = false
                    page = 1
                    pagingError = null
                    hasMore = pageMayHaveNext(pageItemCount(cached.data))
                }
                // TTL 内：直出后不再回源（419）
                if (cached.fresh) return@PageResumeEffect
            }
        }

        // ② 回源刷新
        val json = RustBridge.getJson(host, token, "/repos/$owner/$repo/actions/workflows")
        if (json == null || json.startsWith("ERROR:")) {
            if (!shownStale) error = loadFailure(context, context.getString(R.string.label_workflows), json?.removePrefix("ERROR:"), owner, repo)
        } else {
            items = parseWorkflows(json)
            page = 1
            pagingError = null
            hasMore = pageMayHaveNext(pageItemCount(json))
            ListCache.write(manager, cacheKey, json)
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || loading || !hasMore) return
        val next = page + 1
        loadingMore = true
        pagingError = null
        scope.launch {
            val json = RustBridge.getJson(
                host,
                token,
                pagedPath("/repos/$owner/$repo/actions/workflows", next),
            )
            loadingMore = false
            if (json == null || json.startsWith("ERROR:")) {
                pagingError = engineErrorText(context, json?.removePrefix("ERROR:"))
                    ?: context.getString(R.string.error_load_failed)
                return@launch
            }
            items = appendUnique(items, parseWorkflows(json)) { if (it.id != 0L) it.id else it.name }
            page = next
            hasMore = pageMayHaveNext(pageItemCount(json))
        }
    }

    when {
        loading -> ListLoading()
        error != null -> ListError(error!!) { retryTick++ }
        items.isEmpty() && !hasMore -> ListEmpty(stringResource(R.string.state_no_workflows))
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = contentPadding) {
            // workflow id 唯一
            items(items, key = { if (it.id != 0L) it.id else it.name }) {
                WorkflowRow(it, onClick = { onItemClick(it) }, onLongClick = { onLongPress(it) })
            }
            item(key = "paging-footer") {
                ListPagingFooter(
                    shown = items.size,
                    hasMore = hasMore,
                    loadingMore = loadingMore,
                    error = pagingError,
                    onLoadMore = { loadMore() },
                )
            }
        }
    }
}

// ── 发布列表 ──

@Composable
fun ReleaseListContent(
    sessionJson: String,
    owner: String,
    repo: String,
    refreshTick: Int = 0,
    /** 顶栏数量卡浮窗选中的视图（2026-12-23 用户裁决：全部 / 发行版 / 预发行版 / 标签）。 */
    view: ReleaseView = ReleaseView.ALL,
    onOpenDetail: (ReleaseItem) -> Unit = {},
    /** 标签行没有对应发布时，点它打开标签指向的那次提交。 */
    onOpenCommit: (String) -> Unit = {},
    /**
     * 写权限上报（2026-12-23 用户裁决：「新建发布」的加号挪进顶栏）。
     *
     * 入口画在顶栏那一层（仓库页），所以「这个仓库我能不能发版」要报上去 —— 有写权限才出现那枚加号卡。
     */
    onCanPush: (Boolean) -> Unit = {},
    /** 已加载的条数上报（顶栏右端的数量卡画在仓库页那一层；2026-12-23 用户裁决「发布数量」挪到右上角）。 */
    onCount: (Int) -> Unit = {},
    /** 顶栏让出的顶部留白（仓库页宿主是 `PageHeaderScaffold` 时给）：首条落在顶栏下面，滚起来从卡片底下穿过去。 */
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    // 缓存键先于状态声明：key 变化（切仓库/目录/分支）时列表自动清空，
    // 避免新请求失败时静默显示上一页内容
    val cacheKey = ListCache.key(owner, repo, ListCache.PAGE_RELEASES)
    // 「最新发布」的权威标记来自 `/releases/latest`，不在列表 JSON 里；与列表一起缓存，
    // 这样 TTL 内直出时不用为了一枚徽标再打一次网络（419）。
    val latestCacheKey = ListCache.key(owner, repo, "releases-latest")
    var items by remember(cacheKey) { mutableStateOf<List<ReleaseItem>>(emptyList()) }
    var canPush by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }
    // 哪个是「最新发布」（正式发布里被 GitHub 标为 Latest 的那条）
    var latestId by remember(cacheKey) { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    var page by remember(cacheKey) { mutableStateOf(1) }
    var hasMore by remember(cacheKey) { mutableStateOf(false) }
    var loadingMore by remember(cacheKey) { mutableStateOf(false) }
    var pagingError by remember(cacheKey) { mutableStateOf<String?>(null) }
    // 一次性强制：计数器变了才算 force（见代码页同一段注释）
    val forceGate = remember { ListForceGate(refreshTick, retryTick) }

    // 写权限报给顶栏那一层（「新建发布」入口画在那里）：判定结果一变就上报
    LaunchedEffect(canPush) { onCanPush(canPush) }
    // 浮窗选中的口径：全部 / 发行版 / 预发行版 在**已加载**的发布里筛（不重新取数），标签走另一份数据
    val shown = remember(items, view) { items.filter { it.matches(view) } }
    // 数量卡上显示的是**当前视图**的条数（标签视图由标签列表自己报）：翻页、刷新、切视图后跟着变
    LaunchedEffect(view, shown.size) { if (view != ReleaseView.TAGS) onCount(shown.size) }

    // Tab 保活 ⇒ 切走再切回不会重跑这个 effect。把「重新可见」的 tick 加进键：
    // 回来时重新校验一次（cachedFirst 命中 L1 就是同帧、TTL 内不联网）。
    // ⚠️ 已有数据时**不置加载态** —— 否则这次重新校验会把列表换成 loading 闪一下。
    PageResumeEffect(owner, repo, refreshTick, retryTick) {
        val force = forceGate.consume(refreshTick, retryTick)
        if (items.isEmpty()) loading = true
        error = null
        // 只有「本次确实直出了缓存」才在回源失败时静默保留旧内容；否则照常报错
        var shownStale = false
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())

        // 先判缓存新鲜度：TTL 内直出后不再回源（419）
        val cachedList = if (!force) {
            ListCache.readCached(manager, cacheKey)
        } else {
            null
        }

        // ⓪ 写权限判定「先直出 + 并行回源」。
        //    它原来排在这条链的**最后一步**（列表 → latestReleaseId → 必要时逐条补 assets →
        //    才轮到 `/repos/{owner}/{repo}`），于是「这个仓库我有没有权限发版」要等前面 2~4 次
        //    串行往返，「+ 新建发布」最后才冒出来 —— 用户看到的就是「是不是我的仓库」判定很慢。
        //    判定本身零网络（[repoRelationOf]），慢的只是它的输入；而这份仓库信息仓库页刚写进
        //    info 缓存（`PreloadStore.infoKey`），所以先读缓存当帧定形，再让网络那次与列表并行。
        if (!force) {
            manager.getStale(PreloadStore.infoKey(owner, repo), PreloadStore.TYPE_INFO)
                ?.let { cached -> parseRepoInfo(cached)?.let { canPush = it.canPush } }
        }

        // ① 先直出缓存（含过期数据）
        if (cachedList != null) {
            val parsed = parseReleases(cachedList.data)
            if (parsed.isNotEmpty() || cachedList.fresh) {
                items = parsed
                shownStale = !cachedList.fresh
                loading = false
                page = 1
                pagingError = null
                hasMore = pageMayHaveNext(pageItemCount(cachedList.data))
            }
            if (cachedList.fresh) {
                // 列表在 TTL 内：latest 徽标同批缓存取，不再打 /releases/latest 与仓库信息
                latestId = manager.get(latestCacheKey, ListCache.TYPE)?.toLongOrNull()
                    ?: items.firstOrNull { !it.draft && !it.prerelease }?.id?.takeIf { it != 0L }
                return@PageResumeEffect
            }
        }

        val pushJob = async {
            RustBridge.getRepoInfo(host, token, owner, repo)?.takeIf { !it.startsWith("ERROR:") }
        }

        // ② 回源刷新
        val json = RustBridge.getJson(host, token, "/repos/$owner/$repo/releases")
        if (json == null || json.startsWith("ERROR:")) {
            if (!shownStale) error = loadFailure(context, context.getString(R.string.nav_releases), json?.removePrefix("ERROR:"), owner, repo)
        } else {
            var parsed = parseReleases(json)
            // 列表接口对**刚发布**的 release 会返回空 assets（GitHub 多副本数据不一致，实测约 2.5
            // 小时后收敛；见 `releasesNeedingAssetBackfill` 的注释），而同一时刻单体接口已经是对的。
            // 只对这几条回源补齐 —— 否则「刚发完版想立刻装」这个最常见的动作恰好看到「没有附件」，
            // 而那正是最需要看到附件的时候。
            val need = releasesNeedingAssetBackfill(parsed)
            if (need.isNotEmpty()) {
                val filled = HashMap<Long, List<ReleaseAsset>>()
                for (item in need) {
                    val one = parseSingleRelease(
                        RustBridge.getJson(host, token, "/repos/$owner/$repo/releases/${item.id}"),
                    )
                    if (one != null && one.assets.isNotEmpty()) filled[item.id] = one.assets
                }
                if (filled.isNotEmpty()) {
                    // 补不上的保持原样：宁可少显示，也不要显示错的
                    parsed = parsed.map { if (filled.containsKey(it.id)) it.copy(assets = filled.getValue(it.id)) else it }
                }
            }
            items = parsed
            page = 1
            pagingError = null
            hasMore = pageMayHaveNext(pageItemCount(json))
            ListCache.write(manager, cacheKey, json)
        }
        // ③ 「最新发布」问权威端点：列表接口**每条记录里不带 latest 标记**，
        //    `/releases/latest` 才是 `make_latest` 的真实体现。拿不到（网络失败 / 引擎不可用）时
        //    退回「最新的非草稿非预发布」—— 那正是 make_latest 缺省时的规则，
        //    所以只在「有人显式改过 latest 归属」时不准，方向上不会错，也不会因此报错。
        latestId = RustBridge.latestReleaseId(host, token, owner, repo)
            ?: items.firstOrNull { !it.draft && !it.prerelease }?.id?.takeIf { it != 0L }
        // 与列表同 TTL 落一份，供 TTL 内直出时取用（419）
        latestId?.let { manager.put(latestCacheKey, ListCache.TYPE, it.toString()) }
        // 写权限决定「新建发布」入口是否出现（缺失即视为无权限，保守）；拿到就顺手把 info 缓存
        // 刷新一份 —— 仓库页读的是同一个键，那边因此也不用再发一次同样的请求。
        pushJob.await()?.let { info ->
            manager.put(PreloadStore.infoKey(owner, repo), PreloadStore.TYPE_INFO, info)
            parseRepoInfo(info)?.let { canPush = it.canPush }
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || loading || !hasMore) return
        val next = page + 1
        loadingMore = true
        pagingError = null
        scope.launch {
            val json = RustBridge.getJson(
                host,
                token,
                pagedPath("/repos/$owner/$repo/releases", next),
            )
            loadingMore = false
            if (json == null || json.startsWith("ERROR:")) {
                pagingError = engineErrorText(context, json?.removePrefix("ERROR:"))
                    ?: context.getString(R.string.error_load_failed)
                return@launch
            }
            items = appendUnique(items, parseReleases(json)) { if (it.id != 0L) it.id else it.tag }
            page = next
            hasMore = pageMayHaveNext(pageItemCount(json))
        }
    }

    when {
        // 「标签」画的是标签列表（另一份数据）。发布列表照旧在后台取 —— 标签行靠它认「这个标签有没有对应发布」
        view == ReleaseView.TAGS -> TagListContent(
            sessionJson = sessionJson,
            owner = owner,
            repo = repo,
            refreshTick = refreshTick,
            releases = items,
            onOpenRelease = onOpenDetail,
            onOpenCommit = onOpenCommit,
            onCount = onCount,
            contentPadding = contentPadding,
        )
        loading -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListLoading() }
        error != null -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListError(error!!) { retryTick++ } }
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            // 标题行（「发布 · N」+ 加号）整个撤掉：数量与「新建发布」都挪进了顶栏（2026-12-23 用户裁决），
            // 第一张卡直接落在顶栏下面。
            if (shown.isEmpty()) {
                item {
                    Text(
                        // 筛空了要说清是「筛选下没有」，不是仓库里一条都没有
                        stringResource(if (items.isEmpty()) R.string.state_no_releases else R.string.state_no_releases_in_filter),
                        fontSize = 13.sp,
                        color = Primer.TextTertiary,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
                    )
                }
            } else {
                // release id 全局唯一；id 缺失（0）时退回 tag（仓库内唯一）兜底，避免重复 key
                items(shown, key = { if (it.id != 0L) it.id else it.tag }) { item ->
                    ReleaseRow(item, isLatest = item.id != 0L && item.id == latestId) { onOpenDetail(item) }
                }
            }
            item(key = "paging-footer") {
                ListPagingFooter(
                    shown = shown.size,
                    hasMore = hasMore,
                    loadingMore = loadingMore,
                    error = pagingError,
                    onLoadMore = { loadMore() },
                )
            }
        }
    }
}

/**
 * 标签列表（顶栏数量卡浮窗里的「标签」视图）。
 *
 * 取数 `GET /repos/{o}/{r}/tags`，缓存与分页与发布列表同一套。
 *
 * 日期有两个来源：有对应发布的用发布的时间（从已加载的发布列表里查，零请求）；
 * 没有对应发布的现取那次提交的时间（`GET /repos/{o}/{r}/commits/{sha}`，只对滚进屏幕的行取）。
 */
@Composable
private fun TagListContent(
    sessionJson: String,
    owner: String,
    repo: String,
    refreshTick: Int,
    releases: List<ReleaseItem>,
    onOpenRelease: (ReleaseItem) -> Unit,
    onOpenCommit: (String) -> Unit,
    onCount: (Int) -> Unit,
    contentPadding: PaddingValues,
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    val cacheKey = ListCache.key(owner, repo, ListCache.PAGE_TAGS)
    var tags by remember(cacheKey) { mutableStateOf<List<TagItem>>(emptyList()) }
    var loading by remember(cacheKey) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    var page by remember(cacheKey) { mutableStateOf(1) }
    var hasMore by remember(cacheKey) { mutableStateOf(false) }
    var loadingMore by remember(cacheKey) { mutableStateOf(false) }
    var pagingError by remember(cacheKey) { mutableStateOf<String?>(null) }
    val forceGate = remember { ListForceGate(refreshTick, retryTick) }

    PageResumeEffect(owner, repo, refreshTick, retryTick, cacheKey) {
        val force = forceGate.consume(refreshTick, retryTick)
        if (tags.isEmpty()) loading = true
        error = null
        // 只有「本次确实直出了缓存」才在回源失败时静默保留旧内容；否则照常报错
        var shownStale = false
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())

        // ① 先直出缓存（含过期数据）
        val cached = if (!force) ListCache.readCached(manager, cacheKey) else null
        if (cached != null) {
            val parsed = parseTags(cached.data)
            if (parsed.isNotEmpty() || cached.fresh) {
                tags = parsed
                shownStale = !cached.fresh
                loading = false
                page = 1
                pagingError = null
                hasMore = pageMayHaveNext(pageItemCount(cached.data))
            }
            // TTL 内：直出后不再回源（419）
            if (cached.fresh) return@PageResumeEffect
        }

        // ② 回源刷新
        val json = RustBridge.getJson(host, token, "/repos/$owner/$repo/tags")
        if (json == null || json.startsWith("ERROR:")) {
            if (!shownStale) error = loadFailure(context, context.getString(R.string.label_tag), json?.removePrefix("ERROR:"), owner, repo)
        } else {
            tags = parseTags(json)
            page = 1
            pagingError = null
            hasMore = pageMayHaveNext(pageItemCount(json))
            ListCache.write(manager, cacheKey, json)
        }
        loading = false
    }

    fun loadMore() {
        if (loadingMore || loading || !hasMore) return
        val next = page + 1
        loadingMore = true
        pagingError = null
        scope.launch {
            val json = RustBridge.getJson(
                host,
                token,
                pagedPath("/repos/$owner/$repo/tags", next),
            )
            loadingMore = false
            if (json == null || json.startsWith("ERROR:")) {
                pagingError = engineErrorText(context, json?.removePrefix("ERROR:"))
                    ?: context.getString(R.string.error_load_failed)
                return@launch
            }
            tags = appendUnique(tags, parseTags(json)) { it.name }
            page = next
            hasMore = pageMayHaveNext(pageItemCount(json))
        }
    }

    // 数量卡在这一档显示标签的条数。加载中先不报 —— 否则数字会先跳成 0 再跳回来
    LaunchedEffect(tags.size, loading) { if (!loading) onCount(tags.size) }

    val releaseByTag = remember(releases) { releases.associateBy { it.tag } }

    when {
        loading -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListLoading() }
        error != null -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListError(error!!) { retryTick++ } }
        tags.isEmpty() && !hasMore -> Box(Modifier.fillMaxSize().padding(contentPadding)) { ListEmpty(stringResource(R.string.state_no_tags)) }
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            // 标签名在仓库内唯一
            items(tags, key = { it.name }) { tag ->
                val release = releaseByTag[tag.name]
                // 没有对应发布的标签：日期现取那次提交的时间（只对滚进屏幕的行取，滚回来走进程内缓存）
                val commitDate = if (release == null) rememberCommitDate(host, token, owner, repo, tag.sha) else null
                val dateIso = release?.createdAt ?: commitDate
                TagRow(tag, date = if (dateIso.isNullOrBlank()) null else relativeTimeText(dateIso)) {
                    // 有对应发布就看发布；没有就看这个标签指向的那次提交
                    if (release != null) onOpenRelease(release) else onOpenCommit(tag.sha)
                }
            }
            item(key = "paging-footer") {
                ListPagingFooter(
                    shown = tags.size,
                    hasMore = hasMore,
                    loadingMore = loadingMore,
                    error = pagingError,
                    onLoadMore = { loadMore() },
                )
            }
        }
    }
}

/** 标签没有对应发布时的日期：按 sha 记在进程里（滚回来、切视图再回来都不用再取）。 */
private val commitDateCache = ConcurrentHashMap<String, String>()

/** 现取提交时间的并发上限：只有滚进屏幕的行会取，四条并发足够，不把连接数打满。 */
private val commitDateGate = Semaphore(4)

private suspend fun commitDateIso(host: String, token: String, owner: String, repo: String, sha: String): String? {
    val key = "$owner/$repo@$sha"
    commitDateCache[key]?.let { return it }
    return commitDateGate.withPermit {
        commitDateCache[key] ?: run {
            val json = runCatching { RustBridge.getJson(host, token, "/repos/$owner/$repo/commits/$sha") }.getOrNull()
            val date = json?.takeIf { !it.startsWith("ERROR:") }
                ?.let { parseCommits("[$it]").firstOrNull()?.date }
                ?.takeIf { it.isNotBlank() }
            if (date != null) commitDateCache[key] = date
            date
        }
    }
}

@Composable
private fun rememberCommitDate(host: String, token: String, owner: String, repo: String, sha: String): String? {
    val state = produceState<String?>(initialValue = commitDateCache["$owner/$repo@$sha"], sha) {
        if (value == null) value = commitDateIso(host, token, owner, repo, sha)
    }
    return state.value
}

// ── 星标/复刻/关注列表（全屏） ──

@Composable
fun PeopleListScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    type: String, // "star" / "fork" / "watch"
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val (host, token, _) = sessionInfo(sessionJson)
    var users by remember { mutableStateOf<List<UserItem>>(emptyList()) }
    var forks by remember { mutableStateOf<List<ForkItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }

    val title = when (type) { "star" -> stringResource(R.string.label_stargazers); "fork" -> stringResource(R.string.action_fork); else -> stringResource(R.string.label_followers_list) }
    // per_page=100：GitHub 默认只给 30 条，而这一页没有翻页入口 —— 不写就是
    // 「第 31 个人永远看不到」且界面毫无提示（与 /user/starred 同一处理）。
    val path = when (type) {
        "star" -> "/repos/$owner/$repo/stargazers?per_page=100"
        "fork" -> "/repos/$owner/$repo/forks?per_page=100&sort=newest"
        else -> "/repos/$owner/$repo/subscribers?per_page=100"
    }

    LaunchedEffect(owner, repo, type, tick) {
        loading = true
        error = null
        val raw = RustBridge.getJson(host, token, path)
        when {
            raw == null -> error = context.getString(R.string.state_no_data_retry)
            // 失败与「真的没有人」必须分开：2026-07 起 GitHub 已把
            // `/stargazers`、`/subscribers` 限制为管理员与协作者可见，
            // 非协作者拿到的是 403 —— 再显示「暂无内容」就是在骗用户
            raw.startsWith("ERROR:") -> error = peopleListErrorText(type, raw).resolve(context)
            type == "fork" -> forks = parseForks(raw)
            else -> users = parseUsers(raw)
        }
        loading = false
    }

    Box(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        PageHeaderScaffold(
            title = title,
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
        ) { pv ->
            when {
                loading -> Box(Modifier.fillMaxSize().padding(pv)) { ListLoading() }
                error != null -> Box(Modifier.fillMaxSize().padding(pv)) { ListError(error!!, onRetry = { tick++ }) }
                type == "fork" && forks.isEmpty() -> Box(Modifier.fillMaxSize().padding(pv)) { ListEmpty(stringResource(R.string.state_no_forks)) }
                type != "fork" && users.isEmpty() -> Box(Modifier.fillMaxSize().padding(pv)) { ListEmpty(stringResource(R.string.state_no_content)) }
                type == "fork" -> BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = pv) { items(forks) { ForkRow(it) } }
                else -> BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = pv) { items(users) { UserRow(it) } }
            }
        }
    }
}

// ── 当前用户的关注者 / 正在关注（全屏） ──

/**
 * 关注者 / 正在关注列表（`/user/followers`、`/user/following`）。
 *
 * 为什么开整页而不是弹层：这两批人可能上千，弹层没有分页、没有搜索，长列表在浮层里滚
 * 是「看不见底」的；而个人页概览本来就该只放概览。
 *
 * 与 [PeopleListScreen] 的分工：那个是**仓库**维度的星标者 / 关注者（`/repos/{o}/{r}/…`，
 * 2026-07 起被限制为协作者可见）；这里是**当前登录用户**自己被谁关注、自己在关注谁。
 * 取数路径与标题不同，行样式与失败卡共用。
 *
 * `per_page=100`：GitHub 默认只给 30 条，而这一页没有翻页入口 —— 不写就是
 * 「第 31 个人永远看不到」且界面毫无提示（与 `/user/starred` 同一处理）。
 */
@Composable
internal fun UserPeopleScreen(
    sessionJson: String,
    following: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val (host, token, _) = sessionInfo(sessionJson)
    var users by remember { mutableStateOf<List<UserItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }

    val title = stringResource(if (following) R.string.label_following_list else R.string.label_followers_list)
    val path = if (following) "/user/following?per_page=100" else "/user/followers?per_page=100"

    LaunchedEffect(following, tick) {
        loading = true
        error = null
        val raw = RustBridge.getJson(host, token, path)
        when {
            raw == null -> error = context.getString(R.string.state_no_data_retry)
            raw.startsWith("ERROR:") -> error = userPeopleErrorText(following, raw).resolve(context)
            else -> users = parseUsers(raw)
        }
        loading = false
    }

    Box(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        PageHeaderScaffold(
            title = title,
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
        ) { pv ->
            when {
                loading -> Box(Modifier.fillMaxSize().padding(pv)) { ListLoading() }
                error != null -> Box(Modifier.fillMaxSize().padding(pv)) { ListError(error!!, onRetry = { tick++ }) }
                users.isEmpty() -> Box(Modifier.fillMaxSize().padding(pv)) { ListEmpty(stringResource(R.string.state_no_content)) }
                else -> BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = pv) { items(users) { UserRow(it) } }
            }
        }
    }
}

/**
 * 关注者 / 正在关注加载失败的文案（纯函数，便于单测）。
 *
 * 为什么不复用仓库维度的 [peopleListErrorText]：那个的 403 分支写的是「GitHub 已把列表
 * 限制为仓库协作者可见」—— 自己的关注列表被拒只可能是令牌问题，套那句会把用户引到
 * 仓库权限上去排查。
 */
internal fun userPeopleErrorText(following: Boolean, rawError: String): LocalizedText {
    val subject = LocalizedText(if (following) R.string.label_following_list else R.string.label_followers_list)
    return when {
        engineErrorStatus(rawError) == 429 || rawError.contains("rate limit", ignoreCase = true) ->
            LocalizedText(R.string.error_rate_limited)
        else -> LocalizedText(
            R.string.error_people_list_load_failed,
            listOf(subject, rawError.removePrefix("ERROR:").take(120)),
        )
    }
}

/**
 * 星标者 / 关注者 / 复刻列表的失败文案（纯函数，便于单测）。
 *
 * 存在的理由：这三个列表原先把一切失败都折叠成 null，界面统一显示「暂无内容」——
 * 403（GitHub 限制）、404（仓库没了）、429（限流）与「真的没有人」在用户眼里一模一样。
 * 2026 年 7 月起 `/stargazers`、`/subscribers` 已限制为**管理员与协作者**可见，
 * 这个歧义从「理论问题」变成了常态。
 */
internal fun peopleListErrorText(type: String, rawError: String): LocalizedText {
    val subjectRes = when (type) {
        "star" -> R.string.label_stargazers
        "fork" -> R.string.label_fork_list
        else -> R.string.label_followers_list
    }
    // 主体作为**嵌套参数**传进去：中文是「GitHub 已把星标者 列表…」，
    // 英文语序不同，交给资源的 %1$s 决定位置，不在代码里拼句子。
    val subject = LocalizedText(subjectRes)
    // 状态码只解析一处（`engineErrorStatus`：新码与旧文案都认），不再在本函数里手写正则
    val status = engineErrorStatus(rawError)
    return when {
        status == 403 -> LocalizedText(R.string.error_people_list_restricted, listOf(subject))
        status == 404 -> LocalizedText(R.string.error_repo_not_found_or_forbidden)
        status == 429 || rawError.contains("rate limit", ignoreCase = true) ->
            LocalizedText(R.string.error_rate_limited)
        else -> LocalizedText(
            R.string.error_people_list_load_failed,
            listOf(subject, rawError.removePrefix("ERROR:").take(120)),
        )
    }
}

// ── 待提交草稿（PR 行为流程的改动来源） ──

/** PR 行为流程的提交信息初值（向导里可改；只是默认，不再是写死的唯一值）。 */

/**
 * 该仓库在「文件页」留下的待提交草稿（仓库内相对路径）—— PR 行为流程的真实改动来源。
 *
 * 目录约定与文件页一致（`files/edit/single/{owner}/{repo}`，见 `RepositoryFileViewer.draftRoot()`）：
 * 用户在文件页编辑并**保存草稿** → 回到仓库页「更多」→ PR 行为流程，这里就能把清单接进去。
 * 只认已落盘的草稿：正在编辑、还没保存的那份只在文件页的内存里，功能面板上看不到。
 * `.base`（草稿基准 sha）与 `.remote`（冲突副本）是旁挂文件，不是改动本身，排除。
 */
/**
 * 列表类页面的统一失败落点：**先记一条能定位的日志，再把原始错误交给 UI**。
 *
 * 打不开仓库（404/403）是最需要日志的场景 —— 用户只会说「某个仓库打不开」，
 * 而日志里能看出是哪个 owner/repo、哪种状态码、以及该怎么理解（见 [repoAccessHint]）。
 * 锚点：`私有仓库`（导出包 `report.md` 的锚点词典里有它）。
 */
/** 在系统浏览器里打开链接（失败即静默 —— 与本仓库其它 `ACTION_VIEW` 用法一致）。 */
internal fun openInBrowser(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)),
        )
    }
}

/**
 * 把「宿主自增的 refreshTick / retryTick」翻译成**一次性的 force**。
 *
 * `refreshTick` 从 0 开始、只增不减；旧代码用 `refreshTick == 0` 判断「是否需要强制回源」，
 * 结果第一次写操作之后就永久当成 force —— 列表再也不会直出缓存，每次重新可见都联网。
 * 这里只在计数器**变化**的那一次消费 force，之后回到正常的 TTL 判断。
 *
 * 初始化时记住当前值，所以首次组合不会误强制；对象随 composable 的 `remember` 存活。
 */
private class ListForceGate(refreshTick: Int, retryTick: Int) {
    // 0 = 还没被任何写操作 / 重试抬高过，首次组合不该强制；
    // >0 表示页面是在某次写操作之后重新组合的（或状态被恢复），第一次仍要强制回源一次，
    // 否则会把「写之前」的缓存当成新鲜数据直接直出。
    private var lastRefresh = if (refreshTick == 0) 0 else Int.MIN_VALUE
    private var lastRetry = if (retryTick == 0) 0 else Int.MIN_VALUE

    fun consume(refreshTick: Int, retryTick: Int): Boolean {
        val force = refreshTick != lastRefresh || retryTick != lastRetry
        lastRefresh = refreshTick
        lastRetry = retryTick
        return force
    }
}

private fun loadFailure(
    context: android.content.Context,
    page: String,
    error: String?,
    owner: String,
    repo: String,
): String {
    val raw = error ?: context.getString(R.string.error_load_failed)
    repoAccessHint(raw)?.let { hint ->
        Logger.warn(LogCategory.NETWORK, "私有仓库", "${page}页 $owner/$repo 打不开 —— ${hint.resolve(context)}")
    }
    return raw
}

/**
 * 待提交草稿路径（`edit/single/{owner}/{repo}` 下，排除 `.base` / `.remote` 旁挂文件）。
 *
 * **必须在 IO 上跑**：`walkTopDown()` 是一次完整目录遍历（草稿多时是 FUSE 上的一长串
 * `stat`），419 之前它的初值是在组合期同步算的，页面一出现就在主线程走一遍目录。
 * 现在改为挂起函数、内部切 IO，调用点只在 `PageResumeEffect` 里等结果。
 */
internal suspend fun pendingDraftPaths(
    context: android.content.Context,
    owner: String,
    repo: String,
): List<String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
        val root = java.io.File(context.getExternalFilesDir(null), "edit/single/$owner/$repo")
        if (!root.isDirectory) return@runCatching emptyList()
        root.walkTopDown()
            .filter { it.isFile && !it.name.endsWith(".base") && !it.name.endsWith(".remote") }
            .map { it.relativeTo(root).path }
            .sorted()
            .toList()
    }.getOrDefault(emptyList())
}

