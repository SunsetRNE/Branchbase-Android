plugins {
    // AGP 9 内置 Kotlin 支持：**不要**再显式应用 org.jetbrains.kotlin.android
    // （应用了会直接报「no longer required since AGP 9.0」）
    alias(libs.plugins.android.library)
}

/**
 * :fonts —— 字体引擎独立模块（versionCode 658，从 `:app` 的 `core/fonts/` 整搬）。
 *
 * ## 为什么独立成模块
 *
 * 1. 这 5 个文件（1,798 行）对 `:app` 零 import：只认 `Context` / `filesDir` / `cacheDir` 与
 *    `java.*`，自带 `HttpURLConnection` + SHA-256 校验 —— 「按需下载 + 导入 + 校验 + 落盘」
 *    是一条完整的能力链，不该和壳的页面混在一个编译单元里；
 * 2. 依赖方向单向：`:app → :fonts`。模块不引用任何 App 类型、不碰 `R`、不读设置；
 * 3. 移除步骤：删本目录 + settings.gradle.kts 的 include + `:app` 的依赖，
 *    再把 5 个文件移回 `app/src/main/java/com/branchbase/core/fonts/` 即可
 *    （包名没动，`:app` 的 6 个调用文件 import 一行不用改；`assets/fonts/OFL.txt` 留在 `:app`）。
 *
 * ## 这次搬了什么 / 没搬什么
 *
 * - 搬：`BuiltinFont.kt`（按需下载 + 校验 + 落盘）、`FontStore.kt`（用户导入字体的两段式落盘与索引）、
 *   `FontPackage.kt`（`.zip` 分发包静态检查）、`FontInspector.kt`（裸字体校验，纯 Kotlin）、
 *   `Json.kt`（索引用的行式 JSON 编解码，`internal`）。
 *   **Kotlin 包名仍是 `com.branchbase.core.fonts`** —— 整搬后这个包只存在于本模块
 *   （不再与 `:app` 同包），`:app` 的 import 零改动；模块 `namespace` 与它不同也没关系（先例：`:feature-browse`）。
 * - 没搬：界面（`ui/settings/LanguageScreen.kt` / `FontPick.kt` / `FontDetails.kt`，约 1,150 行）
 *   与「档位 → 家族」的解析（`ui/theme/BranchbaseFonts.kt`）留在 `:app` —— 界面要读 `R` 与设置；
 *   先例是 `:joblogs`（纯逻辑先成模块）。
 *
 * ## 模块 ABI
 *
 * 公开面 = 5 个文件里的 public 符号（`BuiltinFont` / `BuiltinFontStatus` / `UserFonts` / `ImportedFont` /
 * `FontPackage` / `FontInspector`）；`FontIndex` / `Json` / `JsonParser` / `InstallOutcome` 保持 `internal`，
 * 只有本模块的单测能用。
 *
 * **本批改变了模块 ABI**：`UserFonts.Staged.tempFile` 由 `internal` 转 **public** ——
 * `:app` 的导入确认浮层要用暂存文件渲染预览（`LanguageScreen.kt` 的 `FontFamily(Font(staged.tempFile))`），
 * 同模块时读得到 `internal`，搬出去后跨模块读不到（首次编译即拦下）。其余符号没有新增 / 收窄。
 */
android {
    namespace = "com.branchbase.fonts"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // `BuiltinFont.kt` 的 StateFlow / Mutex / withContext（与 :joblogs 同款做法：不靠传递依赖）
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
