# 三段式侧边栏 · 既有交互实现审计（2026-12-07）

> **过程材料**。结论以 [`docs/specs/side-rail-design.md`](../docs/specs/side-rail-design.md)（规格代理产出）为准；
> 本件只做两件事：把「翻译悬浮球 + 工具面板」与「Git 工作台贴底抽屉」的**现有交互实现**测绘清楚（每条带证据），
> 以及指出**哪些做法不能带进三段式侧边栏**、侧边栏下应该怎么做、落地要动哪些钉子与契约。
>
> 口径来源：[`.local-plan/SIDE-RAIL-BRIEF-2026-12-07.md`](../.local-plan/SIDE-RAIL-BRIEF-2026-12-07.md)（唯一共同口径，本机不入库）。
> 纪律：只读代码 + 只写本文件；未 `git add`、未跑 gradle、未碰 `design/side-rail/references/`。
>
> **行号会漂**（`branchbase-docs` skill 的既有提醒）：每条证据同时给**函数名 / 常量名**，以 grep 为准。

---

## 0. 审计范围与读法

| 宿主 | 入口文件 | 渲染位置（决定 z 序与能读到什么） |
|---|---|---|
| 翻译悬浮球 + 工具面板 | `app/src/main/java/com/branchbase/ui/translate/TranslateBubble.kt` | **应用根**：`MainActivity.kt:139-148`（`TranslateBubble(translateHost)` 是 `Box { LoginFlow(); … }` 的**后一个兄弟**）→ 盖在**所有页面与悬浮底栏之上**；在 `NavigationShell` **之外** |
| Git 工作台贴底抽屉 | `app/src/main/java/com/branchbase/ui/repository/GitWorkbenchSheet.kt` | **页面内容层**：`RepositoryScreen.kt:1408-1409`（`page == RepoPage.Code && showGitBubble(...)` → `CodePageGitPanel`）/ `RepositoryFileViewer.kt:766-879`；在 `NavigationShell` 的 `content` 里 → **画在悬浮底栏之下** |

这个「一个在根层、一个在内容层」的差别，是本审计里一半结论的根因（让位值、遮罩能否盖住底栏、返回键、IME、`LocalPageActive`）。

**术语**：本件里「组件页」= 简报 §2 的侧栏组件页（modal side sheet）；「抽屉」= 现有 Git 贴底抽屉；「面板」= 现有翻译工具面板。

### 0.1 本轮范围（用户 2026-12-07 裁决，lead 转达；本件已按此调整）

| # | 裁决 | 对本件的影响 |
|---|---|---|
| 1 | **Git 工作台本轮就换载体**（不再是「待裁决 / 可延后」） | §4 里 Git 相关的钉子与契约（`GitPanelStageTest` / `GitWorkbenchWiringTest` / `GitPanelStage` 返回退档 / 两个宿主接线 / `GitBubbleModeTest`）**全部是本轮必改**，不是「将来某单」；§2.4（两档取消）、§2.7（退档四档）、§3.2 直接生效 |
| 2 | **Git 动作段改成 拉取 / 推送 / 提交 / 更多**（推翻已落地的 D-u 固定 4 枚：分支管理 / 对比分支 / 本地分支同步 / 更多）；原 4 枚里的「分支管理 / 对比分支 / 本地分支同步」**归宿＝进「更多」**（用户裁决） | 新增 **§4.7 动作段改造**：现有 4 枚的实现位置与调用链、搬进动作段后必须保留的既有口径、因此要改的钉子 |
| 3 | 展开态侧栏本体的让位方式 = **覆盖**（推挤为备选） | §2.2 / §3.9 按「覆盖」写；§6 第 9 条的 z 序歧义按「覆盖 + 侧栏挂内容层 / 底端抬到 `barReserved` 之上」收敛 |
| 4 | 组件页宽 = `max(268dp, min(360dp, 屏宽 × 2/3))` | §2.8 / §3.5 的「固定高」按这个宽度算（**比现状两个面板都宽**，见 §4.7 末与 §6） |
| 5 | 停靠**默认右** | §3.4 / §6 第 1 条按「默认右」定稿 |
| 6 | 两个宿主**共用容器**，容器放 **`:ui-kit`** | §4.4 的模块边界结论改写（`:ui-kit` 的钉子扫描根与 `:translate` / `:app` 都不同，见该节） |

### 0.2 后续四轮裁决（2026-12-07，本件未逐条改写）

> 本件写于第一轮六条之后。**第二至第五轮共 19 条裁决**（挂载层 = 根层 / 「推送」二级展开 / 「抽屉徽标」进 ① 段状态胶囊 /
> 推拉走 A 链路 / Git 宿主扩到所有仓库页 / 侧栏底色用现有角色 / 其余十条；**第三轮**无写权限 → 提示 + 复刻补全；
> **第四轮**拉取照常 · 本地提交照常 · 推送二次判定 → 确认弹窗默认创建 fork；**第五轮**同一页两个宿主 → 共存 · 注册表合并）
> 已全部落进 [`docs/specs/side-rail-design.md`](../docs/specs/side-rail-design.md) §7.3–§7.6 与正文（§2.6 挂载层 / §5.3 无写权限 / §3.1 跨宿主去重），
> 口径原文在 `.local-plan/SIDE-RAIL-BRIEF-2026-12-07.md` §7–§10（本机不入库）。
>
> **本件里与那几轮冲突的结论以规格为准**，尤其：§6 第 9 条「侧栏挂内容层 / 根层」的二选一已被「**根层**」定死；
> §2.2 / §3.9 的让位按「覆盖」；§4.7 的动作段改造按「拉取 / 推送（二级展开）/ 提交 / 更多」；
> §2.5 里「无写权限 → 整枚球不出现」的现状描述**已被推翻**（侧栏仍出现、只读、写动作给提示与出路）。

---

## 1. 现状测绘

### 1.1 翻译悬浮球 + 工具面板

#### 1.1.1 宿主缝与状态机

**壳侧宿主**（`TranslateBubbleHost`，`TranslateBubble.kt:99-174`）—— 全部是 `mutableStateOf` + `private set`：

| 字段 | 行 | 谁写 | 语义 |
|---|---|---|---|
| `owner: Any?` | 103 | `bind` / `unbind` | 当前绑定的 WebView 实例；**迟到上报去重**的键 |
| `sender` | 106 | `bind` / `unbind` | 向页面下发命令的通道（`evaluateJavascript`） |
| `pageBound` | 109 | `bind` / `unbind` | 有没有正文页绑着（离开正文页即 false） |
| `snapshot` | 113 | `update` | 页面推上来的 `TranslatePageSnapshot` |
| `settings` | 117 | `bind` / `applySettings` | 原生设置镜像（面板上的开关读它） |
| `expanded` | 121 | `toggleExpanded` / `collapse` / `bind` / `unbind` | 面板是否展开（**展开时球隐藏**） |
| `ballOffset: Offset` | 125 | 拖动回调 / `resetBall` | 球相对「右下角默认位」的 px 偏移（向左 / 向上为负） |

**迁移**（状态 × 触发 × 迁移）：

| 状态 | 触发 | 迁移 | 证据 |
|---|---|---|---|
| 未绑定 | 正文页 WebView 组合 | `bind(owner, settings, send)`：`snapshot = 默认`、`expanded = false`、`pageBound = true` | `TranslateBubble.kt:128-135`；模块侧 `ReadmeWebView.kt:441-452`（`DisposableEffect(webView, translateBubble, translateHost)`） |
| 已绑定 | 页面 `BBTranslate.report(json)` | `update(owner, snapshot)`：**非当前 owner 一律丢弃**；解析失败保留上一次 | `TranslateBubble.kt:148-151`；`ReadmeShell.kt:200-203`（`TranslatePageSnapshot.parse(...)?.let { host.update(...) }`） |
| 已绑定 | WebView 离开组合 | `unbind(owner)`：只有当前 owner 能解绑；`snapshot` 归默认、`expanded = false`、`pageBound = false` | `TranslateBubble.kt:138-145`；`ReadmeWebView.kt:451` |
| 可见（`pageBound && snapshot.on`） | 球单击（未拖动） | `toggleExpanded()` → 面板展开、球不画 | `TranslateBubble.kt:296`（松手且 `!dragged`）、`245-257`（`if (host.expanded) TranslatePanel else TranslateBall`） |
| 面板展开 | 面板右上 × / 点面板外 | `collapse()` | `TranslateBubble.kt:362`（`PanelHeader(snapshot) { host.collapse() }`）、`227-231`（全屏遮罩 `clickable { host.collapse() }`） |
| 任意 | `visible` 变 false（关本页翻译 / 离开正文页） | `LaunchedEffect(visible) { if (!visible) host.collapse() }`，随后 `if (!visible) return` | `TranslateBubble.kt:194-197` |
| 任意 | 面板里的设置改动 | `persist { … }` → 落盘 → `applySettings(TranslateSettings.read(context))` | `TranslateBubble.kt:347-350`、`159-161` |
| 任意 | 面板「重置悬浮球」 | `resetBall()` → `ballOffset = Offset.Zero` | `TranslateBubble.kt:171-173`、`429` |

**可见性真源是页面**：`visible = host.pageBound && host.snapshot.on`（`TranslateBubble.kt:194`），`snapshot.on` 由页面脚本 `snapshot().on = state.on === true` 推上来（`translate/src/main/assets/translate/01-core.js:235-243`），上报按 `REPORT_GAP_MS = 150` 节流 + 末尾补一次（`01-core.js:43`、`256-276`）。

**页面 ↔ 原生是单向流**：页面只推快照（`TranslatePageSnapshot`，`translate/.../TranslatePageProtocol.kt:23-71`，按**不可信输入**解析：字段缺失走默认、状态字不认识回落 `idle`、数字夹非负、坏 JSON 返回 null）；原生只下发命令（`TranslatePageCommands`，同文件 `79-98`，`JSONObject.quote` 转义）。页面**没有任何写设置的通道**（`03-boot.js:20-26` 的文件头注释）。

#### 1.1.2 手势

**只有一种手势：球上的「拖动 / 单击」二态识别**（`TranslateBall` 的 `pointerInput`，`TranslateBubble.kt:288-311`）：

- `awaitEachGesture` + `awaitFirstDown(requireUnconsumed = false)`（第 290 行）—— **`false` 意味着即使按下已被别人消费也要接**（球在根层最上面，实际不会发生；但侧栏若与正文同层，这条必须改成 `true`，见 §2.3）。
- 拖动判定：`(change.position - down.position).getDistance() > viewConfiguration.touchSlop`（第 301 行）—— **与页面滚动同一个 slop**，没有自定义阈值。
- 拖动中：`onDrag(delta)` 累加进 `host.ballOffset`（第 250-255 行，在 `TranslateBubble` 里 `coerceIn(-maxLeftBall, 0f)` / `coerceIn(-maxUp, 0f)`），并 `change.consume()`（第 307 行）。
- 松手且 `!dragged` → `host.toggleExpanded()`（第 296 行）。

**没有**：长按、左滑 / 右滑、双击（`grep pointerInput|gestures|combinedClickable` 在 `ui/translate/` 只命中 `awaitEachGesture` / `awaitFirstDown` / `verticalScroll` / `clickable`）。

**面板内部滚动**：`Column(Modifier.verticalScroll(rememberScrollState()))`（`TranslateBubble.kt:361`），外层 `Box.heightIn(max = maxPanel)`（第 355 行）。

#### 1.1.3 动效

**现状：这一族几乎没有动效。**

| 元素 | 做法 | 证据 |
|---|---|---|
| 球 ⇄ 面板 | `if (host.expanded) … else …` **硬切**，无 `AnimatedContent` / `AnimatedVisibility` | `TranslateBubble.kt:245-257` |
| 面板出现 | 无入场（遮罩 `Box` 与面板同帧出现） | `TranslateBubble.kt:224-232`、`238-258` |
| 面板内部 | 无数值动画；进度条 `fillMaxWidth(fraction)` 硬切 | `TranslateBubble.kt:494-508` |
| 状态徽标 / 球色 | `when (snapshot.status)` 硬切（`Primer.Red500` / `Orange500` / `Blue500`） | `TranslateBubble.kt:267-279`、`468-487` |
| 开关 | `MiniSwitch` 用 `offset(x = if (checked) 18.dp else 0.dp)` **硬切**，无 `selectionColor` / `animateFloatAsState` | `TranslateBubble.kt:564-583` |
| 唯一用到的动效常量 | 无（`ElementMotion` / `MotionRuntime` / `PageMotion` 在本文件**零引用**） | 全文件 import 列表 `TranslateBubble.kt:3-70` |

→ 侧边栏的「错峰入场」是**新能力**，不是从这一族搬过去的（§3.3）。

#### 1.1.4 让位（底栏 / IME / 手势条）

| 项 | 现状 | 证据 |
|---|---|---|
| 底部安全区 | `bottomSafe = WindowInsets.navigationBars + BOTTOM_SAFE_EXTRA(76.dp)`，注释写「系统导航栏 + 仓库页底栏 56dp + 间隙（与 GitBubblePanel 的 edgePadding 同源）」 | `TranslateBubble.kt:183-184`、`200-203` |
| 顶部安全区 | `topSafe = WindowInsets.statusBars + TOP_SAFE_EXTRA(56.dp)` | `TranslateBubble.kt:186-187`、`201-203` |
| 面板最大高度 | `maxPanel = (maxHeight - topSafe - bottomSafe - 12.dp).coerceAtLeast(180.dp)` | `TranslateBubble.kt:236` |
| 底栏让位 | **不读 `LocalFloatingBarReservedHeight`**（根层读不到，见 §2.5）；靠写死的 76dp + 「画在底栏之上」的 z 序 | `TranslateBubble.kt:184`、`MainActivity.kt:144-147` |
| IME | 根宿主 `ImeContentHost` 的 `imePadding()` 覆盖到它（它在 `ImeContentHost` 内）；键盘可见时 `consumeWindowInsets(navigationBars)` 让 `navigationBars` 读数变 0 | `MainActivity.kt:143-148`；`ui/navigation/ImeInsets.kt:67-86` |
| 拖动钳制 | 纵向：`maxUp = containerH - ballPx - bottomSafePx - topSafePx`；横向：`maxLeftBall = containerW - ballPx - edgePx`；面板展开时**纵向回默认位**、横向改用面板宽度钳制 | `TranslateBubble.kt:215-222` |

#### 1.1.5 返回键

**这一族完全不接返回键**：`TranslateBubble.kt` 里没有 `BackHandler` / `PageBackHandler`（全文件 grep 零命中）。
后果：面板展开（遮罩盖住正文与底栏）时按系统返回，**不会先收起面板**，而是落到页面自己的返回链路（`PageBackHandler` / `PageSwitcher(onBack = …)`）。
与简报 §3.2「子页 → 组件页 → 侧栏收起 → 页面返回」直接冲突（§2.7）。

#### 1.1.6 选中态 / 开关态

面板是**一列设置行**，没有「选中态」概念；只有开关与分段：

| 控件 | 状态真源 | 语义角色 | 证据 |
|---|---|---|---|
| 「本页翻译」`ToggleRow` | **`snapshot.on`（页面真源）** | 无（`Box.clickable`） | `TranslateBubble.kt:367-378` |
| 显示方式 / 样式 / 目标语言 `SegRow` | `settings.dual` / `settings.style` / `settings.target`（原生镜像） | 无；选中只靠底色 + 字重 | `TranslateBubble.kt:379-406`、`585-626` |
| 自动翻译 / 本地缓存 / 保护代码与链接 `ToggleRow` | `settings.enabled` / `persist` / `protect` | 无 | `TranslateBubble.kt:407-419` |
| `MiniSwitch` | `checked` 参数 | **无 `Role.Switch` / `toggleable` / `semantics`** | `TranslateBubble.kt:564-583` |
| `SegRow` 选项 | `value == selected` | **无 `Role.RadioButton` / `selected` 语义** | `TranslateBubble.kt:606-623` |
| 面板 × | — | `Icon(contentDescription = stringResource(R.string.action_collapse))` ✓ | `TranslateBubble.kt:456-464` |

「总开关」改动会**立刻**下发到当前页（`host.command(if (next) ON else OFF)`），注释明确写了「只落盘不通知页面的话，会出现『开关显示已关，页面还在翻、悬浮球还在』」（`TranslateBubble.kt:407-413`）。

#### 1.1.7 失败态与重试

| 态 | 页面状态字 | 界面 | 证据 |
|---|---|---|---|
| Key 无效 | `auth` | 球变 `Primer.Red500` + 徽标 `!`；面板 `StatusChip` = `state_key_invalid`（红字红底） | `TranslateBubble.kt:268-278`、`470-478`；`TranslatePageProtocol.kt:55-57` |
| 额度用尽 | `quota` | 球橙 + `!`；`state_quota_exhausted` | 同上 |
| 连续失败暂停 / 一般失败 | `paused` / `failed` | `snapshot.blocked == true` → 球徽标 `↻`；**`ActionRow` 多出一枚「重试」** | `TranslateBubble.kt:273-279`、`423-431` |
| 翻译中 | `translating` | 球文字换成 `…`；`StatusChip` = `state_translating` | `TranslateBubble.kt:315`、`471` |
| 完成 / 空闲 | `done` / `idle` | 球徽标 = 已译段数（绿底）；`state_completed` / `state_idle` | `TranslateBubble.kt:277`、`472`、`477` |

重试链路：面板「重试」→ `host.command(TranslatePageCommands.RETRY)`（`TranslateBubble.kt:425`）→ `window.__bbIT.command('retry')` → `IT.retry()`：清 `emptyRuns` / `engine` / `failed` → `report()` → 重新扫视口（`01-core.js:344-352`、`03-boot.js:123`）。
「重试」是**条件出现**的（`if (snapshot.blocked)`），出现时 `ActionRow` 从 4 项变 5 项 → `chunked(2)` 从 2 行变 3 行 → **面板高度跳一行**（§2.8）。

#### 1.1.8 位置记忆

- 存在 `TranslateBubbleHost.ballOffset`（`TranslateBubble.kt:125`），**宿主级、不随页面**；`bind` / `unbind` 都**不**重置它 → 「离开正文页再回来仍是原位」（`modules-design.md` §1 的表述）。
- 存的是**绝对 px 偏移**，每次渲染重新 `coerceIn`（`TranslateBubble.kt:215-222`、`250-255`）→ 旋转 / 分屏 / 窗口变化后靠钳制兜底，不会越界，但**位置会相对漂**（归一化更好，见 §3.4）。
- 面板展开时**纵向强制回默认位**（`offsetY = if (host.expanded) 0f else …`，第 222 行），注释解释了原因（面板要贴底往上长）。
- 「重置悬浮球」是面板里的一枚动作（`action_reset_bubble`，`TranslateBubble.kt:429`；`strings.xml:1316`）。

#### 1.1.9 尺寸 / 语义 / 触控目标（现状数据）

| 项 | 值 | 证据 |
|---|---|---|
| 球 | `BALL_SIZE = 48.dp` ✓ | `TranslateBubble.kt:179` |
| 面板宽 | `PANEL_WIDTH = 288.dp`，窄屏收窄 `minOf(PANEL_WIDTH, maxWidth - EDGE*2)` | `TranslateBubble.kt:180`、`213` |
| 边距 | `EDGE = 16.dp` | `TranslateBubble.kt:181` |
| 面板 × 命中区 | `Box.size(28.dp)` + 图标 18dp ✗（< 48dp） | `TranslateBubble.kt:456-464` |
| 设置行 | `heightIn(min = 36.dp)` ✗ | `TranslateBubble.kt:556`、`595` |
| `MiniSwitch` | `40.dp × 22.dp` ✗ | `TranslateBubble.kt:567-568` |
| 动作按钮 | `padding(vertical = 7.dp)` + 12sp 文字 ≈ 30dp ✗ | `TranslateBubble.kt:634-644` |
| 文字 | 11–13sp 大量使用（`11.sp` / `11.5.sp` / `12.5.sp` / `13.sp`） | `TranslateBubble.kt:432-437`、`452`、`485`、`510`、`546-547`、`559`、`598`、`617`、`644` |
| 遮罩 | `Box.fillMaxSize().clickable(interactionSource, indication = null)` → **进无障碍树的无字按钮** | `TranslateBubble.kt:227-231`（对照 `ui-kit/CardDrawer.kt:123-130` 的相反做法） |

---

### 1.2 Git 工作台贴底抽屉

#### 1.2.1 状态机

**一个 sealed 状态 + 一个手势态**（`GitPanelStage.kt`）：

```
Collapsed（贴底胶囊）──点胶囊──► Expanded(kind) ──点空白 / × / 返回──► Collapsed
```

| 状态 / 函数 | 语义 | 证据 |
|---|---|---|
| `GitPanelStage.Collapsed` | 只有贴底胶囊（分支 · 改动数） | `GitPanelStage.kt:31` |
| `GitPanelStage.Expanded(kind = Workspace)` | 抽屉展开在某一档（默认工作区） | `GitPanelStage.kt:34` |
| `panelDepth` | 收起 0 / 展开 1（**段与段同级**） | `GitPanelStage.kt:69-72` |
| `panelBack` | 展开 → 收起；**已在收起时原地不动** | `GitPanelStage.kt:75-78` |
| `panelDirection` | +1 / -1 / 0 | `GitPanelStage.kt:86-93` |
| `initialGitPanelStage(openGitPanel)` | 深链接进来直接展开在工作区 | `GitPanelStage.kt:117-118` |
| `GitPanelKind`（4 档 + `available`） | Workspace / Graph / Refs / FileHistory，四个都 `available = true` | `GitPanelStage.kt:43-61` |
| `full: Boolean`（**不在状态机里**） | 抽屉自己的手势态（半屏 / 全屏）；KDoc 明确「不影响返回键，也不该被宿主读到」 | `GitWorkbenchSheet.kt:196`；`GitPanelStage.kt:25-27` |

**档位住在页面级**（不是面板内部 `remember`）：`RepositoryScreen.kt:328`（`var gitPanelStage by remember { mutableStateOf(initialGitPanelStage(...)) }`）与 `RepositoryFileViewer.kt:587`；注释写明理由（面板长在 `PageSwitcher` 的 Tab 分支里，进决策页时那一支离开组合）。钉子：`GitWorkbenchWiringTest` 的 `面板档位住在页面级（进出决策页不丢）`（`app/src/test/java/com/branchbase/ui/repository/GitWorkbenchWiringTest.kt:475-483`）。

**门控（两重）**：`showGitBubble(mode, relation) = mode == CommitMode.LOCAL_REPO && relation?.canWrite == true`（`GitBubblePanel.kt:25-26`）；代码页 `RepositoryScreen.kt:1408`（`page == RepoPage.Code && showGitBubble(mode, gitBallRelation)`），文件页 `RepositoryFileViewer.kt:766`（`!editing && showGitBubble(effectiveMode, gitBallRelation)`）。

#### 1.2.2 手势

| 手势 | 实现 | 证据 |
|---|---|---|
| 胶囊单击 | `Row.clickable(onClick)` → `onStageChange(Expanded(Workspace))` | `GitWorkbenchSheet.kt:94-100`、`140` |
| 抓握条**纵向拖动**（两档） | `Box.height(24.dp).pointerInput { detectVerticalDragGestures(onDragEnd = { if (drag < -60f) full = true; if (drag > 60f) full = false; drag = 0f }) { change, dy -> change.consume(); drag += dy } }` | `GitWorkbenchSheet.kt:209-235` |
| 点遮罩 | `Box.fillMaxSize().background(scrim).clickable(interactionSource, indication = null) { onStageChange(Collapsed) }` | `GitWorkbenchSheet.kt:102-111` |
| 头部 × | `Icon.size(30.dp).clip(CircleShape).clickable(onClick = onClose).padding(6.dp)` | `GitWorkbenchSheet.kt:295-304` |
| 段切换 | `TabRow` 的 `Box.weight(1f).clickable { onTab(k) }` | `GitWorkbenchSheet.kt:449-469` |
| 动作条 | 3 枚 `ActionButton` + 固定的「更多」（Material `DropdownMenu`） | `GitWorkbenchSheet.kt:473-525` |
| 长按 / 左滑 | **不存在**（`ui/repository/` 内 `detectHorizontalDragGestures` / `swipeable` / `combinedClickable` / `longClick` 零命中） | — |

**两档的细节**（`GitWorkbenchSheet.kt:196-225`）：
- `sheetHeight = maxHeight * (if (full) 0.94f else 0.70f)`（第 200 行）—— 与 `git-mode-design.md` §3.1 的「半屏 516 / 全屏 778」是同一口径的两种写法（比例 vs 绝对 dp）。
- 阈值：累计 `drag` 超过 **±60 px** 才换档（第 217-218 行）；`drag` 不夹紧、不归零直到 `onDragEnd`。
- `change.consume()`（第 222 行）→ 抓握条上的纵向拖动**不会**滚到下面的内容。
- 命中区只有 24dp（第 211-213 行），注释自认「4dp 的视觉条手指够不着」。

#### 1.2.3 动效

| 元素 | 现状 | 证据 |
|---|---|---|
| 抽屉展开 / 收起 | **无动画**（`if (openKind == null) DockPill else { 遮罩 + WorkbenchSheet }` 硬切） | `GitWorkbenchSheet.kt:93-127` |
| 半屏 ⇄ 全屏 | **无动画**：`sheetHeight` 变了直接 `.height(sheetHeight)`，没有 `animateDpAsState` / `animateContentSize` | `GitWorkbenchSheet.kt:200`、`205` |
| 段切换（工作区 ⇄ 提交图 …） | **无动画**：`TabRow` 换 `kind` → `GitPanelContent` 的 `when (kind)` 硬切；**没有 `PanelSwitcher`** | `GitWorkbenchSheet.kt:440-471`、`GitWorkspacePanel.kt:203-255` |
| 遮罩 | 固定 `Color.Black.copy(alpha = 0.55f / 0.28f)`（深 / 浅），无过渡 | `GitWorkbenchSheet.kt:103-107` |
| 骨架 / 三态 | `SkeletonRows` / `loadStateOf`，浮层不适用 120ms 延迟（面板族直接画骨架） | `GitWorkspacePanel.kt:299-333`；`CommitGraphPanel.kt:239-250`；`Motion.kt:321-330` |
| `PanelSwitcher` | **零调用点**（`grep PanelSwitcher app/src/main` 只命中 `PageTransitions.kt` 的定义与 `GitWorkspacePanel.kt:58` 的 KDoc） | 见 §2.11 |

**规格与实现不符（两处）**：
1. `git-mode-design.md` §3.3 写「展开 / 收起抽屉 = 抽屉整体高度过渡（70% ⇄ 94%，`tween(REVEAL_MS, EnterEasing)`）」与「面板尺寸变化 = `animateContentSize(tween(220, EnterEasing))`」→ 实现里两样都没有。
2. `GitWorkspacePanel.kt:58` 的 KDoc 写「档与档之间是同层切换 → `PanelSwitcher` 走 fade-through（不位移）」→ 实现里段切换没有 `PanelSwitcher`。

#### 1.2.4 让位（底栏 / IME / 手势条）

| 宿主 | 让位值 | 证据 |
|---|---|---|
| 代码页 | `val barReserved = LocalFloatingBarReservedHeight.current`；`sheetBottomInset = if (barReserved > 0.dp) barReserved else NonFloatingSheetGap(8.dp)` | `RepositoryScreen.kt:1918-1919`、`2251` |
| 文件页 | **写死 `bottomInset = 24.dp`**（注释：「文件页没有底部导航栏：只留手势条」） | `RepositoryFileViewer.kt:826-827` |
| 抽屉怎么用 | 展开态：动作条之后 `Spacer(Modifier.height(bottomInset))`（抽屉本体铺到屏底）；收起态：胶囊 `padding(bottom = bottomInset + 12.dp)` | `GitWorkbenchSheet.kt:262-264`、`97-100` |
| 内容区高度 | `Box(Modifier.weight(1f))` → `BoxWithConstraints { content(kind, maxHeight) }`（**不硬算常量**） | `GitWorkbenchSheet.kt:249-260` |
| IME | 抽屉族**零 IME 处理**（也没有输入框）；靠根宿主 `ImeContentHost` 的 `imePadding()` 抬整页 | `ImeInsets.kt:67-86`；`GitWorkbenchSheet.kt` 全文无 `imePadding` / `rememberImeVisible` |
| 手势条 | 代码页由 `barReserved`（含 `navigationBarsPadding()`）覆盖；文件页靠写死的 24dp | `NavigationShell.kt:241-251`；`RepositoryFileViewer.kt:827` |

#### 1.2.5 返回键

| 宿主 | 写法 | 证据 |
|---|---|---|
| 代码页 | `PageBackHandler(stage != GitPanelStage.Collapsed) { val next = panelBack(stage); Logger.ui("Git 工作台 ▸ 返回退档 …", GIT_WORKBENCH_LOG_TAG); onStageChange(next) }` | `RepositoryScreen.kt:1859-1866` |
| 文件页 | 一个 `PageBackHandler` 里按 `when` 分派：`page != None` → `page = None`；`gitPanelStage != Collapsed` → `panelBack`；否则 `requestExitEdit()` | `RepositoryFileViewer.kt:647-662` |

`PageBackHandler` 内部是 `BackHandler(enabled = shouldHandleBack(enabled, LocalPageActive.current))`（`PageTransitions.kt:652-655`）—— **退场 / 隐藏中的旧页自动放手**。抽屉长在 Tab 分支里，切 Tab 后它被 `KeepAliveTab` 的 `hiddenLayerIsolation` 隔离（`PageTransitions.kt:775-789`、`HiddenLayer.kt:49-63`），返回键不会被他 Tab 抢。

**`full`（半屏 / 全屏）不参与返回键**（`GitPanelStage.kt:25-27`）。

#### 1.2.6 选中态 / 开关态

| 控件 | 选中表达 | 语义角色 | 证据 |
|---|---|---|---|
| 段（`TabRow`） | 选中项底色 `Primer.BackgroundPrimary`、字重 `SemiBold`、字色 `TextPrimary`；未选中 `Color.Transparent` + `TextTertiary` | **无 `Role.Tab` / `selected`** | `GitWorkbenchSheet.kt:449-469` |
| 动作条 `ActionButton` | 无选中态；`enabled` 决定 `clickable(enabled = …)` 与字色 | 图标 `contentDescription = null`，靠下方文字 | `GitWorkbenchSheet.kt:527-562` |
| 「更多」 | Material `DropdownMenu`（自带语义） | ✓ | `GitWorkbenchSheet.kt:494-523` |
| 提交模式徽标 `ModeBadge` | 无选中态；`SuccessSurface` 底 + 绿点 | `clickable`，无 role | `GitWorkbenchSheet.kt:308-337` |
| 状态卡刷新 | 图标按钮 `contentDescription = action_refresh` ✓ | — | `GitWorkbenchSheet.kt:408-418` |

**对照**：悬浮底栏的格子**有**语义 —— `role = Role.Tab` + `.semantics { selected = item.selected }`（`FloatingBar.kt:236-245`）。这是仓库里已有的「选中态可读」范式，侧栏应照它做（§3.11）。

#### 1.2.7 三态 / 失败态与重试

| 层 | 做法 | 证据 |
|---|---|---|
| 快照闸门 | `if (!git.loaded) PanelAreaSkeleton(kind)`，**`loaded` ≠ `exists`** | `GitWorkspacePanel.kt:196-202`；`LocalRepoGitState.kt`（`loaded` 字段的 KDoc） |
| 内容区固定高 | 卡片形态 `panelViewAreaHeight(kind)`（340 / 330 / 280 / 260 dp）；抽屉形态由 `content(kind, maxHeight)` 给 | `GitWorkspacePanel.kt:286-291`；`GitWorkbenchSheet.kt:257-259` |
| 三态 | `loadStateOf(loading, count)`（`ui-kit/LoadState.kt:38-42`，`loading` 优先） | `CommitGraphPanel.kt:239`；`GitRefsPanel.kt`（`loadStateOf`）；`GitFileHistoryPanel.kt` |
| 空态 / 失败态 | 居中在固定内容区（`PanelEmptyArea`） | `GitWorkspacePanel.kt:267-270`；`CommitGraphPanel.kt:251-273` |
| 失败重试 | 提交图：`TextButton(onClick = { scope.launch { loadFirstPage() } })`（重试**重走择源 + 兜底**，不只重读当前来源） | `CommitGraphPanel.kt:256-258`、`147-152` |
| 引用树失败 | `failed = loaded == null`（**不折成空列表**）+ `Logger.warn` | `GitRefsPanel.kt:106-122` |
| 本地 diff 失败 | `DetailErrorRetry(onRetry = { reloadKey++ })`；浅克隆读不出时整屏换 `CommitDetailScreen` | `LocalDiffScreen.kt:98-129`、`134-143`、`150` |
| 分页 | 「加载更早」`PanelChip(enabled = !loadingMore)`；脚注如实说明截断 | `CommitGraphPanel.kt:302-381` |
| 取数时机 | `PageResumeEffect(...)`（首次组合 + 每次「隐藏 → 可见」+ 键变化） | `CommitGraphPanel.kt:228-230`；`GitRefsPanel.kt:97`；`PageTransitions.kt:620-644` |

#### 1.2.8 尺寸 / 语义 / 触控目标（现状数据）

| 项 | 值 | 证据 |
|---|---|---|
| 卡片形态面板宽 | `PANEL_WIDTH = 268.dp`（仅 `GitPanelViewHost` 用，抽屉不用） | `GitWorkspacePanel.kt:46`、`113-120` |
| 抽屉宽度 | `fillMaxWidth()`（通宽） | `GitWorkbenchSheet.kt:203-205` |
| 抽屉圆角 | `topStart/topEnd = 20.dp` | `GitWorkbenchSheet.kt:206` |
| 抓握条 | 命中 24dp / 视觉 `36×4.dp` ✗ | `GitWorkbenchSheet.kt:210-234` |
| 头部 × | `size(30.dp)` ✗ | `GitWorkbenchSheet.kt:299-303` |
| 段（`TabRow`） | `padding(vertical = 6.dp)` + 12sp ≈ 30dp ✗；`maxLines = 1` + `Ellipsis`（**英文会截断，不折行**） | `GitWorkbenchSheet.kt:451-467` |
| 动作条 | `height(46.dp)` **定高** ✗（< 48dp，且大字体下裁字）+ 图标 16dp + 标签 9.5sp | `GitWorkbenchSheet.kt:536-560` |
| 状态卡刷新 | `size(26.dp)` ✗ | `GitWorkbenchSheet.kt:412-417` |
| 模式徽标 | 约 24dp 高 ✗ | `GitWorkbenchSheet.kt:310-336` |
| `PanelChip` | `padding(horizontal = 9.dp, vertical = 5.dp)` + 11sp ≈ 26dp ✗ | `GitWorkspacePanel.kt:631-645` |
| 遮罩 | `clickable` → 进无障碍树的无字按钮（与 `CardDrawer` 的相反做法） | `GitWorkbenchSheet.kt:104-111` vs `ui-kit/CardDrawer.kt:123-130` |

---

### 1.3 两个宿主的对照（一张表看完差异）

| 维度 | 翻译球 + 面板 | Git 贴底抽屉 |
|---|---|---|
| 渲染层 | 应用根（盖住底栏） | 页面内容层（被底栏盖住） |
| 收起态 | 48dp 圆球（可拖动、右下角） | 贴底胶囊（`BottomCenter`，不可拖） |
| 展开态 | 288dp 宽面板，贴右下，**内容高（≤ maxPanel）** | 通宽抽屉，**两档高度**（70% / 94%） |
| 状态机 | 4 个 `mutableStateOf`（`pageBound` / `snapshot` / `settings` / `expanded`）+ `ballOffset` | 1 个 sealed `GitPanelStage` + 1 个手势 `full` |
| 遮罩 | 全屏 `clickable`，无色（`indication = null`） | 全屏 `clickable`，`Color.Black` α 0.28 / 0.55 |
| 遮罩盖住底栏 | **是**（底栏不可点） | **否**（底栏仍可点、可切 Tab） |
| 返回键 | **不接** | `PageBackHandler` + `panelBack`（两个宿主各一条） |
| 底栏让位 | 写死 `navBars + 76.dp` | 代码页读 `LocalFloatingBarReservedHeight`；文件页写死 24dp |
| 动效 | 几乎为零 | 几乎为零（`PanelSwitcher` / 高度过渡 / `animateContentSize` 全都没有） |
| 手势 | 球拖动（slop = `touchSlop`，`requireUnconsumed = false`） | 抓握条纵向拖动（±60px 吸附，`consume`） |
| 位置记忆 | 宿主级 `ballOffset`（px） | 无（胶囊固定 `BottomCenter`） |
| 宿主缝 | `TranslateHost.bubble: TranslateBubbleSession?`（`bind`/`unbind`/`update`） | 宿主直接传 `stage` / `onStageChange` / `actions` / `content` 槽 |
| 日志锚点 | **无**（`ui/translate/` 不打 `Logger`） | `GIT_WORKBENCH_LOG_TAG = "Git工作台"` + `LOG_ANCHORS` |
| 门控 | `pageBound && snapshot.on` | `showGitBubble(mode, relation)` + 文件页 `!editing` |

---

## 2. 不能带进侧边栏的做法

> 每条：**现象 → 证据 → 为什么在侧边栏里会出问题 → 侧边栏里应该怎么做**。

### 2.1 球与面板互斥（同一时刻只画一个）

- **现象**：面板展开时球不画、收起时面板不画；两者共用一个 `Column` 槽位。
- **证据**：`TranslateBubble.kt:245-257`（`if (host.expanded) TranslatePanel(...) else TranslateBall(...)`）；KDoc 第 91 行「悬浮球单击 → 展开工具面板，**球让位**（球与面板不同时出现）」；`modules-design.md` §1 第 82 行同口径。
- **为什么在侧边栏里会出问题**：侧边栏的三段是**同时在场**的（① 握柄段 / ② 组件段 / ③ 动作段），不存在「一个让位给另一个」。若照搬「互斥」思路（例如「组件页打开时隐藏图标列」），会得到一个**没有导航的组件页** —— 用户失去「换组件 / 收起」的出口，只能靠遮罩或返回键，与简报 §3.1「选中 = 该组件页正开着，再点一次收起」直接矛盾。
- **侧边栏应该怎么做**：互斥关系改成**「组件页 ⇄ 图标列」并存**：组件页覆盖正文（遮罩），但**图标列必须留在遮罩之上**（否则「再点一次收起」点不到）。实现要点：遮罩只覆盖「正文 + 组件页之间的空隙」，或把图标列的 z 序抬到遮罩之上；组件页本体不盖图标列。**唯一保留的互斥**是简报 §2 的「翻译宿主关掉『本页翻译』→ 侧栏整体消失」。

### 2.2 面板展开时的遮罩与正文可点性

- **现象**：全屏 `clickable` 遮罩，点任意处收起，同时挡正文误触。
- **证据**：`TranslateBubble.kt:224-232`（`Box(Modifier.fillMaxSize().clickable(interactionSource, indication = null) { host.collapse() })`）；`GitWorkbenchSheet.kt:102-111`（同形，带色）；KDoc `TranslateBubble.kt:93`「点面板之外的任意位置 → 同上（全屏透明遮罩，顺带挡住正文误触）」。
- **为什么在侧边栏里会出问题**（三条，各自独立）：
  1. **遮罩的 z 序决定底栏能不能点**。球在根层 → 遮罩盖住底栏（面板打开时底栏不可点）；抽屉在内容层 → 遮罩**不盖**底栏（底栏可点，切 Tab 时抽屉状态还留着，因为 `gitPanelStage` 住页面级）。侧边栏必须**明确选一个**，不能「照抄某一个」：
     - 挂根层（盖住底栏）：与简报 §3.9「侧栏动作段必须在悬浮底栏之上」相容，但**组件页打开时底栏不可点** → 用户失去「切 Tab 走开」这条出路，且底栏被遮罩压暗会被读成「底栏坏了」。
     - 挂内容层（不盖底栏）：底栏可点，但**点底栏切走时必须同步收起组件页 + 清选中态**（简报 §3.1 的「外部关闭」），否则回来时组件页还开着而用户以为已关。
  2. **`clickable` 遮罩同时吃掉滚动**。`clickable` 的点击识别器在 Main pass 消费按下，底下的列表 / WebView 收不到 → 遮罩上**不能滚正文**。参考 App 与 M3 modal side sheet 都是「遮罩挡住正文交互」，这与简报 §2「组件页：覆盖正文 + 有遮罩」一致；但侧边栏**本体**（非组件页）若是覆盖态，**不能**带遮罩（否则正文右侧 61dp 内的链接 / 代码行 / 长按选择全废）。
  3. **遮罩会进无障碍树**。`clickable` 无 role 无文字 → TalkBack 读到一个「没有标签的按钮」。仓库里已有相反的成熟做法：`CardDrawer` 用 `pointerInput { detectTapGestures { close() } }`，注释写「它没有文字，不该在无障碍树里多出一个『没有一个字的按钮』」（`ui-kit/CardDrawer.kt:123-130`）。
- **侧边栏应该怎么做**：
  - **侧栏本体**（展开态、60–61dp）：**无遮罩**；只覆盖正文右侧一条，正文其余部分照常可点可滚。**用户 2026-12-07 已裁决让位方式＝覆盖**（推挤为备选，§0.1 第 3 条）—— 覆盖档必须无遮罩，否则正文右侧那条与整屏遮罩叠起来就是「展开侧栏＝正文全废」。
  - **组件页**：有遮罩（用户 2026-12-06 已裁决），遮罩用 `pointerInput { detectTapGestures { close() } }`（不进无障碍树），点遮罩 = 关闭组件页 + 清选中态。
  - 遮罩必须**消费**指针（`detectTapGestures` 默认消费），并明确「遮罩上不滚正文」；若要「遮罩上仍可滚正文」（`modules-design.md` §1 的「倾向覆盖但无遮罩」已被用户裁决推翻），需要另一条实现（遮罩只拦点击不拦滚动 = 用 `pointerInput` 在 `PointerEventPass.Initial` 只消费 down），**不建议**：与「modal side sheet 必须先关掉才能操作正文」的语义冲突。
  - 遮罩色走 `Primer` 角色（现状 `Color.Black.copy(alpha = …)` 绕过了 `ThemeConvergenceTest`，见 §2.15）。

### 2.3 拖动与页面滚动的手势冲突

- **现象**：球的拖动识别器用 `awaitFirstDown(requireUnconsumed = false)` + `viewConfiguration.touchSlop`。
- **证据**：`TranslateBubble.kt:288-311`（第 290 行 `requireUnconsumed = false`；第 301 行 touchSlop；第 307 行 `change.consume()`）。
- **为什么在侧边栏里会出问题**：
  1. `requireUnconsumed = false` 在根层最上面无害，但**握柄若与正文同层（或握柄的命中区比视觉大）**，这条会让握柄**抢走**正文上的按下 —— 表现为「在正文右侧滑动列表时握柄跟着跑」。`HiddenLayer.kt:31` 的注释已经把这条机理写清楚：隐藏层靠 `PointerEventPass.Initial` 消费 + 子节点 `awaitFirstDown(requireUnconsumed = true)` 才挡得住。
  2. `touchSlop` 与页面滚动**同阈值**：握柄在 48dp 命中区里，用户的「想滚正文」和「想拖握柄」在同一次按下里无法区分；参考 App 的握柄只有 6×44dp，命中区小是它的天然优势，侧边栏把命中区扩到 48dp 就会踩这条。
  3. 抽屉抓握条的 `detectVerticalDragGestures` + `change.consume()`（`GitWorkbenchSheet.kt:214-225`）在 24dp 条上没问题，但**握柄是竖向 44dp、拖动方向含横向换边** —— 纵向拖动（调位置）与横向拖动（换边）在同一次手势里要分流，现有 `detectVerticalDragGestures` 做不到（它只认纵向）。
- **侧边栏应该怎么做**：
  - 握柄的按下用 `awaitFirstDown(requireUnconsumed = true)`；**只有握柄自己的命中区接指针**，覆盖层容器本身不挂 `pointerInput`（收起态必须完全穿透，见 §3.4）。
  - 拖动阈值用 `viewConfiguration.touchSlop`（**不自定义**，与正文滚动一致），超过才进入拖动态；拖动态里 `change.consume()`，避免同时触发正文滚动。
  - 方向分流：**先按主位移方向判定**（`|dx| > |dy|` → 换边候选；否则 → 纵向调位置），判定在越过 slop 的那一帧做一次，之后锁定；不要用两个 `detect*DragGestures` 并列（会互相抢）。
  - 命中区 ≥ 48dp 宽（视觉 6×44dp），但**命中区只在握柄自身**，不铺成一条侧边栏宽的透明条（否则正文右侧 48dp 全废）。

### 2.4 两档拖动的高度档位（半屏 / 全屏）

- **现象**：`full: Boolean` 手势态，`sheetHeight = maxHeight * (0.94 | 0.70)`，松手按累计 `drag` ±60px 吸附；**无动画**。
- **证据**：`GitWorkbenchSheet.kt:196-225`；`GitPanelStage.kt:25-27`（「`full` 是抽屉自己的手势态，不进这里 —— 它不影响返回键，也不该被宿主读到」）；`git-mode-design.md` §3.1 第 133 行（「抓握条上下拖、松手按 60dp 吸附」）。
- **为什么在侧边栏里会出问题**：
  1. **侧边栏是纵向的**，「高度档位」在侧栏里没有对应物 —— 简报 §4 已写明「两档拖动 → 侧栏展开 / 收起（**取消高度档位**）」。若照搬，会变成「侧栏高度 70% / 94%」，那既不是参考 App 的形态，也让 ③ 动作段的位置在两档之间跳。
  2. **档位是手势态、不进状态机**，这条设计在抽屉里成立（因为它不影响返回键）；但侧栏的「展开 / 收起」**必须**进状态机（简报 §3.2 的返回顺序里有「侧栏收起」这一档）→ 现有 `GitPanelStage` 的「两态 + 一个手势态」结构不能照抄。
  3. **`full` 存在 `WorkbenchSheet` 内部的 `remember` 里**（`GitWorkbenchSheet.kt:196`）→ 抽屉一离开组合（收起 / 切 Tab 隐藏后再回来）档位就丢。侧栏若把「停靠边 / 纵向位置 / 展开态」放在组件内部 `remember`，会重演 `GitWorkbenchWiringTest` 的 `面板档位住在页面级` 那条钉子防的事故。
  4. **换档无动画**（`.height(sheetHeight)` 硬切）而规格写的是 `tween(REVEAL_MS, EnterEasing)`（`git-mode-design.md` §3.3）→ 侧栏若照抄实现，会把「规格有、实现没有」一起带过去。
- **侧边栏应该怎么做**：取消高度档位；「展开 / 收起」是**状态机里的一档**（`RailStage.Collapsed / Expanded / ComponentPage(kind) / SubPage(...)`），停靠边与纵向位置是**会话级**状态（不是组件内 `remember`）。任何尺寸 / 位移变化都过 `MotionRuntime.duration(...)`，不做回弹（`Motion.kt:82-83`「元素级都不做回弹」）。

### 2.5 抽屉与悬浮底栏的让位（含「根层读不到让位值」）

- **现象**：代码页抽屉读 `LocalFloatingBarReservedHeight`（`RepositoryScreen.kt:1918-1919`）；翻译球写死 `navBars + 76.dp`（`TranslateBubble.kt:184`）。
- **证据**：
  - 壳子下发：`NavigationShell.kt:72`（`val LocalFloatingBarReservedHeight = compositionLocalOf { 0.dp }`）、`211-213`（`onSizeChanged` 量出来的 `reservedBottom`，量不到退回名义值）、`223-227`（`provides if (imeVisible) 0.dp else reservedBottom`）。
  - 代码页读取点：`RepositoryScreen.kt:1918`；消息页 `NotificationScreen.kt:1160`；决策页 `DecisionComponents.kt:283`；列表尾部 `FloatingBarAwareLists.kt:57`。
  - 钉子：`FloatingLayeringTest.kt:88-115`（抽屉必须读它、不许写死 72dp、`NonFloatingSheetGap = 8.dp` 要有名字）；`GlassBackdropTest` 第十三条。
- **为什么在侧边栏里会出问题**：
  1. **根层读不到**。`LocalFloatingBarReservedHeight` 的 Provider 在 `FloatingNavigationShell` **内部**（`NavigationShell.kt:223-227`），而 `TranslateBubble` 挂在 `MainActivity` 根部、在 `NavigationShell` **之外**（`MainActivity.kt:139-148`）→ 它读到的恒是默认 `0.dp`。侧边栏若沿用「根层覆盖层」的位置，就**拿不到实测让位高度**，只能像球一样写死 —— 这正是简报 §3.9 点名禁止的。
  2. **写死值的账已经算错过一次**。`FloatingLayeringTest.kt:24-25` 的注释：「写死的那份与实测差一截（72dp vs ≈88dp，P1-5）」；`RepositoryScreen.kt:1907-1917` 的注释把 72 / 8 的旧账与实测（≈88dp，含 `navigationBarsPadding()` + 上下 8dp + 栏高）逐项对过。
  3. **让位值随 IME 翻 0**（`NavigationShell.kt:226`）→ 侧栏底端在键盘升降时跳一次。
  4. **文件页写死 24dp**（`RepositoryFileViewer.kt:827`）是「这一页没有底栏」的特例；侧栏若同时服务代码页 / 文件页，不能把它当通用值。
- **侧边栏应该怎么做**（两条路，必须裁决）：
  - **A（推荐）**：侧栏挂在 `NavigationShell` 的**内容层**（与抽屉同层），底端抬到 `LocalFloatingBarReservedHeight.current` 之上 → ③ 动作段永远在底栏上方可见，底栏仍可点（与抽屉一致）。代价：侧栏不盖底栏（z 序），需要处理「点底栏切走 → 同步收起组件页 + 清选中态」。
  - **B**：侧栏挂根层（与球同层），并把 `LocalFloatingBarReservedHeight` 的 Provider **提到 `MainActivity` 根部**（或在根层另下发一份同名 local）→ 侧栏可盖住底栏。代价：改 `NavigationShell.kt` 的下发位置会撞三支源码级钉子（`FloatingLayeringTest`、`GlassBackdropTest` 第十三条、`ImeInsetsTest` 的 `navigation shell composes bar visibility with ime`），且「组件页打开时底栏不可点」需要明确接受。
  - 无论 A / B：**禁止写死任何 dp**；纵向钳制读「实测栏高」，首帧退回名义值 `FloatingBarReservedHeight`（`NavigationShell.kt:54`）。

### 2.6 键盘弹起时的抽屉行为

- **现象**：抽屉族零 IME 处理；整页靠根宿主 `ImeContentHost` 的 `imePadding()` 抬到键盘上沿；键盘可见时底栏自己收起（`navigationBarVisible`）且让位值下发 0。
- **证据**：`ImeInsets.kt:55-56`（`navigationBarVisible(barVisible, imeVisible) = barVisible && !imeVisible`）、`67-86`（根宿主 `imePadding()` + `consumeWindowInsets(navigationBars)`）；`NavigationShell.kt:130-139`、`151-152`、`226`；`ImeInsetsTest` 的真值表与 `navigation shell composes bar visibility with ime`。
- **为什么在侧边栏里会出问题**：
  1. **抽屉里没有输入框**，所以这一族对 IME 是「恰好没事」，不是「处理过」。简报 §3.8 要求「组件页里的输入（Git 提交信息等）键盘弹起时让位」→ 侧栏要**新增**一条真实路径，而现有抽屉**没有可抄的样板**（`GitWorkbenchSheet.kt` 全文无 `imePadding` / `rememberImeVisible`）。
  2. **组件页若是 `Dialog`（像 `CardDrawer`）**，它拿不到 Activity 根的 `imePadding` → 必须自己补（`CardDrawer.kt:104-121`：`.imePadding()` + 键盘可见时 `consumeWindowInsets(navigationBars)`）。侧栏组件页若做成 Dialog 而忘了这一条，输入框会被键盘盖住；`ImeInsetsTest` 的 `dialog windows pad themselves` 只钉了 `CardDrawer` 与 `RepoRelationSheets` 两个文件，新增 Dialog 必须登记。
  3. **让位值在 IME 可见时翻 0** → 侧栏底端会下移（§2.5 第 3 点）；若侧栏同时是「贴底动作段」，键盘弹起时动作段会贴到键盘上沿 —— 语义上对（底部已是键盘），但**必须与「底栏收起」同一帧**，否则动作段会先跳一次再被键盘抬一次。
  4. **`ImeInsetsTest.everyInputFileDeclaresItsImeOwner`** 是**精确集合断言**（`EXPECTED_INPUT_FILES`，`ImeInsetsTest.kt:177-190`）→ 侧栏组件页一旦含 `OutlinedTextField` / `BasicTextField` / `TextField(`，必须登记归属，否则测试直接红。
- **侧边栏应该怎么做**：
  - 组件页**不做 Dialog**（留在 Activity 组合树里）→ 继承根宿主的 `imePadding()`，零额外处理；这是最省事也最不容易错的一条。
  - 若必须 Dialog：照 `CardDrawer.kt:104-121` 抄「`imePadding()` + IME 可见时 `consumeWindowInsets(WindowInsets.navigationBars)`」，并在 `ImeInsetsTest` 登记。
  - 组件页里的输入框聚焦时：**不要**让侧栏整体上移超过必要量（侧栏是纵向的，上移会把 ① 握柄段顶出屏幕）→ 建议只让组件页内容区收缩（`heightIn(max = 可用高)` + 内部滚动），① ③ 两段位置不动。
  - 侧栏底端的让位值用「不随 IME 翻转」的语义：要么读 `LocalFloatingBarReservedHeight`（接受翻 0），要么在侧栏里把「栏高」与「键盘」分开算（`WindowInsets.navigationBars` + 名义栏高）—— **但后者就是写死**，只在 IME 场景下可接受，需在规格里写明。

### 2.7 返回退档链路

- **现象**：Git 抽屉两个宿主各挂一条 `PageBackHandler` + `panelBack`（展开 → 收起，收起时不动）；翻译面板**完全不接返回键**。
- **证据**：`RepositoryScreen.kt:1859-1866`；`RepositoryFileViewer.kt:647-662`；`GitPanelStage.kt:75-78`；`PageTransitions.kt:652-663`（`PageBackHandler` = `BackHandler(enabled = shouldHandleBack(enabled, LocalPageActive.current))`）；钉子 `GitPanelStageTest.kt:122-134`（两个宿主都必须用 `panelBack`）、`BackConsumptionTest`（禁裸 `BackHandler`，`allowed` 只有 3 个文件）。
- **为什么在侧边栏里会出问题**：
  1. **翻译面板这条链路是空的**：面板展开时按返回 → 直接走页面返回（关掉正文页）→ 用户「想收起面板」却把页面关了。侧边栏不能继承这个缺口。
  2. **简报 §3.2 的链条比 `panelBack` 深一层**：「子页 → 组件页 → 侧栏收起 → 页面返回」。现有 `panelDepth` 只有 0 / 1（`GitPanelStage.kt:69-72`），`panelBack` 只能「展开 → 收起」。侧栏需要 0 / 1 / 2 / 3 四档（收起 / 侧栏展开 / 组件页 / 子页），`panelDepth` / `panelBack` / `panelDirection` 三个纯函数与 `GitPanelStageTest` 的四条断言都要重写。
  3. **根层覆盖层 + `PageBackHandler` = 永远抢返回键**。`LocalPageActive` 的默认值是 `true`（`PageTransitions.kt:565`），`LocalPageActiveState` 默认 `mutableStateOf(true)`（第 581-583 行）。侧栏若挂根层又不自己 provide `LocalPageActive`，它的 `PageBackHandler` 会在**任何页面**上赢过页面自己的处理器 —— 表现是「在别的 Tab 按返回，侧栏先收起 / 或什么都不发生」。
  4. **`PageResumeEffect` 的语义在根层失效**：它靠 `LocalPageActiveState` 的「隐藏 → 可见」边沿重跑（`PageTransitions.kt:620-644`）；根层拿到的是恒 `true` 的默认 State → 组件页只在键变化时重取，「切走再回来」不会重读。现有四个档的取数全走 `PageResumeEffect`（`CommitGraphPanel.kt:228`、`GitRefsPanel.kt:97`、`GitFileHistoryPanel`），侧栏若把它们搬到根层覆盖层里，**必须自己 provide 一份 `LocalPageActiveState`**，否则「回到组件页不刷新」会静默发生。
  5. **`full` 不参与返回键**这条在侧栏不成立（侧栏没有 `full`），但「手势态不进状态机」的原则要保留给「停靠边 / 纵向位置」。
- **侧边栏应该怎么做**：
  - 侧栏自己 provide `LocalPageActive` / `LocalPageActiveState`（值 = 「侧栏当前是否挂在可见页面上」），再挂 `PageBackHandler(enabled = stage != Collapsed)`；**不许裸 `BackHandler`**（`BackConsumptionTest` 全目录扫）。
  - 退档纯函数扩成四档，并**沿用 `panelDepth` / `panelBack` / `panelDirection` 的形状**（纯函数 + 单测），把 `GitPanelStageTest` 的断言按新深度重写；`gitPanelStageLogName` 的「稳定中文 + 可 grep」约定保留（`GitPanelStage.kt:95-105`）。
  - 两个宿主（代码页 / 文件页）+ 翻译宿主各接一次，源码级钉子照 `GitPanelStageTest.两个宿主都用 panelBack 退档` 的模板扩到三个宿主。
  - 退场 / 隐藏中的侧栏组件页必须放手（`shouldHandleBack`），否则「连按两次返回」的第二次会被退场中的组件页吃掉（`PageTransitions.kt:549-563` 的原话）。

### 2.8 面板内「边加载边长高」

- **现象（两处，都还在）**：
  1. 翻译面板：`ActionRow` 的「重试」条件出现 → 4 项变 5 项 → `chunked(2)` 从 2 行变 3 行 → 面板高度 +1 行。面板高度是 `heightIn(max = maxPanel)` 下的**内容高**（不是固定高）。
  2. 抽屉：内容区高度来自 `BoxWithConstraints`（`GitWorkbenchSheet.kt:257-259`）→ 两档各自固定，**这一条已经修好**；但 `GitWorkspaceBody` 的八枚胶囊 `FlowRow` 在英文 / 大字体下会多折一两行，而盒子是 `clipToBounds()` 的固定高 → **静默裁掉**（`GitWorkspacePanel.kt:281-284` 的注释自认）。
- **证据**：`TranslateBubble.kt:423-431`（`listOfNotNull(if (snapshot.blocked) … else null, …)`）、`628-651`（`actions.chunked(2)`）、`352-360`（`heightIn(max = maxHeight)`）；`GitWorkspacePanel.kt:190-196`（固定高 + `clipToBounds`）、`281-291`（`panelViewAreaHeight` 的 340dp 与「被静默裁掉」）；`git-mode-design.md` §3.5；钉子 `GitWorkbenchWiringTest.占位：立刻现身、与内容等高、三态分明`（`GitWorkbenchWiringTest.kt:317-365`）。
- **为什么在侧边栏里会出问题**：
  1. 侧边栏的 ③ 动作段是**图标列**，高度由「图标数 × 间距」决定。「重试（失败时才出现）」会让动作段**高度跳一格**；若同时播错峰入场，就是「失败一次 → 整列重播一次」。
  2. 组件页（覆盖正文）若沿用「内容高 + `heightIn(max)`」，会在取数到达时**撑高 / 变矮**，用户正在读的正文被遮罩压着的面积跟着变 —— 这正是 §3.5 修掉的那一类。
  3. 侧栏是**纵向窄条**，宽度只有 56–64dp（组件页上限 2/3 屏宽）；翻译面板那套「288dp 宽 + `chunked(2)` 网格」在组件页里会折成更多行 → 高度变化更频繁。
- **侧边栏应该怎么做**：
  - **组件页内容区固定高**（沿用 `panelViewAreaHeight` 的思路，但按组件页的可用高度算），骨架 / 空态 / 内容 / 失败都在同一个盒子里；骨架行数按实测高度算（`skeletonRowsFor(areaDp, rowDp, gapDp)`，`Motion.kt:393-397`），浮层传 `skeletonDelayMs = 0`（`Motion.kt:321-330`、`ElementMotion.PLACEHOLDER_DELAY_MS` 的说明）。
  - **动作段固定槽位**：③ 段按固定枚数布局（例如 3 槽），「重试」出现时**替换**同槽位的另一枚或占用预留槽，**不改变段高**；若坚持「出现才画」，则只对新出现的那一枚播入场、其余不动，且段高允许变化（要在规格里写明代价）。
  - **条件件**（简报 §1 的「有图片 → 看图 / 代码块多 → 代码保护 / 长文 → 分片进度」）会让 ② 组件段的**枚数**变化 → 同样要么固定槽位、要么接受段高变化 + 只对新枚播入场。

### 2.9 状态不同步导致「面板说谎」

- **现象**：面板上的一部分控件读**页面真源**（`snapshot.on` / `snapshot.status` / 进度），另一部分读**原生设置镜像**（`host.settings`），而镜像只在 `bind` 与面板自己的 `persist` 时刷新。
- **证据**：
  - 两套真源同屏：`TranslateBubble.kt:367`（`ToggleRow(…, snapshot.on)`）vs `379-419`（`settings.dual` / `style` / `target` / `enabled` / `persist` / `protect`）。
  - 镜像只在两处更新：`bind`（`TranslateBubble.kt:131`）与 `applySettings`（`159-161`，只由面板的 `persist` 调）。
  - 设置页**不通知宿主**：`TranslateSettingsScreen.kt` 的 12 处写（`439` `setEnabled`、`455` `setProvider`、`732` `setTarget`、`748/757/766` `setMatchPolicy`、`779/788` `setDual`、`801/810/819` `setStyle`、`832` `setProtect`、`848` `setPersist`）全部只调 `TranslateSettings.setX(context, …)`，**没有** `applySettings` / `host.command` / `LocalTranslateBubbleHost`。
  - `bind` 的键是 `(webView, translateBubble, translateHost)`（`ReadmeWebView.kt:441`），WebView 有 holder 复用（`ReadmeWebView.kt:470-490`）→ **切到设置页再回来不会重新 `bind`**。
  - 页面回推有 150ms 节流（`01-core.js:43`、`256-276`）。
- **为什么在侧边栏里会出问题**：
  1. 「设置页改了目标语言 → 回到正文页 → 侧栏『设置』组件里还显示旧语言」是**必然**发生的（镜像没刷新），而侧栏的组件页比现在的面板更像「当前生效的设置」→ 说谎更严重。
  2. 页面真源与原生镜像**不同步**时，侧栏会出现「① 段『本页翻译』开关显示开、② 段『设置』里总开关显示关」这种自相矛盾（现状面板也有：KDoc `TranslateBubble.kt:409-412` 记录了用户报过的「开关显示已关，页面还在翻、悬浮球还在」）。
  3. 侧栏的**组件段**要按页面声明重算（简报 §3.10），而组件段的条件件读 `TranslatePageSnapshot`（`modules-design.md` §1 第 136 行）→ 快照缺字段时条件件会误判（现有快照只有 `on/status/translated/candidates/chars`，**没有**图片数 / 代码块数 / 是否长文）。
- **侧边栏应该怎么做**：
  - **设置镜像改为「读时取」或「订阅」**：① 侧栏组件页每次进入读一次 `TranslateSettings.read(context)`（设置页的写与它同一份 `SharedPreferences`）；② 或给 `TranslateSettings` 加一个 `Flow` / `StateFlow` 让宿主订阅；③ 最省事：把设置页的写入口统一走一个 `TranslateSettings.apply(context) { … }` 并在宿主侧 `LaunchedEffect` 观察一个版本号。**现状的 `bind` 一次性快照不能带过去**。
  - **「本页翻译」保持读页面真源**（`snapshot.on`），点击后立即下发命令、**不做本地乐观翻转**（页面 ≤150ms 回推）；若要乐观，必须同时有一个「等待页面确认」的显式态，否则会出现两个真源打架。
  - 组件段的条件件要**新增快照字段**（图片数 / 代码块数 / 长文标记）：`TranslatePageSnapshot`（`TranslatePageProtocol.kt:23-71`）+ `01-core.js` 的 `snapshot()`（第 235-243 行）+ `TranslatePageProtocolTest` 的解析用例（缺字段走默认、坏 JSON 返回 null、不认识的状态字回落 `idle`）**三处同步**，并保持「不可信输入」的容错口径。

### 2.10 写死 80dp / 76dp / 24dp / 8dp 之类的让位值

- **现象与证据**（逐个）：

| 写死的值 | 位置 | 注释 / 钉子 |
|---|---|---|
| `BOTTOM_SAFE_EXTRA = 76.dp` | `TranslateBubble.kt:183-184` | 注释：「系统导航栏 + 仓库页底栏 56dp + 间隙（与 GitBubblePanel 的 edgePadding 同源）」—— 底栏早已不是 56dp，注释已过期 |
| `TOP_SAFE_EXTRA = 56.dp` | `TranslateBubble.kt:186-187` | 「状态栏 + 顶部栏」 |
| `bottomInset = 24.dp` | `RepositoryFileViewer.kt:826-827` | 「文件页没有底部导航栏：只留手势条」 |
| `NonFloatingSheetGap = 8.dp` | `RepositoryScreen.kt:2244-2251` | 注释仍写「**占位形态**」，而占位形态 2026-12-06 已删除（`NavigationShell.kt:84-86`）→ 现在只在 `barReserved == 0`（= IME 可见）时命中；**且被 `FloatingLayeringTest.kt:104-107` 钉着字面量** |
| `FloatingBarReservedHeight = 8*2 + GlassBackdrop.ContainerHeight` | `NavigationShell.kt:54` | 只作**首帧名义值**（`NavigationShell.kt:203-213`），不是让位值 |
| 抽屉两档 `0.70f / 0.94f`、吸附 `±60f` | `GitWorkbenchSheet.kt:200`、`217-218` | `git-mode-design.md` §3.1 写「半屏 516 / 全屏 778」 |

- **为什么在侧边栏里会出问题**：
  1. 侧栏是**纵向**的，它的让位主要在**底端**（动作段要在底栏之上）与**顶端**（握柄段不能进状态栏）；写死的值在机型 / 分屏 / 横屏 / 三键导航下都会错（`liquid-glass-nav-design.md` §九「为什么用『量』而不是推算」已经论证过一遍）。
  2. `76dp` 的注释已经与现状不符（底栏 56dp → 现在的悬浮胶囊 + `navigationBarsPadding()` + 上下 8dp ≈ 88dp），照抄会把一个**已知过期**的数带到新形态。
  3. `NonFloatingSheetGap` 的存在会让侧栏在「IME 可见」时拿到 8dp（`RepositoryScreen.kt:1919` 的 `else` 分支）—— 侧栏若沿用这个 `if/else`，等于把一条已死的分支带进新形态。
- **侧边栏应该怎么做**：
  - 底端让位一律读 `LocalFloatingBarReservedHeight.current`（并接受 IME 时为 0 的语义，见 §2.6）；顶端让位读 `WindowInsets.statusBars`（球已经这么做，`TranslateBubble.kt:201`）+ 一个**具名**的顶部栏常量（若侧栏要避开页面顶栏），不写裸数字。
  - 侧栏若挂根层（§2.5 的 B 方案），必须先把让位值的 Provider 提到根，否则**没有**可读的值。
  - `NonFloatingSheetGap` 这条要么在侧栏里彻底不用（推荐），要么保留字面量以免 `FloatingLayeringTest` 假红 —— 两条都要在规格里写明（§4.6）。

### 2.11 段切换「无动效」与 `PanelSwitcher` 零调用点（额外发现）

- **现象**：`git-mode-design.md` §3.3 与 `GitWorkspacePanel.kt:58` 的 KDoc 都说段切换走 `PanelSwitcher` 的 fade-through；实现里 `PanelSwitcher` **在 `app/src/main` 零调用点**（只有 `PageTransitions.kt:465-497` 的定义与两处 KDoc 提及）。
- **证据**：`grep PanelSwitcher app/src/main` → `PageTransitions.kt:88 / 458 / 466 / 873` + `GitWorkspacePanel.kt:58`；`GitWorkbenchSheet.kt:440-471`（`TabRow` 换 `kind`）+ `GitWorkspacePanel.kt:203-255`（`when (kind)` 硬切）。
- **为什么在侧边栏里会出问题**：侧栏的 ② 组件段是**图标列**，组件页之间是「换组件」而不是「换段」；若规格照抄「`PanelSwitcher` fade-through」，落地时会发现这个原语**没人用**（它的 `depthOf` 语义也不适配「组件页 ⇄ 组件页」），并且 `PageTransitionsTest` 钉着「全文件三处 `LocalPageActive provides`」（`PageTransitionsTest.kt:91-103`）—— 删掉 `PanelSwitcher` 会让那支钉子红。
- **侧边栏应该怎么做**：组件页切换用 `PanelSwitcher`（同层 → `TransitionKind.Light` = fade-through，`PageTransitions.kt:477-483`）**并真正接上**；或者另写一个组件页切换原语，但要同步改 `PageTransitionsTest` 的「三处」计数。**不要**在规格里写一个「已经有、其实没有」的动效。

### 2.12 遮罩 / 开关 / 分段的语义缺失（额外发现，TalkBack）

- **现象**：两个宿主的遮罩都用 `clickable`（进无障碍树的无字按钮）；翻译面板的 `MiniSwitch` / `SegRow` 与抽屉的 `TabRow` 都没有 `Role` / `selected` / `toggleable` 语义。
- **证据**：`TranslateBubble.kt:227-231`（遮罩）、`564-583`（`MiniSwitch`）、`606-623`（`SegRow` 选项）；`GitWorkbenchSheet.kt:104-111`（遮罩）、`449-469`（`TabRow`）；反面范式：`ui-kit/CardDrawer.kt:123-130`（遮罩用 `detectTapGestures`，注释「不该在无障碍树里多出一个『没有一个字的按钮』」）、`FloatingBar.kt:236-245`（`role = Role.Tab` + `.semantics { selected = … }`）。
- **为什么在侧边栏里会出问题**：简报 §3.11 要求「侧栏的语义角色、选中态、开关态可读；组件页焦点不逃到正文」。侧栏是**常驻**的（不像浮层那样只在打开时存在），语义缺失会一直在；且「选中态」是侧栏的核心交互（§3.1），读不出来等于功能不可用。
- **侧边栏应该怎么做**：见 §3.11（逐控件给角色）。

### 2.13 宿主绑定不随可见性（保活 Tab 下控件跨 Tab 残留）

- **现象**：`pageBound` 只由 `bind` / `unbind` 驱动，而 `bind` / `unbind` 挂在 `DisposableEffect(webView, translateBubble, translateHost)` 上（`ReadmeWebView.kt:441-452`）；`TabSwitcher` 是**保活**的（`PageTransitions.kt:720-744`），隐藏的 Tab **仍在组合树里**（`KeepAliveTab` 只摘绘制 / 语义 / 指针 / 焦点，`PageTransitions.kt:757-790`、`HiddenLayer.kt:49-63`）。
- **证据**：README 在 `TabSwitcher` 的 `RepoPage.Overview` 分支里（`RepositoryScreen.kt:1336-1344` → `RepositoryOverviewScreen.kt:254` 的 `ReadmeWebView(`）。
- **为什么在侧边栏里会出问题**：侧栏是**常驻**的，比球更容易暴露这条 —— 从「概览」切到「代码」Tab，`pageBound` 仍是 `true`、`snapshot.on` 仍是 `true` → 侧栏会**继续画在代码页上**（球今天就有这个风险）。侧栏的 ① 段还带「本页翻译」开关，跨页残留会被读成「这一页也在翻译」。
- **侧边栏应该怎么做**：侧栏的可见性必须叠一层**页面可见性**：`pageBound && snapshot.on && LocalPageActive.current`（或宿主传进来的 `pageActive`）。由于侧栏可能挂根层（拿不到 `LocalPageActive`），更稳的做法是**由宿主显式下发**「当前页是不是正文页 / 页面类型是什么」（`PageKey`），侧栏据此决定「存不存在」与「组件段是什么」（简报 §3.10 的「组件段按页面声明重算」本来就要求这个）。
- **未验**：这条是读代码推的（保活 + `DisposableEffect` 的键不含可见性），需要真机确认「切 Tab 后球是否还在」（§5）。

### 2.14 触控目标 < 48dp 与定高裁字（额外发现）

- **现象**：两个宿主的可点区域大量 < 48dp；动作条是 `height(46.dp)` **定高** + `maxLines = 1`。
- **证据**：见 §1.1.9 与 §1.2.8 的两张表（`TranslateBubble.kt:456-464 / 556 / 567 / 634-644`；`GitWorkbenchSheet.kt:210-234 / 299-303 / 451-467 / 536-560 / 412-417 / 310-336`；`GitWorkspacePanel.kt:631-645`）。
- **为什么在侧边栏里会出问题**：简报 §3.6 要求「触控目标 ≥ 48 dp；大字体（130%–200%）下图标列不折行、组件页文字不溢出」。侧栏的 ② 段间距只有 ≈52dp（参考帧实测），**48dp 命中区 + 52dp 间距只留 4dp 余量**；③ 段若也要 ≥48dp 且与底栏让位，段高会显著大于参考 App。
- **侧边栏应该怎么做**：图标命中区 48×48dp、间距 ≥ 52dp（纵向），视觉图标 18dp；组件页里的行按设置页的 6 种行型（`NavRow` / `SwitchRow` / …，48dp，`settings-design.md` §4/§5）而不是自制 36dp 行；`LargeTextLayoutTest` 的清单要登记侧栏文件（现在 `GitWorkbenchSheet.kt` / `TranslateBubble.kt` 都不在清单里，是盲区）。

### 2.15 遮罩色写死 `Color.Black`（额外发现，深色）

- **现象**：抽屉遮罩 `Color.Black.copy(alpha = if (dark) 0.55f else 0.28f)`（`GitWorkbenchSheet.kt:103-107`）；翻译遮罩无色。
- **为什么在侧边栏里会出问题**：`ThemeConvergenceTest` 只拦「一批浅色专属 8 位值」与「6 位十六进制」（`app/src/test/java/com/branchbase/ui/repository/ThemeConvergenceTest.kt:37-46`、`91-103`），**拦不住 `Color.Black.copy(alpha = …)`** → 侧栏若照抄，深浅两套遮罩会绕过「Primer 单一真源」（`branchbase-ui` skill 硬规则 3）。
- **侧边栏应该怎么做**：遮罩色走 `Primer` 的 scrim 角色（没有就在 `theme-api/.../theme/Color.kt` / `ThemePalette.kt` 加一个角色，深浅各一），调用处只挑语义。侧栏底色同理：简报 §3.7 要求「侧栏底与正文底必须可区分」，参考 App 浅色用灰青 `(222,232,233)` → 走主题表面角色，不写死。

---

## 3. 三段式下的交互建议（对应简报 §3 的 12 条）

> 每条给**可执行口径**（状态 / 阈值 / 时长 / 命中区 / 语义角色）+ 风险。动效常量一律进 `ElementMotion`（`ui-kit/.../theme/Motion.kt`），调用处只挑语义、时长过 `MotionRuntime.duration(...)`（`MotionLevel.kt:213-218`），动画值在 `graphicsLayer {}` 里读。

### 3.1 选中态（混合）

| 项 | 口径 |
|---|---|
| 组件页型按钮 | **有**选中态：选中 = 该组件页正开着。底色用 `selectionColor(selected, on = <强调表面角色>, off = Color.Transparent)`（`Motion.kt:280-290`，180ms）。再点一次 = 收起该组件页（回到「侧栏展开、无组件页」）。 |
| 动作型按钮 | **无**选中态：按下只有 `rememberPressFeedback`（0.94 / 120ms，`Motion.kt:515-527`），不画底色。 |
| 「本页翻译」 | **开关**：读 `snapshot.on`（页面真源），用 `toggleable` + `Role.Switch`；高亮与选中态**不共用**一套底色（开关用「开 = 强调色图标 / 关 = 中性图标」，选中态用方形高亮底）。 |
| 子页打开时 | 父组件**保持选中**（选中的是组件，不是页）；子页的返回不取消父选中。 |
| 外部关闭 | 点遮罩 / 返回键 / 收起侧栏 / **点底栏切走**（若侧栏不盖底栏）/ 页面切换 → **同一帧**清掉选中态。实现要点见 §3.13。 |
| 状态真源 | 选中态**不单独存**：它是 `RailStage` 的**派生**（`selectedComponent = (stage as? ComponentPage)?.kind`）。这样「外部关闭」只要改 `stage`，选中态不可能说谎。 |

**风险**：① 若把选中态存成独立 `mutableStateOf`，就重演 `GlassBackdrop` 的「滑块必须始终跟住真实选中项」那条硬约束（`liquid-glass-nav-design.md` §八）与 `LiquidGlassDrag.kt` 的「state 对象必须稳定」教训；② 开关与选中态共用底色会让「关着的开关」看起来像「选中的组件」。

### 3.2 返回顺序

| 档 | 状态 | 返回动作 |
|---|---|---|
| 0 | `Collapsed`（只剩贴边握柄） | 不消费 → 落页面返回 |
| 1 | `Expanded`（侧栏本体展开，无组件页） | 收起侧栏 → `Collapsed` |
| 2 | `ComponentPage(kind)` | 关组件页 + 清选中态 → `Expanded` |
| 3 | `SubPage(kind, sub)` | 退子页 → `ComponentPage(kind)`（父组件保持选中） |

- 纯函数沿用 `panelDepth` / `panelBack` / `panelDirection` 的形状（`GitPanelStage.kt:69-93`），深度 0/1/2/3；`panelBack(Collapsed) == Collapsed`（返回键不许把侧栏弹开，`GitPanelStageTest.kt:47`）。
- 消费方式：`PageBackHandler(enabled = stage != Collapsed)`，且侧栏自己 provide `LocalPageActive`（§2.7 第 3 点）。
- 日志：`Logger.ui("侧栏 ▸ 返回退档 ${railStageLogName(from)} → ${railStageLogName(to)}", RAIL_LOG_TAG)`，tag 走 `*LOG_TAG` 常量并登记 `LOG_ANCHORS`（§4.3）。
- **风险**：三个宿主（代码页 / 文件页 / 翻译宿主）各接一次，漏一个就是「代码页能退、文件页一按返回整页没了」；必须加源码级钉子（照 `GitPanelStageTest.两个宿主都用 panelBack 退档`）。

### 3.3 入场 / 退场（组件段图标错峰淡入）

**建议口径**（新常量进 `ElementMotion`，调用处不写数字）：

| 项 | 建议值 | 依据 |
|---|---|---|
| 单枚图标入场 | **160 ms** `fadeIn(tween(MotionRuntime.duration(RAIL_ICON_IN_MS)))`，**只淡入、不位移、不缩放**（参考帧是纯淡入；`ui-design.md` §3「整页位移期间不叠加缩放」的同族纪律） | 现有 `ICON_MS = 200` 是「图标形态切换」（交叉淡入 + 缩放），不是入场；`REVEAL_MS = 220` 是「纵向展开 + 淡入」，对 18dp 图标偏长 |
| 错峰间隔 | **40 ms**（≈2.5 帧 @60Hz），自上而下 | 现有 `STAGGER_MS = 28`（气泡内条目）；6 枚 × 40ms + 160ms = **360 ms** 收尾，与参考录屏 6.0 s 的「依次淡入」观感一致且不拖沓 |
| 退场 | **反向**（自下而上）、单枚 **120 ms**、间隔 **20 ms**；不做位移 | 与 `PageMotion`「退场更快，让返回更跟手」（`PageTransitions.kt:102-103`）同向；`PANEL_EXIT_MS = 160` 是整块面板的退场 |
| 关闭档 | `MotionRuntime.animates == false` → `duration` 返回 0 → 全部当帧到位 | `MotionLevel.kt:198-218` |
| 值的读取位置 | `graphicsLayer { alpha = … }`（或 `Modifier.alpha` 的绘制期读取），**不许组合期读** | `Motion.kt:212-216`、`branchbase-ui` skill 硬规则 6 |
| 触发时机 | 只在「组件段清单变化」时播一次；**每次重组不得重播** | 用 `LaunchedEffect(componentsKey)` 驱动一个 `Animatable`/进度 State，或 `AnimatedVisibility` 的 `MutableTransitionState`（`CardDrawer.kt:84-91` 的用法） |
| 固定件（① 段） | **不参与错峰**（常驻，避免每次展开都动） | 参考帧里头像 / 时钟不参与 |

**风险**：① 错峰期间用户点某一枚 → 该枚必须**立即可点**（不要用 `enabled = !animating`）；② 错峰入场与「页面切换时组件段重算」叠加会变成「闪一下旧组件再播新组件」（§3.14）；③ 6 枚以上（简报提到设置页 6 枚）时 360ms 会偏长 → 间隔按 `min(40ms, 200ms / 枚数)` 收敛，或封顶总时长 400ms。

### 3.4 握柄

| 项 | 口径 |
|---|---|
| 形态 | 竖向胶囊，视觉 **6×44 dp**（参考帧 ≈17×132 px @3.0），贴侧栏的**内缘**（收起态贴屏幕边） |
| 命中区 | **≥ 48×56 dp**（视觉外扩），**只挂在握柄自身**；覆盖层容器不得挂 `pointerInput` |
| 单击 | 展开 / 收起（`toggleExpanded`） |
| 拖动阈值 | `viewConfiguration.touchSlop`（**不自定义**，与正文滚动同阈值）；越过即进入拖动态并 `change.consume()` |
| 按下识别 | `awaitFirstDown(requireUnconsumed = true)`（与球的 `false` 相反，见 §2.3） |
| 方向分流 | 越过 slop 的那一帧判主方向：`|dx| > |dy|` → 换边候选；否则 → 纵向调位置；之后锁定 |
| 拖动中反馈 | 握柄加粗（6 → 8 dp）+ 高亮（`selectionColor` 同族，180ms）；**不做回弹** |
| 换边判定 | 松手时：握柄中心 x 越过窗口中线（`> width / 2`）→ 换到另一侧；否则回弹原侧。过渡用 `animateFloatAsState(tween(MotionRuntime.duration(ElementMotion.REVEAL_MS)))`（220ms），不做弹簧 |
| 纵向钳制 | `topSafe = WindowInsets.statusBars`（+ 顶栏常量，若需要）；`bottomSafe = WindowInsets.navigationBars + LocalFloatingBarReservedHeight`（**读实测值**）；位置按**窗口高度归一化**存（`yFraction ∈ [0,1]`），避免旋转 / 分屏后越界（球存绝对 px，靠每次 `coerceIn` 兜底，`TranslateBubble.kt:215-222`） |
| 位置记忆 | 会话级（沿用球的「离开页面再回来仍是原位」）：`side: RailSide` + `yFraction: Float`；**不放在组件内部 `remember`**（§2.4 第 3 点） |
| 语义 | `Modifier.semantics { contentDescription = <「展开侧栏」/「收起侧栏」>；role = Role.Button }`，拖动能力用 `customActions` 或 `stateDescription` 提示（TalkBack 下拖动不可用 → **必须**提供单击展开 + 组件页里的「收起」出口） |

**风险**：① 换边与「组件页正在打开」同时发生 → 建议**拖动期间先收起组件页**（避免组件页跟着换边）；② TalkBack 用户无法拖动 → 位置只影响手感，不影响可达性，但**换边必须有非拖动出口**（设置项或长按菜单；长按是本仓未使用的新手势，需评估）；③ 命中区 48dp 与参考帧的 6dp 视觉差距大，若侧栏本体是覆盖态，48dp 会吃掉正文边缘 48dp 的点击（§2.2）。

### 3.5 三态（组件页内）

- 组件页内容区**固定高**（按可用高度算，不写死常量），骨架 / 空态 / 内容 / 失败都在同一个盒子里；`clipToBounds()`。
- 三态判定用 `loadStateOf(loading, count)`（`ui-kit/LoadState.kt:38-42`，`loading` 优先）；**禁 `list.isEmpty()` 当加载判据**。
- 骨架 → 内容：面板族直接画 `SkeletonRows`（**不用** `PlaceholderSwap(loading = true, …)`，`GitWorkbenchWiringTest.kt:334-342` 钉着这条）；行数 `skeletonRowsFor(areaDp, rowDp, gapDp)`，行高与真实行同源（`GRAPH_ROW_HEIGHT` / `REF_ROW_HEIGHT` / `HISTORY_ROW_HEIGHT` 都是 `internal` 单一真源）。
- 请求态（busy / error）**不进页面状态**；失败态居中（`PanelEmptyArea`）+ 显式「重试」。
- 快照闸门：`LocalRepoGitState.loaded` ≠ `exists`（`GitWorkspacePanel.kt:196-202`），这条必须原样带过去。
- **风险**：组件页宽已裁决＝`max(268dp, min(360dp, 屏宽 × 2/3))`（§0.1 第 4 条，比 268dp 卡片与 288dp 翻译面板都宽，见 §4.7.5）→ `FlowRow` 折行数变化 → 固定高要按**最宽**情形算，否则 `clipToBounds` 静默裁掉（`GitWorkspacePanel.kt:281-284` 的既有教训）。

### 3.6 触控目标 ≥ 48 dp 与大字体

| 项 | 口径 |
|---|---|
| ② 段图标 | 命中区 **48×48 dp**，纵向间距 **≥ 52 dp**（参考帧 ≈156 px @3.0），视觉图标 **18 dp**（参考帧 ≈54 px），图标在命中区内水平居中 |
| ③ 段动作 | 命中区 48×48 dp；「重试」出现不改变段高（§2.8） |
| ① 段固定件 | 状态胶囊（Git）/「本页翻译」开关（翻译）命中区 ≥ 48 dp；握柄见 §3.4 |
| 组件页行 | 走设置页的 6 种行型（48dp，`settings-design.md` §4/§5），不自制 36dp 行 |
| 大字体 | 图标列**不折行**（图标尺寸不跟 fontScale；命中区固定）；组件页文字容器 `heightIn(min = …)` 不 `height(N.dp)`（`LargeTextLayoutTest` 的判据）；`maxLines = 1 + Ellipsis` 的地方在 130–200% 下要复核（现状 `TabRow` / `ActionButton` / `KeyValue` 都是 `maxLines = 1`） |
| 登记 | 侧栏文件要进 `LargeTextLayoutTest` 的清单（现在两个宿主都不在清单里 = 盲区） |

**风险**：③ 段 ≥48dp + 底栏让位（≈88dp）+ ① 段 + ② 段 6 枚 × 52dp ≈ 312dp → 在 360×640 级别的小屏上，③ 段会与 ② 段挤在一起；需要「② 段可滚动」或「③ 段固定 2 枚」的取舍。

### 3.7 深色

- 侧栏底与正文底**必须可区分**：走主题表面角色（如 `Primer.BackgroundSecondary` / `Gray150` 一族），不写死色值；参考 App 浅色用灰青 `(222,232,233)` 只作**取值参考**，落成 `Primer` 角色。
- 遮罩：新增一个 scrim 角色（深浅各一），调用处只挑语义（§2.15）。
- 组件页的卡面 / 阴影继续走 `cardShadow(CardShadowLevel.*)`（`CardShadowSpecTest` / `CardShadowSourceTest` 钉着「全仓 `Modifier.shadow(` 归零」）。
- **风险**：`ThemeConvergenceTest` 的扫描根是 `app/src/main/java/com/branchbase/ui` + `feature-browse/.../ui` + `ui-kit/.../uikit`（`ThemeConvergenceTest.kt:24-31`）—— **`:translate` 不在扫描根里**。若侧栏落进 `:translate`（`modules-design.md` §1 第 123 行的计划），这条钉子会变成盲区（§4.4）。

### 3.8 IME

- 组件页**不做 Dialog**，留在 Activity 组合树 → 继承根宿主 `ImeContentHost` 的 `imePadding()`（`ImeInsets.kt:67-86`）。
- 组件页里的输入框（Git 提交信息等）聚焦时：**只让组件页内容区收缩**（`heightIn(max = 可用高)` + 内部滚动），① ③ 两段位置不动；不要让整条侧栏上移。
- 键盘可见时 `LocalFloatingBarReservedHeight` 下发 0（`NavigationShell.kt:226`）→ 侧栏底端让位同步归 0（底部已是键盘），**必须与「底栏收起」同一帧**（`navigationBarVisible`，`ImeInsets.kt:55-56`）。
- 登记：`ImeInsetsTest.everyInputFileDeclaresItsImeOwner` 的 `EXPECTED_INPUT_FILES` 是**精确集合**（`ImeInsetsTest.kt:177-190`）→ 侧栏文件含 `TextField(` 就必须登记（`HOSTED_PAGES` / `DIALOG_WINDOW_FILES` / `SYSTEM_DIALOG_FILES` 三选一）。
- **风险**：`ImeInsetsTest.mainSources()` 只扫 `app/src/main`（`ImeInsetsTest.kt:39-44`）→ 侧栏落进 `:translate` 时这条钉子也是盲区。

### 3.9 底栏

- 侧栏 ③ 动作段**必须在悬浮底栏之上**（空间上：底端抬到 `LocalFloatingBarReservedHeight.current` 之上）；让位高度**读 CompositionLocal，不写死 80dp / 76dp / 24dp / 8dp**（§2.10）。
- 首帧退回名义值 `FloatingBarReservedHeight`（`NavigationShell.kt:54`）由壳子负责，侧栏不自己算。
- **让位方式已裁决＝覆盖**（§0.1 第 3 条）；**z 序仍未裁决**（§2.5 的 A / B）—— 这是本轮唯一还影响架构的开放项：
  - **A（推荐）**：侧栏在内容层（底栏之下），底栏可点 → 点底栏切走必须同步收起组件页 + 清选中态。
  - **B**：侧栏在根层（盖住底栏）→ 必须先把让位值 Provider 提到根；组件页打开时底栏不可点。
- **风险**：A 方案下「点底栏切走」是一条**新的外部关闭路径**，容易漏（`FloatingLayeringTest` / `GlassBarWiringTest` 都不会拦）；B 方案下要改三支源码级钉子。

### 3.10 页面切换（组件段按页面声明重算）

- 组件段 = **注册表**（不是枚举）：`railComponentsOf(pageKey, snapshot): List<RailComponent>`，纯函数，可单测。
- 页面类型起步：README / Issue / PR / 发布说明 / 代码页 / 文件页（简报 §3.10）；**组件缺席不留痕**（该页没有的组件不画占位）。
- 组件清单必须由「页面身份 + 页面声明」在**同一帧**算出（`remember(pageKey) { … }` 或 `derivedStateOf`），**不许**先画旧清单再画新清单（§3.14）。
- 条件件（有图片 → 看图 / 代码块多 → 代码保护 / 长文 → 分片进度）读 `TranslatePageSnapshot` → 需要**新增快照字段**（§2.9 第 3 点）。
- 宿主缝：`TranslateHost.bubble: TranslateBubbleSession?` 的 `bind` / `unbind` / `update` 签名**不动**（`BrowseEnhancements.kt:71-80`），但 `bind` 的 `owner` 语义要扩成「页面身份」（现在用 WebView 实例做迟到上报去重）；若要传页面类型，最小改动是给 `TranslateBubbleSession` 加一个**带默认值**的新参数（避免 `:feature-browse` 的实现漏改）——**这条要裁决**（§4.2）。
- **风险**：Git 侧的四个档是**枚举**（`GitPanelKind`，`GitPanelStage.kt:43-61`），翻译侧要的是**注册表**；共用一个容器时，容器的组件模型必须是注册表，枚举只能作为「Git 宿主提供的四个组件」的一种实现。

### 3.11 TalkBack

| 控件 | 语义角色 | 证据 / 范式 |
|---|---|---|
| ② 段组件按钮 | `clickable(role = Role.Tab)` + `.semantics { selected = <组件页是否开着> }` | 照 `FloatingBar.kt:236-245` |
| ③ 段动作 | `clickable(role = Role.Button)`，**不设 `selected`** | `Motion.kt:515-527` 的按压反馈 |
| ① 段「本页翻译」 | `toggleable(role = Role.Switch)` + `stateDescription`（开 / 关）；`on` 读 `snapshot.on` | 现状 `MiniSwitch` 完全没有语义（`TranslateBubble.kt:564-583`） |
| ① 段状态胶囊（Git） | `contentDescription` = 「分支 · 改动 N · 领先 A · 落后 B」（把 `StateChip` 的四段文字合成一句） | `GitWorkbenchSheet.kt:339-420` 现在是四个独立 `Text` |
| 握柄 | `role = Role.Button` + `contentDescription`（「展开侧栏」/「收起侧栏」）；拖动不可用时靠单击 | §3.4 |
| 遮罩 | `pointerInput { detectTapGestures { close() } }`（**不进无障碍树**） | `ui-kit/CardDrawer.kt:123-130` |
| 组件页 | 焦点不逃到正文：组件页打开时给正文加 `hiddenLayerIsolation(isCurrent = false)` 的同族处理（`clearAndSetSemantics {}` + `focusProperties { canFocus = false }` + `PointerEventPass.Initial` 消费） | `HiddenLayer.kt:49-63`；注意它现在只用于「保活的非当前层」 |
| 图标 | `contentDescription` 用**资源里的真实文案**（`strings.xml`），不新造 | `branchbase-ui` skill 硬规则 10 |

**风险**：`hiddenLayerIsolation` 是 `internal`（`HiddenLayer.kt:49`），且 `HiddenLayerIsolationTest` 钉着它的三路隔离；侧栏复用它要确认「组件页打开时正文不可聚焦」不会破坏 `PageBackHandler` / `PageResumeEffect`（它们读的是 `LocalPageActive*`，不是焦点）。

### 3.12 不加辅助文案

- 侧栏三段之间**不加分组小标题**（「握柄 / 组件 / 动作」这类标签一个都不许）；分组靠留白与顺序、层级靠字号与色阶（`AGENTS.md` 硬规则、`ui-design.md` §0）。
- 组件页里不重复翻译面板那句 `note_more_settings_path`（「更多设置：App『设置 → 沉浸式翻译』」，`TranslateBubble.kt:432-437`）—— 侧栏的「设置」组件本身就是设置入口；若仍需要指路，**最多一个词**。
- 空态不写长教程：沿用 `PanelEmptyArea` 的「居中一句如实说明」（`GitWorkspacePanel.kt:267-270`）。
- **风险**：侧栏是常驻件，辅助文案的面积成本比浮层高得多（61dp 宽放不下任何说明文字）。

### 3.13 外部关闭同步清选中态的实现要点

1. **选中态必须是派生值**，不是独立 state：`val selected = (stage as? RailStage.ComponentPage)?.kind`（§3.1）。这样任何改 `stage` 的路径都自动清选中态，不可能说谎。
2. **所有外部关闭路径收进一个函数**（`fun closeComponentPage()`），路径至少包括：点遮罩、系统返回键、收起侧栏（握柄单击 / ① 段「收起」）、**点底栏切走**（A 方案）、页面切换、翻译宿主关掉「本页翻译」（侧栏整体消失）、`unbind`（离开正文页）、`visible` 变 false（沿用现状的 `LaunchedEffect(visible) { if (!visible) collapse() }`，`TranslateBubble.kt:196`）。
3. **同一帧**完成：改 `stage` 与撤掉遮罩 / 返回键处理器在同一帧（不要用 `LaunchedEffect` 延后一帧 —— 那一帧里遮罩还在、选中态已清，会闪一下）。
4. **返回键处理器与遮罩同生共死**：`PageBackHandler(enabled = stage != Collapsed)`，遮罩 `if (stage is ComponentPage)`。任何「撤了遮罩但没撤 handler」或反之的组合都是 bug（表现为「按返回没反应」或「遮罩还在但已经关不掉」）。
5. **页面切换**：`stage` 住页面级（照 `RepositoryScreen.kt:328` 的做法），切页时**显式**重置为 `Collapsed`（不要依赖组件离开组合）。
6. **测试方向**：纯函数钉子 —— `railBack(stage)` 的四档真值表 + 「外部关闭后 `selectedComponent == null`」的纯函数断言（把「选中态派生」写成纯函数 `selectedComponentOf(stage)`，像 `panelDepth` 一样可单测）。

### 3.14 页面切换时组件段重算的时机（避免闪一下旧组件）

1. **清单由页面身份纯函数算出**：`val components = remember(pageKey) { railComponentsOf(pageKey, snapshot) }`；`pageKey` 必须是**稳定可比较**的值（枚举 / data class），不能是每次重组新建的对象（`PageTransitions.kt:248-252` 对 `state` 的同一条要求）。
2. **不要用「先卸载再挂载」的两段式**（`if (pageChanged) { … } else { … }` 会先画旧清单一帧）。用 `key(pageKey) { … }` 或让清单本身在同一次重组里换成新的。
3. **旧组件不播退场**（否则「旧清单退场 + 新清单错峰入场」= 闪一下旧组件）：切换时**整体当帧替换**，只对新清单播错峰入场（§3.3）。若一定要退场，先整体淡出旧段（≤ `PageMotion.FADE_OUT_MS = 110ms`）**再**换清单，两段不重叠（`PageTransitions.kt:165-168` 的 fade-through 纪律）。
4. **错峰入场的 key 是「清单身份」而不是「清单内容」**：`LaunchedEffect(componentsKey)`，`componentsKey` = `pageKey` + 组件 id 列表的稳定哈希；避免「内容变了但 key 没变 → 不播」或「key 变了但内容一样 → 白播一次」。
5. **条件件变化**（同一页内 `snapshot` 变化导致组件增减）**不重播整列**：只对新出现的那一枚播入场（用 `AnimatedVisibility` 或按 id 的 `Animatable`），其余不动。
6. **数据侧**：`PageResumeEffect` 在根层失效（§2.7 第 4 点）→ 组件页的取数要么自己 provide `LocalPageActiveState`，要么把「组件页可见」作为 `PageResumeEffect` 的一个键。

**风险**：① `remember(pageKey)` 在 `pageKey` 变化时会丢弃组件页的滚动位置与 `remember` 状态（这是期望的）；② 若侧栏挂根层而 `pageKey` 由页面下发，页面切换的那一帧侧栏可能拿到旧 `pageKey` → 需要「页面切换与侧栏重算同帧」的保证（宿主在同一个 `snapshot` 里更新）。

---

## 4. 落地影响面

### 4.1 钉子测试（要改 / 要加）

> **本轮范围**：用户 2026-12-07 裁决 **Git 工作台本轮就换载体**（§0.1 第 1 条）。因此下表里
> **`GitPanelStageTest`（9 例）/ `GitWorkbenchWiringTest`（14 例）/ `GitBubbleModeTest`（6 例）/ `PageTransitionsTest` / `FloatingLayeringTest` / `BackConsumptionTest`**
> 全部是**本轮必改**，不是「将来某单」；翻译侧那几条（`TranslatePageProtocolTest` / `TranslateBootScriptTest` / `UiTextResourcesTest`）同样是本轮（侧栏要替换 `TranslateBubble.kt`）。
> 「要新增」那五条也是本轮。

| 文件 | 现有断言（方向） | 侧栏落地时 |
|---|---|---|
| `app/src/test/java/com/branchbase/ui/repository/GitPanelStageTest.kt` | `panelDepth` 0/1、`panelBack` 展开→收起 / 收起不动、`panelDirection` ±1/0、`available` 四个全 true、`宿主真的渲染的档不许标成待接入`（**用 `functionBody(src, "fun GitPanelContent(")` 定位**）、`initialGitPanelStage`、**两个宿主都必须含 `panelBack(`** | **本轮必改**：深度扩到 0–3；`panelBack` 四档真值表；`functionBody` 的签名若改名（`GitPanelContent` → 侧栏组件页宿主）**必须同步**；「两个宿主」扩到三个（+ 翻译宿主）；`available` 那条按注册表重写（`GitPanelKind` 变成「Git 宿主提供的四个组件」后，「待接入」机制是否还留需要裁决） |
| `app/src/test/java/com/branchbase/ui/repository/GitWorkbenchWiringTest.kt` | ① `panelSources` **显式文件清单**（9 个）里零 git 写操作；② 两个宿主各接 `onOpenBranches =` / `onDeepen =` / `onOpenDiff =` / `onOpenCommitDiff =` / `onMerge =` / `onResumeMerge =` / `onAbortMerge =` / `onCommit =` / `onUndo =` / `onUpstream =`；③ `GitOutletDialog(` / `runLocalRepoCommit(` 不许进面板族；④ `MergeConflictDialog(` / `mergeFlow.conflict?.let` 必须在两个宿主；⑤ `新锚点 Git工作台 的四个入口`（四个文件各含 `GIT_WORKBENCH_LOG_TAG`）；⑥ `面板档位住在页面级`：`repo.contains("var gitPanelStage by remember {")` **且** `!repo.contains("var stage by remember {")`；⑦ `占位：立刻现身、与内容等高、三态分明`：`panelViewAreaHeight(` / `if (!git.loaded)` / `LocalRepoGitState(exists = false, loaded = false)` / 三个档文件各含 `loadStateOf(` + `SkeletonRows(` + `BoxWithConstraints(` 且**不含** `PlaceholderSwap(loading = true` | **本轮必改**（本轮换载体 + 动作段改 4 枚，见 §4.7）：侧栏新文件**必须加进 `panelSources`**（否则「面板零写操作」对新文件失效）；**动作段一旦承载「提交 / 推送 / 拉取」，第 ① 条的扫描范围必须重新划界**（见 §4.7.3）；`!repo.contains("var stage by remember {")` 是**负向字面量**——侧栏若在 `RepositoryScreen.kt` 里引入同名写法会假红；新增锚点要加进第 ⑤ 条的 `entries`；第 ⑥ 条的 `var gitPanelStage by remember {` 字面量在侧栏化后要改名 |
| `app/src/test/java/com/branchbase/ui/repository/GitBubbleModeTest.kt` | `showGitBubble` 的 8 个真值用例 + `两个调用点都按模式与账号门控`（`showGitBubble(mode, gitBallRelation)` / `showGitBubble(effectiveMode, gitBallRelation)` 字面量）+ `只有这两个调用点`（**每个宿主文件恰好 1 次**）+ `判定实现必须就这两条`（`GitBubblePanel.kt` 含 `mode == CommitMode.LOCAL_REPO && relation?.canWrite == true`） | **本轮必改**：侧栏若新增门控调用点 → `只有这两个调用点` 的 `assertEquals(1, …)` 会红，必须一起改；判定函数若搬进侧栏文件 → 第 ③ 条的源文件路径要改。**注意本轮换载体后「球」这个名字本身要改**（`showGitBubble` / `GitBubblePanel.kt` / `GitBubbleAction` 都是「气泡」时代的命名） |
| `app/src/test/java/com/branchbase/ui/navigation/FloatingLayeringTest.kt` | `Git 抽屉与消息页贴底件读同一个让位值`：`repo.contains("val barReserved = LocalFloatingBarReservedHeight.current")` + `bottomInset = sheetBottomInset` + `if (barReserved > 0.dp) barReserved else NonFloatingSheetGap` + `private val NonFloatingSheetGap = 8.dp`；`悬浮槽位留白只属于悬浮形态`（`FloatingSlotHorizontal` 恰好 1 次等）；`凭据横幅在内容区的上一层`（`indexOf` 顺序 + `bannerAt - 200` 窗口内含 `if (activeToken != null)`） | 侧栏的让位读取点要**新增一条同形断言**；若把让位 Provider 提到根（B 方案）→ `悬浮槽位留白只属于悬浮形态` 与 `GlassBackdropTest` 第十三条都要改 |
| `app/src/test/java/com/branchbase/ui/navigation/PageTransitionsTest.kt` | `三个切换器都必须下发 LocalPageActive`：**恰好 3 处** `LocalPageActive provides` + `pageIsCurrent(` ≥ 3；`PageSwitcher 也接 SaveableStateHolder`（恰好 2 处 holder / 2 处 `SaveableStateProvider(` + 两条字面量）；`PageSwitcher 的默认返回是必填参数`（`onBack: (() -> Unit)?,` 字面量） | 侧栏若新增一个下发 `LocalPageActive` 的地方 → 「恰好 3 处」会红；删 `PanelSwitcher`（§2.11）也会红 → 要一起改并说明 |
| `app/src/test/java/com/branchbase/ui/navigation/BackConsumptionTest.kt` | 全 `src/main/java` **禁裸 `BackHandler(`**（`allowed` 只有 `PageTransitions.kt` / `PredictiveBack.kt` / `LoginFlow.kt`）；`有内部层级的页面必须自己消费返回键`（6 个文件各含 `PageBackHandler` 或 `onBack =`）；`PageSwitcher 的默认返回是必填参数`；`宿主的退一层规则必须是穷尽 when` | 侧栏只能走 `PageBackHandler`；若侧栏在根层需要**自己**的返回机制（provide `LocalPageActive`），机制文件要进 `allowed` |
| `app/src/test/java/com/branchbase/ui/navigation/ImeInsetsTest.kt` | `everyInputFileDeclaresItsImeOwner`：`EXPECTED_INPUT_FILES` **精确集合** + 三类归属；`only the ime host touches WindowInsets_ime`（`:app` 侧 0 处 + `:ui-kit` 恰好 `ImeVisibility.kt`）；`root content is wrapped by the single ime host`（`MainActivity.kt` 含 `ImeContentHost {`）；`navigation shell composes bar visibility with ime`（`LocalFloatingBarReservedHeight provides if (imeVisible) 0.dp else reservedBottom` 字面量）；`dialog windows pad themselves`（`CardDrawer` / `RepoRelationSheets`） | 侧栏组件页含输入框 → 必须登记；侧栏若做 Dialog → 加进 `dialog windows pad themselves`；扫描根只有 `app/src/main`（`:translate` 是盲区） |
| `app/src/test/java/com/branchbase/ui/navigation/GlassBarWiringTest.kt` | `shell.contains("padding(bottom = LocalFloatingBarReservedHeight.current)")` 等 | 侧栏新增让位读取点时参考同形断言 |
| `app/src/test/java/com/branchbase/ui/navigation/HiddenLayerIsolationTest.kt` | `hiddenLayerIsolation` 的三路隔离（语义 / 指针 / 焦点） | 组件页打开时「正文不可聚焦」若复用它 → 要确认不破坏返回键 / `PageResumeEffect` |
| `app/src/test/java/com/branchbase/ui/navigation/SystemBarInsetsTest.kt` | `fullScreenPages` 是**显式清单** + 每个全屏页的根必须消费系统栏内边距（或交给 `shells` 里的壳） | 侧栏**不是**全屏页（不登记）；但组件页若做成通高浮层，需确认它自己消费 `statusBars` / `navigationBars` |
| `app/src/test/java/com/branchbase/ui/LargeTextLayoutTest.kt` | 显式清单（`heightIn(min = …)` / `matchParentSize()` / 反向的定高钉子） | 侧栏文件要登记（现状两个宿主都不在清单里 = 盲区） |
| `app/src/test/java/com/branchbase/ui/I18nUiTextTest.kt` | `localizedFiles` 显式清单「代码里不许再有中文」+ `values-en` 不许有中文 + 新键中英都存在且值不同 | 侧栏文件要登记；**注意** `TranslateBubble.kt` / `GitWorkbenchSheet.kt` 现在都不在清单里（它们仍有 `↑` / `↓` / `…` / `!` / `↻` 这类符号字面量） |
| `app/src/test/java/com/branchbase/ui/UiTextResourcesTest.kt` | `TranslateBubble.kt` 不许出现 `-> "下划线"`（`翻译样式_任务默认详情_安装提示走资源`） | 侧栏替换 `TranslateBubble.kt` 时这条的源文件路径要改 |
| `app/src/test/java/com/branchbase/ui/repository/ThemeConvergenceTest.kt` | 三个扫描根（`app/ui` + `feature-browse/ui` + `ui-kit/uikit`）里：浅色专属 8 位值归零、**禁 6 位十六进制** | `:translate` **不在扫描根** → 侧栏落进 `:translate` 是盲区（§4.4）；遮罩的 `Color.Black.copy(alpha = …)` 不受这条约束（§2.15） |
| `app/src/test/java/com/branchbase/ui/theme/CardShadowSourceTest.kt` | `Modifier.shadow(` 在 `app/src/main/java` + `ui-kit/src/main/java` 归零（`shadow-bypass:` 是唯一放行） | 同上：`:translate` 是盲区 |
| `app/src/test/java/com/branchbase/ui/LoadStateTest.kt` | `loadStateOf` 的三态真值表 | 侧栏组件页沿用，不改 |
| `app/src/test/java/com/branchbase/ui/log/LogAnchorsTest.kt` | **双向**：表里每个 tag 必须在源码里被用过（按 `"$tag"` 字面量搜）；源码里每个 `const val [A-Z_]*LOG_TAG = "…"` 必须在表里 | 侧栏新增 `RAIL_LOG_TAG` 必须登记进 `LOG_ANCHORS`（§4.3） |
| `translate/src/test/java/com/branchbase/translate/TranslatePageProtocolTest.kt` | 快照解析（缺字段默认 / 坏 JSON null / 不认识状态字回落 idle / 负数夹 0 / `BLOCKED_STATUSES`）+ `每个命令常量都被页面脚本处理`（**硬编码 9 个命令**，`03-boot.js` 必须含 `case '<cmd>':`）+ `命令是一行转义过的 JS` | 快照加字段（条件件）要加解析用例；加命令要同步这条的列表与 `03-boot.js` |
| `translate/src/test/java/com/branchbase/translate/TranslateBootScriptTest.kt` | `03-boot.js` 必须含 `if (state.auto) on();`；**全文不许出现** `localStorage.getItem(` / `localStorage.setItem(` / `bb_translate_on'` | 侧栏若要在页面侧持久化任何东西（例如「记住上次展开的组件」）→ **这条会红**；页内开关持久化是历史 bug 的根因，不要重犯 |
| **要新增** | — | ① `SideRailStageTest`：`railDepth` / `railBack` 四档真值表 + `selectedComponentOf` 派生断言 + 「外部关闭后选中态为 null」；② `SideRailComponentsTest`：`railComponentsOf(pageKey, snapshot)` 的注册表（页面类型 × 条件件）与「组件缺席不留痕」；③ `SideRailWiringTest`：三个宿主各接一次退档 / 让位 / 出口（照 `GitWorkbenchWiringTest` 的模板）；④ `SideRailMotionTest`（或并进 `MotionLevelTest`）：错峰时长与间隔常量的存在性 + 「值在 `graphicsLayer` 里读」；⑤ `SideRailGestureTest`（纯函数部分）：换边判定（中线）与纵向钳制（归一化） |

### 4.2 契约（要不要动）

> **本轮范围**：Git 工作台本轮换载体（§0.1 第 1 条）→ 下表里 `GitPanelStage` / `GitBubbleAction` / `GitWorkbenchSheet` 的 `content` 槽 / `showGitBubble` 门控**都是本轮必改**；
> 动作段改 4 枚（§0.1 第 2 条）→ 还要新增「动作段与后果弹窗 / 决策页 / 任务中心」的契约（见 §4.7.2）。

| 契约 | 现状 | 侧栏要不要动 |
|---|---|---|
| `TranslateHost.bubble: TranslateBubbleSession?`（`feature-browse/.../BrowseEnhancements.kt:63`） | `bind(owner, send)` / `unbind(owner)` / `update(owner, snapshotJson)`；`owner` = WebView 实例，用于迟到上报去重 | **接口签名建议不动**（`modules-design.md` §1 第 143-146 行：「换形态只换宿主实现，`:feature-browse` 的接口签名不动」）。但侧栏需要「页面身份 / 页面类型」来算组件段 → 三个选项：① 宿主侧从 `owner` 反查（不推荐，`:feature-browse` 才知道页面类型）；② 给 `TranslateBubbleSession` 加**带默认值**的新方法（如 `fun pageKey(owner: Any): String? = null`）；③ 侧栏的组件段只按「能力」声明、不按页面类型（放弃简报 §3.10 的起步档）。**需要裁决**。 |
| `TranslateBubbleSession.update` 的「不可信输入」口径 | 壳侧 `TranslatePageSnapshot.parse(...)?.let { host.update(owner, it) }`（`ReadmeShell.kt:200-203`） | 不动。侧栏若要条件件，走「快照加字段 + 解析容错」（§2.9） |
| `TranslateBubbleHost`（`TranslateBubble.kt:99-174`） | 7 个字段 + 6 个方法；`settings` 镜像是**一次性快照** | **要改**：`settings` 改「读时取 / 订阅」（§2.9）；`expanded` 升级成 `RailStage`；`ballOffset: Offset`（px）改 `side + yFraction`；`pageBound` 要叠页面可见性（§2.13）。`LocalTranslateBubbleHost`（`staticCompositionLocalOf`，第 177 行）若侧栏落进 `:translate`，provide 点要从 `MainActivity` 移进模块或改成壳注入 |
| `GitPanelStage`（`GitPanelStage.kt`） | `Collapsed` / `Expanded(kind)` + `panelDepth` / `panelBack` / `panelDirection` / `gitPanelStageLogName` / `initialGitPanelStage`；`full` 手势态**不进状态机** | **本轮必改**：深度扩到 0–3（收起 / 展开 / 组件页 / 子页）；`panelBack` 四档；`GitPanelKind` 枚举作为「Git 宿主提供的四个组件」的实现挂在注册表下；`full` 取消（§2.4）；`initialGitPanelStage(openGitPanel)` 的「直接展开在工作区」语义保留（深链接入口别退化）。**动作段改 4 枚后**：`Expanded(kind)` 的默认档仍是工作区，但「提交 / 推送 / 拉取」不再由 `GitPanelKind` 承载 → §4.7.2 |
| `LocalFloatingBarReservedHeight` 的读取点 | 4 处：`RepositoryScreen.kt:1918`、`NotificationScreen.kt:1160`、`DecisionComponents.kt:283`、`FloatingBarAwareLists.kt:57`；Provider 在 `NavigationShell.kt:223-227` | **要加读取点**（侧栏底端让位）；若侧栏挂根层 → **要改 Provider 位置**（撞 `FloatingLayeringTest` / `GlassBackdropTest` 第十三条 / `ImeInsetsTest`） |
| `NonFloatingSheetGap = 8.dp`（`RepositoryScreen.kt:2251`） | 只在 `barReserved == 0`（IME 可见）时命中；`FloatingLayeringTest.kt:104-107` 钉着字面量 | 侧栏**不用它**；但删它会让 `FloatingLayeringTest` 红 → 要么保留、要么改钉子并说明「占位形态已删，这条退化为 IME 场景」 |
| `GitWorkbenchSheet` 的 `content: (kind, height) -> Unit` 槽 | 宿主传 `GitPanelContent(kind, height = h, …)` | 侧栏组件页若复用 `GitPanelContent`，`height` 语义要从「抽屉剩余空间」改成「组件页可用高度」；`panelViewAreaHeight` 的四个固定值（340/330/280/260）只在卡片形态成立，抽屉形态已被 `maxHeight` 取代 → 组件页要按**实测高度**算骨架行数 |
| `GitBubbleAction`（`GitBubblePanel.kt:34-43`） | `key` / `label` / `icon` / `badge` / `enabled` / `danger` / `keepOpen` / `onClick`；`keepOpen` 现在**没有调用点读它**（`GitWorkbenchSheet` 的 `ActionBar` 只用 `icon` / `label` / `enabled` / `onClick`） | **本轮必改**（动作段改 4 枚，§4.7）：`key` 是日志锚点的稳定标识（`GitWorkbenchSheet.kt:488` / `517` 打 `动作「${action.key}」`）→ 新 4 枚的 `key` 要一次定好（`pull` / `push` / `commit` / `more`），改 key 等于改日志检索词；`danger` 现在也没有调用点读它 → 「提交 / 推送」要不要标 `danger` 需要裁决（现状工作区档的四个写出口**不标** danger，靠后果弹窗）；`keepOpen` 若仍无读者就删掉。命名本身（「Bubble」）在本轮换载体后要一起改 |
| `PageBackHandler` / `LocalPageActive` / `LocalPageActiveState` | 页面级唯一返回键入口；根层默认 `true` | 侧栏**必须自己 provide**（§2.7 第 3/4 点）；`PageResumeEffect` 在根层失效 |
| `ImeContentHost` | 全仓唯一 IME 宿主（`ImeInsets.kt:67-86`） | 侧栏在 Activity 组合树内即继承；组件页**不要**做成 Dialog |

### 4.3 `LOG_ANCHORS` 与日志

- 现状：翻译这一族**零日志**（`ui/translate/` 不 import `Logger`）；Git 这一族用 `GIT_WORKBENCH_LOG_TAG = "Git工作台"`（`GitPanelStage.kt:10`），登记在 `LOG_ANCHORS`（`Logging.kt:224`），解释是「Git 面板：进 / 退档与返回退档、动作点击（记稳定的 action.key）、三档取数条数与失败原因、深链接与设置列表的进入」。
- 侧栏需要：
  1. 新增 `const val SIDE_RAIL_LOG_TAG = "侧栏"`（或复用「Git工作台」+ 新增「翻译侧栏」）→ **必须登记进 `LOG_ANCHORS`**，否则 `LogAnchorsTest` 的反向断言（「源码里的 `*LOG_TAG` 常量都必须登记进表」）会红。
  2. 登记的解释长度 ≥ 6 字符（`LogAnchorsTest` 的 `what.length >= 6`）。
  3. tag 常量必须**带字面量**（`GitWorkbenchWiringTest.kt:118-122` 明确：「`LogAnchorsTest` 按字面量到源码里搜，常量写歪了表就烂了」）。
  4. 关键入口逐个钉（照 `GitWorkbenchWiringTest.新锚点 Git工作台 的四个入口都真的打了日志` 的模板）：侧栏的「展开 / 收起 / 组件页开关 / 返回退档 / 外部关闭 / 换边 / 页面切换重算」各一条。
  5. 约定遵守：`Logging.kt:209-213` —— tag 是稳定中文短词、只记「发生了什么 + 关键参数 + 结果」、**绝不记凭据**、一处动作一条（不在重组里打）。
  6. 日志名与界面语言无关：`gitPanelStageLogName` 用枚举名而不是 label（`GitPanelStage.kt:95-105`），侧栏照做。

### 4.4 模块边界

> **本轮裁决（§0.1 第 6 条）**：两个宿主**共用容器**，容器放 **`:ui-kit`**。下面按这个前提写；
> 「界面随 `:translate`」是 `modules-design.md` §1 的既有结论（`:app` 的 `TranslateBubble.kt` 整块替换、`:translate` 挂 Compose），
> 与「容器放 `:ui-kit`」不冲突 —— **容器（握柄 / 三段 / 遮罩 / 状态机 / 注册表）在 `:ui-kit`，翻译的组件内容与 Git 的四个档仍在各自宿主**。

- 现状依赖方向：`:app → :translate`（`:translate` 只有 core-ktx + coroutines，`modules-design.md` §1 第 152-154 行）；`:app → :feature-browse`（`TranslateHost` / `TranslateBubbleSession` 定义在 `:feature-browse`，实现 `AppTranslateHost` / `AppBubbleSession` 在 `:app` 的 `ReadmeShell.kt:155-204`）；`:app → :ui-kit → :theme-api`（`CardDrawer` / `CardSegments` / `Motion` / `LoadState` 都在 `:ui-kit`）。
- **容器放 `:ui-kit` 的钉子后果（逐支核对扫描根）**：

| 钉子 | 扫描根 | `:ui-kit` 里的侧栏容器 |
|---|---|---|
| `ThemeConvergenceTest` | `app/.../ui` + `feature-browse/.../ui` + **`../ui-kit/src/main/java/com/branchbase/uikit`**（`ThemeConvergenceTest.kt:24-31`），且 `.filter { it.parentFile?.name != "theme" }`（第 71 行） | **被覆盖** ✓；但**侧栏文件不能放在 `uikit/theme/` 目录下**（那一层被排除，会成为盲区） |
| `CardShadowSourceTest` | `app/src/main/java` + **`../ui-kit/src/main/java`**（`CardShadowSourceTest.kt:29-32`） | **被覆盖** ✓（`Modifier.shadow(` 归零对容器同样生效） |
| `ImeInsetsTest` | `mainSources()` = `app/src/main`（第 39-44 行）；另有 `moduleReaders` = `../ui-kit/src/main` 且断言**恰好等于** `listOf("../ui-kit/src/main/java/com/branchbase/uikit/navigation/ImeVisibility.kt")`（第 126-134 行） | **高危**：容器里只要出现 `WindowInsets.ime` 字面量（**含注释**）→ `only the ime host touches WindowInsets_ime` 立刻红。IME 只能走 `rememberImeVisible()` / `imePadding()` |
| `ImeInsetsTest.everyInputFileDeclaresItsImeOwner` | 只扫 `app/src/main` | **盲区**：容器里的输入框不会被登记（组件页的输入框若住在 `:ui-kit` 的容器里，这条钉子管不到 → 要靠 `ImeInsetsTest` 扩根或人工纪律） |
| `BackConsumptionTest` | 只扫 `app/src/main/java`（第 38-46 行） | **盲区**：容器里裸用 `BackHandler(` 不会被拦（`PageBackHandler` 本身在 `:app` 的 `PageTransitions.kt`）→ 容器若需要返回键，只能通过参数注入宿主给的 `onBack`，**不许自己在 `:ui-kit` 里挂 `BackHandler`** |
| `LargeTextLayoutTest` / `I18nUiTextTest` / `UiTextResourcesTest` | **显式清单** | 要**手工登记**（不登记 = 盲区） |
| `FloatingLayeringTest` / `GlassBarWiringTest` / `GlassBackdropTest` | 扫 `app` 的 `NavigationShell.kt` / `RepositoryScreen.kt` / `NotificationScreen.kt` | 容器在 `:ui-kit` → 这些钉子**看不到容器的让位读取点** → 必须新增「容器读 `LocalFloatingBarReservedHeight`」的断言（否则「不写死 dp」这条在容器里无人看守） |

- 容器在 `:ui-kit` 的**结构代价**：`:ui-kit` 现在是「无业务」的底座（`CardDrawer` / `CardSurface` / `CardSegments` / `LoadState` / `Motion` / 图标 / 形变）。往里放「三段式容器 + 组件注册表」等于给它加一层**有状态的宿主抽象**（`RailStage` / 停靠边 / 位置记忆 / 选中态派生）。需要明确：容器**不认识**翻译与 Git（只认识「组件 = id + 图标 + 语义 + 内容槽」与「动作 = id + 图标 + 语义 + onClick」），两个宿主各自提供清单 —— 否则 `:ui-kit` 会被迫依赖 `:translate` / `:app` 的类型（方向就反了）。
- `LocalTranslateBubbleHost` 的 provide 点在 `MainActivity`（`:app`，`MainActivity.kt:139-148`）；容器在 `:ui-kit` 时，**会话与页面身份由宿主注入**（参数或 `CompositionLocal`），`:ui-kit` 不 import 任何 `:app` / `:translate` 符号。
- `:translate` 侧仍要挂 Compose（`modules-design.md` §1 第 152-154 行）：它的**组件内容**（数据 / 设置 / 操作三个组件的界面）随 `:translate`，`translate/build.gradle.kts` 文件头与 `settings.gradle.kts` 的 `include` 注释要记「从纯逻辑变成带界面」。此时 `:translate` 仍是 `ThemeConvergenceTest` / `CardShadowSourceTest` / `ImeInsetsTest` / `BackConsumptionTest` 的**盲区**（四支的扫描根都不含它）→ 要么把这四支的扫描根扩上 `:translate/src/main`，要么把翻译的三个组件界面也放在 `:app`（**需要裁决**）。
- `TranslatePageProtocolTest` / `TranslateBootScriptTest` 的工作目录假设是**模块根**（`File("src/main/assets/translate/…")`）→ 不受容器位置影响。

### 4.5 `baseline-prof.txt`

- 现状：`app/src/main/baseline-prof.txt`（2026-12-02，versionCode 409），按**类**给 `HSPL<类描述符>;->**(**)` 规则；文件头明确「不存在的类不会让 `compile*ArtProfile` 失败……悬空规则只会让 profile 悄悄少一块，不会让构建变红」，所以每条要对着 `build/intermediates/built_in_kotlinc/perfBeta/.../classes` 核过类名。
- 侧栏影响：
  1. **新增的 facade 类要补规则**：`app/src/main/java/com/branchbase/ui/translate/TranslateBubble.kt` → `TranslateBubbleKt`（现状**没有**这条规则，翻译球不在 profile 里）；`GitWorkbenchSheet.kt` → `GitWorkbenchSheetKt`（现状也没有）；侧栏新文件同理。是否补取决于「侧栏是否在冷启动 / 首屏路径上」—— 侧栏是常驻件但只在正文页 / 代码页出现，**不在冷启动路径**，按「宁少勿错」的口径可以先不补。
  2. **容器放 `:ui-kit` 时要补一条 `:ui-kit` 的规则**：profile 里**已经有** `:ui-kit` 的类（`HSPLcom/branchbase/uikit/theme/MotionKt;->**(**)`、`HSPLcom/branchbase/uikit/theme/TypographyFamilyKt;->**(**)`，见文件头「冷启动」段的注释）→ 侧栏容器在 `:ui-kit` 时按同样的写法补 `HSPLcom/branchbase/uikit/<包>/<SideRail>Kt;->**(**)`；**规则按类描述符给，跨模块也能命中**（这与第 4 点不矛盾：`:translate` 没有任何条目只是因为没人补过）。
  3. **删文件要删规则**：`TranslateBubble.kt` 整块替换（`modules-design.md` §1）时，若 profile 里有 `TranslateBubbleKt` 规则就会变成悬空规则（静默少一块）。
  4. `MotionKt` / `PageTransitionsKt` / `NavigationShellKt` / `ImeInsetsKt` 已在 profile 里（文件头「根导航与页面切换」段）→ 侧栏的错峰入场走 `MotionKt` 已被覆盖，**不用新增**。
  5. `:translate` 的类现在**不在** profile 覆盖范围（没有任何 `com/branchbase/translate/…` 条目）→ 翻译的三个组件界面若随 `:translate`，同样不在覆盖范围；按「宁少勿错」可不补，但要在 `BUILD-NOTES` §十的口径里记一句「侧栏不在冷启动路径」。

### 4.6 按字面量命中 KDoc / 注释的钉子（改注释会误伤）

这一类是「**钉子扫的是原文（含 KDoc）**」或「**钉子定位靠函数签名字面量**」，改注释 / 改签名会假红或假绿：

| 钉子 | 命中的字面量 | 误伤方式 |
|---|---|---|
| `GitPanelStageTest.宿主真的渲染的档不许标成待接入` | `functionBody(src, "fun GitPanelContent(")`（`GitPanelStageTest.kt:96-99`、`148-153`：`indexOf(signature)` → `indexOf("\n}\n")`） | 改 `GitPanelContent` 的**签名**（哪怕只加一个参数）→ `找不到函数` 断言红；函数体里若出现 `"\n}\n"` 会提前截断 |
| `GitWorkbenchWiringTest.面板档位住在页面级` | `repo.contains("var gitPanelStage by remember {")`（正向）+ `!repo.contains("var stage by remember {")`（**负向**） | 负向那条扫的是 `RepositoryScreen.kt` **全文（含注释）**：侧栏若在注释里写「不要 `var stage by remember {`」会假红 |
| `GitWorkbenchWiringTest.占位：立刻现身、与内容等高、三态分明` | `host.contains("if (!git.loaded)")`、`state.contains("LocalRepoGitState(exists = false, loaded = false)")`、`!text.contains("PlaceholderSwap(loading = true")` | 后两条是**负向 / 精确串**：注释里写一句「不要用 `PlaceholderSwap(loading = true`」会假红；`LocalRepoGitState(exists = false, loaded = false)` 的构造写法改一个字就红 |
| `FloatingLayeringTest` | `code(path)` 会**先剥注释**（`FloatingLayeringTest.kt:41-45`：去 `/* */` 与 `//` 行）→ 它的断言不受注释影响；但 `凭据横幅在内容区的上一层` 用 `repo.substring(bannerAt - 200, bannerAt).contains("if (activeToken != null)")`（**位置窗口**） | 在 `RepoCredentialBanner(` 之前 200 字符内改注释 / 插代码会误伤 |
| `GitWorkbenchWiringTest.设置列表的进入必须带 openGitPanel` | `text.indexOf("fun enterRepo(")` → `text.substring(at, text.indexOf("\n    }", at))` | 改 `enterRepo` 签名或函数体的缩进 / 结束大括号位置会误伤 |
| `GitWorkbenchWiringTest.合并：预解析的触发点是弹窗出现那一刻` | `Regex("""MergePreparse\.start\(""")` 计数恰好 1 + `page.contains("force = true")` | 注释里出现 `MergePreparse.start(` 会让计数变 2 |
| `LogAnchorsTest` | `sources.entries.firstOrNull { text.contains("\"$tag\"") }`（**扫全文含注释**，`LogAnchorsTest.kt:27-36`） | 注释里写一次 `"Git工作台"` 就能让「表里的 tag 没人用」这条**假绿**（表不会腐烂的保证被绕过） |
| `GitWorkbenchWiringTest.新锚点 Git工作台 的四个入口` | `source(path).contains("GIT_WORKBENCH_LOG_TAG")`（扫全文含注释） | 同上：注释里提一次常量名就假绿 |
| `BackConsumptionTest.页面不得裸用 BackHandler` | `Regex("\\bBackHandler\\s*\\(")`，扫全文但**排除 import 行**（`BackConsumptionTest.kt:38-46`） | 注释里写 `BackHandler(` 会假红（`\b` 排除了 `PageBackHandler(`，但注释里的裸 `BackHandler(` 会命中） |
| `CardShadowSourceTest` | `stripComments` 后扫 `(?<!card)shadow\(`（`CardShadowSourceTest.kt:38-75`） | 已剥注释 → 不受注释影响；但**字符串字面量**里的 `shadow(` 会命中 |
| `I18nUiTextTest` | `stripComments` 后扫 CJK（`I18nUiTextTest.kt:40-76`） | 已剥注释 → 不受影响；但 `logLabel` 是唯一放行（`line.contains("logLabel")`） |
| `ThemeConvergenceTest` | 扫**全文含注释**的 8 位色值与 `Color(0x……)`（`ThemeConvergenceTest.kt:74-103`） | 注释里写一个 `0xFF28A745` 会假红 |
| `TranslateBootScriptTest` | `js.contains("if (state.auto) on();")`（正向）+ `!js.contains("localStorage.getItem(")` 等（**负向**） | 扫的是 `03-boot.js` **全文含注释** → 注释里提一次 `localStorage.getItem(` 就假红 |
| `ImeInsetsTest.only the ime host touches WindowInsets_ime` | `it.second.contains("WindowInsets.ime")`（扫全文含注释） | 注释里写 `WindowInsets.ime` 会假红 |
| `UiTextResourcesTest` | `translate.contains("-> \"下划线\"")`（负向，扫全文） | 注释里写这个串会假红 |

**给侧栏落地的实操建议**：新写的侧栏文件在 KDoc 里**避免**出现这些字面量（`var stage by remember {`、`PlaceholderSwap(loading = true`、`BackHandler(`、`localStorage.getItem(`、`WindowInsets.ime`、`0xFF……`、`"Git工作台"` 等）；确需提及时写成「`PageBack` 处理器」「六位色值」这类不等值的说法。

### 4.7 动作段改造（用户 2026-12-07 裁决：拉取 / 推送 / 提交 / 更多）

> **裁决**（§0.1 第 2 条）：动作段从已落地的 **D-u 固定 4 枚**（分支管理 / 对比分支 / 本地分支同步 / **更多**）改成
> **拉取 / 推送 / 提交 / 更多**；原 4 枚里的「分支管理 / 对比分支 / 本地分支同步」**归宿＝进「更多」**（用户裁决）。
> 本节补三件事：① 现有 4 枚的实现位置与调用链；② 搬进动作段后**必须保留的既有口径**；③ 因此要改的钉子。

#### 4.7.1 现有动作条 4 枚：实现位置与调用链

动作条本体在 `GitWorkbenchSheet.kt:473-525`（`ActionBar(actions, more)`）：前 3 枚来自宿主传的 `actions: List<GitBubbleAction>`，第 4 枚**固定**是「更多」（`BranchbaseIcons.Filled.MoreVert` + `R.string.action_more`），其内容来自宿主传的 `more`（Material `DropdownMenu` + `DropdownMenuItem`）。每枚按下先打一条 `Logger.ui("Git 工作台 ▸ 动作「${action.key}」", GIT_WORKBENCH_LOG_TAG)`（第 488 / 517 行）再调 `action.onClick()`。**动作条这一族没有任何后果弹窗** —— 后果弹窗（`GitOutletDialog`）只服务**工作区档的四个写出口**。

| 宿主 | 枚 | `key` / 标签 / 图标 | 组装位置 | 按下走哪条路 | 有没有后果弹窗 / 决策页前置 |
|---|---|---|---|---|---|
| 代码页 | 1 | `branch` / `nav_branch_manage` / `AccountTree` | `RepositoryScreen.kt:1871-1876` | `onOpenBranchManage` → `showBranchManage = true`（`RepositoryScreen.kt:1422`）→ `RepoRoute.BranchManage`（第 653 行）→ 分支管理页 | **无**。切 / 建 / 删分支的决策在那一页里；`enabled` 恒 `true` |
| 代码页 | 2 | `compare` / `action_compare_branches` / `CompareArrows` | `RepositoryScreen.kt:1877-1883` | `enabled = otherBranch != null`（`branches.firstOrNull { it != defaultBranch }`，第 1833 行）→ `onOpenCompare(defaultBranch, it)` → `comparePair = b to h`（第 1423 行）→ `RepoRoute.BranchCompare`（第 654 行） | **无**（只读对比） |
| 代码页 | 3 | `sync` / 标签三态 / `Sync` | `RepositoryScreen.kt:1884-1895` | `enabled = localGit.exists`；**标签会变**：`needsPush` → `action_push_local_branch`、`needsPull` → `action_pull_remote_branch`、否则 `nav_local_branch_sync`（第 1887-1891 行）；但 **`onClick` 恒为 `onOpenLocalSync`**（第 1894 行）→ `showLocalSync = true`（第 1424 行）→ `RepoRoute.LocalSync`（第 658 行）→ `LocalBranchSyncScreen`（第 907 行） | **无**。二次确认在同步页里：切换并拉取 `confirmSwitchPull`、放弃本地 `confirmDiscard`（`LocalBranchSyncScreen.kt:372-406`） |
| 代码页 | 4（更多） | `refresh` / `action_refresh` / `Refresh` | `RepositoryScreen.kt:1898-1905` | `onRefresh` → `refreshTick++` | 无（只读） |
| 文件页 | 1 | `edit` / `action_edit` / `Edit` | `RepositoryFileViewer.kt:781-801` | 仅 `!loading && error == null` 时才有这一枚（第 780 行）→ `editing = true; draft = content` + 草稿恢复检测 | **无**。编辑态自带「取消 / 保存」与草稿守卫（`showDraftGuard`） |
| 文件页 | 2 | `branch` / `nav_branch_manage` / `AccountTree` | `RepositoryFileViewer.kt:802-808` | `onOpenBranchManage()` | 无 |
| 文件页 | 3 | `sync` / `nav_local_branch_sync` / `Sync` | `RepositoryFileViewer.kt:809-817` | `enabled = localGit.exists` → `onOpenLocalSync()`；**标签不随 `needsPush` / `needsPull` 变**（与代码页不一致） | 无 |
| 文件页 | 4（更多） | `refresh` / `action_refresh` / `Refresh` | `RepositoryFileViewer.kt:819-825` | `gitTick++` | 无 |

**四条结论**：

1. **两个宿主的动作条已经不一致**（代码页 `branch / compare / sync`；文件页 `edit / branch / sync`）→ 侧栏统一成「拉取 / 推送 / 提交 / 更多」时，文件页的 `edit` 与代码页的 `compare` 都要有归宿（进「更多」，用户已裁决原 3 枚进「更多」，这两枚同理）。
2. **现有第 3 枚已经在「假装」是推送 / 拉取**：标签会变成「推送本地分支」/「拉取远端分支」，但 `onClick` **恒为「打开同步页」** —— 这就是「**不许一按就发生**」的现成实现方式，侧栏应沿用（动作段按下 = 打开有确认 / 有决策的地方，而不是直接跑引擎）。
3. **动作条不参与返回键**：`panelBack` 只看 `Collapsed / Expanded`（`GitPanelStage.kt:75-78`）；动作条按下后打开的是**宿主路由**（`RepoRoute.BranchManage` / `BranchCompare` / `LocalSync`），返回键由 `PageSwitcher(onBack = …)` 兜底（`RepositoryScreen.kt:789-800`）→ 侧栏动作段打开全屏页时必须走同一条路由链路，**不能在侧栏里自己叠一层**。
4. **动作条与工作区档的四个写出口是两套**：`onCommit` / `onUndo` / `onUpstream`（`GitWorkspacePanel.kt:595-607`）走 `outletFlow.pending` → 后果弹窗；动作条这一族**一个写出口都没有**。把「提交」搬进动作段 = 让动作段第一次承载写出口，**必须补上后果弹窗这一层**（见 §4.7.2）。

#### 4.7.2 搬进动作段后必须保留的既有口径

**提交**（现状唯一链路，两个宿主同形）：

| 步骤 | 实现 | 必须保留的口径 |
|---|---|---|
| ① 出口 | 工作区档「提交…」胶囊 → `outletFlow.pending = GitOutlet.Commit`（`RepositoryScreen.kt:1450` / `RepositoryFileViewer.kt:867`） | 动作段的「提交」**只把 `pending` 触发起来**，不自己调引擎 |
| ② 后果弹窗 | `outletFlow.pending?.let { GitOutletDialog(...) }`（`RepositoryScreen.kt:1502-1512`）；弹窗只有「继续 / 取消」，**没有第三枚「就这样吧」**（`GitOutletFlow.kt:98-107`） | **D-l / §3.6**：「有后果的动作，点下去先看见后果」。动作段若跳过这一层，等于与工作区档那条出口出现两条不同深度的链路 |
| ③ 现读快照 | `openOutletDestination(Commit)` **现读一次 `gitStatus`**，不吃面板里那份可能已过期几十秒的快照（`RepositoryScreen.kt:330-332`、`343-364`） | 「拿旧快照去提交，用户看到的清单与实际提交的不是一回事」 |
| ④ 空清单 | `files.isEmpty()` → Toast `error_nothing_to_commit`，**不进空页面**（`RepositoryScreen.kt:354-363`） | 「说实话比进一个空页面好」 |
| ⑤ 决策页 | `StageCommitScreen(files = outletStageFiles, mode = CommitMode.LOCAL_REPO, …)`（`RepositoryScreen.kt:969-993`）；**清单只作展示、不按文件勾选**（引擎 `commit_repo` 先 `add_all(".")`，`GitOutletFlow.kt:172-173`） | 提交信息输入**留在 `StageCommitScreen`**，不进侧栏组件页（省掉组件页的 IME 契约，§2.6 / §3.8）；钉子 `GitWorkbenchWiringTest.本地仓库档的提交不提供按文件勾选` |
| ⑥ 身份 | `commitIdentityReady(context)` 为假 → `AuthorIdentityScreen`（`RepositoryScreen.kt:987-990`、`996-1022`）；判据是 **prefs 里有没有**，不是引擎默认值（`GitOutletFlow.kt:154-164`）；「仅本次使用」时把 name / email 只用这一次（第 1009-1019 行） | 「写完再发现作者是 `Branchbase` 就晚了」 |
| ⑦ 执行 | `runLocalRepoCommit`（`GitOutletFlow.kt:175-223`）：`TaskStore.start(TaskKind.COMMIT)` → `RustBridge.gitCommit` → 成功 `TaskStore.success` + `onChanged()`；失败 `TaskStore.fail(引擎原话)` | 任务中心记一条；成功后**必须** `refreshTick++` / `gitTick++`（否则「提交完了工作区还写着 3 个改动」，`RepositoryScreen.kt:964-965`） |
| ⑧ 文案 | `note_outlet_commit` / `note_outlet_undo` / `note_outlet_upstream` 各写各的（`GitOutletFlow.kt:69-75`） | 「撤销」⟷「删除本地副本」不共用文案（钉子 `三个出口各查各的说明文案`） |

**推送**（现状有**两条口径不同**的链路 —— 必须选一条并写明）：

| | 链路 A：设置 → 本地仓库的「推送」行 | 链路 B：动作条第 3 枚 → `LocalBranchSyncScreen` |
|---|---|---|
| 入口 | `SubPageScreens.kt:1400-1419` `doPush(name)` | `LocalBranchSyncScreen.kt:142-144` `pushBranch(name)` |
| 前置 | 先读 `gitStatus`；`st == null` → 报错；**`!st.hasUpstream` → `page = LocalPage.Upstream(name)`（先引导设上游）** | 进入页面先 `fetchRemote(prune = true)`（第 109-119 行）看清 ahead/behind |
| 引擎 | `RustBridge.gitPushDetailed(dir, token, st.branch)` | `RustBridge.gitPushDetailed(dir, token, name)` |
| 任务中心 | **有**：`TaskStore.start(TaskKind.PUSH)`（第 1407 行） | **无**：页面内 `busy` + `Feedback`（`run`，第 123-140 行） |
| 拒推 `"nff"` | `TaskStore.fail(state_push_rejected)` + **`page = LocalPage.Fork(name)`（跳「复刻」决策页）**（第 1412 行） | 只经 `gitOutcomeText` 渲染成「远端有新的提交（分叉）…」（`EngineError.kt:125-133`），**不跳决策页** |
| 日志 | `Logger.net("git push ${st.branch} ($name) → …", "LocalGit")` | `run` 里 `Logger.net("$label ($repoName) → …", "LocalGit")` |
| 成功后 | `feedback` | `reloadKey++` + `onChanged()` |

必须保留：① **拒推（`"nff"`）必须有出路**（决策页或可行动的原因文案，**绝不能把哨兵串 `"nff"` 直接拼进界面** —— `EngineError.kt:125-131` 的注释）；② 上游缺失时先引导设上游，不是硬推；③ 任务中心记一条（A 有、B 没有 → 动作段必须统一到「有」，否则「推完了任务中心里什么都没有」）；④ `busy` 期间不可重复点；⑤ 危险动作的 `danger` **由动作自己声明**、不靠 `label.contains("放弃")` 猜（`LocalBranchSyncScreen.kt:74-85`、`456-458`：文案抽成资源后那个判断在英文界面下永不成立）；⑥ 同页的 `setUpstream`（`gitPushSetUpstream`）/ `trackRemote`（`createBranchLocal` + `gitPushSetUpstream`）/ `discardLocal`（`gitResetHardRemote`，**二次确认**）/ `syncAll`（`planSync` 逐个推拉）**不搬进动作段**（它们是同步页的完整能力）。

**拉取**：

| | 链路 A | 链路 B |
|---|---|---|
| 入口 | `SubPageScreens.kt:1381-1398` `doPull(name)` | `LocalBranchSyncScreen.kt:146-149` `pullCurrent()` |
| 引擎 | `RustBridge.gitPullDetailed` | `RustBridge.gitPullDetailed` |
| 语义边界 | — | **只作用 HEAD**（文件头第 69 行：libgit2 的 pull 只作用于 HEAD）；非当前分支要「切换并拉取」并**二次确认**（`confirmSwitchPull`，第 372-387 行） |
| `"nff"` | `TaskStore.fail(state_diverged_needs_decision)` + `page = LocalPage.Fork(name)`（第 1391 行） | 同推送：只渲染原因 |
| 任务中心 | **有**：`TaskKind.PULL`（第 1385 行） | **无** |

必须保留：① `pull` 只作用于当前分支，非当前分支必须「切换并拉取」+ 确认；② 拉取前的 `fetch`（否则 ahead/behind 是旧的）；③ `"nff"` 的决策出路；④ 任务中心记一条；⑤ 成功后 `onChanged()` / `refreshTick++`。

**动作段的「拉取 / 推送」置灰真源**：`LocalRepoGitState.needsPush = exists && ahead > 0`、`needsPull = exists && behind > 0 && ahead == 0`（`LocalRepoGitState.kt:64-65`）→ **分叉（`ahead > 0` 且 `behind > 0`）时两个都不为 true**。现状动作条第 3 枚此时回落成「本地分支同步」；动作段固定 4 枚时若两枚都置灰，用户会以为坏了 → 见 §4.7.4 第 3 条。

**更多**（用户裁决：原 3 枚进「更多」）：`more` 从 1 项（`refresh`）变成 4 项（分支管理 / 对比分支 / 本地分支同步 / `refresh`），文件页还要加 `edit`（5 项）。要复核：① `DropdownMenu` 是 Popup（独立窗口）→ 拿不到根宿主 `imePadding`（「更多」里没有输入框，暂时无碍，但**不要**在「更多」里放输入）；② `GitBubbleAction.enabled` → `DropdownMenuItem(enabled = …)` 的置灰口径照旧；③ `GitBubbleAction.keepOpen` 仍无读者（§4.2）。

#### 4.7.3 因此要改的钉子

| 钉子 | 现有断言 | 动作段改 4 枚后 |
|---|---|---|
| `GitWorkbenchWiringTest.面板里不许出现任何 git 写操作` | `panelSources`（9 个文件）+ `readOnlyPageSources`（2 个）里不许出现 `RustBridge.gitCommit(` / `gitPushDetailed(` / `gitPushSetUpstream(` / `gitPullDetailed(` / `gitCloneDetailed(` / `gitResetSoft(` / `gitResetHardRemote(` / `gitAmend(` / `gitRevert(` / `gitFetchRemote(` / `checkoutBranch(` / `createBranchLocal(` / `deleteBranchLocal(` / `discardAllChanges(` / `gitFetchDeepen(`（`GitWorkbenchWiringTest.kt:64-84`） | **扫描范围必须重新划界**：动作段若只是「给出口」（按下 → 宿主弹窗 / 打开决策页），「零写操作」不变，**侧栏容器文件（`:ui-kit`）必须加进 `panelSources`**（否则它不在扫描范围里 —— 这是本轮最容易漏的一处）。好消息：`gitPushDetailed` / `gitPullDetailed` / `gitCommit` **已经在写操作全表里**，所以「动作段图省事直接推拉」会被这条拦住 |
| `GitWorkbenchWiringTest.两个宿主都必须把出口接上面板` | 两个宿主各含 `onOpenBranches =` | 「分支管理」从动作条进「更多」后，出口回调名可能变（工作区档仍在用 `onOpenBranches`）→ 断言要扩成「两个宿主都要给『更多』接上分支管理 / 对比 / 同步」 |
| `GitWorkbenchWiringTest.四个写出口：两个宿主都接、弹窗在外层、动作只在宿主侧` | `onCommit =` / `onUndo =` / `onUpstream =` 两个宿主各接；`GitOutletDialog(` / `outletFlow.pending?.let` 在宿主；`StageCommitScreen(` / `UndoCommitScreen(` / `UpstreamSetupScreen(` 三个目的地；面板族不许有 `GitOutletDialog(` / `runLocalRepoCommit(` | 「提交」搬进动作段后**仍是宿主的出口**（动作段只触发 `outletFlow.pending`）→ 这条**应保持成立**；要**新增**一条同形断言：动作段的「提交 / 推送 / 拉取」在两个宿主各接一次，且**都不许直接调引擎**（照 `onDeepen` / `onOpenDiff` 的模板） |
| `GitWorkbenchWiringTest.三个出口各查各的说明文案，且回退已并入删除（D-l）` | `note_outlet_commit` / `note_outlet_undo` / `note_outlet_upstream` 各查各的；`GitOutlet.Rollback` 与 `note_outlet_rollback` 不许再出现 | 动作段新增「推送 / 拉取」→ **它们的后果说明文案也必须各写各的**（推送 ≠ 拉取 ≠ 提交），并加进这条（或新增同形断言）；否则会出现「三个动作共用一句说明」 |
| `GitWorkbenchWiringTest.本地仓库档的提交不提供按文件勾选` | `CommitPrepScreens.kt` 含 `CommitMode.LOCAL_REPO` / `if (!localRepo && mode != CommitMode.SINGLE_FILE && selectedCount == 0)` / `localRepo`；引擎 `core/src/git/mod.rs` 含 `add_all(["."]` | 不动（提交仍在 `StageCommitScreen`）；但建议加一条「动作段的提交必须落到 `StageCommitScreen(`」，防止有人给动作段另拼一个提交页 |
| `GitPanelStageTest`（9 例） | 深度 0/1、`panelBack`、`panelDirection`、`available`、`initialGitPanelStage`、两个宿主含 `panelBack(` | 本轮必改（§4.1）；动作段改 4 枚**不改变深度语义**（动作段不是一档），但 `GitPanelKind.available` 这套「待接入」机制与「组件注册表」的关系要重新表态 |
| `GitBubbleModeTest`（6 例） | `showGitBubble` 的 8 个真值用例 + 「只有这两个调用点」+ 判定实现原文 | 本轮必改（§4.1）；动作段改 4 枚不影响门控（门控管「侧栏出不出现」，不管「动作段有哪几枚」） |
| `I18nUiTextTest` / `UiTextResourcesTest` / `tools/i18n` | 显式清单 + 新键中英都存在且值不同；CI 硬门禁 `--min-coverage 100` | 动作段 4 枚的标签：`action_commit` / `action_more` 已有；「拉取」「推送」要确认是否已有可复用的 key（`action_pull` / `action_push` / `action_push_branch` / `label_pull` / `action_push_local_branch` / `action_pull_remote_branch` 都在 `strings.xml` 里）→ **优先复用、别新造近义 key**；新 key 走 `tools/i18n/strings.tsv` → `extract.py --apply`，并记住「表里一个字面量只能有一行」（`git-mode-design.md` §9 登记清单：重复会让 `extract.py` 直接 `SystemExit`，而 `check-i18n` 查不出这种停摆） |
| `LogAnchorsTest` + `GitWorkbenchWiringTest.新锚点 Git工作台 的四个入口` | 表 ↔ 源码双向；四个入口文件各含 `GIT_WORKBENCH_LOG_TAG` | 动作段 4 枚各打一条 `动作「${action.key}」`（`GitWorkbenchSheet.kt:488` / `517` 已有这个形状），`key` 一次定好（§4.2 的 `GitBubbleAction` 行）；推送 / 拉取的**结果**（成功 / `"nff"` / 失败原因）也要留痕（现状两条链路都有 `Logger.net(…, "LocalGit")`） |
| `GitWorkbenchWiringTest.加深跑的是任务中心那一套进度` | 加深必须 `TaskStore.start(` + `TaskKind.DEEPEN` + `RustBridge.gitCloneProgress()` + `CloneProgressDialog(` | 动作段的「推送 / 拉取」若统一到任务中心（A 链路口径），要新增同形断言（`TaskKind.PUSH` / `TaskKind.PULL` 已存在，`SubPageScreens.kt:1407` / `1385`）；**B 链路（`LocalBranchSyncScreen`）现在不走 TaskStore** → 统一时要么给它补上，要么在规格里写明「动作段走 A、同步页走 B」并接受两套口径 |

#### 4.7.4 三个必须裁决的细节（别默认）

1. **动作段的「推送 / 拉取」走 A 链路（任务中心 + Fork 决策页）还是 B 链路（同步页）**：现状两条并存且口径不同（任务中心 / 拒推出路 / 上游引导 / 日志形状）。建议动作段走 **A**（有任务记录、拒推有决策页、上游缺失有引导），组件页里的「本地分支同步」继续走 B。
2. **「提交」在动作段按下后的第一落点**：进后果弹窗（与工作区档的胶囊同一条）还是直接进 `StageCommitScreen`？建议**保留后果弹窗**（D-l），否则动作段会变成「按一下就跳到提交页」，与工作区档那条出口出现两条不同深度的链路，用户也会失去「先看见后果」这一层。
3. **分叉态（`ahead > 0` 且 `behind > 0`）时动作段怎么画**：`needsPush` 与 `needsPull` 都为 false（`LocalRepoGitState.kt:64-65`）→ 现状第 3 枚回落成「本地分支同步」。动作段固定 4 枚时若两枚都置灰，用户会以为坏了；建议其中一枚改成「分叉 · 去处理」并指向 `LocalPage.Fork` / 同步页的 `discardLocal`（**二次确认**），另一枚置灰并给出原因（设置页的「禁用行必须写原因 + 给出路」口径）。

#### 4.7.5 组件页宽度变化对内容的影响（连带）

用户裁决组件页宽 = `max(268dp, min(360dp, 屏宽 × 2/3))`（§0.1 第 4 条）→ **比现状两个面板都宽**（Git 卡片 268dp：`GitWorkspacePanel.kt:46`；翻译面板 288dp：`TranslateBubble.kt:180`）。连带影响：

- `panelViewAreaHeight` 的四个固定值（340 / 330 / 280 / 260 dp，`GitWorkspacePanel.kt:286-291`）是**按 268dp 卡片算的**（注释：「数值取自各档原本的内容上限 + 页脚」）→ 组件页变宽后内容更矮，固定高要重新按实测高度算（§2.8 / §3.5）；`clipToBounds()` 的「静默裁掉」风险随之下降，但**留白会变多**（§3.5 的「留白是稳定的，撑高是跳动的」）。
- `GitPanelTabs`（卡片形态，`GitWorkspacePanel.kt:346-376`）用 `FlowRow` 是因为「面板宽 268dp、可用 248dp，而英文四档连内边距约 273dp」→ 组件页变宽后**四档可以回到一行**，但**不要**因此把 `FlowRow` 改回 `Row`（大字体下会重演「词内折三行」）。
- 翻译面板的 `ActionRow`（`chunked(2)` 两列网格，`TranslateBubble.kt:628-651`）在更宽的组件页里可以三列，但**网格列数变化会改变高度** → 与 §2.8 的「固定高」冲突，建议保持两列。

---

## 5. 未验 / 不确定

| # | 结论 | 依据 | 需要什么才能确认 |
|---|---|---|---|
| 1 | 翻译球在「概览 Tab 有 README、翻译开着」时切到别的 Tab，**球仍会画在新 Tab 上**（`pageBound` 不随可见性变） | 读代码：`TabSwitcher` 保活（`PageTransitions.kt:720-744`、`757-790`）+ `bind`/`unbind` 挂在 `DisposableEffect(webView, translateBubble, translateHost)`（`ReadmeWebView.kt:441-452`）+ 球在根层（`MainActivity.kt:144-147`） | **真机**：开翻译 → 概览 Tab → 切「代码」Tab → 看球是否还在。容器侧无法装包（`pm install` 被策略拦），需用户侧安装 |
| 2 | 翻译面板展开时按系统返回**不会**先收起面板（会直接走页面返回） | 读代码：`TranslateBubble.kt` 全文无 `BackHandler` / `PageBackHandler` | 真机：面板展开 → 按返回 → 看是收起面板还是关页面 |
| 3 | 抽屉的遮罩**不盖**悬浮底栏（底栏仍可点、切 Tab 时抽屉状态保留） | 读代码：`NavigationShell.kt:215-261`（内容 Box 之后才画栏）+ 抽屉在 `content` 里 | 真机：抽屉展开 → 点底栏另一个 Tab → 看抽屉是否还在 / 遮罩是否压暗底栏 |
| 4 | 设置页改了翻译设置后回到正文页，面板上的 `settings` 镜像**仍是旧值** | 读代码：`TranslateSettingsScreen.kt` 的 12 处写不调 `applySettings` / `command`；`bind` 的键不含设置版本（`ReadmeWebView.kt:441`）；WebView 有 holder 复用（第 470-490 行） | 真机：正文页开面板 → 设置页改目标语言 → 回到正文页看面板显示 |
| 5 | 抽屉半屏 ⇄ 全屏切换**无动画**、段切换**无 `PanelSwitcher`** | 读代码：`GitWorkbenchSheet.kt:196-225`、`440-471`；`PanelSwitcher` 零调用点 | 读代码已足够（不需要真机）；但「规格写有、实现没有」这一条建议在改规格时由规格代理复核 |
| 6 | 面板「重试」出现时翻译面板**高度跳一行** | 读代码：`TranslateBubble.kt:423-431` + `628-651`（`chunked(2)`）+ `352-360`（内容高） | 真机：制造失败态 → 看面板是否变高 |
| 7 | 抽屉的 `ActionButton`（`height(46.dp)` 定高）在 130–200% 字号下**裁字** | 读代码：`GitWorkbenchSheet.kt:536-560`；`LargeTextLayoutTest` 的清单不含该文件 | 真机：大字号 + 英文 → 看动作条标签 |
| 8 | 侧栏挂根层时**拿不到** `LocalFloatingBarReservedHeight`（恒 0.dp） | 读代码：Provider 在 `FloatingNavigationShell` 内（`NavigationShell.kt:223-227`），球在 `NavigationShell` 外（`MainActivity.kt:139-148`） | 读代码已足够；真机可加一行日志确认读到的值 |
| 9 | 侧栏在根层时 `PageBackHandler` 会**永远抢返回键**（`LocalPageActive` 默认 true） | 读代码：`PageTransitions.kt:565`、`652-655` | 读代码已足够 |
| 10 | 参考帧的数值（栏宽 61dp / 图标 18dp / 间距 52dp / 握柄 6×44dp）是按 3.0 密度从 1080×2376 录屏换算的 | 简报 §0 的换算；本审计**未**独立复核录屏（`design/side-rail/references/` 只读、未看帧） | 若要复核需看参考帧；本审计只把它当输入 |
| 11 | 侧栏 ③ 段 ≥48dp + 底栏让位（≈88dp）+ ① 段 + ② 段 6 枚 × 52dp 在小屏上会挤 | 算术估算（未在真机验证；`GlassBackdrop.ContainerHeight` 与 `navPlan.height` 的实测值随断点变，`NavigationShell.kt:188-189`） | 真机：360×640 级别 + 6 枚组件 |
| 12 | 「点底栏切走 → 同步收起组件页」这条路径在 A 方案下**没有现成钉子** | 读代码：`FloatingLayeringTest` / `GlassBarWiringTest` 都不覆盖 | 落地时新增断言 |

**未做的核查**（明确说明）：本审计**没有**读 `design/side-rail/references/` 的任何帧（只用了简报 §0 的转述）；**没有**读 `CommitGraphModels.kt` / `GitRefsModels.kt` / `FileHistoryModels.kt` 的纯逻辑细节（它们是纯函数 + 单测，侧栏只换载体，不改信息架构）；**没有**读 `GlassBar.kt` / `MoreBubble.kt` / `LiquidGlassDrag.kt` 的实现细节（只引用了 `FloatingBar.kt` 的语义范式与 `ResidualMotionRuntimeTest` 的 `motionSpec` 钉子）；**没有**跑任何测试或构建。

---

## 6. 与简报口径的冲突 / 需要补充的地方

> **读法**：本表按**当前状态**分三类 —— **已裁决**（用户 2026-12-07 拍板 / 规格代理已在 `docs/specs/side-rail-design.md` 落定）、**仍开放**（需要拍板）、**本轮连带**（裁决后必须同步的文档 / 钉子）。
> 写作时工作树里 `docs/specs/modules-design.md` §1 已被规格代理改写成指向 `side-rail-design.md` 的指针（原「默认左」「遮罩待定」等条目已不在），`docs/specs/git-mode-design.md` 也有 +45 行改动；本表按**改写后**的状态写。

| # | 项 | 简报口径 | 既有文档 / 代码口径 | 状态与建议 |
|---|---|---|---|---|
| 1 | **停靠边** | §2：「默认**右**，可换左」 | `modules-design.md` §1 原写「默认**左**侧」（2026-12-06 定）；现已被规格代理改写成指针 | **已裁决＝默认右**（§0.1 第 5 条）。`side-rail-design.md` §2.4 已记「这一条改了 `modules-design.md` §1 原写的默认左」+ 理由（停左会与系统左缘预测性返回抢边）。**连带**：原型与其它文档里不要残留「默认左」 |
| 2 | **组件页遮罩** | §2：「覆盖正文 + **有遮罩**（用户 2026-12-06 已裁决）」 | `modules-design.md` §1 原写「待定……倾向覆盖但无遮罩」；现已标注「上一版这里写的『有无遮罩待定、倾向无遮罩』**已过期**」 | **已裁决＝有遮罩**。实现口径见 §2.2 / §3.11（遮罩用 `detectTapGestures`，不进无障碍树） |
| 3 | **① 握柄段的固定件** | §1：翻译＝「本页翻译」开关 + 收起；Git＝状态胶囊（分支 · 改动数 · 领先 / 落后）+ 收起 | `modules-design.md` §1 原表只有「翻译 + 收起」 | **已解决**：`side-rail-design.md` §1 的三段表已含 Git 状态胶囊，并把**提交模式徽标**也放进 ① 段（顺带回答了第 5 条） |
| 4 | **③ 动作段的内容** | §1：Git＝拉取 / 推送 / 提交（+「更多」） | 已落地的 **D-u 固定 4 枚**＝分支管理 / 对比分支 / 本地分支同步 / 更多（`RepositoryScreen.kt:1870-1905`）；「提交」在工作区档的八枚胶囊里（`GitWorkspacePanel.kt:591-621`） | **已裁决＝改成 拉取 / 推送 / 提交 / 更多**，原 3 枚**进「更多」**（§0.1 第 2 条）。落地影响见 **§4.7**。**仍开放**：① 动作段的推 / 拉走 A 链路（任务中心 + Fork 决策页）还是 B 链路（同步页）；② 「提交」按下后是否保留后果弹窗；③ 分叉态两枚都置灰怎么画（§4.7.4）；④ 文件页的 `edit` / 代码页的 `compare` 归宿（建议同样进「更多」） |
| 5 | **提交模式「抽屉徽标」的归宿** | §4：「必须写清……『抽屉徽标』这一形态的归宿」 | `git-mode-design.md` D-t：「一个组件三形态：页面 comfort 行 / 提交时 compact 行 / **抽屉徽标**」；实现是 `ModeBadge`（`GitWorkbenchSheet.kt:308-337`） | **已解决**：并入 ① 段状态胶囊（`side-rail-design.md` §1）。**连带**：本轮换载体后「抽屉徽标」这一形态消失，`git-mode-design.md` D-t 要改成「两形态 + 侧栏状态胶囊」 |
| 6 | **侧栏容器落在哪个模块** | §4：「是否等翻译侧栏落地后复用同一容器（**建议复用**）」 | `modules-design.md` §1：「落地：原生 Compose，**随 `:translate`**；`:app` 的 `TranslateBubble.kt` 整块替换」 | **已裁决＝共用容器放 `:ui-kit`**（§0.1 第 6 条）。**仍开放**：翻译的三个组件界面是否仍随 `:translate` —— 若随，四支源码级钉子的扫描根都不含它（§4.4 的表）；另 `:ui-kit` 里**绝不能**出现 `WindowInsets.ime` 字面量（`ImeInsetsTest` 的 `moduleReaders` 是精确列表） |
| 7 | **`TranslateBubbleSession` 要不要动** | §4 未提 | `modules-design.md` §1 / `side-rail-design.md` §6.2：「接口签名不动、只换实现」 | **仍开放**：组件段按页面类型声明（简报 §3.10）需要页面身份，而 `bind(owner, send)` 的 `owner` 是 WebView 实例（`BrowseEnhancements.kt:71-80`）。三个选项见 §4.2 第一行 |
| 8 | **「重试」在 ③ 段** | §1：「重试（**失败时才出现**）」 | — | **仍开放**：会出现 ③ 段高度变化 + 错峰入场重播（§2.8 / §3.1）。建议规格补一句「动作段固定槽位」或「只对新出现的那一枚播入场」 |
| 9 | **侧栏与底栏的 z 序** | §3.9：「侧栏动作段必须在悬浮底栏之上；让位高度读 `LocalFloatingBarReservedHeight`」 | 现状两种先例：球在根层（盖住底栏）、抽屉在内容层（被底栏盖住） | **仍开放（唯一还影响架构的一条）**：让位方式已裁决＝**覆盖**（§0.1 第 3 条），但「覆盖」只解决「侧栏本体盖不盖正文」，**没解决侧栏挂在哪一层**。§2.5 的 A（内容层，底栏可点 → 切走要同步收起组件页）/ B（根层，要先把让位 Provider 提到根、且组件页打开时底栏不可点）二选一 |
| 10 | **`full` 两档取消后的返回退档** | §4：「两档拖动 → 侧栏展开 / 收起（**取消高度档位**）」 | `GitPanelStage.kt:25-27`：「`full` 是抽屉自己的手势态，不进这里」 | **本轮必改**：`GitPanelStage` 的「两态 + 一个手势态」改成四档状态机（§2.4 / §3.2）；`git-mode-design.md` §3.1 与 `GitPanelStageTest` 同步 |
| 11 | **错峰入场的具体数值** | §3.3 只写「自上而下错峰淡入……动效一律走 `MotionRuntime`」 | 仓库里没有「图标列错峰入场」的现成常量；`ElementMotion.STAGGER_MS = 28`（气泡内条目）**今天零调用点** | **有分歧**：规格代理在 `side-rail-design.md` §4.3 定的是「每枚 `fadeIn(tween(MotionRuntime.duration(ElementMotion.BUBBLE_MS)))`（180ms）+ 延迟 `index × STAGGER_MS`（28ms）」；本审计建议「单枚 160ms / 间隔 40ms / 退场 120ms + 20ms」（§3.3）。两者都能用，**差别在 6 枚的收尾时长（28ms → 320ms vs 40ms → 360ms）**。无论选哪个：**必须落成 `ElementMotion` 常量**、调用处不写数字；`STAGGER_MS` 若是第一个消费者，注释要跟着改（它现在写的是「气泡内多个条目」） |
| 12 | **TalkBack 下握柄拖动不可用** | §3.4 只写「拖动跟手、钳制在窗口内……单击展开 / 收起」 | 仓库里没有「非拖动的换边出口」 | **仍开放**：换边必须有非拖动出口（设置项或长按菜单），否则 TalkBack 用户无法换边 |
| 13 | **`NonFloatingSheetGap` 这条死分支** | §3.9：「不写死 80dp」 | `RepositoryScreen.kt:1919` 的 `else NonFloatingSheetGap`（8dp）+ `FloatingLayeringTest.kt:104-107` 钉着字面量；注释仍写「占位形态」而占位形态已删（`NavigationShell.kt:84-86`） | **仍开放**：侧栏不沿用这条 `if/else`；`NonFloatingSheetGap` 与它的钉子要么保留（附「已退化为 IME 场景」的注释修正）、要么一起删并改钉子 |
| 14 | **组件页宽度** | §2：「上限不超过屏宽的 2/3」 | 现状两个面板：Git 卡片 268dp（`GitWorkspacePanel.kt:46`）、翻译面板 288dp（`TranslateBubble.kt:180`） | **已裁决＝`max(268dp, min(360dp, 屏宽 × 2/3))`**（§0.1 第 4 条）。连带影响见 **§4.7.5**（`panelViewAreaHeight` 的四个固定值要重算、`FlowRow` 不要改回 `Row`、翻译的 `ActionRow` 保持两列） |
| 15 | **Git 本轮换载体的文档连带** | §4：「本轮把它重绘成三段式侧栏」 | `git-mode-design.md`：§3.1 两态抽屉 / §3.3 动效规格 / §3.5 占位三态 / D-s（载体＝贴底抽屉，半屏 516 / 全屏 778）/ D-u（动作条固定 4 枚）/ D-t（提交模式三形态）/ §9 登记清单 | **本轮连带**（用户已裁决本轮就换）：§3.1 的「两态 + `full` 手势态」要改写；D-s 的载体改侧栏、D-u 的 4 枚改 3+1、D-t 的「抽屉徽标」消失；§3.3 的「`PanelSwitcher` 段切换 / `animateContentSize`」本来就是**实现里没有**的（§2.11），改写时不要把它当成既有能力；§9 登记清单要加「侧栏容器 / 组件注册表 / 动作段 4 枚」三行 |
| 16 | **两个「更多」并存** | — | 底栏末尾的 ⋮（`MoreBubble.kt`）与 Git 动作条第 4 枚「更多」（`GitWorkbenchSheet.kt:494-523`） | **现状已有，不是新问题**：侧栏不新增第三个「更多」；动作段的「更多」沿用第 4 枚（内容变成 4–5 项，见 §4.7.2） |
