# 消息模块（`:messages`）设计 —— 权威源、端口与批次

> **状态：规格，M1–M6 已落地**（2026-12-11 起草；M1 = 508、M2 = 509、M3 = 510、M4 = 511、M5 = 512、M6 = 513）。落地进度回写在 §5 批次表；每批一个 versionCode。
> **取数路线不变**：模块只持**策略与状态**，取数实现（引擎 / 缓存 / 凭据 / 偏好）一律由壳经**端口**注入 ——
> `docs/specs/modules-design.md` §0 第 3 条不改；`:appLite` 的共享层裁决（`.local-plan/BACKLOG.md` C.2「抽 `:core-api`」）不受影响、不依赖它先落地。
> 引擎侧的字段与 API 暴露另见 [`github-api-ports.md`](github-api-ports.md)；本模块的 `MessageHttp` 按那份的字段表实现。
> 前置阅读：[`message-guardian-design.md`](message-guardian-design.md)（478 / 479 的口径，本文承接并扩展，不推翻）。

---

## 0. 它是什么、不是什么

**是什么**：消息能力的**逻辑层常驻模块**。把消息页上现在各自直连引擎的六类数据源收成一处 ——
列表（首屏 / 分页 / 我参与的）、内容预览、我的评审富化、安全告警、工作流 run 解析、写操作 ——
对外只给一组 **L1 内部 API**（§3）。策略（开关 / 窗口 / 单飞 / 重试 / 兜底 / 日志）与本地状态（已读 / 归档 / 丢弃 / 筛选任务）都在模块里。

**为什么**：2026-12-11 的代码走查结论是「主列表那一路已收口、其余四类仍分散」——
`MessageGuardian` 的「唯一入口」只对 `/notifications` 成立；预览（`NotificationPreviewLoader`）、评审富化（`NotifReviewFetcher`）、
安全告警（`SecurityAlertScreen`）、run 解析（`NotificationScreen.resolveWorkflowRunId`）各自直连 `RustBridge`，
**401 自愈 / 过期兜底 / 统一日志只在主列表那一路成立**。冷启动无条件续期撞 401 时，这些旁路会各自失败而 `消息守护` 日志里看不到。

| 做 | 不做 |
|---|---|
| 策略：开关 / 窗口 / 单飞 / 401 自愈 / 限流退避 / 有限重试 / 过期兜底 / 每轮一行日志 | **不持有凭据**：模块只见到「这一轮用的那枚令牌」，不读账号表、不落盘、不记日志 |
| 本地状态：已读 / 归档 / 丢弃 / 筛选任务 / 进程内快照 | **不持有缓存实现**：Room / `PageCache` 由壳注入；模块只算键（`notifListPath()` 仍是唯一真源） |
| L1 内部 API（纯数据返回，供 `:app` 页面与未来 `:appLite` 用） | **不发 HTTP**：网络由壳注入的 `MessageHttp` 完成 |
| 能力字段 `MessageCapabilities`（§6，按账号降级） | **不做插件面**：L2 等宿主模型拍板（§7、`.local-plan/BACKLOG.md` task-8） |
| 统一日志锚点 `消息守护`（登记在 `LOG_ANCHORS`） | **不改 UI 版式**：M6 只搬代码，不改版式、不加辅助标签与说明文字（`ui-design.md` §0） |

---

## 1. 模块清单与依赖方向

```
:app ──▶ :messages ──▶ :core-json            （optNonNullString / engineErrorStatus）
```

- 包名 `com.branchbase.messages`（与 `:app` 的 `com.branchbase.ui.notification` **不 split**）。
  **M2–M5 是纯 Kotlin + coroutines、无 Android API、无 Compose**（与 `:joblogs` 同口径）；
  **M6 起是「逻辑 + UI」**（用户 2026-12-12 裁决：加 Compose 依赖搬三件页面，依据 `modules-design.md` §0 第 1 条
  「同一能力的界面、状态、逻辑、数据在同一个模块；不为同一能力建『逻辑模块 + UI 模块』两层」）——
  **Android API / Compose 只许出现在 `ui/` 包里**，逻辑层仍是纯 Kotlin，由 `MessageModuleBoundaryTest` 按目录钉住。
  依赖方向：`:app → :messages → :core-json`，UI 层另加 `:messages → :ui-kit → :theme-api` 与 coil-compose。
  **M3 裁决（2026-12-12，用户）**：§8 风险 1 的两处口径统一到这一条 —— 模型层**不依赖** `:ui-kit` / `:theme-api`，
  `icon` / `tint` / `reasonColor` / `reasonLabelRes` 换成模块内枚举 key（`NotifIcon` / `NotifTint` / `NotifReason`），
  壳在 `NotificationPresentation.kt` 一处映射成 `ImageVector` / `TintRole` / `R.string`；`MessageModuleBoundaryTest` 不动。
  **M6 裁决（同日，用户）**：① 加 Compose 依赖整单搬完；② 字符串按 B5c 口径分「独占 / 共享」；③ `NotifFilterStore` 随枚举搬，
  落在壳新增的第二个 `MessagePrefs` 实例（设置偏好）。
- `org.json` 主源集由 `android.jar` 提供（解析代码大量用 `JSONObject` / `optNonNullString`），
  JVM 单测补 `testImplementation(libs.org.json)` —— 与 `:core-json` 同款（它的文件头写明了原因）。
- 移除步骤、职责、依赖方向写进 `settings.gradle.kts` 的 `include(":messages")` 注释（与既有九个模块一致）。

### 搬什么 / 不搬什么

| 现在（`:app` 的 `ui/notification/`） | 去向 | 备注 |
|---|---|---|
| `MessageGuardian.kt`（529 行） | `messages/source/MessageSources.kt` ✅ M3 | `object` → **class**，进程级状态（`inFlight` / `lastAtMs` / `lastOk`）变实例字段；壳只建一个实例。首页两路搜索的**策略**同搬，取数经 `MessageSearch` 端口注入（用户 2026-12-12 裁决） |
| `NotifSnapshot.kt` | `messages/state/MessageSnapshot.kt` ✅ M3 | 语义不变（只做加速、不做事实来源；版本号防旧结果覆盖） |
| `NotifLocalState.kt`（`NotifReadStore` / `NotifDiscard` / `NotifArchive` / `NotifFilterStore`） | `messages/state/NotifLocalState.kt`（前三个）✅ M3；`messages/state/NotifFilterStore.kt` ✅ M6 | `Context` → `MessagePrefs` 端口；**键名一律不改**（`notif_read_order` / `notif_read_ids` / `notif_archive` / `notif_discarded` 的字面量），否则丢用户数据。`NotifFilterStore` M6 随六个枚举搬进模块：落在**壳的第二个 `MessagePrefs` 实例**（`SettingsKeys.prefs`，不是 `notif_state`），键 `notif_filters:<账号>` / `notif_views:<账号>` 一个字没改（模块 `NotifFilterStoreTest` 钉键名与按账号分桶） |
| `NotificationModels.kt`（849 行） | `messages/model/*` ✅ M3（原始字段 + 解析 + `notifListPath` + 折叠 + 跳转目标 + 安全详情解析）；六个 UI 枚举 ✅ M6 `messages/model/NotifFilters.kt`；展示映射 ✅ M6 `messages/ui/NotifPresentation.kt`；壳 `ui/notification/NotifTextShell.kt` | M6：六个带 `@StringRes` 的枚举改成带**文案 key**（`matchesFocus` / `matchesAnyFocus` / `matchesList` 同搬）；`relativeTimeOf` / `typeShortName` 改成 key（`NotifRelativeTime`），图标 / 语义色 / 原因标签的映射随页面搬进 `ui/`；显示模式**运行时**（`NotifLayoutRuntime`）留壳，页面经 `layout` / `onLayout` 参数收；壳只剩「共享 key → 壳的 `R`」一处穷尽映射。`Notification` 的展示字段仍是 key，见 §8 风险 1 |
| `NotifReviewState.kt` / `NotifReviewFetcher.kt` | `messages/review/*` ✅ M3 | `NotifPrMetaStore` 的内存缓存**按 `accountKey` 隔离**（原实现不带账号维度，靠调用方 `clear()`）；M6 起页面直接调 `MessageSources`，当前账号由它补（壳薄封装 514 删） |
| `NotificationPreviewLoader.kt` | `messages/preview/*` ✅ M3 | 并发 2、缓存键 `notifications:preview:<url>`（`MessageKeys.previewKey`）、失败静默 —— 全部保留；日志从 `GitHubAPI` 并到 `消息守护` |
| `SecurityAlertScreen.kt` 的取数段（`extractPathFromUrl` / `parseSecurityDetail` 所在那半） | `messages/security/SecurityAlertSource.kt` ✅ M4 | Composable 与 `detail` / `loading` 状态留壳；缓存键仍由页面给 `profileKey(login, "security:<path>")`，落库类型仍是通知那一档（2 分钟）。解析函数 M3 已在 `model/SecurityDetail.kt`，不重复搬 |
| `NotificationScreen.kt` 的 `resolveWorkflowRunId` / `pickRunId` / `parseRunCandidates` / `parseCheckSuiteTitle` | `messages/workflow/WorkflowRunResolver.kt` ✅ M4（配对判据 M3 已在 `model/NotificationTarget.kt`） | 页面状态机留壳；请求一字未改（`/repos/{o}/{r}/actions/runs?branch=…&per_page=50`），**不进缓存**（原先没有键，不新造） |
| 写操作（`markNotificationRead` / `markNotificationDone` / `unsubscribeThread` / `markAllNotificationsRead` + 批量间隔 `NOTIF_BULK_GAP_MS`） | `messages/mutation/NotifMutations.kt` ✅ M4 | 串行 + 120ms 间隔的限流保护、写成功后「删列表缓存键 + 让快照失效」、每轮一行日志进模块；乐观更新与回滚的**界面状态机** M6 起随页面在模块里（`bulkRollbackTargets` / `rollingBackRows` / `BulkOp` / `bulkSeq` / `exitSelection`） |
| `NotifPrefs.kt`（`notif_state` 文件 + 迁移） | **留壳** | `SharedPreferences` 是 Android API；模块只认 `MessagePrefs` 端口 |
| `SystemNotificationPermission.kt` | **留壳** | 系统权限 + 壳 UI |
| `NotificationScreen.kt` / `NotificationPanel.kt` / `NotifListRail.kt` | `messages/ui/*` ✅ M6（壳留 `NotificationScreenShell.kt` 薄封装） | 页面、乐观更新 / 回滚状态机、三个加载入口、多选态一起搬；三个加载入口的**调用路径**改指向模块 L1（`sources.fetch` / `sources.cache.stale`），策略未动。壳只提供：`MessageSources`、筛选任务的 `MessagePrefs`、`layout` / `onLayout`、`barReserved`、`NotifPageHost`（返回键链路 / 重新可见 / 系统通知横幅 / 两行日志） |

---

## 2. 端口（注入接口）

模块只认下面五个端口。签名是**草案**，落地时按真实调用收敛（§8 ABI 口径）。

```kotlin
package com.branchbase.messages

// ── 网络（读）──────────────────────────────────────────────────────────────
/** 一次 GET / GraphQL 的结果。模块只看 status / body / headers，不认凭据语义。 */
data class HttpResult(
    val status: Int?,                       // null = 没发出去 / 没回来（NETWORK）
    val body: String?,                      // 2xx 的原文；304 与失败时为 null
    val headers: HttpHeaders = HttpHeaders.EMPTY,
) {
    val notModified: Boolean get() = status == 304
}

/** 响应头白名单（字段语义与缺失时的处理见 `github-api-ports.md` §3）。 */
data class HttpHeaders(
    val etag: String? = null,
    val lastModified: String? = null,
    val retryAfterSec: Int? = null,
    val rateLimit: Int? = null,
    val rateRemaining: Int? = null,
    val rateResetEpochSec: Long? = null,
    val rateResource: String? = null,       // core / search / graphql
    val pollIntervalSec: Int? = null,
    val scopes: String? = null,             // x-oauth-scopes 原文；null = 头缺失（细粒度 PAT）
    val requestId: String? = null,
) {
    companion object { val EMPTY = HttpHeaders() }
}

/** 条件请求头（304 语义见 `github-api-ports.md` §4）。 */
data class Conditional(val ifNoneMatch: String? = null, val ifModifiedSince: String? = null) {
    companion object { val NONE = Conditional() }
}

interface MessageHttp {
    suspend fun get(path: String, conditional: Conditional = Conditional.NONE): HttpResult
    suspend fun graphQl(query: String): HttpResult
}

// ── 网络（写）──────────────────────────────────────────────────────────────
// 与读端口分开：将来 L2 的权限模型按「读 / 写」授权（§7）。
// M4 按真实调用收敛成「一次一条」：串行与 120ms 间隔是模块的限流保护，批量路径还要逐条知道谁失败了。
interface MessageRemoteWrites {
    suspend fun markRead(threadId: String): Boolean
    suspend fun markDone(threadId: String): Boolean
    suspend fun mute(threadId: String): Boolean
    suspend fun markAllRead(): Boolean
}

// ── 缓存 ───────────────────────────────────────────────────────────────────
data class CacheEntry(
    val body: String,
    val etag: String? = null,
    val lastModified: String? = null,
    val storedAtMs: Long,
)

interface MessageCache {
    suspend fun fresh(key: String): CacheEntry?      // 未过期
    suspend fun stale(key: String): CacheEntry?      // 忽略 TTL
    suspend fun put(key: String, entry: CacheEntry)
    suspend fun touch(key: String, nowMs: Long)      // 304：只续期，不改 body
    suspend fun delete(key: String)
}

// ── 会话 / 凭据 ────────────────────────────────────────────────────────────
interface MessageSession {
    val accountKey: String                           // 缓存命名空间 / 单飞锁键（= accountId）
    val host: String
    val token: String                                // 这一轮用的那枚；模块不持久化、不记日志
    suspend fun renew(seenToken: String): String?    // 按账号单飞；续不了返回 null（PAT / 失败）
    suspend fun scopes(): String?                    // x-oauth-scopes 原文；null = 拿不到
}

// ── 本地偏好 ───────────────────────────────────────────────────────────────
interface MessagePrefs {
    fun getString(key: String): String?
    fun getStringSet(key: String): Set<String>?      // 只给旧键 `notif_read_ids` 的兼容读
    fun putString(key: String, value: String?)
}

// ── 环境 ───────────────────────────────────────────────────────────────────
interface MessageEnv {
    fun nowMs(): Long
    fun prefetchEnabled(): Boolean                   // 「预加载」开关（478 口径：只看开关）
    fun log(line: String)                            // tag 固定 `消息守护`
}
```

**M3 收敛出的第七个端口**（首页两路搜索的取数注入；策略与消息同一份实现，不构成 L1 能力）：

```kotlin
interface MessageSearch {
    suspend fun search(query: String): HttpResult      // 只有 2xx 才带 body
}
```

**装配**（M3 已落地）：壳在 `Application` 建**一个** `MessageSources(http, writes, cache, session, prefs, env, search)`
（`MessageShell.sources`，缓存类型 `PageCache.TYPE_NOTIFICATION`），首页两路搜索另建一份只换缓存类型的实例
（`MessageShell.homeSearch`，`PageCache.TYPE_HOME` —— 5 分钟 TTL，与通知的 2 分钟不同）;
换账号时壳调 `NotifSnapshot.clear()`（快照）+ `NotifPrMetaStore.clear()`（按账号桶）+ 清窗口。
`MessageHttp` / `MessageRemoteWrites` 的实现是 `RustBridge` 的薄封装（壳文件，**换文件名**避免同包同名 facade ——
`branchbase-modules` skill 里 B2b / 445 踩过）。

---

## 3. L1 内部 API（模块对外暴露面）

返回类型统一 `Fetched<T>(value: T?, source: Source, status: Int?)`：
`Source` 沿用 478 的九种，新增两种 —— `NOT_MODIFIED`（304，**算 authoritative**）与 `SKIPPED_BACKOFF`（限流退避窗口内，只读缓存）。

| 能力 id | 签名（草案） | 语义 | 现状对应 |
|---|---|---|---|
| `messages.list.first` | `suspend fun firstScreen(force: Boolean = false): Fetched<List<Notification>>` | 首页那一路 + 消息页首屏：开关 → 窗口 / 单飞 → 取数 → 写快照 → 网络成功时预取预览 → 一行日志 | `MessageGuardian.refreshFirstScreen` |
| `messages.list.page` | `suspend fun page(before: String): Fetched<List<Notification>>` | 游标分页；**不兜底**（给旧的一页只会重复条目） | `NotificationScreen.loadMore` |
| `messages.list.participating` | `suspend fun participating(): Fetched<List<Notification>>` | 服务端口径「我参与的」 | `NotificationScreen.loadParticipating` |
| `messages.preview` | `suspend fun previews(ids: List<String>, urlOf: (String) -> String?, onEach: (NotificationPreview) -> Unit)` | 并发 2、缓存命中零请求、单条失败静默 | `prefetchPreviews` |
| `messages.review` | `suspend fun reviewMeta(refs: List<PrRef>): Map<String, PrMeta>`；`suspend fun threadScans(refs): Map<String, ThreadScan>` | GraphQL 批 20 / 10；TTL 90s / 5min，失败退避 5min / 10min；**失败不编造**（拿不到的不出现在结果里） | `fetchPrMeta` / `fetchThreadScans` |
| `messages.security` | `suspend fun cached(key): SecurityDetail?` + `suspend fun refresh(path, key): SecurityDetail?` | 键带账号（`profileKey`），无权限回退骨架。**两步**而不是一步：页面要「先直出缓存（含过期）再后台回源」，从通知列表点同一条告警不该空转一帧（草案里的单个 `securityAlert` 落地时按真实调用拆开） | `SecurityAlertScreen` 取数段 |
| `messages.workflow` | `suspend fun resolveWorkflowRun(owner, repo, hint, updatedAtMs): Long?` | 一次 `/actions/runs`；配对不上返回 null，**绝不猜编号** | `resolveWorkflowRunId` |
| `messages.mutate.read` / `.done` / `.mute` / `.all` | `suspend fun markRead(ids) / markDone(ids) / mute(ids) / markAllRead(): Boolean`；`suspend fun bulk(op, ids): Set<String>`（失败的 id） | 串行 + 120ms 间隔；成功后失效缓存与快照。单条路径第一个失败即停；批量路径单条失败不影响后续并回报失败的 id | `runBulk` / `markReadRemote` / `markAllRead` |
| `messages.state` | `val snapshot: StateFlow<List<Notification>>`；`val unread: StateFlow<Int>`；已读 / 归档 / 丢弃 / 筛选任务的读写 | 底栏角标与首页「待处理」同源 | `NotifSnapshot` / `NotifLocalState` |
| `messages.capabilities` | `suspend fun capabilities(): MessageCapabilities` | 按账号的能力降级（§6） | 新增 |
| `messages.window` | `fun forgetDedupe()` | 网络跃迁时清窗口 | `MessageGuardian.forgetDedupe`（`NetworkWatch` 调） |

**首页另两路**（待我审查 / 分配给我）不在本模块：它们是 `GET /search/issues`，479 起走 `MessageGuardian.fetchSearch`，
与消息同口径但缓存键 / 类型不同（`PageCache.homeKey` + `TYPE_HOME`）。是否并入 `:messages` 留给 `:core-api` 那一单决定 —— 本规格不扩范围。

---

## 4. 策略口径（重试强化）

| 场景 | 现在 | 目标 | 依据 |
|---|---|---|---|
| 401 | 按账号单飞续期 → **重试一次**（[message-guardian-design.md](message-guardian-design.md) §4） | 不变；**M4 起六类数据源共用同一份实现**（`source/RequestRenewal.kt` 的 `requestWithRenew`），不再只对 `/notifications` 成立 | 冷启动无条件续期，旧令牌立刻作废，撞 401 是常态 |
| 403 / 429（限流） | **没有**：落到 `FAILED` | ✅ **M5 已落地（用户 2026-12-12 裁决：全读路退避）**：`Retry-After` 优先，否则 `x-ratelimit-reset − now`，钳在 `[5s, 15min]`，两个头都没有时默认 60s；退避窗口**按账号全局一个**，列表 / 首页两路搜索 / 预览 / 富化 / 安全告警 / run 解析都不发请求（首页一路只读缓存，结局 `SKIPPED_BACKOFF`；写操作不受它挡）；每轮日志带上 `限流 <remaining>/<reset>` 与 `request-id`。**403 要有证据才当限流**（带 `Retry-After` 或剩余配额为 0），否则它只是「没权限」，不能把整个账号退避 15 分钟 | 代码里反复提到 GitHub 二级限流（预览并发 2、富化批间 `delay(150/200)`、批量写间隔 120ms） |
| 5xx / 传输层 | 没有重试 | ✅ **M5 已落地**：**仅幂等 GET** 最多再试 2 次（1s、3s + 抖动）；写操作不重试（`NotifMutations` 连读策略的符号都不引用，钉子扫源码）；401 不走这条；GraphQL 是 POST，也不重试 | 避免 hammering；写操作重放有副作用 |
| 304 | 现在会被引擎折成 `HTTP_304` 错误（`!status.is_success()`） | ✅ **M5 已落地**：正常结局 —— 零 body、`touch` 续期缓存、结局 `NOT_MODIFIED`（authoritative）；条件头取缓存条目的 `etag` / `lastModified`；304 但缓存行已被淘汰时当 miss 无条件重取一次；壳的 `SearchCacheManager` 读写这两列的口径一并接上 | 条件请求命中 304 **不计入 primary rate limit**（见 [`github-api-ports.md`](github-api-ports.md) §4） |
| 轮询间隔 | 成功窗口写死 45s | ✅ **M5 已落地**：成功窗口 = `max(45s, pollIntervalSec)`，上限 5 分钟；**手动刷新（force）不受窗口约束** | GitHub 用 `X-Poll-Interval` 指示允许的轮询间隔，并要求遵守 |
| 手动刷新撞限流 | 无 | ✅ **M5 已落地（已裁决 2026-12-12，用户：尊重 `Retry-After`）** —— 不发请求、不静默给旧数据，结局 `SKIPPED_BACKOFF` 带 `retryAfterSec`，页面与首页「重试」告知「被限流，约 N 秒后再试」；持续硬打可能被封集成 | 479 的口径是「手动刷新真的回源」，但限流不是「回源失败」，是「不该发」 |
| 单飞 | 只有首页一路有 `inFlight` 布尔 | ✅ **M5 已落地**：**按 key 单飞**（路径 / 查询串 / 线程 id），列表 / 预览 / 富化各自合并在飞的同一请求；页面级的 `previewRequested` 集合搬进模块（按账号），首页预取与页面预取共用一份 | 现有 `previewRequested` 集合是页面级去重，进模块后统一 |
| 兜底 | 首页三路 `staleOnFailure = true`；消息页手动刷新不兜底；分页不兜底 | 不变 | 静默给旧数据等于骗人 |
| 日志 | 每轮一行，tag `消息守护` | 全部六类数据源都记一行：`<能力> ▸ <结局>｜<条数 / 未读>｜HTTP <status>｜限流 <remaining>/<reset>｜request-id`。**M4 已落地**：安全告警 / run 解析 / 写操作各记一行（限流与 request-id 两段随 M5 的响应头策略接上） | 收到日志的人 grep 一个词就能看到全部结局 |

**保留的硬参数**（搬进模块时原样带走，别当成可删的魔法数）：`DEDUPE_WINDOW_MS = 45s`、`FAIL_BACKOFF_MS = 5s`、
`PREVIEW_LIMIT = 8`（首页预取）/ `NOTIF_PREVIEW_MAX = 12`（页面）、预览并发 2、富化批间 150ms / 200ms、
批量写间隔 120ms、`NotifPrMetaStore` 的 90s / 5min / 5min / 10min 与 200 条上限、`NotifSnapshot` 2 分钟 TTL 与 200 条预览上限。

---

## 5. 批次表（推进）

> versionCode 只是**建议起点**（当前 507）。实际按 `docs/specs/VERSION-NOTES.md` §一：撞号取更大的、一次提交 +1。
> 每批都要记**是否改变了模块 ABI**（§8）。CI 的 android job 只跑 `:app` 与 `:translate` —— **新模块单测不进 CI**，
> 本地必须 `tools/build/fast-check.sh --tests` 或 `android-test` 显式跑（`branchbase-modules` skill 的已知缺口）。

| 批 | VC | 内容 | 依赖 | 验收钉子 | 回滚 |
|---|---|---|---|---|---|
| **M1** 引擎侧响应头与条件请求 | 508 | ✅ **已落地（2026-12-11，本机验证；未提交、未真机验）**：`nativeGetJsonWithMeta`（新导出，老导出一个不动）+ 条件请求 + 304 + Kotlin `RustBridge.getJsonWithMeta` + `:core-json` 信封解析 + Room `search_cache` 3→4 加 `etag` / `lastModified` 两列（可空）。**不改任何调用点**。实况与偏差见 [`github-api-ports.md`](github-api-ports.md) §9 | — | `cargo test`（信封 / 304 / 头小写 / 缺头不出现 / 旧 `.so` 缺符号）；`core/tests/jni_panic_boundary.rs`（新导出必须套 `jni_guard_string!`）；`JniSignatureTest`；Room 迁移测试（索引名口径同 419） | 删新导出与新 Kotlin 函数；Room 列留着无害（不降级） |
| **M2** `:messages` 骨架 | 509 | ✅ **已落地（2026-12-11，本机验证；无行为变化）**：`include(":messages")` + `build.gradle.kts`（文件头写「为什么 / 不搬什么 / 移除步骤 / ABI / 包名」）+ §2 六个端口接口与数据类 + `source/MessageSources.kt` 空实现（**零业务方法**）+ 壳装配 `app/src/main/java/com/branchbase/messages/MessageShell.kt`（引擎 / Room + L1 / 账号表 + 单飞续期 / `notif_state` / `消息守护`）；`:app` 行为零变化、不接任何页面。端口签名仍是 §2 草案，M3 / M4 按真实调用收敛。**是否改变模块 ABI：新增模块，无既有 ABI 变化** | — | `:messages:testDebugUnitTest`（`MessagePortsTest` 4 + `MessageModuleBoundaryTest` 3）绿；`:app` 全量单测数不变；`assembleDebug` 通过 | 删 `include` + 目录 + 壳装配 |
| **M3** 搬逻辑层 | 510 | ✅ **已落地（2026-12-12，本机验证；未真机验）**：守护 / 快照 / 模型 / 本地状态（已读·丢弃·归档）/ 富化 / 预览搬进模块，IO 改端口注入；壳薄封装换文件名（`MessageGuardianFacade` / `NotifSnapshotFacade` / `NotifStateFacade` / `NotifReviewFacade` / `NotificationPreviewFacade`）；页面调用点零改动（只改 import 与 `MessageGuardian.Source` → `FetchSource` 两处限定名）。用户裁决三条：展示类型用枚举 key 不进模块、`NotifReason` + 壳穷尽 `when`、首页两路搜索的取数由壳注入。**是否改变模块 ABI：是** —— 壳里的 `object` 换成模块的 `class`（跨模块读不到 `internal` → 纯函数钉子随代码搬）；嵌套类型 `Source` / `Fetched` / `Gate` 成模块顶层声明 | M2 | 随搬：`:messages` 的 `MessageGuardianTest` 31 / `NotificationModelsTest` 7 / `NotificationCiFoldTest` 17 / `NotificationReviewStateTest` 24 / `NotificationPreviewLoaderTest` 23 / `NotificationWorkflowDeepLinkTest` 18；新增 `NotifLocalStateTest` 7 / `MessageSnapshotTest` 4 / `NotifPrMetaStoreTest` 5 / `MessageKeysTest` 2。壳留：`NotificationFailureStateTest` / `HomeTodoGuardianWiringTest` / `NotifSnapshotCapTest` / `NotificationUnreadRowCountTest` 5 + 新增 `NotificationPresentationTest` 5 / `MessageShellWiringTest` 6；`JsonNullConventionTest` / `RegexHoistTest` / `LogAnchorsTest` / `ThemeContrastTest` / `CacheIoSourceTest` / `PrefsSplitTest` 的扫描根加 `../messages` | 文件移回 `:app` |
| **M4** 旁路与写操作收口 | 511 | ✅ **已落地（2026-12-12，本机验证；未真机验）**：安全告警取数（`security/`）/ run 解析（`workflow/`）/ 四种写操作（`mutation/`）进模块；401 自愈抽成 `source/RequestRenewal.kt` 的**一份**实现，六类数据源都经它；写端口收敛成「一次一条」（串行 + 120ms 间隔在模块）；三个壳薄封装 `SecurityAlertFacade` / `WorkflowRunFacade` / `NotifMutationFacade`；页面的乐观更新与回滚状态机留页面。**是否改变模块 ABI：是** —— `MessageRemoteWrites` 的三个方法由 `List<String>` 收敛成单条 `String`；`MessageSources` 多三个实例字段 `security` / `workflow` / `mutations` | M3 | 新增 `:app` 的 `MessageEngineBoundaryTest` 3 条（「消息模块与 `ui/notification/` 里不许出现 `RustBridge.`，壳桥接文件 `MessageShell.kt` 除外」—— 按字面量命中、注释也算）；`:messages` 新增 `SecurityAlertSourceTest` 7 / `WorkflowRunResolverTest` 6 / `NotifMutationsTest` 11；改 3 条旧钉子（`NotificationFailureStateTest` 的「已读失效」改成扫模块、`NotificationUndoAndMarkAllTest` 的 mark-all-read 改成钉薄封装、`MessageShellWiringTest` 补三个薄封装） | 逐条回退接线 |
| **M5** 重试强化 + 能力字段 | 512 | ✅ **已落地（2026-12-12，本机验证；未真机验）**：读策略层 `source/ReadPolicy.kt`（403/429 退避 —— 用户裁决「全读路退避」；5xx / 传输层有限重试仅幂等 GET；按 key 单飞 `source/SingleFlight.kt`；轮询间隔；条件请求）+ 能力层 `capability/`（`MessageCapabilities` / `CapabilityTracker`）+ `FetchSource` 多 `NOT_MODIFIED` / `SKIPPED_BACKOFF`；壳侧接上缓存校验值读写与真正的 `touch`、304 单记一行日志、限流提示（页面下拉 + 首页「重试」）。**是否改变模块 ABI：是** —— `FetchSource` 多两个枚举值、`Fetched` 多 `retryAfterSec` / `headers`、`MessageSources` 多 `policy` 构造参数与 `capabilities()`、`gateOf` 多一个带默认值的窗口参数、预览 / 富化的顶层函数改收 `ReadPolicy` | M1 + M4 | 规格里叫 `MessageSourcesTest`，仓库里实际是 `:messages` 的 `source/MessageGuardianTest.kt`：31 → **43**（限流退避 / 钳制 / 手动刷新撞限流 / 退避期只读缓存 / 304 续期 / 304 无缓存行重取 / 校验值写回 / 只重试两次 / 轮询间隔与上限 / 同路径单飞 / 能力降级与恢复 / scope 表）；「写不重试」钉在 `mutation/NotifMutationsTest.kt`：11 → **13**（含一条扫源码：写操作层不许出现 `ReadPolicy` / `requestWithRenew` / `SingleFlight`）；`:app` 改 2 条（`NotificationFailureStateTest` 的结局判定与限流提示）+ 新增 4 条（`MessageShellWiringTest` 共用策略 / 缓存端口三件套、`SearchCacheManagerTest` 校验值往返 / `touch` 只推窗口） | 策略常量回退到 M4 口径 |
| **M6** UI 搬入 | 513 | ✅ **已落地（2026-12-12，本机验证；未真机验）**：`NotificationScreen` / `Panel` / `Rail` 搬入 `ui/`；161 个键按 B5c 口径分「114 独占（成对搬进模块 `res`，模块读自己的 `R`）/ 47 共享（key + 壳 `NotifTextShell.kt` 一处穷尽映射）」；六个 UI 枚举与 `NotifFilterStore` 搬入；壳留页面薄封装 `NotificationScreenShell.kt`。开工前问过用户三条待裁决（§1 的 M6 裁决）。**是否改变模块 ABI：是** —— 模块第一次带 Compose 与 `res`；新增 `NotifKey` / `NotifOwnedKey` / `NotifTextKey` / `NotifPluralKey` / `NotifStrings` / `LocalNotifStrings` / `notifText` / `NotifPageHost` / 六个筛选枚举 / `NotifFilterStore` 与三件页面的全部符号 | M5 | `:app` 新增 `NotifTextShellTest` 6 条（key → 非 0 且互不重复资源、中英值不同、复数键、独占键不归壳、原因标签）；`NotifStringsWiringTest` 4 条（根组合 provide / 薄封装接线 / 模块不碰壳的 `R` / 筛选任务端口）；`:messages` 新增 `NotifOwnedTextTest` 3 / `NotifPresentationTest` 11 / `NotifFilterStoreTest` 6、边界钉子按目录分层 3 → 4；随代码搬 65 条纯函数断言（多选 13 / 分类 6 / 渲染序 6 / 批量回滚 10 / 未读行数 5 / 关注点 13 / 功能列表 6 / 撤销与全部已读 6）；`:app` 侧 11 个源码扫描钉子改路径或字面量、`ThemeConvergenceTest` / `BranchbaseIconsInventoryTest` 扫描根加 `../messages`、`baseline-prof.txt` 两条规则改类名；`check-i18n --min-coverage 100` 通过；EN 门禁 | 逐文件移回 |
| **M7** 插件面（L2） | — | 序列化 / IPC / 权限 / 版本化 | task-8 宿主模型拍板 | — | — |

**每批的收尾**（同 `branchbase-modules` skill 的标准步骤）：`cargo test` 基线 → `:app` 与 `:messages` 单测 →
`assembleDebug` / `assemblePerfBeta`（分开跑）→ `apk-stats.py` → i18n / EN 门禁 → 真机冒烟 → CI / Beta 绿。

---

## 6. 能力字段（`MessageCapabilities`）

纯数据、可序列化 —— 将来 L2 直接复用（§7）。

```kotlin
data class MessageCapabilities(
    val list: Boolean,            // notifications 或 repo
    val previews: Boolean,        // 同上 + 仓库可读
    val review: Boolean,          // repo（GraphQL PR 元数据）
    val securityAlerts: Boolean,  // 仓库安全权限（无统一 scope → 探测）
    val scopesKnown: Boolean,     // false = 细粒度 PAT / GHE 网关滤掉了 x-oauth-scopes
    val source: CapabilitySource, // SCOPES_HEADER / PROBED / UNKNOWN
)
enum class CapabilitySource { SCOPES_HEADER, PROBED, UNKNOWN }
```

| 能力 | 需要的 scope | 拿不到 scope 时 | 拿不到数据时 |
|---|---|---|---|
| `list` | `notifications` 或 `repo`（`repo` 覆盖 `notifications`，见 `ScopeCheck`） | `scopesKnown = false` → 按 `true` 试探 | 401 → 续期重试；403/404 → 标 `PROBED=false` 并退避 |
| `previews` | 同 `list` + 仓库可读 | 同上 | 单条失败静默（纯增强） |
| `review` / `threadScans` | `repo` | 同上 | 整批失败 → 5 / 10 分钟退避；**不许显示成「没有待办」** |
| `securityAlerts` | 无统一 scope（Dependabot / code scanning 权限） | 探测式 | 回退骨架（现有语义） |

**生命周期**：登录时已核一次（`ScopeCheck`）；模块按 `accountKey` 缓存一份；401 续期后重取；
连续 403/404 → 标 `PROBED` 并退避，**不永久拉黑**（令牌续期 / 权限变更后要能恢复）。
判据沿用 `ScopeCheck` 的「拿不到 ≠ 没权限」与 `core/src/api/client.rs` 里 `oauth_scopes` 的注释口径。

---

## 7. 插件面（L2）：只留形状约束，不实现

- **L1 的每个端口有稳定能力 id**（§3 左列）；L2 按 id 授权与发现，不按类名。
- **返回全部是纯数据**：无 token、无 host 以外的凭据字段；枚举带 `unknown` 兜底（插件遇到新值不能崩）。
- **插件不接触凭据**：宿主代取、插件拿数据。写操作（`messages.mutate.*`）单独授权 + 用户确认 + 审计。
- **版本化**：能力 id + `apiVersion`；破坏性变更升版本，不改字段。
- **不做**：现在不写注册表、不写 IPC、不为插件改 ABI。宿主模型（编译期 / 运行期各自的加载、版本化、能力发现）
  由 `.local-plan/BACKLOG.md` task-8 拍板后另开规格 —— 与 `PLAN.md` §五.8 一致。

---

## 8. ABI、移除、风险与未验

**ABI 口径**：每批记录是否改变模块 ABI。跨模块读不到 `internal` → 测试随代码搬或转 public；
跨模块智能转换失效 → 调用点绑局部 `val`；源码扫描钉子**按字面量命中 KDoc**（注释里也不能出现被禁符号名）。

**M5 的 ABI 变化**：`FetchSource` 多 `NOT_MODIFIED`（authoritative）与 `SKIPPED_BACKOFF`；`Fetched` 多 `retryAfterSec` / `headers`；
`MessageSources` 多一个带默认值的构造参数 `policy: ReadPolicy`（壳让消息与首页两路**共用一份**，退避窗口才按账号全局）与 `capabilities()`；
`gateOf` 多一个带默认值的 `successWindowMs`；`preview/prefetchPreviews` 与 `review/fetchPrMeta` / `fetchThreadScans` 由收 `MessageHttp` 改成收 `ReadPolicy`；
`SecurityAlertSource` / `WorkflowRunResolver` 多一个带默认值的 `policy`；新增顶层 `ReadOutcome` / `SkipReason` / `ReadPolicy` / `SingleFlight`（内部）/ `Capability` / `CapabilitySource` / `MessageCapabilities` / `CapabilityTracker`。
M3 / M4 之前的调用点（壳的薄封装与页面）**一个都没改签名**，除了 `MessageGuardianFacade` 新增的 `backoffRemainingSec()`。

**M4 的 ABI 变化**：`MessageRemoteWrites` 的 `markRead` / `markDone` / `mute` 由 `List<String>` 收敛成单条 `String`
（串行与间隔是模块的事，批量要逐条成败）；`MessageSources` 多三个实例字段 `security` / `workflow` / `mutations`
（都在装配点按同一批端口建，壳仍只建一个实例）；新增模块顶层 `NOTIF_BULK_GAP_MS`（120ms）与 `NotifMutation` 枚举。
M4 之前 `messages/mutation/` 里没有同名声明，所以壳侧只改了私有的写适配。

**M6 的 ABI 变化**：模块第一次带 Compose（`kotlin.compose` 插件 + BOM + material3 + `:theme-api` + `:ui-kit` + coil-compose）与自己的 `res`；
新增 `NotifKey` / `NotifOwnedKey` / `NotifTextKey` / `NotifPluralKey`（`NotifText.kt`）、`NotifStrings` / `LocalNotifStrings`（`ui/NotifStrings.kt`）、
`notifText` / `notifTextPlural` / `NotifStrings.resolve`（`ui/NotifTextResolve.kt`，内部）、`NotifPageHost`、六个筛选 / 视图枚举与 `matchesFocus` / `matchesAnyFocus` / `matchesList`
（`model/NotifFilters.kt`）、`NotifFilterStore`（`state/`）、`ui/NotifPresentation.kt` 的图标 / 语义色 / 原因 / 类型短名 / 相对时间映射与三件页面的全部符号。
壳侧：`NotificationScreen` 薄封装换成 `NotificationScreenShell.kt`（调用点零改动）、新增 `NotifTextShell.kt` 与 `NotifLayoutRuntime.kt`、
`MessageShell` 多 `filterPrefs(context)`；`NotifWrites.bulk` 随页面搬走（零调用方，已删）。

**移除步骤**：删 `settings.gradle.kts` 的 `include(":messages")` + `:app` 的依赖 + 壳装配（`MessageShell.kt` 与 `MessagePrefs` 实现、
`NotificationScreenShell.kt`、`NotifTextShell.kt`）+ 把 `notif_state` 与筛选任务的读写退回壳。没有清单、权限、Room 迁移要清理（缓存实现始终在壳）。

**风险**

1. ~~**模型层已耦合展示类型**~~ **M3 已解决（2026-12-12，用户裁决）**：`Notification` 的 `icon` / `tint` / `reasonColor` / `reasonLabelRes`
   换成模块内枚举 key `NotifIcon` / `NotifTint` / `NotifReason`（`iconKey` / `tintKey` / `reasonColorKey` / `reasonKind`），
   壳在 `NotificationPresentation.kt` 一处穷尽 `when` 映射成 `ImageVector` / `TintRole` / `R.string`，并用**扩展属性**
   （`Notification.icon` / `.tint` / `.reasonColor` / `.reasonLabelRes`）让页面读法零改动。模块不依赖 `:ui-kit` / `:theme-api`，
   `MessageModuleBoundaryTest` 不动；带 `@StringRes` 的六个 UI 枚举留壳（M6 改 key 后再搬）。
   **M6 已完成**：模型层仍只出 key（`model/` 不依赖 `:ui-kit` / `:theme-api`），映射搬进模块的 `ui/NotifPresentation.kt`
   （`Notification.icon` / `.tint` / `.reasonColor` 扩展属性读法零改动；`.reasonLabelRes` 变成 `.reasonLabelKey`）；
   六个枚举改成带文案 key 后搬进 `model/NotifFilters.kt`。
2. **落库键与 type 字符串不能跟着搬家改**：`notifications:<path>`、`"通知"`（`SearchCacheManager.ttlFor` 的键）、`profile:<login>:security:<path>`。
3. ~~**本地状态键名不能改**~~ **M3 已订正**：已读 / 丢弃 / 归档三份落在 `notif_state`（壳的 `NotifPrefs.get`），键名逐字未改
   （`notif_read_order` / `notif_read_ids` / `notif_archive` / `notif_discarded`；壳的 `MessageShellWiringTest` 对拍 `SettingsKeys.NOTIF_DISCARDED`）；
   **`NotifFilterStore` 例外**：它落在 `branchbase`（`SettingsKeys.prefs`）、键 `notif_filters:<账号>` / `notif_views:<账号>`，
   M6 随六个枚举搬进模块（`state/NotifFilterStore.kt`，收 `MessagePrefs` 端口），键名逐字未改；壳在 `MessageShell` 里加了
   第二个端口实例 `SettingsPrefs`（用户裁决）。
4. ~~**`NotifPrMetaStore` 不带账号维度**~~ **M3 已解决**：模块里按 `accountKey` 分桶（`NotifPrMetaStoreTest` 钉住同名 thread 互不可见），
   M6 起由 `MessageSources` 补当前账号（壳薄封装 514 删）；`clear()` 只清当前账号的桶。
5. **Room 3→4 迁移**：索引名必须与 Room 推导的默认名一致（419 踩过）。
6. **本机不能编 `.so`**（无 NDK）：M1 只能本机写代码 + `cargo test`；304 / 响应头 / 限流退避的真机行为只能靠 CI 的 beta 包验。

**未验**：M1–M6 全部**未真机验**（本机不能编 `.so`，响应头 / 304 / 限流退避的真机行为只能靠 CI 的 beta 包）。§4 的限流退避已裁决并落地（2026-12-12，用户：建议口径 + **全读路退避**）；「手动刷新撞限流」同批裁决（尊重 `Retry-After`）。

**M5 落地时补的三条口径**（规格原本没写、落地时按判据定的，写在这里免得下一个人重新猜）：

1. **403 要有证据才当限流** —— 只有带 `Retry-After` 或 `x-ratelimit-remaining == 0` 的 403 才退避；裸 403 是「没权限」，进能力层（`CapabilityTracker`）而不是退避层。
2. **两个头都没有时默认退避 60s**（仍钳在 `[5s, 15min]`）。
3. **`MessageCapabilities` 的调用方在模块内部**：读策略在发请求前查 `allows(capability)`，降级时一个请求都不发、如实落 `FAILED`（带上那次 403 / 404）；对外快照 `capabilities()` 目前没有壳侧调用方（页面降级留 M6），所以**没有造壳薄封装**。

**M6 落地时补的口径**（规格原本没写、落地时按判据定的）：

1. **独占 / 共享的最终数字是 114 / 47**（三件页面 + 六个枚举一共 161 个键）：比开工前量的「页面 108 个键里 85 / 23」多出来的是
   `NotificationPresentation.kt` 那 53 个键 —— 其中 24 个按 B5c 判据 ②（「`:app` 经壳映射渲染」）算**共享**：
   原因标签 11（首页「为什么找你」经壳的 `reasonLabelResOf` 读）、显示模式 8（设置 → 通用 → 应用内消息流在渲染）、相对时间 4
   （个人页 / 仓库列表 / `:feature-browse` 的壳映射共用同一句）—— 加上原页面里就共享的 23 个。
2. **`NotifPageHost` 只收页面真正要的壳能力**（返回键链路 / 重新可见 / 系统通知横幅 / 两行日志），每个方法一个调用方；
   返回键那个方法叫 `PageBackKey` 而不是 `BackHandler` —— 壳的 `BackConsumptionTest` 按字面量扫「裸用 `BackHandler`」。
3. **`toast` 不再过 `engineErrorText`**：那一层只把引擎错误串翻成当前界面语言，而本页所有调用点传的都是已解析的文案
   （资源串或一条链接），对它恒为原样透出；模块读不到壳的 `R`，所以不再经过它。
4. **相对时间的月 / 日改用 `java.util.Calendar`**：模块没有开 core library desugaring（只有 `:app` 为 Sora Editor 开了），
   `java.time` 在 minSdk 24 上不可用；两者都按系统默认时区取同一个值。
5. **搬完后五个壳薄封装零调用方**（`NotifStateFacade` / `NotifReviewFacade` / `NotifMutationFacade` / `NotificationPreviewFacade` /
   `WorkflowRunFacade`：只有页面在用，页面搬走后没有第二个调用点）—— M6 按交接单「搬完后壳只留这些」保留；
   **514 已整组删掉**（`:app` 主源集零调用方，模块侧一个字没改，ABI 不变）。`NotifWrites.bulk` 因为引用页面的 `BulkOp`、编不过，M6 已先删。
   壳里仍在用的薄封装只剩 `MessageGuardianFacade` / `NotifSnapshotFacade` / `SecurityAlertFacade`（首页 / 底栏 / 安全告警页 / 网络跃迁）。
