package com.branchbase.ui.navigation

import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.branchbase.uikit.theme.MotionRuntime
import kotlinx.coroutines.CoroutineScope

/**
 * 页面切换动效的统一规格（全项目唯一真源）。
 *
 * ## 为什么现在需要它
 *
 * 在此之前全项目**没有任何页面切换动效**：Tab 切换、从首页进个人页 / 搜索 / 仓库详情、
 * 仓库页里十几个全屏子页、个人页的设置子页……全都是「状态一变内容直接换掉」，
 * 观感上就是「点一下，画面硬切」。这里把动效收成一处，页面只声明「我在第几层」。
 *
 * ## 三种动效，按语义选（不是按好看选）
 *
 * | 场景 | 动效 | 为什么 |
 * |------|------|--------|
 * | 有层级的**推进**（[PageSwitcher]，`depth` 变大） | **新页整页从右侧盖上来**（弹簧，参数见 [CoverMotion]）；旧页**零位移**、静止作底，盖满后停止绘制 | 两层同时在场，但任何一帧只有**一个**运动体 —— 相对速度恒定，眼睛读到的是「一页推过来」 |
 * | 有层级的**返回**（`depth` 变小） | **旧页整页向右滑走**（同一个弹簧）；新页当帧就在下面就位 | 覆盖的镜像。返回若也让新页盖上来，读到的会是「又进了一页」而不是「退回上一页」 |
 * | 同级切换（[TabSwitcher]）与**首帧重的页**（[PageLevel.heavyFirstFrame]） | **fade-through**：旧页 110ms 淡净 → 新页延迟 110ms、180ms 淡入（两段**不重叠**） | 同级之间没有前后关系，横向滑动会暗示错误的层级；不重叠则是为了**同一时刻只有一页在画**（重叠期正是基线上最贵的那一笔） |
 * | **底部导航**的 Tab 组（[SpringCoverSwitcher]：主界面 2 枚、个人页 3 枚） | 弹簧覆盖（同一套 [CoverMotion]：标准档 ζ=0.88 / 刚度 480，过冲约 0.3%、约 320ms 落定；减弱档 ζ=0.95 / 800） | 一枚 Tab 一个世界；方向由目的地的声明次序给出（`NavDestination` / `ProfileTab`），页面自己不用判断 |
 *
 * ## 覆盖的两个角色（2026-11 起，层级页改走这一档）
 *
 * 覆盖与淡化最大的不同是**两层同时在场**，于是有两件事必须显式定，不能指望组合顺序：
 *
 * 1. **谁在动**：前进动「进来的那一页」，返回动「走掉的那一页」—— 两种角色都只有一个运动体；
 * 2. **谁在上面**：前进时新页在上（盖住旧页），返回时旧页在上（滑走时才是「露出下面那页」，
 *    而不是「被下面那页盖住」）。判据抽成纯函数 [coverLayerZ]，有单测钉着。
 *
 * 弹簧是**页面级唯一的回弹**：标准档 ζ=0.88 只换来过冲 0.3%（1264px 机器约 4px），而且是整页在弹 ——
 * 元素级那条「高频入口不用回弹」的规矩（见 `ui-design.md` §3）没有被推翻，它管的是列表项 / chip
 * 那种反复出现的小元素。**参数只许在 [CoverMotion] 里调，不要在调用点各写一套。**
 *
 * ## 曲线（抖动的根源在这里，不在时长）
 *
 * **抖动的物理定义是速度突变（急动度）**，所以曲线只看一件事：**两端的速度连不连续**。
 *
 * | 曲线 | 起步速度 | 收尾速度 | 观感 |
 * |------|----------|----------|------|
 * | `LinearOutSlowInEasing`（`0, 0, 0.2, 1`，原先的进场） | **平均速度的 5 倍**（t=0 弹射） | 0 | 位移一短就像「抽一下」—— 用户说的「过度抖动感」 |
 * | `FastOutLinearInEasing`（`0.4, 0, 1, 1`，原先的退场） | 0 | **最大**（末帧还在加速） | 收尾砸停；用在透明度上就是「闪一下」 |
 * | [PageMotion.EnterEasing]（`0.25, 0, 0.15, 1`） | 0 | 0 | 起步不弹射、收尾不砸停，中段比标准 S 曲线更早发力（不黏） |
 *
 * ⚠️ 2026-11 起**层级页已改走弹簧**（[coverForward] / [coverBack]），下面这套两端零速的 tween
 * 只剩 fade-through（[lightTransform]）与浮层面板（[PanelSwitcher] / [pageEnterTransition]）在用。
 * 保留它是因为它解释了「为什么当初不用弹射型 tween」，也是淡化档的唯一规格。
 *
 * 另外两条与曲线配套的：
 * **① 起播门控 [PageMotion.ENTER_DELAY_MS]** —— 把目标页首帧的重活挪到动画开始之前，
 * 免得动画「刚动一下 → 定住 → 猛地跳过去」（那也是抖，但不是曲线的锅）；
 * **② 位移收到 1/10 屏** —— 位移越短，端点速度不连续越显眼（同样的曲线，1/4 屏像滑动、1/10 屏像抽搐）。
 *
 * ## 参数取舍（2026-09 按真机基线收敛过两轮）
 *
 * 基线见 [`docs/specs/frame-perf-design.md`](../../../../../../docs/specs/frame-perf-design.md)：
 * 一轮场景里慢帧 27 条、最慢 244ms，其中「动画」段最大 181.8ms、「绘制」段最大 70.4ms ——
 * 这两笔都是**重叠期两页同时在组合 / 绘制**的代价。
 *
 * - **进场 220ms / 退场淡出 100ms**：Material 3 的常用区间；退场更快，让「返回」更跟手；
 * - **退场只做淡化、不做位移**：见上表 —— 拿掉第二个运动体是这一版最有效的一步；
 * - **同级用 fade-through 而不是交叉淡化**：中段会有一瞬空白，这是有意的取舍 ——
 *   「一段明确的呼吸」比「两张半透明整页叠着」既清楚又便宜（同一时刻只有一页在画）。
 *   它也是 [NavigationShell] 能把导航栏放在切换器外面的前提；
 * - **重页降级成 fade-through，是「方向感换不卡」的显式取舍**：位移每帧要重新 place，
 *   重叠期还要多画一页，而重页的首帧本来就重（真机：进仓库详情 244ms 里 181.8ms 在重组）。
 *   台账判据（别凭感觉加）：**该路由在基线上 ≥3 条慢帧，且主段是「动画」或「绘制」**；
 *   「等待」型不标 —— 那是主线程被占，换过渡形式没有用（见 frame-perf-design.md §6）；
 * - **不自定义 sizeTransform**：两个页面都是全屏、尺寸不变，动画里没有内容可插值。
 *
 * ## 试过又退回去的（别再走一遍）
 *
 * **缩放 + 视差**（2026-09 中间那一版）：新页 94%→100%、旧页缩到 96% 且只走 60% 的距离。
 * 想法是做出「新页盖上来」的纵深，实际观感更晃 —— 全屏内容在位移中缩放会重采样（文字发虚、边缘游移），
 * 而两页速度不同又让相对运动更不稳定。**结论：整页位移期间不要叠加缩放。**
 */
object PageMotion {

    /** 子页进场时长：方向滑动 + 淡入。 */
    const val ENTER_MS = 220

    /**
     * 退场**淡出**时长。
     *
     * 这一档现在只服务 fade-through 与浮层面板（层级页已改覆盖，旧页不再走淡化）。
     * 淡干净就结束，不再陪着新页滑 —— 「只让一页动」是拿掉抖动感的关键一条。
     */
    const val EXIT_FADE_MS = 100

    /**
     * 位移距离 = 容器宽度的 1/10（见类注释里的取舍）。
     *
     * 2026-09 从 1/4 → 1/8 → 1/10 收了两轮：位移每帧都要重新 place 整页，
     * 而它要表达的只是「新页从右边盖上来」这一个意思 —— 越短越不容易被看成「画面在晃」。
     */
    const val SLIDE_FRACTION = 0.1f

    /**
     * **起播门控**：进场动画延迟这么久才起（2 帧 @60Hz）。
     *
     * 为什么需要它 —— 状态一变，`AnimatedContent` 立刻开始播进场，而**目标页的首次组合正好压在同一帧**：
     * 真机上那一帧能到 100~240ms（见 frame-perf-design.md §5），表现就是「动画刚动一下，画面定住，
     * 然后猛地跳过去」—— 用户对它的描述是**抖**。
     *
     * 加一个两帧的延迟，等于把这段时间挪到动画**开始之前**：目标页先把首帧组合完，
     * 动画一起步就是连续帧。延迟本身低于可感知阈值（2 帧 ≈ 33ms），代价只有 33ms 的起播等待。
     *
     * ⚠️ **进出两段都要加这个延迟**（只门进场的话，头两帧会看到「旧页先暗一下、新页才动」）——
     * 门控要门的是整段过渡。
     *
     * ⚠️ 延迟只能盖住「一两帧」级别的首帧开销；像仓库详情那种 200ms+ 的首帧，得靠页面**首帧瘦身**
     * （骨架先上、内容延后）或数据预取 —— 门控不是万能药，它是把抖动换成一段静止。
     */
    const val ENTER_DELAY_MS = 33

    /**
     * 同级（Tab）/ 重页（fade-through）的**前半段**：旧页淡净的时长。
     *
     * 这两档刻意**不做交叉淡化**（不让两页各半透明地同时在屏）：同一时刻只有一页在画，
     * 是「切 Tab / 进重页」最省的过渡形态。代价是中段有一瞬空白 —— 与 Material 3 的
     * fade through 同款做法：用「一段明确的呼吸」换掉「两张半透明整页叠着的糊图」。
     */
    const val FADE_OUT_MS = 110

    /** fade-through 的**后半段**：新页淡入时长，**延迟 [FADE_OUT_MS] 起** —— 与旧页不重叠。 */
    const val FADE_IN_MS = 180

    /**
     * 进场曲线：**两端零速的 S 曲线，中段比标准曲线更早到半程**。
     *
     * ## 为什么换掉 `LinearOutSlowInEasing`（cubic-bezier `0, 0, 0.2, 1`）
     *
     * 那条曲线的**起步速度是平均速度的 5 倍** —— 位移一短（1/10 屏），它看起来不是「滑进来」
     * 而是「抽一下」。用户的原话是「有种过度抖动感」，而抖动的物理定义就是**速度突变**（急动度）：
     * 端点速度不连续，眼睛就会读成「顿一下 / 抖一下」，与曲线好不好看无关。
     *
     * 这条曲线（cubic-bezier `0.25, 0, 0.15, 1`）的两端速度都是 **0**，中间段比
     * `FastOutSlowInEasing`（`0.4, 0, 0.2, 1`）更早发力 —— 既没有起步弹射，也不会「黏一拍」。
     *
     * 调参只有两个方向：**起手段**（第一个控制点的 x，越小越早发力）与**收尾段**
     * （第二个控制点的 x，越小越早收住）。改完必须真机看一遍，别只看数字。
     */
    val EnterEasing: Easing = CubicBezierEasing(0.25f, 0f, 0.15f, 1f)

    /**
     * 退场曲线：**线性**。
     *
     * 旧页现在只做一件事 —— 原地淡出。而透明度是**没有速度感**的量：
     * 用加速曲线（原先是 `FastOutLinearInEasing`）只会让最后可见的那一两帧掉得特别快，
     * 看起来像「闪一下」；线性最稳，也最容易解释「为什么这里不需要缓动」。
     *
     * 注意：这条曲线**只用于淡化**。真要让某个元素位移着退场（如未来的特殊页面），
     * 它需要的是和 [EnterEasing] 同源的两端零速 S 曲线，而不是这一条。
     */
    val ExitEasing: Easing = LinearEasing
}

/**
 * 页面在导航里的**层级**：同一个切换器里，数字小的在外层（父级），大的在里层（子页）。
 *
 * 切换方向完全由层级决定：`target.depth > initial.depth` → 前进（从右滑入）；
 * 小于 → 返回（向右滑出）；相等 → 同级（淡入淡出）。
 * 这样页面自己不需要写任何「我是往前还是往后」的判断 —— 那是最容易写错、也最难维护的东西。
 */
interface PageLevel {
    val depth: Int

    /**
     * 这一页的**首帧重不重**：重页不给方向位移，只做短淡化（见 [transitionKindFor]）。
     *
     * **进、出都算**：`transitionKindFor` 同时看两边，所以「离开重页」也不会突然变回整页弹簧 ——
     * 否则同一条往返（设置 ⇄ 个人页）会拿到两种形态（2026-11-30 用户反馈「进出很割裂」）。
     *
     * 为什么标在路由上、而不是集中一张「重型页清单」：三个路由（`MainRoute` / `RepoRoute` /
     * `ProfileRoute`）都是各自文件里的 `private sealed interface`，集中清单既拿不到类型、
     * 又会随重构悄悄失效；标在路由上则**改路由的人一定会看到它**。
     *
     * ## 什么时候标（判据，别凭感觉）
     *
     * 该路由在真机基线上 **≥3 条慢帧，且主段是「动画」或「绘制」**（见
     * `docs/specs/frame-perf-design.md` §6）。「等待」型**不标** —— 那是主线程被占，
     * 换过渡形式一点用都没有。当前台账：仓库详情（244ms，动画主导）、设置页（7 条，绘制主导）。
     */
    val heavyFirstFrame: Boolean get() = false
}

/**
 * 这一格内容**是不是当前页**（纯函数，供两个切换器共用，也便于单测）。
 *
 * 只有与「当前目标状态」相等的那一格才是当前页：`AnimatedContent` 把它正在播放退场动画的
 * 旧页也留在组合树里，旧页拿到的必须是 `false`，否则它的 `PageBackHandler` 会继续抢返回键。
 *
 * ## 为什么单独提出来：PageSwitcher 曾经漏了下发
 *
 * 文档、提交信息与 [shouldHandleBack] 的单测都写着「退场中的旧页放手」，但只有 [TabSwitcher]
 * 真的下发了 [LocalPageActive] —— 走 [PageSwitcher] 的那些页面（主界面四条路由、仓库页十几个
 * 子页、个人页子页、登录流程步骤）拿到的恒为默认 `true`，机制在最常用的那条路径上没生效。
 * 现在两个切换器都调这个函数；[PageTransitionsTest] 里有源码级钉子盯着它们别再分家。
 */
internal fun pageIsCurrent(target: Any?, current: Any?): Boolean = target == current

/**
 * 有层级的页面切换器：状态变了就按**层级方向**做覆盖动画
 * （前进 = 新页从侧面盖上来，返回 = 旧页滑走、露出下面那页）。
 *
 * [state] 必须是**可比较的稳定值**（枚举 / data class），因为它同时承担两个职责：
 * 1. 决定渲染哪个页面；
 * 2. 在动画期间把**上一个状态**原样交给退场内容 —— 这一点很重要：
 *    如果用 `if (x != null)` 这种写法，状态一清空，退场中的页面就会立刻变成空白
 *    （内容先消失、外壳再淡出，看起来像闪烁）。`AnimatedContent` 帮我们保住了旧状态。
 *
 * 3. 给每一格内容下发 [LocalPageActive]（见 [pageIsCurrent]）：**退场中的旧页一律放手**，
 *    否则用户「连按两次返回」的第二次会被旧页吃掉（顶层双击退出直接失灵）。
 *
 * [contentKey] 默认「状态本身」，也就是**状态值一变就当成换了一页**。带 payload 的路由如果
 * payload 会在同一页内变（例：登录流程的 `DeviceAuthorizing(userCode, uri)` / `Error(message)`），
 * 应传 `{ it::class }` 之类的稳定身份，否则同页刷新会白播一次换页动画。
 */
@Composable
fun <S : PageLevel> PageSwitcher(
    state: S,
    /**
     * **默认返回**：这一格里按系统返回要做什么（通常就是「退回上一层」）。
     *
     * ## 为什么它是必填参数（而不是各页面自己记得挂 handler）
     *
     * 老规矩是「每个子页自己在分支里挂一个 `PageBackHandler { xxx = null }`」——
     * 于是**漏挂的后果是静默的**：系统返回会**跳掉一层**（仓库页的网页登录页就这么漏了一版，
     * 按返回直接退出了整个仓库页）。这类缺陷不会崩、不会红，只有真机连按才试得出来。
     *
     * 现在把兜底收到切换器自己身上：**每一格自动注册一次**（[PageBackHandler]），
     * 宿主只需要提供一个「退一层」的动作 —— 而它在宿主那边是一个**穷尽 `when`**，
     * 新增路由时编译器会强制你先表态，漏不掉。
     *
     * 传 `null` = 这一层不注册（事件继续往外层走）—— 那是**例外**，要么写清理由，
     * 要么用 [isSubPage] 精确描述这一层里哪些格子才该被兜底。
     */
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    label: String = "page",
    /**
     * 这一格算不算「该由 [onBack] 兜底的子页」。
     *
     * 默认按层级判（`depth > 0`）。需要更细的判据时用它 —— 典型是登录流程：
     * `LoggedIn` 的 depth 是 3（它确实是「最深的那一步」，位移动画靠它），但它**不是子页**，
     * 那里的返回键要交给主界面的「再按一次退出」，不能被登录流程吃掉。
     */
    isSubPage: (S) -> Boolean = { it.depth > 0 },
    contentKey: (S) -> Any? = { it },
    /**
     * 这一格在 `SaveableStateHolder` 里的 key。
     *
     * 必须是 **Bundle 能存的类型**（框架会校验），且**同一逻辑页在前后两次出现时相同**。
     * 默认用 [contentKey] 的字符串形式；路由的 `toString()` 里带整段数据（例如发布正文）时
     * 应由调用方给一个只含身份字段的紧凑 key（见 `RepositoryScreen` 的 `saveableKey()`），
     * 否则保存状态会被撑大、每次重组都要拼一遍长字符串。
     */
    saveableKey: (S) -> String = { contentKey(it)?.toString() ?: "null" },
    /**
     * 这一次换页是否**瞬切**（不播位移动画）。
     *
     * 冷启动把欢迎页换成已登录主界面时用：那一跳不是用户导航，播「新页从右滑入」会让整屏
     * 横移（2026-12-05 录屏 228–230 帧，114px × 3 帧，旧页残片露在左缘）；它还会在首帧取数
     * 期间停在半途。判据由调用方给（`LoginFlow` 只在「冷启动首次 Idle → LoggedIn」返回 true）。
     */
    jumpWhen: ((S, S) -> Boolean)? = null,
    /**
     * **两格**：当前格 + 上一格都留在组合里（见 [TwoCellContent]）。
     *
     * 返回时「上一页」是**原地变成当前页**，不再从零组合一遍 —— 省掉的正是返回那一帧最重的那笔。
     * 代价是每多一层就多一整页常驻（内存、后台重组、数据变旧），所以默认关着：
     * 672 起在个人页（`ProfileScreen`）开了第一处，677 起主界面外层（`MainScreen`）开了第二处；
     * 别处要开先量「返回那一帧」有多重。
     */
    keepPreviousCell: Boolean = false,
    content: @Composable (S) -> Unit,
) {
    // 页面离开组合（返回 / 切到别的路由）时，把这一格的 `rememberSaveable` 存起来；
    // 再回来（返回栈 pop、进程被系统回收后重建）时按同一把 key 恢复。
    // 与 TabSwitcher 里那个 holder 是同一套机制，只是这一层不保活组合、只保状态 ——
    // 「页面切换后重建时恢复滚动 / 输入 / 展开态」靠的就是它。
    //
    // key 由调用方通过 `saveableKey` 给（默认是 contentKey 的字符串形式）。
    // 相同 key（例如登录流程按 `it::class` 判身份）在退场/进场两格同时在场时
    // 会命中同一把 key，但那种情况本来就被当成「同一页的新状态」，不会有两份并存。
    val stateHolder = rememberSaveableStateHolder()
    val samePage: (S, S) -> Boolean = { a, b -> contentKey(a) == contentKey(b) }
    if (keepPreviousCell) {
        TwoCellContent(
            state = state,
            onBack = onBack,
            modifier = modifier,
            label = label,
            isSubPage = isSubPage,
            contentKey = contentKey,
            saveableKey = saveableKey,
            jumpWhen = jumpWhen,
            samePage = samePage,
            stateHolder = stateHolder,
            content = content,
        )
        return
    }
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = {
            if (!MotionRuntime.animates || jumpWhen?.invoke(initialState, targetState) == true) {
                // 动效关闭（设置里关 / 系统移除动画 / accessible 包），或调用方声明这一跳瞬切：
                // 两页都不播，当帧换内容
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                // 方向只由层级差决定；**同级不是「推进」**（例如仓库页里切 Tab），
                // 同级还做水平滑动会让人误以为进了下一页。
                // 重页优先降级为淡化（[PageLevel.heavyFirstFrame]）——这条判定要先于方向，
                // 而且**两边都看**（进重页与离开重页同一档，见 [transitionKindFor]）。
                when (
                    transitionKindFor(
                        initialState.heavyFirstFrame,
                        targetState.heavyFirstFrame,
                        initialState.depth,
                        targetState.depth,
                    )
                ) {
                    TransitionKind.Forward -> coverForward()
                    TransitionKind.Back -> coverBack()
                    TransitionKind.Light -> lightTransform()
                }
            }
        },
        contentKey = contentKey,
        label = label,
    ) { target ->
        val active = pageIsCurrent(target, state)
        PageCell(
            target = target,
            active = active,
            stateHolder = stateHolder,
            saveableKey = saveableKey,
            onBack = onBack,
            isSubPage = isSubPage,
            // 覆盖是**两层同时在场**的过渡：谁压在谁上面不能靠组合顺序，必须显式给（见 [coverLayerZ]）。
            // 判据与 `transitionSpec` 里那一档同源：这一格的 depth ←→ 当前目标的 depth；
            // 当前页自己算出来是「同级」，但 [coverLayerZ] 对当前页恒给 0.5。
            zIndex = coverLayerZ(
                isCurrent = active,
                kindFromLayer = transitionKindFor(
                    heavyFrom = state.heavyFirstFrame,
                    heavyTo = target.heavyFirstFrame,
                    initialDepth = target.depth,
                    targetDepth = state.depth,
                ),
            ),
        ) {
            content(target)
        }
    }
}

/**
 * 切换器里的**一格**（单格的 `AnimatedContent` 与两格的 [TwoCellContent] 共用，672 起）。
 *
 * 一格负责的事都在这里，两条路径不许各写一份：
 * 1. **预测性返回**的位移与左缘阴影（每格一份 `PredictiveBackPreview`，见 [PredictivePageBackHandler]）；
 * 2. 绘制层次 [zIndex]（由调用方经 [coverLayerZ] 给）与「这一格现在画不画」[drawn]；
 * 3. `rememberSaveable` 的存取（[stateHolder]）；
 * 4. 下发 [LocalPageActive] / [LocalPageActiveState]：退场中、被盖住的旧页一律放手，
 *    否则用户「连按两次返回」的第二次会被旧页吃掉（顶层双击退出直接失灵）。
 *
 * [presence] / [motion] 只在两格模式下有值：进场 / 退场的进度在**绘制期**读
 * （只改这一层的变换矩阵，不重新布局、不重新记录内容），与手势位移同一条理由。
 */
@Composable
internal fun <S : PageLevel> PageCell(
    target: S,
    active: Boolean,
    stateHolder: SaveableStateHolder,
    saveableKey: (S) -> String,
    onBack: (() -> Unit)?,
    isSubPage: (S) -> Boolean,
    zIndex: Float,
    /** 这一格现在画不画（两格：被盖住的底格在顶格进场期间还要画，落定后就不画了）。 */
    drawn: Boolean = true,
    /** 两格：这一格「在不在位」的进度（1 = 在位；0 = 整页出屏 / 完全透明）。 */
    presence: Animatable<Float, AnimationVector1D>? = null,
    /** 两格：进场 / 退场怎么播。 */
    motion: CellMotion = CellMotion.None,
    /** 两格：非当前格在语义 / 指针 / 焦点三路上都不存在（见 [hiddenLayerIsolation]）。 */
    isolateHidden: Boolean = false,
    content: @Composable () -> Unit,
) {
    // 预测性返回：这一格被系统手势拖动时的位移（0 = 原位，1 = 整页出屏）。
    // 每格一份：提交后旧页带着手势位移退场，这份位移只影响它自己（见 PredictiveBack.kt）。
    val predictive = remember { PredictiveBackPreview() }
    stateHolder.SaveableStateProvider(saveableKey(target)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(zIndex)
                // 手势期间只改变换矩阵：不重新布局、不重新记录内容（与覆盖过渡同一条理由）
                .graphicsLayer {
                    val p = predictive.offset.value
                    if (p != 0f) translationX = p * size.width
                    if (presence != null) {
                        val s = presence.value
                        when (motion) {
                            // 进场从右侧盖上来 / 退场向右滑走：进度 0 = 整页出屏，1 = 在位
                            CellMotion.Cover -> if (s != 1f) translationX += (1f - s) * size.width
                            // 淡化档（同级 / 重页）：进度就是透明度
                            CellMotion.Light -> alpha = s
                            CellMotion.None -> Unit
                        }
                    }
                }
                .drawWithContent {
                    if (!drawn) return@drawWithContent
                    drawContent()
                    // 左缘阴影画在**层外**（露出的那块背景上）：给「被手指拖走」一点厚度。
                    // 跟着手势位移画：665 起提交后旧页带着位移在屏上退场，阴影不能到提交那一刻就断。
                    val p = predictive.offset.value
                    if (p > 0f) {
                        val shadowWidth = 14.dp.toPx()
                        val alpha = 0.16f * p
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Black.copy(alpha = alpha),
                                    1f to Color.Transparent,
                                ),
                                startX = -shadowWidth,
                                endX = 0f,
                            ),
                            topLeft = Offset(-shadowWidth, 0f),
                            size = Size(shadowWidth, size.height),
                        )
                    }
                }
                .then(if (isolateHidden) Modifier.hiddenLayerIsolation(isCurrent = active) else Modifier),
        ) {
            val activeState = rememberPageActiveState(active)
            CompositionLocalProvider(
                LocalPageActive provides active,
                LocalPageActiveState provides activeState,
                // 页面体里要按拖动距离分档返回时，驱动的是这一格自己的位移（见 TieredPredictiveBackHandler）。
                LocalPredictiveBackPreview provides predictive,
            ) {
                // 注册顺序即优先级：这一句在 `content()` **之前** ⇒ 页面自己（或更深一层，
                // 例如文件页的编辑态、决策页里的对话）注册的处理器后注册、优先命中；
                // 只有它们都没接（enabled=false 或不存在）时，这里的默认返回才生效。
                // 退场中的旧页由 `LocalPageActive` 自动放手（见 shouldHandleBack）。
                //
                // 这里用**预测性**返回（手势期间拖动本层），低版本 / 关闭动效时它自己退回
                // `BackHandler`（见 PredictiveBack.kt）；页面内部的 BackHandler 不受影响。
                if (onBack != null && isSubPage(target)) {
                    PredictivePageBackHandler(
                        enabled = true,
                        preview = predictive,
                        onBack = onBack,
                    )
                }
                content()
            }
        }
    }
}

/**
 * 这一档过渡该走哪条路（纯函数，便于单测）。
 *
 * 与页面级的 [transitionKindFor] 同一套语义，但**没有「重页降级」这一档**：
 * 面板只有一屏的一小块，不存在「整页首帧重」的问题；它的降级判据是「同层」（[TransitionKind.Light]）。
 */
internal fun panelTransitionKind(initialDepth: Int, targetDepth: Int): TransitionKind = when {
    targetDepth > initialDepth -> TransitionKind.Forward
    targetDepth < initialDepth -> TransitionKind.Back
    else -> TransitionKind.Light
}

/**
 * **浮层面板内**的切换器（Git 气泡的三档：动作列表 ⇄ 视图）。
 *
 * ## 它和 [PageSwitcher] 的关系
 *
 * 同一套动效语义、同一份常量（[PageMotion]），只有两点不同：
 * 容器不是全屏、**自带层级**（[depthOf] 由调用方给）。所以它和 [PageSwitcher] / [TabSwitcher]
 * 一样下发 [LocalPageActive] —— 退场中的旧档必须放手，否则它会吃掉紧接着的返回键
 * （那条纪律与页面级完全一致，见 [pageIsCurrent]）。
 *
 * ## 位移为什么是「容器宽度的 1/10」
 *
 * 直接复用 [pageEnterTransition]：`slideInHorizontally` 的 lambda 拿到的是**容器**宽度，
 * 而面板容器的宽度就是面板宽度 —— 于是它天然是「面板宽度的 1/10」，
 * 与「整页 1/10 屏」是同一条规格（位移越短，端点速度不连续越不明显）。
 *
 * ## 尺寸变化
 *
 * 面板会随内容变高变矮（动作列表矮、视图高）。**尺寸动画交给 [Modifier.animateContentSize]**
 * （由调用方挂在容器上，规格：`tween(ElementMotion.REVEAL_MS, easing = PageMotion.EnterEasing)`）——
 * 而 [AnimatedContent] 本身不自定义 `sizeTransform`：它会在动画期间把两个尺寸同时插值，
 * 与这里「两段不重叠」的 fade-through 叠在一起就是三件事同时在动。
 *
 * @param depthOf 这一档在第几层（+1 进档 / -1 退档 / 同级则 fade-through）
 */
@Composable
fun <S : Any> PanelSwitcher(
    state: S,
    depthOf: (S) -> Int,
    modifier: Modifier = Modifier,
    label: String = "panel",
    content: @Composable (S) -> Unit,
) {
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = {
            when (panelTransitionKind(depthOf(initialState), depthOf(targetState))) {
                TransitionKind.Forward -> pageEnterTransition(1) togetherWith pageExitTransition(1)
                TransitionKind.Back -> pageEnterTransition(-1) togetherWith pageExitTransition(-1)
                TransitionKind.Light -> fadeIn(
                    tween(PageMotion.FADE_IN_MS, delayMillis = PageMotion.FADE_OUT_MS, easing = PageMotion.EnterEasing),
                ) togetherWith fadeOut(tween(PageMotion.FADE_OUT_MS, easing = PageMotion.ExitEasing))
            }
        },
        contentKey = { it },
        label = label,
    ) { target ->
        val active = pageIsCurrent(target, state)
        val activeState = rememberPageActiveState(active)
        CompositionLocalProvider(
            LocalPageActive provides active,
            LocalPageActiveState provides activeState,
        ) {
            content(target)
        }
    }
}

/**
 * 切换方向：`+1` 前进 / `-1` 返回 / `0` 同级。
 *
 * 抽成纯函数是为了能单测 —— 方向写反（返回时往右进、前进时往左出）是动效里最隐蔽的 bug：
 * 看着「有动画」，但每一处方向都和用户的手指方向相反，用久了会莫名其妙地别扭。
 */
internal fun pageDirection(initialDepth: Int, targetDepth: Int): Int = when {
    targetDepth > initialDepth -> 1
    targetDepth < initialDepth -> -1
    else -> 0
}

/** 这一格该播哪套过渡。 */
internal enum class TransitionKind { Forward, Back, Light }

/**
 * 选过渡：**重页优先降级，其次才看方向**（纯函数，便于单测）。
 *
 * 顺序不能反。反了的话，重页（[PageLevel.heavyFirstFrame]）在「推进」时照样会拿到位移动画 ——
 * 而那正是要避免的组合：位移每帧重新 place + 重叠期多画一页，压在最重的那一帧上。
 *
 * ## 为什么 `heavy` 是**两边**（2026-11-30 用户反馈）
 *
 * 旧签名只看 `targetState.heavyFirstFrame`，于是同一个往返拿到两种形态：
 * 进设置（目标 = 重页）走 fade-through、**从设置退回个人页**（目标 = 个人页，轻）突然变回整页弹簧；
 * 从设置进二级页同理。用户的原话是「设置返回去，它得抖一下」「来回切非常割裂」。
 * 现在 `heavyFrom || heavyTo` 都降级：**与重页相关的每一跳都同一档**，
 * 重页只负责「出现」，不再因为「离开」换一次风格。代价是离开重页那一跳也没有方向位移 ——
 * 那正是想要的：重页只在「进出它」时淡化，别处不受影响。
 *
 * 抽成纯函数而不是写在 `transitionSpec` 里：`transitionSpec` 是 `@Composable` 作用域内的 lambda，
 * 没法直接单测；而「重页必须降级」这条一旦失守，观感上只会表现为「那几个页面还是卡」，
 * 很难反查到是这里。
 */
internal fun transitionKindFor(
    heavyFrom: Boolean,
    heavyTo: Boolean,
    initialDepth: Int,
    targetDepth: Int,
): TransitionKind =
    if (heavyFrom || heavyTo) {
        TransitionKind.Light
    } else {
        when (pageDirection(initialDepth, targetDepth)) {
            1 -> TransitionKind.Forward
            -1 -> TransitionKind.Back
            else -> TransitionKind.Light
        }
    }

/**
 * 「上一页」怎么算（纯函数，便于单测；669）。
 *
 * 切换器只拿得到「这一次的状态」，上一页要靠跟踪：[tracked] 是上一次算出来的上一页，[last] 是上一次
 * 给进来的状态（当时的当前页），[state] 是这一次的状态。
 *
 * - 第一次 / 还是同一页（[samePage]）：原样保持；
 * - 推进（`state.depth > last.depth`）：[last] —— 它就是被盖住的那一页；
 * - 返回 / 同级：null —— 返回后「现在这一页的下面是谁」光看时间顺序不知道（时间上的上一页是刚退掉的
 *   那页，不是栈里垫在下面的那页）；同级切换没有上下层。
 *
 * 「光看时间顺序不知道」是这一步的已知边界：子页栈深度 2 以上时，退回一级后下面那一页（个人主页）要等
 * 下一次推进才重新被跟踪到。两格里它就是「底格该装谁」的唯一判据（见 [nextTwoCells]）——
 * 669 那版带状态的小类 `PreviousPageTracker` 已被两格自己的状态取代（同一份判据），删掉了。
 */
internal fun <S : PageLevel> trackPreviousPage(
    tracked: S?,
    last: S?,
    state: S,
    samePage: (S, S) -> Boolean,
): S? = when {
    last == null -> null
    samePage(last, state) -> tracked
    state.depth > last.depth -> last
    else -> null
}

/**
 * 这一格内容**是不是当前页**（由 [PageSwitcher] / [TabSwitcher] 自动下发）。
 *
 * ## 为什么需要它（返回键被「退场中的旧页」吃掉的根因）
 *
 * `AnimatedContent` 在切换过程中会把**旧页继续留在组合树里**播完退场动画（200~260ms）。
 * 旧页里的 `BackHandler` 也随之仍然注册且 enabled —— Compose 的返回键是「最后注册且启用者胜」，
 * 于是用户「连按两次返回」时的**第二次会被退场中的旧页吃掉**，表现为「按了没反应，得再按一次」。
 *
 * 典型现场：主界面顶层按返回 → 触发「再按一次退出」的第一次（外层 `PageSwitcher` 开始播动画），
 * 用户在动画还没播完时再按一次想退出 App —— 这一下被退场中的 `MainScreen` 吃掉，
 * 于是「再按一次才彻底退出」变成「按两次都没退出」。
 *
 * 修法：页面级返回键统一用 [PageBackHandler]，它会把 [LocalPageActive] 与自身条件取与 ——
 * **只有当前页能抢返回键**，退场中的旧页一律放手，事件自然落到正确的下一层（或系统默认退出）。
 */
val LocalPageActive = staticCompositionLocalOf { true }

/**
 * 「这一层是不是可见」的 **State 版**（[LocalPageActive] 的伴生，两者由切换器一起下发）。
 *
 * ## 为什么还要一份 State
 *
 * [LocalPageActive] 是**组合期**读的：谁在页面体里读它（例如旧版的 `rememberPageResumeTick()`），
 * 谁就会在切页那一帧**整页重组**一次。真机探针（2026-11-29，`[重组] X 第 N 次`）量到：
 * 个人页切一次 Tab，**进入和离开的两页都会重跑页面体**（合 50–70ms 重组），
 * 而其中唯一的原因就是这个「我是不是当前页」的翻转 —— 页面因此无法被 Compose 跳过。
 *
 * 这里再下发一个 `State<Boolean>`：想要「可见性」的页面**不要读 [LocalPageActive]**，
 * 读这个对象、并且**只在 effect / `snapshotFlow` 里读 `.value`**（见 [PageResumeEffect]）。
 * 对象本身引用不变 ⇒ 组合期没有任何依赖 ⇒ 切页不会让页面重组。
 */
val LocalPageActiveState = staticCompositionLocalOf<State<Boolean>> {
    mutableStateOf(true)
}

/**
 * 给某个保活层准备一个「可见性 State」（引用不变，值由 `SideEffect` 同步）。
 *
 * 值在**应用阶段**同步而不是组合期写：组合期写状态会触发额外一轮重组，
 * 而这里要的只是「下一帧的 effect 读到新值」—— 晚一帧没有影响（消费方本来就要等一帧）。
 */
@Composable
fun rememberPageActiveState(active: Boolean): State<Boolean> {
    val state = remember { mutableStateOf(active) }
    SideEffect { state.value = active }
    return state
}

/**
 * 「这一页重新可见时」执行 [block]（**首次组合算一次**）。
 *
 * ## 为什么不是「一个会自增的 tick」
 *
 * 375–377 用的是 `rememberPageResumeTick()`：它返回一个 `Int`，页面把它加进 `LaunchedEffect`
 * 的键。能工作，但有一个结构性的代价 —— 那个 `Int` 是**组合期状态**：
 * [LocalPageActiveState] 在 `snapshotFlow` 里一翻转，tick 就变，页面体为了读新的键**必须重组一次**。
 * 377 的探针读数把这笔账算得很清楚：切一次 Tab，进入页与离开页各重组 50–70ms 的两成来自这里。
 *
 * 现在把「什么时候重新跑」整个搬进 effect：
 * - 组合期只取 [LocalPageActiveState] 这个**对象**（引用不变 ⇒ 没有组合期依赖 ⇒ 页面能被跳过）；
 * - `snapshotFlow { active.value }` 在 effect 里观察值：先吐出当前值 ——
 *   当前页 ⇒ 首次组合就跑一次（与旧 tick = 1 的语义一致）；
 *   组合出来时不可见（保活层）⇒ 等第一次「隐藏 → 可见」再跑；
 * - 之后每次「隐藏 → 可见」再跑一次；**切走时不会取消正在飞的请求**
 *   （`collect` 会先把这一轮跑完，再处理下一次可见 —— 与旧 tick 的取舍一致：
 *   保活页应当允许在后台把加载跑完）。
 *
 * `keys` 变化时 effect 重启并立即跑一次（缓存键 / 账号 / 分支切换都属于这种）。
 * [block] 经 [rememberUpdatedState] 取最新闭包，避免因为 lambda 每次重组都是新实例而读到旧值。
 */
@Composable
fun PageResumeEffect(
    vararg keys: Any?,
    skipInitial: Boolean = false,
    block: suspend CoroutineScope.() -> Unit,
) {
    val active = LocalPageActiveState.current
    val latest = rememberUpdatedState(block)
    LaunchedEffect(*keys) {
        // `snapshotFlow` 会先吐出当前值：首次由它决定「要不要现在跑」。
        // 之后只在 visible == true 的**边沿**跑；隐藏事件不做任何事（不取消在飞的那一轮）。
        //
        // [skipInitial] 给「首次计算已经在组合期的 `remember` 里做过」的调用点用
        // （例如待提交草稿清单）：跳过首次，但「组合出来时不可见」仍然会在第一次可见时补跑。
        var seenInitial = false
        snapshotFlow { active.value }.collect { visible ->
            if (!seenInitial) {
                seenInitial = true
                if (visible && !skipInitial) latest.value.invoke(this)
            } else if (visible) {
                latest.value.invoke(this)
            }
        }
    }
}

/**
 * 页面级返回键（**所有页面都该用它，而不是裸 `BackHandler`**）。
 *
 * `enabled` 只描述「这一页内部有没有要关的东西」（如子页是否打开、是否多选态），
 * 「是不是当前页」由 [LocalPageActive] 统一叠加，调用方不需要关心。
 */
@Composable
fun PageBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    BackHandler(enabled = shouldHandleBack(enabled, LocalPageActive.current), onBack = onBack)
}

/**
 * 根层拦截器专用：**启用那一刻才注册**的返回处理器（侧边工作栏用；485）。
 *
 * ## 为什么不能直接用 [PageBackHandler]
 *
 * `OnBackPressedDispatcher` 的优先级是**注册顺序**（后注册的先被调用），而「组合顺序」只在
 * **同一次组合**里等于注册顺序。根层拦截器在应用启动那一帧就组合完了，它那个回调从此排在
 * 最底下；页面自己的处理器是**之后**（进页面那一帧）才注册的，于是排在后面、优先级更高 ——
 * 根层永远抢不到返回键。
 *
 * 484 真机复验（2026-12-07）：侧轨展开着按返回键**直接回上一页**，侧轨根本没机会逐档退；
 * 481 起就错着。484 的修法是「把 `PageBackHandler` 挪到 `content()` 之后组合」，但那一刻
 * `content()` 里只有首页，救不了这个场景。
 *
 * ## 做法
 *
 * `handle` 由 false 翻成 true 的那一帧**才** `addOnBackPressedCallback`（此刻它排在最后 =
 * 优先级最高），翻回 false 时 `remove`。于是：
 *
 * - 侧栏收起时不注册，返回键原样交给页面（与 [PageBackHandler] 的语义一致）；
 * - 侧栏一打开就排到最后，压过所有**已经**注册的页面处理器；
 * - 侧栏开着时**后出现**的处理器（浮层 / 菜单 / 弹窗）仍然优先 —— 先关自己，正是想要的；
 * - [reRegisterKey] 变化时重新注册一次：组件页 / 子页在同一次组合里新注册的处理器
 *   （组件页内容在拦截器之前组合）不会因为「键没变、effect 不重跑」而排到拦截器后面。
 */
@Composable
fun InterceptingBackHandler(
    enabled: Boolean = true,
    reRegisterKey: Any? = null,
    onBack: () -> Unit,
) {
    val handle = shouldHandleBack(enabled, LocalPageActive.current)
    val currentOnBack by rememberUpdatedState(onBack)
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher ?: return
    val callback = remember {
        object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                currentOnBack()
            }
        }
    }
    DisposableEffect(dispatcher, handle, reRegisterKey) {
        if (handle) dispatcher.addCallback(callback) else callback.remove()
        onDispose { callback.remove() }
    }
}

/**
 * 这一页该不该抢返回键（纯函数，便于单测）。
 *
 * 「按几次才退出」这类行为只有真机连按才试得出来，回归时最难发现，
 * 所以把判定从 composable 里提出来钉住：**退场中的旧页（pageActive=false）永远放手**。
 */
fun shouldHandleBack(enabled: Boolean, pageActive: Boolean): Boolean = enabled && pageActive

/**
 * 返回键语义。
 *
 * 全 App 只有两档：
 * - [ClosePage]：更深的页面先关自己（子页 / 详情 / 多选态…）；
 * - [ExitApp]：**顶层（depth == 0）不再是「回登录首页」**，而是交给
 *   [rememberTopLevelBackAction] 做「再按一次退出应用」（见那个文件的注释：
 *   会话还在却被丢回登录页，是和真实登录状态不符的死状态）。
 *
 * 抽成纯函数是为了能单测：返回键串味（该关页面却退出、该回首页却关页面）只有在
 * 真机上连按才试得出来，回归时最难发现。
 */
enum class BackDisposition { ClosePage, ExitApp }

/** 由路由层级判断返回语义：顶层 → 退出应用（双击确认），其余 → 关页面。 */
fun backDisposition(depth: Int): BackDisposition =
    if (depth <= 0) BackDisposition.ExitApp else BackDisposition.ClosePage

/**
 * 保活列表：把新目的地追加到末尾；已在列表里就**原样返回同一个实例**。
 *
 * 抽成纯函数有两个原因：能单测（顺序稳定 = 叠放次序不随访问次序乱跳）；
 * 以及「原地返回」让调用方在组合期赋值时不触发多余重组（相等值不会 invalidate）。
 */
internal fun <S> keepAliveVisited(visited: List<S>, target: S): List<S> =
    if (visited.contains(target)) visited else visited + target

/**
 * 同级切换（底部 Tab / 同层页）：**保活** —— 访问过的 Tab 留在组合树里，切回**零重建**。
 *
 * ## 为什么改成保活（2026-09）
 *
 * 原先用 `AnimatedContent`：退场动画一结束就把旧内容移出组合树。于是「切走再切回」是
 * **全新一次组合** —— 页面的 `LaunchedEffect` 重跑、缓存重读、列表重新构建。
 * 数据层再怎么优化（L1 同帧命中）也省不掉这一块；用户的原话是
 * 「每次重进页面都要重建页面，浪费时间」。
 *
 * 现在访问过的目的地各占一层，切换只改**可见性**：组合、`remember`、滚动位置、
 * 已解析的数据全部原地保留；完全隐藏后连绘制一起跳过（见 [KeepAliveTab]）。
 *
 * ## 代价与配套（必须一起看）
 *
 * 1. **数据会静默变旧** —— 页面的 `LaunchedEffect(Unit)` 只会跑一次。所以页面要把
 *    「重新可见」当成刷新的触发条件：读 [LocalPageActive]（这一层为 `true` 表示
 *    「我是当前 Tab」）并把它加进 `LaunchedEffect` 的键 —— 重新可见时再走一遍
 *    「先直出缓存 → 按 TTL 决定是否回源」，命中就是同帧（L1），不命中才联网。
 * 2. **后台页仍然活着** —— 它们的数据流订阅、定时器都还在。重活要挂在「可见」条件上，
 *    否则切走的 Tab 会一直在后台干活。
 *
 * ## 保住的还有 `rememberSaveable`
 *
 * 仍然套一层 `rememberSaveableStateHolder`：保活管的是**进程内**不重建，
 * holder 管的是**进程被杀**后重建时从 Bundle 恢复（滚动位置、筛选、展开态）。
 * 两者解决的不是同一个问题，不能互相替代。
 */
@Composable
fun <S> TabSwitcher(
    state: S,
    modifier: Modifier = Modifier,
    label: String = "tab",
    contentKey: (S) -> Any? = { it },
    content: @Composable (S) -> Unit,
) {
    // 组合期直接算新值：值相等时 keepAliveVisited 返回同一个实例 → 不会触发额外重组
    var visited by remember { mutableStateOf(keepAliveVisited(emptyList<S>(), state)) }
    visited = keepAliveVisited(visited, state)

    val stateHolder = rememberSaveableStateHolder()
    Box(modifier) {
        visited.forEach { target ->
            key(contentKey(target) ?: target, label) {
                stateHolder.SaveableStateProvider(target as Any) {
                    KeepAliveTab(active = pageIsCurrent(target, state)) {
                        content(target)
                    }
                }
            }
        }
    }
}

/**
 * 保活的一层：切换只改透明度（沿用 fade-through 的时长与曲线）。
 *
 * - **完全隐藏后不再绘制**：透明度为 0 时 `drawWithContent` 直接返回 —— 组合与状态都留着，
 *   但不再为看不见的页面付绘制代价（隐藏页仍会被布局，那是保活的固有成本）；
 * - **当前页压在最上面**（[zIndex]）：交叉的那几帧里两页同时在屏，新页必须在旧页之上；
 * - 透明度在 `graphicsLayer` / 绘制期读，不触发每帧重组（`Motion.kt` 里那条约定）。
 * - **隐藏层不只是不画**：语义 / 指针 / 焦点三路一起隔离（[hiddenLayerIsolation]）——
 *   「不画」解决的是像素，另外三路才是「用户能不能碰到另一页」（issue #3 P1-9）。
 *   这一步与保活完全不冲突：组合树原样留着，只摘交互。
 */
@Composable
private fun KeepAliveTab(
    active: Boolean,
    content: @Composable () -> Unit,
) {
    val alpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (active) {
            tween(
                PageMotion.FADE_IN_MS,
                delayMillis = PageMotion.FADE_OUT_MS,
                easing = PageMotion.EnterEasing,
            )
        } else {
            tween(PageMotion.FADE_OUT_MS, easing = PageMotion.ExitEasing)
        },
        label = "tab-alpha",
    )
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(if (active) 1f else 0f)
            .graphicsLayer { this.alpha = alpha }
            .drawWithContent { if (alpha > ALPHA_EPSILON) drawContent() }
            // 读屏 / 指针 / 焦点：隐藏页在这三条通道上都不存在（见 [hiddenLayerIsolation]）。
            .hiddenLayerIsolation(isCurrent = active),
    ) {
        val activeState = rememberPageActiveState(active)
        CompositionLocalProvider(
            LocalPageActive provides active,
            LocalPageActiveState provides activeState,
        ) { content() }
    }
}

/**
 * 「是否还在画」的阈值。
 *
 * 不用 `> 0f`：`animateFloatAsState` 的收尾值理论上精确到 0，但浮点插值尾部可能出现 1e-7
 * 这种值 —— 那会让隐藏页继续绘制，保活省下的绘制代价就白留了。
 */
private const val ALPHA_EPSILON = 0.004f

/**
 * 轻过渡：**fade-through**（旧页淡净 → 新页再进，两段不重叠）。
 *
 * 同级切换与重页降级共用这一套。它比交叉淡化多花一点时间（[PageMotion.FADE_OUT_MS] +
 * [PageMotion.FADE_IN_MS]），换来的是**同一时刻只有一页在画** —— 这正是基线上最贵的那笔开销
 * （重叠期两页同时在组合 / 绘制，见 `docs/specs/frame-perf-design.md` §5）。
 * 中段那一瞬空白是有意的：它比「两张都看得见、又都看不清」的糊图清楚得多。
 *
 * 2026-09 的形态变更：从「交叉淡化 + 2% 上浮」改成 fade-through ——
 * 上浮那 2% 每帧要重新 place 整页，而它想表达的语义（「内容被换掉了」）现在由时序表达。
 */
private fun lightTransform(): ContentTransform {
    // 时长走 `MotionRuntime.duration`：减弱档按系统缩放缩短，关闭档 0ms（整段不掉帧地换掉）。
    val out = MotionRuntime.duration(PageMotion.FADE_OUT_MS)
    val enter = fadeIn(
        tween(
            MotionRuntime.duration(PageMotion.FADE_IN_MS),
            delayMillis = out,
            easing = PageMotion.EnterEasing,
        ),
    )
    val exit = fadeOut(tween(out, easing = PageMotion.ExitEasing))
    return enter togetherWith exit
}

/**
 * 前进：**新页整页从右侧盖上来**（弹簧），旧页零位移、静止作底。
 *
 * ## 为什么旧页用「延迟 1ms 的淡化」而不是 `ExitTransition.None`
 *
 * `None` 会**当帧**把旧页移出组合树 —— 新页还没盖满，左边那条缝就露出底色。
 * 这里让旧页保持不透明 [CoverMotion.holdMs]（= 当前档位弹簧的**解析落定时间**，标准档约 320ms）之后才消失：那一下没有像素变化
 * （新页已经完全挡住它），代价是这段时间多画一页 —— 覆盖本来就要求两层在同一帧里都在。
 *
 * ## 为什么不需要「起播门控」（[PageMotion.ENTER_DELAY_MS]）
 *
 * 老那版（1/10 屏位移 + 淡入）要延迟起播，把目标页首帧的重活挪到动画开始之前。覆盖不需要：
 * 新页的第一帧在**侧边外**（屏幕上看不见），首帧重活本来就发生在观众看不见的地方；
 * 真重的页又有 [PageLevel.heavyFirstFrame] 降级兜底。
 */
private fun coverForward(): ContentTransform =
    slideInHorizontally(animationSpec = CoverMotion.slideSpec()) { fullWidth -> fullWidth } togetherWith
        fadeOut(tween(durationMillis = 1, delayMillis = CoverMotion.holdMs()))

/**
 * 返回：**旧页整页向右滑走**（弹簧），新页当帧就在下面就位。
 *
 * 这是覆盖的镜像。若返回也让「新页盖上来」，用户读到的会是「又进了一页」而不是「退回上一页」，
 * 所以这里动的是**走掉的那一页**；屏幕仍然只有一个运动体（[coverLayerZ] 把旧页压到上面）。
 */
private fun coverBack(): ContentTransform =
    EnterTransition.None togetherWith
        slideOutHorizontally(animationSpec = CoverMotion.slideSpec()) { fullWidth -> fullWidth }

/**
 * 覆盖过渡里某一格内容的绘制层次（纯函数，便于单测）。
 *
 * 淡化档（同级 / 重页）两段不重叠，层次无所谓；覆盖档**两层同时在场**，必须显式定：
 *
 * - 当前页恒为 `0.5`；
 * - 旧页在**前进**时 `0`（被新页盖住）、在**返回**时 `1`（压在已经就位的新页之上 ——
 *   否则「滑走露出下面那页」会变成「被下面那页盖住」）。
 *
 * `kindFromLayer` 由**这一格自己的 `depth`** 与**当前目标的 `depth`** 比出来，与 `transitionSpec`
 * 里那一档同源 —— 于是不依赖 `AnimatedContent` 的内部绘制次序（那是个实现细节，不该成为正确性前提）。
 */
internal fun coverLayerZ(isCurrent: Boolean, kindFromLayer: TransitionKind): Float = when {
    isCurrent -> 0.5f
    kindFromLayer == TransitionKind.Back -> 1f
    else -> 0f
}

/**
 * 供页面自行组合时复用（当前调用方是浮层面板 [PanelSwitcher]）：仍是**旧的**「1/10 屏位移 + 淡化」
 * 那一套，**不是**层级页现在用的覆盖（见 [coverForward]）。
 */
fun pageEnterTransition(dir: Int): EnterTransition =
    slideInHorizontally(
        tween(PageMotion.ENTER_MS, delayMillis = PageMotion.ENTER_DELAY_MS, easing = PageMotion.EnterEasing),
    ) { w ->
        dir * (w * PageMotion.SLIDE_FRACTION).toInt()
    } + fadeIn(
        tween(PageMotion.ENTER_MS, delayMillis = PageMotion.ENTER_DELAY_MS, easing = PageMotion.EnterEasing),
    )

/** 与 [pageEnterTransition] 配对的退场：原地淡出（同样受门控延迟）。 */
fun pageExitTransition(dir: Int): ExitTransition =
    fadeOut(
        tween(PageMotion.EXIT_FADE_MS, delayMillis = PageMotion.ENTER_DELAY_MS, easing = PageMotion.ExitEasing),
    )
