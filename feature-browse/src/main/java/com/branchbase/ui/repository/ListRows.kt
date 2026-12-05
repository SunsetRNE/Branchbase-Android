package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.branchbase.browse.BrowseKey
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.ui.TintChip
import com.branchbase.ui.cardSurface
import com.branchbase.ui.icons.BranchbaseIcons
import com.branchbase.ui.theme.LanguageColors
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.TintRole

/**
 * 仓库列表页的**行 / 卡级只读渲染**（versionCode 458 / B6b）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给一条数据就能画出来」的那一半：整屏转圈与空态、失败卡上的出路按钮、
 * 文件树的目录行 / 「上一层」行 / 面包屑（含折行）、议题 / PR / 提交 / 工作流 / 发布 / 用户 / 复刻
 * 七种行，以及它们用到的纯函数（`formatBytes` / `stateLabelKeyOrNull`）。
 *
 * 留在壳里的是**取数**（规格 §1.4：这一页是「只读写混装」，只能函数级拆）：八个列表页的会话解析、
 * 缓存直出与回源、分页请求、写权限判定、日志锚点，以及失败卡里那套「为什么打不开 + 出路」的判定
 * （它要探测令牌权限、读壳的访问提示）。壳经「数据 + 回调」把行卡接回去，调用点一行未改。
 *
 * ## 文案
 *
 * 全部走 `browseText`：四个独占键（上一层 / 附件数 / 开启 / 草稿）读模块自己的资源，
 * 其余是共享键（`:app` 的页面还在用同一句），由壳映射；相对时间走 `relativeTimeText`。
 */

/** 列表整屏转圈。 */
@Composable
fun ListLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Primer.Blue500)
    }
}

/** 列表空态（文案由调用方解析好传进来）。 */
@Composable
fun ListEmpty(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 13.sp, color = Primer.TextTertiary)
    }
}

/** 失败卡上的一个出路按钮（主按钮为实心蓝，其余描边）。 */
@Composable
fun AccessAction(label: String, primary: Boolean = false, onClick: () -> Unit) {
    val bg = if (primary) Primer.Blue500 else Color.Transparent
    val fg = if (primary) Color.White else Primer.TextSecondary
    Box(
        Modifier
            .clip(CircleShape)
            .background(bg)
            .then(
                if (primary) Modifier else Modifier.border(1.dp, Primer.Border, CircleShape),
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

/**
 * GitHub 的 `state` 字段 → **文案键**。
 *
 * 返回 `null` 表示**没有对应文案**（后端新增的状态）：调用方原样透出 `state` 本身，
 * 不吞掉也不猜。返回键而不是资源 ID，是为了让模块不碰壳的资源；四个状态里
 * 「开启 / 草稿」只在模块里渲染（独占键），「已关闭 / 已合并」壳里另有调用点（共享键）。
 */
fun stateLabelKeyOrNull(state: String): BrowseKey? = when (state.lowercase()) {
    "open" -> BrowseOwnedKey.STATE_OPEN
    "closed" -> BrowseTextKey.STATE_CLOSED
    "merged" -> BrowseTextKey.STATE_MERGED
    "draft" -> BrowseOwnedKey.STATE_DRAFT
    else -> null
}

/** 同名包装：解析留给渲染层；未知状态原样透出。 */
@Composable
fun stateLabelOf(state: String): String =
    stateLabelKeyOrNull(state)?.let { browseText(it) } ?: state

// ── 代码（文件树，两级导航） ──

/** 「上一层」行的 key：与文件名不可能撞（文件名里不会有 NUL） */
const val PARENT_ROW_KEY = "\u0000up"

/**
 * 「上一层」在列表里的**名字**：文件管理器那一套 `..`（不是再画一个只在这里出现的上箭头）。
 * 它在这一列里长得就像一枚目录项，用户不用先认图标；屏幕阅读器走 a11y 标签
 * `nav_up_one_level`（上一层 / Up one level），不会念成「点 点」。
 */
private const val PARENT_ENTRY_NAME = ".."

/**
 * 目录里的第一行：返回上一层文件夹。
 *
 * 长得就是一枚**目录项**：[FileTreeRow] 的文件夹图标 + `..`（同高同边距、整行可点）。
 * 这是文件管理器几十年的老约定（Windows 资源管理器 / Finder / `ls -a` 都有这一行），
 * 比「一个新图标 + 一句文案」更省一次学习 —— 用户看到 `..` 就知道是上一层，不用先认出那个箭头。
 * 文案不写「上一层」是因为这一列里其余行都是**名字**，混进一句说明会打断扫读；
 * 可读性交给 a11y 标签（`nav_up_one_level`）。
 */
@Composable
fun ParentFolderRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(
            BranchbaseIcons.Filled.Folder,
            TintRole.NEUTRAL,
            contentDescription = browseText(BrowseOwnedKey.NAV_UP_ONE_LEVEL),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            PARENT_ENTRY_NAME,
            fontSize = 13.sp,
            color = Primer.TextSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun BreadcrumbBar(path: String, onNavigate: (String) -> Unit) {
    // 仓库名不进面包屑：顶栏已经写着 `owner/repo`，路径这一行只画目录链（根 = `/`）
    val layers = remember(path) { breadcrumbLayers(path) }
    // 1.4.79：路径行本身也做成卡片（与下面每一行同形：16dp 外距 + 12dp 内边距 + 12dp 圆角 + 4dp 阴影），
    // 于是「我在哪」与「这里有什么」读成同一列，而不是一行飘在列表上方的裸文字。
    // 竖向 7dp 让它的高度与 22dp 图标牌的行对齐（约 32dp）。
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .cardSurface()
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        CrumbFlow(layers = layers, onNavigate = onNavigate, modifier = Modifier.fillMaxWidth())
    }
}

/** 折行处那枚「…」：它不是文案（不进资源表、不翻译），也不会和任何一段目录名重名 */
private const val CRUMB_ELLIPSIS = "…"

/** 「…」与它前面那层之间的间距 —— 路径里本来就是紧挨着的斜杠，不给间距会读成目录名的一部分 */
private val CRUMB_ELLIPSIS_GAP = 3.dp

private val CRUMB_FONT_SIZE = 12.5.sp

/**
 * 面包屑本体：**整层**折行，折行处行尾挂 `…`，下一行接着往下显示。
 *
 * 为什么不用 `Row`：`Row` 不换行也不报错，路径一长每个 `Text` 都被压成最窄的列，
 * 于是 `Branchbase` 会竖着排成 `bra/nch/bas/e`（用户 2026-09-27 真机截图）；
 * 也不用 `FlowRow`：它能换行，但没法在**被换上去的那一层之前**补一枚 `…`，
 * 用户就看不出「上一行还剩着、这是接着排的」。
 *
 * 这里用 [Layout] 自己量、自己摆：宽度由 Compose 量（跟字体缩放走），
 * 「哪一层落在第几行」（[wrapCrumbs]）与「摆哪些子项、行尾用哪枚 `…`」（[crumbRows]）
 * 都交给纯函数（可以脱离真机单测）。
 */
@Composable
private fun CrumbFlow(layers: List<CrumbLayer>, onNavigate: (String) -> Unit, modifier: Modifier) {
    // 折行最多发生 layers.size - 1 次，所以预先备好这么多枚「…」。为什么不是共用一枚：
    // Placeable 的摆放位置只是节点上的一个字段，**摆第二次等于把它挪过去**，
    // 多行折行时就只有最后一行还留着「…」了（详见 wrapCrumbs 上方的说明）
    val breaks = (layers.size - 1).coerceAtLeast(0)
    Layout(
        modifier = modifier,
        content = {
            // 先用掉 breaks 个子项做「…」的位子：Layout 里每个子项都必须量到，所以它们**都参与测量**，
            // 但没被折行用到的位子不摆、不上屏（不摆放的子项既不画、也不进读屏、也点不到）
            repeat(breaks) {
                Text(CRUMB_ELLIPSIS, fontSize = CRUMB_FONT_SIZE, color = Primer.TextTertiary, maxLines = 1)
            }
            layers.forEach { layer ->
                layer.crumbs.forEach { crumb ->
                    // B3 起 `Crumb` 在 `:feature-browse`：Kotlin 不对**别模块**的公开属性做智能转换
                    // （属性可能带自定义 getter），所以先绑到局部 val 再判空 —— 行为与原来一致。
                    val target = crumb.target
                    Text(
                        crumb.label,
                        fontSize = CRUMB_FONT_SIZE,
                        color = when {
                            target == null -> Primer.TextTertiary
                            crumb.current -> Primer.TextPrimary
                            else -> Primer.Blue500
                        },
                        fontWeight = if (crumb.current) FontWeight.SemiBold else FontWeight.Normal,
                        // 单行：一层就是一枚不可再折的 token，绝不把目录名按字符竖排
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (target != null) {
                            Modifier.clickable { onNavigate(target) }
                        } else {
                            Modifier
                        },
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val maxPx = constraints.maxWidth
        val bounded = maxPx != Constraints.Infinity
        // 前 breaks 个子项是「…」的位子（不属于任何层）；同一层里已量过的宽度要扣掉，
        // 免得一层（如「根 + 一个超长目录名」）加起来超出整行、被父级裁掉右边
        val layerOfChild = IntArray(measurables.size) { -1 }
        val firstOfLayer = BooleanArray(measurables.size)
        run {
            var child = breaks
            layers.forEachIndexed { li, layer ->
                layer.crumbs.indices.forEach { ci ->
                    layerOfChild[child] = li
                    firstOfLayer[child] = ci == 0
                    child++
                }
            }
        }
        val placeables = ArrayList<Placeable>(measurables.size)
        val layerWidths = FloatArray(layers.size)
        var consumed = 0
        measurables.forEachIndexed { i, measurable ->
            if (i < breaks) {
                placeables += measurable.measure(Constraints(maxWidth = maxPx))
            } else {
                if (firstOfLayer[i]) consumed = 0
                val room = if (bounded) (maxPx - consumed).coerceAtLeast(0) else Constraints.Infinity
                val p = measurable.measure(Constraints(maxWidth = room))
                placeables += p
                consumed += p.width
                layerWidths[layerOfChild[i]] = consumed.toFloat()
            }
        }

        val gapPx = CRUMB_ELLIPSIS_GAP.roundToPx()
        // 只有一层时折不了行，也就不需要给「…」留宽度（此时一枚位子都没有）
        val ellipsisWidth = if (breaks > 0) (placeables[0].width + gapPx).toFloat() else 0f
        val lines = if (bounded) {
            wrapCrumbs(layerWidths.toList(), ellipsisWidth, maxPx.toFloat())
        } else {
            listOf(CrumbLine(0, layers.size, continued = false))
        }
        // 折行方案 → 落位表：摆哪些子项、行尾用哪枚「…」。逐枚 placeable 只摆一次这件事由它保证
        val rows = crumbRows(layers.map { it.crumbs.size }, lines)
        val lineHeight = placeables.maxOfOrNull { it.height } ?: 0
        val height = lineHeight * lines.size
        // 宽度不受约束时（横向滚动里）按内容撑开；正常是 fillMaxWidth 给的定宽
        val width = if (bounded) maxPx else layerWidths.sum().toInt()

        layout(width, height) {
            var y = 0
            rows.forEach { row ->
                var x = 0
                row.children.forEach { ci ->
                    placeables[ci].place(x, y)
                    x += placeables[ci].width
                }
                row.ellipsisSlot?.let { slot ->
                    val ellipsisX = x + gapPx
                    // 一整层就比整行宽时（极长的目录名）行尾已经由框架自己裁出「…」了，
                    // 再挂一枚会叠在它上面、而且必然溢出到屏幕右边 —— 那就只留框架那一枚
                    if (!bounded || ellipsisX + placeables[slot].width <= maxPx) {
                        placeables[slot].place(ellipsisX, y)
                    }
                }
                y += lineHeight
            }
        }
    }
}

/**
 * 代码浏览的文件 / 目录行（决策十一）：卡片面 + 类型图标牌，并比其它列表**再紧一档**。
 *
 * 这一屏动辄几十行、且是"翻目录"的动作，行密度比可读性权重更高：
 * 卡片竖向外距 2dp（其它列表 3dp）、行内竖向留白 5dp（原 9dp），单行净高 32dp 左右；
 * 目录 = `Folder`（`DONE` 紫）、文件 = `InsertDriveFile`（`NEUTRAL`），
 * 颜色只用来分「能进去 / 是文件」，不做第二层编码。
 */
@Composable
fun FileTreeRow(item: FileTreeItem, onClick: () -> Unit) {
    val isDir = item.type == "dir"
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(
            if (isDir) BranchbaseIcons.Filled.Folder else BranchbaseIcons.AutoMirrored.Filled.InsertDriveFile,
            if (isDir) TintRole.DONE else TintRole.NEUTRAL,
        )
        Spacer(Modifier.width(10.dp))
        Text(item.name, fontSize = 13.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
        if (!isDir && item.size > 0) {
            Text(formatBytes(item.size), fontSize = 11.sp, color = Primer.TextTertiary)
        }
    }
}

private fun formatBytes(n: Long): String = when {
    n >= 1024 -> "%.1f KB".format(n / 1024.0)
    else -> "$n B"
}

// ── Issue 列表 ──

/**
 * 议题行：卡片面 + 状态图标牌（决策六）。
 *
 * 原来是一行裸文本 + 16dp 状态圆点。圆点只说「有状态」，图标牌能说「什么状态」：
 * 开启 = `ErrorOutline`（`SUCCESS` 绿）、已关闭 = `CheckCircle`（`DANGER` 红）——
 * 颜色沿用 [stateColor] 那一套（open 绿 / closed 红 / merged 紫），不另造语义。
 */
@Composable
fun IssueRow(item: IssueItem, onClick: () -> Unit) {
    val open = item.state == "open"
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintChip(
            if (open) BranchbaseIcons.Filled.ErrorOutline else BranchbaseIcons.Filled.CheckCircle,
            if (open) TintRole.SUCCESS else TintRole.DANGER,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, lineHeight = 18.sp)
            Spacer(Modifier.height(3.dp))
            Text("#${item.number} · ${item.author} · ${relativeTimeText(item.createdAt)}", fontSize = 11.5.sp, color = Primer.TextTertiary)
        }
    }
}

// ── PR 列表 ──

/**
 * 拉取请求行：卡片面 + 状态图标牌（决策九）。映射与 Issues 同一条规则、换 `CallSplit` 图标：
 * 开启 `SUCCESS` 绿、已关闭 `DANGER` 红、已合并 `DONE` 紫（`stateColor` 本来就这么分）。
 */
@Composable
fun PullRow(item: PullItem, onClick: () -> Unit) {
    // 已合并优先：/pulls 对已合并的 PR 返回 state=closed，不能只看 state（否则全标红）
    val role = when (item.displayState) {
        "open" -> TintRole.SUCCESS
        "merged" -> TintRole.DONE
        else -> TintRole.DANGER
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintChip(BranchbaseIcons.Filled.CallSplit, role)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, lineHeight = 18.sp)
            Spacer(Modifier.height(3.dp))
            Text("#${item.number} · ${item.author} · ${relativeTimeText(item.createdAt)}", fontSize = 11.5.sp, color = Primer.TextTertiary)
        }
    }
}

// ── 提交列表 ──

/**
 * 提交行：卡片面 + 图标牌（决策十）。
 *
 * 原来左侧是 24dp 蓝色字母圆（作者首字母）。字母圆与图标牌不是同一种语言（圆 vs 方、字母 vs 图标），
 * 而且作者名下一行就写着 —— 现在换成 `Commit` 图标（`TintRole.ACCENT`，与 More 菜单「提交」同色）。
 */
@Composable
fun CommitRow(item: CommitItem, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintChip(BranchbaseIcons.Filled.Commit, TintRole.ACCENT)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.message, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, maxLines = 2)
            Spacer(Modifier.height(3.dp))
            Text("${item.author} · ${item.sha} · ${relativeTimeText(item.date)}", fontSize = 11.5.sp, color = Primer.TextTertiary)
        }
    }
}

// ── 工作流列表 ──

/**
 * 工作流行（Actions 的**工作流列表**，不是运行记录 —— 运行记录是 `WorkflowRunRow`）。
 *
 * 1.4.77：这一层上一版漏了，真机截图里还是一片裸文本。现在与运行行同一套：
 * 卡片面 + 22dp 图标牌（启用 `ACCENT` 蓝、禁用 `NEUTRAL`），右侧仍是状态短名。
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun WorkflowRow(item: WorkflowItem, onClick: () -> Unit, onLongClick: () -> Unit = {}) {
    val active = item.state == "active"
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.PlayArrow, if (active) TintRole.ACCENT else TintRole.NEUTRAL)
        Spacer(Modifier.width(10.dp))
        Text(item.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
        Text(stateLabelOf(item.state), fontSize = 11.sp, color = Primer.TextTertiary)
    }
}

// ── 发布列表 ──

/**
 * 「新建发布」入口：30dp 圆形「+」。
 *
 * 只做图标不做文字，是因为它旁边就是「发布 · N」标题 —— 位置本身已经说明了这个加号加的是什么，
 * 再写一遍「新建发布」是重复信息。填充用中性面 `Gray150`、图标用 `IconPrimary`，
 * 不抢蓝色（蓝色留给页面里真正的主链接）。
 */
@Composable
fun NewReleaseButton(onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(Primer.Gray150).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            BranchbaseIcons.Filled.Add,
            contentDescription = browseText(BrowseTextKey.ACTION_NEW_RELEASE),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(17.dp),
        )
    }
}

/**
 * 发布条目。
 *
 * 版式对齐 GitHub 网页的 Releases 列表：**tag 是第一眼信息**（它是唯一稳定标识，
 * name 可能是空的或与 tag 重复），所以 tag 做成等宽胶囊放在最前；
 * 徽章紧挨着说明这条的性质（最新发布 / 预发布 / 草稿）；name 与元信息依次降一级。
 * 原来的版本把 name 放第一行、tag 混在灰色小字里 —— 一眼扫过去分不出哪条是哪个版本。
 */
@Composable
/**
 * 发布行：卡片面 + 语义图标牌（决策八）。
 *
 * 原来是一行裸内容 + 底部分隔线。现在换成 `cardSurface()`，卡片之间不再靠 1dp 灰线切；
 * 左侧图标牌按**发布性质**取色：草稿 `WARNING`、预发布 `ACCENT`、最新 `SUCCESS`、其余 `NEUTRAL` ——
 * 与通知列表里 Release 用 `LocalOffer` 的语义一致。
 */
fun ReleaseRow(item: ReleaseItem, isLatest: Boolean, onClick: () -> Unit) {
    val role = when {
        item.draft -> TintRole.WARNING
        item.prerelease -> TintRole.ACCENT
        isLatest -> TintRole.SUCCESS
        else -> TintRole.NEUTRAL
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.LocalOffer, role)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ReleaseTagChip(item.tag)
                if (isLatest) {
                    Spacer(Modifier.width(7.dp))
                    ReleaseChip(browseText(BrowseTextKey.LABEL_LATEST_RELEASE), Primer.SuccessTextStrong, Primer.SuccessSurface)
                }
                if (item.prerelease) {
                    Spacer(Modifier.width(7.dp))
                    ReleaseChip(browseText(BrowseTextKey.LABEL_PRERELEASE), Primer.AccentText, Primer.InfoSurfaceSoft)
                }
                if (item.draft) {
                    Spacer(Modifier.width(7.dp))
                    ReleaseChip(browseText(BrowseTextKey.LABEL_DRAFT), Primer.WarningTextStrong, Primer.WarningSurface)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                item.name,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                buildString {
                    append(relativeTimeText(item.createdAt))
                    if (item.author.isNotBlank()) append(" · ${item.author}")
                    if (item.assets.isNotEmpty()) append(browseText(BrowseOwnedKey.SUFFIX_ASSET_COUNT, item.assets.size))
                },
                fontSize = 11.5.sp,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text("›", fontSize = 15.sp, color = Primer.TextTertiary)
    }
}

/** 发布性质徽章（最新发布 / 预发布 / 草稿）。底色与文字色成对给，不写死。 */
@Composable
fun ReleaseChip(text: String, fg: Color, bg: Color) {
    Text(
        text,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        color = fg,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(bg)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/**
 * tag 胶囊（等宽）。
 *
 * 列表与详情页共用：tag 是发布唯一稳定的标识（name 可以是空的或与 tag 重复），
 * 两处必须长得一样，否则用户在列表认出的「那个 v1.2.0」到详情页就对不上了。
 */
@Composable
fun ReleaseTagChip(tag: String) {
    Text(
        tag,
        fontSize = 11.5.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        color = Primer.Blue500,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp))
            .background(Primer.Gray150).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

// ── 星标/复刻/关注列表（全屏） ──

@Composable
fun UserRow(user: UserItem) {
    Row(Modifier.fillMaxWidth().padding(12.dp, 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Primer.Blue500), contentAlignment = Alignment.Center) {
            if (user.avatarUrl != null) AsyncImage(model = user.avatarUrl, contentDescription = user.login, modifier = Modifier.size(32.dp).clip(CircleShape))
            else Text(user.login.take(1).uppercase(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Text(user.login, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.Blue500)
    }
}

@Composable
fun ForkRow(fork: ForkItem) {
    Row(Modifier.fillMaxWidth().padding(12.dp, 16.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Primer.Blue500), contentAlignment = Alignment.Center) {
            Text(fork.fullName.take(1).uppercase(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(fork.fullName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.Blue500)
            if (fork.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(fork.description, fontSize = 12.5.sp, color = Primer.TextSecondary, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fork.language?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(LanguageColors.of(it)))
                        Spacer(Modifier.width(4.dp))
                        Text(it, fontSize = 12.sp, color = Primer.TextSecondary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(BranchbaseIcons.Filled.Star, null, tint = Primer.IconSecondary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(2.dp))
                    Text(fork.stars.toString(), fontSize = 12.sp, color = Primer.TextSecondary)
                }
            }
        }
    }
}
