# Branchbase 后续计划（唯一入口）

> **最后更新**：2026-12-07 · `main` 到 **477** · 正式版 [`v2.0.2`](https://github.com/SunsetRNE/Branchbase-Android/releases/tag/v2.0.2)（已发布，latest，8 附件）
> **当前状态**：**已解除「暂缓」**。382–422 已全部落在 `main` 并通过 CI / Beta；M2 418 完成
> `v2.0.1` 的签收归档（已验 / 未验见 `docs/specs/VERSION-NOTES.md` §二 ⓬）；426 落地 Phase 2
> （`publish` 附件清单与发布页渠道表读 `tools/build/variants.json`）；427–433 是应用监控、OAuth
> 热修与认证 scope 补齐；434 出 `:feature-browse` 抽取规格（`docs/specs/feature-browse-extraction.md`），
> 回答本文 §五.3 / §五.5 两个未决问题；**435 落地 B1（`:theme-api` 纯令牌 745 行）**、
> **436 落地 B2a（`:ui-kit` 图标清单 + 5 个零耦合组件，4,008 行）**、
> **443 落地 B2b（阴影对 + `CardSurface` / `DrawerOptionRow`，691 行）**，三批都是行为零变化；
> **444 落地 B3 的可落地子集**（新建 `:feature-browse`：外跳守卫 19 行 + 面包屑纯函数 109 行 +
> §4.1 的四组接口）；**445 补完 B3 余下**（D6 三件事已裁决：模块只返回 key、壳映射成 `R`；
> core 收口函数搬进新模块 `:core-json`；`RepoDeepLink` / `RepoPage` 拆出搬进模块）——
> `SearchQuery` / `SearchType` / `SearchTarget` / `RepositoryModels` 全部进 `:feature-browse`，
> `:app` 侧只留同名薄封装与扩展属性（调用点零改）；
> **437 / 438 / 439 / 440 是四单构建提速**（交接清单改推导、`r8-floor` 与 `rust` 门禁改条件触发、
> `dev` / `trial` 编译腿改只读缓存、本地快循环、perfBeta 抬内存、Beta 两段式发布、
> `package-perf` 只读缓存、规格 §4.3 模块 ABI 口径）；**441 / 442 是登录引导重构与其真机修复八处**。
> `versionName` **2.0.2**、`versionCode` **477**（排单 + 收编 + 卫生 + 冷启动 A–D + 搜索预填 + 475 复验三修 + 首页重设计）；正式版 `v2.0.2` 已由 `build-release.yml` 发布
> （tag `v2.0.2`，8 附件）。**446 落地 B4a**（`MarkdownBody` 纯渲染搬进 `:feature-browse`，
> 模块挂 compose 编译器插件 + `:theme-api` / `:ui-kit` 依赖，两处文案改走 `LocalBrowseStrings`）。
> **B4 由用户裁决拆成三单**：B4a = 446 + 447 修复（已落地）、**B4b = 448（已落地：`ReadmeWebView` 能力注入 +
> 首次定义 `BrowseEnhancements` / `TranslateHost` / `ImageHost` / `BrowseServices` / `BrowseFonts` / `BrowseFontPick`，
> 9 类能力全部改注入）**、**B4c 由用户裁决拆成 B4c1 / B4c2**：**B4c1 = 452（已落地：读设置的 3 个组件 +
> `Motion.kt` / `MotionLevel.kt` 搬进 `:ui-kit`，附 `MotionSettings` 注入接口）**、**B4c2 = 453（已落地：
> `Theme.kt` / `ThemeMode` / `ThemeRuntime` 搬进 `:ui-kit`，附 `ThemeSettings` / `ThemeFonts` 两个注入接口 +
> `Typography.withFamily` 函数级拆出；`LocalBrowseStrings` 的 provide 挑到 `:app` 根）**。
> **454 落地 B5a**（Issue 详情只读内容搬进 `:feature-browse`：数据 + 可空写回调 + 两个插槽，
> 取数与写链路留 `:app`）；**455 落地 B5b**（PR / 提交详情只读内容搬进 `:feature-browse`：数据 +
> 可空写回调 + 正文插槽，取数 / 分页 / 合并子页 / 本地仓库探测留 `:app`，四个共用件定了归属）。
> **B5 由本会话按用户授权自行拆成 B5a / B5b / B5c**：B5a = 454（Issue 详情）、B5b = 455（PR / 提交详情）、
> **456 落地 B5c**（两个目标页的 62 个独占字符串搬进 `:feature-browse` 的 `res`：键分成共享 / 独占两族，
> 独占键由模块读自己的 `R`、共享键仍由壳映射；模块读文案的唯一入口收成 `browseText`）。
> **B5 三单全部落地**。
> **B6 由本会话按用户授权自行拆成 B6a–B6e**：**457 落地 B6a**（仓库概览页只读内容搬进 `:feature-browse`：
> `OverviewView` 数据 + 可空 `OverviewActions` + `readme` / `avatar` 两个插槽，取数与 README 持有者留 `:app`；
> 14 个独占键搬进模块 `res`、4 个共享键进 `BrowseTextKey`；模块第一次有复数读法 `BrowsePluralKey`）。
> **458 落地 B6b**（仓库列表页的行 / 卡级只读渲染搬进 `:feature-browse`：新文件 `ListRows.kt` +
> `RelativeTime.kt`；`ListPaging.kt` / `DetailScaffold.kt` / `RepoAccessKind.kt` 三个整文件；
> 八个取数页与失败卡留在 `:app`；4 个独占键搬进模块 `res`、7 个共享键 + 3 个复数键进两族键）。
> **459 落地 B6c**（搜索页只读内容搬进 `:feature-browse`：新文件 `SearchRows.kt` + `SearchOptionsContent.kt`；
> 取数容器 / 选项落盘 / 保留状态留 `:app`；46 个独占键搬进模块 `res`、5 个共享键进 `BrowseTextKey`）。
> **460 落地 B6d**（首页 / 常用仓库页只读内容搬进 `:feature-browse`：新文件 `FrequentRepoRows.kt` +
> `HomeRows.kt` + `TodoState.kt` 整文件；`HomeScreen.kt` 1,167 → 984 行、`FrequentReposScreen.kt` 565 → 226 行
> 只剩取数与页面骨架；13 个独占键搬进模块 `res`（各 126 → 139 条）、2 个共享键进 `BrowseTextKey`；
> 没有独占复数键）。
> **461 落地 B6e**（文件查看器的四个只读块搬进 `:feature-browse`：新文件 `FileViewerReadOnly.kt` ——
> 结果条 / 行号锚点解析 / 只读正文 / 顶栏；`FileViewerScreen` 整页本体留 `:app`（1,530 → 1,419 行）；
> 1 个共享键 `action_edit` 进 `BrowseTextKey`、**没有独占键**）。**B6 五单到此全部落地**。
> **B7 由本会话按授权自行拆成 B7a–B7c**：**462 落地 B7a**（模块不再向壳要它自己已经有的东西 + 模块内删重复：
> 三个内容页的 `relativeTime` 形参删掉、`ResultCountBar` 的语义色与结果单位改由模块按类型自己算、
> `SearchRows` / `SearchOptionsContent` 里抄的第二份语言色与计数格式化删掉；2 个结果单位键转独占）；
> **463 落地 B7b**（`ui/theme/morph/` 6 文件 / 1,576 行逐字节搬进 `:ui-kit`，B6c 接的 `toggleIcon` 插槽收回；
> `:app` 1669 → 1617、`:ui-kit` 12 → 64）；
> **464 落地 B7c**（`:ui-kit` → `com.branchbase.uikit*`、`:theme-api` → 扁平 `com.branchbase.theme`：
> 42 个文件搬目录、547 条 import 按符号改写、40 条同包解析消失后补的 import、baseline profile 6 条、
> 21 颗路径钉子、先给 `ThemeConvergenceTest` 补存在性断言）。**B7 三单到此全部落地**。
> **466 落地清理**：删掉 §4.1 的零调用方接口（`BrowseContracts` 整文件 / 5 个公开类型；`:app` 零改动）。
> 465 被并发会话的底栏统一占走，本单按「撞号取更大的」取 **466**。
> **467–470 是热修与发版**：467 正文页鉴权委派自我递归（`ReadmeShell` 的 `StackOverflowError`，限定名 + 行为钉子）、
> 468 Git TLS 初始化三态（`CertStoreState` + libgit2 原文 + E36 显式回退；`Passthrough` 放行缺口未改）、
> 469 `v2.0.2` 发版准备、470 正式包真机复验（TLS callback-only、clone / push、README 无闪退）。
> **471 排单同步 / 472 材料收编 / 473 卫生修账 / 474 冷启动 A、B / 475 冷启动 C、D + 搜索预填 /
> 476 475 真机复验后的三处修复（「待我审查」改搜 PR / 失败不再冒充空态 / 搜索条进空搜索页）**；
> **477 首页重设计已落地**；**下一单从 478 起**：`:core-api` 第一批（引擎 / 会话 / 凭据 / 账户），
> 之后才谈 `:appLite` 壳（插件化双路是长期方向，见 §五.8；lite 前置见 BACKLOG task-7）。
> 449 插了一单登录引导真机修复二；450 空号（并发会话的 451 先落地，版本码只涨不退）。
> **给后续 Agent**：先读这份文件。计划只写在这里，细节用文末指针跳转，不要在别处再拆一份计划。

---

## 一、现在到哪了

`main` 上 382–449 全部已实现并推送；423（M2 418）改签收文档与版本号，424 切 `versionName` 2.0.1 /
`versionCode` 424，425 回填发布记录，426 把 `publish` 链路接进变体注册表，427–433 是应用监控与
OAuth / scope 热修，434 出 `:feature-browse` 抽取规格（无 Kotlin / Rust 源码变化），
**435 落地 B1（`:theme-api` 745 行）、436 落地 B2a（`:ui-kit` 4,008 行）、443 落地 B2b（阴影对 +
`CardSurface` / `DrawerOptionRow` 691 行），三批行为零变化；444 建 `:feature-browse` 骨架，
445 补完 B3 余下（新建 `:core-json`；模型层字符串改 key、壳映射成 `R`），行为零变化；
**446 落地 B4a（`MarkdownBody` 纯渲染搬进 `:feature-browse`，模块挂 compose 插件与 `:theme-api` / `:ui-kit` 依赖）**；
437–440 是四单构建提速（无 Kotlin / 资源 / Gradle 构建输入改动）**。
**441 / 442 是登录引导重构（方向「暗场点亮」+ 权限核对）与其真机修复八处**（规格
`docs/specs/login-onboarding-design.md`）。
正式版已从 `v2.0.0`（381）升到 **`v2.0.1`**（latest，8 附件）。

| 阶段 | 版本 | 内容 | 状态 |
|---|---|---|---|
| accessible / 字体 / 图标 | 382–389 | accessible UI profile、内置文楷与导入、`iconTap` 48dp | 已在 main |
| 动效与返回 | 391–392 | 动效三档 + 预测性返回 | 已在 main |
| 安全 M0 | 393–400 | 证书链、Device Flow、Keystore、日志脱敏、WebView 隔离 | 已在 main |
| 工程基线 | 401–407 | 多账号单一真源、Git 收口、玻璃底栏、IME、R8 / baseline profile | 已在 main |
| M2 业务补齐 | 408–415 | 搜索 / 分页 / PR 详情、编辑器、Actions、路由与草稿、冷启、缓存、重组与后台唤醒 | 已在 main |
| M3 收口 | 416–417 | 浮层层级 / 隐藏 Tab 隔离（421）、动效残留 / 大字体 / 深色 / 语言（422） | 已在 main |
| `v2.0.1` 签收 | 418（真实 423） | 382–422 真机签收表、回写本文件、解除 `:appLite` / `:theme-api` 冻结 | 已完成（有未验项，见 §二.1） |
| `v2.0.1` 发版 | 424 | `versionName` 2.0.1 / `versionCode` 424；release 签名，8 附件 | **已发布**（latest） |
| 发布链路 Phase 2 | 426 | `publish` 附件清单与发布页渠道表读 `tools/build/variants.json` | 已在 main |
| 应用监控 / 热修 / scope | 427–433 | 应用监控入口与面板（427、430、431）、OAuth JNI 崩溃（428）、设备流网络重试（429）、撤销 debug 续期护栏（432）、OAuth / 密钥 scope 补到 8 项（433） | 已在 main |
| lite 抽取规格 | 434 | `:feature-browse` 依赖审计、lite 能力范围、共享 UI / 资源归属、批次计划（只改文档） | 已完成（`docs/specs/feature-browse-extraction.md`） |
| lite 抽取 B1 | 435 | 新建 `:theme-api` 纯令牌模块（`Color` / `ThemePalette` / `HighContrastPalettes` / `UiProfile` / `TintRole`，745 行），`:app` 改依赖它；行为零变化 | 已完成（真机冒烟未验：无障碍桥未连接） |
| lite 抽取 B2a | 436 | 新建 `:ui-kit`：`BranchbaseIcons` 3,714 行 + `TintChip` / `TintTag` / `LoadState` / `LocalizedText`(+Compose) 294 行 = 4,008 行；`:app` 源码零改动 | 已完成（真机冒烟未验：识屏不可用） |
| 构建提速 | 437 | 发版 workflow 的 compile→package 交接清单改从 `settings.gradle.kts` 推导（补上漏掉的两个新模块）；CI 的 `r8-floor` 改「R8 输入变了才跑 + 每日定时 + 手动」；新增 `tools/build/fast-check.sh` 本地快循环；规格新增 §4.3 模块 ABI 口径 | 已完成（实测 CI 关键路径 5.2m → 3.9m；Beta 仍 10.3m，地板是 R8） |
| 构建提速二 | 438 | CI 的 `rust` 门禁改路径触发（+ 每日定时）；`dev` / `trial` 编译腿改只读缓存（`release` / `perfBeta` 保留写权限）；Beta 的 `package · perfBeta` 抬 JVM 内存（实验，实测 R8 段 4.5m → 3.9m）；三处后果写进 `BUILD-NOTES` §11.3 | 已完成（真机冒烟未验；本单无构建输入改动，本地不重打 APK） |
| 构建提速三 | 439 | Beta 两段式发布：`package` 拆成「三条渠道」+ `package-perf`（perfBeta）；`publish` 第一段先发三个渠道 + 签名，`publish-perf` 只追加 perfBeta APK；生成器加 `--only` / `--exclude`（未知 id 失败），`variants-test.sh` 钉住两段矩阵与清单 | 已完成（拿到常用包 ~9.8m → ~7.5m；最终仍 5 附件，发布页短暂 4 个；正式版 workflow 未改） |
| 构建提速四 | 440 | `package-perf` 腿改 `gradle-cache-read-only: true`，砍掉腿尾 2.2m 的 `~/.gradle` 上传（439 实测）；编译阶段缓存仍由 `compile · perfBeta` 写 | 已完成（真机冒烟未验；本单无构建输入改动，本地不重打 APK） |
| 登录引导重构 | 441 | 未登录链路整条重做（方向「暗场点亮」）：品牌时刻（首次安装完整播放 2170ms，交接帧与系统启动画面对齐）、欢迎页 / 两个介绍页 / 设备码等待 / 换取令牌 / 密钥填写 / 失败页 / 文档弹层、`WaitingGlyph` 等待态；权限核对（`checkLoginScopes` 纯函数 + `ScopeGate` 拦截页 + 账号「已授予的权限」子页，授权登录零额外请求）；新增 5 个源文件 2,030 行 + 3 个钉子测试 523 行，图标清单 119 → 115 | 已完成（真机 dev 渠道验：首次启动动画丝滑、UI 符合预期；交接帧 160 / 112 未在真机上量过） |
| 登录引导真机修复 | 442 | dev 包真机跑出的八处：遮罩 alpha 层级、scope 覆盖关系（`user`→`read:user` 等）、冷启动字形滑入、进程级冷启动判定、可打断的主题揭示（520→700ms）、切换器垫随主题走的画布底色、入口卡宽度上限顺序、终态帧浅色不再铺暗场层 | 已完成（①–⑤⑦⑧ 有真机现象；⑥ 切页闪白的成因是推断，待复验） |
| lite 抽取 B2b | 443 | 阴影对 `CardShadow.kt` / `CardShadowModifier.kt` + `CardSurface` / `DrawerOptionRow`（691 行）搬进 `:ui-kit`，行为零变化；三颗可见性钉子（`sigmaToMaskFilterRadius` 与 `DrawerOptionRow` 转 public、`LocalIsDarkTheme` 的声明搬进模块 —— 后者是 434 / 436「零耦合」审计漏掉的耦合）；两个源码扫描测试留在 `:app` 改读模块（`CardShadowSourceTest` 扫 `app` + `../ui-kit` 两个根）；`:app` 源码只删 `Theme.kt` 的一行声明 | 已完成（**改变了模块 ABI**：`:ui-kit` 新增三个公开符号；真机冒烟未验：识屏不可用） |
| lite 抽取 B3 余下（D6 裁决后） | 445 | 新建 `:core-json`（`optNonNullString` + 认码 / `engineErrorStatus`，Kotlin 包名仍是 `com.branchbase.core`，`:app` 的 507 处 import 零改）；`SearchQuery`（198 行）/ `SearchType`（49）/ `SearchTarget`（110）/ `RepositoryModels`（1,280 行）/ `RepoPage` + `RepoDeepLink` 搬进 `:feature-browse`，模型层字符串一律返回 `BrowseTextKey` / `BrowseText`，壳侧 `browse/BrowseTextShell.kt` 穷尽映射成 `R.string`；`:app` 保留同名薄封装（`friendlySearchError` / `resultCountText` / `loadMoreText` / `pullMergeHintRes` / `pullLocalResolveHintRes`）与扩展属性（`RepoPage.labelRes` / `RepoRelation.labelRes` / `CommentItem.badgeRes` / `BrowseText.resolve`），调用点零改；`EngineError.kt` 的认码改为委托 `:core-json` | 已完成（**改变了模块 ABI**：新模块 + 一批 `internal` 转 public + `EngineCodes` 转 public；行为零变化；真机冒烟未验：识屏不可用） |
| lite 抽取 B3（可落地子集） | 444 | 新建 `:feature-browse`（namespace `com.branchbase.browse`，主源集零依赖）：外跳守卫 `UriSchemeGuard`（19 行，`internal` → public）+ 面包屑纯函数 `BreadcrumbPath`（109 行，从 `RepositoryModels` 1,383 → 1,280 行函数级拆出）+ §4.1 的四组接口 `BrowseContracts`（`BrowseEngine` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator` + `CachedJson`，只有接口没有实现）；测试随代码搬（`:app` 1733 → 1718，模块 15），接线扫描留 `:app` 并改名；`:app` 源码改动 1 处（`CrumbFlow` 把 `crumb.target` 绑局部 val —— 跨模块后 Kotlin 不对别模块公开属性做智能转换） | 已完成（**改变了模块 ABI**：新模块 + `isSafeExternalUrl` 转 public；**B3 余下待裁决**：`SearchQuery` / `SearchTarget` / `RepositoryModels` 其余被 `R.string`、core 收口函数、`RepoDeepLink` 三处钉住；真机冒烟未验：识屏不可用） |
| lite 抽取 B4a | 446 + **447 修复** | `MarkdownBody`（604 行）搬进 `:feature-browse`：模块挂 compose 编译器插件 + `:theme-api` / `:ui-kit` / material3 依赖；两处文案改成读 `LocalBrowseStrings`（模块只出 key、壳映射成 `R`）；新增 `BrowseStrings` 接口 + `LocalBrowseStrings` + 2 个 key，壳侧 `browse/BrowseStringsShell.kt` 实现、根组合 `BranchbaseTheme` provide；`:app` 调用点零改动；`MarkdownBodyTest` 20 条随代码搬，`:app` 新增 `BrowseStringsWiringTest` 2 条 | 已完成（**改变了模块 ABI**：新增 `BrowseStrings` / `LocalBrowseStrings` / 2 个 key + `MarkdownBody` 全部符号；`:app` 1703 / 0 / 1、`:feature-browse` 59；**446 的提交漏暂存模块文件的两处编辑 → CI `47500646543` 编译失败、无 beta tag，447 补上**；真机冒烟未验：识屏不可用） |
| lite 抽取 B4b | 448 | `ReadmeWebView`（1,599 行）+ 正文 CSS 资产 + 7 个字体 Web 常量搬进 `:feature-browse`；**首次定义** `BrowseEnhancements` / `TranslateHost` / `TranslateBubbleSession` / `ImageHost` / `BrowseServices` / `BrowseFonts` / `BrowseFontPick`；9 类 `:app` / `:translate` / `:imageviewer` 能力全部改注入（含交接单没列的鉴权策略 `authorizationFor`）；壳 `ui/repository/ReadmeShell.kt` 薄封装 + 逐项接线，`:app` 的 5 处调用点零改动；4 个测试文件 + 1 条断言随代码搬进模块，`:app` 新增 `ReadmeShellWiringTest` 2 条 | 已完成（**改变了模块 ABI**；`:app` 1668 / 0 / 1、`:feature-browse` 96；两个包 `aapt2` 都是 448；真机冒烟未验：识屏不可用） |
| lite 抽取 B4c1 | 452 | 读设置的 3 个组件（`FloatingCard` / `CardSegments` / `CardDrawer`）与 `Motion.kt` / `MotionLevel.kt` 搬进 `:ui-kit`（5 文件 / 1,216 行，包名不变）；`rememberImeVisible` 函数级拆出到 `navigation/ImeVisibility.kt`；枚举不再带 `labelRes`（壳侧扩展属性映射）、档位落盘改注入接口 `MotionSettings`（壳 `AppMotionSettings`，`MainActivity` 先装再 `init`）；纯函数测试随代码进模块、接线钉子留 `:app` 并改名 `MotionLevelWiringTest` | 已完成（**改变了模块 ABI**：新增 `MotionSettings` + `MotionRuntime.settings`；`:app` 1669 / 0 / 1、`:ui-kit` 7 / 0 / 0；两个包 `aapt2` 都是 452；真机冒烟未验：识屏不可用） |
| 登录引导真机修复二 | 449 | 442 的 dev 包录屏逐帧解析出的三处（都在 `ui/auth/BrandMoment.kt`）：① 冷启动逆向揭示 —— `ThemeRevealHost` 首次运行时 `claimed` 已为 1（欢迎页的 `DisposableEffect` 在 apply 阶段同步认领），缺 `target == 0f && r == 1f` 的落定护栏 → 反面主题整屏铺出再缩回开关（深色冷启动是整屏白闪）；② 切主题两次闪 —— 主题已变而效果未起跑的那一帧按 r=0 画，`r == 0` 也算「揭示中」；③ 交接帧形状与圆心 —— 系统启动图标是 160dp 圆角方形（圆角≈69dp）而 App 画正圆，且头几帧内容区比屏幕高约 12dp → 圆心低 6–18px；`BrandMomentTest` +3 条钉子 | 已完成（**未改变模块 ABI**；`:app` 1671 / 0 / 1；`assembleDebug` 通过；真机冒烟未验：识屏不可用） |
| lite 抽取 B4c2 | 453 | `Theme.kt`（240 → 263）/ `ThemeMode` / `ThemeRuntime`（41 → 77）搬进 `:ui-kit`（包名不变）；`Typography.withFamily` 函数级拆出到 `theme/TypographyFamily.kt`；`ThemeMode` 不再带 `labelRes`（壳侧扩展属性映射）、档位落盘改注入接口 `ThemeSettings`（壳 `AppThemeSettings`，键 `ui.theme.mode` 不变）、原生树字体家族改注入接口 `ThemeFonts`（壳 `AppThemeFonts`）；`LocalBrowseStrings` 的 provide 从 `BranchbaseTheme` 挑到 `MainActivity` 的根；`MainActivity` 先装两个实现再 `init`；`ThemeModeTest` 随代码进模块、`:app` 新增 `ThemeWiringTest` 9 条 | 已完成（**改变了模块 ABI**：新增 `ThemeSettings` / `ThemeFonts` + `ThemeRuntime.settings` / `ThemeRuntime.fonts` + 公开扩展 `Typography.withFamily`；`:app` 1674 / 0 / 1、`:ui-kit` 12 / 0 / 0；两个包 `aapt2` 都是 453；真机冒烟未验：识屏不可用） |

### accessible profile（`-PuiProfile=accessible`）

- 构建期参数，默认 `standard`；不传时与改动前逐像素一致。
- 已接线：字体 ×1.25（根 `LocalDensity`）、高对比色板（`Light/DarkHighContrastPalette`）、
  关动效（`CoverMotion` 返回 0ms tween / 0 门控 / 0 旧页保持）、`iconTap` 48dp 命中区。
- 已做：`UiProfileTest` 5 + `UiProfileWiringTest` 3 + `CoverMotionProfileTest` 2 +
  `HighContrastPaletteTest` 3；`-PuiProfile=accessible` 的 `:app:testDebugUnitTest` 通过；
  虚拟屏 1008×1792 上走了首页 / 个人页 / 设置页，无裁切；返回键命中区实测 96×96px（48dp）。
- **未做/待验**：真机逐页看触控目标抬高后的间距；深色高对比；超长仓库名 / Issue 正文 / 弹窗标题栏；
  `LocalConfiguration.fontScale` 与 `LocalDensity` 的一致性（部分系统组件可能读前者）。
- 未进 `variants.json`，不参与发布矩阵。

### 动效档位与手感（391，417 收尾）

- 运行时三档：设置 → 主题 → 动效（`MotionLevel` / `MotionRuntime`），跟随系统 `ANIMATOR_DURATION_SCALE`；
  accessible 包恒关（三源取最严）。键 `motion_level`。
- 覆盖弹簧标准档 ζ=0.88 / 480（过冲 0.3%、~320ms），减弱档 ζ=0.95 / 800；旧页保持由解析落定时间给出。
- 连点打断 = 当帧落定；底栏槽位尺寸当帧变、栏只走 graphicsLayer；重页过渡进出都淡化。
- 417 把最后三处未接档位的动画（玻璃栏回位 / 未读角标 / 指针高光）接进 `MotionRuntime`。
- **未验**：逐帧「当帧到位」没有录屏 / 帧级对照；系统「移除动画」未单独验。
- **未做**：悬浮玻璃形态的 `layerBackdrop` 在栏重新出现那一帧仍是整页离屏绘制的第一次挂载
  （未做延迟挂载 / 预热）。

### 预测性返回（392）

- `activity-compose` 1.9.3（`PredictiveBackHandler` 的起点）+ 清单 `enableOnBackInvokedCallback`。
- 手势进度按 0.45 屏宽驱动 `PageSwitcher` 每格的 `graphicsLayer` 位移；提交先补完再 `onBack`，
  取消走 `NonCancellable` 复位；API < 34 / 关闭动效档退回当帧 `BackHandler`。
- 手势后面露出的是上一页（708 起返回缓存把上一页留在组合里；此前是壳子底色）。
- 代码与理由：[`PredictiveBack.kt`](app/src/main/java/com/branchbase/ui/navigation/PredictiveBack.kt)；
  规格：[`NAVIGATION-NOTES.md`](docs/specs/NAVIGATION-NOTES.md) §二.3。
- **未验**：Android 14+ 真机侧滑的跟手 / 取消回弹 / 提交不闪白仍未单独签收。

### 字体功能（385–388，408 改为按需下载）

- 内置霞鹜文楷屏幕阅读版（v1.530），**默认仍是系统字体**；字体包不再随 APK，首启或点「下载」时
  从 GitHub Release 取（SHA-256 校验 + 失败回落）。
- 导入：SAF + sfnt 校验 + 预览确认；上限 5 个 / 60MB / 120MB；云备份排除 `fonts/`。
- 预览二级页 + `.zip` 分发包（含 `manifest.json` / `font.ttf` / `OFL.txt`）。
- **已验**（408 及之后）：后台下载落盘、界面换字、导入字体切换、主页 / 个人 / 设置 / 语言页图标。
- **未验**：README 正文 WebView 的字体（需要可用的账号令牌与正文数据）；断网 / 下载失败回落。

---

## 二、下一步（按优先级）

### 1. 发布 / 验收（先决策，不写代码）

- [x] **`v2.0.1` 已发布**：`build-release.yml` run `47284429356`，tag `v2.0.1`（latest，8 附件）；
  release APK 17,536,968 B、perfBeta 17,536,988 B、debug 34,381,425 B。
- [x] **`v2.0.2` 已发布**（2026-12-06）：tag `v2.0.2`，8 附件；范围 425–468（B1–B7 模块化收口、
  底栏全局悬浮统一、正文页递归修复、Git TLS 三态）；正式包真机复验见
  [`VERSION-NOTES`](docs/specs/VERSION-NOTES.md) §二 2.0.2 ②。
- [ ] **冷启动手感四项**（此前只躺在本地录屏拆解里，2026-12-06 补登记）：深色冷启动白屏 ≈1.8 s /
  交接帧被品牌名遮罩 / 首页首帧右移 114 px / 假空态 0.94 s；证据与做法见本地排单 task-12 与
  `.local-plan/coldstart-20261205-2107/REPORT.md`（不入库）。
- [x] M2 418 的真机签收归档：已验项见 `docs/specs/VERSION-NOTES.md` §二 ⓬；
  未验项与原因逐条写在该条末尾，不在这里重复。
- [ ] **补量未验项**（不阻塞代码合并，但阻塞「全量签收」结论）：
  - 贡献墙 `>500ms` 冻帧 0 / P95 ≤16.6ms —— M2 门禁唯一欠项；需要可用的个人页动态数据 + 慢帧日志。
  - 通知链路（虚拟化节点数 / 多选条 / 撤销条 / CI 折叠文案）—— 当前本机 `/notifications` 拉取失败，
    疑似 PAT scope；换有 `notifications` 权限的令牌后补。
  - 动效逐帧「当帧到位」与系统「移除动画」—— 需要录屏 / 帧级对照；`ANIMATOR_DURATION_SCALE`
    属开发者选项，设备策略不允许脚本改。
  - 大字体 130%–200% —— 用户已明确跳过；不改系统 `font_scale`。
  - Issue `not_planned` 状态 pill（`Gray900` 翻转底）与文件查看器反馈条 —— 需要对应状态 / 一次
    可回退的文件动作；本轮只验到 open pill 与代理校验反馈条。
  - 421 遗留：凭据横幅（私有仓 + 仓库凭据 + access-denied 回退）、Git 抽屉让位（本地仓库 Git 模式）。
  - 419 遗留：6 个列表「TTL 内零网络」的真机路径、`insertAndTrim` 杀进程中断实验、
    `release()` 的销毁路径。
  - 381 → 423 直升迁移：本机只装了 422，只能验 422 → 423 覆盖；正式版直升需要 381 包。

### 2. Phase 2：发布链路也读变体注册表 —— ✅ 已落地（426）

- **落地内容**：`publish` 的 `files:` 由 `variant-matrix.py --target publish --format files`
  生成（APK → 签名指纹 → 源码包），发布页渠道表由 `--target channels` 生成；
  `release-notes.sh` 用 `--channels-registry` 读同一份注册表。两个 workflow 不再手写附件行，
  附件数核对也不写死 8 / 5（期望值 = 清单行数）。
- **收益**：以后加 edition / 渠道只改变体注册表（`channels` / `signatureFiles` / `sourceArchive`），
  不改 workflow。
- **验收**：正式版仍 8 附件、Beta 仍 5 附件（`variants-test.sh` 逐行钉住清单）；
  `release-notes-test.sh` 钉住「改注册表 → 发布页渠道表跟着变」。发布页双语 / 作者 / 类型 /
  贡献者逐字节不变，唯一可见变化是渠道表 Beta 行包名纠正为 `com.branchbase.beta`。
- 细节见 `docs/specs/BUILD-NOTES.md` §10.2 / §8.7 与 `VERSION-NOTES.md` §二 2.0.1 ②。

### 3. 轻量版（`:appLite`）—— 已解冻，先做规格与迁移，**不直接新建模块**

- 目标：以可访问为准，去掉编辑器 / 下载 / Git / 翻译等重功能；保留浏览 / 搜索 / README / Issue 阅读。
- 结构：独立 `:appLite` 壳，共享 `:feature-browse` / `:core`；不塞进 `:app` 的 flavor
  （否则满屏 `if (lite)`）。
- **解冻结论（418 核过原文）**：外部计划把解冻定义为「`v2.0.1` 后**重新评估范围**」，
  不是立即新建模块；本仓库当前只有 `:app / :editor / :translate / :downloader / :imageviewer /
  :joblogs`，没有 `:feature-browse` / `:appLite`。本轮只恢复计划状态与迁移步骤，不写业务代码。
- **抽取规格已出（434）**：[`docs/specs/feature-browse-extraction.md`](docs/specs/feature-browse-extraction.md)。
  核验结论：目标只读页 24 个文件 / 15,435 行，依赖 13 个 `:app` 内部包与整份 `res`；只读子集里 5 个文件
  同时含写链路（编辑器 / 合并 / 推任务 / 评论 / star），另有 `RepositoryScreen` 整文件是 Git 工作台，只能做**函数级拆分**，不能整文件搬。
  资源 2,287 条（2,266 `string` + 20 组 `plurals` + 1 个 `string-array`）全在 `:app`、`nonTransitiveRClass=true`，
  目标页用到的 338 个键里 271 个是页面独占。
- 迁移顺序（434 定为 **B1–B7**，每批一个 versionCode、可独立回滚；**B2 因依赖审计拆成 B2a / B2b**）：
  1. **B1** ✅ **已落地（435）** 抽 `:theme-api` 纯令牌（`Color` / `ThemePalette` /
     `HighContrastPalettes` / `UiProfile` / `TintRole`，745 行；不含读设置的 `Theme.kt` / `Motion.kt`）。
     Kotlin 包名仍是 `com.branchbase.ui.theme`（跨模块 split package），**B7 起收敛到
     `com.branchbase.theme`**。
  2. **B2a** ✅ **已落地（436）** 抽 `:ui-kit` 里对 `:app` **零耦合**的部分：
     `BranchbaseIcons`（3,714 行）+ `TintChip` / `TintTag` / `LoadState` / `LocalizedText`(+Compose)（294 行）
     = 6 个文件 / 4,008 行；`:app` 源码零改动（包名不变，split package，B7 收敛）。
     与 434 规格字面范围的出入（审计结论）：`CardSurface` / `DrawerOptionRow` 依赖
     `CardShadow*.kt`（`sigmaToMaskFilterRadius` 是 `internal` 且被 `:app` 测试引用，另有两个测试按路径扫）、
     `FloatingCard` / `CardSegments` / `CardDrawer` 依赖 `MotionRuntime`（读设置）、271 个页面独占字符串
     （页面 B5 / B6 才搬）—— 全部留到后续批次，理由见规格 §5 / §8。
  3. **B2b** ✅ **已落地（443）** 抽阴影对 `CardShadow.kt` / `CardShadowModifier.kt` + `CardSurface` /
     `DrawerOptionRow`（691 行）：`sigmaToMaskFilterRadius` 与 `DrawerOptionRow` 由 `internal` 转 public；
     `LocalIsDarkTheme` 的**声明**从 `:app` 的 `Theme.kt` 搬进 `:ui-kit`（新增 `theme/IsDarkTheme.kt`，
     434 / 436 的「零耦合」审计漏了它 —— 阴影引擎要读它）；`CardShadowSourceTest` 改扫
     `app` + `../ui-kit` 两个根、`CacheIoSourceTest` 改读模块里的 `CardSurface.kt`。
     **改变了模块 ABI**（新增三个公开符号）；`:app` 源码只删 `Theme.kt` 的一行声明。
     `Motion.kt` / `Theme.kt` 等读设置的留到 B3 与五组接口一起定。
  4. **B3** ✅ **已落地（444 骨架 + 445 余下）** 建 `:feature-browse`：外跳守卫 `UriSchemeGuard`（19 行）+
     面包屑纯函数 `BreadcrumbPath`（109 行）+ §4.1 的四组接口 `BrowseContracts`（**只有接口没有实现**）；
     **445 按 D6 裁决补完余下** —— ① 模块只返回 key（`BrowseTextKey` / `BrowseText`），壳映射成自己的
     `R.string`（`:app` 侧唯一映射点 `browse/BrowseTextShell.kt`）；② core 收口函数搬进新模块
     `:core-json`（`optNonNullString` + 认码 / `engineErrorStatus`，单一真源不变）；③ `RepoPage` /
     `RepoDeepLink` 从仓库壳拆出搬进模块，`SearchTarget.toRepoDeepLink` 随之公开。
     `SearchQuery` / `SearchType` / `SearchTarget` / `RepositoryModels` 全部进模块；`:app` 只留
     同名薄封装与扩展属性，调用点零改、行为零变化。
  5. **B4a** ✅ **已落地（446 + 447 修复）** `MarkdownBody`（604 行）搬进 `:feature-browse`：模块挂 compose 编译器插件 +
     `:theme-api` / `:ui-kit` / material3 依赖；两处文案改成读 `LocalBrowseStrings`（模块只出 key，壳映射成 `R`）；
     新增 `BrowseStrings` 接口 + 2 个 key，壳侧 `browse/BrowseStringsShell.kt` 实现、根组合 `BranchbaseTheme` provide；
     `:app` 调用点零改动；`MarkdownBodyTest` 20 条随代码搬进模块，`:app` 新增 `BrowseStringsWiringTest` 2 条。
     **B4 由用户裁决拆三单**（原范围约 3,550 行 / 2 模块 / 8 类注入，一单做不完）：
  6. **B4b** ✅ **已落地（448）** `ReadmeWebView`（1,599 行）能力注入：首次定义 `BrowseEnhancements` +
     `TranslateHost` / `TranslateBubbleSession` / `ImageHost` + `BrowseServices` / `BrowseFonts` / `BrowseFontPick`；
     9 类能力（引擎 `resolveLink` / 鉴权策略 `authorizationFor` / 日志 / 玻璃栏安全阀 / 字体三件套 /
     `:translate` 7 符号 + 悬浮球宿主 / 看图 / 正文 CSS 资产）全部改注入；壳 `ui/repository/ReadmeShell.kt`
     薄封装 + 逐项接线，`:app` 的 5 处调用点零改动；4 个测试文件 + 1 条断言随代码搬进模块，
     `:app` 新增 `ReadmeShellWiringTest` 2 条。
  7. **B4c1** ✅ **已落地（452）** 读设置的 3 个组件（`FloatingCard` / `CardSegments` / `CardDrawer`）与
     `Motion.kt` / `MotionLevel.kt` 搬进 `:ui-kit`（5 文件 / 1,216 行）；`rememberImeVisible` 函数级拆出到
     `navigation/ImeVisibility.kt`；枚举不再带 `labelRes`（壳侧扩展映射）、档位落盘改注入接口 `MotionSettings`
     （壳 `AppMotionSettings`）；`:ui-kit` 7 条新测试、`:app` 1669 / 0 / 1。**B4c 由用户裁决拆两单**。
  7b. **B4c2** ✅ **已落地（453）** `Theme.kt` / `ThemeMode` / `ThemeRuntime` 随设置注入接口搬（字体档位注入 +
     把 `LocalBrowseStrings` 的 provide 从 `Theme.kt` 挑到 `:app` 根 —— 否则 `:ui-kit` 会反过来依赖 `:feature-browse`）。
      落地口径：`ThemeMode` 去 `labelRes`（壳侧扩展属性映射）、档位落盘改注入接口 `ThemeSettings`
      （壳 `AppThemeSettings`，键 `ui.theme.mode` 不变）、原生树字体家族改注入接口 `ThemeFonts`
      （同步初值 + `Flow<Unit>` 重算信号，模块用 `produceState` 订阅）；`Typography.withFamily`
      函数级拆出到 `theme/TypographyFamily.kt`；`MainActivity` 先装两个实现再 `init`；
      `:ui-kit` 12 条测试、`:app` 1674 / 0 / 1。**改变了模块 ABI**。
  8. **B5a** ✅ **已落地（454）** Issue 详情只读内容搬进 `:feature-browse`（`IssueDetailContent.kt`）：
      页面 API 按规格 §4.2 收敛为「数据 + 回调」—— `IssueDetailView`（数据）+ `IssueDetailActions?`
      （写入口，lite 传 `null` 即只读）+ 主帖富文本 / 吸底输入器两个插槽；取数（缓存 / 引擎 / 本地反应登记表）
      与写链路（评论 / 反应 / 删除 / 关闭 / 重开）留在 `:app`。**关键决策**：§4.1 的 `BrowseEngine` /
      `BrowseCache` / `BrowsePrefs` / `BrowseNavigator` 至今没有实现也没有调用方，B5 不为它们落实现 ——
      按 §4.2 走「壳取数、模块只渲染」，不预先发明没有调用方的 API（规格 §6）。文案仍走 key
      （`LocalBrowseStrings` 新增「带参数」与「模型层 `BrowseText`」两个重载 + 32 个 key），`res` 不搬。
      **B5 由本会话按用户授权（2026-12-05）自行拆成三单**：B5a = 454（本条）、B5b = 455（PR / 提交详情）、
      B5c = 456（目标页独占字符串搬进模块 `res`，两套 R 类混用）。
  9. **B5b** ✅ **已落地（455）** PR / 提交详情只读内容搬进 `:feature-browse`（`PullCommitDetailContent.kt` 673 行）：
      页面 API 仍是「数据 + 回调」—— `PullDetailView` / `CommitDetailView`（数据）+ 可空 `PullDetailActions`
      （写入口，lite 传 `null` 即只读：合并入口与「拉到本地解决」入口整块不出现）+ 描述正文富文本插槽；
      四路取数、两个分页请求、合并子页（`PrMergeScreen`）、合并后的强制回源、本地仓库探测留在 `:app`
      （`RepositoryDetailScreens.kt` 803 → 404 行）。**四个共用件的归属**：`ListPagingFooter` 进模块
      （`ListPaging.kt` 的四个分页纯函数留 `:app`，整文件留 B6）、`DiffLineRow` + `parseUnifiedDiff` 整文件进模块、
      `stateColor` 函数级拆进模块、`Modifier.iconTap` 进 `:ui-kit`（审计补出的第四件）。
      `BrowseTextKey` +19（`res` 不搬）；`:app` 1667 / 0 / 1、`:feature-browse` 127 / 0 / 0。**改变了模块 ABI**。
  10. **B5c** ✅ **已落地（456）** 目标页独占字符串搬进 `:feature-browse` 的 `res`：107 个 key 重新审过，
      **62 独占 / 45 共享**（判据：`:app` 直接引用 `R.string.<键>` 或经壳映射渲染的算共享；只在模块里渲染的算独占）；
      `values` / `values-en` 成对搬（各 62 条），`:app` 的两份同步删掉；键分成两族（`BrowseTextKey` 共享、壳映射；
      `BrowseOwnedKey` 独占、模块读自己的 `R`），`BrowseText.key` 的类型变宽为 `BrowseKey`；模块读文案的唯一入口
      收成 `browseText(key, …)` / `browseText(text)`，`LocalBrowseStrings` 三个重载只剩「带参数」那一个；
      壳侧删掉没有调用方的 `CommentItem.badgeRes` / `BrowseText.resolve` ×2 / `BrowseText.res`。
      `:app` 1669 / 0 / 1、`:feature-browse` 129 / 0 / 0。**改变了模块 ABI**。
  11. **B6a** ✅ **已落地（457）** 仓库概览页只读内容搬进 `:feature-browse`（新文件 `OverviewContent.kt`）：
      页面 API = `OverviewView`（数据，关系态压成三个布尔）+ 可空 `OverviewActions`（星标 / 复刻 / 关注；
      `null` = 只读，三枚卡仍显示计数但不接手势）+ `onOpenContributors` + `readme` / `avatar` 两个插槽 +
      `listBottomPadding`；取数 / 首帧快照 / README 持有者留 `:app`（768 → 约 346 行）。
      14 个独占键成对搬进模块 `res`（各 62 → 76 条）、4 个共享键进 `BrowseTextKey` + 壳映射；
      **模块第一次有复数读法**（`BrowsePluralKey` + `BrowseStrings.plural` + `browseTextPlural`）。
      **B6 由本会话按用户授权（2026-12-05）自行拆成 B6a–B6e**（五个页面注入面互不相同、合计约 8,500 行候选）：
      B6a = 457（本条）、B6b = 458（列表行卡 / 文件树 / 分页纯函数 / `DetailScaffold` / `RepoAccessKind`）、
      B6c = 459（搜索页）、B6d = 460（首页 / 常用仓库页）、B6e = 461（文件查看器只读块）。
  11b. **B6b** ✅ **已落地（458）** 仓库列表页的**行 / 卡级只读渲染**搬进 `:feature-browse`：
      新文件 `ListRows.kt`（整屏转圈 / 空态 / 失败卡上的出路按钮 / 状态短名 / 「上一层」行 / 面包屑（含折行）/
      文件树行 / 议题 / PR / 提交 / 工作流 / 发布 / 用户 / 复刻七种行 + 纯函数 `formatBytes` 与
      `stateLabelKeyOrNull`）+ 新文件 `RelativeTime.kt`（相对时间的真源：逻辑搬进模块、壳里的 `shortTime`
      变成「键 → 壳资源」的薄封装，五个调用点零改）+ `ListPaging.kt`（四个分页纯函数转 public）/
      `DetailScaffold.kt` / `RepoAccessKind.kt` 三个整文件。八个取数页、失败卡 `ListError` 与
      「为什么打不开 + 出路」那套判定留在 `:app`（1,958 → 1,349 行）。
      4 个独占键成对搬进模块 `res`（各 76 → 80 条）、7 个共享键进 `BrowseTextKey`、3 个复数键进
      `BrowsePluralKey`；`:app` 新增 `ListRowsShellWiringTest`（4 条）、四颗路径钉子改根。
      `:app` 1662 / 0 / 1、`:feature-browse` 150 / 0 / 0。**改变了模块 ABI**。
  11c. **B6c** ✅ **已落地（459）** 搜索页的只读渲染搬进 `:feature-browse`：
      新文件 `SearchRows.kt`（搜索卡 / 选项入口 / 徽标条 / 计数条 / 骨架 / 仓库·用户·议题行卡 /
      代码结果卡 / PR·提交·主题卡 / 三态页脚 + 纯声明 `searchTypeRole` / `fileIcon` / `typeIcon` /
      `buildCodeText` / `formatCount` / `langColor` + 六个结果模型与五个 `parse*` 转 public）+
      新文件 `SearchOptionsContent.kt`（选项抽屉四维矩阵 + `optionBadges` 升 `@Composable` +
      `sortOptions` / `advancedFilters` 两张表；`sortLabelRes` / `advancedFilterLabelRes` 改成返回键）。
      高级筛选行的形变图标改成**插槽** `toggleIcon`（形变台账留在壳的 `ui/theme/morph/`）；
      取数容器（缓存直出与回源 / 请求序号 / 分页 / 选项落盘 / 保留状态 / 点击派发 / 日志）留在 `:app`
      （`SearchScreen.kt` 2,257 → 493 行）。
      46 个独占键成对搬进模块 `res`（各 80 → 126 条，其中 10 个原本是共享键）、5 个共享键进 `BrowseTextKey`；
      `SearchType.labelKey` 的类型由 `BrowseTextKey` 变窄为 `BrowseOwnedKey`；
      `:app` 新增 `SearchRowsShellWiringTest`（4 条）、`SearchTypeRoleTest` 随代码搬进模块、
      四颗路径钉子改根（`ImeInsetsTest` / `MorphWiringTest` / `LargeTextLayoutTest` / `I18nUiTextTest`）。
      `:app` 1661 / 0 / 1、`:feature-browse` 152 / 0 / 0。**改变了模块 ABI**。
  11d. **B6d** ✅ **已落地（460）** 首页 / 常用仓库页的只读内容搬进 `:feature-browse`：
      新文件 `FrequentRepoRows.kt`（常用仓库页的 5 个组件：计数徽标 / 行尾对勾 / 抽屉徽标 /
      「首页置顶仓库」抽屉 / 可置顶的仓库行，全部由 `private` 转 public）+
      新文件 `HomeRows.kt`（`RepoSummary` / `Activity` 两个模型、`parseRepoList` / `parseActivities` 两个解析、
      `RepoBadges` + `ActivityItem` 两枚小件、共用的 `langColor`）+ `TodoState.kt` 整文件（四态判定与折叠规则）；
      `HomeScreen.kt`（1,167 → 984 行）与 `FrequentReposScreen.kt`（565 → 226 行）只剩取数、落盘与页面骨架，
      两个 store 整文件留在 `:app`。
      13 个独占键成对搬进模块 `res`（各 126 → 139 条）、2 个共享键（`action_remove` /
      `state_no_repo_description`）进 `BrowseTextKey` + 壳映射；**没有独占复数键**（待处理条数的唯一引用点
      在留壳的折叠头里，模块零调用方，按规格 §6 不预先建表）。
      `Activity.text` 的类型由 `LocalizedText` 变成 `BrowseText`（所以 `Activity` + `ActivityItem` 一起搬）；
      `langColor` 原样搬（不换 `LanguageColors.of` —— 两者不是逐分支相同）。
      `:app` 新增 `HomeRowsShellWiringTest`（4 条）；`:app` 1665 / 0 / 1、`:feature-browse` 152 / 0 / 0。
      **改变了模块 ABI**。
  11e. **B6e** ✅ **已落地（461）** 文件查看器的**只读块**搬进 `:feature-browse`：
      新文件 `FileViewerReadOnly.kt`（与壳的 `RepositoryFileViewer.kt` 不同文件名）——
      结果条 `FeedbackBar`（`private` → public，签名零改：只收文案与语气两个参数）、
      行号锚点解析 `parseLineRange`（纯函数，唯一调用点在模块里）、只读正文 `FileViewerReadOnlyBody`
      与顶栏 `FileViewerTopBar`（两块原本都是 `FileViewerScreen` 函数体里的**内联代码**，函数级拆出）。
      列表容器换成模块能用的裸 `LazyColumn`，「给悬浮底栏留白」由壳算好 `contentPadding` 传进去；
      编辑态顶栏的「保存」经 `actions` 插槽放回壳、草稿恢复检测留在壳的 `onEdit` 回调里。
      `FileViewerScreen` 整页本体（编辑器 / 草稿与防抖落盘 / 敏感扫描 / 三条提交路 / 本地 git 工作台 /
      13 个决策页 / 提交模式弹窗 / 返回守卫 / 全部反馈写入）留在 `:app`（1,530 → 1,419 行）。
      1 个共享键 `action_edit` 进 `BrowseTextKey` + 壳映射（53 → 54）、**没有独占键**；
      `RepoAccessHint.kt` 仍不搬（B6b 的裁决，规格 §6）。
      `:app` 新增 `FileViewerReadOnlyShellWiringTest`（4 条）、三颗路径钉子改读模块文件；
      `:app` 1669 / 0 / 1、`:feature-browse` 152 / 0 / 0。**改变了模块 ABI**。
      **B6 五单到此全部落地。**
  12. **B7a** ✅ **已落地（462）** 模块不再向壳要它自己已经有的东西 + 模块内删重复
      （**B7 由本会话按授权拆成 B7a / B7b / B7c**）：
      - 三个内容页（`IssueDetailContent` / `PullDetailContent` / `CommitDetailContent`）的
        `relativeTime: (String) -> LocalizedText` 形参删掉、改读模块自己的 `relativeTimeText`，
        壳的 3 处 `relativeTime = ::shortTime` 注入点随之删掉；模块主源集里 `LocalizedText` 的代码引用归零。
      - `ResultCountBar(shown, total, unit, role)` → `ResultCountBar(type, shown, total)`：
        语义色（模块自己的 `searchTypeRole`）与结果单位都由模块按类型自己算；两个结果单位键
        （`LABEL_RESULTS` / `LABEL_CODE_RESULTS`）因此转**独占**（`BrowseTextKey` 54 → 52、
        `BrowseOwnedKey` 139 → 141、模块 `res` 各 139 → 141、`:app` 的 `res` 各 −2）。
      - 模块内删重复：`SearchRows` 的私有 `langColor` / `formatCount` 与 `SearchOptionsContent` 的
        9 个颜色字面量删掉，改走 `:theme-api` 的 `LanguageColors.of` 与仓库侧那份 `formatCount`
        （`HomeRows.langColor` 因 `Dart` 一色不同而保留）。
      - 经审计**保留**：`friendlySearchError`（2 处主源集 + 两个测试文件按编译期调用）、
        `shortTime`（3 处壳调用点仍需「资源 ID + 参数」形态）、`RepoAccessHint.kt`（那 4 个键其实是独占的，
        壳解析不了模块独占键）、`BrowseContracts` 的 5 个零调用方接口（留给 `:appLite` 那一单定）。
      **改变了模块 ABI**；`:app` 1669 / 0 / 1、`:feature-browse` 152 / 0 / 0（与 461 逐条相同）。
  12b. **B7b** ✅ **已落地（463）** `ui/theme/morph/` 整包（6 文件 / 1,576 行）**逐字节**搬进 `:ui-kit`
      （包名与文件名不变；它的 `com.branchbase` import 只有 `:ui-kit` 自己的 `AnimatedStateIcon` 与
      `BranchbaseIcons`，零 `:app` 耦合 / 零 `R` / 零硬编码颜色），8 个测试文件 / 52 条随搬
      （`:app` 1669 → **1617 / 0 / 1**、`:ui-kit` 12 → **64 / 0 / 0**），B6c 接的 `toggleIcon` 插槽收回
      （模块在原来的 `CompositionLocalProvider(LocalContentColor …)` 里直接调 `AnimatedMorphIcon`，
      壳删掉实参与 5 个随之未使用的 import），`SearchRowsShellWiringTest` / `MorphWiringTest` 翻面。
      不动任何键与 `res`、`baseline-prof.txt` 一行未改。**改变了模块 ABI**。
  12c. **B7c** ✅ **已落地（464）** 包名收敛：`:ui-kit` 的 5 个包 → `com.branchbase.uikit` / `.icons` /
      `.navigation` / `.theme` / `.theme.morph`，`:theme-api` 的 5 个文件 → **扁平 `com.branchbase.theme`**
      （42 个文件搬目录 + 42 个 `package` 改写）。**按符号**改写 547 条 import / 130 个文件 + 9 处全限定内联引用
      （143 个顶层声明的 FQN 映射；`com.branchbase.ui.theme` 仍存在于 `:app` 与 `:feature-browse`，
      不能按包前缀机械替换）；补 40 条「同包解析」消失后缺的 import；`baseline-prof.txt` 6 条、
      `tools/icons/generate.py` 3 处、21 颗按路径钉模块的钉子（15 个测试文件）、6 个 Gradle 文件的 16 处注释；
      **改名前先给 `ThemeConvergenceTest` 的三个扫描根补存在性断言**（否则改名后静默空过）。
      八项单测与 463 逐条相同（1617 / 152 / 64 / 14 / 17 / 22 / 47 / 10）。**改变了模块 ABI**（FQN 变、签名未变）。
      **`:feature-browse` / `:core-json` 的 split package 留给 `:appLite` 那一单。**
  13. **466** ✅ **已落地** 删掉 §4.1 的零调用方接口：`feature-browse/.../browse/BrowseContracts.kt` 整文件
      （73 行 / 5 个公开类型：`BrowseEngine` / `CachedJson` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator`）。
      444 落它时就是「只有接口，没有实现，也没有调用方」，B4–B6 走 §4.2 的「壳取数、模块只渲染」，
      B5a 明确不落实现 —— 到本单仍零实现 / 零调用方 / 零测试；形状也是页面时代的快照，对插件化两条路都不合用。
      契约按真实调用重新定义（见 §五.8）。`:app` 零改动；**改变了模块 ABI**（少 5 个公开类型）。
      之后才建 `:appLite` 壳（规格 §5：注册表加 `appModule` 时再开）。
  14. **467–476** ✅ **467–470 已落地；471 排单、472 收编、473 卫生、474 冷启动 A/B、475 冷启动 C/D + 搜索预填、
      476 475 复验三修**：467 正文页鉴权委派自我递归
      （`ReadmeShell` 限定名 + 行为钉子，真机 `StackOverflowError` 修复）、468 Git TLS 初始化三态
      （`CertStoreState` + libgit2 原文 + E36 显式回退；`Passthrough` 放行缺口未改，另立单）、
      469 `v2.0.2` 发版准备、470 正式包真机复验（TLS callback-only、clone / push、README 无闪退）、
      471 文档回写、472 收编设计原型与核对件、473 删 baseline 悬空规则 + 卫生三件、
      474 冷启动 A（应用级夜间模式）/ B（交接帧品牌名遮罩）、475 冷启动 C（首跳瞬切）/ D（首轮骨架）+ 搜索预填、
      476 475 真机复验后的三处修复（「待我审查」改搜 PR / 失败不再冒充空态 / 搜索条进空搜索页）。
      477 首页重设计（三答 + 我的工作拆块；规格与原型随单入库）。**下一单 478**：`:core-api` 第一批；
      **`:appLite` 仍未开**：前置是变体注册表加 `appModule` 与本地排单 task-7 的三问（取数路线 / 注册表时机 / split package）。
- 每批验收：`:app:testDebugUnitTest` + 相关模块测试 + `assembleDebug` / `assemblePerfBeta` +
  `apk-stats.py` + i18n / EN 门禁 + 真机冒烟，CI / Beta 全绿再进下一批（细节见规格 §5 / §6）。
  **另记两项（437 起）**：本批是否改变了模块 ABI；CI / Beta 的关键路径耗时
  （`gh run view <id> --json jobs`）—— 拆模块的收益只在公开 API 稳定时兑现，见规格 §4.3。
- lite 能力范围见规格 §2（通知不属第一刀；翻译关闭；图片降级为外开浏览器）。

### 4. 主题模块（`:theme-api` + 资源覆盖）—— 已解冻，前置已满足

- 目标：主题可替换 / 可扩展，不在 UI 里写 `if (theme == ...)`。
- **解冻结论（418 核过原文）**：外部计划的冻结条件是「先在 M3 收口主包硬编码颜色」——
  417 已把 `Color.White` / `Gray900` / 新增 `InverseAccent` 收口，条件满足；但仓库仍无 `:theme-api`。
- 归属已裁决（434，见 §五.5 与 `docs/specs/feature-browse-extraction.md` §3）：抽模块，不做资源覆盖。
- 第一步（B1 / 435）✅ **已落地**：`:theme-api` 纯令牌（`Color` / `ThemePalette` /
  `HighContrastPalettes` / `UiProfile` / `TintRole`，745 行）已搬进新模块，`:app` 依赖它；
  `Primer` 读写点、`Theme.kt` / `Motion.kt` / `ThemeRuntime.kt`（读设置与窗口）**本批没搬** ——
  它们与 `:ui-kit` 的 3 个读设置组件一起留到 B3（与五组接口一起定注入方式）。
  `:app` 通过实现注入；高对比板与 edition 主题复用同一接口。
- 与 accessible 的关系：高对比板已经是「主题按 profile 选」的雏形，可复用同一套接口。
- 只有「需要独立 APK 的品牌」才把 theme 做成变体维度；运行时切换保留。

### 5. 自定义功能扩展（customer profile）

- 目标：一个 `custom` edition + `config/customers/<id>.json` + `-Pcustomer=<id>`。
- 客户差异是**参数**（功能开关 / UI 参数 / 品牌），不是「一客户一 flavor」。
- `UiProfile` 生成任务必须放在 Gradle task 里（配置期读 JSON 会破 configuration cache）。
- 注册表：每个客户一条 `id`，共用 `gradleVariant=customRelease`；`apkSuffix` 带客户名。
- 现状：**没有真实客户**，继续后置。

### 6. 企业版（后置）

- **不是** GitHub Enterprise 订阅；是独立包名 + `:feature-enterprise` 模块。
- 没有真实客户 / 环境时**不做**；注册表是 allowlist，以后加一条即可，不返工。
- 需要环境才能验收：MDM / AppConfig、SSO（SAML / OIDC）、GHES 适配、客户验收。

---

## 三、必须遵守的规矩

- **每个提交**：`versionName` 不动（仅正式版发布准备时改，如 2.0.0 → 2.0.1）、`versionCode` +1（`version.properties`）+ `VERSION-NOTES`
  §二条目 / §三流水；提交信息中文 + `①②③` + 真机数字；正文必须有 `EN: <English summary>`
  （CI `commit-msg` 会拦）。
- **UTC+8 固定**：workflow 顶层 `TZ=Asia/Shanghai`；脚本日期用 `%cd` + `date=format-local`；
  容器无 tzdata 时退回 `UTC-8`。
- **发布页**：完整双语（英文区 + 中文区各自含变更引用 / 提交引用 / 类型 / 贡献者）；
  英文逐条取自提交 `EN:`，不机翻；历史提交用 `release-en-summaries.tsv` 补录。
- **构建**：只能走 MCP `android_build` / `android_test`（单槽，1GB 内存），不要在 bash 里裸跑 gradle。
  - 测 accessible：`-PuiProfile=accessible`；
  - 打 APK：`assembleDebug` 加 `--no-configuration-cache`（否则时间戳不更新）。
- **设备**：实体主屏识屏当前**已授权**（418 验收用它截图 / 读树）；若关闭，需要在
  设置 → 设备能力授权 → 识屏 → 实体主屏 重新选。虚拟屏可用（`mcp__dsha-vscreen__*`）。
- **并发**：同一工作区可能有其他 session 的未提交改动；提交前先 `git status`，只 `git add` 自己的文件，
  不要把字体 / 其他功能的改动卷进来。版本号冲突时先看 VERSION-NOTES 的最新编号。
- **钉子**：改结构要同步源码级测试并说明为什么改；不要把旧断言删掉了事。

---

## 四、指针（细节看这些）

| 内容 | 文件 |
|---|---|
| 文档收纳规则 / 唯一索引 | [`docs/README.md`](docs/README.md) |
| 发版规则 / 双语发布页 / UTC+8 / 变体注册表 / accessible | [`docs/specs/BUILD-NOTES.md`](docs/specs/BUILD-NOTES.md) §8–§10 |
| 版本号规则 + 当前版本条目 / versionCode 流水 | [`docs/specs/VERSION-NOTES.md`](docs/specs/VERSION-NOTES.md)（§一 规则 · §二/§三 当前版本 · §四 归档索引） |
| 旧版本记录（2.0.0 / 1.x / 旧流水，含 418 签收记录） | [`docs/archive/`](docs/archive/README.md) |
| 上一轮性能交接 | [`review/handoff-2026-11-30.md`](review/handoff-2026-11-30.md) |
| 原型草图规则 | [`design/README.md`](design/README.md) |
| 审计 / 过程材料 | [`review/README.md`](review/README.md) |
| 变体注册表 | [`tools/build/variants.json`](tools/build/variants.json) |
| 矩阵生成器 | [`tools/build/variant-matrix.py`](tools/build/variant-matrix.py) |
| accessible 令牌 | [`theme-api/src/main/java/com/branchbase/ui/theme/UiProfile.kt`](theme-api/src/main/java/com/branchbase/ui/theme/UiProfile.kt) |
| 高对比板 | [`theme-api/src/main/java/com/branchbase/ui/theme/HighContrastPalettes.kt`](theme-api/src/main/java/com/branchbase/ui/theme/HighContrastPalettes.kt) |
| 触控目标 | [`app/src/main/java/com/branchbase/ui/theme/IconTap.kt`](app/src/main/java/com/branchbase/ui/theme/IconTap.kt) |
| 发布页生成 | [`tools/build/release-notes.sh`](tools/build/release-notes.sh) |
| 节点耗时报表 | [`tools/build/ci-timing-report.py`](tools/build/ci-timing-report.py) |

---

## 五、未决问题（下一轮先回答）

1. **发版**：`v2.0.1` 现在就发，还是等贡献墙 P95 / 通知链路补量后再发？
   （已签收项无阻塞；M2 门禁还欠 P95 这一条。）
2. **字体默认**：已定 —— 正式包默认系统字体，文楷按需下载；是否再出「默认文楷」的官方包仍待产品决定。
3. **轻量版范围**：保留哪些（浏览 / 搜索 / README / Issue / PR / 通知？），砍掉哪些
   （编辑器 / 下载 / Git / 翻译 / 图片）？—— **已回答（434）**：保留浏览 / 搜索 / README /
   Issue 与 PR 只读；去掉编辑器 / 下载 / Git；翻译关闭（接口保留）；图片降级为外开浏览器；
   通知不属 `:feature-browse` 第一刀。表格见 [`docs/specs/feature-browse-extraction.md`](docs/specs/feature-browse-extraction.md) §2。
4. **可访问目标**：文字对比度按 AA 还是 AAA？触控目标 48dp 是否要覆盖所有行内图标？
5. **主题**：先做资源覆盖（便宜），还是直接抽 `:theme-api`（彻底）？—— **已裁决（434）**：
   模块抽取 —— `:theme-api` 纯令牌 + `:ui-kit` 组件 / 图标 / 字符串；不做资源覆盖，也不把
   `nonTransitiveRClass` 改成 false 来共享一份全局 `res`。理由与口径见
   [`docs/specs/feature-browse-extraction.md`](docs/specs/feature-browse-extraction.md) §3。
6. **custom**：是否已有第一个真实客户？没有就继续后置。
7. **enterprise**：是否有真实客户 / 环境？没有就继续后置。
8. **插件化（长期方向，2026-12-06 用户定）**：**编译期插件与运行期插件双路支持** —— 工作量会很大，
   但这是后续必须做的长期规划与铺路。**尚未开工，也没有规格**；已知的两条约束：
   - **编译期插件**（第三方是独立 Gradle 模块，依赖 `:feature-browse` / `:ui-kit`）：Kotlin 接口可行，
     但契约稳定性变成硬约束 —— 改一次签名，所有插件重编（§4.3「公开 API 小而稳」）。契约必须由**真实调用方**
     驱动，参照 448 那一批（`BrowseServices` / `BrowseEnhancements` / `TranslateHost` / `ImageHost` /
     `BrowseFonts`）与三个写入口回调的成型方式；`docs/specs/modules-design.md` §0 的「能力成模块 /
     条目由能力声明 / 本体与落点分开 / 可选模块不进门牌」是北极星。
   - **运行期插件**（动态加载 APK / DEX 或沙箱脚本）：Kotlin 接口用不上，要的是序列化 / IPC 边界 +
     能力发现机制；这条路会反过来影响模块边界（哪些东西必须变成数据而不是对象）。
   - **因此 466 删掉了 §4.1 的四组接口**（`BrowseEngine` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator` +
     `CachedJson`）：它们零调用方，形状又是页面时代的快照，两条路都不合用 —— 契约到时按真实调用**重新定义**，
     不照 434 的草案实现。`:appLite` 是第一个真实数据点（它要缺席哪些能力、壳要注入什么）。
   - 开规格前要先拍「宿主模型」（编译期 / 运行期各自的加载、版本化与能力发现方式）。

---

## 六、一条命令跑完当前验收（参考）

```bash
# 1) 工具 / 规则钉子
bash tools/build/variants-test.sh
bash tools/build/release-notes-test.sh
python3 tools/build/ci-timing-report.py --input /tmp/jobs.json   # 有 fixture 时

# 2) accessible 单测（本机已知 9 个 translate locale 失败，与本改动无关）
#    用 MCP android_test，tasks: [":app:testDebugUnitTest"]，
#    args: ["--console=plain", "-PuiProfile=accessible", ...]

# 3) accessible APK + 装机（MCP android_build / android_install）
#    assembleDebug --no-configuration-cache -PuiProfile=accessible
#    packageName=com.branchbase.beta

# 4) 虚拟屏
#    android_vscreen_status → launch(com.branchbase.beta) → see/tree
```
