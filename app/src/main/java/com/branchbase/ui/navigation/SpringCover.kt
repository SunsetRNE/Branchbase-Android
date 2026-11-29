package com.branchbase.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex

/**
 * 「弹簧覆盖」过渡的时间轴规格（页面级，**只给 [SpringCoverSwitcher] 用**）。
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
 * | 参数 | 值 | 含义 |
 * |------|-----|------|
 * | [DAMPING_RATIO] | 0.78 | 欠阻尼，过冲约 **2%** 屏宽（exp(-πζ/√(1-ζ²)) ≈ 0.02） |
 * | [STIFFNESS] | 230 | 自然频率 ≈ 15.2 rad/s，约 **390ms** 落定（4.6/(ζω)） |
 *
 * 2% 屏宽在 400dp 宽的机器上是 8dp —— 正好是「能看出来它弹了一下、但不会觉得在晃」的量。
 * **不要**直接抄 `ElementMotion.PANEL_SPRING_ZETA`（0.40）：那个过冲约 25%、行程只有几十 dp，
 * 用在**整页**上就是「页面冲过头再飞回来」，而整页位移期间每一帧都在重排屏幕上的全部内容。
 *
 * ## 调参只有一个方向
 *
 * - **想更弹**：降 ζ（0.7 → 约 4.6%，0.6 → 约 9%）。ζ < 0.7 时过冲会开始露出底页的边；
 * - **想更慢**：降刚度（230 → 190 约 430ms）—— 弹簧的时长 ∝ 1/√刚度，ζ 不变则过冲比例不变，
 *   只是整段被拉长；
 * - **想更快 / 更稳**：升刚度（230 → 420 约 290ms）或把 ζ 抬到 0.9 以上（过冲 < 0.2%，等于没有）；
 * - 改完必须真机看一遍：**这个组件的抖动来源不是曲线，是「整页每帧重排」的帧预算**，
 *   参数再好看，一次 20ms 的掉帧也会把弹性读成卡顿。
 */
object CoverMotion {

    /** 阻尼比 ζ（< 1 = 过冲，见文件头）。 */
    const val DAMPING_RATIO = 0.78f

    /** 刚度（Compose 的 stiffness 单位）。 */
    const val STIFFNESS = 230f

    /** 覆盖进度的弹簧规格（0 = 完全在侧边外，1 = 已落定）。 */
    fun spec(): SpringSpec<Float> = spring(dampingRatio = DAMPING_RATIO, stiffness = STIFFNESS)
}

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
 * | 本组件 | 同级（**只有两枚顶层 Tab**） | 新页**从侧面整页盖上来**（弹簧，过冲约 2%），旧页**一动不动**在下面 | 两枚 Tab 是左右并列的「两个世界」，覆盖比变淡更像「换了个世界」；旧页不动 = 屏幕上只有一个运动体 |
 *
 * 它**不是** [TabSwitcher] 的替代品：`order` 给出的是一维顺序（左 → 右），
 * 适合「两三个并列的顶层 Tab」；仓库页 / 个人页里那种「一排 Tab 但更希望零位移」的场景仍用 [TabSwitcher]。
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
 * 这里改成 `remember(state) { Animatable(if (firstRun) 1f else 0f) }`：状态一变就**换一个新对象**，
 * 它的初始值就是「还在侧边外」，所以换页那一帧画出来的位置天然正确，与协程什么时候被调度无关。
 * 冷启动例外（`firstRun`）：首帧不该播一次进场，那时进度直接给 1。
 *
 * ## 被盖住的那一页什么时候停止绘制
 *
 * 覆盖期间它必须**继续画**（否则像被撕开一条缝，左侧会露出底色），落定后它完全被挡住，
 * 就要停止绘制（保活页的固有成本已经够高了）。判据是**覆盖进度本身**：
 * `enter.isRunning || enter.value < 1f` —— 弹簧值精确收敛到 1，所以落定后判据自然为假，
 * 不需要「动画结束回调 → 再切一个 boolean」那条更脆的链路。这两个值都在**绘制期**读，不触发重组。
 *
 * ## 覆盖进度为什么走 `graphicsLayer`
 *
 * `translationX` 只改这一层的变换矩阵：**不重新布局、不重新记录内容**，
 * 与用 `Modifier.offset { }` 每帧重新 place 整页不是一回事（那是页面级位移最贵的一笔）。
 *
 * ## 已知边界（都是显式取舍，不是待修）
 *
 * 1. **快速折返**（覆盖还没落定就切回）：新的一次覆盖会从侧边重新开始，被放弃的那一页
 *    当帧归位到 0。观感是「页面弹回去了」，会有一次位置跳变 —— 要消掉它就得让两页同时运动
 *    （旧页滑回去 + 新页滑进来），那正是上面刚否掉的东西。多数用户不会在 300ms 内连点两次；
 * 2. **只用于两页之间**：绘制判据只看进度，**分不清「哪一页在下面」**。两页时未隐藏的
 *    只会有一层，所以恰好正确；三页以上时，另一枚不参与本次过渡的保活层也会被画出来，
 *    而且它可能盖在真正的那一层上面（层次由 `visited` 次序决定）。当前只有首页 / 消息两枚
 *    顶层 Tab，为 N=3 加一层「谁在下面」的共享状态不值得 —— 真要扩，先改判据再改调用点；
 * 3. **过冲那 2%**：动画末段新页会略微盖过头，右侧露出 8dp 左右的缝。两页的背景都是
 *    `Primer.BackgroundPrimary`、容器底色也是它，缝里是同色，所以看不见内容闪动 ——
 *    但如果将来某一页不再铺满底色，这条缝就会露馅。
 *
 * ## 与 [TabSwitcher] 相同的三条契约（少一条就会出 bug）
 *
 * 1. **保活**：访问过的页面留在组合树里（切回零重建），`rememberSaveableStateHolder`
 *    只负责进程被杀后的恢复 —— 两者解决的不是同一个问题，不能互相替代；
 * 2. **下发 [LocalPageActive]**：只有当前页是 `true`。退场中的旧页必须放手，
 *    否则它会吃掉紧接着的返回键（详见 [pageIsCurrent]）；
 * 3. **`order` 必须稳定且唯一**：它同时承担「方向」和「谁先谁后」，两页给同一个数就没有方向。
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

    // 冷启动不播进场：第一次组合时进度直接是「已落定」（见类注释「首帧」一节）
    var firstRun by remember { mutableStateOf(true) }
    val enter = remember(state) { Animatable(if (firstRun) 1f else 0f) }

    /**
     * 覆盖方向（`+1` 从右 / `-1` 从左）。只在**绘制期**被读（见 [CoverLayer]），
     * 所以这里晚一帧写进去也不会有任何可见像素问题 —— 换页那一帧目标页还在侧边外，看不见。
     */
    var dir by remember { mutableIntStateOf(1) }
    var previous by remember { mutableStateOf(state) }

    LaunchedEffect(state) {
        val from = previous
        previous = state
        if (firstRun) {
            firstRun = false
            return@LaunchedEffect
        }
        dir = coverDirection(order(from), order(state))
        // 弹簧从「侧边外」走到「落定」；打断时（快速折返）新的 Animatable 已由 remember(state) 建好
        enter.animateTo(1f, CoverMotion.spec())
    }

    // 位移会把整页推到容器外：裁掉，免得它画到内容区之外（例如悬浮导航栏那条带子上）
    Box(modifier = modifier.fillMaxSize().clipToBounds()) {
        visited.forEach { target ->
            key(contentKey(target) ?: target, label) {
                stateHolder.SaveableStateProvider(target) {
                    // 只有与「当前目标状态」相等的那一格是当前页；被盖住的那一页必须放手（见 pageIsCurrent）
                    val active = pageIsCurrent(target, state)
                    CoverLayer(
                        active = active,
                        enter = enter,
                        dir = dir,
                    ) {
                        CompositionLocalProvider(LocalPageActive provides active) {
                            content(target)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 保活的一层：**当前页**按覆盖进度平移，其余层原地不动、只在覆盖进行中继续绘制。
 *
 * 三层顺序不能换：
 * 1. [zIndex] 让**当前页**压在旧页上面 —— `visited` 的次序是访问次序，
 *    从「消息」切回「首页」时首页在列表前面（先画），没有 zIndex 就会被旧页盖住；
 * 2. [graphicsLayer] 里读进度：只失效**绘制**，不触发每帧重组（`PageTransitions.kt` 的约定）；
 * 3. [drawWithContent] 的判据见 [SpringCoverSwitcher] 的「停止绘制」一节。
 */
@Composable
private fun CoverLayer(
    active: Boolean,
    enter: Animatable<Float, AnimationVector1D>,
    dir: Int,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(if (active) 1f else 0f)
            .graphicsLayer {
                // 只有「盖上来」的那一页动；被覆盖的一页零位移（见类注释「只有一页在动」）
                if (active) translationX = (1f - enter.value) * dir * size.width
            }
            .drawWithContent {
                if (active || enter.isRunning || enter.value < 1f) drawContent()
            },
    ) {
        content()
    }
}
