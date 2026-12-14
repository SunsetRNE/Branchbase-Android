package com.branchbase.uikit

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import java.util.concurrent.atomic.AtomicLong

/** 锚点实例 id（进程内唯一，宿主用它把「迟到的收起」和「后一次长按」分开）。 */
private val bubbleAnchorIds = AtomicLong(0L)

/**
 * 「长按出提示气泡」的锚点状态：[HintTooltip] 与 [FloatingCardButton] 的 `hint` 共用这一份。
 *
 * 拆出来是因为两种按钮的**手势归属**不同：[HintTooltip] 自己就是手势的 owner（点击 = 动作），
 * 而浮层小卡已经有自己的点击 / 长按手势，它只缺「长按时把气泡交给根层宿主」这一件事 ——
 * 再手抄一遍 id / 锚点定位 / 收起，就是第二份实现（迟早和这里分家）。
 *
 * 只做三件事：定位（[attach]）、长按上报（[onLongPress]）、收起（[dismiss]）。
 * 气泡画在哪、画多大仍由 [BubbleHost] 定（理由见它的 KDoc）。
 */
@Stable
internal class HintAnchor(
    private val id: Long,
    private val hint: String,
    private val preference: BubblePreference,
    private val host: BubbleHostState,
    private val windowInfo: WindowInfo,
    private val haptics: HapticFeedback,
) {

    private var coords by mutableStateOf<LayoutCoordinates?>(null)

    /** 锚点定位：接在 `Modifier.onGloballyPositioned` 上。 */
    fun attach(coordinates: LayoutCoordinates) {
        coords = coordinates
    }

    /** 长按：触觉确认 + 气泡出现。 */
    fun onLongPress() {
        val c = coords ?: return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        host.show(
            BubbleRequest(
                id = id,
                hint = hint,
                anchor = c.boundsInWindow(),
                preference = preference,
                windowInfo = windowInfo,
            ),
        )
    }

    /** 收起自己这一枚：点击时顺手收、离开组合时收（迟到的收起不会误伤后一次长按）。 */
    fun dismiss() {
        host.dismiss(id)
    }
}

/**
 * 记住一枚 [HintAnchor]；锚点离开组合时收起气泡，不留一枚没人管的气泡。
 *
 * **没 provide [BubbleHost] 就当场报错**（不静默不画）：漏接立刻暴露。
 */
@Composable
internal fun rememberHintAnchor(
    hint: String,
    preference: BubblePreference = BubblePreference.Auto,
): HintAnchor {
    val host = LocalBubbleHost.current ?: error(
        "HintTooltip 需要根层 BubbleHost：MainActivity 那层要包 BubbleHost { … }。" +
            "预览 / 单测也请显式包一层 BubbleHost（不包就是这里报错，不静默不画）。",
    )
    val haptics = LocalHapticFeedback.current
    val windowInfo = LocalWindowInfo.current
    val anchor = remember(hint, preference, host) {
        HintAnchor(bubbleAnchorIds.incrementAndGet(), hint, preference, host, windowInfo, haptics)
    }
    DisposableEffect(anchor) { onDispose { anchor.dismiss() } }
    return anchor
}

/**
 * 图标按钮的**长按提示气泡**：点一下做动作，按住不放给一句「这颗图标是干什么的」。
 *
 * ## 气泡由根层宿主画，本组件只负责手势与上报
 *
 * 气泡画在 [BubbleHost]（根层、内容之后）：落位（上方放不下就翻下方、横向夹进窗口）与尺寸
 * 都在宿主里定，本组件只上报「锚点在窗口里的包围盒 + 所在窗口」。理由见 [BubbleHost] 的 KDoc
 * —— 画在锚点自己的组合里会同时撞上绘制顺序（下方被列表盖住）、窗口边界（上方落进状态栏）
 * 与锚点约束（气泡被 34dp 夹住）三件事。
 *
 * ## 手势
 *
 * - **点击** → [onClick]（气泡若还在屏上，顺手收掉）；
 * - **长按** → 触觉确认 + 气泡出现，驻留 1.5s 后自动收起；
 * - 长按**不**触发 [onClick]（`combinedClickable` 的语义），所以「按住看提示」不会误发动作；
 * - 锚点离开组合（页面切走 / 列表回收）时收起，不留一枚没人管的气泡。
 *
 * ## 边界
 *
 * - **没 provide [BubbleHost] 就当场报错**（不静默不画）：漏接立刻暴露。
 * - 锚点不在宿主所在窗口（Dialog / Popup / 另一个 Activity）由宿主报错。
 * - 只给**短提示**用：比窗口还宽的文案由宿主报错，长文案换别的提示组件。
 *
 * 锚点的点击反馈裁成圆形（`clip(CircleShape)` 在手势节点**之前**，与 `Modifier.iconTap` 同一条规矩）；
 * 裁剪只在内层命中区上，**角标要画在外层**（压在牌角上的角标会被这个圆削成水滴形）。
 *
 * 按钮自己已经带点击 / 长按手势时（[FloatingCardButton] 这类）不要套这个 —— 嵌套的两层手势会互相吃掉，
 * 改用它的 `hint` 参数（同一份 [HintAnchor]）。
 *
 * @param hint 短提示文案（同时是读屏的长按动作名）。
 * @param preference 落位偏好；默认 [BubblePreference.Auto]（上方放得下就放上方）。
 */
@Composable
fun HintTooltip(
    hint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preference: BubblePreference = BubblePreference.Auto,
    content: @Composable () -> Unit,
) {
    val anchor = rememberHintAnchor(hint, preference)
    Box(modifier.onGloballyPositioned(anchor::attach)) {
        // 命中区：只有这一层裁成圆（按压反馈），角标与气泡都在它外面
        Box(
            Modifier
                .matchParentSize()
                .clip(CircleShape)
                .combinedClickable(
                    onLongClickLabel = hint,
                    onLongClick = anchor::onLongPress,
                    onClick = {
                        anchor.dismiss()
                        onClick()
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}
