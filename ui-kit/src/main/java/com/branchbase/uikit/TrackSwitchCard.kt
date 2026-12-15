package com.branchbase.uikit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.selectionColor

/** 轨道卡的一段：图标 + 文案。 */
data class TrackSegment(val label: String, val icon: ImageVector)

/** 轨道的圆角：与顶栏小卡同一套（[FloatCardShape] 9dp），内衬 2dp 后胶囊是 7dp。 */
private val TrackShape = RoundedCornerShape(9.dp)
private val CapsuleShape = RoundedCornerShape(7.dp)
private val CapsuleCorner = 7.dp

/** 轨道内衬 / 段间距：2dp（与发布编辑页的轨道式三段同一套）。 */
private val TrackPadding = 2.dp
private val TrackGap = 2.dp

/** 一段的下限高度：28dp + 上下各 2dp 内衬 = 顶栏小卡的一行（[FloatCardRowHeight] 32dp）。 */
private val SegmentMinHeight = 28.dp

/** 命中区下限：卡面只有 32dp 高，命中区上下外扩到 Material 的最小触控目标 48dp。 */
private val SegmentMinHit = 48.dp

/** 段的横向内边距 / 图标牌与文案的间距（与日志页动作卡同一套比例）。 */
private val SegmentPadding = 7.dp
private val SegmentIconGap = 5.dp

/**
 * 分段切换轨道卡：**整块灰底轨道 + 一枚滑动的白胶囊**，每段是「图标牌 + 文案」。
 *
 * 给顶栏右上角用的紧凑形态（日志页的「时间流 / 原始日志」）：轨道高 32dp，与返回卡 / 标题卡
 * 同一行高；段数不写死，但宽度**跟内容走** —— 轨道只占它需要的宽度，放进
 * [PageHeaderCards] 的 `center` 槽后由槽位把剩下的空位给它，放不下时文案自己省略，
 * 不会去挤标题卡。
 *
 * 样式与发布编辑页的「轨道式三段」同源（整块 `Gray150` 做轨道、选中项是滑动的
 * `BackgroundPrimary` 胶囊），区别只在两处：段里多一枚图标牌；胶囊用弹簧滑动
 * （与 [CardSegments] 同一组参数），文字色同步 180ms。
 *
 * 选中态由三件事一起说清「换到哪一段了」：胶囊滑过去、图标牌由中性变主色、文案由次要色变主色。
 *
 * ## 命中区 48dp
 *
 * 卡面为了跟顶栏齐平只有 32dp 高，低于 Material 的最小触控目标。所以每段的命中盒是 48dp 高
 * （上下各外扩 8dp、画在轨道之外），水波纹仍裁在胶囊形状里 —— 命中区与卡面分开画。
 *
 * ## 高度只定下限
 *
 * 段内容是 `heightIn(min = 28.dp)`，卡面高度由实测的命中盒反推（减掉外扩的 20dp）：
 * 系统字体放大时长高的是整张卡（顶栏那一行跟着长），不会切字。
 */
@Composable
fun TrackSwitchCard(
    segments: List<TrackSegment>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    require(segments.isNotEmpty()) { "TrackSwitchCard 至少要有一段" }
    val count = segments.size
    val index = selectedIndex.coerceIn(0, segments.lastIndex)
    val interactions = remember(count) { List(count) { MutableInteractionSource() } }
    val capsuleColor = Primer.BackgroundPrimary
    // 胶囊位置：动画值只在**绘制阶段**读（`drawBehind`），滑动时不重排、不重组。
    val slide = animateFloatAsState(
        targetValue = index.toFloat(),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "track-switch-capsule",
    )

    Layout(
        modifier = modifier
            .background(Primer.Gray150, TrackShape)
            // 指示器先画、段内容后画：内容盖在胶囊上。
            .drawBehind {
                val pad = TrackPadding.toPx()
                val gap = TrackGap.toPx()
                val cell = (size.width - pad * 2 - gap * (count - 1)) / count
                val radius = CapsuleCorner.toPx()
                drawRoundRect(
                    color = capsuleColor,
                    topLeft = Offset(pad + (cell + gap) * slide.value, pad),
                    size = Size(cell, size.height - pad * 2),
                    cornerRadius = CornerRadius(radius, radius),
                )
            },
        content = {
            segments.forEachIndexed { i, segment ->
                TrackSegmentBox(
                    segment = segment,
                    selected = i == index,
                    interaction = interactions[i],
                    onSelect = { onSelect(i) },
                )
            }
        },
    ) { measurables, constraints ->
        val gapPx = TrackGap.roundToPx()
        val padPx = TrackPadding.roundToPx()
        // 每段最多分到均等的空位：轨道比空位窄时按内容量，比空位宽时每段等宽、文案省略。
        val cellMax = ((constraints.maxWidth - padPx * 2 - gapPx * (count - 1)) / count).coerceAtLeast(0)
        // 等宽的格子 = 最宽那一段的固有宽度（先问固有宽度，再按这个宽度量 —— 一趟量完）。
        val cell = measurables.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }.coerceIn(0, cellMax)
        val placeables = measurables.map {
            it.measure(Constraints(minWidth = cell, maxWidth = cell, minHeight = 0, maxHeight = Constraints.Infinity))
        }
        // 量出来的是命中盒（≥48dp）：卡面高度 = 命中盒高度 − 上下外扩的那 20dp。
        val hitH = placeables.maxOf { it.height }
        val contentH = (hitH - (SegmentMinHit - SegmentMinHeight).roundToPx())
            .coerceAtLeast(SegmentMinHeight.roundToPx())
        val width = cell * count + gapPx * (count - 1) + padPx * 2
        val height = contentH + padPx * 2
        layout(width, height) {
            placeables.forEachIndexed { i, placeable ->
                // 命中盒比卡面高 20dp：垂直居中后上下各伸出 8dp（不裁剪，照常命中）。
                placeable.placeRelative(padPx + i * (cell + gapPx), (height - placeable.height) / 2)
            }
        }
    }
}

/**
 * 一段：命中盒（整格宽、48dp 下限、`selectable`）里居中放着内容盒（28dp 下限、胶囊形状、只画水波纹），
 * 内容盒里是「图标牌 + 文案」。读屏语义在命中盒上，内容整体清掉。
 */
@Composable
private fun TrackSegmentBox(
    segment: TrackSegment,
    selected: Boolean,
    interaction: MutableInteractionSource,
    onSelect: () -> Unit,
) {
    Box(
        Modifier
            .heightIn(min = SegmentMinHit)
            .selectable(
                selected = selected,
                role = Role.Tab,
                interactionSource = interaction,
                indication = null,
                onClick = onSelect,
            )
            .semantics { contentDescription = segment.label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .heightIn(min = SegmentMinHeight)
                .clip(CapsuleShape)
                .indication(interaction, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier
                    .padding(horizontal = SegmentPadding)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TintChip(
                    icon = segment.icon,
                    role = if (selected) TintRole.ACCENT else TintRole.NEUTRAL,
                    size = 18.dp,
                    corner = 6.dp,
                    iconSize = 11.dp,
                )
                Spacer(Modifier.width(SegmentIconGap))
                Text(
                    segment.label,
                    fontSize = 11.sp,
                    // 字重不随选中变：变粗会让这一段的宽度跳一下，胶囊跟着抖。
                    fontWeight = FontWeight.SemiBold,
                    color = selectionColor(selected, on = Primer.TextPrimary, off = Primer.TextSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
