package com.branchbase.ui.theme

/**
 * 正文 WebView 取字体的**伪主机 / 路径 / 家族名**（versionCode 448 / B4b 从 `:app` 的
 * `BranchbaseFonts.kt` 函数级拆出）。
 *
 * ## 为什么搬进 `:feature-browse`
 *
 * 这 7 个符号**只有 `ReadmeWebView` 在用**（`:app` 侧 grep 过：除 KDoc 外零引用），而正文渲染器
 * B4b 起住在模块里。包名保持 `com.branchbase.ui.theme`（跨模块 split package，B7 收敛），
 * 所以 `:app` 侧的字体单测 import 一行未改。
 *
 * ## 为什么用 https 伪主机而不是 `file://`
 *
 * `appassets.androidplatform.net` 是 AndroidX `WebViewAssetLoader` 的惯例主机名；正文页**没有**引入
 * `androidx.webkit`（只为一份字体加依赖不划算），而是在 `ReadmeWebViewClient.shouldInterceptRequest`
 * 里按「主机 + 路径」精确匹配后直接回字节。用 https 而不是 `file://`：正文文档的基准 URL 是
 * raw.githubusercontent.com，`file://` 子资源会被 WebView 以「不允许加载本地资源」拦掉
 * （且正文页刻意 `allowFileAccess = false`）。
 *
 * 跨源字体请求是 CORS 模式，所以拦截响应必须带 `Access-Control-Allow-Origin: *`，
 * 否则 Chromium 拒绝使用下载到的字节（表现是「字体静默不生效」，没有报错可看）。
 */

/** WebView `@font-face` 的家族名（CSS 里引用的名字）。 */
const val WENKAI_FONT_FAMILY: String = "LXGW WenKai Screen"

/** Web 侧取字体的主机。 */
const val WENKAI_WEB_HOST: String = "appassets.androidplatform.net"

/** 字体在 Web 侧的路径（与内置字体文件名的末段同名，便于对账）。 */
const val WENKAI_WEB_PATH: String = "/fonts/LXGWWenKaiScreen.ttf"

/**
 * 用户导入字体在 WebView 里的路由前缀与家族名。
 *
 * 走同一个伪主机（[WENKAI_WEB_HOST]）：拦截器按「主机 + 前缀 + id 形状」三重校验，
 * 只有 `<id>.ttf` 这种形状能落到文件系统，路径穿越在第一道就被挡掉。
 * 家族名用固定别名而不是字体自带的名字：字体名里可能有引号/换行，直接拼进 CSS 会把样式写坏。
 */
const val USER_FONT_WEB_PREFIX: String = "/userfonts/"

/** 导入字体在 CSS 里的家族名（固定别名，与字体自带名字无关）。 */
const val USER_FONT_FAMILY: String = "Branchbase Imported Font"

/** 导入字体的 Web URL：带 `v=<字节数>` 让「换了同 id 的实现」不可能发生（id 是内容哈希，本来就不会变）。 */
fun userFontWebUrl(id: String, sizeBytes: Long): String = "https://$WENKAI_WEB_HOST$USER_FONT_WEB_PREFIX$id.ttf?v=$sizeBytes"

/** `@font-face` 里引用的绝对 URL。 */
val WENKAI_WEB_URL: String = "https://$WENKAI_WEB_HOST$WENKAI_WEB_PATH"
