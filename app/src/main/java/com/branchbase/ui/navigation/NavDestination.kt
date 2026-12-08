package com.branchbase.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.branchbase.R
import com.branchbase.uikit.icons.BranchbaseIcons

/**
 * 底部导航目标（最多 3 个 Tab）。
 *
 * 规格：图标 22dp，选中主蓝。
 * 说明：原「探索」Tab 只有占位页（`探索（待接入）`），已随占位页一并移除。
 *
 * 「仓库」是**按开关出现的 Tab**（设置 → 默认行为管理 → 主 Tab 显示仓库列表）：
 * 开着时主底栏渲染 [Home] / [Repositories] / [Notifications] 三格，关掉时只有首尾两格 ——
 * 渲染哪几格由调用方给（见 `MainScreen`），枚举本身不藏开关。
 *
 * 声明次序 = 屏幕上的左右次序（[SpringCoverSwitcher] 的覆盖方向由 `ordinal` 给）。
 */
enum class NavDestination(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Home(R.string.nav_home, BranchbaseIcons.Filled.Home),
    Repositories(R.string.profile_tab_repositories, BranchbaseIcons.Filled.Folder),
    Notifications(R.string.nav_messages, BranchbaseIcons.Filled.Notifications),
}
