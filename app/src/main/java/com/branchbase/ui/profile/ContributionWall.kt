package com.branchbase.ui.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.ui.TintTag
import com.branchbase.ui.theme.PlaceholderSwap
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.TintRole
import com.branchbase.ui.theme.ProfileColors
import com.branchbase.ui.theme.skeletonBlock

/** 单格尺寸与间距（贡献墙的设计取值，改这里即改全局）。 */
private val CELL = 10.dp
private val GAP = 2.dp
private val COL_STEP = 12.dp

private const val DAY_MS = 24L * 60 * 60 * 1000
private val DATE_FMT = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)

/** 区间外格子压到多透明（原先是逐格 `copy(alpha = 0.22f)`，现在只算 5 个色阶一次）。 */
private const val DIMMED_ALPHA = 0.22f

/**
 * 5 级绿阶（复用既有 ProfileColors，与动态页热力图保持一致）。
 *
 * 必须**在 composable 里现取**：主题色只能在 @Composable 上下文读，
 * 而 Canvas 的绘制 lambda 不是 composable 上下文，所以要在外面取成局部值再传进去。
 */
@Composable
private fun contributionLevels(): List<Color> = listOf(
    ProfileColors.ContributionL0,
    ProfileColors.ContributionL1,
    ProfileColors.ContributionL2,
    ProfileColors.ContributionL3,
    ProfileColors.ContributionL4,
)

/**
 * 贡献墙：52 周 × 7 天热力网格（横向滚动，默认停在最右=最近）。
 *
 * 2026-11-29 重绘：
 * - [half] = true 时只看最近 26 周，26 列等比铺满卡片，不横滑；
 * - [highlightDays] 非空时把区间之外的格子压到 22% 透明度（概览卡的范围开关联动）；
 * - 点任意格子回调 [onDaySelected]；[selectedDate] 用于高亮当前选中格。
 *
 * 数据来自 GraphQL `contributionCalendar`；[degradedNote] 非空表示走了降级路径
 * （REST 事件近似），此时标题下方显示数据范围，不伪装成完整贡献墙。
 */
@Composable
fun ContributionWall(
    calendar: ContributionCalendar?,
    loading: Boolean,
    error: String?,
    degradedNote: String? = null,
    selectedDate: String? = null,
    onDaySelected: (ContributionDay) -> Unit = {},
    half: Boolean = false,
    onToggleHalf: ((Boolean) -> Unit)? = null,
    highlightDays: Int? = null,
) {
    val weeks = calendar?.weeks ?: emptyList()
    val max = (calendar?.maxCount ?: 0).coerceAtLeast(1)

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (onToggleHalf != null) {
                    Text(
                        if (half) stringResource(R.string.label_last_half_year) else stringResource(R.string.label_past_year),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextPrimary,
                    )
                    if (degradedNote != null) {
                        Text(degradedNote, fontSize = 10.sp, color = Primer.TextTertiary)
                    }
                } else {
                    Text(
                        stringResource(R.string.label_contribution_wall),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextPrimary,
                    )
                    Text(
                        degradedNote ?: stringResource(R.string.label_past_year),
                        fontSize = 11.sp,
                        color = if (degradedNote != null) Primer.TextTertiary else Primer.Blue500,
                    )
                }
            }
            if (onToggleHalf != null) {
                WallModeToggle(half = half, onChange = onToggleHalf)
            }
        }

        // 区块级过渡：**骨架 → 内容走元素级的 [PlaceholderSwap]**（延迟现身 + 骨架先退 /
        // 内容再进 + 尺寸动画），不是 `Crossfade`。
        PlaceholderSwap(
            loading = loading,
            skeleton = { ContributionWallSkeleton() },
        ) {
            when {
                error != null -> Box(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(error, fontSize = 12.5.sp, color = Primer.TextTertiary)
                }

                weeks.isEmpty() -> Box(
                    Modifier.fillMaxWidth().height(90.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.state_no_contribution_data), fontSize = 12.5.sp, color = Primer.TextTertiary)
                }

                else -> {
                    val shown = if (half) weeks.takeLast(26) else weeks
                    val levels = contributionLevels()
                    if (half) {
                        HalfWall(
                            weeks = shown,
                            max = max,
                            levels = levels,
                            selectedDate = selectedDate,
                            highlightDays = highlightDays,
                            onDaySelected = onDaySelected,
                        )
                    } else {
                        YearWall(
                            weeks = shown,
                            max = max,
                            levels = levels,
                            selectedDate = selectedDate,
                            highlightDays = highlightDays,
                            onDaySelected = onDaySelected,
                        )
                    }
                    WallFooter(calendar)
                }
            }
        }
    }
}

@Composable
private fun WallModeToggle(half: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Primer.Gray150)
            .padding(2.dp),
    ) {
        listOf(false to R.string.label_one_year, true to R.string.label_half_year).forEach { (value, res) ->
            val on = half == value
            Text(
                stringResource(res),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (on) Primer.BackgroundPrimary else Color.Transparent)
                    .clickable { onChange(value) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                fontSize = 10.sp,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                color = if (on) Primer.TextPrimary else Primer.TextTertiary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun YearWall(
    weeks: List<List<ContributionDay>>,
    max: Int,
    levels: List<Color>,
    selectedDate: String?,
    highlightDays: Int?,
    onDaySelected: (ContributionDay) -> Unit,
) {
    val scroll = rememberScrollState()
    val monthLabels = remember(weeks) { monthLabelsOf(weeks) }
    val selectedColor = Primer.TextPrimary
    // 区间外判定的截止日期：**在组合期算一次**，绘制期只做字符串比较（见 `cutoffDate`）。
    // 原先 `isOutside` 在 draw lambda 里逐格 `SimpleDateFormat.parse`：筛选 7/30/365 天时
    // 每帧 210（视口内列）～371（整面墙）次解析 + 每次一个 `copy(alpha)` —— review #4 P0-5。
    val cutoff = remember(weeks, highlightDays) {
        highlightDays?.let { cutoffDate(it, System.currentTimeMillis()) }
    }
    // 压暗色阶也只算一次（5 个 Color，而不是每格一次 copy）。
    val dimLevels = remember(levels, cutoff) {
        cutoff?.let { levels.map { c -> c.copy(alpha = DIMMED_ALPHA) } }
    }
    // 2026-11-29 真机回改：去掉左侧「一 / 三 / 五」星期刻度。
    // 它原本照 GitHub 加，但在 10dp 格子的紧凑卡片里会被读成一列残留物；
    // 月份标签 + 网格本身已经足够定位，半年视图也一直没有这列。
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val density = LocalDensity.current
        val stepPx = with(density) { COL_STEP.toPx() }
        val contentPx = with(density) { (COL_STEP * weeks.size).toPx() }
        val viewportPx = with(density) { maxWidth.toPx() }
        val rawMaxPx = (contentPx - viewportPx).coerceAtLeast(0f)
        // 末尾补 0~11dp：让 scroll.maxValue 落在整列边界上，左侧不会露出半截格子。
        val padPx = if (rawMaxPx > 0f) (stepPx - rawMaxPx % stepPx) % stepPx else 0f
        val pad = with(density) { padPx.toDp() }
        Column(Modifier.horizontalScroll(scroll).padding(end = pad)) {
            // 月份标签（与网格同步滚动）
            Row(Modifier.height(16.dp)) {
                monthLabels.forEachIndexed { idx, (label, startWeek) ->
                    val endWeek = monthLabels.getOrNull(idx + 1)?.second ?: weeks.size
                    Text(
                        label,
                        fontSize = 9.5.sp,
                        color = Primer.TextTertiary,
                        modifier = Modifier.width((COL_STEP * (endWeek - startWeek).coerceAtLeast(1))),
                    )
                }
            }
            Canvas(
                Modifier
                    .width(COL_STEP * weeks.size)
                    .height(COL_STEP * 7)
                    .pointerInput(weeks, highlightDays) {
                        detectTapGestures { offset ->
                            val step = CELL.toPx() + GAP.toPx()
                            val col = (offset.x / step).toInt()
                            val row = (offset.y / step).toInt()
                            weeks.getOrNull(col)?.getOrNull(row)?.let(onDaySelected)
                        }
                    },
            ) {
                val c = CELL.toPx()
                val g = GAP.toPx()
                val radius = CornerRadius(2.dp.toPx())
                val step = c + g
                // 只画**视口内**的列（+1 列余量）。
                //
                // 53 列 × 7 天 = 371 个圆角矩形，而 360dp 宽的卡片一次只看得见约 30 列 ——
                // 其余 2/3 是画了又被父级裁掉的。真机 2026-11-30 00:24:06 那两帧
                // （592.6 / 537.8ms）里，动态页首帧把整面墙一次画完；这里按滚动位置裁掉不可见的列，
                // 首帧绘制量降到约 55%，滚动时也只重画当前可见的 ~30 列。
                //
                // 在 draw lambda 里读 `scroll.value` 是**故意的**：它让画布在横向滚动时
                // 按需重画（否则滚进来的新列会是空白）。代价是滚动帧多 ~210 个 drawRoundRect，
                // 远小于整页首帧的成本。
                val lastIndex = (weeks.size - 1).coerceAtLeast(0)
                val firstCol = (scroll.value / step).toInt().coerceIn(0, lastIndex)
                val lastCol = ((scroll.value + viewportPx) / step).toInt().coerceIn(firstCol, lastIndex)
                for (wi in firstCol..lastCol) {
                    val week = weeks[wi]
                    week.forEachIndexed { di, day ->
                        val topLeft = Offset(wi * (c + g), di * (c + g))
                        val level = levelOf(day.count, max)
                        val base = levels[level]
                        val color = if (dimLevels != null && isOutsideDate(day.date, cutoff)) dimLevels[level] else base
                        drawRoundRect(
                            color = color,
                            topLeft = topLeft,
                            size = Size(c, c),
                            cornerRadius = radius,
                        )
                        if (selectedDate != null && day.date == selectedDate) {
                            drawRoundRect(
                                color = selectedColor,
                                topLeft = topLeft,
                                size = Size(c, c),
                                cornerRadius = radius,
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(weeks.size, scroll.maxValue) {
        // 默认滚到最右（最近一周）；补白后 maxValue 已是整列边界
        if (scroll.maxValue > 0) scroll.scrollTo(scroll.maxValue)
    }
}

@Composable
private fun HalfWall(
    weeks: List<List<ContributionDay>>,
    max: Int,
    levels: List<Color>,
    selectedDate: String?,
    highlightDays: Int?,
    onDaySelected: (ContributionDay) -> Unit,
) {
    val labels = remember(weeks) { monthLabelsOf(weeks) }
    val selectedColor = Primer.TextPrimary
    // 同 [YearWall]：截止日期与压暗色阶都在组合期算一次，绘制期只剩比较。
    val cutoff = remember(weeks, highlightDays) {
        highlightDays?.let { cutoffDate(it, System.currentTimeMillis()) }
    }
    val dimLevels = remember(levels, cutoff) {
        cutoff?.let { levels.map { c -> c.copy(alpha = DIMMED_ALPHA) } }
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(16.dp)) {
            labels.forEachIndexed { idx, (label, startWeek) ->
                val endWeek = labels.getOrNull(idx + 1)?.second ?: weeks.size
                Text(
                    label,
                    modifier = Modifier.weight((endWeek - startWeek).coerceAtLeast(1).toFloat()),
                    fontSize = 9.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 4.dp
            val cell = (maxWidth - gap * (weeks.size - 1)) / weeks.size
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(cell * 7 + gap * 6)
                    .pointerInput(weeks, highlightDays, cell) {
                        detectTapGestures { offset ->
                            val step = cell.toPx() + gap.toPx()
                            val col = (offset.x / step).toInt()
                            val row = (offset.y / step).toInt()
                            weeks.getOrNull(col)?.getOrNull(row)?.let(onDaySelected)
                        }
                    },
            ) {
                val c = cell.toPx()
                val g = gap.toPx()
                val radius = CornerRadius(3.dp.toPx())
                weeks.forEachIndexed { wi, week ->
                    week.forEachIndexed { di, day ->
                        val topLeft = Offset(wi * (c + g), di * (c + g))
                        val level = levelOf(day.count, max)
                        val base = levels[level]
                        val color = if (dimLevels != null && isOutsideDate(day.date, cutoff)) dimLevels[level] else base
                        drawRoundRect(
                            color = color,
                            topLeft = topLeft,
                            size = Size(c, c),
                            cornerRadius = radius,
                        )
                        if (selectedDate != null && day.date == selectedDate) {
                            drawRoundRect(
                                color = selectedColor,
                                topLeft = topLeft,
                                size = Size(c, c),
                                cornerRadius = radius,
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WallFooter(calendar: ContributionCalendar?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cal = calendar
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintTag(
                stringResource(R.string.label_total_contributions, cal?.total ?: 0),
                TintRole.ACCENT,
            )
            if (cal != null && cal.activeDays > 0) {
                TintTag(
                    stringResource(R.string.label_active_days_value, cal.activeDays),
                    TintRole.SUCCESS,
                )
            }
            if (cal != null && cal.maxCount > 0) {
                TintTag(
                    stringResource(R.string.label_max_per_day_value, cal.maxCount),
                    TintRole.DONE,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.label_less), fontSize = 9.5.sp, color = Primer.TextTertiary)
        contributionLevels().forEach { c ->
            Spacer(Modifier.width(3.dp))
            Box(Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(2.dp)).background(c))
        }
        Spacer(Modifier.width(3.dp))
        Text(stringResource(R.string.label_more), fontSize = 9.5.sp, color = Primer.TextTertiary)
    }
}

/**
 * 贡献墙骨架：**与真实网格同尺寸**（7 行 × 13 列、10dp 格 / 2dp 间距 + 底部汇总条占位）。
 *
 * 微光由屏幕级的 `ProvideShimmer` 下发（[skeletonBlock] 在绘制期读 alpha）；
 * 单独使用本组件时没有下发者，占位块为实心灰（`LocalShimmerAlpha` 的默认值），也不会崩。
 */
@Composable
internal fun ContributionWallSkeleton() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        SkeletonGrid(cols = 13, cellHeight = CELL)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(0.55f).height(12.dp).skeletonBlock())
    }
}

/** 色阶分级（与既有热力图一致）。 */
private fun levelOf(count: Int, max: Int): Int = when {
    count <= 0 -> 0
    count * 4 < max -> 1
    count * 2 < max -> 2
    count * 4 < max * 3 -> 3
    else -> 4
}

/**
 * 区间外判定的截止日期（`yyyy-MM-dd`，**含**）：`highlightDays` 天前及更早算区间外。
 *
 * 这是工单 413（review #4 P0-5）的关键：原先 `isOutside` 在 Canvas 的 draw lambda 里
 * 对每格调一次 `SimpleDateFormat.parse` + `copy(alpha)`，筛选 7/30/365 天时每帧
 * 210（视口内列）～371（整面墙）次；默认 `highlightDays == null` 时首行即返回（0 次）。
 *
 * 现在日期算术在组合期做**一次**，得到一个 `yyyy-MM-dd` 字符串。之后判定退化成
 * 字典序比较：同是 `yyyy-MM-dd` 定宽格式，字典序与时间序等价，不需要再解析。
 * 与原式 `(now - t) / DAY_MS >= highlightDays` 逐日等价（`t` 是该日零点，
 * 等价于 `t <= now - highlightDays * DAY`）。
 */
internal fun cutoffDate(highlightDays: Int, nowMs: Long): String =
    DATE_FMT.format(java.util.Date(nowMs - highlightDays.toLong() * DAY_MS))

/** 该日期是否落在 [cutoff] 之前（含 [cutoff] 当天）。[cutoff] 为 null 表示没有区间筛选。 */
internal fun isOutsideDate(date: String, cutoff: String?): Boolean =
    cutoff != null && date <= cutoff

/**
 * 月份标签：取每月第一周出现的位置，返回 (标签, 起始列索引)。
 *
 * 标签用**当前界面语言**的短月份名（`DateFormatSymbols`，跟随 `Locale.getDefault()` ——
 * API 33+ 的 per-app locale 会让它变成应用语言），而不是写死「12月」：
 * 英文界面下应显示 `Dec`。墙上的列宽是按标签长度排的，短名比 `December` 更适合。
 */
private fun monthLabelsOf(weeks: List<List<ContributionDay>>): List<Pair<String, Int>> {
    val out = ArrayList<Pair<String, Int>>()
    val shortMonths = java.text.DateFormatSymbols(java.util.Locale.getDefault()).shortMonths
    var lastMonth = -1
    weeks.forEachIndexed { index, week ->
        val date = week.firstOrNull()?.date ?: return@forEachIndexed
        val month = date.substringAfter('-', "").take(2).toIntOrNull() ?: return@forEachIndexed
        if (month != lastMonth) {
            lastMonth = month
            out += (shortMonths.getOrNull(month - 1) ?: month.toString()) to index
        }
    }
    return out
}
