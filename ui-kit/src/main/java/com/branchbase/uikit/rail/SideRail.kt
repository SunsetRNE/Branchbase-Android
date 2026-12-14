package com.branchbase.uikit.rail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.theme.color
import com.branchbase.uikit.ChipTintAlpha
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.LocalIsDarkTheme
import com.branchbase.uikit.theme.cardShadow
import com.branchbase.uikit.theme.selectionColor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

// ───────────────────────── 版式常量（具名，调用处不散落数字） ─────────────────────────

/** 侧轨本体宽（484：60 → 52，用户裁决「触控按钮视觉膨胀，砍小」）。 */
internal val RailWidth = 52.dp

/**
 * 格高（命中区 = 整格 `RailWidth × RailCellHeight`，视觉只有一枚 28 dp 的图标牌）。
 *
 * 44 → 40（484 真机自验再砍一档）：双宿主同页时上区有 8 格（2 固定件 + 6 组件），
 * 44 dp × 8 = 352 dp 超过上区高度（≈ 308 dp），第 8 枚整枚掉到可视区外 —— 既看不见也没有滚动提示。
 * 40 dp 时第 8 枚露出上半截（落在底部渐隐里），读作「下面还有」。
 */
internal val RailCellHeight = 40.dp

/** 图标牌尺寸 / 圆角 / 牌内图标（比例同 `TintChip`：图标 ≈ 0.57 牌宽、圆角 ≈ 0.32）。 */
internal val RailChipSize = 28.dp
internal val RailChipCorner = 9.dp
internal val RailIconSize = 16.dp

/** 选中态：牌底抬到 24% + 一圈同色描边（「这枚组件页正开着」）。 */
internal const val RailChipSelectedAlpha = 0.24f
internal val RailChipRingWidth = 1.5.dp

/** 握柄视觉宽 / 按下或拖动中加粗后的宽 / 视觉高。 */
internal val RailHandleVisualWidth = 6.dp
internal val RailHandleDragWidth = 8.dp
internal val RailHandleVisualHeight = 40.dp

/** 握柄命中区（视觉尺寸 ≠ 命中区；56 dp 同时是**居中保留带**的高度，两区内容都不进这条带）。 */
internal val RailHandleHitWidth = 48.dp
internal val RailHandleHitHeight = 56.dp

/** 握柄视觉离屏幕边的距离（收起 / 展开同一条边、同一位置，**不移动**）。 */
internal val RailHandleInset = 4.dp

/** 侧轨上下边缘的具名留白（底边 = 宿主给的让位值 + 这一档）。 */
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

/** 状态牌角标：相对图标牌右上角的偏移（角标中心压在牌的角上）与字号。 */
internal val RailStatusBadgeNudgeX = 6.dp
internal val RailStatusBadgeNudgeY = (-6).dp
internal val RailStatusBadgeTextSize = 9.sp

/** 收起态握柄上的徽标。 */
internal val RailBadgeSize = 6.dp
internal val RailBadgeGap = 2.dp

/** 徽标相对握柄命中区顶边的距离（压在握柄顶端内侧 2 dp）。 */
internal val RailBadgeTop = 4.dp

/** 上区滚动时边缘渐隐的高度（滚动条隐藏，所以必须有滚动提示）。 */
internal val RailScrollFadeHeight = 20.dp

/** 不可用项被按下时的瞬时提示。 */
internal val RailHintMaxWidth = 220.dp
internal val RailHintPadding = 10.dp
internal val RailHintLift = 24.dp
internal val RailHintTextSize = 12.sp
internal const val RailHintMillis = 2400L

/** 图标牌 / 握柄 / 提示条的形状。 */
internal val RailCellShape = RoundedCornerShape(RailChipCorner)
internal val RailHandleShape = RoundedCornerShape(999.dp)
internal val RailHintShape = RoundedCornerShape(10.dp)

// ── 「更多」浮层（每一行是一枚独立的小浮层卡；**没有整块白底**） ──

/** 浮层与侧轨本体之间的留白：贴轨不盖轨（与提示条同一条：本体宽 + 这一档）。 */
internal val RailMenuGap = RailEdgeGap

/** 每行的高：与侧轨的格高同档（40dp），一行的图标牌与侧轨里那一枚一样大。 */
internal val RailMenuRowHeight = RailCellHeight

/** 行与行之间的留白（每行各自投影，留白就是阴影的呼吸位）。 */
internal val RailMenuRowGap = 4.dp

/** 行内左右内边距 / 图标牌与文字的间距。 */
internal val RailMenuRowPadStart = 8.dp
internal val RailMenuRowPadEnd = 14.dp
internal val RailMenuRowIconGap = 10.dp

/** 行的圆角（卡片圆角 12dp；单行小卡比组件页的 14dp 小一档）。 */
internal val RailMenuRowShape = RoundedCornerShape(12.dp)

/** 行内文字（与设置行同档：14sp）。 */
internal val RailMenuTextSize = 14.sp

/** 浮层宽度：内容撑开（各行等宽），但夹在 [RailMenuMinWidth] 与 [RailMenuMaxWidth] 之间 —— 译文更长时省略，不许把侧轨挤出去。 */
internal val RailMenuMinWidth = 120.dp
internal val RailMenuMaxWidth = 280.dp

/** 本体容器朝正文一侧的圆角（与组件页 `RailSheetShape` 同一档）。 */
internal val RailBodyCorner = 14.dp

/**
 * 本体容器的形状：**贴屏幕边的那一侧保持直角**，朝向正文的上下两角倒 [RailBodyCorner]。
 *
 * 按停靠边镜像：停右 → 朝正文的一侧是屏幕左；停左 → 朝正文的一侧是屏幕右。
 * `RoundedCornerShape` 的角只有 start / end（跟着布局方向走），所以这里把「屏幕上的左右」换算成
 * start / end —— RTL 下 start 是右，直接拿 start 当左会把圆角倒到贴屏幕边那一侧。
 */
internal fun railBodyShape(side: RailSide, layoutDirection: LayoutDirection): RoundedCornerShape {
    // 朝正文的那一侧落在 start 的两种情形：停右 + LTR、停左 + RTL
    val innerAtStart = (side == RailSide.Right) == (layoutDirection == LayoutDirection.Ltr)
    return if (innerAtStart) {
        RoundedCornerShape(topStart = RailBodyCorner, bottomStart = RailBodyCorner)
    } else {
        RoundedCornerShape(topEnd = RailBodyCorner, bottomEnd = RailBodyCorner)
    }
}

/**
 * 三段式侧边工作栏（侧轨）的**容器**。
 *
 * ## 容器做什么、不做什么
 *
 * - **状态上提**：[stage] 与 [dock] 都由宿主持有，容器只渲染并把意图回传（[onStageChange] / [onDockChange]）。
 *   状态必须住在页面级：住在内容组件内部的话，一进全屏子页那一支就离开组合，层级会被静默重置。
 * - **不接返回键**：容器所在的模块没有 activity 依赖，物理上挂不了；宿主挂**一个**返回处理器
 *   （`enabled = railDepth(stage) > 0`），逐层退用 [railBack]。握柄点按走同一条链路（[railHandleTap]）。
 * - **不打日志**：[onLog] 把事件交给宿主落盘（容器的模块里没有日志门面）。
 * - **不碰资源类**：文案全部由宿主传已解析的 [String]（[handleLabel] 逐档给）；图标只用既有图标清单。
 * - **不认识宿主**：只认识 [RailContribution]（固定件 / 组件 / 动作 / 「更多」/ 徽标）。
 *
 * ## 三段（484 重设计）
 *
 * ① 握柄：固定在**可用区的垂直中线**、贴着停靠边；收起态唯一的元素，展开态也不动。
 *    点按 = 展开 / 逐档退一层；横向拖动 = 换边；纵向不可拖。
 * ② 上区（顶对齐）：宿主固定件（开关 / 状态牌）→ 页面声明的组件；超过一屏才滚（边缘渐隐、选中项自动滚回可见区）。
 * ③ 下区（**底对齐**）：最多 6 个动作位（含固定槽位的空槽）+ 1 枚「更多」；放不下的与各宿主的低频动作进「更多」。
 *
 * 两区各占一半可用高、互不挤压：一个宿主撤声明或置灰，另一个宿主的图标**不会上浮**。
 * ① 段原先那枚「收起」叉已删 —— 握柄是唯一的「展开 / 退一步」出口（另一条是系统返回键）。
 *
 * ## 弹窗浮层（不在侧轨本体里）
 *
 * 状态牌浮层、二级展开与「更多」的内容**不画在侧轨本体上**：它们是**贴轨、对齐让位线**的根层浮层卡
 * （[RailOverlayCard]，停右就贴在本体左侧、停左就镜像）—— 弹窗不再盖住侧轨本体。浮层开着时侧轨本体与
 * 正文照常看得见，点侧轨任意处先收浮层。开合状态由**宿主**持有（[openPopup] / [onOpenPopupChange]，
 * 同一时刻只开一个），因为返回键要先收浮层、再退侧轨，而容器不接返回键。
 *
 * 宿主自己的根层覆盖物（Git 的提示条与推送弹窗）走 [hostOverlay] 槽：容器量好几何交给它，
 * 它画在最上层（压在本体、握柄、组件页之上）。
 *
 * ## 根层穿透
 *
 * 容器自身的根 `Box` **不挂**指针输入：只有握柄、图标格、组件页与遮罩接指针，
 * 其余完全穿透 —— 否则根层会把正文与底栏的触摸全吃掉。
 *
 * ## 让位
 *
 * 侧轨底边 = [bottomReserved] + 具名留白；组件页与提示条走**同一条**让位线。
 * 让位值由宿主注入（根层读壳子实测的那个值），容器里不写死任何让位高度。
 *
 * @param stage 当前状态（收起 / 展开 / 组件页 / 子页）。
 * @param onStageChange 状态迁移（宿主据此更新自己的 state）。
 * @param dock 停靠边（会话里记住，离开页面再回来仍是原边）。
 * @param onDockChange 握柄拖动松手后的新停靠。
 * @param contributions 各宿主在当前页的声明，按注册顺序；**空列表 = 侧轨整体不出现**。
 * @param bottomReserved 底部让位高度（宿主从根层读到的实测值）。
 * @param handleLabel 握柄的读屏名，**逐档**给（收起 / 展开 / 组件页 / 子页各一句；必填：容器无资源类）。
 * @param moreLabel ③ 段「更多」那一枚的读屏名（**必填**，同上）。
 * @param openPopup 此刻开着哪一枚弹窗（[RailOverlayId]；`null` = 都没开）。**宿主持有**：返回键要先收弹窗、
 *   再退侧轨，容器不接返回键。
 * @param onOpenPopupChange 弹窗开 / 合（宿主写自己的 state）。
 * @param onLog 事件回调（宿主落盘）。
 * @param hostOverlay 宿主的根层覆盖物槽（Git 的提示条与推送弹窗）：容器量好 [RailOverlayGeometry] 交给它，
 *   画在根 Box 的最后（最上层）。
 */
@Composable
fun SideRail(
    stage: RailStage,
    onStageChange: (RailStage) -> Unit,
    dock: RailDock,
    onDockChange: (RailDock) -> Unit,
    contributions: List<RailContribution>,
    bottomReserved: Dp,
    handleLabel: @Composable (RailStage) -> String,
    moreLabel: String,
    openPopup: String? = null,
    onOpenPopupChange: (String?) -> Unit = {},
    onLog: (RailLogEvent) -> Unit = {},
    hostOverlay: @Composable BoxScope.(RailOverlayGeometry) -> Unit = {},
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
    //
    // 「顺序稳定」= 新声明的追加在列尾，不打乱已有顺序（条件件出现 / 消失时别的图标不跳）。
    // 但**宿主集合变了**（页面刚绑上翻译宿主 / 离开正文页）时要按注册顺序重排一次：否则谁先到谁在前 ——
    // Git 宿主先报页面上下文、翻译宿主要等 WebView 绑好才来，同一页每次启动的列序都可能不同
    // （484 真机自验：同一页先后出现过「Git 在前」与「翻译在前」两种列序）。
    val hostKey = contributions.map { it.hostId }
    val previousHosts = remember { mutableStateOf<List<String>>(emptyList()) }
    val previousIds = remember { ArrayList<String>() }
    val components = mergeRailItems(
        if (previousHosts.value == hostKey) previousIds else emptyList(),
        contributions.map { it.components },
    ) { it.id }
    SideEffect {
        previousHosts.value = hostKey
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
            tone = action.tone,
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

    // ── 弹窗浮层：只在本体展开、且那一枚真的有内容时才画（宿主持有开合状态） ──
    val menuVisible = openPopup == RailOverlayId.MORE && bodyVisible && moreEntries.isNotEmpty()
    // 侧轨收起 / 条目全没了：浮层不能悬在空气里，状态交回宿主（它那边才知道该不该继续拦返回键）
    LaunchedEffect(openPopup, menuVisible) {
        if (openPopup == RailOverlayId.MORE && !menuVisible) onOpenPopupChange(null)
    }
    val menuReveal = rememberRailReveal(visible = menuVisible, durationMs = railCellFadeMs())

    val statusItem = fixedItems.filterIsInstance<RailFixedItem.Status>().firstOrNull()
    val statusVisible = openPopup == RailOverlayId.STATUS && bodyVisible && statusItem != null
    LaunchedEffect(openPopup, statusVisible) {
        if (openPopup == RailOverlayId.STATUS && !statusVisible) onOpenPopupChange(null)
    }
    val statusReveal = rememberRailReveal(visible = statusVisible, durationMs = railCellFadeMs())

    // 二级展开（长按）：开合同样住在宿主（`RailOverlayId.secondary(actionId)`），内容画在根层的弹窗卡里。
    val secondaryAction = actionLayout.slots.filterNotNull()
        .firstOrNull { it.secondary.isNotEmpty() && RailOverlayId.secondary(it.id) == openPopup }
    val secondaryVisible = secondaryAction != null && bodyVisible
    LaunchedEffect(openPopup, secondaryVisible) {
        if (openPopup?.startsWith(RailOverlayId.SECONDARY_PREFIX) == true && !secondaryVisible) {
            onOpenPopupChange(null)
        }
    }
    val secondaryReveal = rememberRailReveal(visible = secondaryVisible, durationMs = railCellFadeMs())

    // ── 不可用项的瞬时提示（点击必须有事发生，不做成静默的死按钮） ──
    // tick 作键：同一句原因连点两次也要重新计时（值不变时以 hint 作键不会重启 effect）
    var hint by remember { mutableStateOf<String?>(null) }
    var hintTick by remember { mutableIntStateOf(0) }
    // 退场动画期间还要留着上一句：提示条读它，而不是读已经变成 null 的 hint
    var hintText by remember { mutableStateOf("") }
    SideEffect { hint?.let { hintText = it } }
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
    // 本体容器的圆角随停靠边镜像（贴屏幕边一侧保持直角）
    val bodyShape = railBodyShape(dock.side, LocalLayoutDirection.current)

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
        append(handleLabel(stage))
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
        // 弹窗浮层卡与宿主覆盖物共用的几何（容器量一次，宿主不自己量）。
        val geometry = RailOverlayGeometry(
            side = dock.side,
            railWidth = RailWidth,
            gap = RailMenuGap,
            topInset = topInset,
            bottomInset = bottomInset,
            containerWidth = containerWidth,
            containerHeight = containerHeight,
        )
        val bodyTravelPx = with(density) { RailWidth.toPx() } * (if (dock.side == RailSide.Right) 1f else -1f)
        // 握柄固定在可用区（状态栏之下 ↔ 让位线之上）的垂直中线
        val handleCenterYpx = (topInsetPx + (containerHeightPx - bottomInsetPx)) / 2f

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

        // 本体（层级 ≥ 1）：② 上区（顶对齐）→ 握柄保留带 → ③ 下区（底对齐）
        if (bodyVisible || bodyReveal.composed) {
            Column(
                modifier = Modifier
                    .align(if (dock.side == RailSide.Right) Alignment.TopEnd else Alignment.TopStart)
                    .width(RailWidth)
                    .fillMaxHeight()
                    .padding(top = topInset, bottom = bottomInset)
                    .railRevealLayer(bodyReveal, bodyTravelPx)
                    // 先 clip 再铺底色：最顶 / 最底那格的按下涟漪是整格（52×40、自带 9 dp 圆角），
                    // 只让底色走形状的话，涟漪会从容器圆角外沿漏出去一小块
                    .clip(bodyShape)
                    .background(railBackground),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RailTopZone(
                    fixedItems = fixedItems,
                    components = components,
                    selectedId = selectedId,
                    interactive = bodyVisible,
                    background = railBackground,
                    focusRequesters = focusRequesters,
                    onSelect = { component -> onStageChange(railSelect(stage, component.id)) },
                    onUnavailable = { reason -> showHint(reason) },
                    openPopup = openPopup,
                    onOpenPopupChange = onOpenPopupChange,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.height(RailHandleHitHeight))
                RailBottomZone(
                    slots = actionLayout.slots,
                    moreEntries = moreEntries,
                    moreLabel = moreLabel,
                    moreOpen = openPopup == RailOverlayId.MORE,
                    onMoreOpen = { onOpenPopupChange(RailOverlayId.MORE) },
                    interactive = bodyVisible,
                    background = railBackground,
                    onUnavailable = { reason -> showHint(reason) },
                    openPopup = openPopup,
                    onOpenPopupChange = onOpenPopupChange,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 握柄：收起态唯一的元素；展开态在保留带里（位置不变）
        RailHandle(
            side = dock.side,
            description = handleDescription,
            badges = badges,
            containerWidthPx = containerWidthPx,
            centerYpx = handleCenterYpx,
            depth = depth,
            onActivate = {
                if (depth >= 1) {
                    onLog(RailLogEvent(RailEvent.Back, selectedId, null, depth))
                }
                onStageChange(railHandleTap(stage))
            },
            onDockChange = onDockChange,
            onLog = onLog,
        )

        // 状态牌浮层：贴轨、顶对齐让位线（状态牌在 ① 段），不盖住侧轨本体。
        // 退场期仍按最后一次的浮层内容画（`statusReveal.composed`），播完才摘。
        if (statusVisible || statusReveal.composed) {
            statusItem?.let { item ->
                RailOverlayCard(
                    geometry = geometry,
                    anchor = RailOverlayAnchor.Top,
                    paneTitle = item.label,
                    onDismiss = { onOpenPopupChange(null) },
                    interactive = statusVisible,
                    modifier = Modifier.railBubbleLayer(
                        statusReveal,
                        geometry.transformOrigin(RailOverlayAnchor.Top),
                    ),
                ) {
                    item.lines.forEachIndexed { index, line ->
                        RailOverlayTextRow(line, divider = index != 0)
                    }
                    if (item.actionLabel.isNotBlank()) {
                        RailOverlayRow(
                            icon = item.actionIcon ?: BranchbaseIcons.Filled.Settings,
                            tone = item.tone,
                            name = item.actionLabel,
                            onClick = {
                                onOpenPopupChange(null)
                                item.onAction()
                            },
                            divider = item.lines.isNotEmpty(),
                            chevron = true,
                        )
                    }
                }
            }
        }

        // 二级展开（长按）：贴轨、底对齐让位线（动作在 ③ 段），不盖住侧轨本体。
        if (secondaryVisible || secondaryReveal.composed) {
            secondaryAction?.let { action ->
                RailOverlayCard(
                    geometry = geometry,
                    anchor = RailOverlayAnchor.Bottom,
                    paneTitle = action.secondaryLabel.ifBlank { action.label },
                    onDismiss = { onOpenPopupChange(null) },
                    interactive = secondaryVisible,
                    onUnavailable = { reason -> showHint(reason) },
                    modifier = Modifier.railBubbleLayer(
                        secondaryReveal,
                        geometry.transformOrigin(RailOverlayAnchor.Bottom),
                    ),
                ) {
                    action.secondary.forEachIndexed { index, entry ->
                        RailOverlayRow(
                            icon = entry.icon,
                            tone = entry.tone,
                            name = entry.label,
                            enabled = entry.enabled,
                            unavailableReason = entry.unavailableReason,
                            divider = index != 0,
                            onClick = {
                                onOpenPopupChange(null)
                                entry.onClick()
                            },
                            onUnavailable = { reason -> showHint(reason) },
                        )
                    }
                }
            }
        }

        // 「更多」浮层：贴轨、底对齐让位线；**画在提示条之前** —— 浮层里按下不可用的项要给原因，
        // 提示条必须压在浮层上面（同一块区域，先画的会被后画的盖住）
        if (menuVisible || menuReveal.composed) {
            RailMoreMenuHost(
                entries = moreEntries,
                label = moreLabel,
                side = dock.side,
                bottomInset = bottomInset,
                maxHeight = (containerHeight - topInset - bottomInset).coerceAtLeast(0.dp),
                reveal = menuReveal,
                interactive = menuVisible,
                onDismiss = { onOpenPopupChange(null) },
                onUnavailable = { reason -> showHint(reason) },
            )
        }

        // 瞬时提示：走同一条让位线
        AnimatedVisibility(
            visible = hint != null,
            modifier = Modifier
                .align(if (dock.side == RailSide.Right) Alignment.BottomEnd else Alignment.BottomStart)
                .padding(bottom = bottomInset + RailHintLift)
                .then(
                    if (dock.side == RailSide.Right) Modifier.padding(end = RailWidth + RailEdgeGap)
                    else Modifier.padding(start = RailWidth + RailEdgeGap),
                ),
            enter = fadeIn(tween(railCellFadeMs())),
            exit = fadeOut(tween(railCellFadeMs())),
            label = "rail-hint",
        ) {
            Box(
                Modifier
                    .widthIn(max = RailHintMaxWidth)
                    .clip(RailHintShape)
                    .background(Primer.Gray900)
                    .padding(RailHintPadding),
            ) {
                Text(hintText, color = Primer.OnEmphasis, fontSize = RailHintTextSize)
            }
        }

        // 宿主的根层覆盖物（Git 的提示条与推送弹窗）：几何由容器量好，画在最上层。
        hostOverlay(geometry)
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

// ───────────────────────── 图标牌（与 TintChip 同一套规则，多三态） ─────────────────────────

/**
 * 一枚图标牌：**功能色字形 + 同色 12% 圆角底**（规则与 `TintChip` 相同，不另配底色）。
 *
 * - 常态：底 = `tone.color()` × 12%，字形 = `tone.color()`（填充色）；
 * - 选中（组件页正开着）：底抬到 24% + 一圈同色描边，颜色过渡过 `MotionRuntime`；
 * - 置灰（功能关掉 / 此刻不适用）：底 `Gray200`、字形 `Gray500` —— **仍可点**，按下给原因。
 */
@Composable
private fun RailChip(
    icon: ImageVector,
    tone: TintRole,
    selected: Boolean,
    dimmed: Boolean,
    contentDescription: String?,
) {
    val tint = tone.color()
    val fill = if (dimmed) {
        Primer.Gray200
    } else {
        selectionColor(
            selected = selected,
            on = tint.copy(alpha = RailChipSelectedAlpha),
            off = tint.copy(alpha = ChipTintAlpha),
            animationSpec = tween(railSelectionMs()),
        )
    }
    Box(
        Modifier
            .size(RailChipSize)
            .clip(RailCellShape)
            .background(fill)
            .then(
                if (selected && !dimmed) Modifier.border(RailChipRingWidth, tint, RailCellShape)
                else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (dimmed) Primer.Gray500 else tint,
            modifier = Modifier.size(RailIconSize),
        )
    }
}

/** 一格：整格是命中区，视觉只有居中的一枚图标牌。 */
@Composable
private fun RailChipCell(
    icon: ImageVector,
    tone: TintRole,
    label: String,
    selected: Boolean,
    dimmed: Boolean,
    interactive: Boolean,
    interaction: Modifier,
    cellModifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        cellModifier
            .size(RailWidth, RailCellHeight)
            .clip(RailCellShape)
            .then(if (interactive) interaction else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        RailChip(
            icon = icon,
            tone = tone,
            selected = selected,
            dimmed = dimmed,
            contentDescription = label,
        )
        content()
    }
}

// ───────────────────────── ② 上区：固定件 → 组件（顶对齐） ─────────────────────────

/**
 * ② 上区：宿主固定件（开关 / 状态牌）→ 页面声明的组件。
 *
 * - 顶对齐；固定件**不随组件滚**（「我是谁、现在什么状态」永远看得见），组件区吃掉剩下的高度；
 * - 组件超过一屏才滚；滚动条隐藏，所以边缘渐隐露出半截作为滚动提示；
 * - 组件页开着时**选中项自动滚回可见区**（高亮被滚出屏幕读起来像侧栏在说谎）；
 * - 错峰入场按**合并去重后的序号**算，且只对新出现的那几枚播（固定件不参与错峰）。
 */
@Composable
private fun RailTopZone(
    fixedItems: List<RailFixedItem>,
    components: List<RailComponent>,
    selectedId: String?,
    interactive: Boolean,
    background: Color,
    focusRequesters: MutableMap<String, FocusRequester>,
    onSelect: (RailComponent) -> Unit,
    onUnavailable: (String) -> Unit,
    openPopup: String?,
    onOpenPopupChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ids = components.map { it.id }
    val freshState = rememberFreshIds(ids)
    val scrollState = rememberScrollState()
    val zoneDensity = LocalDensity.current

    LaunchedEffect(selectedId, ids) {
        val index = ids.indexOf(selectedId ?: "")
        if (index < 0) return@LaunchedEffect
        val cellPx = with(zoneDensity) { RailCellHeight.toPx() }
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

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // 固定件**不随组件滚**（「我是谁、现在什么状态」永远看得见）；组件区吃掉剩下的高度
        fixedItems.forEach { item ->
            RailFixedCell(
                item = item,
                interactive = interactive,
                openPopup = openPopup,
                onOpenPopupChange = onOpenPopupChange,
            )
        }
        // 渐隐必须挂在 `verticalScroll` **外层**：挂在里面时 `size` 是内容高度，渐隐画在内容末尾而不是可视区末尾
        // （481 的 bug：可视区底边那枚图标被硬裁成几像素，读起来像一粒黑点）。
        Column(
            Modifier
                .weight(1f)
                .railScrollFade(scrollState, background)
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.selectableGroup()) {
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
    }
}

/** 固定件：开关型读「开 / 关」（关着也留着，置灰）；状态牌点按弹浮层。 */
@Composable
private fun RailFixedCell(
    item: RailFixedItem,
    interactive: Boolean,
    openPopup: String?,
    onOpenPopupChange: (String?) -> Unit,
) {
    when (item) {
        is RailFixedItem.Switch -> {
            RailChipCell(
                icon = item.icon,
                tone = item.tone,
                label = item.label,
                selected = false,
                dimmed = !item.checked,
                interactive = interactive,
                interaction = Modifier.railSwitch(item.checked, item.onCheckedChange),
            )
        }
        is RailFixedItem.Status -> RailStatusCell(
            item = item,
            interactive = interactive,
            expanded = openPopup == RailOverlayId.STATUS,
            onExpand = { onOpenPopupChange(RailOverlayId.STATUS) },
        )
    }
}

/**
 * 状态牌：语义色图标牌 + 角标计数；点按弹一层浮层（状态行 + 一枚主动作）。
 *
 * 浮层画在根层的弹窗卡里（[RailOverlayCard]，贴轨、顶对齐让位线），不在这一格上 ——
 * `DropdownMenu` 是独立窗口，从这一格往右下长出来会把 ② 段与握柄全盖住（556）。
 *
 * 读屏：整格合并成一个节点、读 [RailFixedItem.Status.description]；牌里的图标与角标是纯装饰
 * （完整状态由读屏名给出，不让读屏把同一件事念两遍）。浮层里的状态行在弹窗卡里，是另一层可读文字。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RailStatusCell(
    item: RailFixedItem.Status,
    interactive: Boolean,
    expanded: Boolean,
    onExpand: () -> Unit,
) {
    // NEUTRAL 这一档只用于「此刻不适用」（不是本地仓库模式 / 本地仓库不存在）→ 置灰
    val dimmed = item.tone == TintRole.NEUTRAL
    Box(
        Modifier
            .size(RailWidth, RailCellHeight)
            .clip(RailCellShape)
            .railDescription(item.description)
            .then(if (interactive) Modifier.railActionClick(onExpand) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.railDecorative().size(RailChipSize)) {
            RailChip(
                icon = item.icon,
                tone = item.tone,
                selected = expanded,
                dimmed = dimmed,
                contentDescription = null,
            )
            if (item.badge.isNotBlank()) {
                Badge(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = RailStatusBadgeNudgeX, y = RailStatusBadgeNudgeY),
                    containerColor = if (dimmed) Primer.Gray500 else item.tone.color(),
                    contentColor = Primer.OnEmphasis,
                ) {
                    Text(item.badge, fontSize = RailStatusBadgeTextSize)
                }
            }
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
    RailChipCell(
        icon = component.icon,
        tone = component.tone,
        label = component.label,
        selected = selected,
        dimmed = !component.available,
        interactive = interactive,
        cellModifier = Modifier
            .railStaggeredCell(index = index, batch = batch, replay = replay)
            .focusRequester(focusRequester)
            .railUnavailableReason(if (component.available) "" else component.unavailableNote),
        interaction = Modifier.railTab(
            selected = selected,
            onClick = if (component.available) onClick else onUnavailable,
        ),
    )
}

/** 滚动时的边缘渐隐：滚到头时顶部渐隐、没滚到底时底部渐隐（让下一枚露出半截）。 */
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

// ───────────────────────── ③ 下区：动作槽 + 「更多」（底对齐） ─────────────────────────

/**
 * ③ 下区：最多 6 个动作位（含固定槽位的空槽）+ 1 枚「更多」，整段**锚定底部**。
 *
 * 「更多」是**宿主级的一枚**，内容 = 各宿主的低频动作 + 槽位放不下的动作：
 * **平铺 + 图标区分，不加分组小标题**，里面不放输入框。
 */
@Composable
private fun RailBottomZone(
    slots: List<RailAction?>,
    moreEntries: List<RailMoreEntry>,
    moreLabel: String,
    moreOpen: Boolean,
    onMoreOpen: () -> Unit,
    interactive: Boolean,
    background: Color,
    onUnavailable: (String) -> Unit,
    openPopup: String?,
    onOpenPopupChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val freshState = rememberFreshIds(slots.mapNotNull { it?.id })
    val scrollState = rememberScrollState()
    // 渐隐挂在 `verticalScroll` 外层（见 [RailTopZone] 的说明）
    Box(modifier.railScrollFade(scrollState, background), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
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
                        onSecondaryOpen = { onOpenPopupChange(RailOverlayId.secondary(action.id)) },
                        onUnavailable = { reason ->
                            onUnavailable(reason.ifBlank { action.label })
                        },
                    )
                }
            }
            if (moreEntries.isNotEmpty()) {
                RailMoreCell(
                    label = moreLabel,
                    expanded = moreOpen,
                    interactive = interactive,
                    onExpand = onMoreOpen,
                )
            }
        }
    }
}

/**
 * 动作型按钮：无选中态；有二级展开的动作多一条长按（读屏走同一个长按动作）。
 *
 * 二级展开的内容画在根层的弹窗卡里（[RailOverlayCard]，贴轨、底对齐让位线），不在这一格上 ——
 * `DropdownMenu` 是独立窗口，从这一格往左上长出来会把 ③ 段与握柄全盖住（557）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RailActionCell(
    action: RailAction,
    index: Int,
    batch: Int,
    replay: Boolean,
    interactive: Boolean,
    onSecondaryOpen: () -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val onActivate: () -> Unit = {
        if (action.enabled) action.onClick() else onUnavailable(action.unavailableReason)
    }
    val hasSecondary = action.secondary.isNotEmpty() || action.onLongClick != null
    // 长按 / 读屏自定义动作的名字：宿主没给就回落到 label（此时读屏里长按与点按同名）
    val longPressLabel = action.secondaryLabel.ifBlank { action.label }
    val interaction = when {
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
    }
    RailChipCell(
        icon = action.icon,
        tone = action.tone,
        label = action.label,
        selected = false,
        dimmed = !action.enabled,
        interactive = interactive,
        cellModifier = Modifier
            .railStaggeredCell(index = index, batch = batch, replay = replay)
            .railUnavailableReason(if (action.enabled) "" else action.unavailableReason),
        interaction = interaction,
    )
}

/**
 * 「更多」那一枚：只管「开 / 合」—— 内容画在根层的浮层里（[RailMoreMenuHost]），不在这一格上。
 *
 * 图标是**汉堡**（`Filled.Menu`）而不是竖三点（484 真机自验，用户裁决）：竖三点与悬浮底栏那枚
 * 「更多」（横三点）语义撞脸，同一屏出现两枚「点」读起来像同一个入口。
 *
 * 浮层关掉后焦点回到这一格（与「关闭组件页后焦点回到触发它的那个组件按钮」同一条规矩）：
 * 浮层离开组合时它正握着焦点，不接回来读屏会从头找。
 */
@Composable
private fun RailMoreCell(
    label: String,
    expanded: Boolean,
    interactive: Boolean,
    onExpand: () -> Unit,
) {
    val cellFocus = remember { FocusRequester() }
    val wasExpanded = remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (wasExpanded.value && !expanded) runCatching { cellFocus.requestFocus() }
        wasExpanded.value = expanded
    }
    RailChipCell(
        icon = BranchbaseIcons.Filled.Menu,
        tone = TintRole.NEUTRAL,
        label = label,
        selected = expanded,
        dimmed = false,
        interactive = interactive,
        cellModifier = Modifier.focusRequester(cellFocus),
        interaction = Modifier.railActionClick(onExpand),
    )
}

/**
 * 「更多」浮层：**贴侧轨内侧、底对齐让位线**，停靠边一换就镜像。
 *
 * - **不在侧轨本体上**：浮层贴着本体朝正文的那一侧（停右 → 本体左侧；停左 → 本体右侧），
 *   本体与正文都看得见 —— 之前那枚 Material 菜单是从「更多」那一格往左上长出来的一整块白底，
 *   正好把 ③ 段动作与握柄全盖住。
 * - **无大白底**：每一行是一枚独立的小浮层卡（图标牌 + 文字），行间留白；不画整块容器底。
 * - **带底色图标**：行首那枚图标牌与侧轨里的同一套（[RailChip]：功能色字形 + 同色 12% 圆角底）。
 * - **只拦点击、不压暗**：透明遮罩负责「点外面收起」，不遮正文（它不是组件页那种 modal 面板）。
 * - 条目超过可用高才滚；宽度由内容撑开（各行等宽），夹在 [RailMenuMinWidth] / [RailMenuMaxWidth] 之间。
 */
@Composable
private fun BoxScope.RailMoreMenuHost(
    entries: List<RailMoreEntry>,
    label: String,
    side: RailSide,
    bottomInset: Dp,
    maxHeight: Dp,
    reveal: RailRevealState,
    interactive: Boolean,
    onDismiss: () -> Unit,
    onUnavailable: (String) -> Unit,
) {
    // 透明遮罩：点它只收浮层（退场期不接指针，否则会吃掉正文的触摸）。
    // **不要水波纹**：它铺满整屏，默认的 indication 会在透明层上炸开一圈全屏涟漪。
    Box(
        Modifier
            .fillMaxSize()
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                } else {
                    Modifier
                },
            ),
    )
    val firstRowFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstRowFocus.requestFocus() } }
    val origin = if (side == RailSide.Right) TransformOrigin(1f, 1f) else TransformOrigin(0f, 1f)
    // 各行等宽：按**最宽的那句文案**量一次（`TextMeasurer` 与行里的 `Text` 同一套字号 / 字体 / 密度）。
    // 不用 `IntrinsicSize` —— 行上有 `clip` / 阴影那一串修饰符，intrinsic 测量穿不过去会直接抛异常。
    val measurer = rememberTextMeasurer()
    val labelStyle = LocalTextStyle.current.merge(TextStyle(fontSize = RailMenuTextSize))
    val menuDensity = LocalDensity.current
    val labelsKey = entries.joinToString("\u0000") { it.label }
    val menuWidth = remember(labelsKey, labelStyle, menuDensity) {
        val widest = entries.maxOfOrNull { entry ->
            measurer.measure(AnnotatedString(entry.label), style = labelStyle, maxLines = 1).size.width
        } ?: 0
        with(menuDensity) { widest.toDp() } +
            RailMenuRowPadStart + RailChipSize + RailMenuRowIconGap + RailMenuRowPadEnd
    }.coerceIn(RailMenuMinWidth, RailMenuMaxWidth)
    Column(
        Modifier
            .align(if (side == RailSide.Right) Alignment.BottomEnd else Alignment.BottomStart)
            .then(
                if (side == RailSide.Right) Modifier.padding(end = RailWidth + RailMenuGap)
                else Modifier.padding(start = RailWidth + RailMenuGap),
            )
            .padding(bottom = bottomInset)
            .railBubbleLayer(reveal, origin)
            .heightIn(max = maxHeight)
            .verticalScroll(rememberScrollState())
            .width(menuWidth)
            .railPaneTitle(label),
        verticalArrangement = Arrangement.spacedBy(RailMenuRowGap),
    ) {
        entries.forEachIndexed { index, entry ->
            RailMenuRow(
                entry = entry,
                onDismiss = onDismiss,
                onUnavailable = { reason -> onUnavailable(reason.ifBlank { entry.label }) },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (index == 0) Modifier.focusRequester(firstRowFocus) else Modifier),
            )
        }
    }
}

/** 浮层里的一行：一枚独立的小浮层卡（图标牌 + 文字）；不可用时不做成静默置灰，按下给原因。 */
@Composable
private fun RailMenuRow(
    entry: RailMoreEntry,
    onDismiss: () -> Unit,
    onUnavailable: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .height(RailMenuRowHeight)
            .cardShadow(CardShadowLevel.Float, RailMenuRowShape)
            .background(Primer.BackgroundPrimary, RailMenuRowShape)
            .border(RailSheetBorderWidth, Primer.Border, RailMenuRowShape)
            .railActionClick {
                if (entry.enabled) {
                    onDismiss()
                    entry.onClick()
                } else {
                    onUnavailable(entry.unavailableReason)
                }
            }
            .railUnavailableReason(if (entry.enabled) "" else entry.unavailableReason)
            .padding(start = RailMenuRowPadStart, end = RailMenuRowPadEnd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RailChip(
            icon = entry.icon,
            tone = entry.tone,
            selected = false,
            dimmed = !entry.enabled,
            contentDescription = null,
        )
        Spacer(Modifier.width(RailMenuRowIconGap))
        Text(
            entry.label,
            fontSize = RailMenuTextSize,
            color = if (entry.enabled) Primer.TextPrimary else Primer.TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ───────────────────────── ① 握柄（居中固定，逐档返回） ─────────────────────────

/**
 * 握柄：固定在可用区的垂直中线、贴着停靠边；收起态唯一的元素，展开态也不动。
 *
 * - 点按 = 展开 / **逐档退一层**（子页 → 组件页 → 展开 → 收起），与返回键同一条链路；
 * - 横向拖动跟手（过中线换边），纵向不动；越过 `viewConfiguration.touchSlop` 才算拖动，之后消费位移；
 * - 命中区挂 `systemGestureExclusion`：手势导航下左右两缘都是系统返回区，不排除的话横向拖动会被系统当返回；
 * - 反馈：按下 / 拖动中加粗，拖动中换强调色；抓取与换边给 `LongPress` 触觉，点按给一下轻触觉；
 * - 读屏下拖动不可用：激活走语义动作，换边的非拖动出口由宿主放在设置项里。
 */
@Composable
private fun RailHandle(
    side: RailSide,
    description: String,
    badges: List<RailBadge>,
    containerWidthPx: Float,
    centerYpx: Float,
    depth: Int,
    onActivate: () -> Unit,
    onDockChange: (RailDock) -> Unit,
    onLog: (RailLogEvent) -> Unit,
) {
    val handleDensity = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val hitWidthPx = with(handleDensity) { RailHandleHitWidth.toPx() }
    val hitHeightPx = with(handleDensity) { RailHandleHitHeight.toPx() }
    val maxX = (containerWidthPx - hitWidthPx).coerceAtLeast(0f)
    val restX = if (side == RailSide.Right) maxX else 0f
    val restY = centerYpx - hitHeightPx / 2f

    val sideState = rememberUpdatedState(side)
    val activateState = rememberUpdatedState(onActivate)
    val dockChangeState = rememberUpdatedState(onDockChange)
    val logState = rememberUpdatedState(onLog)
    val depthState = rememberUpdatedState(depth)
    val maxXState = rememberUpdatedState(maxX)

    var dragOffset by remember { mutableStateOf<Offset?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }

    Box(
        Modifier
            .offset {
                val drag = dragOffset
                IntOffset(
                    (drag?.x ?: restX).coerceIn(0f, maxXState.value).roundToInt(),
                    restY.roundToInt(),
                )
            }
            .size(RailHandleHitWidth, RailHandleHitHeight)
            .systemGestureExclusion()
            .railHandleSemantics(description) { activateState.value() }
            .pointerInput(containerWidthPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    var moved = false
                    var currentX = restX
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!moved) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activateState.value()
                                } else {
                                    val newSide = railSideAfterDrag(
                                        releaseX = currentX + hitWidthPx / 2f,
                                        width = containerWidthPx,
                                        current = sideState.value,
                                    )
                                    if (newSide != sideState.value) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        logState.value(
                                            RailLogEvent(RailEvent.DockSideChange, null, null, depthState.value),
                                        )
                                    }
                                    dockChangeState.value(RailDock(side = newSide))
                                }
                                break
                            }
                            if (!moved &&
                                (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                            ) {
                                moved = true
                                dragging = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            if (moved) {
                                val delta = change.positionChange()
                                if (delta.x != 0f) {
                                    currentX = (currentX + delta.x).coerceIn(0f, maxXState.value)
                                    dragOffset = Offset(currentX, restY)
                                    change.consume()
                                }
                            }
                        }
                    } finally {
                        pressed = false
                        dragging = false
                        dragOffset = null
                    }
                }
            },
        contentAlignment = if (side == RailSide.Right) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        // 视觉：竖向胶囊，贴停靠边；按下 / 拖动中加粗，拖动中换成强调色（「我正在拖它」的确认）
        Box(
            Modifier
                .padding(horizontal = RailHandleInset)
                .size(
                    width = if (pressed || dragging) RailHandleDragWidth else RailHandleVisualWidth,
                    height = RailHandleVisualHeight,
                )
                .clip(RailHandleShape)
                .background(if (dragging) Primer.Blue500 else Primer.BorderEmphasis),
        )
        if (depth == 0 && badges.isNotEmpty()) {
            Row(
                Modifier
                    .align(if (side == RailSide.Right) Alignment.TopEnd else Alignment.TopStart)
                    .padding(
                        start = if (side == RailSide.Right) 0.dp else RailHandleInset + RailHandleVisualWidth + RailBadgeGap,
                        end = if (side == RailSide.Right) RailHandleInset + RailHandleVisualWidth + RailBadgeGap else 0.dp,
                        top = RailBadgeTop,
                    ),
                horizontalArrangement = Arrangement.spacedBy(RailBadgeGap),
            ) {
                badges.forEach { badge ->
                    Box(Modifier.size(RailBadgeSize).clip(CircleShape).background(badge.tone.color()))
                }
            }
        }
    }
}
