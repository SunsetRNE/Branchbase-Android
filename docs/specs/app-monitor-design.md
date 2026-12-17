# 应用监控（设置入口 + 监控面板）· 设计 / 口径 / 取数

> **一句话**：设置页「关于与诊断」多一行**入口**，点进去是一页**只读的现场仪表** ——
> 帧、内存、运行四件事各一张卡，数据全部来自已有的守望（`FrameWatch` / `HangWatch` / `LogManager` /
> `DeviceProfile`），**不新增常驻线程、不上报远端、不落盘新数据**。
>
> 定位（本单的「这个页面在哪」）：截图是
> [`app/src/main/java/com/branchbase/ui/profile/SubPageScreens.kt`](../../app/src/main/java/com/branchbase/ui/profile/SubPageScreens.kt)
> 的 `SettingsScreen`（`fun SettingsScreen`），路由是 `SubPage.Settings`（同文件 `enum class SubPage`），
> 由 [`ProfileScreen.kt`](../../app/src/main/java/com/branchbase/ui/profile/ProfileScreen.kt) 的 `PageSwitcher`
> 分发；设置的下级页走**返回栈**（`subPageDepth == 2` → [`profileBackTarget`](../../app/src/main/java/com/branchbase/ui/profile/ProfileScreen.kt)）。
> 行型唯一真源是 [`ui/settings/SettingsRow.kt`](../../app/src/main/java/com/branchbase/ui/settings/SettingsRow.kt)
> （`NavRow` / `SwitchRow` / `DangerRow`…），规范见 [`settings-design.md`](settings-design.md) 与
> [`ui-design.md`](ui-design.md) §0。
>
> 原型：[`design/app-monitor/index.html`](../../design/app-monitor/index.html)（定稿方案 A：设置入口 + 面板；浅 / 深两套，
> 可切三态与暂停）。三方向对照：[`design/app-monitor/variants.html`](../../design/app-monitor/variants.html)
> （A 主卡 + 方块 / B 全方块 + 归因条 / C 全宽卡）。
> 截图由 headless Chromium 生成：`preview-light.png` / `preview-dark.png` / `preview-paused.png`（方案 A，双屏）、
> `variants-light.png` / `variants-dark.png` / `variants-slow.png` / `variants-largefont.png`（三方向对照）。
> 状态：**已移除（2026-12-17，versionCode 648，用户裁决）** —— 页面绘制与设置页入口都已删掉，
> 本文与原型只留作历史对照。`FrameWatch` / `HangWatch` / 慢帧日志开关 / 日志页不受影响。
>
> 此前状态：**已落地（427）**：入口用 A 的位置（设置 → 关于与诊断 → 诊断组首行），面板用 D 的骨架
> （8 段通道条 / 60s 超预算柱 / sparkline 方块 / 事件 / 暂停 / 复制摘要）；原型保留作历史对照。

---

## 0. 为什么不在设置里加「开关」，而是加一页只读面板

设置页现有的诊断项是**开关**与**日志**：`慢帧日志` 决定「写不写盘」，`日志` 是全文检索。
中间缺一层：**「现在到底怎么样」**。

- 用户报「有点卡」时，日志里是一万多行；让他先学会 `grep 慢帧` 不现实；
- 开发者/用户要在同一台设备上给出结论，需要的是**同一屏**里的三个数：超预算比例、最慢帧、
  内存与卡顿有没有发生；
- 这一页**不产生数据**，只把已存在的数据摆出来 —— 所以它不该做成开关，也不该做成遥测。

三条边界（写下来防止这页长成第二套系统）：

| 不做 | 为什么 |
|---|---|
| 不做常驻采样 / 悬浮窗 / 前台服务 | 420 工单的门禁是「退桌面静置 62s 零周期唤醒」；常驻仪表会把这条门禁打回去 |
| 不做历史图表 / 落盘趋势 | 跨启动趋势属于日志（`branchbase.log` + `tools/perf/frame-baseline.py`），面板只回答**本次进程** |
| 不上报远端 / 不引第三方 SDK | 与日志哲学一致：数据留在本机，用户自己决定导不导出 |

---

## 1. 入口

### 1.1 位置：诊断组的第一行

```
设置
 └─ 关于与诊断（最后一张卡，位置固定）
     ├─ 应用监控        ← 新增（NavRow，Dashboard）
     ├─ 慢帧日志        （SwitchRow，已有）
     ├─ 日志            （NavRow，已有）
     └─ 关于            （NavRow，已有）
```

- **组**：`settings-design.md` §3.3 规定「关于与诊断」是兜底组（日志与关于禁止移出）。
  监控是这一组的**总入口**，所以排在最前 —— 它汇总的正是下面三行各自的数据；
- **不新开一张卡**：§3.2「每个分组 1–6 行；只有 1 行的分组考虑并入相邻组」。单行独立卡在
  这一页已有先例（默认行为），但那是用户明确要求「这一点上不省」的特例；监控没有这个理由；
- **不上移到外观/翻译附近**：它是排障入口，**位置稳定比位置显眼重要**（§3.3 同一条）。

### 1.2 行型与值列

`NavRow`（六种行型之一），不是开关，也不是自制行：

```kotlin
NavRow(
    icon = BranchbaseIcons.Filled.Dashboard,
    tint = TintRole.NEUTRAL,
    name = stringResource(R.string.nav_app_monitor),
    value = frameWatchRowValue,          // 见 1.3
    onClick = onOpenMonitor,
    divider = false,                     // 组内第一行
)
```

- 图标用 `Dashboard`（仪表盘）。**不复用 `Speed`**：`Speed` 已经是「慢帧日志」那一行的语义，
  同一含义在设置树里只能有一个图标（§4.5）；
- 图标牌走 `TintChip`（22dp / 同色 12% 底），与诊断组另外三行同档。

### 1.3 值列口径

值列是**这次进设置页时**读一次 `FrameWatch.snapshot()` 的结果（内存读，不是读盘，仍进 `remember`）：

| 状态 | 值列 | 判据 |
|---|---|---|
| 未启用慢帧日志 | `未检查` | `!FrameWatch.isEnabled()`（正式版默认关） |
| 窗口还没攒够 | `未检查` | `frames < 30` 或窗口 < 3s |
| 有数据 | `超预算 8%` | `round(overBudget × 100 / frames)` |

- 不显示「正常」：§6.1 的用语表把「正常」列为禁用词（布尔真写「已开启」）。这里也确实不是一个
  布尔量 —— 只有比例才是事实；
- 不在设置页订阅每秒刷新：入口只需要「进门时的一个快照」，订阅会把设置页也变成采样页。

### 1.4 路由

```
SubPage.Monitor（label「应用监控」）
 ├─ subPageDepth = 2（必须显式登记，否则动效退化 + 返回跳到个人主页 —— 见该函数上的警告）
 └─ 返回：backSubPage()（左上角与系统返回同一条规则）
```

面板里可以再推进到 `SubPage.Log`（同级 push，先例：提交模式 → Git 代理）。返回时按栈弹回
**监控面板**，不是设置 —— 栈深决定方向，`profileBackTarget` 只回答「没有历史时回哪」。

---

## 2. 面板的信息架构

一页回答一个问题：**「这个 App 现在健康吗」**。**一张主卡 + 2×3 方块 + 一条出口**：

```
┌ 返回   应用监控                                   ⏸ ┐   ← 页头，右侧唯一动作：暂停 / 继续采样
│ ┌──────────────────────────────────────────────┐ │
│ │ 8.0%          超预算 · 最近 1 分钟              │ │  ① 主卡：帧（唯一需要宽度的指标）
│ │ 最慢 138.4 ms · 切换到「发布」                  │ │
│ │ █████████████████░░░░░░░                        │ │   ← 8 段堆叠条
│ │ 最大段 绘制 61.5ms · 等待 5.7ms · 下发 3.0ms     │ │
│ └──────────────────────────────────────────────┘ │
│ ┌───────────────┐ ┌───────────────┐               │
│ │ 内存           │ │ 主线程         │               │  ② 方块 2×3
│ │ 186 MB         │ │ 无卡顿         │               │
│ │ 系统可用 5.4/12 │ │ 本次进程       │               │
│ ├───────────────┤ ├───────────────┤               │
│ │ 线程           │ │ 错误日志       │               │
│ │ 62             │ │ 2 条           │               │
│ │ Java 线程      │ │ ERROR 级别     │               │
│ ├───────────────┤ ├───────────────┤               │
│ │ 首帧           │ │ 刷新率         │               │
│ │ 164.7 ms       │ │ 120 Hz         │               │
│ │ 含建窗          │ │ 预算 8 ms      │               │
│ └───────────────┘ └───────────────┘               │
│ ┌──────────────────────────────────────────────┐ │
│ │ 日志   2 个错误                            ›   │ │  ③ 出口
│ │ 复制诊断摘要                                    │ │
│ └──────────────────────────────────────────────┘ │
```

### 2.0 为什么是「主卡 + 方块」

- **帧的三个事实必须在一起**：超预算比例（最近 60s）、最慢帧（带页面注脚）、8 段归因。
  拆成三个方块之后，用户要跨三块拼出「这一帧卡在哪」——那是这一页最常被问的问题；
- **其余六个指标彼此独立**：内存、主线程、线程、错误、首帧、刷新率，各是一个数，
  方块 2×3 一屏扫完；
- **对照过两种极端**（原型 [`variants.html`](../../design/app-monitor/variants.html)）：
  全宽卡每张右侧三分之一是空的（垂直浪费）；全方块把帧拆成「超预算 / 最慢 / 归因条」三块，
  归因条夹在两片方块之间，扫视路径被打断。结论见 §10。

### 2.1 帧主卡

| 槽位 | 内容 | 来源 |
|---|---|---|
| 主数字 | 超预算帧占比（`8.0%`，一位小数） | `FrameWatch` 当前 60s 窗口 |
| 主数字右侧 | `超预算 · 最近 1 分钟` | 口径说明（**卡内唯一允许的说明**：数字离开口径就没有意义） |
| 副行 | `最慢 138.4 ms · <页面注脚>` | `worstMs` + `worstPage` |
| 堆叠条 | 最慢一帧的 8 段耗时，按占比分配宽度；**最大段红、次大段蓝（55% 不透明）**，其余 `Gray200` | `lastParts` |
| 条下 | 最大段 + 次大段 + 第三段 | 同上 |

- **为什么是 8 段而不是折线图**：FrameWatch 的归因读法就是这 8 段（等待 = 主线程被占、绘制 = 画得太多、
  下发 = 图层/纹理）。一条堆叠条能直接读出「该查谁」，折线图只能读出「卡了」；
- 主段标红但**不写「异常」**：红色只表示「这一帧的时间主要花在这里」，与日志里 `*` 的含义一致。

### 2.2 方块规格（六块共用一套）

| 槽位 | 规格 |
|---|---|
| 标签 | 12sp / `TextTertiary`，一行（原型取 12.5px，浏览器标签地板 12px） |
| 数字 | 26sp / SemiBold / `TextPrimary` / tabular-nums，一行 |
| 脚注 | 11sp / `TextTertiary`，一行省略（原型取 12px，同上） |
| 结构 | 标签贴顶，数字 + 脚注贴底（数字与脚注之间 7dp）—— 同一行两块数字**基线对齐** |
| 尺寸 | 2 列 / 间距 10dp / 最小高 112dp / 内边距 13×14dp / 圆角 12dp + `cardSurface()` |
| 交互 | **不可点**（纯读数；可点会让人以为能下钻，而 L2 页面禁止再挂 L3） |

数字**才**承载状态色：内存可用 < 20% 橙 / < 10% 红；卡顿与错误 > 0 红；其余中性。
方块本身不变色、不加图标、不加色点 —— 一屏全是红黄等于没有优先级。

### 2.3 六块的口径

| 方块 | 数字 | 脚注 | 降级 |
|---|---|---|---|
| 内存 | `186 MB`（`Debug.MemoryInfo.totalPss`） | `系统可用 5.4 / 12 GB` | 取不到 → `获取失败` |
| 主线程 | `无卡顿` / `1.4 s`（**恢复后的真实时长**，不是「≥Nms」下界） | `本次进程` / `最近一次卡顿` | 无探针数据 → `未检查` |
| 线程 | `62`（`/proc/self/status` 的 `Threads`） | `Java 线程` | 读不到 → `获取失败` |
| 错误日志 | `2 条`（`LogManager` 里 `ERROR` 条数） | `ERROR 级别` | 日志未初始化 → `未检查` |
| 首帧 | `164.7 ms`（进程第一条帧的 `TOTAL_DURATION`，与日志「首帧已上屏（含建窗）」同源） | `含建窗` | 慢帧日志未启用 → `未检查` |
| 刷新率 | `120 Hz`（当前 Display 刷新率） | `预算 8 ms` | 取不到 → `未检查` |

- **PSS 优先于 Java 堆**：Java 堆只算 ART 的分配，看不到 native（本项目有 Rust core）与图形内存；
- 方块版**不再放内存进度条**：`系统可用 5.4 / 12 GB` 已经是绝对值，而 4dp 的条在 163dp 宽的方块里
  只占 40dp、读不出比例；全宽卡版（v1）保留条形，见 §10 的对照；
- Java 堆仍进「复制诊断摘要」（给人看的一行），不占方块位置。

### 2.4 出口卡

- `日志`（NavRow）→ push `SubPage.Log`，值列 = 错误数（与设置页「日志」行同源、同一口径）；
- `复制诊断摘要`（ActionRow）→ 复制 4 行纯文本，Toast「已复制」。文本格式：

```
应用监控 · 2.0.1 (425) · Android 16 (API 36)
帧 120Hz · 超预算 8.0% · 最慢 138.4ms · 绘制 61.5ms
内存 PSS 186MB · 堆 96/512MB · 系统可用 5.4/12GB
线程 62 · 卡顿 无 · 错误 2 · 首帧 164.7ms
```

复制前走 `LogRedactor.redact()`（与日志页「点行复制」同一个外发出口），即便当前内容不含凭据也统一走一条路。

## 3. 取数口径与开销

### 3.1 数据源（全部只读、全部已有）

| 数据 | 来源 | 读法 | 频率 |
|---|---|---|---|
| 帧窗口 / 最慢帧 / 分段 | `FrameWatch` | 新增 `snapshot()`（锁内复制，见 3.3） | 1s |
| 首帧耗时 | `FrameWatch` | 新增 `firstFrameMs`（进程级，第一次出帧时写） | 一次 |
| 主线程卡顿 | `HangWatch` | 新增 `snapshot()`（`lastStuckMs` / `lastAtMs` / `count`） | 事件驱动 |
| 错误条数 | `LogManager` | 新增 `count(LogLevel.ERROR)`（不复制整张表） | 2s |
| PSS / 系统内存 | `Debug.MemoryInfo` / `ActivityManager.MemoryInfo` | 主线程现读（binder 一次） | 2s |
| Java 堆 | `Runtime.getRuntime()` | 内存 | 2s |
| 线程数 | `/proc/self/status` 的 `Threads` | 读 2KB 文件 | 2s |
| 设备档案 | `DeviceProfile.lastFields` | 启动时已采，直接读 | 一次 |

**不引入** `dumpsys` / `perfetto` / `logcat` / 第三方库：`frame-perf-design.md` §1 已论证过，
设备侧与隐私侧都不允许。

### 3.2 采样只在「面板可见」时跑

```kotlin
LaunchedEffect(paused) {
    if (paused) return@LaunchedEffect
    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        while (isActive) { sample(); delay(SAMPLE_MS) }
    }
}
```

三条硬约束：

1. **退后台即停**（`RESUMED`）：420 的门禁量的是「退桌面静置 60s 零周期唤醒」，面板不能破这条；
2. **离开页面即停**（组合销毁取消协程）：不用 `remember` 起一个 `Timer` / `Handler`；
3. **不写 SettingsKeys**：暂停是会话状态，不是设置项（设置键只允许在 `SettingsKeys.kt` 声明）。

### 3.3 快照的实现约束（给落地的人）

`FrameWatch` 的计数在 `HandlerThread("FrameWatch")` 上更新，面板在主线程读。**不能**让读路径直接摸字段：

- 写路径（每帧）只增计数，**不分配**（沿用现有的 `frameParts` 复用缓冲）；
- 读路径（1Hz）在 `synchronized(lock)` 里复制成一个不可变 `FrameSnapshot`（约 100 字节，1Hz 一次分配可忽略）；
- `lastParts` 必须是**副本**：直接把复用缓冲交出去，下一帧就会把它改写，面板会看到「同一帧的分段在变」；
- `firstFrameMs` 只在进程第一条帧写入（`@Volatile`），之后不再改。

`HangWatch` 同理：判定卡住与恢复时各更新一次 `@Volatile` 快照，读路径无锁。

### 3.4 开销预算

| 项 | 每次 | 每秒 | 说明 |
|---|---|---|---|
| 帧快照 | 锁内复制 8 个 double | 1 次 | 与 UI 线程竞争 1Hz × 微秒级 |
| PSS + 内存 | 2 次 binder | 0.5 次 | 面板关闭后归零 |
| `/proc/self/status` | 读 2KB | 0.5 次 | IO，放 `Dispatchers.IO` |
| 组合 | 3 张卡 + 4 行 | 1 次/秒 | 数字直接换，不做补间动画 |

**预期**：面板自身每秒不超过一帧的预算（120Hz 下 8ms）。落地后真机用 `FrameWatch` 复核：
停留在面板 30s，慢帧不超过 1 条、最慢 < 32ms；否则优先降采样到 2s，而不是删指标。

---

## 4. 三态与降级（一屏内，不整页报错）

| 态 | 表现 | 判据 |
|---|---|---|
| 采样中 | 三张卡的数字位置是**骨架**（沿用 `SkeletonPanel` 的灰块），不写「加载中」 | 进页面 < 3s，或帧窗口 < 30 帧 |
| 就绪 | 正常数字 | 有数据 |
| 暂停 | 数字定格；页头图标换成 `PlayArrow` | 用户点了暂停 |
| 单项降级 | 该行值换成 `未检查` / `获取失败`，其它三张卡照常 | 单项取不到（见 §2） |

- 骨架**不撑高度变化**：骨架与就绪同高，避免「边加载边长高」（`ui-design.md` §3 的真机结论）；
- 慢帧日志未启用时，帧卡空态给一个 `SwitchRow`（`慢帧日志`），直接开 —— 这是 §6.3 要求的「出路」，
  不让用户为了看一次数据在设置页与面板之间来回走；
- 开关状态与设置页同源：都走 `frameWatchEnabled()` / `setFrameWatchEnabled()` + `FrameWatch.setEnabled()`，
  面板内不复制一份解析逻辑。

---

## 5. 视觉与文案

- **令牌**：全部走 `Primer.*` 语义角色，禁止 `Color(0xFF…)`（`ThemeConvergenceTest` 会红）。
  卡片 `cardSurface()`（白面 + `CardShadowLevel.Card` + 12dp 圆角），页面底 `BackgroundPrimary`。
  > 截图里的灰底是 1.4.67 之前 `Gray100` 方案的观感；当前实现是白面 + 阴影，本设计跟当前实现，
  > 不为了「像截图」把灰底加回来（`CardSurface.kt` 的头注释就是那次回退的记录）。
- **数字**：主卡 32sp、方块 26sp / SemiBold / `TextPrimary` / tabular-nums；
  方块标签 12sp、脚注 11sp / `TextTertiary`；主卡副行 12sp / `TextSecondary`；
  分段标签 9sp（**只标有值的段**，不铺 8 个标签）。
- **颜色只表达状态**：超预算 ≥ 5% 转橙、≥ 10% 转红；内存可用 < 20% 橙 / < 10% 红；
  卡顿与错误 > 0 红。其余一切中性 —— 「仪表全是红黄」等于没有优先级。
- **动效**：不做数字滚动 / 不做条的补间（每帧动画会让「监控」本身变成慢帧来源）；
  页面进出沿用 `PageSwitcher`（`SubPage.Monitor` 不标 `heavyFirstFrame`，它不是重页）。
- **文案**：新增上屏文案全部进 `values/strings.xml` + `values-en/strings.xml`；
  名称「应用监控」（4 字），面板内不写教程式说明。日志 tag 固定中文（`[监控]` 不新增类目，
  沿用「UI/本地」—— 面板本身不打点，避免每秒一条日志）。

### 文案清单（zh / en）

| key | zh | en |
|---|---|---|
| `nav_app_monitor` | 应用监控 | App monitor |
| `label_frame_budget` | 超预算 | Over budget |
| `label_frame_worst` | 最慢 | Worst |
| `label_frame_parts` | 最大段 | Largest |
| `label_memory_pss` | PSS | PSS |
| `label_memory_heap` | Java 堆 | Java heap |
| `label_memory_avail` | 系统可用 | System free |
| `label_monitor_memory` | 内存 | Memory |
| `label_monitor_main_thread` | 主线程 | Main thread |
| `label_monitor_threads` | 线程 | Threads |
| `label_monitor_errors` | 错误日志 | Errors |
| `label_monitor_first_frame` | 首帧 | First frame |
| `label_monitor_refresh` | 刷新率 | Refresh |
| `label_monitor_heap` | Java 线程 | Java threads |
| `label_monitor_error_level` | ERROR 级别 | ERROR level |
| `label_monitor_budget` | 预算 %s ms | Budget %s ms |
| `label_monitor_this_process` | 本次进程 | This process |
| `label_monitor_last_hang` | 最近一次卡顿 | Last hang |
| `label_monitor_with_window` | 含建窗 | Incl. window |
| `value_no_hang` | 无卡顿 | No hang |
| `value_hang` | %s | %s |
| `value_first_frame_ms` | %s ms | %s ms |
| `state_sampling` | 采样中… | Sampling… |
| `action_monitor_pause` | 暂停采样 | Pause sampling |
| `action_monitor_resume` | 继续采样 | Resume sampling |
| `action_copy_diagnostics` | 复制诊断摘要 | Copy diagnostics |
| `toast_diagnostics_copied` | 已复制 | Copied |

「超预算」「最慢」「未检查」与既有用语表一致；`value_*` 里的 `%s` 只放数字与单位，不放句子。

---

## 6. 交互与无障碍

| 动作 | 结果 |
|---|---|
| 左上角返回 / 系统返回 | 弹回设置页（`backSubPage()`，与其它二级页同一条） |
| 页头 ⏸ | 采样暂停 / 继续；图标与 `contentDescription` 同步切换；触控 48dp（`iconTap`） |
| 点 `日志` | push `SubPage.Log`；返回弹回面板 |
| 点 `复制诊断摘要` | 复制到剪贴板 + Toast；不拉起分享面板（分享是日志页的动作） |
| 点方块 | **无动作**（纯读数；可点会暗示能下钻，而 L2 禁止再挂 L3） |

- 分段条不单独承载语义：整条给一个 `contentDescription`（「最慢一帧 138.4 毫秒，绘制 61.5 毫秒」），
  数字本身是 Text，TalkBack 能逐个读；
- 大字体（130%–200%）：**方块网格退单列**（§10.3），数字仍单行；主卡的数字与口径说明允许换行，
  不用 `maxLines = 1` 裁掉单位；行高用 `heightIn(min)`，不写死；
- 深色：全部语义角色，无单独分支；堆叠条的「其余段」用 `Gray200`/`Gray700` 角色而不是 `#E5E7EB`。

---

## 7. 落地清单（文件级）

| # | 文件 | 改动 |
|---|---|---|
| 1 | `app/src/main/java/com/branchbase/ui/log/FrameWatch.kt` | `FrameSnapshot` + `snapshot()` + `firstFrameMs`（锁内复制，§3.3） |
| 2 | `app/src/main/java/com/branchbase/ui/log/HangWatch.kt` | `HangSnapshot` + `snapshot()`；判定 / 恢复处更新 |
| 3 | `app/src/main/java/com/branchbase/ui/log/Logging.kt` | `LogManager.count(level)`（不复制整表） |
| 4 | `app/src/main/java/com/branchbase/ui/monitor/AppMonitorModels.kt`（新） | 纯函数：`overBudgetPercent` / `dominantPart` / `topParts` / `formatMb` / `memoryTone` / `diagnosticsDigest` |
| 5 | `app/src/main/java/com/branchbase/ui/monitor/AppMonitorScreen.kt`（新） | 页头 + 帧主卡 + 2×3 方块（`Row` 两块 / 断点单列）+ 出口卡；采样循环（§3.2） |
| 6 | `app/src/main/java/com/branchbase/ui/profile/SubPageScreens.kt` | `SubPage.Monitor`；`SettingsScreen(onOpenMonitor)` + 诊断组首行 |
| 7 | `app/src/main/java/com/branchbase/ui/profile/ProfileScreen.kt` | 分发行 + `subPageDepth` 的 depth-2 登记 + 返回规则 |
| 8 | `app/src/main/res/values/strings.xml`、`values-en/strings.xml` | §5 文案 |
| 9 | `app/src/test/java/com/branchbase/ui/monitor/AppMonitorSpecTest.kt`（新） | 口径纯函数 + `tileColumns` 断点 + 源码钉子 |
| 10 | `app/src/test/java/com/branchbase/ui/profile/SettingsSpecTest.kt` | 入口位置 / 参数接线 / 层级登记三条钉子 |

**不要动**：`BranchbaseApp` / `MainActivity` 的启动路径（本设计零新增启动工作）；
`SettingsKeys`（无新键）；`PageLevel.heavyFirstFrame`（面板不是重页）。

---

## 8. 测试与验收

### 8.1 纯函数（`AppMonitorSpecTest`，JVM）

- `overBudgetPercent(0, 0) == null`（未采样）、`(30, 0) == 0`、`(119, 1) == 1`、`(1000, 999) == 100`
  且**不做负数兜底**（上游计数不会为负，兜底会掩盖 bug）；
- `dominantPart`：正常取最大；并列取**靠前**（与日志 `*` 的取法一致）；全 0 → `-1`；
- `topParts`：按耗时降序取 3，过滤 0；不足 3 个不补空；
- `formatMb`：`< 1024` → `N MB`；`≥ 1024` → 一位小数 GB（`2.1 GB`）；
- `memoryTone`：可用 < 10% BAD、< 20% WARN、其余 OK；`lowMemory` 直接 BAD；
- `diagnosticsDigest`：四行、含版本 / 帧 / 内存 / 运行四段；**不含** token / 账号；
- `tileColumns(widthDp, fontScale)`：360dp/1.0 → 2；320dp/1.0 → 1；360dp/1.3 → 1；400dp/1.2 → 2（边界见 §10.3）；
- 快照未就绪（frames < 30）时面板模型是「采样中」，不是「0%」。

### 8.2 源码钉子（跟着 `SettingsSpecTest` 的写法）

- 入口行是 `NavRow` 且在 `SettingsScreen` 内、`SwitchRow`（慢帧日志）之前；
- `SubPage.Monitor` 出现在 `subPageDepth` 的 depth-2 分支（否则那条「从路由反推」的钉子已经会红）；
- 面板用 `repeatOnLifecycle` + `delay`，源码里**不出现** `Timer` / `AlarmManager` / `WakeLock` / `Service`；
- 面板不引用 `SettingsKeys`（不新增设置键）；
- 面板三张卡的数字都来自 `snapshot()` / `LogManager.count()`，没有第二套计时器。

### 8.3 真机验收（面板自身不制造慢帧）

1. 从设置进入面板 → 停 30s → 退出：`FrameWatch` 日志里这段窗口的慢帧 ≤ 1 条、最慢 < 32ms；
2. 面板内开启慢帧日志 → 帧卡从「未检查」变为数字；回设置页该行值列同步；
3. 退桌面静置 60s：`/proc/<pid>/stat` 的 utime/stime 增量与 420 基线同档（面板不能带来周期唤醒）；
4. 深色 / 大字体 130% / 英文：数字与标签不裁切、不重叠；堆叠条颜色可辨；
5. 面板 → 日志 → 返回：回到面板（不是设置）；系统返回键与左上角一致；
6. 复制诊断摘要：粘贴出来是 4 行、无凭据、数字与屏幕一致。

---

## 9. 被否的方案（记下来，免得下一轮重新论证）

| 方案 | 否决理由 |
|---|---|
| **A. 悬浮实时胶囊**（像 FPS 悬浮窗，常驻显示帧率） | 常驻覆盖层要窗口权限 / 独立窗口，本身持续绘制；`FrameWatch` 的归因也变成「测自己」。同屏常驻对普通用户是噪音，违反「不打扰」的基线 |
| **B. 监控并入日志页顶部** | 日志页回答「发生了什么」，监控回答「现在怎么样」；一页两个问题，筛选器 / 搜索 / 抽屉已经把它压满 |
| **C. 做成一级 Tab** | 低频诊断入口占主 Tab，代价是每次切 Tab 都多一页首帧；且诊断组已经有稳定位置 |
| **D. 只加值列，不做面板** | 值列只有一个比例，用户看到「超预算 8%」之后没有任何下一步；面板才是「点进去看归因」的落点 |
| **E. 面板里做历史趋势（60s 折线）** | 需要额外环形缓冲 + 每秒重组图表；归因信息量不如 8 段堆叠条，且历史趋势属于日志导出（`frame-baseline.py`） |

---

## 10. 方块卡片布局：三方案对照（2026-12-04 · 第二轮）

> 原型：[`design/app-monitor/variants.html`](../../design/app-monitor/variants.html) —— 三屏并排，
> 同一份数据、同一套三态；浅 / 深可切，附「大字体 130%」开关。

| 方案 | 结构 | 一屏信息量 | 问题 |
|---|---|---|---|
| **A · 主卡 + 方块**（采用） | 帧主卡（比例 / 最慢 / 8 段条）+ 2×3 方块 + 出口 | 7 个指标 + 归因条 | 帧主卡占约 1/4 屏（但它值得） |
| B · 全方块 + 归因条 | 2×2 方块 + 归因条卡 + 2×2 方块 + 出口 | 7 个指标 + 归因条 | 「超预算 / 最慢 / 归因」被拆成三块，读帧要跨区；归因条夹在两片方块之间，扫视路径被打断 |
| C · 全宽卡（v1） | 帧 / 内存 / 运行 / 出口 四张全宽卡 | 6 个指标 | 每张卡右侧 1/3 是空的；运行四行占掉一整张卡的高度 |

**选 A 的判据**不是「方块更好看」，而是**信息之间的关系**：

1. 帧是三件事（比例 / 最慢 / 归因）—— 同一个问题的三个面，**必须同屏相邻**；
2. 其余六个指标是六个独立事实 —— 方块是它们最省高度的容器；
3. 出口（日志 / 复制）只出现一次，放最后。

### 10.1 为什么拒绝 B（全方块）

B 的扫视确实最快，但它把「超预算」和「最慢帧」变成两个平级方块，
而「最慢一帧的 8 段」又单独一张卡 —— 三者原本是一条因果链。用户看到「超预算 8%」后的下一个问题
是「哪一帧、卡在哪一段」，在 B 里要跳到两处才拼得出来。A 的主卡一条读完。

B 唯一比 A 强的地方是指标多时扩展更整齐（全是方块，不用为某一块破格）。
如果以后指标涨到 10 个以上，可以回到 B，但**归因条必须紧贴「最慢帧」方块**，不能放中间。

### 10.2 为什么拒绝 C（全宽卡）

C 是上一版。它的问题不是「不好看」而是**密度**：每张卡的内容只占左侧 2/3，
右侧 1/3 永远空着；运行的四行（启动 / 主线程 / 线程 / 错误）各占 44dp 行高、
整张卡 220dp 只放了四个短值。方块把同样的信息压到 112dp/块。

### 10.3 断点与退化（`tileColumns`）

方块网格只在「够宽且字够小」时是 2 列，否则单列：

```kotlin
internal fun tileColumns(screenWidthDp: Int, fontScale: Float): Int =
    if (fontScale >= 1.3f || screenWidthDp < 340) 1 else 2
```

- `fontScale >= 1.3`：130% 时「164.7 ms」在 163dp 宽的方块里已经贴边，再放大必然裁切；
- `screenWidthDp < 340`：折叠屏外屏 / 分屏窄窗；
- 单列时方块高用 `heightIn(min = 96.dp)`，**不写死 112dp**（内容可换行）；
- 断点是**纯函数**，放进 `AppMonitorModels.kt` 由 `AppMonitorSpecTest` 钉住 ——
  不要写成 Compose 里的 `if (isLargeFont)`，那样没法单测（项目 422 的大字体就是按这个教训收的）。

### 10.4 无障碍与对话语义

- 方块是**一整块合并语义**：`mergeDescendants = true`，TalkBack 读
  「内存，186 MB，系统可用 5.4 / 12 GB」，而不是三个独立文本；
- 主卡的堆叠条给整条一个 `contentDescription`（「最慢一帧 138.4 毫秒，绘制 61.5 毫秒」）；
- 方块不可点 → 不挂 `clickable`、不给 `role = Button`（`role` 只在真的能点时给）；
- 深色：全部语义角色，堆叠条的「其余段」用 `Gray200` / `Gray700`，不写 `#E5E7EB`。

### 10.5 扩展规则

以后加指标（网络、缓存、电池…）：

- 只加方块，**不动主卡**：主卡永远是「帧」，因为它是这一页唯一有归因结构的东西；
- 方块总数为偶数（2 列填满），奇数时最后一块 `span 2` 或与「设备档案」合并；
- 超过 8 块就分两页（面板内 Tab）—— 但那时该问「这些指标是不是该进日志页」。

---

## 11. 方向 D：运行面板（参考 dir-2 的仪器语言）· 试做记录

> 原型：[`design/app-monitor/runtime-panel.html`](../../design/app-monitor/runtime-panel.html)（深 / 浅两套；
> 截图 `runtime-dark.png` / `runtime-light.png` / `runtime-paused.png` / `runtime-nodata.png`）。
> 来源：`monitor-cards` 的 **dir-2（Rams / Braun 仪器）** 方向稿 —— 深色机体、通道条、1px 凹槽代替投影、
> 等宽数字、唯一强调色只标越界。那是 1440 宽的桌面后台，这一节记录**怎么翻译到 412dp 的手机上**。

### 11.1 借什么、换成什么

| dir-2 的元素 | 手机面板里的对应物 | 数据来源 |
|---|---|---|
| 顶部 8 路服务通道条（gateway / auth / …） | **帧的 8 个阶段**（等待 / 输入 / 动画 / 布局 / 绘制 / 上传 / 下发 / 交换），越界那一路亮琥珀 | `FrameWatch.lastParts` |
| 24h 请求量与错误率主曲线 + 阈值 | **60 秒超预算比例柱** + 10% 虚线；柱低于阈值灰、越界红 | 新增 `FrameWatch` 每秒聚合（§11.3） |
| 4 张业务指标卡（数字 + 迷你曲线 + 增量） | 内存 / 主线程 / 线程 / 错误 四块，各带 60 秒 sparkline 与「较上一分钟」 | 60 点瞬时环形缓冲 |
| 未恢复告警列表 | **事件**：首帧 / 卡顿 / 慢帧 / ERROR 最近 3–5 条，点「日志」进全量 | `LogManager.all()`（WARN/ERROR） |
| 卡片四态（正常 / 超阈值 / 无数据 / 加载中） | 同一套：数字红/琥珀、`未检查` + 开关、骨架 | §4 |
| 「12 秒前刷新 · 下一轮 18s」 | `● 实时 · 60 秒窗` / `已暂停` / `未开启` | 会话状态 |
| 1px 凹槽、无投影、等宽数字 | 卡片 `1px border` + 1px gap；数字 tabular-nums | 令牌 |

### 11.2 与方案 A 的差别（一句话）

- **A 是「读数」**：三张卡 + 方块，回答「现在是什么数」；
- **D 是「仪器」**：通道条 + 时序 + 阈值 + 事件，回答「这一分钟发生了什么、要不要动手」。
  代价是**多了 5 条时间序列**和每秒重绘一张图。

### 11.3 新增的取数（都是内存态，不落盘）

| 序列 | 长度 | 来源 | 写频率 |
|---|---|---|---|
| 每秒超预算比例 | 60 点 | `FrameWatch` 每秒收口一次（`overBudget/frames`） | 1 Hz |
| PSS | 60 点 | `Debug.MemoryInfo` | 1 Hz（2Hz 也行） |
| 线程数 | 60 点 | `/proc/self/status` | 1 Hz |
| 卡顿事件 | 60 点（0/1） | `HangWatch` 事件 | 事件驱动 |
| ERROR 条数 | 60 点 | `LogManager.count(ERROR)` | 1 Hz |

- 环形缓冲在**进入面板时创建、离开即丢**；不写 `SettingsKeys`、不落盘、不跨启动；
- 事件列表只在进页面时读一次 `LogManager`（取最近 5 条 WARN/ERROR），不参与每秒刷新；
- `FrameWatch` 的每秒聚合仍在它自己的 `HandlerThread` 上做，读路径 1Hz（与 §3.3 同一把锁）。

### 11.4 代价与风险

| 项 | 代价 | 处置 |
|---|---|---|
| 每秒重绘主图 | 60 个矩形 + 一条虚线；Compose `Canvas` 单次绘制，不触发整页重组 | 只把「图 + 数字」做成独立 state，方块与事件不随秒级重组 |
| 8 格通道条 | 390dp 下每格约 46dp，12sp 两字中文贴边 | 更窄屏横滚或减到 6 格；不再缩字（缩到 10sp 读不清） |
| 5 条序列 | 每条约 240B，5 条 < 2KB | 可忽略；但**不能**顺手加 24h 历史（那是日志的事） |
| 深色机体 | 参考稿是深色，App 跟随系统 | 浅色版用同一套 1px 线与等宽数字，不用投影（已出图验证） |

### 11.5 结论（已落地，427）

D 比 A 更像「监控」，也更贵：多 5 条内存序列、一张每秒重绘的图、一个事件列表。
如果目标是「点进来 30 秒内判断要不要抓日志」，D 的信息效率更高；
如果目标是「设置里的一个诊断读数」，A 足够且更省。

> 推荐：**入口用 A 的位置（诊断组首行），面板用 D 的骨架** —— 通道条 + 60s 图 + 事件是这一页真正的差异化，
> A 的 2×3 方块保留为第二屏（向下滚动）或直接由 sparkline 方块替代。

---

## 12. 变更记录

| 日期 | 版本 | 内容 |
|---|---|---|
| 2026-12-04 | 设计稿（v2.0.1 / 425 之后） | 首版：定位设置页、入口位置与值列口径、面板三段式、取数口径、采样约束、落地清单与钉子 |
| 2026-12-04 | 设计稿 v2（第二轮） | 面板改为**主卡 + 2×3 方块**（§2、§10）：帧的三个事实锁在主卡，其余六指标方块化；补方块规格、断点退化、`tileColumns` 钉子；三方案对照见 `variants.html` |
| 2026-12-04 | 设计稿 v3（第三轮） | 按 dir-2 试做**方向 D 运行面板**（§11）：8 段通道条、60s 超预算柱 + 阈值线、sparkline + 增量、事件列表、卡片四态；记录新增 5 条内存序列与每秒重绘的代价 |
