package com.branchbase.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.ElementMotion
import com.branchbase.uikit.theme.MotionRuntime

/**
 * 角标上的字（纯函数，便于单测）：三位数起收成 `99+`。
 *
 * 16dp 高的胶囊里放 4 个字符就会撑破圆角，而 `1000+` 与 `99+` 对用户是同一个意思。
 * 实心悬浮栏与玻璃栏共用这一个（[CountBadge]），两处各写一份迟早会一个 `99+`、一个 `100+`。
 */
internal fun countBadgeLabel(count: Int): String = if (count > 99) "99+" else "$count"

/**
 * 数量 badge（通用组件，可叠加到任意导航变体）。
 *
 * 规格：16dp 高胶囊，红底白字 10sp。出现/消失带缩放淡入淡出 ——
 * 未读数从 0 变 1 是很高频的事件，硬切会显得整条导航栏「抖了一下」。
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
        Box(
            modifier = Modifier
                .background(Primer.Red500, RoundedCornerShape(8.dp))
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                countBadgeLabel(count),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
