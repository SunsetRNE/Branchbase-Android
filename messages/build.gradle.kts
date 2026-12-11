plugins {
    // 纯 Kotlin（无 Compose、无 Android API）：与 :core-json / :joblogs 同款组合，不挂 compose 编译器插件。
    alias(libs.plugins.android.library)
}

/**
 * `:messages` —— 消息能力的**逻辑层常驻模块**（规格 [`docs/specs/messages-module-design.md`](../docs/specs/messages-module-design.md)，M2 骨架）。
 *
 * ## 为什么单独一个模块
 *
 * 消息页上现在有六类数据源各自直连引擎（首屏 / 分页 / 我参与的、内容预览、评审富化、安全告警、工作流 run 解析、写操作），
 * 「401 自愈 / 过期兜底 / 统一日志」只在主列表那一路成立（规格 §0）。把**策略**（开关 / 窗口 / 单飞 / 重试 / 兜底 / 每轮一行日志）
 * 与**本地状态**（已读 / 归档 / 丢弃 / 筛选任务 / 进程内快照）收进这一个模块，取数实现（网络 / 缓存 / 凭据 / 偏好 / 时钟 / 日志）
 * 一律由壳经**端口**注入 —— `docs/specs/modules-design.md` §0 第 3 条不改。
 *
 * ## 本批（M2）放什么 / 不搬什么
 *
 * - 放：规格 §2 的**六个端口接口**（网络读 / 网络写 / 缓存 / 会话 / 本地偏好 / 环境）与它们的数据类，
 *   以及 `source/MessageSources.kt` 的**空实现**（只持有六个端口，没有任何业务方法）；
 * - 不搬：守护 / 快照 / 模型 / 本地状态 / 富化 / 预览 / 安全告警取数 / run 解析 / 写操作 / 页面 —— 一行都不搬，
 *   M3–M6 逐批搬；**不预先发明没有调用方的 API**（业务方法随 M3 搬代码时一起长出来）。
 *
 * ## 依赖方向与包名口径
 *
 * 单向 `:app → :messages → :core-json`（`optNonNullString` / `engineErrorStatus` / 信封解析的单一真源）。
 * 包名 `com.branchbase.messages`，与 `:app` 的 `com.branchbase.ui.notification` **不 split**（规格 §1）。
 * 端口里只有 `suspend`，M2 不引协程库；主源集的 `org.json` 由 android.jar 提供，JVM 单测补真实实现（同 `:core-json`）。
 *
 * ## ABI
 *
 * 本批是**新增模块**，不改变任何既有模块的 ABI。端口签名是规格 §2 的草案，M3 起按真实调用收敛
 * （跨模块读不到 `internal` → 测试随代码搬或转 public）。
 *
 * ## 移除步骤
 *
 * 删本目录 + `settings.gradle.kts` 的 include + `:app` 的依赖 + 壳装配 `app/src/main/java/com/branchbase/messages/MessageShell.kt`；
 * 没有清单、权限、资源、Room 迁移要清理（缓存实现始终在壳）。
 */
android {
    namespace = "com.branchbase.messages"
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
    // 解析单一真源（规格 §1）：M2 的端口还没有解析代码，M3 搬进来时即用。
    implementation(project(":core-json"))

    testImplementation(libs.junit)
    // JVM 单测里 android.jar 的 org.json 是空壳（方法抛 not mocked），补真实实现（与 :core-json 同款）。
    testImplementation(libs.org.json)
}
