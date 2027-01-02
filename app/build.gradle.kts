import com.android.build.api.variant.impl.VariantOutputImpl
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// ── 版本号标准化 ──
// 工程版本号（version.properties，手动维护）
val versionProps = Properties()
val versionPropsFile = rootProject.file("version.properties")
if (versionPropsFile.exists()) {
    versionPropsFile.inputStream().use { versionProps.load(it) }
}
val engineeringVersion = versionProps.getProperty("versionName") ?: "1.0.0"
val engineeringVersionCode = (versionProps.getProperty("versionCode") ?: "1").toIntOrNull() ?: 1

// 终端命令行模拟（实验性）：Beta 类通道（debug / dev / trial / perfBeta）默认带 `:terminal`；
// 正式版要带须显式传 `-Pbranchbase.terminal=true`。与文件末尾 dependencies 块里的依赖声明一起看：
// 开关为真才有 `releaseImplementation(project(":terminal"))`，`TERMINAL_ENABLED` 也只在这时为真，
// 入口图标与模块永远同进同出。
val terminalInRelease = providers.gradleProperty("branchbase.terminal").orNull.toBoolean()

// 带 `:terminal` 的通道（Beta 类四个）；正式版只在 `terminalInRelease` 为真时带上。
val terminalBuildTypes = listOf("debug", "dev", "trial", "perfBeta")

// 构建时间（年月日-时分，固定 Asia/Shanghai 时区，避免本地与 CI 时区差异）
// 优先读取 tools/build/assemble.sh 注入的环境变量，保证跨阶段版本参数一致
fun buildTimestamp(): String =
    System.getenv("BRANCHBASE_BUILD_TIME") ?: LocalDateTime.now(ZoneId.of("Asia/Shanghai"))
        .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))

// 七位 git 哈希。
//
// 配置缓存兼容性：配置阶段**不能启动外部进程**（ProcessBuilder 会让
// `org.gradle.configuration-cache=true` 直接失败）。CI 与本地构建脚本
// （tools/build/assemble.sh）都会注入 BRANCHBASE_GIT_HASH；
// 直接从 IDE 构建时退化为 unknown —— 只影响 BuildConfig 的展示值。
fun gitShortHash(): String =
    System.getenv("BRANCHBASE_GIT_HASH")?.takeIf { it.isNotBlank() } ?: "unknown"

val buildTime = buildTimestamp()
val gitHash = gitShortHash()
// 标准版本号 = 工程版本号-年月日-时分-七位哈希
val standardVersion = "$engineeringVersion-$buildTime-$gitHash"

// APK 名里的 CPU ABI 段（versionCode 544）：真源是变体注册表顶层的 `abi`（当前 arm64-v8a）。
// Gradle 的产物名、CI 的发布附件清单、`4 verify` 节点的产物定位与 ABI 真实性核对读的是**同一份注册表** ——
// 改一处全链路一起变，不会出现「名字改了、附件清单没改」这种发版才发现的事故。
@Suppress("UNCHECKED_CAST")
val apkAbi: String = run {
    val registry = groovy.json.JsonSlurper().parse(rootProject.file("tools/build/variants.json")) as Map<String, Any?>
    registry["abi"] as? String
        ?: throw GradleException("tools/build/variants.json 缺顶层 abi（形如 arm64-v8a）")
}

// Git 配置包（libgit2）版本：真源是 core/Cargo.toml 的 `git2 = "0.21"`（vendored libgit2 1.9.x）。
//
// 关于页此前把这串**写死在 Kotlin 里**（`"libgit2 1.7.2"`）—— 依赖升级后界面会悄悄说谎，
// 编译与测试都发现不了。现在构建期注入成 BuildConfig；交叉编译 core 换上游时，
// 用 `-Pbranchbase.libgit2Version=x.y.z`（或 gradle.properties）覆盖，不必再改 UI。
val libgit2Version: String = providers.gradleProperty("branchbase.libgit2Version").getOrElse("1.9.8")

// UI profile：standard / accessible。默认 standard（不改变现有产物）。
// 这条只注入 BuildConfig + 根组合的字体缩放；真正的 edition 变体等产品差异定下来再进注册表
// （见 docs/specs/BUILD-NOTES.md §10.6 / §10.7）。
val uiProfile: String = providers.gradleProperty("uiProfile").getOrElse("standard")
require(uiProfile in setOf("standard", "accessible")) {
    "uiProfile 只支持 standard / accessible，收到：$uiProfile"
}

// 默认字体：system / wenkai。只决定「用户从没在设置里选过」时的初值 ——
// 用户在设置里切过一次之后，一律以 `font_choice` 为准（构建参数不再影响他）。
//
// ⚠️ versionCode 408 起语义变了：文楷不再随 APK 分发（25MB 移出基础包），
// 所以 `wenkai` **不等于「这个变体内置文楷」**，而是「首启把该档设为偏好，并在后台尝试下载」。
// 下载失败 / 离线时正文与界面先按系统字体渲染（`FontRuntime` 会把未安装的 Wenkai 降级成
// System），设置页可重试；下载成功后自动生效。构建参数**不再改变包体**，只改变首启行为。
//
// 本地等价 `-PdefaultFont=wenkai`；CI 手动触发工作流时由 `default_font` 入参注入
// （见 .github/workflows/build-beta.yml 与 docs/specs/BUILD-NOTES.md §10.8）。
val defaultFont: String = providers.gradleProperty("defaultFont").getOrElse("system")
require(defaultFont in setOf("system", "wenkai")) {
    "defaultFont 只支持 system / wenkai，收到：$defaultFont"
}

// ── Release 签名（从 CI Secrets 环境变量注入） ──
val releaseKeystoreBase64 = System.getenv("KEYSTORE_BASE64")
val releaseStorePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
val releaseKeyAlias = System.getenv("KEY_ALIAS") ?: ""
val releaseKeyPassword = System.getenv("KEY_PASSWORD") ?: ""

// 解码 base64 keystore 到临时文件（仅当 CI 提供 KEYSTORE_BASE64 时生效）
val releaseKeystoreFile: File? = releaseKeystoreBase64?.let { b64 ->
    val f = File(rootProject.layout.buildDirectory.get().asFile, "release.keystore")
    f.parentFile?.mkdirs()
    f.writeBytes(Base64.getDecoder().decode(b64))
    f
}

android {
    namespace = "com.branchbase"
    compileSdk = 37
    compileSdkMinor = 2

    /**
     * 语言资源目录即语言清单：`values-en/`、`values-ja/` … 存在哪些目录，
     * AGP 就自动生成包含哪些 locale 的 `locales_config.xml`，并把 `android:localeConfig`
     * 指过去（manifest 里不写这一条，避免手写清单与资源目录分家）。
     *
     * 为什么用它 —— 把「加一种语言」的成本压到**加一个目录**：
     * - 运行时 `LocaleConfig(context).supportedLocales` 读它，语言页据此渲染（不必维护语言列表）；
     * - 系统设置里的「应用语言」页也读它（API 33+），所以自带一份由系统绘制的入口；
     * - 清单与资源目录由构建保证一致，不会出现「列了某种语言却没有对应文案」。
     *
     * 注意：只有 API 33+ 认这份清单。低于 33 的系统忽略它，App 侧的语言入口也整行不出现
     * （见 `ui/settings/LanguageScreen.kt` 的显示条件）。
     */
    androidResources {
        generateLocaleConfig = true
        // 注意：这里曾经有一条针对 `ttf` 的 `noCompress` 声明 —— 正文字体是一份 24.9MB 的 TTF 资产，
        // 两个消费者（`Typeface` 与 WebView `@font-face`）都要按字节流读它。
        // 从 versionCode 408 起字体**按需下载**（`:fonts` 模块的 `BuiltinFont.kt`），
        // APK 里不再有 ttf 资产，这条 noCompress 也就没有服务对象了：
        // 留着它只会让以后误放回来的字体悄悄变大包体（压缩率与内存的取舍见 BUILD-NOTES §10.8）。
    }

    defaultConfig {
        applicationId = "com.branchbase"
        minSdk = 24
        targetSdk = 35
        versionCode = engineeringVersionCode
        versionName = standardVersion
        // 桌面标签 = `${appLabel}${channelLabel}`（manifest 两处 `android:label`）。
        // `appLabel` 归 edition flavor（standard 不覆盖 → 落到这里的正式名），`channelLabel` 归
        // build type（渠道词：` beta` / ` dev` / ` test` / ` perf`；正式版为空）。
        // 拆成两个占位符，是为了让 flavor 与 build type 各管一段、互不覆盖
        // （规格 docs/specs/local-translation-editions-design.md §2）。
        manifestPlaceholders["appLabel"] = "Branchbase"
        manifestPlaceholders["channelLabel"] = ""

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // 注入版本号（工程版本号 + 标准版本号 + 构建时间 + 七位哈希）
        buildConfigField("String", "ENGINEERING_VERSION", "\"$engineeringVersion\"")
        buildConfigField("String", "STANDARD_VERSION", "\"$standardVersion\"")
        buildConfigField("String", "BUILD_TIME", "\"$buildTime\"")
        buildConfigField("String", "GIT_HASH", "\"$gitHash\"")
        // Git 配置包（libgit2）版本：跟随 core/Cargo.toml 的 git2 依赖，见文件上方注释
        buildConfigField("String", "LIBGIT2_VERSION", "\"$libgit2Version\"")
        buildConfigField("String", "UI_PROFILE", "\"$uiProfile\"")
        buildConfigField("String", "DEFAULT_FONT", "\"$defaultFont\"")
    }

    signingConfigs {
        // 固定 debug 签名（入库），确保本地与 CI 的 Beta 签名一致，可覆盖安装
        create("beta") {
            storeFile = rootProject.file("app/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Release 签名（从 CI Secrets 注入，仅在提供 KEYSTORE_BASE64 时生效）
        if (releaseKeystoreFile != null) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        /**
         * 慢帧日志（`FrameWatch`）的**编译通道默认值**。
         *
         * 需求：正式编译（`build-release.yml` → `assembleRelease`）**默认关闭**，
         * Beta（`build-beta.yml` → `assembleDebug` / `assemblePerfBeta`）**默认开启**。
         *
         * 为什么按通道分：慢帧日志是**诊断仪表**，会给日志文件持续增量，正式版用户不该
         * 无缘无故多出一份常年写入的文件；而 Beta 的全部意义就是拿来测。运行时开关
         * （设置 → 关于与诊断 → 慢帧日志）永远保留，所以正式版用户可以临时打开来抓一次。
         */
        debug {
            signingConfig = signingConfigs.getByName("beta")
            // 全面测试矩阵（2026-11-24 起）：五个渠道**各自独立的 applicationId**，
            // 同一台设备可并排安装、数据与登录态互相隔离。Beta 不再占用正式版的包名。
            applicationIdSuffix = ".beta"
            manifestPlaceholders["channelLabel"] = " beta"
            // Beta 版：标准版本号尾部附加 "-Beta"
            versionNameSuffix = "-Beta"
            buildConfigField("boolean", "FRAME_WATCH_DEFAULT", "true")
            // 终端命令行模拟：Beta 带（dev / trial 经 initWith 继承）
            buildConfigField("boolean", "TERMINAL_ENABLED", "true")
        }
        release {
            if (releaseKeystoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
            // R8 从这里开始真正启用（2026-12-02 / versionCode 409，工单 407）：
            // ① 字体（-25MB）与 material-icons（-11,105 个类）已在 406/408 移出输入类图，
            //    本机 1GB 内存才有机会跑完 R8；
            // ② `isShrinkResources` 会删「看起来没人用」的资源 —— 全仓 `getIdentifier(` 为 0，
            //    locales_config 由 AGP 生成、按现有翻译目录推导，不靠运行期按名查找，故不需要 keep.xml；
            // ③ **debug / dev / trial 仍是 debug 变体**（isDebuggable=true），不开 R8：
            //    它们的存在意义就是可调试，性能结论只在 perfBeta / release 上取。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField("boolean", "FRAME_WATCH_DEFAULT", "false")
            // 终端命令行模拟：正式版默认不带（见文件顶部的 terminalInRelease）
            buildConfigField("boolean", "TERMINAL_ENABLED", terminalInRelease.toString())
        }
        /**
         * 性能测试版：**release 的性能特征 + beta 的签名**。
         *
         * 为什么需要它 —— 在此之前想评一次动效/滚动性能只能二选一：
         * - beta（`assembleDebug` + 入库的 beta 钥匙）：能覆盖安装，但 `isDebuggable=true`
         *   → ART 几乎不做 AOT、也拿不到依赖自带的 baseline profile，**测出来的不是真实性能**；
         * - 正式版（`assembleRelease` + CI secrets 里的 release 钥匙）：性能真实，
         *   但签名与 beta 不同 → **必须卸载才能装**，登录态与缓存全清，首轮都是冷缓存，
         *   同样没法做「改前 / 改后」对比。
         *
         * 这个变体取两者交集：`initWith(release)` 拿到 `isDebuggable=false`（ART 才愿意 AOT、
         * AGP 才会把 baseline profile 合进 APK），签名却沿用入库的固定 beta 钥匙 —— 覆盖安装即可。
         */
        /**
         * **全面测试矩阵：五个渠道、五个独立包名**（2026-11-24 起）。
         *
         * | 渠道 | applicationId | 签名 | 用途 |
         * |---|---|---|---|
         * | 正式版 | `com.branchbase` | 正式钥匙 | 用户实际安装的稳定版 |
         * | Beta | `com.branchbase.beta` | beta 钥匙 | 预发布，push main 自动出 |
         * | Perf | `com.branchbase.perf` | beta 钥匙 | 性能诊断（非 debuggable + beta 签名） |
         * | Dev | `com.branchbase.dev` | beta 钥匙 | 自己用的开发包 |
         * | Test | `com.branchbase.test` | beta 钥匙 | 给别人试的测试包 |
         *
         * 全部**可以并排安装**：`applicationIdSuffix` 不同 → 数据/登录态/通知互相隔离，
         * 不必为了试一个渠道先卸载另一个。正式版保留 `com.branchbase`，是为了不让
         * 已经装了稳定版的用户「换成一个新应用」。
         *
         * - 标签：`Branchbase beta` / `Branchbase perf` / `Branchbase dev` / `Branchbase test`
         *   （manifest 的 `${appLabel}${channelLabel}` 占位符：渠道词在 `channelLabel` 里）；
         * - 依赖的 library 模块只有 debug/release 两套变体 → matchingFallbacks 指回 debug/release
         *   （dev/test 本质是 debug 的可区分副本）。
         */
        create("dev") {
            initWith(getByName("debug"))
            // initWith 会把 debug 的签名与 FRAME_WATCH_DEFAULT 一起复制过来，这里只改渠道差异
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            manifestPlaceholders["channelLabel"] = " dev"
            matchingFallbacks += listOf("debug")
        }
        /**
         * 对外是 **test 渠道**（包名 `com.branchbase.test`、标签 `Branchbase test`、APK `-test`），
         * 但内部 build type 只能叫 `trial`：AGP **保留 `test` 前缀**给测试组件
         * （`BuildType names cannot start with 'test'`，实测会直接构建失败）。
         * 所以"渠道名"由 `applicationIdSuffix` / 标签 / APK 后缀表达，build type 名只是实现细节。
         */
        create("trial") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            manifestPlaceholders["channelLabel"] = " test"
            matchingFallbacks += listOf("debug")
        }

        create("perfBeta") {
            initWith(getByName("release"))
            // ⚠️ 必须在 initWith 之后覆盖：release 的 signingConfig 与 buildConfigField 会被一起复制过来
            signingConfig = signingConfigs.getByName("beta")
            versionNameSuffix = "-Beta"
            // initWith(release) 已带回 isMinifyEnabled=true / isShrinkResources=true；
            // 这里显式再写一遍，是为了让「性能包 = release 的优化面」这条契约在 build.gradle.kts
            // 里一眼可查（源码级钉子 `R8ConfigTest` 也钉这两个值）。
            isMinifyEnabled = true
            isShrinkResources = true
            // 性能测试版属于 Beta 通道：慢帧日志默认开启（见 buildTypes 顶部的说明）
            buildConfigField("boolean", "FRAME_WATCH_DEFAULT", "true")
            // ⚠️ 同上：initWith(release) 会把 release 的 TERMINAL_ENABLED（默认 false）带过来，
            // 性能包属于 Beta 类通道，这里覆盖回 true（依赖声明在文件末尾）
            buildConfigField("boolean", "TERMINAL_ENABLED", "true")
            // 独立包名：性能包与 Beta 包并排安装，才能在同一台机器上做「改前 / 改后」对比
            applicationIdSuffix = ".perf"
            manifestPlaceholders["channelLabel"] = " perf"
            // 依赖的 library 模块只有 debug/release 两套变体，这里指回去
            matchingFallbacks += listOf("release")
        }
    }

    // 终端接线（任务页 ↔ 终端会话，`app/src/terminal/java`）只在带 `:terminal` 的通道编译：
    // 它在编译期引用 `:terminal` 的类型，放进 `src/main` 的话不带终端的正式版编不过。
    // 装配按类名来（`BranchbaseApp`），所以不带终端的包里没有这个类、也没有任何痕迹。
    sourceSets {
        val withTerminal = terminalBuildTypes + if (terminalInRelease) listOf("release") else emptyList()
        withTerminal.forEach {
            // 两边都挂：只挂 `java` 时 Kotlin 编译任务不认这个目录（接线类没进包，按类名装配静默跳过，
            // 真机首板任务页里没有终端记录；`TerminalGlueCompiledTest` 钉住它必须编进来）。
            getByName(it).java.srcDir("src/terminal/java")
            getByName(it).kotlin.srcDir("src/terminal/java")
        }
    }

    // ── edition 维度（本地机器翻译三 edition）──
    //
    // 规格：docs/specs/local-translation-editions-design.md §2 / §3.1。
    // `standard`（= 现状，不带本地翻译）与五个 build type 各自组合成
    // `standardDebug` / `standardRelease` / `standardDev` / `standardTrial` / `standardPerfBeta`；
    // `onnx`（B3 第二刀）只做 `onnxDebug` / `onnxRelease` 两个变体（D6：dev / trial / perfBeta
    // 对本地引擎没有独立用途，变体数不乘开）；`mlkit` 是 B4。
    //
    // 库模块不带 flavor 维度，仍按 build type 匹配（上面的 matchingFallbacks 不变）。
    // standard 不设 applicationIdSuffix / versionNameSuffix / 标签占位符，所以包名、版本名、
    // APK 名、桌面标签与加 flavor 之前逐字相同。
    flavorDimensions += "edition"
    productFlavors {
        create("standard") {
            dimension = "edition"
        }
        create("onnx") {
            dimension = "edition"
            // versionName = 工程版本号 + edition 后缀 + build type 现有后缀（`2.1.5-onnx-Beta`）。
            versionNameSuffix = "-onnx"
            // 桌面标签 = `${appLabel}${channelLabel}`：edition 给 appLabel，build type 给渠道词。
            manifestPlaceholders["appLabel"] = "Branchbase onnx"
            // 只留 arm64（规格 §5.1 / §7）：onnxruntime-android 的 AAR 自带四个 ABI 的 libonnxruntime.so，
            // 不筛是 +213 MB，只留 arm64 是 +52.8 MB。
            ndk { abiFilters += listOf("arm64-v8a") }
        }
    }

    compileOptions {
        // core library desugaring 保留开启：它最早是为 Sora Editor 的 language-textmate 开的，
        // 那两条依赖已移除（versionCode 728）；关掉是否影响其它变体没有逐个验过，先不动。
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// APK 输出文件名：Branchbase-工程版本号-年月日-时分-七位哈希[<edition 段>][-debug|-perfBeta|-dev|-test]-<abi>.apk
// 例：Branchbase-1.0.3-20260902-2226-a1b2c3d-debug-arm64-v8a.apk / Branchbase-1.0.3-20260902-2226-a1b2c3d-arm64-v8a.apk
androidComponents {
    // 白名单（规格 §3.1 第 4 条）：只留真实存在的组合 —— standard × 五个 build type、
    // onnx × {debug, release}。不用的组合在这里关掉，变体数才不会 flavor × buildType 乘开。
    beforeVariants { builder ->
        val edition = builder.productFlavors.firstOrNull { it.first == "edition" }?.second
        val buildType = builder.buildType
        val allowed = when (edition) {
            "standard" -> true
            "onnx" -> buildType in setOf("debug", "release")
            else -> false
        }
        if (!allowed) builder.enable = false
        // 包名不在这里改：AGP 9.0.0 的 ApplicationVariantBuilder **没有** applicationIdSuffix
        // （B0 实测，写了脚本编译不过），改在下面的 onVariants 里用 variant.applicationId.set(...)。
    }
    onVariants { variant ->
        // 包名（规格 §2 / D1）：正式版三个 edition 共用 `com.branchbase`（可互相覆盖安装）；
        // 非 release 的变体 = `com.branchbase.<edition><build type 现有后缀>`（`com.branchbase.onnx.beta`）。
        // standard 不动 —— 它的包名由 defaultConfig + buildTypes 的 applicationIdSuffix 决定，与加 flavor 之前逐字相同。
        val edition = variant.productFlavors.firstOrNull { it.first == "edition" }?.second
        val bt = variant.buildType ?: ""
        if (edition != null && edition != "standard" && bt != "release") {
            val base = android.defaultConfig.applicationId
            val btSuffix = android.buildTypes.getByName(bt).applicationIdSuffix ?: ""
            variant.applicationId.set("$base.$edition$btSuffix")
        }
        // 带 `:terminal` 的变体：`:termlib` 只编 arm64-v8a（`apkAbi`）；其余三个 ABI（x86 / x86_64 / armeabi-v7a）
        // 仍按变体排掉 —— 以前 termlib 是 AAR 依赖时它自带四个 ABI、库模块的 `ndk.abiFilters` 管不到，
        // 所以在壳里排；现在源码进仓了，这一段是防御（`:termlib` 加了别的 ABI 时不用再动壳）。
        // 只动带 `:terminal` 的通道：正式版的打包与本批之前逐字相同。
        if (variant.buildType in terminalBuildTypes || (variant.buildType == "release" && terminalInRelease)) {
            variant.packaging.jniLibs.excludes.addAll("lib/x86/**", "lib/x86_64/**", "lib/armeabi-v7a/**")
        }
        variant.outputs.forEach { output ->
            // 渠道段：各个变体要在 dist/ 里能分辨 —— release 不带后缀，其余带自己的渠道名
            val channelSuffix = when (variant.buildType) {
                "debug" -> "-debug"
                "perfBeta" -> "-perfBeta"
                "dev" -> "-dev"
                // 渠道对外叫 test（内部 build type 是 trial，见上面的注释）
                "trial" -> "-test"
                else -> ""
            }
            // edition 段：standard 不带（结果与加 flavor 之前逐字相同）；
            // 其余 edition 取 `-<flavor 名>`（onnx / mlkit 是 B3 / B4）。
            val editionSuffix = variant.flavorName?.takeIf { it != "standard" }?.let { "-$it" } ?: ""
            (output as VariantOutputImpl).outputFileName.set(
                "Branchbase-${standardVersion}${editionSuffix}${channelSuffix}-${apkAbi}.apk"
            )
        }
    }
}

/**
 * 打包护栏：arm64 的 Rust 核心（`libbranchbase_core.so`）必须在场。
 *
 * ## 为什么需要它（2026-11-24 的真实现场）
 *
 * `main` 分支按约定**不留 `.so`**（见 `docs/specs/BUILD-NOTES.md` §四：CI 交叉编译后把产物
 * force-push 到 `beta` 分支，main 只放源码）。于是从干净克隆直接 `assembleDebug` 会产出一个
 * **能装、能启动、但一进 `MainActivity` 就崩**的 APK：
 *
 * ```
 * Caused by: java.lang.UnsatisfiedLinkError: dlopen failed: library "libbranchbase_core.so" not found
 *     at com.branchbase.core.RustBridge.<clinit>(RustBridge.kt:39)
 *     at com.branchbase.MainActivity.onCreate(MainActivity.kt:118)
 * ```
 *
 * 因为 `RustBridge` 的类初始化第一句就是 `System.loadLibrary("branchbase_core")`，
 * 而 `MainActivity.onCreate` 在 `setContent` **之前**就碰它 —— `Application` 都走不完，
 * 应用内的日志页自然也起不来（现场只能靠 `adb logcat -b crash`）。
 * 那天 `assembleDebug` 是**全绿**的：构建成功不等于产物可运行，这道检查补的就是这个空档。
 *
 * ## 两道互补的机制（都不能用 `doFirst`）
 *
 * 1. **硬保证**：把 `.so` 声明成打包任务的**输入文件**。缺文件时 Gradle 在任务执行前自己就会
 *    失败 —— 这一层不受 configuration cache 影响（配置期被跳过时，输入快照照样会校验）；
 * 2. **可操作的提示**：配置期检查「这次是不是要打 APK」，是的话直接抛一条中文错误，
 *    给出两条恢复路径。
 *
 * ⚠️ **不要改回 `doFirst {}`**：Kotlin DSL 脚本里的任务动作会被 configuration cache 序列化，
 * `doFirst` 抓到的脚本对象不可序列化，Gradle 9 会直接报
 * `cannot serialize Gradle script object references`（实测）。上面这两道机制都不进任务动作，
 * 所以与 configuration cache 兼容。
 *
 * ## 为什么只拦打包
 *
 * 改 Kotlin / UI、跑单测都不该被迫先编一遍 Rust（`compileStandardDebugKotlin` /
 * `testStandardDebugUnitTest` 不受影响）；但**产出一个装不上的 APK** 必须当场拦下 ——
 * 那才是会流到用户手机上的东西。
 */
val coreSoFile = layout.projectDirectory.file("src/main/jniLibs/arm64-v8a/libbranchbase_core.so").asFile
// 打包任务名 = `package` + Gradle 变体名（edition 段在前、build type 段在后）：standard 那一套 + onnx 的两个变体。
val apkPackagingTaskNames = setOf(
    "packageStandardDebug",
    "packageStandardRelease",
    "packageStandardPerfBeta",
    "packageOnnxDebug",
    "packageOnnxRelease",
)

// ① 硬保证：`.so` 是打包任务的输入。缺文件 ⇒ Gradle 的执行前校验必然失败。
tasks.configureEach {
    if (name in apkPackagingTaskNames) {
        inputs.file(coreSoFile).withPropertyName("branchbaseCoreSo")
    }
}

// ② 可操作的提示：只在「本次调用会产出一个 APK」时检查（配置期，不进任务动作）。
// 读文件存在性会被 configuration cache 记进指纹：文件被删/放回都会让配置正确失效。
fun requestsApkPackaging(taskPath: String): Boolean {
    val name = taskPath.substringAfterLast(':')
    if (name.contains("AndroidTest") || name.contains("UnitTest")) return false
    // 「会产出 APK/AAB」的入口：assemble* / bundle* / install* / build。
    // AndroidTest / UnitTest 变体不需要这个 .so（测试 APK 不打包应用的原生库），前面已排除。
    return name == "build" ||
        name.startsWith("assemble") || name.startsWith("bundle") || name.startsWith("install") ||
        name in apkPackagingTaskNames
}

if (gradle.startParameter.taskNames.any(::requestsApkPackaging) &&
    (!coreSoFile.exists() || coreSoFile.length() == 0L)
) {
    throw GradleException(
        """
        |缺少 Rust 核心（或文件是 0 字节）：${coreSoFile.path}
        |
        |没有它的 APK 一启动就崩（RustBridge.<clinit> 的 System.loadLibrary）：
        |  UnsatisfiedLinkError: dlopen failed: library "libbranchbase_core.so" not found
        |
        |恢复（二选一）：
        |  1) 只改了 Kotlin / UI —— 一条命令取同 commit 的产物（秒级）：
        |       tools/build/fetch-core.sh
        |     它会按 HEAD 的哈希找同名 Beta 包并解出 .so；找不到时退到 origin/beta 那份，
        |     但会先算 core/ 与 RustBridge.kt 的差异 —— 对不上就拒绝写入（不悄悄换版本）。
        |  2) 改了 core/ 或 RustBridge.kt —— 必须重编：
        |       tools/build/build-core.sh        （本地需要 NDK sysroot，ARM64 约 18 分钟）
        |
        |.so 必须与 Kotlin 侧的 JNI 声明同代；拿旧 .so 顶替只会把崩点推到更晚。
        """.trimMargin(),
    )
}

// Force use of ARM64 binaries for AAPT2 in Proot environment
configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "com.android.tools.build" && requested.name == "aapt2") {
            useTarget("com.android.tools.build:aapt2:${'$'}{requested.version}:linux-aarch64")
        }
    }
}

dependencies {

    // 代码编辑器独立模块（原生 Kotlin + EditText 打底）—— 换内核只动 :editor
    implementation(project(":editor"))

    // 沉浸式翻译独立模块（设置 / 分片 / 占位符保护 / 缓存 / 调度 / 页面脚本）
    // :app 只提供后端实现（RustTranslateEngine）并在 Application 里 install 一次
    implementation(project(":translate"))

    // 内建下载独立模块（下载引擎 / 前台服务 / 通知进度 / 通知权限 / 安装与打开文件）
    // :app 只注入凭据与小图标（DownloaderRuntime.install 一行）
    implementation(project(":downloader"))

    // 图片查看器独立模块（正文页点图放大：双指缩放 / 双击 / 下拉关闭）
    implementation(project(":imageviewer"))

    // 作业日志独立模块（取数单飞合并 / 分组切段 / 内存与磁盘缓存）
    // :app 只注入日志来源（RustBridge）与缓存适配（PageCache），见 JobLogWiring.kt
    implementation(project(":joblogs"))

    // 字体引擎独立模块（按需下载内置字体 / 导入字体的校验与落盘 / 分发包静态检查）
    // 包名仍是 com.branchbase.core.fonts（整搬后只存在于 :fonts），:app 的 import 一行未改
    implementation(project(":fonts"))

    // 主题纯令牌独立模块（Primer 色板 / 色板角色 / UiProfile / TintRole，745 行）
    // 包名已收敛到 com.branchbase.theme（B7c；B1 的临时口径到此结束）
    implementation(project(":theme-api"))

    // 共享 UI 底座独立模块（B2a：BranchbaseIcons 3,714 行 + TintChip / TintTag / LoadState /
    // LocalizedText(+Compose) 294 行）；包名已收敛到 com.branchbase.uikit / com.branchbase.uikit.icons（B7c）
    implementation(project(":ui-kit"))

    // 只读浏览功能模块（B3：外跳守卫 + 面包屑纯函数 + §4.1 的四组接口）；
    // 搬来的两个文件包名仍是 com.branchbase.ui.repository（split package，推迟到 :appLite 批收敛）
    implementation(project(":feature-browse"))

    // core 收口函数的共享位置（versionCode 445）：optNonNullString + engineErrorStatus / 认码。
    // 包名仍是 com.branchbase.core（split package，推迟到 :appLite 批收敛），:app 的 import 一行未改。
    implementation(project(":core-json"))

    // 消息能力的逻辑层常驻模块（M2 骨架：规格 §2 的六个注入端口 + MessageSources 空实现）：
    // :app 只提供端口实现（网络 / 写操作 / 缓存 / 会话 / 偏好 / 环境），见 messages/MessageShell.kt。
    implementation(project(":messages"))

    // 终端命令行模拟（实验性）：只有 Beta 类通道带；正式版要带须显式传 `-Pbranchbase.terminal=true`
    // （开关与 `TERMINAL_ENABLED` 的定义在文件顶部）。壳不 import 它的任何类型 —— 按类名启动
    // `com.branchbase.terminal.TerminalActivity`，入口图标只在 `TERMINAL_ENABLED` 为真时画。
    terminalBuildTypes.forEach { "${it}Implementation"(project(":terminal")) }
    if (terminalInRelease) "releaseImplementation"(project(":terminal"))

    // 端侧翻译引擎（ONNX Runtime + opus-mt）：**只进 `onnx` flavor**（规格 §3.1 第 2 条），
    // 标准版不带这个模块，也不带它的任何入口；壳不 import 它的类型，由 `app/src/onnx/` 源集注册后端。
    "onnxImplementation"(project(":translate-onnx"))

    // core library desugaring：保留开启（原因见上面 compileOptions 的注释）
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    // 更新清单的周期拉取（规格 docs/specs/update-feed-design.md §7）：只被 core/update/UpdateWorker 用。
    implementation(libs.androidx.work.runtime.ktx)
    // Shizuku / Stellar 静默安装（规格 docs/specs/update-feed-design.md §6.1）：api 是接口，provider 是 Binder 的入口。
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    // 液态玻璃（backdrop 采样 + AGSL 折射）：只被 ui/navigation 的玻璃栏用；
    // 选型与版本理由见 gradle/libs.versions.toml 的 kyantBackdrop，来源登记在 THIRD-PARTY-NOTICES.md
    implementation(libs.kyant.backdrop)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    // JVM 单测里 android.jar 的 org.json 是空壳（方法抛 not mocked），补真实实现
    testImplementation(libs.org.json)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
