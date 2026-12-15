package com.branchbase.ui.repository

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.uikit.TrackSegment
import com.branchbase.uikit.TrackSwitchCard
import com.branchbase.uikit.icons.BranchbaseIcons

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
 * Markdown 预览正文：把 [parseMarkdownBlocks] 的结果按块喂进 `LazyColumn`。
 *
 * 与 Issue 评论的 [MarkdownBody] 是同一套块渲染（[MarkdownBlock]），区别只在容器：
 * 评论正文短，一列画完；README 可能很长，按块懒加载才只组合看得见的那些。
 *
 * [linkBase] 的 `basePath` 由调用方给成**这个文件所在的目录**，相对链接才落到对的地方。
 */
@Composable
fun FileViewerMarkdownBody(
    source: String,
    linkBase: MarkdownLinkBase?,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val blocks = remember(source) { parseMarkdownBlocks(source) }
    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(blocks, key = { index, _ -> index }) { index, block ->
            Box(Modifier.padding(horizontal = 16.dp)) {
                MarkdownBlock(
                    block = block,
                    index = index,
                    linkBase = linkBase,
                    onLinkClick = onLinkClick,
                )
            }
        }
    }
}

/**
 * 纯文本只读正文：**比例字体 + 自动换行 + 不带行号**（versionCode 602）。
 *
 * 与代码视图的差别是看得见的：代码是「等宽 + 行号 + 横向滚动」的灰面，这里是白底上的一段正文。
 * 字号与行高（14sp / 22sp）同编辑态的纯文本排版（`EditorAppearance.PLAIN`）一致，
 * 切换「查看 ↔ 编辑」时字与行不跳。
 *
 * 源码的每一行是一段 [Text]（空行也占一行高），按行懒加载。
 */
@Composable
fun FileViewerPlainBody(
    content: String,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val lines = remember(content) { content.lines() }
    LazyColumn(modifier, contentPadding = contentPadding) {
        itemsIndexed(lines) { _, text ->
            Text(
                text = text.ifEmpty { " " },
                color = Primer.TextPrimary,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
    }
}
