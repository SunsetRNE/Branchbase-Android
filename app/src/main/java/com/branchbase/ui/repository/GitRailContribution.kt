package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.rail.RailAction
import com.branchbase.uikit.rail.RailBadge
import com.branchbase.uikit.rail.RailComponent
import com.branchbase.uikit.rail.RailContribution
import com.branchbase.uikit.rail.RailFixedItem
import com.branchbase.uikit.rail.RailMoreEntry
import com.branchbase.uikit.rail.RailSheetScope
import com.branchbase.uikit.rail.RailSubPage
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.cardShadow
import kotlinx.coroutines.delay

/**
 * Git 宿主在当前页的侧栏声明（**契约见 `docs/specs/side-rail-design.md` §6.2.1**）。
 *
 * 返回 `null` = 这个宿主此刻不在场：不在仓库页 / 页面不活跃。
 * **提交模式不再决定在场**（484 §6）：不是「本地仓库（Git）」模式时侧栏照样声明，
 * 只是条目**全部置灰**并如实给原因（`rail_git_mode_off`）—— 功能关掉不等于消失。
 * **写权限不门控**（§5.3）：无写权限时侧栏仍然出现，只是写动作给提示与补全出口。
 *
 * 根层宿主把返回值并进 `contributions`（翻译在前、Git 在后）。
 *
 * 另外两个**根层覆盖物**也在这里渲染（与侧栏同层，所以走同一条让位线、盖得住悬浮底栏）：
 * [GitRailOverlays] —— 提示条（反馈 + 一枚主动作）与推送链路的确认 / 改名弹窗。
 */
@Composable
fun GitRailContribution(host: GitRailHost): RailContribution? {
    GitRailOverlays(host)
    val page = host.page ?: return null
    if (!page.active) return null

    val context = LocalContext.current
    val localGit = rememberLocalRepoGitState(page.owner, page.repo, page.refreshTick)
    val dir = remember(page.owner, page.repo) { localRepoDir(context, page.owner, page.repo) }

    // 提交模式这一条**只决定置灰**，不再决定在场（484 §6）；门控仍只在这一处调用。
    val localMode = showGitRail(page.mode, page.relation)
    val modeOffNote = stringResource(R.string.rail_git_mode_off)
    val repoMissingNote = stringResource(R.string.state_local_repo_missing)

    // 回调一律从**最新**的上下文取（`host.latestPage` 不是 state：页面每次重组都重报，
    // 写 state 会让根层失效 → `content()` 重跑 → 页面再重组，帧帧循环）。声明字段读 `page`
    // （只有摘要变了才会换）；这里的闭包**调用时**才去取上下文，所以永远不旧。
    fun latest(block: (GitRailPage) -> Unit) {
        host.latestPage?.let(block)
    }

    /** 取最新上下文里的一个无参回调：声明时按最新上下文判空（保留「null = 不画那枚出口」），调用时再取。 */
    fun latestUnit(pick: (GitRailPage) -> (() -> Unit)?): (() -> Unit)? =
        if (host.latestPage?.let(pick) == null) null else { { latest { p -> pick(p)?.invoke() } } }

    /** 同上，带一个参数。 */
    fun <A> latestArg(pick: (GitRailPage) -> ((A) -> Unit)?): ((A) -> Unit)? =
        if (host.latestPage?.let(pick) == null) null else { a -> latest { p -> pick(p)?.invoke(a) } }

    // 需要远端写权限的出口统一过一道门：有权限直接走，没有就给「提示 + 复刻补全出口」。
    // 只读 / 本地出口（拉取 · 对比 · 加深 · 合并远端 · reset --hard origin · 本地提交）不过这道门。
    val write: ((GitRailPage) -> (() -> Unit)?) -> (() -> Unit)? = { pick ->
        if (host.latestPage?.let(pick) == null) {
            null
        } else {
            { latest { p -> pick(p)?.let { action -> host.requireWrite(p, context, action) } } }
        }
    }

    val panel: @Composable RailSheetScope.(GitPanelKind, (GitPanelKind) -> Unit) -> Unit = { kind, onSelect ->
        GitPanelContent(
            kind = kind,
            onSelect = onSelect,
            git = localGit,
            refreshTick = page.refreshTick,
            host = page.host,
            token = page.token,
            owner = page.owner,
            repo = page.repo,
            onRefresh = { latest { it.onRefresh() } },
            onOpenSync = { latest { it.onOpenLocalSync() } },
            onOpenBranches = write { it.onOpenBranchManage },
            onDeepen = latestUnit { it.onDeepen },
            onOpenDiff = latestArg { it.onOpenDiff },
            onOpenCommitDiff = latestArg { it.onOpenCommitDiff },
            onMerge = write { it.onMerge },
            onResumeMerge = latestUnit { it.onResumeMerge },
            onAbortMerge = latestUnit { it.onAbortMerge },
            onCommit = { latest { it.onCommit() } },
            onUndo = write { it.onUndo },
            onUpstream = write { it.onUpstream },
            upstream = page.upstream,
            filePath = page.filePath,
            height = availableHeight,
        )
    }

    // ── ② 组件段：按规则增减，不写 `when (页面类型)` ──────────────────────────
    // 提交图 / 引用树是仓库级组件（只要 owner/repo）→ 所有仓库页都声明；
    // 工作区要本地工作区（localGit.exists）；文件历史要文件上下文（filePath）。
    // 484：三个基础组件**恒声明**，不可用只置灰 + 给原因（缺席不留痕 → 改为「在场但如实置灰」）。
    val components = buildList {
        add(
            RailComponent(
                id = GIT_RAIL_WORKSPACE_ID,
                icon = BranchbaseIcons.Filled.Folder,
                label = stringResource(R.string.label_git_workspace),
                tone = TintRole.WARNING,
                available = localMode && localGit.exists,
                unavailableNote = when {
                    !localMode -> modeOffNote
                    !localGit.exists -> repoMissingNote
                    else -> ""
                },
                content = { panel(GitPanelKind.Workspace) { } },
            ),
        )
        add(
            RailComponent(
                id = "git.graph",
                icon = BranchbaseIcons.Filled.History,
                label = stringResource(R.string.label_git_graph),
                tone = TintRole.DONE,
                available = localMode,
                unavailableNote = if (localMode) "" else modeOffNote,
                // 提交图顶部那行「工作区」虚节点的去处：同一组件页里的子页（父组件保持选中），
                // 不做「点了没反应」的死行。工作区此刻不可用时不给这一行（那会是死行）。
                subs = if (localMode && localGit.exists) {
                    listOf(
                        RailSubPage(
                            id = GIT_RAIL_WORKSPACE_ID,
                            title = stringResource(R.string.label_git_workspace),
                            content = { panel(GitPanelKind.Workspace) { } },
                        ),
                    )
                } else {
                    emptyList()
                },
                content = {
                    panel(GitPanelKind.Graph) { kind ->
                        if (kind == GitPanelKind.Workspace) openSub(GIT_RAIL_WORKSPACE_ID)
                    }
                },
            ),
        )
        add(
            RailComponent(
                id = "git.refs",
                icon = BranchbaseIcons.Filled.AccountTree,
                label = stringResource(R.string.label_git_refs),
                tone = TintRole.SUCCESS,
                available = localMode,
                unavailableNote = if (localMode) "" else modeOffNote,
                content = { panel(GitPanelKind.Refs) { } },
            ),
        )
        if (page.filePath != null) {
            add(
                RailComponent(
                    id = "git.filehistory",
                    icon = BranchbaseIcons.Filled.Description,
                    label = stringResource(R.string.label_git_file_history),
                    tone = TintRole.ACCENT,
                    available = localMode,
                    unavailableNote = if (localMode) "" else modeOffNote,
                    content = { panel(GitPanelKind.FileHistory) { } },
                ),
            )
        }
    }

    // ── ③ 动作段：分支切换 / 刷新 / 拉取 / 推送 / 提交（+ 宿主级的「更多」） ─────
    //
    // 前两枚是**页面级动作**，从顶部栏挪过来的：分支切换（顶栏的分支胶囊 → 这里开同一个
    // [BranchSwitchDialog]）与刷新（顶栏的刷新按钮 → 强制刷新，先清缓存再重载）。它们不依赖本地
    // 仓库模式，所以**所有仓库页签都照常可点**。页面没给落点就不声明（文件页没有分支切换弹层）。
    val branchSwitch = latestUnit { it.onOpenBranchSwitch }
    val actions = listOfNotNull(
        branchSwitch?.let { onSwitch ->
            RailAction(
                id = "branch-switch",
                icon = BranchbaseIcons.AutoMirrored.Filled.CallSplit,
                label = stringResource(R.string.action_switch_branch),
                tone = TintRole.NEUTRAL,
                onClick = onSwitch,
            )
        },
        RailAction(
            id = "refresh",
            // 不用 `Filled.Refresh`：翻译宿主那枚固定槽位「重试」就是它，同一条轨上两枚同图标会读成同一个入口
            // （§7.9 第 1 条「全轨图标唯一」）。`Sync` 是「更多」里那条刷新原本的图标。
            icon = BranchbaseIcons.Filled.Sync,
            label = stringResource(R.string.action_refresh),
            tone = TintRole.NEUTRAL,
            onClick = { latest { it.onForceRefresh() } },
        ),
        RailAction(
            id = "pull",
            icon = BranchbaseIcons.Filled.Download,
            label = stringResource(R.string.action_pull),
            tone = TintRole.ACCENT,
            enabled = localMode && localGit.exists,
            unavailableReason = when {
                !localMode -> modeOffNote
                !localGit.exists -> repoMissingNote
                else -> ""
            },
            onClick = {
                // 分叉态：不静默置灰，按下直接进既有的分叉决策页（§7.8 第 2 条）
                latest { p ->
                    if (localGit.diverged) p.onOpenForkDecision() else host.pull(p, context, dir, p.repo)
                }
            },
        ),
        RailAction(
            id = "push",
            icon = BranchbaseIcons.Filled.Upload,
            label = stringResource(R.string.action_push),
            tone = TintRole.SUCCESS,
            enabled = localMode && localGit.exists &&
                (localGit.diverged || localGit.ahead > 0 || !localGit.hasUpstream),
            unavailableReason = when {
                !localMode -> modeOffNote
                !localGit.exists -> repoMissingNote
                else -> stringResource(R.string.state_nothing_to_push)
            },
            onClick = {
                latest { p ->
                    if (localGit.diverged) p.onOpenForkDecision()
                    else host.startPush(p, context, dir, localGit.branch, p.repo)
                }
            },
            // 二级展开（set-upstream / reset --hard origin / 合并远端分支 / 加深历史）由容器挂在
            // 长按与无障碍自定义动作上（`secondary` 非空时容器自己开菜单，**不会**调 `onLongClick` ——
            // 那里原先有一条永远打不出来的日志，已删）。
            secondaryLabel = stringResource(R.string.rail_push_secondary),
            secondary = listOfNotNull(
                RailMoreEntry(
                    id = "set-upstream",
                    icon = BranchbaseIcons.Filled.CloudDone,
                    label = stringResource(R.string.action_set_upstream),
                    tone = TintRole.SUCCESS,
                    enabled = localMode && localGit.exists,
                    unavailableReason = when {
                        !localMode -> modeOffNote
                        !localGit.exists -> repoMissingNote
                        else -> ""
                    },
                    onClick = { latest { p -> host.requireWrite(p, context, p.onOpenUpstreamSetup) } },
                ),
                RailMoreEntry(
                    id = "reset-hard-origin",
                    icon = BranchbaseIcons.Filled.SwapHoriz,
                    label = stringResource(R.string.label_discard_align_remote, localGit.branch),
                    tone = TintRole.DANGER,
                    enabled = localMode && localGit.exists,
                    unavailableReason = when {
                        !localMode -> modeOffNote
                        !localGit.exists -> repoMissingNote
                        else -> ""
                    },
                    // 后果在既有的分叉决策页里二次确认（放弃本地 = reset --hard origin/{branch}）
                    onClick = { latest { it.onOpenForkDecision() } },
                ),
                // 宿主没接这个出口（`onMerge` / `onDeepen` 为 null）时**干脆不声明这一枚** ——
                // 一枚永远点不动的条目比没有更糟
                if (page.onMerge != null) {
                    RailMoreEntry(
                        id = "merge-remote",
                        icon = BranchbaseIcons.Filled.Merge,
                        label = stringResource(R.string.action_merge_remote_short),
                        tone = TintRole.DONE,
                        enabled = localMode && localGit.exists,
                        unavailableReason = when {
                            !localMode -> modeOffNote
                            !localGit.exists -> repoMissingNote
                            else -> ""
                        },
                        onClick = { latest { p -> p.onMerge?.let { host.requireWrite(p, context, it) } } },
                    )
                } else null,
                if (page.onDeepen != null) {
                    RailMoreEntry(
                        id = "deepen",
                        icon = BranchbaseIcons.Filled.ExpandMore,
                        label = stringResource(R.string.action_deepen_history),
                        tone = TintRole.NEUTRAL,
                        enabled = localMode && localGit.exists,
                        unavailableReason = when {
                            !localMode -> modeOffNote
                            !localGit.exists -> repoMissingNote
                            else -> ""
                        },
                        onClick = { latest { it.onDeepen?.invoke() } },
                    )
                } else null,
            ),
        ),
        RailAction(
            id = "commit",
            icon = BranchbaseIcons.Filled.Commit,
            label = stringResource(R.string.action_commit),
            tone = TintRole.WARNING,
            // 本地提交不受远端写权限影响 —— 不弹权限提示（§5.3.2）
            enabled = localMode && localGit.exists && localGit.dirty.isNotEmpty() && !localGit.merging,
            unavailableReason = when {
                !localMode -> modeOffNote
                !localGit.exists -> repoMissingNote
                localGit.merging -> stringResource(R.string.state_merging_in_panel, localGit.mergeConflicts)
                else -> stringResource(R.string.error_nothing_to_commit)
            },
            // 只是入口：后果弹窗 → StageCommitScreen（不直发）
            onClick = { latest { it.onCommit() } },
        ),
    )

    // 「更多」：分支管理 / 对比分支 / 文件页编辑。**不再放与推送重复的条目**（§5.2.1）。
    // 这几枚走的是 GitHub API / 页面本身，**不依赖本地仓库模式** —— 模式不是本地仓库时照常可点
    // （484：只有真正依赖本地 git 的条目才置灰）。
    // 「刷新」原先在这里，现在**挪进动作段**（顶栏的刷新按钮挪到导轨后的落点）：同一件事只摆一处。
    val more = buildList {
        add(
            RailMoreEntry(
                id = "branch-manage",
                icon = BranchbaseIcons.AutoMirrored.Filled.CallMerge,
                label = stringResource(R.string.nav_branch_manage),
                tone = TintRole.DONE,
                onClick = { latest { p -> host.requireWrite(p, context, p.onOpenBranchManage) } },
            ),
        )
        page.otherBranch?.let { other ->
            add(
                RailMoreEntry(
                    id = "compare",
                    icon = BranchbaseIcons.Filled.CompareArrows,
                    label = stringResource(R.string.action_compare_branches),
                    tone = TintRole.ACCENT,
                    onClick = { latest { p -> p.onOpenCompare(p.defaultBranch, other) } },
                ),
            )
        }
        if (page.onEditFile != null) {
            add(
                RailMoreEntry(
                    id = "edit",
                    icon = BranchbaseIcons.Filled.Edit,
                    label = stringResource(R.string.action_edit),
                    tone = TintRole.NEUTRAL,
                    onClick = { latest { p -> p.onEditFile?.let { host.requireWrite(p, context, it) } } },
                ),
            )
        }
    }

    // ── ① 握柄段：状态牌（分支 · 改动数 · 领先 / 落后）+ 提交模式那句 ──────────
    val modeLabel = page.mode?.let { stringResource(it.labelRes) } ?: stringResource(R.string.state_not_set)
    val branchLabel = localGit.branch.ifBlank { stringResource(R.string.label_default_branch) }
    val statusLine = stringResource(
        R.string.cd_git_status_capsule,
        branchLabel,
        localGit.dirtyCount,
        localGit.ahead,
        localGit.behind,
    )
    val modeLine = stringResource(R.string.cd_current_commit_mode, modeLabel)
    // 语义色按优先级（484 §5）：合并中 / 分叉 → DANGER；有改动 → WARNING；领先 → ACCENT；
    // 干净同步 → SUCCESS；**不是本地仓库模式 / 本地仓库不存在 → NEUTRAL（置灰）**，它盖过上面四档。
    val statusTone = when {
        !localMode || !localGit.exists -> TintRole.NEUTRAL
        localGit.merging || localGit.diverged -> TintRole.DANGER
        localGit.dirtyCount > 0 -> TintRole.WARNING
        localGit.ahead > 0 -> TintRole.ACCENT
        else -> TintRole.SUCCESS
    }
    // 角标与握柄徽标跟着「置灰」一起收口：模式不是本地仓库时状态牌整枚是灰的，不该再挂一个橙色数
    val statusBadge = when {
        !localMode || !localGit.exists -> ""
        localGit.dirtyCount > 0 -> localGit.dirtyCount.toString()
        localGit.ahead > 0 -> localGit.ahead.toString()
        else -> ""
    }
    val fixed = listOf(
        RailFixedItem.Status(
            id = "git.status",
            icon = BranchbaseIcons.AutoMirrored.Filled.CallSplit,
            label = branchLabel,
            tone = statusTone,
            badge = statusBadge,
            description = "$statusLine · $modeLine",
            lines = listOf(statusLine, modeLine),
            actionLabel = stringResource(R.string.rail_status_switch_commit_mode),
            actionIcon = BranchbaseIcons.Filled.Settings,
            onAction = { latest { it.onPickMode() } },
        ),
    )

    val badges = if (localMode && localGit.dirtyCount > 0) {
        listOf(
            RailBadge(
                id = "git.dirty",
                tone = TintRole.WARNING,
                description = stringResource(R.string.cd_git_dirty_badge, localGit.dirtyCount),
            ),
        )
    } else {
        emptyList()
    }

    return RailContribution(
        hostId = "git",
        pageToken = page.pageToken,
        fixed = fixed,
        components = components,
        actions = actions,
        more = more,
        badges = badges,
    )
}

/** 根层覆盖物：提示条 + 「组织禁用复刻」的原因弹层 + 推送链路的两个弹窗。 */
@Composable
private fun GitRailOverlays(host: GitRailHost) {
    val hint = host.hint
    if (hint != null) {
        LaunchedEffect(hint) {
            val ms = hint.autoDismissMs
            if (ms != null) {
                delay(ms)
                host.dismissHint()
            }
        }
        GitRailHintBar(hint = hint, onDismiss = host::dismissHint)
    }
    val disabled = host.disabledReason
    if (disabled != null) {
        AlertDialog(
            onDismissRequest = host::dismissDisabled,
            title = { Text(stringResource(R.string.state_fork_disabled)) },
            text = { Text(disabled) },
            confirmButton = {
                TextButton(onClick = host::dismissDisabled) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    host.pushFlow?.let { GitRailPushDialogs(it) }
}

/** 提示条与侧栏 / 组件页之间的留白（具名，不散落数字）。 */
private val HintGap = 12.dp

/**
 * 根层提示条：一句原因 + 可选的一枚主动作，点一下收起。
 *
 * 让位读根层那份 [LocalFloatingBarReservedHeight]（与侧栏 / 组件页同一条让位线，**不写死 dp**）。
 * 覆盖层的容器不挂指针（只有提示条本身可点），不会吃掉正文的触摸。
 */
@Composable
private fun GitRailHintBar(hint: GitRailHint, onDismiss: () -> Unit) {
    val reserved = LocalFloatingBarReservedHeight.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
            .padding(bottom = reserved + HintGap),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .cardShadow(level = CardShadowLevel.Float, shape = shape)
                .clip(shape)
                .background(Primer.Gray900)
                .clickable(onClick = onDismiss)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                hint.text,
                fontSize = 12.5.sp,
                color = Primer.OnEmphasis,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val actionLabel = hint.actionLabel
            val onAction = hint.onAction
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onAction) {
                    Text(actionLabel, fontSize = 12.5.sp, color = Primer.Blue400)
                }
            }
        }
    }
}
