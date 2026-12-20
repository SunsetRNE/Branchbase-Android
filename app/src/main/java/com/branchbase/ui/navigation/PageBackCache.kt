package com.branchbase.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.branchbase.uikit.theme.MotionRuntime
import kotlinx.coroutines.delay

/**
 * 返回缓存（708）：**当前页下面那几页提前组合好、留在内存里**，返回时当帧就位。
 *
 * ## 它解决什么
 *
 * 单格的 `PageSwitcher` 是 `AnimatedContent`：同一时刻只组合当前页，返回时「上一页」是**从零组合**出来的，
 * 那一帧就是返回卡顿的来源（670 真机基线：子页退栈首帧 122ms（点按）/ 66ms（侧滑提交））。
 * 672 / 677 的「两格」只开了两处，而且只保一层、判据是时间顺序（返回之后不知道下面是谁）。
 * 这里把它升级成真正的缓存：
 *
 * 1. **所有** `PageSwitcher` 都走这条路径（宿主必须给 [PageSwitcher] 的 `backCache`，没有默认）；
 * 2. **判据是宿主真实的返回栈**，不是时间顺序 —— 「当前页下面是谁」由宿主给（`BackStackController`
 *    的栈 / 优先级路由里下一条成立的条件 / 状态机的 `back` 目标），所以返回之后仍然知道再下面是谁；
 * 3. **封顶 [BACK_CACHE_DEPTH] 层**，超出丢最老的；内存吃紧时收到只留紧邻上一页（[BackCachePressure]）；
 * 4. **淡化档也留**（同级切换 / 重页）：以前那一档旧页直接退场，现在它原地淡出后留在缓存里；
 * 5. **侧滑手势期间预览上一页**（[BackReveal]）：被拖走的那一格露出身后的缓存页，不再是壳子底色。
 *
 * ## 怎么摆（顺序就是层次）
 *
 * | 位置 | 谁 | 画不画 |
 * |------|----|------|
 * | 最底下 | 缓存里最远的那页 | 不画（手势预览时只画紧邻的那一页） |
 * | … | 其余缓存页 | 不画 |
 * | 倒数第二 | **当前页** | 画 |
 * | 最上面 | 正在退场的那一页 | 画（播完移出组合） |
 *
 * 缓存按「离当前页多远」从近到远排（[BackCacheCells.below]），绘制次序反过来（[backCacheOrder]）。
 * 推进一级：整批格往下挪一格、角色互换（上一刻的当前页变成紧邻的缓存页），`key` 不变 ⇒ 组合、
 * `remember`、滚动位置原地保留；返回一级同理，缓存里那一页原地升成当前页。
 *
 * ## 预加载的时机
 *
 * 紧邻的上一页在推进时**原地留下**（它本来就在组合里，不额外花一帧）。链上更远的页如果还没组合
 * （刚返回时链尾多出来的那一页、内存吃紧时被收掉的那几页），等换页过渡落定 [BACK_CACHE_WARMUP_MS]
 * 之后再组合进来 —— 不和进场 / 退场动画抢同一帧。
 *
 * ## 代价（开之前先认）
 *
 * 1. **每多一层多一整页常驻**：内存、被盖住那一页的后台重组与在飞请求（`PageResumeEffect` 不取消在飞的那一轮）；
 * 2. **数据会静默变旧**：被盖住期间不刷新，重新可见时由 `PageResumeEffect` 补一轮；
 * 3. **同一把 key 不能同时出现在两格**：`SaveableStateProvider` 不允许重 key（会抛异常），所以格子的
 *    身份是 `saveableKey`（不是 `contentKey`），缓存链也按它去重（[cacheChain]）——
 *    「A → B → A」这种栈里 A 出现两次时只留离当前页最近的那一次；
 * 4. **底栏不在切换器里**：手势预览时由壳子按露出的宽度把栏一起露出来（见 [NavigationShell]）。
 */

/** 返回缓存封顶：当前页下面最多留几页（超出丢最老的）。 */
internal const val BACK_CACHE_DEPTH = 3

/** 换页后多久才算「空闲」：过了这段才把还没组合的缓存页组合进来。 */
internal const val BACK_CACHE_WARMUP_MS = 450L

/** 一格进场 / 退场怎么播（与浮层面板的 `pageEnterTransition` / `pageExitTransition` 同一套规格）。 */
internal enum class CellMotion { None, Cover, Light }

/** 这一格现在在做什么。 */
internal enum class CellRole { Current, Covered, Entering, Exiting }

/**
 * 返回缓存里的几格现在装着谁（纯数据，便于单测）。
 *
 * @param top 当前页
 * @param below 留在组合里的缓存页，**近的在前**（`below.first()` 就是按返回会落到的那一页）
 * @param exiting 正在退场的那一页（播完移出组合）；没有就是 null
 * @param enter [top] 怎么进场（播完后由 effect 清成 [CellMotion.None]）
 * @param exit [exiting] 怎么退场
 * @param belowExit 淡化档推进时，留在缓存里的旧顶格原地淡出（播完清成 [CellMotion.None]）
 */
internal data class BackCacheCells<S : PageLevel>(
    val top: S,
    val below: List<S>,
    val exiting: S?,
    val enter: CellMotion,
    val exit: CellMotion,
    val belowExit: CellMotion,
)

/** 几格的绘制次序（底 → 顶）：最远的缓存页、…、紧邻的缓存页、当前页、退场页。 */
internal fun <S : PageLevel> backCacheOrder(cells: BackCacheCells<S>): List<S> =
    cells.below.asReversed() + cells.top + listOfNotNull(cells.exiting)

/**
 * 宿主给的返回链 → 真正能进缓存的链（纯函数）。
 *
 * 去两样：**与当前页同一把 key 的**（它不能既当当前页又当缓存页）与**链里重复的**
 * （`SaveableStateProvider` 不允许两格同 key）—— 都只留离当前页最近的那一次；然后按 [limit] 封顶。
 */
internal fun <S> cacheChain(chain: List<S>, top: S, limit: Int, samePage: (S, S) -> Boolean): List<S> {
    val out = mutableListOf<S>()
    for (entry in chain) {
        if (out.size >= limit) break
        if (samePage(entry, top)) continue
        if (out.any { samePage(it, entry) }) continue
        out += entry
    }
    return out
}

/**
 * 状态变了之后几格怎么摆（纯函数，便于单测）。
 *
 * - 同一页（[samePage]）：格不动，只把 [BackCacheCells.top] 换成新状态（同页 payload 变了），
 *   缓存跟着宿主给的链走（宿主可能换了栈）；
 * - 目标**已在缓存里**（返回，或又推回一个缓存过的页）：它原地升成当前页，刚才那页退场；
 *   缓存链里若还留着刚才那页（栈里同一页出现两次）就把它摘掉 —— 同一把 key 不能既退场又缓存；
 * - 目标不在缓存里：它当帧组合成当前页。返回时**不播进场**（当帧就在滑走的旧页底下就位），
 *   推进 / 同级才播；
 * - 刚才那页在链里就留下当缓存页（淡化档时原地淡出），不在链里就退场；
 * - 链上还没组合过的页只有 [warmed] 之后才进来（空闲预热，不和过渡动画抢帧）；
 * - [animates] 为 false（动效关闭 / 调用方声明瞬切）：不播动画，也不留退场格。
 */
internal fun <S : PageLevel> nextBackCacheCells(
    last: BackCacheCells<S>,
    state: S,
    kind: TransitionKind,
    animates: Boolean,
    chain: List<S>,
    limit: Int,
    warmed: Boolean,
    samePage: (S, S) -> Boolean,
): BackCacheCells<S> {
    val wanted = cacheChain(chain, state, limit, samePage)
    if (samePage(last.top, state)) {
        val kept = wanted.filter { entry -> warmed || last.below.any { samePage(it, entry) } }
        return last.copy(top = state, below = kept)
    }
    val motion = if (!animates) {
        CellMotion.None
    } else {
        when (kind) {
            TransitionKind.Forward, TransitionKind.Back -> CellMotion.Cover
            TransitionKind.Light -> CellMotion.Light
        }
    }
    val promoted = last.below.any { samePage(it, state) }
    val oldTopStays = !promoted && wanted.any { samePage(it, last.top) }
    val known = if (promoted) last.below else last.below + last.top
    val below = wanted
        .filterNot { promoted && samePage(it, last.top) }
        .filter { entry -> warmed || known.any { samePage(it, entry) } }
    val exiting = if (animates && !oldTopStays) last.top else null
    val enter = when {
        !animates -> CellMotion.None
        // 返回：新页当帧就在旧页底下就位；原地升上来的缓存页同理（只有淡化档才淡入）
        kind == TransitionKind.Back -> CellMotion.None
        promoted -> if (kind == TransitionKind.Light) CellMotion.Light else CellMotion.None
        else -> motion
    }
    val exit = if (exiting != null) motion else CellMotion.None
    // 淡化档推进：旧顶格留在缓存里，但它要先原地淡净（否则会盖住正在淡入的新页）
    val belowExit = if (animates && oldTopStays && kind == TransitionKind.Light) CellMotion.Light else CellMotion.None
    return BackCacheCells(
        top = state,
        below = below,
        exiting = exiting,
        enter = enter,
        exit = exit,
        belowExit = belowExit,
    )
}

/**
 * 优先级路由 → 当前是哪一页（纯函数）。
 *
 * [layers] 按优先级从高到低排，`null` 表示那一层不成立；全不成立就是 [root]。
 * 仓库页与主界面都是「一串条件谁先成立谁赢」的路由（见 `RepositoryScreen` / `MainScreen`）。
 */
internal fun <R : Any> layeredRoute(layers: List<R?>, root: R): R = layers.firstOrNull { it != null } ?: root

/**
 * 优先级路由 → 当前页**下面**的返回链：排在它之后仍然成立的层 + [root]（纯函数，近的在前）。
 *
 * 「按返回会落到哪」就是优先级里排在当前页之后、第一条成立的条件（宿主的 `leavePage` 就是把当前页
 * 那一层关掉），所以这里从当前页那一层往后找；一层都不成立时落到的就是 [root]（它不在 [layers] 里
 * —— 708 首版漏了它，Tab 骨架没有被缓存，返回时从零组合）。
 */
internal fun <R : Any> layeredBelow(layers: List<R?>, current: R, root: R): List<R> =
    if (current == root) emptyList() else layers.dropWhile { it != current }.drop(1).filterNotNull() + root

/** 逐级往下问「这一页的上一页是谁」，凑成返回链（纯函数，封顶 [BACK_CACHE_DEPTH]）。 */
internal fun <S> backChain(start: S, below: (S) -> S?): List<S> {
    val out = mutableListOf<S>()
    var next = below(start)
    while (next != null && out.size < BACK_CACHE_DEPTH) {
        out += next
        next = below(next)
    }
    return out
}

/**
 * 返回缓存切换器本体（[PageSwitcher] 唯一的路径）。
 *
 * 每一格仍然是 [PageCell]：预测性返回、层次、`rememberSaveable`、「是不是当前页」都在那一层。
 * 这里只多管三件事：**谁在哪一格**（[nextBackCacheCells]）、**进场 / 退场的进度**（每格一份 `Animatable`）、
 * **什么时候把还没组合的缓存页组合进来**（空闲预热）。
 */
@Composable
internal fun <S : PageLevel> BackCacheContent(
    state: S,
    onBack: (() -> Unit)?,
    modifier: Modifier,
    label: String,
    isSubPage: (S) -> Boolean,
    saveableKey: (S) -> String,
    jumpWhen: ((S, S) -> Boolean)?,
    backCache: (S) -> List<S>,
    stateHolder: SaveableStateHolder,
    samePage: (S, S) -> Boolean,
    content: @Composable (S) -> Unit,
) {
    // 这一层自己的手势预览。壳子里的那个切换器认领壳子那一份（底栏跟着它出），其余各用各的。
    val reveal = LocalShellReveal.current ?: remember { BackReveal() }
    // 内存吃紧：只留紧邻的上一页（见 BackCachePressure）。
    val tight by BackCachePressure.tight
    val limit = if (tight) 1 else BACK_CACHE_DEPTH

    // 上一帧的几格。只在 SideEffect / effect 里写、组合期只读：组合期写状态会逼出额外一轮重组，
    // 而「换页那一帧」本来就只需要算一次。
    var cells by remember {
        mutableStateOf(BackCacheCells<S>(state, emptyList(), null, CellMotion.None, CellMotion.None, CellMotion.None))
    }

    // 空闲预热：换页（或封顶变了）后先等过渡落定，再放行「还没组合过的缓存页」。
    val topKey = saveableKey(state)
    var warmed by remember(topKey, limit) { mutableStateOf(false) }
    LaunchedEffect(topKey, limit) {
        delay(BACK_CACHE_WARMUP_MS)
        warmed = true
    }

    val frame = nextBackCacheCells(
        last = cells,
        state = state,
        kind = transitionKindFor(
            heavyFrom = cells.top.heavyFirstFrame,
            heavyTo = state.heavyFirstFrame,
            initialDepth = cells.top.depth,
            targetDepth = state.depth,
        ),
        animates = MotionRuntime.animates && jumpWhen?.invoke(cells.top, state) != true,
        chain = backCache(state),
        limit = limit,
        warmed = warmed,
        samePage = samePage,
    )
    SideEffect { cells = frame }

    // 进场播完：这一格不再算「进场中」，紧邻的缓存页可以停画了
    val onEnterSettled: (S) -> Unit = { target ->
        if (pageIsCurrent(target, cells.top) && cells.enter != CellMotion.None) {
            cells = cells.copy(enter = CellMotion.None)
        }
    }
    // 退场播完：这一格移出组合
    val onExited: (S) -> Unit = { target ->
        if (pageIsCurrent(target, cells.exiting)) {
            cells = cells.copy(exiting = null, exit = CellMotion.None)
        }
    }
    // 缓存页原地淡出播完：它不再画（留在组合里等返回）
    val onBelowSettled: (S) -> Unit = { target ->
        if (pageIsCurrent(target, cells.below.firstOrNull()) && cells.belowExit != CellMotion.None) {
            cells = cells.copy(belowExit = CellMotion.None)
        }
    }

    // 内容 lambda 是最新值（`rememberUpdatedState`）：页面 lambda 由调用方每次重组重建，
    // 直接当 key 会让**所有格**跟着重建。
    val latestContent = rememberUpdatedState(content)

    Box(modifier) {
        backCacheOrder(frame).forEach { target ->
            // 格的 key 与 `SaveableStateProvider` 用同一把（saveableKey）：它变了就是换了一格
            key(saveableKey(target), label) {
                val role = when {
                    pageIsCurrent(target, frame.exiting) -> CellRole.Exiting
                    pageIsCurrent(target, frame.top) ->
                        if (frame.enter != CellMotion.None) CellRole.Entering else CellRole.Current
                    else -> CellRole.Covered
                }
                val nearest = pageIsCurrent(target, frame.below.firstOrNull())
                val motion = when (role) {
                    CellRole.Entering -> frame.enter
                    CellRole.Exiting -> frame.exit
                    // 淡化档推进：只有紧邻的那一页（刚才的顶格）要原地淡出
                    else -> if (nearest) frame.belowExit else CellMotion.None
                }
                // 每格一份进度，跨角色保留：进场播到一半被打断成退场，就从半路接着往回走。
                // 进场那一格从 0 起步（首帧就在侧边外），与协程什么时候被调度无关。
                val presence = remember { Animatable(if (role == CellRole.Entering) 0f else 1f) }
                val predictive = remember { PredictiveBackPreview() }
                LaunchedEffect(role, motion) {
                    when (role) {
                        CellRole.Entering -> {
                            when (motion) {
                                CellMotion.Cover -> presence.animateTo(1f, CoverMotion.spec())
                                CellMotion.Light -> {
                                    // fade-through 两段不重叠：先等旧页淡净，新页再淡入。
                                    // 原地升上来的缓存页进度本来是 1，先归 0 才看得见淡入。
                                    presence.snapTo(0f)
                                    delay(MotionRuntime.duration(PageMotion.FADE_OUT_MS).toLong())
                                    presence.animateTo(
                                        1f,
                                        tween(MotionRuntime.duration(PageMotion.FADE_IN_MS), easing = PageMotion.EnterEasing),
                                    )
                                }
                                CellMotion.None -> presence.snapTo(1f)
                            }
                            onEnterSettled(target)
                        }
                        CellRole.Exiting -> {
                            when (motion) {
                                CellMotion.Cover ->
                                    if (reveal.source === predictive) {
                                        // 手势提交的退场：位移就在这一格的预览里（手势与退场同一个值），
                                        // 接着滑到出屏 —— 屏幕上的位移单调向右，不跳回 0。
                                        predictive.offset.animateTo(1f, CoverMotion.spec())
                                    } else {
                                        presence.animateTo(0f, CoverMotion.spec())
                                    }
                                CellMotion.Light -> presence.animateTo(
                                    0f,
                                    tween(MotionRuntime.duration(PageMotion.FADE_OUT_MS), easing = PageMotion.ExitEasing),
                                )
                                CellMotion.None -> presence.snapTo(0f)
                            }
                            onExited(target)
                        }
                        // 留在缓存里的那一页原地淡出（淡化档推进）；其余缓存页 / 被打断的进场回到原位
                        CellRole.Covered ->
                            if (motion == CellMotion.Light) {
                                presence.animateTo(
                                    0f,
                                    tween(MotionRuntime.duration(PageMotion.FADE_OUT_MS), easing = PageMotion.ExitEasing),
                                )
                                onBelowSettled(target)
                            } else {
                                presence.snapTo(1f)
                            }
                        CellRole.Current -> presence.snapTo(1f)
                    }
                }
                val active = pageIsCurrent(target, state)
                // 每格一条**稳定**的内容 lambda（只在 target 变化时重建）：没参与本次换页的格
                // 因此参数全等，Compose 整格跳过。
                val layerContent: @Composable () -> Unit = remember(target) { { latestContent.value(target) } }
                PageCell(
                    target = target,
                    active = active,
                    stateHolder = stateHolder,
                    saveableKey = saveableKey,
                    onBack = onBack,
                    isSubPage = isSubPage,
                    zIndex = when (role) {
                        // 走掉的那页永远压在最上面（淡化档也一样：挡住原地升上来的新页首帧）
                        CellRole.Exiting -> coverLayerZ(isCurrent = false, kindFromLayer = TransitionKind.Back)
                        CellRole.Covered -> coverLayerZ(isCurrent = false, kindFromLayer = TransitionKind.Light)
                        CellRole.Current, CellRole.Entering -> coverLayerZ(isCurrent = true, kindFromLayer = TransitionKind.Light)
                    },
                    drawn = active || role == CellRole.Entering || role == CellRole.Exiting ||
                        (nearest && (frame.enter == CellMotion.Cover || motion == CellMotion.Light)),
                    presence = presence,
                    motion = motion,
                    isolateHidden = true,
                    reveal = reveal,
                    nearest = nearest,
                    predictive = predictive,
                ) {
                    layerContent()
                }
            }
        }
    }
}
