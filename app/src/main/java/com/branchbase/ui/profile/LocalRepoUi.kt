package com.branchbase.ui.profile

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.OwnerAvatarCache
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import com.branchbase.ui.CardElevation
import com.branchbase.ui.FloatCardRowHeight
import com.branchbase.ui.FloatCardShape
import com.branchbase.ui.TintChip
import com.branchbase.ui.cardSurface
import com.branchbase.ui.decision.GitStatus
import com.branchbase.ui.repository.RepoAccessKind
import com.branchbase.ui.repository.RepoRelation
import com.branchbase.ui.theme.Avatar
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.TintRole
import com.branchbase.ui.theme.iconTap
import java.time.OffsetDateTime

/**
 * 本地仓库页的新界面（2026-11-28 原型 `design/local-repo-redesign/` 的落地）。
 *
 * 这一页只做统筹：拉取仓库、看每份副本的状态、点卡片拿全部操作。真正的版本管理仍在
 * 仓库内的 Git 工作台（`RepoDeepLink(openGitPanel = true)`）。
 *
 * 语言约定：卡片面走 `cardSurface()`（12dp / 4dp 阴影），动作格**不复用 `--fill`** ——
 * 深色下 fill 与卡面同色（#161B22）会糊成一片，用 `Primer.Gray150`（#21262D）+ 1px 描边。
 */

// ───────────────────────── 小件 ─────────────────────────

/** 方块头像（owner）。走 `Avatar` 的位图管线，只把形状从圆改成 10dp 方块。 */
@Composable
internal fun RepoAvatar(
    owner: String,
    fullName: String?,
    host: String,
    token: String,
    size: Dp,
    corner: Dp = 10.dp,
    version: Int = 0,
    /** false = 只读本地缓存地址，不为这个头像发请求（选择仓库列表用）。 */
    allowFetch: Boolean = true,
) {
    val context = LocalContext.current
    var url by remember(owner, fullName) {
        mutableStateOf(if (fullName.isNullOrBlank()) null else OwnerAvatarCache.cached(context, owner, fullName))
    }
    LaunchedEffect(owner, fullName, host, token, version, allowFetch) {
        if (allowFetch && !fullName.isNullOrBlank()) {
            url = OwnerAvatarCache.resolve(context, host, token, owner, fullName, force = version > 0)
        }
    }
    Avatar(
        url = url,
        login = owner.ifBlank { "?" },
        size = size,
        shape = RoundedCornerShape(corner),
        version = version,
    )
}

/** 当前分支胶囊（⑂ main）。 */
@Composable
internal fun BranchPill(branch: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Primer.Gray150)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⑂", fontSize = 9.sp, color = Primer.TextSecondary)
        Spacer(Modifier.width(3.dp))
        Text(
            branch.ifBlank { "—" },
            fontSize = 10.sp,
            color = Primer.TextSecondary,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

/** 时间戳（毫秒）→「23 分钟前」；0 / 负数返回空串。 */
@Composable
internal fun relativeTimeOf(epochMs: Long): String {
    val context = LocalContext.current
    if (epochMs <= 0L) return ""
    val diff = (System.currentTimeMillis() - epochMs).coerceAtLeast(0L)
    val minute = 60_000L
    val hour = 60 * minute
    val day = 24 * hour
    val month = 30 * day
    return when {
        diff < minute -> context.getString(R.string.time_just_now)
        diff < hour -> context.getString(R.string.time_minutes_ago, (diff / minute).toInt())
        diff < day -> context.getString(R.string.time_hours_ago, (diff / hour).toInt())
        diff < month -> context.getString(R.string.time_days_ago, (diff / day).toInt())
        else -> context.getString(R.string.time_months_ago, (diff / month).toInt())
    }
}

/** GitHub 的 ISO-8601 → epoch 毫秒；解析不出返回 0。 */
internal fun isoToEpoch(iso: String): Long =
    runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrDefault(0L)

/** 拉取仓库：浮层卡 + TintChip(ACCENT)。 */
@Composable
internal fun LocalRepoCloneCard(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .cardSurface(RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(Icons.Filled.Add, TintRole.ACCENT, size = 34.dp, corner = 10.dp, iconSize = 19.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.action_clone_repository),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                stringResource(R.string.local_repo_clone_sub),
                fontSize = 11.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text("›", fontSize = 16.sp, color = Primer.TextTertiary)
    }
}

/**
 * 一行本地副本：方块头像 + 名称 + 分支胶囊 + 状态行 + `⋯`。
 * 点整卡与点 `⋯` 是**同一个目标**（打开操作弹窗）。
 */
@Composable
internal fun LocalRepoListCard(
    name: String,
    owner: String,
    fullName: String?,
    branch: String,
    ahead: Int,
    behind: Int,
    updatedAt: Long,
    host: String,
    token: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .cardSurface(RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RepoAvatar(owner = owner, fullName = fullName, host = host, token = token, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(7.dp))
                BranchPill(branch)
            }
            Spacer(Modifier.height(2.dp))
            val status = when {
                ahead > 0 && behind > 0 -> stringResource(R.string.status_unpushed, ahead) +
                    " · " + stringResource(R.string.status_behind, behind)
                ahead > 0 -> stringResource(R.string.status_unpushed, ahead)
                behind > 0 -> stringResource(R.string.status_behind, behind)
                else -> stringResource(R.string.status_up_to_date)
            }
            Text(
                listOfNotNull(
                    owner.ifBlank { null },
                    status,
                    relativeTimeOf(updatedAt).ifBlank { null },
                ).joinToString(" · "),
                fontSize = 10.5.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.MoreHoriz, stringResource(R.string.label_repo_actions), tint = Primer.TextTertiary, modifier = Modifier.size(17.dp))
        }
    }
}

/** 空态：只有「拉取仓库」一条路。 */
@Composable
internal fun LocalRepoEmptyState() {
    Column(
        Modifier.fillMaxWidth().padding(top = 64.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TintChip(Icons.Filled.Book, TintRole.NEUTRAL_SUBTLE, size = 44.dp, corner = 12.dp, iconSize = 22.dp)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.state_no_local_copies), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
        Spacer(Modifier.height(5.dp))
        Text(
            stringResource(R.string.note_no_local_copies),
            fontSize = 11.5.sp,
            color = Primer.TextTertiary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

// ───────────────────────── 推荐条 ─────────────────────────

/** 一条「下一步」建议：标题 + 一句解释 + 可选 3 步 + 可选跳转。 */
@Composable
internal fun RecommendationTip(
    title: String,
    body: String,
    steps: List<String> = emptyList(),
    linkLabel: String? = null,
    onLink: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val dark = isSystemInDarkTheme()
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Primer.Blue500.copy(alpha = if (dark) 0.16f else 0.10f))
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.AutoAwesome, null, tint = Primer.Blue500, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(5.dp))
            Text(title, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Primer.Blue500)
        }
        Spacer(Modifier.height(1.dp))
        Text(body, fontSize = 9.5.sp, lineHeight = 14.sp, color = Primer.TextSecondary)
        if (steps.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                steps.forEach { step ->
                    Text(
                        step,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Primer.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Primer.BackgroundSecondary)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
        }
        if (linkLabel != null && onLink != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                linkLabel,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.Blue500,
                modifier = Modifier.clickable(onClick = onLink),
            )
        }
    }
}

// ───────────────────────── 操作弹窗 ─────────────────────────

/** 一块动作格：TintChip + 标题 + 一句说明；深色下靠 Gray150 + 描边立住。 */
@Composable
private fun ActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    role: TintRole,
    title: String,
    sub: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
) {
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(11.dp)
    val bg = if (danger) Primer.Red500.copy(alpha = if (dark) 0.14f else 0.06f) else Primer.Gray150
    val line = if (danger) Primer.Red500.copy(alpha = 0.36f) else Primer.Border.copy(alpha = if (dark) 1f else 0.42f)
    Row(
        modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(icon, role, size = 24.dp, corner = 7.dp, iconSize = 13.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (danger) Primer.DangerText else Primer.TextPrimary,
                maxLines = 1,
            )
            Text(sub, fontSize = 9.sp, color = Primer.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 仓库操作弹窗（原型的 04 屏）：状态头 + 推荐 + 主按钮 + 4 动作 + 删除 + 分支/上游。 */
@Composable
internal fun LocalRepoActionSheet(
    repoName: String,
    owner: String,
    fullName: String?,
    branch: String,
    host: String,
    token: String,
    status: GitStatus?,
    avatarVersion: Int,
    onDismiss: () -> Unit,
    onOpenWorkbench: () -> Unit,
    onUpdate: () -> Unit,
    onPush: () -> Unit,
    onCommit: () -> Unit,
    onUndo: () -> Unit,
    onBranches: () -> Unit,
    onUpstream: () -> Unit,
    onDelete: () -> Unit,
    onSeeBranchCard: () -> Unit,
    onRefreshAvatar: () -> Unit,
) {
    val context = LocalContext.current
    // 实机上整张抽屉会被内容撑满：给一个上限，超出时抽屉内部滚动（圆角与遮罩才看得见）
    val sheetCap = (LocalConfiguration.current.screenHeightDp * 0.9f).dp
    Box(Modifier.fillMaxSize()) {
        SheetScrim(onDismiss)
        AnimatedVisibility(
            visible = true,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(180)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = sheetCap)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .background(Primer.BackgroundSecondary)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width = 38.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(Primer.Border.copy(alpha = 0.55f)))
                }

                // 头：头像 / 全名 / 分支
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RepoAvatar(owner, fullName, host, token, 36.dp, corner = 10.dp, version = avatarVersion)
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(repoName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            fullName ?: repoName,
                            fontSize = 10.sp,
                            color = Primer.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BranchPill(branch)
                }

                // 状态 / 头像徽标：与「与远端一致」同一套带底色的徽标，统一平齐
                var checkingAvatar by remember { mutableStateOf(false) }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    val ahead = status?.ahead ?: 0
                    if (ahead > 0) Tag(stringResource(R.string.status_unpushed, ahead), Primer.Orange500)
                    val dirty = status?.dirty?.size ?: 0
                    if (dirty > 0) Tag(stringResource(R.string.label_worktree_dirty, dirty), Primer.Orange500)
                    if (status != null && ahead == 0 && dirty == 0) {
                        Tag(stringResource(R.string.status_up_to_date), Primer.Green500)
                    }
                    if (!fullName.isNullOrBlank()) {
                        Tag(stringResource(R.string.label_avatar_cached_badge), Primer.Green500)
                        Tag(stringResource(R.string.action_refresh_avatar), Primer.Blue500) {
                            if (checkingAvatar) return@Tag
                            checkingAvatar = true
                            OwnerAvatarCache.invalidate(context, owner, fullName)
                            onRefreshAvatar()
                        }
                    }
                }

                RecommendationTip(
                    title = stringResource(R.string.label_team_dev_recommend),
                    body = stringResource(R.string.note_team_dev_recommend),
                    steps = listOf(
                        stringResource(R.string.step_create_branch),
                        stringResource(R.string.step_push),
                        stringResource(R.string.step_merge_main),
                    ),
                    linkLabel = stringResource(R.string.action_see_branch_card),
                    onLink = onSeeBranchCard,
                )

                // 唯一实心按钮
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Primer.Blue500)
                        .clickable(onClick = onOpenWorkbench)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Terminal, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_open_workbench), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }

                // 4 枚动作
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionTile(Icons.Filled.Download, TintRole.ACCENT, stringResource(R.string.action_update), stringResource(R.string.sub_update), onUpdate, Modifier.weight(1f))
                        ActionTile(Icons.Filled.Upload, TintRole.ACCENT, stringResource(R.string.action_push), stringResource(R.string.sub_push), onPush, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionTile(Icons.Filled.Check, TintRole.SUCCESS, stringResource(R.string.action_commit), stringResource(R.string.sub_commit), onCommit, Modifier.weight(1f))
                        ActionTile(Icons.Filled.History, TintRole.DONE, stringResource(R.string.action_undo), stringResource(R.string.sub_undo), onUndo, Modifier.weight(1f))
                    }
                }

                ActionTile(
                    Icons.Filled.Delete,
                    TintRole.DANGER,
                    stringResource(R.string.action_delete_local_copy),
                    stringResource(R.string.sub_delete),
                    onDelete,
                    Modifier.fillMaxWidth(),
                    danger = true,
                )

                // 分支 / 上游
                SheetLinkRow(
                    icon = Icons.Filled.AccountTree,
                    title = stringResource(R.string.label_local_branches),
                    sub = branch,
                    action = stringResource(R.string.action_manage),
                    onClick = onBranches,
                )
                SheetLinkRow(
                    icon = Icons.Filled.Link,
                    title = stringResource(R.string.nav_upstream),
                    sub = stringResource(R.string.label_upstream_value, branch, "origin/$branch"),
                    action = stringResource(R.string.action_modify),
                    onClick = onUpstream,
                )

            }
        }
    }
}

@Composable
private fun Tag(text: String, color: Color, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(5.dp)
    Text(
        text,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 5.dp, vertical = 2.dp),
    )
}

@Composable
private fun SheetLinkRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    sub: String,
    action: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Primer.Border.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(icon, TintRole.NEUTRAL_SUBTLE, size = 26.dp, corner = 7.dp, iconSize = 14.dp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
            Text(sub, fontSize = 9.sp, color = Primer.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(action, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Primer.Blue500)
    }
}

@Composable
private fun SheetScrim(onDismiss: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    )
}


// ───────────────────────── 曲线知识弹窗 ─────────────────────────

private data class BasicsCard(
    @StringRes val title: Int,
    @StringRes val body: Int,
    @StringRes val tip: Int,
    @StringRes val tipLabel: Int = R.string.tip_recommended,
    @StringRes val code: Int = 0,
    val steps: List<Int> = emptyList(),
)

private val BASICS_CARDS = listOf(
    BasicsCard(R.string.git_basics_card_1_title, R.string.git_basics_card_1_body, R.string.git_basics_card_1_tip),
    BasicsCard(R.string.git_basics_card_2_title, R.string.git_basics_card_2_body, R.string.git_basics_card_2_tip, code = R.string.git_basics_card_2_ex),
    BasicsCard(
        R.string.git_basics_card_3_title,
        R.string.git_basics_card_3_body,
        R.string.git_basics_card_3_tip,
        tipLabel = R.string.git_basics_card_3_tip_label,
        steps = listOf(R.string.step_create_branch, R.string.step_push, R.string.step_merge_main),
    ),
    BasicsCard(R.string.git_basics_card_4_title, R.string.git_basics_card_4_body, R.string.git_basics_card_4_tip),
    BasicsCard(R.string.git_basics_card_5_title, R.string.git_basics_card_5_body, R.string.git_basics_card_5_tip),
    BasicsCard(R.string.git_basics_card_6_title, R.string.git_basics_card_6_body, R.string.git_basics_card_6_tip),
    BasicsCard(R.string.git_basics_card_7_title, R.string.git_basics_card_7_body, R.string.git_basics_card_7_tip, tipLabel = R.string.tip_safe),
    BasicsCard(R.string.git_basics_card_8_title, R.string.git_basics_card_8_body, R.string.git_basics_card_8_tip),
)

/**
 * 曲线知识弹窗：首次进入自动弹一次，之后从页头 ⓘ 打开。
 * 顶部是一条**在动的曲线**（圆角振幅 90dp → 26dp 同时收），内容是可展开的 8 张卡。
 */
@Composable
internal fun GitBasicsSheet(
    onDismiss: () -> Unit,
    onStartClone: () -> Unit,
    initialCard: Int? = null,
) {
    val density = LocalDensity.current
    // 曲线贴着屏幕顶（挡住状态栏底色），文字从状态栏下方开始 —— 不再把整块面板往下推
    var shown by remember { mutableStateOf(false) }
    var amplitudeTarget by remember { mutableStateOf(90.dp) }
    LaunchedEffect(Unit) {
        shown = true
        amplitudeTarget = 26.dp
    }
    val offset by animateDpAsState(if (shown) 0.dp else 900.dp, tween(460))
    val amplitude by animateDpAsState(amplitudeTarget, tween(460))
    val shape = remember(amplitude) { CurvedTopShape(with(density) { amplitude.toPx() }) }

    var openIndex by remember { mutableIntStateOf(initialCard ?: 0) }
    val listState = rememberLazyListState()
    LaunchedEffect(initialCard) {
        if (initialCard != null && initialCard in BASICS_CARDS.indices) {
            listState.scrollToItem(initialCard)
        }
    }

    Box(Modifier.fillMaxSize()) {
        SheetScrim(onDismiss)
        Column(
            Modifier
                .fillMaxSize()
                .offset(y = offset)
                .clip(shape)
                .background(Primer.BackgroundPrimary),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                TintChip(Icons.Filled.AutoAwesome, TintRole.ACCENT, size = 30.dp, corner = 9.dp, iconSize = 16.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.git_basics_eyebrow),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Primer.TextTertiary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.git_basics_title),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = Primer.TextPrimary,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        stringResource(R.string.git_basics_intro),
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        color = Primer.TextSecondary,
                    )
                }
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(Primer.Gray150).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Close, stringResource(R.string.action_close), tint = Primer.TextSecondary, modifier = Modifier.size(14.dp))
                }
            }

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                listOf(
                    R.string.topic_local_repo,
                    R.string.topic_commit,
                    R.string.topic_branch,
                    R.string.topic_upstream,
                    R.string.topic_sync,
                    R.string.topic_undo,
                ).forEach { res ->
                    Text(
                        stringResource(res),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Primer.Gray150)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 8.dp, bottom = 10.dp),
            ) {
                itemsIndexed(BASICS_CARDS) { index, card ->
                    val open = openIndex == index
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .cardSurface(RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { openIndex = if (open) -1 else index }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                (index + 1).toString().padStart(2, '0'),
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Primer.TextTertiary,
                                modifier = Modifier.width(14.dp),
                            )
                            Text(
                                stringResource(card.title),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Primer.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                null,
                                tint = Primer.TextTertiary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (open) {
                            Spacer(Modifier.height(5.dp))
                            Text(
                                stringResource(card.body),
                                fontSize = 10.sp,
                                lineHeight = 15.sp,
                                color = Primer.TextSecondary,
                            )
                            if (card.code != 0) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    stringResource(card.code),
                                    fontSize = 9.5.sp,
                                    lineHeight = 15.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Primer.TextSecondary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Primer.Gray150)
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            RecommendationTip(
                                title = stringResource(card.tipLabel),
                                body = stringResource(card.tip),
                                steps = card.steps.map { stringResource(it) },
                            )
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(120.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .border(1.dp, Primer.Border.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
                        .clickable(onClick = onStartClone),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.action_start_clone), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
                }
                Box(
                    Modifier
                        .width(120.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Primer.Blue500)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.action_got_it), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

/** 顶部为曲线的形状（振幅 = 边缘比中心低多少 px）。 */
private class CurvedTopShape(private val amplitudePx: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path().apply {
            moveTo(0f, amplitudePx)
            quadraticBezierTo(size.width / 2f, -amplitudePx, size.width, amplitudePx)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

// ───────────────────────── 选择仓库（整高抽屉） ─────────────────────────

private enum class PickerFilter(val labelRes: Int) {
    ALL(R.string.action_filter_all),
    OWNER(R.string.action_filter_owner),
    COLLABORATOR(R.string.action_filter_collab),
    TEAM(R.string.action_filter_team),
    READ_ONLY(R.string.action_filter_readonly),
}

private sealed interface PickerEntry {
    data class Header(@StringRes val labelRes: Int, val count: Int) : PickerEntry
    data class Row(val repo: RepoItem) : PickerEntry
}

/** 访问身份的兜底：老缓存里没有 `access` 时按 relation + ownerType 推一次。 */
private fun RepoItem.accessOrDefault(): RepoAccessKind = access ?: when (relation) {
    RepoRelation.OWN -> RepoAccessKind.OWNER
    RepoRelation.COLLABORATOR ->
        if (ownerType.equals("Organization", ignoreCase = true)) RepoAccessKind.TEAM else RepoAccessKind.COLLABORATOR
    else -> RepoAccessKind.READ_ONLY
}

private fun accessGroupLabel(access: RepoAccessKind): Int = when (access) {
    RepoAccessKind.OWNER -> R.string.label_owner_repos
    RepoAccessKind.COLLABORATOR -> R.string.label_collab_repos_v2
    RepoAccessKind.TEAM -> R.string.label_team_repos
    RepoAccessKind.READ_ONLY -> R.string.label_readonly_repos
}

private fun RepoItem.matchesFilter(filter: PickerFilter): Boolean = when (filter) {
    PickerFilter.ALL -> true
    PickerFilter.OWNER -> accessOrDefault() == RepoAccessKind.OWNER
    PickerFilter.COLLABORATOR -> accessOrDefault() == RepoAccessKind.COLLABORATOR
    PickerFilter.TEAM -> accessOrDefault() == RepoAccessKind.TEAM
    PickerFilter.READ_ONLY -> accessOrDefault() == RepoAccessKind.READ_ONLY
}

@Composable
internal fun RepoPickerSheet(
    repos: List<RepoItem>,
    /** 本地已有的仓库键（`owner/repo`）—— **不是**仓库名，理由见下面分组的注释。 */
    localNames: Set<String>,
    loading: Boolean,
    host: String,
    token: String,
    onRefresh: () -> Unit,
    onPick: (RepoItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PickerFilter.ALL) }
    var hideForks by remember { mutableStateOf(false) }

    val visible = remember(repos, query, filter, hideForks) {
        val q = query.trim().lowercase()
        repos
            .filter { p ->
                p.matchesFilter(filter) &&
                    (!hideForks || !p.isFork) &&
                    (q.isBlank() || p.fullName.lowercase().contains(q))
            }
            // 服务端已按 pushed 倒序；这里只做稳定兜底（时间相同的按名字）
            .sortedWith(compareByDescending<RepoItem> { it.pushedAt }.thenBy { it.fullName.lowercase() })
    }

    val entries = remember(visible, filter, localNames) {
        val out = mutableListOf<PickerEntry>()
        fun add(labelRes: Int, items: List<RepoItem>) {
            if (items.isEmpty()) return
            out += PickerEntry.Header(labelRes, items.size)
            items.forEach { out += PickerEntry.Row(it) }
        }
        if (filter == PickerFilter.ALL) {
            // 按 **`owner/repo`** 判，不是按仓库名：上游与自己的 fork 同名，只比名字时
            // fork 会被标成「已在本地」（issue #2 P0-3 的那条），点下去反而进的是上游那份
            add(R.string.label_in_local, visible.filter { localNames.contains(it.fullName) })
            val rest = visible.filter { !localNames.contains(it.fullName) }
            RepoAccessKind.entries.forEach { access ->
                add(accessGroupLabel(access), rest.filter { it.accessOrDefault() == access })
            }
        } else {
            val label = when (filter) {
                PickerFilter.OWNER -> R.string.label_owner_repos
                PickerFilter.COLLABORATOR -> R.string.label_collab_repos_v2
                PickerFilter.TEAM -> R.string.label_team_repos
                else -> R.string.label_readonly_repos
            }
            add(label, visible)
        }
        out
    }

    Box(Modifier.fillMaxSize()) {
        SheetScrim(onDismiss)
        AnimatedVisibility(
            visible = true,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(180)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .background(Primer.BackgroundSecondary),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TintChip(Icons.Filled.Add, TintRole.ACCENT, size = 28.dp, corner = 8.dp, iconSize = 15.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.label_choose_repo_to_clone),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Primer.TextPrimary,
                        )
                        Text(
                            when {
                                loading && repos.isEmpty() -> stringResource(R.string.state_loading_repos)
                                query.isBlank() && filter == PickerFilter.ALL && !hideForks ->
                                    stringResource(R.string.label_repos_total, repos.size)
                                else -> stringResource(R.string.label_repos_match, visible.size)
                            },
                            fontSize = 9.5.sp,
                            color = Primer.TextTertiary,
                        )
                    }
                    Icon(
                        Icons.Filled.Refresh,
                        stringResource(R.string.action_refresh),
                        tint = Primer.IconSecondary,
                        modifier = Modifier.size(18.dp).iconTap { onRefresh() },
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Primer.Gray150).clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Close, stringResource(R.string.action_close), tint = Primer.TextSecondary, modifier = Modifier.size(15.dp))
                    }
                }

                // 与「仓库」Tab / 搜索页同一套搜索卡：浮层卡 + 语义搜索图标牌 + 真输入框
                PickerSearchCard(
                    query = query,
                    onQueryChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )

                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PickerFilter.entries.forEach { f ->
                        val selected = f == filter
                        Text(
                            stringResource(f.labelRes),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Primer.Blue500 else Primer.TextSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) Primer.Blue500.copy(alpha = 0.12f) else Color.Transparent)
                                .border(1.dp, if (selected) Color.Transparent else Primer.Border.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .clickable { filter = f }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                    // 复刻过滤：私有仓库的他人复刻最容易让人困惑（见 docs 的规则矩阵）
                    Text(
                        stringResource(R.string.action_hide_forks),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hideForks) Primer.Orange500 else Primer.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (hideForks) Primer.Orange500.copy(alpha = 0.12f) else Color.Transparent)
                            .border(1.dp, if (hideForks) Color.Transparent else Primer.Border.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .clickable { hideForks = !hideForks }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        loading && repos.isEmpty() -> Column(
                            Modifier.fillMaxSize().padding(top = 56.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = Primer.Blue500,
                                strokeWidth = 2.5.dp,
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                stringResource(R.string.state_loading_repos),
                                fontSize = 11.sp,
                                color = Primer.TextTertiary,
                            )
                        }
                        entries.isEmpty() -> Column(
                            Modifier.fillMaxSize().padding(top = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                if (query.isBlank()) {
                                    stringResource(R.string.state_no_repo_filtered)
                                } else {
                                    stringResource(R.string.state_no_repo_match, query)
                                },
                                fontSize = 11.sp,
                                color = Primer.TextTertiary,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.action_clear_search),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Primer.Blue500,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { query = "" }.padding(6.dp),
                            )
                        }
                        else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
                            itemsIndexed(entries) { _, entry ->
                                when (entry) {
                                    is PickerEntry.Header -> Text(
                                        stringResource(entry.labelRes) + "  " + entry.count,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Primer.TextTertiary,
                                        modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp),
                                    )
                                    is PickerEntry.Row -> PickerRepoRow(
                                        repo = entry.repo,
                                        isLocal = localNames.contains(entry.repo.fullName),
                                        host = host,
                                        token = token,
                                        onClick = { onPick(entry.repo) },
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .border(0.5.dp, Primer.Border.copy(alpha = 0.35f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Filled.Info, null, tint = Primer.TextTertiary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        stringResource(R.string.note_picker_foot),
                        fontSize = 9.5.sp,
                        lineHeight = 14.sp,
                        color = Primer.TextTertiary,
                    )
                }
            }
        }
    }
}

/**
 * 搜索卡：与仓库 Tab / 搜索页同构（浮层卡 + TintChip(ACCENT) + 输入框 + 清除/搜索）。
 * 这里的搜索是**本地过滤**，所以右侧放大镜只收键盘，不发请求。
 */
@Composable
private fun PickerSearchCard(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        modifier
            .cardSurface(shape = FloatCardShape, level = CardElevation)
            .height(FloatCardRowHeight)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(Icons.Filled.Search, TintRole.ACCENT, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
        Spacer(Modifier.width(7.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.sp, color = Primer.TextPrimary),
            cursorBrush = SolidColor(Primer.Blue500),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.label_search_repos),
                            fontSize = 13.sp,
                            color = Primer.TextTertiary,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Filled.Close,
                stringResource(R.string.action_clear_search),
                tint = Primer.IconSecondary,
                modifier = Modifier.size(15.dp).iconTap { onQueryChange("") },
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Filled.Search,
            stringResource(R.string.action_search),
            tint = Primer.Blue500,
            modifier = Modifier.size(18.dp).iconTap { keyboard?.hide() },
        )
    }
}

@Composable
private fun PickerRepoRow(
    repo: RepoItem,
    isLocal: Boolean,
    host: String,
    token: String,
    onClick: () -> Unit,
) {
    val owner = repo.fullName.substringBefore('/')
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RepoAvatar(owner, repo.fullName, host, token, 30.dp, corner = 8.dp, allowFetch = false)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                repo.name,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val epoch = isoToEpoch(repo.pushedAt)
            Text(
                if (epoch > 0) {
                    owner + " · " + stringResource(R.string.label_updated_ago, relativeTimeOf(epoch))
                } else {
                    owner
                },
                fontSize = 9.5.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isLocal) Tag(stringResource(R.string.label_in_local), Primer.Blue500)
        if (repo.isFork) {
            Spacer(Modifier.width(4.dp))
            Tag(stringResource(R.string.label_fork), Primer.Orange500)
        }
        if (repo.isPrivate) {
            Spacer(Modifier.width(4.dp))
            Tag(stringResource(R.string.label_private), Primer.TextTertiary)
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            if (isLocal) Icons.Filled.KeyboardArrowRight else Icons.Filled.Download,
            null,
            tint = Primer.TextTertiary,
            modifier = Modifier.size(14.dp),
        )
    }
}

// ───────────────────────── 删除确认 ─────────────────────────

@Composable
internal fun LocalRepoDeleteDialog(
    repoName: String,
    status: GitStatus?,
    onDismiss: () -> Unit,
    onPushFirst: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    val ahead = status?.ahead ?: 0
    val dirty = status?.dirty?.size ?: 0
    val dark = isSystemInDarkTheme()
    Box(Modifier.fillMaxSize()) {
        SheetScrim(onDismiss)
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Primer.BackgroundSecondary)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.action_delete_local_copy), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
            Text(
                listOfNotNull(
                    repoName,
                    if (ahead > 0) stringResource(R.string.label_unpushed_commits_count, ahead) else null,
                    if (dirty > 0) stringResource(R.string.label_worktree_dirty, dirty) else null,
                ).joinToString(" · "),
                fontSize = 10.sp,
                color = Primer.TextTertiary,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Primer.Red500.copy(alpha = 0.10f))
                    .padding(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(Icons.Filled.Info, null, tint = Primer.DangerText, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(7.dp))
                Text(
                    stringResource(R.string.note_delete_local_copy),
                    fontSize = 9.5.sp,
                    lineHeight = 14.sp,
                    color = Primer.DangerText,
                )
            }
            if (ahead > 0) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(Primer.Blue500.copy(alpha = 0.12f))
                        .clickable { onPushFirst(ahead) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.action_push_then_delete, ahead),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Primer.Blue500,
                    )
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (dark) Color(0xFFDA3633) else Primer.Red500)
                    .clickable(onClick = onDelete)
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.action_delete_anyway), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onDismiss).padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.action_cancel), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
            }
        }
    }
}
