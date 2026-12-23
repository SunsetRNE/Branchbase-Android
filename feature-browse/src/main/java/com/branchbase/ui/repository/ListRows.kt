package com.branchbase.ui.repository

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import com.branchbase.browse.BrowseKey
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.theme.LanguageColors
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.bubbleEnter
import com.branchbase.uikit.theme.bubbleExit
import com.branchbase.uikit.theme.cardShadow

/**
 * 仓库列表页的**行 / 卡级只读渲染**（versionCode 458 / B6b）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给一条数据就能画出来」的那一半：整屏转圈与空态、失败卡上的出路按钮、
 * 文件树的目录行 / 「上一层」行 / 路径条、议题 / PR / 提交 / 工作流 / 发布 / 用户 / 复刻
 * 七种行，以及它们用到的纯函数（`stateLabelKeyOrNull`）。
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

// ── 代码（文件树）：对齐 GitHub 网页端的表格排版（2026-12-21） ──

/** 「上一层」行的 key：与文件名不可能撞（文件名里不会有 NUL） */
const val PARENT_ROW_KEY = "\u0000up"

/**
 * 「上一层」在列表里的**名字**：文件管理器那一套 `..`（不是再画一个只在这里出现的上箭头）。
 * 它在这一列里长得就像一枚目录项，用户不用先认图标；屏幕阅读器走 a11y 标签
 * `nav_up_one_level`（上一层 / Up one level），不会念成「点 点」。
 */
private const val PARENT_ENTRY_NAME = ".."

/** 表格左右两条竖线离屏幕边缘的距离。 */
private val TreeBoxInset = 16.dp

/** 行高（不含 1dp 分隔线）。 */
private val TreeRowHeight = 40.dp

/** 单元格左右内边距（竖线到内容）。 */
private val TreeCellPadding = 16.dp

/**
 * 目录图标：Material 的实心文件夹。
 *
 * 它的墨迹只占 24 网格里的 20×16，按截图里目录图标与文件图标一样大来取 18dp。
 */
private val TreeFolderIconSize = 18.dp

/** 文件图标：线性文档，墨迹占满 16 网格，16dp。 */
private val TreeFileIconSize = 16.dp

/** 图标与名字之间的间距。 */
private val TreeNameGap = 10.dp

/** 名字与右列时间之间的最小间距。 */
private val TreeMetaGap = 12.dp

/**
 * 表格的一行：左右各一条竖线 + 底下一条分隔线（1dp，[Primer.TreeDivider]）。
 *
 * 线画在每一行自己身上而不是外层容器：列表有多长表格就有多长，加载态 / 空态下不会留一个
 * 通到屏幕底部的空框。[topLine] 给表格的第一行（路径条）补上顶边。
 */
@Composable
private fun Modifier.treeRow(topLine: Boolean = false): Modifier {
    val color = Primer.TreeDivider
    return this.drawBehind {
        val stroke = 1.dp.toPx()
        val x0 = TreeBoxInset.toPx()
        val x1 = size.width - x0
        val y1 = size.height
        drawLine(color, Offset(x0, 0f), Offset(x0, y1), stroke)
        drawLine(color, Offset(x1, 0f), Offset(x1, y1), stroke)
        drawLine(color, Offset(x0, y1), Offset(x1, y1), stroke)
        if (topLine) drawLine(color, Offset(x0, 0f), Offset(x1, 0f), stroke)
    }
}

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
            .treeRow()
            .clickable { onClick() }
            .height(TreeRowHeight)
            .padding(horizontal = TreeBoxInset + TreeCellPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            BranchbaseIcons.Filled.Folder,
            contentDescription = browseText(BrowseOwnedKey.NAV_UP_ONE_LEVEL),
            tint = Primer.TreeFolder,
            modifier = Modifier.size(TreeFolderIconSize),
        )
        Spacer(Modifier.width(TreeNameGap))
        Text(PARENT_ENTRY_NAME, fontSize = 14.sp, color = Primer.TextPrimary)
    }
}

/**
 * 代码页的路径条：左边是**可编辑的路径**，右边是列表匹配档位（倒金字塔）。
 *
 * 2026-12-21 起对齐 GitHub 网页端的文件列表：它是这张表格的**第一行** —— 平铺，没有卡面、描边与阴影，
 * 顶边 + 左右竖线 + 底下一条分隔线（[treeRow]），筛选入口是一枚裸图标。它同时是「我要找什么」的入口：
 * 聚焦后直接打字，路径按 `/` 分段逐段解析 —— 唯一命中的目录自动逐级下钻，停在某一段时列表只留匹配的条目。
 * 离开输入框时文本回到当前路径（由调用方在 [onFocusChange] 里同步）。
 *
 * 「文件即路径」：整条输入零命中时它就是一条**全新路径**，此时输入框最右边出现「创建」
 * （[onCreate] 非空才画）。有匹配、或只打到目录时不画 —— 判定在壳里（`newPathOf`）。
 *
 * 文本与档位都由调用方持有：这个条只负责画与转发，解析与取数在壳里。
 */
@Composable
fun PathFilterBar(
    text: String,
    onTextChange: (String) -> Unit,
    mode: PathMatchMode,
    onModeChange: (PathMatchMode) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    /** 零命中时在输入框最右边画「创建」；`null` = 不画（没有可创建的全新路径）。 */
    onCreate: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // 弹窗的显隐走 MutableTransitionState（与底栏「更多」气泡同一套）：收起动画播完才卸载，
    // 卸载后不留一个透明窗口吃点击。
    val popupState = remember { MutableTransitionState(false) }
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    Row(
        modifier
            .fillMaxWidth()
            // 与页面同色、不透明：它压在列表上面（zIndex + offset），不让内容从它背后透出来。
            // 必须在 treeRow **之前**：背景会盖掉它后面画的东西 —— 写在后面时左右两条竖线整条消失、
            // 上下两条横线只剩半根（2026-12-21 真机第一版就是这样，表格在检索框这一行没封口）。
            .background(Primer.BackgroundPrimary)
            .treeRow(topLine = true)
            .height(TreeRowHeight)
            .padding(horizontal = TreeBoxInset + TreeCellPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = text,
            onValueChange = onTextChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 14.sp, color = Primer.TextPrimary),
            cursorBrush = SolidColor(Primer.Blue500),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { onFocusChange(it.isFocused) },
            // 「创建」长在输入框**里面**的最右边：它属于这条路径，不与右端的档位牌抢位置
            decorationBox = { inner ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { inner() }
                    if (onCreate != null) {
                        // 裸图标 + 6dp 垫：与右端的筛选入口同一形状、同一行高
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { onCreate() }
                                .padding(6.dp),
                        ) {
                            Icon(
                                BranchbaseIcons.Filled.Add,
                                contentDescription = browseText(BrowseOwnedKey.LABEL_CREATE_PATH),
                                tint = Primer.Blue500,
                                modifier = Modifier.size(TreeFileIconSize),
                            )
                        }
                    }
                }
            },
        )
        Spacer(Modifier.width(TreeMetaGap))
        Box {
            // 16dp 图标 + 6dp 垫：28dp 的点按区放在 40dp 的行里，不另起大按钮
            Box(
                Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .clickable { popupState.targetState = true }
                    .padding(6.dp),
            ) {
                Icon(
                    BranchbaseIcons.Filled.FilterList,
                    contentDescription = browseText(BrowseOwnedKey.LABEL_PATH_MATCH_MODE),
                    tint = Primer.TreeMuted,
                    modifier = Modifier.size(TreeFileIconSize),
                )
            }
            if (popupState.currentState || popupState.targetState) {
                // 弹窗贴着倒金字塔**下方、右对齐**；缩放原点取右上角 —— 看起来是从这枚牌里冒出来的。
                Popup(
                    alignment = Alignment.TopEnd,
                    offset = IntOffset(0, with(density) { MENU_ANCHOR_HEIGHT.roundToPx() }),
                    onDismissRequest = { popupState.targetState = false },
                    properties = PopupProperties(focusable = true),
                ) {
                    // 外层 Column：给 AnimatedVisibility 一个明确的 ColumnScope 接收者
                    // （弹窗内容本身在 Row 里，直接调会解析到 RowScope 的重载而编不过）。
                    Column {
                        AnimatedVisibility(
                            visibleState = popupState,
                            enter = bubbleEnter(TransformOrigin(1f, 0f)),
                            exit = bubbleExit(TransformOrigin(1f, 0f)),
                        ) {
                            // **没有整块白底**：每一行是一枚独立的小浮层卡，行间留白就是阴影的呼吸位
                            // （与侧轨「更多」浮层同一套口径）。
                            Column(
                                Modifier
                                    .padding(MENU_SHADOW_ROOM)
                                    .widthIn(min = MENU_MIN_WIDTH, max = MENU_MAX_WIDTH),
                                verticalArrangement = Arrangement.spacedBy(MENU_ROW_GAP),
                            ) {
                                PathMatchMode.entries.forEach { option ->
                                    MatchModeRow(
                                        label = browseText(matchModeLabelKey(option)),
                                        icon = matchModeIcon(option),
                                        tone = matchModeTone(option),
                                        selected = option == mode,
                                        onClick = {
                                            popupState.targetState = false
                                            onModeChange(option)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── 档位弹窗：每一行一枚独立小浮层卡（没有整块白底）—— 参数与侧轨「更多」浮层同档 ──

/** 行的形状：卡片圆角 12dp。 */
private val MenuRowShape = RoundedCornerShape(12.dp)

/** 每行的高：与侧轨的格高同档（40dp）。 */
private val MENU_ROW_HEIGHT = 40.dp

/** 行与行之间的留白（每行各自投影，留白就是阴影的呼吸位）。 */
private val MENU_ROW_GAP = 4.dp

/** 行内左 / 右内边距、图标牌与文字的间距。 */
private val MENU_ROW_PAD_START = 8.dp
private val MENU_ROW_PAD_END = 14.dp
private val MENU_ROW_ICON_GAP = 10.dp

/** 图标牌：与侧轨那一枚一样大（28dp / 9dp 圆角 / 16dp 图标）。 */
private val MENU_CHIP_SIZE = 28.dp
private val MENU_CHIP_CORNER = 9.dp
private val MENU_CHIP_ICON_SIZE = 16.dp

/** 行内文字（与设置行同档：14sp）。 */
private val MENU_TEXT_SIZE = 14.sp

/** 浮层宽度：内容撑开（各行等宽），夹在两档之间 —— 译文更长时省略，不许把路径条挤出去。 */
private val MENU_MIN_WIDTH = 120.dp
private val MENU_MAX_WIDTH = 280.dp

/** 弹窗外圈留给阴影的边距（弹窗窗口比内容大一圈，阴影不被裁）。 */
private val MENU_SHADOW_ROOM = 8.dp

/** 锚点（倒金字塔牌 + 3dp 垫）的高度 + 与弹窗之间 4dp 的缝：弹窗顶边落在牌的下方。 */
private val MENU_ANCHOR_HEIGHT = 32.dp

/**
 * 档位弹窗里的一行：**图标牌 + 名字**，整行是一枚独立的小浮层卡。
 *
 * 当前档位在行尾挂一枚蓝勾 —— 行本身的形状与配色三档完全一样，不靠底色区分。
 * 名字一行省略：译文比中文长时由它自己收，不去挤图标牌。
 */
@Composable
private fun MatchModeRow(
    label: String,
    icon: ImageVector,
    tone: TintRole,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(MENU_ROW_HEIGHT)
            .cardShadow(CardShadowLevel.Float, MenuRowShape)
            .background(Primer.BackgroundPrimary, MenuRowShape)
            .border(1.dp, Primer.Border, MenuRowShape)
            .clickable(onClick = onClick)
            .padding(start = MENU_ROW_PAD_START, end = MENU_ROW_PAD_END),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(
            icon,
            tone,
            size = MENU_CHIP_SIZE,
            corner = MENU_CHIP_CORNER,
            iconSize = MENU_CHIP_ICON_SIZE,
        )
        Spacer(Modifier.width(MENU_ROW_ICON_GAP))
        Text(
            label,
            fontSize = MENU_TEXT_SIZE,
            color = Primer.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                BranchbaseIcons.Filled.Check,
                contentDescription = null,
                tint = Primer.Blue500,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** 档位 → 图标（只用现有图标集，不新造图形）。 */
private fun matchModeIcon(mode: PathMatchMode): ImageVector = when (mode) {
    PathMatchMode.STRICT -> BranchbaseIcons.Filled.Checklist
    PathMatchMode.IGNORE_CASE -> BranchbaseIcons.Filled.Language
    PathMatchMode.ROUGH -> BranchbaseIcons.Filled.Tune
}

/** 档位 → 图标牌的角色色（一屏三枚，与侧轨「更多」同一档配色）。 */
private fun matchModeTone(mode: PathMatchMode): TintRole = when (mode) {
    PathMatchMode.STRICT -> TintRole.ACCENT
    PathMatchMode.IGNORE_CASE -> TintRole.DONE
    PathMatchMode.ROUGH -> TintRole.NEUTRAL
}

/** 档位 → 展示名（模块独占键：这三句只在路径条里出现）。 */
private fun matchModeLabelKey(mode: PathMatchMode): BrowseOwnedKey = when (mode) {
    PathMatchMode.STRICT -> BrowseOwnedKey.PATH_MATCH_STRICT
    PathMatchMode.IGNORE_CASE -> BrowseOwnedKey.PATH_MATCH_IGNORE_CASE
    PathMatchMode.ROUGH -> BrowseOwnedKey.PATH_MATCH_ROUGH
}

/**
 * 代码浏览的文件 / 目录行：对齐 GitHub 网页端的文件列表（2026-12-21）。
 *
 * 平铺的表格行：没有卡面、没有阴影，行间一条 1dp 分隔线，表格左右各一条竖线（[treeRow]）。
 * 行高 40dp；图标是裸图标 —— 目录 = 蓝色实心文件夹（[Primer.TreeFolder]），文件 = 灰色线性文档
 * （[Primer.TreeMuted]），颜色只用来分「能进去 / 是文件」；名字 14sp、单行省略；
 * 右列是最后一次提交的时间（[updatedAtMs] 为 0 = 还不知道，留空）。
 */
@Composable
fun FileTreeRow(item: FileTreeItem, updatedAtMs: Long, onClick: () -> Unit) {
    val isDir = item.type == "dir"
    Row(
        Modifier
            .fillMaxWidth()
            .treeRow()
            .clickable { onClick() }
            .height(TreeRowHeight)
            .padding(horizontal = TreeBoxInset + TreeCellPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (isDir) BranchbaseIcons.Filled.Folder else TreeFileIcon,
            contentDescription = null,
            tint = if (isDir) Primer.TreeFolder else Primer.TreeMuted,
            modifier = Modifier.size(if (isDir) TreeFolderIconSize else TreeFileIconSize),
        )
        Spacer(Modifier.width(TreeNameGap))
        Text(
            item.name,
            fontSize = 14.sp,
            color = Primer.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (updatedAtMs > 0L) {
            Spacer(Modifier.width(TreeMetaGap))
            Text(treeAgeText(updatedAtMs), fontSize = 14.sp, color = Primer.TreeMuted, maxLines = 1)
        }
    }
}

/**
 * 文件图标：线性（描边）的文档，右上角折一个角。
 *
 * `BranchbaseIcons` 是脚本生成的 Material 实心图标集（文件只有实心的 `InsertDriveFile`），
 * 这一枚是手绘的线性图标，不进那份清单。网格 16×16、墨迹占满（与截图里那枚等大）；
 * 颜色由调用方经 `Icon(tint = …)` 给（描边画成黑色，被 tint 整体替换）。
 */
private val TreeFileIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Branchbase.TreeFile",
        defaultWidth = 16.dp,
        defaultHeight = 16.dp,
        viewportWidth = 16f,
        viewportHeight = 16f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.25f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // 纸页：右上角折一个角，三个直角用 1 单位的小斜角收一下（配合圆角连接）
            moveTo(4f, 1f)
            lineTo(9.5f, 1f)
            lineTo(13f, 4.5f)
            lineTo(13f, 14f)
            lineTo(12f, 15f)
            lineTo(4f, 15f)
            lineTo(3f, 14f)
            lineTo(3f, 2f)
            close()
            // 折角
            moveTo(9.5f, 1f)
            lineTo(9.5f, 4.5f)
            lineTo(13f, 4.5f)
        }
    }.build()
}

// ── Issue 列表 ──

/**
 * 议题行：卡片面 + 状态图标牌（决策六）。
 *
 * 原来是一行裸文本 + 16dp 状态圆点。圆点只说「有状态」，图标牌能说「什么状态」：
 * 开启 = `ErrorOutline`（`SUCCESS` 绿）、已关闭 = `CheckCircle`（`DANGER` 红）——
 * 颜色沿用 [stateColor] 那一套（open 绿 / closed 红 / merged 紫），不另造语义。
 *
 * 标题下面多一行标签（网页版同款的小药丸，最多三枚、其余折成 `+N`）：按标签筛过之后，
 * 行里要看得出来筛中了什么。药丸的底色与字色走 [LabelChip] 自己的亮度判定。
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
            if (item.labels.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    item.labels.take(3).forEach { label ->
                        Text(
                            label.name,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = label.onColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                // 每枚最多分到剩余宽度的三分之一：名字太长省略，不把整行撑出去
                                .weight(1f, fill = false)
                                .clip(CircleShape)
                                .background(label.color)
                                .padding(horizontal = 7.dp, vertical = 1.dp),
                        )
                    }
                    if (item.labels.size > 3) {
                        Text("+${item.labels.size - 3}", fontSize = 10.5.sp, color = Primer.TextTertiary)
                    }
                }
            }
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
 * 「新建发布」入口：顶栏右端的 32dp 方块卡（与返回小卡、issue 筛选入口同一套卡面）。
 *
 * 2026-12-23 用户裁决：它从「发布 · N」标题行右侧的 30dp 圆钮**挪进顶栏**、独立成一枚方块卡。
 * 只做图标不做文字，是因为它所在的那一行就是发布页 —— 位置本身已经说明了这个加号加的是什么，
 * 再写一遍「新建发布」是重复信息。图标用 `IconPrimary`，不抢蓝色（蓝色留给页面里真正的主链接）。
 */
@Composable
fun NewReleaseButton(onClick: () -> Unit) {
    FloatingCardButton(
        onClick = onClick,
        modifier = Modifier.size(FloatCardRowHeight),
        shape = FloatCardShape,
        level = CardShadowLevel.Subtle,
        contentPadding = PaddingValues(0.dp),
    ) {
        Icon(
            BranchbaseIcons.Filled.Add,
            contentDescription = browseText(BrowseTextKey.ACTION_NEW_RELEASE),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(18.dp),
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
fun ReleaseTagChip(
    tag: String,
    modifier: Modifier = Modifier,
    /** 放不下时怎么办：发布行保持裁切（与详情页逐像素相同），标签行传 [TextOverflow.Ellipsis]。 */
    overflow: TextOverflow = TextOverflow.Clip,
) {
    Text(
        tag,
        fontSize = 11.5.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        color = Primer.Blue500,
        maxLines = 1,
        overflow = overflow,
        modifier = modifier.clip(RoundedCornerShape(6.dp))
            .background(Primer.Gray150).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/**
 * 标签行（数量卡浮窗里的「标签」视图）：标签名 + 提交 + 日期。
 *
 * 版式对着网页端的 Tags 页取三样：标签名（等宽胶囊，与发布行同一个 [ReleaseTagChip]）、
 * 短提交号、日期。网页端还有 zip / tar.gz 下载与提交说明展开，这里不做。
 *
 * @param date 已经成文的日期（相对时间）；还没取到就传 null —— 这一行先只显示提交号。
 */
@Composable
fun TagRow(tag: TagItem, date: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.Tag, TintRole.NEUTRAL)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 标签名是这一行的主角：放不下收省略号，不裁掉一半
                ReleaseTagChip(tag.name, Modifier.weight(1f, fill = false), TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                buildString {
                    append(tag.sha.take(7))
                    if (!date.isNullOrBlank()) append(" · ").append(date)
                },
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                color = Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text("›", fontSize = 15.sp, color = Primer.TextTertiary)
    }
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
