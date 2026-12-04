plugins {
    // AGP 9 内置 Kotlin 支持 + Compose 编译器插件（与 :imageviewer / :editor / :theme-api 同款组合，不需要再写 buildFeatures.compose）
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

/**
 * :ui-kit —— 共享 UI 底座（`:feature-browse` / `:appLite` 与 `:app` 共用），本批是 **B2a**。
 *
 * ## 为什么独立成模块
 *
 * 1. `:feature-browse`（只读浏览页）不能反过来依赖 `:app`，而页面里到处在用
 *    `BranchbaseIcons.*`（53 处 import）、`TintChip` / `TintTag` / `LoadState` / `LocalizedText`；
 *    这些必须先成为**不依赖 `:app` 的模块**；
 * 2. 依赖方向单向：`:app → :ui-kit → :theme-api`；
 * 3. 移除步骤：删本目录 + settings.gradle.kts 的 include + :app 的依赖，
 *    再把 6 个文件移回 `app/src/main/java/com/branchbase/ui/`（含 `icons/`）。
 *
 * ## B2a 搬了什么（6 个文件 / 4,008 行，全部 public、无 `internal`、无 `R`）
 *
 * - `icons/BranchbaseIcons.kt`（3,714 行）：本地 119 个 `ImageVector` 清单，只依赖 Compose vector API；
 * - `TintChip.kt`（67）/ `TintTag.kt`（81）：只依赖 `:theme-api` 的 `TintRole` / `color()` / `textColor()` + material3；
 * - `LoadState.kt`（42）：三态判定的纯函数，无任何 import；
 * - `LocalizedText.kt`（77）/ `LocalizedTextCompose.kt`（27）：资源 ID + 参数的文案模型与解析
 *   （`R.string` / `R.plurals` 只出现在 KDoc 示例里，模块不引用任何 `R`）。
 *
 * ## B2a 明确不搬（后续批次，理由写在 docs/specs/feature-browse-extraction.md §5）
 *
 * - `CardSurface` / `DrawerOptionRow`：依赖 `CardShadow.kt` / `CardShadowModifier.kt`，其中
 *   `sigmaToMaskFilterRadius` 是 `internal` 且被 `:app` 的测试引用，另有两个测试按路径扫这两个文件；
 * - `FloatingCard` / `CardSegments` / `CardDrawer`：依赖 `Motion.kt` 的 `ElementMotion` /
 *   `rememberPressFeedback` → `MotionRuntime`（读设置：`MotionLevel.kt` 里 import `com.branchbase.R` 与
 *   `ui.settings.motionLevel`），要先定设置注入接口（与 B3 的五组接口一起定，不在本批临时发明）；
 * - 目标页独占的 271 个字符串：页面 B5 / B6 才搬，现在搬会让 `:app` 页面混用两套 R 类。
 *
 * ## 包名口径（与 :theme-api 的 B1 相同）
 *
 * Kotlin 包名保持 `com.branchbase.ui` / `com.branchbase.ui.icons` 不变（`:app` 里还剩
 * `CardDrawer` / `CardSegments` / `CardSurface` / `DrawerOptionRow` / `FloatingCard` 同包），
 * 所以当前是**跨模块 split package**，`:app` 的 import 一行都不用改；
 * **包名收敛（`com.branchbase.uikit` / `com.branchbase.theme`）统一放到 B7（`:app` 依赖倒置）**。
 * 模块 `namespace = "com.branchbase.uikit"`，与 Kotlin 包名不同是允许的。
 */
android {
    namespace = "com.branchbase.uikit"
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
    // 主题令牌（`TintRole` / `color()` / `textColor()`）：`:app` 与未来的 `:feature-browse` 也各自直接依赖它
    implementation(project(":theme-api"))

    implementation(platform(libs.androidx.compose.bom))
    // Modifier / Alignment / clip / ImageVector / LocalContext / dp·sp
    implementation(libs.androidx.ui)
    // Icon / Text（foundation 的 background / layout / shape 由它传递）
    implementation(libs.androidx.material3)
}
