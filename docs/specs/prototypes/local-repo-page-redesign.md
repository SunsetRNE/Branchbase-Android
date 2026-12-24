# 本地仓库 · 仓库操作页 · 设计说明

> 草图：[`design/local-repo-page-redesign/index.html`](../../../design/local-repo-page-redesign/index.html)
> （四屏：有待办 / 全部干净 / 边界态 / 深色）。2026-12-24 用户拍板，代码已落地。

## 一、怎么打开 / 能点什么

设置 → 本地仓库 → 点一行 → **仓库操作页**（`LocalPage.Repo`）。

- 顶栏：返回卡 + 标题卡（`owner/repo`，单行）+ 右上 ⋮（「刷新头像」）。
- 状态卡：头像 + 状态标签 + 分支胶囊 → 上游。
- 操作（4 行）：更新 / 推送 / 提交 / 撤销，右列是实时数字。
- 分支（2 行）：本地分支 / 上游。
- 「团队开发推荐」卡（固定在操作区下面）→ 看「分支」这张卡。
- 危险区：删除本地副本（未推送时升级确认）。

## 二、原来长什么样

点一行弹出一张贴底弹窗（`LocalRepoActionSheet`）：状态头 + 三枚 9sp 标签 + 推荐卡 +
「进入 Git 工作台」实心按钮 + 2×2 动作格 + 删除格 + 分支 / 上游两行。

## 三、裁决（2026-12-24，口头）

1. 抽屉 → 独立页面，按**分支管理页**的版式重绘（浮层行卡 + `TintChip` + 区块头）。
2. **「进入 Git 工作台」砍掉**：工作台在混合侧边轨道里（`SideRailHost`：482 起 Git 宿主并入
   翻译宿主那同一条侧栏），不是独立目的地。
3. **子页做完回调用它的那个页面**：不写死回列表。
4. **头像刷新挪进顶栏 ⋮**；「头像已缓存」标签去掉。
5. **推荐卡固定放在操作区下面**（不按分支显示 / 隐藏）。
6. 状态**不用「·」把多个事实连成一行**（用户原话：「丑在他们用「 · 」连接」）：
   每个事实一枚标签 / 右列一个数。

## 四、版面

| 区块 | 规格 |
|---|---|
| 顶栏 | `SubPageScaffold`（包 `PageHeaderScaffold`）：返回小卡 + 标题小卡（单行全名，32dp 高） |
| 状态卡 | 头像 40dp；标签 22dp 高 / 11sp，待办 = 警示色 12% 底 + `WarningTextStrong`，干净 = 成功色；数字加粗；第二行 = 分支胶囊 + 箭头 + 上游名 |
| 行卡 | `FloatingCardButton` + `cardSurface()`：左右 16dp、上下 2dp，`heightIn(min = 44.dp)`；`TintChip` 26 / 7 / 14；标题 12.5sp Bold，副文 10.5sp Tertiary；右列 10.5sp（有待办用 `WarningTextStrong`） |
| 区块头 | 11.5sp Bold，不占卡、不染色（照 `BranchSectionHead`） |
| 撤销 | `hasParent == false`（第一个提交）时置灰并写「没有可撤销的提交」——`reset --soft HEAD~1` 必然失败，不等引擎报错 |

状态标签与右列的顺序同下面四行（更新 → 推送 → 提交）。

## 五、机制

- **路由**：`LocalPage` 多一条 `Repo(name)`；列表行 `openPage(LocalPage.Repo(name))`。
- **返回栈**：`pages`（`mutableStateListOf`）栈顶即当前页；`openPage` 压栈、`goBack` 弹栈顶。
  子页的 `onBack` / 做完都走 `goBack()`。提交流程的两步（暂存 + 身份）做完一起退。
  删除后仓库没了：整个栈退到列表。
- **状态刷新**：`LaunchedEffect(page, repoReloadKey)` 读一次 `gitStatus` + 当前分支的上游名；
  从子页回到操作页（`page` 变）会重读，页内动作（拉取 / 推送）完成后 `repoReloadKey++`。
  `repoStatusName` 记着这份状态属于谁：换仓库时旧状态一帧都不许露出来。
- **删掉的**：`LocalRepoActionSheet`（`SheetScrim` 留着，知识卡 / 选择仓库 / 删除确认还在用）、
  `enterRepo`、`LocalRepoScreen` 的 `onOpenInApp` 参数、文案键 `action_open_workbench` /
  `label_upstream_value` / `label_avatar_cached_badge`。

## 六、落地清单

- `ui/profile/LocalRepoUi.kt`：`LocalRepoPage` + 状态卡 / 标签 / 区块头 / 行卡；`RecommendationTip` 加 `dense` 档。
- `ui/profile/SubPageScreens.kt`：路由、返回栈、状态读取、外层 Box 里「列表 ⇄ 操作页」。
- `ui/profile/ProfileScreen.kt`：调用点去掉 `onOpenInApp`。
- 十份 `strings.xml` + `tools/i18n/strings.tsv`：新增 `label_nothing_to_push` / `label_upstream_tracking` /
  `label_already_up_to_date` / `label_no_changes` / `label_nothing_to_undo`，删三个旧键。
  「操作」「分支」「危险操作区」沿用既有键。
- 钉子：`LocalRepoPageWiringTest`（新）；`GitWorkbenchWiringTest` 两条改成钉「入口已砍」；
  `SystemBarInsetsTest` 登记 `LocalRepoUi.kt`。

## 七、刻意不动的地方

- 列表行右侧的 ⋮（与整卡同一个目标）去留未决，原样保留。
- `ProfileScreen` 的 `onOpenRepoDeepLink` 参数（主界面 / 首页还在用）。
- `RepoDeepLink.openGitPanel` 的深链接链路（`GitRailHost` / `RepositoryScreen`）。
- App 其它地方现存的「·」连接（列表卡「owner · 状态 · 时间」等）。
- 「头像已缓存 · N 分钟前校验」在选择仓库弹窗里还在（另一个键 `label_avatar_cached`）。
