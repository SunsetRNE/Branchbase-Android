package com.branchbase.ui.profile

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.cache.PageCache
import com.branchbase.cache.RepoPrefetcher
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.AccountStore
import com.branchbase.core.RustBridge
import com.branchbase.core.optNonNullString
import com.branchbase.theme.Primer
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.PageResumeEffect
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.CardShadowLevel
import org.json.JSONObject

/**
 * 仓库列表的**来源**：账号自己的仓库（`/user/repos`）与星标（`/user/starred`）。
 *
 * 两者是同一套列表 UI 的两份数据，切换只换「列表主体过滤哪一份」—— 搜索框、语言筛选、行卡、
 * 折叠行为都不分来源（见 [ProfileRepositories]）。星标原先是 More 气泡里一个独立整页
 * （`StarsScreen`），现已并进「仓库」Tab。
 *
 * [cacheName] 进 `PageCache` 的键（`profile:<login>:<cacheName>`）：两份来源各存各的，
 * 与个人页的仓库列表共用 `repos` 那一份，所以两边切换不会多打一次请求。
 */
internal enum class RepoSource(@StringRes val labelRes: Int, val cacheName: String, val path: String) {
    Mine(R.string.profile_tab_repositories, "repos", "/user/repos"),
    Starred(R.string.nav_starred, "starred", "/user/starred"),
}

/**
 * 一份来源的取数状态：加载 / 失败 / 就绪各存各的，不靠「列表空不空」猜。
 *
 * 两份来源各有一份：切来源时另一份已经取好的数据原样留着，切回来不重新联网。
 */
private data class RepoSourceState(
    val repos: List<RepoItem> = emptyList(),
    /** 至少取回过一次（含缓存直出）—— 切过来时还要不要发请求看它。 */
    val loaded: Boolean = false,
    val loading: Boolean = true,
    /** 回源失败且手里一条数据都没有（失败与「真的没有」分开显示）。 */
    val failed: Boolean = false,
)

/**
 * 主界面的「仓库」Tab：**当前登录账号的仓库列表**（`/user/repos`）与**星标**（`/user/starred`），
 * 由标题卡旁的来源切换槽在两者之间切换。
 *
 * 列表本体（搜索浮层卡 + 语言筛选浮窗 + 仓库卡）与个人页的「仓库」Tab 是**同一份**
 * [ProfileRepositories] —— 「主 Tab 显示仓库列表」开着时列表住在这里、个人页那枚 Tab 不出现；
 * 关掉时这一格不渲染，列表回到个人页。同一能力只在一处（`docs/specs/modules-design.md` §0.1）。
 *
 * 取数口径与个人页一致（同一份缓存键 `profile:<login>:repos`、先直出再回源、回源走
 * [PageCache.refreshDetached] 暖缓存），所以两边切换不会多打一次请求；这里只是把
 * 「谁在拿这份数据」从个人页换成主界面。星标是另一份键（`…:starred`），同样走这一套。
 *
 * ## 星标是懒加载的
 *
 * 进这一格只取当前来源；第一次切到星标才发 `/user/starred`（之后由缓存直出）。
 * 不为没看过的星标多打一次请求 —— 同一份来源同时只跑一趟取数（[inFlight]）。
 */
@Composable
fun MyReposTab(
    sessionJson: String,
    onOpenRepo: (String) -> Unit,
    /** 打开「本地仓库」独立页（顶栏右上角的图标入口；2026-12-24）。 */
    onOpenLocalRepos: () -> Unit = {},
) {
    val context = LocalContext.current
    // sessionJson 只解析一次（与个人页同一条理由：它每重组一次就整份解析一遍）
    val session = remember(sessionJson) { runCatching { JSONObject(sessionJson) }.getOrNull() }
    val token = remember(session) {
        runCatching { session?.getJSONObject("token")?.optNonNullString("access_token") }.getOrNull() ?: ""
    }
    val host = remember(session) { session?.optNonNullString("host", "github.com") ?: "github.com" }
    // login 兜底顺序与个人页一致：session.user.login → 当前账号（多账号表）→ 空
    val accountLogin = remember { AccountStore.currentLogin(context) }
    val login = session?.optJSONObject("user")?.optNonNullString("login")?.takeIf { it.isNotBlank() }
        ?: accountLogin.takeIf { it.isNotBlank() }
        ?: ""
    val cacheManager = remember(context) {
        SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
    }

    var source by rememberSaveable { mutableStateOf(RepoSource.Mine) }
    // 顶栏右上角的「本地仓库」入口只在**本地仓库（Git）模式**下出现（2026-12-24 用户裁决）。
    // 模式在别处改过（文件页 / 仓库页的选择器）就重读 —— 修订号是进程级的，这一格又保活。
    val modeRevision = CommitModeStore.revision
    val localRepoMode = remember(modeRevision) { commitMode(context) == CommitMode.LOCAL_REPO }
    var mine by remember { mutableStateOf(RepoSourceState()) }
    var starred by remember { mutableStateOf(RepoSourceState()) }
    var retryTick by remember { mutableIntStateOf(0) }
    // 同一份来源同时只跑一趟：页面重可见的校验与首次切过来的懒加载可能叠在一起。
    // 只在主线程读写（两个 effect 的协程体都在主线程，第一个挂起点之前不会交错）。
    val inFlight = remember { mutableSetOf<RepoSource>() }

    fun stateOf(target: RepoSource): RepoSourceState = if (target == RepoSource.Mine) mine else starred

    fun update(target: RepoSource, transform: (RepoSourceState) -> RepoSourceState) {
        if (target == RepoSource.Mine) mine = transform(mine) else starred = transform(starred)
    }

    suspend fun fetch(target: RepoSource): String? = when (target) {
        RepoSource.Mine -> RustBridge.getMyRepos(host, token)
        RepoSource.Starred -> RustBridge.getStarredRepos(host, token)
    }

    suspend fun load(target: RepoSource) {
        if (!inFlight.add(target)) return
        try {
            val key = if (login.isBlank()) null else PageCache.profileKey(login, target.cacheName)

            // ① 先直出缓存（含过期数据）
            if (key != null) {
                PageCache.cachedFirst(cacheManager, key, PageCache.TYPE_PROFILE)?.let { cached ->
                    parseRepos(cached, me = login).takeIf { it.isNotEmpty() }?.let { list ->
                        update(target) { it.copy(repos = list, loading = false) }
                    }
                }
            }

            // ② 回源并写回（离开页面也照样落缓存，见 refreshDetached 的注释）
            //
            // `wentToNetwork` 只在**真的**进到 fetch lambda 时置位：TTL 内 refresh 直接返回缓存、不发请求，
            // 日志不能照旧写「→ 200」（与个人页 `loadRepos` 同一处修，见那里的注释）。
            var wentToNetwork = false
            val json = if (key != null) {
                PageCache.refreshDetached(cacheManager, key, PageCache.TYPE_PROFILE) {
                    wentToNetwork = true
                    fetch(target)
                }
            } else {
                wentToNetwork = true
                fetch(target)?.takeIf { !it.startsWith("ERROR:") }
            }
            if (json == null) {
                // 回源失败：有旧数据就继续用旧的（refresh 失败不覆盖缓存），一条都没有才是「失败态」
                update(target) { it.copy(loaded = true, loading = false, failed = it.repos.isEmpty()) }
                Logger.net("GET ${target.path} → 失败/空", "GitHubAPI")
                return
            }
            val list = parseRepos(json, me = login)
            update(target) { it.copy(repos = list, loaded = true, loading = false, failed = false) }
            Logger.net(
                if (wentToNetwork) "GET ${target.path} → 200（${list.size} 个仓库）"
                else "GET ${target.path} → 缓存未过期，零请求（${list.size} 个仓库）",
                "GitHubAPI",
            )
            if (target == RepoSource.Starred) {
                // 预加载首屏几个仓库的详情（点进去直接命中缓存；计费网络自动跳过）
                RepoPrefetcher.warmList(
                    context = context,
                    host = host,
                    token = token,
                    entries = list.map {
                        it.fullName.substringBefore('/') to it.fullName.substringAfter('/', "")
                    },
                )
            }
        } finally {
            inFlight.remove(target)
        }
    }

    // Tab 保活 ⇒ effect 只跑一次；切回这一格时重新校验当前来源（cachedFirst → refresh，TTL 内不联网）。
    PageResumeEffect(host, token, login, retryTick) {
        load(source)
    }
    // 切到另一份来源：取过了就直接用，没取过才发请求。
    LaunchedEffect(source) {
        if (!stateOf(source).loaded) load(source)
    }

    // 顶栏交给列表容器：搜索行随内容上抬时是**同一组节点**一路收进顶栏、落在标题卡右侧
    // （见 ProfileRepositories 的「形变」）。所以顶栏不放在流里，而是画在搜索行之上，
    // 由它把标题卡的实测宽度报回来。顶栏本身是「一明一阴影」的两枚来源卡（[RepoSourceHeader]）：
    // 当前来源是大标题，另一份是阴影卡；阴影卡跟着同一段折叠进度一起收缩到消失。
    val current = stateOf(source)
    ProfileRepositories(
        repos = current.repos,
        loading = current.loading,
        failed = current.failed,
        onRetry = {
            update(source) { it.copy(loading = true, failed = false) }
            retryTick++
        },
        source = source,
        onOpenRepo = onOpenRepo,
        header = { scope ->
            RepoSourceHeader(
                source = source,
                onSelect = { source = it },
                collapse = scope.progress,
                onTitleWidth = scope.onTitleWidth,
            )
        },
        // 右上角的图标入口：只在本机开着「本地仓库」模式时给（个人页那一格不给，见 ProfileRepositories）
        trailingIcon = if (localRepoMode) {
            { RepoLocalReposEntry(onClick = onOpenLocalRepos) }
        } else {
            null
        },
    )
}

/**
 * 「本地仓库」入口：顶栏右上角的一枚**纯图标**方块卡（2026-12-24 用户裁决「只放一个图标」）。
 *
 * 与返回小卡同一套卡面（32dp 见方 / 9dp 圆角 / Subtle 阴影 / 18dp 图标），因此与左边的
 * 「仓库 / 星标」两枚来源卡同一行平齐。图标沿用首页「本机 · 本地仓库」那一行的 `AccountTree` ——
 * 同一个概念全 App 用同一枚图标。
 */
@Composable
private fun RepoLocalReposEntry(onClick: () -> Unit) {
    FloatingCardButton(
        onClick = onClick,
        modifier = Modifier.size(FloatCardRowHeight),
        shape = FloatCardShape,
        level = CardShadowLevel.Subtle,
        contentPadding = PaddingValues(0.dp),
    ) {
        Icon(
            BranchbaseIcons.Filled.AccountTree,
            contentDescription = stringResource(R.string.label_local_repos),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(18.dp),
        )
    }
}
