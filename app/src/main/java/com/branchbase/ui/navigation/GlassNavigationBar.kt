package com.branchbase.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 主界面（首页 / 消息）的悬浮玻璃导航栏。
 *
 * 形状、材质、透镜、降级全在 [GlassBar] 里 —— 三处底部导航（主界面 / 仓库页 / 个人页）
 * 共用同一份实现，这里只负责把 [NavDestination] 翻译成 [GlassBarItem]。
 *
 * 主界面 / 仓库页 / 个人页**一律不显示文字**（2026-11-25 决策）：底栏只留图标，
 * 读屏名仍由 `labelRes` 提供 —— 视觉上干净，无障碍语义不丢。
 */
@Composable
fun GlassNavigationBar(
    selected: NavDestination,
    onSelect: (NavDestination) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * 各 Tab 的角标数字（未读数）。与实心悬浮栏 `FloatingNavigationBar(badgeCounts = …)` 同一份语义：
     * 两种栏**必须**都能显示未读数，否则「开了玻璃栏就看不到未读」（issue #3 P1-1）。
     */
    badgeCounts: Map<NavDestination, Int> = emptyMap(),
    /**
     * 这次渲染哪几格（顺序即左右次序）。与实心悬浮栏 `FloatingNavigationBar(destinations = …)`
     * 同一份语义：「仓库」Tab 按开关出现，两种材质必须是同一组格子。
     */
    destinations: List<NavDestination> = NavDestination.entries,
) {
    GlassBar(
        items = destinations.map { dest ->
            GlassBarItem(
                icon = dest.icon,
                labelRes = dest.labelRes,
                selected = dest == selected,
                onClick = { onSelect(dest) },
                badgeCount = badgeCounts[dest] ?: 0,
            )
        },
        modifier = modifier,
    )
}
