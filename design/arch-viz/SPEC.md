# Branchbase 架构可视图 · 设计 spec

> 三个方向共用的唯一输入。只写「要说什么」，不写「长什么样」。

## 1. 这是什么

一张**可交互的架构图**，同时回答两个问题：

1. **现在**：Branchbase 2.0.0 的代码是怎么组织的，为什么它能稳；
2. **未来**：PLAN.md 里已经拍板的四条扩展路线落下去之后，结构会变成什么样。

不是营销页，不是开发者文档首页。它是一张**可以按的图纸**：读的人能拆开、能追踪、能对照。

## 2. 受众与场景

- **主**：项目作者 / 后续接手的 Agent / 想贡献代码的 Android 与 Rust 开发者。
- **次**：关注这个项目的人（QQ 群、Issue 里问「架构怎么样」的人）。
- **场景**：桌面浏览器（1440×900 为主），也会在手机上打开（375 宽必须可读）。
- **使用方式**：先扫一眼整体，再点开自己关心的那一块；未来部分用来对齐路线，不当作发布承诺。

## 3. 核心信息（按重要性）

1. **一条缝**：Compose 界面 ↔ 105 个 JNI 函数 ↔ Rust 内核。所有业务能力（OAuth / GitHub API / Git / HTML / 翻译 / 工作流）在 Rust 里。
2. **五个可整块拆掉的模块**：`:editor` `:translate` `:downloader` `:imageviewer` `:joblogs`，依赖方向永远是 `:app → :<module>`。
3. **一个壳，五个渠道**：同一套代码经 `variants.json` 出正式 / Beta / Perf / Dev / Test 五个独立包名。
4. **未来的四步不是往 `:app` 里加 if**：抽共享 feature 模块（轻量版）、把主题变成 `:theme-api`、把客户差异变成参数、把企业能力变成可插模块。
5. **不变的四件事**：JNI 契约、依赖方向、模块移除契约、单构建槽 + 白名单注册表。

## 4. 情感基调

精密、克制、可信。像一张被认真画过的工程图，而不是一张 SaaS 产品图。
允许一点「图纸的庄严」：细线、标注、尺寸线、留白；不允许装饰性渐变、发光、emoji 图标、假数据。

## 5. 内容分点（必须出现）

### 5.1 现状

| 层 | 内容 | 可核实的数据 |
|---|---|---|
| 界面 | Kotlin + Jetpack Compose + Material 3；首页 / 仓库 / 搜索 / 个人 / 通知 / 设置 / 决策页 / Git 工作台 | `app/` 86,469 行 Kotlin；`ui/` 76,985 行、188 个文件 |
| 独立模块 | `:editor`（Sora 0.23.6, LGPL-2.1）· `:translate`（5 种协议）· `:downloader`（前台服务 + 断点续传）· `:imageviewer` · `:joblogs` | 669 / 5,858 / 2,433 / 477 / 532 行 |
| 桥 | `RustBridge.kt` ↔ `core/src/bridge/jni.rs`；JSON 字符串；`ERROR:<CODE>:<message>` | 105 个 JNI 导出 |
| 内核 | `api` GitHub REST/GraphQL · `auth` Device Flow / PAT · `git` libgit2 · `html` 链接解析 · `translate` · `workflow` | 12,585 行 Rust：api 1,808 / auth 432 / git 4,891 / html 575 / translate 1,685 / workflow 250 / bridge 2,711 |
| 平台 | Room 2.8.4 · Coil · WebView · 前台服务 · 通知 · SAF · 预测性返回 | minSdk 24 / target 35 / compile 36 |
| 外部 | GitHub REST + GraphQL · Git 远端（libgit2 1.7.x，vendored）· 5 家 LLM 方言 · OAuth | reqwest + rustls；tokio |
| 构建 | 单构建槽 · Rust arm64 `.so` · `variants.json` 五渠道 · 4 条 workflow | Gradle 8.10.2 / Kotlin 2.3.10 / Compose BOM 2026.01.01 |

### 5.2 未来（来自 PLAN.md / BUILD-NOTES §10.6）

| 阶段 | 变化 | 结构上的含义 |
|---|---|---|
| P2 发布链路 | `publish.files` 与发布页渠道表由注册表生成 | 不改模块，接上最后一截手写 |
| P3 轻量版 | 新增 `:appLite` 壳；抽出 `:feature-browse`（浏览/搜索/README/Issue） | 第一次真正的「拆壳」 |
| P4 主题 | `:theme-api` + 资源覆盖 | 主题从 `if (theme == …)` 变成接口 |
| P5 客户参数 | 一个 `custom` edition + `config/customers/<id>.json` + `-Pcustomer=<id>` | 客户差异 = 参数，不是 flavor |
| P6 企业 | `:feature-enterprise`（MDM / SSO / 审计 / 策略 / GHES） | 有真实环境才做 |
| 已落地 | accessible profile：字体 ×1.25、高对比、关动效、48dp 触控 | 同一套 `UiProfile` 令牌 |

### 5.3 不变的四件事

- JNI 契约：105 个函数，JSON 进 JSON 出，错误带稳定码。
- 依赖方向：`:app → :<module>`，模块不 reverse 依赖 App。
- 模块移除契约：删目录 + 删 `include` + 删依赖 + 删一行 install（每一步都能照做）。
- 构建纪律：单槽排队、白名单注册表、只列真实组合。

## 6. 交互要求（三版都要有，形式各自决定）

1. **现状 / 未来** 切换，且切换时能看出「改了什么」。
2. 点一个块，看到它的**职责、数字、契约**。
3. 至少一条**追踪**：从界面到网络、或从一个模块到它的移除步骤。
4. 键盘可达（Tab / Enter / Esc），移动端可点。

## 7. 输出格式

- 单文件 HTML，1440×900 桌面优先；375 宽不横向滚。
- 断网可打开：字体用系统栈（Noto Sans/Serif CJK SC + DejaVu Sans Mono），无 CDN。
- 正文 ≥14px、标签 ≥12px、正文对比度 ≥4.5:1。
- 数据只用仓库里能核实的；未来标「计划」，不标成「已完成」。

## 8. 素材

- 唯一品牌资产：`ic_launcher.png`（黑底白线的分叉图标）—— 用作页眉标记，或把「节点 + 曲线」作为图形母题。
- 无产品截图需求：这张图讲的是代码结构，不是界面。界面只作为「层」出现。
- 不用 emoji、不用装饰插画、不用假 logo 墙。

## 9. 假设（用户没指定时）

- 输出语言：中文（代码标识保留英文）。
- 深浅：由方向决定，不强制。
- 「未来」只画 PLAN.md 里已写明的四步 + 已落地的 accessible，不发明新功能。
