package com.branchbase.uikit.rail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.cardShadow

/**
 * 组件页 + 子页 + 遮罩。
 *
 * ## 为什么不是 `Dialog` / `Popup`
 *
 * 组件页必须留在 Activity 的组合树里：根部的 IME 宿主统一做键盘让位，覆盖层自动跟着抬到键盘上沿；
 * 独立窗口拿不到那条 padding（自绘对话框只能各自再补一次）。
 *
 * ## 为什么遮罩在根层自绘
 *
 * 组件页是 modal：遮罩要**盖住悬浮底栏**（否则点底栏切 Tab 之后组件页状态还留在那儿）。
 * 遮罩的 z 序在根层一次解决这件事；正文与底栏的**语义 / 焦点**隔离由宿主在正文子树上加
 * （容器够不到正文那一层）。
 *
 * ## 遮罩色为什么是黑色加透明度
 *
 * 遮罩要压暗的是**正文与底栏**（可能是 WebView 渲染的任意内容），没有任何一个主题角色能表达
 * 「把下面那一层整体压暗」；所以用纯黑加一个具名透明度，不写十六进制色值。
 *
 * ## 组件页里不画标题
 *
 * 标题只进语义（`paneTitle`）：组件页本身就是那一组，再画一行标题等于把同一件事说两遍。
 * 关闭出口有三条（点遮罩 / 返回键 / 再点一次那枚组件按钮），不需要再放一枚关闭按钮。
 *
 * ## 内容区不替宿主滚动
 *
 * 容器只给一个**固定高度**的内容区（[RailSheetScope.availableHeight]），滚动由宿主内容自己决定 ——
 * 宿主若用列表，容器再套一层滚动会与它抢手势。
 */
@Composable
internal fun BoxScope.RailSheetHost(
    stage: RailStage,
    components: List<RailComponent>,
    side: RailSide,
    containerWidth: Dp,
    containerHeight: Dp,
    topInset: Dp,
    bottomInset: Dp,
    reveal: RailRevealState,
    interactive: Boolean,
    onClose: () -> Unit,
    onOpenSub: (String) -> Unit,
    onCloseSub: () -> Unit,
    onDeclaredMissing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val componentId = selectedComponentOf(stage)
    val component = componentId?.let { id -> components.firstOrNull { it.id == id } }
    if (component == null) {
        // 防御性归一：选中的组件不在声明里（宿主还没来得及收状态）→ 让宿主收起组件页。
        // **退场期不回头改状态**：`interactive = false` 时只让面板消失，状态与日志都不再写。
        if (interactive) LaunchedEffect(componentId) { onDeclaredMissing() }
        return
    }
    val subId = (stage as? RailStage.SubSheet)?.subId
    val sub = subId?.let { id -> component.subs.firstOrNull { it.id == id } }
    if (subId != null && sub == null) {
        if (interactive) LaunchedEffect(subId) { onDeclaredMissing() }
        return
    }

    val density = LocalDensity.current
    val sheetWidth = maxOf(
        RailSheetMinWidth,
        minOf(RailSheetMaxWidth, containerWidth * RailSheetWidthFraction),
    )
    val travelPx = with(density) { sheetWidth.toPx() } * (if (side == RailSide.Right) 1f else -1f)
    val panelHeight = (containerHeight - topInset - bottomInset).coerceAtLeast(0.dp)
    val availableHeight = (panelHeight - RailSheetPadding * 2).coerceAtLeast(0.dp)
    // 只按高度记住：宿主每次重组都会新建 `RailComponent`（内容槽是新 lambda，data class 按引用比），
    // 拿它当键等于永不命中；handler 本来就在应用阶段刷新。
    val scope = remember(availableHeight) { RailSheetScopeImpl(availableHeight) }
    SideEffect {
        scope.openSubHandler = onOpenSub
        scope.closeSubHandler = onCloseSub
        scope.closeHandler = onClose
    }

    // 遮罩：盖住正文与悬浮底栏；点它只关组件页（侧栏本体留在展开态）
    //
    // 580：**不要水波纹**（`indication = null`）—— 遮罩铺满整屏，默认的 indication 会在半透明层上
    // 炸开一圈全屏涟漪（与 `RailOverlayCard` 的模态接点层同一条）。
    Box(
        Modifier
            .fillMaxSize()
            .railFadeLayer(reveal)
            .then(modifier)
            .background(Color.Black.copy(alpha = RailScrimAlpha))
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose,
                    )
                } else {
                    Modifier
                },
            ),
    )

    // 面板：贴着侧栏本体的那一侧（不盖住本体 —— 「再点一次收起」点得到）
    Box(
        Modifier
            .align(if (side == RailSide.Right) Alignment.TopEnd else Alignment.TopStart)
            .then(
                if (side == RailSide.Right) Modifier.padding(end = RailWidth)
                else Modifier.padding(start = RailWidth),
            )
            .width(sheetWidth)
            .fillMaxHeight()
            .padding(top = topInset, bottom = bottomInset)
            .railRevealLayer(reveal, travelPx)
            .then(modifier)
            .cardShadow(CardShadowLevel.Sheet, RailSheetShape)
            .background(Primer.BackgroundPrimary, RailSheetShape)
            .border(RailSheetBorderWidth, Primer.Border, RailSheetShape),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(RailSheetPadding)
                .railPaneTitle(sub?.title ?: component.label),
        ) {
            // 内容槽是 `RailSheetScope.() -> Unit`：显式把 scope 作为扩展接收者传进去
            // （`with(scope) { sub.content() }` 编译不过 —— 显式接收者的成员属性不会取 `with` 的隐式接收者）。
            if (sub != null) {
                sub.content.invoke(scope)
            } else {
                component.content.invoke(scope)
            }
        }
    }
}

/** [RailSheetScope] 的实现：回调在应用阶段同步，内容槽拿到的永远是最新闭包。 */
private class RailSheetScopeImpl(override val availableHeight: Dp) : RailSheetScope {

    var openSubHandler: (String) -> Unit = {}
    var closeSubHandler: () -> Unit = {}
    var closeHandler: () -> Unit = {}

    override fun openSub(subId: String) = openSubHandler.invoke(subId)

    override fun closeSub() = closeSubHandler.invoke()

    override fun close() = closeHandler.invoke()
}
