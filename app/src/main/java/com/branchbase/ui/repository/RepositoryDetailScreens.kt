package com.branchbase.ui.repository

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.branchbase.R
import com.branchbase.cache.PageCache
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.RustBridge
import com.branchbase.core.engineErrorOrRaw
import com.branchbase.ui.decision.PrMergeScreen
import com.branchbase.ui.icons.BranchbaseIcons
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.resolve
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.iconTap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * PR / 提交 详情页（列表 → 详情贯通）。
 *
 * Issue 详情已独立到 `IssueDetailScreen.kt`（时间线、反应、输入器等体量较大），
 * 本文件保留 PR 与提交详情，以及两个页面共用的页头 / 居中态 / diff 渲染。
 *
 * 结构：
 * PR：标题 + 状态 + 分支合并信息 + **合并入口（合并子页 `PrMergeScreen`）** + 描述 + 文件变更（+/- 统计）。
 */

@Composable
fun PullDetailScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    number: Long,
    onBack: () -> Unit,
    /**
     * 「拉到本地解决」（阶段 5 的第二条入口）：把 PR 的 head 分支合到本地仓库的当前分支上。
     *
     * 本页只给出口 —— 真正打开合并决策页（并预选这个分支）的是仓库页：
     * 合并是「有后果的动作」，落点是决策页，不是这里一键执行（`git-mode-design.md` §6.1）。
     */
    onResolveLocally: (headRef: String) -> Unit = {},
) {
    val (host, token, login) = sessionInfo(sessionJson)
    val context = LocalContext.current
    var detail by remember { mutableStateOf<PullDetail?>(null) }
    var files by remember { mutableStateOf<List<PullFile>>(emptyList()) }
    var bodyHtml by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    // 对话评论 + 评审：改造前 PR 详情只有描述与文件名（`CommentCard` 是死代码）
    var comments by remember { mutableStateOf<List<CommentItem>>(emptyList()) }
    var reviews by remember { mutableStateOf<List<PullReview>>(emptyList()) }
    // 文件变更 / 评论都受 30 条硬顶，各带一份分页状态（失败只进页脚，不清空已有内容）
    val scope = rememberCoroutineScope()
    var filesPage by remember { mutableStateOf(1) }
    var filesHasMore by remember { mutableStateOf(false) }
    var filesLoadingMore by remember { mutableStateOf(false) }
    var filesPagingError by remember { mutableStateOf<String?>(null) }
    var commentsPage by remember { mutableStateOf(1) }
    var commentsHasMore by remember { mutableStateOf(false) }
    var commentsLoadingMore by remember { mutableStateOf(false) }
    var commentsPagingError by remember { mutableStateOf<String?>(null) }
    // 合并子页（`PrMergeScreen`）的打开态：它是**本页内部**的一层，不新增仓库页路由
    var mergeOpen by remember { mutableStateOf(false) }
    // 合并结果反馈：合并页通过 `onMerged` 交回来的原话（成功信息，可能带「分支删除失败」后缀）
    var mergeFeedback by remember { mutableStateOf<String?>(null) }
    // 半成功标记与文案同源：都来自合并页交回来的那次结果
    var mergePartial by remember { mutableStateOf(false) }
    // 主动刷新计数：合并成功后 +1。键进下面那个 LaunchedEffect ⇒ 详情重新回源
    // （force = true，跳过直出并忽略缓存新鲜度，否则刚合并完还会把旧的 open 详情再渲染一遍）
    var refreshTick by remember { mutableStateOf(0) }

    /**
     * 本地有没有这个仓库的副本（`.git` 在不在）—— 「拉到本地解决」入口的判据之一。
     *
     * 读文件放在 IO 上（组合期读文件是主线程的一次 stat，与本仓库的既有口径一致），
     * 且**只读这一次**：入口的可见性与那句提示用的是同一个事实，
     * 两处各 `exists()` 一遍的话，两行代码还会漂。
     */
    val localRepoExists by produceState(initialValue = false, owner, repo) {
        value = withContext(Dispatchers.IO) { File(localRepoDir(context, owner, repo), ".git").exists() }
    }

    /**
     * 合并子页打开时，系统返回键**先关子页**。
     *
     * 与文件页的决策页同一约定（`RepositoryFileViewer` 的 `PageBackHandler`）：页面自己消费
     * 「自己的下一层」，否则系统返回键会跳过合并页、直接把整个 PR 详情页关掉，
     * 与合并页左上角的返回箭头走成两条路。
     *
     * 本页在 `PageSwitcher` 的 content 里 ⇒ 这里的 handler 注册在其兜底之后、优先级更高；
     * `enabled = mergeOpen` 为 false 时不抢事件，交回仓库页的 `leavePage()` 关详情页。
     */
    PageBackHandler(mergeOpen) { mergeOpen = false }

    /**
     * 应用一份 PR 详情 JSON：解析 + 正文 markdown 渲染（与改造前的渲染路径完全一致）。
     * 解析不出详情时返回 false —— 此时这一份不能算「直出成功」。
     */
    suspend fun applyDetail(json: String): Boolean {
        val d = runCatching { parsePullDetail(json) }.getOrNull() ?: return false
        detail = d
        if (d.body.isNotBlank()) bodyHtml = markdownToHtml(host, token, d.body)
        return true
    }

    LaunchedEffect(owner, repo, number, refreshTick) {
        // refreshTick > 0 = 合并成功后的主动回源：跳过直出、忽略新鲜度（见页首那段注释）
        val force = refreshTick > 0
        // 只有「手上还没有详情」才打加载态：合并后的刷新保留当前内容，不把详情闪成骨架
        if (detail == null) loading = true
        // 平时 force = false（PageCache 默认值，命中未过期缓存即零网络）；
        // 只有合并成功后的那次刷新把它置为 true —— 那一次必须真的回源。
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        val detailKey = PageCache.pullKey(owner, repo, number)
        val filesKey = PageCache.pullFilesKey(owner, repo, number)
        val commentsKey = PageCache.pullCommentsKey(owner, repo, number)
        val reviewsKey = PageCache.pullReviewsKey(owner, repo, number)
        // 失败态由 `detail == null` 表达（原「加载失败」文案不变），故不需要额外的 error 状态
        var appliedJson: String? = null

        // ① 先直出缓存（含过期数据）
        PageCache.cachedFirst(manager, detailKey, PageCache.TYPE_DETAIL, force)?.let { cached ->
            if (applyDetail(cached)) {
                appliedJson = cached
                loading = false
            }
        }
        // 文件变更一并直出（空列表与「请求失败」的渲染结果相同，无需区分）
        PageCache.cachedFirst(manager, filesKey, PageCache.TYPE_DETAIL, force)?.let { cached ->
            runCatching { parsePullFiles(cached) }.getOrNull()?.let { f ->
                files = f
                filesPage = 1
                filesHasMore = pageMayHaveNext(pageItemCount(cached))
            }
        }
        // 评论 / 评审同样先直出：返回上一层再进来不该重新等网络
        PageCache.cachedFirst(manager, commentsKey, PageCache.TYPE_DETAIL, force)?.let { cached ->
            runCatching { parseComments(cached, detail?.author.orEmpty()) }.getOrNull()?.let { c ->
                if (c.isNotEmpty()) {
                    comments = c
                    commentsPage = 1
                    commentsHasMore = pageMayHaveNext(pageItemCount(cached))
                }
            }
        }
        PageCache.cachedFirst(manager, reviewsKey, PageCache.TYPE_DETAIL, force)?.let { cached ->
            runCatching { parsePullReviews(cached) }.getOrNull()?.let { r -> reviews = r }
        }

        // ② 回源并写回：详情 / 文件变更 / 评论 / 评审并行（原来是详情成功后再串行拉文件）
        coroutineScope {
            val detailJob = async {
                PageCache.refresh(manager, detailKey, PageCache.TYPE_DETAIL, force) {
                    RustBridge.getJson(host, token, "/repos/$owner/$repo/pulls/$number")
                }
            }
            val filesJob = async {
                PageCache.refresh(manager, filesKey, PageCache.TYPE_DETAIL, force) {
                    RustBridge.getJson(host, token, "/repos/$owner/$repo/pulls/$number/files")
                }
            }
            val commentsJob = async {
                PageCache.refresh(manager, commentsKey, PageCache.TYPE_DETAIL, force) {
                    RustBridge.getJson(host, token, "/repos/$owner/$repo/issues/$number/comments")
                }
            }
            val reviewsJob = async {
                PageCache.refresh(manager, reviewsKey, PageCache.TYPE_DETAIL, force) {
                    RustBridge.getJson(host, token, "/repos/$owner/$repo/pulls/$number/reviews")
                }
            }
            // 回源失败（null）时什么都不做：本次直出过就静默保留旧内容；没直出则 detail 仍为 null → 加载失败
            val detailJson = detailJob.await()
            if (detailJson != null && detailJson != appliedJson) applyDetail(detailJson)
            filesJob.await()?.let { json ->
                runCatching { parsePullFiles(json) }.getOrNull()?.let { f ->
                    files = f
                    filesPage = 1
                    filesPagingError = null
                    filesHasMore = pageMayHaveNext(pageItemCount(json))
                }
            }
            commentsJob.await()?.let { json ->
                runCatching { parseComments(json, detail?.author.orEmpty()) }.getOrNull()?.let { c ->
                    comments = c
                    commentsPage = 1
                    commentsPagingError = null
                    commentsHasMore = pageMayHaveNext(pageItemCount(json))
                }
            }
            reviewsJob.await()?.let { json ->
                runCatching { parsePullReviews(json) }.getOrNull()?.let { r -> reviews = r }
            }
        }
        loading = false
    }

    fun loadMoreFiles() {
        if (filesLoadingMore || !filesHasMore) return
        val next = filesPage + 1
        filesLoadingMore = true
        filesPagingError = null
        scope.launch {
            val json = RustBridge.getJson(
                host, token,
                pagedPath("/repos/$owner/$repo/pulls/$number/files", next),
            )
            filesLoadingMore = false
            if (json == null || json.startsWith("ERROR:")) {
                filesPagingError = if (json == null) context.getString(R.string.error_load_failed)
                else context.engineErrorOrRaw(json.removePrefix("ERROR:"))
                return@launch
            }
            files = appendUnique(files, parsePullFiles(json)) { it.filename }
            filesPage = next
            filesHasMore = pageMayHaveNext(pageItemCount(json))
        }
    }

    fun loadMoreComments() {
        if (commentsLoadingMore || !commentsHasMore) return
        val next = commentsPage + 1
        commentsLoadingMore = true
        commentsPagingError = null
        scope.launch {
            val json = RustBridge.getJson(
                host, token,
                pagedPath("/repos/$owner/$repo/issues/$number/comments", next),
            )
            commentsLoadingMore = false
            if (json == null || json.startsWith("ERROR:")) {
                commentsPagingError = if (json == null) context.getString(R.string.error_load_failed)
                else context.engineErrorOrRaw(json.removePrefix("ERROR:"))
                return@launch
            }
            comments = appendUnique(comments, parseComments(json, detail?.author.orEmpty())) { it.id }
            commentsPage = next
            commentsHasMore = pageMayHaveNext(pageItemCount(json))
        }
    }

    Box(Modifier.fillMaxSize().background(Primer.BackgroundPrimary)) {
        Column(
            Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
        ) {
            DetailHeader("#$number", onBack)
            // 合并结果反馈压在页头下（LazyColumn 之外）：滚到文件变更末尾也还看得见
            mergeFeedback?.let { MergeResultBanner(it, mergePartial) }
            val d = detail
            when {
                loading -> CenterLoading()
                d == null -> CenterText(stringResource(R.string.error_load_failed))
                else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) {
                    item { PullHead(d) }
                    // 合并入口：仅 open 且未合并的 PR 露出；不可自动合并时置灰 + 给一句原因
                    val entry = pullMergeEntry(d.state, d.merged, d.mergeable, d.headRef, d.baseRef)
                    if (entry != PullMergeEntry.Hidden) {
                        item {
                            MergeEntry(
                                enabled = entry == PullMergeEntry.Enabled,
                                hint = pullMergeHintRes(d.mergeable, d.headRef, d.baseRef)
                                    ?.let { stringResource(it) },
                                onMerge = {
                                    // 锚点：`PR合并` —— 记下入口当时看到的状态，便于解释「为什么这次置灰/能点」
                                    Logger.local(
                                        "打开合并页：$owner/$repo #${d.number} state=${d.state} merged=${d.merged} " +
                                            "mergeable=${d.mergeable} head=${d.headRef}",
                                        "PR合并",
                                    )
                                    mergeOpen = true
                                },
                            )
                        }
                    }
                    // 第二条路：GitHub 判冲突时，把 PR 的 head 拉进本地副本里解决（阶段 5 的入口 ②）。
                    // 它**不是**「合并此 PR」的替代品，而是「这条 PR 现在合不了」时唯一能往前走的路
                    val localEntry = pullLocalResolveEntry(
                        mergeable = d.mergeable,
                        localRepoExists = localRepoExists,
                        headRepoFullName = d.headRepoFullName,
                        headRef = d.headRef,
                        ownerRepo = "$owner/$repo",
                    )
                    if (localEntry != PullLocalResolveEntry.Hidden) {
                        item {
                            LocalResolveEntry(
                                enabled = localEntry == PullLocalResolveEntry.Enabled,
                                hint = pullLocalResolveHintRes(
                                    mergeable = d.mergeable,
                                    localRepoExists = localRepoExists,
                                    headRepoFullName = d.headRepoFullName,
                                    headRef = d.headRef,
                                    ownerRepo = "$owner/$repo",
                                )?.let { stringResource(it) },
                                onOpen = {
                                    // 锚点：`PR合并` —— 与上面那条同一个锚点：两条路都是「从 PR 详情去处理这次合并」
                                    Logger.local(
                                        "拉到本地解决：$owner/$repo #${d.number} head=${d.headRef} " +
                                            "headRepo=${d.headRepoFullName.ifBlank { "（响应未带）" }}",
                                        "PR合并",
                                    )
                                    onResolveLocally(d.headRef)
                                },
                            )
                        }
                    }
                    // 分支传空串 = 用 HEAD 兜底（这里拿不到默认分支；写死 "main" 在 master 仓库上会 404）
                    if (bodyHtml != null) item { ReadmeWebView(bodyHtml!!, host, owner, repo, "", login, token, onLinkClick = {}) }
                    else if (d.body.isNotBlank()) item { CommentBody(d.body, d.author, d.createdAt) }
                    // ── 文件变更：每条可展开看 diff（`patch` 改造前被解析层丢掉了） ──
                    item {
                        Text(
                            stringResource(R.string.label_files_changed_count, files.size),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Primer.TextPrimary,
                            modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 6.dp),
                        )
                    }
                    items(files, key = { it.filename }) { f -> PullFileBlock(f) }
                    item(key = "files-paging") {
                        ListPagingFooter(
                            shown = files.size,
                            hasMore = filesHasMore,
                            loadingMore = filesLoadingMore,
                            error = filesPagingError,
                            onLoadMore = { loadMoreFiles() },
                        )
                    }

                    // ── 评审（APPROVED / CHANGES_REQUESTED …）：合并前最该看的结论 ──
                    item {
                        Text(
                            stringResource(R.string.label_pull_reviews, reviews.size),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Primer.TextPrimary,
                            modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 2.dp),
                        )
                    }
                    items(reviews, key = { "review:${it.id}" }) { r -> ReviewCard(r) }

                    // ── 对话评论 ──
                    item {
                        Text(
                            stringResource(R.string.label_pull_comments, comments.size),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Primer.TextPrimary,
                            modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 2.dp),
                        )
                    }
                    if (reviews.isEmpty() && comments.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.state_no_pull_comments),
                                fontSize = 12.5.sp,
                                color = Primer.TextTertiary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                    items(comments, key = { "comment:${it.id}" }) { c -> CommentCard(c) }
                    item(key = "comments-paging") {
                        ListPagingFooter(
                            shown = comments.size,
                            hasMore = commentsHasMore,
                            loadingMore = commentsLoadingMore,
                            error = commentsPagingError,
                            onLoadMore = { loadMoreComments() },
                        )
                    }
                }
            }
        }

        /**
         * 合并子页：盖在详情之上的全屏层。
         *
         * 放在这个 Box 里（而不是上面那个 Column 内部）：`PrMergeScreen` 用的 `DecisionScreenShell`
         * 自带 `statusBarsPadding + navigationBarsPadding`，套进已经取过内边距的 Column 会多出一份内边距。
         *
         * 参数一律用详情里的真实值；`onMerged` 回来后关子页 + 刷新详情 + 显示反馈。
         */
        if (mergeOpen) {
            detail?.let { d ->
                PrMergeScreen(
                    sessionJson = sessionJson,
                    owner = owner,
                    repo = repo,
                    // 合并页的编号是 Int（详情里是 Long）：PR 编号来自详情本身
                    prNumber = d.number.toInt(),
                    prTitle = d.title,
                    headBranch = d.headRef,
                    baseBranch = d.baseRef,
                    // 跨复刻判定：head 在复刻仓时「合并后删分支」不能落到基础仓
                    headRepoFullName = d.headRepoFullName,
                    onBack = { mergeOpen = false },
                    onMerged = { message, partial ->
                        // 合并页负责合并本身（策略 + 按记忆删分支）；这里只做「关子页 + 把详情拉回最新」
                        Logger.local("合并页返回：#${d.number} · ${message ?: "（无附加说明）"} → 强制回源刷新", "PR合并")
                        mergeOpen = false
                        mergeFeedback = message ?: context.getString(R.string.state_merged_pr_number, d.number)
                        mergePartial = partial
                        refreshTick++
                    },
                )
            }
        }
    }
}

// ── 组件 ──

/**
 * 详情页的合并入口。
 *
 * 置灰（`enabled = false`）时按钮**不消失**，下方给一句原因 —— 「点不了」必须让用户看见为什么。
 * 可点但 `mergeable == null`（GitHub 还在算）时 `hint` 是提醒而不是拒绝。
 */
@Composable
private fun MergeEntry(enabled: Boolean, hint: String?, onMerge: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Button(
            onClick = onMerge,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Primer.Green500,
                disabledContainerColor = Primer.Gray150,
                disabledContentColor = Primer.TextTertiary,
            ),
        ) {
            Text(stringResource(R.string.action_merge_this_pr), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(hint, fontSize = 11.5.sp, color = Primer.TextTertiary, lineHeight = 16.sp)
        }
    }
}

/**
 * 「拉到本地解决」入口（阶段 5 的入口 ②）。
 *
 * 与 [MergeEntry] 并列的第二条路：GitHub 判 `mergeable = false`（冲突）时，把 PR 的 head 分支
 * 合进本地副本、在本地逐文件解决。**视觉上刻意与「合并此 PR」分开**（描边按钮 + 一句说明），
 * 因为两者解决的不是同一件事：上面那条是「在 GitHub 上合掉这个 PR」，这条是「先把它拉下来
 * 把冲突解掉」—— 混成一个按钮，用户会以为点了就会合并。
 *
 * 不可用（本地没有副本 / head 在复刻仓库里）时**不消失**，下方给一句原因：
 * 「点不了」必须让用户看见为什么。
 */
@Composable
private fun LocalResolveEntry(enabled: Boolean, hint: String?, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        OutlinedButton(
            onClick = onOpen,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, if (enabled) Primer.Blue500 else Primer.Gray150),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = if (enabled) Primer.Blue500 else Primer.TextTertiary,
                disabledContentColor = Primer.TextTertiary,
            ),
        ) {
            Text(stringResource(R.string.action_resolve_locally), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(hint, fontSize = 11.5.sp, color = Primer.TextTertiary, lineHeight = 16.sp)
        }
    }
}

/**
 * 合并结果反馈：合并页 `onMerged` 交回来的原话，一个字不改地显示（不吞消息）。
 *
 * [partial]（合并成功但删分支失败）**由合并页给出**，不在这里解析文案 ——
 * 文案抽成资源后 `contains("失败")` 在英文界面下永不成立，半成功会被渲染成纯成功。
 */
@Composable
private fun MergeResultBanner(message: String, partial: Boolean) {    Text(
        message,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        color = if (partial) Primer.WarningText else Primer.SuccessText,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (partial) Primer.WarningSurface else Primer.SuccessSurface)
            .padding(12.dp),
    )
}

@Composable
private fun DetailHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(BranchbaseIcons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), tint = Primer.IconPrimary, modifier = Modifier.size(24.dp).iconTap { onBack() })
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
    }
}

@Composable
private fun PullHead(d: PullDetail) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(d.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary, lineHeight = 22.sp)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(stateColor(d.state)))
            Spacer(Modifier.width(6.dp))
            Text(d.state, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = stateColor(d.state))
        }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.label_merge_intent, d.author, d.headRef, d.baseRef), fontSize = 12.sp, color = Primer.TextTertiary)
    }
}

@Composable
private fun CommentBody(body: String, author: String, createdAt: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(6.dp)).background(Primer.Gray150).padding(12.dp),
    ) {
        Text(body, fontSize = 13.sp, color = Primer.TextPrimary, lineHeight = 20.sp)
        Spacer(Modifier.height(6.dp))
        Text("$author · ${shortTime(createdAt).resolve()}", fontSize = 11.5.sp, color = Primer.TextTertiary)
    }
}

@Composable
private fun CommentCard(c: CommentItem) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(Primer.Blue500), contentAlignment = Alignment.Center) {
            if (c.avatarUrl != null) AsyncImage(model = c.avatarUrl, contentDescription = c.author, modifier = Modifier.size(28.dp).clip(CircleShape))
            else Text(c.author.take(1).uppercase(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(Primer.Gray100).padding(10.dp),
        ) {
            Text(c.author, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
            Spacer(Modifier.height(3.dp))
            Text(c.body, fontSize = 13.sp, color = Primer.TextPrimary, lineHeight = 19.sp)
            Spacer(Modifier.height(4.dp))
            Text(shortTime(c.createdAt).resolve(), fontSize = 11.sp, color = Primer.TextTertiary)
        }
    }
}

/**
 * 文件变更的一行：文件名 + 增删行数，点开看 diff。
 *
 * 默认收起：一个 PR 可能有几十个文件，全部展开会把页面变成一条几万行的长列表
 * （和提交详情不同 —— 那里一次只看一个提交、且没有分页入口）。
 * diff 复用 `parseUnifiedDiff` + `DiffLineRow`，与分支对比 / 本地 diff 同一套渲染。
 */
@Composable
private fun PullFileBlock(f: PullFile) {
    var expanded by remember(f.filename) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(f.filename, fontSize = 13.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1)
            if (f.additions > 0) Text("+${f.additions}", fontSize = 12.sp, color = Primer.SuccessText, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            if (f.deletions > 0) Text("-${f.deletions}", fontSize = 12.sp, color = Primer.Red500, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Icon(
                if (expanded) BranchbaseIcons.Filled.KeyboardArrowUp else BranchbaseIcons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.action_expand_file_diff),
                tint = Primer.TextTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
        if (expanded) {
            if (f.patch.isBlank()) {
                Text(
                    stringResource(R.string.note_pull_patch_unavailable),
                    fontSize = 11.5.sp,
                    color = Primer.TextTertiary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                val lines = remember(f.patch) { parseUnifiedDiff(f.patch) }
                Column(Modifier.fillMaxWidth()) {
                    lines.forEach { line -> DiffLineRow(line) }
                }
            }
        }
    }
}

/** 一条评审：作者 + 结论徽章 + 正文（APPROVED 也可能没有正文，不能因此隐藏结论）。 */
@Composable
private fun ReviewCard(r: PullReview) {
    val (label, color) = when (r.state.uppercase()) {
        "APPROVED" -> stringResource(R.string.state_review_approved) to Primer.Green500
        "CHANGES_REQUESTED" -> stringResource(R.string.state_review_changes_requested) to Primer.Red500
        "DISMISSED" -> stringResource(R.string.state_review_dismissed) to Primer.TextTertiary
        "PENDING" -> stringResource(R.string.state_review_pending) to Primer.TextTertiary
        else -> stringResource(R.string.state_review_commented) to Primer.Blue500
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(Primer.Gray150), contentAlignment = Alignment.Center) {
            if (r.avatarUrl != null) AsyncImage(model = r.avatarUrl, contentDescription = r.author, modifier = Modifier.size(28.dp).clip(CircleShape))
            else Text(r.author.take(1).uppercase(), color = Primer.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(Primer.Gray100).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.author, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
                Spacer(Modifier.width(8.dp))
                Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
            }
            if (r.body.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(r.body, fontSize = 13.sp, color = Primer.TextPrimary, lineHeight = 19.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(shortTime(r.submittedAt).resolve(), fontSize = 11.sp, color = Primer.TextTertiary)
        }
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

@Composable
fun CommitDetailScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    sha: String,
    onBack: () -> Unit,
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    var detail by remember { mutableStateOf<CommitDetail?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(owner, repo, sha) {
        loading = true
        // 本页无手动刷新/重试入口，force 恒为 false（PageCache 默认值）
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        val key = PageCache.commitKey(owner, repo, sha)

        // ① 先直出缓存（含过期数据）：从提交列表返回再进来立即有内容
        PageCache.cachedFirst(manager, key, PageCache.TYPE_DETAIL)?.let { cached ->
            runCatching { parseCommitDetail(cached) }.getOrNull()?.let { d ->
                detail = d
                loading = false
            }
        }

        // ② 回源并写回（命中未过期缓存时 refresh 直接返回，不再联网）；
        // 失败（null）时不动 detail：直出过就静默保留，没直出则仍为 null → 加载失败
        PageCache.refresh(manager, key, PageCache.TYPE_DETAIL) {
            RustBridge.getJson(host, token, "/repos/$owner/$repo/commits/$sha")
        }?.let { json ->
            runCatching { parseCommitDetail(json) }.getOrNull()?.let { d -> detail = d }
        }
        loading = false
    }

    Column(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        DetailHeader(sha, onBack)
        when {
            loading -> CenterLoading()
            detail == null -> CenterText(stringResource(R.string.error_load_failed))
            else -> BranchbaseLazyColumn(Modifier.fillMaxSize()) {
                item { CommitHead(detail!!) }
                items(detail!!.files) { f -> CommitFileBlock(f) }
            }
        }
    }
}

@Composable
private fun CommitHead(d: CommitDetail) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(d.message, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary, lineHeight = 22.sp)
        Spacer(Modifier.height(6.dp))
        Text("${d.author} · ${d.sha} · ${shortTime(d.date).resolve()}", fontSize = 12.sp, color = Primer.TextTertiary)
    }
}

@Composable
private fun CommitFileBlock(f: CommitFile) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().background(Primer.Gray150).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(f.filename, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1)
            if (f.additions > 0) Text("+${f.additions}", fontSize = 12.sp, color = Primer.SuccessText, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            if (f.deletions > 0) Text("-${f.deletions}", fontSize = 12.sp, color = Primer.Red500, fontWeight = FontWeight.SemiBold)
        }
        if (f.patch.isNotBlank()) DiffLines(f.patch)
    }
}

@Composable
private fun DiffLines(patch: String) {
    Column(Modifier.fillMaxWidth()) {
        patch.lines().forEach { line ->
            val isAdd = line.startsWith("+") && !line.startsWith("+++")
            val isDel = line.startsWith("-") && !line.startsWith("---")
            val isHunk = line.startsWith("@@")
            val color = when {
                isAdd -> Primer.SuccessText
                isDel -> Primer.Red500
                isHunk -> Primer.AccentText
                line.startsWith("+++") || line.startsWith("---") -> Primer.TextSecondary
                else -> Primer.TextPrimary
            }
            val bg = when {
                isAdd -> Primer.SuccessSurface
                isDel -> Primer.DangerSurface
                else -> Color.Transparent
            }
            Text(
                line.ifEmpty { " " },
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = color,
                modifier = Modifier.fillMaxWidth().background(bg).padding(horizontal = 4.dp),
            )
        }
    }
}