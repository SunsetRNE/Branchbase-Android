package com.branchbase.ui.repository

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.uikit.TrackSegment
import com.branchbase.uikit.TrackSwitchCard
import com.branchbase.uikit.icons.BranchbaseIcons
import kotlin.math.ceil

/**
 * 文件页的视图轨道：Markdown 预览 / 代码 / 纯文本（versionCode 601）。
 *
 * ## 两条轴
 *
 * 轨道只管「怎么看」，编辑 / 保存只管「能不能改」—— 互不干扰：编辑态下切到 Markdown 就是
 * **预览当前草稿**，切回代码光标与撤销历史还在。轨道自己不会因为进出编辑态而改段，
 * 只有一处例外：按「编辑」时若正停在 Markdown，落到代码（预览里没有能打字的地方）。
 *
 * ## 段数按文件类型
 *
 * 只有 `.md` / `.markdown` 给三段；其余文件两段 —— 在 `.kt` 上点 Markdown 只能显示原文，
 * 等于一段点了没反应的分段，比少一段更糟。
 */
enum class FileViewMode { MARKDOWN, CODE, PLAIN }

/** 这个路径给哪几段（纯函数：轨道有几段只由扩展名决定）。 */
fun fileViewModes(path: String): List<FileViewMode> =
    if (isMarkdownPath(path)) {
        listOf(FileViewMode.MARKDOWN, FileViewMode.CODE, FileViewMode.PLAIN)
    } else {
        listOf(FileViewMode.CODE, FileViewMode.PLAIN)
    }

private fun isMarkdownPath(path: String): Boolean {
    // 只看最后一个点之后的那一段：`docs/v1.2/README` 的「扩展名」不是 `2/README`
    val ext = path.substringAfterLast('.', "").lowercase()
    return ext == "md" || ext == "markdown"
}

/**
 * 视图轨道卡：灰底轨道 + 滑动的白胶囊，每段一枚图标牌 + 文案。
 *
 * 摆法与热门仓库面板的周期轨道同一套（顶栏下面单独一行、左对齐）—— 顶栏已经有返回卡、
 * 文件名卡与编辑 / 保存，三段带图标和「Markdown」这个词塞不进右上角。
 */
@Composable
fun FileViewModeTrack(
    modes: List<FileViewMode>,
    selected: FileViewMode,
    onSelect: (FileViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) {
        TrackSwitchCard(
            segments = modes.map { TrackSegment(label = stringResource(it.labelRes()), icon = it.icon()) },
            selectedIndex = modes.indexOf(selected).coerceAtLeast(0),
            onSelect = { onSelect(modes[it]) },
        )
    }
}

private fun FileViewMode.labelRes(): Int = when (this) {
    FileViewMode.MARKDOWN -> R.string.view_mode_markdown
    FileViewMode.CODE -> R.string.view_mode_code
    FileViewMode.PLAIN -> R.string.view_mode_plain_text
}

private fun FileViewMode.icon(): ImageVector = when (this) {
    FileViewMode.MARKDOWN -> BranchbaseIcons.Filled.Description
    FileViewMode.CODE -> BranchbaseIcons.Filled.Code
    FileViewMode.PLAIN -> BranchbaseIcons.Filled.Article
}

/**
 * 纯文本只读正文：**比例字体 + 自动换行 + 不带行号**（versionCode 602）。
 *
 * 与代码视图的差别是看得见的：代码是「等宽 + 行号 + 横向滚动」的灰面，这里是白底上的一段正文。
 * 字号与行高（14sp / 22sp）同编辑态的纯文本排版（`EditorAppearance.PLAIN`）一致，
 * 切换「查看 ↔ 编辑」时字与行不跳。
 *
 * 源码的每一行是一段 [Text]（空行也占一行高），按行懒加载。
 *
 * 列表项与引用的**续行缩进到标记之后**（607，悬挂缩进）：`- 基线见 …` 折行后，续行与下一条列表项
 * 左边对齐，条目边界认不出来；缩进后一眼能看出哪几行是同一条。文本内容一个字符都不改。
 *
 * @param state 滚动状态由页面持有：切到别的视图再切回来还在原处（606）。
 */
@Composable
fun FileViewerPlainBody(
    content: String,
    modifier: Modifier = Modifier,
    contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp),
    state: LazyListState = rememberLazyListState(),
) {
    val lines = remember(content) { content.lines() }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 与下面 Text 同一套字号行高（连同主题给的字体），量出来的标记宽度才和画出来的一致
    val textStyle = LocalTextStyle.current.merge(TextStyle(fontSize = 14.sp, lineHeight = 22.sp))
    LazyColumn(modifier, state = state, contentPadding = contentPadding) {
        itemsIndexed(lines) { _, text ->
            val prefix = remember(text) { hangingPrefix(text) }
            // 缩进量是 sp：量出来的像素宽度按当前密度换回 sp，布局时再乘回去，字号放大时两边一起走
            val restIndent = remember(prefix) {
                if (prefix.isEmpty()) 0.sp else with(density) { measurer.measure(AnnotatedString(prefix), style = textStyle).size.width.toSp() }
            }
            Text(
                text = text.ifEmpty { " " },
                color = Primer.TextPrimary,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                style = TextStyle(textIndent = TextIndent(firstLine = 0.sp, restLine = restIndent)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
    }
}

private val HANGING_PREFIX_RE = Regex("""^[ \t]*(?:>[ \t]?)*(?:(?:[-*+]|\d{1,9}[.)])[ \t]+(?:\[[ xX]][ \t]+)?)?""")

/**
 * 这一行开头的「标记」部分：缩进 + 引用符号 + 列表符号（+ 任务勾选框）。
 *
 * 纯文本视图里，续行缩进到它之后（悬挂缩进，607）。它**不是** Markdown 解析器：只认行首的标记，
 * 围栏里的 `- foo` 也会被当成列表项 —— 纯文本视图里这样反而好读。不是这类行返回空串（不缩进）。
 */
internal fun hangingPrefix(line: String): String = HANGING_PREFIX_RE.find(line)?.value.orEmpty()

/**
 * 一次「打开文件页」的落点（versionCode 606）：看哪一段、从第几行看起。
 *
 * 预览里跳到另一个文件再返回（605 的后退栈）时照它恢复 —— 网页端后退也是回到原来那一页、原来那个位置。
 * [viewMode] 为 `null` = 按文件类型给默认段；[line] 是 0 起的行号。
 */
data class FileVisit(
    val path: String,
    val lines: String?,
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
