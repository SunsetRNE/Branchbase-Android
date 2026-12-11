package com.branchbase.uikit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.CardShadowLevel

/**
 * 页面顶栏的**唯一写法**：返回一枚浮层小卡 + 标题一枚浮层小卡。
 *
 * 形状来自仓库页 495 的裁决（`RepoHeaderCards`）：通栏白底顶栏砍掉，返回与标题各自成块、
 * 浮在页面上，与列表卡同一套阴影分层 —— [FloatCardShape]（9dp）+ [CardShadowLevel.Subtle]、
 * 一行 [FloatCardRowHeight]（32dp）。
 *
 * ## 为什么全 App 只有这一处实现
 *
 * 在此之前每个页面各抄一份「裸 `Row` + 24dp 箭头 + 8dp + 16sp 标题」：字号在 15 / 16 / 17sp 之间漂、
 * 内边距在 12 / 16dp 之间漂、有的还带一条 1dp 分隔线。**同一个视觉问题只允许一种实现**，
 * 所以顶栏收进这里，各页只报「标题 / 副标题 / 右侧动作」。
 *
 * ## 三条硬约定
 *
 * 1. **返回是按钮**（[FloatingCardButton]：卡面 + 全 App 唯一的按压缩放原语）；**标题不是** ——
 *    它没有动作，套按钮会让读屏把它念成按钮。两者只共用卡面。
 * 2. **右侧动作不进卡**：保持各页原有的图标 / 文字 / 胶囊形态与命中区，本组件只负责把它们**钉在右缘**。
 * 3. **标题卡宽度跟文字走**（`weight(1f, fill = false)`），名字太长时由文字自己省略；
 *    右侧动作先量，标题最多占剩下的宽度 —— 两者不会互相挤出屏幕。
 *
 * @param title 标题（16sp SemiBold，单行省略）。
 * @param onBack 返回回调；**不给就没有返回卡**（首页 / 消息页这类无返回的顶栏）。
 * @param backLabel 返回的无障碍文案（`action_back`）；给了 [onBack] 就必须给。
 * @param subtitle 副标题（11sp Tertiary，单行省略），画在标题卡**内部**第二行。
 * @param titleAccessory 紧跟标题的附件（未读徽标 / 条数胶囊），画在标题卡**内部**、标题右侧。
 * @param backIcon 返回图标；图片查看器这类「关闭即返回」的页面换成自己的关闭图标。
 * @param backEnabled 返回是否可点（提交中 / 忙碌态用），不可点时卡面仍在、不响应。
 * @param center 标题卡与右侧动作之间的「中间卡」槽（首页：随列表上抬收进来的小搜索卡）。
 *               宽度 = 两者之间剩下的空位，要多少自己拿（`layout` / `fillMaxWidth(fraction)`）；
 *               默认空槽量出来是 0×0，其余页面的顶栏与以前逐像素相同。
 * @param actions 右侧动作，原样渲染、钉在右缘。
 * @param onTitleWidth 标题卡**实测宽度**（px）。给「收起态要落在标题卡右侧空位里」的浮层用
 *        （主界面「仓库」Tab 的搜索行：它展开时比 `center` 槽宽，只能画在顶栏之上、
 *        按标题卡的右缘算自己的左边距）。回调在**量标题卡时**触发（量阶段），
 *        宿主只在值变化时写状态；默认空实现 —— 其余顶栏不受影响。
 */
@Composable
fun PageHeaderCards(
    title: String,
    onBack: (() -> Unit)? = null,
    backLabel: String? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleAccessory: @Composable () -> Unit = {},
    backIcon: ImageVector = BranchbaseIcons.AutoMirrored.Filled.ArrowBack,
    backEnabled: Boolean = true,
    contentPadding: PaddingValues = PageHeaderPadding,
    center: @Composable () -> Unit = {},
    actions: @Composable () -> Unit = {},
    onTitleWidth: (Int) -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            PageHeaderBackCard(onBack = onBack, backLabel = backLabel, icon = backIcon, enabled = backEnabled)
            Spacer(Modifier.width(PageHeaderGap))
        }
        // 标题卡 + 右侧动作：动作先量（钉右缘），标题卡最多占剩下的宽度。
        // 不用两个 weight —— 两个 weight 各分一半剩余空间，短标题时动作会停在半路而不是右缘。
        SubcomposeLayout(Modifier.weight(1f)) { constraints ->
            val actionPlaceables = subcompose(PageHeaderSlot.Actions) {
                Row(verticalAlignment = Alignment.CenterVertically) { actions() }
            }.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
            val actionsWidth = actionPlaceables.maxOfOrNull { it.width } ?: 0
            val actionsHeight = actionPlaceables.maxOfOrNull { it.height } ?: 0
            val gap = if (actionsWidth > 0) PageHeaderGap.roundToPx() else 0
            val titlePlaceable = subcompose(PageHeaderSlot.Title) {
                PageHeaderTitleCard(title, subtitle, titleAccessory)
            }.first().measure(
                constraints.copy(
                    minWidth = 0,
                    minHeight = 0,
                    maxWidth = (constraints.maxWidth - actionsWidth - gap).coerceAtLeast(0),
                ),
            )
            onTitleWidth(titlePlaceable.width)
            // 中间槽：吃标题卡与右侧动作之间剩下的空位（标题卡跟文字走、动作钉右缘，两者都不会被它挤动）。
            // 空槽量出来是 0×0，放在标题卡右侧 8dp 处 —— 与没有这个槽时逐像素相同。
            val centerGap = PageHeaderGap.roundToPx()
            val centerMax = (constraints.maxWidth - titlePlaceable.width - actionsWidth - gap - centerGap)
                .coerceAtLeast(0)
            val centerPlaceables = subcompose(PageHeaderSlot.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) { center() }
            }.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = centerMax)) }
            val centerWidth = centerPlaceables.maxOfOrNull { it.width } ?: 0
            val centerHeight = centerPlaceables.maxOfOrNull { it.height } ?: 0
            val height = maxOf(titlePlaceable.height, actionsHeight, centerHeight)
            val width = if (constraints.hasBoundedWidth) {
                constraints.maxWidth
            } else {
                titlePlaceable.width + centerGap + centerWidth + actionsWidth + gap
            }
            layout(width, height) {
                titlePlaceable.placeRelative(0, (height - titlePlaceable.height) / 2)
                centerPlaceables.forEach { it.placeRelative(titlePlaceable.width + centerGap, (height - it.height) / 2) }
                actionPlaceables.forEach { it.placeRelative(width - it.width, (height - it.height) / 2) }
            }
        }
    }
}

/** 顶栏默认外边距：左右 12dp / 上下 8dp（与仓库页 495 的 `RepoHeaderCards` 一致）。 */
val PageHeaderPadding: PaddingValues = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)

/**
 * 返回小卡：顶栏左端那一枚（[FloatCardRowHeight] 32dp / [FloatCardShape] 9dp / [CardShadowLevel.Subtle]，图标 18dp）。
 *
 * 单独暴露给**中间不是标题**的顶栏复用同一份卡面（搜索页：返回 + 搜索卡 + 选项入口），
 * 免得那里再手抄一份 `FloatingCardButton` 参数。
 */
@Composable
fun PageHeaderBackCard(
    onBack: () -> Unit,
    backLabel: String? = null,
    icon: ImageVector = BranchbaseIcons.AutoMirrored.Filled.ArrowBack,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    FloatingCardButton(
        onClick = onBack,
        enabled = enabled,
        modifier = modifier.size(FloatCardRowHeight),
        shape = FloatCardShape,
        level = CardShadowLevel.Subtle,
        contentPadding = PaddingValues(0.dp),
    ) {
        Icon(
            icon,
            contentDescription = backLabel,
            tint = Primer.IconPrimary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 返回卡与标题卡之间、标题卡与右侧动作之间的间距：8dp。
 *
 * 公开出来给「中间槽里的东西想紧贴右侧动作」的调用点用（消息页的扩展常驻槽：轨道按钮与
 * 筛选 / 刷新 / 已读是同一排图标，间距要一样）。
 */
val PageHeaderGap = 8.dp

/** [SubcomposeLayout] 的三个槽位。 */
private enum class PageHeaderSlot { Title, Center, Actions }

/**
 * 标题卡：与返回卡同一套小卡形状与阴影，**不可点**（没有动作，套按钮会被读屏念成按钮）。
 *
 * 单行标题时卡高恒为 [FloatCardRowHeight]；有副标题时两行撑高（16sp + 11sp），卡高跟着内容走。
 */
@Composable
private fun PageHeaderTitleCard(
    title: String,
    subtitle: String?,
    accessory: @Composable () -> Unit,
) {
    val twoLines = !subtitle.isNullOrBlank()
    Box(
        modifier = Modifier
            .cardSurface(shape = FloatCardShape, level = CardShadowLevel.Subtle)
            .heightIn(min = FloatCardRowHeight)
            .padding(horizontal = 10.dp, vertical = if (twoLines) 3.dp else 0.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                accessory()
            }
            if (twoLines) {
                Text(
                    subtitle!!,
                    fontSize = 11.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
