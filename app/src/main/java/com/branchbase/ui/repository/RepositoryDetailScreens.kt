package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.cache.PageCache
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.RustBridge
import com.branchbase.core.engineErrorOrRaw
import com.branchbase.ui.decision.PrMergeScreen
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.barAwareBottomPadding
import com.branchbase.theme.Primer
import java.io.File
import kotlinx.coroutines.Dispatchers
import com.branchbase.translate.rail.PAGE_PULL
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * PR / 提交 详情页的**取数与写链路**（列表 → 详情贯通）。
 *
 * **只读渲染**在 `:feature-browse` 的 `PullCommitDetailContent.kt`（versionCode 455 / B5b）：
 * 整页框、页头、合并结果横幅、PR 页头、两个入口的渲染、描述正文、文件变更（diff）、评审卡、
 * 对话评论卡、分页页脚，以及提交详情的页头 / 文件块 / 逐行 diff。
 *
 * 本文件留下的是这一页**不能进只读模块**的那一半：
 * - 取数：缓存直出 + 回源（详情 / 文件变更 / 评论 / 评审四路并行）、两个分页的「加载更多」；
 * - 写链路：合并子页（`PrMergeScreen`，来自 `ui.decision`，它是本页内部的一层）、
 *   合并成功后的强制回源、以及「拉到本地解决」真正打开决策页的那一步；
 * - 本地仓库探测（`.git` 在不在）与两条日志锚点（`PR合并`）。
 *
 * 写入口通过 [PullDetailActions] 注回模块（可空 = 只读，lite 传 `null`），描述正文的富文本走插槽。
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
    // 对话评论 + 评审：改造前 PR 详情只有描述与文件名（评论卡是死代码）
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

    // 写入口注回模块（可空 = 只读；标准版这里给全）。
    val actions = object : PullDetailActions {
        override fun openMerge() {
            val d = detail ?: return
            // 锚点：`PR合并` —— 记下入口当时看到的状态，便于解释「为什么这次置灰/能点」
            Logger.local(
                "打开合并页：$owner/$repo #${d.number} state=${d.state} merged=${d.merged} " +
                    "mergeable=${d.mergeable} head=${d.headRef}",
                "PR合并",
            )
            mergeOpen = true
        }

        override fun resolveLocally(headRef: String) {
            val d = detail ?: return
            // 锚点：`PR合并` —— 与上面那条同一个锚点：两条路都是「从 PR 详情去处理这次合并」
            Logger.local(
                "拉到本地解决：$owner/$repo #${d.number} head=${d.headRef} " +
                    "headRepo=${d.headRepoFullName.ifBlank { "（响应未带）" }}",
                "PR合并",
            )
            onResolveLocally(headRef)
        }
    }

    Box(Modifier.fillMaxSize().background(Primer.BackgroundPrimary)) {
        PullDetailContent(
            view = PullDetailView(
                number = number,
                repoFullName = "$owner/$repo",
                detail = detail,
                loading = loading,
                bodyHtml = bodyHtml,
                files = files,
                filesHasMore = filesHasMore,
                filesLoadingMore = filesLoadingMore,
                filesPagingError = filesPagingError,
                reviews = reviews,
                comments = comments,
                commentsHasMore = commentsHasMore,
                commentsLoadingMore = commentsLoadingMore,
                commentsPagingError = commentsPagingError,
                mergeFeedback = mergeFeedback,
                mergePartial = mergePartial,
                localRepoExists = localRepoExists,
            ),
            onBack = onBack,
            onLoadMoreFiles = { loadMoreFiles() },
            onLoadMoreComments = { loadMoreComments() },
            // 悬浮栏可见时列表尾部要让位（与拆之前的 BranchbaseLazyColumn 同一口径：原底部留白是 0）
            listBottomPadding = barAwareBottomPadding(0.dp, LocalFloatingBarReservedHeight.current),
            actions = actions,
            // 描述正文富文本：分支传空串 = 用 HEAD 兜底（这里拿不到默认分支，
            // 写死 "main" 在 master 仓库上会 404）
            body = { html ->
                ReadmeWebView(
                    html, host, owner, repo, "", login, token,
                    onLinkClick = {},
                    pageKey = PAGE_PULL,
                )
            },
        )

        /**
         * 合并子页：盖在详情之上的全屏层。
         *
         * 放在这个 Box 里（而不是详情内容内部）：`PrMergeScreen` 用的 `DecisionScreenShell`
         * 自带 `statusBarsPadding + navigationBarsPadding`，套进已经取过内边距的容器会多出一份内边距。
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

    CommitDetailContent(
        view = CommitDetailView(sha = sha, detail = detail, loading = loading),
        onBack = onBack,
        // 悬浮栏可见时列表尾部要让位（与拆之前的 BranchbaseLazyColumn 同一口径：原底部留白是 0）
        listBottomPadding = barAwareBottomPadding(0.dp, LocalFloatingBarReservedHeight.current),
    )
}
