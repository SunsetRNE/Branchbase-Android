plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

/**
 * :editor —— 代码编辑器独立模块（原生 Kotlin + EditText 打底）。
 *
 * 设计约束（对齐「不盲加第三方、拆包速切、留痕可删」的要求）：
 * 1. 对外只有两处入口：代码编辑器 `BranchbaseCodeEditor` 与符号栏 `BranchbaseSymbolBar`，
 *    两者都经 `EditorController` 句柄打交道（见 BranchbaseCodeEditor.kt / BranchbaseSymbolBar.kt）；
 * 2. 第三方编辑器库已移除（2026-12-24 用户裁决）：本模块**不再依赖 Sora Editor**，
 *    也没有别的第三方运行时依赖。
 */
android {
    namespace = "com.branchbase.editor"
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

    // 配色的「浅色深黑 / 深色亮白」契约靠纯数据单测钉住（EditorPaletteTest）
    testImplementation(libs.junit)
    // 语法加载器用 `org.json`（主源集由 android.jar 提供）；JVM 单测里 android.jar 的 org.json 是空壳，补真实实现
    testImplementation(libs.org.json)
    // 正则翻译层的对照（versionCode 768）：joni 是 TextMate 引擎用的正则库，单测里拿它逐条对照译文（翻译层的语义按 Oniguruma 对齐）。只在单测里，不进 APK。
    testImplementation(libs.joni)
    testImplementation(libs.jcodings)
}

// 单测直接按文件读 `src/main/assets` 里的语法（EditorLanguageTest：语法文件在不在、scopeName 对不对），
// 不告诉 Gradle 的话，只改了语法文件而测试类没变时测试任务会被判成「无变化」而跳过 —— 上一轮的结果就成了假的绿灯。
tasks.withType<Test>().configureEach {
    inputs.dir(layout.projectDirectory.dir("src/main/assets/textmate/grammars"))
    // 高亮自检（771）的样本与期望摘要在调试资产里：改了它们也要让单测重跑
    inputs.dir(layout.projectDirectory.dir("src/debug/assets"))
}
