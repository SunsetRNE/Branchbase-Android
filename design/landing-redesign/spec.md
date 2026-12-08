# 落地页重设计 · 内容规格（三方向共用）

> 只写「要说什么」，不写「长什么样」—— 长什么样在 [`directions.md`](directions.md) 的方向卡里。
> 事实来源：仓库 `README.zh.md`（权威）、`README.md`、`version.properties`、`.github/workflows/pages.yml`。

## 项目与受众

- **项目**：Branchbase —— GitHub 第三方 Android 客户端。Jetpack Compose 界面 + Rust 业务内核（OAuth / GitHub API / libgit2 / HTML 解析），经 JNI 桥接。
- **受众**：在手机上用 GitHub 的开发者；想找一个「不只是看，还能提交」的客户端的人；想并排试多个渠道的人。
- **场景**：从 GitHub 仓库 / Release 页 / 社交链接点进来，手机或桌面浏览器，第一眼要判断「这是什么、值不值得装」。
- **情感基调**：工程感、诚实、具体。不吹、不用「最强 / 革命性」这类词；靠事实本身站住。

## 用户已确认的两条（2026-12-08）

1. **不放 App 界面图**（不要真机截图、不重画界面）—— 页面靠排版、图形与数据表达。
2. **现在这版的问题**：① 只有一张卡片、没内容；② 没有记忆点。

## 核心信息（按优先级）

1. **是什么**：Android 上的第三方 GitHub 客户端；Compose 界面之下是 Rust 内核。
2. **怎么拿**：下载最新正式版 / 全部版本 / 源代码 / 文档 / 反馈问题。
3. **五个渠道、五个 applicationId**：`com.branchbase` / `.beta` / `.perf` / `.dev` / `.test`，可并排安装，数据、登录态、通知互相隔离；正式版保留 `com.branchbase`。
4. **能做什么**：登录（OAuth 设备流 / PAT，多账号）、浏览（仓库 / README / 语言 / 贡献者 / 七类搜索 / 通知）、写入（三种提交模式、libgit2 clone·pull·commit·push、PR·Issue·Release）、扩展（沉浸式翻译、断点续传下载器、图片查看器、代码编辑器、作业日志五个独立模块）、字体（内置霞鹜文楷，可导入自己的 TTF/OTF）。
5. **里面是什么**：Kotlin + Compose + Material 3 → JNI → Rust（auth / api / git / html / translate / workflow；reqwest·rustls-tls、tokio、serde）。
6. **边界与诚实说明**：只做 Android 手机 / 平板（minSdk 24），桌面 / Web / iOS 不做；安装包里只有公开 `client_id`、没有 `client_secret`，自己出包要用自己的 OAuth App（启用 Device Flow）或用 PAT 登录；文档中文优先维护、英文为译本。
7. **许可**：MIT；「Branchbase」名称与图标不在 MIT 范围内；第三方里 Sora Editor 为 LGPL-2.1、libgit2 为 GPL-2.0（附 linking exception）；与 GitHub, Inc. 无关联。

## 输出格式（三版统一）

- 单文件 HTML（CSS / JS 内联，字体走 `fonts/outfit-latin.woff2`，无 CDN，断网可开）。
- 1440 与 375 两个宽度都要成立；正文 ≥14px（移动 16px）、可点元素 ≥44×44px、对比度 ≥4.5:1。
- 英文优先 + 中文切换（`html[data-lang]` 显隐，沿用现有机制），两版文案齐。
- 链接一律指向 `releases/latest`、`releases`、仓库与 `docs/specs/`，**不写死版本号**（现有页面的规矩）。
- 三版内容一致，只换设计；不编造数据、评价、logo 墙。

## 已知约束

- 落地形态是 `site/` 里的静态页，Pages 直接发布，不引入构建步骤。
- 真实可用的视觉资产只有应用图标（`ic_launcher`，黑底圆角方块 + 白色 git-branch）与五个渠道徽标色。
- 不做「满版色块 + 巨型数字」「霓虹等宽终端皮肤」「贡献墙做头图」（用户在 App 首页重设计里明确否决过这三类）。
