package com.branchbase.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseText
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.core.optNonNullString
import com.branchbase.ui.CardElevation
import com.branchbase.ui.FloatCardRowHeight
import com.branchbase.ui.FloatCardShape
import com.branchbase.ui.FloatingCardButton
import com.branchbase.ui.TintChip
import com.branchbase.ui.cardSurface
import com.branchbase.ui.icons.BranchbaseIcons
import com.branchbase.ui.repository.RepoRelation
import com.branchbase.ui.repository.repoRelationOf
import com.branchbase.ui.theme.CodeSyntax
import com.branchbase.ui.theme.ElementMotion
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.ProvideShimmer
import com.branchbase.ui.theme.TintRole
import com.branchbase.ui.theme.color
import com.branchbase.ui.theme.iconTap
import com.branchbase.ui.theme.rememberPressFeedback
import com.branchbase.ui.theme.skeletonBlock
import com.branchbase.ui.theme.textColor
import org.json.JSONObject

/**
 * 搜索页的**行 / 卡级只读渲染**（versionCode 459 / B6c）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给一条数据就能画出来」的那一半：顶部搜索卡与选项入口、选项徽标条、结果计数条、
 * 加载骨架、仓库 / 用户 / 议题行卡、代码结果卡（含语法高亮与匹配词黄底）、PR / 提交 / 主题卡、
 * 底部三态分页页脚，以及它们用到的声明与纯函数（`searchTypeRole` / `fileIcon` / `typeIcon` /
 * `buildCodeText` / `findStringEnd` / `codeKeywords` / `formatCount` / `langColor`）、
 * 六个结果模型与五个 `parse*`（把接口返回的 JSON 翻成模型，只依赖 `org.json`）。
 *
 * 留在壳里的是**取数**（规格 §1.4：这一页是「只读写混装」，只能函数级拆）：会话解析、
 * 缓存直出与回源、请求序号、分页请求、选项落盘、保留状态、结果点击派发与日志。
 * 壳经「数据 + 回调」把行卡接回去。
 *
 * ## 文案
 *
 * 全部走 `browseText`：搜索页独占的键（搜索框占位、选项入口、徽标、计数条、匹配数、
 * 结果单位、页脚三态等）读模块自己的资源；`:app` 的页面还在用同一句的（返回 / 清除 / 搜索 /
 * 完成 / 语言 / 分页失败与重试）由壳映射。
 *
 * ## 为什么 `meta` 拆成两半
 *
 * 仓库结果的说明是「语言 · N 星」（要跟着语言走资源），议题的 `state` 是后端的判别值
 * （`open` / `closed`，没有对应文案）—— 前者存 [BrowseText]，后者存原文 [SearchItem.rawMeta]，
 * 渲染时原样透出，不吞掉也不猜。
 */
/**
 * 顶部一行：返回箭头 + 搜索卡 + 选项入口卡。
 *
 * 与「仓库」Tab 的头部（搜索卡 + 筛选入口）同构：两枚 32dp 的浮层小卡并排，
 * 左缘各有一枚 `TintChip`——裸图标夹在卡里会显得这张卡少了点什么。
 *
 * 三枚语义图标的落点：搜索（[TintRole.ACCENT] 蓝）、选项入口（[TintRole.DONE] 紫）、
 * 清除（[TintRole.NEUTRAL] 中性灰）。它们把「查找 / 收窄 / 退回去」三件事分开，
 * 不靠位置让用户猜。
 */
@Composable
fun SearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onBack: () -> Unit,
    badges: List<SearchBadge>,
    optionsActive: Boolean,
    onOpenOptions: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.ArrowBack,
            contentDescription = browseText(BrowseTextKey.ACTION_BACK),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(24.dp).iconTap { onBack() },
        )
        SearchCard(
            query = query,
            onQueryChange = onQueryChange,
            onSearch = onSearch,
            badges = badges,
            modifier = Modifier.weight(1f),
        )
        OptionsEntry(active = optionsActive, onClick = onOpenOptions)
    }
}

/**
 * 搜索卡：**浮层卡 + 语义搜索图标牌 + 真输入框 + 选项徽标**。
 *
 * 徽标跟在用户输入的原文**后面**：只显示这套矩阵里真正设了值的维度，没设的不占位置
 * （「仓库」目标永远有值，所以搜过一次之后至少有一枚；排序 / 语言 / 高级筛选按需出现）。
 * 颜色按维度分（目标蓝 / 倾向紫 / 语言绿 / 高级橙），底色都取该色的 12% —— 与 [TintChip]
 * 同一条规则：底色永远跟着语义色走，不另配一套不透明的浅色。
 *
 * 徽标**与输入内容同一行**、钉在右侧图标（清除 / 搜索）前：卡高恒为 32dp，搜过一次也不会把
 * 头部撑高一层。徽标条最多占卡宽的一半、超出就横滑；某一维被清掉时它用
 * spring（ζ=0.72 / stiffness=420）收缩，剩下的徽标跟着往右滑到图标旁边 ——
 * 不在「最后一名徽标 ↔ 放大镜」之间留一条空带。关键词本身单行内滚动，同样不换行、不撑高。
 */
@Composable
private fun SearchCard(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    badges: List<SearchBadge>,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    // 卡高恒为 32dp：关键词单行内滚动，徽标条最多占卡宽一半（超出自己横滑）。
    BoxWithConstraints(
        modifier
            .cardSurface(shape = FloatCardShape, level = CardElevation)
            .padding(horizontal = 9.dp),
    ) {
        val badgeMaxWidth = maxWidth * 0.5f
        Row(Modifier.height(FloatCardRowHeight), verticalAlignment = Alignment.CenterVertically) {
            TintChip(BranchbaseIcons.Filled.Search, role = TintRole.ACCENT, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
            Spacer(Modifier.width(7.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp, color = Primer.TextPrimary),
                cursorBrush = SolidColor(Primer.Blue500),
                // 与「仓库」Tab 一致：本地没有「提交」概念，回车只收键盘
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    onSearch()
                }),
                // 输入框吃满剩余宽度：它本身就是「点一下进输入态」的落点，
                // 徽标因此被顶到右侧图标旁边 —— 徽标不在位时不会在中间留下一条空白带。
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                browseText(BrowseOwnedKey.HINT_SEARCH_OR_JUMP),
                                fontSize = 13.sp,
                                color = Primer.TextTertiary,
                                maxLines = 1,
                            )
                        }
                        inner()
                    }
                },
            )
            BadgeStrip(badges = badges, maxWidth = badgeMaxWidth)
            if (query.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    BranchbaseIcons.Filled.Close,
                    contentDescription = browseText(BrowseTextKey.ACTION_CLEAR_SEARCH),
                    tint = Primer.IconSecondary,
                    modifier = Modifier.size(15.dp).iconTap { onQueryChange("") },
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                BranchbaseIcons.Filled.Search,
                contentDescription = browseText(BrowseTextKey.ACTION_SEARCH),
                tint = Primer.Blue500,
                modifier = Modifier.size(18.dp).iconTap { onSearch() },
            )
        }
    }
}

/** 选项入口卡：图标牌用 [TintRole.DONE] 紫，与「挑选 / 归纳」那族同色。 */
@Composable
private fun OptionsEntry(active: Boolean, onClick: () -> Unit) {
    FloatingCardButton(
        onClick = onClick,
        shape = FloatCardShape,
        level = CardElevation,
        modifier = Modifier.height(FloatCardRowHeight),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintChip(BranchbaseIcons.Filled.FilterList, role = TintRole.DONE, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
            Spacer(Modifier.width(5.dp))
            Text(
                browseText(BrowseOwnedKey.LABEL_SEARCH_OPTIONS),
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) Primer.Blue500 else Primer.TextSecondary,
                maxLines = 1,
            )
        }
    }
}

/** 记忆里的一条维度值：徽标文案 + 语义色角色（底色 = 角色色 × 12%）。 */
data class SearchBadge(val label: String, val role: TintRole)

/**
 * 徽标条：**每个语义维度一个固定槽位**（目标 / 倾向 / 语言 / 高级），空槽宽度为 0。
 *
 * 为什么不用「遍历当前 badges 列表」：列表一删，组合树当帧就被摘掉，`AnimatedVisibility`
 * 根本没机会播退场。槽位常驻、只切 `visible`，正在消失的那一枚才能缩完再让位。
 * 槽位按 [TintRole] 定位（一个维度最多一枚徽标），语义色顺序即显示顺序。
 *
 * 槽位自带前导 4dp：间距跟着卡片一起收窄/展开，不会在「上一枚 ↔ 下一枚」之间留下固定空隙。
 * 条子本身最多占卡宽一半、超出横滑（[maxWidth] 由卡片宽度算出来）。
 */
@Composable
private fun BadgeStrip(badges: List<SearchBadge>, maxWidth: Dp) {
    val byRole = badges.associateBy { it.role }
    Row(
        Modifier
            .widthIn(max = maxWidth)
            // 标签多了就横滑：关键词与标签始终在同一行，卡不跟着长高
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BadgeSlot(byRole[TintRole.ACCENT])
        BadgeSlot(byRole[TintRole.DONE])
        BadgeSlot(byRole[TintRole.SUCCESS])
        BadgeSlot(byRole[TintRole.WARNING])
    }
}

/**
 * 单个维度槽位：展开时 `expandHorizontally` + `fadeIn`，收起时 `shrinkHorizontally` + `fadeOut`，
 * 尺寸与抽屉分段同一套弹簧（ζ=0.72 / stiffness=420）。
 *
 * 退场时调用方传进来的 [badge] 已经是 `null`，而 `AnimatedVisibility` 的出口内容还在组合里 ——
 * 用普通字段（**不是** Snapshot 状态）留住最后一次非空值：写它不会触发重组，
 * 动画首帧也不会因为「组合期写状态」多抖一轮；正在收窄的那一枚仍有内容可画。
 *
 * 从右侧锚定（`expandFrom` / `shrinkTowards` = [Alignment.End]）：整条徽标条靠右钉在
 * 图标前，收起时应当朝右边收，剩下的徽标同时被输入框的扩张推向右。
 */
@Composable
private fun BadgeSlot(badge: SearchBadge?) {
    val retained = remember { BadgeRetainer() }
    if (badge != null) retained.value = badge
    AnimatedVisibility(
        visible = badge != null,
        enter = fadeIn(tween(ElementMotion.PANEL_FADE_IN_MS)) + expandHorizontally(
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
            expandFrom = Alignment.End,
        ),
        exit = fadeOut(tween(ElementMotion.PANEL_FADE_IN_MS)) + shrinkHorizontally(
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
            shrinkTowards = Alignment.End,
        ),
    ) {
        val shown = retained.value ?: return@AnimatedVisibility
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(4.dp))
            OptionBadge(shown.label, shown.role)
        }
    }
}

/** [BadgeSlot] 的「最后一次非空值」盒子：故意不是 Snapshot 状态，见其注释。 */
private class BadgeRetainer {
    var value: SearchBadge? = null
}

/** 一枚选项徽标：语义色文字压在同色 12% 的圆角底上（与 [TintChip] 的底色规则同一个常量思路）。 */
@Composable
private fun OptionBadge(label: String, role: TintRole) {
    Text(
        label,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        color = role.textColor(),
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(role.color().copy(alpha = 0.12f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/**
 * 每种搜索结果的语义色：左侧图标牌与顶部计数条**同源**，一屏只出现蓝 / 绿 / 紫 / 中性四档。
 *
 * 绿 / 紫 / 中性不是随手挑的，而是沿用通知列表里同一类对象早就定下的角色
 * （`NotificationModels` 的 `TypeMeta`）：issue = `SUCCESS` 绿、PR = `DONE` 紫、
 * commit = `NEUTRAL` 中性；仓库 / 代码 / 用户 / 主题属于「去哪」的主干，统一 `ACCENT` 蓝。
 * 同一个 issue 在通知页与搜索页因此是同一个颜色，两处不会各说各的。
 */
fun searchTypeRole(type: SearchType): TintRole = when (type) {
    SearchType.REPOS, SearchType.CODE, SearchType.USERS -> TintRole.ACCENT
    SearchType.ISSUES -> TintRole.SUCCESS
    SearchType.PULLS -> TintRole.DONE
    SearchType.COMMITS -> TintRole.NEUTRAL
    SearchType.TOPICS -> TintRole.ACCENT
}

/**
 * 结果计数条（决策一）：**3dp 极细横条 + 语义色底**，替掉原来那行 12sp 灰字。
 *
 * 原来那行字的位置很尴尬：12sp 灰字夹在 32dp 搜索卡与结果卡之间，既不是标题也不是说明，
 * 每换一种类型还要重排一次高度。现在收成一条与页面同宽的细线：底色是该类结果的语义色
 * （与左侧图标牌同源，见 [searchTypeRole]），透明度沿用 `TintChip` 那条「同色 12%」的规则 ——
 * 于是它既是分隔线、也一眼看出「现在这屏是仓库还是代码」，还省下一条结果的高度。
 *
 * 数字没有消失：读屏仍念原来的整句（文案照旧由 `searchResultCountText` 生成，不另写一套），
 * 需要看的时候页脚还有「加载更多（已显示 30 / 共 196）」。
 */
@Composable
fun ResultCountBar(shown: Int, total: Long, unit: BrowseText, role: TintRole) {
    val label = browseText(searchResultCountText(total, shown, unit))
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .height(3.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(role.color().copy(alpha = 0.12f))
            .semantics { contentDescription = label },
    )
}

/**
 * 列表左端的图标位：**有头像就放头像**（仓库 = 开发者头像、用户 = 本人头像），
 * 没有头像或其它类型才退回语义图标牌。
 *
 * 形状与尺寸跟着图标牌走（26dp / 7dp 圆角），不另起一套圆形头像语言 ——
 * 同一列里一行圆一行方，行高会看起来不齐。宽度固定，标题因此从同一条竖线起排。
 */
@Composable
private fun SearchLeadingIcon(avatarUrl: String?, icon: ImageVector, role: TintRole) {
    if (avatarUrl != null) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Primer.Gray150),
        )
    } else {
        TintChip(icon, role, size = 26.dp, corner = 7.dp, iconSize = 15.dp)
    }
}

/**
 * 「我的」徽章：搜索接口不返回 permissions，只能判定「是不是我自己的仓库」，
 * 所以搜索列表里只给这一种关系上标记（协作 / 只读要在仓库详情页才准）。
 */
@Composable
private fun MineBadge() {
    Text(
        browseText(BrowseOwnedKey.LABEL_MINE),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = Primer.SuccessText,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Primer.SuccessSurface)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/** 搜索加载骨架屏（shimmer 呼吸） */
@Composable
fun SearchSkeleton() {
    // 微光规格收在 ui/theme/Motion.kt（通知页骨架用同一份）。
    // ProvideShimmer 包在 repeat 外面：整屏一条动画；占位块用 skeletonBlock，
    // alpha 在绘制期读 —— 以前是每个占位块 `background(color.copy(alpha = alpha))`，
    // 等于把 15 个占位块都挂到动画的每一帧上，加载时每帧重组一遍。
    ProvideShimmer {
        Column {
            // 骨架与结果卡同构：26dp 图标位 + 两行（标题 / 说明），卡距与内边距也照抄，
            // 数据到达时是「同尺寸换内容」，不会整屏跳一下
            repeat(6) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 3.dp)
                        .cardSurface()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .skeletonBlock(),
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.5f)
                                .height(11.dp)
                                .skeletonBlock(),
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            Modifier
                                .fillMaxWidth(0.85f)
                                .height(9.dp)
                                .skeletonBlock(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 搜索结果行卡（仓库 / 用户 / issue 共用，决策二）：**浮层白面 + 语义图标牌 + 高密度两行**。
 *
 * 容器与首页仓库卡同一套（`cardSurface()`：白面 + 4dp 阴影、12dp 圆角），力度再压一档：
 * 卡距 3dp（相邻两卡共 6dp，与首页一致）、内边距 h12·v8、标题 14sp、说明限 1 行 ——
 * 同屏可见条数从 3 条上下变成 5 条上下，这才是「列表」该有的密度。
 *
 * 左端图标位：仓库 / 用户放头像（仓库 = 开发者 `owner.avatar_url`，用户 = `avatar_url`），
 * 其余类型走 `TintChip` 语义色（issue 绿 / commit 中性 …，见 [searchTypeRole]）；
 * 说明行右侧挂 meta（仓库的「语言 · N 星」、issue 的 open/closed），不再单独占一行。
 */
@Composable
fun SearchItemCard(item: SearchItem, type: SearchType, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchLeadingIcon(item.avatarUrl, typeIcon(type), searchTypeRole(type))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (item.relation == RepoRelation.OWN) {
                    Spacer(Modifier.width(6.dp))
                    MineBadge()
                }
            }
            val meta = item.meta?.let { browseText(it) } ?: item.rawMeta
            if (item.subtitle.isNotBlank() || meta != null) {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.subtitle.isNotBlank()) {
                        Text(
                            item.subtitle,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            color = Primer.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (meta != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(meta, fontSize = 11.sp, color = Primer.TextTertiary, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        Text("›", fontSize = 15.sp, color = Primer.TextTertiary)
    }
}

/**
 * 代码搜索结果卡（决策三）：**浮层白面 + 两行头 + 贴底代码块**。
 *
 * 重新设计的三处：
 * 1. 卡面统一成 `cardSurface()`（原来是 8dp 圆角 + 1dp 描边、卡里再套一块描边代码区），
 *    与仓库 / 用户卡同一种「浮起来」的语言；
 * 2. 头部压成两行 —— 仓库行（头像 + `owner/repo` + ›）与文件行（文件类型图标 + 文件名 +
 *    语言 / 匹配数胶囊），并去掉原来「▾ / ▸」两个点了没反应的假箭头：这张卡不能折叠，
 *    箭头是空承诺，点下去只会跳到文件页；
 * 3. 代码块贴着卡底（不再另起一遍内边距），行号列 24dp、11.5sp / 15sp 行高；同 sha 的其它
 *    路径与截断提示收进同一块底色，不再一段换一次背景。
 */
@Composable
fun CodeResultCard(code: CodeResult, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable(onClick = onClick),
    ) {
        // ① 仓库行：头像（无则首字母兜底）+ owner/repo + 右侧 ›
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 10.dp, top = 7.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (code.avatarUrl != null) {
                AsyncImage(
                    model = code.avatarUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Primer.Gray150),
                )
            } else {
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Primer.Gray150),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(code.owner.take(1).uppercase(), fontSize = 9.sp, color = Primer.IconPrimary)
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                // repository 只存短名（深链接需要），展示时补回 owner
                if (code.owner.isBlank()) code.repository else "${code.owner}/${code.repository}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(4.dp))
            Text("›", fontSize = 14.sp, color = Primer.TextTertiary)
        }
        // ② 文件行：文件类型图标 + 文件名 + 语言 / 匹配数胶囊
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                fileIcon(code.path),
                contentDescription = null,
                tint = Primer.IconSecondary,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                code.fileName,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (code.language != null) {
                Spacer(Modifier.width(6.dp))
                LanguagePill(code.language)
            }
            Spacer(Modifier.width(6.dp))
            MatchCountPill(code.matchCount)
        }
        // ③ 代码块 + 同 sha 的其它路径：整段压在 CodeBg 上，最后一行贴着卡底
        if (code.fragment.isNotBlank() || code.subPaths.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(CodeSyntax.CodeBg)
                    .padding(vertical = 5.dp),
            ) {
                if (code.fragment.isNotBlank()) CodeBlock(code.fragment, code.matches)
                code.subPaths.forEach { sub ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(fileIcon(sub), contentDescription = null, tint = Primer.Blue500, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            sub,
                            fontSize = 11.sp,
                            color = Primer.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (code.subPaths.size > 3) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text("⚠", fontSize = 10.sp, color = Primer.TextTertiary)
                        Spacer(Modifier.width(5.dp))
                        Text(browseText(BrowseOwnedKey.NOTE_PATHS_TRUNCATED), fontSize = 10.5.sp, color = CodeSyntax.Comment)
                    }
                }
            }
        }
    }
}

/**
 * 代码片段块：片段相对行号 + 语法高亮 + 匹配词黄底。
 *
 * 底色由外层卡统一铺（`CodeBg`），这里只排版：行号列 24dp、11.5sp / 15sp 行高 ——
 * 同一段 7 行片段从约 150dp 压到约 120dp，且长行折行后行距仍然稳定。
 */
@Composable
private fun CodeBlock(fragment: String, matches: List<MatchRange>) {
    val lines = fragment.split('\n')
    Column(Modifier.fillMaxWidth()) {
        var offset = 0
        lines.forEachIndexed { idx, line ->
            // 把落在本行的匹配词转成相对本行的偏移
            val local = matches.mapNotNull { m ->
                val start = m.start - offset
                val end = m.end - offset
                if (start >= 0 && end <= line.length && start < end) MatchRange(m.text, start, end) else null
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                Text(
                    (idx + 1).toString(),
                    color = CodeSyntax.LineNo,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(24.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    buildCodeText(line, local),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = Primer.TextPrimary,
                )
            }
            offset += line.length + 1
        }
    }
}

/**
 * 语言胶囊（语言品牌色点 + 语言名）。
 *
 * 底色用中性填充（`Gray150`）而不是一圈描边：卡面本身已经是浮层，
 * 再叠一圈 1dp 线会显脏；胶囊只负责「这一格是数据」，不抢卡片的轮廓。
 */
@Composable
private fun LanguagePill(language: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Primer.Gray150)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(langColor(language)))
        Spacer(Modifier.width(4.dp))
        Text(language, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary, maxLines = 1)
    }
}

/** 匹配数胶囊（与语言胶囊同形同密度）。 */
@Composable
private fun MatchCountPill(count: Int) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Primer.Gray150)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 中性填充色而不是描边色：`Primer.Border` 按 Color.kt 的约定只做 stroke
        Box(Modifier.size(7.dp).clip(CircleShape).background(Primer.Gray300))
        Spacer(Modifier.width(4.dp))
        Text(
            browseText(BrowseOwnedKey.LABEL_MATCH_COUNT, count),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.TextSecondary,
            maxLines = 1,
        )
    }
}

/**
 * 拉取请求结果卡（决策二：与仓库 / 用户卡同一套浮层行卡 + 语义图标牌）。
 *
 * 状态（open / merged / closed）用小徽章挂在标题前，颜色只取既有角色
 * （`DONE` 紫 / `SuccessText` 绿 / `DANGER` 红），点进去先看到状态再看标题。
 */
@Composable
fun PullCard(pull: PullResult, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(typeIcon(SearchType.PULLS), searchTypeRole(SearchType.PULLS), size = 26.dp, corner = 7.dp, iconSize = 15.dp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusBadge(pull)
                Spacer(Modifier.width(6.dp))
                Text(
                    pull.title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "#${pull.number} · ${pull.repository}",
                fontSize = 11.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text("›", fontSize = 15.sp, color = Primer.TextTertiary)
    }
}

/**
 * 状态徽章（open/merged/closed）。
 *
 * `Open` 早就用了主题角色（`SuccessText`），只有 merged / closed 还写死浅色取值 ——
 * 现在三者都走角色（`Purple500` = `done`、`Red500` = `danger`）。高密度下一并压到 10sp / h6·v1。
 */
@Composable
private fun StatusBadge(pull: PullResult) {
    val (text, color) = when {
        pull.merged -> "Merged" to Primer.Purple500
        pull.state == "open" -> "Open" to Primer.SuccessText
        else -> "Closed" to Primer.Red500
    }
    Text(
        text,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/**
 * 提交结果卡（决策二复用）：浮层行卡 + 中性图标牌 + 提交信息首行 + 「sha · 作者 · 仓库」一行。
 *
 * 提交正文可能是多行：列表里只取**首行**。原来整段直接塞进卡里，一条带正文的提交
 * 能把卡撑到三四行高，列表节奏全断；点进去在详情页能看全，列表不必替它展开。
 */
@Composable
fun CommitCard(commit: CommitResult, onClick: () -> Unit) {
    val authorRepo = listOf(commit.author, commit.repository)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(typeIcon(SearchType.COMMITS), searchTypeRole(SearchType.COMMITS), size = 26.dp, corner = 7.dp, iconSize = 15.dp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                commit.message.substringBefore('\n'),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    commit.sha.take(7),
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Primer.TextSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Primer.Gray150)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    authorRepo,
                    fontSize = 11.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text("›", fontSize = 15.sp, color = Primer.TextTertiary)
    }
}

/**
 * 主题结果卡（决策二复用）：整组主题一张浮层卡，内部 FlowRow 按 6dp 间距铺满。
 *
 * 主题本身就是一个词，卡片粒度仍是「一组」而不是「一条」—— 每个主题一张卡会把
 * 一屏切成十几个小方块，反而更难扫。
 */
@Composable
fun TopicCard(topics: List<TopicResult>, onTopicClick: (TopicResult) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            topics.forEach { topic ->
                Text(
                    topic.name,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                    maxLines = 1,
                    // clip 在 clickable 之前：点击反馈跟随圆角；点一下去官方主题页
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Primer.Gray150)
                        .clickable { onTopicClick(topic) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** 根据文件扩展名返回文件类型图标 */
private fun fileIcon(path: String): ImageVector {
    val ext = path.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "md", "markdown", "txt", "rst" -> BranchbaseIcons.Filled.Description
        "json", "xml", "yaml", "yml", "toml" -> BranchbaseIcons.Filled.DataObject
        else -> BranchbaseIcons.AutoMirrored.Filled.InsertDriveFile
    }
}

/**
 * 构建带语法高亮的代码文本（匹配词 + 注释 + 字符串 + 关键字 + 函数 + 数字）。
 *
 * 它**必须**是 `@Composable`：`CodeSyntax.*` 是主题令牌（`@Composable @ReadOnlyComposable` 的 getter），
 * 读它们本身就是一次组合期读取 —— 审计说「它标了 `@Composable` 却没有任何组合调用」不成立。
 */
@Composable
private fun buildCodeText(fragment: String, matches: List<MatchRange>): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        val sorted = matches.sortedBy { it.start }
        var matchIdx = 0
        while (i < fragment.length) {
            // 匹配词高亮（优先级最高，黄底文字保持原色）
            if (matchIdx < sorted.size && sorted[matchIdx].start == i) {
                val m = sorted[matchIdx]
                val start = m.start.coerceIn(0, fragment.length)
                val end = m.end.coerceIn(start, fragment.length)
                pushStyle(SpanStyle(background = CodeSyntax.MatchBg))
                append(fragment.substring(start, end))
                pop()
                i = end
                matchIdx++
                continue
            }
            val c = fragment[i]
            // 行注释（灰斜体）
            if (c == '/' && i + 1 < fragment.length && fragment[i + 1] == '/') {
                val nl = fragment.indexOf('\n', i)
                val end = if (nl == -1) fragment.length else nl
                pushStyle(SpanStyle(color = CodeSyntax.Comment, fontStyle = FontStyle.Italic))
                append(fragment.substring(i, end))
                pop()
                i = end
                continue
            }
            // 字符串（蓝）
            if (c == '"' || c == '\'') {
                val end = findStringEnd(fragment, i, c)
                pushStyle(SpanStyle(color = CodeSyntax.StringLit))
                append(fragment.substring(i, end))
                pop()
                i = end
                continue
            }
            // 数字（蓝）
            if (c.isDigit()) {
                var j = i
                while (j < fragment.length && (fragment[j].isDigit() || fragment[j] == '.')) j++
                pushStyle(SpanStyle(color = CodeSyntax.Number))
                append(fragment.substring(i, j))
                pop()
                i = j
                continue
            }
            // 标识符：函数（紫）/ 关键字（红）
            if (c.isLetter() || c == '_') {
                var j = i
                while (j < fragment.length && (fragment[j].isLetterOrDigit() || fragment[j] == '_')) j++
                val word = fragment.substring(i, j)
                val isFn = j < fragment.length && fragment[j] == '('
                when {
                    isFn -> {
                        pushStyle(SpanStyle(color = CodeSyntax.Function))
                        append(word)
                        pop()
                    }
                    word in codeKeywords -> {
                        pushStyle(SpanStyle(color = CodeSyntax.Keyword, fontWeight = FontWeight.SemiBold))
                        append(word)
                        pop()
                    }
                    else -> append(word)
                }
                i = j
                continue
            }
            append(c)
            i++
        }
    }
}

private fun findStringEnd(s: String, start: Int, quote: Char): Int {
    var i = start + 1
    while (i < s.length) {
        if (s[i] == '\\') { i += 2; continue }
        if (s[i] == quote) return i + 1
        i++
    }
    return s.length
}

private val codeKeywords = setOf(
    "fun", "class", "def", "if", "else", "elif", "for", "while", "return", "import", "from",
    "val", "var", "const", "let", "function", "public", "private", "protected", "static",
    "void", "int", "string", "boolean", "async", "await", "new", "this", "null", "true", "false",
    "struct", "impl", "fn", "pub", "use", "type", "interface", "enum", "case", "switch", "break", "continue",
)

/** 搜索目标 → 图标（抽屉里每行左缘的图标牌）。 */
internal fun typeIcon(type: SearchType): ImageVector = when (type) {
    SearchType.CODE -> BranchbaseIcons.Filled.Code
    SearchType.REPOS -> BranchbaseIcons.Filled.Folder
    SearchType.ISSUES -> BranchbaseIcons.Filled.BugReport
    SearchType.PULLS -> BranchbaseIcons.Filled.Merge
    SearchType.USERS -> BranchbaseIcons.Filled.Person
    SearchType.COMMITS -> BranchbaseIcons.Filled.Commit
    SearchType.TOPICS -> BranchbaseIcons.Filled.Tag
}

fun parseResults(json: String, type: SearchType, me: String): Pair<List<SearchItem>, Long> {
    return runCatching {
        val obj = JSONObject(json)
        val total = obj.optLong("total_count")
        val arr = obj.optJSONArray("items")
        val items = (0 until (arr?.length() ?: 0)).map { i ->
            val it = arr!!.getJSONObject(i)
            when (type) {
                SearchType.REPOS -> {
                    // full_name = owner/repo：既是展示标题，也是站内跳转目标
                    val fullName = it.optNonNullString("full_name")
                    val pair = ownerRepoOf(fullName)
                    SearchItem(
                        title = fullName,
                        subtitle = it.optNonNullString("description").orEmpty(),
                        meta = it.optNonNullString("language").takeIf { l -> l.isNotBlank() }
                            ?.let { lang ->
                                BrowseText(
                                    BrowseOwnedKey.SEARCH_REPO_META,
                                    listOf(lang, formatCount(it.optLong("stargazers_count"))),
                                )
                            },
                        target = pair?.let { (o, r) -> SearchTarget.Repo(o, r) },
                        // 搜索接口不返回 permissions：只能判定「是不是我自己的」
                        relation = pair?.let { (o, _): Pair<String, String> ->
                            repoRelationOf(o, me, isPrivate = it.optBoolean("private", false))
                        },
                        // 仓库卡左端放开发者头像（搜索接口的 owner 对象里就有，不用再打一次 API）
                        avatarUrl = it.optJSONObject("owner")?.optNonNullString("avatar_url")?.takeIf { u -> u.isNotBlank() },
                    )
                }
                SearchType.USERS -> SearchItem(
                    title = it.optNonNullString("login"),
                    subtitle = it.optNonNullString("html_url").orEmpty(),
                    // 站内没有他人主页，交给浏览器
                    target = SearchTarget.Web(it.optNonNullString("html_url")),
                    avatarUrl = it.optNonNullString("avatar_url").takeIf { u -> u.isNotBlank() },
                )
                SearchType.ISSUES -> {
                    // repository_url（API 地址）+ number 才是跳转所需信息；html_url 只用于展示
                    val pair = ownerRepoOf(it.optNonNullString("repository_url"))
                    val number = it.optLong("number")
                    SearchItem(
                        title = it.optNonNullString("title"),
                        // 副标题放「owner/repo」而不是整条 html_url：URL 一行永远被截在
                        // 「https://github.com/ow…」，同一行里换来的仓库名反而读不到
                        subtitle = pair?.let { (o, r) -> "$o/$r" } ?: it.optNonNullString("html_url").orEmpty(),
                        // state 是 GitHub 的判别值（open / closed），没有对应文案就原样透出
                        rawMeta = it.optNonNullString("state"),
                        target = pair?.takeIf { _ -> number > 0 }
                            ?.let { (o, r) -> SearchTarget.Issue(o, r, number) },
                    )
                }
                else -> SearchItem(title = "", subtitle = "")
            }
        }
        items to total
    }.getOrDefault(emptyList<SearchItem>() to 0L)
}

fun parseCodeResults(json: String): Pair<List<CodeResult>, Long> {
    return runCatching {
        val obj = JSONObject(json)
        val total = obj.optLong("total_count")
        val arr = obj.optJSONArray("items")
        val raw = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
            val it = arr!!.getJSONObject(i)
            val repoObj = it.optJSONObject("repository")
            // full_name 是 `owner/repo` 两段：必须拆开再进深链接。
            // 直接把它当 repo 会拼出 `/repos/owner/owner/repo/...` —— 代码搜索结果必 404
            val fullName = repoObj?.optNonNullString("full_name") ?: ""
            val identity = ownerRepoOf(fullName)
            val owner = identity?.first.orEmpty()
            val repo = identity?.second.orEmpty()
            val path = it.optNonNullString("path")
            val language = repoObj?.optNonNullString("language")?.takeIf { l -> l.isNotBlank() }
            val avatarUrl = repoObj?.optJSONObject("owner")?.optNonNullString("avatar_url")
            val sha = it.optNonNullString("sha").takeIf { s -> s.isNotBlank() }
            val textMatches = it.optJSONArray("text_matches")
            // 选择代码内容的匹配（property 不是 path 的，通常才是代码片段）
            val firstMatch = (0 until (textMatches?.length() ?: 0))
                .map { j -> textMatches!!.getJSONObject(j) }
                .firstOrNull { o -> o.optNonNullString("property") != "path" }
                ?: textMatches?.optJSONObject(0)
            val fragment = firstMatch?.optNonNullString("fragment") ?: ""
            val matches = firstMatch?.optJSONArray("matches")?.let { m ->
                (0 until m.length()).mapNotNull { j ->
                    val matchObj = m.getJSONObject(j)
                    val text = matchObj.optNonNullString("text")
                    val indices = matchObj.optJSONArray("indices")
                    val start = indices?.optInt(0) ?: -1
                    val end = indices?.optInt(1) ?: -1
                    if (start >= 0 && end >= 0) MatchRange(text, start, end) else null
                }
            } ?: emptyList()
            CodeResult(
                owner = owner,
                repository = repo,
                path = path,
                // 代码结果点进去直接落到「文件查看页」（深链接 path）
                target = codeFileTarget(fullName, path),
                fileName = path.substringAfterLast('/'),
                avatarUrl = avatarUrl,
                language = language,
                sha = sha,
                fragment = fragment,
                matches = matches,
                matchCount = matches.map { it.text }.distinct().size,
                subPaths = emptyList(),
            )
        }
        // 按 sha 分组：相同内容文件只保留第一个，其余折叠为次级路径（去重）
        val bySha = raw.groupBy { it.sha }
        val items = raw.mapNotNull { item ->
            if (item.sha == null) return@mapNotNull item
            val group = bySha[item.sha].orEmpty()
            val first = group.minByOrNull { it.path }
            if (first != item) return@mapNotNull null
            item.copy(subPaths = group.map { it.path }.filter { it != item.path })
        }
        items to total
    }.getOrDefault(emptyList<CodeResult>() to 0L)
}

fun parsePullResults(json: String): Pair<List<PullResult>, Long> {
    return runCatching {
        val obj = JSONObject(json)
        val total = obj.optLong("total_count")
        val arr = obj.optJSONArray("items")
        val items = (0 until (arr?.length() ?: 0)).map { i ->
            val it = arr!!.getJSONObject(i)
            val state = it.optNonNullString("state")
            val merged = isPullMerged(it.optJSONObject("pull_request"))
            val repo = it.optNonNullString("repository_url").split('/').takeLast(2).joinToString("/")
            PullResult(
                target = ownerRepoOf(it.optNonNullString("repository_url"))?.let { (o, r) ->
                    SearchTarget.PullRequest(o, r, it.optLong("number"))
                },
                number = it.optInt("number"),
                title = it.optNonNullString("title"),
                state = state,
                merged = merged,
                repository = repo,
            )
        }
        items to total
    }.getOrDefault(emptyList<PullResult>() to 0L)
}

fun parseCommitResults(json: String): Pair<List<CommitResult>, Long> {
    return runCatching {
        val obj = JSONObject(json)
        val total = obj.optLong("total_count")
        val arr = obj.optJSONArray("items")
        val items = (0 until (arr?.length() ?: 0)).map { i ->
            val it = arr!!.getJSONObject(i)
            val commit = it.optJSONObject("commit")
            val repo = it.optJSONObject("repository")?.optNonNullString("full_name") ?: ""
            CommitResult(
                target = ownerRepoOf(repo)?.let { (o, r) ->
                    SearchTarget.Commit(o, r, it.optNonNullString("sha"))
                },
                sha = it.optNonNullString("sha"),
                message = commit?.optNonNullString("message") ?: "",
                author = commit?.optJSONObject("author")?.optNonNullString("name")
                    ?: it.optJSONObject("author")?.optNonNullString("login") ?: "",
                repository = repo,
            )
        }
        items to total
    }.getOrDefault(emptyList<CommitResult>() to 0L)
}

fun parseTopicResults(json: String): Pair<List<TopicResult>, Long> {
    return runCatching {
        val obj = JSONObject(json)
        val total = obj.optLong("total_count")
        val arr = obj.optJSONArray("items")
        val items = (0 until (arr?.length() ?: 0)).map { i ->
            val it = arr!!.getJSONObject(i)
            TopicResult(name = it.optNonNullString("name"))
        }
        items to total
    }.getOrDefault(emptyList<TopicResult>() to 0L)
}

private fun formatCount(n: Long): String = when {
    n >= 1000 -> "%.1fk".format(n / 1000.0)
    else -> n.toString()
}

private fun langColor(lang: String?): Color = when (lang) {
    "Kotlin" -> Color(0xFFA97BFF)
    "Rust" -> Color(0xFFDEA584)
    "Java" -> Color(0xFFB07219)
    "Python" -> Color(0xFF3572A5)
    "JavaScript" -> Color(0xFFF1E05A)
    "TypeScript" -> Color(0xFF3178C6)
    "Go" -> Color(0xFF00ADD8)
    "Swift" -> Color(0xFFF05138)
    "C++" -> Color(0xFFF34B7D)
    "C" -> Color(0xFF555555)
    "PHP" -> Color(0xFF4F5D95)
    "Markdown" -> Color(0xFF083FA1)
    "Text" -> Color(0xFF8B949E)
    "HTML" -> Color(0xFFE34C26)
    "CSS" -> Color(0xFF663399)
    "Shell" -> Color(0xFF89E051)
    else -> Color(0xFF8B949E)
}

data class SearchItem(
    val title: String,
    val subtitle: String,
    /** 需要解析的说明（仓库的「语言 · N 星」）。 */
    val meta: BrowseText? = null,
    /** 没有对应文案的判别值（议题的 open / closed）：原样透出，不吞掉也不猜。 */
    val rawMeta: String? = null,
    /** 这一行要去哪（解析阶段就定下来，卡片点击直接派发）。 */
    val target: SearchTarget? = null,
    /** 仓库结果专用：与当前账号的关系（我的 / 协作 / 他人）。 */
    val relation: RepoRelation? = null,
    /**
     * 左端图标位用的头像：仓库取 `owner.avatar_url`（开发者头像），用户取 `avatar_url`。
     * 其它类型为 null —— issue / PR / commit / topic 没有「属于这条结果的开发者」这回事。
     */
    val avatarUrl: String? = null,
)

data class CodeResult(
    val owner: String,
    val repository: String,
    val path: String,
    val target: SearchTarget? = null,
    val fileName: String,
    val avatarUrl: String? = null,
    val language: String? = null,
    val sha: String? = null,
    val fragment: String,
    val matches: List<MatchRange>,
    val matchCount: Int,
    val subPaths: List<String>,
)

data class MatchRange(val text: String, val start: Int, val end: Int)

data class PullResult(
    val number: Int,
    val title: String,
    val state: String,
    val merged: Boolean,
    val repository: String,
    val target: SearchTarget? = null,
)

data class CommitResult(
    val sha: String,
    val message: String,
    val author: String,
    val repository: String,
    val target: SearchTarget? = null,
)

data class TopicResult(
    val name: String,
) {
    val target: SearchTarget get() = SearchTarget.Web(topicWebUrl(name))
}

/**
 * 结果列表底部的分页控件。
 *
 * 三态：
 * - 还有下一页 → 「加载更多（已显示 N / 共 M）」按钮；
 * - 正在加载 → 小转圈 + 「加载中…」；
 * - 已到底（或本页就装下了全部）→ 一行「已到底」灰字，让用户知道不用再下拉。
 */
@Composable
fun SearchPagingFooter(
    shown: Int,
    total: Long,
    loadingMore: Boolean,
    error: String?,
    onLoadMore: () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            // 翻页失败：结果还在，只在页脚说明并允许重试（不整屏替换结果）
            error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    browseText(BrowseTextKey.LIST_LOAD_MORE_FAILED, error),
                    fontSize = 11.5.sp,
                    color = Primer.Red500,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    browseText(BrowseTextKey.ACTION_RETRY),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                    modifier = Modifier.clickable { onLoadMore() },
                )
            }

            loadingMore -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Primer.Blue500,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(browseText(BrowseOwnedKey.STATE_LOADING_ELLIPSIS), fontSize = 12.5.sp, color = Primer.TextTertiary)
            }

            PagingState(page = 1, total = total, shown = shown).hasMore -> {
                // 按下反馈：原来只有水波纹，按下去的那 100ms 里按钮本身是死的（没有中间帧）。
                val press = rememberPressFeedback()
                Text(
                    browseText(searchLoadMoreText(shown, total)),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = press.scale.value
                            scaleY = press.scale.value
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(Primer.InfoSurface)
                        .clickable(interactionSource = press.interaction, indication = LocalIndication.current, onClick = onLoadMore)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            else -> Text(browseText(BrowseOwnedKey.STATE_END_OF_RESULTS), fontSize = 12.sp, color = Primer.TextTertiary)
        }
    }
}
