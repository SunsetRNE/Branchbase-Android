package com.branchbase.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.branchbase.theme.Primer
import com.branchbase.uikit.RoundCountBadge
import com.branchbase.uikit.theme.ElementMotion
import com.branchbase.uikit.theme.MotionRuntime

/**
 * 数量 badge（通用组件，可叠加到任意导航变体）。
 *
 * 规格：16dp 的**圆**（1~2 位；`99+` 退化成胶囊，见 `RoundCountBadge`），红底白字 10sp。
 * 出现/消失带缩放淡入淡出 —— 未读数从 0 变 1 是很高频的事件，硬切会显得整条导航栏「抖了一下」。
 *
 * 形状与「三位数起收成 `99+`」都由 `:ui-kit` 的 `RoundCountBadge` / `countBadgeLabel` 承担：
 * 消息页标题徽标与图标角标用的是同一份，底栏不再自己写一遍。
 */
@Composable
fun CountBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    // 徽标是元素级动效，时长必须跟着运行时档位走（关闭 / 系统「移除动画」= 0ms 当帧出现）。
    // 用 `duration` 而不是直接读 `animates`：系统把动画缩放调到 0.5x 时也要一起缩短（减弱档）。
    val badgeMs = MotionRuntime.duration(ElementMotion.BADGE_MS)
    AnimatedVisibility(
        visible = count > 0,
        enter = scaleIn(tween(badgeMs), initialScale = ElementMotion.BADGE_SCALE) +
            fadeIn(tween(badgeMs)),
        exit = scaleOut(tween(badgeMs), targetScale = ElementMotion.BADGE_SCALE) +
            fadeOut(tween(badgeMs)),
        modifier = modifier,
    ) {
        RoundCountBadge(
            count = count,
            containerColor = Primer.Red500,
            contentColor = Color.White,
        )
    }
}
