# 反馈核对：390 beta 的两份材料（2026-11-30）

> 过程材料（结论已进 `docs/specs/` 与 `docs/archive/VERSION-NOTES-2.0.0.md` 的 ㉛（versionCode 390）；
> 这里留的是**核对过程**与「哪条不成立」）。
> 材料一：一份外部代码走查（指向 `8073150`）。材料二：用户导出的日志包
> `branchbase-logs-20261130-115735.zip`（`report.md` + `branchbase.log`，474 行 / 25 分钟）。

## 一、结论一句话

四条体感**全部成立**，但对代码的归因有两处**不精确**（其中一处把主路径写成了「边界」）；
日志包证明这些都不是掉帧——**该动的是动效状态机与参数，不是帧预算**（`frame-perf-design.md` §11）。

## 二、逐条核对（材料一的说法 → 代码事实）

| # | 说法 | 判定 | 代码事实 |
|---|---|---|---|
| 1 | 没有运行时动效开关；`motionEnabled` 是构建期写死 | **成立** | `UiProfile` 由 `BuildConfig.UI_PROFILE` 决定（`-PuiProfile=accessible`），`SettingsKeys` / `ThemeScreen` 里没有任何动效项 |
| 1b | `motionEnabled` 只接了 `CoverMotion` 一处 | **成立** | 全仓只有 `CoverMotion.motionEnabled()` 读它；`PageTransitions` / `NavigationShell` / `GlassBar` / `MoreBubble` 都不受控 |
| 1c | 系统「移除动画」没生效，切 Tab 仍等 33ms | **成立** | `DeviceProfile` 只把 `ANIMATOR_DURATION_SCALE` 打进日志，没有消费；`GATE_MS = 33` 无条件 `delay` |
| 2a | 返回设置时底栏在 `Column` 里展开、把上面那页往上挤 | **成立** | `NavigationShell` 占位形态用 `expandVertically(220ms)` / `shrinkVertically` 改**布局尺寸**；`ProfileScreen` 在子页时 `barVisible=false`，返回那一帧翻回 `true` |
| 2b | 进出设置的动效不对称 | **成立** | `transitionKindFor(targetState.heavyFirstFrame, …)` **只看目标**：进设置 = 淡化，退设置 = 整页弹簧 |
| 2c | 弹簧过冲 + `HOLD_MS=400` 比真实落定短 | **成立（数字可复核）** | ζ=0.78 / 230：过冲 `exp(-πζ/√(1-ζ²)) = 2.0%`，1264px 上 **25px**；包络落进 0.5% 需 `-ln(0.005·√(1-ζ²))/(ζω) ≈ 488ms` > 400ms |
| 3a | `SpringCoverSwitcher` 打断后 `running` 没清成 null，第一帧 underlay 算成旧页 | **现象成立，机理不精确** | 下一个 effect 开头就 `running = from`，所以「画错旧页」只有**一帧**（且要 3 枚 Tab 连切才看得到）。真正的抖是**旧注释里的「已知边界：快速折返」**：新 Animatable 从 0 重播 + 被放弃那页当帧归位到 0 —— 用户 390 反馈证明它是**主路径**，不是边界 |
| 3b | 玻璃栏滑块按下放大到 1.39 倍、低刚度欠阻尼晃 600ms | **成立** | `PressScaleFactor = 78/56 = 1.393`；`ScaleX/Y` 弹簧 ζ=0.6/0.7、刚度 250 → 落定 ~0.7s |
| 3c | 滑块手势没设 touchSlop，重复点选中 Tab 也放大回弹 | **机理成立，后果被夸大** | `inspectDragGestures` **故意**不等 slop（按下即形变，见文件头）；但「选中项回调」有 `slot != latestSelectedSlot` 守卫，重复点不会**切页**，只是按一次形变一次 |
| 3d | More 面板弹簧 ζ=0.40、过冲 25%、上下弹好几下 | **成立** | `ElementMotion.PANEL_SPRING_ZETA = 0.40`，过冲 `exp(-π·0.4/√(1-0.16)) ≈ 25%` |
| 4a | 切 Tab 固定先等 33ms，点下去 40~50ms 才动 | **成立** | 同上 1c；门控 + 协程调度点 |
| 4b | 侧滑返回没接预测性返回、不跟手 | **成立** | 全仓无 `PredictiveBackHandler`；只有 `BackHandler` / `PageBackHandler` |

## 三、日志包读法（数字见 `frame-perf-design.md` §11）

- 156 条慢帧 / 474 行 / 0 ERROR；>100ms 的 17 条，>200ms 的 1 条（冷启动 286.2）。
- **连点底栏**（11:30:45.993→49.299）最慢 68.3ms、主段「等待 47.2」/「下发 22.4」：没有长帧。
- **进设置**每次都成对：161.5ms（绘制 103.6）+ 176.0ms（等待 159.1）；四次进入同一形态。
- **More 菜单**：关一次出现 3 帧（27.3 / 45.3 / 38.8），动画段 12–20ms。
- **刷新率 120↔60 横跳**（100–300ms 一次）会制造「下发 13–30ms」的假慢帧：读这份日志先剔除。

## 四、这一轮没做的

- 预测性返回（`PredictiveBackHandler`）：留给下一刀，已进 `PLAN.md` §二.2。
- 悬浮玻璃形态：`layerBackdrop` 仍在「栏重新出现」的那一帧第一次挂载（整页离屏绘制）。
  本轮只去掉了 `LocalFloatingBarReservedHeight` 翻 0 引起的页面重排；是否要延迟挂载 / 预热，
  等真机验收再定（日志里没有悬浮形态的样本 —— 用户这一轮没开）。
