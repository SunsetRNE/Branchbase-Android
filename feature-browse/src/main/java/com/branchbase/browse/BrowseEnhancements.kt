package com.branchbase.browse

import android.content.Context
import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope

/**
 * **可选增强**（规格 §4.1，versionCode 448 / B4b 首次定义）。
 *
 * 标准版注入真实实现；lite 传 `null` —— 翻译关闭、图片点击退化成外开浏览器（规格 §2 的裁决）。
 * 草案里这两个能力只有名字没有定义，B4b 按 `ReadmeWebView` 的真实调用面收敛成下面三组。
 *
 * ## 为什么翻译要包这么厚
 *
 * 正文渲染器原本直接用 `:translate` 的 7 个符号（`@JavascriptInterface` 的桥、页面资产装载、
 * 快照解析、命令 JS、设置读取、运行时 translator）**加上** `:app` 的侧栏宿主。模块不能依赖
 * `:translate` / `:app`，所以这些全部收进 [TranslateHost]：模块只描述「我要什么能力」，
 * 协议与实现留在壳里。
 */
interface BrowseEnhancements {
    /** 沉浸式翻译；`null` = 本壳不提供翻译（页面资产里没有译文脚本）。 */
    val translate: TranslateHost?

    /** 图片放大；`null` = 模块退化成「点图外开浏览器」（lite）。 */
    val images: ImageHost?
}

/** 页面侧资产：译文 CSS / 合并后的脚本 / 设置注入脚本（模块只负责把它们内联进 HTML）。 */
data class TranslateAssets(
    val css: String,
    val js: String,
    val configScript: String,
)

/**
 * README 正文的沉浸式翻译能力。
 *
 * 所有方法都**不在主线程读盘**：首次装载资产要读 3 个 JS + 1 个 CSS（约 31KB），
 * 调用点（模块的 `LaunchedEffect`）已经把它放在 IO 上。
 */
interface TranslateHost {

    /** 装载页面侧资产（`dark` = 正文是否深色，译文样式跟着换）。 */
    fun loadAssets(context: Context, dark: Boolean): TranslateAssets

    /**
     * 建一个要注册到 WebView 的 `@JavascriptInterface` 对象（注入名固定 `BBTranslate`）。
     *
     * 桥自己负责异步翻译；结果 / 状态 / 页面快照通过三个回调交回模块，模块只负责把
     * **已经编码好的**字符串塞进那一行 JS —— 编码（混合类型元素）属于 `:translate` 的页面协议。
     */
    fun createBridge(
        scope: CoroutineScope,
        onResult: (id: String, toLang: String, payloadJson: String) -> Unit,
        onStatus: (state: String) -> Unit,
        onReport: (snapshotJson: String) -> Unit,
    ): Any

    /** 原生 → 页面的一行命令 JS（开关 / 重扫 / 清空…）。 */
    fun commandJs(command: String, arg: String): String

    /** 侧栏宿主会话；`null` = 本壳没有原生侧栏宿主（页面状态只留在页面里）。 */
    val bubble: TranslateBubbleSession?

    companion object {
        /**
         * 「原生可见区间」命令（572）：arg = `{"top":…,"bottom":…}`（页面文档坐标、CSS 像素）。
         *
         * WebView 的高度 = 整篇内容高度（滚动在外层原生列表），页面自己的视口就是整篇 ——
         * 「视口优先」只能由原生量出来再下发。壳侧对应 `TranslatePageCommands.VIEWPORT`；
         * 模块不依赖 `:translate`，所以名字写在这里一份，由壳的接线钉子钉住两边一致。
         */
        const val VIEWPORT = "viewport"
    }
}

/**
 * 侧栏宿主与正文页的会话（原生 Compose 侧）。
 *
 * `owner` 用 WebView 实例：多页面切换时旧页面迟到的上报会被丢掉，不会污染新页面。
 */
interface TranslateBubbleSession {

    /** 绑定当前正文页：把命令通道交给侧栏宿主，离开页面时 [unbind]。 */
    fun bind(owner: Any, send: (command: String, arg: String) -> Unit)

    fun unbind(owner: Any)

    /** 页面推上来的状态快照（**不可信输入**，由壳按自己的协议解析；解析失败保持上一次快照）。 */
    fun update(owner: Any, snapshotJson: String)

    /**
     * 这一页的**页面身份**（稳定 id，与界面语言无关；侧栏的组件段按页面类型声明需要它）。
     *
     * 带默认值 `null` = 「未知页面」：没实现它的宿主**照旧编译、照旧跑**，侧栏宿主据此
     * 退化成「不按页面类型增减组件」。既有三个方法与 [TranslateHost.bubble] 的类型一个字不动
     * （改签名会牵动所有调用点，见 `docs/specs/side-rail-design.md` §4.10）。
     */
    fun pageKey(owner: Any): String? = null
}

/**
 * 图片放大能力。
 *
 * 标准版 = 应用内全屏查看器（`:imageviewer`）；lite 不装那个模块，传 `null`，
 * 模块自己退化成「点图外开浏览器」（仍走 [isSafeExternalUrl] 守卫）。
 */
interface ImageHost {

    /** 显示一张图（`headers` 只给 GitHub 自有域名带凭据，由模块算好后传进来）。 */
    @Composable
    fun Viewer(
        url: String,
        title: String?,
        headers: Map<String, String>,
        onDismissRequest: () -> Unit,
    )
}
