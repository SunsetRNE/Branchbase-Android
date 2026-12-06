# Compose 移植计划 · 登录引导重构（方向：暗场点亮）

> 原型：`design-demos/branchbase-login-onboarding.html`（15 个状态；`?shot=1&t=<ms>` 可冻结）、
> `shots/full/states.jpg`、`shots/full/scope-sheet.jpg`。方向选择见 `direction-approved.md`。
> 本文件是各实现 agent 的**共同契约**：只写「谁改哪个文件、组件长什么样、哪些钉子必须继续成立」。

## 0. 纪律

- **只在 worktree `/root/worktrees/branchbase-login` 里改**（detached HEAD `90c8800`）。
  主工作区 `/root/Branchbase` 有另一个会话在做 `:ui-kit` 拆分，**一行都不要碰**。
- **不要跑构建**（`gradle` / `android_build`）：单槽由主 agent 统一跑，你们只写代码。
  写完自检：import 齐不齐、Primer 角色名对不对、有没有写死中文、有没有越界用别的文件。
- 不提交、不改 `version.properties` / `VERSION-NOTES.md`（收尾时由主 agent 与用户确认）。
- **只改自己负责的文件**（见 §1）。要改别人的文件先在汇报里说，不要直接动手。
- 设计系统：颜色只用 `Primer` 角色（**文字色 ≠ 填充色**）；卡片只用 `cardSurface` + `CardShadowLevel`；
  图标只用 `BranchbaseIcons`；动效走 `ui/theme/Motion.kt` 与 `PageMotion.EnterEasing`；
  **不写死中文**（`I18nUiTextTest` 钉住 `LoginScreens.kt`，新文件由主 agent 加进清单）；
  不加辅助标签与说明文字（`ui-design.md` §0）。

## 1. 文件归属

| 文件 | 负责 | 内容 |
|---|---|---|
| `ui/auth/LoginComponents.kt` | 主 agent（已完成） | 共享组件，见 §2 |
| `ui/auth/WelcomeScreen.kt` | **A** | 欢迎页 + 主题开关（已从 `LoginScreens.kt` 搬出，**当前是旧实现**，A 重写） |
| `ui/auth/BrandMoment.kt`（新） | **A** | 品牌时刻、首启标记、主题切换的圆形揭示 |
| `ui/settings/SettingsKeys.kt` | **A** | 只加品牌时刻的首启键与读写函数 |
| `ui/auth/LoginScreens.kt` | **B** | 两个介绍页、设备码等待、换取令牌、密钥填写、校验覆盖层、失败页、文档弹层 |
| `ui/auth/ScopeCheck.kt`（新） | **D** | 权限判定的纯函数 |
| `ui/auth/LoginViewModel.kt`、`ui/auth/KeyLogin.kt`、`ui/auth/LoginFlow.kt` | **D** | 状态、流程、返回目标 |
| `ui/auth/ScopeScreens.kt`（新） | **C** | 权限拦截页、账号「已授予的权限」子页 |
| `ui/profile/AccountsScreen.kt` | **C** | 账号页里通往子页的入口 |
| `res/values/strings.xml`、`res/values-en/strings.xml`、`tools/i18n/strings.tsv` | **D** | 新增文案（zh / en / 抽取表） |
| 测试 | 各 agent 补自己那部分的钉子；**D** 负责 `ScopeCheckTest` 与 `KeyLoginTest` | 见 §6 |

`LoginScreens.kt` 里原来的私有 `PrimaryButton` / `OutlineButton` 已删掉，改用
`LoginComponents.kt` 里的 `internal` 同名函数（圆角 12dp、高度只定下限 46dp）。

## 2. 共享组件（`LoginComponents.kt`，已写好，直接用）

| 组件 | 签名 |
|---|---|
| 分支字形 | `BranchGlyph(size: Dp, color: Color, modifier, paint: GlyphPaint = GlyphPaint())`；`GlyphPaint(baseAlpha, litStart, litEnd, headAlpha, ring)` |
| 等待态 | `WaitingGlyph(modifier, size = 48.dp, color = Primer.IconPrimary)` —— 30% 描边 + 光点循环 1.6s，**不随动效档位关闭** |
| 语义细条卡 | `SemanticCard(role: TintRole?, modifier, level = Card, shape = CardShape, contentPadding = 14.dp) { ColumnScope.() -> Unit }` |
| 要点标签 | `KeyPointTag(role, modifier)` |
| 入口卡 | `LoginEntryCard(role, icon, title, onClick, modifier)` |
| 顶部栏 | `LoginTopBar(title, onBack)` —— 返回 + 标题 + 主题开关 |
| 权限清单 | `ScopeRow(item, state, modifier)` / `ScopeList(stateOf: (Int) -> ScopeRowState, modifier, items = LOGIN_SCOPE_ITEMS)`；`ScopeRowState { PENDING, GRANTED, MISSING_REQUIRED, MISSING_OPTIONAL, UNKNOWN }`；`ScopeItem(scope, descRes)` |
| 设备码 | `DeviceCodeCells(code, copied, modifier)` |
| 按钮 | `internal PrimaryButton(text, onClick, modifier, enabled, busy, busyText, contentPadding)` / `internal OutlineButton(...)` |

## 3. 品牌时刻（A）

**一句话**：系统启动画面的图标连续变形到欢迎页的品牌位；暗场里一道光沿分支线走到端点；光从端点亮起。

**交接帧（t=0）必须与系统启动画面一致**：窗口底色 + 居中的圆形图标。
按 Android 12+ 启动画面规范，带背景的自适应图标画在 240dp 画布上、可见圆直径 160dp；
自适应图标 108dp 画布里字形占 50.4 单位 ⇒ 交接帧 = **160dp 深色圆 + 112dp 白色字形**（待真机量一次确认）。
API < 31 没有系统启动图标：交接帧是空白窗口，图标圆与字形在 -120..0ms 自己出现。

**时间表（ms，原型实测）**

| 时间 | 发生什么 |
|---|---|
| -120..0 | 仅 API < 31：图标圆 0→160dp、字形 0→1 |
| 0–420 | 图标圆（`clip` 圆）扩张成全屏暗场 `#0D1117`；同一个字形 112→168dp、中心从屏幕中心移到 (屏宽/2, 246dp)；底描边 100%→35% |
| 420–1100 | 光沿「基点 → 主线自下而上 → 曲线」点亮（`litEnd` 0→1），带光点；1040–1100 分支端点变亮 |
| 1100–1360 | 分支端点放环 |
| 1150–1670 | **仅 App 浅色**：以分支端点为圆心 `clip` 圆 0→覆盖全屏，暗场变亮场（边缘两侧字形一黑一白） |
| 1500–1720 | 名称 / 标语显现；1620–1840 入口卡 1；1710–1930 入口卡 2；1950–2170 主题开关 |

**规则**

- 只在**首次安装**完整播放（首启键 `brand_moment_played`，声明在 `SettingsKeys.kt`；播完即落盘）。
  之后的冷启动：交接帧停 120ms 就交到终态，只有两张入口卡错峰（220ms，间隔 90ms）。
- 「新增账号」的欢迎页（`LoginState.AddAccountWelcome`）不播。
- 动效档位：`OFF` 直接终态；`REDUCED` 时钟 ×0.6、卡片升起位移 24→12dp；交接帧的图标尺寸由平台决定，不缩。
- App 深色主题：不画亮场层，揭示那一步跳过；交接帧是浅色时暗场仍从图标圆扩张。
- 交接帧底色由**系统**深色决定（`values-night/themes.xml` 是深色父主题），与 App 主题无关。
- 所有量是时钟 `t` 的纯函数（`withFrameMillis` 推进），不用 `Animatable`。
- **文字不做 opacity 淡入**：名称 / 标语 / 卡片内容始终 100% 不透明，淡入的是同色遮罩（原型里的 `cover`）——
  字不发虚，也不会被对比度检查误判。
- 字形由 `BrandLaunch` 画（暗场白、亮场 `Primer.TextPrimary`），**欢迎页内容里不再画字形**。
- `content: @Composable (BrandProgress) -> Unit`，`BrandProgress(name, card0, card1, toggle)` 都是 0..1 已缓动的进度。

**主题切换的圆形揭示**（`LoginThemeReveal`）：包住 `LoginFlow` 的内容；主题档位变化且解析后的深浅真的变了时，
旧主题铺底、新主题按圆（圆心 = 主题开关中心）揭示，520ms。这条**最后做**；做不稳就撤掉并在汇报里说明
（撤掉时主题切换退回整树即时换色）。

## 4. 各屏（B）

原型是唯一像素级参照。骨架统一：**顶部栏**（`LoginTopBar`）+ 内容区（可滚动）+ **底部动作条**
（两按钮等宽并排：次按钮描边在左、主按钮填充在右；只有主操作时整宽）。

| 屏 | 要点 |
|---|---|
| 授权登录介绍页 | 4 张 `SemanticCard`（1 蓝 / 2 橙 + 要点 / 3 蓝 / 4 绿）；第 2 张卡内：`口令验证长这样` + GitHub 图标按钮（`R.drawable.ic_github_mark`，30dp 圆，点开文档弹层）+ 6 个数字格（依次点亮）+ 三行 `• ` 说明；底部 `改用密钥` / `开始授权登录`（busy 文案 `正在打开授权页…`） |
| 密钥登录介绍页 | 4 张 `SemanticCard`（1 蓝 / 2 紫 + 要点 / 3 蓝 / 4 绿 + 要点）；第 2 张卡内：`勾选这些权限即可` + `ScopeList`（按动画逐个打勾，620ms 一个，循环）；底部 `改用授权` / `填写密钥` |
| 设备码等待页 | 居中：`WaitingGlyph` → `在 GitHub 输入此设备码` → 设备码卡（Float 阴影、圆角 16，整卡可点 = 复制，`DeviceCodeCells`）→ `已复制到剪贴板 · 点设备码可再复制` → 过期说明；底部 `返回上一页` / `重新打开授权页` |
| 换取令牌 | `WaitingGlyph` + `正在校验授权…网页端确认后会自动继续`，无动作 |
| 密钥填写页 | 说明 → 输入卡（标签 `访问密钥` + `显示/隐藏` + 输入区）→ 错误行（`revealEnter`，dangerText）→ 入口卡（`去网页端生成密钥（已预填所需权限）`）→ 说明卡（三行 `• `）；底部 `登录`。出错态：输入卡左侧 3dp danger 细条 + danger 描边 |
| 校验覆盖层 | 97% 不透明 + 吃掉点击：`WaitingGlyph` + `正在校验访问密钥…` + note |
| 失败页 | 居中 Float 卡：40dp 危险语义牌 → `登录没有完成` → 失败原因 → 1px 分隔线 → hint；底部 `返回`（左）/ 重试（右） |
| 文档弹层 | `ModalBottomSheet`：GitHub 标记 + 标题 + 来源；五节（最后一节标题用 dangerText）；底部描边按钮 `打开 GitHub 原文` |

**文案逐字用 `strings.xml` 里已有的资源**，不许编、不许改写。

## 5. 权限校验（D + C）

**判定（`ScopeCheck.kt`，纯函数）**

- 必需 4 项：`repo` / `read:user` / `read:org` / `notifications`；其余 4 项为可选。
- 已有 `scopeVerdict`（只认 `repo`）保持不动 —— 那是仓库失败卡的判定。

```kotlin
internal data class ScopeCheck(
    val granted: String?,              // 已授予的原文；null = 拿不到
    val states: List<ScopeRowState>,   // 与 KEY_LOGIN_SCOPES 同序
    val missingRequired: List<String>,
    val missingOptional: List<String>,
) {
    val unknown: Boolean get() = granted.isNullOrBlank()   // 拿不到 ≠ 没权限
    val needsGate: Boolean get() = missingRequired.isNotEmpty()
    val grantedCount: Int get() = states.count { it == ScopeRowState.GRANTED }
}
internal fun checkLoginScopes(granted: String?): ScopeCheck
```

**取「已授予」的事实**

- 授权登录：换令牌响应里的 `scope`（Rust `Token.scope` 已在会话 JSON 的 `token.scope` 里，**零额外请求**）。
- 密钥登录：`RustBridge.oauthScopes(host, token)`（`x-oauth-scopes` 头；细粒度密钥不报这个头 → `null` = 无法核对）。

**流程（D）**

- 两条路径登录成功后都先过一遍 `checkLoginScopes`：缺必需项 → `LoginState.ScopeGate(...)`；否则照旧进 `LoggedIn`。
- `ScopeGate` 持会话 JSON（**尚未落库**）、登录方式（OAuth / PAT）、`ScopeCheck` 结果：
  `data class ScopeGate(val sessionJson: String, val viaKey: Boolean, val check: ScopeCheck) : LoginState`，depth = 2。
- `继续使用` → 落库并进 `LoggedIn`；`重新授权`（OAuth）→ 重新发起设备流；`更换密钥`（PAT）→ 回密钥填写页。
- 返回键：`ScopeGate` → 欢迎页（未登录）/ 新增欢迎页（新增流程），丢弃这份会话。
- `loginBackTarget` 要覆盖新状态；`KeyLoginTest` 同步。

**界面（C）**

- 拦截页（`ScopeGateScreen`）：顶部栏 + 摘要卡（danger 细条，`有 %1$d 项必需权限没有授予`）+ 清单卡（`ScopeList`）
  + 一行 `继续使用也可以，只是相关功能会不可用。`；底部 `继续使用` / 主按钮（OAuth `重新授权`、PAT `更换密钥`）。
- 账号子页（`AccountScopesScreen`）：顶部栏 + 摘要卡（`已授予 %1$d / %2$d 项` + 状态句；全齐 success、缺必需 danger、
  缺可选 warning、拿不到中性）+ 清单卡；底部整宽描边按钮（OAuth `重新授权` / PAT `更换密钥`）。
  进页时用 `RustBridge.oauthScopes` 现查一次。
- 入口：`AccountsScreen` 的账号动作抽屉里加一行 `已授予的权限`。

**新增文案（资源名固定，zh / en）**

| 资源名 | zh |
|---|---|
| `login_scope_gate_title` | 权限没有给全 |
| `login_scope_missing_required`（plurals） | 有 %1$d 项必需权限没有授予 |
| `login_scope_missing_optional`（plurals） | 有 %1$d 项可选权限未授予 |
| `login_scope_continue_note` | 继续使用也可以，只是相关功能会不可用。 |
| `action_continue_anyway` | 继续使用 |
| `login_scopes_title` | 已授予的权限 |
| `login_scopes_granted_count` | 已授予 %1$d / %2$d 项 |
| `login_scopes_all_granted` | 全部授予 |
| `login_scopes_unknown` | 无法核对 |
| `login_scopes_unknown_note` | 这是细粒度密钥，GitHub 不报告它的权限范围。 |
| `action_replace_key` | 更换密钥 |

`重新授权` 复用 `action_reauthorize`。`tools/i18n/strings.tsv` 同步（`<原文>\t<英文>\t<资源名>`）。

**屏幕签名（C）**

```kotlin
@Composable fun ScopeGateScreen(check: ScopeCheck, viaKey: Boolean, onContinue: () -> Unit, onReauthorize: () -> Unit, onBack: () -> Unit)
@Composable fun AccountScopesScreen(sessionJson: String, onBack: () -> Unit, onReauthorize: () -> Unit)
```

## 6. 必须继续成立的钉子

- `LoginIntroLayoutTest`（源码级）：`AuthIntroScaffold` / `DeviceAuthorizingScreen` 里**恰好**一个 `OutlineButton(` 与一个
  `PrimaryButton(`，各带 `Modifier.weight(1f)`，描边在前；主操作带 `busy = busy`；设备码页的描边按钮用
  `action_back_previous`、不出现 `action_cancel`；`GithubDocEntry` 用 `rememberPressFeedback()` + `press.scale.value`、
  `R.drawable.ic_github_mark`、`ModalBottomSheet(`，且没有 `private fun DocLink(`；
  介绍页不渲染 `login_oauth_desc` / `login_key_desc` / `login_oauth_fit` / `login_key_fit`（资源保留）。
  **结构若必须变，按同一意图改测试并在测试里写明原因** —— 不要为了过测试把版式改回去。
- `LargeTextLayoutTest`：`LoginScreens.kt` 里要有 `heightIn(min = 44.dp)`。
- `EmphasisSurfaceColorTest`：`LoginScreens.kt` 里不得出现 `background(Color.White)`。
- `SystemBarInsetsTest`：每个全屏页的根要消费系统栏内边距（新文件由主 agent 加进清单）。
- `I18nUiTextTest`：列入清单的文件里不得有中文（`logLabel` 行除外）。
- 新增钉子：品牌时刻（首启才播 / 关闭档直接终态 / 交接尺寸是常量）、权限判定（纯函数单测）、
  拦截页只在缺必需项时出现。

## 7. 验收（主 agent 统一做）

`:app:compileDebugKotlin` → `:app:testDebugUnitTest` → 装机真机核对（品牌时刻与系统启动画面的交接）。
