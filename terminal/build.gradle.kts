plugins {
    // AGP 9 内置 Kotlin 支持 + Compose 编译器插件（与 :imageviewer 同款组合，不需要再写 buildFeatures.compose）
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

/**
 * :terminal —— 终端命令行模拟（实验性，只有 Beta 类通道的包带）。
 *
 * 为什么独立成模块：
 * 1. 正式版不带它：`app/build.gradle.kts` 只在 debug / dev / trial / perfBeta 四个通道依赖本模块，
 *    正式版要带须显式传 `-Pbranchbase.terminal=true`；首页顶栏那枚命令行图标只在
 *    `BuildConfig.TERMINAL_ENABLED` 为真时出现 —— 能力缺席不留痕；
 * 2. 模拟器与视图用仓库内的 `:termlib` 模块（ConnectBot termlib 0.6.0 的 fork，源码进仓；Apache-2.0，libvterm 内核），
 *    伪终端与子进程在主应用已有的 Rust 内核里（`core/src/pty/`，编进 `libbranchbase_core.so`）——
 *    不新增第二个 .so，发布链路不动；
 * 3. 依赖方向单向：`:app → :terminal → :ui-kit → :theme-api`，另有 `:terminal → :termlib`。模块不认识 GitHub、不认识 Token、
 *    不 import :app 任何类型（:app 也只按类名启动本页，不在编译期依赖本模块）。
 *
 * 对外只有一个全屏页面（`TerminalActivity`，`exported=false`，按类名启动）。
 *
 * 移除步骤：删本目录 + settings.gradle.kts 的 include + :app 的依赖与 `TERMINAL_ENABLED`
 * + 首页顶栏那一处入口 + `core/src/pty/`（`lib.rs` 的 `pub mod pty;`）+ `:termlib` 模块。
 */
android {
    namespace = "com.branchbase.terminal"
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
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.material3)
    // 页面是 ComponentActivity + setContent
    implementation(libs.androidx.activity.compose)
    // 会话的退出状态用 StateFlow 暴露给页面（Compose 只传递依赖，按仓库规矩显式声明）
    implementation(libs.kotlinx.coroutines.android)
    // 顶栏走全 App 统一的浮层小卡 + 深色主题包装（与 :imageviewer 同）
    implementation(project(":ui-kit"))
    // 终端模拟器与 Compose 视图（libvterm 内核；ConnectBot termlib 0.6.0 的 fork，源码进仓，见 termlib/README.md）
    implementation(project(":termlib"))
}
