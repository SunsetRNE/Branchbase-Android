# Git 工作台 / 提交模式 · 贴底抽屉 + 一个组件三形态 · 设计说明

> 原型：[`design/git-workbench-redesign/index.html`](../../../design/git-workbench-redesign/index.html)
> 状态：**已定版 · 已落地（2026-11-29 · 2.0.0 / 361）** —— 提交模式浮层卡；编辑态改为「保存 / 返回守卫 / 提交页」；行密度对照已加；代码未动

## 一、怎么打开

侧边栏「原型预览」。十三屏 = **收起态 / 展开（浅色）/ 展开 · 提交图（深色）/ 未拉取 /
提交模式 / 提交模式说明 / 提交时 / 预览态密度 / 编辑态密度 / 返回守卫 / 提交页 ×3**。

可点：抽屉四段、提交模式三行、徽标（跳第 ⑥ 屏）、收起态胶囊（跳第 ② 屏）、
编辑态「保存」（第 ⑪ 屏）、返回键（第 ⑩ 屏）；
第 ⑧⑨ 屏上方有「行密度」开关（现状 / 统一宽松 / 统一紧凑），两屏同时变。
抓握条可上下拖：**半屏 516dp ⇄ 全屏 778dp**。没有接线的按钮给一句「原型：…」，不假装能用。

## 二、v3 的修正：上一版与真机的偏差

v1 的代码页是照文件页截图臆造的；v2 按 `RepoHeaderRow` / `BreadcrumbBar` / `FileTreeRow` /
`GlassRepoBar` 重画。**v3 读了提交模式的源码与资源**，发现 v2 的提交模式整页都不对：

| 项 | 真机 / 源码 | v2 原型 | v3 |
|---|---|---|---|
| 三档文案 | 单次提交 / 缓存提交 / 本地管理 · git本地（`strings.xml:1863-1871`） | 单文件 / 多文件 / 本地仓库（Git）+ 自造说明 | **改回真文案** |
| 页面结构 | 三行单选：16dp 行内距 / 12dp 竖向 / 18dp 圆点 / 14sp 标题 + 12sp 说明（`ModeOptionRow` + `SettingsDensity.Comfort`） | 三张卡 + 34dp 图标牌 + 右侧圆点 | 三行结构保留，**外观改浮层卡**（有意改） |
| 行尾入口 | 第三行右侧「本地仓库」描边胶囊（1dp `BorderControl`） | 没有 | **补上** |
| 页首说明 | 已搬进抽屉（2026-11-24 决策 ②：说明不常驻） | 加了一段 lead | **删掉** |
| 说明抽屉 | 「提交模式说明」+ 逐模式三段 + 网络 / Git 代理 | 完全没画 | **补（第 ⑥ 屏）** |
| 提交时选择 | `AlertDialog` + 单选圆点 | 紧凑卡 | 有意改（组件化 + 卡面） |
| 编辑态底部 | 提交信息 + 取消 / 保存草稿 / 提交（约 104dp） | 同样一块 | **去掉**，改顶栏「保存」+ 提交页（有意改） |

一句话：**页面形态与文案回归真机，重绘只动「选中底色跟模式色走」这一件事。**

## 三、真机现状（代码坐标）

### 工作台

- `GitBubblePanel`（[GitBubblePanel.kt:126](../../../app/src/main/java/com/branchbase/ui/repository/GitBubblePanel.kt#L126)）三档：
  `Collapsed / Actions / View(kind)`（[GitPanelStage.kt:29](../../../app/src/main/java/com/branchbase/ui/repository/GitPanelStage.kt#L29)）。
- **两个宿主的动作集合不同**：代码页 6 枚（提交模式 / 分支管理·4 / 对比分支 / 同步 / 工作区 / 刷新，
  [RepositoryScreen.kt:1870-1930](../../../app/src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt#L1870-L1930)）；
  文件页 5 枚（编辑 / 提交模式 / 工作区 / 分支管理 / 同步，
  [RepositoryFileViewer.kt:724-806](../../../app/src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt#L724-L806)）。
- 状态与动作混写：`sync` 在无本地副本时把标签换成「本地仓库未拉取」；
  标题胶囊是唯一的硬编码色（`Gray900 0.86`，[:289](../../../app/src/main/java/com/branchbase/ui/repository/GitBubblePanel.kt#L289)）。

### 提交模式

- `CommitModeScreen`（[CommitModeScreen.kt:120](../../../app/src/main/java/com/branchbase/ui/profile/CommitModeScreen.kt#L120)）：
  头部徽标（三档色：蓝 / 紫 / 绿）+ 三行单选 + 一条滑动高亮 + 行尾「本地仓库」胶囊。
- 三档元数据在 [SubPageScreens.kt:579](../../../app/src/main/java/com/branchbase/ui/profile/SubPageScreens.kt#L579)：
  `labelRes / titleRes / descRes / drawerBodyRes`。
- 行组件是 `ModeOptionRow`（[:1024](../../../app/src/main/java/com/branchbase/ui/profile/SubPageScreens.kt#L1024)），
  密度由 `SettingsDensity` 给（Comfort 16/12dp、Compact 14/8dp、圆点 18/16dp）。
- 说明抽屉 `CommitModeSheet`：导语 + 三段（标题 / 副标题 / 正文）+ 脚注 + 网络组（Git 代理）。
- 提交时的 `CommitModePickerDialog`（[CommitModeStore.kt:72](../../../app/src/main/java/com/branchbase/ui/profile/CommitModeStore.kt#L72)）：
  另一套皮（AlertDialog + 圆点）。

## 四、已拍板（2026-11-29）

1. **载体**：气泡球 → 贴底抽屉（仍不跳页面；D-a 反对的是全屏工作台页）。
2. **动作条 4 枚**：分支管理 / 对比分支 / 本地分支同步 / **更多**。
   更多装未来的回退 Git 化、加深历史、切换提交模式 —— 新能力都先落这里，不再长第 5 枚。
3. **抽屉两档**：半屏 516dp（内容 300）/ 全屏 778dp（内容 560），松手按 46dp 位移吸附。
   两档各自**固定高**，取数不改尺寸（§3.5 仍成立）。
4. **提交模式 = 一个组件三形态**：设置页（comfort 行）/ 提交时（compact 行）/ 抽屉徽标（inline）。
   复用 `ModeOptionRow` 与真文案；选中态从「统一绿」改成「跟模式色走」（描边 + 圆点）。
5. **提交模式外观 = 浮层卡**：页面三行、说明抽屉三段、提交时的紧凑行都走 `cardSurface`
   （12dp 圆角 + 4dp 阴影）；选中 = 该档色 1.5dp 描边，卡上不叠底色。
6. **编辑态不显示工作台入口**。
7. **编辑态 = 顶栏「保存」+ 返回即取消**：底部整块去掉；有改动时返回先弹「保存草稿？」（文案随模式）；
   「保存」进提交页（`StageCommitScreen`），三模式各一套清单与落地。

## 五、6 枚动作的落点（一枚都不丢）

| 原气泡动作（代码页） | 落点 |
|---|---|
| 提交模式：本地管理 · git本地 | 抽屉头部徽标（点开 `CommitModeChooser(Sheet)`） |
| 工作区 | 抽屉默认段 |
| 刷新 | 状态条右侧 |
| 分支管理（徽标 = 分支数） | 动作条 ① |
| 对比分支 | 动作条 ② |
| 本地仓库未拉取（同步） | 动作条 ③（无副本时置灰） |
| （新增位子） | 动作条 ④ 更多 |

文件页同法：编辑 → ①、提交模式 → 徽标、工作区 → 默认段、分支管理 → ②、同步 → ③。

## 六、颜色分工

| 元素 | 底 | 前景 |
|---|---|---|
| 状态条（整条） | 白面浮层卡（`cardSurface` 12dp + 4dp 阴影） | — |
| 分支 | accent 12% | accent 文字档 |
| ↑ 领先 / ↓ 落后 | success 12% / danger 12%（0 时中性） | 对应文字档 / 三级色 |
| 改动数 | warning 12% | warning 文字档 |
| 上游 `origin/main` | `fill` + 1dp 描边（参照物，不是状态） | 二级色 mono，上限 110dp |
| 刷新 | `fill-strong` 圆钮 | 二级色 |
| 段标题 / 副标题 | `fill` 带（段标题带 5dp 橙点）/ `fill` 胶囊 | 二级 / 三级色 |
| 三档模式 | 选中行 = 该档色 12%；圆点 = 该档色实心 | accent / done / success，与徽标同源 |

文字一律用「文字档」：12% 底上的填充绿只有约 2:1（`ui-design.md` §2 同一条）。

## 七、编辑态（已拍板）

事实：编辑态气泡的三枚动作（提交 / 保存草稿 / 取消编辑，`RepositoryFileViewer.kt:728-743`）与
文件页底部那三枚（`:670-684`）逐字相同；抽屉还会盖住底部提交区。

**结论一：不显示工作台入口。** 要看仓库先「保存草稿」再退出编辑。

**结论二：底部那块（提交信息 + 取消 / 保存草稿 / 提交，约 104dp）整块去掉**：

| 动作 | 新行为 |
|---|---|
| 顶栏右上「保存」 | 进提交页（第 ⑪～⑬ 屏）；落点随模式：单次 PUT 远端 / 缓存进暂存区 / 本地 git commit |
| 返回 / 取消 | 没改动直接退；有改动 → 「保存草稿？」（第 ⑩ 屏），文案随模式 |
| 提交信息 + 勾选 | 搬进提交页（已存在：`StageCommitScreen`） |

提交页按模式分三套（真机现状，原型只是把它画全）：

| 模式 | 清单 | 提交落到哪 |
|---|---|---|
| 单次提交 | 无（跳过勾选，一句说明） | 直接 `PUT contents` 到远端 |
| 缓存提交 | 逐文件勾选 + 「已选 N / M 个文件」 | 进暂存区，再统一提交 |
| 本地管理 | 整工作区（只读清单 + 口径说明） | 本地 `git commit`（首次先确认提交身份） |

收益：编辑区多出约 104dp ≈ 6 行。代价：提交多一次跳页（但那一页本来就必须存在）。

**提交页头部**：`Branchbase-Android · 单次提交` 从标题下的整行副标题，收成标题同一行右侧的徽标
（10.5sp / 24dp / 模式色 12% 底 / 6dp 圆点 / 长名省略）。只改这一页：`DecisionScreenShell` 的
`subtitle` 在别的决策页是「一句说明」，不是「当前项目」；落地时给 shell 加 `badge` 槽，只有提交页传。

## 八、规格

| 元素 | 值 |
|---|---|
| 抽屉 | 顶角 20dp；半屏 516dp / 全屏 778dp；`shadow 0 -10 40`；scrim `.28`（深色 `.56`） |
| 抓握条 | 36 × 4dp，命中区 8/6dp 内边距（拖两档用） |
| 头部 | 标题 15sp / 800 + `fill` 胶囊副标题 10sp；右侧模式徽标 26dp |
| 状态条 | 白面卡 12dp + 4dp 阴影；五枚胶囊（24dp 高 / 7dp 圆角） |
| 分段 | 34dp，滑块 8dp 圆角，`transform` 220ms；无副本时「引用」置灰 |
| 内容区 | 半屏 300dp / 全屏 560dp（各自固定） |
| 动作条 | 4 枚等宽 50dp，图标 17 + 10sp 标签 |
| 提交模式卡 | 页内：16dp 外边距 / 12dp 内边距 / 12dp 圆角 / 4dp 阴影；选中 1.5dp 该档色描边 |
| 提交模式行 | Comfort：18dp 点、14sp + 12sp；Compact：16dp 点、13.5sp + 11sp（卡内 10/12dp 内边距） |
| 行密度 | 预览 12sp / 16dp，编辑 13sp / 17dp（现状）；候选统一 13·19 / 统一 12·16；行号列 34 → 30dp |
| 返回守卫 | 居中对话框（左右 24dp），标题 16sp / 正文 12.5sp/19；「不保存」= 危险文字档、「保存草稿」= 链接色 |
| 提交页 | 头部 16sp 标题 + 右侧「项目 · 模式」徽标（10.5sp / 24dp / 模式色 12% / 6dp 点 / 最长 216dp）；FactCard（1dp 描边 8dp 圆角，标题条 `Gray150`）；底部 取消 / 提交 各占一半 |
| 收起态胶囊 | 36dp，底栏（48dp）上方 12dp |

## 九、落地清单（三步）

**Step 1 · 抽屉壳**：新增 `GitWorkbenchSheet.kt`（抓握条 / 头部 / 状态条 / 分段 / 内容槽 / 动作条），
宿主替换 `GitBubblePanel`；四段内容复用 `GitPanelViewHost`。验收：`GitWorkbenchWiringTest` 不红。

**Step 2 · 状态机**：`GitPanelStage` → `Collapsed / Expanded(tab, full)`；`panelBack` 只剩「展开 → 收起」；
日志锚点改「展开 ▸ 改动 …」；同步改四个钉子测试。

**Step 3 · 提交模式组件 + 卡面**：抽 `CommitModeChooser(style)`，复用 `ModeOptionRow` 并包一层卡；
`CommitModePickerDialog` 退化成 `style = Sheet`；补 `strings.xml` + `values-en`。

**Step 4 · 行密度统一**：定一档（13/19 或 12/16），预览 `RepositoryFileViewer` 的只读行与
`BranchbaseCodeEditor.TEXT_SIZE_SP` 同时改；行号列 34 → 30dp。验收：切换「查看 ↔ 编辑」时字号与行高不跳。

**Step 5 · 编辑态改造**：去掉底部提交块，顶栏加「保存」；返回键接「有改动 → 草稿守卫」；
「保存」直接进 `FilePage.Stage`（提交页），并把 `commitMsg` 从页内状态改成提交页的入参。
验收：返回键链路（守卫 → 编辑 → 页面）三级不串；草稿恢复仍走既有 `FilePage.Draft`。

## 十、文档记账

`git-mode-design.md`：§3.1（三档 → 两态四段）、§3.3（抽屉两档 + 分段滑块）、§3.5（两档各自固定高）、
§6.1 **D-a**（载体改抽屉，仍不跳页面）、§6.2 边界；决策台账加 **D-s**（载体）、**D-t**（提交模式组件）、
**D-u**（动作条 4 枚，更多兜底）。

## 十一、仍需真机核对

- 玻璃底栏的折射 / 模糊在原型里是静态近似；抽屉盖住它时的下拉手势与系统手势条是否打架。
- 两档高度按 390×844 推的，字体放大 / 分屏后要复核。
- 「本地仓库」行尾胶囊与整行点击在 Compose 里是嵌套 `clickable`，命中区要按真机验。
- 编辑态隐藏入口后，草稿恢复链路要回归一次（保存草稿 → 退出 → 再进）。
- 行密度：预览用的是 Compose `Text` 默认行高，编辑是 `:editor` 的字体度量（EditText，12sp × 1.15）；「统一 13/19」要两边都显式设 `lineHeight`，否则仍会差半行。
- 返回守卫：`PageBackHandler` 现在把「编辑态」排在决策页与抽屉之后；加了守卫后要确认返回序列（守卫 → 编辑 → 页面）
  不会与「先退抽屉」那条抢。
- 「保存」进提交页后，提交失败要能把错误带回编辑态（现在失败只在页内 `feedback` 上）。

## 十二、落地记录（2.0.0 / 361）

| 项 | 落点 | 备注 |
|---|---|---|
| 贴底抽屉（两态四段 / 4 枚动作条 / 状态卡） | `ui/repository/GitWorkbenchSheet.kt` · `GitPanelStage.kt` · 两个宿主 | 旧气泡 UI 删除（-580 行）；代码页让开悬浮玻璃栏 72dp、非悬浮栏 8dp、文件页 24dp |
| 提交模式三形态 + 浮层卡 | `CommitModeScreen.kt`（页面卡）· `CommitModeStore.kt`（提交时底部面板）· 抽屉头部徽标 | `ModeOptionRow` 新增 `selectedDot`（默认仍是全 App 的绿） |
| 编辑态：保存 / 守卫 / 提交页 | `RepositoryFileViewer.kt` · `FilePage.Stage(fromEditor)` | 底部整块下线；返回守卫文案随模式；单文件档在提交页不再要求勾选 |
| 行密度 **12 / 16**（用户选定） | 预览（`lineHeight = 16.sp`、行号列 30dp）· 编辑（`TEXT_SIZE_SP = 12f`、`setLineSpacing(0, 1.15)`） | 两态切换不再跳 |

**未做的打磨**（不属于本次四件事，记在这里免得丢）：
1. 收起胶囊在长列表里像「孤岛」——可加浅底或与底栏同宽；
2. 空态的「拉取仓库」主按钮要接 `onClone`（宿主侧的 clone 运行器）；
3. 全局底栏（`GlassBar` / `RepoBottomBar`）的尺寸没有动 —— 那是三页共用，需单独一轮。

**已改的钉子**：`GitPanelStageTest`（两态）、`GitWorkbenchWiringTest`（面板源码表 + 日志锚点 + 单文件豁免）、`FileEditorWiringTest`（OutlinedTextField 0 个）、`FileViewerThemeTest`（正文色前置）。
