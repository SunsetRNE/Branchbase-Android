package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.ui.log.Logger
import com.branchbase.ui.theme.LocalIsDarkTheme
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.cardShadow
import com.branchbase.ui.theme.CardShadowLevel

/**
 * Git 工作台 —— **贴底抽屉**（2026-11-29 定版，`git-mode-design.md` D-s）。
 *
 * 取代原来的气泡三档面板：
 *
 * ```
 * 收起（贴底胶囊：分支 · 改动数）
 *   └─ 点胶囊 ──► 抽屉（状态卡 / 四段 / 4 枚动作条），抓握条可拖 半屏 ⇄ 全屏
 * ```
 *
 * **仍然不跳页面**：D-a 反对的是「全屏工作台页」，这里改的是载体 —— 抽屉是浮层。
 * 两档的**内容区固定高**（由抽屉高度减掉固定部分得到），取数不改变尺寸（§3.5）。
 *
 * 与旧面板的分工差别（写在这里免得再来一遍）：
 * - 「提交模式」不再是一条动作 —— 它进头部徽标；
 * - 「工作区」不再是一条动作 —— 它成了默认分段；
 * - 「刷新」进状态卡右侧；
 * - 剩下的宿主动作进底部 4 枚动作条，第 4 枚固定是「更多」。
 *
 * @param content 分段内容槽：宿主传 `GitPanelContent(kind, height = h, …)`，
 *   高度由本组件给（半屏 / 全屏各一个固定值），宿主不要自己写死。
 */
@Composable
fun GitWorkbenchSheet(
    stage: GitPanelStage,
    onStageChange: (GitPanelStage) -> Unit,
    git: LocalRepoGitState,
    subtitle: String,
    modeLabel: String,
    onOpenMode: () -> Unit,
    onRefresh: () -> Unit,
    actions: List<GitBubbleAction>,
    more: List<GitBubbleAction> = emptyList(),
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    content: @Composable (kind: GitPanelKind, height: Dp) -> Unit,
) {
    val openKind = (stage as? GitPanelStage.Expanded)?.kind
    Box(modifier.fillMaxSize()) {
        if (openKind == null) {
            DockPill(
                git = git,
                onClick = { onStageChange(GitPanelStage.Expanded(GitPanelKind.Workspace)) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInset + 12.dp),
            )
        } else {
            val scrim = remember { MutableInteractionSource() }
            val dark = LocalIsDarkTheme.current
            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (dark) Color.Black.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.28f))
                    .clickable(interactionSource = scrim, indication = null) {
                        onStageChange(GitPanelStage.Collapsed)
                    },
            )
            WorkbenchSheet(
                kind = openKind,
                onTab = { onStageChange(GitPanelStage.Expanded(it)) },
                onClose = { onStageChange(GitPanelStage.Collapsed) },
                git = git,
                subtitle = subtitle,
                modeLabel = modeLabel,
                onOpenMode = onOpenMode,
                onRefresh = onRefresh,
                actions = actions,
                more = more,
                bottomInset = bottomInset,
                content = content,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** 收起态：贴底胶囊（分支 · 改动数）。原来是一枚只带数字的圆球。 */
@Composable
private fun DockPill(git: LocalRepoGitState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .cardShadow(level = CardShadowLevel.Float, shape = RoundedCornerShape(999.dp))
            .clip(RoundedCornerShape(999.dp))
            .background(Primer.BackgroundPrimary)
            .border(1.dp, Primer.Border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.CallSplit,
            contentDescription = null,
            tint = Primer.TextSecondary,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            git.branch.ifBlank { stringResource(R.string.label_default_branch) },
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.TextPrimary,
            maxLines = 1,
        )
        if (git.dirtyCount > 0) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(6.dp).clip(CircleShape).background(Primer.Orange500))
            Spacer(Modifier.width(4.dp))
            Text(
                git.dirtyCount.toString(),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextSecondary,
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.Filled.KeyboardArrowUp,
            contentDescription = stringResource(R.string.action_open_workbench),
            tint = Primer.TextTertiary,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun WorkbenchSheet(
    kind: GitPanelKind,
    onTab: (GitPanelKind) -> Unit,
    onClose: () -> Unit,
    git: LocalRepoGitState,
    subtitle: String,
    modeLabel: String,
    onOpenMode: () -> Unit,
    onRefresh: () -> Unit,
    actions: List<GitBubbleAction>,
    more: List<GitBubbleAction>,
    bottomInset: Dp,
    content: @Composable (kind: GitPanelKind, height: Dp) -> Unit,
    modifier: Modifier = Modifier,
) {
    var full by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf(0f) }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val sheetHeight: Dp = maxHeight * (if (full) 0.94f else 0.70f)
        // 手势条大约 24dp：算在「固定部分」里，否则内容区会把动作条顶出抽屉底边（被裁剪）
        Column(
            Modifier
                .fillMaxWidth()
                .height(sheetHeight)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(Primer.BackgroundPrimary),
        ) {
            // 抓握条：命中区 24dp（4dp 的视觉条手指够不着）
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (drag < -60f) full = true
                                if (drag > 60f) full = false
                                drag = 0f
                            },
                        ) { change, dy ->
                            change.consume()
                            drag += dy
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Primer.Gray200),
                )
            }

            SheetHeader(
                subtitle = subtitle,
                modeLabel = modeLabel,
                onOpenMode = onOpenMode,
                onClose = onClose,
            )

            StatusCard(git = git, onRefresh = onRefresh)

            Spacer(Modifier.height(8.dp))
            TabRow(current = kind, onTab = onTab)

            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                // 内容区高度由抽屉剩余空间决定（不硬算常量，导航栏内边距变化也不会把它顶出去）。
                // 两档各自固定：抽屉高度只随手势变，取数不变（§3.5 仍成立）。
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    content(kind, maxHeight)
                }
            }

            ActionBar(actions = actions, more = more)
            // 代码页底部是悬浮玻璃栏：抽屉铺到底，但动作条要抬到栏上方（否则被压在栏下面）
            Spacer(Modifier.height(bottomInset))
        }
    }
}

/** 非内容区的固定高度（抓握 + 头部 + 状态卡 + 分段 + 动作条 + 底部安全区）。 */
@Composable
private fun SheetHeader(subtitle: String, modeLabel: String, onOpenMode: () -> Unit, onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.git_workbench_title),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
            )
            Text(
                subtitle,
                fontSize = 10.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ModeBadge(modeLabel = modeLabel, onClick = onOpenMode)
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Filled.Close,
            contentDescription = stringResource(R.string.action_collapse_git_panel),
            tint = Primer.TextSecondary,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose)
                .padding(6.dp),
        )
    }
}

/** 提交模式徽标（原来是气泡里的一条动作）。 */
@Composable
private fun ModeBadge(modeLabel: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Primer.SuccessSurface)
            .clickable(onClick = onClick)
            .padding(start = 9.dp, end = 7.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Primer.Green500))
        Spacer(Modifier.width(5.dp))
        Text(
            modeLabel,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.SuccessTextStrong,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 132.dp),
        )
        Icon(
            Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = Primer.SuccessTextStrong,
            modifier = Modifier.size(14.dp),
        )
    }
}

/** 状态卡：分支 / 领先 / 落后 / 改动 / 上游 / 刷新。原「标题胶囊」升级成一条结构化状态。 */
@Composable
private fun StatusCard(git: LocalRepoGitState, onRefresh: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .cardShadow(level = CardShadowLevel.Subtle, shape = RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(Primer.BackgroundPrimary)
            .padding(start = 7.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        StateChip(
            text = git.branch.ifBlank { stringResource(R.string.label_default_branch) },
            fg = Primer.AccentText,
            bg = Primer.InfoSurface,
            mono = true,
        )
        StateChip(
            text = "↑${git.ahead}",
            fg = if (git.ahead > 0) Primer.SuccessTextStrong else Primer.TextTertiary,
            bg = if (git.ahead > 0) Primer.SuccessSurface else Primer.Gray100,
        )
        StateChip(
            text = "↓${git.behind}",
            fg = if (git.behind > 0) Primer.DangerText else Primer.TextTertiary,
            bg = if (git.behind > 0) Primer.DangerSurface else Primer.Gray100,
        )
        Row(
            Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(Primer.WarningSurface)
                .padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(Primer.Orange500))
            Spacer(Modifier.width(4.dp))
            Text(
                git.dirtyCount.toString(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.WarningTextStrong,
            )
        }
        if (git.exists && git.hasUpstream && git.upstream.isNotBlank()) {
            Text(
                git.upstream,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = Primer.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 110.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .border(1.dp, Primer.Border, RoundedCornerShape(7.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
        } else if (!git.exists) {
            Text(
                stringResource(R.string.state_local_repo_missing),
                fontSize = 10.5.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.weight(1f))
        Icon(
            Icons.Filled.Refresh,
            contentDescription = stringResource(R.string.action_refresh),
            tint = Primer.TextSecondary,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Primer.Gray100)
                .clickable(onClick = onRefresh)
                .padding(5.dp),
        )
    }
}

@Composable
private fun StateChip(text: String, fg: Color, bg: Color, mono: Boolean = false) {
    Text(
        text,
        color = fg,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = if (mono) FontFamily.Monospace else null,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

/** 四段分段（替代原来的标签条 + 动作列表里的「工作区」）。 */
@Composable
private fun TabRow(current: GitPanelKind, onTab: (GitPanelKind) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Primer.Gray150)
            .padding(3.dp),
    ) {
        GitPanelKind.entries.forEach { k ->
            val selected = k == current
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) Primer.BackgroundPrimary else Color.Transparent)
                    .clickable { onTab(k) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    gitPanelKindLabel(k),
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) Primer.TextPrimary else Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 动作条：3 枚宿主动作 + 固定的「更多」。 */
@Composable
private fun ActionBar(actions: List<GitBubbleAction>, more: List<GitBubbleAction>) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        actions.forEach { action ->
            ActionButton(
                icon = action.icon,
                label = action.label,
                enabled = action.enabled,
                onClick = {
                    Logger.ui("Git 工作台 ▸ 动作「${action.key}」", GIT_WORKBENCH_LOG_TAG)
                    action.onClick()
                },
                modifier = Modifier.weight(1f),
            )
        }
        Box(Modifier.weight(1f)) {
            var open by remember { mutableStateOf(false) }
            ActionButton(
                icon = Icons.Filled.MoreVert,
                label = stringResource(R.string.action_more),
                enabled = true,
                onClick = { open = true },
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                more.forEach { action ->
                    DropdownMenuItem(
                        text = { Text(action.label, fontSize = 13.sp) },
                        leadingIcon = {
                            Icon(
                                action.icon,
                                contentDescription = null,
                                tint = Primer.IconSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        enabled = action.enabled,
                        onClick = {
                            open = false
                            Logger.ui("Git 工作台 ▸ 动作「${action.key}」", GIT_WORKBENCH_LOG_TAG)
                            action.onClick()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Primer.Gray150)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) Primer.IconSecondary else Primer.TextTertiary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) Primer.TextSecondary else Primer.TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
