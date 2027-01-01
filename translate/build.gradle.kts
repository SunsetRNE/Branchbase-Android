plugins {
    // AGP 9 内置 Kotlin 支持：**不要**再显式应用 org.jetbrains.kotlin.android
    // （应用了会直接报「no longer required since AGP 9.0」）
    alias(libs.plugins.android.library)
    // 481 起模块带界面（侧边工作栏的翻译宿主段内容），Compose 编译器插件必须挂上
    // （与 :ui-kit / :feature-browse / :imageviewer 同款组合，不需要再写 buildFeatures.compose）。
    alias(libs.plugins.kotlin.compose)
}

/**
 * :translate —— 沉浸式翻译独立模块。
 *
 * 设计约束（对齐 :editor 的做法：拆包速切、留痕可删）：
 * 1. **依赖方向单向**：`:app → :translate → :ui-kit → :theme-api`。模块内不引用任何 App 内类型，
 *    翻译后端由 :app 通过 [com.branchbase.translate.TranslateEngine] 注入；
 *    界面文案由壳经 `LocalTranslateRailStrings` 注入（模块**不建 res**、不复制 `:app` 的值）；
 * 2. **换服务商只改一处**：现在后端是 Rust 侧的 MyMemory（`core/src/translate/`），
 *    要换成 DeepL / 大模型，只需要 :app 换一个 `TranslateEngine` 实现；
 * 3. **移除步骤**：删本模块目录 + settings.gradle.kts 的 include + :app 的依赖与
 *    `TranslateRuntime.install` 一行 + `:app` 根层那两处 provide
 *    （`LocalTranslateRailStrings` / 侧栏宿主里的 `TranslateRailContribution` 调用）+
 *    宿主状态的 import（`MainActivity` / `SideRailHost` / `ReadmeShell`）即可
 *    （页面脚本/CSS 随模块一起被删掉）。
 *
 * ## 481 起：从纯逻辑变成带界面
 *
 * 侧边工作栏的**翻译宿主段内容**住在这里（`rail/` 包）：三个组件（数据 / 设置 / 操作）+ 条件件 +
 * 动作段（重试 / 清空本页译文）+ ① 段「本页翻译」开关。容器本身在 `:ui-kit`
 * （`com.branchbase.uikit.rail`，两个宿主共用），模块只提供 `RailContribution`。
 * **661 起**宿主状态 `TranslateRailHost` + `LocalTranslateRailHost` 也住在这里（`rail/TranslateRailHost.kt`，
 * 123 行）：它只认 `TranslatePageSnapshot` 与 Compose，对 `:app` 零耦合；原先留在壳的 `ui/translate/`，
 * 同一能力的「界面一半在模块、一半在壳」就此收口。`:app` 三个文件（`MainActivity` / `SideRailHost` /
 * `ReadmeShell`）的 import 跟着改。
 *
 * 模块内容分三层：
 * - 纯逻辑（无 Android 依赖，可 JVM 单测）：语言模型 / 判定引擎（要不要翻、翻哪一部分）/
 *   文本原语 / 分片 / 占位符保护 / LRU 与磁盘缓存 / 重试调度器 / 门面 Translator /
 *   侧栏组件段的声明纯函数（`translateRailComponentIds`）；
 * - Android 适配：设置读写（经注入的 `TranslatePrefs` 端口，模块不自带首选项文件）、
 *   assets 页面脚本装载、WebView JS 桥；
 * - 界面（Compose）：`rail/` 下的段内容与文案键（**不碰 `R`**、不 import 任何 `:app` 类型）。
 *
 * 单测仍是纯 JVM：Compose 类只在被引用时加载，现有 172 条用例与新增的声明纯函数用例都不需要设备。
 */
android {
    namespace = "com.branchbase.translate"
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    // ── 481：界面（侧边工作栏的翻译宿主段内容）──
    // 版本由 Compose BOM 决定（与 :theme-api / :ui-kit / :feature-browse 同一份），不单独写版本号。
    implementation(platform(libs.androidx.compose.bom))
    // Modifier / Alignment / clip / dp·sp / 语义
    implementation(libs.androidx.ui)
    // Icon / Text（foundation 的 background / layout / shape 由它传递，与 :ui-kit 同一口径）
    implementation(libs.androidx.material3)
    // 侧栏容器（`com.branchbase.uikit.rail`）与图标清单 / CardSegments / 阴影档位
    implementation(project(":ui-kit"))
    // `Primer.*` 令牌：`:ui-kit` 用的是 `implementation`（不传递），所以这里必须显式声明
    implementation(project(":theme-api"))

    testImplementation(libs.junit)
    // JVM 单测里 android.jar 的 org.json 是空壳，注入真实实现（与 :app 同一约定）
    testImplementation(libs.org.json)
}
