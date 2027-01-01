plugins {
    // AGP 9 内置 Kotlin + Compose 编译器插件（与 `:ui-kit` / `:feature-browse` / `:imageviewer` 同款组合）。
    // M2–M5 是纯 Kotlin（不挂这个插件）；**M6 起搬 UI（`ui/` 下带 `@Composable`），必须挂上**。
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

/**
 * `:messages` —— 消息能力的常驻模块（规格 [`docs/specs/messages-module-design.md`](../docs/specs/messages-module-design.md)，
 * M3 搬逻辑层 / M4 旁路与写操作收口 / M5 重试强化 / **M6 搬 UI**）。
 *
 * ## 为什么单独一个模块
 *
 * 消息页上现在有六类数据源各自直连引擎（首屏 / 分页 / 我参与的、内容预览、评审富化、安全告警、工作流 run 解析、写操作），
 * 「401 自愈 / 过期兜底 / 统一日志」只在主列表那一路成立（规格 §0）。把**策略**（开关 / 窗口 / 单飞 / 重试 / 兜底 / 每轮一行日志）
 * 与**本地状态**（已读 / 归档 / 丢弃 / 筛选任务 / 进程内快照）收进这一个模块，取数实现（网络 / 缓存 / 凭据 / 偏好 / 时钟 / 日志）
 * 一律由壳经**端口**注入 —— `docs/specs/modules-design.md` §0 第 3 条不改。
 *
 * ## M6 起：逻辑 + UI 同属一个模块
 *
 * `modules-design.md` §0 第 1 条是「纵向切：同一能力的界面、状态、逻辑、数据在同一个模块；不为同一能力建『逻辑模块 + UI 模块』两层」。
 * M2–M5 期间本模块是纯 Kotlin（页面留在壳里），**M6 把三件页面搬进来**（用户 2026-12-12 裁决）：
 *
 * - `ui/NotificationScreen.kt` / `ui/NotificationPanel.kt` / `ui/NotifListRail.kt`：页面、页面上的乐观更新 / 回滚状态机、
 *   三个加载入口、多选态一起搬；三个加载入口的**调用路径**改指向模块的 L1（`MessageSources.fetch` + `MessageCache.stale`），
 *   **策略一个字没动**（原来走壳薄封装 `MessageGuardian.fetch`，它只是 `MessageSources.fetch` 的转手）。
 * - `ui/NotifPresentation.kt`：六个 UI 枚举的展示映射（图标 / 语义色 / 原因 / 类型短名 / 相对时间）。
 *   模型层仍然只出 key（`NotifIcon` / `NotifTint` / `NotifReason`），映射在 `ui/` 这一层 —— 模型层不依赖 `:ui-kit` / `:theme-api`（M3 裁决）。
 * - `model/NotifFilters.kt`：六个筛选 / 视图枚举（带文案 key）+ `matchesFocus` / `matchesAnyFocus` / `matchesList`。
 * - `state/NotifFilterStore.kt`：筛选与视图的持久化（收 `MessagePrefs` 端口；键名 `notif_filters:<账号>` / `notif_views:<账号>` 一个字没改）。
 * - 字符串分两族（与 `:feature-browse` 的 B5c 同一套）：**独占键**的字符串搬进本模块的 `res`、模块读自己的 `R`；
 *   **共享键**（`:app` 的其它页面还在用同一句）只出 key，由壳的 `ui/notification/NotifTextShell.kt` 一处穷尽映射。
 *
 * 仍留在壳里：`NotifPrefs`（`SharedPreferences` 是 Android API）、系统通知权限与它的横幅、`NotifLayoutRuntime`
 * （显示模式有两个入口、落盘是壳的偏好）、`MessageShell.kt`（端口实现）、`ui/notification/` 下仍在用的三个薄封装
 * （`MessageGuardianFacade` / `NotifSnapshotFacade` / `SecurityAlertFacade`：首页 / 底栏 / 安全告警页 / 网络跃迁）、
 * `ui/notification/NotificationScreenShell.kt` 这个页面薄封装与 `NotifTextShell.kt`（共享 key → 壳的 `R`）。
 * M6 页面搬走后零调用方的五个薄封装（`NotifStateFacade` / `NotifReviewFacade` / `NotifMutationFacade` /
 * `NotificationPreviewFacade` / `WorkflowRunFacade`）514 整组删掉。
 *
 * **不预先发明没有调用方的 API**（434 造了 5 个接口、466 整组删的教训）：页面要的壳能力（返回键链路、重新可见、
 * 系统通知横幅、两行日志）收成一个 `NotifPageHost`，每个方法都只有一个调用方。
 *
 * ## 依赖方向与包名口径
 *
 * 单向 `:app → :messages → :core-json`（`optNonNullString` / `engineErrorStatus` / 信封解析的单一真源）；
 * UI 这一层另依赖 `:theme-api`（纯令牌）与 `:ui-kit`（共享 UI 底座），方向仍是 `:messages → :ui-kit → :theme-api`。
 * 包名 `com.branchbase.messages`，与 `:app` 的 `com.branchbase.ui.notification` **不 split**（规格 §1）。
 * **Android API / Compose 只许出现在 `ui/` 包里** —— 逻辑层（`source/` / `state/` / `model/` / `review/` / `preview/` /
 * `security/` / `workflow/` / `mutation/` / `capability/`）仍是纯 Kotlin，由 `MessageModuleBoundaryTest` 按目录钉住。
 * 主源集的 `org.json` 由 android.jar 提供，JVM 单测补真实实现（同 `:core-json`）。
 *
 * ## ABI
 *
 * M2 是新增模块；M3 把壳里的 `object` 换成模块的 `class`（跨模块读不到 `internal` → 纯函数钉子随代码搬进模块），
 * 壳保留**同名薄封装**让调用点零改动（M6 起只剩 `MessageGuardianFacade` / `NotifSnapshotFacade` / `SecurityAlertFacade`）。
 * M4：`MessageRemoteWrites` 三个方法由 `List<String>` 收敛成单条 `String`；`MessageSources` 多 `security` / `workflow` / `mutations`
 * 三个实例字段；壳新增三个薄封装（`SecurityAlertFacade` / `WorkflowRunFacade` / `NotifMutationFacade`；后两个 M6 后零调用方，514 删）。
 * M5：`FetchSource` 多两个值、`Fetched` 多两个字段、`MessageSources` 多 `policy` 与 `capabilities()`、预览 / 富化改收 `ReadPolicy`。
 * M6：模块第一次带 Compose 与 `res`；新增 `NotifKey` / `NotifOwnedKey` / `NotifTextKey` / `NotifPluralKey` / `NotifStrings` /
 * `LocalNotifStrings` / `notifText` / `NotifPageHost` / 六个筛选枚举 / `NotifFilterStore` 与三件页面的全部符号；
 * 模块的 `BulkOp` 不再由壳的 `NotifWrites.bulk` 引用（那一项随页面搬走、零调用方，已删；`NotifWrites` 整个薄封装 514 删）。
 *
 * ## 移除步骤
 *
 * 删本目录 + `settings.gradle.kts` 的 include + `:app` 的依赖 + 壳装配 `app/src/main/java/com/branchbase/messages/MessageShell.kt`
 * 与 `ui/notification/NotificationScreenShell.kt` / `NotifTextShell.kt`；把 `notif_state` 与筛选任务的读写退回壳。
 * 没有清单、权限、Room 迁移要清理（缓存实现始终在壳）。
 */
android {
    namespace = "com.branchbase.messages"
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
    // 解析单一真源（规格 §1）：`optNonNullString` / `engineErrorStatus` / 信封解析。
    implementation(project(":core-json"))
    // 快照的 `StateFlow`、预览的 `Semaphore` / `Dispatchers`、富化批间的 `delay`（与 `:joblogs` 同款）。
    implementation(libs.kotlinx.coroutines.android)

    // ── M6：UI 这一层（版本由 Compose BOM 决定，与 `:theme-api` / `:ui-kit` 同一份，不单独写版本号）──
    implementation(platform(libs.androidx.compose.bom))
    // Modifier / Alignment / clip / Color / dp·sp / LazyColumn / BasicTextField（foundation 由 material3 传递）
    implementation(libs.androidx.ui)
    // Icon / Text / Surface / ModalBottomSheet / SwipeToDismissBox / PullToRefreshBox / AlertDialog
    implementation(libs.androidx.material3)
    // `Primer.*`（`:theme-api` 纯令牌）与 `BranchbaseIcons` / `cardSurface` / `HintTooltip` / `CardDrawer`（`:ui-kit` 共享底座）
    implementation(project(":theme-api"))
    implementation(project(":ui-kit"))
    // 预览行的作者头像（`AsyncImage`）。只用 Coil 的图片加载，不依赖 :imageviewer（与 `:feature-browse` 同款）。
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
    // JVM 单测里 android.jar 的 org.json 是空壳（方法抛 not mocked），补真实实现（与 :core-json 同款）。
    testImplementation(libs.org.json)
}
