package com.branchbase.ui.search

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.branchbase.R
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.RustBridge
import com.branchbase.core.optNonNullString
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.repository.RepoDeepLink
import com.branchbase.uikit.resolve
import com.branchbase.theme.Primer
import kotlinx.coroutines.launch
import org.json.JSONObject
/**
 * 搜索界面（参考 GitHub 网页版三层结构）。
 *
 * 搜索框 / 工具栏（类型下拉+排序下拉+过滤）/ 结果列表 / 过滤面板。
 */
@Composable
fun SearchScreen(
    sessionJson: String,
    onBack: () -> Unit,
    /**
     * 站内跳转（仓库 / issue / PR / 提交 / 文件）。
     *
     * 走的与「通知深链接」同一条路由（`RepoDeepLink` → `MainScreen` 的仓库路由），
     * 因此落点与返回栈行为完全一致，搜索结果页不需要自己拼导航。
     */
    onOpenInApp: (RepoDeepLink) -> Unit,
    /** 站内入口带过来的预填查询词（«待我审查 / 分配给我»）；null = 普通搜索页。 */
    initialQuery: String? = null,
    /** 预填类型；与 [initialQuery] 一起用。 */
    initialType: SearchType? = null,
    /**
     * 这次是不是**新开的一页**（从首页搜索条 / 预填入口进来）。
     *
     * `true` → 清掉 ViewModel 里上一次的词与「已搜过」，给一个空搜索页；
     * `false`（默认）→ 从结果详情返回，ViewModel 里的会话要保留、按缓存直出。
     * 处理完由 [onFreshEntryHandled] 回报，调用方把标记收回去。
     */
    freshEntry: Boolean = false,
    onFreshEntryHandled: () -> Unit = {},
) {
    LaunchedEffect(Unit) { Logger.ui("进入搜索页", "Compose") }
    val token = runCatching { JSONObject(sessionJson).getJSONObject("token").optNonNullString("access_token") }.getOrNull() ?: ""
    val host = runCatching { JSONObject(sessionJson).optNonNullString("host", "github.com") }.getOrDefault("github.com")

    val context = LocalContext.current
    val cacheManager = remember {
        val db = SearchCacheDatabase.getInstance(context)
        SearchCacheManager(db.searchCacheDao())
    }

    val scope = rememberCoroutineScope()

    /**
     * 搜索词 / 类型 / 排序 / 筛选存在 ViewModel 里（不是 `remember`）：
     * 点进某个结果再返回时，搜索页会被销毁重建，放 `remember` 会全部归零。
     */
    // 选项记忆按账号落盘：结果受账号权限影响，检索条件也不该跟着账号串（同 searchCacheKey 的理由）
    val login = remember(sessionJson, context) {
        runCatching { JSONObject(sessionJson).getJSONObject("user").optNonNullString("login") }
            .getOrNull()?.takeIf { it.isNotBlank() }
            ?: com.branchbase.core.AccountStore.currentLogin(context)
    }
    val optionStore = remember(login) { SearchOptionStore(context, login) }
    // 工厂只在**首次创建**时读记忆：首帧就是上次的矩阵，不闪一帧默认值
    val vm: SearchViewModel = viewModel(
        factory = remember(optionStore) { SearchViewModel.factory(optionStore.load()) },
    )
    var query by vm.queryState
    var selectedLanguage by vm.languageState
    var advancedValues by vm.advancedState
    var type by vm.typeState
    var sortKey by vm.sortKeyState
    var searched by vm.searchedState

    // 纯界面态（抽屉是否展开）留在这里即可；抽屉里的分段选中/展开行是瞬时态，跟着抽屉生灭
    var drawerOpen by remember { mutableStateOf(false) }

    // 结果本身不进 ViewModel：返回时按缓存直出（命中即瞬时），避免在内存里留一份大对象
    var results by remember { mutableStateOf<List<SearchItem>>(emptyList()) }
    var codeResults by remember { mutableStateOf<List<CodeResult>>(emptyList()) }
    var pullResults by remember { mutableStateOf<List<PullResult>>(emptyList()) }
    var commitResults by remember { mutableStateOf<List<CommitResult>>(emptyList()) }
    var topicResults by remember { mutableStateOf<List<TopicResult>>(emptyList()) }
    var total by remember { mutableStateOf(0L) }
    // 分页：已拿到的页码 + 是否正在加载下一页（与首屏 loading 分开，底部只转小圈）
    var page by remember { mutableStateOf(1) }
    var loadingMore by remember { mutableStateOf(false) }
    // 翻页失败与首屏失败**分开**：翻页失败只在页脚说明，不能把已有结果整屏换成错误态
    // （issue #2 P1-7：翻页错误清空结果）
    var pagingError by remember { mutableStateOf<String?>(null) }
    // 返回页面时会自动重搜，先亮加载态，避免闪一帧「未找到结果」
    var loading by remember { mutableStateOf(vm.hasPendingSession()) }
    var searchError by remember { mutableStateOf<String?>(null) }

    /** 把当前四维矩阵写回记忆：抽屉里每改一项就落一次，进程随时被杀也不会丢。 */
    fun persistOptions() {
        optionStore.save(SearchOptions(type, sortKey, selectedLanguage, advancedValues))
    }

    /**
     * 发起一次搜索。
     *
     * [forceRefresh] = true 表示**用户显式按了搜索**（放大镜 / 键盘回车）：跳过缓存直接回源。
     * 缓存是给「返回页面 / 切回前台时直出」用的；显式动作若也吃缓存，用户只会看到界面原地不动，
     * 读起来就是「点了没反应」。抽屉关掉时的重搜走缓存（矩阵没变时没必要再打一次 GitHub）。
     */
    fun doSearch(forceRefresh: Boolean = false) {
        // ① 请求发起时把条件**快照**下来：协程恢复时用户可能已经改了类型/排序，
        //    那时再读 type/results 会把 A 类型的结果按 B 类型解析、写进 B 的状态桶
        val query0 = query
        if (query0.isBlank()) return
        val type0 = type
        val sortKey0 = sortKey
        val q = buildSearchQuery(query0, type0, selectedLanguage, advancedValues, advancedFilters)
        // 键必须含语言 / 高级筛选：用原文当键的话，只改这两维会命中同一条旧缓存，
        // 看起来就是「点完成没反应」
        val cacheKey = searchCacheKey(type0, query0, selectedLanguage, advancedValues, advancedFilters, sortKey0, login)

        // ② 统一解析并写入对应类型状态（按快照里的类型）
        fun parseAndSet(json: String) {
            when (type0) {
                SearchType.CODE -> { val p = parseCodeResults(json); codeResults = p.first; total = p.second }
                SearchType.PULLS -> { val p = parsePullResults(json); pullResults = p.first; total = p.second }
                SearchType.COMMITS -> { val p = parseCommitResults(json); commitResults = p.first; total = p.second }
                SearchType.TOPICS -> { val p = parseTopicResults(json); topicResults = p.first; total = p.second }
                else -> { val p = parseResults(json, type0, me = login); results = p.first; total = p.second }
            }
        }

        // ③ 仓库搜索：预加载前几个结果的详情（点进去直接命中缓存；计费网络自动跳过）
        fun warmRepos(found: List<SearchItem>) {
            if (type0 != SearchType.REPOS) return
            com.branchbase.cache.RepoPrefetcher.warmList(
                context = context,
                host = host,
                token = token,
                // 仓库结果的 title 就是 full_name（见 parseResults）
                entries = found.map {
                    it.title.substringBefore('/') to it.title.substringAfter('/', "")
                },
            )
        }

        // ④ 请求序号：快速连点 / 改条件后再搜时，旧响应后到就丢弃（否则会覆盖新结果、提前收掉转圈）
        val token0 = vm.nextSeq()
        page = 1
        loading = true
        searchError = null
        pagingError = null
        scope.launch {
            // 命中缓存：读本地数据库（显式搜索不回源缓存，见 doSearch 的 forceRefresh）
            val cached = if (forceRefresh) null else cacheManager.get(cacheKey, type0.cacheKey)
            if (cached != null) {
                if (!vm.isCurrent(token0)) return@launch
                parseAndSet(cached)
                searched = true
                loading = false
                warmRepos(results)
                return@launch
            }

            // 未命中：拉远端并写缓存
            val json = when (type0) {
                SearchType.CODE -> RustBridge.searchCode(host, token, q)
                SearchType.REPOS -> RustBridge.searchRepositories(host, token, q, sortKey)
                SearchType.USERS -> RustBridge.searchUsers(host, token, q)
                SearchType.ISSUES, SearchType.PULLS -> RustBridge.searchIssues(host, token, q)
                SearchType.COMMITS -> RustBridge.searchCommits(host, token, q)
                SearchType.TOPICS -> RustBridge.searchTopics(host, token, q)
            }
            // 回来时若不是最新一次搜索：整份结果丢弃（连 loading 都不要动，那是新请求的）
            if (!vm.isCurrent(token0)) return@launch

            Logger.net("搜索 ${type0.cacheKey}: $q → ${if (json != null && !json.startsWith("ERROR:")) "200" else "失败"}", "search")
            if (json != null && !json.startsWith("ERROR:")) {
                // 先立即用拉取结果填充展示，再异步写入缓存（更新缓存与展示同源、同步发生）
                parseAndSet(json)
                page = 1
                cacheManager.put(cacheKey, type0.cacheKey, json)
                searched = true
                warmRepos(results)
            } else {
                // 搜索失败（网络错误 / 速率限制 / 权限不足等），区别于「无结果」
                searched = true
                searchError = friendlySearchError(json).resolve(context)
            }
            loading = false
        }
    }

    // 从结果进详情再返回：搜索词与条件还在（ViewModel），这里按缓存直出结果。
    // 带预填进来时由下面的 effect 接手，避免同一次进入搜两遍。
    LaunchedEffect(Unit) {
        when {
            // 预填：词与类型由下面那个 effect 写，这里不重搜。
            !initialQuery.isNullOrBlank() -> Unit
            // 新开的一页（首页搜索条）：空搜索页 —— 不带着上一次的词、类型和结果进来。
            freshEntry -> {
                vm.startNewSession(optionStore.load())
                // 组合期 `loading` 是按「有没有待恢复的会话」初始化的；新会话没有，
                // 这里必须手动收掉，否则页面会一直停在加载态（没有任何请求会把它置回 false）。
                loading = false
                searchError = null
                pagingError = null
                results = emptyList()
                codeResults = emptyList()
                pullResults = emptyList()
                commitResults = emptyList()
                topicResults = emptyList()
                total = 0L
                page = 1
            }
            // 从结果详情返回：按缓存直出，不吃网络。
            vm.hasPendingSession() -> doSearch()
        }
        if (freshEntry) onFreshEntryHandled()
    }

    // 站内入口的预填（«待我审查 / 分配给我»）：把词与类型写进同一份 ViewModel 状态，
    // 再走正常搜索路径（缓存命中就直出，不吃网络）。搜索页已在场时改入口也能生效。
    //
    // **不落盘**（475 之前会 `persistOptions()`）：预填是这一次导航的意图，
    // 把它写进用户的默认矩阵，等于替用户把「议题」选成了下次进来时的默认类型。
    LaunchedEffect(initialQuery, initialType) {
        val q = initialQuery?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        query = q
        initialType?.let { type = it }
        doSearch(forceRefresh = false)
    }

    /** 当前类型的已展示条数（分页推进与「已到底」判断共用）。 */
    fun shownCount(): Int = when (type) {
        SearchType.CODE -> codeResults.size
        SearchType.PULLS -> pullResults.size
        SearchType.COMMITS -> commitResults.size
        SearchType.TOPICS -> topicResults.size
        else -> results.size
    }

    /**
     * 解析并把新一页**追加**到对应列表（按 key 去重）。返回本页新增条数。
     *
     * 去重是必须的：GitHub 分页在数据变动时会出现同一项跨页重复（按 stars/updated 排序时尤其常见）。
     */
    fun appendPage(json: String, type0: SearchType): Int = when (type0) {
        SearchType.CODE -> {
            val p = parseCodeResults(json)
            val before = codeResults.size
            codeResults = mergePage(codeResults, p.first) { "${it.owner}/${it.repository}/${it.path}" }
            total = maxOf(total, p.second)
            codeResults.size - before
        }
        SearchType.PULLS -> {
            val p = parsePullResults(json)
            val before = pullResults.size
            pullResults = mergePage(pullResults, p.first) { "${it.repository}#${it.number}" }
            total = maxOf(total, p.second)
            pullResults.size - before
        }
        SearchType.COMMITS -> {
            val p = parseCommitResults(json)
            val before = commitResults.size
            commitResults = mergePage(commitResults, p.first) { it.sha }
            total = maxOf(total, p.second)
            commitResults.size - before
        }
        SearchType.TOPICS -> {
            val p = parseTopicResults(json)
            val before = topicResults.size
            topicResults = mergePage(topicResults, p.first) { it.name }
            total = maxOf(total, p.second)
            topicResults.size - before
        }
        else -> {
            val p = parseResults(json, type0, me = login)
            val before = results.size
            // 用定位信息当 key（标题会误伤不同仓库里的同名 issue，见 searchItemKey 说明）
            results = mergePage(results, p.first) { searchItemKey(it.target, it.title) }
            total = maxOf(total, p.second)
            results.size - before
        }
    }

    /**
     * 加载下一页（追加到现有列表）。
     *
     * ## 为什么不自动触发
     *
     * 搜索类接口的限额很紧（代码搜索约 10 次/分钟），滚到底自动翻页会让用户
     * 「只是滑两下」就撞上限流。这里做成**显式按钮**，并在按钮上写清「已显示 N / 共 M」，
     * 用户自己决定要不要继续 —— 与被限流时的提示（第 ⑤ 条）配套。
     *
     * ## 与首屏请求的关系
     *
     * 共用同一份条件快照与同一个请求序号：加载途中用户改了条件并重新搜索时，
     * 这一页的结果会因为序号过期而丢弃，不会把旧查询的第 2 页追加到新结果里。
     */
    fun loadMore() {
        if (loadingMore || loading) return
        val query0 = query
        val type0 = type
        val sortKey0 = sortKey
        if (query0.isBlank()) return
        val q = buildSearchQuery(query0, type0, selectedLanguage, advancedValues, advancedFilters)
        val next = nextPage(page, shownCount())
        val token0 = vm.nextSeq()

        loadingMore = true
        pagingError = null
        scope.launch {
            val json = when (type0) {
                SearchType.CODE -> RustBridge.searchCode(host, token, q, next)
                SearchType.REPOS -> RustBridge.searchRepositories(host, token, q, sortKey0, next)
                SearchType.USERS -> RustBridge.searchUsers(host, token, q, next)
                SearchType.ISSUES, SearchType.PULLS -> RustBridge.searchIssues(host, token, q, next)
                SearchType.COMMITS -> RustBridge.searchCommits(host, token, q, next)
                SearchType.TOPICS -> RustBridge.searchTopics(host, token, q, next)
                else -> null
            }
            loadingMore = false
            // 序号过期（期间有更新的搜索）：整份丢弃
            if (!vm.isCurrent(token0)) return@launch
            if (json == null || json.startsWith("ERROR:")) {
                // 翻页失败**只污染页脚**：已有结果必须留在屏幕上（issue #2 P1-7）
                pagingError = friendlySearchError(json).resolve(context)
                // 翻到 GitHub 的 1000 条上限：把总量收敛到已展示数，底部按钮随之收掉，
                // 不然用户会对着一个永远失败的按钮反复点。
                if (searchResultCapReached(json)) total = shownCount().toLong()
                return@launch
            }
            val received = appendPage(json, type0)
            page = next
            // 服务端返回的 total 比总量小 / 本页为空 → 视为到底（避免按钮一直转）
            if (received <= 0) total = shownCount().toLong()
            Logger.net("搜索 ${type0.cacheKey} 第 $next 页：+$received 条", "search")
        }
    }

    /** 结果列表底部：加载更多 / 加载中 / 已到底（五种结果类型共用一份页脚）。 */
    fun LazyListScope.pagingFooter(shown: Int) {
        item(key = "paging-footer") {
            SearchPagingFooter(
                shown = shown,
                total = total,
                loadingMore = loadingMore,
                error = pagingError,
                onLoadMore = { loadMore() },
            )
        }
    }

    /**
     * 结果点击派发：**站内有页面的走站内**（仓库 / issue / PR / 提交 / 文件），
     * 站内没有页面的（用户主页 / 主题页）交给浏览器。
     */
    fun openTarget(target: SearchTarget?) {
        when (target) {
            null -> Unit
            is SearchTarget.Web -> runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target.url)))
            }
            else -> target.toRepoDeepLink()?.let(onOpenInApp)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding(),
    ) {
        // 搜索框 + 选项入口：两枚同为 32dp 的浮层卡（与「仓库」Tab 的搜索/筛选一排同密度），
        // 三个语义图标分别落在「搜索（蓝）/ 筛选（紫）/ 清除（中性）」上
        SearchHeader(
            query = query,
            onQueryChange = { query = it },
            // 显式搜索（放大镜 / 回车）跳过缓存：用户按了就要一次真实请求，而不是原地不动
            onSearch = { doSearch(forceRefresh = true) },
            onBack = onBack,
            // 徽标只在**搜过一次之后**才跟着关键词出现：没搜过的选项只是草稿，不该先占位置
            badges = if (searched) {
                optionBadges(type, sortKey, selectedLanguage, advancedValues)
            } else {
                emptyList()
            },
            optionsActive = sortKey.isNotBlank() || selectedLanguage != null ||
                advancedValues.any { it.value.isNotBlank() },
            onOpenOptions = { drawerOpen = true },
        )

        // 结果
        if (loading) {
            SearchSkeleton()
        } else if (searchError != null && shownCount() == 0) {
            // 只有「一条结果都没有」时才整屏报错；已有结果时（例如返回页面后重搜失败）
            // 保持结果在屏幕上，错误留给页脚/首屏外的那条提示
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(searchError!!, color = Primer.Red500)
            }
        } else if (!searched) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.hint_type_keyword), color = Primer.TextTertiary)
            }
        } else if (type == SearchType.CODE) {
            if (codeResults.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.state_no_code_results), color = Primer.TextTertiary)
                }
            } else {
                Column {
                    ResultCountBar(type, codeResults.size, total)
                    BranchbaseLazyColumn {
                        items(codeResults) { code -> CodeResultCard(code) { openTarget(code.target) } }
                        pagingFooter(codeResults.size)
                    }
                }
            }
        } else if (type == SearchType.PULLS) {
            if (pullResults.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.state_no_pull_results), color = Primer.TextTertiary)
                }
            } else {
                Column {
                    ResultCountBar(type, pullResults.size, total)
                    BranchbaseLazyColumn {
                        items(pullResults) { pull -> PullCard(pull) { openTarget(pull.target) } }
                        pagingFooter(pullResults.size)
                    }
                }
            }
        } else if (type == SearchType.COMMITS) {
            if (commitResults.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.state_no_commit_results), color = Primer.TextTertiary)
                }
            } else {
                Column {
                    ResultCountBar(type, commitResults.size, total)
                    BranchbaseLazyColumn {
                        items(commitResults) { commit -> CommitCard(commit) { openTarget(commit.target) } }
                        pagingFooter(commitResults.size)
                    }
                }
            }
        } else if (type == SearchType.TOPICS) {
            if (topicResults.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.state_no_topic_results), color = Primer.TextTertiary)
                }
            } else {
                Column {
                    ResultCountBar(type, topicResults.size, total)
                    BranchbaseLazyColumn {
                        item { TopicCard(topicResults) { openTarget(it.target) } }
                        pagingFooter(topicResults.size)
                    }
                }
            }
        } else if (results.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.state_no_results), color = Primer.TextTertiary)
            }
        } else {
            Column {
                ResultCountBar(type, results.size, total)
                BranchbaseLazyColumn {
                    items(results) { item -> SearchItemCard(item, type) { openTarget(item.target) } }
                    pagingFooter(results.size)
                }
            }
        }
    }

    if (drawerOpen) {
        SearchOptionsSheet(
            type = type,
            onTypeChange = { type = it; persistOptions() },
            sortKey = sortKey,
            onSortChange = { sortKey = it; persistOptions() },
            language = selectedLanguage,
            onLanguageChange = { selectedLanguage = it; persistOptions() },
            advanced = advancedValues,
            onAdvancedChange = { name, value ->
                // 空值 = 这条高级筛选没用上，直接删键；留着空串会让徽标计数虚高
                advancedValues = if (value.isBlank()) advancedValues - name else advancedValues + (name to value)
                persistOptions()
            },
            onClearAdvanced = { advancedValues = emptyMap(); persistOptions() },
            onDismiss = {
                drawerOpen = false
                persistOptions()
                // 矩阵变了就按新条件重搜（缓存命中时是瞬时的）；没搜过就等用户自己按搜索
                if (searched && query.isNotBlank()) doSearch()
            },
        )
    }
}
