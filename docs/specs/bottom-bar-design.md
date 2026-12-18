# 底栏规格（实心悬浮 / 悬浮玻璃）与「更多」面板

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
> - `app/src/main/java/com/branchbase/ui/navigation/MoreBubble.kt` —— 包裹箱图标的「更多」手柄 + 面板（仓库页在用）；
> - `ui-kit/src/main/java/com/branchbase/uikit/icons/CustomIcons.kt` —— 手绘图标（底栏「更多」的包裹箱）；
> - `app/src/main/java/com/branchbase/ui/navigation/CountBadge.kt` —— 两种材质共用的未读角标；
> - 钉子：`ui-kit/src/test/java/com/branchbase/uikit/adaptive/AdaptiveLayoutPolicyTest.kt`、
>   `app/src/test/java/com/branchbase/ui/navigation/FloatingBarWiringTest.kt`、
>   `app/src/test/java/com/branchbase/ui/navigation/GlassBackdropTest.kt`、
>   `app/src/test/java/com/branchbase/ui/navigation/GlassBarWiringTest.kt`。

## 一、一句话

三处底部导航（主界面 / 个人页 / 仓库页）**统一为悬浮胶囊**：同一份版式引擎、同一份槽位模型、
同一个「更多」手柄 + 面板；材质只有两种 —— **实心**（默认）与**液态玻璃**（设置开关）。

## 二、形态与尺寸

| 项 | 值 | 落点 |
|---|---|---|
| 栏高（不含手势条） | **48dp** | `AdaptiveLayoutPolicy.BottomBarHeight` |
| 容器内边距 | **3dp** | `AdaptiveLayoutPolicy.BottomBarPadding` |
| 滑块高 | **42dp**（48 − 2×3） | `NavPlan.pillHeight` |
| 图标 | 按窗口档 18–26dp | `NavPlan.iconSize × compression` |
| 「更多」手柄 | 32dp | `MoreBubble.kt` |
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
个人页 392 → 294dp；仓库页 6 槽位本来就铺满可用宽，不受影响。压缩基准跟着上限走，
所以槽位少时压缩比恰为 1、图标保持基准尺寸（手机 22dp）。

两种材质都连容器一起收窄（`Box.width(metrics.barWidth)`），所以切换材质时栏宽不变。

## 五、悬浮玻璃栏

三层结构（容器 / 染色录制层 / 滑块）与四弹簧物理见
[`liquid-glass-nav-design.md`](liquid-glass-nav-design.md)。与实心栏的分工只有一句话：
**版式、槽位、手柄、角标、壳子全部共用，玻璃栏只多一层材质与一套物理。**

## 六、「更多」面板：只有一份实现

个人页 / 仓库页两处（含各自的实心与玻璃形态）都接 `MoreBubbleHandle`。

### 手柄

- 32dp 圆、**常态无描边、无底色**；图标 `CustomIcons.Parcel`（包裹箱，手绘）17dp、`IconPrimary`；
- 展开：`Blue500` 实心 + 白色 `✕`（同 17dp）；高亮（当前页落在面板里的某一项，仓库页 PR / 提交 / 设置）：
  图标转 `Blue500` —— 这是手柄唯一保留的「颜色语言」，因为它不在滑块的轨道上，没有东西能裹住它；
- 按下：浮一层 `Gray150`（180ms 颜色过渡）+ 缩放 0.94（120ms）；
- **不再旋转 90°**：把图标转个角度，讲的还是「更多」；展开态要说的是「再点一下关掉」，
  所以换 `✕`，由 `MorphIcons.ParcelOpen`（台账声明**降级**：4 条子路径 vs 1 条）走 200ms 交叉过渡。

**为什么去掉那圈黑边**（2026-11，用户反馈「最后一位带有那个大黑边」）：描边原用 `BorderEmphasis`，
浅色板是 `#000000`、深色板是 `#30363D` —— 同一颗按钮在两种主题下的「按钮感」差 10 倍，说明它
不承载信息、只是牌子的副产物；而它坐在一行**没有容器**的图标里，就成了整条栏对比度最高的东西。
现在的规则只有一条：**常态不画 chrome，展开才实心**。

### 面板

- 白底 `Primer.BackgroundPrimary` + 1dp `Primer.Border` + 16dp 圆角 + 12dp 阴影，与
  [`ui-design.md`](ui-design.md) §1「弹层」一致；
- **通宽**：左右各 12dp（与栏内容边距同口径），底边贴手柄顶边上方 8dp，行高 44dp；
- 进场：`morePanelEnter()` = **整块从栏线以下抬起**（行程 = 内容高 + 8dp 底缝；`spring ζ=0.72` /
  stiffness 640）+ 120ms 淡入；退场：`morePanelExit()` = 160ms 下拉 + 淡出，**不过冲**；
- 弹窗窗口顶部留**内容高 30% 的空白**吃过冲：没有它，过冲会把面板顶出窗口裁掉一截；
- 关闭有四条等价路径：**面板之外的任何一处**（含窗口内为过冲预留的透明留白、左右阴影边距）、
  返回键、选中任一项、再次点手柄 —— 都会收起并回调 `onExpandedChange(false)`；
  面板本体的空白处（行间隙、内边距）会吞掉点击，不会误关。

**为什么不是 196dp 的锚定气泡**：面板里是 3 个**去处**（项目/任务/设置；登出自 549 起挪到个人主页右上角，
星标已并进主界面「仓库」Tab 的来源切换槽），不是一列快捷动作
—— 通宽列表把行高从 40dp 放到 44dp，读作「目录」；而且缩放在小气泡上读作「橡皮」，
在通宽面板上不成立，位移才读作「抽屉被拉开」。锚定关系没丢：底边仍贴手柄上方 8dp。

**为什么面板不做玻璃材质**：面板是独立窗口（Popup），采不到页面 backdrop，保持白底 + 描边 + 阴影。
要玻璃化得换非 Popup 的覆盖层，属另一件事。

### 按钮行（统一渲染）

- 每行 44dp（26dp 图标底 + 上下各 9dp）：左侧 26dp 同色 12% 圆角方块（7dp 圆角）+ 15dp 图标，
  右侧 13.5sp / Medium 文案；按下整行缩到 0.97；
- 颜色走 `TintRole`：个人页 项目=紫、任务=蓝、设置=中性（登出自 549 起不在面板里，
  危险项与它的分隔线在个人页不再出现）；仓库页 PR=紫、提交=蓝、设置=中性、分支同步=绿；
- 危险项整行文字用 `Primer.Red500`，与「去哪」的条目保持距离（防误触）。

## 七、已知边界

1. **栏是覆盖层**：内容铺满、栏盖在底部，壳子回传的内容内边距**刻意是 0**（玻璃要采到身后的像素）。
   于是页面里贴底的东西必须自己让位 —— 滚动列表用 `BranchbaseLazyColumn`（读
   `LocalFloatingBarReservedHeight`，取 `max(原留白, 栏高 + 16dp)`），贴底浮动件（多选条 / 撤销条 /
   抽屉 / 决策页确认按钮）读同一个值。壳子用 `onSizeChanged` **量**出栏占掉多高，不按名义值推算。
2. **手势条内边距只有一处**：壳子的悬浮槽位。栏自己再取就是叠两层（钉在 `GlassBackdropTest` 第四条）。
3. **滑块不带手势**：实心栏的滑块画在图标行**之下**、不接 `pointerInput`，所以永远不会吃掉点按；
   玻璃栏的滑块带手势（上游同构），代价是「点当前已选中那一格」无效、且滑块必须始终跟着真实选中项走。
4. **无选中（-1）是语义**：仓库页的「更多」子页 / 设置页不属于底栏任何一格 —— 实心栏滑块淡出、
   玻璃栏不画滑块，手柄自己高亮。不许 `coerceAtLeast(0)`（那会让滑块停在第 0 格并吃掉它的点按）。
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
- 真机：主界面 / 仓库页 / 个人页各看一次「玻璃开 / 关」两种材质，再点开个人页与仓库页的 ⋮ 面板；
  键盘弹起时栏收起、收起后回来；滑块从一格滑到另一格时图标不变色；
- 回滚：恢复 `NavigationBar.kt`（整宽 M3 栏 + `CountBadge`）、`RepoBottomBar` / 个人页整宽分支、
  `NavigationShell` 的占位分支与 `floating` 参数，三处调用点换回 `if (glassNavigation) … else …`。
