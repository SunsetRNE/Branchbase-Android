# 消息守护（`MessageGuardian`）设计

> 真源实现：`app/src/main/java/com/branchbase/ui/notification/MessageGuardian.kt`；钉子 `MessageGuardianTest`。
> 起因：2026-12-07 用户提出「消息获取不稳定，得，单开一个守护模块」。定位材料（本机、不入库）：
> `.local-plan/MESSAGES-INSTABILITY-2026-12-07.md`。

## 1. 它是什么、不是什么

**消息首屏取数的唯一入口**：首页「待处理」的通知那一路、消息页首屏 / 分页 / 「我参与的」、
底栏未读徽标（经 `NotifSnapshot`）都从这里取。

| 做 | 不做 |
|---|---|
| 取数口径（开关 / 窗口 / 单飞） | 不改 `NotifSnapshot` 的语义（本地已读 / 完成 / 撤销照旧走 `mutate`） |
| 401 → 按账号单飞续期 → **重试一次** | 不做无限重试；不碰 refresh token 的单飞实现（那是 `AccountRenewal`） |
| 回源失败用**过期缓存兜底** | 不发明新缓存层（仍是 `PageCache` / `SearchCacheManager` 的键与 TTL） |
| 每一种结局一行日志（tag `消息守护`） | 不管首页另两路（待我审查 / 分配给我）—— 见 §7 |

## 2. 取数口径（用户 2026-12-07 裁决）

**首页那一路：只看「预加载」开关，不再看计费标记。**

旧口径是 `planPrefetch(AppStart).notifications = userOptIn && !metered`。真机上这台设备的默认网络是
**VPN + 计费**（`NetworkWatch` 基线日志「VPN(handle=…，计费)」），于是首页通知一路**永不取数** ——
连 L2 里新鲜的缓存都不读，只能吃进程内存快照，冷启动必空；而且跳过时**一行日志都没有**。

代价与收益：一次约 50 条 JSON 的请求，换「首页不再装作没有通知」。开关关掉时仍然一个请求都不发
（只读缓存）。判定是纯函数 `MessageGuardian.speculativeAllowed(userOptIn)`；
`PrefetchPlan.notifications` 已随之删除（不再有没人读的字段）。

## 3. 窗口与退避

| 上一轮 | 窗口 | 说明 |
|---|---|---|
| 成功 | 45s（`DEDUPE_WINDOW_MS`） | 与旧实现一致：快照 TTL 2 分钟，窗口更短是为了「手动刷新后快速回首页」也能更新 |
| 失败 | **5s**（`FAIL_BACKOFF_MS`） | 旧实现把窗口记在**发起**时刻，失败那次也占满 45s —— 一次抖动让首页 45 秒怎么刷都「取不到」 |

单飞（`inFlight`）不动：真的还在跑的那一批不该被叠上第二批。
网络跃迁时 `NetworkWatch` 调 `MessageGuardian.forgetDedupe()` 清窗口（见 `reachability-design.md` §三）。
判定是纯函数 `MessageGuardian.gateOf(nowMs, lastAtMs, lastOk, inFlight)`。

## 4. 401 自愈

GitHub App 的 user access token **8 小时**过期；而且用 refresh token 换新时，**旧 access token 同时失效**
（[GitHub 文档](https://docs.github.com/en/apps/creating-github-apps/authenticating-with-a-github-app/refreshing-user-access-tokens)）。
本 App 每次冷启动都会无条件续期（`LoginViewModel.init` → `AccountRenewal.renew`），
所以「用旧令牌在飞的请求」撞 401 是**常态**，而不是异常：

- 旧实现：只有 `/user` 健康检查会自愈，数据路径把 `ERROR:HTTP_401…` 收敛成 null 就完了；
- 现在：`fetchWith` 遇 401（状态码由 `:core-json` 的 `engineErrorStatus` 解析）→
  `IO.renew(seenToken)` 按账号单飞续期 → **用新令牌重试一次**。
  账号表里已经是另一枚令牌时直接用它（不再消耗一次性的 refresh token）；
  续不回来（PAT / 失败）就**不重试**，如实落 `FAILED` 并带上状态码。

## 5. 兜底

回源失败时用**过期缓存**（`SearchCacheManager.getStale`）兜底，结局记 `STALE_FALLBACK` 并带上失败状态码。

- 首页那一路永远允许兜底（首页宁可给旧数据，也不因为一次抖动把整块打进失败态）；
- 消息页**手动刷新**（下拉）不兜底 —— 用户明确要求「真的回源」，静默给旧数据等于骗人；
- 兜底**不写缓存**（否则过期数据会被续命）。

首页另两路（`loadSearchTodo`）仍只吃新鲜缓存、失败不用过期数据 —— 见 §7。

## 6. 结局与日志

每轮取数恰好落进 `MessageGuardian.Source` 之一，**每一种都有一行日志**（tag `消息守护`，登记在 `LOG_ANCHORS`）：

| Source | 含义 | 首页「待处理」怎么算 |
|---|---|---|
| `SNAPSHOT` | 进程内快照还新鲜，零请求 | 有数据 |
| `FRESH_CACHE` | 缓存未过期，零请求 | 有数据 |
| `NETWORK` | 回源成功 | 有数据（可能是明确的 0 条） |
| `RETRY_AFTER_RENEW` | 401 → 续期 → 重试成功 | 有数据 |
| `STALE_FALLBACK` | 回源失败，用过期缓存兜底 | 有数据 |
| `SKIPPED_SWITCH_OFF` / `SKIPPED_WINDOW` / `SKIPPED_INFLIGHT` | 没发请求，只读缓存且没有可用的 | **没取到**（`null`） |
| `FAILED` | 什么都没拿到 | **没取到**（`null`） |

`Source.authoritative` 就是「这一轮拿到了一份可下结论的数据」。首页据此区分
**明确为空**与**没取到** —— 477 起的四态（`TodoState.todoStateOf`）建立在这个区分上，失败不许冒充空态。

配套的两处小改动：

- 首页「重试」把 `force` 传下去（跳过开关 / 窗口 / 快照直奔回源），否则刚失败 5 秒内点重试只会再读一遍缓存；
- 首页的 `PageResumeEffect(sessionJson)` 把会话作为键：令牌续期 / 资料回写之后**自动重跑一轮**
  （此前没有这个键，续期成功后首页不会自己补回来）。

## 7. 已知缺口（下一单的候选）

1. **首页另两路（待我审查 / 分配给我）没有 401 自愈与过期兜底**：`HomeScreen.loadSearchTodo` 仍只调
   `PageCache.refresh`（新鲜命中或回源，失败即 null）。令牌过期窗口内冷启动，这两路会 401 → 整块失败态，
   要等用户点「重试」或 `sessionJson` 变化触发重跑。是否把 `fetchWith` 提升成通用取数口（所有路径共享）
   —— 触及全部取数路径的回归面，**需要单独裁决**。
2. **消息页自身的失败态 / 过期兜底未逐项真机走查**（代码读过）。
3. **第二轮取数的触发源**在旧日志里不可见（`PageResumeEffect` 无 session 键时不会因续期重启）；
   478 起会话变化会重跑，但「谁触发的这一轮」仍未单独记日志。
