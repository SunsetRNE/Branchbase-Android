package com.branchbase.uikit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.bubbleEnter
import com.branchbase.uikit.theme.bubbleExit
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** 长按后气泡驻留多久自动收起（与 Material 非持久 tooltip 同一个量级）。 */
internal const val HintDwellMs = 1500L

/** 气泡与锚点之间的缝：锚点是命中区（比图标牌大一圈），所以视觉上离牌约 8dp。 */
internal val HintGap = 2.dp

/** 气泡里的字：11sp Medium（与图标牌的 13dp 图标同一档视觉重量）。 */
internal val HintFontSize = 11.sp
internal val HintPaddingHorizontal = 8.dp
internal val HintPaddingVertical = 4.dp
internal val HintCorner = 6.dp

/** 气泡夹进窗口时与窗口边缘至少留这么宽（左右两侧各一份）。 */
internal val BubbleEdgeMargin = 8.dp

/** 调用方对落位的偏好；[Auto] = 上方放得下就放上方，放不下翻到下方。 */
enum class BubblePreference { Auto, Above, Below }

/** 气泡实际落在锚点的哪一侧（[bubbleSide] 的结果）。 */
enum class BubbleSide { Above, Below }

/**
 * 纵向落位（纯函数，便于单测）：**上方放得下就放上方，放不下翻到下方**。
 *
 * 「放得下」按**安全区**算（窗口减去系统栏），不是按整窗算 —— 窗口本身是铺满屏幕的，
 * 气泡画在根层时确实能画进状态栏那条带子，但那里是系统状态栏的地盘，不是提示该在的位置。
 * 消息页顶栏的锚点离安全区顶只有 8dp，按整窗算会误判成「上方放得下」（真机 504：气泡压在状态栏上）。
 *
 * @param anchorTop 锚点上沿（px，气泡层坐标）。
 * @param anchorBottom 锚点下沿。
 * @param bubbleHeight 气泡高。
 * @param gap 气泡与锚点之间的缝。
 * @param containerHeight 气泡层高（= 安全区高）。
 */
internal fun bubbleSide(
    anchorTop: Int,
    anchorBottom: Int,
    bubbleHeight: Int,
    gap: Int,
    containerHeight: Int,
    preference: BubblePreference,
): BubbleSide {
    val roomAbove = anchorTop - gap - bubbleHeight
    val roomBelow = containerHeight - (anchorBottom + gap + bubbleHeight)
    return when (preference) {
        BubblePreference.Above -> BubbleSide.Above
        BubblePreference.Below -> BubbleSide.Below
        BubblePreference.Auto -> when {
            roomAbove >= 0 -> BubbleSide.Above
            roomBelow >= 0 -> BubbleSide.Below
            // 两边都放不下：取剩余空间大的一侧（`bubbleY` 还会把它夹回窗口内）
            else -> if (roomAbove >= roomBelow) BubbleSide.Above else BubbleSide.Below
        }
    }
}

/** 横向落位（纯函数）：以锚点居中，再夹进窗口（左右各留 [margin]）。 */
internal fun bubbleX(
    anchorCenterX: Int,
    bubbleWidth: Int,
    containerWidth: Int,
    margin: Int,
): Int {
    val maxX = (containerWidth - margin - bubbleWidth).coerceAtLeast(margin)
    return (anchorCenterX - bubbleWidth / 2).coerceIn(margin, maxX)
}

/** 纵向坐标（纯函数）：按 [side] 摆在锚点上方 / 下方，再夹回窗口内（永远不越出宿主层）。 */
internal fun bubbleY(
    side: BubbleSide,
    anchorTop: Int,
    anchorBottom: Int,
    bubbleHeight: Int,
    gap: Int,
    containerHeight: Int,
): Int {
    val raw = if (side == BubbleSide.Above) anchorTop - gap - bubbleHeight else anchorBottom + gap
    return raw.coerceIn(0, (containerHeight - bubbleHeight).coerceAtLeast(0))
}

/**
 * 一次气泡请求：锚点只上报「我在窗口里的包围盒 + 我在哪个窗口」，**画在哪、画多大由宿主定**。
 *
 * @param id 锚点实例 id（[BubbleHostState.dismiss] 用）。
 * @param token 每次显示由宿主递增（重入 / 驻留计时用，调用方别自己填）。
 * @param anchor 锚点在**窗口**里的包围盒（px）。
 * @param windowInfo 锚点所在窗口；宿主据此拒绝跨窗口的请求。
 */
class BubbleRequest internal constructor(
    val id: Long,
    val token: Long = 0L,
    val hint: String,
    val anchor: Rect,
    val preference: BubblePreference,
    val windowInfo: WindowInfo,
)

/** 根层气泡宿主的状态：同一时刻只有一枚气泡（长按是单指、单锚点的动作）。 */
@Stable
class BubbleHostState internal constructor() {

    /** 正在显示（或正在退场）的气泡；`null` = 没有。 */
    var current by mutableStateOf<BubbleRequest?>(null)
        private set

    private var tokens = 0L

    /** 显示一枚气泡（同一锚点重复长按会换 [BubbleRequest.token]，驻留重新计时）。 */
    fun show(request: BubbleRequest) {
        current = BubbleRequest(
            id = request.id,
            token = ++tokens,
            hint = request.hint,
            anchor = request.anchor,
            preference = request.preference,
            windowInfo = request.windowInfo,
        )
    }

    /** 收起气泡；[id] 不是当前那枚时什么都不做（迟到的收起不会误伤后一次长按）。 */
    fun dismiss(id: Long) {
        if (current?.id == id) current = null
    }
}

/**
 * 根层气泡宿主（[HintTooltip] 的另一半）。
 *
 * **无默认值**：没 provide 就是 `null`，[HintTooltip] 拿到 `null` 当场报错 ——
 * 漏 provide 立刻暴露，而不是「这个页面的长按提示悄悄没了」。
 */
val LocalBubbleHost = staticCompositionLocalOf<BubbleHostState?> { null }

/**
 * 根层气泡宿主：**把内容包在里面，气泡层画在内容之上**。
 *
 * ## 为什么气泡不能画在锚点自己的组合里（493 的两版真机截图 + 这次的截图）
 *
 * 1. **绘制顺序**：消息页是 `Column { 顶栏 ; 列表 }`，列表在顶栏之后组合、之后绘制，
 *    行卡又是不透明的 —— 气泡一旦翻到锚点**下方**就被列表整块盖住；`zIndex` 只在同一父容器内有效。
 * 2. **内容区上沿**：气泡翻到上方会越过页面内容的上沿（状态栏内缩那条线），被内容区裁掉，
 *    只剩底部一条、看不到字（真机截图）。
 * 3. **锚点约束**：`Modifier.size` 默认 `enforceIncoming = true`，气泡盒子会被锚点那 34dp 夹住 ——
 *    量出来 148px 的气泡渲染成 129px，还因为 offset 用的是未夹住的宽度而整体左移 9px。
 *
 * 所以宿主在**根层**（内容之后）统一画：落位用 [bubbleSide] / [bubbleX] / [bubbleY] 三个纯函数，
 * 尺寸自己量（[rememberTextMeasurer]），气泡盒子不再继承锚点的约束。
 *
 * ## 气泡层只占安全区
 *
 * 根层能画进状态栏那条带子（窗口是铺满屏幕的），但那里是系统状态栏的地盘 ——
 * 504 真机：按整窗算落位时，顶栏三枚图标的气泡全部压在状态栏上。
 * 所以气泡层的容器取 `WindowInsets.systemBars` 之内：**上方放不下（顶栏只有 8dp）就翻到下方**。
 *
 * ## 仍然不开 `Popup`
 *
 * 493 记着两次真机失败（锚点取调用节点 / 垂直偏低约 24dp / 首帧 `popupContentSize` 只有内边距高）。
 * 本组合自绘没有跨窗口坐标系的问题，这里只多了一层「根层宿主」来躲开绘制顺序与内容区上沿。
 *
 * ## 两条 fail-fast（不静默降级）
 *
 * - 锚点不在宿主所在窗口（Dialog / Popup / 另一个 Activity）：气泡不能跨窗口画 → 当场报错。
 * - 提示比安全区还宽（减去两侧边距）：本组件只给**短提示**用，长文案换别的提示组件 → 当场报错。
 *
 * @param modifier 宿主层（要覆盖整窗，默认 `fillMaxSize`）。
 */
@Composable
fun BubbleHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = remember { BubbleHostState() }
    val hostWindow = LocalWindowInfo.current
    var layerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBubbleHost provides state) { content() }
        // 气泡层只占**安全区**（去掉系统栏）：根层虽然画得到状态栏那条带子，但提示不该压在那里。
        // 窗口没有铺到系统栏下面时这几个 inset 是 0，这一层等于整窗 —— 两种情况都对。
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
            Box(Modifier.fillMaxSize().onGloballyPositioned { layerCoords = it }) {
                BubbleLayer(state = state, hostWindow = hostWindow, hostCoords = layerCoords)
            }
        }
    }
}

/** 气泡层：落位、尺寸、进出动画都在这里（画在内容之后 = 最上层）。 */
@Composable
private fun BubbleLayer(
    state: BubbleHostState,
    hostWindow: WindowInfo,
    hostCoords: LayoutCoordinates?,
) {
    val request = state.current
    val transition = remember { MutableTransitionState(false) }
    // 退场那一小段里 request 已经是 null —— 记住最后一次请求，动画播完再摘。
    var shown by remember { mutableStateOf<BubbleRequest?>(null) }

    LaunchedEffect(request?.token) {
        if (request == null) {
            transition.targetState = false
            return@LaunchedEffect
        }
        shown = request
        transition.targetState = true
        delay(HintDwellMs)
        state.dismiss(request.id)
    }

    val bubble = shown ?: return
    if (!transition.currentState && !transition.targetState) return
    val coords = hostCoords ?: return

    require(bubble.windowInfo === hostWindow) {
        "HintTooltip 的锚点不在 BubbleHost 所在的窗口（Dialog / Popup / 另一个 Activity 各自是独立窗口）：" +
            "气泡不能跨窗口画。请给那个窗口自己的宿主，或换一种提示组件。"
    }

    val density = LocalDensity.current
    // 气泡尺寸自己量：盒子与偏移用同一个值，气泡不会因为「量的时候还没排完版」而错位。
    val hintStyle = LocalTextStyle.current.merge(
        TextStyle(fontSize = HintFontSize, fontWeight = FontWeight.Medium),
    )
    val measurer = rememberTextMeasurer()
    val bubbleSize = remember(bubble.hint, hintStyle, density, measurer) {
        val text = measurer.measure(
            text = AnnotatedString(bubble.hint),
            style = hintStyle,
            softWrap = false,
            maxLines = 1,
        )
        IntSize(
            text.size.width + with(density) { (HintPaddingHorizontal * 2).roundToPx() },
            text.size.height + with(density) { (HintPaddingVertical * 2).roundToPx() },
        )
    }

    val container = coords.size
    val gapPx = with(density) { HintGap.roundToPx() }
    val marginPx = with(density) { BubbleEdgeMargin.roundToPx() }
    require(bubbleSize.width <= container.width - marginPx * 2) {
        "提示过长（${bubbleSize.width}px > 可用 ${container.width - marginPx * 2}px）：" +
            "HintTooltip 只给短提示用，长文案请换别的提示组件。"
    }

    // 锚点窗口坐标 → 宿主层坐标（布局阶段读，跟随宿主自己的位置）
    val anchorTopLeft = coords.windowToLocal(Offset(bubble.anchor.left, bubble.anchor.top))
    val anchorTop = anchorTopLeft.y.roundToInt()
    val anchorBottom = (anchorTopLeft.y + bubble.anchor.height).roundToInt()
    val anchorCenterX = (anchorTopLeft.x + bubble.anchor.width / 2f).roundToInt()
    val side = bubbleSide(
        anchorTop = anchorTop,
        anchorBottom = anchorBottom,
        bubbleHeight = bubbleSize.height,
        gap = gapPx,
        containerHeight = container.height,
        preference = bubble.preference,
    )
    val origin = if (side == BubbleSide.Above) TransformOrigin(0.5f, 1f) else TransformOrigin(0.5f, 0f)

    AnimatedVisibility(
        visibleState = transition,
        enter = bubbleEnter(origin),
        exit = bubbleExit(origin),
        modifier = Modifier.offset {
            IntOffset(
                bubbleX(anchorCenterX, bubbleSize.width, container.width, marginPx),
                bubbleY(side, anchorTop, anchorBottom, bubbleSize.height, gapPx, container.height),
            )
        },
    ) {
        Box(
            Modifier
                // 宿主层的约束是整窗，气泡盒子不再被锚点的 34dp 夹住
                .size(
                    with(density) { bubbleSize.width.toDp() },
                    with(density) { bubbleSize.height.toDp() },
                )
                .background(Primer.Gray900, RoundedCornerShape(HintCorner)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                bubble.hint,
                style = hintStyle,
                color = Primer.OnEmphasis,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
