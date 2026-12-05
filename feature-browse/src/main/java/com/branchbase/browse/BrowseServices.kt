package com.branchbase.browse

import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.Flow

/**
 * 正文渲染器**必需**的壳能力（versionCode 448 / B4b）。
 *
 * ## 为什么合成一组而不是五个参数
 *
 * `ReadmeWebView` 原本直接用 5 个 `:app` 符号：引擎的链接分类、鉴权头发放策略、本地日志、
 * 玻璃栏安全阀、字体三件套。全部拆成参数的话，组合函数要多 5 个必填参数、`:app` 的 5 处调用点
 * 逐个都要传（漏一个编译不过，但**壳实现**写错不会编译不过）。它们又都是「标准版必须有」的
 * 能力（不是可选增强），所以收成一组：模块拿一个 [BrowseServices]，可选增强另走
 * [BrowseEnhancements]（lite 传 `null`）。
 *
 * ## 鉴权策略为什么是注入而不是搬进模块
 *
 * 「哪些域名能带 token」是**安全策略**，单一真源在壳的 `core/AuthHeaders.kt`（`:app` 的
 * `BranchbaseApp` / `AccountChecks` 也在用）。搬进模块会复制一份策略；注入则保证
 * 「正文页的图片鉴权」与「下载器 / 账号检查」永远走同一份判据。
 */
interface BrowseServices {

    /**
     * 链接分类（引擎）：返回 `Destination` 的 JSON 原文，模块自己解析。
     *
     * 抛异常 / 返回不可解析的内容时，模块**拦截但不处理**（点了没反应，好过页面被毁）。
     */
    fun resolveLink(
        url: String,
        host: String,
        owner: String,
        repo: String,
        branch: String,
        baseDir: String,
        currentUser: String,
    ): String

    /** 鉴权头发放策略：强制 https + 受控域名 + 跨域重定向不带 token；不给就返回 `null`。 */
    fun authorizationFor(url: String, accountHost: String, token: String): String?

    /** 一行本地日志（壳决定落盘 / 脱敏 / 类目）。 */
    fun log(message: String, tag: String)

    /** 有 interop 正文在屏时登记玻璃栏安全阀（WebView 的画面一帧只能被消费一次）。 */
    fun enterBackdropGate()

    /** 离开 / 卸载时注销；最后一个走了才把采样放回来。 */
    fun exitBackdropGate()

    /** 正文字体：档位（组合期订阅）+ 字节（按需下载后落在 `filesDir`）。 */
    val fonts: BrowseFonts
}

/**
 * 正文字体能力。
 *
 * 原生树的字体由主题层的 `Typography` 收口，但正文是 WebView 渲染的 —— CompositionLocal 到不了
 * 页面里，必须显式注入 `@font-face`，并在**组合期订阅**档位（用户在设置里换字体后返回本页，
 * 页面还活着时要能重载成新字体）。
 */
interface BrowseFonts {

    /**
     * 当前生效的档位（**同步读一次**）—— 组合期的初值用它。
     *
     * 为什么不能只给流：`collectAsState` 对普通 `Flow` 必须有初值，而初值若写死成系统字体，
     * 装了文楷的用户进正文页会先按系统字体渲染一帧、下一帧档位才到 → `loadKey` 变化 →
     * WebView 多重载一次（用户看到一次字体闪）。
     */
    fun current(): BrowseFontPick

    /** 档位变化（组合期订阅；壳把设置里的档位映射过来）。 */
    val pick: Flow<BrowseFontPick>

    /** 内置文楷的字体文件（按需下载后落盘）；没下载时返回 `null`（页面回落系统字体栈）。 */
    fun builtinFile(context: Context): File?

    /** 内置文楷是否已安装（决定 `@font-face` 注不注入）。 */
    fun isBuiltinInstalled(context: Context): Boolean

    /** 导入字体：`id` → 磁盘文件；文件已被删除时返回 `null`。 */
    fun userFile(context: Context, id: String): File?
}

/**
 * 模块侧的字体档位（与壳的 `FontPick` 同构，壳负责映射）。
 *
 * 三档：系统默认 / 内置文楷 / **用户导入**（按内容哈希 id 引用）。sealed 而不是枚举：
 * 导入项是「数量不定、每项带 id」的集合。
 */
sealed interface BrowseFontPick {

    data object System : BrowseFontPick

    data object Wenkai : BrowseFontPick

    data class Imported(val id: String) : BrowseFontPick

    /** 落盘 / 日志用的稳定串 —— 也是正文 WebView **重载指纹**的一部分（换字体必须重载）。 */
    fun storeName(): String = when (this) {
        System -> "SYSTEM"
        Wenkai -> "WENKAI"
        is Imported -> "IMPORTED:$id"
    }
}
