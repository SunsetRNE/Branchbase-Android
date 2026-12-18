# 底栏规格（实心悬浮 / 悬浮玻璃）与「更多」页

> 2026-12-06 的「全局统一悬浮」决策落地：底栏只剩**悬浮胶囊**一种形态，材质由设置里的
> 「悬浮玻璃导航栏」开关决定。原来的三处整宽占位栏（M3 `NavigationBar` / `RepoBottomBar` /
> 个人页整宽分支）连同 `NavigationShell` 的占位分支一起删除。
>
> 结论跨版本有效，改动前先读本文 §2 与 §7 的边界。
>
> 真源：
> - `ui-kit/src/main/java/com/branchbase/uikit/adaptive/AdaptiveLayoutPolicy.kt` —— 栏高、内边距、内容宽度、图标压缩；
> - `app/src/main/java/com/branchbase/ui/navigation/FloatingBar.kt` —— **实心悬浮胶囊 + 凸起滑块**（默认）；
> - `app/src/main/java/com/branchbase/ui/navigation/GlassBar.kt` + `Backdrop.kt` —— 悬浮玻璃胶囊；
> - `app/src/main/java/com/branchbase/ui/navigation/FloatingNavigationBar.kt` / `GlassNavigationBar.kt`
>   —— 主界面那两条薄包装（只把 `NavDestination` 翻译成栏项）；
> - `app/src/main/java/com/branchbase/ui/navigation/NavigationShell.kt` —— 唯一的悬浮槽位；
> - `app/src/main/java/com/branchbase/ui/repository/RepositoryMoreContent.kt` —— 仓库页「更多」页（拉取请求 / 提交 / 分支同步 / 设置）；
> - `ui-kit/src/main/java/com/branchbase/uikit/icons/CustomIcons.kt` —— 手绘图标（底栏「更多」的包裹箱）；
> - `app/src/main/java/com/branchbase/ui/navigation/CountBadge.kt` —— 两种材质共用的未读角标；
> - 钉子：`ui-kit/src/test/java/com/branchbase/uikit/adaptive/AdaptiveLayoutPolicyTest.kt`、
>   `app/src/test/java/com/branchbase/ui/navigation/FloatingBarWiringTest.kt`、
>   `app/src/test/java/com/branchbase/ui/navigation/GlassBackdropTest.kt`、
>   `app/src/test/java/com/branchbase/ui/navigation/GlassBarWiringTest.kt`。

## 一、一句话

三处底部导航（主界面 / 个人页 / 仓库页）**统一为悬浮胶囊**：同一份版式引擎、同一份槽位模型；
材质只有两种 —— **实心**（默认）与**液态玻璃**（设置开关）。

## 二、形态与尺寸

| 项 | 值 | 落点 |
|---|---|---|
| 栏高（不含手势条） | **48dp** | `AdaptiveLayoutPolicy.BottomBarHeight` |
| 容器内边距 | **3dp** | `AdaptiveLayoutPolicy.BottomBarPadding` |
| 滑块高 | **42dp**（48 − 2×3） | `NavPlan.pillHeight` |
| 图标 | 按窗口档 18–26dp | `NavPlan.iconSize × compression` |
| 槽位留白 | 左右 12dp / 上下 8dp（横屏手机 4dp） | `NavigationShell` 的悬浮槽位 |

栏高**不含** `navigationBarsPadding()`：手势条那块由**壳子的悬浮槽位**取那唯一一处
（栏自己不再取，`GlassBackdropTest` 第四条钉着「全仓只许壳子补一处」）。

2026-11-25 的「整体比例」把四类底栏收到同一档 48dp；2026-12-06 删掉整宽栏之后，
「同高」由**同一个引擎值**保证 —— 两种材质读的是同一个 `nav.height` / `pillHeight`。

## 三、只留图标

- 48dp 高度里放不下「24dp 图标 + 11sp 文字 + 选中胶囊」——M3 官方的 80dp 正是为 `icon + label` 留的；
- 所有底栏项**不再绘制 label**；`labelRes` 保留为 `contentDescription`，读屏名与英文界面都不丢；
- 仓库页整宽栏原来 `9.5sp` 的标签与个人页 `11sp` 标签一并移除（决定：**所有**底栏选项只保留图标）。

### 选中态：实心栏是「包裹」，玻璃栏是「折射」

| | 实心悬浮（默认） | 悬浮玻璃 |
|---|---|---|
| 容器 | `Gray150` 中性填充胶囊 + `Float` 档阴影 | 采样页面像素的液态玻璃 |
| 滑块 | **凸起白色胶囊**（深色下 `Gray200`）+ `Subtle` 档阴影，滑过去裹住选中项 | 折射出被染成强调色的录制层 |
| 图标颜色 | **不参与表达**：选中与否都是 `IconPrimary` | 选中项在滑块里透出强调色，未选中是去色磨砂 |
| 无选中（-1） | 滑块淡出、不压任何一格 | 不画滑块 |

**为什么实心栏的选中态从「变色」换成「包裹」**：变色是每格各自的事，切换时看不出「从哪来、到哪去」；
滑块是**一枚**在栏面上移动的东西，那段位移本身就是切换的方向感。所以图标颜色不再参与表达 ——
两种状态同一个 `IconPrimary`，选中只由「被滑块裹住」这件事说。

**为什么滑块是白的而不是淡蓝 / 实心蓝**：浅色板里 `canvas` 与 `canvasSubtle` 同为纯白，
白滑块压在白栏上只剩阴影可读 —— 所以栏面用 `Gray150`、滑块用 `BackgroundPrimary`，
「凸起」由**面的明度差 + 阴影**两件事一起给；深色下换成更亮的中性面（`Gray200`），
与 `CardSurface`「深色靠卡面明度差分层」的既有结论一致。

滑块尺寸：宽 `min(48dp, 格宽 − 8dp)`、高 `34dp`（`FloatingBarSpec.PillInset = 4dp`）——
宽格（2 槽位 72dp）时它仍然「包着图标」而不是铺满整格，窄格（6 槽位 ≈55dp）时与邻格留一条缝。

### 按压反馈：只画在图标上

- 实心栏：整格是点击目标但 `clickable(indication = null)`，反馈是**图标的缩放**（0.94 / 120ms）；
  整格水波纹在 48dp 栏里会铺成一块灰色方块（2026-11-25 的安装态反馈）；
- 玻璃栏：按压走滑块透镜 + 指针高光 + 整栏拉伸，不使用 ripple。

## 四、宽度引擎

`AdaptiveLayoutPolicy.metrics(nav, itemCount)` 是唯一入口（`showLabels` 维度已随「只留图标」删除）：

| 参数 | 值 |
|---|---|
| 栏最大宽 | 手机 = 屏宽 − 2×12dp；中/大屏封顶 560dp |
| 单格上限 | 手机 72dp；中/大屏 96dp |
| 压缩基准 | `idealCellWidth = 72dp`，`compression = cell / 72` 夹在 0.60–1.25 |
| 图标 | `iconSize × compression` 夹在 18–26dp |

结果（360dp 手机）：2 槽位 → 栏内容 **150dp**、每格 72dp（居中）；4 槽位 → 294dp；
6 槽位 → 铺满可用宽、每格 55dp。1280dp 平板：2 槽位 198dp、6 槽位封顶 560dp。

单格上限 2026-12-06 从 96 / 120 收到 72 / 96（真机反馈「宽距偏松」）：主界面整条栏 198 → 150dp、
个人页 392 → 294dp；仓库页当时 6 槽位本来就铺满可用宽，不受影响。压缩基准跟着上限走，
所以槽位少时压缩比恰为 1、图标保持基准尺寸（手机 22dp）。

**仓库页底栏单格收到 56dp**（692）：仓库页 5 格按引擎的手机档是 5 × 72 + 6 = 366dp，图标之间隔着 50dp；
`RepoBar` 给两条底栏传 `maxCellWidth = 56.dp`，整条栏 286dp、图标间距 34dp，图标仍是基准 22dp
（上限与压缩基准一起传，格宽落在上限上时不再压图标；只有屏幕窄到格宽低于 56dp 才压）。
主界面与个人页不传，仍按引擎的档位值。

两种材质都连容器一起收窄（`Box.width(metrics.barWidth)`），所以切换材质时栏宽不变。

## 五、悬浮玻璃栏

三层结构（容器 / 染色录制层 / 滑块）与四弹簧物理见
[`liquid-glass-nav-design.md`](liquid-glass-nav-design.md)。与实心栏的分工只有一句话：
**版式、槽位、角标、壳子全部共用，玻璃栏只多一层材质与一套物理。**

## 六、「更多」页（仓库页第五格）

仓库页底栏第五格是普通 Tab「更多」（包裹箱图标 `CustomIcons.Parcel`，手绘）：点进去是
`RepositoryMoreContent` —— 拉取请求 / 提交 / 分支同步 / 设置 四行，每行一张卡面
（与概览页入口行同一套：图标牌 + 文案 + 行尾箭头）。分支同步是动作不是页面，只有它按写权限门控
（`canPush = false` 时不显示，而不是点进去再失败）。

**层级与返回**（694）：PR / 提交 / 设置 是「更多」这一格里的**子页**（`MoreRoute`：列表 0、子页 1），
「更多」页内再套一层 `PageSwitcher`。前进从右侧盖上来，返回整页向右滑走，预测性返回跟手；
系统返回与左上角箭头在子页里都回到「更多」列表，而不是退出仓库页（691–693 期间这三页是并列 Tab，
返回落到了宿主上）。切到别的 Tab 会清掉子页。

**它以前是 ⋮ 手柄弹出的面板**（`MoreBubble.kt`）：通宽列表、44dp 行高、从栏线以下抬起。
691 起四项搬进这一页，面板本体连同 `Popup`、展开状态、返回键先收面板的逻辑一并删除；
`FloatingBar` / `GlassBar` 的尾部手柄槽位（`trailing`）随之撤掉。历史实现见 git 历史。

## 七、已知边界

1. **栏是覆盖层**：内容铺满、栏盖在底部，壳子回传的内容内边距**刻意是 0**（玻璃要采到身后的像素）。
   于是页面里贴底的东西必须自己让位 —— 滚动列表用 `BranchbaseLazyColumn`（读
   `LocalFloatingBarReservedHeight`，取 `max(原留白, 栏高 + 16dp)`），贴底浮动件（多选条 / 撤销条 /
   抽屉 / 决策页确认按钮）读同一个值。壳子用 `onSizeChanged` **量**出栏占掉多高，不按名义值推算。
2. **手势条内边距只有一处**：壳子的悬浮槽位。栏自己再取就是叠两层（钉在 `GlassBackdropTest` 第四条）。
3. **滑块不带手势**：实心栏的滑块画在图标行**之下**、不接 `pointerInput`，所以永远不会吃掉点按；
   玻璃栏的滑块带手势（上游同构），代价是「点当前已选中那一格」无效、且滑块必须始终跟着真实选中项走。
4. **无选中（-1）是语义**：一个都没选中时实心栏滑块淡出、玻璃栏不画滑块。
   不许 `coerceAtLeast(0)`（那会让滑块停在第 0 格并吃掉它的点按）。
5. **紧凑屏 6 槽位每格 55dp**（360dp 屏）：图标降到 18dp、滑块收到 47dp；触摸目标 = 整格 55×48dp，
   仍高于 48dp 的最小边。再窄的屏（<320dp）栏会退到 `maxWidth` 兜底，不裁图标。
6. **栏的进出**由壳子管：`barVisible=false`（进全屏详情页）时 `ElementMotion.REVEAL_MS` 淡出；
   键盘弹起时也收起（`navigationBarVisible(barVisible, imeVisible)`，真值表在 `ImeInsetsTest`）。
7. **切换材质不需要重建**：`GlassNavigationRuntime.enabled` 是进程级状态流，三处都订阅同一份，
   设置页改完返回立刻生效。

## 八、验证与回滚

```bash
./gradlew :app:testDebugUnitTest    # 期望 BUILD SUCCESSFUL
./gradlew :app:assembleDebug        # 期望产出 debug APK
```

- 单测：`AdaptiveLayoutPolicyTest`（2 槽 150dp / 6 槽铺满 / 平板 560dp / 同高 48dp）、
  `FloatingBarWiringTest`（选中态是包裹不是变色 / 滑块过 `MotionRuntime` 且不接手势 / 版式与玻璃栏同源 /
  三处都接实心栏且壳子没有第二种形态）、`GlassBackdropTest`（三层结构、3 处 `drawBackdrop`、
  手势与滑块跟随、手势条内边距只有一处）、`GlassBarWiringTest`（两种材质都显示未读角标）；
- 真机：主界面 / 仓库页 / 个人页各看一次「玻璃开 / 关」两种材质，再进仓库页的「更多」页；
  键盘弹起时栏收起、收起后回来；滑块从一格滑到另一格时图标不变色；
- 回滚：恢复 `NavigationBar.kt`（整宽 M3 栏 + `CountBadge`）、`RepoBottomBar` / 个人页整宽分支、
  `NavigationShell` 的占位分支与 `floating` 参数，三处调用点换回 `if (glassNavigation) … else …`。
