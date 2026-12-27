> **中文原版（权威）**：英文 [`README.md`](README.md) 是面向外部读者的译本。
> 两版不一致时，**以本文件与 `docs/specs/` 下的中文文档为准**（中文优先维护）。
> 英文版只做「门面与上手」，不重复 `docs/specs/` 的正文。

# Branchbase

> GitHub 第三方 Android 客户端，对标官方 GitHub App 的信息架构与交互体验。

业务核心（OAuth 认证、GitHub API、Git 操作、HTML 解析）由 **Rust** 实现，经 JNI 暴露给 **Jetpack Compose** 界面层。

- **仓库**：<https://github.com/SunsetRNE/Branchbase-Android>
- **平台范围**：**只做 Android 手机 / 平板**（`minSdk 24`，即 Android 7.0+）；桌面端、Web 端、iOS 均不在计划内。
- **开发交流**：QQ 群「Branchbase开发交流」· 群号 **790735040**
  （[群链接](https://qun.qq.com/universal-share/share?ac=1&authKey=pvJE5SaHMaTeBU%2BNqt2VJBfeAGY0eLg%2BGHUTz2TDjsxe0aeS3L32m6Cg0NEnMCmg&busi_data=eyJncm91cENvZGUiOiI3OTA3MzUwNDAiLCJ0b2tlbiI6ImN4bGZ6WnBiUHVRZ0JOWFlmTVloV1R6S1o3NnIyV212RExzeTdtdUs4TVdqamVaNjR0V2xDRGJvNkI1N1RvV3ciLCJ1aW4iOiIxNTM5MDA3NDYwIn0%3D&data=U0Umjl8BD3SwVhcezyilAhDNcA1MUL3HSJAq3dI4hCfZywecQmAbK4yqvgp-3FkggT-Sq4hqJivTho3p4TrhEQ&svctype=4&tempid=h5_group_info)
  里的 `authKey` 会过期，过期后按**群号搜索**加入即可）

## ⚠️ 先看这一条：截至 v2.3.2，这仍是一个半成品

**整个项目仍有大量不足**，整体属于「草台班子」式的半成品：大量细节要靠日常使用的经验反馈、
各类机型的数据收集才能补齐。**希望各位使用者积极反馈细节问题**。

已知的下一步计划：

1. **本地化翻译**：首个版本「翻车」后进度停滞，正在寻找合适的处理方案与细节调整。
2. **工作台侧轨的玻璃化与可用性降级**：玻璃渲染绘制在部分机型上不可用，怎么处理这个降级，
   开发者仍在认真考虑 —— 静默抛错、日志可视，还是在低版本机型上锁掉功能？**目前未决定**。
3. **编辑器更新**：现有编辑器功能过于缺少，正在考虑自写一套引擎
   （旧引擎考虑抛弃，相关 API 一并移除）。
4. **交互与 UI 细节**：开发者仍在认真打磨一些交互逻辑、互斥关系与 UI 细节；
   如有更好的建议，欢迎提 [Issue](https://github.com/SunsetRNE/Branchbase-Android/issues) 或 PR。

## 🐞 已知未修问题（临时记录）

> 2026-12-27 起临时记在这里：每条只写「问题与现象」，修掉一条就删一条。
> 根因没查实之前不写修法；逐版的排查过程在 [`docs/specs/VERSION-NOTES.md`](docs/specs/VERSION-NOTES.md)。

### 文件页 · 编辑器

1. **副栏那一行太高，行高要砍掉一半**（2026-12-27，用户在截图上标注）。
   位置：`FileEditorStatusBar`（`app/src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt`）——
   文件名 / 行 / 列 / 编码 / 换行符 / 自动换行那一行，上下内边距各 4.dp、文字 12.sp。
2. **副栏的「行」「列」数据不准**（2026-12-27，用户报告；具体是哪种情况不准，还没说清）。
   线索（未查实）：读数来自编辑框的光标位置（`EditorController.cursorLine` / `cursorColumn`）；
   Markdown 预览态下编辑框是隐藏且只读的（`alpha(0f)` + `readOnly`），副栏照旧显示它的光标位置，不跟着屏幕上看到的内容走。

## 📥 下载与安装

| 通道 | 包名 | 签名 | 从哪拿 |
|---|---|---|---|
| **正式版** | `com.branchbase` | 正式钥匙 | [Releases](https://github.com/SunsetRNE/Branchbase-Android/releases)（非 Pre-release），附签名校验文件与源码包 |
| **Beta 测试版** | `com.branchbase.beta` | 统一 beta 钥匙 | 同上，标着 **Pre-release** 的那些；push 到 `main` 自动构建 |
| **Perf 性能版** | `com.branchbase.perf` | 统一 beta 钥匙 | 与 Beta 同一个 Pre-release；非 debuggable，评性能用它 |
| **Dev 开发版** | `com.branchbase.dev` | 统一 beta 钥匙 | 同上 |
| **Test 测试版** | `com.branchbase.test` | 统一 beta 钥匙 | 同上 |

> **全面测试矩阵（2026-11-24 起）：五个渠道、五个独立包名，可并排安装** —— 数据、登录态、通知互相隔离，
> 不必为了试一个渠道先卸载另一个。正式版保留 `com.branchbase`，是为了不让已装稳定版的用户「换成一个新应用」。
>
> ⚠️ 1.4.9 及更早的 Beta 沿用 `com.branchbase`；从本版起 Beta 是 `com.branchbase.beta`，
> 与旧 Beta 是两个应用 —— 旧的不会被覆盖，可自行卸载。
>
> APK 命名分别带 `-debug`（Beta）/ `-perfBeta` / `-dev` / `-test` 后缀；标签分别是
> `Branchbase beta` / `Branchbase perf` / `Branchbase dev` / `Branchbase test`。

- 产物形如 `Branchbase-<工程版本>-<年月日-时分>-<七位哈希>.apk`（调试包多一个 `-debug` 后缀）。
- 安装后在欢迎页二选一登录：**OAuth 授权**（新设备首次要过一次口令 / 设备验证）或**访问密钥 PAT**。
- **自己编译的人注意**：OAuth 走 GitHub **Device Flow**，安装包里只有公开的 `client_id`、
  **没有 `client_secret`**；自己出包需要在**自己的 GitHub OAuth App** 里启用 Device Flow。
  只用 PAT 登录则不需要 OAuth App。

## 🚀 快速上手

- **登录**：欢迎页两个入口 —— OAuth（Device Flow：网页输入 8 位设备码）或 PAT（`GET /user` 先校验再落库，可一键跳网页端并预填所需权限）。
- **看代码**：仓库列表 → 详情 → README / 语言统计 / 贡献者；正文里的链接按站内路由跳转，站外的交给浏览器。
- **提交**：三种模式（单文件 / 多文件 / 本地仓库）—— 代码页与文件页的 **Git 悬浮球只在「本地仓库（Git）」模式出现**
  （另外两种直接调远端 API、本地没有工作树）。
- **同步分支**：仓库页底部 `⋮` 气泡 → 分支同步（服务端合并，入口只在有写权限时出现）。
- **下载附件**：发布页的附件走应用内下载（前台服务 + 通知进度 + 断点续传），完成后可直接安装 / 打开 / 分享。
- **翻译**：设置 → 沉浸式翻译 → 打开总开关，正文页出现悬浮球（原文 + 译文对照）。
  判定引擎会跳过「本来就是目标文字」的段落（含译文与原文一致的情形），中英混排只翻需要翻的片段
  （按「片段 → 译文」对照展示；可在设置里切成整段翻 / 混排不翻）。
- **导出日志**：设置 → 日志 → 导出（打包 zip 到 `Download/Branchbase`）—— 提 Issue 时带上它最有用。
- **换字体**：设置 → 语言 → 字体卡（系统默认 / 霞鹜文楷屏幕阅读版）。点一下即生效，不用重启；
  README / Issue / PR / 发布说明的正文一起换，代码块与差异区仍用系统等宽字体。
- **返回键**：已登录时顶层「再按一次退出」，页面内逐层关闭自己（与左上角返回箭头**同一条路径**）。

## ✨ 功能一览

| 功能 | 一句话 | 细节 |
|---|---|---|
| 登录与账号 | OAuth + PAT 两种方式；多账号管理与状态检查 | [`features-design.md`](docs/specs/features-design.md) §1 |
| 个人主页 | 概览 / 仓库 / 动态 + 软件包 · 项目 · 设置（星标在主界面「仓库」Tab 的来源切换槽里） | §2 |
| 首页 | 大标题 + 整行搜索 / 待处理（三路条目：通知 · 待我审查的 PR · 分配给我的议题，合并按时间倒序取前 3 条，其余收成一行「还有 N 个…」；四态：加载中 / 空 / 取数失败 / 有内容，默认折叠成 44dp 一行摘要（空态即一句「都处理完了」），失败态强制展开并可原地重试） / 进行中 / 我的工作（待我审查的 PR · 分配给我的议题 · 我的仓库） / 本机（本地仓库） / 常用仓库（清单行；长按标题自定义置顶：候选＝自有 · 协作 · 组织与团队仓库，顺序即点选先后，仅存本地、按账号隔离；没置顶时显示最近星标的 5 个，私有 / 复刻带徽标） | [`features-design.md`](docs/specs/features-design.md) §9 |
| 仓库浏览 | 列表 / 详情 / README 渲染 / 语言 / 贡献者 / 分支同步 | §3 |
| 搜索 | 七类搜索；结果可点进站内；**按账号隔离**缓存 | §4 |
| 提交与本地仓库 | 三种提交模式；libgit2 浅 clone / pull / commit / push | §5、[`local-git-engine-design.md`](docs/specs/local-git-engine-design.md) |
| 决策页面 | 分叉 / 撤销 / 上游 / 回退 / 删除警告 / 敏感信息 … | [`decision-pages-design.md`](docs/specs/decision-pages-design.md) |
| 沉浸式翻译（`:translate`） | 正文页对照翻译；判定引擎跳过已一致的段落、只翻混排里需要翻的片段 | [`modules-design.md`](docs/specs/modules-design.md) §1 |
| 内建下载（`:downloader`） | 前台服务保活 + 通知进度 + 断点续传 | §2 |
| 图片查看器（`:imageviewer`） | 点图放大：缩放 / 拖动 / 下拉关闭 | §3 |
| 代码编辑器（`:editor`） | 文件页**编辑态**：等宽 + 行号 + 无边框 | §4 |
| 作业日志（`:joblogs`） | 分组切段 + 两段式缓存 | §5 |
| 正文字体 | 内置霞鹜文楷屏幕阅读版（v1.530，SIL OFL 1.1）：设置 → 语言 切换，**界面与正文同时生效**（代码块仍等宽）。**默认关闭**（尊重用户的选择权）；需要「默认就是文楷」的验证包时，用工作流把 `default_font` 指定为 `wenkai` 编译即可。也支持**导入自己的 TTF/OTF 或 `.zip` 分发包**（最多 5 个，先静态校验再预览确认；格式规范见 [权威声明](docs/specs/font-formats-and-packages.md)） | [`BUILD-NOTES.md`](docs/specs/BUILD-NOTES.md) §10.8 / §10.9 |

## 🗺️ 版本规划

方向，不是发布承诺。细节以 [`BUILD-NOTES.md`](docs/specs/BUILD-NOTES.md) §10.6 为准。

- **标准**：当前版本，保持默认。
- **企业**：同壳 + 企业模块（受管配置 / 审计 / 策略 / SSO）；是独立包名与模块组合，
  **不是** GitHub Enterprise 订阅，等有真实客户/环境再做。
- **最小轻量**：以可访问为准，去掉编辑器 / 下载 / Git / 翻译等重功能；独立 `:appLite` 壳，
  复用浏览 / 搜索 / README。第一刀是可选构建的 accessible UI profile（构建期字体缩放，
  默认构建不变）。
- **自定义功能扩展**：按客户生成功能开关与 UI 参数（`-Pcustomer=...`），不是“一个客户一个 flavor”。
- **UI 主题**：主题模块 / 资源覆盖；运行时切换保留，只有需要独立 APK 的品牌才拆主题变体。

变体注册表（`tools/build/variants.json`）只列真实组合，避免矩阵乘爆；以后加 edition 不改发版 workflow。

## 🧱 技术栈与结构

| 层 | 技术 |
|----|------|
| UI | Kotlin + Jetpack Compose + Material 3 |
| 业务核心 | Rust（`branchbase-core`，JNI 桥接） |
| Git | libgit2（clone / pull / commit / push） |
| 网络 | reqwest（rustls-tls） |
| 异步 | tokio |
| 序列化 | serde / serde_json |

| 目录 | 是什么 |
|---|---|
| `app/` | Android 应用层（Compose UI + `core/RustBridge`） |
| `core/` | Rust 业务核心（cdylib → `libbranchbase_core.so`）：`models` / `auth` / `api` / `bridge` / `git` / `translate` / `html` / `workflow` |
| `translate/` `downloader/` `imageviewer/` `editor/` `joblogs/` | 五个**独立模块**（可整体换掉，依赖方向一律 `:app → :<module>`） |
| `docs/` | 设计文档（**结论类，入库**）：收纳规则 + `specs/` |
| `design/` | 原型草图（HTML/CSS/JS，**2026-11-24 起入库**、逐步补全；DSH 侧边栏「原型预览」可打开） |
| `review/` | 审计与评审件（契约审计 / 文档体检 / 排查记录，**2026-11-24 起入库**、逐步补全） |
| `tools/` | 环境 / 构建 / 帧率取数脚本（`tools/env`、`tools/build`、`tools/perf`） |
| `.github/workflows/` | CI/CD：Beta / 正式版 / core 编译检查 三条流水线 |
| `version.properties` | 工程版本号（手动维护；逐版说明见 `docs/specs/VERSION-NOTES.md`） |

## 🔧 构建（开发者）

环境：JDK 17+ · Android SDK（compileSdk 35）· Rust 工具链。

```bash
./setup_android_env.sh            # ARM64 环境一键准备（判定 → 准备 → 持久化，脚本解耦）
./gradlew assembleStandardDebug    # APK（版本号尾部附加 -Beta）
cd core && cargo build --release  # 生成 libbranchbase_core.so
```

单测：`./gradlew :app:testStandardDebugUnitTest :translate:testDebugUnitTest` · `cd core && cargo test`。

> 容器 / proot 环境先 `source tools/env/env.rc`（其中导出了 UTF-8 locale —— JVM 的文件名编码取自 locale，
> 非 UTF-8 时**中文命名的测试方法会编译失败**，见 [`BUILD-NOTES.md`](docs/specs/BUILD-NOTES.md)）。
> CI 三步骤流水线、AGP 9 的坑、Rust ↔ Kotlin 的 JNI 契约、版本号命名体系都在那份笔记里。

## 📚 文档

**结论类文档在 `docs/`（入库、权威）；原型草图在 `design/`、审计件在 `review/`（2026-11-24 起也入库，逐步补全）。**
唯一的**文档索引与收纳规则**在 [`docs/README.md`](docs/README.md) —— 新增文档只登记那一处，别在别处再列一份。

- 想**用**这个 App → 本文件 + [`features-design.md`](docs/specs/features-design.md)；
- 想**改**某块实现 → 先读 [`docs/README.md`](docs/README.md)（按角色 / 主题找）；
- 想**动设计** → `design/<原型名>/` 是可点草图，它的说明与落实方案入库在 [`docs/specs/prototypes/`](docs/specs/prototypes/)；
- 想查**某一版改了什么、为什么** → [`docs/specs/VERSION-NOTES.md`](docs/specs/VERSION-NOTES.md)；
- 想**改界面文案 / 参与翻译** → 语料在独立仓库 [**SunsetRNE/Branchbase-i18n**](https://github.com/SunsetRNE/Branchbase-i18n)：
  法 / 西 / 俄 / 阿 / 日 / 韩 / 印尼 / 繁体 8 种语言目前都是**机器翻译初稿**，术语与语感由母语者定夺；
  用它的 `tools/sync.py` 把语料落到本仓库的 `res/values-*/`，设置 → 外观 → 语言里就会多出这些选项。

## 💬 反馈与交流

- **Bug / 功能建议**：[提 Issue](https://github.com/SunsetRNE/Branchbase-Android/issues)
  （附上机型、系统版本、复现步骤与截图；**设置 → 日志 → 导出**的 zip 最有用）。
- **开发交流**：QQ 群「Branchbase开发交流」· 群号 **[790735040](https://qun.qq.com/universal-share/share?ac=1&authKey=yo4wme1K282KJ5pjKPoEOH%2BwvUnqXBXZmrmk0UM7EqCR5mNXx2wfobua8yRHfqt6&busi_data=eyJncm91cENvZGUiOiI3OTA3MzUwNDAiLCJ0b2tlbiI6Im5hclpJZTQ5TlhQNEtZUTEycmpRY2xKY0hYb1lES04vUXVGaEpQT3ovdk9teERSVXF4WEVEZys0UzhoVDBmQS8iLCJ1aW4iOiIxNTM5MDA3NDYwIn0%3D&data=jFk2wCMkvso0aQvYHaqQR7Pb8PeAQ1cHA6-i8NUi68a4xWwqeK7-kYtQlO1m8bgfKPsRptrjvWFmSkEW86ybBQ&svctype=4&tempid=h5_group_info)**。
- **平台范围**：只做 Android 手机 / 平板，其他端（桌面 / Web / iOS）不做。

## 📄 许可证

本项目以 **MIT** 发布 —— 全文见 [`LICENSE`](LICENSE)（`Copyright (c) 2026 SunsetRNE`）。
你可以自由使用、修改、分发（含商用），只需保留版权与许可声明。

**第三方内容单独声明**：非本项目自研的内容（vendored 文件与构建依赖）**允许**随仓库分发，
但**必须**在 [`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md) 里单独声明，并写清来源于哪个仓库。
其中一处**不是 MIT**，看代码或许可证前先读那一条：

| 组件 | 许可证 | 上游 |
|---|---|---|
| **libgit2**（clone / pull / push 的 C 库，随 `git2` crate vendored 编译） | GPL-2.0（附 LINKING EXCEPTION） | [libgit2/libgit2](https://github.com/libgit2/libgit2) |

它的当前用法（未修改 + 动态链接）、合规依据与「换用法时要重新判什么」都写在
[`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md) §2.1；新增第三方内容时按那份文档 §三 的
维护规则同步加行。

> 关于「Branchbase」这个名字与图标：名称与图标是本项目的标识，**不在 MIT 授权范围内**
> （MIT 覆盖的是代码与随仓库分发的文档）；fork 后请换成你自己的名称与图标，
> 以免与官方构建混淆 —— 官方 Beta/正式包带签名校验（设置 → 关于 可核对）。

