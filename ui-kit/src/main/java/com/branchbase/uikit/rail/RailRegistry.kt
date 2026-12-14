package com.branchbase.uikit.rail

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.branchbase.theme.TintRole

/**
 * 侧栏的**注册项**与合并 / 槽位纯函数。
 *
 * ## 容器不认识宿主，只认识注册项
 *
 * 组件段、动作段、固定件全部由宿主**声明**（[RailContribution]），容器只做三件事：
 * 跨宿主去重、排序、画。容器不 import 任何上层模块的类型、不碰资源类，
 * 文案一律由宿主传**已解析的 `String`**，图标只用既有的图标清单。
 *
 * ## 为什么合并函数是泛型的
 *
 * 合并与槽位是纯逻辑，单测要能在没有 Compose 运行时、没有图标的 JVM 里跑。
 * 把「怎么取 `id` / `pinned` / `present` / `overflow`」交给调用方传，
 * 测试就能用几个带 `id` 的小数据类钉住全部规则（去重、顺序稳定、缺席不留痕、槽位溢出）。
 */

/** 上区的宿主固定件（「我是谁、现在什么状态」；排在组件之前）。 */
sealed interface RailFixedItem {

    /** 稳定标识（与界面语言无关）。 */
    val id: String

    /**
     * 开关型（翻译宿主的「本页翻译」）：它决定**翻译那部分**是否生效，所以不能藏在组件页里。
     *
     * 读屏走开关语义（开 / 关），**不与组件页型的选中态共用一套高亮**。
     * 关掉时这一枚**不消失**，只是置灰（484：功能关掉 → 变灰暗，不撤声明）。
     */
    data class Switch(
        override val id: String,
        val icon: ImageVector,
        val label: String,
        val checked: Boolean,
        /** 功能色（图标牌的颜色）；默认强调蓝。 */
        val tone: TintRole = TintRole.ACCENT,
        val onCheckedChange: (Boolean) -> Unit,
    ) : RailFixedItem

    /**
     * 状态牌（Git 宿主）：**语义色图标牌 + 角标计数**，点按弹一层浮层。
     *
     * 484 取代旧的文字胶囊：48 dp 里塞两行字实际只剩「默认…」「未拉取到…」，
     * 完整状态只有读屏能读到。现在颜色说状态（[tone]）、角标说数量（[badge]）、
     * 浮层说全文（[lines]）+ 给一枚主动作（[actionLabel] / [onAction]）。
     *
     * [tone] 为 [TintRole.NEUTRAL] 时容器按**置灰**画（这一档只用于「此刻不适用」：
     * 不是本地仓库模式 / 本地仓库不存在）。
     */
    data class Status(
        override val id: String,
        val icon: ImageVector,
        /** 读屏短名（图标牌的 contentDescription 由 [description] 承担，这里只进日志 / 兜底）。 */
        val label: String,
        /** 状态语义色（成功 / 注意 / 危险 / 强调 / 中性置灰）。 */
        val tone: TintRole,
        /** 角标短计数（空串 = 不画）。 */
        val badge: String = "",
        /** 读屏完整状态。 */
        val description: String,
        /** 浮层里的状态行（已解析文案；只读，不是入口）。 */
        val lines: List<String> = emptyList(),
        /** 浮层里那一枚主动作的文案（空串 = 不画）。 */
        val actionLabel: String = "",
        val actionIcon: ImageVector? = null,
        val onAction: () -> Unit = {},
    ) : RailFixedItem
}

/**
 * ② 组件段的注册项（组件页型，**有**选中态：选中 = 该组件页正开着，再点一次收起）。
 *
 * @param id 稳定标识、可进日志、与界面语言无关；跨宿主去重就按它。
 * @param label 读屏名，兼作组件页的 `paneTitle`。
 * @param tone 功能固定色（图标牌的颜色；用户裁决「功能固定色」）。
 * @param available 是否已生效：`false` 时图标牌置灰 + [unavailableNote] 如实说明（不装死也不装活）。
 *   **功能被关掉时宿主照样声明**（置灰），不撤声明 —— 位置不因此变动。
 * @param subs 组件页里能开的子页。
 * @param content 组件页内容；通过 [RailSheetScope] 开子页 / 关闭。
 */
data class RailComponent(
    val id: String,
    val icon: ImageVector,
    val label: String,
    val tone: TintRole = TintRole.NEUTRAL,
    val available: Boolean = true,
    val unavailableNote: String = "",
    val subs: List<RailSubPage> = emptyList(),
    val content: @Composable RailSheetScope.() -> Unit,
)

/** 组件页里的子页（有自己的返回层级；父组件保持选中）。 */
data class RailSubPage(
    val id: String,
    val title: String,
    val content: @Composable RailSheetScope.() -> Unit,
)

/**
 * 组件页内容拿到的作用域。
 *
 * [availableHeight] 是组件页内容区的**固定**高度：骨架 / 空态 / 内容 / 失败态都在同一个盒子里，
 * 宿主用它算骨架行数（`skeletonRowsFor(areaDp, rowDp, gapDp)`），取数前后尺寸不变。
 */
interface RailSheetScope {
    val availableHeight: Dp
    fun openSub(subId: String)

    /** 关掉子页、回到组件页（子页里点一项即生效并回来用；返回键 / 握柄走同一条链路）。 */
    fun closeSub()
    fun close()
}

/**
 * ③ 动作段的注册项（动作型，**无**选中态：点了就是执行入口）。
 *
 * @param id 日志 key（一次定好，改 key 等于改日志检索词）。
 * @param tone 功能固定色（图标牌的颜色）。
 * @param present 此刻画不画（「重试」只在失败态画出来）。
 * @param pinned 固定槽位：`present = false` 也留位，出现 / 消失都不重播错峰、不重排其它图标。
 * @param overflow 低频：槽位不够时**先进**「更多」（放得下就照常占槽）。
 * @param enabled 不可用时**不做成静默的死按钮**：图标牌置灰、读屏能读到 [unavailableReason]，按下给提示。
 * @param onLongClick 「二级展开」的触发（长按；读屏走同一个长按动作）。
 *   **`secondary` 非空时由容器自己开菜单，这个回调不会被调用** —— 菜单内容由 [secondary] 声明，
 *   容器负责展开与关闭；只有没有 [secondary]、纯粹想自己处理长按时才用它。
 * @param secondaryLabel 长按 / 读屏自定义动作的名字；空串时回落到 [label]。
 *   **宿主应传可区分的名字**（如「更多推送操作」），否则读屏里长按与点按同名、用户分不清。
 * @param secondary 二级展开的内容（**不另开页**；每一项仍是入口，后果在各自既有的弹窗 / 决策页里确认）。
 */
data class RailAction(
    val id: String,
    val icon: ImageVector,
    val label: String,
    val tone: TintRole = TintRole.NEUTRAL,
    val present: Boolean = true,
    val pinned: Boolean = false,
    val overflow: Boolean = false,
    val enabled: Boolean = true,
    val unavailableReason: String = "",
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val secondary: List<RailMoreEntry> = emptyList(),
    val secondaryLabel: String = "",
)

/** 「更多」与二级展开里的一项（平铺 + 图标区分，不加分组小标题；里面不放输入框）。 */
data class RailMoreEntry(
    val id: String,
    val icon: ImageVector,
    val label: String,
    val tone: TintRole = TintRole.NEUTRAL,
    val enabled: Boolean = true,
    val unavailableReason: String = "",
    val onClick: () -> Unit,
)

/** 收起态握柄上的状态徽标（不额外占位；[description] 折进握柄的读屏名）。 */
data class RailBadge(
    val id: String,
    /** 语义色角色（宿主不传裸色值）。 */
    val tone: TintRole,
    val description: String,
)

/**
 * 一个宿主在当前页的**声明**；宿主不在场时不传（`null`）或传空列表。
 *
 * @param hostId 宿主标识（进日志）。
 * @param pageToken 页面身份；变了宿主就整体收起（进全屏页 / 页面切换 / 离开宿主页）。
 * @param fixed 上区的固定件（按 [contributions][SideRail] 顺序画，排在组件之前）。
 * @param components ② 上区组件（跨宿主去重、排序稳定）。
 * @param actions ③ 下区动作（合并后最多 6 个动作位 + 1 枚「更多」；整段锚定底部）。
 * @param more 宿主级的低频动作（「更多」是**一枚**，承载两个宿主）。
 * @param badges 收起态握柄上的徽标。
 *
 * **功能被关掉时宿主仍要声明**（条目置灰 + 原因），不撤声明：位置因此稳定，
 * 另一个宿主的图标不会上浮（484 裁决）。
 */
data class RailContribution(
    val hostId: String,
    val pageToken: String,
    val fixed: List<RailFixedItem> = emptyList(),
    val components: List<RailComponent> = emptyList(),
    val actions: List<RailAction> = emptyList(),
    val more: List<RailMoreEntry> = emptyList(),
    val badges: List<RailBadge> = emptyList(),
)

/**
 * 合并多来源声明：**跨宿主去重**（同 `id` 只留第一次出现）+ **顺序稳定**。
 *
 * - [previousIds] 里**仍在声明**的保持原顺序（不因为某个宿主改声明就让另一个宿主的图标换位置）；
 * - 新声明的 `id` 追加在列尾；
 * - 不再声明的**直接消失**：不画占位、不画置灰、不留空槽（缺席不留痕）。
 *
 * `previousIds` 由容器记住（每次合并后更新），宿主不必自己维护。
 */
fun <T> mergeRailItems(
    previousIds: List<String>,
    sources: List<List<T>>,
    idOf: (T) -> String,
): List<T> {
    val declared = LinkedHashMap<String, T>()
    sources.forEach { source ->
        source.forEach { item ->
            val id = idOf(item)
            if (!declared.containsKey(id)) declared[id] = item
        }
    }
    val ordered = LinkedHashMap<String, T>()
    previousIds.forEach { id -> declared[id]?.let { ordered[id] = it } }
    declared.forEach { (id, item) -> if (!ordered.containsKey(id)) ordered[id] = item }
    return ordered.values.toList()
}

/** ③ 段槽位布局的结果：[slots] 里的 `null` = 固定槽位此刻空着（占位不画图标）。 */
data class RailActionLayout<T>(
    val slots: List<T?>,
    val overflow: List<T>,
)

/**
 * ③ 段槽位：最多 [maxSlots] 个动作位，放不下的进「更多」。
 *
 * - **pinned 恒占位**：`present = false` 也留一个空槽（段高不变、不重排、不重播错峰）；
 * - 非 pinned 且此刻不画的：**缺席不留痕**（既不占槽也不进「更多」）；
 * - 其余按声明顺序填进剩余槽位，**高频优先**（`overflow = false` 的先占）；
 * - 放不下的进 [RailActionLayout.overflow]：先 `overflow = true` 的，再按声明顺序；
 * - pinned 超过 [maxSlots] 的部分同样进 overflow（它没有槽位可占）。
 *
 * 默认上限 **6**（495：仓库页把顶栏的「分支切换」「刷新」两枚页面级动作挪进动作段，
 * 加上 Git 的拉取 / 推送 / 提交三枚与翻译宿主那一枚固定槽位「重试」，4 个位已经放不下）。
 * 下区本身可滚（[SideRail] 的 `RailBottomZone`），超出一屏时放不下的仍按上面的规则进「更多」。
 */
fun <T> layoutRailActions(
    sources: List<List<T>>,
    idOf: (T) -> String,
    pinnedOf: (T) -> Boolean,
    presentOf: (T) -> Boolean,
    overflowOf: (T) -> Boolean,
    maxSlots: Int = 6,
): RailActionLayout<T> {
    val unique = LinkedHashMap<String, T>()
    sources.forEach { source ->
        source.forEach { item ->
            val id = idOf(item)
            if (!unique.containsKey(id)) unique[id] = item
        }
    }
    val all = unique.values.toList()
    val pinned = all.filter { pinnedOf(it) }
    val pinnedInSlots = pinned.take(maxSlots)
    val pinnedSpill = pinned.drop(maxSlots)
    val slots = ArrayList<T?>(maxSlots)
    pinnedInSlots.forEach { slots += if (presentOf(it)) it else null }
    val capacity = (maxSlots - slots.size).coerceAtLeast(0)
    val pool = all.filterNot { pinnedOf(it) }.filter { presentOf(it) } +
        pinnedSpill.filter { presentOf(it) }
    val ordered = pool.filterNot { overflowOf(it) } + pool.filter { overflowOf(it) }
    val filled = ordered.take(capacity)
    val dropped = ordered.drop(capacity)
    slots += filled
    val overflow = dropped.filter { overflowOf(it) } + dropped.filterNot { overflowOf(it) }
    return RailActionLayout(slots = slots, overflow = overflow)
}

/** ② 段内容超过可用高度才需要滚动（不足一屏**不拉伸**、不留可滚动的空白）。 */
fun railComponentsNeedScroll(count: Int, cellHeightDp: Int, availableDp: Int): Boolean =
    count > 0 && count * cellHeightDp > availableDp

/** 容器交给宿主的日志事件（容器不 import 上层模块的日志门面，由宿主落盘）。 */
data class RailLogEvent(
    val event: RailEvent,
    val componentId: String? = null,
    val hostId: String? = null,
    val depth: Int,
)

/**
 * 容器会产出的事件种类。
 *
 * [Back] 由**宿主**产出（返回键在宿主那一层，容器不接返回键）；
 * [Unavailable] 是「不可用的项被按下」——不许静默无反应。
 */
enum class RailEvent {
    Expand,
    Collapse,
    SheetOpen,
    SheetClose,
    SheetSwitch,
    SubOpen,
    SubClose,
    Back,
    DockSideChange,
    Recompute,
    Unavailable,
}
