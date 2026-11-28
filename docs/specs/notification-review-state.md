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
| **P2** | 接线：可见行富化（批量 + 内存缓存 TTL 90s + 失败退避 5 分钟）、关注点新增「待我审批」、行内评审徽标 | ✅ 已完成 |
| **P3** | label / 里程碑筛选（与 P2 同一条查询，边际成本≈0）、「等我审批优先」排序 | ✅ 已完成 |
| **P4** | 「未解决讨论」（`reviewThreads`，按需扫描 + TTL 5 分钟 + 失败退避 10 分钟） | ✅ 已完成 |
| 不做 | 按 label / 里程碑的**分组布局** | 要动 `NotifLayout` 体系，收益低 |

## 四·二、P2 落地细节（本版）

- **触发**：`listRows.map { it.id }` 变化即触发（滚动 / 筛选 / 刷新都会变）；换账号先
  `NotifPrMetaStore.clear()` —— store 是进程内单例、不带账号维度，不清会把 A 号的状态挂到 B 号。
- **只拉 PR**：`prRefsOf()` 只挑 `subjectType == "PullRequest"` 且拿得到 `targetNumber` 的行
  （Issue / CI / Release 没有评审轴）。
- **缓存**：`NotifPrMetaStore` 内存态，TTL 90 秒；**失败退避 5 分钟**（否则一次限流会让整页
  每帧重打）。解析放 `Dispatchers.Default`，滚动中不在主线程解析 JSON。
- **关注点**：「待我审批」= `stageOf(meta).waitingOnMe`（首次 + 复审都算），并**不退回**
  `reason == review_requested` 的近似；原来的「我创建的」下线（它已接近「参与」，是最弱的一项）。
- **计数三态**：`reviewCountKnown`（该口径下 PR 行全部拿到 meta）为 false 时，chip **不显示数字**。
- **行内徽标**：只显示「我的下一步」（待审批 / 待复审 / 等作者），整体结论 `reviewDecision`
  不上行 —— 一行里出现两个审批词会分不清是谁的结论。

## 四·三、P3 落地细节

- **排序**：新增 `NotifSort.REVIEW_FIRST`（等我审批优先）—— 组内仍按时间倒序；
  没有 meta 的行排在后面而**不是被藏起来**（未核对 ≠ 不需要处理）。
- **标签 / 里程碑筛选**：候选值取自**当前已富化的 PR**（标签按出现次数取前 12、里程碑前 8）；
  没有富化到 PR 时整段不出现，而不是给一排点了必然空的标签。
- **会话级状态**：这两维**不进** `NotifFilterStore`。候选集是随页面滚动的动态集合，
  持久化它会在下次进来时指向一个还没核对到的标签 —— 列表空得像坏了，而用户什么都没做。
- 与「分类计数」的关系：标签 / 里程碑也参与 `countOf`，所以勾上之后分类上的数字会同步变，
  不会出现「全部 12」但只显示 3 行。

## 四·四、P4 落地细节（未解决讨论）

- **查询**：`prThreadsQuery` 只取 `nodes { isResolved }` 与 `pageInfo { hasNextPage }`（不取正文），
  每页 50 个 thread、每批 10 个 PR —— 成本约为评审那条的 3~5 倍，所以批更小、页更小。
- **按需**：只有用户选中「未解决讨论」关注点才扫描；否则一次请求都不发。
  结果是 `NotifThreadScan(unresolved, truncated, fetchedAtMs)`，TTL 5 分钟、失败退避 10 分钟。
- **下界标记**：`hasNextPage = true` 时未解决数是**首页内的下界**，行内徽标显示「未解决 3+」而不是确数。
- **未知 ≠ 0**：没扫过的行不匹配；计数在扫完前不显示数字；空列表显示「正在核对未解决讨论…」
  而不是「没有匹配」——这是这个功能最不该撒的谎。
- **计数可信集合**：抽屉参数从 `reviewCountKnown: Boolean` 改成 `countsKnown: Set<NotifFocus>`，
  以后再加需要异步核对的维度不用再改签名。

## 五、降级与边界

- **GHE / 无 GraphQL / 被限流**：整条轴保持 `UNKNOWN`，UI 只保留 reason 近似（「待我处理」），
  **不猜**；企业版用户看不到这两个新关注点，而不是看到错误的「0 待审」。
- 团队 reviewer（`requestedReviewer` 不是 User）拿不到 login → 按「不在等我」处理（宁可漏一个）。
- GitHub 没有「审批超时」概念；`mergeStateStatus: BEHIND` 是分支落后，不是审批问题。
- 多个 reviewer 时「谁还没审」只能看到 `reviewRequests` 前 20 个（通知场景够用）。

## 六、后续可选优化（暂存，未排期）

按「收益 / 成本」粗排，先记着，不做：

1. **富化缓存落盘**：现在 `NotifPrMetaStore` 是进程内内存态，冷启动要重拉 3 个请求。
   落盘要额外处理「按账号分桶 + 过期」，收益是每次都省 3 个请求。
2. **「待我审批」预设视图**：保存视图里加一个内置项（不占用户的自定义槽位），
   让新用户也能一键到待办队列。
3. **排序权重细化**：现在「等我审批优先」只有「是/否」两组；可以再按「CI 绿先审」
   与「等待时长」排序。需要把 `statusCheckRollup` 的细节（检查名 / 失败数）也取回来。
4. **「等作者改」成为关注点**：`AWAITING_AUTHOR` 已有判定，但没做成 chip ——
   再多一项抽屉就三行了，等确认用户真的会点。
5. **label / 里程碑持久化**：需要先解决「候选集是动态的」问题（例如存筛选值 + 二次进入时
   只显示能对上的那些，而不是把整段藏起来）。
6. **按 label / 里程碑分组布局**：要动 `NotifLayout` 体系（新增分组头 + 计数 + 区间选择），
   成本高、收益未证。
7. **未解决讨论的增量刷新**：现在整页 5 分钟 TTL 重扫；可以只对「用户停留最久的几条」重扫。
8. **GHE 无 GraphQL 的 REST 降级**：逐个 PR 查 REST（慢，只对可见的 10 行做），
   或直接隐藏需要富化的两个关注点 —— 目前是后者（整轴 UNKNOWN，不猜）。
