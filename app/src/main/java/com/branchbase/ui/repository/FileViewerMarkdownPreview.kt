package com.branchbase.ui.repository

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * 文件页的 Markdown 预览（versionCode 604）。
 *
 * 走**仓库首页 README 的同一套渲染**：正文交给 GitHub 的 `POST /markdown`（GFM）渲染成 HTML，
 * 再由 [ReadmeWebView] 画出来 —— 徽章（图片）、表格、`<details>` 这些 README 里常见的东西
 * 与首页看到的一致。
 *
 * 为什么不用 Issue 评论那套纯 Compose 的 `MarkdownBody`：它只保留评论里用得到的块（段落 / 标题 /
 * 列表 / 引用 / 代码块 / 分隔线），没有图片与表格，`[![徽章](图)](链接)`、`` [`文件`](路径) ``
 * 这类行内写法也解析不出来 —— 拿它预览 README，徽章行与表格会**原样漏出标记**（601–603 真机所见）。
 *
 * 代价：渲染要联网。渲染不出来时只给一行失败文案，用户可以切到「代码」看原文。
 *
 * @param cachedHtml / [onRendered] 由页面持有：切到别的视图再切回来时不必重新请求。
 * @param scrollState 外层滚动状态由页面持有：切走再切回来还在原处（606）。
 * @param holder WebView 的持有者由页面持有：切到别的视图时 WebView 只是被摘下来，
 *   切回来不必重新加载；页面离开时由页面 `release()`。
 * @param onOutline 文档就绪后读出正文里的小标题（608，目录）。没有 [holder] 时读不了。
 * @param jumpTo / [onJumped] 要跳到的小标题与「跳完了」的回执。
 */
@Composable
fun FileViewerMarkdownPreview(
    source: String,
    host: String,
    token: String,
    owner: String,
    repo: String,
    branch: String,
    login: String,
    onLinkClick: (Destination) -> Unit,
    cachedHtml: String?,
    onRendered: (String) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    scrollState: ScrollState = rememberScrollState(),
    holder: ReadmeViewHolder? = null,
    onOutline: (List<OutlineHeading>) -> Unit = {},
    jumpTo: OutlineHeading? = null,
    onJumped: () -> Unit = {},
) {
    // 渲染结果与「它是哪份正文」一起记：请求在途时正文换了（编辑态下恢复 / 放弃草稿），
    // 旧结果不能顶上去
    var loadedHtml by remember { mutableStateOf<String?>(null) }
    var loadedFor by remember { mutableStateOf<String?>(null) }
    var failedFor by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(source) {
        failedFor = null
        if (source.isBlank()) {
            loadedHtml = ""
            loadedFor = source
            return@LaunchedEffect
        }
        // 页面手里已经有这一份正文的渲染结果（切走又切回来）：不必再请求
        if (cachedHtml != null) return@LaunchedEffect
        val rendered = markdownToHtml(host, token, source)
        if (rendered == null) {
            failedFor = source
        } else {
            loadedHtml = rendered
            loadedFor = source
            onRendered(rendered)
        }
    }

    // 页面按正文缓存的那一份优先 —— 它只在与当前正文对得上时才给（见调用点）
    val html = cachedHtml ?: loadedHtml.takeIf { loadedFor == source }

    // ── 目录（608）──────────────────────────────────────────────────────────
    //
    // 文档就绪后读一遍小标题（WebView 自己的视口就是整篇，量位置不必等它可见）。
    // 跳到哪一个小标题时**现量**它的位置：上面的图片加载完会把内容撑高。
    val currentOnOutline by rememberUpdatedState(onOutline)
    val currentOnJumped by rememberUpdatedState(onJumped)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    var readyCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(readyCount) {
        if (readyCount == 0) return@LaunchedEffect
        holder?.evaluateJavascript(OUTLINE_LIST_JS) { raw -> currentOnOutline(parseOutline(raw)) }
    }

    LaunchedEffect(jumpTo) {
        val target = jumpTo ?: return@LaunchedEffect
        val view = holder
        if (view == null) {
            currentOnJumped()
            return@LaunchedEffect
        }
        view.evaluateJavascript(outlineTopJs(target.index)) { raw ->
            val cssTop = raw?.trim()?.toDoubleOrNull()
            if (cssTop != null) scope.launch { scrollState.scrollTo((cssTop * density).roundToInt()) }
            currentOnJumped()
        }
    }

    when {
        failedFor == source -> Box(modifier, contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.markdown_preview_failed), fontSize = 13.sp, color = Primer.TextTertiary)
        }

        html == null -> Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Primer.Blue500)
        }

        // WebView 的高度是整篇内容的高度（模块的设计），滚动交给外层容器 —— 与仓库首页同一个摆法
        else -> Column(modifier.verticalScroll(scrollState)) {
            ReadmeWebView(
                html = html.orEmpty(),
                host = host,
                owner = owner,
                repo = repo,
                branch = branch,
                login = login,
                token = token,
                onLinkClick = onLinkClick,
                holder = holder,
                onDocumentReady = { readyCount++ },
            )
            Spacer(Modifier.height(bottomInset))
        }
    }
}
