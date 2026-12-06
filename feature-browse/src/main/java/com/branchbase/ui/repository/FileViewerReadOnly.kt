package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.theme.CodeSyntax
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.iconTap

/**
 * 文件查看器的**只读块**（versionCode 461 / B6e）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给数据就能画出来」的那四块：结果条 [FeedbackBar]、行号锚点解析 [parseLineRange]、
 * 只读正文 [FileViewerReadOnlyBody]（转圈 / 失败文案 / 代码行列表）、顶栏 [FileViewerTopBar]。
 *
 * 留在壳里的是整页本体 —— 取数与缓存、编辑面、草稿与防抖落盘、敏感扫描、三条提交路、
 * 本地 git 工作台、13 个决策页、提交模式弹窗与返回守卫（规格 §1.4：这一页是「只读写混装」，只能函数级拆）。
 * 壳经「数据 + 回调」把只读块接回去：顶栏只收一个 `onEdit` 回调，草稿恢复检测那几步都在壳的回调里。
 *
 * ## 列表容器
 *
 * 模块用裸 `LazyColumn`（壳那个带悬浮栏清障的包装容器在 `:app` 里）；「给悬浮底栏留白」这个行为
 * 由壳算好经 [FileViewerReadOnlyBody] 的 `contentPadding` 传进来。
 *
 * ## 文案
 *
 * 只有两句：返回与编辑，都是**共享键**（`:app` 的发布页与本页的 git 气泡还在用同一句），
 * 经 `browseText` 由壳映射；这一页没有独占键。
 */

/**
 * 文件页的结果条：一次性动作的结果（成功 / 失败 / 中性说明）。
 *
 * 语气**由产生方给出的 `ok` 决定**，不按文案猜 —— 文案切成英文后 `contains("失败")` 永不成立，
 * 成功会被画成红色。点一下即收起；停留时长与自动收起由壳控制（它持有那条状态）。
 */
@Composable
fun FeedbackBar(
    text: String,
    ok: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().clickable(onClick = onDismiss),
        color = Primer.Gray900,
        shape = RoundedCornerShape(10.dp),
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(if (ok) Primer.Green500 else Primer.Red500, RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text,
                fontSize = 12.5.sp,
                // 同 `NotificationScreen` 的浮层：底是强调底，字必须成对反色。
                color = Primer.OnEmphasis,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 解析行号锚点（如 "L12-L34"、"L12"）为闭区间 [start..end]，非法返回 null。 */
private fun parseLineRange(s: String?): IntRange? {
    if (s.isNullOrBlank()) return null
    val t = s.removePrefix("L").removePrefix("l")
    if (t.isBlank()) return null
    return if (t.contains('-')) {
        val parts = t.split('-', limit = 2)
        val a = parts[0].trim().toIntOrNull() ?: return null
        val b = parts[1].trim().toIntOrNull() ?: return null
        minOf(a, b)..maxOf(a, b)
    } else {
        t.trim().toIntOrNull()?.let { it..it }
    }
}

/**
 * 只读正文：转圈 / 失败文案 / 带行号的代码行列表（高亮行由 `highlightLines` 决定）。
 *
 * [contentPadding] 由壳算好传进来 —— 「给悬浮底栏留白」读的是壳实测的栏高，模块不读它。
 */
@Composable
fun FileViewerReadOnlyBody(
    content: String,
    loading: Boolean,
    error: String?,
    highlightLines: String?,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    when {
        loading -> Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Primer.Blue500)
        }
        error != null -> Box(modifier, contentAlignment = Alignment.Center) {
            Text(error, fontSize = 13.sp, color = Primer.TextTertiary)
        }
        else -> {
            val highlightRange = remember(highlightLines) { parseLineRange(highlightLines) }
            LazyColumn(modifier, contentPadding = contentPadding) {
                itemsIndexed(content.lines()) { i, line ->
                    val lineNo = i + 1
                    val highlighted = highlightRange?.contains(lineNo) == true
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (highlighted) Modifier.background(CodeSyntax.MatchBg) else Modifier),
                    ) {
                        Text(
                            lineNo.toString(),
                            fontSize = 11.sp,
                            // 行高与正文同一条：行号列不跟着正文的 16sp 走，数字会浮在半空
                            lineHeight = 16.sp,
                            color = CodeSyntax.LineNo,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(30.dp).padding(end = 8.dp),
                        )
                        // 正文色必须跟随主题：此前是硬编码的 `#24292F`（浅色主题的取值），
                        // 深色下就成了「深灰字压深色底」，几乎读不出来。与搜索页代码块同一约定。
                        Text(
                            line.ifEmpty { " " },
                            color = Primer.TextPrimary,
                            fontSize = 12.sp,
                            // 行高显式写死（2026-11-29 行密度定版：12 / 16，与编辑态一致）
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 文件页顶栏：返回 + 文件名 + 可选的右侧操作位。
 *
 * [onEdit] 非空时右侧画「编辑」入口；编辑态由壳经 [actions] 放它自己的那一枚（`onEdit` 传 null）。
 */
@Composable
fun FileViewerTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: (() -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Primer.BackgroundPrimary)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.ArrowBack,
            contentDescription = browseText(BrowseTextKey.ACTION_BACK),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(24.dp).iconTap { onBack() },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.TextPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (onEdit != null) {
            Text(
                browseText(BrowseTextKey.ACTION_EDIT),
                fontSize = 14.sp,
                color = Primer.Blue500,
                modifier = Modifier.clickable { onEdit() },
            )
        }
        actions?.invoke()
    }
}
