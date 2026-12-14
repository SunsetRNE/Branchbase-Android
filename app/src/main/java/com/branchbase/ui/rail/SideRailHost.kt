package com.branchbase.ui.rail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.branchbase.R
import com.branchbase.translate.TranslateRuntime
import com.branchbase.translate.TranslateSettings
import com.branchbase.translate.TranslateTextKey
import com.branchbase.translate.rail.LocalTranslateRailStrings
import com.branchbase.translate.rail.TranslateRailContribution
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.navigation.InterceptingBackHandler
import com.branchbase.ui.navigation.hiddenLayerIsolation
import com.branchbase.ui.profile.addressLabelRes
import com.branchbase.ui.repository.GitRailContribution
import com.branchbase.ui.repository.GitRailOverlays
import com.branchbase.ui.repository.LocalGitRailHost
import com.branchbase.ui.repository.rememberGitRailHost
import com.branchbase.ui.translate.AppTranslateRailStrings
import com.branchbase.ui.translate.res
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
 *   484 起只有停靠边，握柄固定在可用区的垂直中线）；
 * - **只挂一个** `InterceptingBackHandler(enabled = railDepth(stage) > 0)`（`Collapsed` 时不拦，
 *   不因为挂在根层就永远抢返回键；**启用那一刻才注册**，否则页面后注册的处理器优先级更高 ——
 *   485 真机复验修，详见那个 composable 的 KDoc）；
 * - `pageToken` 变化 → 整体收起（§4.13）；声明变化 → 选中组件不再声明的那一枚收起（§3.5）；
 * - `bottomReserved` 读根层那份 `LocalFloatingBarReservedHeight`（见 [FloatingBarReservedRuntime]）；
 * - `onLog` → `Logger.ui(…, SIDE_RAIL_LOG_TAG)`（容器不 import `:app` 的 Logger）；
 * - 组件页打开时给正文子树加 `hiddenLayerIsolation`（§4.11「焦点不逃到正文」；遮罩挡住触摸，
 *   就要同样挡住读屏焦点）。
 *
 * ## 它不负责什么
 *
 * 容器本身（握柄 / 三段 / 组件页 / 遮罩 / 状态机 / 注册表）在 `:ui-kit`；每个宿主只提供一个
 * `RailContribution`（`null` = 这个宿主此刻不在场）。481 是翻译宿主；482 起 Git 宿主并入同一条侧栏（注册表合并，§7.6）。
 */
@Composable
fun SideRailHost(
    translateHost: TranslateRailHost,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current

    // 文案解析器必须**先** provide：段内容（TranslateRailContribution）在下面才读
    // `LocalTranslateRailStrings.current`，Provider 放在调用点之后只覆盖它自己的子树 → 一开翻译就崩。
    CompositionLocalProvider(LocalTranslateRailStrings provides AppTranslateRailStrings) {
        var stage by remember { mutableStateOf<RailStage>(RailStage.Collapsed) }
        // 弹窗浮层的开合（容器不接返回键：返回键先收弹窗、再退侧轨，所以这一份必须住在宿主）。
        // 同一时刻只开一个：状态牌浮层 / 二级展开 / 「更多」共用这一份（`RailOverlayId`）。
        var openPopup by remember { mutableStateOf<String?>(null) }
        // 停靠边：进程级 state（设置页写它、这里读它）+ 落盘，与「设置 → 侧边工作栏 → 停靠边」同一份。
        // 读 state 而不是首次组合读一次 prefs —— 否则设置页改了同一进程内不生效。
        // 484：纵向位置没了（握柄固定在可用区的垂直中线），所以不再有 yFraction。
        remember { SideRailDockRuntime.init(context) }
        val side = SideRailDockRuntime.side
        val dock = RailDock(side = side)

        // 翻译服务的显示名（B2 起由注册表给，不再 `if (EXTERNAL) … else MyMemory` ——
        // 那种写法漏枚举不报错、会静默显示成 MyMemory）：要 Key 的网络后端仍显示成「地址行」
        // （与设置页的凭据块同口径，标准版行为逐字不变），其余显示后端自己的名称。
        val settings = TranslateSettings.read(context)
        val backend = TranslateRuntime.backendFor(settings.provider)
        val serviceLabel = if (backend?.requiresKey == true) {
            stringResource(
                settings.protocolKind.addressOf(settings.baseUrl)?.addressLabelRes
                    ?: R.string.translate_address_custom,
            )
        } else {
            stringResource((backend?.label ?: TranslateTextKey.PROVIDER_MYMEMORY_LABEL).res)
        }

        val translateContribution = TranslateRailContribution(
            pageKey = translateHost.pageKey,
            pageBound = translateHost.pageBound,
            pageActive = translateHost.pageActive,
            snapshot = translateHost.snapshot,
            serviceLabel = serviceLabel,
            onCommand = { command, arg -> translateHost.command(command, arg) },
        )

        // Git 宿主（482）：页面经 `LocalGitRailHost` 把上下文报上来；这一枚**必须无条件调用** ——
        // 它是根层的会话（提示、弹窗、深链接都记在它里面），页面报不报上下文都不影响它存在。
        val gitRailHost = rememberGitRailHost()
        val gitContribution = GitRailContribution(gitRailHost)

        // 一条侧栏、两个宿主共存：按注册顺序（翻译在前、Git 在后）合并，容器自己跨宿主去重（§7.6）。
        val contributions = listOfNotNull(translateContribution, gitContribution)

        // 页面切换（离开宿主页 / 换了一页）→ 侧栏整体收起；回来是收起态（§2.1 / §4.13）。
        // 深链接（设置 → 本地仓库的「进入」）例外：这一页第一次报上来时**要开「工作区」组件页** ——
        // 但不能当帧就开：首帧 `localGit` 还没加载（`exists = false` → `git.workspace` 置灰），
        // 当帧开的是一个打不开的组件页。所以先挂起，等那枚组件**真的可用**再开（见下面那个 effect）。
        // 484：`git.workspace` 改成恒声明（置灰不消失），所以判据从「声明出来」换成「可用」。
        var pendingDeepLink by remember { mutableStateOf<String?>(null) }
        val pageToken = contributions.joinToString("|") { it.pageToken }
        LaunchedEffect(pageToken) {
            pendingDeepLink = gitRailHost.consumeDeepLink()?.componentId
            stage = RailStage.Collapsed
            openPopup = null
        }
        // 兜底：同一页上重复深链接（页面身份没变，只有深链接序号变了）。
        LaunchedEffect(gitRailHost.deepLink?.seq) {
            gitRailHost.consumeDeepLink()?.let { pendingDeepLink = it.componentId }
        }

        // 声明变化 → 选中组件不再声明的那一枚收起（条件件消失时组件页必须跟着收起，§3.5）。
        val declaredIds = contributions.flatMap { it.components }.map { it.id }.toSet()
        val availableIds = contributions.flatMap { it.components }.filter { it.available }.map { it.id }.toSet()
        LaunchedEffect(pendingDeepLink, availableIds) {
            val want = pendingDeepLink ?: return@LaunchedEffect
            if (want in availableIds) {
                stage = RailStage.Sheet(want)
                pendingDeepLink = null
            }
        }
        LaunchedEffect(declaredIds) {
            // 深链接在途的那一帧不参与收敛（否则会把刚要开的组件页收掉）。
            if (pendingDeepLink == null) stage = railAfterDeclarationChange(stage, declaredIds)
        }

        // 页面（仓库页 / 文件页）经它把 Git 上下文报给宿主；拿不到时页面不报 = 侧栏不在场。
        CompositionLocalProvider(LocalGitRailHost provides gitRailHost) {
        Box(modifier) {
            // 组件页是 modal：遮罩挡住触摸，就该同样挡住读屏焦点（§4.11）。
            // 560：Git 的模态弹窗（推送确认）开着时同样隔离 —— 弹窗是根层自绘的一层，不是独立窗口。
            Box(
                Modifier
                    .fillMaxSize()
                    .hiddenLayerIsolation(isCurrent = railDepth(stage) < 2 && !gitRailHost.modalOpen),
            ) {
                content()
            }
            if (contributions.isNotEmpty()) {
                SideRail(
                    stage = stage,
                    onStageChange = { stage = it },
                    dock = dock,
                    onDockChange = { next ->
                        if (next.side != side) setSideRailDockSide(context, next.side)
                    },
                    contributions = contributions,
                    bottomReserved = LocalFloatingBarReservedHeight.current,
                    // 握柄逐档给读屏名：收起态是「展开」，其余三档各自一句（点按 = 退一步）
                    handleLabel = { current ->
                        when (railDepth(current)) {
                            0 -> stringResource(R.string.rail_expand)
                            1 -> stringResource(R.string.rail_handle_collapse)
                            2 -> stringResource(R.string.rail_handle_close_sheet)
                            else -> stringResource(R.string.rail_handle_back_to_sheet)
                        }
                    },
                    moreLabel = stringResource(R.string.action_more),
                    openPopup = openPopup,
                    onOpenPopupChange = { openPopup = it },
                    // Git 的模态弹窗开着：侧轨本体 / 握柄 / 组件页一起让出读屏与焦点（指针由弹窗的接点层挡住）。
                    modalOpen = gitRailHost.modalOpen,
                    onLog = { event -> Logger.ui(railLogMessage(event), SIDE_RAIL_LOG_TAG) },
                    // Git 的根层覆盖物（提示条 + 推送链路的确认 / 改名弹窗 + 「组织禁用复刻」弹层）。
                    // 559：经容器的 `hostOverlay` 槽画 —— 槽在容器根 Box 的**最后**组合，所以画在**正文之上**
                    // （此前在正文那一层之前组合，提示条自 482 起一直被正文的不透明底色盖住，用户看不到）；
                    // 几何由容器量好，提示条贴侧轨内侧、走同一条让位线。
                    hostOverlay = { geometry -> GitRailOverlays(gitRailHost, geometry) },
                )
            }
        }
        // 根层只挂这一个返回处理器：Collapsed 时不拦，交给页面自己的链路。
        //
        // 顺序：**Git 模态弹窗 → 容器弹窗 → 按深度退侧轨**。两者都是根层自绘的一层（不是独立窗口），
        // 返回键到不了它们，只能在这里先判。模态弹窗在途时 `onModalBack()` 只吞不关。
        // `enabled` 把「有弹窗开着」算进去：弹窗打开那一刻才注册，排在页面处理器之后（优先级最高）。
        //
        // **必须用 `InterceptingBackHandler`（启用那一刻才注册），不能用 `PageBackHandler`**
        // （485 真机复验修）：`OnBackPressedDispatcher` 的优先级是注册顺序，而这一层在应用启动
        // 那一帧就组合完了 —— 用 `PageBackHandler` 的话它的回调永远排在最底下，页面之后注册的
        // 处理器优先级更高，侧轨展开着按返回键直接回上一页（484 真机复验复现；484 试过「挪到
        // `content()` 之后组合」，但那一刻 `content()` 里只有首页，救不了）。`reRegisterKey = stage`
        // 让组件页 / 子页打开时重新注册一次，保持排在最后。详见 `InterceptingBackHandler` 的 KDoc。
        InterceptingBackHandler(
            enabled = railDepth(stage) > 0 || openPopup != null || gitRailHost.modalOpen,
            reRegisterKey = stage,
        ) {
            if (gitRailHost.onModalBack()) return@InterceptingBackHandler
            if (openPopup != null) openPopup = null else stage = railBack(stage)
        }
        }
    }
}

/** 侧栏日志锚点（稳定中文短词；`LogAnchorsTest` 双向钉住：表里有、源码里也真的用过）。 */
const val SIDE_RAIL_LOG_TAG = "侧边栏"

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
