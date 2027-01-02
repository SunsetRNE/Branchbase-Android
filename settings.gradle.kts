pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://repo1.maven.org/maven2")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        maven("https://repo.huaweicloud.com/repository/gradle-plugin/")
        maven("https://repo.huaweicloud.com/repository/maven/")
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google()
        maven("https://maven.aliyun.com/repository/central")
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        maven("https://repo.huaweicloud.com/repository/maven/")
    }
}

rootProject.name = "Branchbase"
include(":app")
// 代码编辑器独立模块（原生 Kotlin + EditText 打底）：
// 换内核只动这个模块，主应用只依赖它的公开 API（BranchbaseCodeEditor）。
include(":editor")

// 沉浸式翻译独立模块：
// 「设置 / 分片 / 占位符保护 / 缓存 / 调度重试 / 页面脚本」都收进这一个模块，
// 翻译后端以接口注入（:app 提供 Rust 实现），换服务商或整体移除只动它。
// 481 起**从纯逻辑变成带界面**：侧边工作栏的翻译宿主段内容（三个组件 + 条件件 + 动作段 +
// ① 段「本页翻译」开关）也住在这里（`rail/` 包），**661 起**宿主状态 `TranslateRailHost` 也住在这里；
// 依赖方向仍是单向
// `:app → :translate → :ui-kit → :theme-api`；模块不建 res、不碰 R，文案由壳经
// `LocalTranslateRailStrings` 注入。
// 移除步骤：删本目录 + 本行 include + :app 的依赖与三处接线（`TranslateRuntime.install`、
// `TranslateSettings.installSecretStore` / `installPrefs`）+ `:app` 根层那两处 provide
// （`LocalTranslateRailStrings` / 侧栏宿主里的段内容调用）。
include(":translate")

// 端侧机器翻译引擎（ONNX Runtime + opus-mt，int8）：只被 `:app` 的 `onnx` flavor 依赖
// （`onnxImplementation`），标准版不带它。依赖方向 `:app → :translate-onnx → :translate`；
// 模型运行时下载、不进 APK；AAR 自带预编译 `.so`（不涉及 Rust 交叉编译）。
// 移除步骤：删本目录 + 本行 include + `:app` 的 `onnx` flavor / 依赖 / `app/src/onnx/` 源集 +
// `tools/build/variants.json` 的 `onnxRelease` / `onnxDebug` 两条。
// 规格：docs/specs/local-translation-editions-design.md §5.1。
include(":translate-onnx")

// 内建下载模块：
// 「下载引擎（断点 / 进度 / 重定向鉴权）/ 前台服务 / 通知进度 / 通知权限 / 安装与打开文件」
// 收进这一个模块；凭据、通知小图标由 :app 注入，模块内不引用任何 App 类型。
// 移除步骤：删本目录 + 本行 include + :app 的依赖与 DownloaderRuntime.install 一行。
include(":downloader")

// 图片查看器独立模块（正文页点图放大查看）：
// 只认「URL + 可选请求头 + 关闭回调」，不认识 GitHub / Token；
// 正文渲染器（ReadmeWebView）用它弹一个全屏可缩放查看器。
// 顶栏走全 App 统一的浮层小卡（ui-kit 的 PageHeaderCards），所以依赖 :ui-kit；
// 方向仍是单向：`:app → :imageviewer → :ui-kit → :theme-api`。
// 移除步骤：删本目录 + 本行 include + :app 的依赖 + ReadmeWebView 里那一处调用。
include(":imageviewer")

// 主题纯令牌独立模块（:feature-browse / :appLite 的最底座）：
// 只放「颜色角色 + 色板 + UI profile + 着色角色」五个文件（745 行），
// 只依赖 Compose 的 Color / CompositionLocal —— 不碰 R、不碰设置、不碰窗口、不碰头像。
// 依赖方向单向：`:app → :theme-api`（未来 `:ui-kit` / `:feature-browse` 也只依赖它）。
// 移除步骤：删本目录 + 本行 include + :app 的依赖，再把 5 个文件移回 app 的 theme/（com.branchbase.theme）。
include(":theme-api")

// 共享 UI 底座独立模块（:feature-browse / :appLite 与 :app 共用），本批 B2a：
// 图标清单 BranchbaseIcons（3,714 行）+ TintChip / TintTag / LoadState / LocalizedText(+Compose)（294 行）
// = 6 个文件 / 4,008 行，全部 public、无 internal、不碰 R、不读设置。
// 依赖方向单向：`:app → :ui-kit → :theme-api`。
// 移除步骤：删本目录 + 本行 include + :app 的依赖，再把 6 个文件移回 app 的 uikit/（含 icons/）。
// **481 起**本模块另含 `com.branchbase.uikit.rail`（三段式侧边工作栏的容器，6 个文件）：
// 状态机纯函数 + 注册表 + 容器 composable + 组件页 / 动效 / 语义入口，
// 两个宿主（翻译 / Git）共用同一容器；容器不 import 上层模块、不碰 R、不接返回键、不打日志。
// **659 起**本模块另含 `com.branchbase.uikit.adaptive`（自适应布局引擎，4 个文件 / 332 行）：
// 从 `:app` 的 `ui/adaptive/` 整搬（对 `:app` 零耦合，只 import Compose），包名按 B7c 的口径收敛。
include(":ui-kit")

// 只读浏览功能模块（:app 与未来的 :appLite 共用），本批 B3 的可落地子集：
// 外跳守卫 `UriSchemeGuard`（19 行）+ 路径条纯函数 `PathMatch`（原面包屑纯函数 `BreadcrumbPath`；
// 代码页路径条改成可编辑输入后那套没有调用方，已删除并由 `PathMatch.kt` 取代）
// + 规格 §4.1 的接口 `BrowseContracts`（**versionCode 466 已删**：零实现 / 零调用方，形状也不合插件化；
//   模块真正在用的注入契约是 448 起的 `BrowseServices` / `BrowseEnhancements` / `TranslateHost` / `ImageHost` / `BrowseFonts`）。
// 取数留在壳里、模块只渲染（规格 §4.2）；可选增强与字体经注入接口由壳装配。
// 模块不 import :app 任何类型、不碰壳的 R（自己的 R 只给独占键）、不读设置。
// 依赖方向单向：`:app / :appLite → :feature-browse → :ui-kit → :theme-api`（B4 起才会真依赖 :ui-kit）。
// **本批不搬** SearchQuery / SearchTarget / RepositoryModels 其余（分别被 R.string、
// `optNonNullString` / `engineErrorStatus` 单一真源、`RepoDeepLink` 的归属钉住 —— 待裁决，见规格 §5 / §8）。
// **662 起**搜索页空态的热门面板：保留状态 / 周期档位 / 失败行也搬进模块（`ui/search/TrendingState.kt`），
// 壳的 `TrendingPanel.kt` 只剩取数容器。
// 移除步骤：删本目录 + 本行 include + :app 的依赖，再把模块现有文件按包移回 app 的同名包
// （ui/repository、ui/search、ui/home、ui/theme、browse）。
include(":feature-browse")

// core 收口函数的共享位置（D6 裁决 ②，versionCode 445）：
// `optNonNullString`（JSON null 约定）与 `engineErrorStatus` / 认码（状态码只解析一处）——
// :app 与 :feature-browse 都依赖它，单一真源不变；Kotlin 包名仍是 com.branchbase.core。
// 660 起另有 `encodePath` / `encodeRef`（URL 编码，从 :feature-browse 挪来：缓存层与协作页也在用）。
// 移除步骤：删本目录 + 本行 include + 两个模块的依赖，再把三个文件移回 app 的 core/。
include(":core-json")

// 作业日志独立模块（GitHub Actions 的 job 日志：取数 / 单飞合并 / 分段 / 缓存）：
// 只认「jobId → 日志原文」这一个来源，不认识 GitHub / Token / RustBridge / Room / PageCache；
// 日志来源与缓存由 :app 注入（见 ui/repository/JobLogWiring.kt）。
// 移除步骤：删本目录 + 本行 include + :app 的依赖 + JobLogWiring.kt 与两处 store 调用。
include(":joblogs")

// 字体引擎独立模块（versionCode 658）：
// 「按需下载内置字体 / 用户导入字体的校验与两段式落盘 / `.zip` 分发包静态检查 / 索引」收进这一个模块，
// 5 个文件 1,798 行，对 :app 零 import。Kotlin 包名仍是 com.branchbase.core.fonts —— 整搬后这个包
// 只存在于本模块，:app 的 6 个调用文件 import 零改动。界面（语言页的字体卡 / 「档位 → 家族」的解析）留在 :app。
// 依赖方向单向：`:app → :fonts`。
// 移除步骤：删本目录 + 本行 include + :app 的依赖，再把 5 个文件移回
// `app/src/main/java/com/branchbase/core/fonts/`（`assets/fonts/OFL.txt` 留在 :app 不动）。
include(":fonts")

// 消息能力的常驻模块（规格 docs/specs/messages-module-design.md，M2 骨架 / M3 搬逻辑层 / M4 旁路与写操作收口 /
// M5 重试强化 / **M6 搬 UI**）：
// 模块持策略（开关 / 窗口 / 单飞 / 重试 / 兜底 / 每轮一行日志）、本地状态（已读 / 归档 / 丢弃 / 筛选任务 /
// 进程内快照 / 富化缓存）与**界面**（`ui/` 下的三件页面）；网络、缓存、凭据、偏好、时钟、日志、搜索取数、
// 共享字符串一律由 :app 经**端口**注入 —— 模块不持有凭据、不发 HTTP、不碰壳的 R、不读设置。
// 依赖方向单向：`:app → :messages → :core-json`（optNonNullString / engineErrorStatus / 信封解析的单一真源）；
// UI 那一层另依赖 `:theme-api` / `:ui-kit`（方向仍是 `:messages → :ui-kit → :theme-api`）。
// Android API / Compose 只许出现在 `ui/` 包里，逻辑层仍是纯 Kotlin（`MessageModuleBoundaryTest` 按目录钉住）。
// **M3 已搬**：守护（`source/MessageSources.kt`）/ 快照 / 本地状态 / 模型 / 富化 / 预览；壳留同名薄封装让首页零改动。
// **M4 已搬**：安全告警取数（`security/`）/ run 解析（`workflow/`）/ 四种写操作（`mutation/`）—— 六类数据源都走同一份 401 自愈与 `消息守护` 日志。
// **M5 已搬**：读策略（限流退避 / 有限重试 / 304 / 单飞 / 轮询间隔）与能力字段。
// **M6 已搬**：`NotificationScreen` / `Panel` / `Rail`、六个 UI 枚举、`NotifFilterStore`；壳留页面薄封装 `NotificationScreenShell.kt`、
// 共享键映射 `NotifTextShell.kt`、显示模式运行时与九个薄封装。
// 还没搬：插件面（M7，等宿主模型拍板）。
// 移除步骤：删本目录 + 本行 include + :app 的依赖 + 壳装配 `MessageShell.kt`、`ui/notification/NotificationScreenShell.kt`
// 与 `NotifTextShell.kt`（没有清单、权限、Room 迁移要清理 —— 缓存实现始终在壳）。
include(":messages")

// 终端命令行模拟独立模块（实验性，**只有 Beta 类通道的包带**）：
// 模拟器与视图用仓库内的 `:termlib` 模块（ConnectBot termlib 0.6.0 的 fork，源码进仓），伪终端与子进程在 Rust 内核的
// `core/src/pty/`（编进主应用已有的 `libbranchbase_core.so`，不新增第二个 .so）。
// 对外只有一个全屏页面 `com.branchbase.terminal.TerminalActivity`（`exported=false`），:app 按**类名**启动它
// （编译期不依赖本模块，所以正式版不带本模块时入口代码照样编得过）。
// 依赖方向单向：`:app → :terminal → :ui-kit → :theme-api`，另有 `:terminal → :termlib`。
// 移除步骤：删本目录 + 本行 include + :app 的依赖与 `TERMINAL_ENABLED` + 首页顶栏那一处入口
// + `core/src/pty/`（与 `core/src/lib.rs` 的 `pub mod pty;`）+ `:termlib` 模块。
include(":terminal")

// 终端模拟器与 Compose 视图（ConnectBot termlib 0.6.0 的 fork，**源码进仓**，2027-01-02 用户裁决）：
// 0.6.0 把画在网格外的手柄圆盘裁掉了（第 0 行起点手柄看不见、拖动仍有效），fork 校准后按「源码当模块」消费，
// 不走 JitPack / GitHub Packages。带原生代码（libvterm + JNI 封装，CMake），Gradle 配置阶段就要求 NDK。
// 依赖方向单向：`:app → :terminal → :termlib`；本模块不依赖任何其它模块。
// 移除步骤：删本目录 + 本行 include + `:terminal` 的依赖 + docs/specs/modules-design.md §0.3 那一行，
// 再把 `:terminal` 的依赖改回 Maven 上的 `org.connectbot:termlib`。
include(":termlib")
