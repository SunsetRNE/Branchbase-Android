# 令牌校验链路设计（2.2.8 / versionCode 636–642）

> 本文是「GitHub 账号令牌怎么失效、怎么被发现、被发现后怎么救」这条链路的**唯一正文**。
> 2026-12-16 审查出 7 个问题，用户裁决「一个问题一个提交」，逐条修在 versionCode 636–642；本文写的是修完之后的样子。
> 改这条链路之前先读本文；改完记得回来改对应章节。

## 一、为什么重排

审查时的状态：**没有本地过期时钟，全靠撞到 401 之后再补救**；而补救入口只有三处
（冷启动、账号健康检查、消息与首页的读路径），401 自愈只覆盖消息与首页的读路径。
七个问题分别是：

| # | 问题 | versionCode |
|---|---|---|
| 1 | 401 自愈只覆盖消息 / 首页读路径；仓库、搜索、个人页、下载、git 推拉、消息写操作撞 401 直接失败 | 639 |
| 2 | 冷启动**无条件**续期：每次启动消耗一枚一次性 refresh token，并把当前 access token 立刻作废 | 638 |
| 3 | 启动恢复写回的是读表那一刻的快照，会把并发续期刚写进去的新令牌盖掉 | 637 |
| 4 | 成功证据只有两个入口记，交叉验证常拿不到证据 | 640 |
| 5 | 403 一律判成「令牌已失效」，与 401 不分 | 641 |
| 6 | `TokenStore::validate` / `AuthManager` 是死代码，且打错 host | 636 |
| 7 | 网页 Cookie 读路径不校验登录态，过期后静默按未登录返回 | 642 |

## 二、分层：谁负责什么

| 层 | 位置 | 职责 | 不做什么 |
|---|---|---|---|
| 引擎 | `core/src/auth/oauth.rs` | Device Flow 三个端点（申请设备码 / 轮询 / refresh） | 无状态；不存 token、不判断该不该续 |
| 会话真源 | `AccountStore`（账号表）→ `CredentialVault`（AndroidKeyStore AES-256-GCM） | 持久化；`SessionRepository` 是它在进程内的唯一投影 | 不发网络请求 |
| 续期 | `AccountRenewal` | 按账号**单飞**换令牌；比较后写回；判断「该不该主动续」 | 不做健康检查结论 |
| 闸门 | `AuthGate` + `RustBridge.api()` | 每次带令牌的调用：被拒 → 续期 → 重试一次；成功证据 | 不分类 403 / 404 / 5xx |
| 分类 | `AccountChecks` + `AccountStore.checkStatusFromResponse` | 账号状态（正常 / 失效 / 封禁 / 权限不足 / 限流 / 连不上） | 不替用户重新登录 |
| 网页会话 | `core/src/api/web.rs` + `GithubWebSession` | 仓库级「自定义通知」用的浏览器 Cookie 通道 | 不替代 API token |

一句话：**401 是闸门的事**（当场救），**账号状态是健康检查的事**（给用户看结论）。

## 三、会话 JSON 契约

```json
{ "host": "github.com", "user": { "…": "…" },
  "token": { "access_token": "…", "refresh_token": "…", "expires_in": 28800, "expires_at": 1799999999000 } }
```

| 字段 | 谁写 | 含义 |
|---|---|---|
| `access_token` | 引擎 | API 调用用的令牌 |
| `refresh_token` | 引擎 | 一次性；用一次就作废，响应里给新的。PAT 没有 |
| `expires_in` | 引擎 | GitHub 给的秒数（GitHub App 的 user token 是 8 小时） |
| `expires_at` | 壳（`AccountRenewal.stampExpiry` / `swapToken`） | **绝对**到期时刻（epoch 毫秒，设备时钟）：拿到令牌那一刻由 `expires_in` 折算 |

`expires_at` 的三种状态（`AccountStore.tokenExpiryOf`）：

- **数字** → 那一刻到期；
- **`null`** → 签发时没有 `expires_in`（PAT、不过期的 OAuth 令牌），不过期；
- **键缺失** → 升级前的老会话，到期时间未知。**不能**按「现在 + expires_in」补算 —— 那会把一枚早就签发的令牌说成还能再活 8 小时。

## 四、写入纪律：比较后写入

账号表是「读整表 → 改一条 → 写整表」，并发写会互相吞更新。三条规矩：

1. **权威写入**（登录 / 重新授权拿到的会话）：`AccountStore.add(baseToken = null)`，表里是什么都该被它覆盖；
2. **快照写入**（启动恢复手里那份）：带 `baseToken`。表里那条记录已不在（并发删号 → 不复活）或令牌已不是它
   （并发续期 / 重新登录 → `stale`）就**整条不写**，也不夺当前账号；
3. **续期写回**：`AccountStore.updateSession(expectedToken)`，表里仍是这次续期所基于的那枚才写；
   落空时以表里现在那枚为准（续期在途时用户重新登录了，登录那条链胜出）。

账号状态（`status` / `lastCheck`）是**关于某一枚令牌**的结论：令牌换了就作废（`tokenChanged`），只补 `user`、换头像不算换。

## 五、主动续期：按到期时间

`AccountRenewal.needsRenewal(session, now)`：

| 会话 | 结论 | 为什么 |
|---|---|---|
| 没有 refresh token（PAT / 旧会话） | 不续 | 续不了，只能重新登录 |
| `expires_at` 键缺失（老会话） | **续** | 到期时间未知；续一次就把时间学回来了 |
| `expires_at` 是 `null` | 不续 | 令牌不过期 |
| 离到期不足 5 分钟 / 已过期 | **续** | `SKEW_MS`：覆盖设备时钟误差与一次请求的往返 |

冷启动走 `renewIfNeeded`（跳过时记一行日志：还剩多少分钟）。网络跃迁、账号页重探不主动续 —— 那些是健康检查的时机。

## 六、被动自愈：闸门

`RustBridge` 里**所有带令牌的调用**（70 处 `api()` + `getJsonWithMeta` / `gitPushToFork` 两处直接过 `AuthGate.call`）
都在闸门下面一层，调用方一行都不用改。

**判据**（`AuthGate.isCredentialRejected`）：

- 401 **且响应像 GitHub 的**（`looksLikeGitHub`：带 `documentation_url`，或 JSON 形状的 `"message"`）；
- git 的稳定码 `AUTH_FAILED`（libgit2 不给响应体）。

403 / 404 / 5xx / 代理与门户回的 401 都不算：续期换不出权限，重试也只是再撞一次。

**流程**：发一次 → 被拒 → `AccountRenewal` 按账号单飞续期 → 用新令牌**再发一次**。

**边界**：

- 最多重试一次（续期后仍被拒 = 令牌被吊销）；
- 续期失败退避 30 秒（同一枚令牌），避免 refresh token 已死 / 断网时逐个请求去续；
- 找不到账号就不续（仓库级凭据、已删账号的令牌不是账号会话）；
- **写操作也重试**：401 是「没通过认证」，请求一定没被执行；5xx / 超时仍然不重试；
- 调用方被取消时不续、不重试，原样交回第一次的结果；
- 界面里 `remember` 住的旧令牌：续期成功后登记「旧令牌 → 账号」（`SupersededTokens`，完整 SHA-256 作键），
  闸门拿到表里已没有的令牌时据此直接换成账号现在那枚，不发请求。只认本进程换掉的；
- 消息模块的 `requestWithRenew` 原样保留作第二道。

## 七、账号健康检查

`AccountChecks.check(account)`：

1. `GET /user` → `statusFromResponse`；
2. 结论是失效 / 封禁 / 权限不足 / 限流 → 换 `/user/repos?per_page=1` **复核一次**，复核成功就推翻；
3. 仍是「令牌已失效」→ 单飞续期 → 用新令牌重探 `/user`；
4. 续不了 → 查 `ApiEvidence`（同一 token 5 分钟内成功过就降级为「无法连接」）；
5. 写回账号状态。

| 响应 | 状态 | 用户该做什么 |
|---|---|---|
| 2xx | 正常 | — |
| 401（像 GitHub 的） | 令牌已失效 | 重新登录（续期成功的话用户不会被惊动） |
| 403 + `suspended` | 账号已被封禁 | 找 GitHub |
| 403 + `rate limit` / 429 | 触发限流 | 等 |
| 其余 403（像 GitHub 的） | **权限不足** | 补权限（缺 scope / 细粒度密钥没给权限 / SAML 强制）—— 重新登录未必有用 |
| 401 / 403 不像 GitHub 的、网络异常、5xx | 无法连接 | 查代理 / 网络 |

401/403 还要求响应「像 GitHub 的」：代理、门户、加速网关回的 401/403 说成「令牌已失效」是有害的误导。
`FORBIDDEN` 不触发续期 —— 续期换不出权限。

时机：启动后一次、网络跃迁（`NetworkWatch`）、进账号页（结论超过 5 分钟才自动重探）、手动点。

**证据**（`ApiEvidence`）：闸门在每次尝试成功时记一笔（记那次实际用的令牌），键是 host + token 的哈希，TTL 5 分钟。
只有真的带了令牌的调用才算 —— 走闸门的调用都由引擎发 `Authorization` 头，GitHub 对带坏令牌的请求一律回 401。git 操作在桥接层拿不到 host，不记。

**过期探针**：`HEAD https://host/` 读 `GitHub-Authentication-Token-Expiration`，只在探测失败时发，**只进日志**，不参与判定。

## 八、网页会话（Cookie）

仓库级「自定义通知」只有网页端有，OAuth token 到不了那里，所以另存一份 WebView 导出的 Cookie。

- **读路径也校验登录态**（`repo_embedded`）：带了 Cookie 却拿到未登录页面（`user-login` meta 为空）= 会话已失效，
  返回稳定码 `WEB_SESSION_EXPIRED`；没带 Cookie 的匿名访问不算失效；
- **写路径**（`post_form`）：同一判据 + 3xx（不跟随重定向）也算失效；
- 壳侧（`RepoActions`）拿到 `WEB_SESSION_EXPIRED` 就清掉过期 Cookie（连同 WebView 里的），判定改走 GraphQL，
  事件清单按未登录再取一次。

## 九、稳定码

| 码 | 来自 | 含义 |
|---|---|---|
| `HTTP_<status>` | 引擎 API 层 | GitHub 返回了非 2xx |
| `NETWORK` | 引擎 | 请求没发出去 / 没回来 |
| `AUTH_FAILED` | 引擎 git 层 | 401 / 凭据失效（libgit2 路径） |
| `AUTH_REFRESH_FAILED` | 引擎 OAuth | 续期失败（refresh token 过期 / 被撤销）→ 重新登录 |
| `WEB_SESSION_EXPIRED` | 引擎网页层 | 带了 Cookie 但页面没登录 |

认码只有一处（`:core-json` 的 `parseEngineErrorCode`）；渲染在 `:app` 的 `EngineError.kt`。**不要用文案猜**。

## 十、已知边界（未做）

- **真机验收未做**：Rust 改动（636 / 642）要装 CI 的 beta 包才验得到。
- 续期 POST 成功到落盘之间进程被杀 → 新 refresh token 丢了，只能重新登录。无法消除，只能减少次数（638 起按到期时间续）。
- `expires_at` 用设备时钟：时钟被校准会造成偏差，5 分钟窗口 + 被动自愈兜底。
- `getJsonWithMeta` 的信封 401 不带 body，没法验「像不像 GitHub」，只能按状态码认。
- git 操作不记成功证据（桥接层拿不到 host）。
- 仓库级凭据（`RepoCredentialStore`）不参与续期：它们不是账号会话。
- 过期探针只解释「为什么」，不参与判定；界面不会提前告诉用户「还有几天过期」。
- `core/src/auth/twofactor.rs` 仍没有调用方（不在那 7 条里，未动）。

## 十一、钉子

| 测试 | 钉住什么 |
|---|---|
| `AuthGateTest` | 什么算凭据被拒 / 续期重试一次 / 续不了原样交回 / 失败退避 / 旧令牌登记 / 源码钉子：带令牌的 native 调用不许绕过闸门、证据由闸门统一记 |
| `SingleFlightRefreshTest` | 并发 N 次只发一个请求 / 已被别人换新时零请求 / 不同账号互不阻塞 / 续期在途重新登录与删号 / 写回带绝对到期时刻 |
| `AccountRenewalTest` | `tokenChanged` / `planUpsert` 的快照闸门 / `swapToken` / `needsRenewal` / `stampExpiry` |
| `AccountStatusTest` | 401 才算失效 / 403 是权限不足 / 代理与门户的 401·403 算连不上 / 封禁与限流文案优先 |
| `AccountChecksTest` | 过期头解析与白话结论 / `isStale` |
| `ApiEvidenceTest` | TTL 与键的隔离 |
| `EngineErrorTest` / `EngineErrorCodeTest` | 每个已知码都有文案 / 未知码原样透出 |
| `core/src/api/web.rs` 的 `tests` | `user-login` 判据 / `WEB_SESSION_EXPIRED` 带稳定码 |
