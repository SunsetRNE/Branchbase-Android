package com.branchbase.ui.repository

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.branchbase.browse.BrowseEnhancements
import com.branchbase.browse.BrowseFontPick
import com.branchbase.browse.BrowseFonts
import com.branchbase.browse.BrowseServices
import com.branchbase.browse.ImageHost
import com.branchbase.browse.TranslateAssets
import com.branchbase.browse.TranslateBubbleSession
import com.branchbase.browse.TranslateHost
import com.branchbase.core.RustBridge
import com.branchbase.core.authorizationFor
import com.branchbase.core.fonts.BuiltinFont
import com.branchbase.core.fonts.UserFonts
import com.branchbase.imageviewer.ImageViewerDialog
import com.branchbase.translate.TranslateBridge
import com.branchbase.translate.TranslatePage
import com.branchbase.translate.TranslatePageCommands
import com.branchbase.translate.TranslatePagePayload
import com.branchbase.translate.TranslatePageSnapshot
import com.branchbase.translate.TranslateRuntime
import com.branchbase.translate.TranslateSettings
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.LiveBackdropGate
import com.branchbase.ui.settings.FontPick
import com.branchbase.ui.settings.FontRuntime
import com.branchbase.ui.translate.LocalTranslateBubbleHost
import com.branchbase.ui.translate.TranslateBubbleHost
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 壳接线：`:feature-browse` 的 README 渲染器 ↔ `:app` 的能力（versionCode 448 / B4b）。
 *
 * ## 为什么文件名叫 `ReadmeShell.kt`
 *
 * 模块里的 `ReadmeWebView.kt` 与本文件**同包**（`com.branchbase.ui.repository`，split package，B7 收敛），
 * 而 Kotlin 的顶层声明按**文件名**生成 facade 类（`ReadmeWebViewKt` / `ReadmeShellKt`）——
 * 同名文件会在两个模块里各生成一个同 FQN 的类，dex 阶段就是「重复类」。
 * 所以壳侧的同名薄封装必须放在**另一个文件名**里（445 的 `RepositoryTextShell.kt` 同一口径）。
 *
 * ## 为什么保留同名同签名的薄封装
 *
 * `:app` 的 5 处调用点（仓库概览 / Issue 主帖 / PR 描述 / 两处发布说明）一行未改：
 * 薄封装把旧的 8 个参数原样转发，能力（[AppBrowseServices] + 增强）在这里装配。
 * 未来的 `:appLite` 会有自己的一份壳（翻译传 `null`、图片传 `null`），模块一行都不用改。
 */

/** 旧签名 → 模块入口（`:app` 的 5 处调用点零改动）。 */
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
    holder: ReadmeViewHolder? = null,
) {
    // 悬浮球宿主是 CompositionLocal（MainActivity 建、TranslateBubble 渲染），按组合取值；
    // Context 只用来读翻译设置（bind 时要一份设置镜像），取 applicationContext 免得跟着页面泄漏
    val bubble = LocalTranslateBubbleHost.current
    val context = LocalContext.current
    val enhancements = remember(bubble, context) {
        AppBrowseEnhancements(bubble, context.applicationContext)
    }
    com.branchbase.ui.repository.ReadmeWebView(
        html = html,
        host = host,
        owner = owner,
        repo = repo,
        branch = branch,
        login = login,
        token = token,
        onLinkClick = onLinkClick,
        holder = holder,
        services = AppBrowseServices,
        enhancements = enhancements,
    )
}

// ───────────────────────── 必需能力 ─────────────────────────

/** 正文渲染器必需的壳能力：引擎链接分类 / 鉴权策略 / 日志 / 玻璃栏安全阀 / 字体。 */
internal object AppBrowseServices : BrowseServices {

    override fun resolveLink(
        url: String,
        host: String,
        owner: String,
        repo: String,
        branch: String,
        baseDir: String,
        currentUser: String,
    ): String = RustBridge.resolveLink(url, host, owner, repo, branch, baseDir, currentUser)

    // 单一真源：正文页的图片鉴权与下载器 / 账号检查走同一份判据（强制 https + 受控域名 + 跨域不带 token）
    // 必须写限定名：同名成员优先于 `import com.branchbase.core.authorizationFor`，
    // 不带限定名会调用自身 → 无限递归（448 引入，464 真机 StackOverflowError）
    override fun authorizationFor(url: String, accountHost: String, token: String): String? =
        com.branchbase.core.authorizationFor(url, accountHost, token)

    override fun log(message: String, tag: String) = Logger.local(message, tag)

    override fun enterBackdropGate() = LiveBackdropGate.enter()

    override fun exitBackdropGate() = LiveBackdropGate.exit()

    override val fonts: BrowseFonts = AppBrowseFonts
}

/** 字体：档位订阅（换字体后正文要重载）+ 按需下载后的字节。 */
internal object AppBrowseFonts : BrowseFonts {

    override fun current(): BrowseFontPick = FontRuntime.pick.value.toBrowse()

    override val pick: Flow<BrowseFontPick> = FontRuntime.pick.map { it.toBrowse() }

    override fun builtinFile(context: Context): File? = BuiltinFont.file(context)

    override fun isBuiltinInstalled(context: Context): Boolean = BuiltinFont.isInstalled(context)

    override fun userFile(context: Context, id: String): File? = UserFonts.file(context, id)
}

/** `:app` 的字体档位 → 模块侧的档位（同构，命名口径不变）。 */
private fun FontPick.toBrowse(): BrowseFontPick = when (this) {
    FontPick.System -> BrowseFontPick.System
    FontPick.Wenkai -> BrowseFontPick.Wenkai
    is FontPick.Imported -> BrowseFontPick.Imported(id)
}

// ───────────────────────── 可选增强 ─────────────────────────

/** 标准版的增强：真实翻译 + 应用内看图。 */
internal class AppBrowseEnhancements(
    bubble: TranslateBubbleHost?,
    context: Context,
) : BrowseEnhancements {

    override val translate: TranslateHost = AppTranslateHost(bubble, context)

    override val images: ImageHost = AppImageHost
}

/** `:translate` 的全部接线：资产装载 / 桥 / 命令 JS / 快照解析 / 悬浮球会话。 */
private class AppTranslateHost(
    bubble: TranslateBubbleHost?,
    private val context: Context,
) : TranslateHost {

    // 设置在这里读（模块不需要知道翻译怎么实现）；首次装载会读盘，调用点已在 IO 上
    override fun loadAssets(context: Context, dark: Boolean): TranslateAssets {
        val assets = TranslatePage.load(context, TranslateSettings.read(this.context), dark)
        return TranslateAssets(css = assets.css, js = assets.js, configScript = assets.configScript)
    }

    override fun createBridge(
        scope: CoroutineScope,
        onResult: (id: String, toLang: String, payloadJson: String) -> Unit,
        onStatus: (state: String) -> Unit,
        onReport: (snapshotJson: String) -> Unit,
    ): Any = TranslateBridge(
        scope = scope,
        translator = TranslateRuntime.translator,
        onResult = { id, toLang, results -> onResult(id, toLang, TranslatePagePayload.encode(results)) },
        onStatus = onStatus,
        onReport = onReport,
    )

    override fun commandJs(command: String, arg: String): String = TranslatePageCommands.js(command, arg)

    override val bubble: TranslateBubbleSession? = bubble?.let { AppBubbleSession(it, context) }
}

/** 悬浮球宿主（原生 Compose）→ 模块侧的会话接口。 */
private class AppBubbleSession(
    private val host: TranslateBubbleHost,
    private val context: Context,
) : TranslateBubbleSession {

    override fun bind(owner: Any, send: (command: String, arg: String) -> Unit) {
        host.bind(
            owner = owner,
            settings = TranslateSettings.read(context),
            send = send,
        )
    }

    override fun unbind(owner: Any) = host.unbind(owner)

    override fun update(owner: Any, snapshotJson: String) {
        // 页面是 GitHub 的 HTML（可能被第三方脚本影响）：快照一律按不可信输入解析，失败保留上一次
        TranslatePageSnapshot.parse(snapshotJson)?.let { host.update(owner, it) }
    }
}

/** 应用内看图（`:imageviewer`）：全屏 Dialog，只认 URL + 头 + 关闭回调。 */
internal object AppImageHost : ImageHost {

    @Composable
    override fun Viewer(
        url: String,
        title: String?,
        headers: Map<String, String>,
        onDismissRequest: () -> Unit,
    ) {
        ImageViewerDialog(
            url = url,
            title = title,
            headers = headers,
            onDismissRequest = onDismissRequest,
        )
    }
}
