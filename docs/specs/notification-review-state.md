# 消息页「我的评审」状态轴（设计 + 落地阶段）

> 起因：用户指出「待我审批」不是一种状态，而是至少 8 种说法（首次待审 / 人工未审批 /
> 人工审批未通过 / 通过 / 已打回 / 审批内容已关闭 / CI 合格 / CI 未合格 …）。
> 这份文档定义它们分别属于哪条轴、怎么派生一个「我的下一步」，以及分几期落地。

## 一、为什么不能做成一个枚举

那 8 种说法不是同维度的值：

| 说法 | 真正属于 |
|---|---|
| 首次待审 / 人工未审批 | **我的评审**轴（我被请求 + 我还没提交结论）|
| 人工审批通过 / 未通过 / 已打回 | **我的评审**轴（`APPROVED` / `CHANGES_REQUESTED`）|
| 审批内容已关闭 | **生命周期**轴（`MERGED` / `CLOSED`）|
| CI 检查合格 / 未合格 | **CI** 轴（与审批正交，不参与派生）|
| （草稿 / 已合并） | **生命周期**轴 |
| （整体结论：待审 / 已批准 / 有打回） | **整体结论**轴（`reviewDecision`，别人的结论）|

做成一个 8 值枚举会得到 `4 生命周期 × 3 CI × 5 我的评审` 个互斥分支，且无法回答
「谁打回的」「我批过没有」「CI 算不算审批」。

## 二、四条轴 + 一个派生

数据全部来自**一条** GraphQL 批量查询（`repository(owner,name).pullRequest(number)`），
每个 PR 约 2 点（节点 + `commits(last:1)`）；每批 20 个别名，50 行首屏 = 3 个请求。

| 字段 | 来源 |
|---|---|
| `state` / `isDraft` | `state` `isDraft` |
| `ci` | `statusCheckRollup.state`（`ERROR` → FAILURE，`EXPECTED` → PENDING）|
| `myReview` / `myReviewAtMs` | `viewerLatestReview { state submittedAt }` |
| `lastCommitAtMs` | `commits(last:1) { nodes { commit { committedDate } } }` |
| `reviewDecision` | `reviewDecision` |
| `requestedOfMe` | `reviewRequests(first:20) { nodes { requestedReviewer { ... on User { login } } } }` |
| `labels` / `milestone` | `labels(first:20)` / `milestone` |

派生 `NotifReviewStage` 的**优先级即产品决策**（实现在
`ui/notification/NotifReviewState.kt`，钉子 `NotificationReviewStateTest`）：

1. 无富化结果 → `UNKNOWN`（**绝不等同于「没有待办」**）
2. `MERGED` / `CLOSED` → `CLOSED`（移出待办）
3. `isDraft` → `DRAFT`（在等作者）
4. 我打回 + 作者已推新提交 → `WAITING_ME_AGAIN`
5. 我打回 → `AWAITING_AUTHOR`
6. 我批准 + 作者已推新提交 → `WAITING_ME_AGAIN`（审批过期）
7. 我批准 → `APPROVED_BY_ME`
8. 我被请求且还没有结论 → `WAITING_ME`
9. 其余 → `UNKNOWN`

`staleAfterPush` 留 **1 秒**余量：`submittedAt` / `committedDate` 都是秒级 ISO，
同一次操作里可能相等甚至轻微倒挂，严格大于会把「刚审完」误判成过期。

**CI 不参与派生**：它是并列信息，只用于排序（绿先审）与角标（`待我审批 · CI✓`）。
若把 CI 也塞进状态，就会出现「CI 合格但没人审」被归成一种状态这种读不通的组合。

## 三、三态计数（最容易踩的坑）

富化是异步的：`0` 必须能区分「确实没有」和「还没核对完」。所以计数只暴露
`known` / `total` / `byStage`，并给 `complete`（`known == total`）；UI 在 `complete` 之前
显示 `—` 或 `3/50`，**不允许顺手显示 0**。否则就是又一次「加载更多」式的空承诺。

## 四、落地阶段

| 阶段 | 内容 | 状态 |
|---|---|---|
| **P1** | `NotifReviewStage` 纯函数 + `NotifPrMeta` + 批量查询构造/解析 + 三态计数 + 单测（**不接 UI、不发请求**）| ✅ 已完成 |
| **P2** | 接线：滚动时为当前屏做富化（批量 + 缓存 + 并发 1~2）、关注点拆成「待我审批 / 等作者改」、行内复合徽标、排序权重 | 待做 |
| **P3** | label / 里程碑筛选（与 P2 同一条查询，边际成本≈0） | 待做 |
| **P4** | 「有未解决讨论」（另一条 `reviewThreads` connection，成本是 P2 的 3~5 倍，TTL 5 分钟） | 待做 |
| 不做 | 按 label / 里程碑的**分组布局** | 要动 `NotifLayout` 体系，收益低 |

## 五、降级与边界

- **GHE / 无 GraphQL / 被限流**：整条轴保持 `UNKNOWN`，UI 只保留 reason 近似（「待我处理」），
  **不猜**；企业版用户看不到这两个新关注点，而不是看到错误的「0 待审」。
- 团队 reviewer（`requestedReviewer` 不是 User）拿不到 login → 按「不在等我」处理（宁可漏一个）。
- GitHub 没有「审批超时」概念；`mergeStateStatus: BEHIND` 是分支落后，不是审批问题。
- 多个 reviewer 时「谁还没审」只能看到 `reviewRequests` 前 20 个（通知场景够用）。
