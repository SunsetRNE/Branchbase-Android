package com.branchbase.ui.task

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.branchbase.R
import com.branchbase.uikit.DrawerOptionRow
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.bubbleEnter
import com.branchbase.uikit.theme.bubbleExit
import com.branchbase.uikit.theme.cardShadow
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.PageLevel
import com.branchbase.ui.navigation.PageSwitcher
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 任务中心：本地持久化任务记录。
 *
 * - 筛选（全部/运行中/已完成/失败）
 * - 单条删除；顶栏汉堡入口的浮窗里是 清理已完成 / 清除未完成 / 全部清除（三项都要二次确认）
 * - 运行中任务每 2 秒刷新（短时更新），不确定进度显示滑动条
 * - 点击任务进入详情（类型/状态/起止/耗时/日志）
 */
@Composable
fun TaskScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tasks by remember { mutableStateOf<List<TaskRecord>>(emptyList()) }
    var filter by remember { mutableStateOf(TaskFilter.ALL) }
    var detail by remember { mutableStateOf<TaskRecord?>(null) }
    /** 正在确认的清理方式（null = 确认弹窗没开）。 */
    var clearMode by remember { mutableStateOf<TaskClearMode?>(null) }
    var confirmed by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    /** 正在确认结束的终端会话记录（null = 确认弹窗没开）。 */
    var confirmEnd by remember { mutableStateOf<TaskRecord?>(null) }

    fun reload() {
        scope.launch { tasks = TaskStore.list(context) }
    }

    // 运行中任务短时更新（每 2 秒）。**只在页面可见时跑**：退到后台后 Activity 停在 STOPPED，
    // 组合树还在 —— 不门控的话这里会一直每 2 秒读一次数据库（review #4 P1-12「后台唤醒」）。
    // 回到前台会先补一次读取，所以不会显示停留在后台期间的状态。
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, context) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            tasks = TaskStore.list(context)
            while (true) {
                delay(2000)
                tasks = TaskStore.list(context)
            }
        }
    }

    // 唯一路由：任务详情（从列表点进来）或任务列表。
    // 原来是 `if (detail != null) { 详情(); return }` —— 状态一变直接换页、没有过渡。
    // 详情所需的数据放进路由（退场动画期间 detail 可能已被清空，靠 AnimatedContent 保留旧路由）。
    val route: TaskRoute = detail?.let { TaskRoute.Detail(it) } ?: TaskRoute.List

    // 返回键按路由分派：详情页先关自己（回任务列表），列表页才交给外层
    // （任务页是个人页的一级子页，外层会退回个人主页）。
    // 曾经这里没有 handler —— 详情页按系统返回会直接跳出整个任务页，
    // 与详情页左上角的返回箭头（回列表）不是同一条路径。
    // 详情 → 列表这一层交给下面 PageSwitcher 的 `onBack` 兜底（一条规则，不再单独挂 handler）

    PageSwitcher(
        state = route,
        onBack = { detail = null },
        modifier = Modifier.fillMaxSize(),
        label = "task-page",
        // 返回缓存：详情的上一页就是任务列表
        backCache = { if (it is TaskRoute.Detail) listOf(TaskRoute.List) else emptyList() },
    ) { r ->
        when (r) {
            is TaskRoute.Detail -> {
                val current = r.task
                TaskDetailScreen(
                    task = current,
                    onBack = { detail = null },
                    onDelete = {
                        scope.launch {
                            TaskStore.delete(context, current.id)
                            detail = null
                            reload()
                            feedback = context.getString(R.string.toast_deleted_record_current, current.id)
                        }
                    },
                )
            }

            // ── 任务列表 ──
            TaskRoute.List -> {
                val shown = tasks.filter {
                    when (filter) {
                        TaskFilter.ALL -> true
                        TaskFilter.RUNNING -> it.status == TaskStatus.RUNNING
                        TaskFilter.SUCCESS -> it.status == TaskStatus.SUCCESS
                        TaskFilter.FAILED -> it.status == TaskStatus.FAILED
                    }
                }

                // 标签栏的动效状态放在两个分支之上：列表态与空态各放了一份标签栏，切分支时
                // 实例会被销毁重建，状态留在这里才不会被清掉（否则每次切换都直接落位）
                val tabs = remember { FolderTabsState() }
                LaunchedEffect(filter, tabs.bounds) {
                    val i = TaskFilter.entries.indexOf(filter)
                    val (l, r) = tabs.bounds[i]
                    if (r <= 0f) return@LaunchedEffect // 还没量出来
                    val from = tabs.shown
                    tabs.shown = i
                    if (from == -1 || from == i) {
                        // 首次量出、计数变了：不是用户切换，直接落位
                        tabs.left.snapTo(l)
                        tabs.right.snapTo(r)
                        tabs.ready = true
                    } else {
                        // 向右切：右块 240ms 先到、左块 420ms 跟上；向左切互换
                        val movingRight = i > from
                        launch { tabs.left.animateTo(l, tween(if (movingRight) 420 else 240, easing = FastOutSlowInEasing)) }
                        launch { tabs.right.animateTo(r, tween(if (movingRight) 240 else 420, easing = FastOutSlowInEasing)) }
                    }
                }

                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Primer.BackgroundPrimary)
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    // 头部：统一顶栏（返回小卡 + 标题小卡），右侧是记录操作入口（汉堡卡 + 浮窗）
                    PageHeaderScaffold(
                        title = stringResource(R.string.nav_tasks),
                        onBack = onBack,
                        backLabel = stringResource(R.string.action_back),
                        actions = {
                            TaskMenuEntry(total = tasks.size, onPick = { mode -> clearMode = mode; confirmed = false })
                        },
                    ) { pv ->
                        Column(Modifier.fillMaxSize()) {
                            // 筛选标签栏与反馈文字并入列表首位（2026-12-17 裁决）：跟着列表一起从顶栏底下穿过去；
                            // 清理动作收进顶栏的汉堡浮窗（843），底部不再有固定的操作条，列表铺到页面底
                            if (shown.isEmpty()) {
                                // 空态没有列表可滚：标签栏留在顶栏下面，筛空了才切得回去
                                Column(Modifier.weight(1f).fillMaxWidth().padding(top = pv.calculateTopPadding())) {
                                    TaskFolderTabs(filter = filter, tasks = tasks, tabs = tabs, onSelect = { filter = it })
                                    feedback?.let {
                                        Text(it, fontSize = 12.sp, color = Primer.Green500, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                                    }
                                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(stringResource(R.string.state_no_task_records), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                stringResource(R.string.note_task_records_hint),
                                                fontSize = 12.sp,
                                                color = Primer.TextTertiary,
                                            )
                                        }
                                    }
                                }
                            } else {
                                BranchbaseLazyColumn(Modifier.weight(1f), contentPadding = pv) {
                                    item { TaskFolderTabs(filter = filter, tasks = tasks, tabs = tabs, onSelect = { filter = it }) }
                                    feedback?.let {
                                        item { Text(it, fontSize = 12.sp, color = Primer.Green500, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
                                    }
                                    items(shown, key = { it.id }) { t ->
                                        // 任务完成/删除时让整行平滑收起，而不是「啪」地消失
                                        Box(Modifier.animateItem()) {
                                            TaskCard(
                                                task = t,
                                                // 运行中的终端记录：点开直接回到那条会话；会话已不在就照常进详情。
                                                onOpen = { if (!openTerminalSession(context, t)) detail = t },
                                                onDelete = {
                                                    scope.launch {
                                                        TaskStore.delete(context, t.id)
                                                        reload()
                                                        feedback = context.getString(R.string.toast_deleted_record, t.id)
                                                    }
                                                },
                                                onEnd = if (isRunningTerminal(t)) {
                                                    { confirmEnd = t }
                                                } else {
                                                    null
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                clearMode?.let { mode ->
                    val finished = tasks.count { it.status != TaskStatus.RUNNING }
                    val running = tasks.count { it.status == TaskStatus.RUNNING }
                    AlertDialog(
                        onDismissRequest = { clearMode = null },
                        title = { Text(stringResource(mode.titleRes)) },
                        text = {
                            Column {
                                Text(
                                    when (mode) {
                                        TaskClearMode.FINISHED -> stringResource(R.string.confirm_clear_finished_body, finished, running)
                                        TaskClearMode.UNFINISHED -> stringResource(R.string.confirm_clear_unfinished_body, running, finished)
                                        TaskClearMode.ALL -> stringResource(R.string.confirm_clear_all_body, finished, running)
                                    },
                                    fontSize = 13.sp,
                                    color = Primer.TextSecondary,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.note_records_local_only), fontSize = 12.sp, color = Primer.TextTertiary)
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    Modifier.clickable { confirmed = !confirmed },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier
                                            .size(18.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .border(2.dp, if (confirmed) Primer.Red500 else Primer.Border, RoundedCornerShape(4.dp))
                                            .then(if (confirmed) Modifier.background(Primer.Red500) else Modifier),
                                        contentAlignment = Alignment.Center,
                                    ) { if (confirmed) Text("✓", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.confirm_clear_records_checkbox), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                enabled = confirmed,
                                onClick = {
                                    scope.launch {
                                        val n = when (mode) {
                                            TaskClearMode.FINISHED -> TaskStore.clearFinished(context)
                                            TaskClearMode.UNFINISHED -> TaskStore.clearUnfinished(context)
                                            TaskClearMode.ALL -> TaskStore.clearAll(context)
                                        }
                                        clearMode = null
                                        reload()
                                        feedback = context.getString(R.string.toast_cleared_records, n)
                                    }
                                },
                            ) { Text(stringResource(R.string.action_clear_records), color = if (confirmed) Primer.Red500 else Primer.TextTertiary) }
                        },
                        dismissButton = { TextButton(onClick = { clearMode = null }) { Text(stringResource(R.string.action_cancel)) } },
                    )
                }

                // 结束终端会话：shell 与它正在跑的子进程一起被杀，先确认。
                confirmEnd?.let { target ->
                    AlertDialog(
                        onDismissRequest = { confirmEnd = null },
                        title = { Text(stringResource(R.string.confirm_end_terminal_session_title)) },
                        text = { Text(stringResource(R.string.confirm_end_terminal_session_body), fontSize = 13.sp, color = Primer.TextSecondary) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    TerminalTaskRegistry.port?.endSession(target.id)
                                    confirmEnd = null
                                },
                            ) { Text(stringResource(R.string.action_end_terminal_session), color = Primer.Red500) }
                        },
                        dismissButton = { TextButton(onClick = { confirmEnd = null }) { Text(stringResource(R.string.action_cancel)) } },
                    )
                }
                    }
                }
            }
        }

        @Composable
        private fun BottomBtn(label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
            Box(
                modifier
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, color, RoundedCornerShape(8.dp))
                    .background(Primer.BackgroundPrimary)
                    .clickable { onClick() }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color)
            }
        }

        @Composable
        private fun TaskCard(task: TaskRecord, onOpen: () -> Unit, onDelete: () -> Unit, onEnd: (() -> Unit)? = null) {
            // 状态 → 图标牌：颜色沿用原来那四档，图标替掉 9dp 圆点（圆点只说「有状态」，
            // 图标能说「什么状态」，且与别处列表同一套 tint 语言）。
            val (statusRole, statusIcon) = when (task.status) {
                TaskStatus.RUNNING -> TintRole.ACCENT to BranchbaseIcons.Filled.PlayArrow
                TaskStatus.SUCCESS -> TintRole.SUCCESS to BranchbaseIcons.Filled.Check
                TaskStatus.FAILED -> TintRole.DANGER to BranchbaseIcons.Filled.Close
                TaskStatus.CANCELED -> TintRole.NEUTRAL to BranchbaseIcons.Filled.Remove
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    // 1.4.68：描边卡 → 共用卡片面（白面 + 4dp 阴影、12dp 圆角），卡距 4 → 3dp；
                    // 同时把行内竖向留白从 11dp 收到 8dp、段落间隙 5/9 → 4/7（决策四：收紧密度）。
                    .padding(horizontal = 16.dp, vertical = 3.dp)
                    .cardSurface()
                    .clickable { onOpen() },
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TintChip(
                        statusIcon,
                        statusRole,
                        contentDescription = stringResource(task.status.labelRes),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        task.title,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextPrimary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        task.kind.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Primer.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Primer.Gray150)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    // 运行中的终端记录多一个「结束」（杀会话）；「删除」仍只删记录。
                    if (onEnd != null) {
                        Text(
                            stringResource(R.string.action_end_terminal_session),
                            fontSize = 11.sp,
                            color = Primer.Red500,
                            modifier = Modifier.clickable { onEnd() },
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        stringResource(R.string.action_delete),
                        fontSize = 11.sp,
                        color = Primer.Red500,
                        modifier = Modifier.clickable { onDelete() },
                    )
                }
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.label_started_at, formatTime(task.createdAt)), fontSize = 11.5.sp, color = Primer.TextTertiary)
                        Text(
                            if (task.status == TaskStatus.RUNNING) stringResource(R.string.label_running_for, formatDuration(System.currentTimeMillis() - task.createdAt))
                            else stringResource(R.string.label_took, formatDuration((task.finishedAt ?: task.updatedAt) - task.createdAt)),
                            fontSize = 11.5.sp,
                            color = Primer.TextTertiary,
                        )
                        Text(stringResource(task.status.labelRes), fontSize = 11.5.sp, color = Primer.TextTertiary)
                    }
                    if (task.detail.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            task.detail,
                            fontSize = 11.5.sp,
                            color = if (task.status == TaskStatus.FAILED) Primer.Red500 else Primer.TextSecondary,
                            maxLines = 2,
                        )
                    }
                    if (task.status == TaskStatus.RUNNING) {
                        Spacer(Modifier.height(7.dp))
                        if (task.progress in 0..100) {
                            LinearProgressIndicator(
                                progress = { task.progress / 100f },
                                modifier = Modifier.fillMaxWidth().height(5.dp),
                                color = Primer.Blue500,
                                trackColor = Primer.Gray200,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(5.dp),
                                color = Primer.Blue500,
                                trackColor = Primer.Gray200,
                            )
                        }
            }
        }
    }
}

/** 浮窗里的三种清理方式（都要过二次确认）。 */
private enum class TaskClearMode(@StringRes val titleRes: Int) {
    /** 已结束：成功 / 失败 / 取消，保留运行中。 */
    FINISHED(R.string.action_clear_finished_records),

    /** 未完成：只删运行中的记录，保留已结束。 */
    UNFINISHED(R.string.action_clear_unfinished_records),

    /** 全部：连运行中的记录一起删。 */
    ALL(R.string.action_clear_all_task_records),
}

/** 运行中的终端会话记录（会话还活着）。 */
private fun isRunningTerminal(task: TaskRecord): Boolean =
    task.kind == TaskKind.TERMINAL && task.status == TaskStatus.RUNNING

/**
 * 运行中的终端记录：打开终端页并切到那条会话。
 *
 * @return `false` = 没有终端能力，或会话已不在（进程重启过），调用方照常进详情。
 */
private fun openTerminalSession(context: Context, task: TaskRecord): Boolean =
    isRunningTerminal(task) && TerminalTaskRegistry.port?.openSession(context, task.id) == true

/** 浮窗宽度：一行条数 + 三行短标签；按俄语 / 法语那几行的长度取 230dp。 */
private val TaskMenuPanelWidth = 230.dp

/** 浮层卡圆角（与 issue 筛选、发布页数量卡、语言筛选浮窗同档）。 */
private val TaskMenuPanelShape = RoundedCornerShape(16.dp)

/** 浮窗外圈留给阴影的边距（窗口比内容大一圈，阴影不被裁）。 */
private val TaskMenuShadowRoom = 8.dp

/** 入口卡（32dp）+ 与浮窗之间 4dp 的缝：浮窗顶边落在入口的下沿。 */
private val TaskMenuAnchorHeight = 36.dp

/**
 * 任务页顶栏右端的**记录操作入口**：汉堡卡 + 浮窗（2026-12-30 用户裁决）。
 *
 * 原来这里是「N 条记录」四个字，页面底部另有一条固定的操作条（清理已完成 / 全部清除）。
 * 裁决：条数与两项清理都收进浮窗，再加一项「清除未完成」（只删运行中的记录），底部操作条撤掉。
 *
 * 入口卡与返回小卡同形（[FloatCardRowHeight] 32dp / [FloatCardShape] 9dp / Subtle 阴影 / 18dp 图标）；
 * 浮窗与 issue 页筛选、发布页数量卡、「仓库」Tab 语言筛选同一套 `Popup`：
 * 贴入口下沿、右对齐、缩放原点取右上角，收起动画播完才卸载。
 */
@Composable
private fun TaskMenuEntry(total: Int, onPick: (TaskClearMode) -> Unit) {
    // 不落盘：进程重建后浮窗不该自己弹出来
    var open by remember { mutableStateOf(false) }
    // 显隐走 MutableTransitionState（与 issue / 发布页 / 语言筛选浮窗同一套）：收起动画播完才卸载，
    // 卸载后不留一个透明窗口吃点击。
    val popupState = remember { MutableTransitionState(false) }
    val density = LocalDensity.current
    Box {
        FloatingCardButton(
            onClick = { open = true; popupState.targetState = true },
            modifier = Modifier.size(FloatCardRowHeight),
            shape = FloatCardShape,
            level = CardShadowLevel.Subtle,
            contentPadding = PaddingValues(0.dp),
        ) {
            Icon(
                BranchbaseIcons.Filled.Menu,
                contentDescription = stringResource(R.string.action_more),
                tint = if (open) Primer.Blue500 else Primer.IconPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
        if (popupState.currentState || popupState.targetState) {
            Popup(
                alignment = Alignment.TopEnd,
                // 横向 +8dp：浮窗外圈留给阴影的那一圈垫在入口与窗口之间，抵消掉之后卡面右缘正好与入口右缘对齐
                offset = IntOffset(
                    with(density) { TaskMenuShadowRoom.roundToPx() },
                    with(density) { TaskMenuAnchorHeight.roundToPx() },
                ),
                onDismissRequest = { open = false; popupState.targetState = false },
                properties = PopupProperties(focusable = true),
            ) {
                // 外层 Column：给 AnimatedVisibility 一个明确的 ColumnScope 接收者
                Column {
                    AnimatedVisibility(
                        visibleState = popupState,
                        enter = bubbleEnter(TransformOrigin(1f, 0f)),
                        exit = bubbleExit(TransformOrigin(1f, 0f)),
                    ) {
                        TaskMenuPanel(
                            total = total,
                            // 先落动作（开确认弹窗）再收起
                            onPick = { mode -> onPick(mode); open = false; popupState.targetState = false },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 浮窗内容：一行条数（纯信息、不可点）+ 三行清理动作。
 *
 * 行用共用的 [DrawerOptionRow]（与发布页数量卡浮窗同一套行卡）；图标牌的颜色跟着任务卡的状态语言走 ——
 * 已完成 = 绿勾、运行中 = 主色播放、全部清除 = 红色垃圾桶。
 */
@Composable
private fun TaskMenuPanel(total: Int, onPick: (TaskClearMode) -> Unit) {
    Column(Modifier.padding(TaskMenuShadowRoom).width(TaskMenuPanelWidth)) {
        Column(
            Modifier
                .cardShadow(CardShadowLevel.Float, TaskMenuPanelShape)
                .background(Primer.BackgroundPrimary, TaskMenuPanelShape)
                .border(1.dp, Primer.Border, TaskMenuPanelShape)
                .padding(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    BranchbaseIcons.Filled.Checklist,
                    contentDescription = null,
                    tint = Primer.TextTertiary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    pluralStringResource(R.plurals.label_record_count, total, total),
                    fontSize = 12.sp,
                    color = Primer.TextSecondary,
                )
            }
            Spacer(Modifier.height(4.dp))
            DrawerOptionRow(
                label = stringResource(R.string.action_clear_completed),
                secondary = null,
                count = null,
                selected = false,
                onClick = { onPick(TaskClearMode.FINISHED) },
                leading = { TintChip(BranchbaseIcons.Filled.DoneAll, role = TintRole.SUCCESS, size = 22.dp, corner = 7.dp, iconSize = 13.dp) },
            )
            DrawerOptionRow(
                label = stringResource(R.string.action_clear_unfinished),
                secondary = null,
                count = null,
                selected = false,
                onClick = { onPick(TaskClearMode.UNFINISHED) },
                leading = { TintChip(BranchbaseIcons.Filled.PlayArrow, role = TintRole.ACCENT, size = 22.dp, corner = 7.dp, iconSize = 13.dp) },
            )
            DrawerOptionRow(
                label = stringResource(R.string.action_clear_all),
                secondary = null,
                count = null,
                selected = false,
                onClick = { onPick(TaskClearMode.ALL) },
                leading = { TintChip(BranchbaseIcons.Filled.Delete, role = TintRole.DANGER, size = 22.dp, corner = 7.dp, iconSize = 13.dp) },
            )
        }
    }
}

/**
 * 文件夹式标签栏（任务筛选）：选中项与下方内容区同色连成一体。
 *
 * - 选中项顶部圆角、两侧直、底部不封口；左右两块背景各只磨圆内侧那个下角。
 * - 文字钉在原地：字重恒定，切换时只改两块背景的宽度。
 *   向右切：右块 240ms 先到、左块 420ms 跟上；向左切互换。
 * - 两块宽度按选中项量出来的实际边界算（px，保留小数参与动画，落位时才取整）。
 * - 原有功能保留：四档筛选、计数、横向滚动。
 * - 动效状态在 [tabs] 里，由调用方放在列表态 / 空态两个分支之上（见 [FolderTabsState]）。
 *
 * 并入列表首位（2026-12-17 裁决）；空态时也留着 —— 筛空了得能切回去。
 */
@Composable
private fun TaskFolderTabs(filter: TaskFilter, tasks: List<TaskRecord>, tabs: FolderTabsState, onSelect: (TaskFilter) -> Unit) {
    val entries = TaskFilter.entries
    val selected = entries.indexOf(filter)
    val stripColor = Primer.Gray150
    val tabColor = Primer.BackgroundPrimary
    val corner = 10.dp
    val stripHeight = 38.dp

    // 背景块画在这一行自己的坐标里（跟着内容一起横滚），不参与排版：文字位置只由文字决定
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .height(stripHeight)
            .drawBehind {
                if (!tabs.ready) return@drawBehind
                // 动画按小数 px 算；落位取整到整像素 —— 相邻两块都停在半像素上时，
                // 两条抗锯齿直边叠在一起会漏一条发丝缝
                val l = tabs.left.value.roundToInt().toFloat()
                val r = tabs.right.value.roundToInt().toFloat()
                val w = size.width
                val h = size.height
                val rad = corner.toPx()
                // 选中项底下垫一块条色：只在它的两个上角露出来
                drawRect(stripColor, Offset(l, 0f), Size(r - l, h))
                // 选中项：内容区颜色，顶部圆角、两侧直、底部不封口
                drawPath(
                    Path().apply {
                        addRoundRect(
                            RoundRect(
                                rect = Rect(l, 0f, r, h),
                                topLeft = CornerRadius(rad, rad),
                                topRight = CornerRadius(rad, rad),
                                bottomLeft = CornerRadius.Zero,
                                bottomRight = CornerRadius.Zero,
                            ),
                        )
                    },
                    tabColor,
                )
                // 左背景：只磨圆右下角
                drawPath(
                    Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, l, h), bottomRight = CornerRadius(rad, rad))) },
                    stripColor,
                )
                // 右背景：只磨圆左下角
                drawPath(
                    Path().apply { addRoundRect(RoundRect(Rect(r, 0f, w, h), bottomLeft = CornerRadius(rad, rad))) },
                    stripColor,
                )
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(16.dp))
        entries.forEachIndexed { i, f ->
            val n = when (f) {
                TaskFilter.ALL -> tasks.size
                TaskFilter.RUNNING -> tasks.count { it.status == TaskStatus.RUNNING }
                TaskFilter.SUCCESS -> tasks.count { it.status == TaskStatus.SUCCESS }
                TaskFilter.FAILED -> tasks.count { it.status == TaskStatus.FAILED }
            }
            Box(
                Modifier
                    .height(stripHeight)
                    .onGloballyPositioned { c ->
                        val l = c.positionInParent().x
                        val r = l + c.size.width
                        if (tabs.bounds[i] != (l to r)) tabs.bounds = tabs.bounds.toMutableList().also { it[i] = l to r }
                    }
                    .clickable { onSelect(f) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${stringResource(f.labelRes)} $n",
                    fontSize = 12.5.sp,
                    // 字重恒定：选中变粗会让字宽变，文字就跟着挪了
                    fontWeight = FontWeight.Medium,
                    color = if (i == selected) Primer.TextPrimary else Primer.TextSecondary,
                )
            }
        }
        Spacer(Modifier.width(16.dp))
    }
}

/**
 * 标签栏的动效状态。
 *
 * 列表态与空态两个分支各放了一份标签栏，切分支时实例会被销毁重建；状态放在两个分支之上，
 * 才不会被清掉 —— 状态跟着实例走的话，每次切换都直接落位、看不到动效。
 */
private class FolderTabsState {
    /** 各标签的左右边界（条内坐标，px） */
    var bounds by mutableStateOf(List(TaskFilter.entries.size) { 0f to 0f })

    /** 背景块当前落在哪个标签上（-1 = 还没落过） */
    var shown by mutableIntStateOf(-1)

    /** 量出边界并落位之后才画背景块 */
    var ready by mutableStateOf(false)

    /** 选中项的左右边界：只有用户切换才做动画 */
    val left = Animatable(0f)
    val right = Animatable(0f)
}

@Composable
private fun TaskDetailScreen(task: TaskRecord, onBack: () -> Unit, onDelete: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        PageHeaderScaffold(
            title = stringResource(R.string.label_task_details),
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
            actions = { Text("#${task.id}", fontSize = 12.sp, color = Primer.TextTertiary) },
        ) { pv ->
            Column(Modifier.fillMaxSize().padding(pv)) {

                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    DetailCard(stringResource(R.string.label_basic_info)) {
                        DetailRow(stringResource(R.string.nav_tasks), task.title)
                        DetailRow(stringResource(R.string.label_type), stringResource(R.string.label_task_kind, task.kind.label, if (task.durable) stringResource(R.string.label_long_task) else stringResource(R.string.label_short_task)), mono = true)
                        DetailRow(
                            stringResource(R.string.label_status), stringResource(task.status.labelRes),
                            valueColor = when (task.status) {
                                TaskStatus.RUNNING -> Primer.Blue500
                                TaskStatus.SUCCESS -> Primer.Green500
                                TaskStatus.FAILED -> Primer.Red500
                                TaskStatus.CANCELED -> Primer.Gray500
                            },
                        )
                        DetailRow(stringResource(R.string.label_started), formatDateTime(task.createdAt), mono = true)
                        task.finishedAt?.let { DetailRow(stringResource(R.string.label_finished), formatDateTime(it), mono = true) }
                        DetailRow(
                            stringResource(R.string.label_duration),
                            formatDuration((task.finishedAt ?: task.updatedAt) - task.createdAt),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    DetailCard(stringResource(R.string.label_details)) {
                        Text(
                            task.detail.ifBlank { stringResource(R.string.label_none) },
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (task.status == TaskStatus.FAILED) Primer.Red500 else Primer.TextSecondary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    DetailCard(stringResource(R.string.label_storage)) {
                        DetailRow(stringResource(R.string.label_location), stringResource(R.string.label_storage_local), mono = true)
                        DetailRow(stringResource(R.string.action_update), formatDateTime(task.updatedAt), mono = true)
                    }
                }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BottomBtn(stringResource(R.string.action_back), Primer.TextSecondary, Modifier.weight(1f)) { onBack() }
                BottomBtn(stringResource(R.string.action_delete_record), Primer.Red500, Modifier.weight(1f)) { onDelete() }
            }
            }
        }
    }
}

@Composable
private fun DetailCard(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Primer.Border, RoundedCornerShape(10.dp)),
    ) {
        Text(
            title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.TextSecondary,
            modifier = Modifier.fillMaxWidth().background(Primer.Gray150).padding(horizontal = 12.dp, vertical = 9.dp),
        )
        content()
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    mono: Boolean = false,
    valueColor: Color = Primer.TextPrimary,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text(label, fontSize = 12.5.sp, color = Primer.TextTertiary, modifier = Modifier.width(74.dp))
        Text(
            value,
            fontSize = 12.5.sp,
            color = valueColor,
            fontFamily = if (mono) FontFamily.Monospace else null,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun formatTime(ms: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))

private fun formatDateTime(ms: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(ms))

private fun formatDuration(ms: Long): String {
    if (ms < 1000) return "${ms}ms"
    val s = ms / 1000
    if (s < 60) return "${s}s"
    val m = s / 60
    if (m < 60) return "${m}m ${s % 60}s"
    return "${m / 60}h ${m % 60}m"
}

/**
 * 任务页路由：列表（第 0 层）与详情（第 1 层）。
 *
 * 层级差决定方向 —— 进详情从右滑入、返回向右滑出。
 */
private sealed interface TaskRoute : PageLevel {

    data object List : TaskRoute {
        override val depth: Int get() = 0
    }

    data class Detail(val task: TaskRecord) : TaskRoute {
        override val depth: Int get() = 1
    }
}
