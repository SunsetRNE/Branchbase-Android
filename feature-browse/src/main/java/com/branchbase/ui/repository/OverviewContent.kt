package com.branchbase.ui.repository

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowsePluralKey
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.browse.browseTextPlural
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.ElementMotion
import com.branchbase.uikit.theme.revealEnter
import com.branchbase.uikit.theme.revealExit
import com.branchbase.theme.LanguageColors
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole

/**
 * 仓库概览页（项目页）的**只读内容**（versionCode 457 / B6a）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给数据就能画出来」的那一半：整页框（底色 / 整屏转圈 / 失败态）、身份卡、
 * 星标 / 复刻 / 关注三连、README 区块标题与三态、许可证卡、贡献者卡、语言比例条，
 * 以及它们用到的纯函数 [formatCount]。
 *
 * 留在壳里的是**取数**（规格 §1.4：这一页是「只读写混装」，只能函数级拆）：会话解析、
 * 首帧快照记忆、缓存直出与并行回源、README 单独那条依赖分支的请求、README 渲染器的持有者
 * 与页面级释放。壳经 [OverviewView]（数据）+ [OverviewActions]（可空写回调）+ 两个插槽把它们接回来。
 *
 * ## 为什么是「数据 + 回调」而不是让模块自己取数
 *
 * 与 B5a / B5b 同一决策：规格 §4.1 草案里的引擎 / 缓存 / 偏好 / 导航四组接口至今只有接口、
 * 没有实现也没有调用方，B6 不为它们落实现（规格 §6：不预先发明没有调用方的 API）。
 * 模块只渲染，取数策略（缓存新鲜度、账号命名空间、预取）全部留在壳里。
 *
 * ## 关系态为什么压成三个布尔
 *
 * 壳侧的关系模型（星标双向态 / 关注档位 / 复刻能力判定）只被这三枚卡读三个结论，
 * 搬进来要连判定规则一起搬（那属于写链路与账号态）。所以模块只认
 * [OverviewView.starred] / [OverviewView.ignoring] / [OverviewView.forkEnabled]。
 *
 * ## 两个插槽
 *
 * - [avatar]：头像组件在壳里（它带进程内解码缓存与落盘上限），模块只给「地址 / 登录名 / 尺寸」；
 * - [readme]：README 正文由壳渲染（它要装配正文渲染器的一整套能力与页面级持有者），
 *   给 `null` = 这一块没有正文（显示「暂无自述文件」）。
 *
 * ## 文案
 *
 * 全部走 [browseText] / [browseTextPlural]：14 个独占键读模块自己的 `R`（B6a 搬进来），
 * 共享键（星标 / 复刻 / 贡献者 / 暂无贡献者 / 加载失败）仍由壳映射；
 * 复数键（提交次数）走 [BrowsePluralKey] —— 模块第一次有复数读法。
 */
data class OverviewView(
    /** 仓库信息；null = 还没拿到（整屏转圈 / 失败态都看它）。 */
    val info: RepoInfo?,
    /** 星标数的显示值：壳已经算进乐观更新的增量，没有就退回 [RepoInfo.stars]。 */
    val stars: Long?,
    val languages: List<LanguageStat>,
    val contributors: List<Contributor>,
    /** 「什么都还没有」时的整屏转圈。 */
    val loading: Boolean,
    /** 整页失败文案（壳已解析好）；有仓库信息时不显示。 */
    val error: String?,
    /** README 仍在回源：显示分区加载态，避免误显示成「暂无自述文件」。 */
    val readmeLoading: Boolean,
    val langLoading: Boolean,
    val contribLoading: Boolean,
    /** 已星标（实心星 + 「已星标」）。 */
    val starred: Boolean,
    /** 已忽略（眼睛划掉 + 「已忽略」）。 */
    val ignoring: Boolean,
    /** 复刻是否可用（不可用时那一枚降成中性牌且不可点）。 */
    val forkEnabled: Boolean,
    /** 星标请求在途：三枚卡里只有星标那枚暂时不可点。 */
    val starBusy: Boolean,
)

/**
 * 概览页的**写入口**（规格 §4.2：标准版注入，lite 传 `null` 即只读）。
 *
 * 传 `null` 时页面的变化：三枚动作卡仍然显示（它们同时是星标 / 复刻 / 关注三个计数），
 * 但**不再响应点击与长按** —— 只读页不该给点不动的按钮。
 */
data class OverviewActions(
    val onStarClick: () -> Unit,
    val onStarLongClick: () -> Unit,
    val onWatchClick: () -> Unit,
    val onWatchLongClick: () -> Unit,
    val onForkClick: () -> Unit,
)

/**
 * 仓库概览页的只读内容。
 *
 * @param actions 写入口；`null` = 只读页。
 * @param onOpenContributors 贡献者卡底「查看全部」：导航不是写入口，只读页照样给。
 * @param onOpenFiles 文件列表入口行：导航不是写入口，只读页照样给。
 * @param readme README 正文插槽；`null` = 没有正文。
 * @param avatar 头像插槽（地址 / 登录名 / 尺寸）。
 * @param listBottomPadding 列表尾部留白：壳按悬浮栏实测占高算好传进来
 *   （与拆之前的列表容器同一口径）。
 */
@Composable
fun OverviewContent(
    view: OverviewView,
    actions: OverviewActions?,
    onOpenContributors: () -> Unit,
    /** 文件列表入口行（星标 / 复刻 / 关注下面那一整行）：打开独立的文件列表页。 */
    onOpenFiles: () -> Unit,
    readme: (@Composable () -> Unit)?,
    avatar: @Composable (url: String?, login: String, size: Dp) -> Unit,
    listBottomPadding: Dp = 0.dp,
    /** 顶栏让出的顶部留白：首条落在顶栏下面，滚起来从卡片底下穿过去。 */
    listTopPadding: Dp = 0.dp,
) {
    val info = view.info
    val error = view.error
    val readmeContent = readme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary),
    ) {
        when {
            // 只在「什么都还没有」时占满屏转圈；有缓存直出后立即渲染内容
            view.loading && info == null && readme == null ->
                Box(Modifier.fillMaxSize().padding(top = listTopPadding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Primer.Blue500)
                }
            error != null && info == null -> ErrorState(error)
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = listTopPadding, bottom = listBottomPadding),
            ) {
                item { RepoIdentityCard(info, avatar) }
                item {
                    ActionRow(
                        stars = view.stars,
                        forks = info?.forks,
                        watchers = info?.watchers,
                        starred = view.starred,
                        ignoring = view.ignoring,
                        forkEnabled = view.forkEnabled,
                        busy = view.starBusy,
                        actions = actions,
                    )
                }
                // 文件列表入口：夹在动作区与「自述文件」之间的一整行（680 起；此前是底栏的一格）。
                item { FilesEntryRow(onClick = onOpenFiles) }

                // 分支同步入口不在这里：它是写操作、又占掉首屏一整行，已收进底部栏 ⋮ 气泡。

                // README **刻意不上卡**：它是列表里一项 4~6 万 dp 高的文档。
                // 卡边的 4dp 阴影会沿整页拉出两条长竖边（读成「页面被夹在两条带子里」），
                // 而卡内边距会让正文可用宽度少 28dp —— 每一段换行都会重排。
                // 所以它只要一个区块标题，正文留在画布上（文档面 ≠ 元数据卡面）。
                item { SectionHeader(BranchbaseIcons.AutoMirrored.Filled.Article, browseText(BrowseOwnedKey.LABEL_README)) }
                when {
                    view.readmeLoading -> item { SectionLoading(browseText(BrowseOwnedKey.STATE_LOADING_README)) }
                    readmeContent == null -> item { EmptyHint(browseText(BrowseOwnedKey.STATE_NO_README)) }
                    else -> item { readmeContent() }
                }

                item { LicenseCard(info?.license) }

                item {
                    ContributorsCard(
                        contributors = view.contributors,
                        loading = view.contribLoading,
                        onOpenAll = onOpenContributors,
                        avatar = avatar,
                    )
                }

                item { LanguagesCard(view.languages, view.langLoading) }
            }
        }
    }
}

// ── 组件 ──

/**
 * 仓库身份卡：**浮层卡 + owner 头像 + 名称 + 描述**。
 *
 * 改造前这段是裸文字（owner 小字 / 蓝色大字 / 描述），靠字号与颜色分层；1.4.95 起收进
 * `cardSurface()`，与搜索页的仓库行卡同一形状：头像 26dp（首帧同步直出）、
 * owner 11sp 弱化、名称 20sp、描述 12.5sp。
 *
 * 顶栏仍然保留 `owner/repo` 标题 —— 滚到页尾之后，那是唯一的定位信息。
 */
@Composable
private fun RepoIdentityCard(
    info: RepoInfo?,
    avatar: @Composable (url: String?, login: String, size: Dp) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            avatar(info?.ownerAvatarUrl, info?.ownerLogin.orEmpty(), 26.dp)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                info?.ownerLogin?.takeIf { it.isNotBlank() }?.let {
                    Text(it, fontSize = 11.sp, color = Primer.TextTertiary, maxLines = 1)
                }
                Text(
                    text = info?.name ?: "",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.Blue500,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val description = info?.description
        if (!description.isNullOrBlank()) {
            Spacer(Modifier.height(7.dp))
            Text(
                description,
                fontSize = 12.5.sp,
                color = Primer.TextSecondary,
                lineHeight = 18.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 星标 / 复刻 / 关注三连：**三张并排的浮层小卡，每张一枚语义图标**（「三语义图标」）。
 *
 * 语义色沿用动态流的 `EVENT_VISUALS`（个人页）：
 * 星标 `WARNING`（= WatchEvent）、复刻 `DONE`（= ForkEvent）、关注 `SUCCESS`。
 * 于是在这页点的星，与首页「某人 star 了这个仓库」是同一种橙 —— 不另立一套色板。
 *
 * 状态只靠**图标变体 + 文案**表达（实心/空心星、眼睛/眼睛划掉），牌色不随状态换：
 * 颜色一旦同时表「类别」与「状态」，两种语义会互相污染。
 * 唯一的例外是「已忽略」与「复刻被禁用」：这两枚的牌降成 `NEUTRAL_SUBTLE`，
 * 免得「已忽略」顶着一块绿色。
 *
 * 长按与点击分开（与网页版的两层交互一致）：长按看列表，点击做动作。
 */
@Composable
private fun ActionRow(
    stars: Long?,
    forks: Long?,
    watchers: Long?,
    starred: Boolean,
    ignoring: Boolean,
    forkEnabled: Boolean,
    busy: Boolean,
    actions: OverviewActions?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp),
        // 卡距 6dp：相邻两卡共 6dp 空白，与首页/搜索列表的卡距同一个数
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ActionCard(
            icon = if (starred) BranchbaseIcons.Filled.Star else BranchbaseIcons.Filled.StarBorder,
            role = TintRole.WARNING,
            label = if (starred) browseText(BrowseOwnedKey.STATE_STARRED) else browseText(BrowseTextKey.ACTION_STAR),
            count = stars,
            enabled = !busy,
            onClick = actions?.onStarClick,
            onLongClick = actions?.onStarLongClick,
        )
        ActionCard(
            icon = BranchbaseIcons.AutoMirrored.Filled.CallSplit,
            role = TintRole.DONE,
            label = browseText(BrowseTextKey.ACTION_FORK),
            count = forks,
            enabled = forkEnabled,
            onClick = actions?.onForkClick,
        )
        ActionCard(
            icon = if (ignoring) BranchbaseIcons.Filled.VisibilityOff else BranchbaseIcons.Filled.Visibility,
            role = if (ignoring) TintRole.NEUTRAL_SUBTLE else TintRole.SUCCESS,
            label = if (ignoring) browseText(BrowseOwnedKey.STATE_IGNORED) else browseText(BrowseOwnedKey.ACTION_WATCH),
            count = watchers,
            onClick = actions?.onWatchClick,
            onLongClick = actions?.onWatchLongClick,
        )
    }
}

/**
 * 一枚动作卡：`cardSurface()` + 语义图标牌 + 文案 + 计数，整张卡是点击目标。
 *
 * 36dp 高、内边距只留左右 8dp：卡片高度由「一枚 18dp 的牌 + 一行 10~12sp 的字」决定，
 * 不需要上下留白（与个人页统计卡同一结论）。窄屏（320dp）下三张卡各约 92dp、
 * 卡内可用 76dp，牌 18 + 间距 5 + 3 字 10sp + 计数 12sp 正好放得下。
 *
 * [onClick] 为 `null` = 只读页：同一张卡面，但不接手势（没有按压缩放，也没有水波纹）。
 */
@Composable
private fun RowScope.ActionCard(
    icon: ImageVector,
    role: TintRole,
    label: String,
    count: Long?,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val content: @Composable () -> Unit = {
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
                fontSize = 10.sp,
                color = if (enabled) Primer.TextSecondary else Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            count?.let {
                Spacer(Modifier.width(3.dp))
                Text(
                    formatCount(it),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) Primer.TextPrimary else Primer.TextTertiary,
                    maxLines = 1,
                )
            }
        }
    }
    val padding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
    if (onClick != null) {
        FloatingCardButton(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.weight(1f).height(36.dp),
            contentPadding = padding,
            content = content,
        )
    } else {
        Box(
            Modifier
                .weight(1f)
                .height(36.dp)
                .cardSurface()
                .padding(padding),
            contentAlignment = Alignment.Center,
            content = { content() },
        )
    }
}

/**
 * 文件列表入口：星标 / 复刻 / 关注那一行下面、「自述文件」标题上面的一整行（680）。
 *
 * 文件列表拆成独立页面之后，入口从底栏挪到这里 —— 它是「这个仓库里有什么」的第一去处，
 * 与动作区（对仓库做什么）和文档区（自述文件）并排读。整行可点，行尾一枚箭头说明「进去」。
 */
@Composable
private fun FilesEntryRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.Code, TintRole.ACCENT)
        Spacer(Modifier.width(10.dp))
        Text(
            browseText(BrowseOwnedKey.LABEL_FILE_LIST),
            fontSize = 13.5.sp,
            color = Primer.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Primer.TextTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 区块标题（**不上卡**的那一块用）：语义图标牌 + 13sp 粗体。
 *
 * 目前只有 README 用它 —— 文档区只要一个标题，正文留在画布上（理由见 item 列表处的注释）。
 * 图标牌取 `NEUTRAL_SUBTLE`：一屏的彩色块只留给动作区那三枚。
 */
@Composable
private fun SectionHeader(icon: ImageVector, title: String) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(icon, TintRole.NEUTRAL_SUBTLE)
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
    }
}

/**
 * 一张区块卡：**卡面 + 语义图标 + 标题**，内容由调用方给。
 *
 * 与 README 的分工就是「元数据 vs 文档」：许可证 / 贡献者 / 语言是一眼扫完的几行，
 * 上卡之后整页的层次从「标题 + 灰底行」变成「一叠白卡」，与首页、搜索页同一套。
 */
@Composable
private fun SectionCard(
    icon: ImageVector,
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TintChip(icon, TintRole.NEUTRAL_SUBTLE)
            Spacer(Modifier.width(8.dp))
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
            Spacer(Modifier.weight(1f))
            trailing?.invoke()
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** 许可证卡：一行 SPDX 标识（`MIT`）；没有许可证时显示「无」。 */
@Composable
private fun LicenseCard(license: String?) {
    SectionCard(BranchbaseIcons.Outlined.Balance, browseText(BrowseOwnedKey.LABEL_LICENSE)) {
        Text(
            text = license ?: browseText(BrowseOwnedKey.LABEL_NONE_VALUE),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (license != null) Primer.Blue500 else Primer.TextTertiary,
        )
    }
}

/**
 * 贡献者卡里**最多列几个**。
 *
 * 卡是一次性组合的（一个列表 item），不像改造前那样一行一个懒 item ——
 * 100 个贡献者会在一帧里排完。取 5 是「一屏能看见的数量」，多出来的走卡底的「查看全部」，
 * 那个入口开的是独立全屏页（同样是浮层卡列表）。
 */
private const val CONTRIBUTORS_PREVIEW = 5

/** 贡献者卡：前 5 位 + 卡底「共 N 位 · 查看全部」，整行可点。 */
@Composable
private fun ContributorsCard(
    contributors: List<Contributor>,
    loading: Boolean,
    onOpenAll: () -> Unit,
    avatar: @Composable (url: String?, login: String, size: Dp) -> Unit,
) {
    SectionCard(BranchbaseIcons.Outlined.People, browseText(BrowseTextKey.LABEL_CONTRIBUTORS)) {
        when {
            loading -> SectionLoading(browseText(BrowseOwnedKey.STATE_LOADING_CONTRIBUTORS))
            contributors.isEmpty() -> EmptyHint(browseText(BrowseTextKey.STATE_NO_CONTRIBUTORS))
            else -> {
                contributors.take(CONTRIBUTORS_PREVIEW).forEach { ContributorRow(it, avatar) }
                if (contributors.size > CONTRIBUTORS_PREVIEW) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenAll)
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            browseText(BrowseOwnedKey.LABEL_CONTRIBUTORS_TOTAL, contributors.size.toString()),
                            fontSize = 11.5.sp,
                            color = Primer.TextTertiary,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            browseText(BrowseOwnedKey.ACTION_VIEW_ALL),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Primer.Blue500,
                        )
                        Text("›", fontSize = 13.sp, color = Primer.Blue500)
                    }
                }
            }
        }
    }
}

@Composable
private fun ContributorRow(
    c: Contributor,
    avatar: @Composable (url: String?, login: String, size: Dp) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 用壳注入的头像组件而不是 Coil 的异步图：前者**首帧同步直出**进程内已解码的位图
        // （24 条 LRU），后者每次重建都要重放一遍「蓝底 → 真图」。贡献者一屏十来个，
        // 那串 pop-in 正是「参与者列表渲染有点慢」的观感来源。
        avatar(c.avatarUrl, c.login, 24.dp)
        Spacer(Modifier.width(9.dp))
        Text(
            c.login,
            fontSize = 13.sp,
            color = Primer.Blue500,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            browseTextPlural(BrowsePluralKey.LABEL_COMMIT_COUNT, c.commits.toInt(), c.commits),
            fontSize = 11.5.sp,
            color = Primer.TextTertiary,
        )
    }
}

/**
 * 语言卡的图例里**默认列几条**。
 *
 * 比例条始终画完整的语言构成；图例默认只列前 5 条，其余的收在卡底那一行后面 ——
 * 点一下原地展开（与贡献者卡「查看全部」进独立全屏页不同：语言条目短、没有分页，
 * 展开后仍在这张卡里读完）。
 */
private const val LANGUAGES_PREVIEW = 5

/** 语言卡：比例条 + 图例（数据到位之前显示分区加载态）。 */
@Composable
private fun LanguagesCard(langs: List<LanguageStat>, loading: Boolean) {
    SectionCard(BranchbaseIcons.Outlined.Code, browseText(BrowseOwnedKey.LABEL_LANGUAGES)) {
        when {
            loading -> SectionLoading(browseText(BrowseOwnedKey.STATE_LOADING_LANGUAGES))
            else -> LanguageSection(langs)
        }
    }
}

@Composable
private fun LanguageSection(langs: List<LanguageStat>) {
    if (langs.isEmpty()) {
        EmptyHint(browseText(BrowseOwnedKey.STATE_NO_LANGUAGE_DATA))
        return
    }
    // 展开态只活在这一次组合里：卡被列表回收再挂回来就回到默认的 5 条
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        // 比例条（占比 >= 0.5% 的语言才显示色块）
        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
            langs.filter { it.percent >= 0.5 }.forEach { lang ->
                Box(
                    Modifier
                        .weight((lang.percent * 1000).toInt().coerceAtLeast(1).toFloat())
                        .fillMaxSize()
                        .background(LanguageColors.of(lang.name)),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // 图例：默认前 5 条，其余的在卡底那一行后面原地展开
        langs.take(LANGUAGES_PREVIEW).forEach { LanguageRow(it) }
        AnimatedVisibility(visible = expanded, enter = revealEnter(), exit = revealExit()) {
            Column(Modifier.fillMaxWidth()) {
                langs.drop(LANGUAGES_PREVIEW).forEach { LanguageRow(it) }
            }
        }
        if (langs.size > LANGUAGES_PREVIEW) {
            LanguagesToggleRow(
                total = langs.size,
                expanded = expanded,
                onToggle = { expanded = !expanded },
            )
        }
    }
}

/** 图例行：色点 + 语言名 + 占比。 */
@Composable
private fun LanguageRow(lang: LanguageStat) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(LanguageColors.of(lang.name)))
        Spacer(Modifier.width(8.dp))
        Text(lang.name, fontSize = 12.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
        Text(
            text = String.format("%.2f%%", lang.percent),
            fontSize = 12.sp,
            color = Primer.TextTertiary,
        )
    }
}

/**
 * 语言卡底那一行：「共 N 种 · 展开 / 收起」，整行可点。
 *
 * 形状与贡献者卡底那一行同款（左计数、右动作），区别只在动作本身：
 * 这里不进新页面，箭头转 180°、多出来的条目在原地纵向展开。
 */
@Composable
private fun LanguagesToggleRow(total: Int, expanded: Boolean, onToggle: () -> Unit) {
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(ElementMotion.ICON_MS),
        label = "languages-chevron",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            browseText(BrowseOwnedKey.LABEL_LANGUAGES_TOTAL, total.toString()),
            fontSize = 11.5.sp,
            color = Primer.TextTertiary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            browseText(if (expanded) BrowseTextKey.ACTION_COLLAPSE else BrowseTextKey.ACTION_EXPAND),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Primer.Blue500,
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            BranchbaseIcons.Filled.ExpandMore,
            contentDescription = null,
            tint = Primer.Blue500,
            modifier = Modifier.size(14.dp).rotate(chevron),
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 12.5.sp, color = Primer.TextTertiary)
    }
}

/** 分区加载态：该块数据仍在回源，避免误显示「暂无…」。 */
@Composable
private fun SectionLoading(text: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            color = Primer.Blue500,
            strokeWidth = 2.dp,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 12.sp, color = Primer.TextTertiary)
    }
}

@Composable
private fun ErrorState(message: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(browseText(BrowseTextKey.ERROR_LOAD_FAILED), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(message, fontSize = 12.sp, color = Primer.TextTertiary)
    }
}

/** 计数显示：1000 起折成 `1.0k`（与首页 / 搜索页的同款口径）。 */
internal fun formatCount(n: Long): String = when {
    n >= 1000 -> "%.1fk".format(n / 1000.0)
    else -> n.toString()
}
