package com.branchbase.ui.notification

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.ui.CardDrawer
import com.branchbase.ui.CardElevation
import com.branchbase.ui.CardSegments
import com.branchbase.ui.FloatCardShape
import com.branchbase.ui.FloatingCardButton
import com.branchbase.ui.TintChip
import com.branchbase.ui.cardSurface
import com.branchbase.ui.resolve
import com.branchbase.ui.theme.AnimatedStateIcon
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.TintRole
import com.branchbase.ui.theme.color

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
 * | 悬浮球（Tune ✕ 两态） | 顶栏下面一行**三张语义图标小卡**（筛选 / 刷新 / 已读） | `FloatingCardButton` + `TintChip`（= 仓库页「星标 / 复刻 / 关注」三连） |
 * | 锚定弹窗（`NotifScrim` + `NotifPanelAnimated` + 圆角卡片 + 箭头） | **贴底抽屉** | `CardDrawer`（个人页语言筛选、搜索页选项同一份） |
 * | 面板里的自定义分段控件 `CategorySegment` | **分段弹簧控件** | `CardSegments`（ζ=0.72 / 420 的滑动胶囊） |
 * | 面板里的胶囊芯片 `PanelChip` | **方块标签** | 仓库选择抽屉的筛选标签（6dp 圆角 / 10sp / 12% 底） |
 * | 面板里的「过往 Issue」灰底行 | **抽屉内高密度浮层行** | `cardSurface(10dp, 2dp)` + `TintChip` + `›`/✓ |
 *
 * 还新增了一维：**搜索**（标题 / 仓库名本地过滤）。它落在抽屉顶部，与「仓库」Tab、
 * 搜索页、仓库选择抽屉同一张搜索卡（浮层卡 + 语义搜索牌 + 真输入框），不再各写一套。
 *
 * 保留的设计（用户明确要求）：列表面板里每行左侧那条**滑入的已读竖条**（见
 * `NotificationRow` 的 overlay 绘制与 `SwipeToReadRow` 的滑动语义）—— 它是这一屏的识别特征，
 * 不随「卡片化」一起被抹掉。
 */

// ───────────────────────────── 顶栏：三语义图标动作条 ─────────────────────────────

/**
 * 筛选 / 刷新 / 已读 三连：三张等宽浮层小卡，每张一枚语义图标牌。
 *
 * 布局与仓库页的「星标 / 复刻 / 关注」完全同构（`Row` + `spacedBy(6.dp)` + 每张 `weight(1f)`），
 * 因为这一行承担的是**同一种东西**：这个页面上最常用的三个动作。
 *
 * - 卡高 34dp：与仓库页动作卡的 36dp 只差 2dp，是因为这里还要在标题行下面留出列表的空间，
 *   而图标牌 + 一行 10.5sp 的字实际只要 30dp；
 * - 筛选卡带**生效维度数**（取代旧悬浮球右上角的角标）：0 时不显示，免得三张卡看起来不一样高；
 * - 打开抽屉时筛选卡换成 ✕ 且牌色降为 `EMPHASIS`（与列表的「关掉我」呼应）；
 * - 已读在未读为 0 时整张卡变灰且点不动（`enabled = false`），不隐藏 —— 隐藏会让这一行
 *   在两态之间重新排版。
 */
@Composable
fun NotifActionRow(
    unread: Int,
    activeDims: Int,
    filterOpen: Boolean,
    onFilter: () -> Unit,
    onRefresh: () -> Unit,
    onMarkAllRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ActionCard(
            icon = if (filterOpen) Icons.Filled.Close else Icons.Filled.Tune,
            role = if (filterOpen) TintRole.EMPHASIS else TintRole.ACCENT,
            label = stringResource(R.string.label_filter),
            count = activeDims.takeIf { it > 0 },
            onClick = onFilter,
        )
        ActionCard(
            icon = Icons.Filled.Refresh,
            role = TintRole.NEUTRAL,
            label = stringResource(R.string.action_refresh),
            count = null,
            onClick = onRefresh,
        )
        ActionCard(
            icon = Icons.Filled.DoneAll,
            role = TintRole.DONE,
            label = stringResource(R.string.state_read),
            // 计数**恒显示**（含 0）：上一版 0 时连徽标一起藏起来、卡还变灰点不动，
            // 用户看到的是「这颗按钮坏了」而不是「已经没有未读了」。
            count = unread,
            onClick = onMarkAllRead,
        )
    }
}

/** 一枚动作卡：`cardSurface` + 语义图标牌 + 文案（+ 计数），整张卡是点击目标。 */
@Composable
private fun RowScope.ActionCard(
    icon: ImageVector,
    role: TintRole,
    label: String,
    count: Int?,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    FloatingCardButton(
        onClick = { if (enabled) onClick() },
        shape = FloatCardShape,
        elevation = CardElevation,
        modifier = Modifier.weight(1f).height(34.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintChip(
                icon = icon,
                role = if (enabled) role else TintRole.NEUTRAL_SUBTLE,
                size = 18.dp,
                corner = 6.dp,
                iconSize = 11.dp,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) Primer.TextPrimary else Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    if (count > 99) "99+" else "$count",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) Primer.TextTertiary else Primer.Gray300,
                )
            }
        }
    }
}

// ───────────────────────────── 抽屉：筛选与视图 ─────────────────────────────

/** 抽屉内的四段：分类 / 类型 / 视图 / 更多。 */
private enum class NotifDrawerTab { CATEGORY, TYPE, VIEW, MORE }

/**
 * 筛选与视图抽屉（`CardDrawer`）。
 *
 * 与旧弹窗的差别不只是容器：
 * - **搜索**在顶部常驻（标题 / 仓库名），改了立即过滤列表，不需要滑到「过往 Issue」那一段；
 * - 四个维度按**分段**收拢（`CardSegments`），换段只换下面那一块内容，抽屉不关；
 * - 维度本身从「胶囊芯片」换成**方块标签**（6dp 圆角），与仓库选择抽屉、设置页的标签是同一套；
 * - 分类与视图模式是**单选行**（高密度浮层卡 + 图标牌 + ✓），时间 / 排序是多选标签；
 * - 「重置 / 完成」在标题行（旧版是底部通栏两颗按钮，占掉一屏里最后 46dp）。
 */
@Composable
fun NotifFilterDrawer(
    category: NotifCategory,
    categoryCounts: Map<NotifCategory, Int>,
    onCategory: (NotifCategory) -> Unit,
    focus: Set<NotifFocus>,
    focusCounts: Map<NotifFocus, Int>,
    /** 「待我审批」的计数是否已核对完；false 时该 chip 不显示数字（宁缺勿错）。 */
    reviewCountKnown: Boolean,
    onToggleFocus: (NotifFocus) -> Unit,
    onClearFocus: () -> Unit,
    views: List<NotifFilterStore.SavedView>,
    onApplyView: (NotifFilterStore.SavedView) -> Unit,
    onDeleteView: (NotifFilterStore.SavedView) -> Unit,
    onSaveView: (String) -> Unit,
    allTypes: List<String>,
    typeCounts: Map<String, Int>,
    selectedTypes: Set<String>,
    onToggleType: (String) -> Unit,
    onClearTypes: () -> Unit,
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
    history: List<ArchivedThread>,
    onOpenHistory: (ArchivedThread) -> Unit,
    onRestoreHistory: (ArchivedThread) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableStateOf(NotifDrawerTab.CATEGORY) }
    // 「存为视图」的内联输入：不弹第二个 Dialog —— 抽屉本身就是一个 Dialog 窗口，
    // 在它上面再叠一个 Dialog 在部分 ROM 上会掉到遮罩后面（点不到输入框）。
    var naming by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }

    CardDrawer(
        title = stringResource(R.string.label_filters_and_views),
        onDismiss = onDismiss,
        trailing = { close ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.action_reset),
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
                    elevation = 2.dp,
                    modifier = Modifier.height(28.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Text(
                        stringResource(R.string.state_done),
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

        // ── 已保存的视图（专精查看的入口）──
        if (views.isNotEmpty() || naming) {
            Spacer(Modifier.height(8.dp))
            if (naming) {
                SaveViewRow(
                    name = draftName,
                    onName = { draftName = it },
                    onCancel = { naming = false; draftName = "" },
                    onConfirm = {
                        if (draftName.isBlank()) return@SaveViewRow
                        onSaveView(draftName.trim())
                        naming = false
                        draftName = ""
                    },
                )
            }
            if (views.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    views.forEach { v ->
                        ViewChip(
                            name = v.name,
                            onApply = { onApplyView(v) },
                            onDelete = { onDeleteView(v) },
                        )
                    }
                }
            }
        }
        if (!naming) {
            Spacer(Modifier.height(8.dp))
            // 组合期算好默认名：`clickable` 的 lambda 不是可组合上下文，里面调 stringResource 会编译失败
            val defaultName = defaultViewName(category, focus, types = selectedTypes, range = range)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.action_save_view),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            draftName = defaultName
                            naming = true
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                )
                Spacer(Modifier.weight(1f))
                if (focus.isNotEmpty() || selectedTypes.isNotEmpty() || range != NotifRange.ALL) {
                    Text(
                        stringResource(R.string.action_clear_filters),
                        fontSize = 11.sp,
                        color = Primer.TextTertiary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onClearFocus(); onClearTypes(); onRange(NotifRange.ALL) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        CardSegments(
            labels = listOf(
                stringResource(R.string.label_category),
                stringResource(R.string.label_type),
                stringResource(R.string.label_view_mode),
                stringResource(R.string.action_more),
            ),
            selectedIndex = tab.ordinal,
            onSelect = { tab = NotifDrawerTab.entries[it] },
        )
        Spacer(Modifier.height(6.dp))

        // 兜底滚动：类型标签 / 过往讨论都可能超过一屏，抽屉不能长到顶掉标题与分段控件
        Box(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
            AnimatedContent(
                targetState = tab,
                // 段与段之间是「同一张清单换了内容」：弹簧滑入 + 短暂淡出，
                // 与滑动胶囊一起读成「换了一格」，而不是整块被替换
                transitionSpec = {
                    (
                        fadeIn(tween(160)) +
                            slideInVertically(
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
                                initialOffsetY = { it / 4 },
                            )
                        ) togetherWith fadeOut(tween(90))
                },
                label = "notif-drawer-rows",
            ) { current ->
                Column(Modifier.fillMaxWidth()) {
                    when (current) {
                        NotifDrawerTab.CATEGORY -> {
                            NotifCategory.entries.forEach { c ->
                            DrawerOptionRow(
                                label = stringResource(c.labelRes),
                                secondary = null,
                                count = categoryCounts[c] ?: 0,
                                selected = c == category,
                                onClick = { onCategory(c) },
                                leading = {
                                    TintChip(
                                        categoryIcon(c),
                                        role = if (c == category) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                                        size = 22.dp,
                                        corner = 7.dp,
                                        iconSize = 13.dp,
                                    )
                                },
                            )
                            }
                            // 关注点：与状态**正交**的第二条轴（多选并集，空 = 不筛）。
                            // 放在分类段里而不是新开第 5 段：四段已经占满宽度，再加一段每段只剩 70dp。
                            DrawerSection(
                                title = stringResource(R.string.label_focus),
                                action = if (focus.isNotEmpty()) {
                                    stringResource(R.string.action_clear_selection) to onClearFocus
                                } else {
                                    null
                                },
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                NotifFocus.entries.forEach { f ->
                                    SquareTag(
                                        text = stringResource(f.labelRes),
                                        // 「待我审批」要等富化回来才算得准：没核对完就不显示数字，
                                        // 否则会读成「你没有待审的 PR」——这个功能最不该撒的谎
                                        count = if (f == NotifFocus.REVIEW && !reviewCountKnown) null else focusCounts[f],
                                        selected = f in focus,
                                    ) { onToggleFocus(f) }
                                }
                            }
                        }

                        NotifDrawerTab.TYPE -> {
                            DrawerSection(
                                title = stringResource(R.string.label_type),
                                action = if (selectedTypes.isNotEmpty()) {
                                    stringResource(R.string.action_clear_selection) to onClearTypes
                                } else {
                                    null
                                },
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                allTypes.forEach { t ->
                                    SquareTag(
                                        text = typeShortLabel(t),
                                        count = typeCounts[t],
                                        selected = t in selectedTypes,
                                    ) { onToggleType(t) }
                                }
                            }
                        }

                        NotifDrawerTab.VIEW -> NotifLayout.entries.forEach { l ->
                            DrawerOptionRow(
                                label = stringResource(l.labelRes),
                                secondary = stringResource(l.descRes),
                                count = null,
                                selected = layout == l,
                                onClick = { onLayout(l) },
                                leading = {
                                    TintChip(
                                        Icons.Filled.Tune,
                                        role = if (layout == l) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                                        size = 22.dp,
                                        corner = 7.dp,
                                        iconSize = 13.dp,
                                    )
                                },
                            )
                        }

                        NotifDrawerTab.MORE -> {
                            DrawerSection(stringResource(R.string.label_time_range))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                NotifRange.entries.forEach { r ->
                                    SquareTag(
                                        text = stringResource(r.labelRes),
                                        count = null,
                                        selected = range == r,
                                    ) { onRange(r) }
                                }
                            }
                            DrawerSection(stringResource(R.string.label_sort))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                NotifSort.entries.forEach { s ->
                                    SquareTag(
                                        text = stringResource(s.labelRes),
                                        count = null,
                                        selected = sort == s,
                                    ) { onSort(s) }
                                }
                            }
                            // 标签 / 里程碑的候选来自富化结果：没有 PR 富化到就没有这一段，
                            // 而不是给一排点了必然空的标签
                            if (labelOptions.isNotEmpty()) {
                                DrawerSection(
                                    title = stringResource(R.string.label_tag),
                                    action = if (selectedLabels.isNotEmpty()) {
                                        stringResource(R.string.action_clear_selection) to { selectedLabels.forEach { onToggleLabel(it) } }
                                    } else {
                                        null
                                    },
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    labelOptions.forEach { l ->
                                        SquareTag(
                                            text = l,
                                            count = null,
                                            selected = l in selectedLabels,
                                        ) { onToggleLabel(l) }
                                    }
                                }
                            }
                            if (milestones.isNotEmpty()) {
                                DrawerSection(
                                    title = stringResource(R.string.label_milestone),
                                    action = if (selectedMilestone != null) {
                                        stringResource(R.string.action_clear_selection) to { onMilestone(null) }
                                    } else {
                                        null
                                    },
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    milestones.forEach { m ->
                                        SquareTag(
                                            text = m,
                                            count = null,
                                            selected = selectedMilestone == m,
                                        ) { onMilestone(m) }
                                    }
                                }
                            }
                            DrawerSection(
                                title = stringResource(R.string.label_past_issues),
                                action = null,
                            )
                            if (history.isEmpty()) {
                                Text(
                                    stringResource(R.string.note_past_issues_hint),
                                    fontSize = 11.5.sp,
                                    lineHeight = 17.sp,
                                    color = Primer.TextTertiary,
                                    modifier = Modifier.padding(vertical = 6.dp),
                                )
                            } else {
                                history.forEach { h ->
                                    DrawerHistoryRow(
                                        item = h,
                                        onClick = { onOpenHistory(h) },
                                        onRestore = { onRestoreHistory(h) },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

/** 分类的语义图标（与 `TintRole` 的取色无关，角色由调用点给）。 */
private fun categoryIcon(c: NotifCategory): ImageVector = when (c) {
    NotifCategory.UNREAD -> Icons.Filled.MarkEmailUnread
    NotifCategory.ALL -> Icons.Filled.Notifications
    NotifCategory.PARTICIPATING -> Icons.Filled.Checklist
    NotifCategory.DONE -> Icons.Filled.Archive
}

/**
 * 类型短名的展示文案。
 *
 * 模型层给的是**资源 ID**（[typeShortNameRes]），未知类型返回 0 ——
 * 那种情况原样透出 `subjectType`，不吞掉后端新增的类型。
 */
@Composable
private fun typeShortLabel(subjectType: String): String =
    // `let` 是 inline 函数，所以这里可以调 stringResource（普通 lambda 里不行）
    typeShortNameResOrNull(subjectType)?.let { stringResource(it) } ?: subjectType

/** 抽屉里的小节标题（11sp / 加粗 / 三级灰）。 */
@Composable
private fun DrawerSection(
    title: String,
    action: Pair<String, () -> Unit>? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 2.dp, top = 10.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Primer.TextTertiary,
        )
        Spacer(Modifier.weight(1f))
        if (action != null) {
            Text(
                action.first,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.Blue500,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { action.second() }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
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
            .cardSurface(shape = FloatCardShape, elevation = CardElevation)
            .height(34.dp)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(Icons.Filled.Search, TintRole.ACCENT, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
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
                            stringResource(R.string.hint_search_notifications),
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
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.action_clear_search),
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
 * 抽屉里的一行：**高密度浮层卡**（10dp 圆角 / 2dp 阴影 / 3dp 卡距）+ 图标牌 + 名称 + ✓。
 *
 * 尺寸照搜索页的 `OptionRow`（h10·v7、13sp、22dp 牌）：同屏 6~7 行，
 * 旧面板那种「标题 + 说明 + 40dp 单选卡」一屏只放得下 3 行半。
 */
@Composable
private fun DrawerOptionRow(
    label: String,
    secondary: String?,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), elevation = 2.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Primer.Blue500 else Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (secondary != null) {
                Text(
                    secondary,
                    fontSize = 11.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (count != null) {
            Text(
                if (count > 99) "99+" else "$count",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Primer.Blue500 else Primer.TextTertiary,
            )
            Spacer(Modifier.width(6.dp))
        }
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = Primer.Blue500,
                modifier = Modifier.size(16.dp),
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
    onClick: () -> Unit,
) {
    val ink = if (selected) role.color() else Primer.TextSecondary
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) role.color().copy(alpha = 0.12f) else Color.Transparent)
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

/** 过往讨论一行：类型方块 + 标题 + `仓库 #号 · 时间` + 「恢复未读」（高密度，h8·v7）。 */
@Composable
private fun DrawerHistoryRow(
    item: ArchivedThread,
    onClick: () -> Unit,
    onRestore: () -> Unit,
) {
    // 不再需要 runCatching：typeShortLabel 自己就带「未知类型原样透出」的兜底
    val meta = typeShortLabel(item.subjectType)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), elevation = 2.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(Primer.Gray150),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                meta.take(2),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextSecondary,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.repoFullName + (item.number?.let { " #$it" } ?: ""),
                    fontSize = 10.5.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    relativeTimeOf(item.updatedAtMs).resolve(),
                    fontSize = 10.5.sp,
                    color = Primer.TextTertiary,
                )
                if (item.isDone) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.state_completed),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Primer.Green500,
                    )
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.action_restore_unread),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.Blue500,
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .border(1.dp, Primer.Gray200, RoundedCornerShape(7.dp))
                .clickable { onRestore() }
                .padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

/**
 * 默认视图名：`未读 · 待我处理` / `全部 · 2 类型`。
 *
 * 预填而不是留空：保存视图时用户要的是「这把口径」，命名只是给这把口径起个标签 ——
 * 让他从空白框开始想名字，多数人会直接放弃。
 */
@Composable
private fun defaultViewName(
    category: NotifCategory,
    focus: Set<NotifFocus>,
    types: Set<String>,
    range: NotifRange,
): String {
    val parts = mutableListOf(stringResource(category.labelRes))
    if (focus.isNotEmpty()) {
        // `map` 是 inline 函数，所以 lambda 里可以调 stringResource；
        // `joinToString` 不是 inline（走普通函数引用），在里面调会编译不过
        parts += focus.sortedBy { it.ordinal }.map { stringResource(it.labelRes) }.joinToString("·")
    }
    if (types.isNotEmpty()) parts += stringResource(R.string.notif_summary_type_count, types.size)
    if (range != NotifRange.ALL) parts += stringResource(range.labelRes)
    return parts.joinToString(" · ").take(24)
}

/**
 * 一枚保存视图：名字 + 删除 ✕。
 *
 * 删除用**常驻的 ✕** 而不是长按：长按删除在这个抽屉里已经被消息行占用了语义
 * （长按 = 快捷动作），同一个手势在两处干不同的事最容易点错。
 */
@Composable
private fun ViewChip(
    name: String,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Primer.Blue500.copy(alpha = 0.12f))
            .border(0.5.dp, Color.Transparent, RoundedCornerShape(6.dp))
            .clickable { onApply() }
            .padding(start = 9.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.Blue500,
            maxLines = 1,
        )
        Spacer(Modifier.width(3.dp))
        Icon(
            Icons.Filled.Close,
            contentDescription = stringResource(R.string.action_delete),
            tint = Primer.Blue500.copy(alpha = 0.7f),
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .clickable { onDelete() }
                .padding(3.dp),
        )
    }
}

/** 保存视图的内联命名行：浮层卡 + 输入框 + 保存 / 取消（不弹第二个 Dialog）。 */
@Composable
private fun SaveViewRow(
    name: String,
    onName: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), elevation = 2.dp)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(Icons.Filled.Bookmark, TintRole.ACCENT, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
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
                            stringResource(R.string.hint_view_name),
                            fontSize = 12.5.sp,
                            color = Primer.TextTertiary,
                        )
                    }
                    inner()
                }
            },
        )
        Text(
            stringResource(R.string.action_save),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (name.isBlank()) Primer.Gray300 else Primer.Blue500,
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .clickable { onConfirm() }
                .padding(horizontal = 7.dp, vertical = 4.dp),
        )
        Text(
            stringResource(R.string.action_cancel),
            fontSize = 11.5.sp,
            color = Primer.TextSecondary,
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .clickable { onCancel() }
                .padding(horizontal = 7.dp, vertical = 4.dp),
        )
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
 */
@Composable
fun NotifSelectionBar(
    selectedCount: Int,
    visibleCount: Int,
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
            Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (running) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = Primer.Blue500,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.state_processing), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
                Spacer(Modifier.weight(1f))
            } else {
                Text(
                    stringResource(R.string.label_selected_of_visible, selectedCount, visibleCount),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextPrimary,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
            }
            SelectionAction(Icons.Filled.MarkEmailRead, stringResource(R.string.state_read), !running && selectedCount > 0, onRead)
            SelectionAction(Icons.Filled.Done, stringResource(R.string.state_done), !running && selectedCount > 0, onDone)
            SelectionAction(Icons.Filled.VolumeOff, stringResource(R.string.action_mute), !running && selectedCount > 0, onMute)
            SelectionAction(Icons.Filled.MoreHoriz, stringResource(R.string.action_more), !running && selectedCount > 0, onMore)
            SelectionAction(Icons.Filled.Close, stringResource(R.string.action_exit), true, onExit)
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
fun NotifSelectionTopBar(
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
            Icon(Icons.Filled.Close, stringResource(R.string.action_exit_multiselect), tint = Primer.TextSecondary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.label_selected, selectedCount), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.suffix_of_total, visibleCount), fontSize = 12.sp, color = Primer.TextSecondary)
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable { onToggleAll() }.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedStateIcon(
                // 「取消全选」用 Deselect（虚线方框），不要用 Close（✕）：
                // ✕ 在这一屏同时是「退出多选」，两个完全不同的动作共用一个图标会点错。
                icon = if (allSelected) Icons.Filled.Deselect else Icons.Filled.SelectAll,
                contentDescription = null,
                tint = Primer.Blue500,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                if (allSelected) stringResource(R.string.action_deselect_all) else stringResource(R.string.action_select_all),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.Blue500,
            )
        }
    }
}
