package com.branchbase.ui.repository

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.cache.PreloadStore
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.cache.defaultBranchOf
import com.branchbase.core.RustBridge
import com.branchbase.core.optNonNullString
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.navigation.barAwareBottomPadding
import com.branchbase.translate.rail.PAGE_README
import com.branchbase.ui.theme.Avatar
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import androidx.compose.foundation.layout.PaddingValues

/**
 * 项目页（仓库首页）。
 *
 * 结构：
 * 仓库头（owner/名/描述）→ 星标/复刻/关注 → README → 许可证 → 贡献者 → 语言比例条。
 * 数据源：getRepoInfo / readmeHtml+parseHtml / getRepoLanguages / getRepoContributors。
 *
 * ## 仓库信息为什么由外部传入
 *
 * 这一页与 [RepositoryScreen] 都要 `GET /repos/{o}/{r}`（前者画头部与三个计数，
 * 后者取默认分支与 `permissions.push`）。原先两处各发一次，首次进入必然重复 ——
 * 两个同内容的请求互相竞争，按钮上的计数就卡在这轮往返上。现在统一由
 * [RepositoryScreen] 取一次，这里只消费 [sharedInfo]。
 *
 * @param relation 当前用户与仓库的关系（星标双向态 / 关注档位 / 复刻能力的判定输入）
 * @param starCount 星标数的显示值（已经算进乐观更新的增量）
 * @param forkDecision 复刻按钮的形态（见 [RepoRelationRules.forkDecision]）
 */
@Composable
fun RepositoryOverviewContent(
    sessionJson: String,
    owner: String,
    repo: String,
    branch: String? = null,
    refreshTick: Int = 0,
    sharedInfo: RepoInfo? = null,
    relation: RepoViewerRelation? = null,
    starCount: Long? = null,
    forkDecision: ForkDecision = ForkDecision(ForkMode.DIALOG),
    starBusy: Boolean = false,
    onLinkClick: (Destination) -> Unit,
    onStarClick: () -> Unit = {},
    onStarLongClick: () -> Unit = {},
    onWatchClick: () -> Unit = {},
    onWatchLongClick: () -> Unit = {},
    onForkClick: () -> Unit = {},
    /** 贡献者卡的「查看全部」：卡里只放前 5 位，完整列表在独立全屏页。 */
    onOpenContributors: () -> Unit = {},
    /** 文件列表入口行：打开独立的文件列表页（680 起；此前是底栏的一格）。 */
    onOpenFiles: () -> Unit = {},
    /** 顶栏让出的顶部留白（仓库页宿主是 `PageHeaderScaffold` 时给）：首条落在顶栏下面，滚起来从卡片底下穿过去。 */
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val session = remember(sessionJson) { runCatching { JSONObject(sessionJson) }.getOrNull() }
    val host = session?.optNonNullString("host", "github.com") ?: "github.com"
    val token = session?.optJSONObject("token")?.optNonNullString("access_token").orEmpty()
    val login = session?.optJSONObject("user")?.optNonNullString("login").orEmpty()
    val context = LocalContext.current

    // 首帧快照：这个仓库上一轮已经渲染过就**当帧**把内容摆上（见 [RepoOverviewMemory]）。
    // 下面每一个初始值都从它来 —— 数据本来就全在 L1 里命中，缺的只是「首帧有没有内容」。
    val snapshot = remember(owner, repo) { repoOverviewMemory.get(owner, repo) }
    var repoInfo by remember { mutableStateOf<RepoInfo?>(sharedInfo ?: snapshot?.info) }
    var readmeHtml by remember { mutableStateOf(snapshot?.readmeHtml) }
    var effectiveBranch by remember { mutableStateOf("main") }
    var languages by remember { mutableStateOf(snapshot?.languages ?: emptyList()) }
    var contributors by remember { mutableStateOf(snapshot?.contributors ?: emptyList()) }
    var loading by remember { mutableStateOf(sharedInfo == null && snapshot == null) }
    var error by remember { mutableStateOf<String?>(null) }
    // 分区加载态：缓存直出后仍可能有一两块在回源，避免显示成「暂无…」；
    // 快照里已经有内容的那几块**直接不置加载态** —— 这是「重进不闪」的另一半
    var infoLoading by remember { mutableStateOf(sharedInfo == null && snapshot?.info == null) }
    var readmeLoading by remember { mutableStateOf(snapshot?.readmeHtml == null) }
    var langLoading by remember { mutableStateOf(snapshot?.languages.isNullOrEmpty()) }
    var contribLoading by remember { mutableStateOf(snapshot?.contributors.isNullOrEmpty()) }

    /**
     * 自述文件的 WebView 持有者：**作用域在这一页，不在 LazyColumn 的 item 里**。
     *
     * 自述文件是列表里一项 4~6 万 dp 高的 item，滚到页面底部就会被 LazyColumn 回收；
     * item 一没，`remember` 出来的 WebView 与测量高度就一起没了 —— 往回滚时重新组合，
     * 用户看到的是「自述文件重新加载，然后跳回整篇描述的最顶部」（2026-09-22 真机反馈）。
     * 放到页面级之后，回收只是把它摘下来，挂回去还是同一个 WebView、同一份文档、同一个高度。
     * 机制见 [ReadmeViewHolder]。
     */
    // 初始高度来自快照：没有它，这一项挂回去时是 1dp，要等 JS 量完才撑开 —— 那就是「跳」
    val readmeHolder = remember {
        ReadmeViewHolder(initialHeight = snapshot?.readmeHeight ?: 1.dp) { h ->
            repoOverviewMemory.putReadmeHeight(owner, repo, h)
        }
    }
    DisposableEffect(readmeHolder) {
        onDispose { readmeHolder.release() }
    }

    // 外部（RepositoryScreen）拿到仓库信息后补进来 —— 它同时解决了默认分支的判定
    LaunchedEffect(sharedInfo) {
        if (sharedInfo != null) {
            repoInfo = sharedInfo
            infoLoading = false
            if (branch == null && effectiveBranch == "main") effectiveBranch = sharedInfo.defaultBranch
            repoOverviewMemory.putInfo(owner, repo, sharedInfo)
        }
    }

    /**
     * 加载仓库页数据（**与分支无关的那一半**）。
     *
     * 三段式：
     * 1. **缓存直出**：先读（可过期的）整页缓存 —— 有就立刻渲染，不转圈；
     * 2. **并行回源**：语言 / 贡献者两个请求并发（仓库信息由外部提供，见上面的类注释）；
     * 3. **按块收敛**：每块数据到达即单独落地，先到的先显示。
     *
     * ## 键里为什么**不再**带 `branch` / `repoInfo?.defaultBranch`（2026-09-22 修）
     *
     * 1.0.62 为了让 README 在真实默认分支到手后重取一次，把 `repoInfo?.defaultBranch`
     * 塞进了这个 effect 的键。代价是**整段加载都跟着重跑**：进一次仓库页，外部 `sharedInfo`
     * 与缓存直出会先后把分支补上 ⇒ 这个 effect 一共跑 **3 遍**。每遍都会
     * (a) 把语言 / 贡献者重新打回加载态、(b) 用新的 `coroutineScope` 重启在途请求 ——
     * 上一遍的请求被取消，于是同一份数据要发 3 次、骨架要闪 3 次。
     * 真机日志（2026-09-22，v1.0.65）里的形状就是同一批
     * `直出 repo-info ×2 / @main / repo-lang / repo-contrib` 连着出现**三轮**。
     *
     * 现在 README 拆成独立的 [LaunchedEffect]（它才是真正依赖分支的那一块，见下），
     * 这个 effect 只跟 `(owner, repo, refreshTick)` 走。
     */
    LaunchedEffect(owner, repo, refreshTick) {
        val cacheManager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        val force = refreshTick > 0
        error = null
        // 「已经有数据就别再打回加载态」（手动刷新除外 —— 那时用户要的就是「重来一遍」的反馈）。
        // 上面那段注释里的「骨架闪 3 次」正是这里每跑一遍无条件置 true 造成的。
        if (force || repoInfo == null) infoLoading = true
        if (force || readmeHtml == null) readmeLoading = true
        if (force || languages.isEmpty()) langLoading = true
        if (force || contributors.isEmpty()) contribLoading = true
        // （上面这几行的初始值已由首帧快照给足：快照命中时它们本来就是 false）

        val staleInfo = if (force) null else cacheManager.getStale(PreloadStore.infoKey(owner, repo), PreloadStore.TYPE_INFO)
        /**
         * 默认分支的**可信来源**（按优先级）：用户显式选择 → 仓库信息（外部传入，或刚从缓存读出）。
         * 两者都没有 = 「还没拿到」，此时**绝不猜 `main` 去回源** —— 猜错会先取一份 `@main` 的
         * README，等真实分支（如 `master`）到了再取一遍，用户看到的是「仓库页闪现性重建」
         * （真机日志：`@main` 与 `@master` 相隔 1 秒各未命中一次）。
         */
        val knownBranch = branch ?: repoInfo?.defaultBranch ?: defaultBranchOf(staleInfo)

        // ── ① 缓存直出（含过期数据）：命中即先渲染 ──
        if (!force) {
            // 读缓存时可以用猜的分支拼键（猜错就是个 miss，没有任何副作用），
            // 但**回源**不许用（见上）
            val staleBranch = knownBranch ?: DEFAULT_BRANCH_GUESS
            val bundle = PreloadStore.readStaleBundle(cacheManager, owner, repo, staleBranch)
            if (bundle.usable) {
                // 外部传入的值更新（它来自同一个请求，但可能比缓存新）
                bundle.info?.let { parseRepoInfo(it) }?.let {
                    if (repoInfo == null) repoInfo = it
                    repoOverviewMemory.putInfo(owner, repo, it)
                }
                effectiveBranch = staleBranch
                bundle.readme?.let { readmeHtml = it; readmeLoading = false; repoOverviewMemory.putReadme(owner, repo, it) }
                bundle.languages?.let {
                    languages = parseLanguages(it)
                    langLoading = false
                    repoOverviewMemory.putLanguages(owner, repo, languages)
                }
                bundle.contributors?.let {
                    contributors = parseContributors(it)
                    contribLoading = false
                    repoOverviewMemory.putContributors(owner, repo, contributors)
                }
                loading = false
            }
        }

        // ── ② 并行回源 ──
        coroutineScope {
            val langJob = async {
                val key = PreloadStore.langKey(owner, repo)
                val cached = if (force) null else cacheManager.get(key, PreloadStore.TYPE_LANG)
                val json = cached ?: RustBridge.getRepoLanguages(host, token, owner, repo)
                    ?.takeIf { !it.startsWith("ERROR:") }
                    ?.also { cacheManager.put(key, PreloadStore.TYPE_LANG, it) }
                json?.let { parseLanguages(it) }
            }
            val contribJob = async {
                val key = PreloadStore.contribKey(owner, repo)
                val cached = if (force) null else cacheManager.get(key, PreloadStore.TYPE_CONTRIB)
                val json = cached ?: RustBridge.getRepoContributors(host, token, owner, repo)
                    ?.takeIf { !it.startsWith("ERROR:") }
                    ?.also { cacheManager.put(key, PreloadStore.TYPE_CONTRIB, it) }
                json?.let { parseContributors(it) }
            }

            // 实际分支：用户选择 ?: 仓库默认分支 ?: 上一次的值（**不用猜的兜底**）
            if (knownBranch != null) effectiveBranch = knownBranch
            infoLoading = repoInfo == null
            if (repoInfo == null && !loading) error = context.getString(R.string.error_repo_not_found_or_forbidden)

            langJob.await()?.let { languages = it; repoOverviewMemory.putLanguages(owner, repo, it) }
            langLoading = false
            contribJob.await()?.let { contributors = it; repoOverviewMemory.putContributors(owner, repo, it) }
            contribLoading = false
        }

        loading = false
    }

    /**
     * README：**唯一依赖默认分支的那一块**，所以单独一个 effect。
     *
     * 分支是异步到的（外部 `sharedInfo`，或上面那条 effect 的缓存直出），这个 effect 的键
     * 跟着它走：分支未知时**直接返回、什么都不做**（保持骨架，绝不拿猜的分支去取 ——
     * 那正是 1.0.62 修掉的「仓库页闪现性重建」）；分支到齐就取一次，缓存新鲜时一次网络都不发。
     *
     * 拆出来的意义：分支变化只重跑这一块。此前它连着语言 / 贡献者一起重启，
     * 那两块与分支毫无关系，却要跟着取消在途请求、重新打回加载态。
     */
    val readmeBranch = branch ?: repoInfo?.defaultBranch
    LaunchedEffect(owner, repo, readmeBranch, refreshTick) {
        val target = readmeBranch ?: return@LaunchedEffect
        val cacheManager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        val force = refreshTick > 0
        effectiveBranch = target
        val key = PreloadStore.readmeKey(owner, repo, target)
        val cached = if (force) null else cacheManager.get(key, PreloadStore.TYPE_README)
        val json = cached ?: RustBridge.readmeHtml(host, token, owner, repo, target)
            ?.takeIf { !it.startsWith("ERROR:") }
            ?.also { cacheManager.put(key, PreloadStore.TYPE_README, it) }
        // 取到了就换，取不到就保留缓存直出的那一份（别把已有内容清成「暂无自述文件」）
        if (json != null) {
            readmeHtml = json
            repoOverviewMemory.putReadme(owner, repo, json)
        }
        // 分支已知 ⇒ 这一块该有结论了（有内容 / 真的没有），骨架到此为止
        readmeLoading = false
    }

    val readmeSlot: (@Composable () -> Unit)? = if (readmeHtml == null) {
        null
    } else {
        {
            ReadmeWebView(
                html = readmeHtml!!,
                host = host,
                owner = owner,
                repo = repo,
                branch = effectiveBranch,
                login = login,
                token = token,
                onLinkClick = onLinkClick,
                // 页面级持有：滚到底再往回滚不重建、不跳回顶部（见 [ReadmeViewHolder]）
                holder = readmeHolder,
                pageKey = PAGE_README,
            )
        }
    }

    // 只读内容搬进 :feature-browse（versionCode 457 / B6a）：模块按「数据 + 可空写回调 + 插槽」渲染，
    // 这一页的取数（缓存直出 / 并行回源 / README 单独那条 effect / 首帧快照）全部留在这里。
    OverviewContent(
        view = OverviewView(
            info = repoInfo,
            stars = starCount ?: repoInfo?.stars,
            languages = languages,
            contributors = contributors,
            loading = loading,
            error = error,
            readmeLoading = readmeLoading,
            langLoading = langLoading,
            contribLoading = contribLoading,
            starred = relation?.starred == true,
            ignoring = relation?.subscription == WatchLevel.IGNORE,
            forkEnabled = forkDecision.mode != ForkMode.DISABLED,
            starBusy = starBusy,
        ),
        actions = OverviewActions(
            onStarClick = onStarClick,
            onStarLongClick = onStarLongClick,
            onWatchClick = onWatchClick,
            onWatchLongClick = onWatchLongClick,
            onForkClick = onForkClick,
        ),
        onOpenContributors = onOpenContributors,
        onOpenFiles = onOpenFiles,
        readme = readmeSlot,
        avatar = { url, name, size -> Avatar(url = url, login = name, size = size) },
        // 悬浮栏可见时列表尾部要让位（与拆之前的 BranchbaseLazyColumn 同一口径：原底部留白是 0）
        listBottomPadding = barAwareBottomPadding(0.dp, LocalFloatingBarReservedHeight.current),
        listTopPadding = contentPadding.calculateTopPadding(),
    )
}

/**
 * 「默认分支未知」时**只用于读缓存**的猜测值。
 *
 * 猜错就是一次 miss，没有任何副作用；但**绝不能用它去回源** ——
 * 那会先取一份 `@main` 的 README，等真实默认分支（如 `master`）到了再取一遍，
 * 用户看到的是「仓库页闪现性重建」（真机日志里两次未命中相隔 1 秒）。
 */
private const val DEFAULT_BRANCH_GUESS = "main"
