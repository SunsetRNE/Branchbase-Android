package com.branchbase.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.ui.log.Logger
import com.branchbase.ui.profile.ModeOptionRow
import com.branchbase.ui.profile.SubPageHeader
import com.branchbase.ui.rail.SideRailDockRuntime
import com.branchbase.ui.rail.setSideRailDockSide
import com.branchbase.uikit.rail.RailSide

/**
 * 侧边工作栏（设置 → 侧边工作栏）—— 目前只有「停靠边」。
 *
 * ## 为什么换边要有设置项
 *
 * 握柄可以拖过中线换边，但 **TalkBack 下拖动不可用**（第二轮裁决第 14 条）：没有非手势出口，
 * 读屏用户就只能停在默认的右侧。所以换边在这里再给一条路 —— 写的是与根层宿主**同一份**
 * 落盘（`ui/rail/SideRailDock.kt`），握柄换边与这一页永远一致。
 *
 * ## 行型
 *
 * 沿用设置页的封闭行型（`settings-design.md` §四）：两档互斥用 [ModeOptionRow]，不自制行。
 * 纵向位置不落盘（它跟着窗口高度走，只记会话），所以这里没有第二组。
 */
@Composable
fun SideRailScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入侧边工作栏设置页", "Compose") }
    val context = LocalContext.current
    // 停靠边读**进程级 state**（落盘值在 init 里读一次）：写它走 setSideRailDockSide（落盘 + 写 state），
    // 根层宿主读同一个 state —— 同一进程内改完立即生效，不必重启（读屏用户唯一的换边出口）。
    remember { SideRailDockRuntime.init(context) }
    val side = SideRailDockRuntime.side

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageHeader(stringResource(R.string.rail_settings_title), onBack)

        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            SettingsSection(stringResource(R.string.rail_dock_side)) {
                RailSide.entries.forEachIndexed { index, entry ->
                    ModeOptionRow(
                        label = stringResource(
                            if (entry == RailSide.Left) R.string.rail_dock_left else R.string.rail_dock_right,
                        ),
                        desc = null,
                        selected = side == entry,
                        divider = index != 0,
                        onClick = { setSideRailDockSide(context, entry) },
                    )
                }
            }
        }
    }
}
