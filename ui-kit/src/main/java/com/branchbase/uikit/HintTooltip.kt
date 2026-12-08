package com.branchbase.uikit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.bubbleEnter
import com.branchbase.uikit.theme.bubbleExit
import kotlinx.coroutines.delay

/** 长按后气泡驻留多久自动收起（与 Material 非持久 tooltip 同一个量级）。 */
private const val HintDwellMs = 1500L

/** 气泡与锚点之间的缝：锚点是命中区（比图标牌大一圈），所以视觉上离牌约 8dp。 */
private val HintGap = 2.dp

/** 气泡里的字：11sp Medium（与图标牌的 13dp 图标同一档视觉重量）。 */
private val HintFontSize = 11.sp
private val HintPaddingHorizontal = 8.dp
private val HintPaddingVertical = 4.dp

/**
 * 图标按钮的**长按提示气泡**：点一下做动作，按住不放给一句「这颗图标是干什么的」。
 *
 * ## 为什么不用 `Popup`（两版真机截图的结论）
 *
 * 1. `Popup` 的锚点**不是**「谁长按了它」，而是「`Popup` 这个调用被放在哪个布局节点里」——
 *    写成锚点的兄弟（同一行还有另外两枚图标）时，气泡以**整行**为锚，长按最左边那颗、
 *    气泡却出现在中间那颗的头顶。
 * 2. 改用 `onGloballyPositioned` + `boundsInWindow()` 显式给锚点后，水平对上了，
 *    垂直仍偏低约 24dp：`Popup` 是独立窗口，它的 `params.y` 与 `boundsInWindow()` 并不在同一个
 *    坐标系里（这台机上差一个固定的量），而 `Popup` 传进来的 `popupContentSize` 首帧也可能只有
 *    内边距那么高。两者都会让「锚点正上方」算错。
 *
 * 所以气泡直接画在**本组合里**（锚点外层盒子的子项，用 `offset` 相对锚点摆放）：不跨窗口、
 * 不换坐标系，位置只取决于锚点自己的尺寸，气泡尺寸也自己量好 —— 没有一处依赖平台的窗口行为。
 * 代价是它画在锚点所在的父容器里：向上溢出时父容器不能裁剪（页面根与顶栏都不裁），
 * 且只在**同一个父容器内**抬到最上层（`zIndex`），压不住别的容器。
 *
 * ## 配色与动效
 *
 * 底色 `Primer.Gray900` + 文字 `Primer.OnEmphasis`（高强调胶囊那一对，浅深两套成对翻转），
 * 进出走 [bubbleEnter] / [bubbleExit]（受 `MotionRuntime` 三档管）—— 不用 M3 `TooltipBox` 的理由同上：
 * 它的进出场与容器色都不走本仓真源。
 *
 * ## 手势
 *
 * - **点击** → [onClick]（气泡若还在屏上，顺手收掉）；
 * - **长按** → 触觉确认 + 气泡出现，驻留 [HintDwellMs] 后自动收起；
 * - 长按**不**触发 [onClick]（`combinedClickable` 的语义），所以「按住看提示」不会误发动作。
 *
 * 锚点的点击反馈裁成圆形（`clip(CircleShape)` 在手势节点**之前**，与 `Modifier.iconTap` 同一条规矩）；
 * 裁剪只在内层命中区上，**角标要画在外层**（压在牌角上的角标会被这个圆削成水滴形）。
 */
@Composable
fun HintTooltip(
    hint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // 进出场交给 MutableTransitionState：它一进组合就带着「当前不可见 → 目标可见」，
    // 所以**第一次**出现也有进场动画（`AnimatedVisibility(visible = …)` 首帧为真时是硬切的）。
    val bubble = remember { MutableTransitionState(false) }
    var showTick by remember { mutableIntStateOf(0) }
    var anchorSize by remember { mutableStateOf(IntSize.Zero) }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val gapPx = with(density) { HintGap.roundToPx() }

    // 气泡尺寸自己量：盒子与偏移用同一个值，气泡不会因为「量的时候还没排完版」而错位
    val hintStyle = LocalTextStyle.current.merge(
        TextStyle(fontSize = HintFontSize, fontWeight = FontWeight.Medium),
    )
    val measurer = rememberTextMeasurer()
    val bubbleSize = remember(hint, hintStyle, density, measurer) {
        val text = measurer.measure(
            text = AnnotatedString(hint),
            style = hintStyle,
            softWrap = false,
            maxLines = 1,
        )
        IntSize(
            text.size.width + with(density) { (HintPaddingHorizontal * 2).roundToPx() },
            text.size.height + with(density) { (HintPaddingVertical * 2).roundToPx() },
        )
    }

    LaunchedEffect(showTick) {
        if (showTick == 0) return@LaunchedEffect
        bubble.targetState = true
        delay(HintDwellMs)
        bubble.targetState = false
    }

    Box(modifier.onSizeChanged { anchorSize = it }) {
        // 命中区：只有这一层裁成圆（按压反馈），角标与气泡都在它外面
        Box(
            Modifier
                .matchParentSize()
                .clip(CircleShape)
                .combinedClickable(
                    onLongClickLabel = hint,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        showTick++
                    },
                    onClick = {
                        bubble.targetState = false
                        onClick()
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }

        // 退场那一小段里 currentState 仍为真 —— 气泡要留到动画播完再摘。
        if (bubble.currentState || bubble.targetState) {
            AnimatedVisibility(
                visibleState = bubble,
                enter = bubbleEnter(TransformOrigin(0.5f, 1f)),
                exit = bubbleExit(TransformOrigin(0.5f, 1f)),
                modifier = Modifier
                    .zIndex(1f)
                    .align(Alignment.TopStart)
                    .offset {
                        // 锚点正上方居中；锚点尺寸在布局阶段读，位置跟着它走
                        IntOffset(
                            (anchorSize.width - bubbleSize.width) / 2,
                            -gapPx - bubbleSize.height,
                        )
                    },
            ) {
                Box(
                    Modifier
                        .size(
                            with(density) { bubbleSize.width.toDp() },
                            with(density) { bubbleSize.height.toDp() },
                        )
                        .background(Primer.Gray900, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(hint, style = hintStyle, color = Primer.OnEmphasis, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
