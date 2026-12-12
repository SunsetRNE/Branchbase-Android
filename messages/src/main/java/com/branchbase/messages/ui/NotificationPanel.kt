package com.branchbase.messages.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.messages.NotifOwnedKey
import com.branchbase.messages.NotifTextKey
import com.branchbase.messages.model.NotifCategory
import com.branchbase.messages.model.NotifFocus
import com.branchbase.messages.model.NotifLayout
import com.branchbase.messages.model.NotifList
import com.branchbase.messages.model.NotifRange
import com.branchbase.messages.model.NotifSort
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.theme.color
import com.branchbase.uikit.CardDrawer
import com.branchbase.uikit.CardElevation
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.HintTooltip
import com.branchbase.uikit.RoundCountBadge
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.AnimatedStateIcon
import com.branchbase.uikit.theme.CardShadowLevel

/**
 * 消息页的**入口层与抽屉层**（1.4.99 风格统一）。
 *
 * ## 这一版替换掉了什么
 *
 * 上一版是「右下角悬浮球 + 自绘锚定弹窗」（FAB + `NotifPanel`）：球与面板之间靠一枚
 * 45° 小箭头互相指认，列表反而被球和面板反复遮挡。这一版按全 App 已经收敛的三套原语重建：
 *
 * | 旧 | 新 | 复用的既有组件 |
 * |---|---|---|
 * | 悬浮球（Tune ✕ 两态） | **标题行右侧三枚纯图标按钮**（筛选 / 刷新 / 已读；点击做动作、长按出提示气泡） | `TintChip` + `HintTooltip` + `RoundCountBadge`（= 仓库页「星标 / 复刻 / 关注」三连的图标牌那一半） |
 * | 锚定弹窗（`NotifScrim` + `NotifPanelAnimated` + 圆角卡片 + 箭头） | **贴底抽屉** | `CardDrawer`（个人页语言筛选、搜索页选项同一份） |
 * | 面板里的胶囊芯片 `PanelChip` | **方块标签** | 仓库选择抽屉的筛选标签（6dp 圆角 / 10sp / 12% 底） |
 *
 * 抽屉后来又换过一版（2026-12-11，用户拍板）：四段（分类 / 类型 / 视图模式 / 更多）的**分段控件删掉**，
 * 改成「上段分类 / 下段参数 / 呈现」一屏看全；排序与分组归呈现。顶栏多了一条「扩展常驻槽」
 * （[NotifListRail]）：预设的功能列表住在那里，自带判定，与抽屉里的手动参数是两层。
 *
 * 还新增了一维：**搜索**（标题 / 仓库名本地过滤）。它落在抽屉顶部，与「仓库」Tab、
 * 搜索页、仓库选择抽屉同一张搜索卡（浮层卡 + 语义搜索牌 + 真输入框），不再各写一套。
 *
 * 保留的设计（用户明确要求）：列表面板里每行左侧那条**滑入的已读竖条**（见
 * `NotificationRow` 的 overlay 绘制与 `SwipeToReadRow` 的滑动语义）—— 它是这一屏的识别特征，
 * 不随「卡片化」一起被抹掉。
 */

// ───────────────────────────── 顶栏：标题行右侧的三枚图标动作 ─────────────────────────────

/**
 * 筛选 / 刷新 / 已读 三连：**三枚纯图标按钮**，并排放在标题行右侧（与「消息」标题、
 * 未读徽标同一条基线），把标题行下面那一整行让给列表。
 *
 * 上一版是标题行下面一行三张等宽的浮层小卡（`FloatingCardButton` + 18dp 图标牌 + 10.5sp 文案），
 * 它与仓库页「星标 / 复刻 / 关注」同构，但在这个页面上要占掉 34dp 的整行。压成图标后：
 *
 * - 图标牌回到全 App 的标准尺寸（22dp / 圆角 7dp / 图标 13dp，`TintChip` 默认值），
 *   命中区 34dp（牌外留 6dp，三枚并排时牌与牌之间自然留 12dp，不用再写间距）；
 * - **点击做动作、长按看提示**（[HintTooltip]）：图标没有文字标签了，「这颗是干什么的」
 *   靠长按气泡补 —— 与仓库页三连「点击做动作、长按看列表」是同一种两层交互；
 * - 计数从卡片上的小字挪到**图标右上角的圆形角标**（[RoundCountBadge]）：
 *   筛选带**当前筛选下的结果条数**（[resultCount]；没有筛选生效时不显示 —— 那时它就是未读数，
 *   与标题徽标、「已读」角标重复；筛选生效但一条都不剩时显示 0，角标同时说明「筛选在生效」）；
 *   已读带未读数（0 不显示 —— 角标写「0」是噪声，
 *   「已经没有未读了」由点击后的 toast 说明，见 `NotificationScreen` 的 `onMarkAllRead`）；
 * - 打开抽屉时筛选图标换成 ✕ 且牌色降为 `EMPHASIS`（与列表的「关掉我」呼应）。
 */
@Composable
internal fun NotifActionRow(
    unread: Int,
    filterActive: Boolean,
    resultCount: Int,
    filterOpen: Boolean,
    onFilter: () -> Unit,
    onRefresh: () -> Unit,
    onMarkAllRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        NotifIconAction(
            icon = if (filterOpen) BranchbaseIcons.Filled.Close else BranchbaseIcons.Filled.Tune,
            role = if (filterOpen) TintRole.EMPHASIS else TintRole.ACCENT,
            hint = notifText(NotifTextKey.LABEL_FILTER),
            count = resultCount.takeIf { filterActive },
            // 筛选生效是「有口径在起作用」，不是告警 → 主色
            badgeColor = Primer.Blue500,
            onClick = onFilter,
        )
        NotifIconAction(
            icon = BranchbaseIcons.Filled.Refresh,
            role = TintRole.NEUTRAL,
            hint = notifText(NotifTextKey.ACTION_REFRESH),
            count = null,
            badgeColor = Primer.Blue500,
            onClick = onRefresh,
        )
        NotifIconAction(
            icon = BranchbaseIcons.Filled.DoneAll,
            role = TintRole.DONE,
            hint = notifText(NotifOwnedKey.ACTION_MARK_READ),
            count = unread.takeIf { it > 0 },
            // 未读数与底栏角标同一个角色（红 = 还有没读的）
            badgeColor = Primer.Red500,
            onClick = onMarkAllRead,
        )
    }
}

/**
 * 一枚图标动作：语义图标牌（22dp）+ 右上角计数角标；点击做动作，长按出提示气泡。
 *
 * ## 角标为什么不是 `HintTooltip` 的 `content` 的一部分
 *
 * `HintTooltip` 的锚点为了把按压反馈裁成圆，在手势节点之前挂了 `clip(CircleShape)`（34dp 的圆）。
 * 角标压在 22dp 牌的右上角上、中心落在牌的角上，它的外侧角点离圆心约 21dp —— 超出半径 17dp 的
 * 裁剪圆，于是被削成**水滴形**（真机截图：筛选生效时的蓝色角标）。所以角标必须画在
 * **被裁剪的锚点之外**（[NotifIconBadge]），这一层盒子不裁剪。
 *
 * 读屏：图标带 [hint] 作为 `contentDescription`（有角标时把数字一起念）；长按动作由
 * `onLongClickLabel` 暴露成同一个名字。
 */
@Composable
private fun NotifIconAction(
    icon: ImageVector,
    role: TintRole,
    hint: String,
    count: Int?,
    badgeColor: Color,
    onClick: () -> Unit,
) {
    Box(Modifier.size(34.dp)) {
        HintTooltip(
            hint = hint,
            onClick = onClick,
            modifier = Modifier.matchParentSize(),
        ) {
            TintChip(
                icon = icon,
                role = role,
                size = 22.dp,
                corner = 7.dp,
                iconSize = 13.dp,
                contentDescription = count?.let { "$hint $it" } ?: hint,
            )
        }
        if (count != null) NotifIconBadge(count = count, color = badgeColor)
    }
}

/**
 * 右上角计数角标：与牌同大的一层盒子里、**中心**压在牌的右上角上。
 *
 * **不要**把它挪进 `HintTooltip` 的 `content` 里 —— 那个锚点被 `clip(CircleShape)` 裁成圆，
 * 压在牌角上的角标会被削成水滴形（理由见 [NotifIconAction]）。这一层不接手势，
 * 点在角标上的触摸会穿过它落到下面的锚点上。
 */
@Composable
private fun BoxScope.NotifIconBadge(count: Int, color: Color) {
    // 与牌同大、同样在命中区里居中 —— 角标因此仍以「牌的角」为基准，不用写死命中区里的偏移
    Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(22.dp)) {
            val badgeSize = 14.dp
            RoundCountBadge(
                count = count,
                containerColor = color,
                contentColor = Color.White,
                size = badgeSize,
                fontSize = 9.sp,
                // `TopEnd` 先让角标的右上角与牌的角重合，再往外挪**角标自己的半径** —— 中心才落在牌的角上。
                // 写 `(牌 − 角标) / 2`（= 4dp）是把角标往牌里缩了 3dp：它会压住图标右上角的滑块，
                // 同色的滑块从角标左下露一截，与角标连成一枚「对话气泡」（真机截图）。
                modifier = Modifier.align(Alignment.TopEnd).offset(x = badgeSize / 2, y = -badgeSize / 2),
            )
        }
    }
}

// ───────────────────────────── 抽屉：筛选与视图 ─────────────────────────────

/**
 * 筛选与视图抽屉（`CardDrawer`）：**上段分类 / 下段参数 / 呈现**。
 *
 * 四段（分类 / 类型 / 视图模式 / 更多）的分段控件已删：一屏看全，每一维一行（行首一个词），
 * 取值一次铺开；抽屉自己只管**手动参数**。排序与分组归**呈现**（不是筛选），放在分隔线之后，
 * 选中态走中性强调色，不占主色。
 *
 * 顶栏轨道上的功能列表（[NotifList]）**不在这里**：它自带判定、与抽屉参数是两层，
 * 状态只在顶栏图标上表示，「重置」也不动它。
 *
 * 右上角的书签按钮把**当前这套手动参数**存成一条待办任务（[onSaveTask]），存下的任务在轨道上多一枚图标。
 */
@Composable
internal fun NotifFilterDrawer(
    category: NotifCategory,
    categoryCounts: Map<NotifCategory, Int>,
    onCategory: (NotifCategory) -> Unit,
    focus: Set<NotifFocus>,
    focusCounts: Map<NotifFocus, Int>,
    /** 哪些关注点的计数已可信（富化 / 扫描完成）；不在集合里的 chip 不显示数字。 */
    countsKnown: Set<NotifFocus>,
    onToggleFocus: (NotifFocus) -> Unit,
    allTypes: List<String>,
    typeCounts: Map<String, Int>,
    selectedTypes: Set<String>,
    onToggleType: (String) -> Unit,
    layout: NotifLayout,
    onLayout: (NotifLayout) -> Unit,
    range: NotifRange,
    onRange: (NotifRange) -> Unit,
    sort: NotifSort,
    onSort: (NotifSort) -> Unit,
    /** 标签候选（取自当前已富化的 PR）；空列表说明这一屏还没有 PR 富化结果。 */
    labelOptions: List<String>,
    selectedLabels: Set<String>,
    onToggleLabel: (String) -> Unit,
    milestones: List<String>,
    selectedMilestone: String?,
    onMilestone: (String?) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onReset: () -> Unit,
    /** 存为待办任务：返回 false = 名字为空（抽屉里的命名行保持打开，由调用点提示）。 */
    onSaveTask: (String) -> Boolean,
    onDismiss: () -> Unit,
) {
    // 「存为待办任务」的命名行：点书签图标展开，再点一次收起
    var naming by remember { mutableStateOf(false) }
    var taskName by remember { mutableStateOf("") }
    // 展开命名行时预填的名字（`clickable` 的 lambda 不是 @Composable，不能在里面算）
    val suggestedTaskName = defaultTaskName(category, focus, allTypes, range)
    CardDrawer(
        title = notifText(NotifOwnedKey.LABEL_FILTERS_AND_VIEWS),
        onDismiss = onDismiss,
        trailing = { close ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 存为待办任务：抽屉是 Dialog，气泡宿主不在这个窗口，所以只给图标（点了会展开命名行）
                Icon(
                    BranchbaseIcons.Filled.Bookmark,
                    contentDescription = notifText(NotifOwnedKey.ACTION_SAVE_TASK),
                    tint = if (naming) Primer.Blue500 else Primer.TextSecondary,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (naming) {
                                naming = false
                            } else {
                                taskName = suggestedTaskName
                                naming = true
                            }
                        }
                        .padding(6.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    notifText(NotifTextKey.ACTION_RESET),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onReset() }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Spacer(Modifier.width(4.dp))
                FloatingCardButton(
                    onClick = close,
                    shape = FloatCardShape,
                    level = CardShadowLevel.Subtle,
                    modifier = Modifier.height(28.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Text(
                        notifText(NotifTextKey.STATE_DONE),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.Blue500,
                    )
                }
            }
        },
    ) { _ ->
        // 搜索卡：与「仓库」Tab / 搜索页 / 仓库选择抽屉同一张（浮层卡 + 语义牌 + 真输入框）
        DrawerSearchCard(query = query, onQueryChange = onQuery)
        if (naming) {
            SaveTaskRow(
                name = taskName,
                onName = { taskName = it },
                onConfirm = { if (onSaveTask(taskName)) naming = false },
                onCancel = { naming = false },
            )
        }

        // 抽屉最高到「屏幕高 − 状态栏与顶栏那一截」；再高就在段内滚动，不顶掉标题行
        val maxBody = (LocalConfiguration.current.screenHeightDp - DRAWER_RESERVED_DP).dp
        Column(
            Modifier
                .heightIn(max = maxBody)
                .verticalScroll(rememberScrollState())
                .padding(top = 10.dp),
        ) {
            // ── 上段：分类（看哪一堆）──
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // 窄屏（360dp 一类）放不下四颗带图标牌的胶囊：去掉图标牌，保证四类始终一行
                val withIcons = maxWidth >= CategoryIconsMinWidth
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(if (withIcons) 5.dp else 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NotifCategory.entries.forEach { c ->
                        CategoryPill(
                            label = notifText(c.labelKey),
                            icon = if (withIcons) categoryIcon(c) else null,
                            count = categoryCounts[c] ?: 0,
                            selected = c == category,
                            onClick = { onCategory(c) },
                        )
                    }
                }
            }

            // ── 下段：参数（怎么挑）──
            ParamAxis(notifText(NotifOwnedKey.LABEL_FOCUS)) {
                NotifFocus.entries.forEach { f ->
                    SquareTag(
                        text = notifText(f.labelKey),
                        // 需要富化 / 扫描的关注点要等核对完才算得准：没核对完不显示数字，
                        // 否则会读成「你没有待审的 PR」——这个功能最不该撒的谎
                        count = if (f in countsKnown) focusCounts[f] else null,
                        selected = f in focus,
                    ) { onToggleFocus(f) }
                }
            }
            ParamAxis(notifText(NotifTextKey.LABEL_TYPE)) {
                allTypes.forEach { t ->
                    SquareTag(typeShortLabel(t), typeCounts[t], t in selectedTypes) { onToggleType(t) }
                }
            }
            // 标签 / 里程碑的候选来自富化结果：没有 PR 富化到就没有这一行，
            // 而不是给一排点了必然空的标签
            if (labelOptions.isNotEmpty()) {
                ParamAxis(notifText(NotifTextKey.LABEL_TAG)) {
                    labelOptions.forEach { l ->
                        SquareTag(l, null, l in selectedLabels) { onToggleLabel(l) }
                    }
                }
            }
            if (milestones.isNotEmpty()) {
                ParamAxis(notifText(NotifOwnedKey.LABEL_MILESTONE)) {
                    milestones.forEach { m ->
                        SquareTag(m, null, selectedMilestone == m) { onMilestone(m) }
                    }
                }
            }
            ParamAxis(notifText(NotifOwnedKey.LABEL_TIME)) {
                NotifRange.entries.forEach { r ->
                    SquareTag(notifText(r.labelKey), null, range == r) { onRange(r) }
                }
            }

            // ── 呈现（怎么摆）：不是筛选，分隔线之后、选中态走中性强调色 ──
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Primer.Gray200, thickness = 1.dp)
            ParamAxis(notifText(NotifOwnedKey.LABEL_SORT)) {
                NotifSort.entries.forEach { s ->
                    SquareTag(notifText(s.labelKey), null, sort == s, emphasis = true) { onSort(s) }
                }
            }
            ParamAxis(notifText(NotifOwnedKey.LABEL_GROUP)) {
                NotifLayout.entries.forEach { l ->
                    SquareTag(notifText(l.labelKey), null, layout == l, emphasis = true) { onLayout(l) }
                }
            }
        }
    }
}

/** 抽屉面板自己的开销（上下内边距 + 标题行 + 搜索卡）与留给状态栏 / 顶栏的那一截，dp。 */
private const val DRAWER_RESERVED_DP = 206

/** 抽屉内容宽达到这个值才给分类胶囊带图标牌（再窄就放不下四颗，见 [CategoryPill]）。 */
private val CategoryIconsMinWidth = 350.dp

/**
 * 分类胶囊（抽屉上段）：名称 + 计数，单选；宽度够时前面带一枚图标牌。
 *
 * 四类必须**始终一行** —— 「已完成」单独掉到第二行会读成它被排在了下面。所以分两档：
 * - 抽屉内容宽 ≥ [CategoryIconsMinWidth]：18dp 图标牌 + 12sp 名称 + 10sp 计数（四颗 `99+` 在 390dp 上也放得下）；
 * - 更窄（360dp 一类）：去掉图标牌，只留名称 + 计数。
 *
 * 仍然放不下时整颗换行（`FlowRow`），不挤成省略号 —— 分类是这一屏最常切的一维，名字必须读得全。
 */
@Composable
private fun CategoryPill(
    label: String,
    icon: ImageVector?,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .height(if (icon != null) 32.dp else 34.dp)
            .clip(RoundedCornerShape(10.dp))
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .background(if (selected) Primer.Blue500.copy(alpha = 0.10f) else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = if (icon != null) 5.dp else 9.dp, end = if (icon != null) 7.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            TintChip(
                icon = icon,
                role = if (selected) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                size = 18.dp,
                corner = 6.dp,
                iconSize = 11.dp,
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            label,
            fontSize = if (icon != null) 12.sp else 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Primer.Blue500 else Primer.TextPrimary,
            maxLines = 1,
        )
        Spacer(Modifier.width(if (icon != null) 3.dp else 4.dp))
        Text(
            if (count > 99) "99+" else "$count",
            fontSize = if (icon != null) 10.sp else 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Primer.Blue500.copy(alpha = 0.8f) else Primer.TextTertiary,
        )
    }
}

/** 参数 / 呈现的一行：行首一个词（11sp 加粗三级灰，与第一排标签对齐）+ 右侧铺开的标签。 */
@Composable
private fun ParamAxis(label: String, content: @Composable FlowRowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 22.sp,
            color = Primer.TextTertiary,
            maxLines = 1,
            modifier = Modifier.width(42.dp),
        )
        Spacer(Modifier.width(8.dp))
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

/** 分类的语义图标（与 `TintRole` 的取色无关，角色由调用点给）。 */
private fun categoryIcon(c: NotifCategory): ImageVector = when (c) {
    NotifCategory.UNREAD -> BranchbaseIcons.Filled.MarkEmailUnread
    NotifCategory.ALL -> BranchbaseIcons.Filled.Notifications
    NotifCategory.PARTICIPATING -> BranchbaseIcons.Filled.Checklist
    NotifCategory.DONE -> BranchbaseIcons.Filled.Archive
}

/**
 * 类型短名的展示文案。
 *
 * 模型层给的是**资源 ID**（[typeShortNameRes]），未知类型返回 0 ——
 * 那种情况原样透出 `subjectType`，不吞掉后端新增的类型。
 */
@Composable
internal fun typeShortLabel(subjectType: String): String =
    // `let` 是 inline 函数，所以这里可以调 notifText（普通 lambda 里不行）
    typeShortNameKeyOrNull(subjectType)?.let { notifText(it) } ?: subjectType

/**
 * 默认任务名：`未读 · 待我处理` / `全部 · 2 类型`。
 *
 * 预填而不是留空：存任务时用户要的是「这把口径」，命名只是给这把口径起个标签 ——
 * 让他从空白框开始想名字，多数人会直接放弃。
 */
@Composable
private fun defaultTaskName(
    category: NotifCategory,
    focus: Set<NotifFocus>,
    types: List<String>,
    range: NotifRange,
): String {
    val parts = mutableListOf(notifText(category.labelKey))
    if (focus.isNotEmpty()) {
        // `map` 是 inline 函数，所以 lambda 里可以调 notifText；
        // `joinToString` 不是 inline（走普通函数引用），在里面调会编译不过
        parts += focus.sortedBy { it.ordinal }.map { notifText(it.labelKey) }.joinToString("·")
    }
    if (types.isNotEmpty()) parts += notifText(NotifOwnedKey.NOTIF_SUMMARY_TYPE_COUNT, types.size)
    if (range != NotifRange.ALL) parts += notifText(range.labelKey)
    return parts.joinToString(" · ").take(24)
}

/** 存为待办任务的内联命名行：浮层卡 + 输入框 + 保存 / 取消（不弹第二个 Dialog）。 */
@Composable
private fun SaveTaskRow(
    name: String,
    onName: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.Bookmark, TintRole.ACCENT, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
        Spacer(Modifier.width(7.dp))
        BasicTextField(
            value = name,
            onValueChange = onName,
            singleLine = true,
            textStyle = TextStyle(fontSize = 12.5.sp, color = Primer.TextPrimary),
            cursorBrush = SolidColor(Primer.Blue500),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (name.isEmpty()) {
                        Text(
                            notifText(NotifOwnedKey.HINT_TASK_NAME),
                            fontSize = 12.5.sp,
                            color = Primer.TextTertiary,
                        )
                    }
                    inner()
                }
            },
        )
        Text(
            notifText(NotifTextKey.ACTION_SAVE),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (name.isBlank()) Primer.Gray300 else Primer.Blue500,
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .clickable { onConfirm() }
                .padding(horizontal = 7.dp, vertical = 4.dp),
        )
        Text(
            notifText(NotifTextKey.ACTION_CANCEL),
            fontSize = 11.5.sp,
            color = Primer.TextSecondary,
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .clickable { onCancel() }
                .padding(horizontal = 7.dp, vertical = 4.dp),
        )
    }
}

/**
 * 搜索卡：**浮层卡 + 语义搜索牌 + 真输入框**，与仓库 Tab / 搜索页 / 仓库选择抽屉同构。
 *
 * 这里的搜索是**本地过滤**（标题 / 仓库名），所以右侧不加「搜索」按钮 —— 每敲一个字列表就变。
 */
@Composable
private fun DrawerSearchCard(query: String, onQueryChange: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .cardSurface(shape = FloatCardShape, level = CardElevation)
            .height(34.dp)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.Search, TintRole.ACCENT, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
        Spacer(Modifier.width(7.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.sp, color = Primer.TextPrimary),
            cursorBrush = SolidColor(Primer.Blue500),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            notifText(NotifOwnedKey.HINT_SEARCH_NOTIFICATIONS),
                            fontSize = 13.sp,
                            color = Primer.TextTertiary,
                        )
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            Icon(
                BranchbaseIcons.Filled.Close,
                contentDescription = notifText(NotifTextKey.ACTION_CLEAR_SEARCH),
                tint = Primer.IconSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") }
                    .padding(2.dp),
            )
        }
    }
}

/**
 * 方块标签：**6dp 圆角 / 10sp / 选中 12% 底 + 语义色字**。
 *
 * 与仓库选择抽屉的筛选标签、设置页的分类标签同一套（1.4.98 起全 App 的「多选维度」都用这个，
 * 胶囊只留给「行动按钮」）。选中态**只用底色与文字色**表达，不加描边 —— 一屏十几个标签时
 * 描边会把它们连成一排框，反而看不出哪几个是开的。
 */
@Composable
private fun SquareTag(
    text: String,
    count: Int?,
    selected: Boolean,
    role: TintRole = TintRole.ACCENT,
    /** 呈现类（排序 / 分组）：选中态走中性强调色，不占主色 —— 它不是筛选。 */
    emphasis: Boolean = false,
    onClick: () -> Unit,
) {
    val ink = when {
        !selected -> Primer.TextSecondary
        emphasis -> Primer.OnEmphasis
        else -> role.color()
    }
    val fill = when {
        !selected -> Color.Transparent
        emphasis -> Primer.Gray900
        else -> role.color().copy(alpha = 0.12f)
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(fill)
            .border(
                0.5.dp,
                if (selected) Color.Transparent else Primer.Border.copy(alpha = 0.5f),
                RoundedCornerShape(6.dp),
            )
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = ink,
            maxLines = 1,
        )
        if (count != null && count > 0) {
            Spacer(Modifier.width(4.dp))
            Text(
                if (count > 99) "99+" else "$count",
                fontSize = 9.sp,
                color = if (selected) ink.copy(alpha = 0.7f) else Primer.TextTertiary,
            )
        }
    }
}

// ───────────────────────────────── 多选操作条 ─────────────────────────────────

/**
 * 多选底部操作条（需求 ②）。
 *
 * 位置从「替换筛选行」改为**底部**：筛选行已被删除，而底部的拇指可达性更好；
 * 高度 54dp 与底部导航同宽，进入/退出多选时列表的滚动位置与视觉重心都不跳。
 *
 * 执行中有进度转圈且按钮禁用；「退出」始终可用（请求会在后台跑完，不该把用户锁住）。
 *
 * ## 计数为什么不在这条上（issue #3 P1-5）
 *
 * 这一条原来左侧还有一段「已选 N / 共 M」。360dp 屏上算一笔账就明白它有多挤：
 * 整行 360 − 左右各 8dp − 5 枚动作各 58dp = **54dp**，而「已选 12 / 共 348」在
 * 12.5sp 下要 ~130dp —— 用户看到的是「已选 12…」，等于没有。
 *
 * 两个数在**同一屏的顶部多选栏**（[NotifSelectionTopBar]）里已经各占一席
 * （「已选 N」+「/ 共 M」），且那条栏与本条永远是同一次多选态的两端（都由 `inSelection` 驱动）。
 * 底部这条因此只留**动作**：去掉重复信息后，5 枚动作在 360dp 上也拿到了整行宽度
 * （留白由 weight 吸收，动作仍靠右，与改动前的视觉重心一致）。
 */
@Composable
internal fun NotifSelectionBar(
    selectedCount: Int,
    running: Boolean,
    onRead: () -> Unit,
    onDone: () -> Unit,
    onMute: () -> Unit,
    onMore: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Primer.BackgroundPrimary,
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (running) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = Primer.Blue500,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(notifText(NotifOwnedKey.STATE_PROCESSING), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
            }
            // 动作一律靠右：计数已由顶部多选栏承担，这里只负责吸收剩余宽度
            Spacer(Modifier.weight(1f))
            SelectionAction(BranchbaseIcons.Filled.MarkEmailRead, notifText(NotifOwnedKey.STATE_READ), !running && selectedCount > 0, onRead)
            SelectionAction(BranchbaseIcons.Filled.Done, notifText(NotifTextKey.STATE_DONE), !running && selectedCount > 0, onDone)
            SelectionAction(BranchbaseIcons.Filled.VolumeOff, notifText(NotifOwnedKey.ACTION_MUTE), !running && selectedCount > 0, onMute)
            SelectionAction(BranchbaseIcons.Filled.MoreHoriz, notifText(NotifTextKey.ACTION_MORE), !running && selectedCount > 0, onMore)
            SelectionAction(BranchbaseIcons.Filled.Close, notifText(NotifOwnedKey.ACTION_EXIT), true, onExit)
        }
    }
}

@Composable
private fun SelectionAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .width(58.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (enabled) Primer.Blue500 else Primer.Gray300,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) Primer.Blue500 else Primer.Gray300,
        )
    }
}

// ───────────────────────────────── 顶栏多选态 ─────────────────────────────────

/** 多选上下文操作栏（覆盖顶部栏）：✕ + 计数 + 全选。 */
@Composable
internal fun NotifSelectionTopBar(
    selectedCount: Int,
    visibleCount: Int,
    allSelected: Boolean,
    onExit: () -> Unit,
    onToggleAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Primer.Blue500.copy(alpha = 0.06f))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).clickable { onExit() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(BranchbaseIcons.Filled.Close, notifText(NotifOwnedKey.ACTION_EXIT_MULTISELECT), tint = Primer.TextSecondary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(4.dp))
        Text(notifText(NotifOwnedKey.LABEL_SELECTED, selectedCount), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
        Spacer(Modifier.width(4.dp))
        Text(notifText(NotifOwnedKey.SUFFIX_OF_TOTAL, visibleCount), fontSize = 12.sp, color = Primer.TextSecondary)
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable { onToggleAll() }.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedStateIcon(
                // 「取消全选」用 Deselect（虚线方框），不要用 Close（✕）：
                // ✕ 在这一屏同时是「退出多选」，两个完全不同的动作共用一个图标会点错。
                icon = if (allSelected) BranchbaseIcons.Filled.Deselect else BranchbaseIcons.Filled.SelectAll,
                contentDescription = null,
                tint = Primer.Blue500,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                if (allSelected) notifText(NotifOwnedKey.ACTION_DESELECT_ALL) else notifText(NotifOwnedKey.ACTION_SELECT_ALL),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.Blue500,
            )
        }
    }
}
