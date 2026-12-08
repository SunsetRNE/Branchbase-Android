package com.branchbase.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 主界面（首页 / 消息）的实心悬浮导航栏 —— 「悬浮玻璃导航栏」关着时用它。
 *
 * 形状、阴影、滑块与选中态全在 [FloatingBar] 里 —— 三处底部导航（主界面 / 仓库页 / 个人页）
 * 共用同一份实现，这里只负责把 [NavDestination] 翻译成 [GlassBarItem]。
 *
 * 与 [GlassNavigationBar] 是同一个版式的两种材质（玻璃 / 实心），所以两份薄包装的参数
 * 必须一一对应：未读数、读屏名、选中判据都不许只在一处有。
 */
@Composable
fun FloatingNavigationBar(
    selected: NavDestination,
    onSelect: (NavDestination) -> Unit,
    modifier: Modifier = Modifier,
    /** 各 Tab 的角标数字（未读数）。与玻璃栏 `GlassNavigationBar(badgeCounts = …)` 同一份语义。 */
    badgeCounts: Map<NavDestination, Int> = emptyMap(),
    /**
     * 这次渲染哪几格（顺序即左右次序）。
     *
     * 「仓库」Tab 按开关出现（默认行为管理）：关掉时调用方传 `NavDestination.entries` 去掉它的两格，
     * 栏宽、格宽与滑块都会跟着少一格重新算 —— 栏自己不去读设置。
     */
    destinations: List<NavDestination> = NavDestination.entries,
) {
    FloatingBar(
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
