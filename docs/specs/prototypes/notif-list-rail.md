<!-- 入库副本：正文与 design/notif-list-rail/ 同批维护；按 design/README.md 的约定，正文只写在这里。 -->
> **来源**：原型本体 [`design/notif-list-rail/index.html`](../../../design/notif-list-rail/index.html)（HTML / CSS / JS 全在一个文件里，无外部依赖，双击即开）；拍板记录 [`design/notif-list-rail/direction-approved.md`](../../../design/notif-list-rail/direction-approved.md)；逐轮修正 [`design/notif-list-rail/polish-log.md`](../../../design/notif-list-rail/polish-log.md)。
> **为什么正文放这儿**：原型是一次性草图；**裁决、规格与落地位置**是跨时间有效的结论。
> **维护**：改原型时把这份一并更新，别让两边分叉；落地之后代码才是真源，原型只作历史对照。
> **状态**：**已落地（2.1.2 / versionCode 505）**。代码是真源：`ui/notification/NotifListRail.kt`（轨道）、`NotificationPanel.kt` 的 `NotifFilterDrawer`（三段抽屉）、`NotificationModels.kt` 的 `NotifList` / `matchesList`（列表判定）。

# 消息页筛选重设计：顶栏扩展常驻槽 + 三段抽屉 · 设计说明

## 一、裁决（2026-12-11，用户拍板）

① 抽屉四段（分类 / 类型 / 视图模式 / 更多）合成一个抽屉，**砍掉分段控件**：上段分类、下段参数，一屏看全。
② 排序与分组算「**呈现**」（不是筛选），单列在分隔线之后。
③ 顶栏在筛选图标旁加「**扩展常驻槽**」轨道按钮：点它向左展开一排列表图标（靠右、自适应宽度）；点某个图标即应用该列表，其余收起、只留它；再点轨道按钮才再展开。
④ 轨道列表是**提前预设的一套口径**，抽屉是用户手动选的参数，两者不同：列表判定 ∧ 分类 ∧ 参数 同时成立；列表不写任何抽屉状态。
⑤ 放不下时**横向滚动 + 渐隐**（手机 / 折叠 / 平板 / 三折叠的顶栏空位差很多）。
⑥ 不做三套原型，只做符合当前需求的最佳一版（`design/notif-filter-rail/` 那版侧轨方案已被用户判「作废」，留作历史对照）。

## 二、规格

### 2.1 轨道（`NotifListRail`）

| 项 | 口径 |
|---|---|
| 位置 | `PageHeaderCards` 的 `center` 槽；轨道按钮钉在右端、**紧贴筛选图标**，不参与滚动 |
| 排布 | 列表图标在按钮左边、靠右排；第 1 个列表紧贴按钮（逆序画）；放不下向左溢出 |
| 尺寸 | 每枚 34dp 命中区 / 22dp 图标牌（7dp 圆角）/ 13dp 图标 —— 与筛选 / 刷新 / 已读同一档，整排 34dp 一格 |
| 提示 | 长按出名字（`HintTooltip`）；点击做动作 |
| 轨道按钮 | `Filled.Dashboard`；展开时 `EMPHASIS`，收起 `NEUTRAL_SUBTLE` |
| 应用态 | 该图标 24% 底 + 1.5dp 描边；其余收起 |
| 动效 | 展开 / 收起 200ms、淡入淡出 160ms（过 `MotionRuntime.duration`） |
| 溢出 | 横向滚动，初始停在最右；两端 32dp 渐隐，滚到头的那端不渐隐 |

状态机：闲置（只有按钮）→ 点按钮（全部露出）→ 点某个列表（应用它、其余收起）→ 再点按钮（全部露出，已应用的描边）→ 再点已应用的那枚（取消）。

三个列表（`NotifList`，各自带判定）：

| 列表 | 判定 | 图标 / 色 |
|---|---|---|
| PR 列表 | `subjectType == "PullRequest"` | `Filled.Merge` / `ACCENT` |
| 订阅通知 | `reason == "subscribed"` | `Filled.Notifications` / `NEUTRAL` |
| 被分派给我的议题 | `reason == "assign" && subjectType == "Issue"` | `Filled.PersonAdd` / `WARNING` |

### 2.2 抽屉（`NotifFilterDrawer`）

- 标题「筛选与视图」，右上「重置」+「完成」；搜索卡在最上。
- **上段 · 分类**：四颗单选胶囊（名称 + 计数），**必须始终一行**。抽屉内容宽 ≥ 350dp 用 18dp 图标牌 + 12sp 名称 + 10sp 计数的紧凑档；更窄（360dp 一类屏）去掉图标牌，只留名称 + 计数。
- **下段 · 参数**：每维一行 = 42dp 行首词（11sp 加粗三级灰）+ 8dp + 铺开的方块标签（6dp 间距）。顺序：关注点、类型、标签（有候选才出现）、里程碑（有候选才出现）、时间。
- **呈现**：1dp 分隔线（`Primer.Gray200`）之后是排序、分组；选中态走中性强调色（`Gray900` 底 + `OnEmphasis` 字），不占主色。
- 行距 10dp，同一行折行 6dp；抽屉正文最高到 `屏幕高 − 206dp`，再高在段内滚动。
- 抽屉**不显示**应用中的列表；「重置」只清手动参数，不动列表；筛选角标把列表算一维。

### 2.3 判定与计数

- 管线：`notifCategoryBase` → `matchesFilters`（列表 ∧ 关注点 ∧ 标签 ∧ 里程碑 ∧ 类型 ∧ 时间）→ 排序 → 折叠；分类 / 关注点 / 类型三个计数走**同一个**判定。
- 类型计数**不套用类型自己**（与关注点计数同口径：否则勾了 PR 后其余类型全变 0）。
- 应用中的列表按账号持久化（`NotifFilterStore.State.list`），与其它几维同一桶。

## 三、落地位置

| 东西 | 在哪 |
|---|---|
| 轨道 | `app/src/main/java/com/branchbase/ui/notification/NotifListRail.kt`（新增） |
| 列表与判定 | `NotificationModels.kt` 的 `NotifList` / `matchesList`（新增） |
| 管线、计数、状态、顶栏接线 | `NotificationScreen.kt`（`matchesFilters` / `matchesFiltersExceptType` / `matchesTypeAndTime` 加 `list` 参数） |
| 三段抽屉 | `NotificationPanel.kt` 的 `NotifFilterDrawer`（重写；`CardSegments`、存为视图、过往 Issue 的界面删除，底层存储未动） |
| 持久化 | `NotifLocalState.kt` 的 `NotifFilterStore.State.list` |
| 文案 | `strings.xml` / `values-en/strings.xml` / `tools/i18n/strings.tsv` 各 6 条 |
| 钉子 | `NotificationListTest`（新增 5 条）；`NotificationVirtualizedListTest` 的判定字面量改 1 行 |

`PageHeaderCards` 的 `PageHeaderGap`（8dp）由私有改为公开：轨道按钮要补上中间槽与右侧动作之间这一段，才与同一排其它图标等距。

## 四、真机复验（360×792dp，4px = 1dp，debug 包 `2.1.2-20261211-1757-7d9bb8a-Beta`）

- 顶栏整排图标牌之间都是 **12dp**（34dp 一格），收起 / 展开 / 应用后三种状态都量过。首版轨道按钮 ↔ 筛选是 20dp（多了 `PageHeaderGap` 那 8dp），已修。
- 展开方向：图标在轨道按钮左侧；应用后只剩该图标；再点按钮全部露出。
- 长按提示：轨道按钮「扩展常驻槽」、列表图标「PR 列表」，长按不误触。
- 抽屉：四类一行；标签间距 6dp、行距 10dp、折行 6dp；分类行左缘与各行行首词左缘对齐。
- 验收：`:app:compileDebugKotlin` 与 `assembleDebug` 通过、`check-i18n --min-coverage 100` 通过；`:app:testDebugUnitTest` 777 条里 9 条失败，均为 `:translate` 的已知本机噪声（中文测试方法名的增量编译产物串名，CI 干净构建不受影响）。无 Rust 改动。

## 五、已知缺口

- 轨道**溢出滚动渐隐**未在真机触发（只有三个列表，360dp 上放得下）。
- 抽屉**段内滚动**未在真机触发（复验账号没有通知，内容不超限）。
- 「过往 Issue」「存为视图」入口按批准稿不在抽屉里，**去向待定**（底层存储与已存数据未动）。
- 深色、英文界面、TalkBack 未验。
