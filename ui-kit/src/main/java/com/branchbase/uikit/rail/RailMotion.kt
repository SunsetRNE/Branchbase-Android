package com.branchbase.uikit.rail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.branchbase.uikit.theme.ElementMotion
import com.branchbase.uikit.theme.MotionRuntime

/**
 * 侧栏的动效入口：错峰入场 / 退场、本体与组件页的位移、遮罩淡入。
 *
 * ## 三条硬约束
 *
 * 1. 时长一律过 [MotionRuntime.duration]、开关档读 [MotionRuntime.animates] —— 关闭档**当帧到位**；
 * 2. 动画值（alpha / translationX）只在 `graphicsLayer {}` 里读，不在组合期读（否则每帧重组）；
 * 3. 同一时刻**只有一个运动体**：本体与组件页不同时播位移（先合组件页，再收本体）。
 *
 * ## 错峰的数值不写在调用处
 *
 * 单枚时长 = [ElementMotion.BUBBLE_MS]，间隔 = [ElementMotion.STAGGER_MS]，
 * 延迟 = `index × STAGGER_MS`（[railStaggerDelayMs]），`index` 是**合并去重后**的列序。
 * 两个宿主共存时按合并后的序号算 —— 各自从 0 开始会让同一列里出现两段重叠的错峰。
 */

/**
 * 错峰封顶的序号：超过它的图标不再加延迟。
 *
 * 两个宿主共存时一列有十几枚，按 `index × 28ms` 算末枚要等近半秒 —— 展开读起来像「一枚枚慢慢出来」。
 * 封顶之后前六枚仍错峰（一次出现），其余当帧跟上。
 */
internal const val RailStaggerMaxIndex = 5

/** 第 [index] 枚的入场延迟（毫秒）：调用处不写数字。 */
fun railStaggerDelayMs(index: Int): Int = minOf(index, RailStaggerMaxIndex) * ElementMotion.STAGGER_MS

/** 单枚图标的入场 / 退场时长（关闭档为 0）。 */
fun railCellFadeMs(): Int = MotionRuntime.duration(ElementMotion.BUBBLE_MS)

/** 选中态颜色过渡的时长（关闭档为 0；`selectionColor` 的默认 `tween(COLOR_MS)` 不过档位，这里替它过）。 */
fun railSelectionMs(): Int = MotionRuntime.duration(ElementMotion.COLOR_MS)

/** 本体展开 / 收起的时长。 */
fun railBodyRevealMs(): Int = MotionRuntime.duration(ElementMotion.REVEAL_MS)

/** 组件页开 / 合与遮罩淡入淡出的时长。 */
fun railSheetRevealMs(): Int = MotionRuntime.duration(ElementMotion.SHEET_MS)

/**
 * 图标格的错峰淡入。
 *
 * [batch] 是**单调递增的入场批次号**：只有它变了才重播 —— 滚动、同一批次里的后续重组都不重播。
 * [replay] 按批次捕获（`remember(batch)`），**不进 effect 的键**：同一批次里 `replay` 的值不该再改写
 * 正在播的动画 —— 否则「下一枚刚出现」与「下一次重组」叠在一起时（翻译进行中快照上报很密），
 * 正在淡入的那一枚会被当帧打满。
 */
@Composable
fun Modifier.railStaggeredCell(index: Int, batch: Int, replay: Boolean): Modifier {
    val fade = remember { Animatable(0f) }
    val replayForBatch = remember(batch) { replay }
    LaunchedEffect(batch, index) {
        if (!replayForBatch || !MotionRuntime.animates) {
            fade.snapTo(1f)
            return@LaunchedEffect
        }
        fade.snapTo(0f)
        fade.animateTo(
            targetValue = 1f,
            animationSpec = tween(railCellFadeMs(), delayMillis = railStaggerDelayMs(index)),
        )
    }
    return this.graphicsLayer { this.alpha = fade.value }
}

/**
 * 一段内容的展开 / 收起进度（本体与组件页共用）。
 *
 * [composed] 只在**退场**时有意义：它为真表示「退场动画还没播完，内容先留在组合里」。
 * 调用方按 `visible || composed` 决定要不要组合 —— 进场当帧就在（不等效果），退场播完才摘，
 * 于是收起态下**不留下任何接指针的节点**，根层覆盖层完全穿透。
 */
internal class RailRevealState(initial: Float) {
    val progress: Animatable<Float, AnimationVector1D> = Animatable(initial)
    var composed by mutableStateOf(false)
}

/**
 * 记住一段内容的展开 / 收起进度。
 *
 * [delayMs] 用来把「本体退场」排在「组件页退场」之后（同一时刻只有一个运动体）。
 */
@Composable
internal fun rememberRailReveal(visible: Boolean, durationMs: Int, delayMs: Int = 0): RailRevealState {
    val state = remember { RailRevealState(if (visible) 1f else 0f).apply { composed = visible } }
    LaunchedEffect(visible, durationMs, delayMs) {
        val target = if (visible) 1f else 0f
        if (visible) state.composed = true
        if (durationMs <= 0) {
            state.progress.snapTo(target)
            if (!visible) state.composed = false
        } else {
            state.progress.animateTo(target, tween(durationMs, delayMillis = delayMs))
            if (!visible) state.composed = false
        }
    }
    return state
}

/**
 * 把进度画成「横向位移 + 淡入」：位移量由调用方给（本体宽 / 组件页宽，带符号）。
 *
 * 不叠加缩放（整页位移期间叠缩放会读成「面板被拽了一下」）。
 */
internal fun Modifier.railRevealLayer(state: RailRevealState, travelPx: Float): Modifier =
    this.graphicsLayer {
        alpha = state.progress.value
        translationX = (1f - state.progress.value) * travelPx
    }

/** 只画透明度（遮罩用）。 */
internal fun Modifier.railFadeLayer(state: RailRevealState): Modifier =
    this.graphicsLayer { alpha = state.progress.value }

/**
 * 「更多」浮层：**从锚点角落**缩放 + 淡入（与 `Motion.kt` 的 `bubbleEnter` / `bubbleExit` 同一条曲线：
 * 初始 / 收尾缩放 0.86、时长过 [MotionRuntime]，关闭档当帧到位）。
 *
 * 为什么在这里而不是直接用 `bubbleEnter()`：`AnimatedVisibility` 的退场要靠「内容先留在组合里」，
 * 而浮层的可见性由 `visible || composed` 决定（与本体 / 组件页同一条规矩），自己拿进度更直接。
 * 缩放原点 = **靠侧轨的那个下角**（停右 = 右下、停左 = 左下）：看起来像从那枚「更多」里冒出来。
 */
internal fun Modifier.railBubbleLayer(state: RailRevealState, origin: TransformOrigin): Modifier =
    this.graphicsLayer {
        val progress = state.progress.value
        alpha = progress
        val scale = 0.86f + 0.14f * progress
        scaleX = scale
        scaleY = scale
        transformOrigin = origin
    }

/**
 * 上一次的层级（用于「先合组件页、再收本体」的排序）。
 *
 * 值在**应用阶段**同步（[SideEffect]），不在组合期写状态。
 */
@Composable
internal fun rememberRailPreviousDepth(depth: Int): Int {
    val holder = remember { mutableIntStateOf(depth) }
    val previous = holder.intValue
    SideEffect { holder.intValue = depth }
    return previous
}
