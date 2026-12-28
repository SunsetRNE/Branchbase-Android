package com.branchbase.ui.repository

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.branchbase.R
import com.branchbase.cache.ListCache
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.RustBridge
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.ui.theme.Avatar
import com.branchbase.ui.theme.themedTextStyle
import com.branchbase.uikit.CardSegments
import com.branchbase.uikit.DrawerOptionRow
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.bubbleEnter
import com.branchbase.uikit.theme.bubbleExit
import com.branchbase.uikit.theme.cardShadow
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject

/**
 * issue 页右上角的**筛选入口 + 浮窗**（2026-12-23 用户裁决：对齐 GitHub 网页端的筛选）。
 *
 * ## 形状从哪来
 *
 * - 入口：与返回小卡同形的浮层卡（32dp / 9dp / 18dp 图标），图标走消息页筛选开关那一套 ——
 *   关着是 `Tune`、开着换 `Close`、有筛选生效时主色 + 右上角一枚圆点（717 起不写数字：
 *   列表页上的数字会被读成「筛出来几条」，筛空了却写着 1，像数据错了）。
 * - 浮窗：文件树档位弹窗那套 `Popup`（贴入口下方、右对齐、缩放原点取右上角），
 *   内容是一张 16dp 圆角的浮层卡（侧轨弹窗浮层卡同一套卡面参数）。
 *
 * ## 四个维度
 *
 * 状态（全部 / 开启 / 活跃 / 已关闭，带计数）/ 作者 / 标签 / 排序（依据 + 顺序）。
 * 每一维选中即生效（与网页端一致），列表在浮窗后面按新口径重取；逐条说明见 [IssueFilter]。
 *
 * ## 面板自己的取数
 *
 * 三份小数据各自走列表缓存（TTL 5 分钟）：计数（搜索的 `total_count`）、仓库标签、贡献者。
 * 面板每次打开都读一遍，命中就不联网；取不到的那一项如实缺席（那一段不显示数字 / 列表为空）。
 */
@Composable
fun IssueFilterButton(
    sessionJson: String,
    owner: String,
    repo: String,
    filter: IssueFilter,
    onFilterChange: (IssueFilter) -> Unit,
    /** 已加载列表里出现过的作者（面板再并上贡献者）。 */
    knownAuthors: List<IssueAuthor>,
) {
    // 不落盘：进程重建后浮窗不该自己弹出来
    var open by remember { mutableStateOf(false) }
    // 显隐走 MutableTransitionState（与文件树档位弹窗同一套）：收起动画播完才卸载，
    // 卸载后不留一个透明窗口吃点击。
    val popupState = remember { MutableTransitionState(false) }
    val density = LocalDensity.current
    Box {
        FloatingCardButton(
            onClick = { open = true; popupState.targetState = true },
            modifier = Modifier.size(FloatCardRowHeight),
            shape = FloatCardShape,
            level = CardShadowLevel.Subtle,
            contentPadding = PaddingValues(0.dp),
        ) {
            Icon(
                if (open) BranchbaseIcons.Filled.Close else BranchbaseIcons.Filled.Tune,
                contentDescription = stringResource(R.string.label_filter),
                tint = if (open || filter.activeCount > 0) Primer.Blue500 else Primer.IconPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
        if (!open && filter.activeCount > 0) {
            // 有筛选生效：一枚圆点，**中心**压在卡的右上角（往外挪它自己的半径）。
            // **不写数字**（717）：列表页上的数字会被读成「筛出来几条」—— 筛空了却写着 1，
            // 看起来像数据错了；而「筛出来几条」多数筛选下根本拿不到（REST 列表接口不给总数）。
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = FilterActiveDotSize / 2, y = -FilterActiveDotSize / 2)
                    .size(FilterActiveDotSize)
                    .background(Primer.Blue500, CircleShape),
            )
        }
        if (popupState.currentState || popupState.targetState) {
            Popup(
                alignment = Alignment.TopEnd,
                // 横向 +8dp：弹窗外圈留给阴影的那一圈垫在卡与窗口之间，抵消掉之后卡面右缘正好与入口右缘对齐
                offset = IntOffset(with(density) { FilterShadowRoom.roundToPx() }, with(density) { FilterAnchorHeight.roundToPx() }),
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
                        IssueFilterPanel(
                            sessionJson = sessionJson,
                            owner = owner,
                            repo = repo,
                            filter = filter,
                            onFilterChange = onFilterChange,
                            knownAuthors = knownAuthors,
                        )
                    }
                }
            }
        }
    }
}

/** 筛选条件落盘用的 Saver：跨进程重建后筛选还在（与 `pageState` 同一套 `rememberSaveable`）。 */
internal val IssueFilterSaver: Saver<IssueFilter, String> = Saver(
    save = { it.encode() },
    restore = { IssueFilter.decode(it) },
)

// ───────────────────────────── 浮窗 ─────────────────────────────

private enum class FilterView { ROOT, AUTHOR, LABELS, SORT }

/** 浮窗宽度：四段状态（含计数）在 300dp 里放得下，再宽就与「贴右上角」打架。 */
private val FilterPanelWidth = 300.dp

/** 浮层卡圆角（与侧轨弹窗浮层卡同档）。 */
private val FilterPanelShape = RoundedCornerShape(16.dp)

/** 弹窗外圈留给阴影的边距（弹窗窗口比内容大一圈，阴影不被裁）。 */
private val FilterShadowRoom = 8.dp

/** 入口卡（32dp）+ 与浮窗之间 4dp 的缝：浮窗顶边落在入口的下沿。 */
private val FilterAnchorHeight = 36.dp

/** 「有筛选生效」的圆点：中心压在入口卡的右上角。 */
private val FilterActiveDotSize = 8.dp

@Composable
private fun IssueFilterPanel(
    sessionJson: String,
    owner: String,
    repo: String,
    filter: IssueFilter,
    onFilterChange: (IssueFilter) -> Unit,
    knownAuthors: List<IssueAuthor>,
) {
    val (host, token, _) = sessionInfo(sessionJson)
    val context = LocalContext.current
    var counts by remember(owner, repo) { mutableStateOf(IssueCounts.EMPTY) }
    var labels by remember(owner, repo) { mutableStateOf<List<RepoLabel>>(emptyList()) }
    var contributors by remember(owner, repo) { mutableStateOf<List<Contributor>>(emptyList()) }
    var view by remember { mutableStateOf(FilterView.ROOT) }
    var query by remember { mutableStateOf("") }
    val listMax = (LocalConfiguration.current.screenHeightDp * 0.5f).dp

    LaunchedEffect(owner, repo) {
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        coroutineScope {
            val countsJob = async { loadIssueCounts(manager, host, token, owner, repo) }
            val labelsJob = async { loadRepoLabels(manager, host, token, owner, repo) }
            val contributorsJob = async { loadContributors(manager, host, token, owner, repo) }
            counts = countsJob.await()
            labels = labelsJob.await()
            contributors = contributorsJob.await()
        }
    }

    // 候选作者 = 列表里出现过的 + 贡献者（去重）；已选中却不在两者里的（换过筛选口径）也摆在最前，
    // 否则选中态在面板里看不见。
    val authors = remember(knownAuthors, contributors, filter.author) {
        buildList {
            val seen = mutableSetOf<String>()
            fun put(login: String, avatar: String?) {
                if (login.isNotBlank() && seen.add(login.lowercase())) add(IssueAuthor(login, avatar))
            }
            val selected = filter.author
            if (selected != null &&
                knownAuthors.none { it.login.equals(selected, ignoreCase = true) } &&
                contributors.none { it.login.equals(selected, ignoreCase = true) }
            ) {
                put(selected, null)
            }
            knownAuthors.forEach { put(it.login, it.avatarUrl) }
            contributors.forEach { put(it.login, it.avatarUrl) }
        }
    }
    val needle = query.trim().lowercase()
    val shownAuthors = if (needle.isEmpty()) authors else authors.filter { it.login.lowercase().contains(needle) }
    val shownLabels = if (needle.isEmpty()) {
        labels
    } else {
        labels.filter { it.name.lowercase().contains(needle) || it.description.lowercase().contains(needle) }
    }

    Column(
        Modifier
            .padding(FilterShadowRoom)
            .width(FilterPanelWidth)
            // 子视图里有输入框：键盘弹起时浮窗整体上移，不被键盘盖住
            .imePadding(),
    ) {
        Column(
            Modifier
                .cardShadow(CardShadowLevel.Float, FilterPanelShape)
                .background(Primer.BackgroundPrimary, FilterPanelShape)
                .border(1.dp, Primer.Border, FilterPanelShape)
                .padding(8.dp),
        ) {
            when (view) {
                FilterView.ROOT -> FilterRootView(
                    filter = filter,
                    counts = counts,
                    onFilterChange = onFilterChange,
                    onOpen = { view = it; query = "" },
                )
                FilterView.AUTHOR -> FilterAuthorView(
                    filter = filter,
                    authors = shownAuthors,
                    query = query,
                    onQueryChange = { query = it },
                    listMax = listMax,
                    onFilterChange = onFilterChange,
                    onBack = { view = FilterView.ROOT; query = "" },
                )
                FilterView.LABELS -> FilterLabelView(
                    filter = filter,
                    labels = shownLabels,
                    query = query,
                    onQueryChange = { query = it },
                    listMax = listMax,
                    onFilterChange = onFilterChange,
                    onBack = { view = FilterView.ROOT; query = "" },
                )
                FilterView.SORT -> FilterSortView(
                    filter = filter,
                    onFilterChange = onFilterChange,
                    onBack = { view = FilterView.ROOT },
                )
            }
        }
    }
}

@Composable
private fun FilterRootView(
    filter: IssueFilter,
    counts: IssueCounts,
    onFilterChange: (IssueFilter) -> Unit,
    onOpen: (FilterView) -> Unit,
) {
    val stateLabels = IssueStateFilter.entries.map { state ->
        val label = stringResource(stateLabelRes(state))
        counts.of(state)?.let { "$label ${compactCount(it)}" } ?: label
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CardSegments(
            labels = stateLabels,
            selectedIndex = filter.state.ordinal,
            onSelect = { onFilterChange(filter.copy(state = IssueStateFilter.entries[it])) },
        )
        FilterEntryRow(
            icon = BranchbaseIcons.Filled.Person,
            label = stringResource(R.string.label_author),
            value = filter.author ?: stringResource(R.string.filter_all),
            onClick = { onOpen(FilterView.AUTHOR) },
        )
        FilterEntryRow(
            icon = BranchbaseIcons.Filled.Tag,
            label = stringResource(R.string.label_tag),
            value = when {
                filter.noLabels -> stringResource(R.string.issue_filter_no_labels)
                filter.labels.isNotEmpty() -> filter.labels.joinToString(", ")
                else -> stringResource(R.string.filter_all)
            },
            onClick = { onOpen(FilterView.LABELS) },
        )
        FilterEntryRow(
            icon = BranchbaseIcons.AutoMirrored.Filled.Sort,
            label = stringResource(R.string.issue_filter_sort),
            value = stringResource(
                R.string.issue_filter_sort_value,
                stringResource(sortLabelRes(filter.sort)),
                stringResource(orderLabelRes(filter.order)),
            ),
            onClick = { onOpen(FilterView.SORT) },
        )
        if (filter.activeCount > 0) {
            DrawerOptionRow(
                label = stringResource(R.string.action_clear_filters),
                secondary = null,
                count = null,
                selected = false,
                onClick = { onFilterChange(IssueFilter()) },
                leading = { FilterIconChip(BranchbaseIcons.Filled.Clear, selected = false) },
            )
        }
    }
}

@Composable
private fun FilterAuthorView(
    filter: IssueFilter,
    authors: List<IssueAuthor>,
    query: String,
    onQueryChange: (String) -> Unit,
    listMax: androidx.compose.ui.unit.Dp,
    onFilterChange: (IssueFilter) -> Unit,
    onBack: () -> Unit,
) {
    LazyColumn(Modifier.heightIn(max = listMax)) {
        item(key = "back") { FilterBackRow(stringResource(R.string.label_author), onBack) }
        item(key = "search") {
            FilterSearchField(query, onQueryChange, stringResource(R.string.issue_filter_search_authors))
        }
        item(key = "all") {
            DrawerOptionRow(
                label = stringResource(R.string.issue_filter_all_authors),
                secondary = null,
                count = null,
                selected = filter.author == null,
                onClick = { onFilterChange(filter.copy(author = null)); onBack() },
                leading = { FilterIconChip(BranchbaseIcons.Filled.Clear, selected = filter.author == null) },
            )
        }
        items(authors, key = { it.login }) { author ->
            val selected = filter.author == author.login
            DrawerOptionRow(
                label = author.login,
                secondary = null,
                count = null,
                selected = selected,
                // 再点一次已选中的 = 取消
                onClick = { onFilterChange(filter.copy(author = if (selected) null else author.login)); onBack() },
                leading = { Avatar(author.avatarUrl, author.login, 22.dp) },
            )
        }
    }
}

@Composable
private fun FilterLabelView(
    filter: IssueFilter,
    labels: List<RepoLabel>,
    query: String,
    onQueryChange: (String) -> Unit,
    listMax: androidx.compose.ui.unit.Dp,
    onFilterChange: (IssueFilter) -> Unit,
    onBack: () -> Unit,
) {
    LazyColumn(Modifier.heightIn(max = listMax)) {
        item(key = "back") { FilterBackRow(stringResource(R.string.label_tag), onBack) }
        item(key = "search") {
            FilterSearchField(query, onQueryChange, stringResource(R.string.issue_filter_search_labels))
        }
        item(key = "no-labels") {
            DrawerOptionRow(
                label = stringResource(R.string.issue_filter_no_labels),
                secondary = null,
                count = null,
                selected = filter.noLabels,
                // 「无标签」与具体标签互斥：选它就清掉已选标签，反之亦然
                onClick = { onFilterChange(filter.copy(noLabels = !filter.noLabels, labels = emptySet())) },
                leading = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterCheck(filter.noLabels)
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(10.dp).clip(CircleShape).border(1.5.dp, Primer.Border, CircleShape))
                    }
                },
            )
        }
        items(labels, key = { it.name }) { label ->
            val checked = label.name in filter.labels
            DrawerOptionRow(
                label = label.name,
                secondary = label.description.takeIf { it.isNotBlank() },
                count = null,
                selected = checked,
                onClick = {
                    onFilterChange(
                        filter.copy(
                            noLabels = false,
                            labels = if (checked) filter.labels - label.name else filter.labels + label.name,
                        ),
                    )
                },
                leading = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterCheck(checked)
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(10.dp).clip(CircleShape).background(label.chip.color))
                    }
                },
            )
        }
    }
}

@Composable
private fun FilterSortView(
    filter: IssueFilter,
    onFilterChange: (IssueFilter) -> Unit,
    onBack: () -> Unit,
) {
    Column {
        FilterBackRow(stringResource(R.string.issue_filter_sort), onBack)
        IssueSort.entries.forEach { option ->
            val selected = filter.sort == option
            DrawerOptionRow(
                label = stringResource(sortLabelRes(option)),
                secondary = null,
                count = null,
                selected = selected,
                onClick = { onFilterChange(filter.copy(sort = option)) },
                leading = { FilterIconChip(BranchbaseIcons.AutoMirrored.Filled.Sort, selected) },
            )
        }
        Spacer(Modifier.height(2.dp))
        IssueOrder.entries.forEach { option ->
            val selected = filter.order == option
            DrawerOptionRow(
                label = stringResource(orderLabelRes(option)),
                secondary = null,
                count = null,
                selected = selected,
                onClick = { onFilterChange(filter.copy(order = option)) },
                leading = {
                    FilterIconChip(
                        if (option == IssueOrder.ASC) BranchbaseIcons.Filled.ArrowUpward else BranchbaseIcons.Filled.ArrowDownward,
                        selected,
                    )
                },
            )
        }
    }
}

// ───────────────────────────── 面板里的小件 ─────────────────────────────

/** 根视图里的一行入口：图标牌 + 维度名 + 当前值 + 箭头（值在右端对齐，太长省略）。 */
@Composable
private fun FilterEntryRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(icon, TintRole.NEUTRAL_SUBTLE, size = 22.dp, corner = 7.dp, iconSize = 13.dp)
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Primer.TextPrimary)
        Spacer(Modifier.width(8.dp))
        Text(
            value,
            fontSize = 12.sp,
            color = Primer.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Primer.TextTertiary,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** 子视图的返回行：与入口行同形，左边的牌换成一枚朝左的尖角。 */
@Composable
private fun FilterBackRow(title: String, onBack: () -> Unit) {
    DrawerOptionRow(
        label = title,
        secondary = null,
        count = null,
        selected = false,
        onClick = onBack,
        leading = {
            // 顶栏那枚返回箭头只许出现在统一顶栏组件里（`PageHeaderUnificationTest` 按字面量钉着），
            // 浮窗里的「回上一层」用右尖角转 180° 当左尖角 —— 图标是 AutoMirrored 的，RTL 里自动镜像，
            // 转出来的方向仍与返回一致。
            TintChip(
                BranchbaseIcons.AutoMirrored.Filled.KeyboardArrowRight,
                TintRole.NEUTRAL_SUBTLE,
                modifier = Modifier.rotate(180f),
                size = 22.dp,
                corner = 7.dp,
                iconSize = 13.dp,
            )
        },
    )
}

/**
 * 选项行左边的图标牌：选中主色、未选中性（与搜索页抽屉同一套口径）。
 *
 * `internal`（720）：发布页数量卡浮窗的四行选项也用这一枚，不再另抄一份。
 */
@Composable
internal fun FilterIconChip(icon: ImageVector, selected: Boolean) {
    TintChip(
        icon,
        if (selected) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
        size = 22.dp,
        corner = 7.dp,
        iconSize = 13.dp,
    )
}

/** 多选框（18dp 方框；选中铺主色 + 白勾）。 */
@Composable
private fun FilterCheck(checked: Boolean) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .size(18.dp)
            .clip(shape)
            .then(if (checked) Modifier.background(Primer.Blue500) else Modifier.border(1.5.dp, Primer.Border, shape)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(BranchbaseIcons.Filled.Check, contentDescription = null, tint = Primer.Gray000, modifier = Modifier.size(13.dp))
        }
    }
}

/** 子视图顶上的检索框（只筛面板里的候选，不发请求）。 */
@Composable
private fun FilterSearchField(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    val focusManager = LocalFocusManager.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .height(36.dp)
            .background(Primer.Gray100, RoundedCornerShape(9.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(BranchbaseIcons.Filled.Search, contentDescription = null, tint = Primer.TextTertiary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, fontSize = 13.sp, color = Primer.TextTertiary, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = themedTextStyle(fontSize = 13.sp, color = Primer.TextPrimary),
                cursorBrush = SolidColor(Primer.Blue500),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ───────────────────────────── 文案与数字 ─────────────────────────────

private fun stateLabelRes(state: IssueStateFilter): Int = when (state) {
    IssueStateFilter.ALL -> R.string.filter_all
    IssueStateFilter.OPEN -> R.string.issue_filter_state_open
    IssueStateFilter.ACTIVE -> R.string.issue_filter_state_active
    IssueStateFilter.CLOSED -> R.string.issue_filter_state_closed
}

private fun sortLabelRes(sort: IssueSort): Int = when (sort) {
    IssueSort.CREATED -> R.string.issue_filter_sort_created
    IssueSort.UPDATED -> R.string.issue_filter_sort_updated
    IssueSort.COMMENTS -> R.string.issue_filter_sort_comments
}

private fun orderLabelRes(order: IssueOrder): Int = when (order) {
    IssueOrder.DESC -> R.string.issue_filter_order_newest
    IssueOrder.ASC -> R.string.issue_filter_order_oldest
}

/** 四段状态各只有几十 dp：上千条时压成 `1.2k` / `12k`，不让数字把分段撑破。 */
private fun compactCount(n: Int): String = when {
    n < 1_000 -> "$n"
    n < 10_000 -> String.format(Locale.US, "%.1fk", n / 1_000.0)
    else -> "${n / 1_000}k"
}

// ───────────────────────────── 面板自己的取数 ─────────────────────────────

/**
 * 读缓存；TTL 内直接用，否则回源并写回。回源失败时：有旧缓存就用旧的，没有就返回 null。
 */
private suspend fun cachedFetch(manager: SearchCacheManager, key: String, fetch: suspend () -> String?): String? {
    val cached = ListCache.readCached(manager, key)
    if (cached?.fresh == true) return cached.data
    val fresh = fetch()
    if (fresh != null) ListCache.write(manager, key, fresh)
    return fresh ?: cached?.data
}

private suspend fun fetchJson(host: String, token: String, path: String): String? =
    runCatching { RustBridge.getJson(host, token, path) }.getOrNull()?.takeIf { !it.startsWith("ERROR:") }

/** 三个状态的总数：三条搜索并发；任一条失败那一位就是 null（那一段不显示数字）。 */
private suspend fun fetchIssueCounts(host: String, token: String, owner: String, repo: String): String? = coroutineScope {
    val open = async { fetchJson(host, token, issueCountPath(owner, repo, IssueStateFilter.OPEN)) }
    val active = async { fetchJson(host, token, issueCountPath(owner, repo, IssueStateFilter.ACTIVE)) }
    val closed = async { fetchJson(host, token, issueCountPath(owner, repo, IssueStateFilter.CLOSED)) }
    val o = open.await()?.let { parseIssueCount(it) }
    val a = active.await()?.let { parseIssueCount(it) }
    val c = closed.await()?.let { parseIssueCount(it) }
    if (o == null && a == null && c == null) return@coroutineScope null
    JSONObject().apply {
        o?.let { put("open", it) }
        a?.let { put("active", it) }
        c?.let { put("closed", it) }
    }.toString()
}

private suspend fun loadIssueCounts(
    manager: SearchCacheManager,
    host: String,
    token: String,
    owner: String,
    repo: String,
): IssueCounts {
    val json = cachedFetch(manager, ListCache.key(owner, repo, ListCache.PAGE_ISSUE_COUNTS)) {
        fetchIssueCounts(host, token, owner, repo)
    }
    return json?.let { parseIssueCounts(it) } ?: IssueCounts.EMPTY
}

private suspend fun loadRepoLabels(
    manager: SearchCacheManager,
    host: String,
    token: String,
    owner: String,
    repo: String,
): List<RepoLabel> {
    val json = cachedFetch(manager, ListCache.key(owner, repo, ListCache.PAGE_ISSUE_LABELS)) {
        fetchJson(host, token, "/repos/$owner/$repo/labels?per_page=100")
    }
    return json?.let { parseRepoLabels(it) } ?: emptyList()
}

private suspend fun loadContributors(
    manager: SearchCacheManager,
    host: String,
    token: String,
    owner: String,
    repo: String,
): List<Contributor> {
    val json = cachedFetch(manager, ListCache.key(owner, repo, ListCache.PAGE_ISSUE_AUTHORS)) {
        fetchJson(host, token, "/repos/$owner/$repo/contributors?per_page=100")
    }
    return json?.let { parseContributors(it) } ?: emptyList()
}
