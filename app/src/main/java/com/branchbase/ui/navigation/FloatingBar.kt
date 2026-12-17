package com.branchbase.ui.navigation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.branchbase.theme.Primer
import com.branchbase.uikit.adaptive.AdaptiveLayoutPolicy
import com.branchbase.uikit.adaptive.LocalLayoutPlan
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.ElementMotion
import com.branchbase.uikit.theme.LocalIsDarkTheme
import com.branchbase.uikit.theme.MotionRuntime
import com.branchbase.uikit.theme.cardShadow
import com.branchbase.uikit.theme.rememberPressFeedback

/** 胶囊形状：`50%` 圆角 —— 与玻璃栏容器同一个形状，两种材质换起来版式不跳。 */
private val CapsuleShape = RoundedCornerShape(percent = 50)

/**
 * 实心悬浮栏的可调参数（**唯一真源**）。
 *
 * 尺寸真源仍在 [AdaptiveLayoutPolicy]（栏高 / 内边距 / 格宽），这里只放**滑块自己**的三件事：
 * 它与格子的最小间隙、宽度上限、位移时长。
 */
object FloatingBarSpec {

    /**
     * 滑块与所在格子边缘的最小间隙（上下左右各一份）。
     *
     * 6 槽位的紧凑屏每格只有约 55dp，滑块贴着格边会顶到邻格；留 4dp 之后它永远与邻格隔开一条缝。
     */
    val PillInset: Dp = 4.dp

    /**
     * 滑块宽度上限。
     *
     * 2 槽位时每格有 72dp，滑块若铺满整格就成了一块白板而不是「包着图标」；
     * 48dp ≈ 图标 22dp + 左右各 13dp，读作「一枚刚好裹住图标的胶囊」。
     */
    val PillMaxWidth: Dp = 48.dp

    /**
     * 滑块位移时长（元素级）。
     *
     * 底栏 Tab 是最高频的点击目标，按 `ui-design.md` §3「元素级不做回弹」用 tween 而不是弹簧：
     * 回弹第一次是「活泼」，第十次就是「拖沓」。实际时长过 [MotionRuntime.duration]。
     */
    const val PILL_MS: Int = 220
}

/**
 * 实心悬浮导航栏 —— 三处底部导航（主界面 / 仓库页 / 个人页）在**关掉玻璃材质**时共用的形态。
 *
 * ## 与 [GlassBar] 的关系：同一份版式，两种材质
 *
 * 栏宽 / 格宽 / 图标尺寸 / 内边距全部来自 [AdaptiveLayoutPolicy.metrics]，与玻璃栏逐项相同；
 * 区别只在材质与选中态的表达：
 *
 * | | [GlassBar]（设置里开玻璃） | 本栏（默认） |
 * |---|---|---|
 * | 容器 | 采样页面像素的液态玻璃 | 中性填充胶囊 + `Float` 档阴影 |
 * | 选中态 | 滑块折射出染色层 | **一枚凸起滑块滑过去裹住选中项** |
 * | 图标颜色 | 选中项在滑块里透出强调色 | **不换色**：选中与否都是 `IconPrimary` |
 *
 * ## 选中态为什么是「包裹」而不是「变色」
 *
 * 旧的整宽栏靠「图标变蓝」表达选中（仓库页只有这一条），个人页多一枚原地淡入的淡蓝胶囊。
 * 变色是**每格各自**的事，切换时看不出「从哪来、到哪去」；滑块是**一枚**在栏面上移动的东西，
 * 它滑过去的那段位移本身就是切换的方向感 —— 所以图标颜色不再参与表达，两态都是 `IconPrimary`。
 *
 * 滑块是凸起的白色胶囊（深色下换成更亮的中性面）+ `Subtle` 档阴影：
 * 浅色板里 `canvas` 与 `canvasSubtle` 同为纯白，白滑块压在白栏上只剩阴影可读，
 * 所以栏面用 `Gray150`、滑块用 `BackgroundPrimary`，让「凸起」由**面的明度差 + 阴影**两件事一起给。
 *
 * ## 动效
 *
 * 位置与显隐都是 tween，时长过 [MotionRuntime.duration]：关闭档 / 系统「移除动画」时当帧到位。
 * 两个值都只在 `graphicsLayer {}` 里读 —— 滑块移动的那几帧不重组、不重新布局。
 *
 * 无选中（[selectedBarSlot] = -1，例如仓库页落在 ⋮ 子页 / 设置页）时滑块淡出、不压任何一格，
 * 手柄自己高亮 —— 与玻璃栏「无选中时不画滑块」同一条语义。
 */
@Composable
fun FloatingBar(
    items: List<GlassBarItem>,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val dark = LocalIsDarkTheme.current
    val navPlan = LocalLayoutPlan.current.nav
    // 末尾的手柄（⋮）也占一格：与玻璃栏同构，否则导航项会被拉宽、滑块位置全错。
    val cellCount = (items.size + if (trailing != null) 1 else 0).coerceAtLeast(1)
    val metrics = AdaptiveLayoutPolicy.metrics(navPlan, cellCount)

    // -1 = 一个都不选中（见 [selectedBarSlot]）；滑块位置另算，不在这里 coerce。
    val selectedSlot = selectedBarSlot(items)
    val sliderSlot = sliderSlotOf(selectedSlot)

    val pillWidth = minOf(FloatingBarSpec.PillMaxWidth, metrics.cellWidth - FloatingBarSpec.PillInset * 2)
        .coerceAtLeast(metrics.iconSize)
    val pillHeight = navPlan.pillHeight - FloatingBarSpec.PillInset * 2
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr

    val slot = animateFloatAsState(
        targetValue = sliderSlot.toFloat(),
        animationSpec = tween(
            MotionRuntime.duration(FloatingBarSpec.PILL_MS),
            easing = FastOutSlowInEasing,
        ),
        label = "floating-bar-pill-slot",
    )
    val pillAlpha = animateFloatAsState(
        targetValue = if (selectedSlot >= 0) 1f else 0f,
        animationSpec = tween(MotionRuntime.duration(ElementMotion.COLOR_MS)),
        label = "floating-bar-pill-alpha",
    )

    Box(
        modifier = modifier
            .width(metrics.barWidth)
            .height(navPlan.height),
        contentAlignment = Alignment.CenterStart,
    ) {
        // 容器面：中性填充 + 贴底胶囊那一档阴影（`Float`）。
        // `clip = false` 让阴影画在裁剪之外 —— 阴影是模糊的，裁到胶囊里会被切出一条硬边。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .cardShadow(CardShadowLevel.Float, CapsuleShape, clip = false)
                .clip(CapsuleShape)
                .background(Primer.Gray150),
        )

        // 滑块：画在栏面之上、图标行之下 —— 它不接手势，所以永远不会吃掉任何一格的点按
        // （玻璃栏的滑块带 pointerInput，才需要「必须始终跟着真实选中项走」那条硬约束）。
        Box(
            modifier = Modifier
                .size(pillWidth, pillHeight)
                .graphicsLayer {
                    alpha = pillAlpha.value
                    val cellPx = metrics.cellWidth.toPx()
                    val centerX = navPlan.containerPadding.toPx() + slot.value * cellPx + cellPx / 2f
                    // `size` 是滑块自己的尺寸；镜像时要用**栏**宽来算（栏宽 = 滑块所在坐标系的全宽）。
                    translationX = if (isLtr) {
                        centerX - size.width / 2f
                    } else {
                        metrics.barWidth.toPx() - centerX - size.width / 2f
                    }
                }
                .cardShadow(CardShadowLevel.Subtle, CapsuleShape, clip = false)
                .clip(CapsuleShape)
                .background(if (dark) Primer.Gray200 else Primer.BackgroundPrimary),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = navPlan.containerPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingBarCells(
                items = items,
                trailing = trailing,
                iconSize = metrics.iconSize,
            )
        }
    }
}

/**
 * 一行里的所有槽位：导航项 + 可选手柄。
 *
 * 手柄与玻璃栏的尾部槽位同构（`weight(1f)` + `padding(2.dp)`），两处手柄的落点因此一致。
 */
@Composable
private fun RowScope.FloatingBarCells(
    items: List<GlassBarItem>,
    trailing: (@Composable () -> Unit)?,
    iconSize: Dp,
) {
    items.forEach { item ->
        FloatingBarCell(
            item = item,
            iconSize = iconSize,
        )
    }
    if (trailing != null) {
        Box(
            modifier = Modifier.weight(1f).fillMaxHeight().padding(2.dp),
            contentAlignment = Alignment.Center,
        ) { trailing() }
    }
}

/**
 * 一个导航项：只有图标 + 点击 + 角标。
 *
 * 按压反馈是**图标的缩放**（[rememberPressFeedback]，0.94 / 120ms），不画整格 ripple ——
 * 48dp 的栏里整格水波纹会铺成一块灰方块（2026-11-25 的安装态反馈，见 `bottom-bar-design.md` §三）。
 */
@Composable
private fun RowScope.FloatingBarCell(
    item: GlassBarItem,
    iconSize: Dp,
) {
    val press = rememberPressFeedback()
    val label = stringResource(item.labelRes)
    Column(
        modifier = Modifier
            .clip(CapsuleShape)
            .clickable(
                interactionSource = press.interaction,
                indication = null,
                role = Role.Tab,
                onClick = item.onClick,
            )
            .semantics { selected = item.selected }
            .fillMaxHeight()
            .weight(1f),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = press.scale.value
                scaleY = press.scale.value
            },
        ) {
            Icon(
                item.icon,
                contentDescription = label,
                // 选中与否都是同一个颜色：选中态由滑块「包住」表达，不靠换色
                // （见文件头「选中态为什么是包裹而不是变色」）。
                tint = Primer.IconPrimary,
                modifier = Modifier.size(iconSize),
            )
            CountBadge(item.badgeCount, Modifier.align(Alignment.TopEnd))
        }
    }
}
