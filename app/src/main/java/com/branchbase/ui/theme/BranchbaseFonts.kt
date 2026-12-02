package com.branchbase.ui.theme

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.branchbase.core.fonts.BuiltinFont
import com.branchbase.core.fonts.UserFonts
import com.branchbase.ui.settings.FontPick

/**
 * 内置字体的**唯一真源**：Web 侧的 URL / 家族名 / 家族对象都只在这里声明。
 *
 * 字体**字节**不在这里：从 versionCode 408 起它按需下载（[BuiltinFont]），
 * 落盘位置是 `filesDir/fonts/builtin/LXGWWenKaiScreen.ttf`。
 *
 * ## 为什么是「屏幕阅读版」
 *
 * 霞鹜文楷有三个近亲：主版（`LXGWWenKai`，印刷观感、字距偏紧）、屏幕阅读版
 * （`LXGWWenKai-Screen`，为屏幕抬高 x-height、放宽字距，小字号下更清楚）、以及 GB 版。
 * 这个 App 的正文是**长文阅读**（README / Issue / PR / 发布说明），选屏幕阅读版；
 * 与用户在本机字体管理里导入的也是同一份（v1.530，`LXGWWenKaiScreen.ttf`）。
 *
 * ## 为什么字节在 `filesDir` 而不是 `assets/` / `res/font/`
 *
 * 同一份字节要喂给两个消费者：Compose（`Font(file)`）与正文 WebView
 * （`@font-face` 需要一个能进 `<style>` 的 URL，由 `shouldInterceptRequest` 拦下来直出）。
 * `res/font` 只能给前者；`assets/` 两边都能读，但会把 24.9MB 塞进**每个**用户的安装包 ——
 * 而这是一个可选的阅读字体。改成下载后两个消费者读的是同一个 `File`，
 * 不再需要 `androidResources.noCompress += "ttf"`（APK 里没有 ttf 资产了）。
 *
 * 文件不存在时 [wenkaiFamily] 返回 null（渲染回落系统字体），画面不会崩、也不会闪方块。
 *
 * ## 为什么家族名写死成 `LXGW WenKai Screen`
 *
 * 它是 `@font-face` 的家族名、也是将来做「字体诊断」时日志里的标识 —— 必须与
 * 字体文件内的族名可区分（文件内族名是 `LXGW WenKai Screen` 的本地化写法）。
 * 这里用**英文名**：写进 CSS 的字符串不能随界面语言变，否则页面缓存与日志对不上。
 */
/** WebView `@font-face` 的家族名（CSS 里引用的名字）。 */
const val WENKAI_FONT_FAMILY: String = "LXGW WenKai Screen"

/**
 * Web 侧取字体的主机与路径。
 *
 * `appassets.androidplatform.net` 是 AndroidX `WebViewAssetLoader` 的惯例主机名；正文页
 * **没有**引入 `androidx.webkit`（只为一份字体加依赖不划算），而是在
 * `ReadmeWebViewClient.shouldInterceptRequest` 里按「主机 + 路径」精确匹配后直接回
 * 资产字节。用 https 而不是 `file://`：正文文档的基准 URL 是 raw.githubusercontent.com，
 * `file://` 子资源会被 WebView 以「不允许加载本地资源」拦掉（且正文页刻意
 * `allowFileAccess = false`）。
 *
 * 跨源字体请求是 CORS 模式，所以拦截响应必须带 `Access-Control-Allow-Origin: *`，
 * 否则 Chromium 拒绝使用下载到的字节（表现是「字体静默不生效」，没有报错可看）。
 */
const val WENKAI_WEB_HOST: String = "appassets.androidplatform.net"

/** 字体在 Web 侧的路径（与 [BuiltinFont.FILE_NAME] 的末段同名，便于对账）。 */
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

/**
 * 已解析的字体家族（进程级缓存）。
 *
 * `Font(file)` 本身很便宜（真正昂贵的是首次栅格化），但 `FontFamily`
 * 每次新建都会让 `Typography` 的每个角色都换成新对象 → `MaterialTheme` 的
 * `LocalTextStyle` 变化 → 整棵树按「字体变了」重组一次。缓存后，同一档位的重复
 * 重组拿到的是同一个实例，Compose 能按引用跳过。
 *
 * 只在主线程调用（组合期），所以用 `@Volatile` 而不是锁。
 */
@Volatile
private var cachedWenkaiFamily: FontFamily? = null

/**
 * 霞鹜文楷的 [FontFamily]（进程内单例）。
 *
 * 字体还没下载（或字节被清掉）时返回 **null**：调用方据此不传 `fontFamily`，
 * 与「系统默认」档完全同一条渲染路径。下载完成后缓存里没有旧值，下一次组合就会拿到新家族。
 */
fun wenkaiFamily(context: Context): FontFamily? {
    cachedWenkaiFamily?.let { return it }
    val file = BuiltinFont.file(context)
    if (!file.isFile) return null
    return runCatching { FontFamily(Font(file)) }.getOrNull()?.also { cachedWenkaiFamily = it }
}

/**
 * 档位 → 实际字体家族。`System` 返回 `null`：调用方据此**不传** `fontFamily`
 * （而不是传一个「系统字体」的显式家族），这样默认档与加字体之前的渲染完全一致。
 *
 * 导入项的家族按 `id` 缓存：`id` 是内容哈希，同一 id 的字体字节永不改变，缓存不会过期。
 * 文件被删掉时返回 `null`（渲染回落系统字体），不会抛异常。
 */
fun FontPick.composeFamily(context: Context): FontFamily? = when (this) {
    FontPick.System -> null
    FontPick.Wenkai -> wenkaiFamily(context)
    is FontPick.Imported -> importedFamily(context, id)
}

/** 进程级：导入字体 id → FontFamily。只在主线程（组合期）读写。 */
private val importedFamilies = HashMap<String, FontFamily>()

private fun importedFamily(context: Context, id: String): FontFamily? {
    importedFamilies[id]?.let { return it }
    val file = UserFonts.file(context, id) ?: return null
    return FontFamily(Font(file)).also { importedFamilies[id] = it }
}

/**
 * 把 [Typography] 的**每个角色**都换成同一套字体。
 *
 * 为什么必须逐个 `copy` 而不是只改 `LocalTextStyle`：Material3 的 `MaterialTheme`
 * 会把 `LocalTextStyle` 设为 `typography.bodyLarge`，而按钮 / 菜单 / 对话框里的文字
 * 走 `ProvideTextStyle(typography.labelLarge)` 这类**角色样式** —— 只改
 * `LocalTextStyle` 的话，正文变了、按钮还是系统字体。逐个角色 copy 之后，
 * 「正文 + 控件」一次收口，调用点零改动（全仓 0 处 `MaterialTheme.typography`，
 * 1150 处 `fontSize =` 都吃 `LocalTextStyle` 的家族）。
 *
 * 字号 / 行高 / 字重一概不动：这是**换字体**，不是换版式。
 */
fun Typography.withFamily(family: FontFamily): Typography = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)
