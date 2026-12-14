<!-- 登录引导流程重构（方向「暗场点亮」，2026-12-05）。原型：design/login-onboarding/（未入库的草图）。
     动效上相对 ui-design.md §3 的例外见那份文档的「品牌时刻」一节。 -->
# 登录引导重构 · 设计说明

> 方向由三个初稿里选出（`design/login-onboarding/direction-approved.md`）：**暗场点亮** ——
> 暗场里画完分支图，光从分支端点亮起。原型：`design/login-onboarding/design-demos/branchbase-login-onboarding.html`
> （15 个状态；`?shot=1&t=<ms>` 冻结任意时刻）。

## 1. 范围

未登录时走的那条链路：**启动 → 欢迎页 → 两种登录方式各自的介绍页 → 设备码等待 / 密钥填写 → 换取令牌 → 主界面**，
外加失败页、GitHub 文档弹层，以及新增的**权限核对**（登录后的拦截页 + 账号页里的常驻子页）。

| 文件 | 负责 |
|---|---|
| `ui/auth/BrandMoment.kt` | 品牌时刻（时钟的纯函数 + 三层 `clip` 圆）、首启判定、主题切换的圆形揭示 |
| `ui/auth/WelcomeScreen.kt` | 欢迎页内容（字形由 `BrandLaunch` 画）与主题开关 |
| `ui/auth/LoginComponents.kt` | 共享组件：分支字形 / 等待态 / 语义细条卡 / 权限清单 / 设备码格 / 按钮 |
| `ui/auth/LoginScreens.kt` | 两个介绍页、设备码等待、换取令牌、密钥填写、校验覆盖层、失败页、文档弹层 |
| `ui/auth/ScopeCheck.kt` | 权限判定的纯函数 |
| `ui/auth/ScopeScreens.kt` | 权限拦截页、账号「已授予的权限」子页 |
| `ui/auth/LoginViewModel.kt` / `LoginFlow.kt` / `KeyLogin.kt` | `ScopeGate` 状态、两条路径的判定接线、返回目标 |
| `ui/profile/AccountsScreen.kt` | 账号抽屉里通往子页的入口 |

## 2. 品牌时刻（首次启动）

### 2.1 交接帧：必须和系统启动画面一模一样

Android 12（API 31）起，**每次冷启动系统都会画启动画面**（窗口底色 + 居中的圆形应用图标），不可关闭。
所以品牌时刻的 t=0 画的就是它：窗口底色（运行时读 manifest 主题的 `windowBackground`）+ 居中的
`HandoffIconSize = 160dp` 深色圆 + `HandoffGlyphSize = 112dp` 白色字形。

- 160 / 112 两个数按启动画面规范推出来（带背景的自适应图标画在 240dp 画布上、可见圆直径 160dp；
  108dp 画布里字形占 50.4 单位 ⇒ `160 × 50.4 / 72 ≈ 112`）。**待真机量一次确认**，不同就改那两个常量。
- API < 31 没有系统启动图标：交接帧是空白窗口，图标圆与字形在 `-120..0ms` 自己出现。
- 交接帧底色由**系统**深色决定（`values-night/themes.xml` 是深色父主题），与 App 主题无关。

### 2.2 时间表（ms）

| 时间 | 发生什么 |
|---|---|
| 0–420 | 图标圆（`clip` 圆）扩张成全屏暗场 `#0D1117`；同一个字形 112→168dp、从屏幕中心移到品牌位；底描边 100%→35% |
| 420–1100 | 一道光沿「基点 → 主线自下而上 → 曲线」点亮，带光点；1040–1100 分支端点变亮 |
| 1100–1360 | 分支端点放环 |
| 1150–1670 | **仅 App 浅色**：以分支端点为圆心 `clip` 圆 0→覆盖全屏，暗场变亮场（边缘两侧字形一黑一白） |
| 1500–2170 | 名称 / 标语、入口卡 1、入口卡 2、主题开关依次显现 |

所有量都是时钟 `t` 的纯函数（`withFrameMillis` 推进），不用 `Animatable`：任何时刻被截帧 / 打断都从当前 `t` 续着画。

### 2.3 规则

- **只在首次安装完整播放**（首启键 `brand_moment_played`，播完才落盘；中途被杀则下次重播）。
  之后的冷启动 = 交接帧停 120ms → **字形滑到品牌位**（260ms）→ 名称与两张入口卡错峰（220ms，间隔 90ms）。
  App 深色时暗场从图标圆扩开盖住浅色底（否则深色用户每次冷启动先白一下）；App 浅色时图标圆原地淡出。
- 「新增账号」的欢迎页不播（`LoginFlow` 给 `WelcomeScreen` 传 `brandMoment = false`）。
- **只有本进程第一次组合欢迎页才算冷启动**（`BrandSession`）：从介绍页返回、主题切换时重新组合，
  直接画终态 —— 否则每次返回都会再闪一下启动图标。
- 动效档位：关闭档直接终态；减弱档时间表压缩到 60%、入口卡升起 24→12dp；交接帧尺寸不缩。
- App 深色主题：不画亮场层，揭示那一步跳过；交接帧是浅色时暗场仍从图标圆扩张。
- **文字不做 opacity 淡入**：名称 / 标语 / 卡片内容恒为 100% 不透明，淡入的是同色遮罩；卡片阴影单独一层淡入。
  字不发虚，也不会被对比度检查误判成「半透明字压白底」。

### 2.4 主题切换的圆形揭示

`LoginThemeReveal` 包住 `LoginFlow`：主题档位变化且解析后的深浅**真的变了**时，旧主题铺底、新主题按圆
（圆心 = 主题开关中心）揭示，整段 700ms。**可打断**：连点时圆往回收 / 继续扩，而不是「落定再重开」
（第一版那样连点会闪）。只在欢迎页生效 —— 揭示期间要把内容组合两份，别的页面有副作用；
其余页面退回整树即时换色。关闭档不揭示。

## 3. 各屏

骨架统一：`LoginTopBar`（返回 + 标题 + 主题开关）+ 可滚动内容区 + 底部动作条（两按钮等宽并排，
次按钮描边在左、主按钮填充在右；只有主操作时整宽）。步骤卡是 `SemanticCard`：白面 + Card 阴影 + 左侧 3dp 语义色细条。

| 屏 | 要点 |
|---|---|
| 欢迎页 | 字形居中在上（`BrandLaunch` 画）+ 名称 / 标语 + 两张入口卡（语义牌 + 名称 + 箭头）；主题开关右上 |
| 授权登录介绍页 | 4 张步骤卡（蓝 / 橙 + 要点 / 蓝 / 绿）；第 2 张卡内：`口令验证长这样` + GitHub 图标按钮 + 6 个数字格 + 三行说明 |
| 密钥登录介绍页 | 4 张步骤卡（蓝 / 紫 + 要点 / 蓝 / 绿 + 要点）；第 2 张卡内：`勾选这些权限即可` + 八项权限清单逐个打勾 |
| 设备码等待页 | 等待字形 → `在 GitHub 输入此设备码` → 设备码卡（8 个字符格，整卡可点复制）→ 已复制 / 过期说明；底部 `返回上一页` / `重新打开授权页` |
| 换取令牌 | 等待字形 + 文案，无动作 |
| 密钥填写页 | 说明 → 输入卡（标签 + 显示 / 隐藏 + 遮蔽输入）→ 错误行 → 入口卡（去网页端生成密钥）→ 说明卡；底部 `登录`；校验中是 97% 覆盖层 |
| 失败页 | 居中 Float 卡（危险语义牌 → 标题 → 原因 → 分隔线 → hint）；底部 `返回` / 重试 |
| 文档弹层 | `ModalBottomSheet`：GitHub 标记 + 标题 + 来源；五节；底部 `打开 GitHub 原文` |

**等待态不用 Material 转圈**：统一成 `WaitingGlyph`（30% 描边的分支字形 + 沿「主线 → 曲线」循环走的光点，1.6s）。
它是信息性动画，不随动效档位关闭。

**切换器外面垫一层随主题走的画布底色**（`LoginFlow` 与 `AccountsScreen` 各一处）：同级切换走 fade-through，
中间有意留一段空白，那一刻露出的是这一层而不是窗口底色 —— 窗口底色由 manifest 主题决定、不跟 App 主题走，
深色下会闪白。闪白本身是真机上看到的；**成因（露出的是窗口底色）是按切换器的 fade-through 推的，
没在真机上直接看到是哪一层**，待复验。

## 4. 权限核对

### 4.1 为什么

登录成功只说明「令牌有效」，不说明「权限给全了」：

- 授权登录：换令牌的响应里本来就带 `scope`（已授予的范围），而它此前只被解析、没人读；
- 密钥登录：经典密钥的权限是用户在网页端自己勾的（App 只是预填八项），漏勾很常见。

缺了权限 App 不会立刻报错 —— 用户要等到用那个功能才撞上 403 / 404。原有的 `scopeVerdict` 只认 `repo`，
且只在仓库列表的失败卡上懒探测。

### 4.2 判定（`ScopeCheck.kt`，纯函数）

- **必需 4 项**：`repo` / `read:user` / `read:org` / `notifications`（最初申请的四项，缺了主界面直接少一块）；
  其余 4 项（`user` / `read:project` / `delete_repo` / `workflow`）为可选，各自只对应一个功能。
- **拿不到 ≠ 没权限**：`granted` 为 `null` / 空串（细粒度密钥不报 `x-oauth-scopes` 头、探测失败、响应里没有 `scope`）
  一律判成「无法核对」，绝不判成缺失。
- **逐项精确匹配**：`public_repo` 不算 `repo`（与 `scopeVerdict` 同一条教训）。
- **覆盖关系**：`user` 覆盖 `read:user`、`admin:org` / `write:org` 覆盖 `read:org`、`project` 覆盖 `read:project`、
  `repo` 覆盖 `notifications`。GitHub 发令牌时会把**被其它 scope 隐含**的那些归一掉（文档「Normalized scopes」：
  请求 `user,gist,user:email` 得到的令牌只有 `user` 与 `gist`）—— 真机上第一版按字面逐项比，
  把「八项都申请了」的授权登录误判成缺 `read:user`。
- `scopeVerdict` 不改：它服务于仓库失败卡。

### 4.3 取「已授予」的事实

- 授权登录：会话 JSON 的 `token.scope`（**零额外请求**）。
- 密钥登录：`RustBridge.oauthScopes(host, token)` 读 `x-oauth-scopes` 头。

### 4.4 流程

两条路径登录成功后都先过一遍 `checkLoginScopes`：

- 缺必需项 → `LoginState.ScopeGate(sessionJson, viaKey, check)`，**会话尚未落库**；
  `继续使用` 才落库进主界面，`重新授权`（OAuth 重新发起设备流）/ `更换密钥`（PAT 回填写页），返回 = 丢弃这份会话。
- 只缺可选项 / 齐全 / 拿不到 → 照旧进 `LoggedIn`。

### 4.5 两张屏

- **拦截页**（`ScopeGateScreen`）：摘要卡（danger 细条，`有 %1$d 项必需权限没有授予`）+ 八项清单（已授予 / 缺失 / 无法核对）
  + `继续使用也可以，只是相关功能会不可用。`；底部 `继续使用` / 主按钮。
- **账号子页**（`AccountScopesScreen`）：账号抽屉里新增一行 `已授予的权限`；进页现查一次 `x-oauth-scopes`；
  摘要卡按状态取细条（缺必需 danger / 只缺可选 warning / 全齐 success / 拿不到中性）；底部整宽描边按钮。
- 清单与介绍页第 2 步那八行是**同一个组件**（`ScopeList`），只是状态来源不同。

### 4.6 新增文案

`login_scope_gate_title` · `login_scope_missing_required`（plurals）· `login_scope_missing_optional`（plurals）·
`login_scope_continue_note` · `action_continue_anyway` · `login_scopes_title` · `login_scopes_granted_count` ·
`login_scopes_all_granted` · `login_scopes_unknown` · `login_scopes_unknown_note` · `action_replace_key`
（`重新授权` 复用 `action_reauthorize`）。中英 + `tools/i18n/strings.tsv` 同步。

## 5. 钉子测试

| 测试 | 钉什么 |
|---|---|
| `BrandMomentTest` | 首启才播（键与读写都在）/ 关闭档直接终态 / 交接尺寸是常量 160、112 / 字形不在欢迎页内容里画 |
| `ScopeCheckTest` | 纯函数：全齐 / 缺必需 / 只缺可选 / `null` / 空串 / 大小写与空格 / `public_repo` / 与 `KEY_LOGIN_SCOPES` 同序 / 必需可选划分 |
| `ScopeScreensTest` | 两张屏共用同一个 `ScopeList`；拦截页的判定在调用方；拿不到时用「无法核对」资源 |
| `LoginIntroLayoutTest` | 原有四条**未改**：底部两按钮等宽、切换在左；副标题与脚注不渲染但资源保留；文档入口是带按压反馈的 GitHub 图标 + 就地弹层；设备码页两按钮等宽、返回在左 |
| `KeyLoginTest` | `ScopeGate` 的 depth 与两种返回目标 |
| `I18nUiTextTest` / `SystemBarInsetsTest` | 新增的五个界面文件列入「无中文」「全屏页消费系统栏内边距」清单 |
| `BranchbaseIconsInventoryTest` | 步骤图标取消后 `ContentPaste` / `OpenInBrowser` / `Password` / `Shield` 无人引用 → 按流程重新生成，清单 119 → 115 |

## 6. 已知取舍 / 待验证

- **换令牌成功后拉 `/user` 失败不再丢令牌**（2.1.6 / 552）：引擎侧 `Session.user` 可为 `null`（令牌照常交回 ——
  设备码此刻已被 GitHub 消费，丢了用户就得重走一整轮）；Kotlin 在「换取令牌」屏补全（`enrichSessionUser`，
  瞬时失败重试 3 次）再进主界面，仍补不上就带令牌进主界面（页面缺用户信息），不判成登录失败。
- **两条链路的瞬时失败（网络 / 429 / 5xx）自动重试**（2.1.6 / 552）：申请设备码、轮询、密钥校验各自处理
  （`isRetryableEngineError` / `classifyKeyVerifyFailure`）；密钥校验只有 GitHub 形状的 401 / 403 才说「密钥无效」，
  其余失败把引擎文案原样给用户，原始错误进日志。
- **交接帧尺寸 160 / 112 未在真机上量过**（按规范推出来的）。量到不同值只改那两个常量。
- **主题揭示只在欢迎页**；其余页面主题切换是整树即时换色。
- 账号子页清单卡到按钮之间约 240dp 空白：与密钥填写页 / 失败页同一套「内容顶对齐 + 动作条钉底」定式。
- 权限清单行高 30dp（原型 26dp）；`ScopeCheck` 是 public（公开状态 `ScopeGate` 的属性类型不能是 internal）。
- `login_scopes_unknown_note` 同时覆盖「细粒度密钥不报告」与「这次查询没成功」两种情况。
- 拦截页的 `重新授权` 对 OAuth 是重新发起一轮设备流（旧设备码已被消费，不能复用）。
- 主题揭示的「另一个主题」那份拷贝用显式 `ThemeMode.LIGHT / DARK`（解析后只有两种主题），
  当前主题那份始终在场、组合位置不变（`remember` 状态不丢）。
