plugins {
    // AGP 9 内置 Kotlin 支持 + Compose 编译器插件（与 :imageviewer / :editor 同款组合，不需要再写 buildFeatures.compose）
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

/**
 * :theme-api —— 主题**纯令牌**模块（`:ui-kit` / `:feature-browse` / `:appLite` 的最底座）。
 *
 * ## 为什么独立成模块
 *
 * 1. `:feature-browse`（只读浏览页）要抽出去，就不能反过来依赖 `:app`；而页面里 1,254 处颜色
 *    读取全部走 `Primer.XXX`（`ui/theme/Color.kt`）。令牌必须先成为**不依赖 `:app` 的模块**，
 *    否则后面每一批都要把 `:app` 拖进来；
 * 2. 这一层只有 Compose 的 `Color` / `CompositionLocal`：**不碰 `R`、不碰设置、不碰窗口、
 *    不碰头像**，所以它能独立编译、独立被未来的 `:appLite` 复用；
 * 3. 移除步骤：删本目录 + settings.gradle.kts 的 include + :app 的依赖，
 *    再把 5 个文件移回 `app/src/main/java/com/branchbase/ui/theme/`。
 *
 * ## B1 的两条临时口径（下一批收敛）
 *
 * - **Kotlin 包名仍是 `com.branchbase.ui.theme`**（与 `:app` 里剩下的 `Theme.kt` / `Motion.kt`
 *   等同包）：95 个文件 import 这些符号，改包名会一次性改动上千处调用点，
 *   留到 B2 / B7 与 `:ui-kit` 一起统一做。**模块 namespace 是 `com.branchbase.theme`，
 *   与 Kotlin 包名不同是允许的**；
 * - 因此当前是 **split package**（同一个包名跨两个模块），B1 接受这个临时状态，
 *   **B2 起把包名收敛到 `com.branchbase.theme`**。
 *
 * 搬进来的 5 个文件（745 行，全部 public、无 `internal`）：
 * `Color.kt`（Primer / CodeSyntax / ProfileColors / LanguageColors）、
 * `ThemePalette.kt`（PrimerPalette / Light·DarkPrimerPalette / LocalPrimerPalette）、
 * `HighContrastPalettes.kt`、`UiProfile.kt`（UiProfileTokens / UiProfile / UiProfileRuntime /
 * LocalUiProfile）、`TintRole.kt`（TintRole + color() / textColor()）。
 *
 * 不搬（读设置 / 窗口 / 头像 / 资源，留到 B2 与 `:ui-kit`）：`Theme.kt`、`Motion.kt`、
 * `MotionLevel.kt`、`ThemeRuntime.kt`、`BranchbaseFonts.kt`、`Avatar.kt`、`AppIcon.kt`、
 * `CardShadow.kt` / `CardShadowModifier.kt`、`IconTap.kt`。
 *
 * 依赖只有 Compose BOM + `androidx.compose.ui`（`Color` 与 compose runtime 由它传递）：
 * **不加** core-ktx / material3 / Room / R —— 模块里出现任何 `com.branchbase.R` 引用都算回退。
 */
android {
    namespace = "com.branchbase.theme"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    // Color（ui-graphics）与 @Composable / staticCompositionLocalOf（runtime）都由它传递
    implementation(libs.androidx.ui)
}
