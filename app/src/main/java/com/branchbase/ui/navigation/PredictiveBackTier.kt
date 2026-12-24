package com.branchbase.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import com.branchbase.ui.log.Logger
import com.branchbase.uikit.theme.MotionRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * 这一格被手势拖动的位移（[PageCell] 每格 `remember` 一份，页面体里经它读得到）。
 *
 * 切换器自己的 [PredictivePageBackHandler] 只认「提交 / 取消」两档；页面体里要按拖动距离分档时
 * （文件列表页：近处松手回上一层、远处松手退出本页），必须驱动**同一份**位移 —— 页面才会跟手。
 * 页面体里没有这一层时为 `null`：那里不注册分档返回，事件照常落到切换器的默认返回。
 */
val LocalPredictiveBackPreview = staticCompositionLocalOf<PredictiveBackPreview?> { null }

/**
 * 「拖得远」的门槛：系统给的 `progress` 到这个值就算远。
 *
 * `progress` 是系统归一化过的量，通常刚过半个屏幕就饱和到 1（见 [predictiveOffset] 的说明）。
 * 0.6 大约对应手指拖过三成屏宽 —— 日常那种短促的侧滑够不着它，刻意拖一段才够得着。
 */
internal const val FAR_DRAG_PROGRESS = 0.6f

/** 这次提交算不算「拖得远」（纯函数：分档写错只有真机滑一下才知道，钉住）。 */
internal fun isFarDrag(progress: Float): Boolean = progress >= FAR_DRAG_PROGRESS

/**
 * 按**拖动距离分档**的预测性返回：手势驱动 [preview]，提交时按松手那一刻的距离选落点。
 *
 * - 没拖够（系统判定取消）→ 页面弹回原位，哪儿也不去；
 * - 拖得近 → [onNear]（页面留在原地，位移弹回 0）；
 * - 拖得远 → [onFar]（位移留在 `preview` 里，由切换器带着它退场，与默认返回同一条路）。
 *
 * 与 [PredictivePageBackHandler] 的关系：同一格里的两份处理器，后注册的（本函数，在页面体里）优先；
 * [enabled] 为 false 时本函数什么都不注册，事件落到切换器的默认返回 —— 根目录的文件列表页就是这样。
 *
 * 非手势返回（返回键 / 读屏 / 低版本 / 关闭动效）没有距离可谈，一律走 [onNear]。
 */
@Composable
internal fun TieredPredictiveBackHandler(
    enabled: Boolean,
    preview: PredictiveBackPreview,
    onNear: () -> Unit,
    onFar: () -> Unit,
) {
    val handle = shouldHandleBack(enabled, LocalPageActive.current)
    // 与切换器共用同一份手势预览：这一格被拖走时，身后露出来的也是同一页
    val reveal = LocalBackReveal.current
    val near by rememberUpdatedState(onNear)
    val far by rememberUpdatedState(onFar)
    if (!predictiveBackSupported || !MotionRuntime.animates) {
        BackHandler(enabled = handle, onBack = near)
        return
    }
    PredictiveBackHandler(enabled = handle) { events ->
        var followed = false
        // 松手那一刻拖到哪：系统提交时不再补发进度事件，最后一个进度就是落点。
        var last = 0f
        try {
            events.collect { event ->
                last = event.progress
                val target = predictiveOffset(event.progress)
                if (!followed && target > 0f) {
                    followed = true
                    reveal?.begin(preview)
                    Logger.ui(backPhaseLabel(BackPhase.START), BACK_LOG_TAG)
                }
                preview.offset.snapTo(target)
            }
            val farDrag = followed && isFarDrag(last)
            Logger.ui(
                when {
                    !followed -> backPhaseLabel(BackPhase.NO_GESTURE) + "（近：留在本页）"
                    farDrag -> backPhaseLabel(BackPhase.COMMIT) + "（远）"
                    else -> backPhaseLabel(BackPhase.COMMIT) + "（近）"
                },
                BACK_LOG_TAG,
            )
            if (farDrag) {
                far()
            } else {
                near()
                // 页面留在原地：位移弹回 0。`NonCancellable` 是因为 [near] 之后这一格可能立刻不再注册
                // 本处理器（目录退到根），协程随之被取消，不套一层的话页面会停在半路。
                withContext(NonCancellable) {
                    preview.offset.animateTo(0f, CoverMotion.spec())
                }
                reveal?.end(preview)
            }
        } catch (cancel: CancellationException) {
            Logger.ui(backPhaseLabel(BackPhase.CANCEL), BACK_LOG_TAG)
            withContext(NonCancellable) {
                preview.offset.animateTo(0f, CoverMotion.spec())
            }
            reveal?.end(preview)
            throw cancel
        }
    }
}

/**
 * 带**守卫**的预测性返回：手势期间与默认返回一样拖动整页、露出上一页；松手提交时先问 [canLeave] ——
 * 能走就执行 [onBack]（位移留在预览里，由切换器带着它退场，与默认返回同一条路）；
 * 不能走就执行 [onBlocked]（通常是弹确认框），页面用同一个弹簧弹回原位。
 *
 * 与 [TieredPredictiveBackHandler] 的区别：那条按**拖动距离**分档，这条按**能不能走**分档。
 * 文件页用它在「有未保存的改动」时把离开拦下来（740）。
 *
 * 非手势返回（返回键 / 读屏 / 低版本 / 关闭动效）没有手势可谈，直接按 [canLeave] 选 [onBack] / [onBlocked]。
 */
@Composable
internal fun GuardedPredictiveBackHandler(
    enabled: Boolean,
    preview: PredictiveBackPreview,
    canLeave: () -> Boolean,
    onBlocked: () -> Unit,
    onBack: () -> Unit,
) {
    val handle = shouldHandleBack(enabled, LocalPageActive.current)
    // 与切换器共用同一份手势预览：这一格被拖走时，身后露出来的也是同一页
    val reveal = LocalBackReveal.current
    val allowed by rememberUpdatedState(canLeave)
    val blocked by rememberUpdatedState(onBlocked)
    val leave by rememberUpdatedState(onBack)
    if (!predictiveBackSupported || !MotionRuntime.animates) {
        BackHandler(enabled = handle) { if (allowed()) leave() else blocked() }
        return
    }
    PredictiveBackHandler(enabled = handle) { events ->
        var followed = false
        try {
            events.collect { event ->
                val target = predictiveOffset(event.progress)
                if (!followed && target > 0f) {
                    followed = true
                    reveal?.begin(preview)
                    Logger.ui(backPhaseLabel(BackPhase.START), BACK_LOG_TAG)
                }
                preview.offset.snapTo(target)
            }
            val phase = backPhaseLabel(if (followed) BackPhase.COMMIT else BackPhase.NO_GESTURE)
            if (allowed()) {
                Logger.ui(phase, BACK_LOG_TAG)
                // 与默认返回同一条路：这里不能再挂起（这一格随即变成退场页、处理器被取消）
                leave()
            } else {
                Logger.ui("$phase（被拦下）", BACK_LOG_TAG)
                blocked()
                // 页面留在原地：位移弹回 0。`NonCancellable` 是因为 [blocked] 之后这一格可能立刻不再注册
                // 本处理器（确认框 / 决策页盖上来了），协程随之被取消，不套一层的话页面会停在半路。
                withContext(NonCancellable) {
                    preview.offset.animateTo(0f, CoverMotion.spec())
                }
                reveal?.end(preview)
            }
        } catch (cancel: CancellationException) {
            Logger.ui(backPhaseLabel(BackPhase.CANCEL), BACK_LOG_TAG)
            withContext(NonCancellable) {
                preview.offset.animateTo(0f, CoverMotion.spec())
            }
            reveal?.end(preview)
            throw cancel
        }
    }
}
