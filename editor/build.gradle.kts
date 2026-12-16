plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

/**
 * :editor —— 代码编辑器独立模块。
 *
 * 设计约束（对齐「不盲加第三方、拆包速切、留痕可删」的要求）：
 * 1. 第三方编辑器库**只在这里**声明依赖，主应用不直接依赖它；
 * 2. 对外只暴露一个 Compose 组件（见 BranchbaseCodeEditor.kt），换库时改这一个模块；
 * 3. 移除时：删本模块 + settings.gradle.kts 的 include + 关于页那一行痕迹即可。
 *
 * 版本号只有**一个真源**：`gradle/libs.versions.toml` 的 `soraEditor`。
 * 这里把它注入 BuildConfig，`EditorModuleInfo.VERSION` 直接读注入值 ——
 * 手写常量一旦忘记同步，编译与测试都不会报错，但关于页会开始显示错误的版本号。
 */
android {
    namespace = "com.branchbase.editor"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        // 把目录里的上游版本注入成 BuildConfig，供 EditorModuleInfo 展示（真源见文件头注释）
        buildConfigField("String", "SORA_VERSION", "\"${libs.versions.soraEditor.get()}\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // 单测在 JVM 上真跑 Sora / tm4e 的分词（EditorHighlightPipelineTest）：Sora 的 Logger 会调
    // android.util.Log，不给默认实现的话，语法里只要有一条解析不到的 include 就抛「not mocked」。
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.material3)
    // 高亮的语法在后台线程加载（withContext(Dispatchers.IO)）
    implementation(libs.kotlinx.coroutines.android)

    // Sora Editor（可编辑 + TextMate 语法高亮 + 行号）
    implementation(libs.sora.editor)
    implementation(libs.sora.editor.textmate)

    // 配色的「浅色深黑 / 深色亮白」契约靠纯数据单测钉住（EditorPaletteTest）
    testImplementation(libs.junit)
}

// 单测直接按文件读 `src/main/assets` 里的语法（EditorHighlightPipelineTest），不告诉 Gradle 的话，
// 只改了语法文件而测试类没变时测试任务会被判成「无变化」而跳过 —— 上一轮的结果就成了假的绿灯。
tasks.withType<Test>().configureEach {
    inputs.dir(layout.projectDirectory.dir("src/main/assets/textmate/grammars"))
}
