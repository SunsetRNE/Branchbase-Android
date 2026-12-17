package com.branchbase.ui.repository

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.branchbase.browse.BrowseEnhancements
import com.branchbase.browse.BrowseFontPick
import com.branchbase.browse.BrowseFonts
import com.branchbase.browse.BrowseServices
import com.branchbase.browse.TranslateAssets
import com.branchbase.browse.TranslateHost
import com.branchbase.core.encodePath
import com.branchbase.uikit.theme.LocalIsDarkTheme
import com.branchbase.ui.theme.WENKAI_FONT_FAMILY
import com.branchbase.ui.theme.WENKAI_WEB_HOST
import com.branchbase.ui.theme.WENKAI_WEB_PATH
import com.branchbase.ui.theme.USER_FONT_FAMILY
import com.branchbase.ui.theme.USER_FONT_WEB_PREFIX
import com.branchbase.ui.theme.WENKAI_WEB_URL
import com.branchbase.ui.theme.userFontWebUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

/**
 * README WebView 的**页面级持有者**：让 WebView 与它的测量高度活过 LazyColumn 的回收。
 *
 * ## 为什么需要它（真机现场 2026-09-22）
 *
 * 正文按架构约定「WebView 高度 = 整篇内容高度，滚动交给外层原生列表」
 * （见 [`docs/specs/modules-design.md`](../../../../../../../../docs/specs/modules-design.md) §1），
 * 所以自述文件是 LazyColumn 里**一项 4~6 万 dp 高的 item**（本仓库自己那份 README 实测 ≈45k~58k px，
 * 见 [MAX_README_HEIGHT] 的注释）。用户滚到页面底部（许可证 / 贡献者 / 语言）时这一项整体离开视口，
 * LazyColumn 把它回收，而旧的 `DisposableEffect` 会 `webView.destroy()`、`webViewHeight`
 * （`remember`，1dp 起步）跟着一起没了。往回滚时这一项重新组合 ——
 *
 * 1. **重建加载**：新 WebView + 重新 `wrapHtml`（读资产、拼几十~几百 KB 字符串）
 *    + `loadDataWithBaseURL`，沉浸式翻译也跟着从头再来一遍；
 * 2. **跳回整篇描述的最顶部**：在高度测量回来之前，这一项只有 **1dp** ——
 *    4 万多 dp 的内容塌成 1dp，外层列表的锚点全部错位，于是「往上一翻就跳回顶部」。
 *
 * 持有者由**页面**（`RepositoryOverviewScreen`）创建，作用域比 item 长：item 被回收时
 * WebView 只是被摘下来（[AndroidView] 的 `onRelease`，不 destroy），下次挂回去还是同一个实例、
 * 同一份已加载的文档（[loadedKey]）、同一个高度（[measuredHeight]）。
 *
 * ## 边界
 *
 * - **只留一份**（当前这一篇）。换仓库 / 换分支时由同一个 WebView 直接导航到新文档，
 *   不做多份 LRU —— 一个 WebView 是几 MB 到几十 MB（渲染树 + 位图），多留一份的收益远小于代价；
 * - 必须由页面在离开时 [release]，否则 WebView 会跟着窗口一起泄漏（它持有 Context）；
 * - 不给持有者（`holder = null`）时 [ReadmeWebView] 保持原行为：随 item 生灭。
 *   发布说明这类短正文页不需要它。
 */
/** 正文的虚拟 origin：不可路由，只作为 WebView 的文档源。 */
internal const val README_ORIGIN = "https://readme.branchbase.local/"

/**
 * 正文 WebView 的「该不该跑」开关（单一真源）。
 *
 * 两个条件同时成立才 `onResume`：**视图在窗口上**（[setAttached]）且 **Activity ≥ STARTED**
 * （[setStarted]）。任何一边不成立就 `onPause()`。
 *
 * 为什么不分别记两个布尔、在调用处各自判断：两个回调（attach/detach 与生命周期）没有固定
 * 先后 —— 先解绑页面再退后台、先退后台再滚出视口都会发生，各自 `onPause()` 也能工作，
 * 但**恢复**时各自 `onResume()` 会把「另一个条件仍不成立」的 WebView 叫醒（滚出视口的正文
 * 在回前台后继续跑 JS）。所以恢复只按「与」判断，就这一个出口。
 *
 * 状态机是幂等的：重复 set 到同一组合不重复调 `onResume()` / `onPause()`（避免每次重组都
 * 触发一次 Chromium 的暂停/恢复），也不写日志。
 */
private class WebViewRunGate {
    private var attached = false
    private var started = false
    private var applied: Boolean? = null

    fun setAttached(webView: WebView, value: Boolean) {
        attached = value
        apply(webView)
    }

    fun setStarted(webView: WebView, value: Boolean) {
        started = value
        apply(webView)
    }

    private fun apply(webView: WebView) {
        val run = attached && started
        if (applied == run) return
        applied = run
        runCatching { if (run) webView.onResume() else webView.onPause() }
    }
}

/** 第二次重绘落在多久之后：Chromium 交还资源的时刻可能晚于第一次 invalidate。 */
internal const val README_REDRAW_RETRY_MS = 120L

/**
 * 「挂回窗口后补一次重绘」的**时机**（纯逻辑：不碰 Android 类型，JVM 上可单测，见 `ReadmeRedrawTest`）。
 *
 * 滚到页面底部（README 那 4~6 万 dp 的 item 离开视口被回收）再往回滚，README 区域会**整块持久白屏**：
 * WebView detach 时 `ReleaseHardware()` 把「已渲染过帧」置 false 并往 DisplayList 里塞了一帧
 * `drawColor(WHITE)`；re-attach 后 compositor 即使交还了新帧，也没有新的 `OnDrawHardware` 被触发，
 * 那帧白色就一直重放。应用侧能做的等价动作只有「挂回后自己 invalidate 一次」。
 *
 * 补重绘有**两个时机**，缺一不可 —— 这正是 1.4.96 那版只接了第二个、于是后来又复发的原因：
 *
 * 1. [onAttached]：监听器注册**之后**视图才挂上窗口（item 是预组合的、真正进入视口时才挂）；
 * 2. [onEntry]：效果开始时视图**已经**在窗口上 —— item 是在测量里就地组合的，
 *    Compose 先 `applyChanges`（视图挂上窗口）再派发 `DisposableEffect`（监听器才注册），
 *    attach 事件那时已经发过，监听器**收不到**。不补这一条就只剩白屏。
 *
 * [onEntry] 只在「已经在窗口上」时补：否则 attach 事件随后就到，交给 [onAttached]（不重复补）。
 */
internal class ReadmeRedrawScheduler(
    private val isAttached: () -> Boolean,
    private val post: (() -> Unit) -> Unit,
    private val postDelayed: (() -> Unit, Long) -> Unit,
    private val invalidate: () -> Unit,
) {

    /** 效果开始（进入组合）：视图已经在窗口上就补一次。 */
    fun onEntry() {
        if (isAttached()) schedule()
    }

    /** 监听器收到 attach 事件。 */
    fun onAttached() = schedule()

    private fun schedule() {
        // post 到下一帧：attach 当帧立刻 invalidate 可能仍拿不到 compositor 的帧（白底会被再画一遍）。
        post { invalidate() }
        // 第二次落在 [README_REDRAW_RETRY_MS] 之后：Chromium 交还资源的时刻可能晚于第一次 invalidate。
        postDelayed({ if (isAttached()) invalidate() }, README_REDRAW_RETRY_MS)
    }
}

@androidx.compose.runtime.Stable
class ReadmeViewHolder(
    /**
     * 初始高度。页面侧会把**上一次测到的高度**传进来（首帧快照，见 `RepoOverviewMemory`）——
     * 页面被整个重建时（离开仓库页再进来），没有它就又是「1dp → 几万 dp」那一次跳。
     */
    initialHeight: Dp = 1.dp,
    /**
     * 测量结果落地。页面侧拿它写进首帧快照，于是**下一次**进这个仓库页时这一项当帧就是正确高度。
     */
    private val onHeightChanged: (Dp) -> Unit = {},
) {

    internal var webView: WebView? = null

    /** 当前已载入的文档指纹：与它相同就不再 `loadDataWithBaseURL`（那是「重建加载」那一半）。 */
    internal var loadedKey: String? = null

    /**
     * 测量高度（Compose 状态）。
     *
     * 它是「不跳回顶部」的另一半：跨回收保留，重新挂回去时这一项**当帧就是正确高度**，
     * 外层列表的锚点不会因为「1dp → 4 万 dp」而错位。
     */
    internal var measuredHeight by mutableStateOf(initialHeight)

    /** 记一次测量结果：既更新组合状态，也通知页面侧的快照。 */
    internal fun recordHeight(h: Dp) {
        if (h != measuredHeight) measuredHeight = h
        onHeightChanged(h)
    }

    /**
     * 页面离开时调用：销毁 WebView。
     *
     * **不动 [measuredHeight]**：它已经随 [onHeightChanged] 落进首帧快照，
     * 而被 release 的持有者不会再被复用 —— 把它打回 1dp 只会让「销毁」这一步多一次无意义的写。
     *
     * ## 为什么要先摘桥、摘视图再 destroy（M2 415 / review #4 P1-10）
     *
     * 旧实现只有一句 `destroy()`：`@JavascriptInterface` 对象（三个桥，含翻译作用域与
     * Compose 闭包）仍挂在 WebView 上，视图也可能还在父容器里 —— `destroy()` 在「视图未
     * detach」时是**未定义行为**（Chromium 文档要求先移除），而桥上挂着的组合引用会跟着
     * 被销毁的 Chromium 一起悬空。这里按「停加载 → 摘桥 → 摘视图 → destroy → 清引用」
     * 的顺序收尾，顺序反了桥就摘不掉了。
     */
    fun release() {
        val view = webView ?: return
        runCatching { view.stopLoading() }
        runCatching { view.onPause() }
        runCatching { view.removeJavascriptInterface("BBTranslate") }
        runCatching { view.removeJavascriptInterface("BBImage") }
        runCatching { view.removeJavascriptInterface("BBReadme") }
        runCatching { (view.parent as? android.view.ViewGroup)?.removeView(view) }
        runCatching { view.destroy() }
        webView = null
        loadedKey = null
    }

    /**
     * 在这个持有者的 WebView 上执行一段脚本，结果经 [onResult] 回来（主线程）。
     *
     * 结果是 `evaluateJavascript` 的原样返回值：JS 字符串带一层 JSON 引号与转义，数字不带，
     * `null` / 还没有 WebView / 执行失败时是 `null`。页面拿它读正文里的小标题、量某个元素的纵向位置（目录）。
     */
    fun evaluateJavascript(script: String, onResult: (String?) -> Unit) {
        val view = webView
        if (view == null) {
            onResult(null)
            return
        }
        runCatching { view.evaluateJavascript(script) { result -> onResult(result) } }
            .onFailure { onResult(null) }
    }
}

/**
 * README 渲染器（WebView 方案）。
 *
 * 直接用 GitHub 已渲染的 HTML（`readmeHtml` 返回的 `<article class="markdown-body">`），
 * 注入 Primer markdown CSS 后交给 WebView 渲染，复用 GitHub 网页 100% 的排版结果，
 * 彻底规避自写 HTML 解析器 + Compose 手绘的「渲染判定」问题（空白 / 图标覆盖）。
 *
 * ## 徽章 / 图表渲染的四条硬约束（实测 GitHub API 输出后固化）
 *
 * 1. **相对图片必须先归一化**：`GET /repos/{o}/{r}/readme`（`Accept: html+json`）返回的 HTML
 *    保留 markdown 里的相对路径（`<img src="images/logo.png">`），只有 `data-path` 能告诉我们是
 *    哪个文件。相对路径按 README 所在目录解析后是 `/{o}/{r}/blob/{b}/…`，而该形态返回的是
 *    **HTML 页面而不是图片字节**（实测 302 → `text/html`）。因此：
 *    - 文档基准（`loadDataWithBaseURL`）取 README 所在目录的 **raw** 形态，图片天然落到
 *      `/{o}/{r}/raw/{b}/…`（实测 302 → `raw.githubusercontent.com` → `image/png`）；
 *    - 相对**链接**会因此解析成 raw 形态，导航时再还原成 blob/tree，语义与网页端一致。
 * 2. **徽章大多来自 camo**：GitHub 把图片改写成 `https://camo.githubusercontent.com/<sha>/<hex>`，
 *    路径**没有扩展名** —— 用 `endsWith(".png")` 判断「是不是图片」永远不成立。这里改用
 *    请求头 `Accept` 以 `image/` 开头判定，扩展名只作兜底。
 * 3. **鉴权只发给 GitHub 自有域名**：README 里的徽章可能来自 shields.io / github-readme-stats
 *    等站外域名，绝不能把 PAT 附带给它们（旧实现按扩展名判定，裸 `<img src="…shields.io…svg">`
 *    会真的把 token 发出去）。
 * 4. **高度必须持续跟随**：徽章（camo）、统计卡（vercel 冷启动可达数秒）、`<details>` 展开都会
 *    在首屏之后改变高度。旧实现只在 `onPageFinished` 与 +400ms 各测一次，于是出现「底部被裁切 /
 *    大段留白」。现在由注入脚本用 `ResizeObserver` + 图片 load/error 事件持续上报高度。
 *
 * 链接拦截：`shouldOverrideUrlLoading` → 壳注入的链接分类（[BrowseServices.resolveLink]）→ [onLinkClick]。
 * 图片鉴权：`shouldInterceptRequest` 只为 GitHub 自有域名的图片附带 token（策略由壳注入），并落磁盘缓存。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ReadmeWebView(
    html: String,
    host: String,
    owner: String,
    repo: String,
    branch: String,
    login: String,
    token: String,
    onLinkClick: (Destination) -> Unit,
    /**
     * 页面级持有者：给了就「活过 LazyColumn 回收」（见 [ReadmeViewHolder]）。
     * 不给 = 原来的随 item 生灭行为（发布说明等短正文页不需要）。
     */
    holder: ReadmeViewHolder? = null,
    /**
     * 壳能力（必需）：引擎的链接分类 / 鉴权头发放策略 / 本地日志 / 玻璃栏安全阀 / 字体。
     * 见 [BrowseServices] —— 为什么不拆成五个参数写在那个接口的 KDoc 里。
     */
    services: BrowseServices,
    /**
     * 可选增强（翻译 / 看图）；lite 传 `null` —— 翻译关闭、图片点击退化成外开浏览器。
     */
    enhancements: BrowseEnhancements? = null,
    /**
     * 文档装载完成（每次重新 `loadDataWithBaseURL` 之后一次，主线程）。
     * 页面据此经 [ReadmeViewHolder.evaluateJavascript] 读正文里的小标题等 —— 模块自己不需要知道页面要读什么。
     */
    onDocumentReady: () -> Unit = {},
) {
    val context = LocalContext.current
    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val currentOnDocumentReady by rememberUpdatedState(onDocumentReady)
    // 高度：有持有者时它是**跨回收保留**的（「跳回顶部」的根因就是它被重置成 1dp）。
    // 1dp 起步：WebView 视口为 0 时也能加载并测量，测量结果到达后立即撑开
    var ownHeight by remember { mutableStateOf(1.dp) }
    val webViewHeight = holder?.measuredHeight ?: ownHeight
    val setWebViewHeight: (androidx.compose.ui.unit.Dp) -> Unit = { h ->
        if (holder != null) holder.recordHeight(h) else ownHeight = h
    }

    // README 真实路径（GitHub 在 HTML 外层给出 data-path）→ 相对路径的基准目录
    val readmePath = remember(html) { readmePathOf(html) }
    val baseDir = remember(readmePath) { baseDirOf(readmePath) }
    // 相对 URL 的**真实**基准 = README 所在目录的 raw 形态。它只用于把正文里的相对
    // src/href 一次性改写成绝对地址；WebView 自己的文档 origin 是虚拟源（见下）。
    val realBaseUrl = remember(host, owner, repo, branch, baseDir) {
        rawBaseUrl(host, owner, repo, branch, baseDir)
    }
    // 文档 origin：**虚拟源**。GitHub 的 HTML 里即使混进脚本，它的 origin 也只是这个
    // 不可路由的域名；配合 CSP 与「子资源全部由 shouldInterceptRequest 代取」，
    // 页面拿不到 GitHub / 第三方 Cookie。
    val documentUrl = README_ORIGIN
    val imageCache = remember(context, services) { ReadmeImageCache(context, services) }
    // 沉浸式翻译能力：壳注入（lite 传 null）。设置由壳自己读 —— 模块不需要知道翻译怎么实现，
    // 页面侧资产（译文 CSS + 脚本 + 设置注入）也由它装载，这里只负责内联进 HTML。
    val translateHost = enhancements?.translate
    val translateBubble = translateHost?.bubble
    // 深色主题：正文页由 WebView 渲染，CSS 必须跟着换（这部分 Compose 管不到）
    val darkTheme = LocalIsDarkTheme.current
    // 字体档位：原生树的字体由 `BranchbaseTheme` 的 Typography 收口，但正文是 WebView
    // 渲染的 —— CompositionLocal 到不了页面里，必须显式注入 `@font-face`。
    // 这里在**组合期订阅**（而不是 remember 读一次）：用户在设置里换字体后返回本页，
    // 页面还活着时要能重载成新字体。
    val fontPick by services.fonts.pick.collectAsState(services.fonts.current())
    // 注：正文文档**不在这里**组装。以前这里是
    //   remember(设置快照, darkTheme) { 翻译资产装载(...) }
    // 也就是在**组合期、主线程**上读 3 个 JS + 1 个 CSS；再加上下面 wrapHtml 里那次
    // CSS 读盘与几十~几百 KB 的字符串拼接，全都落在「进入正文页」的同一帧上。
    // 缓存命中时 readmeHtml 是**当帧**到位的，于是这段活刚好压在进场动画里 ——
    // 「缓存命中反而更卡」就是这么来的。现在整体挪到后台线程，见下面的 LaunchedEffect。
    val heightBridge = remember { HeightBridge() }
    // 正文里的图片点击（未包在链接里的那些）→ 弹应用内查看器，而不是什么都不做
    val imageBridge = remember { ImageClickBridge() }
    // 当前正在查看的图片（null = 没开查看器）：只放 url 与标题，查看器完全由 :imageviewer 负责
    var viewingImage by remember { mutableStateOf<Pair<String, String>?>(null) }
    // 沉浸式翻译：JS 发一批待译文本 → 原生侧串行翻译 → 结果与状态推回页面；
    // 页面再把状态推回原生的悬浮球/工具面板（壳实现，模块只转发快照）
    val translateScope = rememberCoroutineScope()

    // 文档指纹：与持有者里记着的那份相同 → 这个 WebView 上已经是这一篇，别再 load 一遍。
    val docKey = remember(html, host, owner, repo, branch, login, token, realBaseUrl) {
        readmeDocKey(html, host, owner, repo, branch, login, token, realBaseUrl)
    }
    // 字体档位也算「已加载指纹」的一部分：正文的字体是**注入进 HTML 的 CSS**
    // （`@font-face` + `.markdown-body` 覆盖），换字体不改 `docKey`（正文本身没变），
    // 但必须让复用的 WebView 重新 load 一次，否则它挂着上一档的字体，
    // 用户看到的是「设置里换了、正文没变」。加进指纹后，`loadedKey` 不相等 → 重载。
    val loadKey = remember(docKey, fontPick) { "$docKey|font=${fontPick.storeName()}" }

    val webView = remember {
        // 持有者里已经有一个（上一次组合被 LazyColumn 回收时摘下来的那个）→ 接着用：
        // 文档、滚动、翻译状态、测量高度全都还在，用户看不到任何「重建」。
        holder?.webView ?: run {
            // 首次创建 WebView = 把 Chromium 拉起来（进程级一次性成本），而且**必须在主线程**。
            // 真机日志（2026-09-22，v1.0.65）里进程内第一次进仓库页出现
            // `慢帧 272.8ms（等待 254.2*）` —— 等待段最大的一条非启动帧，怀疑就是它，
            // 但日志里没有任何一行能证实。这行用**本地类目**记耗时（不是 UI 类目，
            // 否则它会顶掉慢帧的页面注脚），下次取到日志就能证实或证伪。
            val t0 = System.nanoTime()
            val created = WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                // 正文页只渲染 GitHub 已渲染的 HTML：禁止混合内容与弹窗；子资源全部由
                // shouldInterceptRequest 代取，第三方 Cookie 一律不参与。
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.setJavaScriptCanOpenWindowsAutomatically(false)
                settings.setSupportMultipleWindows(false)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                addJavascriptInterface(heightBridge, "BBReadme")
                addJavascriptInterface(imageBridge, "BBImage")
            }
            services.log("WebView 首次创建 ${(System.nanoTime() - t0) / 1_000_000}ms（主线程）", "正文")
            if (holder != null) holder.webView = created
            created
        }
    }

    // ── 572：原生可见区间 → 页面脚本 ──
    //
    // WebView 的高度 = 整篇内容高度（滚动在外层原生列表），页面自己的视口就是整篇 ——
    // 「视口优先」在页面里判不出来。这里把 WebView 在根视图里的位置换算成页面文档坐标的可见带，
    // 经 `viewport` 命令下发；滚动时位置变化再补发（节流：区间挪动超过一小段才发）。
    val rootView = LocalView.current
    val cssPxPerDp = LocalDensity.current.density
    val viewportBand = remember { ViewportBand() }
    val pushViewport: (Boolean) -> Unit = { force ->
        val host = translateHost
        if (host != null) {
            val top = viewportBand.top
            val bottom = viewportBand.bottom
            val moved = abs(top - viewportBand.sentTop) >= VIEWPORT_STEP ||
                abs(bottom - viewportBand.sentBottom) >= VIEWPORT_STEP
            if (force || moved) {
                viewportBand.sentTop = top
                viewportBand.sentBottom = bottom
                val js = host.commandJs(TranslateHost.VIEWPORT, "{\"top\":$top,\"bottom\":$bottom}")
                webView.post { runCatching { webView.evaluateJavascript(js, null) } }
            }
        }
    }
    // ── WebView 的暂停 / 恢复（M2 415 / review #4 P1-10）────────────────────
    //
    // 全仓此前**没有** `webView.onPause()`：正文里的 JS（高度上报的 1s 轮询、翻译脚本、
    // 图片 load 事件）在退后台、滚出视口之后仍按自己的节奏跑。两把钥匙都到位才让 JS 跑：
    // 1. **在窗口上**（LazyColumn 回收 = detach）：detach 后没有帧、没有用户，跑着只是耗电；
    // 2. **Activity ≥ STARTED**：退到桌面时视图仍挂在窗口上，靠这一条停。
    // 少任何一条都覆盖不到另一种情形（只做生命周期 → 滚出视口仍空转；只做 attach → 退后台仍空转）。
    val runGate = remember { WebViewRunGate() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(webView, lifecycleOwner, runGate) {
        val lifecycle = lifecycleOwner.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    runGate.setStarted(webView, true)
                    services.log("正文回前台：WebView onResume（JS 计时器恢复）", "正文")
                }
                Lifecycle.Event.ON_STOP -> {
                    runGate.setStarted(webView, false)
                    services.log("正文退后台：WebView onPause（JS 计时器停止）", "正文")
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        // 首次同步当前前台态：`LifecycleEventObserver` 只在**变化**时回调。
        runGate.setStarted(webView, lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        onDispose {
            lifecycle.removeObserver(observer)
            // 组合离开（item 被回收 / 页面关闭）：视图已经或即将 detach，别让 JS 继续跑。
            runGate.setStarted(webView, false)
        }
    }

    // ── 重新挂回窗口时主动触发一次重绘（1.4.96，真机 2026-11-28；复发后补上「效果进入」这个时机）──
    //
    // 现象与机制见 [ReadmeRedrawScheduler]：挂回窗口后必须自己 invalidate 一次，
    // 而「挂回」有两个时机 —— 监听器收到 attach 事件 / 效果开始时视图已经在窗口上。
    // 上一版只接了前者；item 就地组合时 attach 事件先于监听器注册发过，监听器收不到，于是白屏复发。
    val redraw = remember(webView) {
        ReadmeRedrawScheduler(
            isAttached = { webView.isAttachedToWindow },
            post = { webView.post(it) },
            postDelayed = { action, delay -> webView.postDelayed(action, delay) },
            invalidate = { webView.invalidate() },
        )
    }
    DisposableEffect(webView, runGate, redraw) {
        // 先让运行开关按当前挂载态恢复（onResume），再补重绘
        runGate.setAttached(webView, webView.isAttachedToWindow)
        if (webView.isAttachedToWindow) {
            services.log("WebView 效果进入时已在窗口上 → 触发重绘", "正文")
        }
        redraw.onEntry()
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                runGate.setAttached(webView, true)
                services.log(
                    if (holder != null) "WebView 挂回窗口 → 触发重绘" else "WebView 挂载 → 触发重绘",
                    "正文",
                )
                redraw.onAttached()
            }

            override fun onViewDetachedFromWindow(v: View) {
                runGate.setAttached(webView, false)
            }
        }
        webView.addOnAttachStateChangeListener(listener)
        onDispose { webView.removeOnAttachStateChangeListener(listener) }
    }

    // 本视图在屏期间把「有 interop 正文」登记给玻璃栏的安全阀（壳实现，见 [BrowseServices]）：
    // WebView 的画面一帧只能被消费一次，而玻璃栏的采样会把内容每帧画两遍 ——
    // 不拦住的话自述文件那一块会闪。切走 / 离开页面时自动注销，活采样回来。
    DisposableEffect(Unit) {
        services.enterBackdropGate()
        onDispose { services.exitBackdropGate() }
    }

    // 桥必须在页面脚本执行前注册（脚本里会调用 window.BBTranslate.request）。
    // 桥对象由壳建（它持有翻译运行时与页面协议）；模块只负责把编好的 JSON / 状态塞进那一行 JS。
    val translateBridge = remember(translateHost) {
        translateHost?.createBridge(
            scope = translateScope,
            onResult = { id, toLang, payload ->
                webView.evaluateJavascript(
                    "window.__bbTranslated(${JSONObject.quote(id)}, ${JSONObject.quote(toLang)}, ${JSONObject.quote(payload)})",
                    null,
                )
            },
            onStatus = { state ->
                // 额度用尽 / 连续失败熔断：推到页面，让悬浮球变成「可重试」而不是毫无反应
                webView.post {
                    runCatching {
                        webView.evaluateJavascript(
                            "window.__bbTranslateStatus && window.__bbTranslateStatus(${JSONObject.quote(state)})",
                            null,
                        )
                    }
                }
            },
            // 页面推上来的状态快照 → 悬浮球/工具面板（原生 Compose）据此显示；快照按不可信输入由壳解析
            onReport = { json -> webView.post { translateBubble?.update(webView, json) } },
        )?.also { webView.addJavascriptInterface(it, "BBTranslate") }
    }

    // 悬浮控件与正文页的会话：绑定时把「命令通道」交给它，离开页面即解绑。
    // owner 用 WebView 实例：多页面切换时旧页面迟到的上报会被丢掉，不会污染新页面。
    DisposableEffect(webView, translateBubble, translateHost) {
        val host = translateHost
        val bubble = translateBubble
        if (host != null && bubble != null) {
            bubble.bind(webView) { command, arg ->
                webView.post {
                    runCatching { webView.evaluateJavascript(host.commandJs(command, arg), null) }
                }
            }
        }
        onDispose { bubble?.unbind(webView) }
    }

    // 注入脚本在非主线程回调；统一 post 回主线程再更新 Compose 状态
    SideEffect {
        heightBridge.onHeight = { raw ->
            webView.post {
                val h = raw.coerceIn(1, MAX_README_HEIGHT).dp
                if (h != webViewHeight) setWebViewHeight(h)
            }
        }
        imageBridge.onOpenImage = { url, alt ->
            // @JavascriptInterface 的回调线程不是主线程，必须 post 回来再改 Compose 状态。
            // 归一成 raw 字节地址再交查看器：`github.com/…/blob|raw/…` 会 302 到
            // raw.githubusercontent.com，而 OkHttp 跟随跨域重定向时会**丢掉 Authorization**
            // —— 私有仓库的图就 404 了（页面内那条链路靠 shouldInterceptRequest 自己取，没这问题）。
            webView.post { viewingImage = (rawImageUrl(url, host, owner, repo, branch) ?: url) to alt }
        }
    }
    DisposableEffect(webView) {
        // 每次进入组合都把**当前的**桥重新登记一遍。
        // 复用时 `webView` 是上一轮那个实例，上面挂的还是上一轮的桥对象 —— 它们的闭包指向
        // 已经被回收的组合（例如写到旧的 `viewingImage` 上 ⇒ 点图没反应）。
        // 同名重复 add 会覆盖，所以这里等价于「换成这一轮的桥」。
        webView.addJavascriptInterface(heightBridge, "BBReadme")
        webView.addJavascriptInterface(imageBridge, "BBImage")
        translateBridge?.let { webView.addJavascriptInterface(it, "BBTranslate") }
        onDispose {
            heightBridge.onHeight = null
            imageBridge.onOpenImage = null
            // 有持有者时**不销毁**：WebView 只是被摘下来，等这一项被重新挂回去。
            // 销毁它正是「往下翻到底再往回翻 ⇒ 自述文件重建 + 跳回顶部」的根因。
            if (holder == null) {
                runCatching { webView.removeJavascriptInterface("BBTranslate") }
                runCatching { webView.removeJavascriptInterface("BBImage") }
                runCatching { webView.removeJavascriptInterface("BBReadme") }
                runCatching { webView.destroy() }
            }
        }
    }

    LaunchedEffect(html, host, owner, repo, branch, login, token, documentUrl, fontPick) {
        // client 每次都换：它带着这一轮的闭包（onLinkClick / viewingImage / imageCache），
        // 换 client 不重新加载文档，代价只有一次赋值。
        webView.webViewClient = ReadmeWebViewClient(
            services = services,
            host = host,
            owner = owner,
            repo = repo,
            branch = branch,
            login = login,
            token = token,
            baseDir = baseDir,
            documentUrl = documentUrl,
            imageCache = imageCache,
            // 字体字节：应与 GitHub 的 token 路径完全无关（未登录的正文页也要用文楷）。
            // 字体按需下载后落在 filesDir；没下载时返回 null → 页面回落到 CSS 里的系统字体栈。
            builtinFontFile = { services.fonts.builtinFile(context)?.takeIf { it.isFile } },
            userFontFile = { id -> services.fonts.userFile(context, id) },
            onLinkClick = { currentOnLinkClick(it) },
            // 链接指向图片本身（README 里点截图很常见）→ 走应用内查看器，不再扔进浏览器
            onImageClick = { url, alt -> viewingImage = url to alt },            onHeightMeasured = { cssHeight ->
                val h = cssHeight.coerceIn(1, MAX_README_HEIGHT).dp
                if (h != webViewHeight) setWebViewHeight(h)
            },
            // 页面加载完成：脚本这时才在，补发一次可见区间（首帧那次它还收不到）
            onPageFinished = { pushViewport(true) },
            onDocumentReady = { currentOnDocumentReady() },
        )
        // 复用的 WebView 上已经是这一篇 → 一个字都不用重来。
        // 这一句就是「往下翻到底、再往回翻，自述文件不会重建」的全部实现。
        if (holder != null && holder.loadedKey == loadKey) return@LaunchedEffect
        services.log("正文装载 html=${html.length}B base=${realBaseUrl.length}B", "正文")
        webView.loadDataWithBaseURL(
            README_ORIGIN,
            // 组装放到后台线程：读资产（翻译资产首次装载 + 正文 CSS）与
            // 「正文 + CSS + 31KB JS + 配置脚本」的大字符串拼接都是纯 CPU/IO，
            // 主线程只需要最后这一步 loadDataWithBaseURL。
            withContext(Dispatchers.IO) {
                wrapHtml(
                    html,
                    realBaseUrl,
                    context,
                    translateHost?.loadAssets(context, darkTheme) ?: TranslateAssets("", "", ""),
                    darkTheme,
                    bodyFontCss(context, fontPick, services.fonts),
                )
            },
            "text/html",
            "UTF-8",
            null,
        )
        holder?.loadedKey = loadKey
    }

    // 图片放大：标准版由壳注入的应用内查看器（全屏 Dialog，覆盖整窗，不进导航栈）；
    // 没有注入（lite）时退化成「点图外开浏览器」—— 仍走外跳守卫，不把任意 scheme 交给系统。
    viewingImage?.let { (url, alt) ->
        val images = enhancements?.images
        if (images != null) {
            images.Viewer(
                url = url,
                title = alt.takeIf { it.isNotBlank() },
                headers = imageAuthHeaders(url, token, host, services::authorizationFor),
                onDismissRequest = { viewingImage = null },
            )
        } else {
            LaunchedEffect(url) {
                if (isSafeExternalUrl(url)) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                } else {
                    services.log("拦截非 http(s) 图片外跳：${url.take(80)}", "正文")
                }
                viewingImage = null
            }
        }
    }

    AndroidView(
        factory = { webView },
        // 离开组合时**只摘下来、不销毁**：复用的 WebView 还挂在上一轮的 holder 上，
        // 不摘就再挂会抛 `The specified child already has a parent`。
        onRelease = { view -> (view.parent as? android.view.ViewGroup)?.removeView(view) },
        modifier = Modifier
            .fillMaxWidth()
            .height(webViewHeight)
            .onGloballyPositioned { coords ->
                val y = coords.positionInRoot().y
                viewportBand.top = (-y / cssPxPerDp).roundToInt()
                viewportBand.bottom = ((rootView.height - y) / cssPxPerDp).roundToInt()
                pushViewport(false)
            },
    )
}

/** 原生可见带（页面文档坐标，CSS 像素）与上一次下发的值（572）。 */
private class ViewportBand {
    var top: Int = 0
    var bottom: Int = 0
    var sentTop: Int = Int.MIN_VALUE
    var sentBottom: Int = Int.MIN_VALUE
}

/** 可见带挪动超过这么多 CSS 像素才补发一次（滚动时每帧都发会把桥打爆）。 */
private const val VIEWPORT_STEP = 150

/**
 * README 文档指纹（纯函数，便于单测）：指纹相同 = 这个 WebView 上已经是这一篇，
 * 可以省掉一次 `loadDataWithBaseURL`（见 [ReadmeViewHolder.loadedKey]）。
 *
 * ## 为什么必须「宽进严出」——键漏了维度的后果是反的
 *
 * 别的缓存漏参数只是「命中率低」（每次都联网，慢但正确）；**这里漏一个维度是把另一篇文档
 * 当成这一篇**：用户看到的是上一篇的内容，而且只要页面不再重建就永远不会自己刷新。
 * 所以凡是能让渲染结果不同的输入都要进键：仓库 / 分支（同一个仓库不同分支是两篇 README）、
 * `documentUrl`（决定相对图片与链接的基准目录）、登录名与令牌（私有仓库的图鉴权不同）、
 * 以及 html 本身。
 *
 * ## 为什么键里放的是 `hashCode` 而不是 html 原文
 *
 * html 是几十~几百 KB 的字符串，`String.hashCode()` 的结果会被 JVM 缓存在对象里，
 * 反复取是 O(1)；而把它本身当键，每次重组都要走一遍全文比较。长度一起放进去是为了
 * 让哈希碰撞**再多一道**（碰撞的代价就是上面那条：显示成另一篇且不自愈）。
 */
internal fun readmeDocKey(
    html: String,
    host: String,
    owner: String,
    repo: String,
    branch: String,
    login: String,
    token: String,
    documentUrl: String,
): String = "$host/$owner/$repo@$branch|${documentUrl.hashCode()}|" +
    "${login.hashCode()}|${token.hashCode()}|${html.length}:${html.hashCode()}"

/**
 * 查看器取图的鉴权头。
 *
 * 与 `shouldInterceptRequest` 同一策略：**只给 GitHub 自有域名**。
 * camo（GitHub 的图片代理）拿到的是签名地址，不需要也不应该带 Token ——
 * 带上只是把凭据多交给一个组件，没有任何收益。
 */
internal fun imageAuthHeaders(
    url: String,
    token: String,
    host: String,
    authorizationFor: (url: String, accountHost: String, token: String) -> String?,
): Map<String, String> {
    // 发放策略由壳注入（单一真源在壳的 core：强制 https + 受控域名，含「跨域重定向后不再带 token」的判据）
    val header = authorizationFor(url, host, token) ?: return emptyMap()
    return mapOf("Authorization" to header)
}

/** 导航目标是否是一张图片（点图 → 查看器，而不是浏览器）。 */
internal fun isImageNavigation(url: String): Boolean {
    val parsed = parseUrl(url) ?: return false
    val host = parsed.host?.lowercase() ?: return false
    // camo 是 GitHub 的图片代理：路径是一串 hex、没有扩展名，只能按 host 认
    if (host == "camo.githubusercontent.com") return true
    return hasImageExtension(parsed.path)
}

// ── HTML 基准与 URL 归一化（纯 Kotlin，可单测） ──

/**
 * README WebView 的高度上限 —— **只用于挡异常上报，不是显示上限**。
 *
 * 上一版这里是 `20_000`，注释写着「超出部分由 WebView 内部滚动」—— 那个前提在 `LazyColumn`
 * 的 item 里不成立：外层列表把这一项滚过去就直接进下一节，被钳掉的部分**在 App 里没有任何入口**。
 * 真机表现（2026-09）：本仓库自己那份 94KB 的 README 渲染高度 ≈45k~58k px（模型估算 44.7k），
 * 于是正文在一张表格中间被切断，紧接着就是「许可证 License」，后 2/3 读不到。
 * 这与「正文 WebView 的高度等于整篇内容高度，滚动交给外层原生列表」的架构约定也不一致
 * （见 `docs/specs/modules-design.md` §1）。
 *
 * 现在它只挡「脚本取到离谱值」这类异常：200k px ≈ 能放 700KB 级中文正文，正常 README 碰不到；
 * 真碰到时钳住也比把内容藏起来强（那时 WebView 至少还能在内部滚）。
 */
private const val MAX_README_HEIGHT = 200_000

/** 从 GitHub 返回的 HTML 里取 README 路径（`<div id="readme" data-path="docs/README.md">`）。 */
private val README_WRAPPER_PATH_RE = Regex("<[^>]*id=\"readme\"[^>]*data-path=\"([^\"]+)\"")
private val README_PATH_RE = Regex("data-path=\"([^\"]+)\"")

/**
 * 取 README 真实路径。
 *
 * 先认 `id="readme"` 外层容器上的 `data-path`，再退回「文档里第一个 data-path」：
 * 后者在 README 正文自己贴了一段含 `data-path` 的 HTML 时会取错路径，
 * 而 README 路径决定相对图片/链接的基准目录 —— 取错就是整篇图片错位。
 */
internal fun readmePathOf(html: String): String =
    (README_WRAPPER_PATH_RE.find(html) ?: README_PATH_RE.find(html))
        ?.groupValues?.get(1)?.takeIf { it.isNotBlank() } ?: "README.md"

/** README 所在目录（`docs/README.md` → `docs/`；根目录 README → 空串）。 */
internal fun baseDirOf(path: String): String = path.substringBeforeLast('/', "").let {
    if (it.isEmpty()) "" else "$it/"
}

/** 轻量 URL 解析（不依赖 Android Uri，便于 JVM 单测）。 */
internal data class SimpleUrl(val host: String?, val path: String?)

/**
 * 解析 URL 的 host / path。
 *
 * `java.net.URI` 对未编码的空格 / 非 ASCII 会抛异常（`![](我的 图.png)` 这类源文档很常见），
 * 直接返回 null 会让「鉴权 + 磁盘缓存」整条链路静默失效（私有仓库图片裂图）。
 * 因此解析失败时退回手工拆分，至少把 host / path 拿到。
 */
internal fun parseUrl(url: String): SimpleUrl? {
    runCatching {
        val uri = java.net.URI(url)
        return SimpleUrl(uri.host, uri.path)
    }
    val rest = url.substringAfter("://", "")
    if (rest.isEmpty()) return null // 相对 URL / 非 http(s)：保持原语义（null）
    val host = rest.substringBefore('/').substringBefore('?').substringBefore('#')
    if (host.isEmpty()) return null
    val path = "/" + rest.substringAfter('/', "").substringBefore('?').substringBefore('#')
    return SimpleUrl(host, path)
}

/**
 * raw 形态用的 ref 段（空分支回退 HEAD）。
 * 编码复用 [encodePath]（`:core-json`）：逐段编码且保留 `/`，分支名里的 `/` 必须原样留在 URL 中。
 */
internal fun rawRef(branch: String): String = encodePath(branch.ifBlank { "HEAD" })

/** README 所在目录的 raw 基准 URL（相对图片/链接的解析基准）。 */
internal fun rawBaseUrl(host: String, owner: String, repo: String, branch: String, baseDir: String): String =
    "https://$host/$owner/$repo/raw/${rawRef(branch)}/${encodePath(baseDir)}"

/** 同文档锚点：URL 与文档基准只差 fragment（WebView 自己滚动，不进 App 路由）。 */
internal fun isSameDocumentAnchor(url: String, documentUrl: String): Boolean {
    val i = url.indexOf('#')
    if (i < 0) return false
    val before = url.substring(0, i)
    if (before == documentUrl.substringBefore('#')) return true
    // 某些 WebView 版本会把 loadDataWithBaseURL 的 data 文档报成 about:blank / data:…
    // 只有 fragment 的跳转仍应交给 WebView 自己滚动。
    return before == "about:blank" || before.startsWith("data:")
}

/**
 * 导航 URL 归一化：文档基准是 raw 形态，相对链接会被解析成 `/{o}/{r}/raw/{b}/…`，
 * 这里还原成网页端形态（blob/tree），`resolveLink` 才能给出文件跳转目标。
 */
internal fun toNavigationUrl(url: String, host: String, owner: String, repo: String, branch: String): String? {
    val parts = githubRepoParts(url, host, owner, repo) ?: return null
    val (ownerSeg, repoSeg, kind, rest) = parts
    if (kind == "blob" || kind == "tree") return null // 已是网页形态
    val ref = rawRef(branch)
    if (!rest.startsWith("$ref/")) return null
    val file = rest.substring(ref.length + 1)
    if (file.isEmpty()) return null
    // 末尾 `/` 判目录（对齐 docs/specs/html-parser-design.md §5.1，与 Rust 侧 resolve_relative 同一条判定）
    val target = if (file.endsWith("/")) "tree" else "blob"
    return "https://$host/$ownerSeg/$repoSeg/$target/$ref/$file"
}

/**
 * 图片请求归一化：`/{o}/{r}/(blob|raw)/{b}/…` → raw 字节地址。
 * github.com 走 `raw.githubusercontent.com`（直连，避免 302 丢鉴权头）；GHE 走自身 raw 路径。
 */
internal fun rawImageUrl(url: String, host: String, owner: String, repo: String, branch: String): String? {
    val parsed = parseUrl(url) ?: return null
    val urlHost = parsed.host?.lowercase() ?: return null
    if (urlHost == "raw.githubusercontent.com") return url
    if (urlHost != host.lowercase()) return null
    val parts = githubRepoParts(url, host, owner, repo) ?: return null
    val (ownerSeg, repoSeg, _, rest) = parts
    val ref = rawRef(branch)
    if (!rest.startsWith("$ref/")) return null
    val file = rest.substring(ref.length + 1)
    if (file.isEmpty()) return null
    return if (host.equals("github.com", ignoreCase = true)) {
        "https://raw.githubusercontent.com/$ownerSeg/$repoSeg/$ref/$file"
    } else {
        "https://$host/$ownerSeg/$repoSeg/raw/$ref/$file"
    }
}

/** 拆出 `/{o}/{r}/{kind}/{rest…}`（owner/repo 大小写不敏感，返回 URL 中的原始大小写）。 */
internal fun githubRepoParts(
    url: String,
    host: String,
    owner: String,
    repo: String,
): GitHubRepoParts? {
    val parsed = parseUrl(url) ?: return null
    if (!parsed.host.equals(host, ignoreCase = true)) return null
    val path = parsed.path ?: return null
    // 只去掉前导 `/`，保留末尾 `/` —— 它是「目录链接」的唯一信号（raw 形态没有 tree 段）
    val segs = path.trimStart('/').split('/')
    if (segs.size < 4) return null
    if (!segs[0].equals(owner, ignoreCase = true) || !segs[1].equals(repo, ignoreCase = true)) return null
    val kind = segs[2].lowercase()
    if (kind != "blob" && kind != "raw" && kind != "tree") return null
    return GitHubRepoParts(segs[0], segs[1], kind, segs.drop(3).joinToString("/"))
}

internal data class GitHubRepoParts(val owner: String, val repo: String, val kind: String, val rest: String)

/** `Accept` 以 `image/` 开头即视为图片（camo 等无扩展名地址只能靠它）。 */
internal fun isImageAccept(accept: String?): Boolean = accept?.startsWith("image/") == true

/** 扩展名兜底判定。 */
internal fun hasImageExtension(path: String?): Boolean {
    val lower = path?.lowercase() ?: return false
    return IMAGE_EXTENSIONS.any { lower.endsWith(it) }
}

/** 是否图片子资源：优先看 `Accept`（camo 等无扩展名地址也能命中），扩展名兜底。 */
/** 被拦截的子资源：返回空响应，**不**把请求交回 WebView（否则它会带 Cookie 再发一次）。 */
private fun blockedResponse(status: Int): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "utf-8",
    status,
    if (status == 404) "Not Found" else "Blocked",
    mapOf("Cache-Control" to "no-store"),
    java.io.ByteArrayInputStream(ByteArray(0)),
)

private fun isImageRequest(url: String, request: WebResourceRequest): Boolean {
    val accept = request.requestHeaders?.entries
        ?.firstOrNull { it.key.equals("Accept", ignoreCase = true) }?.value
    return isImageAccept(accept) || hasImageExtension(parseUrl(url)?.path)
}

private val IMAGE_EXTENSIONS = listOf(
    ".svg", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".bmp", ".ico", ".avif", ".apng",
)

/** 导入字体 id 的形状（与壳的字体存储哈希规则一致）：只认 12 位小写十六进制。 */
private val USER_FONT_ID = Regex("^[a-f0-9]{12}$")

/**
 * 字体字节的响应（内置与导入共用）。
 *
 * 两件事必须一起给：`Access-Control-Allow-Origin`（跨源字体是 CORS 模式，缺了 Chromium
 * 会静默丢弃已经下载的字节）与强缓存（同一个 URL 的字节永不改变 —— 内置资产固定，
 * 导入项的 URL 里带内容哈希）。
 */
private fun fontResponse(open: () -> InputStream): WebResourceResponse? = runCatching {
    WebResourceResponse(
        "font/ttf",
        null,
        200,
        "OK",
        mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Cache-Control" to "public, max-age=31536000, immutable",
        ),
        open(),
    )
}.getOrNull()

/**
 * README 正文 CSS（`assets` 资产，运行期不变）。
 *
 * 读一次就常驻内存：这段以前每次进入正文页都读一遍盘，而它**永远返回同一份内容**。
 */
@Volatile
private var cachedMarkdownCss: String? = null

private fun markdownCss(context: Context): String = cachedMarkdownCss ?: runCatching {
    context.assets.open("github-markdown-light.css").bufferedReader().use { it.readText() }
}.getOrDefault("").also { cachedMarkdownCss = it }

/**
 * 正文的字体覆盖（内置霞鹜文楷档；导入项走 [fontFaceCss] 的通用版本）。
 *
 * ## 为什么是一整段 CSS 而不是只加 `@font-face`
 *
 * GitHub 的 markdown CSS 给 `.markdown-body` 显式设了系统字体栈；只声明 `@font-face`
 * 的话字体根本不会被引用。这里在**它之后**再写一条同特异性的 `.markdown-body` 规则，
 * 顺序胜出，且不改动 `github-markdown-light.css` 本体（那份 CSS 是对上游的裁剪副本，
 * 掺进应用策略后就没法再和上游对账）。
 *
 * ## 为什么等宽文本要单独排除
 *
 * 代码块 / 行内代码 / `kbd` 表达的是「字面内容」，字形宽度参与对齐判断；文楷不是等宽字体，
 * 换过去会把 `|` 对齐的表格、缩进敏感的 diff 全打散。所以 `code / pre / kbd / samp / tt`
 * 明确回落到系统等宽栈 —— 这是**换阅读字体**，不是全局替换字体。
 *
 * ## `font-display: swap`
 *
 * 24.9MB 的字体不会在首屏前就绪；`swap` 让正文先用系统字体画出来，字体就绪后再换。
 * 正文高度由 `README_ENHANCE_JS` 的 `document.fonts.ready` 触发重测，不会因换字体而裁切。
 */
internal fun wenkaiFontCss(): String =
    fontFaceCss(WENKAI_FONT_FAMILY, WENKAI_WEB_URL, formatHint = "truetype")

/**
 * 当前档位对应的正文 CSS；系统字体返回空串（不注入任何覆盖，与加字体之前一致）。
 *
 * 导入字体的 `@font-face` 不写 `format(...)` 提示：TTF 与 OTF(CFF) 的容器都是 sfnt，
 * 写死 `format("truetype")` 会把合法的 OTF 说成别的类型；Chromium 会自己嗅探。
 */
internal fun bodyFontCss(context: Context, pick: BrowseFontPick, fonts: BrowseFonts): String = when (pick) {
    BrowseFontPick.System -> ""
    BrowseFontPick.Wenkai -> if (fonts.isBuiltinInstalled(context)) wenkaiFontCss() else ""
    is BrowseFontPick.Imported -> {
        val file = fonts.userFile(context, pick.id)
        if (file == null) "" else fontFaceCss(USER_FONT_FAMILY, userFontWebUrl(pick.id, file.length()), null)
    }
}

/**
 * 正文的字体覆盖（`@font-face` + `.markdown-body` 规则 + 等宽排除）。
 *
 * ## 为什么是一整段 CSS 而不是只加 `@font-face`
 *
 * GitHub 的 markdown CSS 给 `.markdown-body` 显式设了系统字体栈；只声明 `@font-face`
 * 的话字体根本不会被引用。这里在**它之后**再写一条同特异性的 `.markdown-body` 规则，
 * 顺序胜出，且不改动 `github-markdown-light.css` 本体（那份 CSS 是对上游的裁剪副本，
 * 掺进应用策略后就没法再和上游对账）。
 *
 * ## 为什么等宽文本要单独排除
 *
 * 代码块 / 行内代码 / `kbd` 表达的是「字面内容」，字形宽度参与对齐判断；文楷不是等宽字体，
 * 换过去会把 `|` 对齐的表格、缩进敏感的 diff 全打散。所以 `code / pre / kbd / samp / tt`
 * 明确回落到系统等宽栈 —— 这是**换阅读字体**，不是全局替换字体。
 *
 * ## `font-display: swap`
 *
 * 字体（内置 24.9MB / 导入的也可能几十 MB）不会在首屏前就绪；`swap` 让正文先用系统字体
 * 画出来，字体就绪后再换。正文高度由 `README_ENHANCE_JS` 的 `document.fonts.ready` 触发重测，
 * 不会因换字体而裁切。
 */
private fun fontFaceCss(family: String, url: String, formatHint: String?): String {
    val format = formatHint?.let { """ format("$it")""" }.orEmpty()
    return """
@font-face {
  font-family: "$family";
  src: url("$url")$format;
  font-weight: 400;
  font-style: normal;
  font-display: swap;
}
body, .markdown-body {
  font-family: "$family", -apple-system, BlinkMacSystemFont, "Segoe UI", "Noto Sans",
               Helvetica, Arial, sans-serif;
}
code, pre, kbd, samp, tt, .highlight, .highlight pre, .highlight code {
  font-family: ui-monospace, SFMono-Regular, "SF Mono", Menlo, Consolas, "Liberation Mono", monospace;
}
""".trimIndent()
}

/**
 * 包裹 GitHub HTML：注入 viewport + Primer markdown CSS + 渲染增强脚本 + 翻译页面资产。
 *
 * 这里只做**拼装**：渲染增强脚本（高度/锚点/宽图）属于正文渲染，留在本文件；
 * 译文样式与页面脚本属于翻译功能，由壳注入的 [com.branchbase.browse.TranslateHost] 装载
 * （`assets/translate/` 下的 CSS 与脚本）。这样「改译文样式」不需要动正文渲染器。
 *
 * ⚠️ 纯 CPU + 资产读盘，**调用点不要放主线程**（见 [ReadmeWebView] 里的 LaunchedEffect）。
 */
private fun wrapHtml(
    body: String,
    documentBase: String,
    context: Context,
    translate: TranslateAssets,
    dark: Boolean,
    fontCss: String,
): String {
    val css = markdownCss(context)
    // 相对 src/href 一次性改写成绝对地址：文档本身挂在虚拟 origin 上，相对路径在
    // 虚拟 origin 下没有意义；绝对化之后由 shouldInterceptRequest 代取（见那里）。
    val safeBody = absolutizeHtmlUrls(body, documentBase)
    // 每次加载随机 nonce：只有我们拼进去的四个脚本能执行，GitHub HTML 里即使混进
    // <script>/onclick 也会被 CSP 拦掉；javascript: 链接同样被禁。
    val nonce = java.util.UUID.randomUUID().toString().replace("-", "")
    return """
        <!DOCTYPE html><html><head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta name="color-scheme" content="${if (dark) "dark" else "light"}">
        <meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src https: data:; style-src 'unsafe-inline'; script-src 'nonce-$nonce'; font-src https: data:; connect-src 'none'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none';">
        <style>
        /* color-scheme 只影响滚动条 / 表单控件的 UA 配色，
           它**不**改变 prefers-color-scheme —— 后者是「系统偏好」，由 uiMode 决定，
           与应用里可强制切换的主题档位可以不一致。GitHub 的暗色图源
           （<picture><source media="(prefers-color-scheme: dark)">）因此需要脚本按
           [BB_DARK] 手动纠正，见 README_ENHANCE_JS 的 fixThemedPictures()。 */
        html { color-scheme: ${if (dark) "dark" else "light"}; }
        body { margin: 0; padding: 16px; -webkit-text-size-adjust: 100%; }
        $css
        ${if (dark) README_DARK_CSS else ""}
        /* 正文字体：必须排在 GitHub 的 markdown CSS **之后** —— 它给 .markdown-body
           设了 font-family，同等特异性下后写的规则才生效。 */
        $fontCss
        /* GitHub 新自定义元素兜底（github-markdown-css 可能缺失的规则） */
        themed-picture, picture { display: inline-block; }
        .markdown-heading { position: relative; }
        .markdown-heading .anchor { float: left; margin-left: -20px; opacity: 0; }
        .markdown-heading:hover .anchor { opacity: 1; }
        ${translate.css}
        </style></head><body>$safeBody
        <script nonce="$nonce">window.BB_DARK = $dark;</script>
        <script nonce="$nonce">$README_ENHANCE_JS</script>
        <script nonce="$nonce">${translate.configScript}</script>
        <script nonce="$nonce">${translate.js}</script></body></html>
    """.trimIndent()
}

/**
 * 把正文 HTML 里的相对 `src` / `href` / `poster` / `srcset` 改写成绝对地址。
 *
 * ## 为什么要改写
 *
 * WebView 的文档 origin 是虚拟源 `README_ORIGIN`（不可路由）；如果仍让相对路径按文档
 * 基准解析，它们会变成 `https://readme.branchbase.local/...`，而不是 GitHub 的 raw 地址。
 * 绝对化之后：
 * - 图片 → `shouldInterceptRequest` 按 host 决定是否带 token、并落磁盘缓存；
 * - 链接 → `shouldOverrideUrlLoading` 仍走原来的 `toNavigationUrl` / `resolveLink` 分类。
 *
 * 只处理相对地址；`#` 锚点、`data:`、`mailto:`、`tel:`、`javascript:` 与已绝对的 http(s)
 * 原样保留（后两类由导航守卫统一拦截）。
 */
internal fun absolutizeHtmlUrls(html: String, documentBase: String): String {
    val withAttrs = HTML_URL_ATTR.replace(html) { m ->
        val resolved = resolveRelativeUrl(documentBase, m.groupValues[3]) ?: return@replace m.value
        "${m.groupValues[1]}=${m.groupValues[2]}$resolved${m.groupValues[2]}"
    }
    return HTML_SRCSET.replace(withAttrs) { m ->
        val quote = m.groupValues[1]
        val candidates = m.groupValues[2].split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (candidates.isEmpty()) return@replace m.value
        val rewritten = candidates.joinToString(", ") { candidate ->
            val url = candidate.substringBefore(' ').trim()
            val descriptor = candidate.removePrefix(url).trim()
            val resolved = resolveRelativeUrl(documentBase, url)
            if (resolved == null) candidate else if (descriptor.isEmpty()) resolved else "$resolved $descriptor"
        }
        "srcset=$quote$rewritten$quote"
    }
}

private val HTML_URL_ATTR = Regex("""(?i)\b(src|href|poster|action)\s*=\s*(["'])([^"']*)\2""")
private val HTML_SRCSET = Regex("""(?i)\bsrcset\s*=\s*(["'])([^"']*)\1""")

/** 相对 URL → 绝对；已是绝对 / 非 http(s) 方案 / 纯锚点时返回 null（保持原样）。 */
internal fun resolveRelativeUrl(documentBase: String, raw: String): String? {
    val value = raw.trim()
    if (value.isEmpty() || value.startsWith("#")) return null
    val lower = value.lowercase()
    if (lower.startsWith("data:") || lower.startsWith("mailto:") || lower.startsWith("tel:") ||
        lower.startsWith("javascript:") || lower.startsWith("blob:")
    ) {
        return null
    }
    if (lower.startsWith("http://") || lower.startsWith("https://")) return null
    return runCatching { java.net.URI(documentBase).resolve(value).toString() }.getOrNull()
}

/**
 * README 渲染增强脚本（原生 JS，无外部依赖）。
 *
 * ① 高度上报：ResizeObserver + 图片 load/error + 字体就绪 + `<details>` 展开 → 去抖上报
 *    （徽章 / 统计卡 / 图表晚加载导致的裁切与留白都靠它消除）。
 * ② 锚点修复：GitHub 输出 `id="user-content-x"` 而 `href="#x"`，浏览器找不到目标 → 改写 href。
 * ③ Mermaid 图表：GitHub API 只返回高亮源码（`div.highlight-source-mermaid`），加标题条说明。
 * ④ 暗色图源纠正：应用主题 ≠ 系统 uiMode 时，按 `BB_DARK` 手动选定 `<picture>` 的图源。
 *
 * **不再改图片尺寸 / 位置**：曾有一版把超宽图片包进横向滚动容器并强制原始像素宽，
 * 结果把「一行 4 张徽章」拆成一张一行且奇大。图片尺寸一律由 CSS（`max-width: 100%`）
 * 与作者声明决定，脚本只读不写。
 */
private val README_ENHANCE_JS = """
(function () {
  var lastReported = -1;
  var scheduled = false;

  // 只取 body 的高度：documentElement.scrollHeight 在「视口比内容高」时会回吐视口高度，
  // 导致折叠 <details> 后高度降不下来（底部留白）。body.scrollHeight 始终是内容高度。
  function docHeight() {
    var b = document.body;
    if (!b) return 0;
    // +8：兜住末元素 margin 塌陷 / 亚像素取整，宁可多几像素也不要裁掉内容
    return Math.ceil(b.scrollHeight) + 8;
  }

  function report() {
    var h = docHeight();
    if (h > 0 && h !== lastReported) {
      lastReported = h;
      try { BBReadme.reportHeight(h); } catch (e) {}
    }
  }

  function schedule() {
    if (scheduled) return;
    scheduled = true;
    requestAnimationFrame(function () { scheduled = false; report(); });
  }

  function fixAnchors() {
    var links = document.querySelectorAll('a[href^="#"]');
    for (var i = 0; i < links.length; i++) {
      var a = links[i];
      var id = (a.getAttribute('href') || '').slice(1);
      if (!id || document.getElementById(id)) continue;
      if (document.getElementById('user-content-' + id)) {
        a.setAttribute('href', '#user-content-' + id);
      }
    }
  }

  function decorateMermaid() {
    var blocks = document.querySelectorAll('.highlight-source-mermaid');
    for (var i = 0; i < blocks.length; i++) {
      var b = blocks[i];
      if (b.getAttribute('data-bb-chart')) continue;
      b.setAttribute('data-bb-chart', '1');
      var head = document.createElement('div');
      head.className = 'bb-chart-head';
      head.textContent = 'Mermaid 图表 · 源码';
      b.insertBefore(head, b.firstChild);
    }
  }

  // ⚠️ 这里**不再**做「超宽图片 → 原始像素宽 + 横向滚动容器」的处理（.bb-scroll-x 已移除）。
  // 那套逻辑造成过一次真实回归：GitHub 把徽章 / 头像行输出成 `<p>` 里一串 `<a><img></a>`，
  // 而它是**块级**容器 + 强制 `naturalWidth` —— 结果是
  // 「网页端一排 4 张图 → App 里一张一行、且奇大」，并覆盖作者自己的 width 属性
  // （28px 的 logo、250×55 的徽章部件全被放大）。
  // 现在图片完全交给 CSS 的 `max-width: 100%`（与 GitHub 网页一致）：
  // 行内流不被打断，尺寸以作者声明为准。

  // ── 暗色图源纠正 ──
  // GitHub 把 `#gh-dark-mode-only` 图片渲染成
  // <picture><source media="(prefers-color-scheme: dark)" srcset="…"><img src="…"></picture>。
  // WebView 的 prefers-color-scheme 跟随**系统** uiMode，而 App 的主题档位可以
  // 「系统浅色 + 强制深色」（或反过来）——不一致时暗色图源永远不生效（深色页面里冒出白底图）。
  // 这里按 App 的真实主题选定图源，并移除 <source>，防止浏览器重新覆盖选择结果。
  function fixThemedPictures() {
    var nodes = document.querySelectorAll('picture, themed-picture');
    for (var i = 0; i < nodes.length; i++) {
      var node = nodes[i];
      if (node.getAttribute('data-bb-themed')) continue;
      var img = node.querySelector('img');
      if (!img) continue;
      node.setAttribute('data-bb-themed', '1');
      var sources = node.querySelectorAll('source');
      if (!sources.length) continue;
      var dark = window.BB_DARK === true;
      var want = null;
      for (var j = 0; j < sources.length; j++) {
        var media = sources[j].getAttribute('media') || '';
        var value = sources[j].getAttribute('srcset') || sources[j].getAttribute('src') || '';
        if (!value) continue;
        var themed = media.indexOf('prefers-color-scheme') >= 0;
        var isDark = themed && media.indexOf('dark') >= 0;
        var isLight = themed && media.indexOf('light') >= 0;
        if ((dark && isDark) || (!dark && isLight)) want = value.split(' ')[0];
      }
      if (!want) continue;
      for (var k = sources.length - 1; k >= 0; k--) {
        sources[k].parentNode.removeChild(sources[k]);
      }
      img.removeAttribute('srcset');
      img.setAttribute('src', want);
    }
  }

  function decorate() { fixAnchors(); decorateMermaid(); fixThemedPictures(); }

  // ── 点图放大 ──
  // 只处理**没被链接包住**的图片：包在 <a> 里的图片点击是导航（徽章 → 仓库页、
  // 截图 → 图片地址），后者由原生侧在 shouldOverrideUrlLoading 里按「是不是图片」决定，
  // 这里抢过来会把「点徽章」也变成弹图。
  // 太小的图（徽章 / 图标 / 头像）也不弹：弹出来只是一张糊的小图。
  document.addEventListener('click', function (e) {
    var el = e.target;
    if (!el || el.tagName !== 'IMG') return;
    for (var p = el.parentNode; p && p !== document.body; p = p.parentNode) {
      if (p.tagName === 'A') return;
    }
    if ((el.naturalWidth || 0) < 240 || (el.naturalHeight || 0) < 120) return;
    try { BBImage.openImage(el.currentSrc || el.src, el.alt || ''); } catch (err) {}
  }, true);

  if (window.ResizeObserver && document.documentElement) {
    try { new ResizeObserver(schedule).observe(document.documentElement); } catch (e) {}
  }
  document.addEventListener('load', function (e) {
    var t = e.target;
    if (t && t.tagName === 'IMG') { fixThemedPictures(); schedule(); }
  }, true);
  document.addEventListener('error', function (e) {
    var t = e.target;
    if (t && t.tagName === 'IMG') schedule();
  }, true);
  document.addEventListener('toggle', schedule, true);
  if (document.fonts && document.fonts.ready) { document.fonts.ready.then(schedule); }

  decorate();
  report();
  schedule();
  window.addEventListener('load', function () {
    decorate();
    report();
    schedule();
    setTimeout(schedule, 300);
    setTimeout(schedule, 1000);
  });
})();
""".trimIndent()

/**
 * 高度上报桥（`@JavascriptInterface`，只暴露一个整型上报方法）。
 *
 * 翻译桥不在这里 —— 它由壳注入（[com.branchbase.browse.TranslateHost.createBridge]），
 * 本文件只负责把它注册到 WebView 并把结果/状态转成 JS 调用。
 */
private class HeightBridge {
    @Volatile
    var onHeight: ((Int) -> Unit)? = null

    @JavascriptInterface
    fun reportHeight(height: Int) {
        onHeight?.invoke(height)
    }
}

/**
 * 图片点击桥（`@JavascriptInterface`）：页面里**没被链接包住**的图片，点一下弹查看器。
 *
 * 包在 `<a>` 里的图片不走这里 —— 那些点击是导航（徽章去仓库页、截图去图片地址），
 * 由 `shouldOverrideUrlLoading` 分类处理，避免把「点徽章」也变成弹图。
 */
private class ImageClickBridge {
    @Volatile
    var onOpenImage: ((String, String) -> Unit)? = null

    @JavascriptInterface
    fun openImage(url: String, alt: String) {
        if (url.isBlank()) return
        onOpenImage?.invoke(url, alt)
    }
}

// ── 图片缓存（README 内图片落盘，二次进入零网络） ──

/**
 * README 图片磁盘缓存。
 *
 * 为什么不用 WebView 自带缓存：带 token 取图必须由 `shouldInterceptRequest` 自己发请求
 * （WebView 的请求头无法追加 Authorization），自取会绕过它的 HTTP 缓存。这里按 URL 落盘
 * （`cacheDir/readme_images`，与 Coil 的 `image_cache` 分开，避免互相驱逐），上限 [MAX_BYTES]。
 */
private class ReadmeImageCache(private val context: Context, private val services: BrowseServices) {

    private val dir: File get() = File(context.cacheDir, DIR).apply { mkdirs() }

    /**
     * 命中缓存直接返回；否则自己拉取、原子落盘后再返回。
     *
     * **鉴权按每一跳重判**（`authorizationFor`）：GitHub 的 raw 地址可能 302 到
     * objects.githubusercontent.com / S3，那一跳不能再带 token；`HttpURLConnection` 的
     * `instanceFollowRedirects` 会把请求头带过去，所以这里手动跟随并逐跳调用策略。
     *
     * 失败返回 null；调用方会返回一个空的 204/404，**不把请求交回 WebView**（否则 WebView
     * 会用自己那份 Cookie 再发一次，破坏「正文页不携带 Cookie」的边界）。
     */
    fun load(url: String, token: String, accountHost: String, referer: String): WebResourceResponse? {
        val sha = sha1(url)
        // 文件名后缀即 MIME 依据（缓存命中时拿不到响应头，只能靠后缀）
        findCached(sha)?.let { return response(it) }
        // 临时文件名有两个硬约束：
        // ① 不能以 sha 开头（否则会被 findCached 误判成已缓存）；
        // ② **每次请求唯一** —— 同一张图并发未命中时，两条线程共写一个临时文件会互相截断，
        //    先改名的那份会把交错内容固化成永久缓存（缓存命中路径只按 URL 直接返回，永不重校验）。
        val tmp = File(dir, "tmp-$sha-${UUID.randomUUID()}")
        return try {
            var current = url
            var redirects = 0
            var contentType: String? = null
            while (true) {
                val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    // 手动跟：每一跳重新决定 Authorization，跨域那跳自然不带 token
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "Branchbase/0.1")
                    setRequestProperty("Referer", referer)
                    services.authorizationFor(current, accountHost, token)?.let {
                        setRequestProperty("Authorization", it)
                    }
                    connectTimeout = 15_000
                    readTimeout = 15_000
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location")
                        if (location.isNullOrBlank() || redirects >= 5) return null
                        redirects++
                        current = URL(URL(current), location).toString()
                        continue
                    }
                    if (code !in 200..299) return null
                    tmp.outputStream().use { out -> conn.inputStream.use { it.copyTo(out) } }
                    contentType = conn.contentType
                } finally {
                    conn.disconnect()
                }
                break
            }
            if (tmp.length() == 0L) {
                tmp.delete()
                return null
            }
            val ext = extOf(current) ?: extOfMime(contentType) ?: "img"
            val target = File(dir, "$sha.$ext")
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.delete()
                return null
            }
            pruneIfNeeded()
            response(target)
        } catch (e: Exception) {
            tmp.delete()
            null
        }
    }

    /**
     * 命中缓存。
     *
     * 超过 [TTL_MS] 就删掉重取：这本缓存按 URL 命中，而响应头里的 `max-age` 只管 WebView
     * 那一层 —— README 里的同名图片在分支上被替换后，App 会一直显示旧图。
     * 命中时刷新 mtime，作为 [pruneIfNeeded] 的「最后访问时间」。
     */
    private fun findCached(sha: String): File? {
        val now = System.currentTimeMillis()
        val hit = dir.listFiles()
            ?.firstOrNull { it.isFile && it.name.startsWith("$sha.") && it.length() > 0 }
            ?: return null
        if (now - hit.lastModified() > TTL_MS) {
            hit.delete()
            return null
        }
        hit.setLastModified(now)
        return hit
    }

    private fun response(file: File): WebResourceResponse = WebResourceResponse(
        mimeTypeOf(file.extension),
        null,
        200,
        "OK",
        mapOf("Cache-Control" to "max-age=86400"),
        FileInputStream(file),
    )

    /** 超出上限时按最后访问时间淘汰，避免缓存无限增长。 */
    private fun pruneIfNeeded() {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_BYTES) return
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total <= MAX_BYTES) return@forEach
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    private fun sha1(url: String): String =
        MessageDigest.getInstance("SHA-1").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }

    /**
     * 从 URL 路径取扩展名（GitHub 仓库内图片基本都有后缀）。
     *
     * 必须校验「只含字母数字」：`path.substringAfterLast('.')` 在
     * `/…/img.v2/logo` 这类路径上会取出 `v2/logo`，长度检查（≤5）也会放过它，
     * 拼进文件名就得到带 `/` 的非法路径 —— `renameTo` 必然失败，
     * 图片退化成「无鉴权匿名加载」，私有仓库直接裂图。
     */
    private fun extOf(url: String): String? {
        val segment = parseUrl(url)?.path?.lowercase()?.substringAfterLast('/', "") ?: return null
        val ext = segment.substringAfterLast('.', "")
        return ext.takeIf { it.isNotEmpty() && it.length <= 5 && it.all { c -> c.isLetterOrDigit() } }
    }

    private fun extOfMime(contentType: String?): String? = when (contentType?.substringBefore(';')?.trim()) {
        "image/svg+xml" -> "svg"
        "image/png" -> "png"
        "image/jpeg" -> "jpg"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/bmp" -> "bmp"
        "image/x-icon", "image/vnd.microsoft.icon" -> "ico"
        "image/avif" -> "avif"
        "image/apng" -> "apng"
        else -> null
    }

    private fun mimeTypeOf(ext: String): String = when (ext.lowercase()) {
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "ico" -> "image/x-icon"
        "avif" -> "image/avif"
        "apng" -> "image/apng"
        else -> "image/*"
    }

    private companion object {
        const val DIR = "readme_images"
        const val MAX_BYTES = 32L * 1024 * 1024
        /** 缓存有效期：与响应头里写给 WebView 的 max-age 对齐（一天）。 */
        const val TTL_MS = 24L * 60 * 60 * 1000
    }
}

// ── WebViewClient ──

/** README 链接拦截 + 图片鉴权。 */
private class ReadmeWebViewClient(
    private val services: BrowseServices,
    private val host: String,
    private val owner: String,
    private val repo: String,
    private val branch: String,
    private val login: String,
    private val token: String,
    private val baseDir: String,
    private val documentUrl: String,
    private val imageCache: ReadmeImageCache,
    /** 内置字体文件（按需下载到 `filesDir/fonts/builtin/`）；只在 WebView 请求字体 URL 时读。 */
    private val builtinFontFile: () -> File?,
    /** 导入字体：id → 磁盘文件；文件已被删除时返回 null（页面回落系统字体）。 */
    private val userFontFile: (String) -> File?,
    private val onLinkClick: (Destination) -> Unit,
    private val onImageClick: (String, String) -> Unit,
    private val onHeightMeasured: (Int) -> Unit,
    /** 页面加载完成（572：补发一次原生可见区间）。 */
    private val onPageFinished: () -> Unit = {},
    /** 文档装载完成（608：页面据此读正文里的小标题等）。 */
    private val onDocumentReady: () -> Unit = {},
) : WebViewClient() {

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        services.log("正文 onReceivedError ${error.errorCode} ${error.description} ${request.url}", "正文")
    }

    override fun onPageFinished(view: WebView, url: String?) {
        super.onPageFinished(view, url)
        services.log("正文 onPageFinished ${url ?: ""}", "正文")
        // 兜底测量：注入脚本上报失败（JS 关闭 / 桥异常）时仍有高度
        measureHeight(view)
        view.postDelayed({ measureHeight(view) }, 800)
        onPageFinished()
        onDocumentReady()
    }

    /**
     * 交给查看器的图片地址：统一归一到 raw 字节地址。
     *
     * `github.com/…/blob|raw/…` 会 302 到 raw.githubusercontent.com，而 OkHttp 跟随**跨域**
     * 重定向时会丢掉 `Authorization` —— 私有仓库的图在查看器里就 404 了。
     * 页面内的图片没这个问题（走 `shouldInterceptRequest` 自己取），查看器是独立请求，必须自己归一。
     */
    private fun viewerUrlFor(url: String): String = rawImageUrl(url, host, owner, repo, branch) ?: url

    private fun measureHeight(view: WebView) {
        runCatching {
            view.evaluateJavascript("document.body ? document.body.scrollHeight : 0") { result ->
                val h = result.trim().trim('"').toIntOrNull() ?: 0
                services.log("正文 兜底测量 h=$h", "正文")
                if (h > 0) onHeightMeasured(h)
            }
        }
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val requestUrl = request.url.toString()
        // 同文档锚点（目录/标题跳转）→ 交给 WebView 自己滚动
        if (isSameDocumentAnchor(requestUrl, documentUrl)) return false

        // 相对链接在 raw 基准下会解析成 /{o}/{r}/raw/{b}/… → 还原为 blob/tree 再分类
        val url = toNavigationUrl(requestUrl, host, owner, repo, branch) ?: requestUrl
        // native 符号缺失（.so 未重编译）/ 序列化失败都不能把 URL 交回 WebView：
        // 那会让 README 视图自己导航到 raw 地址，页面被替换且退不回来。
        // 解析失败一律「拦截但不处理」——点了没反应，好过页面被毁。
        val json = runCatching {
            services.resolveLink(url, host, owner, repo, branch, baseDir, login)
        }.getOrNull() ?: return true
        val dest = runCatching { parseDestination(JSONObject(json)) }.getOrNull() ?: return true

        return when (dest.type) {
            // 站外 → 先判是不是图片：README 里点截图（<a> 包着 <img>，href 指向图片本身）
            // 在浏览器里既不能双指缩放、又要重新登录，这里直接弹应用内查看器
            "external" -> {
                val target = dest.url.takeIf { it.isNotBlank() } ?: url
                if (isImageNavigation(target)) {
                    onImageClick(viewerUrlFor(target), "")
                } else if (isSafeExternalUrl(target)) {
                    runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                } else {
                    services.log("拦截非 http(s) 外链：${target.take(80)}", "正文")
                }
                true
            }
            // 页内锚点 → 让 WebView 自己滚动
            "anchor" -> false
            // raw（README 里的裸 raw 链接）→ 与站外走同一条路（交给系统 / 浏览器处理字节流），
            // 但**分类不同**：raw 目标带 owner / repo / branch / path。图片同样走查看器。
            "raw" -> {
                val target = dest.url.takeIf { it.isNotBlank() } ?: url
                if (isImageNavigation(target)) {
                    onImageClick(viewerUrlFor(target), "")
                } else if (isSafeExternalUrl(target)) {
                    runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                } else {
                    services.log("拦截非 http(s) 外链：${target.take(80)}", "正文")
                }
                true
            }
            // 站内 → 走 App 内部导航
            else -> {
                onLinkClick(dest)
                true
            }
        }
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        // 主文档不拦：`loadDataWithBaseURL` 的正文由 WebView 自己解析。
        // 2026-12-02 真机（WebView 157）实测：这条回调会以 `isForMainFrame=true` 收到
        // `https://readme.branchbase.local/`，落到下面的「空 204」兜底后
        // `document.body.innerHTML` 为 0 —— 正文整块空白（R8 无关，408 同样会中）。
        if (request.isForMainFrame || request.url.toString() == documentUrl) return null
        // 内置字体：**先于** token 判断 —— 这条请求与 GitHub 无关，未登录的正文页同样要用。
        // 用 https 伪主机 + 精确路径，而不是 file://：正文页 allowFileAccess=false，
        // 且文档基准是 raw.githubusercontent.com，file:// 子资源会被 WebView 拦掉。
        if (request.url.host == WENKAI_WEB_HOST) {
            val path = request.url.path.orEmpty()
            if (path == WENKAI_WEB_PATH) {
                // 字体没下载（离线首启 / 用户清过数据）：返回 404，让 `@font-face` 自己失败，
                // 正文按 CSS 里的系统字体栈渲染。不要返回 200 的空体 —— 那会被当成「字体已加载」。
                val file = builtinFontFile() ?: return blockedResponse(404)
                return fontResponse { file.inputStream() }
            }
            // 导入字体：只认 `/userfonts/<12 位小写十六进制>.ttf` 这一种形状。
            // 形状先校验、再拼文件名 —— 路径穿越（`../`）在第一道就被拒，不会碰到文件系统。
            if (path.startsWith(USER_FONT_WEB_PREFIX) && path.endsWith(".ttf")) {
                val id = path.removePrefix(USER_FONT_WEB_PREFIX).removeSuffix(".ttf")
                if (USER_FONT_ID.matches(id)) {
                    val file = userFontFile(id) ?: return null
                    return fontResponse { file.inputStream() }
                }
            }
        }
        val url = request.url.toString()
        // 图片：自己取（按每一跳决定是否带 token），拿到字节再交给 WebView。
        // 站外徽章 / 统计卡同样走这里，但 **不带凭据，也不让 WebView 自己发请求** ——
        // 因此 WebView 那一侧不会把 GitHub Cookie 带给第三方。
        if (isImageRequest(url, request)) {
            val target = rawImageUrl(url, host, owner, repo, branch) ?: url
            return imageCache.load(target, token, host, "https://$host/")
                ?: blockedResponse(404)
        }
        // 其它子资源（外部脚本 / CSS / iframe / XHR）：正文需要的 CSS 与脚本都已内联，
        // 这里一律不交给 WebView —— 既执行不了外部脚本，也不会携带 Cookie 去请求站外。
        return blockedResponse(204)
    }
}

/**
 * README 正文的深色覆盖（`github-markdown-light.css` 是浅色主题，这里整段覆盖）。
 *
 * 覆盖范围：正文/标题颜色、链接、行内代码、代码底与**语法高亮令牌**、引用、表格（含表头底色）、
 * 分隔线、`kbd`、GFM 告警块、Mermaid 源码卡外框。
 *
 * 三条踩过的坑（都是「浅色规则没被覆盖到」而不是「颜色不好看」）：
 * 1. `table th` 的浅色底 `#f6f8fa` 必须一起换掉 —— 只改边框时，`th` 的文字是
 *    `.markdown-body` 的 `#e6edf3`（近白）压在浅灰底上，对比度 1.11:1，表头直接看不见；
 * 2. `.pl-*` 语法令牌是**浅色主题配色**，只换 `<pre>` 背景会让关键字/注释对比度掉到 3.2:1 ~ 3.8:1；
 * 3. `kbd` 与 `.highlight-source-mermaid` 卡片的背景/描边同理，不覆盖会在深色页面里留浅色块。
 *
 * 图片与徽章不动（它们自带底色，强行反色会更糟）；暗色图源的切换由注入脚本按主题选定
 * （见 README_ENHANCE_JS 的 `fixThemedPictures`），不用 CSS 处理。
 */
private val README_DARK_CSS = """
.markdown-body { color: #e6edf3; background: transparent; }
.markdown-body h1, .markdown-body h2, .markdown-body h3,
.markdown-body h4, .markdown-body h5, .markdown-body h6 { color: #e6edf3; border-bottom-color: #21262d; }
.markdown-body p, .markdown-body li, .markdown-body td, .markdown-body dd { color: #c9d1d9; }
.markdown-body a { color: #2f81f7; }
.markdown-body strong { color: #e6edf3; }
.markdown-body code, .markdown-body tt { background: #161b22; color: #e6edf3; }
.markdown-body pre, .markdown-body .highlight { background: #161b22 !important; }
.markdown-body pre code { color: #e6edf3; }
.markdown-body blockquote { color: #8b949e; border-left-color: #30363d; }
.markdown-body table th, .markdown-body table td { border-color: #30363d; }
.markdown-body table tr { background: transparent; border-top-color: #21262d; }
.markdown-body table tr:nth-child(2n) { background: #161b22; }
.markdown-body table th { background-color: #21262d; color: #e6edf3; }
.markdown-body hr { background-color: #30363d; }
.markdown-body img { background: transparent; }
.markdown-body kbd {
  color: #e6edf3;
  background-color: #161b22;
  border-color: #30363d;
  box-shadow: inset 0 -1px 0 #30363d;
}
.markdown-body .highlight-source-mermaid { background-color: #161b22; border-color: #30363d; }
.markdown-body .bb-chart-head { background: #21262d; color: #8b949e; border-color: #30363d; }
/* 语法令牌：对齐 Primer 暗色，替换浅色主题的 pl-* 配色 */
.markdown-body .pl-k { color: #ff7b72; }
.markdown-body .pl-c1 { color: #79c0ff; }
.markdown-body .pl-ent { color: #7ee787; }
.markdown-body .pl-en { color: #d2a8ff; }
.markdown-body .pl-s, .markdown-body .pl-s1, .markdown-body .pl-s2, .markdown-body .pl-sr { color: #a5d6ff; }
.markdown-body .pl-c, .markdown-body .pl-cm { color: #8b949e; }
.markdown-body .pl-v, .markdown-body .pl-sm, .markdown-body .pl-mi { color: #ffa657; }
.markdown-body .pl-e, .markdown-body .pl-ii { color: #ffa657; }
/* GFM 告警块：语义色对齐 Primer 暗色 */
.markdown-body .markdown-alert { border-left-color: #30363d; }
.markdown-body .markdown-alert.markdown-alert-note { border-left-color: #2f81f7; }
.markdown-body .markdown-alert.markdown-alert-note .markdown-alert-title { color: #2f81f7; }
.markdown-body .markdown-alert.markdown-alert-tip { border-left-color: #3fb950; }
.markdown-body .markdown-alert.markdown-alert-tip .markdown-alert-title { color: #3fb950; }
.markdown-body .markdown-alert.markdown-alert-important { border-left-color: #a371f7; }
.markdown-body .markdown-alert.markdown-alert-important .markdown-alert-title { color: #a371f7; }
.markdown-body .markdown-alert.markdown-alert-warning { border-left-color: #d29922; }
.markdown-body .markdown-alert.markdown-alert-warning .markdown-alert-title { color: #d29922; }
.markdown-body .markdown-alert.markdown-alert-caution { border-left-color: #f85149; }
.markdown-body .markdown-alert.markdown-alert-caution .markdown-alert-title { color: #f85149; }
"""
