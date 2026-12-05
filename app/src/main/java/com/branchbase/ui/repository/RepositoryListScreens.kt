package com.branchbase.ui.repository

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.branchbase.R
import com.branchbase.cache.ListCache
import com.branchbase.cache.PreloadStore
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.RustBridge
import com.branchbase.core.engineErrorStatus
import com.branchbase.core.engineErrorText
import com.branchbase.core.optNonNullString
import com.branchbase.ui.LocalizedText
import com.branchbase.ui.TintChip
import com.branchbase.ui.cardSurface
import com.branchbase.ui.decision.FeedbackLine
import com.branchbase.ui.icons.BranchbaseIcons
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.PageResumeEffect
import com.branchbase.ui.resolve
import com.branchbase.ui.theme.LanguageColors
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.TintRole
import com.branchbase.ui.theme.iconTap
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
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

@Composable
internal fun ListLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Primer.Blue500)
    }
}

@Composable
internal fun ListEmpty(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 13.sp, color = Primer.TextTertiary)
    }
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

/** 失败卡上的一个出路按钮（主按钮为实心蓝，其余描边）。 */
@Composable
private fun AccessAction(label: String, primary: Boolean = false, onClick: () -> Unit) {
    val bg = if (primary) Primer.Blue500 else Color.Transparent
    val fg = if (primary) Color.White else Primer.TextSecondary
    Box(
        Modifier
            .clip(CircleShape)
            .background(bg)
            .then(
                if (primary) Modifier else Modifier.border(1.dp, Primer.Border, CircleShape),
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

/** 「刚刚」的阈值：一分钟内。提出来是为了让 [shortTime] 与调用方（如 `lastUsedLabel`）
 *  共用**同一个判据** —— 调用方需要知道"是不是刚刚"，但不该去比对 [shortTime] 的**输出文案**。 */
internal const val JUST_NOW_MS = 60_000L

/**
 * ISO-8601 UTC → 相对时间（「刚刚 / N 分钟前 / N 小时前 / N 天前」）。
 *
 * 返回 [LocalizedText]：「N 分钟前」是 `<plurals>`（英文要分 `1 minute ago` / `2 minutes ago`），
 * 「刚刚」是 `<string>`，一个 `String` 装不下两种；解析交给渲染层。
 *
 * 解析失败**原样透出 `iso`**（[LocalizedText.raw]）—— 宁可显示原始时间戳，
 * 也不要空一格或显示「1970 年」。
 */
internal fun shortTime(iso: String): LocalizedText = runCatching {
    val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }
    val e = f.parse(iso)?.time ?: return@runCatching LocalizedText(raw = iso)
    val elapsed = System.currentTimeMillis() - e
    val m = elapsed / 60000
    when {
        elapsed < JUST_NOW_MS -> LocalizedText(R.string.relative_just_now)
        m < 60 -> LocalizedText.plural(R.plurals.relative_minutes, m.toInt(), listOf(m))
        m < 1440 -> LocalizedText.plural(R.plurals.relative_hours, (m / 60).toInt(), listOf(m / 60))
        else -> LocalizedText.plural(R.plurals.relative_days, (m / 1440).toInt(), listOf(m / 1440))
    }
}.getOrElse { LocalizedText(raw = iso) }

/**
 * GitHub 的 `state` 字段 → **资源 ID**。
 *
 * 此前 Issue/PR 列表直接把原始值（`open` / `closed` / `merged`）当文案渲染，
 * 于是同一屏里「星标者 / 分支 / 提交」都是中文，唯独状态是英文。
 *
 * 返回 `null` 表示**没有对应资源**（后端新增的状态）：调用方原样透出 `state` 本身，
 * 不吞掉也不猜。用 `Int?` 而不是 `String` 是为了让它**可单测** —— 测试断言资源 ID，
 * 文案搬家（改措辞、再抽一次）不会假红，见 i18n-migration 的坑表。
 */
@StringRes
internal fun stateLabelResOrNull(state: String): Int? = when (state.lowercase()) {
    "open" -> R.string.state_open
    "closed" -> R.string.state_closed
    "merged" -> R.string.state_merged
    "draft" -> R.string.state_draft
    else -> null
}

/** 同名 @Composable 包装：解析留给渲染层，调用点一行都不用改。 */
@Composable
internal fun stateLabelOf(state: String): String =
    stateLabelResOrNull(state)?.let { stringResource(it) } ?: state

@Composable
internal fun stateColor(state: String): Color = when (state) {
    "open" -> Primer.Green500
    "closed" -> Primer.Red500
    "merged" -> Primer.Purple500
    else -> Primer.Gray500
}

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
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    // 缓存键先于状态声明：key 变化（切仓库/目录/分支）时列表自动清空，
    // 避免新请求失败时静默显示上一页内容
    val cacheKey = ListCache.key(owner, repo, ListCache.PAGE_CODE, ListCache.codeParams(path, branch))
    var items by remember(cacheKey) { mutableStateOf<List<FileTreeItem>>(emptyList()) }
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
    PageResumeEffect(owner, repo, path, branch, refreshTick, retryTick) {
        val force = forceGate.consume(refreshTick, retryTick)
        if (items.isEmpty()) loading = true
        error = null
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

    Column(Modifier.fillMaxSize()) {
        BreadcrumbBar(path, onNavigate)
        when {
            loading -> ListLoading()
            error != null -> ListError(error!!) { retryTick++ }
            items.isEmpty() -> ListEmpty(stringResource(R.string.state_empty_directory))
            else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) {
                // 「上一层」是列表首行的 `..`（不是只靠面包屑那段蓝字）：点进任意子目录后总有一个
                // 明确、整行可点的回退入口 —— 返回键也走同一个目标（见 codeFolderBackTarget）
                if (path.isNotBlank()) {
                    item(key = PARENT_ROW_KEY) { ParentFolderRow { onNavigate(parentPath(path)) } }
                }
                // 同一目录内文件名唯一（GitHub contents API 保证），name 可作稳定 key
                items(items, key = { it.name }) { f ->
                    FileTreeRow(f) {
                        if (f.type == "dir") onNavigate(joinPath(path, f.name))
                        else onOpenFile(joinPath(path, f.name))
                    }
                }
            }
        }
    }
}

/** 「上一层」行的 key：与文件名不可能撞（文件名里不会有 NUL） */
private const val PARENT_ROW_KEY = "\u0000up"

/**
 * 「上一层」在列表里的**名字**：文件管理器那一套 `..`（不是再画一个只在这里出现的上箭头）。
 * 它在这一列里长得就像一枚目录项，用户不用先认图标；屏幕阅读器走 a11y 标签
 * `nav_up_one_level`（上一层 / Up one level），不会念成「点 点」。
 */
private const val PARENT_ENTRY_NAME = ".."

/**
 * 目录里的第一行：返回上一层文件夹。
 *
 * 长得就是一枚**目录项**：[FileTreeRow] 的文件夹图标 + `..`（同高同边距、整行可点）。
 * 这是文件管理器几十年的老约定（Windows 资源管理器 / Finder / `ls -a` 都有这一行），
 * 比「一个新图标 + 一句文案」更省一次学习 —— 用户看到 `..` 就知道是上一层，不用先认出那个箭头。
 * 文案不写「上一层」是因为这一列里其余行都是**名字**，混进一句说明会打断扫读；
 * 可读性交给 a11y 标签（`nav_up_one_level`）。
 */
@Composable
private fun ParentFolderRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(
            BranchbaseIcons.Filled.Folder,
            TintRole.NEUTRAL,
            contentDescription = stringResource(R.string.nav_up_one_level),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            PARENT_ENTRY_NAME,
            fontSize = 13.sp,
            color = Primer.TextSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BreadcrumbBar(path: String, onNavigate: (String) -> Unit) {
    // 仓库名不进面包屑：顶栏已经写着 `owner/repo`，路径这一行只画目录链（根 = `/`）
    val layers = remember(path) { breadcrumbLayers(path) }
    // 1.4.79：路径行本身也做成卡片（与下面每一行同形：16dp 外距 + 12dp 内边距 + 12dp 圆角 + 4dp 阴影），
    // 于是「我在哪」与「这里有什么」读成同一列，而不是一行飘在列表上方的裸文字。
    // 竖向 7dp 让它的高度与 22dp 图标牌的行对齐（约 32dp）。
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .cardSurface()
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        CrumbFlow(layers = layers, onNavigate = onNavigate, modifier = Modifier.fillMaxWidth())
    }
}

/** 折行处那枚「…」：它不是文案（不进资源表、不翻译），也不会和任何一段目录名重名 */
private const val CRUMB_ELLIPSIS = "…"

/** 「…」与它前面那层之间的间距 —— 路径里本来就是紧挨着的斜杠，不给间距会读成目录名的一部分 */
private val CRUMB_ELLIPSIS_GAP = 3.dp

private val CRUMB_FONT_SIZE = 12.5.sp

/**
 * 面包屑本体：**整层**折行，折行处行尾挂 `…`，下一行接着往下显示。
 *
 * 为什么不用 `Row`：`Row` 不换行也不报错，路径一长每个 `Text` 都被压成最窄的列，
 * 于是 `Branchbase` 会竖着排成 `bra/nch/bas/e`（用户 2026-09-27 真机截图）；
 * 也不用 `FlowRow`：它能换行，但没法在**被换上去的那一层之前**补一枚 `…`，
 * 用户就看不出「上一行还剩着、这是接着排的」。
 *
 * 这里用 [Layout] 自己量、自己摆：宽度由 Compose 量（跟字体缩放走），
 * 「哪一层落在第几行」（[wrapCrumbs]）与「摆哪些子项、行尾用哪枚 `…`」（[crumbRows]）
 * 都交给纯函数（可以脱离真机单测）。
 */
@Composable
private fun CrumbFlow(layers: List<CrumbLayer>, onNavigate: (String) -> Unit, modifier: Modifier) {
    // 折行最多发生 layers.size - 1 次，所以预先备好这么多枚「…」。为什么不是共用一枚：
    // Placeable 的摆放位置只是节点上的一个字段，**摆第二次等于把它挪过去**，
    // 多行折行时就只有最后一行还留着「…」了（详见 wrapCrumbs 上方的说明）
    val breaks = (layers.size - 1).coerceAtLeast(0)
    Layout(
        modifier = modifier,
        content = {
            // 先用掉 breaks 个子项做「…」的位子：Layout 里每个子项都必须量到，所以它们**都参与测量**，
            // 但没被折行用到的位子不摆、不上屏（不摆放的子项既不画、也不进读屏、也点不到）
            repeat(breaks) {
                Text(CRUMB_ELLIPSIS, fontSize = CRUMB_FONT_SIZE, color = Primer.TextTertiary, maxLines = 1)
            }
            layers.forEach { layer ->
                layer.crumbs.forEach { crumb ->
                    // B3 起 `Crumb` 在 `:feature-browse`：Kotlin 不对**别模块**的公开属性做智能转换
                    // （属性可能带自定义 getter），所以先绑到局部 val 再判空 —— 行为与原来一致。
                    val target = crumb.target
                    Text(
                        crumb.label,
                        fontSize = CRUMB_FONT_SIZE,
                        color = when {
                            target == null -> Primer.TextTertiary
                            crumb.current -> Primer.TextPrimary
                            else -> Primer.Blue500
                        },
                        fontWeight = if (crumb.current) FontWeight.SemiBold else FontWeight.Normal,
                        // 单行：一层就是一枚不可再折的 token，绝不把目录名按字符竖排
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (target != null) {
                            Modifier.clickable { onNavigate(target) }
                        } else {
                            Modifier
                        },
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val maxPx = constraints.maxWidth
        val bounded = maxPx != Constraints.Infinity
        // 前 breaks 个子项是「…」的位子（不属于任何层）；同一层里已量过的宽度要扣掉，
        // 免得一层（如「根 + 一个超长目录名」）加起来超出整行、被父级裁掉右边
        val layerOfChild = IntArray(measurables.size) { -1 }
        val firstOfLayer = BooleanArray(measurables.size)
        run {
            var child = breaks
            layers.forEachIndexed { li, layer ->
                layer.crumbs.indices.forEach { ci ->
                    layerOfChild[child] = li
                    firstOfLayer[child] = ci == 0
                    child++
                }
            }
        }
        val placeables = ArrayList<Placeable>(measurables.size)
        val layerWidths = FloatArray(layers.size)
        var consumed = 0
        measurables.forEachIndexed { i, measurable ->
            if (i < breaks) {
                placeables += measurable.measure(Constraints(maxWidth = maxPx))
            } else {
                if (firstOfLayer[i]) consumed = 0
                val room = if (bounded) (maxPx - consumed).coerceAtLeast(0) else Constraints.Infinity
                val p = measurable.measure(Constraints(maxWidth = room))
                placeables += p
                consumed += p.width
                layerWidths[layerOfChild[i]] = consumed.toFloat()
            }
        }

        val gapPx = CRUMB_ELLIPSIS_GAP.roundToPx()
        // 只有一层时折不了行，也就不需要给「…」留宽度（此时一枚位子都没有）
        val ellipsisWidth = if (breaks > 0) (placeables[0].width + gapPx).toFloat() else 0f
        val lines = if (bounded) {
            wrapCrumbs(layerWidths.toList(), ellipsisWidth, maxPx.toFloat())
        } else {
            listOf(CrumbLine(0, layers.size, continued = false))
        }
        // 折行方案 → 落位表：摆哪些子项、行尾用哪枚「…」。逐枚 placeable 只摆一次这件事由它保证
        val rows = crumbRows(layers.map { it.crumbs.size }, lines)
        val lineHeight = placeables.maxOfOrNull { it.height } ?: 0
        val height = lineHeight * lines.size
        // 宽度不受约束时（横向滚动里）按内容撑开；正常是 fillMaxWidth 给的定宽
        val width = if (bounded) maxPx else layerWidths.sum().toInt()

        layout(width, height) {
            var y = 0
            rows.forEach { row ->
                var x = 0
                row.children.forEach { ci ->
                    placeables[ci].place(x, y)
                    x += placeables[ci].width
                }
                row.ellipsisSlot?.let { slot ->
                    val ellipsisX = x + gapPx
                    // 一整层就比整行宽时（极长的目录名）行尾已经由框架自己裁出「…」了，
                    // 再挂一枚会叠在它上面、而且必然溢出到屏幕右边 —— 那就只留框架那一枚
                    if (!bounded || ellipsisX + placeables[slot].width <= maxPx) {
                        placeables[slot].place(ellipsisX, y)
                    }
                }
                y += lineHeight
            }
        }
    }
}

/**
 * 代码浏览的文件 / 目录行（决策十一）：卡片面 + 类型图标牌，并比其它列表**再紧一档**。
 *
 * 这一屏动辄几十行、且是"翻目录"的动作，行密度比可读性权重更高：
 * 卡片竖向外距 2dp（其它列表 3dp）、行内竖向留白 5dp（原 9dp），单行净高 32dp 左右；
 * 目录 = `Folder`（`DONE` 紫）、文件 = `InsertDriveFile`（`NEUTRAL`），
 * 颜色只用来分「能进去 / 是文件」，不做第二层编码。
 */
@Composable
private fun FileTreeRow(item: FileTreeItem, onClick: () -> Unit) {
    val isDir = item.type == "dir"
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(
            if (isDir) BranchbaseIcons.Filled.Folder else BranchbaseIcons.AutoMirrored.Filled.InsertDriveFile,
            if (isDir) TintRole.DONE else TintRole.NEUTRAL,
        )
        Spacer(Modifier.width(10.dp))
        Text(item.name, fontSize = 13.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
        if (!isDir && item.size > 0) {
            Text(formatBytes(item.size), fontSize = 11.sp, color = Primer.TextTertiary)
        }
    }
}

private fun formatBytes(n: Long): String = when {
    n >= 1024 -> "%.1f KB".format(n / 1024.0)
    else -> "$n B"
}

// ── Issue 列表 ──

@Composable
fun IssueListContent(sessionJson: String, owner: String, repo: String, refreshTick: Int = 0, onItemClick: (IssueItem) -> Unit) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    // 缓存键先于状态声明：key 变化（切仓库/目录/分支）时列表自动清空，
    // 避免新请求失败时静默显示上一页内容
    val cacheKey = ListCache.key(owner, repo, ListCache.PAGE_ISSUES)
    var items by remember(cacheKey) { mutableStateOf<List<IssueItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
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
        val base = "/repos/$owner/$repo/issues?state=all"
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
                pagedPath("/repos/$owner/$repo/issues?state=all", next),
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
        loading -> ListLoading()
        error != null -> ListError(error!!) { retryTick++ }
        items.isEmpty() && !hasMore -> ListEmpty(stringResource(R.string.state_no_issues))
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) {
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

/**
 * 议题行：卡片面 + 状态图标牌（决策六）。
 *
 * 原来是一行裸文本 + 16dp 状态圆点。圆点只说「有状态」，图标牌能说「什么状态」：
 * 开启 = `ErrorOutline`（`SUCCESS` 绿）、已关闭 = `CheckCircle`（`DANGER` 红）——
 * 颜色沿用 [stateColor] 那一套（open 绿 / closed 红 / merged 紫），不另造语义。
 */
@Composable
private fun IssueRow(item: IssueItem, onClick: () -> Unit) {
    val open = item.state == "open"
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintChip(
            if (open) BranchbaseIcons.Filled.ErrorOutline else BranchbaseIcons.Filled.CheckCircle,
            if (open) TintRole.SUCCESS else TintRole.DANGER,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, lineHeight = 18.sp)
            Spacer(Modifier.height(3.dp))
            Text("#${item.number} · ${item.author} · ${shortTime(item.createdAt).resolve()}", fontSize = 11.5.sp, color = Primer.TextTertiary)
        }
    }
}

// ── PR 列表 ──

@Composable
fun PullListContent(sessionJson: String, owner: String, repo: String, branch: String? = null, refreshTick: Int = 0, onItemClick: (PullItem) -> Unit) {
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
        loading -> ListLoading()
        error != null -> ListError(error!!) { retryTick++ }
        items.isEmpty() && !hasMore -> ListEmpty(stringResource(R.string.state_no_pull_requests))
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) {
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

/**
 * 拉取请求行：卡片面 + 状态图标牌（决策九）。映射与 Issues 同一条规则、换 `CallSplit` 图标：
 * 开启 `SUCCESS` 绿、已关闭 `DANGER` 红、已合并 `DONE` 紫（`stateColor` 本来就这么分）。
 */
@Composable
private fun PullRow(item: PullItem, onClick: () -> Unit) {
    // 已合并优先：/pulls 对已合并的 PR 返回 state=closed，不能只看 state（否则全标红）
    val role = when (item.displayState) {
        "open" -> TintRole.SUCCESS
        "merged" -> TintRole.DONE
        else -> TintRole.DANGER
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
        TintChip(BranchbaseIcons.Filled.CallSplit, role)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, lineHeight = 18.sp)
            Spacer(Modifier.height(3.dp))
            Text("#${item.number} · ${item.author} · ${shortTime(item.createdAt).resolve()}", fontSize = 11.5.sp, color = Primer.TextTertiary)
        }
    }
}

// ── 提交列表 ──

@Composable
fun CommitListContent(sessionJson: String, owner: String, repo: String, branch: String? = null, refreshTick: Int = 0, onItemClick: (CommitItem) -> Unit) {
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
        loading -> ListLoading()
        error != null -> ListError(error!!) { retryTick++ }
        items.isEmpty() && !hasMore -> ListEmpty(stringResource(R.string.state_no_commits))
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) {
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

/**
 * 提交行：卡片面 + 图标牌（决策十）。
 *
 * 原来左侧是 24dp 蓝色字母圆（作者首字母）。字母圆与图标牌不是同一种语言（圆 vs 方、字母 vs 图标），
 * 而且作者名下一行就写着 —— 现在换成 `Commit` 图标（`TintRole.ACCENT`，与 More 菜单「提交」同色）。
 */
@Composable
private fun CommitRow(item: CommitItem, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintChip(BranchbaseIcons.Filled.Commit, TintRole.ACCENT)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.message, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, maxLines = 2)
            Spacer(Modifier.height(3.dp))
            Text("${item.author} · ${item.sha} · ${shortTime(item.date).resolve()}", fontSize = 11.5.sp, color = Primer.TextTertiary)
        }
    }
}

// ── 工作流列表 ──

@Composable
fun WorkflowListContent(sessionJson: String, owner: String, repo: String, branch: String? = null, refreshTick: Int = 0, onItemClick: (WorkflowItem) -> Unit, onLongPress: (WorkflowItem) -> Unit = {}) {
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
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) {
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

/**
 * 工作流行（Actions 的**工作流列表**，不是运行记录 —— 运行记录是 `WorkflowRunRow`）。
 *
 * 1.4.77：这一层上一版漏了，真机截图里还是一片裸文本。现在与运行行同一套：
 * 卡片面 + 22dp 图标牌（启用 `ACCENT` 蓝、禁用 `NEUTRAL`），右侧仍是状态短名。
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun WorkflowRow(item: WorkflowItem, onClick: () -> Unit, onLongClick: () -> Unit = {}) {
    val active = item.state == "active"
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.PlayArrow, if (active) TintRole.ACCENT else TintRole.NEUTRAL)
        Spacer(Modifier.width(10.dp))
        Text(item.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
        Text(stateLabelOf(item.state), fontSize = 11.sp, color = Primer.TextTertiary)
    }
}

// ── 发布列表 ──

@Composable
fun ReleaseListContent(
    sessionJson: String,
    owner: String,
    repo: String,
    refreshTick: Int = 0,
    onOpenDetail: (ReleaseItem) -> Unit = {},
    onCreate: () -> Unit = {},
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
        loading -> ListLoading()
        error != null -> ListError(error!!) { retryTick++ }
        else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) {
            // 新建入口从「占满整行的描边空框」收成标题行右侧的圆形「+」。
            // 原来那个按钮没有任何信息，却永远压在列表最上面，进页面第一眼是个空框；
            // 收进标题行后入口还在（有写权限时才出现），但不再吃一整行。
            item {
                DetailSectionTitle(if (items.isEmpty()) stringResource(R.string.nav_releases) else stringResource(R.string.label_releases_count, items.size)) {
                    if (canPush) NewReleaseButton(onCreate)
                }
            }
            if (items.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.state_no_releases),
                        fontSize = 13.sp,
                        color = Primer.TextTertiary,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
                    )
                }
            } else {
                // release id 全局唯一；id 缺失（0）时退回 tag（仓库内唯一）兜底，避免重复 key
                items(items, key = { if (it.id != 0L) it.id else it.tag }) { item ->
                    ReleaseRow(item, isLatest = item.id != 0L && item.id == latestId) { onOpenDetail(item) }
                }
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

/**
 * 「新建发布」入口：30dp 圆形「+」。
 *
 * 只做图标不做文字，是因为它旁边就是「发布 · N」标题 —— 位置本身已经说明了这个加号加的是什么，
 * 再写一遍「新建发布」是重复信息。填充用中性面 `Gray150`、图标用 `IconPrimary`，
 * 不抢蓝色（蓝色留给页面里真正的主链接）。
 */
@Composable
private fun NewReleaseButton(onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(Primer.Gray150).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            BranchbaseIcons.Filled.Add,
            contentDescription = stringResource(R.string.action_new_release),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(17.dp),
        )
    }
}

/**
 * 发布条目。
 *
 * 版式对齐 GitHub 网页的 Releases 列表：**tag 是第一眼信息**（它是唯一稳定标识，
 * name 可能是空的或与 tag 重复），所以 tag 做成等宽胶囊放在最前；
 * 徽章紧挨着说明这条的性质（最新发布 / 预发布 / 草稿）；name 与元信息依次降一级。
 * 原来的版本把 name 放第一行、tag 混在灰色小字里 —— 一眼扫过去分不出哪条是哪个版本。
 */
@Composable
/**
 * 发布行：卡片面 + 语义图标牌（决策八）。
 *
 * 原来是一行裸内容 + 底部分隔线。现在换成 `cardSurface()`，卡片之间不再靠 1dp 灰线切；
 * 左侧图标牌按**发布性质**取色：草稿 `WARNING`、预发布 `ACCENT`、最新 `SUCCESS`、其余 `NEUTRAL` ——
 * 与通知列表里 Release 用 `LocalOffer` 的语义一致。
 */
private fun ReleaseRow(item: ReleaseItem, isLatest: Boolean, onClick: () -> Unit) {
    val role = when {
        item.draft -> TintRole.WARNING
        item.prerelease -> TintRole.ACCENT
        isLatest -> TintRole.SUCCESS
        else -> TintRole.NEUTRAL
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.LocalOffer, role)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ReleaseTagChip(item.tag)
                if (isLatest) {
                    Spacer(Modifier.width(7.dp))
                    ReleaseChip(stringResource(R.string.label_latest_release), Primer.SuccessTextStrong, Primer.SuccessSurface)
                }
                if (item.prerelease) {
                    Spacer(Modifier.width(7.dp))
                    ReleaseChip(stringResource(R.string.label_prerelease), Primer.AccentText, Primer.InfoSurfaceSoft)
                }
                if (item.draft) {
                    Spacer(Modifier.width(7.dp))
                    ReleaseChip(stringResource(R.string.label_draft), Primer.WarningTextStrong, Primer.WarningSurface)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                item.name,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                buildString {
                    append(shortTime(item.createdAt).resolve())
                    if (item.author.isNotBlank()) append(" · ${item.author}")
                    if (item.assets.isNotEmpty()) append(stringResource(R.string.suffix_asset_count, item.assets.size))
                },
                fontSize = 11.5.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text("›", fontSize = 15.sp, color = Primer.TextTertiary)
    }
}

/** 发布性质徽章（最新发布 / 预发布 / 草稿）。底色与文字色成对给，不写死。 */
@Composable
internal fun ReleaseChip(text: String, fg: Color, bg: Color) {
    Text(
        text,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        color = fg,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(bg)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/**
 * tag 胶囊（等宽）。
 *
 * 列表与详情页共用：tag 是发布唯一稳定的标识（name 可以是空的或与 tag 重复），
 * 两处必须长得一样，否则用户在列表认出的「那个 v1.2.0」到详情页就对不上了。
 */
@Composable
internal fun ReleaseTagChip(tag: String) {
    Text(
        tag,
        fontSize = 11.5.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        color = Primer.Blue500,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp))
            .background(Primer.Gray150).padding(horizontal = 7.dp, vertical = 2.dp),
    )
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

    Column(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                BranchbaseIcons.AutoMirrored.Filled.ArrowBack,
                stringResource(R.string.action_back),
                tint = Primer.IconPrimary,
                modifier = Modifier.size(24.dp).iconTap { onBack() },
            )
            Spacer(Modifier.width(8.dp))
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
        }
        when {
            loading -> ListLoading()
            error != null -> ListError(error!!, onRetry = { tick++ })
            type == "fork" && forks.isEmpty() -> ListEmpty(stringResource(R.string.state_no_forks))
            type != "fork" && users.isEmpty() -> ListEmpty(stringResource(R.string.state_no_content))
            type == "fork" -> BranchbaseLazyColumn(Modifier.fillMaxSize()) { items(forks) { ForkRow(it) } }
            else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) { items(users) { UserRow(it) } }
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

    Column(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                BranchbaseIcons.AutoMirrored.Filled.ArrowBack,
                stringResource(R.string.action_back),
                tint = Primer.IconPrimary,
                modifier = Modifier.size(24.dp).iconTap { onBack() },
            )
            Spacer(Modifier.width(8.dp))
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
        }
        when {
            loading -> ListLoading()
            error != null -> ListError(error!!, onRetry = { tick++ })
            users.isEmpty() -> ListEmpty(stringResource(R.string.state_no_content))
            else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) { items(users) { UserRow(it) } }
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

@Composable
private fun UserRow(user: UserItem) {
    Row(Modifier.fillMaxWidth().padding(12.dp, 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Primer.Blue500), contentAlignment = Alignment.Center) {
            if (user.avatarUrl != null) AsyncImage(model = user.avatarUrl, contentDescription = user.login, modifier = Modifier.size(32.dp).clip(CircleShape))
            else Text(user.login.take(1).uppercase(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Text(user.login, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.Blue500)
    }
}

@Composable
private fun ForkRow(fork: ForkItem) {
    Row(Modifier.fillMaxWidth().padding(12.dp, 16.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Primer.Blue500), contentAlignment = Alignment.Center) {
            Text(fork.fullName.take(1).uppercase(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(fork.fullName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.Blue500)
            if (fork.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(fork.description, fontSize = 12.5.sp, color = Primer.TextSecondary, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fork.language?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(LanguageColors.of(it)))
                        Spacer(Modifier.width(4.dp))
                        Text(it, fontSize = 12.sp, color = Primer.TextSecondary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(BranchbaseIcons.Filled.Star, null, tint = Primer.IconSecondary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(2.dp))
                    Text(fork.stars.toString(), fontSize = 12.sp, color = Primer.TextSecondary)
                }
            }
        }
    }
}

// ── 设置（入口列表 → 仓库设置决策页 / PR 一条龙） ──

/** PR 一条龙的提交信息初值（决策页里可改；只是默认，不再是写死的唯一值）。 */

/**
 * 该仓库在「文件页」留下的待提交草稿（仓库内相对路径）—— 一条龙的真实改动来源。
 *
 * 目录约定与文件页一致（`files/edit/single/{owner}/{repo}`，见 `RepositoryFileViewer.draftRoot()`）：
 * 用户在代码页编辑并**保存草稿** → 回到仓库页 ⋮ → 开 PR 一条龙，这里就能把清单接进去。
 * 只认已落盘的草稿：正在编辑、还没保存的那份只在文件页的内存里，本页看不到。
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

@Composable
fun RepositorySettingsContent(
    sessionJson: String,
    owner: String,
    repo: String,
    branches: List<String>,
    defaultBranch: String,
) {
    val context = LocalContext.current
    // 0=入口列表 1=仓库设置决策页 2=PR 一条龙
    var subPage by remember { mutableStateOf(0) }
    // 决策页的结果冒泡到这里：返回入口列表后仍然看得到「默认分支已切换为 x」这类反馈
    // （旧实现 onFeedback = {} 直接丢掉）。error=true 时用红字。
    var feedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    // 待提交草稿：重新可见时重扫（代码页存完草稿回到仓库页，这里要看到新清单）。
    // 419：初值不再在组合期遍历目录（`walkTopDown` 会走 FUSE），首次也由 effect 在 IO 上算；
    // 可见性不在组合期读，页面不会因为这一项在切页时整页重组。
    var changedFiles by remember(owner, repo) { mutableStateOf<List<String>>(emptyList()) }
    PageResumeEffect(owner, repo) {
        changedFiles = pendingDraftPaths(context, owner, repo)
    }
    // 系统返回键：这两个子页住在「仓库页 → 设置 Tab」里，页面层级是本内容自己的 subPage，
    // 而不是路由层级 —— 没有这一句，返回键会直接踢掉整个仓库（issue #3 P0-7b）。
    PageBackHandler(subPage != 0) { subPage = 0 }
    when (subPage) {
        1 -> {
            com.branchbase.ui.decision.RepoSettingScreen(
                sessionJson = sessionJson,
                owner = owner,
                repo = repo,
                branches = branches,
                defaultBranch = defaultBranch,
                onBack = { subPage = 0 },
                onFeedback = { msg, error -> feedback = msg to error },
                // 嵌在设置 Tab 里：不画第二条顶栏，按钮区让开悬浮底栏
                embedded = true,
            )
            return
        }
        2 -> {
            com.branchbase.ui.decision.PrOnestopScreen(
                sessionJson = sessionJson,
                owner = owner,
                repo = repo,
                baseBranch = defaultBranch,
                // 默认提交信息是**用户可见文案**（会进提交历史），所以走资源而不是常量：
                // 英文界面下应该提交英文说明，而不是把中文写进别人的仓库历史。
                commitMessage = context.getString(R.string.pr_default_commit_message),
                // 真实改动只能来自文件页草稿；一个都没有时一条龙第②步会明确拦住（不假装能开 PR）
                changedFiles = changedFiles,
                // 分支清单来自仓库页（同一份 branches），第①步据此查重名
                branches = branches,
                onBack = { subPage = 0 },
                onCreated = { msg ->
                    msg?.let { feedback = it to false }
                    subPage = 0
                },
                embedded = true,
            )
            return
        }
    }
    // 原先还有一条「许可证」占位行（enabled=false，点了没反应），已随占位清理移除
    val entries = listOf(
        Triple(stringResource(R.string.label_repo_settings_menu), 1, true),
        Triple(
            if (changedFiles.isEmpty()) {
                stringResource(R.string.label_pr_onestop_no_drafts)
            } else {
                stringResource(R.string.label_pr_onestop_with_drafts, changedFiles.size)
            },
            2,
            true,
        ),
    )
    BranchbaseLazyColumn(Modifier.fillMaxSize()) {
        // 决策页带回来的结果（成功 / 失败）就显示在这里 —— 沿用决策页同一条反馈行，不另造提示组件
        feedback?.let { (msg, error) -> item { FeedbackLine(msg, error = error) } }
        items(entries) { (name, target, enabled) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (enabled) Modifier.clickable { subPage = target } else Modifier)
                    .padding(14.dp, 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    name,
                    fontSize = 14.sp,
                    color = if (enabled) Primer.TextPrimary else Primer.TextTertiary,
                    modifier = Modifier.weight(1f),
                )
                Text("›", fontSize = 16.sp, color = Primer.TextTertiary)
            }
        }
    }
}