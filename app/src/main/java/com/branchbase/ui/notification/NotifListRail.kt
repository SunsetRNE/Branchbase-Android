package com.branchbase.ui.notification

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.theme.color
import com.branchbase.uikit.HintTooltip
import com.branchbase.uikit.PageHeaderGap
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.MotionRuntime

/**
 * 顶栏「扩展常驻槽」：一条住在标题卡与右侧三枚动作之间的**横轨**（`PageHeaderCards` 的 `center` 槽）。
 *
 * 轨道上的列表是**提前预设好的一套口径**（[NotifList]，自带判定），抽屉里的是用户手动选的参数 ——
 * 两者是两层，同时成立。轨道自己**不写任何抽屉状态**，只报「应用了哪个列表」。
 *
 * ## 状态
 *
 * | 状态 | 轨道上有什么 |
 * |---|---|
 * | 闲置 | 只有轨道按钮 |
 * | 点轨道按钮 | 全部列表图标展开，靠右排 |
 * | 点某个列表图标 | 应用该列表，其余收起，只留它 |
 * | 再点轨道按钮 | 全部图标再展开，已应用的那枚高亮 |
 *
 * 再点一次已应用的图标 = 取消（由调用点判断，[onSelect] 每次都报）。
 *
 * ## 为什么是横轨而不是 SideRail 的第三个宿主
 *
 * SideRail 是贴屏幕边的竖轨（`:ui-kit` 的 `rail` 包）；这里是顶栏里的一条，宽度跟内容走、
 * 靠右排，放不下时向左溢出 → 横向滚动 + 两端渐隐。手机 / 折叠 / 平板 / 三折叠的顶栏空位宽度
 * 差很多，自适应宽度 + 滚动渐隐让同一条轨在四种屏上都成立。
 */
@Composable
fun NotifListRail(
    applied: NotifList?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelect: (NotifList) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // 轨道按钮之外剩下的宽度就是列表图标能占的上限（先取出来：`Row` 的作用域里拿不到它）
        val stripMax = (maxWidth - RailSlotSize).coerceAtLeast(0.dp)
        Row(
            Modifier
                .align(Alignment.CenterEnd)
                // `PageHeaderCards` 在中间槽与右侧动作之间留了 [PageHeaderGap]；轨道按钮要跟筛选 / 刷新 /
                // 已读是同一排等距的图标（实测：其余图标牌之间都是 12dp，差了这 8dp 就是 20dp），所以往右补上这一段
                .offset(x = PageHeaderGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 列表图标在**轨道按钮左边**：宽度跟内容走，放不下时向左溢出。
            // （顺序别写反：这一行从左往右排，先写的在左 —— 轨道按钮必须最后写才钉在右端、紧贴筛选图标。）
            Row(
                Modifier
                    .widthIn(max = stripMax)
                    .horizontalScroll(scroll)
                    .railScrollFadeX(scroll, Primer.BackgroundPrimary),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 逆序画：第 1 个列表紧贴轨道按钮（这一列靠右排）
                NotifList.entries.reversed().forEach { list ->
                    AnimatedVisibility(
                        visible = expanded || list == applied,
                        enter = expandHorizontally(tween(MotionRuntime.duration(RAIL_EXPAND_MS))) +
                            fadeIn(tween(MotionRuntime.duration(RAIL_FADE_MS))),
                        exit = shrinkHorizontally(tween(MotionRuntime.duration(RAIL_EXPAND_MS))) +
                            fadeOut(tween(MotionRuntime.duration(RAIL_FADE_MS))),
                    ) {
                        RailSlot(
                            hint = stringResource(list.labelRes),
                            icon = listIcon(list),
                            role = listRole(list),
                            applied = list == applied,
                            onClick = { onSelect(list) },
                        )
                    }
                }
            }
            // 轨道按钮钉在右端（紧贴筛选图标），不参与滚动
            RailSlot(
                hint = stringResource(R.string.label_notif_list_rail),
                icon = BranchbaseIcons.Filled.Dashboard,
                role = if (expanded) TintRole.EMPHASIS else TintRole.NEUTRAL_SUBTLE,
                applied = false,
                onClick = onToggleExpanded,
            )
        }
    }
    LaunchedEffect(expanded) {
        if (!expanded) return@LaunchedEffect
        // 展开时停在最右（紧贴轨道按钮的那几枚先露出）；槽位展开动画期间最大值在变，跟着走
        snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) }
    }
}

/** 命中区与顶栏三连同档（34dp 盒 + 22dp 图标牌）。 */
private val RailSlotSize = 34.dp

/** 图标槽位展开 / 收起的时长（与原型一致）。 */
private const val RAIL_EXPAND_MS = 200
private const val RAIL_FADE_MS = 160

/** 滚动时的两端渐隐：滚到头的那一端不渐隐（与 SideRail 的竖向渐隐同一套写法）。 */
@Composable
private fun Modifier.railScrollFadeX(scrollState: ScrollState, background: Color): Modifier {
    val fadePx = with(LocalDensity.current) { RailFadeWidth.toPx() }
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = fadePx.coerceAtMost(size.width)
            if (fade <= 0f) return@drawWithContent
            if (scrollState.canScrollForward) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, background),
                        startX = size.width - fade,
                        endX = size.width,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (scrollState.canScrollBackward) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(background, Color.Transparent),
                        startX = 0f,
                        endX = fade,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

private val RailFadeWidth = 32.dp

/** 一枚轨道图标：点击做动作、长按出提示气泡；应用中的那一枚底色加深并带一圈描边。 */
@Composable
private fun RailSlot(
    hint: String,
    icon: ImageVector,
    role: TintRole,
    applied: Boolean,
    onClick: () -> Unit,
) {
    Box(Modifier.size(RailSlotSize)) {
        HintTooltip(
            hint = hint,
            onClick = onClick,
            modifier = Modifier.matchParentSize(),
        ) {
            val tint = role.color()
            Box(
                Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(tint.copy(alpha = if (applied) 0.24f else 0.12f))
                    .then(
                        if (applied) Modifier.border(1.5.dp, tint, RoundedCornerShape(7.dp)) else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = hint, tint = tint, modifier = Modifier.size(13.dp))
            }
        }
    }
}

private fun listIcon(list: NotifList): ImageVector = when (list) {
    NotifList.PR -> BranchbaseIcons.Filled.Merge
    NotifList.SUBSCRIBED -> BranchbaseIcons.Filled.Notifications
    NotifList.ASSIGNED_ISSUE -> BranchbaseIcons.Filled.PersonAdd
}

private fun listRole(list: NotifList): TintRole = when (list) {
    NotifList.PR -> TintRole.ACCENT
    NotifList.SUBSCRIBED -> TintRole.NEUTRAL
    NotifList.ASSIGNED_ISSUE -> TintRole.WARNING
}
