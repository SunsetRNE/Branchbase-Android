package com.branchbase.ui.repository

import java.io.File
import com.branchbase.browse.TranslateHost
import com.branchbase.translate.TranslatePageCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B4b（versionCode 448）的壳接线钉子：`:feature-browse` 的 README 渲染器**不许**碰 `:app` /
 * `:translate` / `:imageviewer` 的实现符号，壳必须把每一项都接上。
 *
 * ## 为什么必须有
 *
 * 搬进模块之后，渲染器原本直接用的 9 类能力全部改成注入：引擎的链接分类、鉴权头发放策略、
 * 本地日志、玻璃栏安全阀、字体三件套、翻译（7 个符号 + 悬浮球宿主）、看图。
 * 这条链路上**没有任何编译期约束**：模块里写 `services.log(...)` 而壳的 `log` 什么都不做，
 * 编译照样过，只是正文页一条日志都不落 —— 与 B4a 的 `BrowseStringsWiringTest` 同一类风险。
 *
 * 所以按源码钉两件事：
 * 1. 模块的 `ReadmeWebView.kt` 里不许出现这些实现符号（含 KDoc —— 源码扫描按字面量命中）；
 * 2. 壳的 `ReadmeShell.kt` 里每一项都要真的接上（`RustBridge.resolveLink` / `authorizationFor` /
 *    `Logger.local` / `LiveBackdropGate.enter` / `BuiltinFont.file` / `UserFonts.file` /
 *    `TranslatePage.load` / `TranslateRuntime.translator` / `ImageViewerDialog`）。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class ReadmeShellWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private val moduleReadme = "../feature-browse/src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt"
    private val shell = "src/main/java/com/branchbase/ui/repository/ReadmeShell.kt"

    @Test
    fun `模块的渲染器不碰实现符号`() {
        // `:core-json` 的纯函数与壳的 `com.branchbase.core` **同包**（包名口径见该模块的
        // build.gradle.kts），整包字面量会误伤它们 —— 先摘掉这一组白名单 import 行（只认整行），
        // 再扫剩下的；壳的实现符号一个都不放宽。
        val sharedImports = listOf(
            "import com.branchbase.core.optNonNullString",
            "import com.branchbase.core.engineErrorStatus",
            "import com.branchbase.core.encodePath",
            "import com.branchbase.core.encodeRef",
        )
        val src = source(moduleReadme).lines()
            .filterNot { line -> sharedImports.any { line.trim() == it } }
            .joinToString("\n")
        val forbidden = listOf(
            // 注意：`authorizationFor(...)` 本身是模块**注入的策略参数**被调用（imageAuthHeaders 里），
            // 合法；要拦的是直接引用壳的 `com.branchbase.core.*`（下面单列）
            "RustBridge", "com.branchbase.core.",
            "Logger", "LiveBackdropGate", "FontRuntime", "BuiltinFont", "UserFonts",
            "TranslateBridge", "TranslatePage", "TranslateSettings", "TranslateRuntime",
            "LocalTranslateBubbleHost", "ImageViewerDialog",
        )
        val hits = forbidden.filter { src.contains(it) }
        assertTrue(
            "模块源码里又出现实现符号了（必须走注入接口）：$hits",
            hits.isEmpty(),
        )
        // 注入面本身要在（少一个就是「搬了但没接」）
        assertTrue(src.contains("services: BrowseServices"))
        assertTrue(src.contains("enhancements: BrowseEnhancements?"))
        assertTrue(src.contains("services.resolveLink("))
        assertTrue(src.contains("services.log("))
        assertTrue(src.contains("services.fonts.pick"))
        assertTrue(src.contains("translateHost?.createBridge("))
        assertTrue(src.contains("images.Viewer("))
    }

    @Test
    fun `原生可见区间命令两边同名且真的下发`() {
        // 572：模块不依赖 :translate，命令名在模块里写了一份 —— 两边必须一致，否则页面脚本收不到。
        assertEquals(TranslatePageCommands.VIEWPORT, TranslateHost.VIEWPORT)
        val src = source(moduleReadme)
        assertTrue(
            "WebView 要量自己在根视图里的位置",
            src.contains(".onGloballyPositioned {") && src.contains("positionInRoot()"),
        )
        assertTrue("并经 viewport 命令下发", src.contains("host.commandJs(TranslateHost.VIEWPORT,"))
        assertTrue("页面加载完成时补发一次", src.contains("onPageFinished = { pushViewport(true) },"))
    }

    @Test
    fun `壳把每一项能力都接上`() {
        val src = source(shell)
        val required = listOf(
            "RustBridge.resolveLink(",
            // 448 的教训（464 真机 StackOverflowError）：这里必须写**限定名** ——
            // `import com.branchbase.core.authorizationFor` 被同名成员遮蔽，不带限定名会调用自身
            "com.branchbase.core.authorizationFor(url, accountHost, token)",
            "Logger.local(message, tag)",
            "LiveBackdropGate.enter()",
            "LiveBackdropGate.exit()",
            "FontRuntime.pick.map",
            "BuiltinFont.file(context)",
            "BuiltinFont.isInstalled(context)",
            "UserFonts.file(context, id)",
            "TranslatePage.load(",
            "TranslateRuntime.translator",
            "TranslatePagePayload.encode(results)",
            "TranslatePageCommands.js(command, arg)",
            "TranslatePageSnapshot.parse(snapshotJson)",
            "ImageViewerDialog(",
        )
        val missing = required.filterNot { src.contains(it) }
        assertTrue("壳漏接了这些能力：$missing", missing.isEmpty())
        // 448（B4b）的自我委派：`override fun authorizationFor(...) = authorizationFor(...)`
        // 同名成员优先于文件顶部 import，方法体调用自身 → 无限递归（464 真机 StackOverflowError）。
        // 注意限定名 `com.branchbase.core.authorizationFor(url, ...)` 里也含子串，
        // 所以不能用 contains，必须按「`=` 之后紧跟不带限定名的调用」判断。
        assertFalse(
            "壳里又出现不带限定名的自我委派（=`authorizationFor(` 会递归成自己）：",
            Regex("""=\s*authorizationFor\s*\(""").containsMatchIn(src),
        )
        // 同类自我委派（方法体不带限定名直接调自己）也一并拦：`override fun X(...) = X(...)`
        assertFalse(
            "壳里出现方法体不带限定名的自我委派（=`<同名方法>(`）：",
            Regex("""=\s*(\w+)\s*\(""").findAll(src).any { m ->
                val name = m.groupValues[1]
                Regex("""override fun $name\s*\(""").containsMatchIn(src)
            },
        )
        // 薄封装必须与模块入口**不同文件名**（同包同名文件会生成两个同 FQN 的 facade 类 = 重复类）
        assertFalse(
            "壳的薄封装不能放在 ReadmeWebView.kt 里（同包同名文件 → 重复的 ReadmeWebViewKt）",
            File("src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt").exists(),
        )
    }
}
