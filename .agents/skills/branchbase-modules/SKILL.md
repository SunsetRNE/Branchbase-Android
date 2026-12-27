---
name: branchbase-modules
description: 在 Branchbase 里新建、抽取、搬动或删除 Gradle 模块，或判断某段代码该放哪个模块时使用。给出模块清单与依赖方向铁律、「对 :app 零耦合」怎么审、字符串 key 与壳接线约定、标准步骤与验收钉子。
whenToUse: 要动 settings.gradle.kts、任一模块的 build.gradle.kts，或把 app/ 里的代码搬进 theme-api / ui-kit / feature-browse / core-json 等模块时。
---

# 模块边界与抽取（Branchbase）

## 模块清单

| 模块 | 职责 | 依赖谁 | 谁能依赖它 |
|---|---|---|---|
| `:app` | 全部页面与业务、壳接线 | 全部 9 个模块 | — |
| `:editor` | 代码编辑器（EditText 打底：`BranchbaseCodeEditor` + 句柄 `EditorController` + 符号栏 `BranchbaseSymbolBar`） | compose | `:app` |
| `:translate` | 沉浸式翻译（设置 / 分片 / 占位符 / 缓存 / 调度 / 页面脚本 / 侧栏段内容与宿主状态 `rail/`），后端与设置落盘由壳注入 | coroutines | `:app` |
| `:downloader` | 下载引擎 / 前台服务 / 通知 / 安装打开 | coroutines | `:app` |
| `:imageviewer` | 全屏看图，只认「URL + 请求头 + 关闭回调」 | compose / coil | `:app` |
| `:joblogs` | job 日志取数 / 单飞 / 分段 / 缓存（纯逻辑） | coroutines | `:app` |
| `:fonts` | 字体引擎：按需下载内置字体 / 导入字体的校验与两段式落盘 / `.zip` 分发包静态检查 / 索引（纯逻辑，包名仍是 `com.branchbase.core.fonts`） | coroutines | `:app` |
| `:theme-api` | 纯令牌：色板 / 角色 / `UiProfile`（5 文件） | compose | `:ui-kit` / `:feature-browse` / `:app` |
| `:ui-kit` | 共享 UI 底座：`CardSurface` / `CardShadow*` / `Motion` / `LoadState` / `LocalizedText*` / 图标清单 / 自适应布局（`adaptive/`） | `:theme-api` | `:feature-browse` / `:app` |
| `:feature-browse` | 只读浏览：守卫 / 面包屑 / 模型 / 搜索 / 热门面板状态 / Markdown / README 渲染 + 注入接口 | `:core-json` / `:theme-api` / `:ui-kit` | `:app`（未来 `:appLite`） |
| `:core-json` | 单一真源：`optNonNullString` + 认码 / `engineErrorStatus` + URL 编码 `encodePath` / `encodeRef` | 无 | `:app` / `:feature-browse` |

每个模块的职责与**移除步骤**写在 `settings.gradle.kts` 的 `include` 注释里；
**依赖边的真源是 `docs/specs/modules-design.md` §0.3 的表**（`ModuleDependencyPinTest` 与各模块 `build.gradle.kts` 逐条核对）；
本表「依赖谁」一列与 `include` 注释里的依赖方向只是说明，滞后时以 §0.3 为准。
模块其余口径的真源是各自 `build.gradle.kts` 文件头 + `docs/specs/feature-browse-extraction.md` §8。

## 铁律

- **先读基线**：`docs/specs/modules-design.md` §0（能力成模块 / 条目由能力声明 / 能力缺席是 edition 的事 /
  行为开关 ≠ 能力移除 / 本体与落点分开 / 可选模块不进门牌）。下面几条是它的落地细则。
- **依赖方向单向**：`:app / :appLite → :feature-browse → :ui-kit → :theme-api`；`:app / :feature-browse → :core-json`；
  `:app → :editor / :translate / :downloader / :imageviewer / :joblogs`（全部清单见 `docs/specs/modules-design.md` §0.3，这张表之外的边不存在）。
- **模块禁项**：不 import `:app` 任何类型、不碰**壳的** `R`（`nonTransitiveRClass=true`；模块可以用自己的 `R`
  读**独占**字符串，见下）、不读设置、不 import `RustBridge` / `SessionRepository` / `SearchCacheManager` /
  `:translate` / `:imageviewer` / `:editor`。
- **接口在模块侧、实现在壳**：`feature-browse/.../browse/BrowseEnhancements.kt`（`BrowseEnhancements` /
  `TranslateHost` / `TranslateBubbleSession` / `ImageHost` / `BrowseServices` / `BrowseFonts` / `BrowseFontPick`）
  与三个只读页的写入口回调（`IssueDetailActions` / `PullDetailActions` / `OverviewActions`）；`:ui-kit` 的
  `MotionSettings` / `ThemeSettings` / `ThemeFonts`。**§4.1 的 `BrowseEngine` / `BrowseCache` / `BrowsePrefs` /
  `BrowseNavigator` 已在 466 整组删除**（零调用方），不要按那份草案实现。
- **字符串只返回 key**：模型层返回 `BrowseTextKey`（共享，壳映射）/ `BrowseOwnedKey`（独占，模块读自己的 `R`）/
  `BrowseText`；模块读文案的唯一入口是 `browseText(key, …)` / `browseTextPlural(...)`（按族分派）。
  共享键的唯一映射点在壳 `app/.../browse/BrowseTextShell.kt`（穷尽 `when`，漏 key 编译不过）；
  组合函数走 `BrowseStrings` + `LocalBrowseStrings`（只剩带参数的那个重载，默认 `error(...)`）。
- **安全策略注入而不是搬**：`authorizationFor` 留在壳 `core/AuthHeaders.kt`。

## 「对 `:app` 零耦合」怎么审

- **按符号审，不按文件审**（B2b 漏了 `LocalIsDarkTheme` 的声明；445 又漏了 `SearchType` —— `SearchQuery` 依赖它）。
- 跨模块读不到 `internal` → 要么转 public、要么测试随代码搬；每批记录**是否改变了模块 ABI**（规格 §4.3）。
- **跨模块智能转换会失效**（Kotlin 不对别模块公开属性做智能转换）→ 调用点绑局部 `val`
  （实例：`Crumb.target`、`IssueDetail.milestone`）。
- **壳薄封装必须换文件名**（同包同名会生成重复 facade 类），钉子 `ReadmeShellWiringTest`。
- 源码扫描钉子**按字面量命中 KDoc** —— 注释里也不能出现被禁的符号名。
- namespace 与 Kotlin 包名可以不同；split package 是临时状态：`:ui-kit` / `:theme-api` 已在 B7c 收敛，
  `:feature-browse` 的 `ui.repository` / `ui.search` / `ui.home` 与 `:core-json` 的 `com.branchbase.core`
  仍是 split（收敛单独立项，见本地排单 §六十六）。

## 新建 / 抽取模块的标准步骤

1. **规格先行**：`docs/specs/feature-browse-extraction.md`（§5 批次表：每批一个 versionCode / 验收钉子 / 回滚方式；
   §6 风险门禁；§4.3 ABI 口径）。
2. `settings.gradle.kts` 加 `include(":x")` + 注释（职责 / 依赖方向 / 移除步骤）—— CI 与本地快循环的模块清单都从这里推导。
3. 模块 `build.gradle.kts`：AGP 9 内置 Kotlin（**不要**再 apply `kotlin.android`）；只有带 `@Composable` 才挂
   `libs.plugins.kotlin.compose`；Compose 版本走 BOM；文件头写「为什么 / 不搬什么 / 移除步骤 / ABI 变化 / 包名口径」。
4. `.gitignore` 加 `/<module>/build/`。
5. **搬代码**：函数级拆分而非整文件移动；只搬零耦合部分；**不预先发明没有调用方的 API**。
6. **壳接线**：薄封装换文件名、key → `R` 映射、注入接口实现、根组合 provide。
7. **测试分工**：纯函数断言随代码搬进模块；接线 / 源码扫描钉子留 `:app` 并把路径改成 `../<module>/...`
   （跨模块扫描必须加根，如 `CardShadowSourceTest` 扫 `app` + `../ui-kit`）。
8. **门禁**：`cargo test` 基线 → `:app` 与相关模块单测 → `assembleDebug` / `assemblePerfBeta`（分开跑）→
   `apk-stats.py` → i18n / EN 门禁 → 真机冒烟 → CI / Beta 绿。

## 验收钉子（实例）

`BrowseTextShellTest`（key → 非 0 且互不重复资源、中英值不同）、`BrowseStringsWiringTest`（根组合 provide；
模块 `MarkdownBody` 不许 `R` / `stringResource`）、`ReadmeShellWiringTest`（模块不许出现实现符号、壳必须接上）、
`CardShadowSourceTest`（`shadow(` 归零 + 档位表与文档同步）、`ui-kit` 的 `MotionLevelTest`、
扫描根已含模块的 `JsonNullConventionTest` / `RegexHoistTest` / `ThemeConvergenceTest`。

## 已知缺口

- CI 的 android job 只跑 `:app:compileStandardDebugKotlin` + `:app:testStandardDebugUnitTest` + `:translate:testDebugUnitTest` —
  **新模块单测不进 CI**，要本地 `tools/build/fast-check.sh --tests` 或所在环境的单槽包装显式跑。
- 拆模块只削 Kotlin 编译时间，**削不动 R8**（规格 §4.3）。
