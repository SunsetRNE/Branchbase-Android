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
 * 两格切换：**当前格 + 上一格**都留在组合里（672；`PageSwitcher(keepPreviousCell = true)`）。
 *
 * ## 为什么
 *
 * 单格的 `PageSwitcher` 是 `AnimatedContent`：同一时刻只组合当前页。返回时「上一页」是**从零组合**出来的，
 * 那一帧就是返回卡顿的来源 —— 670 真机基线里子页退栈首帧 122ms（点按）/ 66ms（侧滑提交）。
 * 两格让被盖住的那一页留在组合树里：返回时它**原地变成当前页**（当帧就在旧页底下就位），不再重建。
 *
 * ## 怎么摆（顺序就是层次，位置永远不换）
 *
 * | 时刻 | 底格（先画） | 顶格（后画） |
 * |------|--------------|--------------|
 * | 只有一页 | — | 当前页 |
 * | 推进 A → B | A：被盖住，顶格落定后不再画 | B：从右侧盖上来 |
 * | 返回 B → A | — | A：原地变当前页；B 在它**上面**滑走，播完移出组合 |
 * | 同级 A → B | — | B 淡入；A 淡出后移出组合 |
 *
 * 「位置永远不换」是省掉重建的关键：底格永远在下标 0，顶格 / 退场格永远在下标 1，
 * 一格从「被盖住」变「当前页」、从「当前页」变「被盖住」都留在原来的位置，
 * `key` 相同 ⇒ 组合、`remember`、滚动位置原地保留。
 *
 * ## 代价（开这一处之前先认）
 *
 * 1. **每多一层多一整页常驻**：内存、被盖住那一页的后台重组与在飞请求（`PageResumeEffect` 不会取消在飞的那一轮）；
 * 2. **数据会静默变旧**：被盖住期间不刷新，重新可见时由 `PageResumeEffect` 补一轮；
 * 3. **只保一层**：连推两级（主页 → 设置 → 通用）时主页被丢掉，从通用退回设置是零重建，再退回主页仍要重建；
 * 4. **底栏不在切换器里**：被盖住的那一页不画，也不会露出底栏（它本来就在切换器外面）。
 *
 * 所以默认关着：672 起在个人页（`ProfileScreen`）开了第一处，677 起主界面外层（`MainScreen`）开了第二处 ——
 * 那里「关闭个人页」46 次里 40 次 500ms 内有 ≥100ms 的慢帧（2026-12-18 真机日志），重建首页那一帧就是来源。
 * 别处要开先量「返回那一帧」有多重。
 */

/** 一格进场 / 退场怎么播（与单格路径的 `coverForward` / `coverBack` / `lightTransform` 同一套规格）。 */
internal enum class CellMotion { None, Cover, Light }

/** 这一格现在在做什么。 */
internal enum class CellRole { Current, Covered, Entering, Exiting }

/**
 * 两格里现在装着谁（纯数据，便于单测）。
 *
 * @param bottom 被盖住的上一页（留在组合里、不画、不抢返回键）；没有就是 null
 * @param top 当前页
 * @param exiting 正在退场的上一页（播完移出组合）；没有就是 null
 * @param enter [top] 怎么进场（进场动画播完后由 effect 清成 [CellMotion.None]）
 * @param exit [exiting] 怎么退场
 */
internal data class TwoCells<S : PageLevel>(
    val bottom: S?,
    val top: S,
    val exiting: S?,
    val enter: CellMotion,
    val exit: CellMotion,
)

/** 两格的绘制次序（底 → 顶）：底格、被盖住后变当前页的那格永远在下标 0，退场格永远压在最上面。 */
internal fun <S : PageLevel> twoCellOrder(cells: TwoCells<S>): List<S> = listOfNotNull(cells.bottom, cells.top, cells.exiting)

/**
 * 状态变了之后两格怎么摆（纯函数，便于单测）。
 *
 * - 同一页（[samePage]）：两格不动，只把 [TwoCells.top] 换成新状态（同页 payload 变了）；
 * - 推进（[kind] 为 [TransitionKind.Forward]）：刚才那页留下当底格（判据就是 [trackPreviousPage]），
 *   新页当顶格盖上来；上一轮没播完的退场格直接丢掉；
 * - 返回：刚才那页滑走，新页**当帧就位**（顶格从底格原地升上来，或现组合）—— 与 `coverBack` 同一档；
 * - 同级 / 重页降级（[TransitionKind.Light]）：旧页淡出、新页淡入，两段不重叠 —— 与 `lightTransform` 同一档；
 * - [animates] 为 false（动效关闭 / 调用方声明瞬切）：不播动画，也不留退场格。
 */
internal fun <S : PageLevel> nextTwoCells(
    last: TwoCells<S>,
    state: S,
    kind: TransitionKind,
    animates: Boolean,
    samePage: (S, S) -> Boolean,
): TwoCells<S> {
    if (samePage(last.top, state)) return last.copy(top = state)
    val motion = if (!animates) {
        CellMotion.None
    } else {
        when (kind) {
            TransitionKind.Forward, TransitionKind.Back -> CellMotion.Cover
            TransitionKind.Light -> CellMotion.Light
        }
    }
    return if (kind == TransitionKind.Forward) {
        TwoCells(
            bottom = trackPreviousPage(last.bottom, last.top, state, samePage),
            top = state,
            exiting = null,
            enter = motion,
            exit = CellMotion.None,
        )
    } else {
        TwoCells(
            bottom = null,
            top = state,
            exiting = if (animates) last.top else null,
            // 淡化档：新页也要淡入（先等旧页淡净，新页首帧那段重活发生在它还看不见的时候）；
            // 返回：新页不播进场，当帧就在滑走的旧页底下就位。
            enter = if (kind == TransitionKind.Light) motion else CellMotion.None,
            exit = motion,
        )
    }
}

/**
 * 两格切换器本体（[PageSwitcher] 在 `keepPreviousCell = true` 时走这里）。
 *
 * 每一格仍然是 [PageCell]：预测性返回、层次、`rememberSaveable`、「是不是当前页」都在那一层。
 * 这里只多管两件事：**谁在哪一格**（[nextTwoCells]）与**进场 / 退场的进度**（每格一份 `Animatable`）。
 */
@Composable
internal fun <S : PageLevel> TwoCellContent(
    state: S,
    onBack: (() -> Unit)?,
    modifier: Modifier,
    label: String,
    isSubPage: (S) -> Boolean,
    contentKey: (S) -> Any?,
    saveableKey: (S) -> String,
    jumpWhen: ((S, S) -> Boolean)?,
    samePage: (S, S) -> Boolean,
    stateHolder: SaveableStateHolder,
    content: @Composable (S) -> Unit,
) {
    // 上一帧的两格。只在 SideEffect / effect 里写、组合期只读：组合期写状态会逼出额外一轮重组，
    // 而「换页那一帧」本来就只需要算一次。
    var cells by remember {
        mutableStateOf(TwoCells<S>(null, state, null, CellMotion.None, CellMotion.None))
    }
    val changed = !samePage(cells.top, state)
    val frame = if (changed) {
        nextTwoCells(
            last = cells,
            state = state,
            kind = transitionKindFor(
                heavyFrom = cells.top.heavyFirstFrame,
                heavyTo = state.heavyFirstFrame,
                initialDepth = cells.top.depth,
                targetDepth = state.depth,
            ),
            animates = MotionRuntime.animates && jumpWhen?.invoke(cells.top, state) != true,
            samePage = samePage,
        )
    } else {
        cells
    }

    // 顶格还在进场时底格必须继续画（否则新页还没盖上来就露底色）；顶格落定后底格完全不画。
    var covering by remember { mutableStateOf(false) }
    val coveringNow = if (changed) frame.enter != CellMotion.None else covering

    SideEffect {
        cells = frame
        covering = coveringNow
    }

    // 进场播完：这一格不再算「进场中」，底格可以停画了
    val onEnterSettled: (S) -> Unit = { target ->
        if (pageIsCurrent(target, cells.top) && cells.enter != CellMotion.None) {
            cells = cells.copy(enter = CellMotion.None)
            covering = false
        }
    }
    // 退场播完：这一格移出组合
    val onExited: (S) -> Unit = { target ->
        if (pageIsCurrent(target, cells.exiting)) {
            cells = cells.copy(exiting = null, exit = CellMotion.None)
        }
    }

    // 内容 lambda 是最新值（`rememberUpdatedState`）：页面 lambda 由调用方每次重组重建，
    // 直接当 key 会让**所有格**跟着重建（与 SpringCoverSwitcher 同一条）。
    val latestContent = rememberUpdatedState(content)

    Box(modifier) {
        twoCellOrder(frame).forEach { target ->
            key(contentKey(target) ?: target, label) {
                val role = when {
                    pageIsCurrent(target, frame.exiting) -> CellRole.Exiting
                    pageIsCurrent(target, frame.top) ->
                        if (frame.enter != CellMotion.None) CellRole.Entering else CellRole.Current
                    else -> CellRole.Covered
                }
                val motion = when (role) {
                    CellRole.Entering -> frame.enter
                    CellRole.Exiting -> frame.exit
                    CellRole.Current, CellRole.Covered -> CellMotion.None
                }
                // 每格一份进度，跨角色保留：进场播到一半被打断成退场，就从半路接着往回走。
                // 进场那一格从 0 起步（首帧就在侧边外），与协程什么时候被调度无关。
                val presence = remember { Animatable(if (role == CellRole.Entering) 0f else 1f) }
                LaunchedEffect(role, motion) {
                    when (role) {
                        CellRole.Entering -> {
                            when (motion) {
                                CellMotion.Cover -> presence.animateTo(1f, CoverMotion.spec())
                                CellMotion.Light -> {
                                    // fade-through 两段不重叠：先等旧页淡净，新页再淡入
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
                                CellMotion.Cover -> presence.animateTo(0f, CoverMotion.spec())
                                CellMotion.Light -> presence.animateTo(
                                    0f,
                                    tween(MotionRuntime.duration(PageMotion.FADE_OUT_MS), easing = PageMotion.ExitEasing),
                                )
                                CellMotion.None -> presence.snapTo(0f)
                            }
                            onExited(target)
                        }
                        // 被打断的进场 / 退场回到原位（被盖住的那一格此时在顶格底下，看不见）
                        CellRole.Current, CellRole.Covered -> presence.snapTo(1f)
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
                        // 返回：走掉的那页压在新页之上；淡化档两段不重叠，层次无所谓
                        CellRole.Exiting -> coverLayerZ(
                            isCurrent = false,
                            kindFromLayer = if (motion == CellMotion.Cover) TransitionKind.Back else TransitionKind.Light,
                        )
                        // 前进：被盖住的那页在底下
                        CellRole.Covered -> coverLayerZ(isCurrent = false, kindFromLayer = TransitionKind.Forward)
                        CellRole.Current, CellRole.Entering -> coverLayerZ(isCurrent = true, kindFromLayer = TransitionKind.Light)
                    },
                    drawn = active || role == CellRole.Entering || role == CellRole.Exiting || coveringNow,
                    presence = presence,
                    motion = motion,
                    isolateHidden = true,
                ) {
                    layerContent()
                }
            }
        }
    }
}
