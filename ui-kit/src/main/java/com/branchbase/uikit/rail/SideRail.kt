package com.branchbase.uikit.rail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.LocalIsDarkTheme
import com.branchbase.uikit.theme.selectionColor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

// ───────────────────────── 版式常量（具名，调用处不散落数字） ─────────────────────────

/** 侧栏本体宽。 */
internal val RailWidth = 60.dp

/** 图标格高（命中区 = 整格 `RailWidth × RailCellHeight`，视觉只有一枚图标）。 */
internal val RailCellHeight = 52.dp

/** 图标视觉尺寸。 */
internal val RailIconSize = 20.dp

/** 握柄视觉宽 / 拖动中加粗后的宽。 */
internal val RailHandleVisualWidth = 6.dp
internal val RailHandleDragWidth = 8.dp

/** 握柄视觉高。 */
internal val RailHandleVisualHeight = 44.dp

/** 握柄命中区（视觉尺寸 ≠ 命中区；命中区做成整条边会把正文右缘一整列的滚动与点击全吃掉）。 */
internal val RailHandleHitWidth = 48.dp
internal val RailHandleHitHeight = 56.dp

/** 段与段之间的留白（② 段不足一屏时 ③ 段紧随其后）。 */
internal val RailSectionGap = 14.dp

/** 侧栏上下边缘的具名留白（底边 = 宿主给的让位值 + 这一档）。 */
internal val RailEdgeGap = 8.dp

/** 组件页宽度：`max(268, min(360, 屏宽 × 2/3))` —— 下限保证内容不窄于现状。 */
internal val RailSheetMinWidth = 268.dp
internal val RailSheetMaxWidth = 360.dp
internal const val RailSheetWidthFraction = 2f / 3f
internal val RailSheetPadding = 12.dp
internal val RailSheetBorderWidth = 1.dp
internal val RailSheetShape = RoundedCornerShape(14.dp)

/** 遮罩的压暗程度（黑色加具名透明度，见 `RailSheet.kt` 的说明）。 */
internal const val RailScrimAlpha = 0.32f

/** 状态胶囊：定宽、两行上限、文字不随字体缩放放大。 */
internal val RailCapsuleWidth = 48.dp
internal val RailCapsuleMaxHeight = 52.dp
internal val RailCapsulePrimarySize = 10.dp
internal val RailCapsuleSecondarySize = 9.dp
internal val RailCapsuleIconSize = 14.dp
internal val RailCapsuleDotSize = 6.dp
internal const val RailCapsuleLargeFontScale = 2f

/** 图标格 / 握柄 / 提示条的形状。 */
internal val RailCellShape = RoundedCornerShape(10.dp)
internal val RailHandleShape = RoundedCornerShape(999.dp)
internal val RailHintShape = RoundedCornerShape(10.dp)

/** 收起态握柄上的徽标。 */
internal val RailBadgeSize = 6.dp
internal val RailBadgeGap = 2.dp

/** ② 段滚动时边缘渐隐的高度（滚动条隐藏，所以必须有滚动提示）。 */
internal val RailScrollFadeHeight = 24.dp

/** 不可用项被按下时的瞬时提示。 */
internal val RailHintMaxWidth = 220.dp
internal val RailHintPadding = 10.dp
internal val RailHintLift = 24.dp
internal val RailHintTextSize = 12.sp
internal const val RailHintMillis = 2400L

/**
 * 三段式侧边工作栏的**容器**。
 *
 * ## 容器做什么、不做什么
 *
 * - **状态上提**：[stage] 与 [dock] 都由宿主持有，容器只渲染并把意图回传（[onStageChange] / [onDockChange]）。
 *   状态必须住在页面级：住在内容组件内部的话，一进全屏子页那一支就离开组合，层级会被静默重置。
 * - **不接返回键**：容器所在的模块没有 activity 依赖，物理上挂不了；宿主挂**一个**返回处理器
 *   （`enabled = railDepth(stage) > 0`），逐层退用 [railBack]。
 * - **不打日志**：[onLog] 把事件交给宿主落盘（容器的模块里没有日志门面）。
 * - **不碰资源类**：文案全部由宿主传已解析的 [String]；图标只用既有图标清单。
 * - **不认识宿主**：只认识 [RailContribution]（固定件 / 组件 / 动作 / 「更多」/ 徽标）。
 *
 * ## 三段
 *
 * ① 握柄段（握柄 → 各宿主固定件按 [contributions] 顺序 → 「收起」永远在最下）；
 * ② 组件段（页面声明的组件，不足一屏不拉伸；超过一屏才滚、隐藏滚动条、边缘渐隐、选中项自动滚回可见区）；
 * ③ 动作段（最多 4 个动作位，含固定槽位的空槽；放不下的与各宿主的低频动作进**一枚**「更多」）。
 *
 * ## 根层穿透
 *
 * 容器自身的根 `Box` **不挂**指针输入：只有握柄、图标格、组件页与遮罩接指针，
 * 其余完全穿透 —— 否则根层会把正文与底栏的触摸全吃掉。
 *
 * ## 让位
 *
 * 侧栏底边 = [bottomReserved] + 具名留白；组件页与提示条走**同一条**让位线。
 * 让位值由宿主注入（根层读壳子实测的那个值），容器里不写死任何让位高度。
 *
 * @param stage 当前状态（收起 / 展开 / 组件页 / 子页）。
 * @param onStageChange 状态迁移（宿主据此更新自己的 state）。
 * @param dock 停靠边与纵向位置（会话里记住，离开页面再回来仍是原位）。
 * @param onDockChange 握柄拖动松手后的新停靠。
 * @param contributions 各宿主在当前页的声明，按注册顺序；**空列表 = 侧栏整体不出现**。
 * @param bottomReserved 底部让位高度（宿主从根层读到的实测值）。
 * @param collapseLabel ① 段「收起」的读屏名（展开态握柄也用它）。
 * @param expandLabel 收起态握柄的读屏名（**必填**：容器无资源类，文案一律由宿主传）。
 * @param moreLabel ③ 段「更多」那一枚的读屏名（**必填**，同上）。
 * @param onLog 事件回调（宿主落盘；[RailEvent.Back] 由宿主自己产出）。
 */
@Composable
fun SideRail(
    stage: RailStage,
    onStageChange: (RailStage) -> Unit,
    dock: RailDock,
    onDockChange: (RailDock) -> Unit,
    contributions: List<RailContribution>,
    bottomReserved: Dp,
    collapseLabel: String,
    expandLabel: String,
    moreLabel: String,
    onLog: (RailLogEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 防御性归一：选中的组件已不在声明里 → 收起组件页（宿主只管页面切换、返回键、让位与日志）
    val declared = remember(contributions) {
        contributions.flatMap { it.components }.map { it.id }.toSet()
    }
    LaunchedEffect(declared, stage) {
        val next = railAfterDeclarationChange(stage, declared)
        if (next != stage) onStageChange(next)
    }
    if (contributions.isEmpty()) return

    // ── 合并：跨宿主去重 + 顺序稳定（previousIds 由容器记住） ──
    val previousIds = remember { ArrayList<String>() }
    val components = mergeRailItems(previousIds, contributions.map { it.components }) { it.id }
    SideEffect {
        previousIds.clear()
        previousIds.addAll(components.map { it.id })
    }
    val actionLayout = layoutRailActions(
        sources = contributions.map { it.actions },
        idOf = { it.id },
        pinnedOf = { it.pinned },
        presentOf = { it.present },
        overflowOf = { it.overflow },
    )
    val fixedItems = mergeRailItems(emptyList(), contributions.map { it.fixed }) { it.id }
    val badges = mergeRailItems(emptyList(), contributions.map { it.badges }) { it.id }
    val hostMore = mergeRailItems(emptyList(), contributions.map { it.more }) { it.id }
    val overflowEntries = actionLayout.overflow.map { action ->
        RailMoreEntry(
            id = action.id,
            icon = action.icon,
            label = action.label,
            enabled = action.enabled,
            unavailableReason = action.unavailableReason,
            onClick = action.onClick,
        )
    }
    val moreEntries = mergeRailItems(emptyList(), listOf(hostMore, overflowEntries)) { it.id }

    val depth = railDepth(stage)
    val selectedId = selectedComponentOf(stage)
    val bodyVisible = depth >= 1
    val sheetVisible = depth >= 2

    // ── 不可用项的瞬时提示（点击必须有事发生，不做成静默的死按钮） ──
    // tick 作键：同一句原因连点两次也要重新计时（值不变时以 hint 作键不会重启 effect）
    var hint by remember { mutableStateOf<String?>(null) }
    var hintTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(hintTick) {
        if (hint == null) return@LaunchedEffect
        delay(RailHintMillis)
        hint = null
    }
    // 原因**建议必填**；宿主只写 `available = false` / `enabled = false` 而没给原因时，
    // 调用点用该项的 `label` 兜底 —— 这里无条件记一条并给提示（不可用项点击必须有事发生）。
    val showHint: (String) -> Unit = { reason ->
        onLog(RailLogEvent(RailEvent.Unavailable, null, null, depth))
        hint = reason
        hintTick += 1
    }

    // ── 事件：全部从状态迁移派生（选中态是派生值，事件也是） ──
    val tracker = remember { RailStageTracker() }
    LaunchedEffect(stage) {
        val previous = tracker.previous
        tracker.previous = stage
        if (previous == null || previous == stage) return@LaunchedEffect
        val prevDepth = railDepth(previous)
        val newDepth = railDepth(stage)
        val prevComponent = selectedComponentOf(previous)
        val newComponent = selectedComponentOf(stage)
        fun hostOf(id: String?): String? =
            if (id == null) null else contributions.firstOrNull { c -> c.components.any { it.id == id } }?.hostId
        if (prevDepth >= 2) {
            if (prevDepth == 3) {
                onLog(RailLogEvent(RailEvent.SubClose, prevComponent, hostOf(prevComponent), prevDepth))
            }
            onLog(RailLogEvent(RailEvent.SheetClose, prevComponent, hostOf(prevComponent), prevDepth))
        }
        when {
            newDepth == 0 && prevDepth >= 1 ->
                onLog(RailLogEvent(RailEvent.Collapse, null, null, newDepth))
            newDepth == 1 && prevDepth == 0 ->
                onLog(RailLogEvent(RailEvent.Expand, null, null, newDepth))
        }
        if (newDepth >= 2) {
            if (prevDepth >= 2 && prevComponent != newComponent) {
                onLog(RailLogEvent(RailEvent.SheetSwitch, newComponent, hostOf(newComponent), newDepth))
            } else if (prevDepth < 2) {
                onLog(RailLogEvent(RailEvent.SheetOpen, newComponent, hostOf(newComponent), newDepth))
            }
            if (newDepth == 3) {
                onLog(RailLogEvent(RailEvent.SubOpen, newComponent, hostOf(newComponent), newDepth))
            }
        }
    }
    LaunchedEffect(components.map { it.id }) {
        onLog(RailLogEvent(RailEvent.Recompute, null, null, depth))
    }

    // ── 关闭组件页后焦点回到触发它的那个组件按钮 ──
    val focusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val lastSelected = remember { mutableStateOf<String?>(null) }
    SideEffect { if (depth >= 2) lastSelected.value = selectedId }
    LaunchedEffect(depth) {
        if (depth != 1) return@LaunchedEffect
        val id = lastSelected.value ?: return@LaunchedEffect
        val requester = focusRequesters[id] ?: return@LaunchedEffect
        runCatching { requester.requestFocus() }
    }

    // ── 让位线：底边 = 宿主给的让位值 + 具名留白（组件页与提示条走同一条） ──
    val density = LocalDensity.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + RailEdgeGap
    val bottomInset = bottomReserved + RailEdgeGap
    val railBackground = if (LocalIsDarkTheme.current) Primer.BackgroundSecondary else Primer.Gray150

    // 同一时刻只有一个运动体：本体退场排在组件页退场之后
    val previousDepth = rememberRailPreviousDepth(depth)
    val bodyReveal = rememberRailReveal(
        visible = bodyVisible,
        durationMs = railBodyRevealMs(),
        delayMs = if (!bodyVisible && previousDepth >= 2) railSheetRevealMs() else 0,
    )
    val sheetReveal = rememberRailReveal(visible = sheetVisible, durationMs = railSheetRevealMs())

    // 退场期间仍按最后一次的组件页状态画：否则状态一改面板就当帧消失，位移白播
    val lastSheetStage = remember { mutableStateOf<RailStage?>(null) }
    SideEffect { if (depth >= 2) lastSheetStage.value = stage }
    val sheetStage = if (depth >= 2) stage else (lastSheetStage.value ?: stage)

    val handleDescription = buildString {
        append(if (bodyVisible) collapseLabel else expandLabel)
        if (!bodyVisible) {
            badges.forEach { badge ->
                if (badge.description.isNotBlank()) {
                    append(' ')
                    append(badge.description)
                }
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val containerWidth = maxWidth
        val containerHeight = maxHeight
        val containerWidthPx = with(density) { containerWidth.toPx() }
        val containerHeightPx = with(density) { containerHeight.toPx() }
        val topInsetPx = with(density) { topInset.toPx() }
        val bottomInsetPx = with(density) { bottomInset.toPx() }
        val bodyTravelPx = with(density) { RailWidth.toPx() } * (if (dock.side == RailSide.Right) 1f else -1f)

        // 遮罩 + 组件页（层级 ≥ 2）：遮罩在根层，盖住正文与悬浮底栏
        if (sheetVisible || sheetReveal.composed) {
            RailSheetHost(
                stage = sheetStage,
                components = components,
                side = dock.side,
                containerWidth = containerWidth,
                containerHeight = containerHeight,
                topInset = topInset,
                bottomInset = bottomInset,
                reveal = sheetReveal,
                interactive = sheetVisible,
                onClose = { onStageChange(railCloseSheet(stage)) },
                onOpenSub = { subId -> onStageChange(railOpenSub(stage, subId)) },
                // 退场期（depth < 2）不回头改状态：这时 `stage` 已经是收起 / 展开，
                // 再写一次只会多一条日志、让宿主白转一圈
                onDeclaredMissing = { if (depth >= 2) onStageChange(railCloseSheet(stage)) },
            )
        }

        // 本体（层级 ≥ 1）：① 握柄段 → ② 组件段 → ③ 动作段
        if (bodyVisible || bodyReveal.composed) {
            Column(
                modifier = Modifier
                    .align(if (dock.side == RailSide.Right) Alignment.TopEnd else Alignment.TopStart)
                    .width(RailWidth)
                    .fillMaxHeight()
                    .padding(top = topInset, bottom = bottomInset)
                    .railRevealLayer(bodyReveal, bodyTravelPx)
                    .background(railBackground),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // ① 握柄段：握柄是浮动件（画在本体之上），这里给它留位；「收起」永远在最下
                Spacer(Modifier.height(RailHandleHitHeight))
                fixedItems.forEach { item -> RailFixedCell(item = item, interactive = bodyVisible) }
                RailCollapseCell(
                    label = collapseLabel,
                    interactive = bodyVisible,
                    onClick = { onStageChange(railCollapse(stage)) },
                )
                Spacer(Modifier.height(RailSectionGap))

                // ② 组件段：不足一屏不拉伸（weight 不 fill），超过一屏才滚
                RailComponentsSection(
                    components = components,
                    selectedId = selectedId,
                    interactive = bodyVisible,
                    background = railBackground,
                    focusRequesters = focusRequesters,
                    onSelect = { component -> onStageChange(railSelect(stage, component.id)) },
                    onUnavailable = { reason -> showHint(reason) },
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.height(RailSectionGap))

                // ③ 动作段：最多 4 个动作位（含固定槽位的空槽）+ 1 枚「更多」
                RailActionsSection(
                    slots = actionLayout.slots,
                    moreEntries = moreEntries,
                    moreLabel = moreLabel,
                    interactive = bodyVisible,
                    onUnavailable = { reason -> showHint(reason) },
                )
            }
        }

        // 握柄：收起态唯一的元素；展开态在本体顶部（① 段第一枚）
        RailHandle(
            side = dock.side,
            yFraction = dock.yFraction,
            expanded = bodyVisible,
            description = handleDescription,
            badges = badges,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
            depth = depth,
            onToggle = {
                onStageChange(if (depth >= 1) railCollapse(stage) else RailStage.Expanded)
            },
            onDockChange = onDockChange,
            onLog = onLog,
        )

        // 瞬时提示：走同一条让位线
        val currentHint = hint
        if (currentHint != null) {
            Box(
                Modifier
                    .align(if (dock.side == RailSide.Right) Alignment.BottomEnd else Alignment.BottomStart)
                    .padding(bottom = bottomInset + RailHintLift)
                    .then(
                        if (dock.side == RailSide.Right) Modifier.padding(end = RailWidth + RailEdgeGap)
                        else Modifier.padding(start = RailWidth + RailEdgeGap),
                    )
                    .widthIn(max = RailHintMaxWidth)
                    .clip(RailHintShape)
                    .background(Primer.Gray900)
                    .padding(RailHintPadding),
            ) {
                Text(currentHint, color = Primer.OnEmphasis, fontSize = RailHintTextSize)
            }
        }
    }
}

/** 状态迁移的记账（不进快照状态：只在效果里读写，不触发重组）。 */
private class RailStageTracker {
    var previous: RailStage? = null
}

/**
 * 入场批次状态：只让**新出现的那几枚**播错峰，且批次号单调递增。
 *
 * - 首次挂载：构造时就定下第一批（组合期，不经过应用阶段），避免「先按 0 播一遍再重播」；
 * - 之后：每次重组在应用阶段比对，**只有真的出现了新 `id`** 才升一次批次并记下这一批的新 `id`。
 *
 * 批次号与新 `id` 在同一个应用阶段一起写，所以读它们的那次重组看到的永远是一致的一对 ——
 * 批次没变时 [fresh] 也不会被清空，正在播的错峰不会被下一次重组腰斩。
 */
private class FreshIdsState(ids: List<String>) {
    val seen = LinkedHashSet<String>(ids)
    var batch by mutableIntStateOf(if (ids.isEmpty()) 0 else 1)
    var fresh by mutableStateOf<Set<String>>(ids.toSet())
}

@Composable
private fun rememberFreshIds(ids: List<String>): FreshIdsState {
    val state = remember { FreshIdsState(ids) }
    val newly = ids.filter { it !in state.seen }.toSet()
    SideEffect {
        state.seen.clear()
        state.seen.addAll(ids)
        if (newly.isNotEmpty()) {
            state.fresh = newly
            state.batch += 1
        }
    }
    return state
}

// ───────────────────────── ① 握柄段 ─────────────────────────

/** 宿主固定件：开关型读「开 / 关」，状态胶囊型读一句完整状态。 */
@Composable
private fun RailFixedCell(item: RailFixedItem, interactive: Boolean) {
    when (item) {
        is RailFixedItem.Switch -> {
            val tint = if (item.checked) Primer.AccentText else Primer.IconSecondary
            Box(
                Modifier
                    .size(RailWidth, RailCellHeight)
                    .clip(RailCellShape)
                    .then(
                        if (interactive) Modifier.railSwitch(item.checked, item.onCheckedChange)
                        else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    item.icon,
                    contentDescription = item.label,
                    tint = tint,
                    modifier = Modifier.size(RailIconSize),
                )
            }
        }
        is RailFixedItem.Capsule -> {
            val capsuleDensity = LocalDensity.current
            val largeFont = capsuleDensity.fontScale >= RailCapsuleLargeFontScale
            val primarySize = with(capsuleDensity) { RailCapsulePrimarySize.toSp() }
            val secondarySize = with(capsuleDensity) { RailCapsuleSecondarySize.toSp() }
            Box(
                Modifier
                    .width(RailCapsuleWidth)
                    .heightIn(max = RailCapsuleMaxHeight)
                    .clip(RailCellShape)
                    .railDescription(item.description)
                    .then(if (interactive) Modifier.railActionClick(item.onClick) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                // 图标与两行字是纯装饰：完整状态由读屏名给出，不让读屏把同一件事念两遍。
                // **两行以内**（§7.3.1）：① 分支图标 + 分支名一行（单行省略）；② 一行计数；
                // 提交模式徽标是**胶囊右上角的一枚色点**，叠在角上、不占行。
                Column(
                    Modifier.railDecorative(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RailBadgeGap),
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = null,
                            tint = Primer.IconPrimary,
                            modifier = Modifier.size(RailCapsuleIconSize),
                        )
                        if (!largeFont && item.primary.isNotBlank()) {
                            Text(
                                item.primary,
                                fontSize = primarySize,
                                color = Primer.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (item.secondary.isNotBlank()) {
                        Text(
                            item.secondary,
                            fontSize = secondarySize,
                            color = Primer.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // 色点：叠在胶囊右上角（不占行、不进读屏树）
                val dot = item.dotColor
                if (dot != null) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .railDecorative()
                            .size(RailCapsuleDotSize)
                            .clip(CircleShape)
                            .background(dot),
                    )
                }
            }
        }
    }
}

/** ① 段最下的「收起」：与握柄单击是两条等价路径。 */
@Composable
private fun RailCollapseCell(label: String, interactive: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(RailWidth, RailCellHeight)
            .clip(RailCellShape)
            .then(if (interactive) Modifier.railActionClick(onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            BranchbaseIcons.Filled.Close,
            contentDescription = label,
            tint = Primer.IconSecondary,
            modifier = Modifier.size(RailIconSize),
        )
    }
}

/**
 * 握柄：拖动跟手（上下位置 / 左右换边）+ 单击展开 / 收起。
 *
 * - 命中区只有 `RailHandleHitWidth × RailHandleHitHeight`，不抢正文右缘的滚动与点击；
 * - 越过 `viewConfiguration.touchSlop` 才算拖动，之后消费位移；
 * - 松手时纵向位置钳制在「状态栏之下 ↔ 让位线之上」，横向过中线换边；
 * - 读屏下拖动不可用：激活走语义动作，换边的非拖动出口由宿主放在设置项里。
 */
@Composable
private fun RailHandle(
    side: RailSide,
    yFraction: Float,
    expanded: Boolean,
    description: String,
    badges: List<RailBadge>,
    containerWidthPx: Float,
    containerHeightPx: Float,
    topInsetPx: Float,
    bottomInsetPx: Float,
    depth: Int,
    onToggle: () -> Unit,
    onDockChange: (RailDock) -> Unit,
    onLog: (RailLogEvent) -> Unit,
) {
    val handleDensity = LocalDensity.current
    val hitWidthPx = with(handleDensity) { RailHandleHitWidth.toPx() }
    val hitHeightPx = with(handleDensity) { RailHandleHitHeight.toPx() }
    val railWidthPx = with(handleDensity) { RailWidth.toPx() }
    val minY = topInsetPx
    val maxY = (containerHeightPx - bottomInsetPx - hitHeightPx).coerceAtLeast(minY)
    val maxX = (containerWidthPx - hitWidthPx).coerceAtLeast(0f)
    // 展开态：握柄在 60dp 本体里**居中**（不贴内缘偏 6dp）；收起态：贴屏幕边
    val centeredInBody = (railWidthPx - hitWidthPx) / 2f
    val restXTarget = (
        when {
            expanded && side == RailSide.Right -> containerWidthPx - railWidthPx + centeredInBody
            expanded -> centeredInBody
            side == RailSide.Right -> containerWidthPx - hitWidthPx
            else -> 0f
        }
        ).coerceIn(0f, maxX)
    val restYTarget = if (expanded) minY else clampRailHandleY(yFraction) * containerHeightPx

    // 展开 / 收起时握柄跟着本体一起走（本体有位移，握柄 0ms 会读成闪一下）。
    // 值只在这里取对象，`.value` 在 `offset {}`（布局期）里读 —— 不进组合期。
    val restXState = animateFloatAsState(
        targetValue = restXTarget,
        animationSpec = tween(railBodyRevealMs()),
        label = "rail-handle-x",
    )
    val restYState = animateFloatAsState(
        targetValue = restYTarget,
        animationSpec = tween(railBodyRevealMs()),
        label = "rail-handle-y",
    )
    val sideState = rememberUpdatedState(side)
    val toggleState = rememberUpdatedState(onToggle)
    val dockChangeState = rememberUpdatedState(onDockChange)
    val logState = rememberUpdatedState(onLog)
    val depthState = rememberUpdatedState(depth)
    val maxXState = rememberUpdatedState(maxX)
    val minYState = rememberUpdatedState(minY)
    val maxYState = rememberUpdatedState(maxY)

    var dragOffset by remember { mutableStateOf<Offset?>(null) }
    var dragging by remember { mutableStateOf(false) }

    Box(
        Modifier
            .offset {
                val drag = dragOffset
                val x = (drag?.x ?: restXState.value).coerceIn(0f, maxXState.value)
                val y = (drag?.y ?: restYState.value).coerceIn(minYState.value, maxYState.value)
                IntOffset(x.roundToInt(), y.roundToInt())
            }
            .size(RailHandleHitWidth, RailHandleHitHeight)
            .railHandleSemantics(description) { toggleState.value() }
            .pointerInput(containerWidthPx, containerHeightPx, topInsetPx, bottomInsetPx, expanded) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var currentX = restXState.value
                    var currentY = restYState.value
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (!moved) {
                                toggleState.value()
                            } else {
                                val newSide = railSideAfterDrag(
                                    releaseX = currentX + hitWidthPx / 2f,
                                    width = containerWidthPx,
                                    current = sideState.value,
                                )
                                val newFraction = clampRailHandleY(
                                    if (containerHeightPx > 0f) currentY / containerHeightPx else 0f,
                                )
                                dockChangeState.value(RailDock(side = newSide, yFraction = newFraction))
                                if (newSide != sideState.value) {
                                    logState.value(
                                        RailLogEvent(RailEvent.DockSideChange, null, null, depthState.value),
                                    )
                                }
                            }
                            dragging = false
                            dragOffset = null
                            break
                        }
                        if (!moved &&
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                        ) {
                            moved = true
                            dragging = true
                        }
                        if (moved) {
                            val delta = change.positionChange()
                            if (delta.x != 0f || delta.y != 0f) {
                                currentX = (currentX + delta.x).coerceIn(0f, maxXState.value)
                                currentY = (currentY + delta.y).coerceIn(minYState.value, maxYState.value)
                                dragOffset = Offset(currentX, currentY)
                                change.consume()
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 视觉：竖向胶囊；拖动中加粗 + 换成强调色（「我正在拖它」的确认）
        Box(
            Modifier
                .size(
                    width = if (dragging) RailHandleDragWidth else RailHandleVisualWidth,
                    height = RailHandleVisualHeight,
                )
                .clip(RailHandleShape)
                .background(if (dragging) Primer.Blue500 else Primer.BorderEmphasis),
        )
        if (!expanded && badges.isNotEmpty()) {
            Row(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = RailBadgeGap, end = RailBadgeGap),
                horizontalArrangement = Arrangement.spacedBy(RailBadgeGap),
            ) {
                badges.forEach { badge ->
                    Box(Modifier.size(RailBadgeSize).clip(CircleShape).background(badge.color))
                }
            }
        }
    }
}

// ───────────────────────── ② 组件段 ─────────────────────────

/**
 * ② 组件段：页面声明的组件（注册表，不是枚举）。
 *
 * - 不足一屏**不拉伸**（`weight` 不 fill），超过一屏才滚；
 * - 滚动条隐藏，所以边缘渐隐露出半截作为滚动提示；
 * - 组件页开着时**选中项自动滚回可见区**（高亮被滚出屏幕读起来像侧栏在说谎）；
 * - 错峰入场按**合并去重后的序号**算，且只对新出现的那几枚播。
 */
@Composable
private fun RailComponentsSection(
    components: List<RailComponent>,
    selectedId: String?,
    interactive: Boolean,
    background: Color,
    focusRequesters: MutableMap<String, FocusRequester>,
    onSelect: (RailComponent) -> Unit,
    onUnavailable: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (components.isEmpty()) return
    val ids = components.map { it.id }
    val freshState = rememberFreshIds(ids)
    val scrollState = rememberScrollState()
    val sectionDensity = LocalDensity.current

    LaunchedEffect(selectedId, ids) {
        val index = ids.indexOf(selectedId ?: "")
        if (index < 0) return@LaunchedEffect
        val cellPx = with(sectionDensity) { RailCellHeight.toPx() }
        val viewport = scrollState.viewportSize
        if (viewport <= 0) return@LaunchedEffect
        val top = (index * cellPx).toInt()
        val bottom = top + cellPx.toInt()
        val target = when {
            top < scrollState.value -> top
            bottom > scrollState.value + viewport -> bottom - viewport
            else -> null
        }
        if (target != null) scrollState.animateScrollTo(target.coerceIn(0, scrollState.maxValue))
    }

    Column(
        modifier
            .selectableGroup()
            .verticalScroll(scrollState)
            .railScrollFade(scrollState, background),
    ) {
        components.forEachIndexed { index, component ->
            val requester = focusRequesters.getOrPut(component.id) { FocusRequester() }
            RailComponentCell(
                component = component,
                index = index,
                selected = component.id == selectedId,
                batch = freshState.batch,
                replay = component.id in freshState.fresh,
                interactive = interactive,
                focusRequester = requester,
                onClick = { onSelect(component) },
                onUnavailable = {
                    onUnavailable(component.unavailableNote.ifBlank { component.label })
                },
            )
        }
    }
}

/** 组件型按钮：有选中态（选中 = 该组件页正开着，再点一次收起）。 */
@Composable
private fun RailComponentCell(
    component: RailComponent,
    index: Int,
    selected: Boolean,
    batch: Int,
    replay: Boolean,
    interactive: Boolean,
    focusRequester: FocusRequester,
    onClick: () -> Unit,
    onUnavailable: () -> Unit,
) {
    val cellBackground = selectionColor(selected, on = Primer.SelectedRow, off = Color.Transparent)
    val tint = when {
        !component.available -> Primer.Gray500
        selected -> Primer.AccentText
        else -> Primer.IconPrimary
    }
    Box(
        Modifier
            .size(RailWidth, RailCellHeight)
            .railStaggeredCell(index = index, batch = batch, replay = replay)
            .clip(RailCellShape)
            .background(cellBackground)
            .focusRequester(focusRequester)
            .then(
                if (interactive) {
                    Modifier.railTab(
                        selected = selected,
                        onClick = if (component.available) onClick else onUnavailable,
                    )
                } else {
                    Modifier
                },
            )
            .railUnavailableReason(if (component.available) "" else component.unavailableNote),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            component.icon,
            contentDescription = component.label,
            tint = tint,
            modifier = Modifier.size(RailIconSize),
        )
    }
}

/** ② 段滚动时的边缘渐隐：滚到头时顶部渐隐、没滚到底时底部渐隐（让下一枚露出半截）。 */
@Composable
private fun Modifier.railScrollFade(scrollState: ScrollState, background: Color): Modifier {
    val fadePx = with(LocalDensity.current) { RailScrollFadeHeight.toPx() }
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = fadePx.coerceAtMost(size.height)
            if (fade <= 0f) return@drawWithContent
            if (scrollState.canScrollForward) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(background, Color.Transparent),
                        startY = size.height - fade,
                        endY = size.height,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (scrollState.canScrollBackward) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, background),
                        startY = 0f,
                        endY = fade,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

// ───────────────────────── ③ 动作段 ─────────────────────────

/**
 * ③ 动作段：最多 4 个动作位（含固定槽位的空槽）+ 1 枚「更多」。
 *
 * 「更多」是**宿主级的一枚**，内容 = 各宿主的低频动作 + 槽位放不下的动作：
 * **平铺 + 图标区分，不加分组小标题**，里面不放输入框。
 */
@Composable
private fun RailActionsSection(
    slots: List<RailAction?>,
    moreEntries: List<RailMoreEntry>,
    moreLabel: String,
    interactive: Boolean,
    onUnavailable: (String) -> Unit,
) {
    if (slots.isEmpty() && moreEntries.isEmpty()) return
    val freshState = rememberFreshIds(slots.mapNotNull { it?.id })
    var moreExpanded by remember { mutableStateOf(false) }
    var secondaryFor by remember { mutableStateOf<String?>(null) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        slots.forEachIndexed { index, action ->
            if (action == null) {
                // 固定槽位此刻空着：占位不画图标，段高不变、不重排
                Spacer(Modifier.size(RailWidth, RailCellHeight))
            } else {
                RailActionCell(
                    action = action,
                    index = index,
                    batch = freshState.batch,
                    replay = !action.pinned && action.id in freshState.fresh,
                    interactive = interactive,
                    secondaryExpanded = secondaryFor == action.id,
                    onSecondaryOpen = { secondaryFor = action.id },
                    onSecondaryDismiss = { secondaryFor = null },
                    onUnavailable = { reason ->
                        onUnavailable(reason.ifBlank { action.label })
                    },
                )
            }
        }
        if (moreEntries.isNotEmpty()) {
            RailMoreCell(
                label = moreLabel,
                entries = moreEntries,
                expanded = moreExpanded,
                interactive = interactive,
                onExpand = { moreExpanded = true },
                onDismiss = { moreExpanded = false },
                onUnavailable = onUnavailable,
            )
        }
    }
}

/** 动作型按钮：无选中态；有二级展开的动作多一条长按（读屏走同一个长按动作）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RailActionCell(
    action: RailAction,
    index: Int,
    batch: Int,
    replay: Boolean,
    interactive: Boolean,
    secondaryExpanded: Boolean,
    onSecondaryOpen: () -> Unit,
    onSecondaryDismiss: () -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val tint = if (action.enabled) Primer.IconPrimary else Primer.Gray500
    val onActivate: () -> Unit = {
        if (action.enabled) action.onClick() else onUnavailable(action.unavailableReason)
    }
    val hasSecondary = action.secondary.isNotEmpty() || action.onLongClick != null
    // 长按 / 读屏自定义动作的名字：宿主没给就回落到 label（此时读屏里长按与点按同名）
    val longPressLabel = action.secondaryLabel.ifBlank { action.label }
    Box(
        Modifier
            .size(RailWidth, RailCellHeight)
            .railStaggeredCell(index = index, batch = batch, replay = replay)
            .clip(RailCellShape)
            .then(
                when {
                    !interactive -> Modifier
                    hasSecondary -> Modifier.combinedClickable(
                        onLongClickLabel = longPressLabel,
                        onLongClick = {
                            if (action.secondary.isNotEmpty()) {
                                onSecondaryOpen()
                            } else {
                                action.onLongClick?.invoke()
                            }
                        },
                        onClick = onActivate,
                    )
                    else -> Modifier.railActionClick(onActivate)
                },
            )
            .railUnavailableReason(if (action.enabled) "" else action.unavailableReason),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            action.icon,
            contentDescription = action.label,
            tint = tint,
            modifier = Modifier.size(RailIconSize),
        )
        if (action.secondary.isNotEmpty()) {
            DropdownMenu(expanded = secondaryExpanded, onDismissRequest = onSecondaryDismiss) {
                action.secondary.forEach { entry ->
                    RailMenuEntry(
                        entry = entry,
                        onDismiss = onSecondaryDismiss,
                        onUnavailable = { reason -> onUnavailable(reason.ifBlank { entry.label }) },
                    )
                }
            }
        }
    }
}

/** 「更多」那一枚：内容平铺，不分组、不加小标题。 */
@Composable
private fun RailMoreCell(
    label: String,
    entries: List<RailMoreEntry>,
    expanded: Boolean,
    interactive: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onUnavailable: (String) -> Unit,
) {
    Box(
        Modifier
            .size(RailWidth, RailCellHeight)
            .clip(RailCellShape)
            .then(if (interactive) Modifier.railActionClick(onExpand) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            BranchbaseIcons.Filled.MoreVert,
            contentDescription = label,
            tint = Primer.IconSecondary,
            modifier = Modifier.size(RailIconSize),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            entries.forEach { entry ->
                RailMenuEntry(
                    entry = entry,
                    onDismiss = onDismiss,
                    onUnavailable = { reason -> onUnavailable(reason.ifBlank { entry.label }) },
                )
            }
        }
    }
}

/** 菜单里的一项：不可用时不做成静默置灰，按下给原因。 */
@Composable
private fun RailMenuEntry(
    entry: RailMoreEntry,
    onDismiss: () -> Unit,
    onUnavailable: (String) -> Unit,
) {
    DropdownMenuItem(
        text = { Text(entry.label) },
        leadingIcon = {
            Icon(
                entry.icon,
                contentDescription = null,
                tint = if (entry.enabled) Primer.IconPrimary else Primer.Gray500,
                modifier = Modifier.size(RailIconSize),
            )
        },
        onClick = {
            if (entry.enabled) {
                onDismiss()
                entry.onClick()
            } else {
                onUnavailable(entry.unavailableReason)
            }
        },
        modifier = Modifier.railUnavailableReason(if (entry.enabled) "" else entry.unavailableReason),
    )
}
