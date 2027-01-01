package com.branchbase.ui.navigation

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.branchbase.theme.Primer
import com.branchbase.uikit.adaptive.AdaptiveContent
import com.branchbase.uikit.adaptive.LocalLayoutPlan
import com.branchbase.ui.rail.FloatingBarReservedRuntime
import com.branchbase.uikit.navigation.rememberImeVisible
import com.branchbase.uikit.theme.ElementMotion
import com.branchbase.uikit.theme.MotionRuntime
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** 悬浮槽位的横向留白（栏与屏幕左右边缘的距离）。 */
private val FloatingSlotHorizontal = 12.dp

/** 悬浮槽位的纵向留白（栏与内容区 / 手势条的距离）。 */
private val FloatingSlotVertical = 8.dp

/**
 * 栏的投影允许画到栏外多远（上下各留这么多）。
 *
 * 包着栏的那层裁剪（见 [FloatingNavigationShell] 里的 `drawWithContent`）只为侧滑预览裁**右边**；
 * 上下若按栏高裁，实心栏的 `cardShadow(clip = false)` 与玻璃栏按下时滑块的投影会在栏沿被切平
 * （2027-01-01 真机截图）。最远的是实心栏 `Float` 档的远层：下偏 16dp + 模糊 32dp + 扩散 3dp ≈ 51dp。
 */
private val BarShadowRoom = 64.dp

/** 预组合（不可见）的栏往下挪多远：远超任何屏幕高度，保证它不在命中测试范围里。 */
private val ParkedBarOffset = 4000.dp

/**
 * 悬浮栏在屏幕底部**实际占掉的高度**：栏高 + 上下留白（不含系统手势条）。
 *
 * 栏是覆盖层（内容铺满、栏盖在底部），所以页面里贴底的浮动件
 * —— 消息页的筛选悬浮球、它上方的面板、多选条、撤销条 —— 必须自己让开这一段，
 * 否则会被栏压住（2026-10-08：消息页筛选球被悬浮导航栏遮挡）。
 *
 * 上下那 8dp 留白不是装饰：栏自己就带着它，页面只让到 `ContainerHeight` 仍会与栏贴脸。
 */
val FloatingBarReservedHeight: Dp = FloatingSlotVertical * 2 + GlassBackdrop.ContainerHeight

/**
 * 把实测的「栏占掉多高」下发给页面内容（首帧退回名义值 [FloatingBarReservedHeight]；
 * 栏收起时**不归 0**，理由见 [FloatingNavigationShell] 里的注释）。页面一律读这个值，
 * 不要自己写死 80dp。
 *
 * ## 为什么是 `compositionLocalOf` 而不是 `staticCompositionLocalOf`（M2 415 / review #4 P1-13）
 *
 * 这个值**不是编译期常量**：它是 `onSizeChanged` 量出来的真实栏高，第 2 帧才从名义值变成实测值。
 * `staticCompositionLocalOf` 的契约是「值几乎不变，变了就让 Provider 下**整棵子树**重组」——
 * 于是进主界面 / 仓库页 / 个人页的第二帧各有一次全树重组，而读者只有 3 处
 * （贴底浮动件的让位：[FloatingBarAwareLists]、消息页筛选球、决策页贴底按钮）。
 * 换成动态 local 后，值变化只让**真正读它**的那几个组合作用域重组。
 *
 * 代价：动态 local 每次读都要向 CompositionLocalMap 登记读者（静态版只查一次表）。
 * 读者只有 3 处、值只在栏高变化时改，这个代价远小于一次全树重组。
 */
val LocalFloatingBarReservedHeight = compositionLocalOf { 0.dp }

/**
 * 带底部导航栏的页面骨架：**导航栏的槽位在这里，不在页面切换器里**。
 *
 * 全项目只有三处「带底部导航栏的骨架」（主界面 / 仓库页 / 个人页），都走这个壳子；
 * 壳子只负责三件事：内容区、导航栏槽位、两者的内边距契约。**导航栏长什么样不归它管** ——
 * [bar] 是调用方传进来的（实心悬浮栏 / 玻璃栏），换材质改的是 bar 的实现与参数，
 * 不是这个壳子，也不用动三处调用点。
 *
 * ## 只有一种形态：悬浮
 *
 * 2026-12-06 起壳子**只有悬浮形态**（原来的「占位形态」随三处整宽栏一起删掉了）：
 * 底栏全局统一为悬浮胶囊，材质由设置里的「悬浮玻璃导航栏」开关决定
 * （实心胶囊 [FloatingBar] / 液态玻璃 [GlassBar]），版式与槽位完全一样。
 *
 * | | 悬浮形态 |
 * |---|---|
 * | 布局 | `Box`：内容铺满，栏**盖**在底部 |
 * | 栏身后 | 是真实的页面像素 —— 玻璃能采到东西 |
 * | 内边距 | 回传 0（见下，这里刻意不留白） |
 * | 栏槽位留白 | 12dp 左右 / 8dp 上下（胶囊与内容之间的缝） |
 *
 * ## 为什么不给尾部留白（这条是采样成立的前提，不是省事）
 *
 * 三处调用点拿到 [PaddingValues] 后都写成 `Box(Modifier.fillMaxSize().padding(contentPadding))`
 * ——那是**容器级**内边距，会把页面整个顶到栏上方。于是栏身后的录制图层里什么都没有，
 * 玻璃采到的是一块纯色：花了一次整页离屏绘制，观感却和「不采样」一模一样。
 *
 * 所以这个形态回传 0：内容从栏下方穿过去，玻璃才有东西可糊。
 * 「滚到底时最后一条能不能从栏后面滚出来」是**各页自己列表的 `contentPadding`** 该管的事
 * （滚动容器的尾部留白不改变视口高度，内容照常从栏后经过），壳子替不了 —— 这是已知边界，
 * 由 [FloatingBarAwareLists] 统一补尾部留白。
 *
 * ## 为什么栏必须待在切换器外面（这不是洁癖，是 bug）
 *
 * [PageSwitcher] / [TabSwitcher] 是 `AnimatedContent`，同级切换会播
 * `PageTransitions.lightTransform()`（今天是**纯交叉淡化**；2026-09 之前还带 2% 高的垂直位移）。
 * 栏如果长在切换器**里面**，切一次 Tab 就被动一次：当年那 2% 的位移让旧栏一边淡出一边上移、
 * 新栏从下方一边淡入一边归位，两栏同时在屏上错位叠着 —— 用户看到的就是「切页面时导航栏上下跳」。
 * 位移撤掉之后这条**规则仍然不变**，理由是另外两条：
 * 1. **页面切换只该动页面，不该动外壳**；
 * 2. 悬浮栏要求内容从栏下方穿过去（栏不占位），占位式的 `Scaffold.bottomBar` 做不到；
 *    半透明 / 模糊栏如果还在 `AnimatedContent` 里，父级淡入淡出还会和栏自己的 α 相乘，
 *    模糊层也会被每帧重建（掉帧 + 采样到不该采的东西）。
 *
 * ## 内边距契约
 *
 * [content] 拿到的 [PaddingValues] 由壳子算 —— **今天是 0**（内容必须从栏下穿过，理由见上）。
 * 调用点一律只允许 `Modifier.padding(contentPadding)`，不许自己写死栏高或凑数字：
 * 将来要留白时，改的只有壳子这一处。
 *
 * ## 栏的进出由自己负责
 *
 * `barVisible=false`（例如从 Tab 骨架进了全屏详情页）时栏[ElementMotion.REVEAL_MS] 淡出；
 * 栏是覆盖层，所以系统手势条的内边距由**壳子**补那一条（没有别人替它让位，
 * 栏自己再补就是叠两层）。
 *
 * ## 手势预览时栏跟着露出来（708）
 *
 * 侧滑返回时，被拖走的那一页露出身后的缓存页（见 [BackCacheContent]）；底栏在切换器**外面**，
 * 不会跟着那一页走，所以由壳子按同一份手势预览（[BackReveal]）把栏露出来：
 * 只画露出的那一条（右边还盖着正在被拖走的那一页），提交后那一页滑出屏、栏自然全露。
 * [barVisibleBelow] 告诉壳子「按返回会落到的上一页带不带栏」—— 带的话栏提前留在组合里
 * （不画、不接受点按），手势第一帧就能露出来。
 *
 * ## 键盘弹起时栏必须收起（issue #3 P0-3）
 *
 * 键盘占着屏幕底部，而栏也在底部：两者叠在一起时，最后一行输入框 / 页面底部的确认按钮
 * 会落在栏与键盘之间，甚至直接被盖住。这里不把「键盘」塞进每个页面的 `barVisible` 判定，
 * 而是壳子自己合成：`barShown = navigationBarVisible(barVisible, imeVisible)`
 * （纯函数，真值表在 `ImeInsetsTest`）。
 *
 * 栏是覆盖层，收起它**不会**把内容区抬高，页面里贴底的浮动件
 * （筛选球 / 多选条 / 决策页确认按钮）仍按 [LocalFloatingBarReservedHeight] 让位。
 * 键盘可见时那个值下发 0 —— 底部现在是键盘，没有栏需要躲。
 */
@Composable
fun NavigationShell(
    bar: @Composable () -> Unit,
    barVisible: Boolean = true,
    /**
     * 按返回会落到的**上一页**带不带栏（手势预览时栏要不要跟着露出来）。
     *
     * 由宿主按真实返回栈给（例如 `backCache(route).firstOrNull() is MainRoute.Tabs`）。
     * 默认 false：给不出就不预览栏（页面的预览不受影响）。
     */
    barVisibleBelow: Boolean = false,
    modifier: Modifier = Modifier,
    containerColor: Color = Primer.BackgroundPrimary,
    content: @Composable (PaddingValues) -> Unit,
) {
    // 只在可见性翻转时重组一次（见 ImeInsets.kt 的 rememberImeVisible）；
    // 键盘升降动画本身由根的 imePadding() 在布局期消化。
    val imeVisible = rememberImeVisible()
    val barShown = navigationBarVisible(barVisible, imeVisible)
    // 壳子这一份手势预览：壳子里的那个切换器认领它（见 LocalShellReveal），栏按它露出来。
    val reveal = remember { BackReveal() }
    FloatingNavigationShell(
        bar = bar,
        barVisible = barShown,
        imeVisible = imeVisible,
        barVisibleBelow = barVisibleBelow,
        reveal = reveal,
        modifier = modifier,
        containerColor = containerColor,
        content = content,
    )
}

/**
 * 悬浮形态：内容铺满 + 栏盖在底部 + 整页内容录进 [androidx.compose.ui.graphics.layer.GraphicsLayer]
 * 供栏采样。
 *
 * 三个顺序是**刚性**的，换一换就出问题：
 * 1. 录制发生在内容自己的绘制阶段、回放紧跟其后 —— 屏幕上的页面与录到的图层是同一帧，
 *    不像「截屏再糊」那样慢一帧（快速滚动时玻璃里会透出上一帧的画面）；
 * 2. 栏在内容**之后**绘制 —— 否则它采样到的是这一帧还没录完的图层；
 * 3. 录制挂在**铺满全屏**的那一层上，[content] 拿到的内边距是 0 ——
 *    录制层一旦被内边距缩到栏的上沿，玻璃就采不到自己身后的那块像素（采到的是空的）。
 *
 * 录制与采样都由上游 `io.github.kyant0:backdrop` 承担（见 [LocalBackdrop] 的说明）：
 * 本壳子只负责「给哪块内容挂录制、什么时候挂、把图层交给谁」。
 * 实心栏不采样，但同一份槽位与让位契约对它照样成立 —— 所以两种材质共用这一条路径。
 */
@Composable
private fun FloatingNavigationShell(
    bar: @Composable () -> Unit,
    barVisible: Boolean,
    imeVisible: Boolean,
    barVisibleBelow: Boolean,
    reveal: BackReveal,
    modifier: Modifier,
    containerColor: Color,
    content: @Composable (PaddingValues) -> Unit,
) {
    val liveBackdrop = rememberLayerBackdrop()
    // 栏高/上下留白由布局判定引擎给：横屏手机收窄，平板保持 64dp。
    val navPlan = LocalLayoutPlan.current.nav
    // 静止底：正文 WebView 在屏时用它顶上（见 [LiveBackdropGate]）——
    // 材质（高光 / 投影 / 折射 / 模糊）照旧走 `drawBackdrop`，只是身后换成主题底色。
    // 用 `remember(containerColor)` 把 lambda 钉住，否则每次重组都会新建一个 Backdrop。
    val flatBackdrop = rememberCanvasBackdrop(
        remember(containerColor) { { drawRect(color = containerColor) } },
    )

    // 手势预览：被拖走的那一页正在露出身后的缓存页（`revealing` 只在「开始露 / 露完」时翻一次，
    // 进度本身在绘制期读）。被露出来的那一页带不带栏，在手势**开始那一刻**记下来 ——
    // 提交后路由变了，`barVisibleBelow` 已经是新路由的判据，不能再拿它当答案。
    val revealing by remember { derivedStateOf { reveal.edge > 0f } }
    var revealWantsBar by remember { mutableStateOf(false) }
    LaunchedEffect(revealing) { revealWantsBar = revealing && barVisibleBelow }
    val revealed = revealWantsBar && revealing && !imeVisible

    // 录制只在「栏可见（或正被预览出来）**且** 没有 interop 正文在屏 **且** 这个平台真能把采样糊掉」时才挂：
    // 录制是一次额外的整页离屏绘制（内容每帧被画两遍），栏收了还录就是拿滚动帧率换一个
    // 没人看的图层；而 API 31 以下 `blur` 是空操作（`GlassBar` 那边也不会去采样），录了也没人用。
    val live = LiveBackdropGate.allowed
    val record = live && (barVisible || revealed) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    // 栏占掉多高：**量**出来的，不是推出来的 —— 栏自己带着 `navigationBarsPadding()`，
    // 手势条高度、分屏、横屏都会改这个数，量一次就永远对。首帧还没量到时退回名义值
    // [FloatingBarReservedHeight]（栏高 + 上下留白），所以第一帧不会跳。
    var barHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    // **不随可见性翻 0**：这个值决定页面里贴底浮动件（筛选球 / 多选条 / 撤销条）让开多少，
    // 一翻 0 页面就要重排一次 —— 而栏是覆盖层，页面本来就不该为它的进出改尺寸。
    // 量不到时退回名义值，所以第一帧也不会跳。
    val reservedBottom = with(density) {
        if (barHeightPx > 0) barHeightPx.toDp() else navPlan.height + navPlan.verticalSlot * 2
    }

    // 侧边工作栏挂在**根层**（在壳子之外），读不到下面那个 Provider —— 同一个合成值另写一份
    // 进进程级运行时，根层再下发一份同名 local（`FloatingBarReservedRuntime` 的注释）。
    // 声明与下面那行 `provides` 一个字不动：三支源码级钉子因此一支都不撞。
    // ⚠️ 合成值必须与下面那行 `provides` **完全同值**（只按 imeVisible 翻 0）：三个壳
    // （主界面 / 仓库页 / 个人页）同时在组合树里，谁最后重组谁写进进程级 state；多带一个
    // `!barVisible` 条件的话，外层壳（仓库页是 MainScreen 的 PageSwitcher 里的一页，外层
    // `barVisible` 恒为 false）单独重组一次就把值写成 0 —— 根层读到 0，侧栏底边掉到屏幕底、
    // 从底栏底下穿过去。三个壳的栏几何一致，所以不需要按页面活跃门控。
    val railReserved = if (imeVisible) 0.dp else reservedBottom
    SideEffect { FloatingBarReservedRuntime.reserved = railReserved }

    Box(modifier = modifier.fillMaxSize().background(containerColor)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (record) Modifier.layerBackdrop(liveBackdrop) else Modifier),
        ) {
            // 内容照旧铺到栏下方（见文件头），但把「栏占掉多高」下发给页面：
            // 贴底浮动件（筛选球等）按它抬起，列表尾部留白也按它算。
            CompositionLocalProvider(
                // 键盘占住底部时不再需要给栏让位：底部已经是键盘，页面的贴底浮动件
                // 直接落在键盘上沿（根的 imePadding 已经把整页抬上去）。
                LocalFloatingBarReservedHeight provides if (imeVisible) 0.dp else reservedBottom,
                // 壳子里的那个切换器认领这一份预览（格子会把它置空，更里层的切换器各用各的）
                LocalShellReveal provides reveal,
            ) {
                // 刻意回传 0：内容必须铺到栏下方，录制图层里才有可采的像素（见文件头）。
                AdaptiveContent {
                    content(PaddingValues(0.dp))
                }
            }
        }

        // 栏的显隐：平时淡入淡出。手势预览时它早就在屏上（只是被拖走的那页盖着），
        // 提交那一刻直接就位、不再从 0 淡入。
        val parkedOffsetPx = with(LocalDensity.current) { ParkedBarOffset.roundToPx() }
        val barAlpha = remember { Animatable(if (barVisible) 1f else 0f) }
        // parked：栏已经**完全淡出**、只是预组合着（上一页带栏时留在组合里等手势）。
        // 708 首版把这条写反了（淡出播完反而一直留着），淡出的栏挡在里层页面的底栏上面、点不动。
        var parked by remember { mutableStateOf(!barVisible) }
        LaunchedEffect(barVisible) {
            if (barVisible) {
                parked = false
                if (revealed && reveal.source != null) barAlpha.snapTo(1f)
                else barAlpha.animateTo(1f, tween(MotionRuntime.duration(ElementMotion.REVEAL_MS)))
            } else {
                barAlpha.animateTo(0f, tween(MotionRuntime.duration(ElementMotion.REVEAL_MS)))
                parked = true
            }
        }
        // 预组合（不可见）的栏：不画、不接受点按、不占读屏与焦点
        val hidden = parked && !barVisible && !revealed
        // 栏在四种情况下留在组合里：可见 / 正在淡出 / 上一页带栏（预组合） / 正被预览出来
        val keepBar = barVisible || barVisibleBelow || revealed || !parked
        if (keepBar) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    // 量出「栏到底占了多少」：含手势条内边距 + 上下留白 + 栏高，
                    // 这个数经 `LocalFloatingBarReservedHeight` 下发给页面（见上）。
                    .onSizeChanged { barHeightPx = it.height }
                    .padding(
                        horizontal = FloatingSlotHorizontal,
                        vertical = navPlan.verticalSlot,
                    )
                    // 预组合的栏挪到屏幕外：alpha 0 的层照样吃命中测试（见 HiddenLayer.kt），
                    // 留在原位会挡住里层页面自己的底栏（个人页 / 仓库页）。`offset` 只挪摆放位置，
                    // 不重新量 —— 栏的大小与让位高度都不变。
                    .offset { IntOffset(0, if (hidden) parkedOffsetPx else 0) }
                    .graphicsLayer {
                        // 手势预览：栏整条按原样画（它早就在屏上，只是被拖走的那页盖着）。
                        // 只在「上一页带栏」时才这样画 —— 上一页没有栏的页面不该露出半条栏。
                        alpha = if (revealed && reveal.source != null) 1f else barAlpha.value
                    }
                    .drawWithContent {
                        // 只画露出来的那一条：右边还盖着正在被拖走的那一页
                        val edge = if (revealed && reveal.source != null) reveal.edge * size.width else size.width
                        if (edge <= 0f) return@drawWithContent
                        // 上下不按栏高裁：投影要画到栏外（见 [BarShadowRoom]），否则会在栏沿留下一条硬边
                        val room = BarShadowRoom.toPx()
                        clipRect(
                            top = -room,
                            right = edge.coerceAtMost(size.width),
                            bottom = size.height + room,
                        ) { this@drawWithContent.drawContent() }
                    }
                    .then(if (hidden) Modifier.hiddenLayerIsolation(isCurrent = false) else Modifier),
                contentAlignment = Alignment.BottomCenter,
            ) {
                CompositionLocalProvider(
                    LocalBackdrop provides if (live) liveBackdrop else flatBackdrop,
                ) {
                    bar()
                }
            }
        }
    }
}
