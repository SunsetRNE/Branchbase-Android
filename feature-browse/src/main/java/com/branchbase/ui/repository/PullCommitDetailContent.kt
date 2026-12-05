package com.branchbase.ui.repository

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.LocalBrowseStrings
import com.branchbase.ui.LocalizedText
import com.branchbase.ui.icons.BranchbaseIcons
import com.branchbase.ui.resolve
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.iconTap

/**
 * PR 详情与提交详情的**只读部分**（versionCode 455 / B5b）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给数据就能画出来」的那一半：整页框（系统栏内边距）、页头、合并结果横幅、
 * PR 页头（标题 / 状态点 / 合并意图）、合并入口与「拉到本地解决」入口的**渲染**、
 * 描述正文（纯文本那条路）、文件变更（可展开看 diff）、评审卡、对话评论卡、
 * 两段分页页脚，以及提交详情的页头 / 文件块 / 逐行 diff。
 *
 * 留在壳里的是**取数与写链路**（规格 §1.4：这两个页面是「只读写混装」，只能函数级拆）：
 * 缓存与引擎请求、两个分页的「加载更多」请求、本地仓库探测、合并子页（决策页）本身、
 * 「拉到本地解决」真正打开决策页的那一步、以及合并成功后的强制回源。
 * 壳通过 [PullDetailActions]（可空 = 只读）与正文富文本插槽把它们接回来。
 *
 * ## 为什么是「数据 + 回调」而不是让模块自己取数
 *
 * 与 B5a 同一口径（规格 §4.2 / §4.3）：§4.1 草案里的引擎 / 缓存 / 偏好 / 导航四组接口至今
 * 只有接口、零实现零调用方，本批**不为它们落实现**。取数策略（缓存新鲜度、账号命名空间、
 * 合并后的强制回源）全部留在壳里 —— lite 换一个数据源即可，模块不需要知道缓存怎么组织。
 *
 * ## 文案
 *
 * 模块不碰资源：所有文案走 [LocalBrowseStrings] 的 key，壳映射成自己的资源（B4a 立的规矩）；
 * `res` 的物理搬迁留 B5c。
 */

/**
 * PR 详情的**写入口**（规格 §4.2：标准版注入，lite 传 `null` 即只读）。
 *
 * 传 `null` 时页面的变化：合并入口与「拉到本地解决」入口**整块不出现**（它们是「有后果的动作」，
 * 只读页不该给一个点不动的按钮）；其余渲染（页头 / 正文 / 文件变更 / 评审 / 评论 / 分页页脚）
 * 完全一致。
 */
interface PullDetailActions {

    /** 打开合并子页（合并本身在壳的决策页里做，本页只给出口）。 */
    fun openMerge()

    /**
     * 「拉到本地解决」：把 PR 的 head 分支交给仓库页的合并决策页（并预选这个分支）。
     *
     * 本页只给出口 —— 合并是「有后果的动作」，落点是决策页，不在这里一键执行。
     */
    fun resolveLocally(headRef: String)
}

/**
 * PR 详情只读渲染需要的**全部数据**（壳取完数一次性交进来）。
 *
 * [detail] 为 null 且 [loading] 为 false = 加载失败；[bodyHtml] 非 null 表示描述正文要退回富文本渲染
 * （含 HTML / 图片，纯文本那条路不覆盖），由壳的正文插槽负责画。
 */
data class PullDetailView(
    val number: Long,
    /** `owner/repo`：「拉到本地解决」入口要拿它与 head 的来源仓库比是不是同一个仓库。 */
    val repoFullName: String,
    val detail: PullDetail?,
    val loading: Boolean,
    /** 描述正文的富文本（已渲染好的 HTML）；null = 用纯文本渲染正文。 */
    val bodyHtml: String? = null,
    val files: List<PullFile> = emptyList(),
    val filesHasMore: Boolean = false,
    val filesLoadingMore: Boolean = false,
    /** 文件变更翻页失败的原因（已经由壳换成本地化文案）；null = 没有失败。 */
    val filesPagingError: String? = null,
    val reviews: List<PullReview> = emptyList(),
    val comments: List<CommentItem> = emptyList(),
    val commentsHasMore: Boolean = false,
    val commentsLoadingMore: Boolean = false,
    val commentsPagingError: String? = null,
    /** 合并结果反馈（合并页交回来的原话，一个字不改）；null = 没有反馈。 */
    val mergeFeedback: String? = null,
    /** 合并成功但删分支失败（半成功）：横幅换成警示色。 */
    val mergePartial: Boolean = false,
    /** 本地有没有这个仓库的副本 —— 「拉到本地解决」入口的判据之一（壳探测一次，两处共用）。 */
    val localRepoExists: Boolean = false,
)

/**
 * PR 详情页的只读内容（页头 + 合并反馈 + 正文 + 文件变更 + 评审 + 对话评论）。
 *
 * @param relativeTime ISO 时间 → 相对时间文案。相对时间带复数（`LocalizedText.plural`），模块不碰资源，
 *   所以由壳注入；默认原样透出 ISO（lite 不接也能跑）。
 * @param listBottomPadding 列表的底部留白（壳按悬浮栏实测占高算好后传进来）。
 * @param actions 写入口（合并 / 拉到本地解决）；null = 只读页，两个入口都不出现。
 * @param body 描述正文的富文本插槽（WebView 那一套能力由壳装配）；不给 = 退回纯文本渲染。
 */
@Composable
fun PullDetailContent(
    view: PullDetailView,
    onBack: () -> Unit,
    onLoadMoreFiles: () -> Unit,
    onLoadMoreComments: () -> Unit,
    relativeTime: (String) -> LocalizedText = { LocalizedText(raw = it) },
    listBottomPadding: Dp = 0.dp,
    actions: PullDetailActions? = null,
    body: (@Composable (String) -> Unit)? = null,
) {
    val s = LocalBrowseStrings.current
    val acts = actions
    Column(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        DetailHeader("#${view.number}", onBack)
        // 合并结果反馈压在页头下（LazyColumn 之外）：滚到文件变更末尾也还看得见
        view.mergeFeedback?.let { MergeResultBanner(it, view.mergePartial) }
        val d = view.detail
        when {
            view.loading -> CenterLoading()
            d == null -> CenterText(s.text(BrowseTextKey.ERROR_LOAD_FAILED))
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = listBottomPadding),
            ) {
                item { PullHead(d) }
                // 写入口整块只在标准版出现（acts == null = 只读页，不给点不动的按钮）
                if (acts != null) {
                    // 合并入口：仅 open 且未合并的 PR 露出；不可自动合并时置灰 + 给一句原因
                    val entry = pullMergeEntry(d.state, d.merged, d.mergeable, d.headRef, d.baseRef)
                    if (entry != PullMergeEntry.Hidden) {
                        item {
                            MergeEntry(
                                enabled = entry == PullMergeEntry.Enabled,
                                hint = pullMergeHintKey(d.mergeable, d.headRef, d.baseRef)?.let { s.text(it) },
                                onMerge = { acts.openMerge() },
                            )
                        }
                    }
                    // 第二条路：GitHub 判冲突时，把 PR 的 head 拉进本地副本里解决。
                    // 它**不是**「合并此 PR」的替代品，而是「这条 PR 现在合不了」时唯一能往前走的路
                    val localEntry = pullLocalResolveEntry(
                        mergeable = d.mergeable,
                        localRepoExists = view.localRepoExists,
                        headRepoFullName = d.headRepoFullName,
                        headRef = d.headRef,
                        ownerRepo = view.repoFullName,
                    )
                    if (localEntry != PullLocalResolveEntry.Hidden) {
                        item {
                            LocalResolveEntry(
                                enabled = localEntry == PullLocalResolveEntry.Enabled,
                                hint = pullLocalResolveHintKey(
                                    mergeable = d.mergeable,
                                    localRepoExists = view.localRepoExists,
                                    headRepoFullName = d.headRepoFullName,
                                    headRef = d.headRef,
                                    ownerRepo = view.repoFullName,
                                )?.let { s.text(it) },
                                onOpen = { acts.resolveLocally(d.headRef) },
                            )
                        }
                    }
                }
                // 描述正文：富文本插槽优先（壳装配 WebView），否则退回纯文本
                val html = view.bodyHtml
                if (html != null && body != null) item { body(html) }
                else if (d.body.isNotBlank()) item { CommentBody(d.body, d.author, d.createdAt, relativeTime) }

                // ── 文件变更：每条可展开看 diff ──
                item {
                    Text(
                        s.text(BrowseTextKey.LABEL_FILES_CHANGED_COUNT, view.files.size),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextPrimary,
                        modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 6.dp),
                    )
                }
                items(view.files, key = { it.filename }) { f -> PullFileBlock(f) }
                item(key = "files-paging") {
                    ListPagingFooter(
                        shown = view.files.size,
                        hasMore = view.filesHasMore,
                        loadingMore = view.filesLoadingMore,
                        error = view.filesPagingError,
                        onLoadMore = onLoadMoreFiles,
                    )
                }

                // ── 评审（APPROVED / CHANGES_REQUESTED …）：合并前最该看的结论 ──
                item {
                    Text(
                        s.text(BrowseTextKey.LABEL_PULL_REVIEWS, view.reviews.size),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextPrimary,
                        modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 2.dp),
                    )
                }
                items(view.reviews, key = { "review:${it.id}" }) { r -> ReviewCard(r, relativeTime) }

                // ── 对话评论 ──
                item {
                    Text(
                        s.text(BrowseTextKey.LABEL_PULL_COMMENTS, view.comments.size),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextPrimary,
                        modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 2.dp),
                    )
                }
                if (view.reviews.isEmpty() && view.comments.isEmpty()) {
                    item {
                        Text(
                            s.text(BrowseTextKey.STATE_NO_PULL_COMMENTS),
                            fontSize = 12.5.sp,
                            color = Primer.TextTertiary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
                items(view.comments, key = { "comment:${it.id}" }) { c -> PullCommentCard(c, relativeTime) }
                item(key = "comments-paging") {
                    ListPagingFooter(
                        shown = view.comments.size,
                        hasMore = view.commentsHasMore,
                        loadingMore = view.commentsLoadingMore,
                        error = view.commentsPagingError,
                        onLoadMore = onLoadMoreComments,
                    )
                }
            }
        }
    }
}

/**
 * 提交详情只读渲染需要的全部数据。
 *
 * [detail] 为 null 且 [loading] 为 false = 加载失败。
 */
data class CommitDetailView(
    val sha: String,
    val detail: CommitDetail?,
    val loading: Boolean,
)

/**
 * 提交详情页的只读内容（页头 + 提交摘要 + 文件块与逐行 diff）。
 *
 * 这一页**整页都是只读**（取数在壳里：缓存 + 引擎），所以壳只剩取数与这个调用。
 *
 * @param relativeTime ISO 时间 → 相对时间文案（带复数，模块不碰资源，由壳注入）。
 * @param listBottomPadding 列表的底部留白（壳按悬浮栏实测占高算好后传进来）。
 */
@Composable
fun CommitDetailContent(
    view: CommitDetailView,
    onBack: () -> Unit,
    relativeTime: (String) -> LocalizedText = { LocalizedText(raw = it) },
    listBottomPadding: Dp = 0.dp,
) {
    val s = LocalBrowseStrings.current
    Column(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        DetailHeader(view.sha, onBack)
        val d = view.detail
        when {
            view.loading -> CenterLoading()
            d == null -> CenterText(s.text(BrowseTextKey.ERROR_LOAD_FAILED))
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = listBottomPadding),
            ) {
                item { CommitHead(d, relativeTime) }
                items(d.files) { f -> CommitFileBlock(f) }
            }
        }
    }
}

// ── 纯函数（模块单测钉口径） ──

/**
 * 评审结论 → 文案 key（未知结论按「评论过」处理，与搬走之前一致）。
 *
 * 结论徽章的颜色在组合函数里按 key 选（APPROVED 绿 / CHANGES_REQUESTED 红 / 其它灰 / COMMENTED 蓝），
 * 这里是纯映射，可单测。
 */
internal fun reviewStateKey(state: String): BrowseTextKey = when (state.uppercase()) {
    "APPROVED" -> BrowseTextKey.STATE_REVIEW_APPROVED
    "CHANGES_REQUESTED" -> BrowseTextKey.STATE_REVIEW_CHANGES_REQUESTED
    "DISMISSED" -> BrowseTextKey.STATE_REVIEW_DISMISSED
    "PENDING" -> BrowseTextKey.STATE_REVIEW_PENDING
    else -> BrowseTextKey.STATE_REVIEW_COMMENTED
}

/** 提交详情逐行 diff 的一行属于哪一类（决定字色与底色）。 */
internal enum class DiffTone { Add, Remove, Hunk, FileHeader, Plain }

/**
 * 提交详情那一份「朴素逐行 diff」的分类规则（与 PR 文件块用的 `parseUnifiedDiff` 是两套：
 * 这里不解析 hunk 头、不算行号，只按前缀上色）。
 *
 * `+++` / `---`（文件头）要单独认：它们以 `+` / `-` 开头，按增删行上色会把文件头染成绿 / 红。
 */
internal fun diffToneOf(line: String): DiffTone = when {
    line.startsWith("@@") -> DiffTone.Hunk
    line.startsWith("+++") || line.startsWith("---") -> DiffTone.FileHeader
    line.startsWith("+") -> DiffTone.Add
    line.startsWith("-") -> DiffTone.Remove
    else -> DiffTone.Plain
}

// ── 组件（全部只读） ──

/**
 * 详情页的合并入口。
 *
 * 置灰（`enabled = false`）时按钮**不消失**，下方给一句原因 —— 「点不了」必须让用户看见为什么。
 * 可点但 `mergeable == null`（GitHub 还在算）时 `hint` 是提醒而不是拒绝。
 */
@Composable
private fun MergeEntry(enabled: Boolean, hint: String?, onMerge: () -> Unit) {
    val s = LocalBrowseStrings.current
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
            Text(s.text(BrowseTextKey.ACTION_MERGE_THIS_PR), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(hint, fontSize = 11.5.sp, color = Primer.TextTertiary, lineHeight = 16.sp)
        }
    }
}

/**
 * 「拉到本地解决」入口。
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
    val s = LocalBrowseStrings.current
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
            Text(s.text(BrowseTextKey.ACTION_RESOLVE_LOCALLY), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(hint, fontSize = 11.5.sp, color = Primer.TextTertiary, lineHeight = 16.sp)
        }
    }
}

/**
 * 合并结果反馈：合并页交回来的原话，一个字不改地显示（不吞消息）。
 *
 * [partial]（合并成功但删分支失败）**由合并页给出**，不在这里解析文案 ——
 * 文案抽成资源后 `contains("失败")` 在英文界面下永不成立，半成功会被渲染成纯成功。
 */
@Composable
private fun MergeResultBanner(message: String, partial: Boolean) {
    Text(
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
    val s = LocalBrowseStrings.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.ArrowBack,
            s.text(BrowseTextKey.ACTION_BACK),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(24.dp).iconTap { onBack() },
        )
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
    }
}

@Composable
private fun PullHead(d: PullDetail) {
    val s = LocalBrowseStrings.current
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(d.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary, lineHeight = 22.sp)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(stateColor(d.state)))
            Spacer(Modifier.width(6.dp))
            Text(d.state, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = stateColor(d.state))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            s.text(BrowseTextKey.LABEL_MERGE_INTENT, d.author, d.headRef, d.baseRef),
            fontSize = 12.sp,
            color = Primer.TextTertiary,
        )
    }
}

@Composable
private fun CommentBody(
    body: String,
    author: String,
    createdAt: String,
    relativeTime: (String) -> LocalizedText,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(6.dp)).background(Primer.Gray150).padding(12.dp),
    ) {
        Text(body, fontSize = 13.sp, color = Primer.TextPrimary, lineHeight = 20.sp)
        Spacer(Modifier.height(6.dp))
        Text("$author · ${relativeTime(createdAt).resolve()}", fontSize = 11.5.sp, color = Primer.TextTertiary)
    }
}

/**
 * PR 对话里的一条评论（头像 + 作者 + 正文 + 相对时间）。
 *
 * 名字带 `Pull` 前缀：与 Issue 详情那一份评论卡（`IssueDetailContent.kt` 里的 `CommentCard`）
 * 是**两个不同的组件**（那边有徽章 / ⋮ 菜单 / 长评折叠 / 反应行），同模块同包里同名会互相遮蔽。
 */
@Composable
private fun PullCommentCard(c: CommentItem, relativeTime: (String) -> LocalizedText) {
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
            Text(relativeTime(c.createdAt).resolve(), fontSize = 11.sp, color = Primer.TextTertiary)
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
    val s = LocalBrowseStrings.current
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
                contentDescription = s.text(BrowseTextKey.ACTION_EXPAND_FILE_DIFF),
                tint = Primer.TextTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
        if (expanded) {
            if (f.patch.isBlank()) {
                Text(
                    s.text(BrowseTextKey.NOTE_PULL_PATCH_UNAVAILABLE),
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
private fun ReviewCard(r: PullReview, relativeTime: (String) -> LocalizedText) {
    val s = LocalBrowseStrings.current
    val key = reviewStateKey(r.state)
    val color = when (key) {
        BrowseTextKey.STATE_REVIEW_APPROVED -> Primer.Green500
        BrowseTextKey.STATE_REVIEW_CHANGES_REQUESTED -> Primer.Red500
        BrowseTextKey.STATE_REVIEW_COMMENTED -> Primer.Blue500
        else -> Primer.TextTertiary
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
                Text(s.text(key), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
            }
            if (r.body.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(r.body, fontSize = 13.sp, color = Primer.TextPrimary, lineHeight = 19.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(relativeTime(r.submittedAt).resolve(), fontSize = 11.sp, color = Primer.TextTertiary)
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
private fun CommitHead(d: CommitDetail, relativeTime: (String) -> LocalizedText) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(d.message, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary, lineHeight = 22.sp)
        Spacer(Modifier.height(6.dp))
        Text("${d.author} · ${d.sha} · ${relativeTime(d.date).resolve()}", fontSize = 12.sp, color = Primer.TextTertiary)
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
        if (f.patch.isNotBlank()) CommitDiffLines(f.patch)
    }
}

/** 提交详情的逐行 diff：按前缀上色（不解析 hunk 头、不算行号）。 */
@Composable
private fun CommitDiffLines(patch: String) {
    Column(Modifier.fillMaxWidth()) {
        patch.lines().forEach { line ->
            val tone = diffToneOf(line)
            val color = when (tone) {
                DiffTone.Add -> Primer.SuccessText
                DiffTone.Remove -> Primer.Red500
                DiffTone.Hunk -> Primer.AccentText
                DiffTone.FileHeader -> Primer.TextSecondary
                DiffTone.Plain -> Primer.TextPrimary
            }
            val bg = when (tone) {
                DiffTone.Add -> Primer.SuccessSurface
                DiffTone.Remove -> Primer.DangerSurface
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
