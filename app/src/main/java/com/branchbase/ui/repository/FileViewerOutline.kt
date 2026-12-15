package com.branchbase.ui.repository

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.optNonNullString
import com.branchbase.theme.Primer
import org.json.JSONArray

/**
 * 预览正文里的一个小标题（versionCode 608）。
 *
 * [index] 是它在正文里第几个标题（跳转时按它找元素），[level] 是 1..4，[text] 是标题文字。
 */
data class OutlineHeading(val index: Int, val level: Int, val text: String)

/** 目录只收到四级标题：五、六级在一篇 README 里通常只是装饰，列出来反而占地方。 */
internal const val OUTLINE_MAX_LEVEL = 4

private const val OUTLINE_MAX_ITEMS = 200

private const val OUTLINE_SELECTOR =
    ".markdown-body h1,.markdown-body h2,.markdown-body h3,.markdown-body h4,.markdown-body h5,.markdown-body h6"

/** 读出正文里的小标题，返回 `[[index, level, text], …]` 的 JSON 字符串。 */
internal val OUTLINE_LIST_JS =
    "(function(){var e=document.querySelectorAll('$OUTLINE_SELECTOR');var o=[];" +
        "for(var i=0;i<e.length&&o.length<$OUTLINE_MAX_ITEMS;i++){var l=parseInt(e[i].tagName.charAt(1),10);" +
        "if(l>$OUTLINE_MAX_LEVEL)continue;var t=(e[i].textContent||'').replace(/\\s+/g,' ').trim();" +
        "if(t)o.push([i,l,t.slice(0,80)]);}return JSON.stringify(o);})()"

/**
 * 第 [index] 个标题距正文顶部的 CSS 像素。
 *
 * 跳转时**现量**：上面的图片加载完会把内容撑高，文档就绪那一刻量到的位置到那时已经不准。
 */
internal fun outlineTopJs(index: Int): String =
    "(function(){var e=document.querySelectorAll('$OUTLINE_SELECTOR')[$index];if(!e)return null;" +
        "return Math.round(e.getBoundingClientRect().top+(window.pageYOffset||document.documentElement.scrollTop||0));})()"

/**
 * 解析 [OUTLINE_LIST_JS] 的返回值（`evaluateJavascript` 的原样结果）。
 * 任何形状不对都当作「这篇没有目录」—— 目录是锦上添花，读不出来不该让页面出错。
 */
internal fun parseOutline(raw: String?): List<OutlineHeading> {
    // evaluateJavascript 把 JS 字符串包成 JSON 字符串字面量：先剥掉这一层
    val inner = raw?.let { runCatching { JSONArray("[$it]").getString(0) }.getOrNull() } ?: return emptyList()
    val rows = runCatching { JSONArray(inner) }.getOrNull() ?: return emptyList()
    return buildList {
        for (i in 0 until rows.length()) {
            val row = rows.optJSONArray(i) ?: continue
            val index = row.optInt(0, -1)
            val level = row.optInt(1, 0)
            val text = row.optNonNullString(2)
            if (index >= 0 && level in 1..OUTLINE_MAX_LEVEL && text.isNotBlank()) {
                add(OutlineHeading(index, level, text))
            }
        }
    }
}

/** 目录面板：标题按层级缩进，点一条就跳过去并收起。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileViewerOutlineSheet(
    headings: List<OutlineHeading>,
    onPick: (OutlineHeading) -> Unit,
    onDismiss: () -> Unit,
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
            Text(
                stringResource(R.string.markdown_outline),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
            )
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(headings, key = { it.index }) { heading ->
                    Text(
                        text = heading.text,
                        fontSize = if (heading.level == 1) 15.sp else 14.sp,
                        fontWeight = if (heading.level == 1) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (heading.level <= 2) Primer.TextPrimary else Primer.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(heading) }
                            .padding(start = ((heading.level - 1) * 14).dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    )
                }
            }
        }
    }
}
