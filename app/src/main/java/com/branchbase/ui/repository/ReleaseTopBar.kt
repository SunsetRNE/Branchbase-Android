package com.branchbase.ui.repository

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.uikit.DrawerOptionRow
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.bubbleEnter
import com.branchbase.uikit.theme.bubbleExit
import com.branchbase.uikit.theme.cardShadow
import java.util.Locale

/**
 * 发布页顶栏右端的**数量卡**，也是筛选入口（2026-12-23 用户裁决）。
 *
 * 两条裁决叠在这一枚卡上：
 *
 * 1. 「发布数量」显示挪到右上角、做成方块卡 —— 它原先是列表最上面那行「发布 · N」里的数字。
 * 2. 数量卡新增浮窗：点它弹出单列清单（全部 / 发行版 / 预发行版 / 标签），选中即生效。
 *
 * 卡面与返回小卡、「新建发布」入口同一套（[FloatCardRowHeight] 32dp / [FloatCardShape] 9dp / Subtle 阴影），
 * 所以三枚卡在顶栏里是一排同形的方块。卡上只写数字、不写「发布」二字 —— 32dp 里放不下，顶栏这一行本身就是发布页。
 *
 * 数字是**当前视图已加载**的条数（每页 30 条，翻页后变大），不是仓库的总数 —— REST 列表接口不给总数。
 * 有筛选在生效时数字走主色、右上角压一枚圆点（与 issue 页筛选入口同一套记法；717 的教训：角标不写数字）。
 */
@Composable
fun ReleaseFilterButton(
    count: Int,
    view: ReleaseView,
    onViewChange: (ReleaseView) -> Unit,
) {
    // 不落盘：进程重建后浮窗不该自己弹出来
    var open by remember { mutableStateOf(false) }
    // 显隐走 MutableTransitionState（与 issue 筛选浮窗同一套）：收起动画播完才卸载，
    // 卸载后不留一个透明窗口吃点击。
    val popupState = remember { MutableTransitionState(false) }
    val density = LocalDensity.current
    val label = stringResource(R.string.label_releases_count, compactReleaseCount(count))
    Box {
        FloatingCardButton(
            onClick = { open = true; popupState.targetState = true },
            modifier = Modifier
                .defaultMinSize(minWidth = FloatCardRowHeight, minHeight = FloatCardRowHeight)
                .semantics(mergeDescendants = true) { contentDescription = label },
            shape = FloatCardShape,
            level = CardShadowLevel.Subtle,
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            Text(
                compactReleaseCount(count),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (open || !view.isDefault) Primer.Blue500 else Primer.TextPrimary,
                maxLines = 1,
            )
        }
        if (!open && !view.isDefault) {
            // 有筛选生效：一枚圆点，**中心**压在卡的右上角（往外挪它自己的半径）。不写数字（717）。
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = ReleaseFilterActiveDotSize / 2, y = -ReleaseFilterActiveDotSize / 2)
                    .size(ReleaseFilterActiveDotSize)
                    .background(Primer.Blue500, CircleShape),
            )
        }
        if (popupState.currentState || popupState.targetState) {
            Popup(
                alignment = Alignment.TopEnd,
                // 横向 +8dp：弹窗外圈留给阴影的那一圈垫在卡与窗口之间，抵消掉之后卡面右缘正好与入口右缘对齐
                offset = IntOffset(
                    with(density) { ReleaseFilterShadowRoom.roundToPx() },
                    with(density) { ReleaseFilterAnchorHeight.roundToPx() },
                ),
                onDismissRequest = { open = false; popupState.targetState = false },
                properties = PopupProperties(focusable = true),
            ) {
                // 外层 Column：给 AnimatedVisibility 一个明确的 ColumnScope 接收者
                Column {
                    AnimatedVisibility(
                        visibleState = popupState,
                        enter = bubbleEnter(TransformOrigin(1f, 0f)),
                        exit = bubbleExit(TransformOrigin(1f, 0f)),
                    ) {
                        ReleaseFilterPanel(
                            view = view,
                            onSelect = { onViewChange(it); open = false; popupState.targetState = false },
                        )
                    }
                }
            }
        }
    }
}

/** 浮窗里的视图落盘用的 Saver：跨进程重建后选中的那一档还在（与 issue 筛选同一套 `rememberSaveable`）。 */
internal val ReleaseViewSaver: Saver<ReleaseView, String> = Saver(
    save = { it.name },
    restore = { runCatching { ReleaseView.valueOf(it) }.getOrDefault(ReleaseView.ALL) },
)

// ───────────────────────────── 浮窗 ─────────────────────────────

/** 浮窗宽度：四行短标签，180dp 足够（再宽就与「贴右上角」打架）。 */
private val ReleaseFilterPanelWidth = 180.dp

/** 浮层卡圆角（与 issue 筛选浮窗、侧轨弹窗浮层卡同档）。 */
private val ReleaseFilterPanelShape = RoundedCornerShape(16.dp)

/** 弹窗外圈留给阴影的边距（弹窗窗口比内容大一圈，阴影不被裁）。 */
private val ReleaseFilterShadowRoom = 8.dp

/** 入口卡（32dp）+ 与浮窗之间 4dp 的缝：浮窗顶边落在入口的下沿。 */
private val ReleaseFilterAnchorHeight = 36.dp

/** 「有筛选生效」的圆点：中心压在入口卡的右上角。 */
private val ReleaseFilterActiveDotSize = 8.dp

/**
 * 单列清单：全部 / 发行版 / 预发行版 / 标签（2026-12-23 用户裁决「单列表」）。
 *
 * 选中即生效并收起浮窗 —— 四项里任选一项，没有「多选」这回事，所以不设「清除筛选」行（「全部」就是清除）。
 */
@Composable
private fun ReleaseFilterPanel(view: ReleaseView, onSelect: (ReleaseView) -> Unit) {
    Column(Modifier.padding(ReleaseFilterShadowRoom).width(ReleaseFilterPanelWidth)) {
        Column(
            Modifier
                .cardShadow(CardShadowLevel.Float, ReleaseFilterPanelShape)
                .background(Primer.BackgroundPrimary, ReleaseFilterPanelShape)
                .border(1.dp, Primer.Border, ReleaseFilterPanelShape)
                .padding(8.dp),
        ) {
            ReleaseView.entries.forEach { option ->
                val selected = view == option
                DrawerOptionRow(
                    label = stringResource(releaseViewLabelRes(option)),
                    secondary = null,
                    count = null,
                    selected = selected,
                    onClick = { onSelect(option) },
                    leading = { FilterIconChip(releaseViewIcon(option), selected) },
                )
            }
        }
    }
}

// ───────────────────────────── 文案、图标、数字 ─────────────────────────────

/** 浮窗四行的文案：全部与标签复用既有键，新增的只有「发行版 / 预发行版」两个。 */
private fun releaseViewLabelRes(view: ReleaseView): Int = when (view) {
    ReleaseView.ALL -> R.string.filter_all
    ReleaseView.RELEASES -> R.string.release_filter_releases
    ReleaseView.PRERELEASES -> R.string.release_filter_prereleases
    ReleaseView.TAGS -> R.string.label_tag
}

private fun releaseViewIcon(view: ReleaseView): ImageVector = when (view) {
    ReleaseView.ALL -> BranchbaseIcons.Filled.SelectAll
    // 发布行的语义图标就是 LocalOffer；预发行版用「新鲜出炉」的星爆
    ReleaseView.RELEASES -> BranchbaseIcons.Filled.LocalOffer
    ReleaseView.PRERELEASES -> BranchbaseIcons.Filled.NewReleases
    ReleaseView.TAGS -> BranchbaseIcons.Filled.Tag
}

/**
 * 数量卡上的数字：上千条压成 `1.2k` / `12k`，卡面因此始终是 32dp 见方。
 *
 * 列表是一页页翻出来的，真要上千条得翻三十多页；那时候「1.2k」比把卡撑成一条长方形要合适。
 */
internal fun compactReleaseCount(n: Int): String = when {
    n < 1_000 -> "$n"
    n < 10_000 -> String.format(Locale.US, "%.1fk", n / 1_000.0)
    else -> "${n / 1_000}k"
}
