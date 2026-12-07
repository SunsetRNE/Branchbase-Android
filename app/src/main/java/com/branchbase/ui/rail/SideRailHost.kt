package com.branchbase.ui.rail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.translate.TranslateProvider
import com.branchbase.translate.TranslateSettings
import com.branchbase.translate.rail.LocalTranslateRailStrings
import com.branchbase.translate.rail.TranslateRailContribution
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.hiddenLayerIsolation
import com.branchbase.ui.profile.addressLabelRes
import com.branchbase.ui.translate.AppTranslateRailStrings
import com.branchbase.ui.translate.TranslateRailHost
import com.branchbase.uikit.rail.RailDock
import com.branchbase.uikit.rail.RailEvent
import com.branchbase.uikit.rail.RailLogEvent
import com.branchbase.uikit.rail.RailSide
import com.branchbase.uikit.rail.RailStage
import com.branchbase.uikit.rail.SideRail
import com.branchbase.uikit.rail.railAfterDeclarationChange
import com.branchbase.uikit.rail.railBack
import com.branchbase.uikit.rail.railDepth

/**
 * 侧边工作栏的**根层宿主**（481；`docs/specs/side-rail-design.md` §6.2.1 ⑦）。
 *
 * ## 它负责什么
 *
 * - `stage` / `dock` 两个 state（`dock.side` 落 [com.branchbase.core.AppPrefs]，与设置项同源；
 *   `dock.yFraction` 只记会话）；
 * - **只挂一个** `PageBackHandler(enabled = railDepth(stage) > 0)`（`Collapsed` 时不拦，
 *   不因为挂在根层就永远抢返回键）；
 * - `pageToken` 变化 → 整体收起（§4.13）；声明变化 → 选中组件不再声明的那一枚收起（§3.5）；
 * - `bottomReserved` 读根层那份 `LocalFloatingBarReservedHeight`（见 [FloatingBarReservedRuntime]）；
 * - `onLog` → `Logger.ui(…, SIDE_RAIL_LOG_TAG)`（容器不 import `:app` 的 Logger）；
 * - 组件页打开时给正文子树加 `hiddenLayerIsolation`（§4.11「焦点不逃到正文」；遮罩挡住触摸，
 *   就要同样挡住读屏焦点）。
 *
 * ## 它不负责什么
 *
 * 容器本身（握柄 / 三段 / 组件页 / 遮罩 / 状态机 / 注册表）在 `:ui-kit`；每个宿主只提供一个
 * `RailContribution`（`null` = 这个宿主此刻不在场）。481 只有翻译宿主；482 起 Git 宿主追加一行。
 */
@Composable
fun SideRailHost(
    translateHost: TranslateRailHost,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val windowHeight = LocalConfiguration.current.screenHeightDp.dp

    // 文案解析器必须**先** provide：段内容（TranslateRailContribution）在下面才读
    // `LocalTranslateRailStrings.current`，Provider 放在调用点之后只覆盖它自己的子树 → 一开翻译就崩。
    CompositionLocalProvider(LocalTranslateRailStrings provides AppTranslateRailStrings) {
        var stage by remember { mutableStateOf<RailStage>(RailStage.Collapsed) }
        // 停靠边：进程级 state（设置页写它、这里读它）+ 落盘，与「设置 → 侧边工作栏 → 停靠边」同一份；
        // 纵向位置只记会话。读 state 而不是首次组合读一次 prefs —— 否则设置页改了同一进程内不生效。
        remember { SideRailDockRuntime.init(context) }
        val side = SideRailDockRuntime.side
        var yFraction by remember {
            mutableFloatStateOf(with(density) { RailHandleTopOffset.toPx() / windowHeight.toPx() })
        }
        val dock = RailDock(side = side, yFraction = yFraction)

        // 翻译服务的显示名：地址行的文案在 :app 的 res 里（模块不碰 R），所以在这里算好传下去。
        val settings = TranslateSettings.read(context)
        val serviceLabel = if (settings.providerKind == TranslateProvider.EXTERNAL) {
            stringResource(
                settings.protocolKind.addressOf(settings.baseUrl)?.addressLabelRes
                    ?: R.string.translate_address_custom,
            )
        } else {
            stringResource(R.string.translate_provider_mymemory_label)
        }

        val contribution = TranslateRailContribution(
            pageKey = translateHost.pageKey,
            pageBound = translateHost.pageBound,
            pageActive = translateHost.pageActive,
            snapshot = translateHost.snapshot,
            serviceLabel = serviceLabel,
            onCommand = { command, arg -> translateHost.command(command, arg) },
        )

        // 页面切换（离开宿主页 / 换了一页）→ 侧栏整体收起；回来是收起态（§2.1 / §4.13）。
        val pageToken = contribution?.pageToken ?: ""
        LaunchedEffect(pageToken) { stage = RailStage.Collapsed }

        // 声明变化 → 选中组件不再声明的那一枚收起（条件件消失时组件页必须跟着收起，§3.5）。
        val declaredIds = contribution?.components?.map { it.id }?.toSet() ?: emptySet()
        LaunchedEffect(declaredIds) { stage = railAfterDeclarationChange(stage, declaredIds) }

        // 根层只挂这一个返回处理器：Collapsed 时不拦，交给页面自己的链路。
        PageBackHandler(enabled = railDepth(stage) > 0) { stage = railBack(stage) }

        Box(modifier) {
            // 组件页是 modal：遮罩挡住触摸，就该同样挡住读屏焦点（§4.11）。
            Box(Modifier.fillMaxSize().hiddenLayerIsolation(isCurrent = railDepth(stage) < 2)) {
                content()
            }
            if (contribution != null) {
                SideRail(
                    stage = stage,
                    onStageChange = { stage = it },
                    dock = dock,
                    onDockChange = { next ->
                        if (next.side != side) setSideRailDockSide(context, next.side)
                        yFraction = next.yFraction
                    },
                    contributions = listOf(contribution),
                    bottomReserved = LocalFloatingBarReservedHeight.current,
                    collapseLabel = stringResource(R.string.action_collapse),
                    expandLabel = stringResource(R.string.rail_expand),
                    moreLabel = stringResource(R.string.action_more),
                    onLog = { event -> Logger.ui(railLogMessage(event), SIDE_RAIL_LOG_TAG) },
                )
            }
        }
    }
}

/** 侧栏日志锚点（稳定中文短词；`LogAnchorsTest` 双向钉住：表里有、源码里也真的用过）。 */
const val SIDE_RAIL_LOG_TAG = "侧边栏"

/** 握柄的默认纵向位置：页面顶栏之下 104 dp（§4.4；容器只管钳制与绘制）。 */
private val RailHandleTopOffset = 104.dp

/** 一条侧栏日志的正文：发生了什么 + 关键参数（不记凭据；不在重组里打）。 */
private fun railLogMessage(event: RailLogEvent): String {
    val what = when (event.event) {
        RailEvent.Expand -> "展开"
        RailEvent.Collapse -> "收起"
        RailEvent.SheetOpen -> "组件页开"
        RailEvent.SheetClose -> "组件页关"
        RailEvent.SheetSwitch -> "组件页换"
        RailEvent.SubOpen -> "子页开"
        RailEvent.SubClose -> "子页关"
        RailEvent.Back -> "返回退档"
        RailEvent.DockSideChange -> "握柄换边"
        RailEvent.Recompute -> "组件段重算"
        RailEvent.Unavailable -> "不可用项被按下"
    }
    return "$what 组件=${event.componentId ?: "-"} 宿主=${event.hostId ?: "-"} depth=${event.depth}"
}
