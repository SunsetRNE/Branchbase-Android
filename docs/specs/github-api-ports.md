# GitHub API 端口与字段暴露（引擎 → JNI → Kotlin → 模块）

> **状态：M1 已落地（2026-12-11，本机验证；未真机验）**；校验值的读写口径在 **M5（2026-12-12）** 接上（§9 偏差 2）。对应 [`messages-module-design.md`](messages-module-design.md) §5 的 **M1**；落地实况与偏差见 §9。
> **范围**：只讲「数据端口」这一层 —— Rust 引擎 → JNI → `RustBridge` → 端口接口。不含 OAuth 设备码、不含 git 操作、不含网页会话。
> **为什么单开一份**：消息模块要成为「可信的权威源」，前提是引擎能把**响应头**交出来 —— 现在 `get_json` 只带 body 回来，
> 条件请求（304）、限流退避（`Retry-After` / `x-ratelimit-*`）、能力发现（`x-oauth-scopes`）三件事都做不了。

---

## 1. 现状（2026-12-11 实测）

| 端口 | Rust | JNI 导出 | Kotlin | 返回 | 缺什么 |
|---|---|---|---|---|---|
| 通用 GET | `ApiClient::get_json`（`core/src/api/client.rs`） | `nativeGetJson`（`core/src/bridge/jni.rs`） | `RustBridge.getJson` | body；失败 `ERROR:<CODE>:<message>` | **丢全部响应头**；非 2xx 一律 `Err`（**304 也被折成 `HTTP_304` 错误**） |
| 通用 GET（自定义 Accept） | `get_json_with_accept` | `nativeGetJsonAccept` | `getJsonAccept` | 同上 | 同上 |
| 搜索 | `GitHubApi::search_issues`（`core/src/api/github.rs`） | `nativeSearchIssues` | `searchIssues(host, token, query, page)` | 同上 | 同上 |
| GraphQL | — | `nativeGraphQL` | `graphQL(host, token, query, variables)` | `data` 部分 | 同上 |
| scopes | `oauth_scopes`：**单独发一次 `GET /user`** 只为读 `x-oauth-scopes` | `nativeOauthScopes` | `RustBridge` 里两处封装 | 逗号分隔原文；**空串 = 头缺失** | 每次探测多一个请求；拿不到与「没有」分不开（Kotlin 侧 `ScopeCheck` 自己补了判据） |

**边界纪律（必须沿用）**

- 错误串：`ERROR:<CODE>:<message>`，没有稳定码的旧错误保持 `ERROR:<message>`；panic 折成 `ERROR:INTERNAL_PANIC:<payload>`
  （`into_jstring` / `panic_jstring`，`core/src/bridge/jni.rs`）。换行压成空格 —— 它要进一行日志。
- 每个返回 `jstring` 的导出整个函数体就是一次 `jni_guard_string!`（103 个），布尔版是 `jni_guard_boolean!`（1 个）；
  钉子 `core/tests/jni_panic_boundary.rs` 逐个扫这行宏，**新导出漏套会被抓住**。
- 老 `.so` 缺符号时 Kotlin 侧用 `runCatching` 兜住（先例：`nativeTakeThinkingDropped`）。
- 认码单一真源在 `:core-json`：`engineErrorStatus(raw)` 从 `ERROR:<CODE>` 解析 HTTP 状态。
- 缓存：Room `search_cache` **version 3**，列 `key / type / data / createdAt / expireAt`，索引 `expireAt` / `createdAt`；
  TTL 按 `type`（「通知」= 2 分钟）。**没有 etag / lastModified 列** —— `OwnerAvatarCache` 的注释自己承认「与原型承诺的 ETag 条件请求相比这是更粗的策略」。

---

## 2. 新增端口（草案，M1）

**原则：只加导出，老导出的签名与行为一个字节都不改**（`:app` 里几十个调用点继续走老路）。

### 2.1 Rust 侧

```rust
// core/src/api/client.rs
pub struct HttpMeta {
    pub status: u16,
    pub body: Option<String>,              // 304 与无 body 时为 None
    pub headers: Vec<(String, String)>,    // 白名单、小写名
}

/// 带条件请求与响应头元数据的 GET。
/// 与 get_json 的差别：4xx / 5xx / 304 都算 Ok（带 status），只有传输层失败才是 Err（NETWORK）。
pub async fn get_with_meta(
    &self,
    path: &str,
    if_none_match: Option<&str>,
    if_modified_since: Option<&str>,
    accept: Option<&str>,
) -> Result<HttpMeta>
```

```rust
// core/src/bridge/jni.rs
/// 通用 GET（条件请求 + 响应头元数据）。返回**固定 JSON 信封**（成功与失败都是信封）。
/// 参数：host, accessToken, path, options
///   options = `{"ifNoneMatch":"…","ifModifiedSince":"…","accept":"…"}`
///   —— 字段缺失 / JSON 损坏都退化成「不带该头」，不会失败（同 `nativeTranslate` 的 Options::parse）。
#[no_mangle]
pub extern "system" fn Java_com_branchbase_core_RustBridge_nativeGetJsonWithMeta<'local>(
    mut env: JNIEnv<'local>, _class: JClass<'local>,
    host: JString<'local>, token: JString<'local>, path: JString<'local>, options: JString<'local>,
) -> jstring {
    jni_guard_string!(env, { /* … → envelope_json(…) */ })
}
```

**信封**（`serde_json`，已在 `core/Cargo.toml`）：

```json
{
  "status": 200,
  "body": "[{\"id\":\"…\"}]",
  "headers": {
    "etag": "W/\"abc\"",
    "last-modified": "Thu, 25 Oct 2012 15:16:27 GMT",
    "x-ratelimit-limit": "5000",
    "x-ratelimit-remaining": "4999",
    "x-ratelimit-reset": "1700000000",
    "x-ratelimit-resource": "core",
    "retry-after": "60",
    "x-poll-interval": "60",
    "x-oauth-scopes": "repo, notifications",
    "x-github-request-id": "ABCD:…"
  },
  "code": null,
  "message": null
}
```

| 规则 | 说明 |
|---|---|
| `status` | 整数；`null` = 没发出去 / 没回来 / panic |
| `body` | 2xx 的原文（JSON 字符串里的字符串）；304 与失败时 `null`；**错误 body 截到 8 KiB**（只进日志） |
| `headers` | **白名单 + 小写名**；缺失的头**不出现**（不要空串 —— Kotlin 要分得清「缺失」与「空」） |
| 白名单 | 只回上表那十个；**绝不回 `set-cookie` / `authorization` 之类** |
| `code` | 失败时的稳定码：`HTTP_401` / `NETWORK` / `INTERNAL_PANIC`；成功为 `null`（与 `CoreError::code()` 同源） |
| `message` | 给人看的旧文案（与 `CoreError` 的 Display 一致，换行压空格），**只进日志**，界面不显示 |
| panic | 仍由 `jni_guard_string!` 折成**旧格式** `ERROR:INTERNAL_PANIC:<payload>`（不是信封）—— 不为它再开一个守卫宏；Kotlin 侧 `httpMetaOf` 认得旧格式并折成 `code = INTERNAL_PANIC` |
| 304 | **正常结局**（`status: 304, body: null`），不是错误 |

**实现落点**（M1）：`core/src/api/meta.rs`（新文件 —— `HttpMeta` / `MetaOptions` / 头白名单 / 截断 / 两种信封 + 单测）、
`core/src/api/client.rs` 的 `ApiClient::get_with_meta`、`core/src/bridge/jni.rs` 的 `nativeGetJsonWithMeta`。

### 2.2 Kotlin 侧

```kotlin
// :core-json 的 HttpMetaEnvelope.kt
data class HttpMetaResult(
    val status: Int?,
    val body: String?,
    val headers: Map<String, String>,
    val code: String?,          // HTTP_401 / NETWORK / INTERNAL_PANIC / null
    val message: String?,
) {
    val notModified: Boolean get() = status == 304
    val isSuccess: Boolean get() = status != null && status in 200..299
    fun header(name: String): String? = headers[name.lowercase()]
}

fun parseHttpMetaEnvelope(raw: String?): HttpMetaResult?   // 只认信封；不是 / 损坏 → null
fun httpMetaOf(raw: String?): HttpMetaResult?              // 信封 → 旧格式 ERROR:… → 空串 null
fun metaOptionsJson(ifNoneMatch: String? = null, ifModifiedSince: String? = null, accept: String? = null): String

// RustBridge.kt
/** 返回 null = 老 `.so` 没有这个符号 / 引擎回空串（调用方回退 `getJson`）。 */
suspend fun getJsonWithMeta(
    host: String, token: String, path: String,
    ifNoneMatch: String? = null, ifModifiedSince: String? = null, accept: String? = null,
): HttpMetaResult?
```

- 信封解析放 `:core-json`（单一真源，`:app` 与 `:messages` 共用），不各自 `JSONObject` 一遍。
- 老 `.so` 兼容：`try { nativeGetJsonWithMeta(...) } catch (e: Throwable) { null }` 捕 `UnsatisfiedLinkError` → `null`
  （先例 `nativeTakeThinkingDropped` / `oauthScopes`）。
- **引擎失败（401 / 404 / 网络 / panic）不是 `null`**：带 `code` 的 `HttpMetaResult` 回来 —— 调用方不能再靠「null = 失败」判。
- 2xx 时与 `getJson` 同口径给 `ApiEvidence.noteSuccess` 记一笔。
- **M1 不改任何调用点**：`MessageHttp` 的实现到 M3 / M5 才换成新端口；M1 只交付「能拿到头」+ 单测。

### 2.3 钉子

- `cargo test`：信封序列化（成功 / 304 / 4xx / 缺头不出现 / 头名小写 / 传输层失败 / options 损坏退化）——
  11 条在 `core/src/api/meta.rs`。
- `core/tests/jni_panic_boundary.rs`：新导出必须套 `jni_guard_string!`（扫描自动覆盖）。
- `JniSignatureTest`：两侧参数表逐位一致（自动覆盖）。
- `:core-json` 的 `HttpMetaEnvelopeTest`：Kotlin 侧读出来的结论（11 条）。
- Room：`SearchCacheDatabase` 3→4 迁移（加两列）+ 列名 / 类型与 Room 推导一致 —— `CacheIoSourceTest` 的源码钉子。

---

## 3. 字段表（暴露哪些头）

| 头（小写） | GitHub 语义 | 缺失时 | 谁用 |
|---|---|---|---|
| `etag` | 实体标签；条件请求用 `If-None-Match` | 存 `null`，下次不带条件头 | 缓存条目；`messages.list.*` |
| `last-modified` | 最后修改时间；通知接口**为轮询优化**，条件请求用 `If-Modified-Since` | 同上 | 同上 |
| `x-ratelimit-limit` / `x-ratelimit-remaining` | 当前窗口的配额与剩余（OAuth / PAT 5000/h） | 不做限流提示，只按默认退避 | 退避判定、日志 |
| `x-ratelimit-reset` | 窗口重置时刻（**UTC epoch 秒**） | 退避上限按 15 分钟钳 | 403/429 退避 |
| `x-ratelimit-resource` | 配额桶：`core` / `search` / `graphql` | 按 `core` 算 | 搜索与 GraphQL 各算各的桶 |
| `retry-after` | 需等待的秒数（二级限流时出现） | 用 `x-ratelimit-reset − now` | **优先于 reset** |
| `x-poll-interval` | 允许的轮询间隔（秒），服务器高负载时会变大，**官方要求遵守** | 回落到写死的 45s 窗口 | 首页一路的成功窗口 |
| `x-oauth-scopes` | 令牌已授予的 scopes（逗号分隔） | `scopesKnown = false`（细粒度 PAT 不报这个头；GHE 网关可能滤掉） | `MessageCapabilities` |
| `x-github-request-id` | 本次请求 id | 不记 | 日志（对照 GitHub 支持） |
| `link` | 分页游标 | 不解析 | 只作校验，**不作主口径**（消息分页现在用 `before` 游标） |

> 落地前按官方文档核对字段语义：[通知接口与轮询](https://docs.github.com/en/rest/activity/notifications)、
> [REST 最佳实践（条件请求 / 二级限流）](https://docs.github.com/en/rest/using-the-rest-api/best-practices-for-using-the-rest-api)、
> [REST 速率限制](https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api)。

---

## 4. 条件请求语义（304）

**收益**：带鉴权的条件请求命中 304 时**不计入 primary rate limit**；通知接口官方就是为 `Last-Modified` 轮询设计的。
对「首页可见就取、消息页进页就取」这种高频轮询，这是最直接的省配额手段。

| 环节 | 口径 |
|---|---|
| 存储 | 缓存条目带 `etag` / `lastModified`（Room 两列，可空）。旧行没有就是 `null`，照常读 |
| 流程 | 未过期 → 零请求（不变）；过期 → 带条件头请求 → **304**：`touch` 续期（不改 body），结局 `NOT_MODIFIED`（authoritative）；**200**：写回 body + 新校验值 |
| 用哪个头 | 有 `etag` 用 `If-None-Match`，否则 `If-Modified-Since`；两个都没有就不带 |
| 手动刷新（force） | **也带条件头**：304 =「真的回源了、没变」，不是兜底（兜底是「回源失败给旧数据」）。UI 要不要提示「已是最新」在 M5 定 |
| 写操作后 | 已读 / 完成 / 静音成功后 `delete(key)`（校验值一并删）—— 沿用现在 `invalidateOnRead` 的口径 |
| 边界 | 304 但缓存行已被淘汰 → 当 miss 处理，无条件重取；200 但没带 `etag` → 存 `null`；**时钟偏差**：设备时间不可信，退避时长按 `[5s, 15min]` 钳 |

**与现有 `PageCache.refresh` 契约的关系**：`refresh` 的契约是「未过期直接返回缓存；失败返回 null 且不覆盖旧缓存」。
新路径必须保住后半句 —— 失败时**不写**缓存，也不碰校验值。

---

## 5. 能力字段（令牌能做什么）

模块侧的数据类是 `MessageCapabilities`（见 [`messages-module-design.md`](messages-module-design.md) §6）；这里只讲**引擎怎么交出来**。

| 能力 | 需要的 scope | 备注 |
|---|---|---|
| 列表（`/notifications`） | `notifications` 或 `repo`（`repo` 覆盖 `notifications`） | 官方文档：通知端点全部需要这两个之一 |
| 预览（评论正文） | 同上 + 仓库可读 | 404 有歧义（不存在 / 无权限），靠 scopes 判 —— `oauth_scopes` 的注释已写明 |
| 评审富化（GraphQL） | `repo` | 拿不到 → 整批退避，**不许显示成「没有待办」** |
| 安全告警 | 无统一 scope（Dependabot / code scanning 权限） | 只能探测式 |

**现状的一个浪费**：`oauth_scopes` 为了读一个响应头**单独发一次 `GET /user`**。新端口之后，每个响应都带 `x-oauth-scopes`，
这个额外请求可以逐步退役（**不删老导出**）。`ScopeCheck` 的「拿不到 ≠ 没权限」判据原样保留。

---

## 6. L1 暴露清单（字段级）

L1 = [`messages-module-design.md`](messages-module-design.md) §3 的内部 API；这里列每条能力**暴露哪些字段**。

| 能力 id | 暴露字段 | 不暴露 / 备注 |
|---|---|---|
| `messages.list.*` | `Notification`：`id` / `unread` / `reason` / `subjectType` / `title` / `url` / `latestCommentUrl` / `repoFullName` / `updatedAt` / `updatedAtMs` / `kind` / `owner` / `repo` / `targetNumber` / `targetSha` / `fold`（`ids` / `workflowName` / `branch` / `runs`） | **不暴露展示派生**：`icon` / `tint` / `reasonLabelRes`（L1 给页面自己算；L2 更是如此） |
| `messages.preview` | `threadId` / `author` / `avatarUrl` / `body` / `createdAt` | — |
| `messages.review` | `NotifPrMeta`：`threadId` / `state` / `isDraft` / `ci` / `myReview` / `myReviewAtMs` / `lastCommitAtMs` / `reviewDecision` / `requestedOfMe` / `labels[{name,colorHex}]` / `milestone` / `fetchedAtMs` + 派生 `staleAfterPush` / `stageOf` | 拿不到的条目**不出现在结果里**（上层按 `UNKNOWN`） |
| `messages.review.threads` | `NotifThreadScan`：`unresolved` / `truncated` / `fetchedAtMs` | 只在用户选中「未解决讨论」后才扫 |
| `messages.security` | `SecurityDetail`：`severity` / `summary` / `description` / `dependency` / `publishedAt` / `cveId` | 无权限回退骨架 |
| `messages.workflow` | `runId: Long?` | 配对不上返回 `null`，**绝不猜编号** |
| `messages.mutate.*` | `Boolean`（成功与否） | 写操作不改 L1 的返回结构；本地状态另行变更 |
| `messages.state` | 快照 `List<Notification>`、`unread: Int`、已读 / 归档 / 丢弃 / 筛选任务 | 快照只做加速，不做事实来源 |
| `messages.capabilities` | `MessageCapabilities`（§5） | 纯数据、可序列化 |
| 错误语义 | `Fetched<T>(value, source, status)`；**不抛异常**（编程错误除外） | `source` 是九种 + `NOT_MODIFIED` + `SKIPPED_BACKOFF` |

---

## 7. L2 插件面预留（不实现）

- **纯数据、无凭据**：上表字段即序列化形状的候选；枚举带 `unknown` 兜底。
- **权限**：读 / 写分开；`messages.mutate.*` 需用户确认与审计。
- **版本**：能力 id + `apiVersion`；字段只增不删，破坏性变更升版本。
- **现在不做**：注册表、IPC、沙箱、动态加载 —— 等 `.local-plan/BACKLOG.md` task-8 的宿主模型。

---

## 8. 风险与未验

1. **本机不能编 `.so`**（无 NDK，Rust 走 CI）：M1 只能本机写代码 + `cargo test`；304 / 响应头 / 限流退避的真机行为**只能靠 CI 的 beta 包验**。
2. **GHE 与网关**：反向代理可能滤掉 `x-oauth-scopes` / `x-poll-interval`；表现为「拿不到」而非报错 —— 判据已按缺失处理，不要当成 0。
3. **细粒度 PAT** 不报 `x-oauth-scopes`：`scopesKnown = false`，按探测式降级。
4. **Room 迁移**：3→4 加两列；索引名必须与 Room 推导一致（419 踩过）。
5. **JNI 字符串体积**：首屏 50 条通知的 JSON 约百 KB 量级，信封把它再包一层（转义）—— 体积与 `GetStringUTFChars` 开销在 M1 实测。
6. **未验**：§3 的字段语义与 §4 的 304 口径需在真机走查时逐条对官方文档与实际响应（M1 只到「本机单测 + 编译通过」）。

---

## 9. 落地实况（M1，2026-12-11）

**改了什么**（全部**未提交**）：

| 文件 | 内容 |
|---|---|
| `core/src/api/meta.rs`（新） | `HttpMeta` / `MetaOptions` / 头白名单 / UTF-8 安全截断 / `response_envelope` / `failure_envelope` + **11 条单测** |
| `core/src/api/client.rs` | `ApiClient::get_with_meta`（条件请求 + 先读头再读 body）；老方法一个字节未动 |
| `core/src/api/mod.rs` | `pub mod meta` + `pub use meta::HttpMeta` |
| `core/src/bridge/jni.rs` | `nativeGetJsonWithMeta`（套 `jni_guard_string!`） |
| `core-json/.../HttpMetaEnvelope.kt`（新） | `HttpMetaResult` / `parseHttpMetaEnvelope` / `httpMetaOf` / `metaOptionsJson` |
| `core-json/src/test/.../HttpMetaEnvelopeTest.kt`（新） | **11 条** |
| `app/src/main/java/com/branchbase/core/RustBridge.kt` | `nativeGetJsonWithMeta` 声明 + `getJsonWithMeta`（老 `.so` → `null`；2xx 记 `ApiEvidence`） |
| `cache/SearchCacheEntity.kt` / `SearchCacheDatabase.kt` | `etag` / `lastModified` 两列（可空）+ `MIGRATION_3_4`，版本 3 → 4 |
| `app/src/test/.../CacheIoSourceTest.kt` | 版本断言抬到 4 + 新增「3 到 4 迁移加条件请求的两列」 |

**门禁结果**：`cargo check --all-targets` 通过（仅 `Cargo.toml` 里 `rand` / `sha2` 两条既有告警）；`cargo test --lib api::meta` **11 / 0**；
`cargo test --test jni_panic_boundary` **3 / 0**；`cargo clippy --all-targets` 新代码零告警；
`:core-json:testDebugUnitTest` **25 / 0**；`:app:testDebugUnitTest`（`JniSignatureTest` / `CacheIoSourceTest` / `SearchCacheManagerTest` / `PageCacheTest` / `EngineErrorTest`）**42 / 0**；`assembleDebug` 通过。

**与草案的两处偏差**

1. **panic 不走信封**：仍由 `jni_guard_string!` 折成旧格式 `ERROR:INTERNAL_PANIC:<payload>`，Kotlin `httpMetaOf` 折成 `code = INTERNAL_PANIC`。
   理由：不为一个导出再开一个守卫宏（panic 边界钉子只认两个宏），旧格式本来就有解析器。
2. **Room 两列在 M1 只有 schema**：读 / 写校验值的口径留给 M5 —— **M5（2026-12-12）已接上**：
   `SearchCacheManager.put(key, type, data, etag, lastModified)` 带两列写、`entry(key, type, freshOnly)` 带两列与 `createdAt` 读（先 L1 后 L2，L2 命中回填 L1 时一并带上）、
   `touch(key, type, now)` 只推 `createdAt` / `expireAt`（body 与两列一个字不动，条目已被淘汰时什么也不做）；`SearchCacheDao` 因此多一个 `UPDATE … SET createdAt / expireAt`。
   壳的 `MessageShell.RoomCache` 随之把 `CacheEntry.etag` / `lastModified` / `storedAtMs` 如实带出，`touch` 不再靠「读旧 body 再写回」。
   钉子：`SearchCacheManagerTest` 的「校验值两层往返」与「`touch` 只推窗口」两条。

**本机已知、与本单无关**：`cargo test` 全量有 **40 条 `git::tests` 失败**（libgit2 在本机 proot 下 `rename lockfile → /tmp/…/.git/config` 失败）——
在**干净的 HEAD worktree** 上跑同一组是同样的 44 通过 / 40 失败，属环境既有，不是本单引入。

**未验**：真机（304 / 响应头 / 限流头的实际取值与缺头情形）—— 本机不能编 `.so`，只能装 CI 的 beta 包验。
