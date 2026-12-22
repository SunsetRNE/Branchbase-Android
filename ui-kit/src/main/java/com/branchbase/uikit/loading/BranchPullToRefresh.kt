/*
 * 分支字形下拉刷新：**把列表推开**，而不是盖在列表上。
 *
 * ## 为什么不用 Material 3 的 `PullToRefreshBox`
 *
 * 1.4.0 的 `PullToRefreshBox` 有两处与「跟手」相悖的地方（2026-12-22 真机录屏逐帧核对）：
 *
 * - 指示器是**盖在内容上面的浮层**（`IndicatorBox` 按 `distanceFraction` 平移），拉到阈值时正好压在列表第一行上；
 * - `distanceFraction` 是一个 `Animatable`：只有手指**往下**拉时才在协程里 `snapTo`，手指往回推时不更新；
 *   刷新开关一变又被 `animateTo` 抢着改 —— 表现为「回推时指示器不跟着退，松手后自己上下跳」。
 *
 * 所以手势、位置与阶段都在这里自己算：间隙高度是一个**同步**的状态值，手指怎么走它就怎么走。
 *
 * ## 画面
 *
 * 间隙从顶栏下沿长出来，列表整体被它**向下推**；指示器贴在间隙底边（列表顶边上方 20dp），
 * 跟着列表一起移动 —— 往回推时原路退回，不覆盖任何一行。
 *
 * | 阶段 | 判据 | 画面 |
 * |---|---|---|
 * | 下拉 | 手指在拉，间隙 0 → 88dp | 点亮段跟着手指从基点长向分支端点 |
 * | 越阈值 | 间隙到 88dp | 分支端点放一次环 —— 可以松手了 |
 * | 松手 | 手指离开 | 过阈值：间隙收到 72dp 停住并触发刷新；没过：原路收回 |
 * | 刷新 | [BranchPullToRefresh] 的 `isRefreshing` | 光点带拖尾沿分支循环走（1.6s 一圈） |
 *
 * 阈值 88dp / 保持 72dp / 指示盒 40dp / 字形 28dp 取自 FlClash 的 `sliver_refresh.dart`（录屏实测一致）。
 *
 * 信息性动画：刷新态不随动效档位关闭 —— 与转圈同类，关掉会让「正在加载」读成「卡死」。
 */
package com.branchbase.uikit.loading

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.branchbase.theme.Primer
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt

// ───────────────────────── 尺寸与节奏 ─────────────────────────

/** 下拉刷新的默认尺寸（dp）。 */
object BranchRefreshDefaults {
    /** 拉开到这么高就触发刷新；也是手指能把间隙拉到的最大高度。 */
    val Threshold: Dp = 88.dp

    /** 刷新期间间隙停在这个高度。 */
    val HoldExtent: Dp = 72.dp

    /** 指示盒的边长（字形居中，盒底贴着列表顶边）。 */
    val IndicatorBoxSize: Dp = 40.dp

    /** 字形边长。 */
    val GlyphSize: Dp = 28.dp
}

/** 间隙收起 / 收到保持高度的时长（毫秒）。 */
private const val SETTLE_MS = 200

/** 间隙很浅时收起的最短时长（毫秒）—— 按时长与距离成比例缩短，不让 2dp 的间隙也慢慢收。 */
private const val MIN_SETTLE_MS = 60

/** 越阈值那一刻分支端点放环的时长（毫秒）。 */
private const val ARMED_RING_MS = 320

/** 松手后整条路径从「全亮」退回底描边的时长（毫秒）。 */
private const val LIT_FADE_MS = 240

/**
 * 松手越阈值后，调用方这么久之内没把 `isRefreshing` 置真就当作没触发（毫秒）。
 *
 * 正常调用方在 `onRefresh` 里当帧就置真；这是给「忘了置」的兜底，免得间隙永远停在保持高度。
 */
private const val ARMED_TIMEOUT_MS = 1000

/** 间隙刚冒头时指示器的淡入区间（占阈值的比例）—— 不让字形底端在顶栏下沿露出一小截弧。 */
private const val INDICATOR_FADE_FRACTION = 0.3f

// ───────────────────────── 阶段 ─────────────────────────

/** 下拉刷新的阶段：指示器画什么由它决定。 */
enum class BranchRefreshPhase {
    /** 间隙为 0，什么都不画。 */
    Hidden,

    /** 手指在拉：点亮段跟手。 */
    Pulling,

    /** 越阈值并松手、正在等调用方确认刷新：间隙收到保持高度，字形全亮。 */
    Armed,

    /** 刷新中（或刚结束、间隙还在收回）：光点沿分支循环。 */
    Refreshing,

    /** 没到阈值就松手：间隙原路收回，字形停在松手那一刻。 */
    Settling,
}

// ───────────────────────── 状态 ─────────────────────────

/**
 * 下拉刷新的状态：间隙高度、阶段与三段动画（环 / 循环 / 全亮退回）。
 *
 * 间隙高度只有两个来源：手指拖动时是 [dragPx]（同步，1:1 跟手），其余时间是 [settle]（收起 / 保持的动画）。
 * 读它用 [pullPx]；阶段用 [phase]。
 */
@Stable
class BranchPullToRefreshState internal constructor(
    internal val thresholdPx: Float,
    internal val holdPx: Float,
) {
    /** 手指拖动期间的间隙高度（px）。 */
    internal var dragPx by mutableFloatStateOf(0f)
        private set

    /** 手指是否正按着间隙。 */
    internal var dragging by mutableStateOf(false)
        private set

    /** 调用方给的刷新开关（由 [BranchPullToRefresh] 同步）。 */
    internal var refreshing by mutableStateOf(false)

    /** 已越阈值松手、正在等调用方把 `isRefreshing` 置真。 */
    internal var armed by mutableStateOf(false)

    /** 循环动画是否在跑（刷新中，或刷新刚结束、间隙还在收回）。 */
    internal var looping by mutableStateOf(false)

    /** 每次越阈值 +1，用来重放那一次环。 */
    internal var ringKey by mutableIntStateOf(0)
        private set

    /** 松手那一刻的下拉进度：收起时字形停在原地，不跟着间隙变短。 */
    internal var held by mutableFloatStateOf(0f)
        private set

    /** 非拖动期间的间隙高度：收起 / 保持由它动画。 */
    internal val settle = Animatable(0f)

    /** 越阈值那一次环的进度（0..1）。 */
    internal val ring = Animatable(0f)

    /** 刷新循环里光点的位置（0..1）。 */
    internal val loop = Animatable(0f)

    /** 刷新第一帧「全亮」的残留量（1 → 0）。 */
    internal val litFade = Animatable(0f)

    /** 间隙高度（px）：列表被向下推多少。 */
    val pullPx: Float get() = if (dragging) dragPx else settle.value

    /** 下拉进度：间隙 ÷ 阈值，0..1。 */
    val fraction: Float get() = (pullPx / thresholdPx).coerceIn(0f, 1f)

    /** 当前阶段。 */
    val phase: BranchRefreshPhase
        get() = when {
            dragging -> if (dragPx > 0f) BranchRefreshPhase.Pulling else BranchRefreshPhase.Hidden
            refreshing || looping -> BranchRefreshPhase.Refreshing
            armed -> BranchRefreshPhase.Armed
            pullPx > 0f -> BranchRefreshPhase.Settling
            else -> BranchRefreshPhase.Hidden
        }

    /**
     * 手指下拉：间隙 1:1 跟手，到阈值封顶。
     *
     * @return 这次是否刚好越过阈值（由调用方放环）。
     */
    internal fun pullDown(delta: Float): Boolean {
        if (refreshing || delta <= 0f) return false
        if (!dragging) {
            // 从当前间隙接着拉（收起动画进行到一半时抓住它）
            dragging = true
            dragPx = settle.value.coerceIn(0f, thresholdPx)
            armed = false
            looping = false
        }
        val before = dragPx
        dragPx = (before + delta).coerceAtMost(thresholdPx)
        return before < thresholdPx && dragPx >= thresholdPx
    }

    /** 越阈值那一刻放一次环。 */
    internal fun fireRing() {
        ringKey++
    }

    /**
     * 手指往回推：间隙 1:1 收回，到 0 为止。
     *
     * @return 吃掉的距离（px）；间隙已经为 0 时是 0（剩下的交给列表自己滚）。
     */
    internal fun pullBack(delta: Float): Float {
        if (refreshing || !dragging || delta <= 0f) return 0f
        val consumed = min(delta, dragPx)
        dragPx -= consumed
        return consumed
    }

    /**
     * 松手：把间隙交给收起 / 保持。
     *
     * @return 是否越阈值（越了就该触发刷新）。
     */
    internal suspend fun release(): Boolean {
        if (!dragging) return false
        val px = dragPx
        settle.snapTo(px)
        held = (px / thresholdPx).coerceIn(0f, 1f)
        dragging = false
        return px >= thresholdPx
    }
}

@Composable
fun rememberBranchPullToRefreshState(
    threshold: Dp = BranchRefreshDefaults.Threshold,
    holdExtent: Dp = BranchRefreshDefaults.HoldExtent,
): BranchPullToRefreshState {
    val density = LocalDensity.current
    return remember(density, threshold, holdExtent) {
        BranchPullToRefreshState(with(density) { threshold.toPx() }, with(density) { holdExtent.toPx() })
    }
}

// ───────────────────────── 绘制状态（纯函数） ─────────────────────────

/**
 * 某个阶段下字形该画成什么样。
 *
 * @param phase 阶段。
 * @param pull 下拉进度（0..1）。
 * @param ring 越阈值那一次环的进度（0..1）。
 * @param loop 刷新循环里光点的位置（0..1）。
 * @param litFade 刷新第一帧「全亮」的残留量（1 → 0）。
 * @param held 松手那一刻的下拉进度（[BranchRefreshPhase.Settling] 用）。
 */
fun branchRefreshPaint(
    phase: BranchRefreshPhase,
    pull: Float,
    ring: Float = 0f,
    loop: Float = 0f,
    litFade: Float = 0f,
    held: Float = pull,
): GlyphPaint = when (phase) {
    BranchRefreshPhase.Hidden -> pullPaint(0f)
    BranchRefreshPhase.Pulling -> pullPaint(pull, ring)
    BranchRefreshPhase.Armed -> pullPaint(1f, ring)
    BranchRefreshPhase.Refreshing ->
        waitingPaint(loop, baseAlpha = WAITING_BASE_ALPHA + (1f - WAITING_BASE_ALPHA) * litFade.coerceIn(0f, 1f))
    BranchRefreshPhase.Settling -> pullPaint(held)
}

// ───────────────────────── 容器 ─────────────────────────

/**
 * 指示盒在间隙窗口里的纵向平移（px，相对窗口顶沿）。
 *
 * 盒底贴间隙底边（= 列表顶边）：间隙为 0 时整只盒在窗口上方、被裁掉；间隙不小于盒高时整只露出。
 * 窗口高一个阈值，所以间隙拉满时盒底仍在窗口内。
 *
 * 2026-12-22 出过一次错：盒底对齐窗口底沿时平移量误用了盒高而不是窗口高，整只盒低了 48dp、盖在首行标题上。
 */
internal fun indicatorOffset(pullPx: Float, boxPx: Float): Float = pullPx - boxPx

/**
 * 下拉刷新容器：把 [content] 向下推开，在腾出的间隙里画 [indicator]。
 *
 * 手势走嵌套滚动：列表在顶部吃不完的下拉量 1:1 变成间隙，回推时 1:1 收回；到阈值封顶。
 * 松手时过阈值触发 [onRefresh] 并把间隙收到保持高度，否则原路收回；[isRefreshing] 为真期间间隙停在保持高度。
 * [isRefreshing] 也可以不经手势直接置真（后台回源这类「部分页面加载」），画面与下拉刷新一致。
 *
 * @param state 状态；与 [rememberBranchPullToRefreshState] 的尺寸配套。
 * @param enabled 关掉后不再响应下拉。
 * @param indicatorInset 顶栏这类盖在内容上面的层有多高：指示器从它下沿长出来，不钻到它下面。
 * @param indicator 画在间隙里的指示器（盒底贴着列表顶边）。
 */
@Composable
fun BranchPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    state: BranchPullToRefreshState = rememberBranchPullToRefreshState(),
    enabled: Boolean = true,
    indicatorInset: Dp = 0.dp,
    indicator: @Composable BoxScope.() -> Unit = { BranchRefreshIndicator(state) },
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val insetPx = with(density) { indicatorInset.toPx() }
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    val currentEnabled by rememberUpdatedState(enabled)

    SideEffect { state.refreshing = isRefreshing }

    // 刷新开始：拖到一半的那一下就地结束；循环跑起来。松手触发的从「全亮」退回底描边，直接置真的没有这一段。
    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) return@LaunchedEffect
        state.release()
        val fromArmed = state.armed
        state.armed = false
        state.looping = true
        state.litFade.snapTo(if (fromArmed) 1f else 0f)
        state.litFade.animateTo(0f, tween(LIT_FADE_MS, easing = LinearEasing))
    }

    // 手指离开后的间隙：保持或收起。拖动期间不动画（手指说了算）。
    LaunchedEffect(state.dragging, isRefreshing, state.armed) {
        if (state.dragging) return@LaunchedEffect
        if (isRefreshing || state.armed) {
            state.settle.animateTo(state.holdPx, tween(SETTLE_MS, easing = LinearOutSlowInEasing))
        } else {
            val from = state.settle.value
            if (from > 0f) {
                val ms = (SETTLE_MS * from / state.holdPx).roundToInt().coerceIn(MIN_SETTLE_MS, SETTLE_MS)
                state.settle.animateTo(0f, tween(ms, easing = FastOutSlowInEasing))
            }
            state.looping = false
        }
    }

    // 越阈值松手后调用方一直没确认：当作没触发，收起。
    LaunchedEffect(state.armed) {
        if (state.armed) {
            delay(ARMED_TIMEOUT_MS.toLong())
            state.armed = false
        }
    }

    LaunchedEffect(state.looping) {
        if (!state.looping) return@LaunchedEffect
        state.loop.snapTo(0f)
        while (true) {
            state.loop.animateTo(1f, tween(WAITING_LOOP_MS, easing = LinearEasing))
            state.loop.snapTo(0f)
        }
    }

    LaunchedEffect(state.ringKey) {
        if (state.ringKey == 0) return@LaunchedEffect
        state.ring.snapTo(0f)
        state.ring.animateTo(1f, tween(ARMED_RING_MS, easing = LinearEasing))
    }

    val connection = remember(state) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!currentEnabled || source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
                // 手指往回推：先把间隙收完，收完剩下的才轮到列表自己滚。
                return Offset(0f, -state.pullBack(-available.y))
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!currentEnabled || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                // 列表在顶部吃不完的下拉量 → 间隙。整段都算下拉，不漏给更外层。
                if (state.pullDown(available.y)) state.fireRing()
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!currentEnabled || !state.dragging) return Velocity.Zero
                val px = state.dragPx
                val passed = state.release()
                if (px <= 0f) return Velocity.Zero
                if (passed) {
                    state.armed = true
                    currentOnRefresh()
                }
                // 间隙没收完之前，列表不该跟着惯性滚。
                return available
            }
        }
    }

    Box(modifier.nestedScroll(connection)) {
        // 列表整体被间隙向下推（只平移绘制，不重新布局）。
        Box(Modifier.graphicsLayer { translationY = state.pullPx }) { content() }

        // 指示器的可见范围：[inset, inset + 阈值]。高出 inset 的部分（间隙还浅时）被裁掉，不会盖到顶栏上。
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .height(with(density) { state.thresholdPx.toDp() })
                .graphicsLayer {
                    translationY = insetPx
                    clip = true
                },
        ) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .size(BranchRefreshDefaults.IndicatorBoxSize)
                    .graphicsLayer {
                        // 盒顶对齐窗口顶沿再平移：盒底 = 间隙底边（= 列表顶边），随间隙 1:1 上下。
                        translationY = indicatorOffset(state.pullPx, size.height)
                        alpha = (state.pullPx / (state.thresholdPx * INDICATOR_FADE_FRACTION)).coerceIn(0f, 1f)
                    },
                contentAlignment = Alignment.Center,
            ) {
                indicator()
            }
        }
    }
}

// ───────────────────────── 指示器 ─────────────────────────

/**
 * 间隙里的分支字形指示器：[BranchPullToRefresh] 的默认 `indicator`。
 *
 * 画什么全由 [BranchPullToRefreshState.phase] 经 [branchRefreshPaint] 算出来，这里不含任何动画逻辑。
 *
 * @param label 读屏播报的名字；不传就不加语义。
 */
@Composable
fun BranchRefreshIndicator(
    state: BranchPullToRefreshState,
    modifier: Modifier = Modifier,
    size: Dp = BranchRefreshDefaults.GlyphSize,
    color: Color = Primer.IconPrimary,
    label: String? = null,
) {
    BranchGlyph(
        size = size,
        color = color,
        modifier = modifier.semantics { if (label != null) contentDescription = label },
    ) {
        branchRefreshPaint(
            phase = state.phase,
            pull = state.fraction,
            ring = state.ring.value,
            loop = state.loop.value,
            litFade = state.litFade.value,
            held = state.held,
        )
    }
}
