plugins {
    // AGP 9 内置 Kotlin 支持：**不要**再显式应用 org.jetbrains.kotlin.android
    alias(libs.plugins.android.library)
}

/**
 * :translate-onnx —— 端侧机器翻译引擎（ONNX Runtime + opus-mt，int8）。
 *
 * 规格：`docs/specs/local-translation-editions-design.md` §5.1 / §5.3；B0 实测记录
 * `review/local-mt-spike-2026-12-13.md`（分词 / 解码口径与真机耗时）。
 *
 * 设计约束：
 * 1. **依赖方向单向**：`:app → :translate-onnx → :translate`。本模块只实现 `:translate` 的
 *    `TranslateEngine` / `TranslateBackend`，不引用任何 App 内类型、不建 `res`、不碰 `R`；
 * 2. **模型不进 APK**：`encoder_model_int8.onnx` + `decoder_model_merged_int8.onnx` + `source.spm` +
 *    `vocab.json` 各约 50–60 MB，运行时从 GitHub Releases 下载到 `filesDir/translate/models/onnx/`
 *    （D9：应用内下载、断点续传、不做前台服务；D10：权重由本项目从 Helsinki-NLP 基座导出）；
 * 3. **只留 arm64**：AAR 自带四个 ABI（不筛共 213 MB），`abiFilters` 在 `:app` 的 `onnx` flavor 上筛；
 * 4. **本机不能编 `.so`**：AAR 自带预编译 `libonnxruntime.so`，不涉及 Rust 交叉编译。
 *
 * 移除步骤：删本目录 + `settings.gradle.kts` 的 include + `:app` 的 `onnx` flavor 与
 * `onnxImplementation` 依赖 + `app/src/onnx/` 源集 + `tools/build/variants.json` 的两条。
 *
 * 单测是纯 JVM：分词器（SentencePiece protobuf + Viterbi）与模型仓库（清单 / 断点续传 / SHA-256）
 * 都不需要设备；推理本身（`OpusMtModel`）要真机。
 */
android {
    namespace = "com.branchbase.translate.onnx"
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

// 真实模型比对（可选）：`-Dbranchbase.onnx.models=/含 opus-mt-en-zh 的目录` 时传给测试 JVM。
// 模型不进仓库，没有这个属性时那几条用例自动跳过。
tasks.withType<Test>().configureEach {
    System.getProperty("branchbase.onnx.models")?.let { systemProperty("branchbase.onnx.models", it) }
}

dependencies {
    implementation(project(":translate"))
    // ONNX Runtime（AAR 自带 arm64 预编译 .so；MIT）。版本只在版本目录里维护。
    implementation(libs.onnxruntime.android)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.junit)
    // JVM 单测里 android.jar 的 org.json 是空壳，注入真实实现（与其它模块同一约定）
    testImplementation(libs.org.json)
}
