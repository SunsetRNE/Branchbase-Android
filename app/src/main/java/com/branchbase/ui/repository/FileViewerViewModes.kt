package com.branchbase.ui.repository

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.CardShadowLevel
import kotlin.math.ceil

/**
 * 文件页的视图段（versionCode 601 引入；741 起从视图轨道改成「更多」列表；806 起 Markdown 多一段「实时预览」；
 * 815 起按「预览 / 编辑」分成两组）。
 *
 * ## 两组（815，用户 2026-12-28 的裁决）
 *
 * 用户指出原先「实时预览 / Markdown 预览 / 代码 / 纯文本」四段平铺在一起，是把两类东西混在了一排：
 * 看渲染结果的（Markdown 预览、纯文本预览、HTML 预览）是一组，能打字的（Markdown 编辑、代码行编辑）是另一组。
 * HTML 预览（816）只给 `.html` / `.htm`：不跑脚本，联网的图片与样式照常加载（用户 2026-12-28 的裁决）。
 * 现在 [FileViewerModeSheet] 里两组各带一个小标题，段名也改成「什么 + 预览 / 编辑」。
 *
 * - **预览**都只读：Markdown 预览（WebView，图片、徽章、表格齐全，要联网）、HTML 预览（[FileViewerHtmlPreview]）、
 *   纯文本预览（编辑器只读，比例字体、自动换行）。
 * - **编辑**都能打字：Markdown 编辑是能打字的渲染态（标记收起来、光标所在的行露出源码，样式器在 `:editor`），
 *   代码行编辑是等宽 + 行号 + 语法高亮的源码。
 *
 * ## 段数按文件类型
 *
 * 只有 `.md` / `.markdown` 给 Markdown 那两段，只有 `.html` / `.htm` 多一段 HTML 预览；其余文件给纯文本预览 + 代码行编辑 ——
 * 在 `.kt` 上给一段 Markdown 只能显示原文，等于一段点了没反应的分段，比少一段更糟。
 */
enum class FileViewMode { MARKDOWN_PREVIEW, PLAIN_PREVIEW, HTML_PREVIEW, MARKDOWN_EDIT, CODE_EDIT }

/** 视图段的两组（815）：预览只读，编辑能打字。 */
enum class FileViewGroup { PREVIEW, EDIT }

/** 这一段属于哪一组。 */
val FileViewMode.group: FileViewGroup
    get() = when (this) {
        FileViewMode.MARKDOWN_PREVIEW, FileViewMode.PLAIN_PREVIEW, FileViewMode.HTML_PREVIEW -> FileViewGroup.PREVIEW
        FileViewMode.MARKDOWN_EDIT, FileViewMode.CODE_EDIT -> FileViewGroup.EDIT
    }

/** 这个路径给哪几段（纯函数：有几段只由扩展名决定）；先预览组、后编辑组。 */
fun fileViewModes(path: String): List<FileViewMode> = when {
    isMarkdownPath(path) ->
        listOf(FileViewMode.MARKDOWN_PREVIEW, FileViewMode.PLAIN_PREVIEW, FileViewMode.MARKDOWN_EDIT, FileViewMode.CODE_EDIT)
    isHtmlPath(path) ->
        listOf(FileViewMode.HTML_PREVIEW, FileViewMode.PLAIN_PREVIEW, FileViewMode.CODE_EDIT)
    else -> listOf(FileViewMode.PLAIN_PREVIEW, FileViewMode.CODE_EDIT)
}

/**
 * 打开时落在哪一段（纯函数）。
 *
 * - 新文件落「代码行编辑」：还没有原文可预览。
 * - Markdown 落「Markdown 编辑」；但它要有 Markdown 语法才画得出来 —— 设置里把 Markdown 高亮关掉了
 *   （[highlighted] 为假）就落「Markdown 预览」，不让默认那一屏变成纯文本。
 * - 其余文件落「代码行编辑」。
 */
fun defaultViewMode(modes: List<FileViewMode>, newFile: Boolean, highlighted: Boolean): FileViewMode = when {
    newFile -> FileViewMode.CODE_EDIT
    FileViewMode.MARKDOWN_EDIT in modes -> if (highlighted) FileViewMode.MARKDOWN_EDIT else FileViewMode.MARKDOWN_PREVIEW
    else -> FileViewMode.CODE_EDIT
}

private fun isMarkdownPath(path: String): Boolean {
    // 只看最后一个点之后的那一段：`docs/v1.2/README` 的「扩展名」不是 `2/README`
    val ext = path.substringAfterLast('.', "").lowercase()
    return ext == "md" || ext == "markdown"
}

private fun isHtmlPath(path: String): Boolean {
    val ext = path.substringAfterLast('.', "").lowercase()
    return ext == "html" || ext == "htm"
}

/**
 * 工具顶栏（versionCode 741）：页面最上面那一排 —— 左边是「更多」入口，右边是与它**平齐**的动作。
 *
 * 742：用户看过 741 的真机截图后改的裁决「更适合平齐」—— 741 是工具顶栏单独一排、动作在它下面，
 * 现在同一行（[trailing]）。
 *
 * 「更多」点开是三段视图的列表（[FileViewerModeSheet]）。入口沿用顶栏小卡那一套卡面
 * （32dp 行高 / 9dp 圆角 / Subtle 阴影），与全 App 的顶栏入口同一种读法。
 */
@Composable
fun FileViewerToolBar(
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    /** 右侧与「更多」同一行的动作：目录 / 撤销 / 重做 / 工具弹窗 / 保存。 */
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FloatingCardButton(
            onClick = onMore,
            modifier = Modifier.height(FloatCardRowHeight),
            shape = FloatCardShape,
            level = CardShadowLevel.Subtle,
            contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    BranchbaseIcons.Filled.MoreHoriz,
                    contentDescription = null,
                    tint = Primer.IconPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.repo_page_more), fontSize = 14.sp, color = Primer.TextPrimary)
            }
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

/**
 * 「更多」列表里的一行动作（versionCode 751 起）：图标牌 + 名称，点一下收起列表并执行。
 *
 * [enabled] 为 false 时置灰、点不动 —— 正文还没到位时，统计这类动作没有对象。
 * [checked] 为 true 时行尾是勾（830 的「只读模式」这类开关用）。
 */
data class FileViewerAction(
    val labelRes: Int,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val checked: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * 「更多」列表（versionCode 741）：这个文件给得出的每一段一行，点一行切过去并收起。
 *
 * 行沿用仓库页「更多」列表的版式（图标牌 + 文字 + 行尾一枚标记）；当前那一段行尾是勾。
 * 815 起按「预览 / 编辑」分成两组，每组一个小标题（[FileViewGroup]）。
 *
 * 751 起视图段下面可以挂动作行（[actions]）：统计、后面的搜索、重新加载、设置都从这里进。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileViewerModeSheet(
    modes: List<FileViewMode>,
    current: FileViewMode,
    onSelect: (FileViewMode) -> Unit,
    onDismiss: () -> Unit,
    actions: List<FileViewerAction> = emptyList(),
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 10.dp),
        ) {
            FileViewGroup.entries.forEach { group ->
                val inGroup = modes.filter { it.group == group }
                if (inGroup.isEmpty()) return@forEach
                Text(
                    stringResource(group.labelRes()),
                    fontSize = 12.sp,
                    color = Primer.TextSecondary,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
                )
                inGroup.forEach { mode ->
                    FileViewerModeRow(mode = mode, selected = mode == current, onSelect = { onSelect(mode) })
                }
            }
            if (actions.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = Primer.Border,
                    thickness = 1.dp,
                )
                actions.forEach { action ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .cardSurface()
                            .clickable(enabled = action.enabled) {
                                onDismiss()
                                action.onClick()
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TintChip(action.icon, TintRole.NEUTRAL)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(action.labelRes),
                            fontSize = 13.5.sp,
                            color = if (action.enabled) Primer.TextPrimary else Primer.TextTertiary,
                            modifier = Modifier.weight(1f),
                        )
                        if (action.checked) {
                            Icon(
                                BranchbaseIcons.Filled.Check,
                                contentDescription = null,
                                tint = Primer.Blue500,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 「更多」列表里的一段：图标牌 + 名称，当前那一段行尾是勾。 */
@Composable
private fun FileViewerModeRow(mode: FileViewMode, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .cardSurface()
            .clickable(onClick = onSelect)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(mode.icon(), TintRole.NEUTRAL)
        Spacer(Modifier.width(10.dp))
        Text(
            stringResource(mode.labelRes()),
            fontSize = 13.5.sp,
            color = Primer.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                BranchbaseIcons.Filled.Check,
                contentDescription = null,
                tint = Primer.Blue500,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun FileViewMode.labelRes(): Int = when (this) {
    FileViewMode.MARKDOWN_PREVIEW -> R.string.view_mode_markdown_preview
    FileViewMode.PLAIN_PREVIEW -> R.string.view_mode_plain_text_preview
    FileViewMode.HTML_PREVIEW -> R.string.view_mode_html_preview
    FileViewMode.MARKDOWN_EDIT -> R.string.view_mode_markdown_edit
    FileViewMode.CODE_EDIT -> R.string.view_mode_code_edit
}

private fun FileViewGroup.labelRes(): Int = when (this) {
    FileViewGroup.PREVIEW -> R.string.view_mode_group_preview
    FileViewGroup.EDIT -> R.string.view_mode_group_edit
}

private fun FileViewMode.icon(): ImageVector = when (this) {
    FileViewMode.MARKDOWN_PREVIEW -> BranchbaseIcons.Filled.Description
    FileViewMode.PLAIN_PREVIEW -> BranchbaseIcons.Filled.Article
    FileViewMode.HTML_PREVIEW -> BranchbaseIcons.Filled.Visibility
    FileViewMode.MARKDOWN_EDIT -> BranchbaseIcons.Filled.Edit
    FileViewMode.CODE_EDIT -> BranchbaseIcons.Filled.Code
}

/**
 * 一次「打开文件页」的落点（versionCode 606）：看哪一段、从第几行看起。
 *
 * 预览里跳到另一个文件再返回（605 的后退栈）时照它恢复 —— 网页端后退也是回到原来那一页、原来那个位置。
 * [viewMode] 为 `null` = 按文件类型给默认段；[line] 是 0 起的行号。
 */
data class FileVisit(
    val path: String,
    val viewMode: FileViewMode?,
    val line: Int,
) : java.io.Serializable

/**
 * 预览与源码之间的位置换算（versionCode 606）。
 *
 * 预览是渲染后的 HTML，源码是按行的文本，两边没有共同的坐标。这里给每一行估一个
 * 「渲染后大约占几行高」的权重，**累积权重的占比**当作位置：预览滚到 60% 处 ≈ 源码里累积权重 60% 的那一行。
 *
 * 估得很粗（标题算两行、代码块按 50 列折行、表格行算一行半、图片算一行），但切换视图只需要
 * 「差不多在同一处」；代码 ↔ 纯文本之间不走这里，它们按行号精确对齐。
 */
class FileViewAnchor private constructor(private val prefix: FloatArray) {

    /** 行数。 */
    val lineCount: Int get() = prefix.size - 1

    /** 第 [line] 行在正文里的位置（0..1）：从第 0 行到它的累积权重占比。 */
    fun fractionOfLine(line: Int): Float {
        val total = prefix[prefix.size - 1]
        if (total <= 0f) return 0f
        return prefix[line.coerceIn(0, lineCount)] / total
    }

    /** 正文滚到 [fraction]（0..1）处时，最上面大约是哪一行。 */
    fun lineAtFraction(fraction: Float): Int {
        val total = prefix[prefix.size - 1]
        if (total <= 0f || lineCount == 0) return 0
        val target = fraction.coerceIn(0f, 1f) * total
        // 最后一个「起点不超过 target」的行（权重恒为正，前缀和严格递增）。
        // 留一点容差：target 常常就是 [fractionOfLine] 刚算出来的「起点 / 总和 × 总和」，
        // 单精度下可能比真正的起点小一丝 —— 没有容差就会差一行。
        var lo = 0
        var hi = lineCount - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (prefix[mid] <= target + TOLERANCE) lo = mid else hi = mid - 1
        }
        return lo
    }

    companion object {
        private const val BLANK = 0.67f
        private const val FENCE_MARK = 0.5f
        private const val HEADING = 2f
        private const val TABLE_ROW = 1.5f
        private const val TEXT_COLUMNS_PER_ROW = 40f
        private const val CODE_COLUMNS_PER_ROW = 50f
        private const val TOLERANCE = 1e-3f
        private val HEADING_RE = Regex("^#{1,6}\\s")
        private val RULE_RE = Regex("^([-*_])(?:\\s*\\1){2,}$")

        /** 按正文算一份权重表（每行一次，不缓存 —— 只在切换视图时现算）。 */
        fun of(content: String): FileViewAnchor {
            val lines = content.lines()
            val prefix = FloatArray(lines.size + 1)
            var inFence = false
            lines.forEachIndexed { i, line ->
                val trimmed = line.trimStart()
                val isFence = trimmed.startsWith("```") || trimmed.startsWith("~~~")
                prefix[i + 1] = prefix[i] + when {
                    line.isBlank() -> BLANK
                    isFence -> FENCE_MARK
                    inFence -> rows(columnsOf(line), CODE_COLUMNS_PER_ROW)
                    HEADING_RE.containsMatchIn(trimmed) -> HEADING
                    trimmed.startsWith("|") -> TABLE_ROW
                    RULE_RE.matches(trimmed) -> 1f
                    else -> rows(columnsOf(line), TEXT_COLUMNS_PER_ROW)
                }
                if (isFence) inFence = !inFence
            }
            return FileViewAnchor(prefix)
        }

        /** 一行源码渲染后大约占几行高。 */
        private fun rows(columns: Int, perRow: Float): Float = ceil(columns / perRow).coerceAtLeast(1f)

        /** 一行大概多少列：中日韩文字与全角符号算两列，其余算一列。 */
        private fun columnsOf(line: String): Int = line.sumOf { if (it.code >= 0x2E80) 2 else 1 }
    }
}
