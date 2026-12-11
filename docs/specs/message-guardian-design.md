# 消息守护（`MessageGuardian`）设计

> 真源实现：`app/src/main/java/com/branchbase/ui/notification/MessageGuardian.kt`；钉子 `MessageGuardianTest`。
> **抽取与端口口径见 [`messages-module-design.md`](messages-module-design.md)（2026-12-11 起草，未落地）** —— 本文的口径不变，模块化时原样承接。
> 起因：2026-12-07 用户提出「消息获取不稳定，得，单开一个守护模块」。定位材料（本机、不入库）：
> `.local-plan/MESSAGES-INSTABILITY-2026-12-07.md`。
> 479 起首页「待处理」的另两路（待我审查的 PR / 分配给我的议题）也接进同一个守护（见 §7）。

## 1. 它是什么、不是什么

**消息首屏取数的唯一入口**：首页「待处理」的通知那一路、消息页首屏 / 分页 / 「我参与的」、
底栏未读徽标（经 `NotifSnapshot`）都从这里取。479 起首页另两路搜索也走这里（§7）。

| 做 | 不做 |
|---|---|
| 取数口径（开关 / 窗口 / 单飞） | 不改 `NotifSnapshot` 的语义（本地已读 / 完成 / 撤销照旧走 `mutate`） |
| 401 → 按账号单飞续期 → **重试一次** | 不做无限重试；不碰 refresh token 的单飞实现（那是 `AccountRenewal`） |
| 回源失败用**过期缓存兜底** | 不发明新缓存层（仍是 `PageCache` / `SearchCacheManager` 的键与 TTL） |
| 每一种结局一行日志（tag `消息守护`） | **不做通用取数口**：除消息与首页那两路搜索外，其它取数路径（仓库页 / 搜索页 / 详情页…）一律不经过这里 |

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

479 起首页另两路（§7）**与通知那一路完全一致**：`staleOnFailure = true` —— 回前台 / 首帧 / **首页「重试」**
都允许过期兜底（首页宁可给旧数据，也不因为一次抖动把整块「待处理」打进失败态；同一个块里三路不许两种口径）。
**不兜底的只有消息页的手动刷新**（上一条）。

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

**凭据不全**（`host` / `token` 有一个为空）也是一种 `FAILED`：479 之前三个对外入口在这里早退时**一行日志都没有**，
现在统一走 `blankCredentials(host, token)` 判定并各记一行（只说「凭据不全」，**绝不记 token 本身**）。
钉子：`MessageGuardianTest` 的「凭据不全的早退也记一行日志」。

配套的两处小改动：

- 首页「重试」把 `force` 传下去（跳过开关 / 窗口 / 快照直奔回源），否则刚失败 5 秒内点重试只会再读一遍缓存；
- 首页的 `PageResumeEffect(sessionJson)` 把会话作为键：令牌续期 / 资料回写之后**自动重跑一轮**
  （此前没有这个键，续期成功后首页不会自己补回来）。

## 7. 首页另两路（479）

**待我审查的 PR / 分配给我的议题**与通知那一路同口径：401 → 按账号单飞续期 → 重试一次；
回源失败用过期缓存兜底；每轮一行日志（`待办取数 ▸ <查询串> ▸ <结局>`，同一个 tag `消息守护`）。

| 项 | 口径 |
|---|---|
| 入口 | `MessageGuardian.fetchSearch(context, host, token, query, key, type, force, staleOnFailure)`；核心 `fetchSearchWith`（与 `fetchWith` 共用同一个 `fetchCore`） |
| 缓存键 / 类型 | 不变：`PageCache.homeKey("review" / "assigned")` + `PageCache.TYPE_HOME`（5 分钟 TTL，未过期零请求） |
| 窗口 / 开关 | **不做**：这两路本来就有自己的 TTL，首页也不是「投机取数」 |
| 兜底 | `staleOnFailure = true`（**与通知那一路一致**）：回前台 / 首帧 / 首页「重试」都允许过期兜底；只有消息页手动刷新不兜底 |
| 「重试」 | `loadTodoCounts(force = true)` 把 `force` 同时给三路（否则 5 分钟 TTL 内点重试只是再读一遍缓存） |
| 回归面 | 只有这两路。`fetchWith` **没有**被提升成通用取数口，其它取数路径一行都不经过守护 |

钉子：`MessageGuardianTest` 的「首页另两路」那一组（新鲜缓存零请求 / 401 续期重试 / 只重试一次 /
兜底 / 「重试」仍兜底 / 显式不兜底 / PAT 续不了不重试）+ `HomeTodoGuardianWiringTest`（壳真的接上了、键与类型没变、
`force` 传下去、兜底口径与通知那一路一致）。

## 8. 已知缺口

1. ~~首页另两路没有 401 自愈与过期兜底~~ —— 479 已接上（§7）。
2. **消息页自身的失败态 / 过期兜底：479 做了代码级逐项走查并修了四处**（手动刷新失败无信号、
   缓存命中 / 兜底也记 `200`、分页失败被当成「到底」、三个加载指示器遇异常不复位），
   钉子 `NotificationFailureStateTest`；**真机仍未验**。
3. **「我参与的」失败与「还没拉过」不可区分**（都落回客户端近似口径）：近似口径不会漏掉 @我 / 指派给我 /
   我发起的，代价可控；要做成失败态得给这一栏加新的界面状态，本单不扩。
4. **第二轮取数的触发源**在旧日志里不可见（`PageResumeEffect` 无 session 键时不会因续期重启）；
   478 起会话变化会重跑，但「谁触发的这一轮」仍未单独记日志。
5. **479 全部未真机验**：计费网络下两路搜索的 401 自愈 / 兜底是否如预期、`待办取数` 日志、
   消息页手动刷新失败的提示与分页失败后 footer 仍在。
