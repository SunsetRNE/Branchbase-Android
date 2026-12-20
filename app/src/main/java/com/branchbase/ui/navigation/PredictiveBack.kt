package com.branchbase.ui.navigation

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.branchbase.ui.log.Logger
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
 * 提交时直接执行返回（见下面「交接」）；取消时用同一个弹簧回到 0。
 *
 * ### 为什么不 1:1 映射（progress × 整屏宽）
 *
 * `progress` 不是「拖了多少像素」，而是系统按自己的阈值归一化过的量 —— 通常刚过半个屏幕就饱和到 1。
 * 1:1 会让页面在手指还没抬起来时就整个消失、只剩底色，看着像「页面没了」，而不是「跟着拖」。
 * 0.45 是「明显跟手、但始终有一半留在屏上」的量；提交后剩下的那一段由 `coverBack` 的退场滑完。
 *
 * ### 屏幕后面是上一页（708 起）
 *
 * 返回缓存（[BackCacheContent]）把「按返回会落到的那一页」一直留在组合里，所以手势第一帧它就已经
 * 在那儿了：被拖走的那一格露出身后的缓存页（[BackReveal]），壳子的底栏也跟着露出来。
 * 708 之前这里露出的是壳子底色 —— 那时切换器同一时刻只组合当前页，手势第一帧现场组合一整页
 * 正好是「手势刚按下就掉帧」。
 *
 * ## 提交的交接：为什么直接 `onBack`（不先补完位移）
 *
 * 665 之前是「先把位移补到 100% 再 `onBack`」，理由是手势停在 45% 就切状态的话，旧页会先「跳回 0」
 * 再滑出去。2026-12-18 真机确认那条路有**一两秒整屏空白**：位移补完的那一段屏幕只剩壳子底色，
 * 而新页要等状态变化后的下一帧才组合出来 —— 返回设置页时那一帧又重，空白就被拉长了。
 *
 * 现在 flow 一结束就 `onBack()`：新页在旧页**底下**就位（`coverLayerZ` 把退场页压在 1），旧页不复位
 * 手势位移、接着由退场动画把**同一个** `preview.offset` 滑到出屏 —— 屏幕上的位移 = 手势 + 退场，
 * 单调向右，既不跳回 0 也没有空白帧。
 *
 * 手势位移留在 `preview.offset` 里不归零：提交后这一格带着它退场，退场完就出组合、`preview` 随它一起
 * 丢掉；每一格一份（`PageCell` 里 `remember`），不会带到别的页。`onBack()` 之后不能再挂起 —— 这一格
 * 随即变成退场页、处理器被取消，取消分支会把位移弹回 0。
 *
 * ## 非手势返回：一个事件都不发
 *
 * 返回键 / TalkBack / 遥控器的「返回」在 activity 1.9.x 里走 `handleOnBackPressed` → **建实例 → 关
 * channel**，`Flow` 里一个事件都不会发 —— 收集循环直接结束、落到 `onBack()`，与手势提交同一条路。
 *
 * ## 何时退回普通返回键
 *
 * - API < 34：系统没有 `onBackStarted/onBackProgressed`，只剩「按下即提交」，页面不会跟手；
 *   直接用当帧返回的 `BackHandler`。
 * - 动效关闭档 / accessible 包 / 系统移除动画：不做手势预览，按 [MotionRuntime.animates] 判断。
 * - 页面自己注册了更深的 `PageBackHandler`（编辑态 / 多选态）：它后注册、优先生效，
 *   那里没有预览 —— 因为「退出编辑态」不是一次页面切换，把整页滑走反而是错的。
 */
internal const val PREDICTIVE_DRAG_FRACTION = 0.45f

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
 * 返回操作在日志里的名字（纯函数，便于单测；670）。
 *
 * 慢帧的注脚只说「进了哪一页」，不说「怎么退回来的」—— 采侧滑基线时两份日志都分不出侧滑、点按与取消。
 * 让操作自己留痕：每一种返回在发生的那一刻记一条 UI 日志（tag [BACK_LOG_TAG]），它后面的慢帧就能归到它头上。
 */
internal enum class BackPhase { START, COMMIT, CANCEL, NO_GESTURE }

internal fun backPhaseLabel(phase: BackPhase): String = when (phase) {
    BackPhase.START -> "侧滑返回 · 开始"
    BackPhase.COMMIT -> "侧滑返回 · 提交"
    BackPhase.CANCEL -> "侧滑返回 · 取消"
    BackPhase.NO_GESTURE -> "返回 · 无手势（返回键）"
}

/** 返回操作日志的 tag：统一成「返回」，`grep '\[返回\]'` 就能把一次会话里的所有返回操作捞出来。 */
internal const val BACK_LOG_TAG = "返回"

/**
 * 一格里被手势拖动的位移（0 = 原位，1 = 完全出屏）。
 *
 * 读的是 `Animatable` 而不是 `State<Float>`：手势中要不断 `snapTo`、取消要 `animateTo` 复位，
 * 两者共用一个可变值才不会出现「松手那一帧跳一下」。
 */
@Stable
class PredictiveBackPreview {
    val offset = Animatable(0f)
}

/**
 * 一次侧滑手势的**预览**：哪一格正在被拖走（[source]），以及它露出来了多宽（[edge]）。
 *
 * 切换器每层一份（壳子里的那个切换器认领壳子那一份，底栏按它把栏露出来）。手势开始时由处理器
 * [begin] 认领，提交后那一格带着位移退场、播完由 [PageCell] 的 `onDispose` [end]；取消时复位后 [end]。
 *
 * [source] 与 [edge] 都只在**绘制期**读（缓存页「现在画不画」、底栏裁到哪）—— 手势一动就开始预览，
 * 不触发任何重组。
 */
@Stable
class BackReveal {

    /** 正在被拖走（或带着手势位移退场）的那一格的预览；没有就是 null。 */
    var source by mutableStateOf<PredictiveBackPreview?>(null)
        private set

    internal fun begin(preview: PredictiveBackPreview) {
        source = preview
    }

    internal fun end(preview: PredictiveBackPreview) {
        if (source === preview) source = null
    }

    /** 露出来的宽度占整页宽的比例（0 = 没露，1 = 整页）。 */
    val edge: Float get() = source?.offset?.value ?: 0f
}

/**
 * 页面体里拿得到**自己这一格所在切换器**的手势预览（[BackReveal]）。
 *
 * 分档返回（[TieredPredictiveBackHandler]）要与切换器共用同一份预览：它拖的也是这一格，
 * 身后露出来的也该是同一页。
 */
val LocalBackReveal = staticCompositionLocalOf<BackReveal?> { null }

/**
 * **壳子**那一份手势预览（[NavigationShell] 下发）：壳子里的那个切换器认领它，底栏按它露出来。
 *
 * 格子会把这份 local 置空（[LocalShellReveal] provides null），所以更里层的切换器拿不到、也不会去认领
 * 壳子的底栏 —— 嵌套切换器（仓库「更多」页里的那层）各用各的。
 */
val LocalShellReveal = staticCompositionLocalOf<BackReveal?> { null }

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
    reveal: BackReveal? = null,
) {
    val handle = shouldHandleBack(enabled, LocalPageActive.current)
    if (!predictiveBackSupported || !MotionRuntime.animates) {
        // 低版本 / 关闭动效：仍然是原来的「按下即返回」（当帧生效，没有任何额外等待）
        BackHandler(enabled = handle, onBack = onBack)
        return
    }
    PredictiveBackHandler(enabled = handle) { events ->
        // 670：只用来选日志名字（有没有真的跟手走过），不改变返回行为。
        var followed = false
        try {
            events.collect { event ->
                val target = predictiveOffset(event.progress)
                if (!followed && target > 0f) {
                    followed = true
                    // 手势开始：这一格成为「正在被拖走的那一格」，身后的缓存页与底栏开始预览
                    reveal?.begin(preview)
                    Logger.ui(backPhaseLabel(BackPhase.START), BACK_LOG_TAG)
                }
                preview.offset.snapTo(target)
            }
            // 手势提交（flow 正常结束）：直接执行返回（见文件头「交接」一节）。非手势返回一个事件都不发，
            // 收集循环直接落到这里，与手势提交同一条路。
            Logger.ui(backPhaseLabel(if (followed) BackPhase.COMMIT else BackPhase.NO_GESTURE), BACK_LOG_TAG)
            onBack()
        } catch (cancel: CancellationException) {
            Logger.ui(backPhaseLabel(BackPhase.CANCEL), BACK_LOG_TAG)
            // 手势取消：用同一个弹簧把页面送回原位。`NonCancellable` 是因为此时
            // 外层的协程已经被取消，不套一层的话 animateTo 会立刻抛出、页面停在半路。
            withContext(NonCancellable) {
                preview.offset.animateTo(0f, CoverMotion.spec())
            }
            reveal?.end(preview)
            throw cancel
        }
    }
}
