package com.branchbase.uikit.rail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.cardShadow

/**
 * 侧栏的**弹窗浮层卡**（556；用户裁决「弹窗不再覆盖轨道、风格对齐设置页」）。
 *
 * ## 为什么是根层自绘的一张卡，而不是 `DropdownMenu` / `AlertDialog`
 *
 * Material 菜单与对话框都是独立窗口：它们盖住侧轨本体（状态牌浮层从那一格往右下长出来，
 * 把 ② 段与握柄全盖住），而且返回键到不了根层那一个处理器。这里把弹窗画在**根层**、
 * 贴在侧轨朝正文的那一侧 —— 侧轨本体始终可见可点（点它等于点外面，先收弹窗）。
 *
 * ## 名字里不能出现 `Dialog(` / `Popup(`
 *
 * 两条钉子（「组件页不是 Dialog 或 Popup」）按这两个字面量扫整个容器目录，
 * 标识符里带上就会误判。
 *
 * ## 样式从哪来
 *
 * 浮层卡：`Primer.BackgroundPrimary` + 1dp `Primer.Border` + 16dp 圆角 + `cardShadow(Float)`
 * （`branchbase-style` §2.5）。行：设置页硬参数（Comfort 档）—— 48dp 最小高、16dp 左右内边距、
 * `TintChip` 图标牌 22dp + 12dp 间距、名称 14sp、值 12sp 右对齐、行顶 1dp `Primer.Border` 分隔线。
 */

// ───────────────────────── 版式常量（具名，调用处不散落数字） ─────────────────────────

/** 浮层卡宽度：贴轨那一侧留 `RailWidth + gap`，另一侧至少留 [RailOverlayEdgeGap]。 */
internal val RailOverlayMinWidth = 200.dp
internal val RailOverlayMaxWidth = 280.dp

/** 浮层卡离屏幕另一侧边的最小留白（与侧轨上下边缘的 [RailEdgeGap] 同一档）。 */
internal val RailOverlayEdgeGap = RailEdgeGap

internal val RailOverlayShape = RoundedCornerShape(16.dp)
internal val RailOverlayBorderWidth = 1.dp

internal val RailOverlayRowMinHeight = 48.dp
internal val RailOverlayRowPadH = 16.dp
internal val RailOverlayIconGap = 12.dp
internal val RailOverlayValueGap = 10.dp
internal val RailOverlayChevronGap = 6.dp
internal val RailOverlayChevronSize = 20.dp
internal val RailOverlayTextSize = 13.sp
internal val RailOverlayTextLineHeight = 19.sp

// 模态弹窗（宿主的确认 / 改名弹窗）用的标题与按钮行：字号取设置页说明弹窗那一套。
internal val RailOverlayTitleSize = 16.sp
internal val RailOverlayTitlePadTop = 20.dp
internal val RailOverlayTitlePadBottom = 4.dp
internal val RailOverlayActionsPadH = 8.dp
internal val RailOverlayActionsPadV = 8.dp
internal val RailOverlayActionsGap = 4.dp

/**
 * 容器量好、交给弹窗的几何（宿主经 `SideRail` 的 `hostOverlay` 槽拿到它，自己不再量）。
 *
 * @param side 停靠边（与本体同一侧）。
 * @param railWidth 侧轨本体宽 —— 弹窗卡贴它的内侧，永远不压在它上面。
 * @param gap 弹窗卡与侧轨本体之间的留白。
 * @param topInset / bottomInset 上 / 下让位线（状态栏 + 留白 / 宿主给的让位值 + 留白）。
 * @param containerWidth / containerHeight 根层容器尺寸。
 */
data class RailOverlayGeometry(
    val side: RailSide,
    val railWidth: Dp,
    val gap: Dp,
    val topInset: Dp,
    val bottomInset: Dp,
    val containerWidth: Dp,
    val containerHeight: Dp,
)

/** 弹窗卡贴哪一头：状态牌浮层贴顶（它在 ① 段），二级展开与「更多」贴底（③ 段）。 */
enum class RailOverlayAnchor { Top, Bottom }

/** 弹窗的稳定标识（宿主持有开合状态：同一时刻只开一个）。 */
object RailOverlayId {
    const val MORE: String = "more"
    const val STATUS: String = "status"
    const val SECONDARY_PREFIX: String = "secondary:"

    /** 某枚动作的二级展开。 */
    fun secondary(actionId: String): String = SECONDARY_PREFIX + actionId
}

/** 弹窗卡的缩放原点 = **靠侧轨的那个角**（停右 = 右上 / 右下，停左镜像）。 */
internal fun RailOverlayGeometry.transformOrigin(anchor: RailOverlayAnchor): TransformOrigin =
    TransformOrigin(if (side == RailSide.Right) 1f else 0f, if (anchor == RailOverlayAnchor.Bottom) 1f else 0f)

/**
 * 一张贴轨的弹窗卡。
 *
 * 自带两层：透明接点层（点外面收弹窗；**不**进无障碍树 —— 读屏用返回键收）与可选的压暗层
 * （[modal]：压暗正文，但**让开侧轨那一列**，侧轨本体保持可见不压暗）。
 *
 * @param modifier 画在卡上的附加修饰（容器用 `railBubbleLayer` 播进 / 退场）。
 * @param interactive 退场期传 `false`：接点层不再接指针，否则会吃掉正文的触摸。
 * @param onUnavailable 不可用的行被按下（点击必须有事发生，不做成静默的死按钮）。
 */
@Composable
fun BoxScope.RailOverlayCard(
    geometry: RailOverlayGeometry,
    anchor: RailOverlayAnchor,
    paneTitle: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    modal: Boolean = false,
    interactive: Boolean = true,
    onUnavailable: (String) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    // 接点层：透明、只拦点击、不压暗（它不是组件页那种 modal 面板）。
    // **不要水波纹**（`indication = null`）：它铺满整屏，默认的 indication 会在透明层上炸开一圈全屏涟漪。
    // `clearAndSetSemantics` 挂在 `clickable` **之后**：整层不进无障碍树（读屏不需要一个没有名字的整屏按钮）。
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
            )
            .clearAndSetSemantics { },
    )
    if (modal) {
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (geometry.side == RailSide.Right) {
                        Modifier.padding(end = geometry.railWidth)
                    } else {
                        Modifier.padding(start = geometry.railWidth)
                    },
                )
                .background(Color.Black.copy(alpha = RailScrimAlpha)),
        )
    }

    val right = geometry.side == RailSide.Right
    val cardWidth = minOf(
        RailOverlayMaxWidth,
        (geometry.containerWidth - geometry.railWidth - geometry.gap - RailOverlayEdgeGap)
            .coerceAtLeast(RailOverlayMinWidth),
    )
    Column(
        Modifier
            .align(
                when {
                    right && anchor == RailOverlayAnchor.Top -> Alignment.TopEnd
                    right -> Alignment.BottomEnd
                    anchor == RailOverlayAnchor.Top -> Alignment.TopStart
                    else -> Alignment.BottomStart
                },
            )
            .then(
                if (right) {
                    Modifier.padding(end = geometry.railWidth + geometry.gap)
                } else {
                    Modifier.padding(start = geometry.railWidth + geometry.gap)
                },
            )
            .then(
                if (anchor == RailOverlayAnchor.Top) {
                    Modifier.padding(top = geometry.topInset)
                } else {
                    Modifier.padding(bottom = geometry.bottomInset)
                },
            )
            .then(modifier)
            .width(cardWidth)
            .heightIn(max = (geometry.containerHeight - geometry.topInset - geometry.bottomInset).coerceAtLeast(0.dp))
            .cardShadow(CardShadowLevel.Float, RailOverlayShape)
            .background(Primer.BackgroundPrimary, RailOverlayShape)
            .border(RailOverlayBorderWidth, Primer.Border, RailOverlayShape)
            .railPaneTitle(paneTitle),
    ) {
        // 滚动在卡的**里面**：卡面、圆角与阴影不动，只有行滚。
        Column(Modifier.verticalScroll(rememberScrollState()), content = content)
    }
}

/**
 * 一枚贴轨的提示条（559）：一句原因 + 可选的一枚主动作。
 *
 * 容器自己的瞬时提示（不可用项被按下）与宿主的根层提示条（Git 的无写权限提示 / 推拉结果）**共用这一枚** ——
 * 位置都是「贴侧轨内侧、抬在让位线之上」，让位值来自容器量好的 [RailOverlayGeometry]，调用处不读 local、不写死 dp。
 *
 * 反色底：字用 `Primer.OnEmphasis`、主动作字用 `Primer.InverseAccent`（两者都必须与 `Primer.Gray900` 成对使用）。
 *
 * @param onDismiss 传 `null` = 整条不可点（容器自己的瞬时提示到点自己消失）；传了就点一下收起。
 * @param maxLines 正文最多几行（超出省略）；宿主的长文案传 3。
 */
@Composable
fun BoxScope.RailHintCard(
    geometry: RailOverlayGeometry,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val right = geometry.side == RailSide.Right
    Row(
        Modifier
            .align(if (right) Alignment.BottomEnd else Alignment.BottomStart)
            .then(
                if (right) {
                    Modifier.padding(end = geometry.railWidth + geometry.gap)
                } else {
                    Modifier.padding(start = geometry.railWidth + geometry.gap)
                },
            )
            .padding(bottom = geometry.bottomInset + RailHintLift)
            .then(modifier)
            .widthIn(max = RailHintMaxWidth)
            .cardShadow(CardShadowLevel.Float, RailHintShape)
            .clip(RailHintShape)
            .background(Primer.Gray900)
            .then(if (onDismiss != null) Modifier.clickable(onClick = onDismiss) else Modifier)
            .padding(RailHintPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = Primer.OnEmphasis,
            fontSize = RailHintTextSize,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.width(RailHintActionGap))
            Text(
                actionLabel,
                color = Primer.InverseAccent,
                fontSize = RailHintTextSize,
                modifier = Modifier.clickable(onClick = onAction),
            )
        }
    }
}

/** 组内分隔线（画在行的顶部；每组第一行传 `divider = false`）。与设置页 `SettingsDivider` 同一档。 */
@Composable
internal fun RailOverlayDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Primer.Border))
}

/**
 * 弹窗里的一行（设置页的行型）：图标牌 + 名称 +（可选）值 +（可选）`›`。
 *
 * 不可用时不做成静默的死行：图标牌转中性灰、读屏能读到 [unavailableReason]，按下给提示。
 */
@Composable
fun RailOverlayRow(
    icon: ImageVector,
    tone: TintRole,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    enabled: Boolean = true,
    unavailableReason: String = "",
    divider: Boolean = true,
    chevron: Boolean = false,
    onUnavailable: (String) -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        if (divider) RailOverlayDivider()
        Row(
            Modifier
                .fillMaxWidth()
                .railActionClick {
                    if (enabled) onClick() else onUnavailable(unavailableReason.ifBlank { name })
                }
                .railUnavailableReason(if (enabled) "" else unavailableReason)
                .defaultMinSize(minHeight = RailOverlayRowMinHeight)
                .padding(horizontal = RailOverlayRowPadH),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintChip(icon, if (enabled) tone else TintRole.NEUTRAL, contentDescription = null)
            Spacer(Modifier.width(RailOverlayIconGap))
            // 名称与值各占一个权重盒：值负责省略，不许值去挤名称（设置页 §4.2）。
            Text(
                name,
                fontSize = 14.sp,
                color = if (enabled) Primer.TextPrimary else Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                Spacer(Modifier.width(RailOverlayValueGap))
                Text(
                    value,
                    fontSize = 12.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
            if (chevron) {
                Spacer(Modifier.width(RailOverlayChevronGap))
                Icon(
                    BranchbaseIcons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = Primer.TextTertiary,
                    modifier = Modifier.size(RailOverlayChevronSize),
                )
            }
        }
    }
}

/**
 * 弹窗卡的标题（560）：16sp 半粗、`Primer.TextPrimary` —— 与设置页说明弹窗的标题同一套。
 *
 * 正文用 [RailOverlayTextRow]（13sp / 19sp `TextSecondary`），按钮用 [RailOverlayActions]。
 */
@Composable
fun RailOverlayTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = RailOverlayTitleSize,
        fontWeight = FontWeight.SemiBold,
        color = Primer.TextPrimary,
        modifier = modifier.padding(
            start = RailOverlayRowPadH,
            end = RailOverlayRowPadH,
            top = RailOverlayTitlePadTop,
            bottom = RailOverlayTitlePadBottom,
        ),
    )
}

/** 弹窗卡的按钮行（靠右；按钮沿用设置页说明弹窗的 `TextButton`）。 */
@Composable
fun RailOverlayActions(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = RailOverlayActionsPadH, vertical = RailOverlayActionsPadV),
        horizontalArrangement = Arrangement.spacedBy(RailOverlayActionsGap, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 弹窗里的一行只读文字（状态牌的 `lines`）：不是入口，所以没有水波纹、不可点。 */
@Composable
fun RailOverlayTextRow(
    text: String,
    modifier: Modifier = Modifier,
    divider: Boolean = true,
) {
    Column(modifier.fillMaxWidth()) {
        if (divider) RailOverlayDivider()
        Text(
            text,
            fontSize = RailOverlayTextSize,
            lineHeight = RailOverlayTextLineHeight,
            color = Primer.TextSecondary,
            modifier = Modifier.padding(horizontal = RailOverlayRowPadH, vertical = RailOverlayRowMinHeight / 4),
        )
    }
}
