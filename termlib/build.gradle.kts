import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // AGP 9 内置 Kotlin 支持 + Compose 编译器插件（与 :terminal / :ui-kit 同款组合）
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

/**
 * :termlib —— 终端模拟器与 Compose 视图（ConnectBot termlib 0.6.0 的 fork，**源码进仓**）。
 *
 * ## 为什么是源码进仓
 *
 * 1. 2027-01-02 用户裁决：0.6.0 把画在网格外的手柄圆盘裁掉了（第 0 行起点手柄看不见、拖动仍有效），fork termlib 校准；
 *    校准后怎么消费，用户选了「源码当模块」而不是 JitPack / GitHub Packages —— 构件不经过第三方构建服务，
 *    也不必为它给 CI 加密钥；
 * 2. 来源：https://github.com/SunsetRNE/termlib 的 `branchbase/handle-calibration` 分支 `c960a7978`
 *    （基于 connectbot/termlib 的 0.6.0）。上游是 Apache-2.0，libvterm 部分是 MIT
 *    （`src/main/cpp/libvterm/LICENSE`）；来历与差别见本目录的 README.md；
 * 3. 与上游的差别只有一处：`Terminal.kt` 把选区手柄从被裁剪的内容层挪到不裁剪的覆盖层。
 *    Kotlin 包名不动（`org.connectbot.terminal`），`:terminal` 的 import 零改动。
 *
 * ## 依赖方向
 *
 * 单向：`:app → :terminal → :termlib`。本模块不认识 branchbase 的任何类型，也不依赖其它模块。
 *
 * ## 构建
 *
 * 带原生代码（libvterm + JNI 封装，CMake），所以**每次 Gradle 调用在配置阶段就要求 NDK**。
 * NDK 钉在 GitHub 托管镜像预装的版本上（CI 不用现下载）。
 * 本机（Termux / aarch64）上 SDK 的 CMake 与 NDK 工具链都是 x86-64 的、跑不起来，原生库改用预编译的
 * `src/main/jniLibs/arm64-v8a/libjni_cb_term.so`（不入库），见下面 `prebuiltNative`。
 *
 * 移除步骤：删本目录 + settings.gradle.kts 的 include + `:terminal` 的依赖 + docs/specs/modules-design.md §0.3 那一行，
 * 再把 `:terminal` 的依赖改回 Maven 上的 `org.connectbot:termlib`。
 */

// 本机（Termux / aarch64）上 SDK 的 CMake 与 NDK 工具链都是 x86-64 的，跑不起来；原生库改用预编译的
// `src/main/jniLibs/arm64-v8a/libjni_cb_term.so`（不入库，见 .gitignore）：在 `~/.gradle/gradle.properties`
// 里写 `termlib.prebuiltNative=true` 就跳过 CMake。CI 上没有这个属性，照常从源码编。
val prebuiltNative = providers.gradleProperty("termlib.prebuiltNative").isPresent

android {
    namespace = "org.connectbot.terminal"
    compileSdk = 37
    compileSdkMinor = 2

    if (!prebuiltNative) {
        // GitHub 托管镜像（ubuntu-22.04 / 24.04）预装的 NDK 是 27.3.13750724；AGP 9.5 默认要 28.2，
        // 不钉住的话 CI 每次 Gradle 调用都要现下载一份 NDK。
        ndkVersion = "27.3.13750724"
    }

    defaultConfig {
        minSdk = 24

        consumerProguardFiles("consumer-rules.pro")

        if (!prebuiltNative) {
            externalNativeBuild {
                cmake {}
            }

            ndk {
                // 本工程只出 arm64-v8a（上游 AAR 带四个 ABI，壳里再按变体排掉其余三个）。
                abiFilters += listOf("arm64-v8a")
                debugSymbolLevel = "full"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    if (!prebuiltNative) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            keepDebugSymbols.add("**/*.so")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.slf4j.api)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)

    // Jetpack Compose（与上游同款：ui / ui-graphics / ui-tooling-preview / material3 / runtime / foundation）
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.foundation)
}
