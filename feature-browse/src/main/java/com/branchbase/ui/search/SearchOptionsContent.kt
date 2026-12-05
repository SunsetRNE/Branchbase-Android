package com.branchbase.ui.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.ui.CardDrawer
import com.branchbase.ui.CardSegments
import com.branchbase.ui.FloatCardShape
import com.branchbase.ui.FloatingCardButton
import com.branchbase.ui.TintChip
import com.branchbase.ui.cardSurface
import com.branchbase.ui.icons.BranchbaseIcons
import com.branchbase.ui.theme.CardShadowLevel
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.TintRole

/**
 * 搜索选项抽屉的**只读渲染**（versionCode 459 / B6c）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是四维矩阵（目标 / 倾向 / 语言 / 更多）的抽屉本体、分段、行卡与输入行，以及
 * 搜索卡上那排选项徽标的折算（[optionBadges]）和两张纯表（`sortOptions` / `advancedFilters`）。
 * 留在壳里的是**记忆与取数**：四维矩阵的落盘读写、保留状态、关抽屉后按新矩阵重搜。
 *
 * ## 形变图标是插槽
 *
 * 高级筛选行左侧的加号 ⇄ 减号由壳注入（[SearchOptionsSheet] 的 `toggleIcon`）：
 * 形变台账住在壳的 `ui/theme/morph/`，那是另一单的范围，模块不依赖它。
 * 「这条筛选有没有填值」决定图标颜色，模块用 `LocalContentColor` 把它交给插槽里的图标。
 *
 * ## 文案
 *
 * 抽屉与徽标的文案全是搜索页独占键，走 `browseText` 读模块自己的资源；
 * 「完成 / 语言 / 不限语言」是 `:app` 的页面也在用的同一句，由壳映射。
 */
/**
 * 把四维矩阵折成徽标：**只列真正生效的维度**。
 *
 * - 目标永远有值（不存在「不指定类型」的搜索），所以它总在；
 * - 倾向只在仓库搜索里生效（GitHub 只给仓库接口排序），别的类型不显示——留着会骗人；
 * - 语言、高级筛选按有没有值出现，高级筛选合并成一枚「高级 N」而不是把十来个键都铺开。
 */
@Composable
fun optionBadges(
    type: SearchType,
    sortKey: String,
    language: String?,
    advanced: Map<String, String>,
): List<SearchBadge> = buildList {
    add(SearchBadge(browseText(type.labelKey), TintRole.ACCENT))
    if (type == SearchType.REPOS && sortKey.isNotBlank()) {
        add(SearchBadge(browseText(sortLabelKey(sortKey)), TintRole.DONE))
    }
    language?.takeIf { it.isNotBlank() }?.let { add(SearchBadge(it, TintRole.SUCCESS)) }
    val advancedCount = advanced.count { it.value.isNotBlank() }
    if (advancedCount > 0) {
        add(SearchBadge(browseText(BrowseOwnedKey.SEARCH_BADGE_ADVANCED, advancedCount), TintRole.WARNING))
    }
}

/** 抽屉里的四个分段：目标 / 倾向 / 语言 / 更多。声明顺序即分段顺序。 */
private enum class SearchOptionsTab { TARGET, SORT, LANGUAGE, MORE }

/**
 * 搜索选项抽屉：**四维矩阵集中在一处**。
 *
 * ## 为什么把三个下拉/按钮收进抽屉
 *
 * 改前是「类型下拉 + 排序下拉 + 过滤按钮」三件并排：排序只在仓库类型下出现，
 * 语言与高级筛选又藏在另一个手板里，用户要凑一套条件得先开 A 再开 B；
 * 而且每次改一项都整排按钮重新排版（排序那格忽隐忽现）。
 *
 * 现在顶部只留一枚「选项」入口卡，四维条件全在抽屉里按分段归类：
 * 改哪一维就切哪一段，改了不关抽屉（可以连着拨几项），关抽屉时一次性按新矩阵重搜。
 * 抽屉容器、分段控件与行卡都复用「仓库」Tab 的那一套（[CardDrawer] / [CardSegments]）。
 */
@Composable
fun SearchOptionsSheet(
    type: SearchType,
    onTypeChange: (SearchType) -> Unit,
    sortKey: String,
    onSortChange: (String) -> Unit,
    language: String?,
    onLanguageChange: (String?) -> Unit,
    advanced: Map<String, String>,
    onAdvancedChange: (String, String) -> Unit,
    onClearAdvanced: () -> Unit,
    onDismiss: () -> Unit,
    /** 高级筛选行左侧的展开 / 收起图标（形变由壳注入，模块不依赖壳的形变台账）。 */
    toggleIcon: @Composable (expanded: Boolean) -> Unit,
) {
    var tab by remember { mutableStateOf(SearchOptionsTab.TARGET) }
    var expandedFilter by remember { mutableStateOf<String?>(null) }

    CardDrawer(
        title = browseText(BrowseOwnedKey.TITLE_SEARCH_OPTIONS),
        onDismiss = onDismiss,
        trailing = { close ->
            FloatingCardButton(
                onClick = close,
                shape = FloatCardShape,
                level = CardShadowLevel.Subtle,
                modifier = Modifier.heightIn(min = 28.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
                Text(
                    browseText(BrowseTextKey.ACTION_DONE),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                )
            }
        },
    ) { _ ->
        // 打开时停在「目标」段：这是每次搜索都绕不开的一维，其余三维是按需的
        CardSegments(
            labels = listOf(
                browseText(BrowseOwnedKey.SEARCH_OPTIONS_TARGET),
                browseText(BrowseOwnedKey.SEARCH_OPTIONS_SORT),
                browseText(BrowseTextKey.LABEL_LANGUAGE),
                browseText(BrowseOwnedKey.SEARCH_OPTIONS_MORE),
            ),
            selectedIndex = tab.ordinal,
            onSelect = { index ->
                tab = SearchOptionsTab.entries[index]
                expandedFilter = null
            },
        )
        Spacer(Modifier.height(8.dp))
        // 兜底滚动：高级筛选展开后可能超过一屏，面板不能长到顶掉标题与分段控件
        Box(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            AnimatedContent(
                targetState = tab,
                // 分段之间是「同一张清单换了内容」，不是翻页：只做淡入 + 极短的纵向位移，
                // 与滑动的胶囊一起读成「换了一格」，而不是「列表被整块替换」
                transitionSpec = {
                    (fadeIn(tween(160)) + slideInVertically { it / 10 }) togetherWith fadeOut(tween(120))
                },
                label = "search-options-rows",
            ) { current ->
                Column(Modifier.fillMaxWidth()) {
                    when (current) {
                        SearchOptionsTab.TARGET -> SearchType.entries.forEach { option ->
                            OptionRow(
                                label = browseText(option.labelKey),
                                selected = option == type,
                                onClick = { onTypeChange(option) },
                                leading = {
                                    TintChip(
                                        typeIcon(option),
                                        role = if (option == type) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                                        size = 22.dp,
                                        corner = 7.dp,
                                        iconSize = 13.dp,
                                    )
                                },
                            )
                        }

                        SearchOptionsTab.SORT -> {
                            if (type != SearchType.REPOS) {
                                // 说清「为什么现在改了也不生效」，而不是把分段藏起来 —— 藏起来用户会以为排序丢了
                                Text(
                                    browseText(BrowseOwnedKey.SEARCH_SORT_REPOS_ONLY),
                                    fontSize = 12.sp,
                                    color = Primer.TextTertiary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                )
                            }
                            sortOptions.forEach { (key, labelKey) ->
                                OptionRow(
                                    label = browseText(labelKey),
                                    selected = key == sortKey,
                                    onClick = { onSortChange(key) },
                                    leading = {
                                        TintChip(
                                            BranchbaseIcons.AutoMirrored.Filled.Sort,
                                            role = if (key == sortKey) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                                            size = 22.dp,
                                            corner = 7.dp,
                                            iconSize = 13.dp,
                                        )
                                    },
                                )
                            }
                        }

                        SearchOptionsTab.LANGUAGE -> {
                            OptionRow(
                                label = browseText(BrowseTextKey.LABEL_ALL_LANGUAGES),
                                selected = language == null,
                                onClick = { onLanguageChange(null) },
                                leading = {
                                    TintChip(
                                        BranchbaseIcons.Filled.Clear,
                                        role = if (language == null) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                                        size = 22.dp,
                                        corner = 7.dp,
                                        iconSize = 13.dp,
                                    )
                                },
                            )
                            languages.forEach { (lang, langColor) ->
                                OptionRow(
                                    label = lang,
                                    selected = language == lang,
                                    onClick = { onLanguageChange(lang) },
                                    leading = { LanguageDot(langColor) },
                                )
                            }
                        }

                        SearchOptionsTab.MORE -> {
                            if (advanced.any { it.value.isNotBlank() }) {
                                OptionRow(
                                    label = browseText(BrowseOwnedKey.ACTION_CLEAR_ADVANCED),
                                    selected = false,
                                    onClick = onClearAdvanced,
                                    leading = {
                                        TintChip(
                                            BranchbaseIcons.Filled.Clear,
                                            role = TintRole.NEUTRAL_SUBTLE,
                                            size = 22.dp,
                                            corner = 7.dp,
                                            iconSize = 13.dp,
                                        )
                                    },
                                )
                            }
                            advancedFilters.forEach { (name, syntax) ->
                                AdvancedOptionRow(
                                    label = browseText(advancedFilterLabelKey(name)),
                                    syntax = syntax,
                                    value = advanced[name]?.takeIf { it.isNotBlank() },
                                    expanded = expandedFilter == name,
                                    onToggle = { expandedFilter = if (expandedFilter == name) null else name },
                                    onApply = { value ->
                                        onAdvancedChange(name, value)
                                        expandedFilter = null
                                    },
                                    toggleIcon = toggleIcon,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 抽屉里的一行：浮层卡 + 图标牌 + 名称 + 选中勾。 */
@Composable
private fun OptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    secondary: String? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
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
                Text(secondary, fontSize = 11.sp, color = Primer.TextTertiary, maxLines = 1)
            }
        }
        if (selected) {
            Icon(BranchbaseIcons.Filled.Check, contentDescription = null, tint = Primer.Blue500, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * 语言色点：**与 [TintChip] 同构** —— 同色 12% 的 22dp 圆角底 + 中间一颗实心点。
 *
 * 语言色是数据（每种语言一个色值），不属于 [TintRole]，所以不能走 TintChip；
 * 但底色 / 圆角 / 尺寸都照它的规则来，抽屉里看起来仍是同一种「图标牌」。
 */
@Composable
private fun LanguageDot(color: Color) {
    Box(
        Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(color.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
    }
}

/**
 * 高级筛选一行：卡片本体点一下展开/收起输入框（左侧图标由壳注入，见 [toggleIcon]），
 * 展开后在卡下方补一条输入行 —— 与旧过滤手板同一套交互，只是外面换成了抽屉里的行卡。
 */
@Composable
private fun AdvancedOptionRow(
    label: String,
    syntax: String,
    value: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onApply: (String) -> Unit,
    toggleIcon: @Composable (expanded: Boolean) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
                .clickable(onClick = onToggle)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(Primer.Gray150),
                contentAlignment = Alignment.Center,
            ) {
                // 图标本体由壳注入（模块不依赖壳的形变台账）；颜色跟着「这条筛选有没有填值」走，
                // 经 LocalContentColor 交给插槽里的图标。
                CompositionLocalProvider(
                    LocalContentColor provides if (value != null) Primer.Blue500 else Primer.IconSecondary,
                ) {
                    toggleIcon(expanded)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (value != null) {
                    browseText(BrowseOwnedKey.LABEL_NAME_VALUE, label, value)
                } else {
                    browseText(BrowseOwnedKey.LABEL_NAME_SYNTAX, label, syntax)
                },
                fontSize = 13.sp,
                color = if (value != null) Primer.Blue500 else Primer.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                Icon(BranchbaseIcons.Filled.Check, contentDescription = null, tint = Primer.Blue500, modifier = Modifier.size(16.dp))
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(160)),
            exit = shrinkVertically(tween(120)),
        ) {
            var input by remember(label, expanded) { mutableStateOf(value ?: "") }
            Row(
                Modifier.fillMaxWidth().padding(start = 28.dp, top = 6.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Primer.Gray150)
                        .border(1.dp, Primer.Border.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.sp, color = Primer.TextPrimary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    browseText(BrowseOwnedKey.ACTION_APPLY),
                    fontSize = 13.sp,
                    color = Primer.Blue500,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onApply(input) },
                )
            }
        }
    }
}

private val sortOptions = listOf(
    "" to BrowseOwnedKey.SEARCH_SORT_BEST,
    "stars" to BrowseOwnedKey.SEARCH_SORT_STARS,
    "forks" to BrowseOwnedKey.SEARCH_SORT_FORKS,
    "updated" to BrowseOwnedKey.SEARCH_SORT_UPDATED,
)

/** 排序 key → 显示名的**键**；未知 key 退回「最佳匹配」（不把内部 key 显示给用户）。 */
private fun sortLabelKey(key: String): BrowseOwnedKey =
    sortOptions.firstOrNull { it.first == key }?.second ?: BrowseOwnedKey.SEARCH_SORT_BEST

private val languages = listOf(
    "JavaScript" to Color(0xFFF1E05A),
    "Python" to Color(0xFF3572A5),
    "TypeScript" to Color(0xFF3178C6),
    "Java" to Color(0xFFB07219),
    "Kotlin" to Color(0xFFA97BFF),
    "Go" to Color(0xFF00ADD8),
    "Rust" to Color(0xFFDEA584),
    "C++" to Color(0xFFF34B7D),
    "PHP" to Color(0xFF4F5D95),
)

/**
 * 高级筛选：**稳定 key → GitHub 查询语法**。
 *
 * key 是 ASCII 常量而不是显示名 —— `advancedValues` / `expandedFilter` 都按 key 存，
 * 显示名改成资源后，切语言不会改变「已经填好的筛选值」，查询串也不会跟着变。
 */
val advancedFilters = listOf(
    "owner" to "user:/org:",
    "size" to "size:",
    "followers" to "followers:",
    "forks" to "forks:",
    "stars" to "stars:",
    "created" to "created:",
    "pushed" to "pushed:",
    "topic" to "topic:",
    "license" to "license:",
    "archived" to "archived:",
    "visibility" to "is:public/private",
)

private fun advancedFilterLabelKey(key: String): BrowseOwnedKey = when (key) {
    "owner" -> BrowseOwnedKey.ADVANCED_FILTER_OWNER
    "size" -> BrowseOwnedKey.ADVANCED_FILTER_SIZE
    "followers" -> BrowseOwnedKey.ADVANCED_FILTER_FOLLOWERS
    "forks" -> BrowseOwnedKey.ADVANCED_FILTER_FORKS
    "stars" -> BrowseOwnedKey.ADVANCED_FILTER_STARS
    "created" -> BrowseOwnedKey.ADVANCED_FILTER_CREATED
    "pushed" -> BrowseOwnedKey.ADVANCED_FILTER_PUSHED
    "topic" -> BrowseOwnedKey.ADVANCED_FILTER_TOPIC
    "license" -> BrowseOwnedKey.ADVANCED_FILTER_LICENSE
    "archived" -> BrowseOwnedKey.ADVANCED_FILTER_ARCHIVED
    else -> BrowseOwnedKey.ADVANCED_FILTER_VISIBILITY
}
