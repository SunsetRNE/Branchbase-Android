package com.branchbase.terminal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.branchbase.uikit.DrawerOptionRow
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.bubbleEnter
import com.branchbase.uikit.theme.bubbleExit
import com.branchbase.uikit.theme.cardShadow
import java.io.File

/**
 * 终端页顶栏右端的**会话入口**：命令行图标卡 + 浮窗（与任务页汉堡浮窗同一套 `Popup`）。
 *
 * 浮窗里是全部会话（点一行切过去；活着的带「结束」，已结束的带「移除」）、新建会话，
 * 以及通知权限没开时的「开启通知」。
 *
 * 颜色用 `MaterialTheme` 的深色色板：`:terminal` 不直接依赖 `:theme-api`（依赖边表里只有 `:terminal → :ui-kit`），
 * 语义色（成功 / 失败 / 中性）用深色色板的固定值，与按键行同一口径；强调色取主题的 `primary`。
 */
@Composable
internal fun SessionEntry(
    sessions: List<TerminalSessionState>,
    currentId: Long,
    onPick: (Long) -> Unit,
    onCreate: () -> Unit,
    onEnd: (TerminalSession) -> Unit,
    onRemove: (TerminalSession) -> Unit,
    notificationsAllowed: Boolean,
    onEnableNotifications: () -> Unit,
) {
    // 不落盘：进程重建后浮窗不该自己弹出来
    var open by remember { mutableStateOf(false) }
    // 显隐走 MutableTransitionState（与任务页 / 发布页 / 语言筛选浮窗同一套）：收起动画播完才卸载
    val popupState = remember { MutableTransitionState(false) }
    val density = LocalDensity.current
    val othersLive = sessions.count { it.isLive && it.id != currentId }
    val close = {
        open = false
        popupState.targetState = false
    }

    Box {
        FloatingCardButton(
            onClick = { open = true; popupState.targetState = true },
            modifier = Modifier.size(FloatCardRowHeight),
            shape = FloatCardShape,
            level = CardShadowLevel.Subtle,
            contentPadding = PaddingValues(0.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    BranchbaseIcons.Filled.Terminal,
                    contentDescription = stringResource(R.string.terminal_sessions),
                    tint = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                // 别的会话还活着：右上角一个点（不写数字，浮窗里才看得清）。
                if (othersLive > 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 3.dp, y = (-3).dp)
                            .size(7.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
        }
        if (popupState.currentState || popupState.targetState) {
            Popup(
                alignment = Alignment.TopEnd,
                // 横向 +8dp：浮窗外圈留给阴影的那一圈垫在入口与窗口之间，抵消掉之后卡面右缘正好与入口右缘对齐
                offset = IntOffset(
                    with(density) { PanelShadowRoom.roundToPx() },
                    with(density) { PanelAnchorHeight.roundToPx() },
                ),
                onDismissRequest = close,
                properties = PopupProperties(focusable = true),
            ) {
                // 外层 Column：给 AnimatedVisibility 一个明确的 ColumnScope 接收者
                Column {
                    AnimatedVisibility(
                        visibleState = popupState,
                        enter = bubbleEnter(TransformOrigin(1f, 0f)),
                        exit = bubbleExit(TransformOrigin(1f, 0f)),
                    ) {
                        SessionPanel(
                            sessions = sessions,
                            currentId = currentId,
                            onPick = { close(); onPick(it) },
                            onCreate = { close(); onCreate() },
                            onEnd = { close(); onEnd(it) },
                            onRemove = { close(); onRemove(it) },
                            notificationsAllowed = notificationsAllowed,
                            onEnableNotifications = { close(); onEnableNotifications() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionPanel(
    sessions: List<TerminalSessionState>,
    currentId: Long,
    onPick: (Long) -> Unit,
    onCreate: () -> Unit,
    onEnd: (TerminalSession) -> Unit,
    onRemove: (TerminalSession) -> Unit,
    notificationsAllowed: Boolean,
    onEnableNotifications: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // 会话多时（最多 8 条活着 + 3 条已结束）浮窗不能比屏幕高：限高并可滚。
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp
    Column(Modifier.padding(PanelShadowRoom).width(PanelWidth).heightIn(max = maxHeight)) {
        Column(
            Modifier
                .cardShadow(CardShadowLevel.Float, PanelShape)
                .background(scheme.background, PanelShape)
                .border(1.dp, scheme.outlineVariant, PanelShape)
                .padding(8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            sessions.forEach { state ->
                SessionRow(
                    state = state,
                    selected = state.id == currentId,
                    onPick = { onPick(state.id) },
                    onAction = { if (state.isLive) onEnd(state.session) else onRemove(state.session) },
                )
            }
            DrawerOptionRow(
                label = stringResource(R.string.terminal_session_new),
                secondary = null,
                count = null,
                selected = false,
                onClick = onCreate,
                leading = { SessionChip(BranchbaseIcons.Filled.Add, scheme.primary) },
            )
            if (!notificationsAllowed) {
                DrawerOptionRow(
                    label = stringResource(R.string.terminal_notification_enable),
                    secondary = null,
                    count = null,
                    selected = false,
                    onClick = onEnableNotifications,
                    leading = { SessionChip(BranchbaseIcons.Filled.Notifications, NeutralTint) },
                )
            }
        }
    }
}

/** 一行会话：状态牌 + 名字 + 状态 + 右侧一个动作（结束 / 移除）。点行切过去。 */
@Composable
private fun SessionRow(
    state: TerminalSessionState,
    selected: Boolean,
    onPick: () -> Unit,
    onAction: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val session = state.session
    val end = state.end
    // 活着的会话：第二行是它此刻所在的目录（与终端提示符同一套缩写规则与语义色，见 [TerminalPathPrompt]）。
    val cwd by session.cwd.collectAsState()
    val home = remember(context) { File(context.filesDir, "home").path }
    val location = remember(cwd, home) { cwd?.let { TerminalPathPrompt.location(it, home, PanelLocationBudget) } }
    val (icon, tint) = when {
        end == null -> BranchbaseIcons.Filled.PlayArrow to scheme.primary
        end.reason == TerminalEndReason.EXITED && end.exitCode == 0 -> BranchbaseIcons.Filled.Check to SuccessTint
        end.reason == TerminalEndReason.EXITED -> BranchbaseIcons.Filled.Close to DangerTint
        else -> BranchbaseIcons.Filled.Remove to NeutralTint
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .clickable(onClick = onPick)
            .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SessionChip(icon, tint)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                session.title,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (end == null && location != null) {
                Text(
                    location.annotated(scheme.onSurfaceVariant),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    if (end == null) stringResource(R.string.terminal_session_running) else terminalEndText(context, end),
                    fontSize = 11.sp,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            if (end == null) stringResource(R.string.terminal_session_end) else stringResource(R.string.terminal_session_remove),
            fontSize = 11.sp,
            color = DangerTint,
            modifier = Modifier
                .clickable(onClick = onAction)
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
}

/**
 * 按角色上色（与终端提示符同一套语义）：被省掉的前缀暗、仓库根加粗、分支青色，其余用 [base]。
 */
private fun TerminalPathPrompt.Prompt.annotated(base: Color): AnnotatedString = buildAnnotatedString {
    spans.forEach { span ->
        val style = when (span.role) {
            TerminalPathPrompt.Role.ELISION -> SpanStyle(color = ElisionTint)
            TerminalPathPrompt.Role.REPO_ROOT -> SpanStyle(color = base, fontWeight = FontWeight.SemiBold)
            TerminalPathPrompt.Role.BRANCH -> SpanStyle(color = BranchTint)
            else -> SpanStyle(color = base)
        }
        withStyle(style) { append(span.text) }
    }
}

/** 图标牌： tinted 底 + tinted 图标（22dp / 7dp 圆角 / 13dp 图标，与 `TintChip` 同尺寸）。 */
@Composable
private fun SessionChip(icon: ImageVector, tint: Color) {
    Box(
        Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
    }
}

/** 浮窗宽度：名字 + 状态 + 动作一行放得下（与任务页汉堡浮窗同宽）。 */
private val PanelWidth = 230.dp

/** 浮层卡圆角（与任务页汉堡浮窗同档）。 */
private val PanelShape = RoundedCornerShape(16.dp)

/** 浮窗外圈留给阴影的边距（窗口比内容大一圈，阴影不被裁）。 */
private val PanelShadowRoom = 8.dp

/** 入口卡（32dp）+ 与浮窗之间 4dp 的缝：浮窗顶边落在入口的下沿。 */
private val PanelAnchorHeight = 36.dp

/** 会话行第二行给路径标签的列数（浮窗宽 230dp，扣掉图标牌与动作后大约放得下这么多）。 */
private const val PanelLocationBudget = 18

// 深色色板里的语义色（终端页恒为深色底）。
private val SuccessTint = Color(0xFF3FB950)
private val DangerTint = Color(0xFFF85149)
private val NeutralTint = Color(0xFF8B949E)

// 路径标签的语义色（与终端提示符的颜色同一套含义）。
private val BranchTint = Color(0xFF39C5CF)
private val ElisionTint = Color(0xFF6E7681)
