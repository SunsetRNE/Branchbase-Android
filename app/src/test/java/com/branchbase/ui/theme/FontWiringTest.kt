package com.branchbase.ui.theme

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体接线的**源码级钉子**（与 `UiProfileWiringTest` 同一思路）。
 *
 * 换字体这件事横跨五个文件，任何一处漏掉都是「一部分字变了、另一部分没变」，
 * 编译与运行都不会报错：入口不 init → 首帧闪一下系统字体；主题不换 typography →
 * 只有正文变、按钮不变；WebView 不注入 `@font-face` → 只有界面变、README 不变；
 * 拦截器不带 CORS → 字体静默丢弃；构建不 `noCompress` → 每次读字体解 25MB 临时内存。
 *
 * 所以这里把「五处必须一起在」写成断言。改结构时同步改这里，并说明为什么改。
 */
class FontWiringTest {

    private fun source(path: String) = File(path).readText()

    @Test
    fun `入口在 setContent 前初始化字体档位`() {
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        assertTrue(main.contains("FontRuntime.init(applicationContext)"))
    }

    @Test
    fun `主题按档位替换 Typography 的每个角色`() {
        // B4c2：主题层搬进 `:ui-kit`，字体家族经注入接口 `ThemeFonts` 给（初值同步取 + 变化流当重算信号）；
        // 「档位 → 家族」的解析与字体字节留在壳的 `ThemeShell.kt`。两边都要钉。
        val theme = source("../ui-kit/src/main/java/com/branchbase/uikit/theme/Theme.kt")
        assertTrue(theme.contains("ThemeRuntime.fonts"))
        assertTrue(theme.contains("fonts.family(fontContext)"))
        assertTrue(theme.contains("typography = typography"))
        assertTrue(theme.contains("Typography().withFamily(resolved)"))
        val shell = source("src/main/java/com/branchbase/ui/theme/ThemeShell.kt")
        assertTrue(shell.contains("FontRuntime.pick.value.composeFamily(context)"))
        assertTrue(shell.contains("FontRuntime.pick.map { }"))
    }

    @Test
    fun `正文页注入 font-face 并拦截字体请求`() {
        // B4b：渲染器搬进 :feature-browse，源码扫描的路径跟着搬
        val web = source("../feature-browse/src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt")
        assertTrue(web.contains("wenkaiFontCss()"))
        assertTrue(web.contains("WENKAI_WEB_PATH"))
        assertTrue(web.contains("Access-Control-Allow-Origin"))
        // 字体拦截必须早于「图片 / 其它子资源」分支：未登录的正文页也要能拿到字体。
        // 400 起不再有「token 为空就把请求交回 WebView」的早退 —— 那会让 WebView
        // 自己带 Cookie 去取外链；现在所有子资源都由拦截器代取。
        val intercept = web.indexOf("if (path == WENKAI_WEB_PATH)")
        val firstBlock = web.indexOf("return blockedResponse(204)")
        assertFalse("token 为空早退会让 WebView 带 Cookie 自己发请求", web.contains("if (token.isEmpty()) return null"))
        assertTrue("字体拦截必须在图片 / 其它子资源拦截之前", intercept in 0 until firstBlock)
    }

    @Test
    fun `换字体后复用的 WebView 会重载`() {
        val web = source("../feature-browse/src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt")
        // 字体是注入进 HTML 的 CSS：docKey 不变时，靠 loadKey 里的档位让复用的 WebView 重载
        assertTrue(web.contains("|font="))
        assertTrue(web.contains("holder.loadedKey == loadKey"))
        assertTrue(web.contains("holder?.loadedKey = loadKey"))
    }

    @Test
    fun `字体卡落在语言页且点击即生效`() {
        val language = source("src/main/java/com/branchbase/ui/settings/LanguageScreen.kt")
        assertTrue(language.contains("SettingsSection(stringResource(R.string.font_section))"))
        // 每一档点击即生效（内置两档 + 导入项都走同一个 set 口）
        assertTrue(language.contains("FontRuntime.set(context, FontPick.System)"))
        assertTrue(language.contains("FontRuntime.set(context, FontPick.Wenkai)"))
        assertTrue(language.contains("FontPick.Imported(font.id)"))
        // 语言组必须是条件渲染：旧系统上整组不出现，但页面仍可达
        assertTrue(language.contains("if (languageAvailable) {"))
    }

    @Test
    fun `构建期默认字体链路完整`() {
        // -PdefaultFont → BuildConfig.DEFAULT_FONT → FontRuntime 初值，
        // CI 侧由 workflow_dispatch 的 default_font 经环境变量转发（assemble.sh 统一注入）。
        assertTrue(source("build.gradle.kts").contains("DEFAULT_FONT"))
        val assemble = source("../tools/build/assemble.sh")
        assertTrue(assemble.contains("BRANCHBASE_DEFAULT_FONT"))
        assertTrue(assemble.contains("-PdefaultFont="))
        listOf("../.github/workflows/build-beta.yml", "../.github/workflows/build-release.yml")
            .forEach { wf ->
                val text = source(wf)
                assertTrue("$wf 缺少 default_font 入参", text.contains("default_font:"))
                assertTrue("$wf 未把入参转发给构建", text.contains("BRANCHBASE_DEFAULT_FONT"))
            }
    }

    @Test
    fun `字体导入的链路完整`() {
        // SAF → 校验 → 两段式落盘 → 列表/删除 → 两处渲染
        val language = source("src/main/java/com/branchbase/ui/settings/LanguageScreen.kt")
        assertTrue(language.contains("ActivityResultContracts.OpenDocument()"))
        assertTrue(language.contains("UserFonts.stage("))
        assertTrue(language.contains("UserFonts.commit("))
        assertTrue(language.contains("UserFonts.remove("))
        // 拦截器只认 id 形状（12 位小写十六进制），防路径穿越
        val web = source("../feature-browse/src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt")
        assertTrue(web.contains("USER_FONT_WEB_PREFIX"))
        assertTrue(web.contains("USER_FONT_ID.matches(id)"))
        assertTrue(web.contains("userFontFile"))
        // 上限写死在存储层，界面只读它
        val store = source("../fonts/src/main/java/com/branchbase/core/fonts/FontStore.kt")
        assertTrue(store.contains("MAX_FONTS"))
        assertTrue(store.contains("FontIndex.write"))
        // 校验器是纯 Kotlin，且拒绝 WOFF / TTC
        val inspector = source("../fonts/src/main/java/com/branchbase/core/fonts/FontInspector.kt")
        assertTrue(inspector.contains("Problem.WOFF"))
        assertTrue(inspector.contains("Problem.COLLECTION"))
    }

    @Test
    fun `分发包的静态检查链路完整`() {
        val store = source("../fonts/src/main/java/com/branchbase/core/fonts/FontStore.kt")
        assertTrue(store.contains("FontPackage.read("))
        assertTrue(store.contains("Failure.PackageRejected"))
        val pack = source("../fonts/src/main/java/com/branchbase/core/fonts/FontPackage.kt")
        // 白名单整包拒绝、图片按魔数、schema 版本门
        assertTrue(pack.contains("ENTRY_NOT_ALLOWED"))
        assertTrue(pack.contains("isKnownImage"))
        assertTrue(pack.contains("SCHEMA_UNSUPPORTED"))
        assertTrue(!pack.contains("WebView"))
        // 规范文档是权威声明：存在且标题固定
        val spec = source("../docs/specs/font-formats-and-packages.md")
        assertTrue(spec.contains("Branchbase 支持格式与分发包规范权威性声明"))
        assertTrue(spec.contains("静态检查"))
    }

    @Test
    fun `字体不再随包分发`() {
        // versionCode 408：25MB 字体移出基础包，改为按需下载（core/fonts/BuiltinFont.kt）。
        // 这里钉的是「包体里真的没有字节」与「noCompress 没有留着给以后的字体开后门」。
        val gradle = source("build.gradle.kts")
        assertFalse(
            "APK 里已经没有 ttf 资产，noCompress += \"ttf\" 应随之下线",
            gradle.contains("noCompress += \"ttf\""),
        )
        val fonts = File("src/main/assets").walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in setOf("ttf", "otf", "woff", "woff2") }
            .toList()
        assertTrue("assets 里又出现字体文件了（25MB 会回到每个渠道的基础包）：$fonts", fonts.isEmpty())
        // 许可仍随包（OFL 义务）
        assertTrue(File("src/main/assets/fonts/OFL.txt").isFile)
    }

    @Test
    fun `字体按需下载链路完整`() {
        // 规格（URL / 字节数 / SHA-256）在 BuiltinFont，设置页 / 启动预取 / 两处渲染都接它
        val builtin = source("../fonts/src/main/java/com/branchbase/core/fonts/BuiltinFont.kt")
        assertTrue(builtin.contains("installFromStream("))
        assertTrue(builtin.contains("MessageDigest.getInstance(\"SHA-256\")"))
        assertTrue(builtin.contains("BuiltinFontStatus"))
        // 下载中不覆盖状态：否则进设置页会把「下载中」改回「未安装」，再点一次就排两次队
        assertTrue(builtin.contains("if (_status.value is BuiltinFontStatus.Downloading) return"))

        // 偏好与生效档位分家：选了文楷但字节没到 → 渲染回落 System，**不写回**偏好
        val pick = source("src/main/java/com/branchbase/ui/settings/FontPick.kt")
        assertTrue(pick.contains("fun fontPreference("))
        assertTrue(pick.contains("pick is FontPick.Wenkai && !BuiltinFont.isInstalled(context) -> FontPick.System"))
        assertTrue(pick.contains("preference is FontPick.Imported && preference != resolved"))

        // 启动预取（首帧后的结构化协程、不阻塞首帧）+ 设置页显式下载
        val startup = source("src/main/java/com/branchbase/StartupWork.kt")
        assertTrue("字体预取要从 MainActivity 的裸线程搬进 StartupWork", startup.contains("BuiltinFont.ensure(app)"))
        val language = source("src/main/java/com/branchbase/ui/settings/LanguageScreen.kt")
        assertTrue(language.contains("BuiltinFont.ensure(context, force ="))
        assertTrue(language.contains("BuiltinFont.status.collectAsState()"))
        assertTrue(language.contains("R.string.font_wenkai_download"))

        // 正文 WebView 从下载后的文件读字节（不是 assets）。
        // B4b 起字体字节经注入接口拿：模块只认 `services.fonts.builtinFile / isBuiltinInstalled`，
        // 「从 filesDir 读内置字体」这件事落在壳的 ReadmeShell.kt —— 两边都要钉。
        val web = source("../feature-browse/src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt")
        val shell = source("src/main/java/com/branchbase/ui/repository/ReadmeShell.kt")
        assertTrue(web.contains("builtinFontFile"))
        assertTrue(web.contains("services.fonts.builtinFile(context)"))
        // `isBuiltinInstalled` 在 bodyFontCss 里经 `fonts` 参数调（那个函数只收档位 + 字体能力）
        assertTrue(web.contains("fonts.isBuiltinInstalled(context)"))
        assertTrue(shell.contains("BuiltinFont.file(context)"))
        assertTrue(shell.contains("BuiltinFont.isInstalled(context)"))
        assertFalse(web.contains("WENKAI_FONT_ASSET"))
    }

    @Test
    fun `默认档不会偷偷改字体`() {
        // SYSTEM 档必须返回 null（= 不传 fontFamily），而不是「系统字体」的显式家族：
        // 那样才能在默认档下与加字体之前逐像素一致。
        val fonts = source("src/main/java/com/branchbase/ui/theme/BranchbaseFonts.kt")
        assertTrue(fonts.contains("FontPick.System -> null"))
        assertFalse(fonts.contains("FontFamily.Default"))
    }
}
