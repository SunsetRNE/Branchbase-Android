---
name: branchbase-style
description: 在 Branchbase 里让界面与既有视觉语言一致时使用。给出风格令牌（Primer 色板角色 / 图标牌 / 卡片与浮层 / 密度与字号 / 动效原语）、硬参数表、换风格主题（皮肤）与多语言版式的做法、发现某处风格不一致时怎么对齐，以及禁止清单与门禁。
whenToUse: 新建或改任何界面并要求与现有风格一致；把偏离风格的页面往回对齐；新增或切换风格主题（皮肤）；新增语言、或改文案牵涉版式；给其他 Agent 下达风格要求时。
---

# 视觉风格（Branchbase · Compose）

一句话：**风格不是形容词，是令牌 —— 颜色走 `Primer` 角色、卡片走 `cardSurface`、图标走 `TintChip`、行高字号走 `SettingsDensity`、动效走 `Motion` 原语；调用处只挑语义、不定参数。**

## 0. 与 `branchbase-ui` 的分工

| skill | 管什么 |
|---|---|
| `branchbase-ui`（**先读它**） | 交互与结构：布局自释、返回键链路、三态 / 加载、设置行型封闭集合、i18n 纪律 |
| 本 skill | 视觉令牌与硬参数、换风格主题、多语言版式、**把偏离风格的页面往回对齐** |

## 1. 先读真源（别凭截图或记忆猜参数；行号会漂移，用 grep 定位）

| 想改 | 文档 | 代码 |
|---|---|---|
| 配色 / 角色 / 深色 | `docs/specs/ui-design.md` §1 / §2 | `theme-api/.../theme/{ThemePalette,Color,TintRole,HighContrastPalettes,UiProfile}.kt`、`ui-kit/.../theme/Theme.kt` |
| 卡片 / 阴影 | `docs/specs/card-shadow-baseline.md`（唯一正文） | `ui-kit/.../{CardSurface,FloatingCard}.kt`、`ui-kit/.../theme/CardShadow*.kt` |
| 图标 | — | `ui-kit/.../icons/BranchbaseIcons.kt`（生成物）、`ui-kit/.../TintChip.kt` |
| 行型 / 密度 / 值列 | `docs/specs/settings-design.md`、`settings-compact-redesign.md` | `app/.../ui/settings/SettingsRow.kt` |
| 样板页（照它抄） | — | `app/.../ui/profile/SubPageScreens.kt` 的 `SettingsScreen` |
| 浮层 | `ui-design.md` §1 | `ui-kit/.../{CardDrawer,FloatingCard}.kt`、`ui-kit/.../theme/Motion.kt` |
| 动效 | `ui-design.md` §3、`morph-design.md` | `ui-kit/.../theme/{Motion,MotionLevel}.kt`、`app/.../ui/navigation/PageTransitions.kt` |
| 多语言 | `docs/specs/i18n-migration.md` | `app/src/main/res/values*/strings.xml`、`app/.../ui/settings/AppLanguage.kt`、`tools/i18n/*` |
| 换风格主题 | `docs/specs/coui-adoption-design.md`（多 UI 体系评估与决策 D1 / D2） | `theme-api/.../theme/*`、`ui-kit/.../theme/Theme.kt` |

## 2. 风格六条

1. **中性白面 + 阴影分层**：页面底 `Primer.BackgroundPrimary`，卡片 / 弹层底 `Primer.BackgroundSecondary`
   （浅色两者都是纯白，**只靠阴影分层**；深色 `#161B22` / `#0D1117`）。不灰底卡、不在白底容器里再放白底元素（要垫一层用 `Primer.Gray150`）。
2. **卡片只有一种写法**：`Modifier.cardSurface()`（12dp 圆角 + `CardShadowLevel.Card` 双层阴影）。
   **禁 `Modifier.shadow(elevation)`**、禁单卡调 alpha、禁斜向阴影；浮层选 `Float` / `Sheet` 档（档位表见 `card-shadow-baseline.md` §3）。
3. **图标 = 图标牌**：`BranchbaseIcons.Filled.*` / `AutoMirrored.Filled.*` + `TintChip`（牌 22dp / 圆角 7dp / 图标 13dp，
   牌底 = 图标色 × 12%，三个尺寸一起换）。颜色只传 `TintRole`，**不传色值**；一屏彩色块 ≤ 3 个，其余 `NEUTRAL`。
   不用 emoji、不用自绘 drawable；加图标跑 `tools/icons/generate.py` 并同步 `BranchbaseIconsInventoryTest`。
4. **颜色只有一个真源 `Primer`**：禁 `Color(0x…)`、**禁 6 位十六进制**（Compose 按 ARGB 解释 = 全透明）；
   **文字色 ≠ 填充色**（文字用 `SuccessText*` / `DangerText` / `WarningTextStrong` / `AccentText`，填充用 `*500`）；
   描边三种：`Border`（装饰）/ `BorderControl`（可交互控件，≥3:1）/ `BorderEmphasis`（设置页卡片框与分隔线）。
5. **浮层**：`Primer.BackgroundPrimary` 白底 + 1dp `Primer.Border` + **16dp 圆角** + `cardShadow(Float|Sheet)`；
   M3 容器色已由 `Theme.kt` 映射到色板，不依赖 M3 默认色、不新起 `containerColor`；
   三态走 `LoadState`、容器高度固定、骨架 `skeletonDelayMs = 0`，不许「边加载边长高」。
6. **布局自释**：不加分组小标题、解释性副标题、按钮下说明、空态长教程；先改布局，仍有歧义才补**一个词**并放进控件内部。

## 3. 硬参数（`SettingsRow.kt` 的 `SettingsDensity`；两档）

| 参数 | Comfort（二级页默认） | Compact（设置主页 L1） |
|---|---|---|
| 行最小高 | 48dp | 44dp |
| 行左右内边距 | 16dp | 14dp |
| 图标牌 / 图标与文字间距 | 22dp 牌（13dp 图标）/ 12dp | 18dp / 10dp |
| 名称 | 14sp `TextPrimary`，单行省略 | 14sp |
| 说明 | 12sp / 行高 17sp `TextTertiary` | 11sp / 15sp |
| 值列 | 12sp `TextTertiary`，右对齐，单行省略 | 11sp |
| 文本上下内边距 | 11dp | 9dp |
| 值间距 / `›` 尺寸 | 10dp / 20dp | 8dp / 18dp |
| 卡片组外边距（横 / 竖） | 12dp / 6dp | 12dp / 4dp |
| 单选行圆点 / 上下内边距 | 18dp / 12dp | 16dp / 8dp |

其它定值：卡片圆角 12dp（单行浮层小卡 9dp）；组内分隔线 1dp `Primer.Border`，画在**每行顶部**，每组第一行传 `divider = false`；
页头 `SubPageHeader` 左右 12dp / 上下 8dp、返回箭头 24dp `IconPrimary`、标题 16sp SemiBold `TextPrimary`；
页面根 `fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding()`；
开关轨道 `Primer.Blue500`；状态胶囊 11sp SemiBold / 全圆角 / 内边距 7dp·2dp；分段控件 `Gray150` 底 + 1dp `BorderControl` + 8dp 圆角。

## 4. 行与状态

- **行型封闭 6 种**：`NavRow`（值 + `›`）/ `SwitchRow`（立即生效，**不配保存**）/ `ChoiceRow`（2–3 档分段）/
  `ActionRow`（无 `›`）/ `DangerRow`（`DangerText` + 必须二次确认）/ `InfoRow`（只读，无水波纹）。
  **禁页面里裸 `Row { }.clickable` 自制行**（`SettingsSpecTest` 扫源码拦）。
- **状态用 `StatusChip`**，不用一句灰字：`OK` = `SuccessTextStrong` on `SuccessSurface`、`WARN` = `WarningText` on `WarningSurface`、
  `BAD` = `DangerText` on `DangerSurface`、`INFO` = `AccentText` on `InfoSurface`、`MUTE` = `TextTertiary` on `Gray150`。
- **禁用行**必须写清原因 + 给出路按钮，不能是点不动的死行。
- **值负责省略，不许值去挤名称**：名称与值各占一个 `weight(1f)` 盒子（`fill` 保持默认 `true`），行尾控件贴在行内边距上。
- 语义色分配：入口类按语义取 `ACCENT` / `DONE` / `WARNING`，诊断组 `NEUTRAL`，破坏性动作 `DANGER`。

## 5. 动效（只挑原语，不定参数）

`selectionColor()` 180ms · `revealEnter/Exit()` 220ms · `bubbleEnter/Exit()` 180ms · `rememberPressFeedback()` 0.94 / 120ms ·
`shimmerAlpha()` 700ms · 骨架→内容 `PlaceholderSwap`（**不用 `Crossfade`**）· 浮层占位 `SkeletonRows`。
页面级交给 `PageSwitcher` + `PageLevel`（设置页是 `heavyFirstFrame` → fade-through）；**整页位移期间不叠加缩放**、同一时刻只让一页动；
列表里的高频元素不用弹簧；动画值在 `graphicsLayer {}` 里读；动效三档（标准 / 减弱 / 关闭）由 `MotionLevel` 收口。

## 6. 换风格主题（皮肤）

**现状**：只有浅 / 深两套 `PrimerPalette` + `accessible` 高对比变体（构建期 `UiProfile`，不是运行时开关）；
**圆角、密度、阴影档位、动效档位目前是代码常量，还不是令牌层。**

铁律（`coui-adoption-design.md` D1 / D2 已裁决）：**皮肤之间的差异只走令牌与组件分叉** —— 不改调用点、
不引第二套动效曲线、不引第三方 UI 库（「借语言，不借库」）、不把大标题搬进信息密集页、不改主色 `#0969DA`（品牌身份，登记在 `THIRD-PARTY-NOTICES.md`）。

加一套皮肤的顺序（任何一步不通过就停）：

1. **先把非颜色令牌抽成令牌层**（圆角 / 密度 / 阴影档位 / 动效档位）。不做这一步，「可切换」只能靠页面里写 `if (skin)` —— 那是第三套写法。
2. **新风格 = 新的 `PrimerPalette` 实例**（浅 + 深成对），高对比变体放**单独文件**，不要 `.copy` 进 `ThemePalette.kt`
   （`ThemeContrastTest` 按源码区间解析那两套基础板）。
3. **先找角色，没有再加成对角色**（填充 + 文字 + Surface），调用点只换角色、不换色值。
4. `Theme.kt` 的 M3 角色映射跟着改（`surfaceContainer*` / `secondaryContainer` / `outline`），别让新组件读回 M3 默认色。
5. **同步钉子**：`ThemeContrastTest`（文字角色 / AA）、`ThemeConvergenceTest`（禁写死色值与 6 位十六进制）、
   `HighContrastPaletteTest`、`ThemeModeTest`、`CardShadowSpecTest` / `CardShadowSourceTest`（全仓 `Modifier.shadow(` 归零）、`SettingsSpecTest`。
6. **验收**：浅深 × 中英截图核对 · 同一台设备同一轮场景的 `FrameWatch` 对比不劣于改动前 · 5 渠道构建 · 记录 APK 体积增量。

## 7. 多语言（版式必须扛住译文）

体系（`i18n-migration.md` §二）：**加一种语言 = 加一个 `values-xx/` 目录**（AGP `generateLocaleConfig` 自动生成清单）；
默认那份是什么语言由 `app/src/main/res/resources.properties` 的 `unqualifiedResLocale=zh-Hans` 声明；
语言存系统（`AppLanguage.kt` 是 `LocaleManager` 薄封装，无 prefs、无内存状态）；`configChanges="locale|layoutDirection"` 切换不重建 Activity；
库模块资源带模块前缀，且其 `values-xx/` 必须是 `:app` 的子集。

风格与多语言的交叉点（**本 skill 真正要管的部分**）：

| 风险 | 规则 |
|---|---|
| 译文比中文长 | 值列单行省略、名称与值各占 `weight(1f)`、值负责省略；固定宽度里不许塞长文案；`LargeTextLayoutTest` |
| 方向性图标 | 箭头 / 返回 / 退出等用 `BranchbaseIcons.AutoMirrored.Filled.*` |
| 切语言后状态停在旧语言 | 跨组合存活的状态存**资源 ID + 参数**，渲染时才解析（`remember { mutableStateOf("…") }` 是坑） |
| 语气靠猜文案 | 语气由产生方给 `Feedback`（`app/.../ui/repository/Feedback.kt`），不写 `contains("失败")` 这类判定 |
| 语言行 | 名称用**母语自称**（`English`），说明用当前界面语言的他称，两者相同不给说明 |

文案纪律：进 `values/strings.xml`（默认 = 中文）+ 各 `values-xx/`；位置参数 `%1$s`（禁裸 `%s`）；计数用 `<plurals>` +
`pluralStringResource`；品牌名与格式串 `translatable="false"`；模型层用 `LocalizedText`（`ui-kit/.../LocalizedText*.kt`）；
不在 Kotlin 里写死中文；日志与设备信息按约定保持中文。**钉子测试钉资源 ID / 语义分支，不钉会被搬走的字面量。**

## 8. 现状不是处处一致：怎么对齐

判据：**真源说了算**（`Primer` / `cardSurface` / 六种行型 / `TintChip` / 两档密度）。偏离只有两种合法状态：

- **待对齐** —— 往真源收；
- **有意例外且已登记原因** —— 写进 `docs/specs/ui-design.md` §2「已知取舍」并说明边界，**不许默默偏离**。

⚠️ **例外清单会过期，引用前先对代码**：文档里写的例外可能早被重写掉了
（实例：`ui-design.md` §2 仍写着日志页「原始日志」卡是**固定深色**，但 `LogScreen.kt` 早已改成 `CodeSyntax.CodeBg` 主题色 —— 2026-12-07 核对）。
**发现文档与代码不符：改文档（`docs/specs/` 是权威）并在交付说明里写出来**，不要拿它当「可以偏离」的许可。

当前核对过的偏离（2026-12-07 · grep 全仓）：

| 偏离 | 位置 | 性质 |
|---|---|---|
| 代码面走 `CodeSyntax.CodeBg` + `CardBorder`（浅 `#F6F8FA` / 深 `#161B22`），不是 `cardSurface()` 白面 | `ui/log/LogScreen.kt`、`ui/repository/{JobLogScreen,BranchCompareScreen,MergeConflictScreen,RepositoryFileViewer}.kt` | 既有的代码面约定，5 个文件共用，不是野路子 |
| 色板外写死色值 | 488 起 **0 处**（`LocalRepoUi.kt` 的深色危险按钮底已收进色板 `Primer.DangerEmphasis`；`ThemeConvergenceTest` 补了白名单钉子，许可清单只放语言品牌色 `HomeRows.kt` / `RepositoryModels.kt`） | 已收口 |
| 拿填充色当文字 | `:app` 里 `color = Primer.*500` 约 116 处（`Red500` 18 处；全仓 `Red500` 23 处） | `ui-design.md` §2 已登记的取舍 |
| `LanguageColors` 主题无关、真源三份 | `Color.kt` / `SearchScreen` / `HomeScreen` | 已登记，未收敛 |
| `Modifier.shadow(` | 生产代码 **0 处** | 已收口 |

**不许新增第三套写法**（同一个视觉问题只允许一种实现）。审计清单（都能 grep 出来）：

| 症状 | grep / 判据 | 收拢到 |
|---|---|---|
| 写死色值 | `Color(0x`、6 位十六进制 | `Primer.XXX` 角色 / `TintRole` |
| 自造阴影 | `Modifier.shadow(` | `cardSurface()` / `cardShadow(level)` |
| 自制设置行 | 裸 `Row { … }.clickable` | 六种行型 |
| 灰底卡 | `Gray100` 当卡底 | `cardSurface()` |
| M3 默认容器色 | 弹层 / 菜单读回 Material 紫调 | `Theme.kt` 映射 + 显式 `containerColor` |
| 自绘图标 / emoji | 非 `BranchbaseIcons` 的图形 | `BranchbaseIcons` + `TintChip` |
| 硬编码中文 | `extract.py` / `check-i18n.py` | `strings.xml` + `values-xx/` |
| 英文塞进固定宽 | 截图核对 | 值列省略 / 放宽容器 |

对齐动作：**一次一屏**，改到真源上，同步钉子测试并说明原因；不顺手重构无关代码。

## 9. 禁止清单

写死色值 / 6 位十六进制 / 拿填充色当文字 · `Modifier.shadow(` / 单卡调 alpha / 斜向阴影 · 灰底卡 / 白底里放白底 ·
加小标题与解释性副标题 · 自制设置行 / 开关配「保存」/ 确认按钮写「确定」 · 依赖 M3 默认容器色 ·
骨架→内容用 `Crossfade` · 页面各挂裸 `BackHandler` · 把文档结论写进界面 · 为新风格引第三方 UI 库或在页面里写 `if (skin)` ·
顺手做无关重构。

## 10. 验证与交付

- 单测走单槽：`mcp__android__android_test`（`:app:testDebugUnitTest` …）或 `android-test`；**不要在 bash 里直接跑 gradle**（本机约 1 GB 内存）。
- 钉子：`SettingsSpecTest` · `ThemeConvergenceTest`（含 488 的「色板外写死色值」白名单）· `ThemeContrastTest` · `HighContrastPaletteTest` · `ThemeModeTest` ·
  `CardShadowSpecTest` / `CardShadowSourceTest` · `PageTransitionsTest` / `BackConsumptionTest` / `NavShellStructureTest` ·
  `LoadStateTest` · `LargeTextLayoutTest` · `I18nUiTextTest` / `UiTextResourcesTest` · `BranchbaseIconsInventoryTest` · `GlassBackdropTest`。
- i18n：`python3 tools/i18n/check-i18n.py --min-coverage 100`；帧率只认 `FrameWatch` 日志。
- **交付时说明**：动了哪些真源 / 哪些钉子、为什么；发现给的参数与真源不一致时**以真源为准并明确报出来**；
  有意的偏离登记进文档，不留在代码里默默存在。
