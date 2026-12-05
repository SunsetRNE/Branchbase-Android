package com.branchbase.ui.repository

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.branchbase.browse.BrowseKey
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.ui.LocalizedText
import com.branchbase.ui.icons.BranchbaseIcons
import com.branchbase.ui.resolve
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.selectionColor

/**
 * Issue 详情页的**只读部分**（versionCode 454 / B5a）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给数据就能画出来」的那一半：页头 / 状态徽章 / 标签 / 指派者 / 里程碑、主帖卡、
 * 时间线筛选条、评论卡（徽章 / ⋮ 菜单 / 长评折叠 / 反应行）、事件行、加载与失败态，
 * 以及它们用到的纯函数（[applyReactionDelta] / [entryKey] / [needsRichRenderer] /
 * [filterTimeline] / [visibleTimelineEntries]）。
 *
 * 留在壳里的是**取数与写链路**（规格 §1.4：这一页是「只读写混装」，只能函数级拆）：
 * 缓存与引擎请求、本地反应登记表、评论 / 反应 / 删除 / 关闭 / 重开这些远端写操作、
 * 吸底输入器与删除确认框。壳通过 [IssueDetailActions]（可空 = 只读）与两个插槽把它们接回来。
 *
 * ## 为什么是「数据 + 回调」而不是让模块自己取数
 *
 * 规格 §4.1 草案里的引擎 / 缓存 / 偏好 / 导航四组接口到 B5 之前只有接口、没有任何实现与调用方。
 * 本批是第一个真要用它们的批次，按规格 §4.2 的页面 API 收敛为「数据 + 回调」：
 * 模块只渲染，取数策略（缓存新鲜度、账号命名空间、本地登记表）全部留在壳里 ——
 * lite 换一个数据源即可，不需要模块知道缓存怎么组织。**不预先发明没有调用方的接口**（规格 §6）。
 *
 * ## 文案
 *
 * 所有文案走 [browseText]（B5c / versionCode 456 起）：Issue 详情独占的键读模块自己的 `R`，
 * 共享键（返回 / 更多 / 复制链接 / 在浏览器打开 / 分享 / 收起 / 全部 / 加载失败 / 没有浏览器 / 链接已复制）
 * 仍由壳映射。
 */
enum class IssueTimelineFilter { ALL, COMMENT, EVENT }

/**
 * Issue 详情的**写入口**（规格 §4.2：标准版注入，lite 传 `null` 即只读）。
 *
 * 传 `null` 时页面的变化：反应行不再显示「＋」且已有反应不可点、评论卡菜单里没有「编辑 / 删除」、
 * 任务清单的勾选框不可点 —— 其余渲染完全一致。
 */
interface IssueDetailActions {

    /** 反应：POST 添加 / DELETE 撤销。[comment] 为 null 表示主帖。 */
    fun toggleReaction(comment: CommentItem?, content: String)

    /**
     * 任务清单勾选：GitHub 没有「只改一个勾」的接口，壳要 PATCH 整段正文
     * （`toggleTaskLine(body, task.line, !task.checked)`）。[comment] 为 null 表示主帖。
     */
    fun toggleTask(comment: CommentItem?, task: MdBlock.Task)

    /** 把某条评论装进输入器进入编辑态（输入器本身在壳里）。 */
    fun editComment(comment: CommentItem)

    /** 请求删除某条评论（壳负责二次确认与真正的远端删除）。 */
    fun deleteComment(comment: CommentItem)
}

/**
 * 只读渲染需要的**全部数据**（壳取完数一次性交进来）。
 *
 * [detail] 为 null 且 [loading] 为 false = 加载失败；[bodyHtml] 非 null 表示主帖要退回富文本渲染
 * （含 HTML / 图片，MarkdownBody 不覆盖这两种），由壳的 [IssueDetailContent] 插槽负责画。
 */
data class IssueDetailView(
    val number: Long,
    val repoFullName: String,
    val issueUrl: String,
    val detail: IssueDetail?,
    val entries: List<TimelineEntry>,
    val loading: Boolean,
    /** 当前登录用户：决定「我的评论」能不能编辑 / 删除、主帖的任务清单能不能勾。 */
    val viewer: String,
    /** 主帖富文本（已渲染好的 HTML）；null = 用 MarkdownBody 渲染正文。 */
    val bodyHtml: String? = null,
    /** 评论里的 @提及 / #编号 / 相对链接要自己补全成 URL（本地解析，没有服务端那层 base 解析）。 */
    val linkBase: MarkdownLinkBase? = null,
    /** 有反应请求在飞：评论卡上的反应点击暂时失效（避免连点打出两个请求）。 */
    val reactionsBusy: Boolean = false,
)

/**
 * Issue 详情页的只读内容（页头 + 主帖 + 时间线）。
 *
 * @param relativeTime ISO 时间 → 相对时间文案。相对时间带复数（`LocalizedText.plural`），模块不碰资源，
 *   所以由壳注入；默认原样透出 ISO（lite 不接也能跑）。
 * @param listBottomPadding 时间线列表的底部留白（壳按悬浮栏实测占高算好后传进来）。
 * @param scrollToEnd 提交评论成功后滚到时间线末尾；滚完调 [onScrollToEndHandled] 复位。
 * @param richBody 主帖富文本插槽（WebView 那一套能力由壳装配）；不给 = 退回 MarkdownBody。
 * @param composer 吸底输入器插槽（写链路 UI 留在壳里）；不给 = 只读页。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssueDetailContent(
    view: IssueDetailView,
    onBack: () -> Unit,
    relativeTime: (String) -> LocalizedText = { LocalizedText(raw = it) },
    listBottomPadding: Dp = 12.dp,
    scrollToEnd: Boolean = false,
    onScrollToEndHandled: () -> Unit = {},
    actions: IssueDetailActions? = null,
    richBody: (@Composable (String) -> Unit)? = null,
    composer: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    // 本地交互态（不进网络的状态放这里，避免为了一个勾 / 一个折叠重拉整页）
    var filter by remember { mutableStateOf(IssueTimelineFilter.ALL) }
    var showAllOlder by remember { mutableStateOf(false) }
    val expandedComments = remember { mutableStateMapOf<Long, Boolean>() }

    val entries = view.entries
    val comments = remember(entries) { entries.filterIsInstance<TimelineEntry.Comment>() }
    val filtered = remember(entries, filter) { filterTimeline(entries, filter) }
    // 「显示更早的评论」：timeline 首屏可能很长，默认只画最近 30 条，避免一屏一个巨型 Lazy 列表
    val visibleEntries = remember(filtered, showAllOlder) { visibleTimelineEntries(filtered, showAllOlder) }
    val hiddenCount = filtered.size - visibleEntries.size

    // 提交成功后滚到时间线末尾：新评论在最后，不滚过去用户会以为没发出去
    LaunchedEffect(scrollToEnd, visibleEntries.size) {
        if (scrollToEnd) {
            listState.animateScrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
            onScrollToEndHandled()
        }
    }

    Column(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        IssueAppBar(
            number = view.number,
            repoFullName = view.repoFullName,
            issueUrl = view.issueUrl,
            onBack = onBack,
        )

        val detail = view.detail
        when {
            view.loading && detail == null -> IssueLoading()
            detail == null -> IssueCenteredText(browseText(BrowseTextKey.ERROR_LOAD_FAILED))
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = listBottomPadding),
                ) {
                    item(key = "head") { IssueHead(detail, relativeTime) }

                    // 主帖：与评论同构（网页版也是把正文作为时间线的第一张卡）
                    item(key = "body") {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Primer.Blue500.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                        ) {
                            CommentHeader(
                                author = detail.author,
                                avatarUrl = detail.authorAvatar,
                                // 主帖的徽章恒为「作者」：这里就是 issue 作者本人
                                badgeKey = BrowseOwnedKey.BADGE_AUTHOR,
                                isAuthor = true,
                                createdAt = detail.createdAt,
                                edited = false,
                                relativeTime = relativeTime,
                            ) {}
                            if (detail.body.isNotBlank()) {
                                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                    val html = view.bodyHtml
                                    if (html != null && richBody != null) {
                                        richBody(html)
                                    } else {
                                        // 文案在组合期先取好：回调（onLinkClick / onCopyCode）不是 @Composable
                                        val noBrowser = browseText(BrowseTextKey.ERROR_NO_BROWSER)
                                        val codeCopied = browseText(BrowseOwnedKey.TOAST_CODE_COPIED)
                                        MarkdownBody(
                                            source = detail.body,
                                            linkBase = view.linkBase,
                                            onLinkClick = { openLink(context, it, noBrowser) },
                                            onCopyCode = { copyToClipboard(context, it, codeCopied) },
                                            onToggleTask = if (detail.author == view.viewer && actions != null) {
                                                ({ task -> actions.toggleTask(null, task) })
                                            } else {
                                                null
                                            },
                                        )
                                    }
                                }
                            }
                            ReactionRow(
                                reactions = detail.reactions,
                                onToggle = actions?.let { a -> { content: String -> a.toggleReaction(null, content) } },
                                emoji = ::emojiOf,
                            )
                        }
                    }

                    // 时间线筛选条
                    item(key = "filter") {
                        TimelineFilterRow(
                            filter = filter,
                            onChange = { filter = it },
                            commentCount = comments.size,
                            eventCount = entries.size - comments.size,
                        )
                    }

                    if (hiddenCount > 0) {
                        item(key = "older") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .border(1.dp, Primer.Gray300, RoundedCornerShape(9.dp))
                                    .clickable { showAllOlder = true }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    browseText(BrowseOwnedKey.ACTION_SHOW_EARLIER, hiddenCount),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Primer.Blue500,
                                )
                            }
                        }
                    }

                    itemsIndexed(visibleEntries, key = { _, e -> entryKey(e) }) { _, entry ->
                        // 发评论 / 删评论 / 切筛选时，时间线整条滑入滑出，而不是瞬间重排
                        Box(Modifier.animateItem()) {
                            when (entry) {
                                is TimelineEntry.Comment -> {
                                    val expanded = expandedComments[entry.comment.id] == true
                                    // 文案在组合期先取好：下面几个回调不是 @Composable
                                    val noBrowser = browseText(BrowseTextKey.ERROR_NO_BROWSER)
                                    val codeCopied = browseText(BrowseOwnedKey.TOAST_CODE_COPIED)
                                    val commentLinkCopied = browseText(BrowseOwnedKey.TOAST_COMMENT_LINK_COPIED)
                                    val markdownCopied = browseText(BrowseOwnedKey.TOAST_MARKDOWN_COPIED)
                                    CommentCard(
                                        comment = entry.comment,
                                        linkBase = view.linkBase,
                                        expanded = expanded,
                                        onToggleExpand = { expandedComments[entry.comment.id] = !expanded },
                                        onToggleReaction = actions?.let { a ->
                                            { content: String -> a.toggleReaction(entry.comment, content) }
                                        },
                                        onCopyCode = { copyToClipboard(context, it, codeCopied) },
                                        onLinkClick = { openLink(context, it, noBrowser) },
                                        onCopyLink = {
                                            copyToClipboard(
                                                context,
                                                "${view.issueUrl}#issuecomment-${entry.comment.id}",
                                                commentLinkCopied,
                                            )
                                        },
                                        onCopyMarkdown = {
                                            copyToClipboard(context, entry.comment.body, markdownCopied)
                                        },
                                        onOpenBrowser = { openLink(context, view.issueUrl, noBrowser) },
                                        canEdit = entry.comment.author == view.viewer,
                                        onEdit = actions?.let { a -> { a.editComment(entry.comment) } },
                                        onDelete = actions?.let { a -> { a.deleteComment(entry.comment) } },
                                        onToggleTask = actions?.let { a ->
                                            { task: MdBlock.Task -> a.toggleTask(entry.comment, task) }
                                        },
                                        linkBusy = view.reactionsBusy,
                                        relativeTime = relativeTime,
                                    )
                                }
                                is TimelineEntry.Event -> EventRow(entry, relativeTime)
                            }
                        }
                    }
                }

                composer?.invoke()
            }
        }
    }
}

// ───────────────────────────────── 顶部栏 ─────────────────────────────────

@Composable
private fun IssueAppBar(
    number: Long,
    repoFullName: String,
    issueUrl: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    // 文案在组合期先取好：onClick 回调不是 @Composable
    val linkCopied = browseText(BrowseTextKey.TOAST_LINK_COPIED)
    val noBrowser = browseText(BrowseTextKey.ERROR_NO_BROWSER)
    val shareIssue = browseText(BrowseOwnedKey.ACTION_SHARE_ISSUE)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
            Icon(
                BranchbaseIcons.AutoMirrored.Filled.ArrowBack,
                browseText(BrowseTextKey.ACTION_BACK),
                tint = Primer.IconPrimary,
            )
        }
        Column(Modifier.weight(1f)) {
            Text("#$number", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
            Text(
                repoFullName,
                fontSize = 12.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = { copyToClipboard(context, issueUrl, linkCopied) },
            modifier = Modifier.size(38.dp),
        ) {
            Icon(
                BranchbaseIcons.Filled.ContentCopy,
                browseText(BrowseTextKey.ACTION_COPY_LINK),
                tint = Primer.IconPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(38.dp)) {
                Icon(
                    BranchbaseIcons.Filled.MoreVert,
                    browseText(BrowseTextKey.ACTION_MORE),
                    tint = Primer.IconPrimary,
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(browseText(BrowseTextKey.ACTION_OPEN_IN_BROWSER), fontSize = 13.sp) },
                    onClick = {
                        menu = false
                        openLink(context, issueUrl, noBrowser)
                    },
                )
                DropdownMenuItem(
                    text = { Text(browseText(BrowseTextKey.ACTION_SHARE), fontSize = 13.sp) },
                    onClick = {
                        menu = false
                        runCatching {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, issueUrl)
                            }
                            context.startActivity(Intent.createChooser(send, shareIssue))
                        }
                    },
                )
            }
        }
    }
}

// ───────────────────────────────── 头部 ─────────────────────────────────

private data class StatePill(val key: BrowseOwnedKey, val color: Color)

@Composable
private fun statePillOf(d: IssueDetail): StatePill = when {
    d.isOpen -> StatePill(BrowseOwnedKey.ISSUE_STATE_OPEN, Primer.Green500)
    d.stateReason == "not_planned" -> StatePill(BrowseOwnedKey.ISSUE_STATE_CLOSED_NOT_PLANNED, Primer.Gray900)
    d.stateReason == "completed" -> StatePill(BrowseOwnedKey.ISSUE_STATE_CLOSED_COMPLETED, Primer.Purple500)
    else -> StatePill(BrowseOwnedKey.ISSUE_STATE_CLOSED, Primer.Red500)
}

@Composable
private fun IssueHead(d: IssueDetail, relativeTime: (String) -> LocalizedText) {
    val pill = statePillOf(d)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(pill.color)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (d.isOpen) BranchbaseIcons.Filled.ErrorOutline else BranchbaseIcons.Filled.Check,
                    null,
                    tint = Primer.OnEmphasis,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                // 填充色在深色下整体变浅（Gray900 会翻转成浅底）：字必须用成对反色的 OnEmphasis，
                // 而不是写死白色。
                Text(browseText(pill.key), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Primer.OnEmphasis)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                browseText(
                    BrowseOwnedKey.LABEL_ISSUE_META,
                    d.author,
                    relativeTime(d.createdAt).resolve(),
                    d.commentsCount,
                ),
                fontSize = 12.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(d.title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary, lineHeight = 26.sp)

        if (d.labels.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                d.labels.take(6).forEach { label ->
                    Text(
                        label.name,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = label.onColor,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(label.color)
                            .padding(horizontal = 9.dp, vertical = 2.dp),
                    )
                }
            }
        }

        if (d.assignees.isNotEmpty() || d.milestone != null) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (d.assignees.isNotEmpty()) {
                    Icon(BranchbaseIcons.Filled.Person, null, tint = Primer.IconSecondary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    d.assignees.take(3).forEach { a ->
                        Text(
                            "@$a",
                            fontSize = 12.sp,
                            color = Primer.TextSecondary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                }
                val milestone = d.milestone
                if (milestone != null) {
                    Icon(BranchbaseIcons.Filled.Tag, null, tint = Primer.IconSecondary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(milestone, fontSize = 12.sp, color = Primer.TextSecondary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Primer.Gray150))
    }
}

// ───────────────────────────────── 时间线筛选 ─────────────────────────────────

@Composable
private fun TimelineFilterRow(
    filter: IssueTimelineFilter,
    onChange: (IssueTimelineFilter) -> Unit,
    commentCount: Int,
    eventCount: Int,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IssueTimelineFilter.entries.forEach { f ->
            val selected = f == filter
            val count = if (f == IssueTimelineFilter.EVENT) eventCount else commentCount
            Text(
                "${browseText(f.key)} $count",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = selectionColor(selected, on = Primer.OnEmphasis, off = Primer.TextSecondary),
                modifier = Modifier
                    .padding(end = 6.dp)
                    .clip(CircleShape)
                    .background(selectionColor(selected, on = Primer.Gray900, off = Primer.Gray150))
                    .clickable { onChange(f) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

/** 筛选档的显示名（模块侧只有 key；壳映射成自己的资源）。 */
private val IssueTimelineFilter.key: BrowseKey
    get() = when (this) {
        IssueTimelineFilter.ALL -> BrowseTextKey.FILTER_ALL
        IssueTimelineFilter.COMMENT -> BrowseOwnedKey.ISSUE_TIMELINE_COMMENTS_ONLY
        IssueTimelineFilter.EVENT -> BrowseOwnedKey.ISSUE_TIMELINE_EVENTS_ONLY
    }

// ───────────────────────────────── 评论卡 ─────────────────────────────────

@Composable
private fun CommentHeader(
    author: String,
    avatarUrl: String?,
    badgeKey: BrowseOwnedKey?,
    isAuthor: Boolean,
    createdAt: String,
    edited: Boolean,
    relativeTime: (String) -> LocalizedText,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Primer.Gray100)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AuthorAvatar(author, avatarUrl, 20)
        Spacer(Modifier.width(8.dp))
        Text(author, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
        if (badgeKey != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                browseText(badgeKey),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                // 高亮走**语义位**（isAuthor）而不是比对徽章文案：
                // 徽章文案迟早要抽成资源并翻译，`badge == "作者"` 会在英文界面上永不成立 ——
                // 那时表现不是崩溃，而是「作者徽章悄悄变成灰色」，最难发现的一类失效。
                color = if (isAuthor) Primer.Blue500 else Primer.TextSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .border(
                        1.dp,
                        if (isAuthor) Primer.Blue500.copy(alpha = 0.5f) else Primer.Gray200,
                        CircleShape,
                    )
                    .background(if (isAuthor) Primer.Blue500.copy(alpha = 0.08f) else Color.Transparent)
                    .padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            browseText(BrowseOwnedKey.LABEL_COMMENTED_AT, relativeTime(createdAt).resolve()),
            fontSize = 11.5.sp,
            color = Primer.TextTertiary,
        )
        if (edited) {
            Spacer(Modifier.width(4.dp))
            Text(browseText(BrowseOwnedKey.SUFFIX_EDITED), fontSize = 11.sp, color = Primer.TextTertiary)
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun CommentCard(
    comment: CommentItem,
    linkBase: MarkdownLinkBase?,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleReaction: ((String) -> Unit)?,
    onCopyCode: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onCopyLink: () -> Unit,
    onCopyMarkdown: () -> Unit,
    onOpenBrowser: () -> Unit,
    canEdit: Boolean,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onToggleTask: ((MdBlock.Task) -> Unit)?,
    linkBusy: Boolean,
    relativeTime: (String) -> LocalizedText,
) {
    var menu by remember { mutableStateOf(false) }
    // 长评折叠：超过 [COLLAPSE_CHARS] 先折起来，避免一条贴满日志的评论把时间线顶走
    val collapsible = comment.body.length > COLLAPSE_CHARS
    val shown = if (collapsible && !expanded) comment.body.take(COLLAPSE_CHARS) + "\n\n…" else comment.body

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(
                1.dp,
                // 同 CommentHeader：描边高亮也走语义位，不比对徽章文案
                if (comment.isIssueAuthor) Primer.Blue500.copy(alpha = 0.35f) else Primer.Gray200,
                RoundedCornerShape(10.dp),
            )
            // 长评论「展开/收起」是文本长度变化：让高度做动画，避免整条时间线突然弹跳
            .animateContentSize(),
    ) {
        CommentHeader(
            comment.author,
            comment.avatarUrl,
            comment.badgeKey,
            isAuthor = comment.isIssueAuthor,
            comment.createdAt,
            comment.isEdited,
            relativeTime = relativeTime,
        ) {
            Box {
                Icon(
                    BranchbaseIcons.Filled.MoreVert,
                    browseText(BrowseOwnedKey.LABEL_COMMENT_ACTIONS),
                    tint = Primer.IconSecondary,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { menu = true },
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(browseText(BrowseOwnedKey.ACTION_COPY_COMMENT_LINK), fontSize = 13.sp) },
                        onClick = { menu = false; onCopyLink() },
                    )
                    DropdownMenuItem(
                        text = { Text(browseText(BrowseOwnedKey.ACTION_COPY_MARKDOWN), fontSize = 13.sp) },
                        onClick = { menu = false; onCopyMarkdown() },
                    )
                    DropdownMenuItem(
                        text = { Text(browseText(BrowseTextKey.ACTION_OPEN_IN_BROWSER), fontSize = 13.sp) },
                        onClick = { menu = false; onOpenBrowser() },
                    )
                    // 写入口：只读页（actions == null）不露出编辑 / 删除
                    if (canEdit && onEdit != null && onDelete != null) {
                        DropdownMenuItem(
                            text = { Text(browseText(BrowseOwnedKey.ACTION_EDIT_COMMENT), fontSize = 13.sp) },
                            onClick = { menu = false; onEdit() },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    browseText(BrowseOwnedKey.ACTION_DELETE_COMMENT),
                                    fontSize = 13.sp,
                                    color = Primer.Red500,
                                )
                            },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            MarkdownBody(
                source = shown,
                linkBase = linkBase,
                onLinkClick = onLinkClick,
                onCopyCode = onCopyCode,
                // 只有自己的评论能改（服务端也会拒绝别人的），折叠态下不给勾选入口
                onToggleTask = if (canEdit && !collapsible) onToggleTask else null,
            )
            if (collapsible) {
                Spacer(Modifier.height(4.dp))
                Text(
                    if (expanded) browseText(BrowseTextKey.ACTION_COLLAPSE) else browseText(BrowseOwnedKey.ACTION_EXPAND_FULL_TEXT),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onToggleExpand() },
                )
            }
        }

        ReactionRow(
            reactions = comment.reactions,
            onToggle = onToggleReaction?.let { cb -> { content: String -> if (!linkBusy) cb(content) } },
            emoji = ::emojiOf,
        )
    }
}

/**
 * 反应行：已有反应 + 一个「＋」（展开全部可选 emoji）。
 *
 * [onToggle] 为 null = 只读页：只显示计数，不显示「＋」、已有反应不可点。
 */
@Composable
private fun ReactionRow(
    reactions: List<ReactionSummary>,
    onToggle: ((String) -> Unit)?,
    emoji: (String) -> String,
) {
    var picker by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            reactions.forEach { r ->
                Text(
                    "${emoji(r.content)} ${r.count}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = selectionColor(r.mine, on = Primer.Blue600, off = Primer.TextSecondary),
                    modifier = Modifier
                        .clip(CircleShape)
                        // 点过的反应（r.mine）底色/描边渐变，避免点下去「啪」地变色
                        .border(
                            1.dp,
                            selectionColor(r.mine, on = Primer.Blue500, off = Primer.Gray200),
                            CircleShape,
                        )
                        .background(selectionColor(r.mine, on = Primer.Blue500.copy(alpha = 0.10f)))
                        .let { base ->
                            if (onToggle != null) base.clickable { onToggle(r.content) } else base
                        }
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
            if (onToggle != null) {
                Text(
                    browseText(BrowseOwnedKey.LABEL_PLUS),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.TextSecondary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(1.dp, Primer.Gray200, CircleShape)
                        .clickable { picker = true }
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
        DropdownMenu(expanded = picker, onDismissRequest = { picker = false }) {
            REACTION_ORDER.forEach { (content, e) ->
                DropdownMenuItem(
                    text = { Text(browseText(BrowseOwnedKey.ACTION_ADD_REACTION, e), fontSize = 13.sp) },
                    onClick = {
                        picker = false
                        onToggle?.invoke(content)
                    },
                )
            }
        }
    }
}

// ───────────────────────────────── 事件行 ─────────────────────────────────

@Composable
private fun EventRow(entry: TimelineEntry.Event, relativeTime: (String) -> LocalizedText) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(22.dp).clip(CircleShape).background(Primer.Gray150),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                when (entry.kind) {
                    "closed" -> BranchbaseIcons.Filled.Check
                    "reopened" -> BranchbaseIcons.Filled.Refresh
                    "referenced", "cross-referenced" -> BranchbaseIcons.Filled.Sync
                    "milestoned", "demilestoned" -> BranchbaseIcons.Filled.Tag
                    "labeled", "unlabeled" -> BranchbaseIcons.Filled.Tag
                    "assigned", "unassigned" -> BranchbaseIcons.Filled.Person
                    else -> BranchbaseIcons.Filled.Schedule
                },
                null,
                tint = Primer.IconSecondary,
                modifier = Modifier.size(12.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            browseText(entry.text),
            fontSize = 12.5.sp,
            color = Primer.TextSecondary,
            lineHeight = 18.sp,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(relativeTime(entry.createdAt).resolve(), fontSize = 11.sp, color = Primer.TextTertiary)
    }
}

// ───────────────────────────────── 加载 / 失败态 ─────────────────────────────────

@Composable
private fun IssueLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Primer.Blue500)
    }
}

@Composable
private fun IssueCenteredText(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 13.sp, color = Primer.TextTertiary)
    }
}

@Composable
private fun AuthorAvatar(login: String, url: String?, size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Primer.Blue500),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(model = url, contentDescription = login, modifier = Modifier.size(size.dp).clip(CircleShape))
        } else {
            Text(
                login.take(1).uppercase().ifBlank { "?" },
                color = Color.White,
                fontSize = (size * 0.5).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

// ───────────────────────────────── 工具 ─────────────────────────────────

private const val COLLAPSE_CHARS = 900
private const val OLDER_THRESHOLD = 30

/** 时间线按筛选档过滤（纯函数，便于单测）。 */
internal fun filterTimeline(entries: List<TimelineEntry>, filter: IssueTimelineFilter): List<TimelineEntry> =
    when (filter) {
        IssueTimelineFilter.ALL -> entries
        IssueTimelineFilter.COMMENT -> entries.filterIsInstance<TimelineEntry.Comment>()
        IssueTimelineFilter.EVENT -> entries.filterIsInstance<TimelineEntry.Event>()
    }

/**
 * 首屏只画最近 [OLDER_THRESHOLD] 条（保留第一条）：timeline 可能很长，
 * 默认只画最近 30 条，避免一屏一个巨型 Lazy 列表。
 */
internal fun visibleTimelineEntries(filtered: List<TimelineEntry>, showAllOlder: Boolean): List<TimelineEntry> =
    if (showAllOlder || filtered.size <= OLDER_THRESHOLD) filtered
    else listOf(filtered.first()) + filtered.takeLast(OLDER_THRESHOLD - 1)

/** 时间线条目 → LazyColumn 的稳定 key。 */
internal fun entryKey(e: TimelineEntry): String = when (e) {
    is TimelineEntry.Comment -> "c${e.comment.id}"
    is TimelineEntry.Event -> "e${e.kind}-${e.createdAt}-${e.text.hashCode()}"
}

/** 反应列表 +1/-1 的公共实现（主帖与评论共用，避免两处各写一份导致「撤销后计数不为 0 仍显示」）。 */
fun applyReactionDelta(
    list: List<ReactionSummary>,
    content: String,
    delta: Int,
    mine: Boolean,
): List<ReactionSummary> {
    val out = list.toMutableList()
    val idx = out.indexOfFirst { it.content == content }
    if (idx >= 0) {
        val old = out[idx]
        val count = (old.count + delta).coerceAtLeast(0)
        if (count == 0) out.removeAt(idx) else out[idx] = old.copy(count = count, mine = mine)
    } else if (delta > 0) {
        out += ReactionSummary(content, emojiOf(content), 1, mine)
    }
    // 固定顺序：+1 / -1 / laugh / hooray / confused / heart / rocket / eyes
    return out.sortedBy { r -> REACTION_ORDER.indexOfFirst { it.first == r.content } }
}

/**
 * 正文是否必须用富文本渲染（HTML 标签 / 图片，MarkdownBody 不覆盖这两种）。
 *
 * 正则提到顶层：每打开一条 issue 都会调一次，模式是常量。
 */
private val HTML_TAG_RE = Regex("</?[A-Za-z][^>]*>")

fun needsRichRenderer(body: String): Boolean =
    body.contains(HTML_TAG_RE) || body.contains("![")

private fun copyToClipboard(context: Context, text: String, okMessage: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("GitHub", text))
        Toast.makeText(context, okMessage, Toast.LENGTH_SHORT).show()
    }.onFailure { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
}

private fun openLink(context: Context, url: String, noBrowserMessage: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(context, noBrowserMessage, Toast.LENGTH_SHORT).show() }
}
