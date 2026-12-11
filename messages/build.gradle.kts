plugins {
    // 纯 Kotlin（无 Compose、无 Android API）：与 :core-json / :joblogs 同款组合，不挂 compose 编译器插件。
    alias(libs.plugins.android.library)
}

/**
 * `:messages` —— 消息能力的**逻辑层常驻模块**（规格 [`docs/specs/messages-module-design.md`](../docs/specs/messages-module-design.md)，M3 搬逻辑层 / M4 旁路与写操作收口）。
 *
 * ## 为什么单独一个模块
 *
 * 消息页上现在有六类数据源各自直连引擎（首屏 / 分页 / 我参与的、内容预览、评审富化、安全告警、工作流 run 解析、写操作），
 * 「401 自愈 / 过期兜底 / 统一日志」只在主列表那一路成立（规格 §0）。把**策略**（开关 / 窗口 / 单飞 / 重试 / 兜底 / 每轮一行日志）
 * 与**本地状态**（已读 / 归档 / 丢弃 / 筛选任务 / 进程内快照）收进这一个模块，取数实现（网络 / 缓存 / 凭据 / 偏好 / 时钟 / 日志）
 * 一律由壳经**端口**注入 —— `docs/specs/modules-design.md` §0 第 3 条不改。
 *
 * ## 本批（M4）放什么 / 不搬什么
 *
 * - 放：规格 §1 表里的**三路旁路** —— 安全告警取数（`security/SecurityAlertSource.kt`：先直出缓存再回源，键由壳给）、
 *   工作流 run 解析（`workflow/WorkflowRunResolver.kt`：一次 `/actions/runs` + 配对，不进缓存）、
 *   远端写操作（`mutation/NotifMutations.kt`：串行 + 120ms 间隔、成功后失效缓存与快照、每轮一行日志）；
 *   401 自愈抽成 `source/RequestRenewal.kt` 的**一份**实现，六类数据源共用。
 *   M3 已放：守护（`source/MessageSources.kt`）、快照、本地状态、模型、评审富化、内容预览、`MessageKeys`、`MessageSearch`。
 * - 不搬：壳里的六个带 `@StringRes` 的 UI 枚举与 `matchesFocus` / `matchesList` / `relativeTimeOf` / `typeShortNameRes`
 *   （读壳的 `R`，M6 改 key 后再搬）、`NotifFilterStore`（依赖那六个枚举 + 落在 `branchbase` 偏好）、`NotifPrefs`（`SharedPreferences` 是 Android API）、
 *   系统通知权限、页面（`NotificationScreen` / `Panel` / `Rail`）与页面上的乐观更新 / 回滚状态机（M6）。
 *   **不预先发明没有调用方的 API**（434 造了 5 个接口、466 整组删的教训）。
 *
 * ## 依赖方向与包名口径
 *
 * 单向 `:app → :messages → :core-json`（`optNonNullString` / `engineErrorStatus` / 信封解析的单一真源）。
 * 包名 `com.branchbase.messages`，与 `:app` 的 `com.branchbase.ui.notification` **不 split**（规格 §1）。
 * **无 Android API、无 Compose**：展示类型（图标 / 语义色 / 原因文案）一律是模块内枚举 key，壳映射成 `ImageVector` / `TintRole` / `R.string`。
 * 主源集的 `org.json` 由 android.jar 提供，JVM 单测补真实实现（同 `:core-json`）。
 *
 * ## ABI
 *
 * M2 是新增模块；M3 把壳里的 `object` 换成模块的 `class`（跨模块读不到 `internal` → 纯函数钉子随代码搬进模块），
 * 壳保留**同名薄封装**（`MessageGuardian` / `NotifSnapshot` / 四个 store / `NotifPrMetaStore`）让调用点零改动。
 * M4：`MessageRemoteWrites` 三个方法由 `List<String>` 收敛成单条 `String`；`MessageSources` 多 `security` / `workflow` / `mutations`
 * 三个实例字段；壳新增三个薄封装（`SecurityAlerts` / `resolveWorkflowRunId` / `NotifWrites`）。
 *
 * ## 移除步骤
 *
 * 删本目录 + `settings.gradle.kts` 的 include + `:app` 的依赖 + 壳装配 `app/src/main/java/com/branchbase/messages/MessageShell.kt`；
 * 把 `notif_state` 的读写退回壳。没有清单、权限、资源、Room 迁移要清理（缓存实现始终在壳）。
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
    // 解析单一真源（规格 §1）：`optNonNullString` / `engineErrorStatus` / 信封解析。
    implementation(project(":core-json"))
    // 快照的 `StateFlow`、预览的 `Semaphore` / `Dispatchers`、富化批间的 `delay`（与 `:joblogs` 同款）。
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    // JVM 单测里 android.jar 的 org.json 是空壳（方法抛 not mocked），补真实实现（与 :core-json 同款）。
    testImplementation(libs.org.json)
}
