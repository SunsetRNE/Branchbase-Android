package com.branchbase.ui.navigation

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import com.branchbase.uikit.theme.MotionRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * 预测性返回（Android 14+ 的「侧滑时页面跟手」）。
 *
 * ## 为什么页面切换器要自己接
 *
 * 系统的预测性返回分两半：**手势事件给应用**（`OnBackAnimationCallback`，API 34+），
 * **动画也归应用** —— 系统不会替应用把当前页滑出去（它只会对「离开应用」那种整窗场景做缩放）。
 * 不接的后果就是用户 2026-11-30 反馈的那句「侧滑返回不跟手」：手指在拖，页面一动不动，
 * 松手后突然播一整套返回动画。
 *
 * ## 跟手的是「页」，不是窗口
 *
 * 层级页的返回本来就是 [CoverMotion] 那一套「旧页整页向右滑走」。这里把同一个位移交给手势驱动：
 * `progress`（0..1）经 [predictiveOffset] 映射成屏宽的比例（[PREDICTIVE_DRAG_FRACTION]），
 * 提交时补完到 1（整页出屏）再执行返回；取消时用同一个弹簧回到 0。
 *
 * ### 为什么不 1:1 映射（progress × 整屏宽）
 *
 * `progress` 不是「拖了多少像素」，而是系统按自己的阈值归一化过的量 —— 通常刚过半个屏幕就饱和到 1。
 * 1:1 会让页面在手指还没抬起来时就整个消失、只剩底色，看着像「页面没了」，而不是「跟着拖」。
 * 0.45 是「明显跟手、但始终有一半留在屏上」的量；提交后的那一段补完由 180ms 的收尾负责。
 *
 * ### 屏幕后面为什么不是上一页
 *
 * `PageSwitcher` 是 `AnimatedContent`：**同一时刻只组合当前页**（这是 373–377 那一轮换来的
 * 性能结论，见 `frame-transitions` 的文件头）。返回手势开始时上一页并不在组合树里，
 * 想预览它就得在手势第一帧现场组合一整页 —— 那正好是「手势刚按下就掉帧」。
 * 所以预览后面露出的是壳子的底色（与页面同色），页面被拖走时只留下干净的背景 ——
 * 不预览内容，但**位置跟手**。这一条是显式取舍，不是漏做。
 *
 * ## 提交的交接：为什么先补完位移再 `onBack`
 *
 * `onBack` 一执行，`AnimatedContent` 就会开始播 `coverBack`（旧页从**原位置**再滑一遍）。
 * 如果手势停在 45% 就切状态，页会先「跳回 0」再滑出去；所以这里先把位移补到 100%，
 * 让旧页在**屏外**完成退场动画（看不见），新页由 `coverBack` 的 `EnterTransition.None` 当帧就位。
 *
 * ## 非手势返回：一个事件都没有，必须当帧返回
 *
 * 返回键 / TalkBack / 遥控器的「返回」在 activity 1.9.x 里走
 * `handleOnBackPressed` → **建实例 → 关 channel**，`Flow` 里一个事件都不会发。
 * 如果无条件在 flow 结束后补 180ms 收尾，等于**给每一次返回键都加了一小段延迟** ——
 * 那是比「不跟手」更糟的回归。所以只有真的收到过 `progress > 0` 的事件（跟着手指走过）
 * 才补完位移；否则直接 `onBack()`，退回原来的 `coverBack`。
 *
 * ## 何时退回普通返回键
 *
 * - API < 34：系统没有 `onBackStarted/onBackProgressed`，只剩「按下即提交」；
 *   此时接预测性返回会凭空多出一段 180ms 的收尾（`BackHandler` 是当帧返回）。
 * - 动效关闭档 / accessible 包 / 系统移除动画：不做手势预览，按 [MotionRuntime.animates] 判断。
 * - 页面自己注册了更深的 `PageBackHandler`（编辑态 / 多选态）：它后注册、优先生效，
 *   那里没有预览 —— 因为「退出编辑态」不是一次页面切换，把整页滑走反而是错的。
 */
internal const val PREDICTIVE_DRAG_FRACTION = 0.45f

/** 提交时「把剩下的位移补完」的时长（ms）：只负责收尾，不是一次新的转场。 */
internal const val PREDICTIVE_COMMIT_MS = 180

/** 系统会不会把手势进度发给应用（`OnBackAnimationCallback` 是 API 34 起的）。 */
internal val predictiveBackSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

/**
 * `progress`（0..1，系统给的归一化拖拽量）→ 屏幕宽的比例（0..[PREDICTIVE_DRAG_FRACTION]）。
 *
 * 纯函数：拖拽映射写错只有真机滑一下才知道，这里钉住「拖到 1 也不会超过一半」。
 */
internal fun predictiveOffset(progress: Float): Float =
    progress.coerceIn(0f, 1f) * PREDICTIVE_DRAG_FRACTION

/**
 * 一格里被手势拖动的位移（0 = 原位，1 = 完全出屏）。
 *
 * 读的是 `Animatable` 而不是 `State<Float>`：手势中要不断 `snapTo`、提交 / 取消要 `animateTo`，
 * 两者共用一个可变值才不会出现「松手那一帧跳一下」。
 */
@Stable
class PredictiveBackPreview {
    val offset = Animatable(0f)
}

/**
 * 页面级的预测性返回：手势驱动 [preview]，提交后执行 [onBack]。
 *
 * 用法见 `PageSwitcher`：每一格注册一次，`enabled` 由「是不是当前页 + 是不是子页」决定。
 * 不满足条件时**什么都不注册**，事件自然落到外层（与 `PageBackHandler` 的语义一致）。
 */
@Composable
internal fun PredictivePageBackHandler(
    enabled: Boolean,
    preview: PredictiveBackPreview,
    onBack: () -> Unit,
) {
    val handle = shouldHandleBack(enabled, LocalPageActive.current)
    if (!predictiveBackSupported || !MotionRuntime.animates) {
        // 低版本 / 关闭动效：仍然是原来的「按下即返回」（当帧生效，没有任何额外等待）
        BackHandler(enabled = handle, onBack = onBack)
        return
    }
    PredictiveBackHandler(enabled = handle) { events ->
        try {
            // 有没有真的「跟手指走过」。**非手势返回**（返回键 / TalkBack / 遥控器）在
            // activity 1.9.x 里是「建实例 → 关 channel」，**一个事件都不发** ——
            // 那种情况必须当帧返回，不能凭空补一段 180ms 的收尾（那等于给返回键加延迟）。
            var followed = false
            events.collect { event ->
                val target = predictiveOffset(event.progress)
                if (target > 0f) followed = true
                preview.offset.snapTo(target)
            }
            // 手势提交（flow 正常结束）：补完位移 → 执行返回（见文件头「交接」一节）
            if (followed) {
                preview.offset.animateTo(1f, tween(MotionRuntime.duration(PREDICTIVE_COMMIT_MS)))
            }
            onBack()
        } catch (cancel: CancellationException) {
            // 手势取消：用同一个弹簧把页面送回原位。`NonCancellable` 是因为此时
            // 外层的协程已经被取消，不套一层的话 animateTo 会立刻抛出、页面停在半路。
            withContext(NonCancellable) {
                preview.offset.animateTo(0f, CoverMotion.spec())
            }
            throw cancel
        }
    }
}
