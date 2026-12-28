package com.branchbase.ui.repository

import android.os.Build
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.branchbase.R
import com.branchbase.theme.Primer
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * HTML 预览最多放得下的正文字符数。
 *
 * 正文是当 `data:` 网址交给 WebView 的（`loadDataWithBaseURL` 会先做百分号编码，最坏情况每字符变 3 个），
 * 浏览器对网址长度有硬上限（约 2 MB），超了就是一张白页。取 60 万字符：最坏情况也还在上限之内。
 */
internal const val HTML_PREVIEW_MAX_CHARS = 600_000

/** 页面装载完到正文量出高度之间的那一拍（毫秒）。 */
private const val PAGE_READY_SETTLE_MS = 120L

/**
 * 文件页的 HTML 预览（versionCode 816）：`.html` / `.htm` 的草稿原样交给一个只读的 WebView 画出来。
 *
 * 用户 2026-12-28 的裁决：HTML 预览只给 `.html` / `.htm`；**不跑脚本**，联网的图片与样式照常加载。
 *
 * ## 安全口径
 *
 * - 脚本关着（`javaScriptEnabled = false`），本地文件与 `content://` 也读不了（`allowFileAccess` / `allowContentAccess` 为假）；
 * - 不带任何鉴权信息：WebView 有自己的 Cookie 罐，账号令牌不进请求头（否则页面引用的第三方图片会拿到令牌）；
 * - 点链接不跳走（`shouldOverrideUrlLoading` 一律拦下），预览不会离开这个文件；
 * - 混合内容不许（`MIXED_CONTENT_NEVER_ALLOW`）。
 *
 * ## 相对地址
 *
 * 页面里的相对地址（图片、样式）按 [baseUrl] 解析 —— 仓库里这个文件所在目录的 raw 路径（[htmlPreviewBaseUrl]）。
 * 公开仓库里同目录的图片能出来；私有仓库的 raw 要鉴权，WebView 拿不到，这一版显示不出来。
 *
 * @param source 草稿正文。
 * @param holder WebView 的持有者由页面持有：切到别的视图时 WebView 只是被摘下来，切回来不必重新加载、滚动位置还在；
 *   页面离开时由页面 [HtmlPreviewHolder.release]。
 */
@Composable
fun FileViewerHtmlPreview(
    source: String,
    baseUrl: String,
    darkTheme: Boolean,
    holder: HtmlPreviewHolder,
    modifier: Modifier = Modifier,
) {
    if (source.length > HTML_PREVIEW_MAX_CHARS) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.view_mode_html_preview_too_large), fontSize = 13.sp, color = Primer.TextTertiary)
        }
        return
    }
    val context = LocalContext.current
    val webView = remember(context) {
        WebView(context).apply {
            settings.apply {
                javaScriptEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                domStorageEnabled = false
                setGeolocationEnabled(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                loadsImagesAutomatically = true
                blockNetworkImage = false
                blockNetworkLoads = false
                mediaPlaybackRequiresUserGesture = true
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                // 与手机浏览器同一口径：没写 viewport 的页面按桌面宽度排、再缩到屏宽
                useWideViewPort = true
                loadWithOverviewMode = true
            }
            webViewClient = object : WebViewClient() {
                // 初始装载走的是 data: 网址（框架为兼容旧版会为它回调一次），放行；其余一律不跳
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.url.scheme != "data"

                override fun onPageFinished(view: WebView, url: String?) = holder.onPageReady()
            }
        }
    }
    DisposableEffect(webView) {
        holder.attach(webView)
        onDispose { holder.detach(webView) }
    }
    // 深色主题下让页面跟着变暗（页面自己声明了 color-scheme 的不动）；旧系统没有这个开关，页面按原样显示
    LaunchedEffect(darkTheme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) webView.settings.isAlgorithmicDarkeningAllowed = darkTheme
    }
    // 正文没变就不重新装载（切走再切回来，位置还在）
    LaunchedEffect(source, baseUrl) {
        if (!holder.needsLoad(source)) return@LaunchedEffect
        holder.markLoaded(source)
        webView.loadDataWithBaseURL(baseUrl, source, "text/html", "utf-8", null)
    }
    AndroidView(factory = { webView }, modifier = modifier)
}

/**
 * HTML 预览的 WebView 持有者（versionCode 816）。
 *
 * 页面持有它：切到别的视图时 WebView 只是被摘下来（[detach]），切回来原样接上（[attach]），不必重新加载、滚动位置还在；
 * 页面离开时 [release] 销毁。正文没变就不重新装载（[needsLoad]）。
 */
class HtmlPreviewHolder {
    private var webView: WebView? = null
    private var loadedFor: String? = null
    private var pendingFraction: Float? = null

    internal fun attach(view: WebView) {
        webView = view
    }

    internal fun detach(view: WebView) {
        if (webView === view) webView = null
    }

    internal fun needsLoad(source: String): Boolean = loadedFor != source

    internal fun markLoaded(source: String) {
        loadedFor = source
    }

    /** 页面装载完了：把还记着的滚动位置落下去（等一拍，让正文先量出高度）。 */
    internal fun onPageReady() {
        val view = webView ?: return
        view.postDelayed({ applyPending() }, PAGE_READY_SETTLE_MS)
    }

    /** 现在滚到整篇的哪儿（0..1）；没有可滚的内容算 0。 */
    fun scrollFraction(): Float {
        val view = webView ?: return 0f
        val range = view.contentHeight - view.height
        return if (range > 0) (view.scrollY.toFloat() / range).coerceIn(0f, 1f) else 0f
    }

    /** 滚到整篇的 [fraction]（0..1）处；正文还没量出来就先记着，装完再滚。 */
    fun scrollToFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val view = webView
        if (view == null || view.contentHeight - view.height <= 0) {
            pendingFraction = clamped
            return
        }
        pendingFraction = null
        view.scrollTo(0, (clamped * (view.contentHeight - view.height)).roundToInt())
    }

    private fun applyPending() {
        val fraction = pendingFraction ?: return
        val view = webView ?: return
        val range = view.contentHeight - view.height
        if (range <= 0) return
        pendingFraction = null
        view.scrollTo(0, (fraction * range).roundToInt())
    }

    fun release() {
        webView?.let { view ->
            view.stopLoading()
            view.destroy()
        }
        webView = null
        loadedFor = null
        pendingFraction = null
    }
}

/**
 * HTML 预览的基准网址：这个文件在仓库里所在目录的 raw 路径，页面里的相对地址（图片、样式）按它解析。
 *
 * 路径的每一段单独编码（纯函数，JVM 单测能跑）；ref 里的斜杠不编码（分支名带斜杠时 GitHub 自己认）。
 */
internal fun htmlPreviewBaseUrl(host: String, owner: String, repo: String, ref: String, path: String): String {
    val dir = path.substringBeforeLast('/', "")
    val encoded = dir.split('/').filter { it.isNotEmpty() }.joinToString("/") { encodeSegment(it) }
    val tail = if (encoded.isEmpty()) "" else "$encoded/"
    return "https://$host/${encodeSegment(owner)}/${encodeSegment(repo)}/raw/$ref/$tail"
}

private fun encodeSegment(segment: String): String =
    URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")
