package com.branchbase.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.State
import kotlinx.coroutines.delay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.branchbase.uikit.theme.MotionLevel
import com.branchbase.uikit.theme.MotionRuntime
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * 「弹簧覆盖」过渡的时间轴规格（页面级，**两个切换器共用**：层级页的 `PageSwitcher` 与两枚顶层
 * Tab 的 [SpringCoverSwitcher]）。
 *
 * ## 为什么单独一个 object，而不是塞进 `PageMotion`
 *
 * [PageMotion] 是全项目页面切换的**唯一真源**，但它收的全是 **tween**（两端零速的 S 曲线、
 * fade-through 两段不重叠）—— 那是「同级不要方向感、同时只让一页在画」两条结论的产物。
 * 本组件是那条结论的**显式例外**：用户要的就是「一页盖上来、落定时带一点弹性」，
 * 而弹性只能由弹簧给（`tween` 的曲线无论怎么调，收尾速度都是 0，没有过冲）。
 * 例外必须**有自己的名字和自己的文件**，否则下一个人会以为 `PageMotion` 里那套 tween
 * 就是全部规格，然后把这里的值抄进别处。
 *
 * ## 参数：ζ、刚度与它们换来的观感
 *
 * | 参数 | 标准档 | 减弱档 | 含义 |
 * |------|--------|--------|------|
 * | [STANDARD_DAMPING_RATIO] / [REDUCED_DAMPING_RATIO] | 0.88 | 0.95 | 过冲 ≈ **0.3%** / **<0.01%** 屏宽 |
 * | [STANDARD_STIFFNESS] / [REDUCED_STIFFNESS] | 480 | 800 | 落定（到 0.5% 屏宽内）≈ **320ms** / **248ms** |
 *
 * ### 为什么从 ζ=0.78 / 刚度 230 改成现在这组（2026-11-30，用户反馈）
 *
 * 旧参数（ζ=0.78 / 230）的回弹在 360dp 宽的机器上是 **2% ≈ 7dp**，在 1264px 的机器上
 * 是 **25px**；落定要 **~550ms**。用户在 beta（390）上连点底栏后的原话是
 * 「底下导航栏点几下就一直抖、收不住」「后面又拖着四五百毫秒的软弹簧尾巴」——
 * 对**整页**位移来说，2% 的过冲不是「弹了一下」，是「页面冲过头又退回来」。
 *
 * 现在标准档过冲降到 0.3%（1264px 上 4px，低于一个图标描边），落定从 550ms 降到 ~320ms；
 * 仍然欠阻尼（不是 tween），所以「盖上来」的手感还在，但看不出回弹。
 * 「想更弹」的人不该改这里 —— 那是运行时 [com.branchbase.uikit.theme.MotionLevel] 的事，
 * 而这三档里**没有**「更弹」：多一档回弹就是多一处要真机复验的抖。
 *
 * **不要**直接抄 `ElementMotion.PANEL_SPRING_ZETA`：那个的行程只有几十 dp，用在**整页**上
 * 就是「页面冲过头再飞回来」，而整页位移期间每一帧都在重排屏幕上的全部内容。
 *
 * ## 落定时长是**算出来的**，不是手写的
 *
 * [holdMs] 必须 ≥ 弹簧真正停下来的时刻：旧页早收会在过冲的缝里露出底色，晚收就是白画。
 * 手写常数（旧的 `HOLD_MS = 400`）在参数一改之后就对不上了 —— 反馈里「400ms 就闪没了、
 * 边上还留着十几像素」正是这么来的。现在由 [springSettleMs] 按 ζ / 刚度解析求「包络落到
 * 0.5% 以内」的时间，再向上取整到 8ms（120Hz 下半个帧的粒度）。
 * `CoverMotionTest` 用数值积分复算这条解析解，参数改了但公式没跟上会红。
 *
 * ## 调参只有一个方向
 *
 * - **想更弹**：降 ζ（0.7 → 约 4.6%）—— 但这就是用户报的那条，改前先想清楚是不是要新档位；
 * - **想更慢**：降刚度 —— 弹簧时长 ∝ 1/√刚度，ζ 不变则过冲比例不变，只是整段被拉长；
 * - **想更快 / 更稳**：升刚度，或把 ζ 抬到 0.95 以上（过冲 < 0.01%）；
 * - 改完必须真机看一遍：**这个组件的抖动来源不是曲线，是「整页每帧重排」的帧预算**，
 *   参数再好看，一次 20ms 的掉帧也会把弹性读成卡顿。
 */
object CoverMotion {

    /** 标准档阻尼比 ζ（< 1 = 欠阻尼；0.88 的过冲约 0.3% 屏宽）。 */
    const val STANDARD_DAMPING_RATIO = 0.88f

    /** 标准档刚度（Compose 的 stiffness 单位；≈ 440ms 内到 1px 以内、320ms 内到 0.5% 屏宽内）。 */
    const val STANDARD_STIFFNESS = 480f

    /** 减弱档阻尼比 ζ（几乎临界：过冲 < 0.01%，肉眼看不到回弹）。 */
    const val REDUCED_DAMPING_RATIO = 0.95f

    /** 减弱档刚度（≈ 248ms 落定；比标准档更短，因为「减弱」= 更少、更快）。 */
    const val REDUCED_STIFFNESS = 800f

    /** 落定判据：位移落到屏宽的 0.5% 以内（1264px 上 6px）。 */
    private const val SETTLE_EPSILON = 0.005f

    /** 旧版的公开名保留：标准档的 ζ。调到别处会让两档共用一组值，这里只是别名。 */
    const val DAMPING_RATIO = STANDARD_DAMPING_RATIO

    /** 旧版的公开名保留：标准档的刚度。 */
    const val STIFFNESS = STANDARD_STIFFNESS

    /** 是否还有位移 / 回弹（关闭档 / accessible 档为 false）。 */
    fun motionEnabled(): Boolean = MotionRuntime.animates

    private fun zeta(): Float = when (MotionRuntime.effective) {
        MotionLevel.REDUCED -> REDUCED_DAMPING_RATIO
        // OFF 走 tween(0)，这里给哪组都无所谓；给标准组是为了让「关闭」不引入第二套常数。
        MotionLevel.STANDARD, MotionLevel.OFF -> STANDARD_DAMPING_RATIO
    }

    private fun stiffness(): Float = when (MotionRuntime.effective) {
        MotionLevel.REDUCED -> REDUCED_STIFFNESS
        MotionLevel.STANDARD, MotionLevel.OFF -> STANDARD_STIFFNESS
    }

    /**
     * 覆盖进度的动画规格（0 = 完全在侧边外，1 = 已落定）。—— 保活的 Tab 档用它。
     * 标准 / 减弱档是弹簧；关闭档是 0ms tween（不播位移）。
     */
    fun spec(): FiniteAnimationSpec<Float> =
        if (motionEnabled()) {
            spring(dampingRatio = zeta(), stiffness = stiffness())
        } else {
            tween(durationMillis = 0)
        }

    /**
     * 位移动画用的动画规格（像素 / [IntOffset]）—— 层级页（`PageSwitcher` 的覆盖档）用它。
     *
     * 与 [spec] 同一组 ζ / 刚度，只是目标类型从「进度 0..1」换成「像素位移」：
     * **调参只改上面四个常数**，两个切换器一起变，不存在第二次调参时漏改一处的事。
     */
    fun slideSpec(): FiniteAnimationSpec<IntOffset> =
        if (motionEnabled()) {
            spring(dampingRatio = zeta(), stiffness = stiffness())
        } else {
            tween(durationMillis = 0)
        }

    /**
     * 旧页保持不透明多久（ms）：**当前档位**弹簧的落定时长（见文件头「落定时长是算出来的」）。
     *
     * 标准档 ≈ 320ms，减弱档 ≈ 248ms，关闭档 0。前进档拿它做「延迟淡化」的 delay。
     */
    fun holdMs(): Int {
        if (!motionEnabled()) return 0
        return roundUpToFrameStep(springSettleMs(zeta(), stiffness()))
    }

    /** 供文档 / 单测引用的标准档保持时长（= 标准档的 [holdMs]）。 */
    val HOLD_MS: Int get() = roundUpToFrameStep(springSettleMs(STANDARD_DAMPING_RATIO, STANDARD_STIFFNESS))

    /**
     * **起播门控**（ms）：换页后先等这么久，再让弹簧开始走。
     *
     * 门控存在的理由（真机探针，377 前）：一次切 Tab 的第一帧里，重组成 50–70ms、
     * 目标页首次绘制 20–200ms —— 这段时间如果和位移叠在一起，看到的就是「卡一下 → 猛地跳过去」。
     * 门控把这一帧挪到**位移开始之前**：那几帧屏幕上只有静止的旧页（新页还在侧边外），
     * 看不出任何差别；等首帧落地，弹簧从 0 开始走，第一段就是连续帧。
     *
     * 2026-11-30 从 33ms（2 帧）降到 **16ms（1 帧）**：用户反馈「点下去要愣 40~50ms 才开始动」，
     * 而慢帧日志里连点期间的帧没有超过 70ms 的（主段还是「下发」——那是缓冲，不是重组）。
     * 2 帧门控买到的那点首帧窗口，在这个包里已经换不回等值的观感：**门控本身是可见延迟**。
     * 减弱档不需要（它本来就是「少一点」），关闭档为 0。
     */
    const val GATE_MS = 16

    /** 起播门控；减弱 / 关闭档不需要等首帧（0）。 */
    fun gateMs(): Int = if (MotionRuntime.effective == MotionLevel.STANDARD) GATE_MS else 0
}

/**
 * 弹簧从 0 走到 1、包络落进 `epsilon` 以内所需的时间（ms）—— **解析解**，纯函数，可单测。
 *
 * 欠阻尼阶跃响应的包络是 `e^(-ζωt)/√(1-ζ²)`，令它 ≤ ε 解出
 * `t = -ln(ε·√(1-ζ²)) / (ζω)`，其中 `ω = √stiffness`。
 *
 * 这是**上界**（包络），不是最后一次穿越目标的时刻：用它做「旧页保持」是安全的
 * （旧页多留一会儿看不见，收早了会露底色）。`CoverMotionTest` 用数值积分对照这条公式。
 */
internal fun springSettleMs(
    zeta: Float,
    stiffness: Float,
    epsilon: Float = 0.005f,
): Int {
    require(zeta > 0f && zeta < 1f) { "只处理欠阻尼：$zeta" }
    require(stiffness > 0f) { "刚度必须为正：$stiffness" }
    val omega = sqrt(stiffness)
    val decay = zeta * omega
    val bound = epsilon * sqrt(1f - zeta * zeta)
    val seconds = -ln(bound) / decay
    return ceil(seconds * 1000.0).toInt()
}

/** 向上取整到 [CoverMotion] 的取整粒度（8ms），让 HOLD 落在整帧上。 */
private fun roundUpToFrameStep(ms: Int): Int = ((ms + 7) / 8) * 8

/**
 * 覆盖方向：`+1` 从右侧盖进来 / `-1` 从左侧 / `0` 两页**并列**（没有左右之分）。
 *
 * 抽成纯函数是为了能单测：方向写反（往右边的 Tab 切，页面却从左边进）是动效里最隐蔽的 bug ——
 * 动画照常播、也「挺好看」，只是每次切都跟手指方向相反，用久了觉得别扭却说不出哪不对。
 * 与 `pageDirection`（按层级）同一套符号约定，区别只在**判据**：这里比的是 Tab 的并列顺序。
 */
internal fun coverDirection(fromOrder: Int, toOrder: Int): Int = when {
    toOrder > fromOrder -> 1
    toOrder < fromOrder -> -1
    else -> 0
}

/**
 * 同级页面切换器：**保活 + 弹簧覆盖**（首页 ⇄ 消息）。
 *
 * ## 它和另外两个页面切换器怎么分工
 *
 * | 切换器 | 关系 | 动效 | 为什么 |
 * |--------|------|------|--------|
 * | [PageSwitcher] | 有层级（父 → 子） | 新页滑入 1/10 屏 + 淡入，旧页原地淡出 | 有前后关系，方向感是必须的 |
 * | [TabSwitcher] | 同级（多组 Tab） | fade-through（旧页淡净 → 新页淡进） | 同级没有前后关系，横向滑动会暗示错的层级 |
 * | 本组件 | 同级（**底部导航的 Tab 组**：主界面 2 枚、个人页 3 枚） | 新页**从侧面整页盖上来**（弹簧，过冲约 2%），旧页**一动不动**在下面 | 底部导航的每一枚都是「左右并列的一个世界」，覆盖比变淡更像「换了个世界」；旧页不动 = 屏幕上只有一个运动体 |
 *
 * 它**不是** [TabSwitcher] 的替代品：`order` 给出的是一维顺序（左 → 右），只适合**底部导航**那种
 * 「一枚 Tab 一个世界」的并列关系（主界面 2 枚、个人页 3 枚）；仓库页里那排 Tab
 * （代码 / Issues / PR / Actions…）仍是 [TabSwitcher] —— 它们是**同一页内的筛选**，平移会暗示层级。
 *
 * ## 形态：只有一页在动（这条是从抖动里换来的，别加第二页）
 *
 * 覆盖 = 新页从侧面平移进来、**旧页原地不动**（零位移、零缩放、零褪色），被盖住为止。
 * 于是任何一帧里都只有**一个**运动体，相对速度恒定，眼睛读到的就是「一页推过来」。
 *
 * 反例都在 `PageTransitions.kt` 的文件头里记着：两页同时动（旧页反向滑出）、位移期叠加缩放 / 视差，
 * 这几种都会让相对速度一直在变，用户的原话是「有种过度抖动感」。**整页位移期间不要再叠任何东西。**
 *
 * ## 首帧为什么必须「新建一个从 0 开始的 Animatable」
 *
 * 直觉写法是 `remember { Animatable(1f) }`，在 `LaunchedEffect` 里 `snapTo(0f)` 再 `animateTo(1f)`。
 * 那样**第一帧会先看到目标页在原位**（动画协程在下一帧的 trampoline 里才被调度），
 * 表现为「画面闪一下 → 跳回侧边 → 再滑进来」—— 16ms 的闪，在 120Hz 屏上很清楚。
 *
 * 这里改成 `remember(state) { Animatable(if (firstRun || interrupting) 1f else 0f) }`：
 * 状态一变就**换一个新对象**，它的初始值就是「还在侧边外」，所以换页那一帧画出来的位置天然正确，
 * 与协程什么时候被调度无关。两个例外直接给 1（= 已落定）：
 * 冷启动（`firstRun`）不播进场；**打断**（`interrupting`，见下节）不播位移。
 *
 * ## 被盖住的那一页什么时候停止绘制（以及**只有它**继续画）
 *
 * 覆盖期间它必须**继续画**（否则像被撕开一条缝，左侧会露出底色），落定后它完全被挡住，
 * 就要停止绘制（保活页的固有成本已经够高了）。
 *
 * 判据**精确到「这一页」而不是「所有没隐藏的层」** —— 后者在 3 枚 Tab（个人页）上会出事：
 * 不参与本次过渡的第三枚也会被画出来，而且层次由 `visited` 顺序决定，它可能盖住真正被盖住的那页
 * （表现为「切到动态时，底下闪了一下仓库」）。所以这里维护一个 [underlay]：
 *
 * | 来源 | 何时有效 | 为什么需要 |
 * |------|----------|------------|
 * | `switchFrom`（组合期：`previous != state`） | **换页那一帧** | 此刻动画协程还没跑，`running` 还是上一轮的 `null` |
 * | `running`（effect 维护：动画开始→结束） | 覆盖全程 | `previous` 在同一帧末尾就会被推进成新目的地 |
 *
 * 两者合起来：换页那一帧认 `switchFrom`，之后认 `running`，动画结束 `running` 归 `null`（停止绘制）。
 * 这一页是**绘制期判据**（`drawWithContent`），落定后不再付绘制代价。
 *
 * ## 覆盖进度为什么走 `graphicsLayer`
 *
 * `translationX` 只改这一层的变换矩阵：**不重新布局、不重新记录内容**，
 * 与用 `Modifier.offset { }` 每帧重新 place 整页不是一回事（那是页面级位移最贵的一笔）。
 *
 * ## 打断（连点底栏）：落定，不重播
 *
 * 旧实现在覆盖还没走完时又换目的地，会做两件**同时**发生的事：新的 Animatable 从 0 开始
 * （新页再从侧边滑进来），而被放弃的那一页在换页那一帧作为 `underlay` 被画在**零位移**处
 * （它原来在 40% 的位置上）—— 于是画面先「弹回去」再「重新滑进来」，连点几下就是来回抖。
 * 旧注释把这条记成「已知边界：快速折返」，用户 2026-11-30 的反馈是「底下导航栏点几下就一直抖、
 * 收不住」：不是边界，是主路径。
 *
 * 现在：**上一轮动画还没走完就换目的地 = 打断，直接落定**。
 * - 组合期：`interruptedHere = remember(state) { running != null }`（**只取换页那一帧的值**，
 *   见下面那段「为什么必须记住」），新页的初始进度给 1（当帧就在位）；
 * - 这一帧：`underlay` 强制为 `null`（被放弃的那页一帧都不画，不做「归位到 0」的位置跳变）；
 * - effect：`running = null` 后直接返回，不 `delay`、不 `animateTo`。
 *
 * 观感是**干脆的硬切**（一帧完成），而不是「滑一半 → 弹回 → 再滑」。为什么不做「反向收回」
 * （让进来的那页沿原路退出去）：那需要保留每一层自己的进度对象，并且两页同时运动 ——
 * 与「任何一帧只有一个运动体」直接冲突，而且打断可能发生在第 3 页（A→B→C），
 * 收回 B 之后 C 还是得从侧边进来。**连点时要的是「收得住」，不是「每一帧都优雅」。**
 *
 * ## 已知边界
 *
 * 1. **多枚 Tab 时的「谁在下面」**：由 `running` / `switchFrom` 精确到那一页（见「停止绘制」一节），
 *    不靠「所有未隐藏的层都画」。这条在 3 枚 Tab 上必须成立，否则会看到「第三页闪一下」；
 * 2. **过冲**：标准档仍有 0.3% 屏宽（1264px 上约 4px）。两页的背景都是 `Primer.BackgroundPrimary`、
 *    容器底色也是它，缝里是同色，所以看不见内容闪动；但如果将来某一页不再铺满底色，这条缝会露馅。
 *    想要「一点都不过冲」用运行时的减弱档（ζ=0.95）。
 *
 * ## 与 [TabSwitcher] 相同的三条契约（少一条就会出 bug）
 *
 * 1. **保活**：访问过的页面留在组合树里（切回零重建），`rememberSaveableStateHolder`
 *    只负责进程被杀后的恢复 —— 两者解决的不是同一个问题，不能互相替代；
 * 2. **下发 [LocalPageActive]**：只有当前页是 `true`。退场中的旧页必须放手，
 *    否则它会吃掉紧接着的返回键（详见 [pageIsCurrent]）；
 * 3. **`order` 必须稳定且唯一**：它同时承担「方向」和「谁先谁后」，两页给同一个数就没有方向。
 * 4. **非当前层要摘掉交互**：保活让每一层都留在组合树里，于是隐藏层也在命中测试 / 无障碍树 /
 *    焦点遍历里。只跳过绘制是不够的（issue #3 P1-9），`CoverLayer` 与 `KeepAliveTab` 都过同一个
 *    [hiddenLayerIsolation]。覆盖期间被盖住的那一页同样放手。
 *
 * @param state 当前目的地（枚举 / data class 等可比较值）
 * @param order 目的地的**并列顺序**（小 = 左，大 = 右）。方向完全由它决定，页面自己不需要知道「我在哪」。
 * @param contentKey 内容身份（默认就是 `state` 本身）；带 payload 的路由传 `{ it::class }` 之类，
 *   免得同页刷新白播一次覆盖。
 */
@Composable
fun <S : Any> SpringCoverSwitcher(
    state: S,
    order: (S) -> Int,
    modifier: Modifier = Modifier,
    label: String = "cover",
    contentKey: (S) -> Any? = { it },
    content: @Composable (S) -> Unit,
) {
    // 保活集合：组合期直接算新值（值相等时原地返回同一实例，不触发多余重组）
    var visited by remember { mutableStateOf(keepAliveVisited(emptyList<S>(), state)) }
    visited = keepAliveVisited(visited, state)

    val stateHolder = rememberSaveableStateHolder()

    /**
     * 共享运行态（**实例不变**，见 [CoverRun]）：方向在**绘制期**被读，
     * 所以这里晚一帧写进去也不会有任何可见像素问题 —— 换页那一帧目标页还在侧边外，看不见。
     */
    val run = remember { CoverRun() }

    /** 上一格目的地（由下面的 effect 推进，只在 effect 里读：算方向、认被覆盖页）。 */
    var previous by remember { mutableStateOf(state) }

    /** 本次覆盖里**被盖住的那一页**（effect 维护：动画开始置上、结束清空）。 */
    var running by remember { mutableStateOf<S?>(null) }

    // 冷启动不播进场：第一次组合时进度直接是「已落定」（见类注释「首帧」一节）。
    var firstRun by remember { mutableStateOf(true) }

    /**
     * 换到这一格时，上一轮覆盖是不是还在播（连点底栏）。
     *
     * **必须按 `state` 记住**，不能每次重组都现读 [running]：effect 一开始就把 `running` 置成
     * 「被盖住的那一页」，现读的话**动画第一帧就会把自己判成「打断」**，于是旧页提前停画、
     * 新页还在侧边外 —— 整屏空白。按 `state` 记忆之后，这个判据只在「换页那一帧」取一次值
     * （那一刻 `running` 还是上一轮的；被打断时它的清理语句不会执行），之后整轮不变。
     */
    val interruptedHere = remember(state) { running != null }

    val enter = remember(state) {
        Animatable(if (firstRun || interruptedHere) 1f else 0f)
    }

    /**
     * 被盖住的那一页：换页那一帧 `previous` 还没被 effect 推进，所以它天然就是「刚才那页」；
     * 之后 effect 把 `previous` 推成新目的地，改由 [running] 记着（见类注释「停止绘制」一节）。
     * 打断时一帧都不画 —— 新页当帧已经落定，再画旧页只会闪一下错的页。
     */
    val switchFrom: S? = if (previous != state) previous else null
    val underlay: S? = if (interruptedHere) null else running ?: switchFrom

    LaunchedEffect(state) {
        if (firstRun) {
            firstRun = false
            return@LaunchedEffect
        }
        val from = previous
        previous = state
        // 一轮之内切回原页（A→B→A 打断在 effect 之前）：没有新的一次覆盖，进度直接归位，
        // 否则 `remember(state)` 新建的 Animatable 会停在 0，当前页被推到屏幕外 —— 整屏空白。
        if (from == state) {
            enter.snapTo(1f)
            running = null
            return@LaunchedEffect
        }
        // 打断（上一轮还在播就换了目的地）：直接落定，不重新从侧边滑一遍（见类注释「打断」）
        if (interruptedHere) {
            running = null
            return@LaunchedEffect
        }
        run.dir = coverDirection(order(from), order(state))
        running = from
        // 起播门控：把目标页首帧的组合 / 首次绘制挪到位移开始之前（见 CoverMotion.GATE_MS）
        delay(CoverMotion.gateMs().toLong())
        // 弹簧从「侧边外」走到「落定」；打断已在上面 return，走到这里一定是完整的一轮
        enter.animateTo(1f, CoverMotion.spec())
        running = null
    }

    // 内容 lambda 是最新值（`rememberUpdatedState`）：页面 lambda 由调用方每次重组重建，
    // 直接当 key 会让**所有层**跟着重建（见 CoverLayer 的「参数必须稳定」一节）。
    val latestContent = rememberUpdatedState(content)

    // 位移会把整页推到容器外：裁掉，免得它画到内容区之外（例如悬浮导航栏那条带子上）
    Box(modifier = modifier.fillMaxSize().clipToBounds()) {
        visited.forEach { target ->
            key(contentKey(target) ?: target, label) {
                stateHolder.SaveableStateProvider(target) {
                    // 只有与「当前目标状态」相等的那一格是当前页；被盖住的那一页必须放手（见 pageIsCurrent）
                    val active = pageIsCurrent(target, state)
                    // 每格一条**稳定**的内容 lambda（只在 target 变化时重建）：未参与本次切换的层
                    // 因此参数全等，Compose 会整层跳过 —— 真机实测这能把切 Tab 的重组从 ~190ms 打下来。
                    val layerContent: @Composable () -> Unit =
                        remember(target) { { latestContent.value(target) } }
                    val activeState = rememberPageActiveState(active)
                    CoverLayer(
                        active = active,
                        activeState = activeState,
                        run = run,
                        // 只有当前页需要动画值；其余层恒 null ⇒ 参数不变 ⇒ 可跳过重组
                        enter = if (active) enter else null,
                        // 只有当前页与被它盖住的那一页参与绘制；其余保活层原地不动、也不画
                        visible = underlay == target,
                    ) {
                        CompositionLocalProvider(
                            LocalPageActive provides active,
                            LocalPageActiveState provides activeState,
                        ) {
                            layerContent()
                        }
                    }
                }
            }
        }
    }
}

/**
 * 切换的**共享运行态**：整个切换器只有这一个实例（引用永不改变）。
 *
 * ## 为什么不是普通参数
 *
 * 覆盖过渡下**所有保活层都在同一棵树里**，任何「每换一页就变」的参数都会让每一层重组 ——
 * 而层一重组，页面内容也跟着重组（页面函数的参数里有 `List` 等不稳定类型，本身不可跳过）。
 * 真机实测（`review/log-2026-11-29-perf.md`）：个人页切一次 Tab 有 **191.5ms 花在「动画」段
 * （= 重组）**，而旧淡化档同一操作只要 9~15ms。方向和「谁在下面」都是**绘制期才会被读**的量，
 * 没有理由让它们进参数表。
 *
 * `@Stable` 是对 Compose 的承诺：这个类**永远换实例**才需要重组 —— 本文件只 `remember { CoverRun() }`
 * 一次，之后只改里面的值（值本身是 `mutableStateOf` / `mutableIntStateOf`，绘制期读会自动失效）。
 */
@Stable
private class CoverRun {
    /** 覆盖方向：`+1` 从右侧盖进来 / `-1` 从左侧。 */
    var dir by mutableIntStateOf(1)
}

/**
 * 保活的一层：**当前页**按覆盖进度平移，其余层原地不动、只在覆盖进行中继续绘制。
 *
 * 三层顺序不能换：
 * 1. [zIndex] 让**当前页**压在旧页上面 —— `visited` 的次序是访问次序，
 *    从「消息」切回「首页」时首页在列表前面（先画），没有 zIndex 就会被旧页盖住；
 * 2. [graphicsLayer] 里读进度：只失效**绘制**，不触发每帧重组（`PageTransitions.kt` 的约定）；
 * 3. [drawWithContent] 的判据见 [SpringCoverSwitcher] 的「停止绘制」一节：
 *    **只有当前页与 [visible] 那一页**参与绘制。
 *
 * ## 参数必须稳定（这条是实测出来的，不是洁癖）
 *
 * 未参与本次切换的层要能被 Compose **整层跳过**，前提是它的参数**全部相等**。所以：
 *
 * | 参数 | 怎么保证稳定 |
 * |------|--------------|
 * | [run] | 切换器里 `remember` 一次的同一实例（`@Stable`），方向在绘制期读 |
 * | [enter] | 只有当前页拿得到（其余恒 `null`）—— 换页时它本来就要重组 |
 * | [visible] | 只在「被盖住的那一页」上变；第三层恒 `false` |
 * | [content] | 调用方每条一套 `remember(target)`，不是每次重组新建的 lambda |
 *
 * 少任何一条，切一次 Tab 就会把**所有**保活页重组一遍。反例见 `review/log-2026-11-29-perf.md`：
 * 第一版把 `enter`（每页新建的 `Animatable`）和 `dir` 当普通参数下发，真机上切回「概览」那帧
 * 有 191.5ms 全在重组段（旧淡化档只要 9~15ms）。
 */
@Composable
private fun CoverLayer(
    active: Boolean,
    activeState: State<Boolean>,
    run: CoverRun,
    enter: Animatable<Float, AnimationVector1D>?,
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(if (active) 1f else 0f)
            .graphicsLayer {
                // 只有「盖上来」的那一页动；被覆盖的一页零位移（见类注释「只有一页在动」）
                if (active && enter != null) translationX = (1f - enter.value) * run.dir * size.width
            }
            .drawWithContent {
                if (active || visible) drawContent()
            }
            // 与 [TabSwitcher] 的保活层同一条纪律：非当前层在语义 / 指针 / 焦点上都不存在。
            // 覆盖期间被盖住的那一页（visible = true）也在此列 —— 它已经在退场，不该再接受新的点按。
            .hiddenLayerIsolation(isCurrent = active),
    ) {
        content()
    }
}
