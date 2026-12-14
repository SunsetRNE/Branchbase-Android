package com.branchbase.uikit.rail

import androidx.compose.ui.unit.LayoutDirection

/**
 * 侧栏的**四档状态**（收起 / 展开 / 组件页 / 子页）与全部纯函数。
 *
 * ## 为什么是一个 sealed 状态，而不是几个 Boolean
 *
 * 选中态、遮罩、组件页内容、层级全部从**同一个**状态派生（[selectedComponentOf] / [railDepth]），
 * 所以任何一条外部关闭路径（点遮罩、收起侧栏、条件件消失、页面切换）只要改这一个值，
 * 选中态就**不可能**留在那儿说谎 —— 选中态是「这枚组件页正开着」的陈述，页面关了而高亮还在，
 * 用户会以为再点一下能收起（实际是再开一次）。
 *
 * ## 为什么这个文件几乎零 import
 *
 * 状态机是纯逻辑：JVM 单测不需要 Compose 运行时，也不需要图标与颜色。
 * 容器与两个宿主都只依赖这里给出的纯函数，不各自再写一份层级判定。
 * 581 起只多一个布局方向枚举 [LayoutDirection]（握柄换边要按它换算物理左右，见 [railSideAfterDrag]）。
 *
 * ## 返回顺序
 *
 * 子页 → 组件页 → 侧栏收起 → 页面返回（`docs/specs/side-rail-design.md` §4.2 / §4.13）。
 * 侧栏这一层**只挂一个**返回处理器（`enabled = railDepth(stage) > 0`），由**宿主**挂 ——
 * 容器所在的模块没有 activity 依赖，物理上挂不了，也不该挂。
 */
sealed interface RailStage {

    /** 只有一枚贴边握柄：不占位、正文不重排。 */
    data object Collapsed : RailStage

    /** 侧栏本体展开，没有组件页。 */
    data object Expanded : RailStage

    /** 组件页开着（该组件选中）。 */
    data class Sheet(val componentId: String) : RailStage

    /** 组件页里的子页（父组件**保持选中**：选中的是组件，不是页）。 */
    data class SubSheet(val componentId: String, val subId: String) : RailStage
}

/**
 * 层级：收起 0 / 展开 1 / 组件页 2 / 子页 3。
 *
 * 供返回键与方向判定共用 —— 两处各写一遍的话，方向写反只会表现成「动画照播但方向不对」，很难查。
 */
fun railDepth(stage: RailStage): Int = when (stage) {
    RailStage.Collapsed -> 0
    RailStage.Expanded -> 1
    is RailStage.Sheet -> 2
    is RailStage.SubSheet -> 3
}

/**
 * 返回：逐层退一层；已在收起时原地不动（返回键不该把侧栏弹开）。
 *
 * 穷尽 `when`：新增一档时编译器会拦着不让漏。
 */
fun railBack(stage: RailStage): RailStage = when (stage) {
    RailStage.Collapsed -> RailStage.Collapsed
    RailStage.Expanded -> RailStage.Collapsed
    is RailStage.Sheet -> RailStage.Expanded
    is RailStage.SubSheet -> RailStage.Sheet(stage.componentId)
}

/**
 * 点握柄：收起态 → 展开；其余**逐档退一层**（与返回键同一条链路）。
 *
 * 484：握柄不再是「一次收起到底」的销毁键，① 段那枚重复的「收起」叉也删掉了 ——
 * 侧轨上只剩这一条「展开 / 退一步」的出口（另一条是系统返回键）。
 */
fun railHandleTap(stage: RailStage): RailStage =
    if (railDepth(stage) == 0) RailStage.Expanded else railBack(stage)

/**
 * 点一枚组件型按钮。
 *
 * - 展开 → 组件页；
 * - 组件页里再点**同一枚** → 收起组件页（清选中）；
 * - 组件页 / 子页里点**另一枚** → 选中态换到那一枚（组件页换内容，不叠两层）。
 *
 * 收起态没有组件按钮可点，契约没有规定这一行；这里取「直接落在组件页」而不是静默不动 ——
 * 宿主拿它做深链接直达（一次调用就落在某个组件页）时不必先展开再点一次，
 * 而容器在层级 ≥ 1 时画本体，所以状态仍然自洽。
 * 子页里点同一枚组件：关掉子页、回到组件页（父组件保持选中）。
 */
fun railSelect(stage: RailStage, componentId: String): RailStage = when (stage) {
    RailStage.Collapsed -> RailStage.Sheet(componentId)
    RailStage.Expanded -> RailStage.Sheet(componentId)
    is RailStage.Sheet ->
        if (stage.componentId == componentId) RailStage.Expanded else RailStage.Sheet(componentId)
    is RailStage.SubSheet -> RailStage.Sheet(componentId)
}

/**
 * 组件页里开子页：`Sheet(c)` → `SubSheet(c, subId)`；父组件保持选中。
 *
 * 已经在子页里再开一个子页 = 换子页。展开 / 收起态没有组件页可开子页，原样返回。
 */
fun railOpenSub(stage: RailStage, subId: String): RailStage = when (stage) {
    is RailStage.Sheet -> RailStage.SubSheet(stage.componentId, subId)
    is RailStage.SubSheet -> RailStage.SubSheet(stage.componentId, subId)
    RailStage.Collapsed -> stage
    RailStage.Expanded -> stage
}

/**
 * 外部关闭的统一入口（点遮罩 / 收起侧栏 / 页面切换）：组件页与子页都回到展开态。
 *
 * 收起态与展开态原样返回 —— 「外部关闭」只关组件页，不动侧栏本体。
 */
fun railCloseSheet(stage: RailStage): RailStage = when (stage) {
    is RailStage.Sheet -> RailStage.Expanded
    is RailStage.SubSheet -> RailStage.Expanded
    RailStage.Collapsed -> stage
    RailStage.Expanded -> stage
}

/**
 * 声明变化后的归一：正开着的组件**不再可用** → 收起组件页（否则「页面上已经没有图片了，
 * 看图组件页还开着」就是侧栏在说谎）。
 *
 * **只清自己那一枚**：另一个宿主正开着的组件页不受影响（共存时一方缺席不误清另一方）。
 * 子页的 `subId` 不参与判定 —— 契约只按组件 `id` 归一。
 *
 * 577：调用方传的是**可用**的组件 id —— 484 起组件恒声明、置灰不消失，
 * 「不再声明」与「声明着但置灰」都算不可用。
 */
fun railAfterDeclarationChange(stage: RailStage, available: Set<String>): RailStage = when {
    stage is RailStage.Sheet && stage.componentId !in available -> RailStage.Expanded
    stage is RailStage.SubSheet && stage.componentId !in available -> RailStage.Expanded
    else -> stage
}

/** 选中的组件（派生值，不是独立 state）：子页打开时返回父组件。 */
fun selectedComponentOf(stage: RailStage): String? = when (stage) {
    is RailStage.Sheet -> stage.componentId
    is RailStage.SubSheet -> stage.componentId
    RailStage.Collapsed -> null
    RailStage.Expanded -> null
}

/**
 * 方向：`+1` 进一层 / `-1` 退一层 / `0` 同层（组件页之间互切）。
 *
 * 与页面级的方向判定同形但**不共用函数**：两边的层级来源不同，硬凑成一个只会让两边都难改。
 */
fun railDirection(from: RailStage, to: RailStage): Int {
    val delta = railDepth(to) - railDepth(from)
    return when {
        delta > 0 -> 1
        delta < 0 -> -1
        else -> 0
    }
}

/**
 * 状态的**日志名**（稳定、与界面语言无关）。
 *
 * 界面上的标签会跟着语言变，而日志要能 grep —— 所以用状态名与稳定的组件 `id`，不用标签。
 */
fun railStageLogName(stage: RailStage): String = when (stage) {
    RailStage.Collapsed -> "Collapsed"
    RailStage.Expanded -> "Expanded"
    is RailStage.Sheet -> "Sheet(${stage.componentId})"
    is RailStage.SubSheet -> "SubSheet(${stage.componentId},${stage.subId})"
}

/** 停靠边。默认右（用户裁决「停靠默认右」）。 */
enum class RailSide { Left, Right }

/**
 * 停靠：只有**边**。
 *
 * 484：握柄**固定在可用区的垂直中线**（DSH-Sugar 的形态），纵向不再可拖、不再记位置 ——
 * 展开 / 收起时握柄也不动（原先展开会被钉到顶栏下面，用户报「按动会往上跑」）。
 */
data class RailDock(val side: RailSide = RailSide.Right)

/**
 * 握柄松手后停在哪一边：**过中线换边**。
 *
 * [releaseX] 是握柄中心在窗口里的横坐标（**物理像素** —— 指针事件给的就是物理坐标）；
 * 窗口宽度未知（首帧还没量到）时保持原边。
 *
 * 581：[RailSide] 是**逻辑边**（`Right` = 布局的 end 侧），所以要按布局方向换算 —— RTL 下屏幕左侧是 `Right`。
 * 本体、组件页、浮层本来就跟着布局方向走，只有握柄原先按物理像素算，RTL 下会与本体分处两侧。
 */
fun railSideAfterDrag(
    releaseX: Float,
    width: Float,
    current: RailSide,
    layoutDirection: LayoutDirection,
): RailSide {
    if (width <= 0f) return current
    val physicallyLeft = releaseX < width / 2f
    return if (physicallyLeft == (layoutDirection == LayoutDirection.Ltr)) RailSide.Left else RailSide.Right
}

/**
 * 握柄命中区的静止横坐标（587，用户裁决「轨道铺开了握柄也要跑到侧轨位置」）。
 *
 * [atPhysicalEnd]：停靠边在物理屏幕的右端吗（停右 + LTR、停左 + RTL）。
 * [progress] 是**本体**那段展开 / 收起进度的同一个值：收起态（0）命中区贴屏幕边；展开态（1）贴**侧轨本体的内侧**
 * （朝正文的那条边），命中区整个落在本体那一列里、不盖正文。握柄读的是本体那一个进度，不是第二个运动体。
 */
internal fun railHandleRestX(
    atPhysicalEnd: Boolean,
    containerWidthPx: Float,
    railWidthPx: Float,
    hitWidthPx: Float,
    progress: Float,
): Float {
    val collapsed = if (atPhysicalEnd) containerWidthPx - hitWidthPx else 0f
    val expanded = if (atPhysicalEnd) containerWidthPx - railWidthPx else railWidthPx - hitWidthPx
    return collapsed + (expanded - collapsed) * progress
}

/**
 * 握柄胶囊在命中区里的横向位置（587）：收起态贴屏幕边那一端，展开态贴本体内侧那一端。
 *
 * 胶囊离命中区那一端 [insetPx]（`RailHandleInset`），按下 / 拖动中加粗时仍然贴着那一端。
 */
internal fun railHandlePillX(
    atPhysicalEnd: Boolean,
    hitWidthPx: Float,
    insetPx: Float,
    pillWidthPx: Float,
    progress: Float,
): Float {
    val atEnd = hitWidthPx - insetPx - pillWidthPx
    val collapsed = if (atPhysicalEnd) atEnd else insetPx
    val expanded = if (atPhysicalEnd) insetPx else atEnd
    return collapsed + (expanded - collapsed) * progress
}
