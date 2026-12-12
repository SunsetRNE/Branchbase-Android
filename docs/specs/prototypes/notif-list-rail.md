<!-- 入库副本：正文与 design/notif-list-rail/ 同批维护；按 design/README.md 的约定，正文只写在这里。 -->
> **来源**：原型本体 [`design/notif-list-rail/index.html`](../../../design/notif-list-rail/index.html)（HTML / CSS / JS 全在一个文件里，无外部依赖，双击即开）；拍板记录 [`design/notif-list-rail/direction-approved.md`](../../../design/notif-list-rail/direction-approved.md)；逐轮修正 [`design/notif-list-rail/polish-log.md`](../../../design/notif-list-rail/polish-log.md)。
> **为什么正文放这儿**：原型是一次性草图；**裁决、规格与落地位置**是跨时间有效的结论。
> **维护**：改原型时把这份一并更新，别让两边分叉；落地之后代码才是真源，原型只作历史对照。
> **状态**：**已落地（2.1.2 / versionCode 505；507 补上「过往 Issue」与「存为待办任务」）**。代码是真源：`ui/notification/NotifListRail.kt`（轨道）、`NotificationPanel.kt` 的 `NotifFilterDrawer`（三段抽屉）、`NotificationPresentation.kt` 的 `NotifList` / `matchesList`（列表判定）、`NotifFilterStore.kt` 的 `SavedTask`（待办任务）。

# 消息页筛选重设计：顶栏扩展常驻槽 + 三段抽屉 · 设计说明

## 一、裁决（2026-12-11，用户拍板）

① 抽屉四段（分类 / 类型 / 视图模式 / 更多）合成一个抽屉，**砍掉分段控件**：上段分类、下段参数，一屏看全。
② 排序与分组算「**呈现**」（不是筛选），单列在分隔线之后。
③ 顶栏在筛选图标旁加「**扩展常驻槽**」轨道按钮：点它向左展开一排列表图标（靠右、自适应宽度）；点某个图标即应用该列表，其余收起、只留它；再点轨道按钮才再展开。
④ 轨道列表是**提前预设的一套口径**，抽屉是用户手动选的参数，两者不同：列表判定 ∧ 分类 ∧ 参数 同时成立；列表不写任何抽屉状态。
⑤ 放不下时**横向滚动 + 渐隐**（手机 / 折叠 / 平板 / 三折叠的顶栏空位差很多）。
⑥ 不做三套原型，只做符合当前需求的最佳一版（`design/notif-filter-rail/` 那版侧轨方案已被用户判「作废」，留作历史对照）。
⑦ 「过往 Issue」与「存为视图」两个入口也上轨道（2026-12-11 第二轮）：「存为视图」改叫**存为待办任务** —— 抽屉右上角的书签按钮把当前手动参数存成任务，轨道上是名字首字的文字牌，长按出「改名 / 删除」；「过往 Issue」应用后主列表直接列出归档的 Issue / PR（点行进详情、行内可恢复未读），此时抽屉的分类与参数不参与。

## 二、规格

### 2.1 轨道（`NotifListRail`）

| 项 | 口径 |
|---|---|
| 位置 | `PageHeaderCards` 的 `center` 槽；轨道按钮钉在右端、**紧贴筛选图标**，不参与滚动 |
| 排布 | 图标在按钮左边、靠右排；预设列表从右往左按枚举序（所有 PR 列表紧贴按钮），之后是「过往 Issue」，最左是待办任务；放不下向左溢出 |
| 尺寸 | 每枚 34dp 命中区 / 22dp 图标牌（7dp 圆角）/ 13dp 图标 —— 与筛选 / 刷新 / 已读同一档，整排 34dp 一格；待办任务的牌里是名字首字（12sp 加粗） |
| 提示 | 预设列表长按出名字（`HintTooltip`）；待办任务长按出「改名 / 删除」菜单（菜单第一行是任务名）；点击做动作 |
| 轨道按钮 | `Filled.Dashboard`；展开时 `EMPHASIS`，收起 `NEUTRAL_SUBTLE` |
| 应用态 | 该图标 24% 底 + 1.5dp 描边；其余收起；预设列表与待办任务互斥（应用任务会取消预设列表） |
| 动效 | 展开 / 收起 200ms、淡入淡出 160ms（过 `MotionRuntime.duration`） |
| 溢出 | 横向滚动，初始停在最右；两端 32dp 渐隐，滚到头的那端不渐隐 |

状态机：闲置（只有按钮）→ 点按钮（全部露出）→ 点某个图标（应用它、其余收起）→ 再点按钮（全部露出，已应用的描边）→ 再点已应用的那枚（取消）。

三个列表（`NotifList`，各自带判定）：

| 列表 | 判定 | 图标 / 色 |
|---|---|---|
| 所有 PR 列表（versionCode 526 起由「PR 列表」改名） | `subjectType == "PullRequest"` | `Filled.Merge` / `ACCENT` |
| 订阅通知 | `reason == "subscribed"` | `Filled.Notifications` / `NEUTRAL` |
| 被分派给我的议题（versionCode 528 起） | 另一套数据源：搜索 `assignee:@me type:issue state:open`（现在还指派给我、且没关闭的 Issue，按 `updated_at` 倒序）。505–527 是收件箱判定 `reason == "assign" && subjectType == "Issue"`，528 改掉 —— 通知只记「谁在什么时候指派过我」，自己指派给自己的没有通知、thread 被标 done 或翻出已加载的那几页之后也没有，列表会显示「没有」而 GitHub 上明明挂着几条 | `Filled.PersonAdd` / `WARNING` |
| 过往 Issue | 另一套数据源：本地归档里处理过的 Issue / PR（见 §2.3） | `Filled.Archive` / `NEUTRAL` |
| 待我审查 PR（versionCode 523 起） | `subjectType == "PullRequest"` ∧ `stageOf(meta).waitingOnMe`（依赖评审富化；没核对到的行不匹配，空态显示「正在核对」） | `Filled.RateReview` / `SUCCESS` |
| 过往 PR（versionCode 524 起） | 另一套数据源：搜索 `involves:@me type:pr is:closed`（我参与过、已关闭 / 已合并的 PR，按 `updated_at` 倒序） | `AutoMirrored.Filled.CallMerge` / `DONE` |
| 过往历史 Issue（versionCode 525 起） | 另一套数据源：搜索 `involves:@me type:issue`（我创建 / 被指派 / 被提及 / 我评论过的 Issue，不设状态限定） | `Filled.Adjust` / `ACCENT` |

### 2.2 抽屉（`NotifFilterDrawer`）

- 标题「筛选与视图」，右上「重置」+「完成」；搜索卡在最上。
- 右上角最左是**书签按钮**（「存为待办任务」）：点开在搜索卡下面展开一行命名框（预填当前口径，如「全部 · 待我处理」），保存 / 取消；空名字不关这一行并提示，同名覆盖。
- **上段 · 分类**：四颗单选胶囊（名称 + 计数），**必须始终一行**。抽屉内容宽 ≥ 350dp 用 18dp 图标牌 + 12sp 名称 + 10sp 计数的紧凑档；更窄（360dp 一类屏）去掉图标牌，只留名称 + 计数。
- **下段 · 参数**：每维一行 = 42dp 行首词（11sp 加粗三级灰）+ 8dp + 铺开的方块标签（6dp 间距）。顺序：关注点、类型、标签（有候选才出现）、里程碑（有候选才出现）、时间。
- **呈现**：1dp 分隔线（`Primer.Gray200`）之后是排序、分组；选中态走中性强调色（`Gray900` 底 + `OnEmphasis` 字），不占主色。
- 行距 10dp，同一行折行 6dp；抽屉正文最高到 `屏幕高 − 206dp`，再高在段内滚动。
- 抽屉**不显示**应用中的列表 / 任务；「重置」只清手动参数，不动它们；筛选角标把轨道上应用的那一枚算一维。

### 2.3 判定与计数

- 管线：`notifCategoryBase` → `matchesFilters`（列表 ∧ 关注点 ∧ 标签 ∧ 里程碑 ∧ 类型 ∧ 时间）→ 排序 → 折叠；分类 / 关注点 / 类型三个计数走**同一个**判定。
- 类型计数**不套用类型自己**（与关注点计数同口径：否则勾了 PR 后其余类型全变 0）。
- 应用中的列表按账号持久化（`NotifFilterStore.State.list`），与其它几维同一桶。
- **待办任务** = 一套手动参数的快照（分类 / 关注点 / 类型 / 标签 / 里程碑 / 时间 / 排序），按账号存（沿用旧「保存视图」的键 `notif_views:<账号>`，已存的视图会变成任务）；应用它就是把这几维换过去并取消预设列表，再点一次取消应用（参数留在原样）。应用中的任务名随账号持久化（`State.task`），任务被删后回落成「没有应用」。
- **过往 Issue** 是另一套数据源：主列表换成 `NotifArchive` 里 `Issue` / `PullRequest` 的条目（按时间倒序），行上只有「打开」与「恢复未读」；`matchesList` 对它恒真，普通管线（计数等旁路）照常算。
- **被分派给我的议题**（versionCode 528 起）与「过往 PR」「过往历史 Issue」同属搜索源：取数、缓存键、三态与行都沿用 524 的那一套，`matchesList` 恒真，抽屉的分类与参数不参与。

## 三、落地位置

| 东西 | 在哪 |
|---|---|
| 轨道 | `app/src/main/java/com/branchbase/ui/notification/NotifListRail.kt`（新增） |
| 列表与判定 | `NotificationPresentation.kt` 的 `NotifList` / `matchesList`（新增） |
| 管线、计数、状态、顶栏接线 | `NotificationScreen.kt`（`matchesFilters` / `matchesFiltersExceptType` / `matchesTypeAndTime` 加 `list` 参数） |
| 三段抽屉 | `NotificationPanel.kt` 的 `NotifFilterDrawer`（重写；`CardSegments`、存为视图、过往 Issue 的界面删除，底层存储未动） |
| 持久化 | `NotifFilterStore.kt` 的 `State.list` / `State.task`；待办任务 `SavedTask` / `tasks` / `saveTasks`（`SavedView` 改名并补上标签 / 里程碑两维） |
| 过往 Issue 行 / 恢复未读 | `NotificationScreen.kt` 的 `pastIssueRows` / `PastIssueRow` / `restoreFromArchive` |
| 富化的底（不跟着依赖富化的轴收窄） | `NotificationScreen.kt` 的 `matchesEnrichBase` / `enrichRowsState` |
| 搜索源列表的取数与解析 | `NotifFilters.kt` 的 `NotifListSource` / `searchQuery`、`NotifSearchItems.kt` 的 `parseSearchItems`、`MessageKeys.searchListKey` |
| 首页跳进某个轨道列表 | `NotifListRequest.kt` + `MainScreen.kt` 的 `openNotifList` + 壳薄封装 `NotificationScreenShell.kt` |
| 任务改名弹窗 | `NotificationScreen.kt`（系统 `AlertDialog`；`ImeInsetsTest` 把它归到 `SYSTEM_DIALOG_FILES`） |
| 文案 | `strings.xml` / `values-en/strings.xml` / `tools/i18n/strings.tsv` 各 8 条；轨道上那一枚的名字沿用 `label_past_issues`（中文由「过往讨论」改成「过往 Issue」，与 `strings.tsv` 里那一行一致） |
| 钉子 | `NotificationListTest`（505 新增 5 条，507 加 1 条）；`NotificationVirtualizedListTest` 的判定字面量改 1 行；`BranchbaseIconsInventoryTest` 506 删 `Filled.Bookmark`、507 随它重新被引用回到 116 个；`ImeInsetsTest` 输入框文件清单 507 加 `NotificationScreen.kt`；`NotifListRailFadeTest`（507 新增 3 条：渐隐在滚动外面 / 两端端点色 / 与侧轨同一套） |

`PageHeaderCards` 的 `PageHeaderGap`（8dp）由私有改为公开：轨道按钮要补上中间槽与右侧动作之间这一段，才与同一排其它图标等距。

## 四、真机复验（360×792dp，4px = 1dp）

### 505 轮（debug 包 `2.1.2-20261211-1757-7d9bb8a-Beta`）

- 顶栏整排图标牌之间都是 **12dp**（34dp 一格），收起 / 展开 / 应用后三种状态都量过。首版轨道按钮 ↔ 筛选是 20dp（多了 `PageHeaderGap` 那 8dp），已修。
- 展开方向：图标在轨道按钮左侧；应用后只剩该图标；再点按钮全部露出。
- 长按提示：轨道按钮「扩展常驻槽」、列表图标「PR 列表」，长按不误触。
- 抽屉：四类一行；标签间距 6dp、行距 10dp、折行 6dp；分类行左缘与各行行首词左缘对齐。
- 验收：`:app:compileDebugKotlin` 与 `assembleDebug` 通过、`check-i18n --min-coverage 100` 通过；`:app:testDebugUnitTest` 777 条里 9 条失败，均为 `:translate` 的已知本机噪声（中文测试方法名的增量编译产物串名，CI 干净构建不受影响）。无 Rust 改动。

### 507 轮（同一台机，debug 包 `2.1.2-20261211-1955-f5cdede`）

- **首版（`2.1.2-20261211-1921-f5cdede`）复验时轨道一展开图标闪一下就整条空白**（按钮其实一直是展开态）。用户录屏逐帧：第 95–96 帧五枚都在，第 97 帧起内容宽度超过可见区、滚动开始，3 帧内被擦光。
  两处写反：渐隐写在 `horizontalScroll` 里面（量到内容宽度 170dp 而不是可见区 124dp）；两端渐变的端点色也写反（`DstIn` 把整层乘上源 alpha，该保留的那一侧端点透明 → 整层被擦）。505 只有三枚放得下，渐隐从未触发。修法见 `VERSION-NOTES.md` 2.1.2 ⑫。
- 修完重装后：展开后五枚图标全部画出、停在最右、左端 32dp 渐隐（最左那枚半透）；滚到最左任务牌完整、右端渐隐。
- 间距：各槽命中区 136px = **34dp 一格**，轨道按钮 ↔ 筛选仍是 34dp（与 505 轮一致）。
- 待办任务：应用后只剩任务牌、筛选角标 2 → 3；再点取消角标回 2；长按出菜单（任务名 / 改名 / 删除）；改名弹窗预填并全选，改名后牌上的首字跟着变；删除后轨道回到四枚预设。
- 过往 Issue：应用后主列表换成归档数据源（本账号无归档 → 空态「没有过往 Issue」），再点取消回到普通列表；轨道名已是「过往 Issue」。
- 抽屉的筛选参数全程没动（角标回到 2）。验收：全量 `:app:testDebugUnitTest` **1749 / 0 / 1**、`check-i18n --min-coverage 100` 通过、`assembleDebug` 通过；无 Rust 改动。

## 五、已知缺口

- 过往 Issue 的**行**（点行进详情 / 行内恢复未读）未在真机触发：复验账号没有归档的 Issue / PR，只验到空态。
- 抽屉**段内滚动**未在真机触发（复验账号没有通知，内容不超限）。
- 深色、英文界面、TalkBack 未验。
