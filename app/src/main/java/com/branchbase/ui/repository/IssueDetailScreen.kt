package com.branchbase.ui.repository

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseText
import com.branchbase.cache.PageCache
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.RustBridge
import com.branchbase.core.engineErrorOrRaw
import com.branchbase.core.engineErrorText
import com.branchbase.ui.theme.themedTextStyle
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.barAwareBottomPadding
import com.branchbase.theme.Primer
import com.branchbase.translate.rail.PAGE_ISSUE
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Issue 单消息页的**壳**（需求 ④，对标 github.com issue 页）。
 *
 * ## 这一页拆成了两层（versionCode 454 / B5a）
 *
 * - **只读渲染**在 `:feature-browse` 的 `IssueDetailContent.kt`：页头 / 状态徽章 / 主帖卡 /
 *   时间线筛选条 / 评论卡 / 反应行 / 事件行 / 加载与失败态 —— 给数据就能画出来；
 * - **本文件**留取数与写链路：缓存与引擎请求、本地反应登记表（[IssueReactionStore]）、
 *   评论 / 反应 / 删除 / 关闭 / 重开这些远端写操作、吸底输入器与删除确认框。
 *   写入口通过 [IssueDetailActions] 注入回模块（可空 = 只读，lite 传 `null`），
 *   输入器与主帖富文本各走一个插槽。
 *
 * 行为与拆分前逐条一致：编辑态的返回键仍然先退编辑（[PageBackHandler]），
 * 提交成功后仍然滚到时间线末尾，乐观更新仍然只改本地状态。
 *
 * 远端写操作全部走已有或本次补齐的桥接：
 * `createIssueComment` / `updateIssueState`（带 state_reason）/ `postJson` + `deleteJson`（反应）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssueDetailScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    number: Long,
    onBack: () -> Unit,
) {
    val (host, token, login) = sessionInfo(sessionJson)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var detail by remember { mutableStateOf<IssueDetail?>(null) }
    var entries by remember { mutableStateOf<List<TimelineEntry>>(emptyList()) }
    var bodyHtml by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    // 输入器
    var draft by remember { mutableStateOf("") }
    var previewTab by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var closeMenu by remember { mutableStateOf(false) }
    // 正在编辑哪条评论（null = 新评论）。编辑态下主按钮变「保存修改」，并给一条显式的取消入口。
    var editing by remember { mutableStateOf<CommentItem?>(null) }
    // 待确认删除的评论
    var deleting by remember { mutableStateOf<CommentItem?>(null) }
    // 提交成功后滚到时间线末尾：新评论在最后，不滚过去用户会以为没发出去
    var pendingScrollToEnd by remember { mutableStateOf(false) }

    // 本地交互态（不进网络的状态放这里，避免为了一个勾/一个折叠重拉整页）
    val reactionsBusy = remember { mutableStateMapOf<String, Boolean>() }

    val issueUrl = "https://github.com/$owner/$repo/issues/$number"

    // 取消「编辑评论」：输入器里的「取消编辑」与系统返回键**走同一处**，
    // 否则编辑到一半按返回会直接关掉整个 issue 详情页（草稿与编辑目标一起消失）。
    fun cancelEdit() {
        editing = null
        draft = ""
        previewTab = false
    }

    // 返回键：编辑态先退出编辑（回新评论输入态），非编辑态交给外层（关掉 issue 详情页）
    PageBackHandler(editing != null) { cancelEdit() }

    suspend fun applyDetail(json: String): Boolean {
        val d = runCatching { parseIssueDetail(json) }.getOrNull() ?: return false
        // 主帖反应同样要补「我点过的」（网络响应只给计数，不给「哪个是我」）
        detail = d.copy(
            reactions = d.reactions.map { r ->
                r.copy(mine = IssueReactionStore.isMine(context, "$owner/$repo#$number:issue:${r.content}"))
            },
        )
        // 主帖：含 HTML / 图片时退回 WebView（MarkdownBody 只覆盖评论常用语法）
        bodyHtml = if (d.body.isNotBlank() && needsRichRenderer(d.body)) markdownToHtml(host, token, d.body) else null
        return true
    }

    LaunchedEffect(owner, repo, number) {
        loading = true
        // 本页由列表页进入，自身没有手动刷新入口，因此 force 恒为 false（PageCache 默认值）
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        val detailKey = PageCache.issueKey(owner, repo, number)
        val timelineKey = PageCache.issueTimelineKey(owner, repo, number)
        val commentsKey = PageCache.issueCommentsKey(owner, repo, number)
        var appliedJson: String? = null

        // ① 先直出缓存（含过期数据）：返回上一层再进来立即有内容
        PageCache.cachedFirst(manager, detailKey, PageCache.TYPE_DETAIL)?.let { cached ->
            if (applyDetail(cached)) {
                appliedJson = cached
                loading = false
            }
        }
        PageCache.cachedFirst(manager, timelineKey, PageCache.TYPE_DETAIL)?.let { cached ->
            runCatching { parseIssueTimeline(cached, detail?.author.orEmpty()) }.getOrNull()
                ?.takeIf { it.isNotEmpty() }?.let { entries = hydrateMine(context, it, "$owner/$repo#$number") }
        }

        // ② 回源并写回：详情与时间线并行（原来是详情成功后再串行拉评论）
        coroutineScope {
            val detailJob = async {
                PageCache.refresh(manager, detailKey, PageCache.TYPE_DETAIL) {
                    RustBridge.getJson(host, token, "/repos/$owner/$repo/issues/$number")
                }
            }
            val timelineJob = async {
                PageCache.refresh(manager, timelineKey, PageCache.TYPE_DETAIL) {
                    RustBridge.getJsonAccept(
                        host,
                        token,
                        "/repos/$owner/$repo/issues/$number/timeline",
                        "application/vnd.github+json",
                    )
                }
            }
            val detailJson = detailJob.await()
            if (detailJson != null && detailJson != appliedJson) applyDetail(detailJson)

            val timelineJson = timelineJob.await()
            if (timelineJson != null) {
                val parsed = parseIssueTimeline(timelineJson, detail?.author.orEmpty())
                if (parsed.isNotEmpty()) entries = hydrateMine(context, parsed, "$owner/$repo#$number")
            }
            // ③ 时间线拿不到（权限 / 预览 media type 变化）→ 退回评论端点，至少不丢评论
            if (entries.isEmpty()) {
                PageCache.refresh(manager, commentsKey, PageCache.TYPE_DETAIL) {
                    RustBridge.getJson(host, token, "/repos/$owner/$repo/issues/$number/comments")
                }?.let { json ->
                    entries = hydrateMine(
                        context,
                        parseComments(json, detail?.author.orEmpty()).map { TimelineEntry.Comment(it) },
                        "$owner/$repo#$number",
                    )
                }
            }
        }
        loading = false
    }

    // 提示边界：引擎错误在这里翻成当前界面语言（成功提示原样经过）。
    fun toast(text: String) =
        Toast.makeText(context, engineErrorText(context, text) ?: text, Toast.LENGTH_SHORT).show()

    /** 本地更新某条评论（或主帖）的反应计数 */
    fun updateReaction(comment: CommentItem?, content: String, delta: Int, mine: Boolean) {
        if (comment == null) {
            detail = detail?.let { d -> d.copy(reactions = applyReactionDelta(d.reactions, content, delta, mine)) }
            return
        }
        entries = entries.map { e ->
            if (e is TimelineEntry.Comment && e.comment.id == comment.id) {
                TimelineEntry.Comment(
                    e.comment.copy(reactions = applyReactionDelta(e.comment.reactions, content, delta, mine)),
                )
            } else {
                e
            }
        }
    }

    /** 反应：POST 添加 / DELETE 撤销；反应 id 存在本地（GitHub 的计数对象不带「我是哪一个」）。 */
    fun toggleReactionRemote(comment: CommentItem?, content: String) {
        val scopeKey = comment?.let { "c${it.id}" } ?: "issue"
        val key = "$owner/$repo#$number:$scopeKey:$content"
        if (reactionsBusy[key] == true) return
        reactionsBusy[key] = true
        scope.launch {
            val path = if (comment != null) {
                "/repos/$owner/$repo/issues/comments/${comment.id}/reactions"
            } else {
                "/repos/$owner/$repo/issues/$number/reactions"
            }
            val mine = IssueReactionStore.isMine(context, key)
            if (mine) {
                val id = IssueReactionStore.idOf(context, key)
                // 撤销反应必须带 reaction id，且评论反应与 issue 反应是两个端点
                val deletePath = when {
                    id == null -> null
                    comment != null -> "/repos/$owner/$repo/issues/comments/${comment.id}/reactions/$id"
                    else -> "/repos/$owner/$repo/issues/$number/reactions/$id"
                }
                val err = if (deletePath != null) RustBridge.deleteJson(host, token, deletePath)
                else context.getString(R.string.error_reaction_id_missing)
                if (err == null) {
                    IssueReactionStore.remove(context, key)
                    updateReaction(comment, content, delta = -1, mine = false)
                } else {
                    toast(context.getString(R.string.error_remove_reaction_failed, context.engineErrorOrRaw(err)))
                }
            } else {
                val json = RustBridge.postJson(host, token, path, "{\"content\":\"$content\"}")
                if (json != null && !json.startsWith("ERROR:")) {
                    val id = runCatching { org.json.JSONObject(json).optLong("id") }.getOrDefault(0L)
                    if (id > 0) IssueReactionStore.put(context, key, id)
                    updateReaction(comment, content, delta = 1, mine = true)
                } else {
                    toast(context.getString(R.string.error_add_reaction_failed))
                }
            }
            reactionsBusy[key] = false
        }
    }

    /** 勾选任务清单 / 改错别字：GitHub 没有「只改一个勾」的接口，必须 PATCH 整段正文 */
    fun patchCommentBodyRemote(comment: CommentItem, newBody: String) {
        scope.launch {
            val err = RustBridge.updateIssueComment(host, token, owner, repo, comment.id, newBody)
            if (err == null) {
                entries = entries.map { e ->
                    if (e is TimelineEntry.Comment && e.comment.id == comment.id) {
                        TimelineEntry.Comment(comment.copy(body = newBody, isEdited = true))
                    } else {
                        e
                    }
                }
            } else {
                toast(context.getString(R.string.error_update_comment_failed, context.engineErrorOrRaw(err)))
            }
        }
    }

    fun patchIssueBodyRemote(newBody: String) {
        scope.launch {
            val err = RustBridge.updateIssueBody(host, token, owner, repo, number, newBody)
            if (err == null) {
                detail = detail?.copy(body = newBody)
                bodyHtml = null
            } else {
                toast(context.getString(R.string.error_update_body_failed, context.engineErrorOrRaw(err)))
            }
        }
    }

    /** 提交评论（或保存编辑） / 关闭并评论 */
    fun submit(text: String, closeAs: String?) {
        if (submitting) return
        val target = editing
        val body = text.trim()
        if (body.isEmpty() && closeAs == null) return
        if (target != null && body.isEmpty()) {
            toast(context.getString(R.string.error_body_empty))
            return
        }
        submitting = true
        scope.launch {
            if (target != null) {
                // 编辑态：先保存评论正文，再（可选）关闭
                val err = RustBridge.updateIssueComment(host, token, owner, repo, target.id, body)
                if (err == null) {
                    entries = entries.map { e ->
                        if (e is TimelineEntry.Comment && e.comment.id == target.id) {
                            TimelineEntry.Comment(target.copy(body = body, isEdited = true))
                        } else {
                            e
                        }
                    }
                    editing = null
                    draft = ""
                    toast(context.getString(R.string.toast_changes_saved))
                } else {
                    toast(context.getString(R.string.error_save_failed, context.engineErrorOrRaw(err)))
                    submitting = false
                    return@launch
                }
            } else if (body.isNotEmpty()) {
                val err = RustBridge.createIssueComment(host, token, owner, repo, number, body)
                if (err == null) {
                    val newComment = CommentItem(
                        id = System.currentTimeMillis(),
                        author = login,
                        avatarUrl = null,
                        body = body,
                        createdAt = java.time.Instant.now().toString(),
                        authorAssociation = null,
                        reactions = emptyList(),
                        isIssueAuthor = detail?.author == login,
                    )
                    entries = entries + TimelineEntry.Comment(newComment)
                    draft = ""
                    previewTab = false
                    pendingScrollToEnd = true
                } else {
                    toast(context.getString(R.string.error_comment_failed, context.engineErrorOrRaw(err)))
                }
            }
            if (closeAs != null) {
                val err = RustBridge.updateIssueState(host, token, owner, repo, number, "closed", closeAs)
                if (err == null) {
                    detail = detail?.copy(state = "closed", stateReason = closeAs)
                    entries = entries + TimelineEntry.Event(
                        kind = "closed",
                        actor = login,
                        // 原来是「已解析串 + 已解析串」的拼接 —— 既让状态里存了文案（语言切换后不更新），
                        // 又拼不出英文语序。改成「key + 参数」（模块的 BrowseText）后两者一起解决；
                        // 时间线事件是独占键（B5c 起字符串在模块自己的 res 里），由模块解析。
                        text = BrowseText(
                            if (closeAs == "not_planned") {
                                BrowseOwnedKey.TIMELINE_CLOSED_NOT_PLANNED
                            } else {
                                BrowseOwnedKey.TIMELINE_CLOSED_COMPLETED
                            },
                            listOf(login),
                        ),
                        createdAt = java.time.Instant.now().toString(),
                    )
                } else {
                    toast(context.getString(R.string.error_close_failed, context.engineErrorOrRaw(err)))
                }
            }
            submitting = false
        }
    }

    fun reopen() {
        scope.launch {
            val err = RustBridge.updateIssueState(host, token, owner, repo, number, "open", "reopened")
            if (err == null) {
                detail = detail?.copy(state = "open", stateReason = "reopened")
                entries = entries + TimelineEntry.Event(
                    kind = "reopened",
                    actor = login,
                    text = BrowseText(BrowseOwnedKey.TIMELINE_REOPENED, listOf(login)),
                    createdAt = java.time.Instant.now().toString(),
                )
            } else {
                toast(context.getString(R.string.error_reopen_failed, context.engineErrorOrRaw(err)))
            }
        }
    }

    // 写入口注回模块（可空 = 只读；标准版这里给全）。
    val actions = object : IssueDetailActions {
        override fun toggleReaction(comment: CommentItem?, content: String) =
            toggleReactionRemote(comment, content)

        override fun toggleTask(comment: CommentItem?, task: MdBlock.Task) {
            if (comment == null) {
                patchIssueBodyRemote(toggleTaskLine(detail?.body.orEmpty(), task.line, !task.checked))
            } else {
                patchCommentBodyRemote(comment, toggleTaskLine(comment.body, task.line, !task.checked))
            }
        }

        override fun editComment(comment: CommentItem) {
            editing = comment
            draft = comment.body
            previewTab = false
            pendingScrollToEnd = false
        }

        override fun deleteComment(comment: CommentItem) {
            deleting = comment
        }
    }

    IssueDetailContent(
        view = IssueDetailView(
            number = number,
            repoFullName = "$owner/$repo",
            issueUrl = issueUrl,
            detail = detail,
            entries = entries,
            loading = loading,
            viewer = login,
            bodyHtml = bodyHtml,
            linkBase = MarkdownLinkBase("https://$host", owner, repo),
            reactionsBusy = reactionsBusy.values.any { it },
        ),
        onBack = onBack,
        // 悬浮栏可见时列表尾部要让位（与拆之前的 BranchbaseLazyColumn 同一口径）
        listBottomPadding = barAwareBottomPadding(12.dp, LocalFloatingBarReservedHeight.current),
        scrollToEnd = pendingScrollToEnd,
        onScrollToEndHandled = { pendingScrollToEnd = false },
        actions = actions,
        // 主帖富文本：分支传空串 = 用 HEAD 兜底（这里拿不到仓库默认分支，
        // 写死 "main" 会让默认分支是 master 的仓库图片/相对链接全 404）
        richBody = { html ->
            ReadmeWebView(
                html, host, owner, repo, "", login, token,
                onLinkClick = {},
                pageKey = PAGE_ISSUE,
            )
        },
        composer = {
            CommentComposer(
                draft = draft,
                onDraft = { draft = it },
                previewTab = previewTab,
                onPreviewTab = { previewTab = it },
                submitting = submitting,
                issueClosed = detail?.isOpen == false,
                closeMenu = closeMenu,
                onCloseMenu = { closeMenu = it },
                onComment = { submit(draft, null) },
                onCommentAndClose = { reason -> submit(draft, reason) },
                onReopen = { reopen() },
                editingAuthor = editing?.author,
                onCancelEdit = { cancelEdit() },
            )
        },
    )

    // 删除确认（不可逆操作 → 二次确认）
    deleting?.let { target ->
        DeleteCommentDialog(
            commentId = target.id,
            onDismiss = { deleting = null },
            onConfirm = { id ->
                deleting = null
                scope.launch {
                    val err = RustBridge.deleteIssueComment(host, token, owner, repo, id)
                    if (err == null) {
                        entries = entries.filterNot { e -> e is TimelineEntry.Comment && e.comment.id == id }
                        if (editing?.id == id) {
                            editing = null
                            draft = ""
                        }
                        toast(context.getString(R.string.toast_comment_deleted))
                    } else {
                        toast(context.getString(R.string.error_delete_failed, context.engineErrorOrRaw(err)))
                    }
                }
            },
        )
    }
}

/**
 * 删除评论的二次确认。
 *
 * 没有内联在调用处的原因：AlertDialog 必须是独立节点，
 * 且删除是**不可逆的远端操作** —— 入口（⋮ 菜单）与确认（弹窗）分开写，
 * 避免以后有人在菜单项里直接发请求。
 */
@Composable
private fun DeleteCommentDialog(
    commentId: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.confirm_delete_comment_title), fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                stringResource(R.string.confirm_delete_comment_body),
                fontSize = 13.sp,
                color = Primer.TextSecondary,
            )
        },
        confirmButton = {
            Text(
                stringResource(R.string.action_delete),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.Red500,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onConfirm(commentId) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        },
        dismissButton = {
            Text(
                stringResource(R.string.action_cancel),
                fontSize = 13.sp,
                color = Primer.TextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onDismiss() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        },
    )
}

// ───────────────────────────────── 吸底输入器 ─────────────────────────────────

@Composable
private fun CommentComposer(
    draft: String,
    onDraft: (String) -> Unit,
    previewTab: Boolean,
    onPreviewTab: (Boolean) -> Unit,
    submitting: Boolean,
    issueClosed: Boolean,
    closeMenu: Boolean,
    onCloseMenu: (Boolean) -> Unit,
    onComment: () -> Unit,
    onCommentAndClose: (String) -> Unit,
    onReopen: () -> Unit,
    /** 非 null = 正在编辑该用户的评论（主按钮变「保存修改」，并提供取消入口） */
    editingAuthor: String?,
    onCancelEdit: () -> Unit,
) {
    val editing = editingAuthor != null
    Column(
        Modifier
            .fillMaxWidth()
            .background(Primer.BackgroundPrimary)
            .border(1.dp, Primer.Gray150)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // 编辑态提示：不显式说明的话，用户会以为自己在发新评论
        if (editing) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Primer.Blue500.copy(alpha = 0.08f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.label_editing_comment, editingAuthor),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue600,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.action_cancel_edit),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.Blue500,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onCancelEdit() }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        // 写 / 预览
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Primer.Gray150)
                    .padding(2.dp),
            ) {
                ComposerTab(stringResource(R.string.tab_write), !previewTab) { onPreviewTab(false) }
                ComposerTab(stringResource(R.string.label_preview), previewTab) { onPreviewTab(true) }
            }
            Spacer(Modifier.weight(1f))
            if (issueClosed) {
                Text(
                    stringResource(R.string.action_reopen),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onReopen() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))

        if (previewTab) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp, max = 220.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .border(1.dp, Primer.Gray200, RoundedCornerShape(9.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                if (draft.isBlank()) {
                    Text(stringResource(R.string.state_preview_empty), fontSize = 12.5.sp, color = Primer.TextTertiary)
                } else {
                    MarkdownBody(draft)
                }
            }
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp, max = 160.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .border(1.dp, Primer.Gray200, RoundedCornerShape(9.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                if (draft.isEmpty()) {
                    Text(stringResource(R.string.hint_leave_comment), fontSize = 13.sp, color = Primer.TextTertiary)
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraft,
                    textStyle = themedTextStyle(fontSize = 13.sp, color = Primer.TextPrimary),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Primer.Blue500),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        // Markdown 工具栏
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            MdTool("B", stringResource(R.string.md_bold)) { onDraft(wrap(draft, "**", "**")) }
            MdTool("I", stringResource(R.string.md_italic)) { onDraft(wrap(draft, "*", "*")) }
            MdTool("</>", stringResource(R.string.nav_code)) { onDraft(wrap(draft, "`", "`")) }
            MdTool("≡", stringResource(R.string.md_list)) { onDraft("$draft\n- ") }
            MdTool("☑", stringResource(R.string.nav_tasks)) { onDraft("$draft\n- [ ] ") }
            MdTool("❝", stringResource(R.string.md_quote)) { onDraft("$draft\n> ") }
            MdTool("@", stringResource(R.string.md_mention)) { onDraft("$draft@") }
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.label_markdown_supported), fontSize = 11.sp, color = Primer.TextTertiary)
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .border(1.dp, Primer.Gray200, RoundedCornerShape(9.dp))
                        .clickable(enabled = !issueClosed && !editing) { onCloseMenu(true) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        when {
                            editing -> stringResource(R.string.state_editing)
                            issueClosed -> stringResource(R.string.state_closed)
                            else -> stringResource(R.string.action_close_and_comment)
                        },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (issueClosed || editing) Primer.TextTertiary else Primer.TextPrimary,
                    )
                }
                DropdownMenu(expanded = closeMenu, onDismissRequest = { onCloseMenu(false) }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_close_comment_completed), fontSize = 13.sp) },
                        onClick = { onCloseMenu(false); onCommentAndClose("completed") },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_close_comment_not_planned), fontSize = 13.sp) },
                        onClick = { onCloseMenu(false); onCommentAndClose("not_planned") },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_comment_only), fontSize = 13.sp) },
                        onClick = { onCloseMenu(false); onComment() },
                    )
                }
            }
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (draft.isBlank() || submitting) Primer.Gray300 else Primer.Blue500)
                    .clickable(enabled = draft.isNotBlank() && !submitting) { onComment() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (submitting) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                } else {
                    Icon(BranchbaseIcons.Filled.Send, null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    if (editing) stringResource(R.string.action_save_changes) else stringResource(R.string.action_comment),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun ComposerTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) Primer.TextPrimary else Primer.TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Primer.BackgroundPrimary else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 3.dp),
    )
}

@Composable
private fun MdTool(label: String, desc: String, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = Primer.IconPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp),
    )
}

private fun wrap(text: String, prefix: String, suffix: String): String = "$prefix$text$suffix"

/**
 * 把「我点过的反应」从本地登记表补回模型。
 *
 * 网络响应只能给计数，给不了「哪个是我」；本地登记表（[IssueReactionStore]）在
 * 添加反应时记下了 reaction id，这里按同一个键把 `mine` 标回来，
 * 否则每次重新进页面，自己点过的反应都会显示成未选中。
 */
private fun hydrateMine(
    context: Context,
    entries: List<TimelineEntry>,
    keyPrefix: String,
): List<TimelineEntry> = entries.map { e ->
    if (e !is TimelineEntry.Comment) return@map e
    val updated = e.comment.reactions.map { r ->
        r.copy(mine = IssueReactionStore.isMine(context, "$keyPrefix:c${e.comment.id}:${r.content}"))
    }
    TimelineEntry.Comment(e.comment.copy(reactions = updated))
}
