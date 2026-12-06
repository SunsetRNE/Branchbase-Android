<!-- 入库副本：按 design/README.md 的约定，正文只写在这里，草图目录里不重复。 -->
> **来源**：三块原型板，本体都在 `design/home-redesign/`（HTML / CSS / JS 全在一个文件里，无外部依赖，双击即开、不需要起服务）：
> [`index.html`](../../../design/home-redesign/index.html)（现状 + A / B / C）、
> [`more-directions.html`](../../../design/home-redesign/more-directions.html)（D / E / F）、
> [`flashy.html`](../../../design/home-redesign/flashy.html)（G / H / I）。
> **为什么正文放这儿**：原型是一次性草图，跟具体实现绑死、很快过期；而**现状测绘、九个方向的取舍、落地清单**是跨时间有效的结论。
> **维护**：改原型时把这份一并更新，别让两边分叉；落地之后代码才是真源，原型只作历史对照。
> **状态**：**方向已拍板（2026-12-06），原型待验收；代码未落地。** 九个方向里 G / H / I 被否决；选定方向见 §〇。拍板记录与用户原话见 [`design/home-redesign/direction-approved.md`](../../../design/home-redesign/direction-approved.md)。

# 首页重设计：九个方向 · 设计说明

> **快照说明**：§二 的测绘是 2026-12-06 做的，不随代码演进更新。
> 判断当前行为请以代码与 [`features-design.md` §9](../features-design.md) 为准。

## 〇、选定方向（2026-12-06 拍板）

> 原型：[`design/home-redesign/selected/index.html`](../../../design/home-redesign/selected/index.html)。
> 用户原话：「待处理用条目」「「我的工作」里放不放本地仓库 / 工作台？放」「最近活动删不删？删」。
> 起点是「仿 GitHub 安卓客户端的操作手感」，目标是「让项目有足够好的门面」。

**一句话**：GitHub 首页的骨架（大标题 + 目的地行 + 收藏清单）+ Linear 的收件箱式待处理 + 两行 GitHub 没有的（本地仓库 / 工作台）。

| 项 | 规格 |
|---|---|
| 顶栏 | 大标题「首页」28sp Bold + 头像 40dp |
| 搜索 | 整行 48dp、圆角 12dp、`neutralFill` 底、占位 15sp（不再像一个列表行） |
| 待处理 | 卡片头 44dp（铃铛牌 + 标题 + 摘要 + 箭头，沿用现状的「折叠头 + 展开体同容器」）；条目 = 22dp 图标牌 + 标题 14sp / 19sp 最多两行 + 预览行 12sp（为什么找你、仓库、时间）；首屏最多 3 条，其余收成 44dp 一行「还有 N 个指派议题」 |
| 我的工作 | 五行 48dp：待我审查的 PR / 分配给我的议题 / 我的仓库 / 本地仓库 / 工作台；图标牌 22dp + 名称 15sp + 箭头 |
| 常用仓库 | 清单行：owner 12sp + name 15sp SemiBold（`TextPrimary`，不用链接蓝）+ 右侧语言色点与星数；不再是每条一张卡 |
| 删掉 | 问候语、最近活动 |
| 四态 | 就绪（条目按时间倒序）/ 空（整块收成 44dp 一行「都处理完了」）/ 加载中（三行 60dp 骨架）/ 失败（强制展开 + 原因 + 重试） |

**门面的验收标准**：新用户 5 秒内知道这 App 能干什么；老用户一屏内能到最常用的三个地方；页面上没有一行是纯装饰，也没有一行点不动。

### 落地清单

1. **`HomeScreen.kt`**：删 `GreetingRow` 与最近活动段；`SearchBarRow` 改整行 48dp；`TodoGroup` 展开体改条目；新增「我的工作」卡；`RepoCard` 改清单行。
2. **待处理的数据**：`loadTodoCounts` 现在只取三个计数，要改成同时取条目 —— 通知用 `NotificationPrefetcher.warmUp` 已解析的快照（`Notification` 已有 `title` / `repoFullName` / `reason` / `updatedAtMs`）；待审 / 指派要把 `RustBridge.searchIssues` 返回的 `items` 前几条解析出来（`title` / `html_url` / `repository_url` / `number`）。三路合并后按时间倒序取前 3。
3. **`TodoState.kt`**：四态判定从「三个计数」改成「三路条目」—— `null` = 这一路没取到；三路都明确为空才是空态；任一路失败且没有已知条目 → 失败态。`TodoStateTest` 跟着改。
4. **搜索预填（必要条件，不是附加项）**：`SearchScreen` 加 `initialQuery` / `initialType`；`MainScreen` 的 `MainRoute.Search` 带参数；`HomeScreen` 的条目与「我的工作」两行传 `review-requested:@me state:open type:pr` 与 `assignee:@me state:open`。现在点进去是空白搜索页（issue #3 P1-6，456 上仍在）。
5. **钉子与文档**：`features-design.md` §9（首页四段 → 三段）、`TodoStateTest`、`UiTextResourcesTest` / `I18nUiTextTest`（新增文案：`我的工作` / `待我审查的 PR` / `分配给我的议题` / `我的仓库` / `本地仓库` / `工作台` / `还有 N 个…`；`greet_*` 与 `state_no_recent_activity` 的首页用法删除）、根 README 功能一览里的首页一行。

### 仍待确认

- 问候语在这一版里删掉了（GitHub 首页没有）。
- 首屏只放 3 条待处理；如果你更想一眼看全，就改成 5 条，代价是「常用仓库」整块落到第二屏。

## 一、怎么打开

1. **DSH Web 侧边栏「原型预览」** → 选 `design/home-redesign/` 下的任意一块板；
2. 或直接用文件管理器打开这三个 HTML（无外部依赖），改完手动刷新即可。

| 板 | 内容 | 工具条 |
|---|---|---|
| `index.html` | 现状 + A / B / C | 主题（浅 / 深）、数据（截图原样 / 满载） |
| `more-directions.html` | D / E / F | 同上 |
| `flashy.html` | G / H / I | 主题只作用于 G / H（I 只有深色）、数据同上 |

每台都能点：「待处理」折叠头可展开收起（默认按截图折叠，D 默认展开）；B 的仓库卡与 F 的类型胶囊可横向滑；I 的命令行点一下进入聚焦态。

## 二、现状测绘（2026-12-06）

| 板块 | 接线 | 组件 |
|---|---|---|
| 搜索栏 + 头像 | `HomeScreen.kt` 的 `SearchBarRow` 调用处 | `SearchBarRow` / `GreetingRow` |
| 待处理 | `TodoGroup` 调用处 | `HomeGroupCard` / `TodoGroup` / `TodoHead` / `TodoRow` / `TodoSkeleton` / `TodoFailRow`；判定在 `ui/home/TodoState.kt`，折叠记忆在 `TodoFoldStore.kt` |
| 进行中 | `runningTasks` 非空才渲染 | `RunningGroup`（截图里没有：没有运行中的任务） |
| 常用仓库 | `SectionHeader` + `items(shownRepos)` | `RepoCard` / `RepoBadges`；规则在 `ui/home/FrequentRepoStore.kt`，管理页 `FrequentReposScreen.kt` |
| 最近活动 | `SectionHeader` + `items(events.take(3))` | `ActivityItem` / `EmptyState`；解析 `parseActivities` |

真机上看到的四个问题：

1. **一屏三种容器语言**：待处理是整块浮起卡；常用仓库 / 最近活动是「标题行 + 独立卡片」；空态是没有任何容器的居中灰字。
2. **空白贵**：最近活动空态占 48dp 居中文字，下半屏整片空；待处理已经压到 44dp 折叠头，但下面仍留白。
3. **密度不均**：一张仓库卡约 110dp 只讲一个仓库，而这一栏上限是 5 个。
4. **搜索入口不像入口**：40dp 灰底条加 14sp 占位字，和普通列表行没有区别。

## 三、九个方向

**A–F（前两块板）** 只在信息架构上分岔，视觉语言全部沿用仓库里已有的 Primer 色板、`cardSurface()`（白面 + Card 档阴影、圆角 12dp）与 `TintChip`（22dp / 7dp / 13dp / 同色 12% 底）。
**G–I（第三块板）** 是用户嫌前两板太克制之后追加的，**故意离开这套基线**：三个方向都把「待处理 / 常用仓库 / 最近活动」原样搬过来，只换视觉语言。

### 第一板（`index.html`）：现状 + A / B / C

**A · 收敛（推荐）**

- 搜索栏升为 44dp 胶囊；问候语保留。
- 「待处理」与「进行中」并进**同一张卡**（进行中沿用自己 44dp 的头，不新增标题）。
- 常用仓库从「每条一张卡」改成「一张卡里多行」：名字 + 一行描述（省略）+ 右侧语言 / 星数。
- 最近活动同样收成一张列表卡；**空态收进标题行右侧**（与待处理折叠头同一手法：空态 = 收起）。

改动面：只在 `HomeScreen.kt` 的排版，不动数据层与规则。代价：首页仍是四段清单；满载时比现状短约 40%，但仍要滚。

**B · 以仓库为骨架**

- 待处理降成**一行三个数字**（未读 / 待审 / 指派），直接可点，不再展开三行。
- 常用仓库变成**横向卡片**（264dp 宽，露出第二张的一半），卡底带「最近推送」一行。
- 最近活动不再单独成段：按仓库聚合后挂到对应卡片上。

改动面：`HomeScreen.kt` + 新增「events 按 `repo.name` 聚合」的纯函数。代价与风险：待处理的紧急感下降；**只有一个仓库时仍会空**（截图就是这种状态）；真实数据里最近 6 条活动全落在 `SunsetRNE/Branchbase-Android` 上，聚合后只有它有「最近推送」。

**C · 启动台**

- 头像在左、搜索在右；待处理卡之后直接是**仓库快跳胶囊**（36dp，名字 + 语言色点）。
- 最近活动整段移除（完整列表本来就在个人页动态页）；问候语删除。

改动面：最小。代价：删一栏；仓库只剩名字，失去描述与星数 —— 默认态（收藏仓库）下用户认仓库更依赖描述，识别成本会上升。

### 第二板（`more-directions.html`）：D / E / F

**D · 要做的三件事**

- 待处理从「三个计数」换成**带标题的条目**：未读通知 / 待我审查 / 分配给我三组各取前两条，标题最多两行，第二行是仓库与时间，整条可点。
- 常用仓库退到第二屏（第一屏底部能看到标题行）；最近活动不再出现。

改动面：`HomeScreen.kt` 的 `TodoGroup` 展开体；通知首屏已被 `NotificationPrefetcher.warmUp` 预取（零额外请求）；待审 / 指派要把 `RustBridge.searchIssues` 返回的 `items` 也解析出来（同一请求，只是多解析）。代价：真实标题很长（见原型里的 #4 / #3 / #2），两行标题 + 一行副信息 ≈ 58dp 一条，整张卡约 470dp；全 0 时首页只剩仓库。

**E · 仓库动态**

- 每个仓库一行：名字 + 最近推送时间，第二行是**摘要**（几次推送 / 几条未读 / 几个待审 / 几个指派），非零才显示；没有动态的仓库只有时间那一行。
- 待处理卡原样保留（它已经是 44dp 折叠头）；最近活动不再单独成段。

改动面：三路数据（通知 / 活动 / 搜索结果）按仓库聚合的纯函数 + `HomeScreen.kt` 的仓库行。代价：搜索接口要返回 `items` 才能按仓库分（现在只读 `total_count`）；摘要的口径要定死（同一仓库的通知按未读数还是条数）。

**F · 搜索优先**

- 搜索框放大成首屏主角（56dp），下面是类型胶囊（仓库 / 代码 / 议题 / 用户 / 提交）与**最近搜索**；待处理缩成一行；仓库列表在最后。

改动面：搜索框与两组胶囊在 `HomeScreen.kt`；「最近搜索」要新建本地存储（现在没有）。代价：首页重心从「待办」移到「找东西」，置顶仓库的入口变远。

### 第三板（`flashy.html`）：G / H / I —— **已被用户否决**

> 用户原话：「扩展出来的这三版方案，我否决了」。下面三段只作历史对照，下一轮不要再出这一类。

**G · 绿墙主视觉**

- 贡献墙从个人页搬上来当头图：近 13 周的格子铺满顶部（13 列 × 7 行，约 25dp 的方格），今天那一格带环。
- 下面是大号问候（26px）与一行状态：「连续 371 天 · 近 13 周 1,389 次贡献」；其余板块照旧（待处理卡、仓库列表卡、活动列表卡）。

改动面：首页多一次 GraphQL 贡献日历请求（现在只有个人页发，`RustBridge.contributionCalendar` 已存在）；`ui/profile/ContributionWall.kt` 要能搬到首页。代价与一个事实：**真实数据里你的墙几乎全是 1 级**（91 天里 62 天是 1 级、没有 0 级），所以视觉上是一片匀净的浅绿而不是深浅斑驳 —— 这是数据的样子，不是原型没画。

**H · 大字报**

- 三个板块各占一块**满版色块**：待处理是橙底上的巨型「6」（104px）+ 三行计数；常用仓库是紫底，仓库名放大到 26px；最近活动是蓝底。
- 靠尺度与色块抢眼，不靠渐变；顶部搜索退成一条下划线。

改动面：满版色块需要新的色板角色（区块底色 + 其上的文字色对）；卡片阴影这一层整体退场；底栏压在色块上要做对比度处理；大字号要过 `LargeTextLayoutTest`。色块上的文字**不能靠降透明度做层级**（白字压蓝 5.4:1、压紫 6.5:1，一降到 80% 就掉到 4.5 以下）。

**I · 霓虹终端**

- 等宽字体、荧光描边、扫描线与网格底；搜索是命令行（`❯` + 光标），待处理是 `$ todo --now` 的三行输出，仓库是 `~/` 路径，活动是带时间戳的日志，结尾留一个等待输入的提示符。
- 只有深色。

改动面：整套色板与字体都不是 Primer，等于新增一套主题；荧光描边会降低文字锐度。这是九版里最「用力过头」的一版 —— 如果它对了，说明你要的其实是「换皮」而不是「重排」。

### 没进原型的两个想法

- **Bento 卡片墙**：两列错落的卡片（待处理高、仓库宽、进行中 / 活动宽），一屏看全。没做的原因：它主要是排版变化，小卡片里放不下仓库描述。
- **全屏液态玻璃**：App 已经有液态玻璃底栏（`docs/specs/liquid-glass-nav-design.md`），首页整屏做成磨砂玻璃 + 彩色光斑是现成技术能做的。需要的话再出一板。

## 四、基线

**A–F 没做的事**

- 没有新增任何分组小标题或说明文字（`ui-design.md` §0）；D 的三组小标题是产品里已有的「未读通知 / 待我审查 / 分配给我」。
- 没有写死色值：全部走 Primer 角色；卡片阴影只有 `Card` 一档，没有 `Modifier.shadow`。
- 没有改任何数据源与规则（选源、置顶、四态判定、折叠记忆原样）。

**G–I 动了哪些基线**（这三版要落地，先得决定放宽哪几条）

| 基线 | G | H | I |
|---|---|---|---|
| 颜色单一真源 = Primer | 守住（贡献绿阶来自 `ContributionPalette`） | 要新增「区块底色 + 文字色对」角色 | 整套色板另起 |
| 卡片只走 `cardSurface()` / `cardShadow` | 守住 | 卡片层退场，改成满版色块 | 改成荧光描边 |
| 不为版式加辅助文字 | 守住（状态行是数据，不是说明） | 守住 | 守住 |
| 字体 | 守住 | 大字号要过 `LargeTextLayoutTest` | 等宽字体另起 |
| 深浅两套主题 | 守住 | 守住 | 只有深色 |

## 五、待拍板

1. **选哪个方向**（A–I，或「A 的结构 + D 的待处理」「G 的头图 + A 的列表」这类组合）。
2. **问候语**去留：A 保留，B / C / D / E / F 删除，G 放大保留，H / I 不出现。
3. **空态 = 收起**这条是否全盘接受：最近活动空态从居中灰字改成标题行右侧一句。
4. 若选 D：每组取几条、超过后是否给「还有 N 项」。
5. 若选 B / E：按仓库聚合的口径（未读按条数还是按会话；推送按次数还是按天）。
6. 若选 G：贡献墙取 13 周（大格子）还是 26 周（小格子）；状态行写「连续天数」还是「近 N 周次数」。
7. 若选 H / I：是否接受为此放宽 `ui-design.md` 的颜色 / 阴影 / 字体基线（见 §四）。

## 六、落地清单（拍板后按方向取用）

| 方向 | 要改的 | 要跟着改的钉子 / 文档 |
|---|---|---|
| A | `HomeScreen.kt`：`SearchBarRow`（44dp 胶囊）、`TodoGroup` + `RunningGroup` 并卡、`RepoCard` → 列表行、`ActivityItem` → 列表行、`EmptyState` → 标题行摘要 | `features-design.md` §9 的「四段」描述；`TodoStateTest` 不动（四态判定没变） |
| B | `HomeScreen.kt`：待处理三数字、仓库横向卡；新增 events 按仓库聚合的纯函数 | 新钉子：聚合函数单测；`features-design.md` §9 |
| C | `HomeScreen.kt`：删最近活动段与问候语、仓库改胶囊 | `features-design.md` §9、README 功能一览里的首页一行 |
| D | `HomeScreen.kt`：`TodoGroup` 展开体改成三组条目；`loadTodoCounts` 多解析搜索结果的 `items` | `TodoStateTest`（四态判定不变，但「计数未知」的表现要重新确认）；`features-design.md` §9 |
| E | `HomeScreen.kt`：仓库行动态摘要；新增三路数据按仓库聚合的纯函数 | 新钉子：聚合函数单测；`features-design.md` §9 |
| F | `HomeScreen.kt`：搜索框、类型胶囊、最近搜索；新增最近搜索的本地存储 | 新钉子：最近搜索存储的单测；`features-design.md` §9 |
| G | `HomeScreen.kt`：头图 + 状态行；首页新增贡献日历请求；`ContributionWall` 可复用 | `features-design.md` §9；首页首帧取数的日志口径（`frame-perf-design.md` §9）要跟着改 |
| H | `HomeScreen.kt` 整页重排；`ThemePalette.kt` 新增区块底色与文字色对 | `ThemeContrastTest`（新角色要过对比度）、`CardShadowSourceTest`（阴影调用方变了）、`LargeTextLayoutTest` |
| I | 新增一套主题（色板 + 字体）+ `HomeScreen.kt` 重排 | `ThemeConvergenceTest`（禁写死色值）要按新主题改口径；`ui-design.md` §1 / §2 |

A–F 共同：仓库行 / 胶囊 / 横向卡都是新组件，画法要接 `cardSurface()` 与 `TintChip`，不新造容器语言；深色下靠 `#161B22` 与 `#0D1117` 的明度差分层，阴影不参与。

## 七、数据来源

- 仓库与活动：GitHub 公开 API（`/users/SunsetRNE/repos?sort=pushed` 与 `/users/SunsetRNE/events`，2026-12-06 取数）。首页默认源是收藏仓库；「满载」一档用的是置顶态的候选集（我能用的仓库），所以五个都是 SunsetRNE 自己的仓库。
- 贡献墙：GitHub 公开贡献日历（`github.com/users/SunsetRNE/contributions`，2026-12-06 取数）—— 近 13 周 1,389 次、全年 1,921 次、连续 371 天（数据覆盖的每一天都有贡献）。
- 「6 项待办」与未读 2 来自用户截图；**指派 3 是实测**（`/repos/SunsetRNE/Branchbase-Android/issues?state=open` 当前 3 个 open issue 都指派给 SunsetRNE，标题即原文），待审 1 是余数。
- 未读通知条目、待审条目、最近搜索词是**示例**（前两者要登录态，取不到；后者现在没有这个存储）。
- 「进行中」那一行是示例（截图里没有运行中的任务）。
- 头像取自用户截图；状态栏与底栏按截图重画，不代表真实图标资源。
