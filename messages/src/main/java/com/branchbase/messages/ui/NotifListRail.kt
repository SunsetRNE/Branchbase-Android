package com.branchbase.messages.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.messages.NotifOwnedKey
import com.branchbase.messages.NotifTextKey
import com.branchbase.messages.model.NotifList
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.theme.color
import com.branchbase.uikit.HintTooltip
import com.branchbase.uikit.PageHeaderGap
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.MotionRuntime

/**
 * 顶栏「扩展常驻槽」：一条住在标题卡与右侧三枚动作之间的**横轨**（`PageHeaderCards` 的 `center` 槽）。
 *
 * 轨道上的列表是**提前预设好的一套口径**（[NotifList]，自带判定），抽屉里的是用户手动选的参数 ——
 * 两者是两层，同时成立。轨道自己**不写任何抽屉状态**，只报「应用了哪个列表」。
 *
 * ## 状态
 *
 * | 状态 | 轨道上有什么 |
 * |---|---|
 * | 闲置 | 只有轨道按钮 |
 * | 点轨道按钮 | 全部图标展开，靠右排 |
 * | 点某个图标 | 应用它，其余收起，只留它 |
 * | 再点轨道按钮 | 全部图标再展开，已应用的那枚高亮 |
 *
 * 再点一次已应用的图标 = 取消（由调用点判断，[onSelectList] / [onSelectTask] 每次都报）。
 *
 * 轨道上住着三种东西，从右往左（离轨道按钮由近到远）：预设列表（[NotifList]，自带判定）、
 * 「过往 Issue」（另一套数据源）、用户存下的**待办任务**（一套抽屉参数的快照，图标是名字的首字）。
 * 待办任务长按出「改名 / 删除」菜单；预设列表长按出名字气泡。
 *
 * ## 为什么是横轨而不是 SideRail 的第三个宿主
 *
 * SideRail 是贴屏幕边的竖轨（`:ui-kit` 的 `rail` 包）；这里是顶栏里的一条，宽度跟内容走、
 * 靠右排，放不下时向左溢出 → 横向滚动 + 两端渐隐。手机 / 折叠 / 平板 / 三折叠的顶栏空位宽度
 * 差很多，自适应宽度 + 滚动渐隐让同一条轨在四种屏上都成立。
 */
@Composable
internal fun NotifListRail(
    appliedList: NotifList?,
    appliedTask: String?,
    tasks: List<String>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectList: (NotifList) -> Unit,
    onSelectTask: (String) -> Unit,
    onRenameTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // 轨道按钮之外剩下的宽度就是列表图标能占的上限（先取出来：`Row` 的作用域里拿不到它）
        val stripMax = (maxWidth - RailSlotSize).coerceAtLeast(0.dp)
        Row(
            Modifier
                .align(Alignment.CenterEnd)
                // `PageHeaderCards` 在中间槽与右侧动作之间留了 [PageHeaderGap]；轨道按钮要跟筛选 / 刷新 /
                // 已读是同一排等距的图标（实测：其余图标牌之间都是 12dp，差了这 8dp 就是 20dp），所以往右补上这一段
                .offset(x = PageHeaderGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 列表图标在**轨道按钮左边**：宽度跟内容走，放不下时向左溢出。
            // （顺序别写反：这一行从左往右排，先写的在左 —— 轨道按钮必须最后写才钉在右端、紧贴筛选图标。）
            Row(
                Modifier
                    .widthIn(max = stripMax)
                    // 渐隐必须在滚动**外面**（写在 `horizontalScroll` 之前）：它按自己的 `size` 画，
                    // 写在里面量到的是**内容**宽度（放不下时比可见区宽），渐隐会贴在内容两端而不是可见区两端。
                    .railScrollFadeX(scroll, Primer.BackgroundPrimary)
                    .horizontalScroll(scroll),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 逆序画：第 1 个列表紧贴轨道按钮（这一列靠右排），待办任务排在最左
                tasks.asReversed().forEach { name ->
                    AnimatedVisibility(
                        visible = expanded || name == appliedTask,
                        enter = expandHorizontally(tween(MotionRuntime.duration(RAIL_EXPAND_MS))) +
                            fadeIn(tween(MotionRuntime.duration(RAIL_FADE_MS))),
                        exit = shrinkHorizontally(tween(MotionRuntime.duration(RAIL_EXPAND_MS))) +
                            fadeOut(tween(MotionRuntime.duration(RAIL_FADE_MS))),
                    ) {
                        TaskSlot(
                            name = name,
                            applied = name == appliedTask,
                            onClick = { onSelectTask(name) },
                            onRename = { onRenameTask(name) },
                            onDelete = { onDeleteTask(name) },
                        )
                    }
                }
                NotifList.entries.reversed().forEach { list ->
                    AnimatedVisibility(
                        visible = expanded || list == appliedList,
                        enter = expandHorizontally(tween(MotionRuntime.duration(RAIL_EXPAND_MS))) +
                            fadeIn(tween(MotionRuntime.duration(RAIL_FADE_MS))),
                        exit = shrinkHorizontally(tween(MotionRuntime.duration(RAIL_EXPAND_MS))) +
                            fadeOut(tween(MotionRuntime.duration(RAIL_FADE_MS))),
                    ) {
                        RailSlot(
                            hint = notifText(list.labelKey),
                            icon = listIcon(list),
                            role = listRole(list),
                            applied = list == appliedList,
                            onClick = { onSelectList(list) },
                        )
                    }
                }
            }
            // 轨道按钮钉在右端（紧贴筛选图标），不参与滚动
            RailSlot(
                hint = notifText(NotifOwnedKey.LABEL_NOTIF_LIST_RAIL),
                icon = BranchbaseIcons.Filled.Dashboard,
                role = if (expanded) TintRole.EMPHASIS else TintRole.NEUTRAL_SUBTLE,
                applied = false,
                onClick = onToggleExpanded,
            )
        }
    }
    LaunchedEffect(expanded) {
        if (!expanded) return@LaunchedEffect
        // 展开时停在最右（紧贴轨道按钮的那几枚先露出）；槽位展开动画期间最大值在变，跟着走
        snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) }
    }
}

/** 命中区与顶栏三连同档（34dp 盒 + 22dp 图标牌）。 */
private val RailSlotSize = 34.dp

/** 图标槽位展开 / 收起的时长（与原型一致）。 */
private const val RAIL_EXPAND_MS = 200
private const val RAIL_FADE_MS = 160

/**
 * 滚动时的两端渐隐：滚到头的那一端不渐隐（与 SideRail 的竖向渐隐同一套写法）。
 *
 * 两处别写反（写反一处，溢出时整条轨道会被擦成空白）：
 * ① **渐隐要在滚动外面**（调用点 `railScrollFadeX(...)` 写在 `horizontalScroll` 之前），
 *    否则量到的是内容宽度而不是可见区宽度；
 * ② 渐变色**两端都从边缘起算**：`DstIn` 把整层乘上源 alpha，矩形之外的区域取渐变的**端点色**，
 *    所以「该保留」的那一侧端点必须是不透明的 [background]，否则整层都被擦掉。
 */
@Composable
private fun Modifier.railScrollFadeX(scrollState: ScrollState, background: Color): Modifier {
    val fadePx = with(LocalDensity.current) { RailFadeWidth.toPx() }
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = fadePx.coerceAtMost(size.width)
            if (fade <= 0f) return@drawWithContent
            if (scrollState.canScrollForward) {
                // 右端还有内容：右缘擦掉、往左 32dp 处保留
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(background, Color.Transparent),
                        startX = size.width - fade,
                        endX = size.width,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (scrollState.canScrollBackward) {
                // 左端还有内容：左缘擦掉、往右 32dp 处保留
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, background),
                        startX = 0f,
                        endX = fade,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

private val RailFadeWidth = 32.dp

/** 图标牌本体（22dp / 7dp 圆角 / 13dp 图标）；应用中的那一枚底色加深并带一圈描边。 */
@Composable
private fun RailChip(role: TintRole, applied: Boolean, content: @Composable () -> Unit) {
    val tint = role.color()
    Box(
        Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(tint.copy(alpha = if (applied) 0.24f else 0.12f))
            .then(
                if (applied) Modifier.border(1.5.dp, tint, RoundedCornerShape(7.dp)) else Modifier,
            ),
        contentAlignment = Alignment.Center,
        content = { content() },
    )
}

/** 一枚轨道图标（预设列表 / 轨道按钮）：点击做动作、长按出提示气泡。 */
@Composable
private fun RailSlot(
    hint: String,
    icon: ImageVector,
    role: TintRole,
    applied: Boolean,
    onClick: () -> Unit,
) {
    Box(Modifier.size(RailSlotSize)) {
        HintTooltip(
            hint = hint,
            onClick = onClick,
            modifier = Modifier.matchParentSize(),
        ) {
            RailChip(role = role, applied = applied) {
                Icon(icon, contentDescription = hint, tint = role.color(), modifier = Modifier.size(13.dp))
            }
        }
    }
}

/**
 * 一枚**待办任务**：图标牌里是名字的首字（一眼能认出是哪条），点击应用、长按出「改名 / 删除」。
 *
 * 不用 [HintTooltip]：它长按出的是名字气泡，而任务的长按要出菜单；名字放在菜单的第一行。
 */
@Composable
private fun TaskSlot(
    name: String,
    applied: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val tint = TintRole.NEUTRAL.color()
    Box(Modifier.size(RailSlotSize)) {
        Box(
            Modifier
                .matchParentSize()
                .clip(CircleShape)
                .combinedClickable(onClick = onClick, onLongClick = { menuOpen = true })
                .semantics(mergeDescendants = true) { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) {
            RailChip(role = TintRole.NEUTRAL, applied = applied) {
                Text(
                    name.trim().take(1).uppercase(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = tint,
                )
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            Text(
                name,
                fontSize = 12.sp,
                color = Primer.TextTertiary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            HorizontalDivider(color = Primer.Gray200)
            DropdownMenuItem(
                text = { Text(notifText(NotifOwnedKey.ACTION_RENAME), fontSize = 13.sp, color = Primer.TextPrimary) },
                leadingIcon = {
                    Icon(BranchbaseIcons.Filled.Edit, contentDescription = null, tint = Primer.TextSecondary, modifier = Modifier.size(16.dp))
                },
                onClick = { menuOpen = false; onRename() },
            )
            DropdownMenuItem(
                text = { Text(notifText(NotifTextKey.ACTION_DELETE), fontSize = 13.sp, color = Primer.Red500) },
                leadingIcon = {
                    Icon(BranchbaseIcons.Filled.Delete, contentDescription = null, tint = Primer.Red500, modifier = Modifier.size(16.dp))
                },
                onClick = { menuOpen = false; onDelete() },
            )
        }
    }
}

private fun listIcon(list: NotifList): ImageVector = when (list) {
    NotifList.PR -> BranchbaseIcons.Filled.Merge
    NotifList.SUBSCRIBED -> BranchbaseIcons.Filled.Notifications
    NotifList.ASSIGNED_ISSUE -> BranchbaseIcons.Filled.PersonAdd
    NotifList.PAST_ISSUE -> BranchbaseIcons.Filled.Archive
    NotifList.REVIEW_PR -> BranchbaseIcons.Filled.RateReview
    // 与通知行上的 PR 图标同一枚（AutoMirrored.Filled.CallMerge），区别于「所有 PR 列表」的 Merge
    NotifList.PAST_PR -> BranchbaseIcons.AutoMirrored.Filled.CallMerge
    // 与通知行上的 Issue 图标同一枚（Adjust）；「过往 Issue」那枚是归档（Archive），两者别混
    NotifList.PAST_HISTORY_ISSUE -> BranchbaseIcons.Filled.Adjust
}

private fun listRole(list: NotifList): TintRole = when (list) {
    NotifList.PR -> TintRole.ACCENT
    NotifList.SUBSCRIBED -> TintRole.NEUTRAL
    NotifList.ASSIGNED_ISSUE -> TintRole.WARNING
    NotifList.PAST_ISSUE -> TintRole.NEUTRAL
    // 与首页「待我审查的 PR」那一行同一枚图标牌（RateReview / SUCCESS）：从首页跳进来时认得出是同一件事
    NotifList.REVIEW_PR -> TintRole.SUCCESS
    NotifList.PAST_PR -> TintRole.DONE
    NotifList.PAST_HISTORY_ISSUE -> TintRole.ACCENT
}
