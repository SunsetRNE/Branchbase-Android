# `:feature-browse` 抽取规格（`:appLite` 的第一步）

> 状态：**规格**（2026-12-04，versionCode 434）。本轮不新建模块、不搬页面 —— 先把「能不能抽、
> 按什么边界抽、每批怎么验收」定下来；下一单从本文 §5 的 B1 开始。
>
> **进度**：**B1 已落地（versionCode 435）** —— `:theme-api` 纯令牌模块已建，745 行搬入，`:app` 依赖它，
> 行为零变化；Kotlin 包名仍是 `com.branchbase.ui.theme`（跨模块 split package）。
> **B2a 已落地（versionCode 436）** —— `:ui-kit` 建成，只搬对 `:app` **零耦合**的 6 个文件 / 4,008 行
> （`BranchbaseIcons` 3,714 + `TintChip` / `TintTag` / `LoadState` / `LocalizedText`(+Compose) 294），
> `:app` 源码零改动。**B2b 已落地（versionCode 443）** —— 阴影对 + `CardSurface` / `DrawerOptionRow`
> 4 个文件 / 691 行搬入，行为零变化；**本批改变了模块 ABI**（新增三个公开符号，其中
> `LocalIsDarkTheme` 的声明是从 `:app` 的 `Theme.kt` 搬过来的 —— 434 / 436 的「零耦合」审计漏了它）。
> **B3 部分落地（versionCode 444）** —— 新建 `:feature-browse`（namespace `com.branchbase.browse`，主源集零依赖），
> 搬入两块真正零耦合的纯件（外跳守卫 `UriSchemeGuard` 19 行 + 面包屑纯函数 `BreadcrumbPath` 109 行）
> 并落下 §4.1 的四组接口（`BrowseEngine` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator` + `CachedJson`）。
> **B3 余下已在 `versionCode 445` 落地**（D6 三件事已裁决）：① 模块只返回 key（`BrowseTextKey` /
> `BrowseText`），壳映射成自己的 `R.string`；② core 收口函数搬进新模块 `:core-json`（`optNonNullString`
> + 认码 / `engineErrorStatus`，单一真源不变）；③ `RepoPage` / `RepoDeepLink` 从仓库壳拆出搬进模块。
> `SearchQuery` / `SearchType` / `SearchTarget` / `RepositoryModels` 全部进 `:feature-browse`，
> `:app` 只留同名薄封装与扩展属性（调用点零改、行为零变化）。裁决与落地细节见 §5 与 §8。
> **B4 已拆三单（用户裁决）**：**B4a 已在 `versionCode 446` 落地** —— `MarkdownBody`（604 行）搬进
> `:feature-browse`，模块挂 compose 编译器插件 + `:theme-api` / `:ui-kit` / material3 依赖，两处文案改走
> `LocalBrowseStrings`（模块只出 key、壳映射成 `R`）；**446 的提交漏暂存模块文件的两处编辑（模块仍 import
> `com.branchbase.R` → CI 编译失败），`versionCode 447` 补上**（已推送的提交不改写）；
> **B4b 已在 `versionCode 448` 落地**（`ReadmeWebView` 能力注入 + 首次定义 `BrowseEnhancements` / `TranslateHost` /
> `ImageHost` / `BrowseServices` / `BrowseFonts` / `BrowseFontPick`）；**B4c1 = 452**（读设置的 3 个组件 + `Motion.kt` / `MotionLevel.kt`）已落地，
> **B4c2 = 453**（`Theme.kt` / `ThemeMode` / `ThemeRuntime`）已落地。
> **B5a 已在 `versionCode 454` 落地**（Issue 详情只读内容搬进 `:feature-browse`，数据 + 可空写回调 + 两个插槽）；
> **B5b 已在 `versionCode 455` 落地**（PR / 提交详情只读内容搬进 `:feature-browse`，数据 + 可空写回调 + 正文插槽；
> 四个共用件定了归属：`ListPagingFooter` / `DiffLineRow` + `parseUnifiedDiff` / `stateColor` 进模块、`iconTap` 进 `:ui-kit`）。
> **B5 由本会话按用户授权（2026-12-05）自行拆成 B5a / B5b / B5c**（B5b = 455 PR / 提交详情、B5c = 456 独占字符串搬 `res`）。
> **B5c 已在 `versionCode 456` 落地**（62 个独占键的字符串成对搬进模块的 `res`；键分成共享 / 独占两族，
> 独占键由模块读自己的 `R`，共享键仍由壳映射）—— **B5 三单全部落地**。
> **B6 由本会话按用户授权（2026-12-05）自行拆成 B6a–B6e**（按符号审完：五个页面的注入面互不相同，
> 合计约 8,500 行候选，一单做不完）：**B6a 已在 `versionCode 457` 落地**（仓库概览页只读内容 +
> 14 个独占键 + 模块第一次有复数读法）；B6b = 458（列表行卡 / 文件树 / 分页纯函数）、
> B6c = 459（搜索页）、B6d = 460（首页 / 常用仓库页）、B6e = 461（文件查看器只读块）；**B7 顺延到 462**。
> **B2 的其余部分（读设置的 3 个组件、271 个字符串、包名收敛）留到 B3 余下 / B5 / B6 / B7**。
>
> 依据：`PLAN.md` §二.3 / §二.4 / §五.3、`docs/specs/BUILD-NOTES.md` §10.3 / §10.6。
> 本文所有计数都可对着 `HEAD c9e34d0` 复现（口径写在 §1.6）。

## 0. 结论摘要

1. **不能按「整文件搬页面」直接抽。** 只读子集里 `RepositoryFileViewer` / `RepositoryDetailScreens` /
   `RepositoryListScreens` / `IssueDetailScreen` / `RepositoryOverviewScreen` 同时含只读渲染与写链路
   （编辑器 / 草稿 / 提交、PR 合并、推任务、评论 / reaction、star）；仓库页壳 `RepositoryScreen`
   （2,582 行，不在只读子集）整文件就是 Git 工作台。文件级搬迁会把写链路一起带进 lite 模块。
2. **页面依赖的不是一个 `:core`，而是 13 个 `:app` 内部包。** 除引擎（`RustBridge`）外，
   还依赖 `ui.theme` / `ui` 公共件 / `ui.icons` / `ui.navigation` / `ui.settings` / `ui.log` /
   `ui.decision` / `ui.profile` / `ui.auth` / `ui.adaptive` / `ui.translate` / `cache` 与 `R`。
   所以「只依赖 `:core` 的接口」必须先把共享 UI / 资源与引擎接口拆出来，否则抽出来的模块会反过来依赖 `:app`。
3. **资源是第二道硬阻塞。** 全仓 2,287 条资源（2,266 `string` + 20 组 `plurals` + 1 个 `string-array`，
   i18n 门禁口径）都只在 `:app` 里，且
   `android.nonTransitiveRClass=true`、105 个 Kotlin 文件直接 `import com.branchbase.R`。
   目标页面用到的 338 个资源键里，只有 67 个同时被非目标页使用，其余 271 个是页面独占 ——
   「整份 res 搬到共享模块」与「按页面搬字符串」都要先定 R 类口径。
4. **建议顺序**（每批一个 versionCode，可独立回滚）：
   `:theme-api` 纯令牌 → `:ui-kit`（组件 / 图标 / 字符串）→ `:feature-browse` 数据与模型 →
   README → Issue / PR 只读 → 搜索 / 首页 → `:app` 依赖倒置 → 最后才建 `:appLite` 壳。
5. 本轮把 `PLAN.md` §五.3（lite 范围）与 §五.5（主题 / 资源归属）按本文 §2 / §3 的裁决记账。

## 1. 现状核验（2026-12-04，`HEAD c9e34d0`）

### 1.1 模块现状

| 模块 | 类型 | 说明 |
|---|---|---|
| `:app` | application | 251 个 Kotlin 文件 / 95,165 行；所有页面与业务都在这里 |
| `:editor` | library | 代码编辑器（EditText 打底，写链路） |
| `:translate` | library | 沉浸式翻译（README 正文的可选增强） |
| `:downloader` | library | 下载器（lite 应去掉） |
| `:imageviewer` | library | 全屏看图（README 图片的可选增强） |
| `:joblogs` | library | Actions 日志解析（lite 应去掉） |

**没有** `:feature-browse` / `:appLite` / `:theme-api` / Kotlin 版 `:core`。
`PLAN.md` 里的「`:core`」在仓库里指 Rust 引擎 `core/`（见 `docs/specs/i18n-migration.md` 的 `:core（Rust）`），
不是 Gradle 模块；`:feature-browse` 要调引擎必须由 `:app` 注入接口，不能反向依赖 `:app`。

### 1.2 目标页面组（只读范围）

| 组 | 文件 | LOC | R 键（仅本组用 / 总数） |
|---|---|---|---|
| 首页 / 浏览 | `ui/home/` 5 个文件（`HomeScreen`、`FrequentReposScreen`、两个 store 与 `TodoState`） | 2,054 | 49 / 55 |
| 搜索 | `ui/search/` 6 个文件（含纯逻辑 `SearchQuery`、枚举 `SearchType`、`SearchTarget`） | 2,767 | 64 / 68 |
| 仓库只读 | `ui/repository/` 13 个文件：`RepositoryOverviewScreen`、`RepositoryDetailScreens`、`RepositoryListScreens`、`RepositoryFileViewer`、`RepositoryModels`、`ReadmeWebView`、`MarkdownBody`、`IssueDetailScreen`、`DetailScaffold`、`ListPaging`、`RepoAccessHint`、`RepoAccessKind`、`Feedback` | 10,614 | 217 / 224 |
| 合计 | 24 个文件 | 15,435 | 271 / 338 |

（`ui/repository` 全包是 70 个文件 / 30,334 行；上表只是本轮点名的只读子集，写链路文件不在内。）

### 1.3 依赖矩阵（每个组 import 的 `:app` 内部包 → 次数）

| 包 | 首页 | 搜索 | 仓库只读 | 说明 |
|---|---:|---:|---:|---|
| `ui.theme`（+ `ui.theme.morph`） | 9 | 13 | 36 | 令牌 / 调色板 / 动效 / 字体 |
| `ui`（公共组件、`LocalizedText`） | 6 | 11 | 18 | `CardSurface`、`TintChip`、`FloatingCard` 等 |
| `core`（+ `core.fonts`） | 7 | 5 | 24 | `RustBridge`、`optNonNullString`、会话 / 偏好 / 头像 |
| `cache` | 6 | 2 | 22 | `SearchCacheManager`、`PageCache`、`PreloadStore` |
| `ui.navigation` | 3 | 1 | 22 | `BranchbaseLazyColumn`、`LiveBackdropGate`、返回栈 |
| `ui.icons` | 2 | 1 | 8 | 本地 `ImageVector` 清单（3,714 行） |
| `ui.log` | 2 | 1 | 8 | `Logger` |
| `ui.settings` | 2 | — | 4 | `FontRuntime` / `motionLevel` |
| `ui.decision` | — | — | 24 | 写链路（提交 / 合并 / 删除 / PAT） |
| `ui.profile` | 1 | — | 9 | `SubPage`、提交模式 |
| `ui.auth` | — | — | 1 | 密钥创建链接 |
| `ui.adaptive` | — | — | 2 | 尺寸档位 |
| `ui.translate` | — | — | 1 | 翻译浮层 |
| `translate`（模块） | — | — | 7 | README 正文翻译 |
| `editor`（模块） | — | — | 1 | 文件查看器里的编辑器 |
| `imageviewer`（模块） | — | — | 1 | README 图片弹层 |
| `R` | 2 | 3 | 11 | 资源 |

### 1.4 只读 / 写混装证据（文件级搬迁会带出写链路）

> 只读子集内有 5 个文件混装；`RepositoryScreen`（2,582 行）不在子集，单列作对照。

| 文件 | 写链路 | 证据（符号） |
|---|---|---|
| `ui/repository/RepositoryScreen.kt`（2,582 行，**不在只读子集**） | Git 工作台 / star / fork / 合并 | `createFork`、`mergeFlow`、`setStar`、`commitMode`、`StageCommitScreen` 等 9 个 `ui.decision` 入口 |
| `ui/repository/RepositoryFileViewer.kt`（1,530 行） | 编辑器 / 草稿 / 提交 | `putContents`、`commitFiles`、`saveDraft`、`BranchbaseCodeEditor`、`OfflineConflictScreen` |
| `ui/repository/RepositoryDetailScreens.kt`（803 行） | PR 合并 | `PrMergeScreen`、`mergeOpen`、`mergeFeedback` |
| `ui/repository/IssueDetailScreen.kt`（1,491 行） | 评论 / reaction / 删除 | `createIssueComment`、`deleteIssueComment`、`patchCommentBody`、`toggleReaction` |
| `ui/repository/RepositoryOverviewScreen.kt`（768 行） | star | `starBusy`、`starCount` |
| `ui/repository/RepositoryListScreens.kt`（1,958 行） | 推任务 / 提交文案 | `pushJob`、`commitMessage` |

结论：只读抽取是**函数级拆分**，不是文件移动。每个页面先拆成「只读渲染 + 写入口回调」，
写链路留在 `:app`；这也是 `:appLite` 能只拿只读页的前提。

### 1.5 资源现状

- `app/src/main/res/values/strings.xml`：2,287 条资源（2,266 `string` + 20 组 `plurals` + 1 个 `string-array`）；
  `values-en` 是逐条镜像。
- `android.nonTransitiveRClass=true`；105 个 Kotlin 文件 `import com.branchbase.R`。
- 目标页面用到 338 个资源键，其中 271 个只被这三组使用、67 个同时被其它页面使用。
- 全仓 `getIdentifier` 0 处、无 `res/raw`、无 `keep.xml`；`isShrinkResources` 已开；
  baseline profile 只认 `app/src/main/baseline-prof.txt` 与 `app/src/main/baselineProfiles/baseline-prof.txt`。

### 1.6 计数口径

- LOC = `wc -l`；R 键 = 正则 `R.(string|plural|array|drawable|color|dimen|style|xml|mipmap).<name>` 去重；
- 依赖次数 = 每个文件 `import com.branchbase.*` 去重后按包累计（同一包的多个符号只算一次）；
- 「共享键」= 该键在至少一个非目标页面文件里也出现。

## 2. 裁决 A：lite 能力范围（回答 `PLAN.md` §五.3）

| 能力 | 标准版 | lite | 承载方式 |
|---|---|---|---|
| 首页 / 浏览、仓库概览、文件树只读 | 有 | **保留** | `:feature-browse` |
| 搜索（代码 / 仓库 / Issue / PR / 用户 / 提交 / 主题） | 有 | **保留** | `:feature-browse` |
| README / Markdown 正文 | 有 | **保留** | `:feature-browse` |
| Issue / PR 只读详情与列表 | 有 | **保留**（评论 / reaction / 合并等写入口不搬） | `:feature-browse` |
| 通知列表 | 有 | **保留**（不属第一刀；见下） | 后续单（`:feature-notify` 或留在 `:app`） |
| 编辑器 / 草稿 / 提交 / 下载 / Git 工作台 | 有 | **去掉** | 留在 `:app`（`:editor` / `:downloader` 不进 lite） |
| 翻译（README 正文） | 有 | **去掉**（可后续按需打开） | `:feature-browse` 只认 `TranslateHost?` 接口，lite 传 null |
| 图片放大 | 有 | **保留但降级**（点图可外开浏览器） | `ImageHost?` 接口；lite 不依赖 `:imageviewer` |
| 动效 / 主题切换 | 有 | **保留**（跟随 `UiProfile`） | `:theme-api` / `:ui-kit` |

两类需要产品点头、但不阻塞第一批的项：

- **通知是否进 lite**：不进 `:feature-browse` 第一刀；lite 第一版可以先没有通知页（登录后直接首页）。
  如果产品要保留，按 `:feature-notify` 单独一批，不塞进浏览模块。
- **图片放大降级**：lite 默认不装 `:imageviewer`，README 图片点击走系统浏览器；标准版仍用原查看器。

## 3. 裁决 B：共享 UI 与资源归属（回答 `PLAN.md` §五.5）

### 3.1 三个方案

| 方案 | 做法 | 代价 | 结论 |
|---|---|---|---|
| A. 资源覆盖 | 只做 `values-*` / 主题资源覆盖，不拆模块 | 页面代码仍在 `:app`，`:appLite` 无法复用 | 只适合纯换肤，**不满足** lite |
| B. 模块抽取（选定） | `:theme-api` 纯令牌 + `:ui-kit` 组件 / 图标 / 字符串；`:feature-browse` 依赖两者 | 一次性搬迁 + R 类口径调整 | **采用** |
| C. 全局 `:res` 模块 + `nonTransitiveRClass=false` | 所有资源进一个模块，App 与模块共用合并后的 R | AGP 9 不保证该开关长期存在；R 类变大；增量编译变慢 | 不采用 |

### 3.2 选定口径

1. **`:theme-api`（纯接口 / 令牌 + 默认板）**：先搬 `Color.kt`（186 行）、`ThemePalette.kt`（337）、
   `HighContrastPalettes.kt`（51）、`UiProfile.kt`（75）、`TintRole.kt`（96）共 745 行 ——
   只依赖 Compose 的 `Color` / `CompositionLocal`，**不碰 `R`、不碰设置与头像**。
   `Theme.kt`（234）/ `Motion.kt`（629）/ `ThemeRuntime.kt`（41）留到第二批，因为它们读设置与窗口。
2. **`:ui-kit`**：公共组件（`CardSurface`、`TintChip`、`TintTag`、`FloatingCard`、`CardSegments`、
   `DrawerOptionRow`、`LoadState`、`LocalizedText`，约 829 行）+ `ui/icons`（3,714 行 ImageVector 清单）+
   目标页面独占字符串（271 个键）。
3. **R 类保持 `nonTransitiveRClass=true`**：搬到模块的文件改用模块自己的 `R`
   （`import com.branchbase.uikit.R`），`:app` 继续用 `com.branchbase.R`。
   共享的 67 个键**只保留一份**（放 `:ui-kit`），`:app` 里改为 `import com.branchbase.uikit.R` 引用；
   不复制、不建两套 `strings.xml`。
4. **字符串按「谁独占谁拥有」分批搬**：第一批只搬 271 个页面独占键；67 个共享键在对应页面搬走时
   一起迁到 `:ui-kit`，迁的时候把 `:app` 的引用改成模块 R。`values` / `values-en` 成对搬，
   `check-i18n.py --root .` 覆盖新模块。
5. **不变量**：`getIdentifier` 继续 0 处；`res/raw` 不新增；baseline profile 仍只放 `:app`；
   `isShrinkResources` 不变；发布附件清单与变体注册表在 435–441 不改（`:appLite` 才进注册表）。

## 4. 裁决 C：`:feature-browse` 对外契约（依赖倒置）

### 4.1 依赖方向

```text
:app / :appLite ──► :feature-browse ──► :ui-kit ──► :theme-api
        │                  │
        │                  └──► 只读模型 / 解析 / 组合（纯 Kotlin + Compose）
        └── 注入：引擎（RustBridge）、缓存、偏好、导航、翻译 / 看图 / 编辑器能力
```

`:feature-browse` **不 import `:app` 的 `com.branchbase.ui.*` 包、不 import `RustBridge`、
不 import `SessionRepository` / `SearchCacheManager` / `:translate` / `:imageviewer` / `:editor`.**
这些全部走下面这组接口（**434 的草案；444 以「只有接口」落地，versionCode 466 已整组删除**，见下面的「落地实况」）：

```kotlin
// 引擎：只给 JSON 原文，模块自己解析（解析留在 :feature-browse，便于单测）
interface BrowseEngine {
    suspend fun get(path: String): String?          // null = 网络 / 引擎错误，由调用方展示
    suspend fun getWithHeaders(path: String, headers: Map<String, String>): String?
}

// 缓存：TTL / 账号命名空间仍由 :app 的 SearchCacheManager 负责
interface BrowseCache {
    suspend fun read(key: String): CachedJson?      // data + fresh
    suspend fun write(key: String, json: String)
}

// 偏好：主题 / 字体 / 翻译开关 / README 高度缓存等只读快照
interface BrowsePrefs {
    val darkTheme: Boolean
    val translateEnabled: Boolean
    val readmeHeight: Int?
}

// 导航：模块只描述目标，真正跳转由壳决定（lite 与标准版可以不同）
interface BrowseNavigator {
    fun openRepo(owner: String, repo: String)
    fun openFile(owner: String, repo: String, path: String, ref: String?)
    fun openIssue(owner: String, repo: String, number: Long)
    fun openPull(owner: String, repo: String, number: Long)
    fun openUrl(url: String)                        // 外跳仍走 :app 的 isSafeExternalUrl
}

// 可选增强：lite 传 null（翻译关闭 / 图片外开），标准版注入真实实现
interface BrowseEnhancements {
    val translate: TranslateHost?
    val images: ImageHost?
}
```

**为什么接口放在模块侧、实现放在 `:app`**：`:appLite` 也要能实现同一组接口，且 `:feature-browse`
不能反向依赖壳；这与 `:joblogs` / `:imageviewer` 现有做法一致（模块只认能力，实现由 `:app` 注入）。

**落地实况（466 订正）**：上面这组接口里，`BrowseEngine` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator` +
`CachedJson` 在 **444 只落了接口**（文件自己的 KDoc 写着「只有接口，没有实现，也没有调用方……B4 起按真实调用
收敛」），而 B4–B6 实际走的是 §4.2 的「壳取数、模块只渲染」—— B5a 明确记「不为它们落实现」。到 466 仍然
**零实现 / 零调用方 / 零测试**，因此**整文件删除**（`browse/BrowseContracts.kt`，73 行）。
删掉的是代码，设计意图留在本节；形状也不合用：`BrowsePrefs` 只有三个字段、`BrowseNavigator` 写死 5 个
GitHub 目的地、`BrowseEngine` 约定 JSON 原文 —— 是页面时代的快照。**真正被验证过的注入契约**是 448 起的
`BrowseServices` / `BrowseEnhancements` / `TranslateHost` / `TranslateBubbleSession` / `ImageHost` /
`BrowseFonts` / `BrowseFontPick`、三个写入口回调（`IssueDetailActions` / `PullDetailActions` /
`OverviewActions`）与 `:ui-kit` 的 `MotionSettings` / `ThemeSettings` / `ThemeFonts` —— 每一个都是先有真实
调用方才定签名。`:appLite` 与插件化（编译期 + 运行期双路，见 `PLAN.md` §五）要按真实调用**重新定义**契约，
不照这份草案实现。

### 4.3 模块契约的 ABI 口径（437 定，拆模块的收益全靠它）

拆模块对构建速度的收益**不是「模块多了就快」**，而是：
**改动不改变模块公开 API 时，依赖方（尤其是 `:app`）可以 UP-TO-DATE / FROM-CACHE，只重编被改的模块**。
反过来，只要公开签名变了，依赖链上所有模块都要重编 —— 拆了也白拆。所以：

1. **公开 API 小而稳**：能 `internal` 的就 `internal`；跨模块测试确实要用的符号才公开
   （B1 的教训：`internal` 带进模块会让 `:app` 的测试编译失败，要么改可见性、要么搬测试）。
2. **实现细节改动不要外溢到签名**：页面组合函数的参数用稳定的数据 + 回调（§4.2），
   不要把内部状态类型暴露成公开 API。
3. **每批验收记录两件事**：本批是否改变了模块 ABI；CI / Beta 的关键路径耗时
   （`gh run view <id> --json jobs`，口径见 `BUILD-NOTES` §9.1）。
4. R8 / dex / 资源压缩是 whole-program，**不会因为拆模块变短**；拆模块省的是 Kotlin 编译。

### 4.2 页面 API

页面本身仍是 Compose 组合函数，签名收敛为「数据 + 回调」：

```kotlin
@Composable fun BrowseHomeScreen(nav: BrowseNavigator, state: HomeState, actions: HomeActions)
@Composable fun SearchScreen(nav: BrowseNavigator, ...)
@Composable fun RepositoryScreen(nav: BrowseNavigator, repo: RepoRef, tab: RepoTab, ...)
@Composable fun IssueDetailScreen(nav: BrowseNavigator, ref: IssueRef, readOnly: Boolean, ...)
@Composable fun PullDetailScreen(nav: BrowseNavigator, ref: PullRef, readOnly: Boolean, ...)
@Composable fun ReadmeView(doc: ReadmeDoc, enhancements: BrowseEnhancements)
```

写入口（评论框、star、合并、编辑）**不在模块里**：标准版通过 `IssueActions?` / `RepoActions?`
回调注入，lite 传 null 即只读。

## 5. 批次计划（每批一个 versionCode、一次 CI/Beta、可独立回滚）

| 批 | 内容 | 主要文件 | 验收钉子 | 回滚 |
|---|---|---|---|---|
| **B0（本轮 434）** | 规格 + `PLAN` 记账 | 本文、`PLAN.md`、`VERSION-NOTES` | 文档门禁；无 Kotlin / Rust 变化 | 删提交 |
| **B1（435）** ✅ 已落地 | `:theme-api` 纯令牌 | 5 个文件 / 745 行（§3.2） | `:app:testDebugUnitTest` 不变；`assembleDebug`；无 R 依赖扫描（模块源码 0 处 `com.branchbase.R`） | 删模块 + 依赖，文件移回 |
| **B2a（436）** ✅ 已落地 | `:ui-kit` 里对 `:app` 零耦合的部分 | `BranchbaseIcons` 3,714 行 + `TintChip` / `TintTag` / `LoadState` / `LocalizedText`(+Compose) 294 行 = 6 文件 / 4,008 行 | `:app:testDebugUnitTest` 不变；`assembleDebug`；无 R 依赖扫描（模块源码 0 处 `com.branchbase.R`） | 删模块 + 依赖，文件移回 |
| **B2b（443）** ✅ 已落地 | 阴影对 + `CardSurface` / `DrawerOptionRow` | `CardShadow.kt` 210 + `CardShadowModifier.kt` 334 + `CardSurface` 56 + `DrawerOptionRow` 91 = 691 行 | **三颗**可见性钉子：`sigmaToMaskFilterRadius` 与 `DrawerOptionRow` 转 public、`LocalIsDarkTheme` 的声明搬进 `:ui-kit`（审计漏掉的耦合）；`CardShadowSourceTest` 改扫 `app` + `../ui-kit` 两个根、`CacheIoSourceTest` 改读模块；`:app` 测试条数不变（1733） | 同上 |
| **B3（444）** ✅ 已落地 | `:feature-browse` 骨架 + 零耦合纯件 + §4.1 接口 | `UriSchemeGuard` 19 行 + `BreadcrumbPath` 109 行（从 `RepositoryModels` **函数级**拆出）+ `BrowseContracts`（`BrowseEngine` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator` + `CachedJson`；**这一组接口已于 466 删除**，见 §4.1「落地实况」） | 纯函数断言随代码搬进模块（`UriSchemeGuardTest` 1 + `BreadcrumbPathTest` 14），接线扫描留 `:app` 并改名（`ReadmeWebViewGuardSourceTest` 5 + `BreadcrumbWiringSourceTest` 4）；`:app` 1718 / 0 / 1 + 模块 15 | 删模块 + 依赖，文件与测试移回 |
| **B3 余下（445）** ✅ 已落地 | `SearchQuery` / `SearchType` / `SearchTarget` / `RepositoryModels` 其余 + `RepoPage` / `RepoDeepLink` + 新模块 `:core-json` | D6 裁决：① 模块返回 key、壳映射 `R`（`BrowseTextKey` / `BrowseText` + `:app` 的 `browse/BrowseTextShell.kt`）；② `optNonNullString` 与认码 / `engineErrorStatus` 搬进 `:core-json`（包名仍是 `com.branchbase.core`，`:app` 的 import 零改）；③ `RepoPage` / `RepoDeepLink` 搬进模块 | `:app` **1721 / 0 / 1**（1718 + 3 条壳映射钉子）、`:feature-browse` **39 / 0 / 0**（15 + 24）、`:core-json` **14 / 0 / 0**；模块源码 0 处 `com.branchbase.R`、0 处设置 / 引擎耦合；`BrowseTextShellTest` 钉「每个 key 映射到唯一资源、中英都存在且值不同」 | 删 `:core-json` + 两个模块的依赖，文件移回 |
| **B4a（446 + 447 修复）** ✅ 已落地 | `MarkdownBody` 纯渲染 | `ui/repository/MarkdownBody.kt`（604 行）+ 新增 `browse/BrowseStrings.kt` | 模块挂 compose 编译器插件 + `:theme-api` / `:ui-kit` / material3；两处文案改走 `LocalBrowseStrings`（2 个新 key）；`MarkdownBodyTest` 20 条随代码搬进模块、`:app` 新增 `BrowseStringsWiringTest` 2 条；`:app` **1703 / 0 / 1** + 模块 **59 / 0 / 0** | 文件移回 |
| **B4b（448）** ✅ 已落地 | `ReadmeWebView` 能力注入 | `ui/repository/ReadmeWebView.kt`（1,599 行） | 首次定义 `BrowseEnhancements` + `TranslateHost` / `ImageHost`；注入引擎 `resolveLink` / 日志 / 玻璃栏安全阀 / 字体三件套 + `FontPick` / 7 个字体 Web 常量 / 正文 CSS 资产；`ReadmeInterceptGuardTest`、`ReadmeRenderUrlTest` 迁入，其余 README 测试按职责拆 | 文件移回 |
| **B4c1（452）** ✅ 已落地 | 读设置的 3 个组件 + `Motion.kt` / `MotionLevel.kt`（**用户裁决把 B4c 拆成 B4c1 / B4c2**） | `FloatingCard`（108）、`CardSegments`（113）、`CardDrawer`（167）、`theme/Motion.kt`（629）、`theme/MotionLevel.kt`（199）+ `navigation/ImeVisibility.kt`（函数级拆出） | 两处解耦：枚举不带 `labelRes`（壳侧扩展映射）、档位落盘改注入接口 `MotionSettings`；纯函数测试进模块（`:ui-kit` 7）、接线钉子留 `:app` | 文件移回 |
| **B4c2（453）** ✅ 已落地 | `Theme.kt` / `ThemeMode` / `ThemeRuntime` 随设置注入接口搬 | `theme/Theme.kt`（240 → 263）、`theme/ThemeRuntime.kt`（41 → 77）、`theme/TypographyFamily.kt`（40，新：`withFamily` 函数级拆出） | 两个注入接口 `ThemeSettings`（档位落盘）/ `ThemeFonts`（原生树字体家族：同步初值 + `Flow<Unit>` 重算信号）；`ThemeMode` 去 `labelRes`（壳侧扩展映射）；`LocalBrowseStrings` 的 provide 挑到 `MainActivity` 的根（`:ui-kit` 不能反过来依赖 `:feature-browse`）；`ThemeModeTest` 随代码进模块（`:ui-kit` 12）、`:app` 新增 `ThemeWiringTest` 9 条（`:app` 1674 / 0 / 1） | 文件移回 |
| **B5a（454）** ✅ 已落地 | Issue 详情只读（函数级拆写链路；**B5 由本会话按用户授权自行拆成 B5a / B5b / B5c**） | `IssueDetailScreen` 的只读部分 → 模块新文件 `ui/repository/IssueDetailContent.kt` | 只读分支测试（模块 10 条纯函数）+ 标准版写入口回归（`:app` 的 `IssueDetailShellWiringTest` 4 条）；真机 open / closed 状态未验（识屏不可用） | 文件移回 |
| **B5b（455）** ✅ 已落地 | PR / 提交详情只读 | `RepositoryDetailScreens` 的只读部分 → 模块新文件 `ui/repository/PullCommitDetailContent.kt`；合并子页 `PrMergeScreen`、「拉到本地解决」真正打开决策页的那一步、本地仓库探测、两个分页请求留 `:app` | 模块 6 条纯函数 + `BranchDiffTest` 15 条随代码搬 + `:app` 的 `PullDetailShellWiringTest` 4 条（含四个共用件的归属） | 文件移回 |
| **B5c（456）** ✅ 已落地 | 目标页独占字符串搬进模块 `res` | 重新审过 107 个 key：**62 独占 / 45 共享**；`feature-browse/src/main/res/values{,-en}/strings.xml` 各 62 条，`:app` 的两份同步删掉；键分两族（`BrowseTextKey` 共享 / `BrowseOwnedKey` 独占） | `check-i18n.py --root .`（自动覆盖新模块）+ 模块 `BrowseOwnedTextTest` 2 条 + `:app` 的 `BrowseTextShellTest` / `BrowseStringsWiringTest` 各 +1 | 字符串移回 |
| **B6a（457）** ✅ 已落地 | 仓库概览页只读内容（**B6 由本会话按用户授权自行拆成 B6a–B6e**） | `RepositoryOverviewScreen` 的只读渲染 → 模块新文件 `ui/repository/OverviewContent.kt`；取数 / 首帧快照 / README 持有者留 `:app` | 模块 `OverviewContentTest` 2 条纯函数 + `:app` 的 `OverviewShellWiringTest` 4 条；`:app` 全量测试 + 真机冒烟（未验） | 文件移回 |
| **B6b（458）** ✅ 已落地 | 仓库列表行卡 + 文件树渲染 + 分页纯函数 | 模块新文件 `ListRows.kt`（`IssueRow` / `PullRow` / `CommitRow` / `WorkflowRow` / `ReleaseRow` / `UserRow` / `ForkRow` / `FileTreeRow` / `BreadcrumbBar` / `CrumbFlow`（**494 起**换成 `PathFilterBar`，面包屑折行下线）/ `ParentFolderRow` / `ListLoading` / `ListEmpty` / `AccessAction` / `stateLabelKeyOrNull`）+ 新文件 `RelativeTime.kt`（相对时间的真源；壳里的 `shortTime` 变成键 → 壳资源的薄封装）+ `ListPaging.kt` 整文件 + `DetailScaffold.kt` + `RepoAccessKind.kt`；8 个取数页与失败卡 `ListError` 留 `:app` | `PullDetailShellWiringTest` 第四条改成钉模块；`SystemBarInsetsTest` / `BreadcrumbWiringSourceTest` / `CodeFolderBackTest` 的扫描路径改读模块；`StateLabelTest` 随代码搬并改断键；`:app` 新增 `ListRowsShellWiringTest` 4 条 | 逐件移回 |
| **B6c（459）** ✅ 已落地 | 搜索页只读内容 | 模块新文件 `ui/search/SearchRows.kt`（结果项行 / 骨架 / 页脚 / 计数条 / 搜索卡与徽标条 + 6 个结果模型 + 5 个 `parse*`）+ 新文件 `ui/search/SearchOptionsContent.kt`（选项抽屉 + `optionBadges` + 两张纯表）；`SearchScreen` 取数容器、`SearchOptions` / `SearchOptionStore` / `SearchViewModel` 留 `:app`（2,257 → 493 行） | 46 个独占键（其中 10 个原本是共享键）成对搬进模块 `res`（各 80 → 126 条）+ 5 个共享键进 `BrowseTextKey`（只有壳在读的 6 个空态键不进表）；`:app` 新增 `SearchRowsShellWiringTest` 4 条、`SearchTypeRoleTest` 随代码搬进模块、`ImeInsetsTest` / `MorphWiringTest` / `LargeTextLayoutTest` / `I18nUiTextTest` 改根或改断言 | 逐件移回 |
| **B6d（460）** ✅ 已落地 | 首页 / 常用仓库页只读内容 | 模块新文件 `ui/home/FrequentRepoRows.kt`（常用仓库页 5 个组件）+ `ui/home/HomeRows.kt`（`RepoBadges` / `ActivityItem` / `langColor` / `RepoSummary` / `Activity` / `parseRepoList` / `parseActivities`）+ `TodoState.kt` 整文件；`HomeScreen` 本体（1,167 → 984 行）与 `FrequentReposScreen` 本体（565 → 226 行）与两个 store 留 `:app` | 13 个独占键成对搬进模块 `res`（各 126 → 139 条）+ 2 个共享键进 `BrowseTextKey`；**本单没有独占复数键**（`home_todo_pending` 的唯一引用点在留壳的折叠头里，模块零调用方，按 §6 不建表）；`:app` 新增 `HomeRowsShellWiringTest` 4 条 | 逐件移回 |
| **B6e（461）** ✅ 已落地 | 文件查看器只读块 | 模块新文件 `ui/repository/FileViewerReadOnly.kt`：`FeedbackBar`（转 public）+ `parseLineRange` + 函数级拆出的只读正文 `FileViewerReadOnlyBody` 与顶栏 `FileViewerTopBar`；`FileViewerScreen` 本体（编辑器 / 草稿 / 提交 / 13 个决策页）留 `:app`（1,530 → 1,419 行） | `:app` 新增 `FileViewerReadOnlyShellWiringTest` 4 条；`FileEditorDraftTest` / `FileViewerThemeTest` / `EmphasisSurfaceColorTest` 改读模块文件（`FileEditorWiringTest` 钉的本体留壳，一行未改） | 逐件移回 |
| **B7a（462）** ✅ 已落地 | 模块不再向壳要它自己已经有的东西 + 模块内删重复（**B7 由本会话按授权拆成 B7a / B7b / B7c**） | 三个内容页的 `relativeTime` 形参；`ResultCountBar` 的 `unit` / `role`；`SearchRows` 的私有 `langColor` / `formatCount`；`SearchOptionsContent` 的 9 个颜色字面量 | 两颗壳接线钉子改成反向断言（壳不许再注入相对时间 / 不许自己算语义色）；`SearchRowsShellWiringTest` 钉「模块不许再抄一份语言色与计数格式化」；八项单测条数与 461 逐条相同 | 恢复形参与两份私有函数 |
| **B7b（463）** ✅ 已落地 | `ui/theme/morph/` 整包搬进 `:ui-kit` + 收回 `toggleIcon` 插槽 | 6 文件 / 1,576 行（逐字节搬）+ 8 个测试文件 / 52 条随搬 | `SearchRowsShellWiringTest` 的禁词与插槽断言翻面、`MorphWiringTest` 的路径改读 `../ui-kit/…` 且「壳里恰好一处」翻成「模块里必须有一处、壳里不许有」；`:app` 1669 → 1617、`:ui-kit` 12 → 64 | 文件移回 |
| **B7c（464）** ✅ 已落地 | 包名收敛：`:ui-kit` → `com.branchbase.uikit*`、`:theme-api` → 扁平 `com.branchbase.theme`；`PLAN` 推进到 `:appLite` 壳 | 42 个文件搬目录 + 42 个 `package` 改写；547 条 import / 130 个文件按**符号**改写；40 条补的 import；`baseline-prof.txt` 6 条、`tools/icons/generate.py` 3 处 | 21 颗按路径钉子（15 个测试文件）改根；`ThemeConvergenceTest` 先补三个根的存在性断言（否则改名后静默空过）；八项单测与 463 逐条相同；两个包 `aapt2` 与 `apk-stats` 四项 | 改回原包名 |

**每批的共同门禁**：`cargo test`（未改 Rust 时只跑基线）→ `:app:testDebugUnitTest` + 相关模块测试 →
`assembleDebug` + `assemblePerfBeta`（分开跑）→ `aapt2` versionCode → `apk-stats.py` →
i18n / EN 门禁 → 真机冒烟（HOME / 仓库 / README / Issue / 搜索 / 返回栈）→ CI / Beta 全绿再进下一批。

## 6. 风险与门禁

| 风险 | 处理 |
|---|---|
| 模块里 `internal` 不可见，现有测试直接调用 | 测试随代码搬到模块的 `src/test`；跨模块需要公开的 API 明确写 `public`（B3 逐条核） |
| 源码扫描测试用相对路径（`File("src/main/java/...")`） | 随文件搬到模块测试目录，路径改为模块相对路径；`:app` 侧不再保留重复扫描 |
| 资源合并 / 命名冲突 | 新模块 `namespace` 独立；字符串键全仓唯一（i18n 门禁会报重复）；不新增 `res/raw` |
| R8 / `isShrinkResources` 误删 | 迁移后跑 `apk-stats.py` 四项断言；新增 keep 规则必须带理由；`getIdentifier` 保持 0 |
| baseline profile 路径 | 仍只认 `:app` 的两处；模块方法进 profile 时，规则文件不变，条目按类名写 |
| 主题 / 设置耦合 | `:theme-api` 只放纯令牌；读设置留在 `:app` 的 `ThemeRuntime`，通过 `BrowsePrefs` 注入 |
| API 面过早固化 | 接口先按 §4.1 草案落地，B3 之后再按真实调用收敛；不预先加没有调用方的能力 |
| 拆了模块但 `:app` 仍每次全量重编 | 公开 API 小而稳（§4.3）；每批记录「是否改了 ABI」+ CI 关键路径耗时；能 `internal` 的不公开 |
| 页面级写链路被带出 | 每个文件先列写符号（§1.4），只搬只读渲染；写入口用可空回调注入 |

## 7. 本轮不做

- 不 `include(":feature-browse")` / `:appLite` / `:theme-api` / `:ui-kit`；
- 不搬任何 Kotlin 文件、不改 `res/`、不改 Gradle 依赖图；
- 不改变体注册表 / 发布附件清单 / workflow；
- 不动 401–433 的任何契约与 `v2.0.1` 已发布资产。

## 8. 下一步

**B1（`:theme-api` 纯令牌）已在 `versionCode 435` 落地**（745 行搬入、`:app` 依赖它、行为零变化；
两个源码扫描测试留在 `:app` 但路径改读 `../theme-api/src/main/java/…`；baseline profile 的
`ThemePaletteKt` 条目不用改，FQN 未变）。

**B2a 已在 `versionCode 436` 落地**：`:ui-kit` 建成，只搬**对 `:app` 零耦合**的 6 个文件 / 4,008 行
（`BranchbaseIcons` 3,714 + `TintChip` / `TintTag` / `LoadState` / `LocalizedText`(+Compose) 294），
`:app` 源码零改动、包名不变（split package）；`tools/icons/generate.py` 的输出路径同步到模块。
**为什么没有按本文 §5 的 B2 字面范围一次做完**（审计结论，2026-12-05）：

1. `CardSurface` / `DrawerOptionRow` 依赖 `CardShadow.kt` / `CardShadowModifier.kt`，其中
   `sigmaToMaskFilterRadius` 是 `internal` 且被 `:app` 的测试引用，`CardShadowSourceTest` /
   `CacheIoSourceTest` 还按路径扫这两个文件 —— 搬走要么改可见性、要么改测试位置（`:app` 条数会变）；
2. `FloatingCard` / `CardSegments` / `CardDrawer` 依赖 `Motion.kt` 的 `ElementMotion` /
   `rememberPressFeedback` → `MotionRuntime`，而 `MotionLevel.kt` 里 `import com.branchbase.R` 与
   `ui.settings.motionLevel` —— 要搬就得先定**设置注入接口**，那属于 §4.1 五组接口的一部分，
   不该在 B2 临时发明；
3. 271 个页面独占字符串：页面 B5 / B6 才搬，现在搬会让 `:app` 页面混用两套 R 类；
4. 包名收敛（`com.branchbase.uikit` / `com.branchbase.theme`）与 `:app` 依赖倒置是同一件事，
   放在 B7 一次做，避免两次全仓改 import。

**B2b 已在 `versionCode 443` 落地**：阴影对 `CardShadow.kt` / `CardShadowModifier.kt` +
`CardSurface` / `DrawerOptionRow`（4 个文件 / 691 行）搬进 `:ui-kit`，行为零变化、包名不变
（split package）。与 434 / 436 审计的出入（**多一颗钉子**）：`LocalIsDarkTheme` 的声明原本在
`:app` 的 `Theme.kt`，阴影引擎要读它（深色下换 `ShadowTintDark` 并按 `DARK_ALPHA_SCALE` 压一档），
跨模块读不到 —— 所以把**声明**搬进 `:ui-kit`（新增 `theme/IsDarkTheme.kt`），包名 / 默认值 / FQN 都没变，
`:app` 的 provide 点与 8 处引用一行未改，`:app` 侧只删掉 `Theme.kt` 里的那一行声明。
另两颗按审计处理：`sigmaToMaskFilterRadius`（`:app` 的 `CardShadowSpecTest` 引用）与
`DrawerOptionRow`（`:app` 8 处调用点）由 `internal` 转 public —— **本批因此改变了模块 ABI**
（新增三个公开符号，见 §4.3）。两个源码扫描测试留在 `:app`：`CardShadowSourceTest` 改扫
`app` + `../ui-kit` **两个根**（只扫 `app/` 的话「模糊只有一个出口」会变成「一个都没有」，
且 `:ui-kit` 会成为绕过四参数的盲区），`CacheIoSourceTest` 改读模块里的 `CardSurface.kt`；
`:app:testDebugUnitTest` 条数不变（1733 / 0 / 1 skipped）。

**B3 已在 `versionCode 444` 部分落地**：新建 `:feature-browse`（namespace `com.branchbase.browse`、
compileSdk 36 / minSdk 24 / Java 17，**主源集零依赖** —— 两块纯件只用 Kotlin 标准库，接口只有 `suspend`），
搬入两块真正零耦合的纯件 —— `ui/repository/UriSchemeGuard.kt`（19 行，`isSafeExternalUrl` 由 `internal`
转 **public**：`:app` 的 `ReadmeWebView` 两处调用点跨模块读不到 `internal`）与
`ui/repository/BreadcrumbPath.kt`（109 行，`Crumb` / `CrumbLayer` / `breadcrumbLayers` / `CrumbLine` /
`wrapCrumbs` / `CrumbRow` / `crumbRows`，从 `RepositoryModels.kt` 1,383 → 1,280 行**函数级**拆出，
无 `R` / 无 `Context` / 无 core 收口函数；**versionCode 494 起**代码页路径行改成可编辑输入框，这一块没有调用方已删除，取代它的是同目录的 `PathMatch.kt`）；并落下 §4.1 的接口 `browse/BrowseContracts.kt`
（`BrowseEngine` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator` + `CachedJson`）——
**只有接口，没有实现也没有调用方**，页面 B4–B6 才搬。依赖方向 `:app → :feature-browse`
（B4 起才会真依赖 `:ui-kit` / `:theme-api`）；437 的交接清单从 `settings.gradle.kts` 推导，
新模块自动进 compile→package 清单，workflow 未改；`.gitignore` 补 `/feature-browse/build/`。

**B3 余下已在 `versionCode 445` 落地（D6 三件事的裁决与落地口径）**：

1. **模块怎么拿字符串 → 模块只返回 key，壳映射成 `R`**（用户裁决）。
   `LocalizedText` 携带 `@StringRes Int`，构造方必须有 `R`；模块既不带 `res`（字符串按 §3.2 随页面批次
   B5 / B6 搬），也不返回「key 字符串 + 壳查表」那种两层结构，而是：
   - 模块侧 `browse/BrowseText.kt`：`enum BrowseTextKey`（54 个 key，命名口径 = 资源键大写）+
     `data class BrowseText(key, args)`（参数可嵌套 `BrowseText`）；
   - 壳侧唯一映射点 `:app` 的 `browse/BrowseTextShell.kt`：穷尽 `when` 把 key 映射成 `R.string`
     （漏一个 key 编译不过），`BrowseText.toLocalizedText()` 递归转成 `LocalizedText`；
   - 模型层因此改名的符号（**`:app` 侧全部有同名薄封装 / 扩展属性，调用点一行未改**）：
     `SearchType.labelRes` → `labelKey`、`CommentItem.badgeRes` → `badgeKey`、`RepoRelation.labelRes` →
     `labelKey`、`RepoPage.labelRes` → `labelKey`、`TimelineEntry.Event.text: LocalizedText` → `BrowseText`、
     `pullMergeHintRes` → `pullMergeHintKey`、`pullLocalResolveHintRes` → `pullLocalResolveHintKey`、
     `friendlySearchError` → `searchErrorText`、`resultCountText` → `searchResultCountText`、
     `loadMoreText` → `searchLoadMoreText`；
   - 钉子：`:app` 的 `BrowseTextShellTest`（每个 key 映射到非 0 且互不重复的资源；按命名口径在
     `values` / `values-en` 里都存在且中英值不同；嵌套参数递归转换）。
2. **`optNonNullString` / `engineErrorStatus` 的单一真源 → 新建 `:core-json`**（用户裁决）。
   Android library，Kotlin 包名仍是 `com.branchbase.core`（split package，B7 收敛），所以 `:app` 的
   507 处 `import com.branchbase.core.optNonNullString` 与 23 处 `engineErrorStatus` 一行未改；
   baseline profile 的 `Lcom/branchbase/core/JsonExtKt;` 条目仍然有效（FQN 未变）。
   搬入 `JsonExt.kt`（整文件）与**认码**那一半（`EngineErrorCode.kt`：`EngineCodes` 由 `internal` 转
   public、`parseEngineErrorCode`、`engineErrorStatus`）；`:app` 的 `EngineError.kt` 只留「码 → 资源」
   （`CODE_TABLE` 50 处 `R.string`）与渲染（`engineErrorText` / `Context` 扩展），`parseEngineError`
   改为委托。`JsonNullConventionTest` 的「0 处裸 `optString`」扫描根加上 `:core-json` 与
   `:feature-browse`（否则新模块是盲区），`RegexHoistTest` / `ThemeConvergenceTest` /
   `FileTreeOrderTest` 的源码路径同步。
3. **`RepoDeepLink` 的归属 → 从仓库壳拆出搬进模块**（用户裁决）。
   `RepoPage`（8 项，带 `labelKey` + 日志用中文 `logLabel`）与 `RepoDeepLink`（9 字段 data class）
   从 2,582 行的 `RepositoryScreen.kt` 搬进模块的 `ui/repository/RepoDeepLink.kt`；
   `SearchTarget.toRepoDeepLink()` 随之由 `internal` 转 public（它现在和 `RepoDeepLink` 同模块）。
   `RepoDeepLinkSaver`（Compose `Saver`）与 `initialRepoPage` / `codeFolderBackTarget` 留在 `:app`。
   仓库壳的 KDoc 里那段「仓库详情页容器」说明原先挂在 `RepoPage` 上，本单归位到 `RepositoryScreen`。

**`:app` 源码改动**（搬文件避免不了的两类）：① 跨模块智能转换失效 —— `IssueDetailScreen.kt` 的
`d.milestone` 绑局部 `val`（444 的 `Crumb.target` 同一类）；② `IssueDetailScreen.kt` 两处乐观更新
构造 `TimelineEntry.Event` 的 `text` 由 `LocalizedText(R.string…)` 改成 `BrowseText(BrowseTextKey…)`；
另加 `SubPageScreens.kt` 一行 `import com.branchbase.ui.repository.labelRes`（扩展属性要显式 import）。
行为零变化。

**测试随代码搬（`:app` 1733 → 1718，新模块 15）**：两个原测试都是「纯函数断言 + 按路径扫 `:app` 源码」
的混合体，按职责拆开 —— 纯函数断言进模块（`UriSchemeGuardTest` 1 条、`BreadcrumbPathTest` 14 条），
接线扫描留 `:app` 并改名（`ReadmeWebViewGuardSourceTest` 5 条、`BreadcrumbWiringSourceTest` 4 条，
其中读模块源码的那条路径改 `../feature-browse/...`）。

**`:app` 源码改动 1 处**（搬文件避免不了）：`RepositoryListScreens.kt` 的 `CrumbFlow` 把
`crumb.target` 绑到局部 `val target` —— **跨模块后 Kotlin 不对别模块的公开属性做智能转换**
（属性可能带自定义 getter），原 `if (crumb.target != null) { … onNavigate(crumb.target) }` 编译不过；
接线测试的两条断言随之改成 `onNavigate(target)` / `target == null`。行为零变化。

**`versionCode 445` 已按上面的裁决补完 B3 余下**（本节即落地口径）。

**B4 已由用户裁决拆成三单（2026-12-05）**：原范围（README 渲染器 + 读设置的 3 个组件 + `Theme.kt` /
`Motion.kt`）按符号审完是 **约 3,550 行 / 2 个模块 / 8 类注入**，一单做不完，于是拆成
**B4a = 446 + 447 修复（`MarkdownBody` 纯渲染）**、**B4b = 448（`ReadmeWebView` 能力注入 + 首次定义
`BrowseEnhancements` / `TranslateHost` / `ImageHost`）**、**B4c（读设置的 3 个组件 + `Theme.kt` /
`Motion.kt` 随设置注入接口）**。字符串仍随页面批次（B5 / B6）搬。
**B4c 之后又被用户裁决拆成两单（2026-12-05）**：B4c1 = 452（3 个组件 + `Motion.kt` / `MotionLevel.kt`，
本节下面记落地口径）、B4c2 = 453（`Theme.kt` / `ThemeMode` / `ThemeRuntime` + 字体注入 +
`LocalBrowseStrings` 的 provide 挑到 `:app` 根）。**为什么 B4c 还要拆**：`Theme.kt` 是 `MainActivity`
的根组合，B4a 的 `LocalBrowseStrings` 就 provide 在它里面 —— 搬进 `:ui-kit` 会让 `:ui-kit` 反过来依赖
`:feature-browse`；且它读的字体档位（`FontRuntime.pick` + `composeFamily`）还没有注入接口。

**B4a 已在 `versionCode 446` 落地**：

1. **模块的 Compose 底座**：`feature-browse/build.gradle.kts` 挂上 `libs.plugins.kotlin.compose`
   （与 `:ui-kit` / `:imageviewer` / `:editor` 同款，AGP 9 内置 Kotlin 支持，不需要再写 `buildFeatures.compose`），
   并新增 `implementation(project(":theme-api"))` / `implementation(project(":ui-kit"))` /
   `implementation(libs.androidx.material3)` —— B3 / B3 余下只用到 `Color` 这个值类，所以当时刻意没挂插件。
2. **搬入 `ui/repository/MarkdownBody.kt`（604 → 609 行）**：块级 `parseMarkdownBlocks` / `toggleTaskLine`、
   行内 `inlineMarkdown`、`@Composable MarkdownBody`、`MdBlock`、`MarkdownLinkBase`。**只改两行**：
   两处直接读 `:app` 资源 ID 的写法改成 `LocalBrowseStrings.current.text(BrowseTextKey.STATE_COMPLETED / ACTION_COPY)`。
3. **新增 `browse/BrowseStrings.kt`**：`BrowseStrings` 接口（`@Composable fun text(key): String`）+
   `LocalBrowseStrings`（`staticCompositionLocalOf`，默认 `error(...)`）。
   **为什么是 CompositionLocal 而不是加参数**：加参数要改 `MarkdownBody` 的公开签名，还要每个调用点**记得传** ——
   忘了就是运行期少一句话；放进根组合（`:app` 的 `BranchbaseTheme`）provide 一次，模块里所有组合函数都能读到，
   `:app` 的 5 处调用点零改动。**为什么默认是 `error(...)`**：漏 provide 宁可当场崩，也不要静默显示成 key 名。
4. **key 与壳**：`BrowseTextKey` 新增 `STATE_COMPLETED` / `ACTION_COPY`（命名口径不变：枚举名小写 = 资源键），
   唯一映射点 `browse/BrowseTextShell.kt` 补 2 行；壳侧新增 `browse/BrowseStringsShell.kt`
   （`AppBrowseStrings`：`stringResource(key.res())`，与模型层共用同一张映射表）。
5. **测试**：`MarkdownBodyTest`（20 条纯函数断言）随代码搬进模块；`:app` 新增 `BrowseStringsWiringTest` 2 条
   （根组合必须 provide + 模块的 `MarkdownBody.kt` 不许再出现 `R` / `stringResource`）。
   **新条数口径**：`:app` **1703 / 0 / 1 skipped**（1721 − 20 + 2）、`:feature-browse` **59 / 0 / 0**（39 + 20）。
   `RegexHoistTest`（三个根）与 `ThemeConvergenceTest`（两个 `ui` 根）本来就已覆盖模块，本单无需改。
6. **验收**：两个包 `aapt2` 都是 **versionCode 446**（debug 34,617,520 B / perfBeta 17,609,336 B）；
   `apk-stats` class_defs **6,264**、icons 0、`Lcom/branchbase/*` 11、`baseline.prof` 6,085 B / profm 729 B；
   模块源码扫描 0 处 `com.branchbase.R` / 0 处设置与引擎耦合；四项门禁通过；**改变了模块 ABI**；
   真机冒烟未验（识屏不可用）。

**B4b 已在 `versionCode 448` 落地（`ReadmeWebView` 能力注入）**：

1. **搬进模块**：`ui/repository/ReadmeWebView.kt`（1,599 → 1,603 行）、`assets/github-markdown-light.css`
   （库模块 assets 会并进 APK）、7 个字体 Web 常量（新文件 `ui/theme/ReadmeFontWeb.kt`，**包名保持
   `com.branchbase.ui.theme`**，`:app` 的字体单测 import 零改）。
2. **首次定义 §4.1 草案里只有名字的两组**：`browse/BrowseEnhancements.kt`（`BrowseEnhancements` / `TranslateHost` /
   `TranslateBubbleSession` / `TranslateAssets` / `ImageHost`）与 `browse/BrowseServices.kt`（`BrowseServices` /
   `BrowseFonts` / `BrowseFontPick`）。必需能力合成一组是因为拆成 5 个参数会让组合函数与 `:app` 的 5 处调用点逐个都要传；
   可选增强另走 `BrowseEnhancements`（lite 传 `null` → 翻译资产为空、点图退化成外开浏览器且仍走外跳守卫）。
3. **9 类注入**（交接单列 8 类，审计补出第 9 类）：引擎 `resolveLink`、**鉴权头发放策略 `authorizationFor`**、
   日志（10 处）、玻璃栏安全阀、字体三件套（档位 + 字节）、`:translate` 的 7 个符号 + 悬浮球宿主、看图、正文 CSS 资产。
   **安全策略注入而不是搬**：`authorizationFor` 留在壳的 `core/AuthHeaders.kt`（下载器 / 账号检查共用同一份判据）。
4. **壳接线** `ui/repository/ReadmeShell.kt`（必须与模块入口**不同文件名**，否则两个 `ReadmeWebViewKt` 重复类）：
   同名同签名薄封装 + `AppBrowseServices` / `AppBrowseFonts` / `AppBrowseEnhancements` / `AppTranslateHost` /
   `AppBubbleSession` / `AppImageHost`；`:app` 的 5 处调用点零改动。
5. **测试按职责拆**：4 个测试文件 + 1 条纯函数断言随代码搬进模块（`ReadmeDocKeyTest` 7 / `ReadmeRenderUrlTest` 24 /
   `ReadmeInterceptGuardTest` 2 / `WenkaiFontCssTest` 3 / `absolutizeHtmlUrls` 那条）；7 个源码扫描测试的路径与断言跟着改
   （`FontWiringTest` / `GlassBackdropTest` / `AuthHeaderRedirectTest` / `ReadmeLifecycleTest` / `ReadmeReattachTest` /
   `ReadmeRenderAssetTest` / `ReadmeWebViewGuardSourceTest`）；`:app` 新增 `ReadmeShellWiringTest` 2 条。
   **新条数口径**：`:app` **1668 / 0 / 1**、`:feature-browse` **96 / 0 / 0**。
6. **验收**：两个包 `aapt2` 都是 **versionCode 448**（debug 34,617,524 B / perfBeta 17,609,336 B）；`apk-stats`
   class_defs **6,277**、icons 0、`baseline.prof` 6,075 B / profm 727 B；模块源码扫描 0 处 `com.branchbase.R` /
   0 处实现符号（`:core-json` 的 `optNonNullString` / `engineErrorStatus` 是 D6 ② 的单一真源，合法）；四项门禁通过；
   **改变了模块 ABI**；真机冒烟未验（识屏不可用）。

**B4b 的四条踩点**：① **`collectAsState()` 对普通 `Flow` 必须给初值** —— 字体档位接口因此同时给 `current()`（同步初值）
+ `pick`（变化流）；只给流的话装了文楷的用户进正文页会先按系统字体渲染一帧、下一帧档位才到 → `loadKey` 变 →
WebView 多重载一次（可见的字体闪）。② **壳侧薄封装必须换文件名**（同包同名 → 重复 facade 类）。
③ **源码扫描钉子按字面量命中 KDoc** —— 模块 KDoc 里不能写 `RustBridge` / `TranslatePage` 这类实现符号名。
④ **安全策略注入而不是搬**（见上面第 3 条）。

**给 B4b 的三条踩点**：① `ReadmeWebView` 的注入面是 **8 类**（引擎 `resolveLink`、看图、日志 10 处、玻璃栏安全阀、
字体三件套 + `FontPick` 类型、7 个字体 Web 常量、`:translate` 的 7 个符号 + 悬浮球宿主、正文 CSS 资产），
`TranslateHost` 要包住 `@JavascriptInterface` 的 `TranslateBridge`、`TranslatePage.Assets`、
`TranslatePageSnapshot` / `TranslatePageCommands` / `TranslatePagePayload` 与宿主的 `bind` / `unbind` / `update`；
② 模块与 `:app` **同包同名**的顶层声明会撞 facade 类（`XxxKt`）—— 壳侧薄封装必须放在**另一个文件名**里；
③ 模块组合函数读文案一律走 `LocalBrowseStrings`，不要再把 `R` 写回模块。

**B4c1 已在 `versionCode 452` 落地（读设置的 3 个组件 + `Motion.kt` / `MotionLevel.kt`）**：

1. **搬进 `:ui-kit`（5 个文件 / 1,216 行，包名不变）**：`FloatingCard.kt`（108）、`CardSegments.kt`（113）、
   `CardDrawer.kt`（167）、`theme/Motion.kt`（629）、`theme/MotionLevel.kt`（199）；`:app` 的 import 一行未改。
2. **第 4 类耦合（交接单没提）**：`CardDrawer` 读 `ui.navigation.rememberImeVisible` → **函数级拆出**到
   `ui-kit/.../navigation/ImeVisibility.kt`（同包同签名、换了文件名）；`ImeContentHost` 与纯函数
   `navigationBarVisible` 留在 `:app`。
3. **两处解耦**：① `MotionLevel` 枚举不再带 `@StringRes labelRes`（模块不引用 `R`），显示名由壳侧扩展属性
   `MotionLevel.labelRes` 映射（与 B3 的 `RepoPage.labelRes` 同一口径）；② 档位落盘读写改成注入接口
   `MotionSettings`（`:app` 的 `AppMotionSettings` 走 `AppPrefs`，`MainActivity` 在 `MotionRuntime.init`
   **之前**装上；没装壳时是内存兜底）。
4. **壳接线**：`app/.../ui/theme/MotionShell.kt`（`AppMotionSettings` + `labelRes`）；`ThemeScreen` 加一行 import；
   `MainActivity` 加一行 `MotionRuntime.settings = AppMotionSettings`。
5. **测试**：纯函数判定随代码搬进模块（`MotionLevelTest` 7 条）；接线钉子留 `:app` 并改名 `MotionLevelWiringTest`
   （**9 条**）；5 个按路径扫被搬文件的测试把路径改成 `../ui-kit/...`（`ShimmerLazyStartTest` / `MorphWiringTest` /
   `LargeTextLayoutTest` / `GlassBackdropTest` / `ImeInsetsTest`，后者还要把「唯一读 ime inset 的文件」改成扫两个模块）。
   **新条数口径**：`:app` **1669 / 0 / 1 skipped**（1671 − 6 + 4）、`:ui-kit` **7 / 0 / 0**（模块第一次有测试）。
6. **验收**：两个包 `aapt2` 都是 **versionCode 452**（debug 34,617,465 B / perfBeta 17,625,720 B）；`apk-stats`
   class_defs **6,280**、icons 0、`baseline.prof` 6,084 B / profm 724 B；模块源码扫描 0 处 `com.branchbase.R`、
   0 处 `AppPrefs` / `SessionRepository` / `RustBridge`（`MotionRuntime` / `ElementMotion` 现在是 `:ui-kit` 自己定义的
   公开面，不再算注入符号）；四项门禁通过；**改变了模块 ABI**；真机冒烟未验（识屏不可用）。

**B4c1 的两条踩点**：① **源码扫描钉子按字面量命中 KDoc** —— 模块 KDoc 里不能写 `AppPrefs` / `ui.settings`
这类字面量（本单第一轮就被自己的新钉子扫出两处 KDoc）；② **「模块不许碰 X」的扫描钉子要留在 `:app`** ——
写在被扫的模块里会自触发（所以 `MotionLevelTest` 只留注入接口的形状断言，扫描那条在 `MotionLevelWiringTest`）。

**B4c2 已在 `versionCode 453` 落地（`Theme.kt` / `ThemeMode` / `ThemeRuntime` 随设置注入接口搬）**：

1. **按符号审出的耦合是三处 + 一处方向性**：`ThemeMode` 带 `@StringRes labelRes`（模块不能引用 `R`）；
   `ThemeSettings` 读 `AppPrefs`（模块不碰偏好存储）；`BranchbaseTheme` 读 `FontRuntime.pick` + `composeFamily`
   （模块不碰字体字节）；外加 B4a 的 `LocalBrowseStrings` provide 在 `BranchbaseTheme` 里 ——
   搬进 `:ui-kit` 会让底座反过来依赖 `:feature-browse`。四处都按「接口在模块侧、实现在壳」处理。
2. **搬进 `:ui-kit`（搬走 281 行 → 模块内 340 行 + 40 行函数级拆出，包名不变）**：
   `theme/Theme.kt`（240 → 263：`ThemeMode` + `LocalThemeMode` + `BranchbaseTheme` + M3 角色映射 + 两个注入接口）、
   `theme/ThemeRuntime.kt`（41 → 77：`ThemeRuntime` + `settings` / `fonts` 两个注入点 + 内存兜底）；
   `Typography.withFamily` 从 `:app` 的 `BranchbaseFonts.kt` **函数级拆出**到 `theme/TypographyFamily.kt`
   （纯 Compose；「档位 → 家族」的解析要读字体文件，留在 `:app`；**换了文件名**，同包同名会撞 facade 类）。
3. **两个注入接口**：`ThemeSettings { read / write }`（壳 `AppThemeSettings` 走 `AppPrefs`，
   键 `ui.theme.mode` 与进程内缓存都不变）与 `ThemeFonts { family(context) / changes: Flow<Unit> }`
   （壳 `AppThemeFonts` = `FontRuntime.pick.value.composeFamily(context)` + `FontRuntime.pick.map { }`）。
   **为什么字体接口是「同步初值 + 不带值的变化流」**：组合期第一帧就要拿到家族（B4b 踩过「只给流 → 先按
   系统字体渲染一帧」）；家族又要按 `Context` 解析，所以流只当**重算信号**，值由模块在组合期现取。
   模块侧用 `produceState` 订阅 —— `collectAsState` 会把 `Flow<Unit>` 的状态类型退化成 `Any`。
4. **provide 挑到 `:app` 根**：`LocalBrowseStrings provides AppBrowseStrings` 从 `BranchbaseTheme` 移到
   `MainActivity` 的 `setContent` 里、**`BranchbaseTheme` 之外**（登录引导那两份嵌套的 `BranchbaseTheme`
   靠 CompositionLocal 向下流一样读得到）。钉子：`ThemeWiringTest` 钉「provide 在 `BranchbaseTheme` 之前」，
   `BrowseStringsWiringTest` 钉「`:ui-kit` 的 `Theme.kt` 里不许再出现它」。
5. **壳接线**：`app/.../ui/theme/ThemeShell.kt`（`AppThemeSettings` + `AppThemeFonts` + `val ThemeMode.labelRes`）；
   `MainActivity` 在 `ThemeRuntime.init` **之前**装两个实现；`ThemeScreen` / `WelcomeScreen` / `SubPageScreens`
   各加一行 `import com.branchbase.ui.theme.labelRes`（`SubPageScreens` 已有 `ui.repository.labelRes`，
   两个同名扩展属性按接收者类型解析）。依赖：`:ui-kit` 加 `androidx.core`（`WindowCompat`）。
6. **baseline profile**：`withFamily` 的 facade 类从 `BranchbaseFontsKt` 变成 `TypographyFamilyKt`，
   补一条 `HSPLcom/branchbase/ui/theme/TypographyFamilyKt;->**(**)`（`ThemeKt` 的 FQN 未变）。
7. **测试**：`ThemeModeTest`（4 条纯函数 + 1 条注入接口形状 = 5 条）随代码搬进模块；`:app` 新增
   `ThemeWiringTest`（9 条）；5 个按路径读 `Theme.kt` 的测试跟着改（`BrowseStringsWiringTest` /
   `FontWiringTest` / `UiProfileWiringTest` / `I18nUiTextTest` 改读 `../ui-kit/...`，
   `ThemeConvergenceTest` 加第三个扫描根）。**新条数口径**：`:app` **1674 / 0 / 1 skipped**（1669 − 4 + 9）、
   `:ui-kit` **12 / 0 / 0**（7 + 5）。
8. **验收**：两个包 `aapt2` 都是 **versionCode 453**（debug 34,633,845 B / perfBeta 17,625,720 B）；
   `apk-stats` class_defs **6,286**、icons 0、`Lcom/branchbase/*` 11、`baseline.prof` 6,068 B / profm 716 B；
   模块源码扫描 0 处 `com.branchbase.R` / 0 处 `AppPrefs`·`SessionRepository`·`RustBridge` /
   `:ui-kit`·`:core-json` 0 处实现符号；四项门禁通过；**改变了模块 ABI**；真机冒烟未验（识屏不可用）。

**B4c2 的四条踩点**：① **委托属性不能智能转换** —— `val family by produceState(...)` 之后
`if (family == null) … family …` 编译不过（`Smart cast to 'FontFamily' is impossible`），先绑局部 `val`；
② **`Flow<Unit>` 不能配 `collectAsState`**（状态类型退化成 `Any`），用 `produceState` 把「同步初值 + 重算信号」
写在一起；③ **provide 挑到根之后，嵌套的主题层靠 CompositionLocal 向下流继承**，但钉子要钉
「provide 在 `BranchbaseTheme` 之外」，否则哪天被挪回主题层就又反向了；④ **baseline profile 的条目跟
facade 类名走** —— 函数级拆出换了文件名，规则要补一条。

**B5a 已在 `versionCode 454` 落地（Issue 详情只读内容，数据 + 可空写回调 + 两个插槽）**：

1. **拆单（本会话按用户 2026-12-05 的授权自行拆，不再重开）**：B5 原范围是「Issue 详情 + PR / 提交详情 +
   目标页独占字符串」。按符号审完，两个页面的注入面根本不同 —— Issue 的写链路是 6 个远端端点
   （评论 / 反应 / 删除 / 关闭 / 重开）+ 本地反应登记表，PR 的是「合并子页 `PrMergeScreen`（`ui.decision`）
   + 拉到本地解决（本地仓库探测）」；字符串搬迁还要让 `:app` 与模块混用两套 R 类并过 i18n 门禁。
   于是拆成 **B5a = 454**（Issue 详情）、**B5b = 455**（PR / 提交详情）、**B5c = 456**（独占字符串搬 `res`），
   每单一个 versionCode、一次 CI / Beta、可独立回滚。
2. **关键决策（§4.1 的四组接口怎么办）**：**不为它们落实现**。`BrowseEngine` / `BrowseCache` / `BrowsePrefs` /
   `BrowseNavigator` 至今只有接口、`:app` 侧零实现、零调用方；B5a 是第一个真要用它们的批次，按 §4.2 走
   **「数据 + 回调」** —— 壳取数（缓存新鲜度、账号命名空间、本地反应登记表都在 `:app`），模块只渲染。
   不预先发明没有调用方的 API（§6），也不把引擎 / 缓存 / `:translate` / `:imageviewer` / `:editor` 搬进模块。
3. **搬进模块**（新文件 `ui/repository/IssueDetailContent.kt`，961 行）：页头、状态徽章三态、标题 / 标签 /
   指派者 / 里程碑、主帖卡、时间线筛选条、「显示更早的评论」、评论卡、事件行、加载与失败态，
   以及纯函数 `applyReactionDelta` / `needsRichRenderer`（壳在用，public）与 `entryKey` / `filterTimeline` /
   `visibleTimelineEntries`（`internal`，模块单测用）。
4. **页面 API**：`IssueDetailContent(view: IssueDetailView, onBack, relativeTime, listBottomPadding, scrollToEnd,
   onScrollToEndHandled, actions: IssueDetailActions?, richBody, composer)`。`actions` 为 null = 只读页
   （反应行不显示「＋」且不可点、评论菜单没有编辑 / 删除、任务清单不可勾）；`richBody` / `composer`
   两个插槽把 WebView 能力与吸底输入器留在壳里；相对时间带复数，模块不碰资源 → 壳注入（默认原样透出 ISO）；
   列表底部留白由壳按悬浮栏实测占高算好传进来（与拆之前的 `BranchbaseLazyColumn` 同一口径）。
5. **留在 `:app`**（`IssueDetailScreen.kt` 1,494 → 约 700 行）：取数、6 个写端点、乐观更新、
   吸底输入器与工具栏、删除二次确认框、编辑态的 `PageBackHandler`。删掉一处死代码 `CommentShell`
   （全仓零调用方，唯一依赖的 `ReactionRow` 搬走后编不过；为它把 `ReactionRow` 公开成模块 API 更糟）。
6. **文案**：模块只出 key —— `BrowseTextKey` +32、`BrowseStrings` +2 个重载（带参数 / 模型层 `BrowseText`），
   壳映射表与实现同步补齐。**`res` 本单不搬**（B5c）：key 化已经让 lite 壳可以映射到自己的一套资源。
7. **依赖**：`:feature-browse` 加 `coil-compose`（作者头像）。
8. **测试**：模块新增 `IssueDetailContentTest`（10 条纯函数）；`:app` 新增 `IssueDetailShellWiringTest`（4 条）；
   3 个按路径读 `IssueDetailScreen.kt` 的源码钉子改读模块。**新条数口径**：`:app` **1678 / 0 / 1 skipped**、
   `:feature-browse` **106 / 0 / 0**、`:ui-kit` 12、`:core-json` 14、`:editor` 17、`:joblogs` 22、
   `:downloader` 47、`:imageviewer` 10。
9. **验收**：两个包 `aapt2` 都是 **versionCode 454**（debug 34,633,845 B / perfBeta 17,625,720 B）；
   `apk-stats` class_defs **6,294**、icons 0、`Lcom/branchbase/*` 11、`baseline.prof` 5,056 B / profm 729 B，
   四项断言通过；模块源码扫描 0 处 `com.branchbase.R`、0 处取数 / 写端点 / 实现符号；四项门禁通过；
   **改变了模块 ABI**；真机冒烟未验（识屏不可用）。

**B5a 的四条踩点**：① **`@Composable` 的文案不能放进非 `@Composable` 的回调** ——
`onLinkClick` / `onCopyCode` / `onClick` 里直接调 `LocalBrowseStrings.current.text(...)` 编译不过
（`@Composable invocations can only happen from the context of a @Composable function`），要在组合期先取好；
② **`Primer.*` 是 `@Composable` 取值** —— 搬进模块的 `statePillOf` 必须带 `@Composable`；
③ 源码扫描钉子按字面量命中 KDoc，模块 KDoc 里不能写取数 / 写端点符号名；
④ 壳侧薄封装必须换文件名（模块是 `IssueDetailContent.kt`、壳是 `IssueDetailScreen.kt`，同包同名会撞 facade 类）。

**B5b 已在 `versionCode 455` 落地（PR / 提交详情只读内容，数据 + 可空写回调 + 正文插槽）**：

1. **搬进模块**（新文件 `ui/repository/PullCommitDetailContent.kt`，673 行）：整页框（系统栏内边距）、页头、
   合并结果横幅、PR 页头（标题 / 状态点 / 合并意图）、合并入口与「拉到本地解决」入口的**渲染**、
   描述正文（纯文本那条路）、文件变更（可展开看 diff）、评审卡、对话评论卡、两段分页页脚，
   以及提交详情的页头 / 文件块 / 逐行 diff；两个纯函数 `reviewStateKey` / `diffToneOf`（`internal`，模块单测用）。
2. **页面 API**：`PullDetailContent(view: PullDetailView, onBack, onLoadMoreFiles, onLoadMoreComments,
   relativeTime, listBottomPadding, actions: PullDetailActions?, body)` 与
   `CommitDetailContent(view: CommitDetailView, onBack, relativeTime, listBottomPadding)`。
   `actions` 为 null = 只读页：两个写入口**整块不出现**（它们是「有后果的动作」，只读页不该给点不动的按钮）；
   `body` 插槽把描述正文的富文本（WebView 那一套能力）留在壳里，不给则退回纯文本。
   相对时间带复数、模块不碰资源 → 壳注入；列表底部留白由壳按悬浮栏实测占高算好传进来
   （`barAwareBottomPadding(0.dp, …)`，与拆之前的 `BranchbaseLazyColumn` 同一口径）。
3. **留在 `:app`**（`RepositoryDetailScreens.kt` 803 → 404 行）：四路取数（缓存直出 + 并行回源）、两个分页请求、
   合并子页（`PrMergeScreen`）与合并成功后的强制回源、本地仓库探测、两条日志锚点（`PR合并`）、
   `PageBackHandler(mergeOpen)`。§4.1 的四组接口仍然**不落实现**（与 B5a 同一决策）。
4. **四个共用件的归属（按符号审完再定，不为「以后可能用」发明 API）**：
   - ① `ListPagingFooter`（页脚）搬进模块（`ListPagingFooter.kt`，`internal` → public，`key` 化 5 条）；
     `ListPaging.kt` 的四个分页**纯函数**留在 `:app`（188 → 92 行）—— 它们是取数与翻页策略，
     B5b 的取数整条留在壳里，`:app` 6 个文件在用、`ListPagingTest` 直接钉口径；规格 §1.2 把 `ListPaging`
     整个列进只读清单，那一刀留给 B6。
   - ② `DiffLines.kt`（`DiffLineRow`，`internal` → public）+ `BranchDiff.kt`（`parseUnifiedDiff` / `DiffLine` /
     `DiffLineKind`）整文件搬进模块 —— PR 文件块要在模块里画 diff，而 `:app` 的分支对比 / 冲突详情 /
     本地 diff 三处也在用，两侧都要；`:app` 的调用点一行未改（包名与签名不变）。
   - ③ `stateColor` 从 `RepositoryListScreens.kt` **函数级拆出**到模块的 `StateColor.kt`（列表页 B6 才搬）。
   - ④ **审计补出的第四件**：`Modifier.iconTap`（`IconTap.kt`，`:app` 94 处调用）搬进 `:ui-kit` ——
     详情页头搬进模块后要用它，而它是纯 Compose 修饰符、只读 `:theme-api` 的 `UiProfileRuntime`，
     属于共享 UI 底座；`UiProfileWiringTest` 的扫描路径跟着改。
5. **文案**：模块只出 key —— `BrowseTextKey` +19（PR / 提交详情 14 个 + 分页页脚 5 个），壳
   `browse/BrowseTextShell.kt` 补 19 行穷尽映射；**`res` 本单不搬**（B5c）。壳侧两个扩展属性
   `pullMergeHintRes` / `pullLocalResolveHintRes` 因此没有调用方 → 删掉，`PullDetailModelsTest` 的 6 处断言
   改成「模块 key → 壳资源」（`pullMergeHintKey(...)?.res()`），仍然断言资源 ID。
6. **测试**：`BranchDiffTest`（15 条）随 `BranchDiff.kt` 搬进模块；模块新增 `PullCommitDetailContentTest`（6 条纯函数）；
   `:app` 新增 `PullDetailShellWiringTest`（4 条：模块不许碰取数 / 写链路 / 资源符号、壳必须接上写入口与插槽、
   模块与壳不同文件名、四个共用件的归属）；三个按路径扫源码的钉子改读模块（`SystemBarInsetsTest` 的整页框、
   `GitWorkbenchWiringTest` 的两个入口、`UiProfileWiringTest` 的 `iconTap`）。
   **新条数口径**：`:app` **1667 / 0 / 1 skipped**（1678 − 15 + 4）、`:feature-browse` **127 / 0 / 0**（106 + 15 + 6）、
   `:ui-kit` 12、`:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10。
7. **验收**：两个包 `aapt2` 都是 **versionCode 455**（debug 34,650,233 B / perfBeta 17,625,720 B）；
   `apk-stats` class_defs **6,301**、icons 0、`Lcom/branchbase/*` 11、`baseline.prof` 6,110 B / profm 732 B，
   四项断言通过；模块源码扫描 0 处 `com.branchbase.R`、0 处 `AppPrefs` / `SessionRepository` / `RustBridge`、
   `:ui-kit` / `:core-json` 0 处实现符号；i18n / variants / variant-matrix 门禁通过；
   **改变了模块 ABI**；真机冒烟未验（识屏不可用）。

**B5b 的四条踩点**：① **`Primer.*` 是 `@Composable` 取值** —— `stateColor` 函数级搬出来时漏了 `@Composable`
就编不过；② **壳侧薄封装必须换文件名**（模块 `PullCommitDetailContent.kt` vs 壳 `RepositoryDetailScreens.kt`；
模块 `ListPagingFooter.kt` vs 壳 `ListPaging.kt`）；③ 源码扫描钉子按字面量命中 KDoc，模块 KDoc 里不能写取数 /
写端点 / 决策页符号名；④ **`git mv` 之后必须重新 `git add`**（`DiffLines.kt` 搬走后改过，状态是 `RM`）。

**中间插了四单构建提速（versionCode 437 / 438 / 439 / 440）**，与本文的批次并行、不占 B 编号：437 修发版 workflow 的 compile→package 交接清单（补上 B1 / B2a 漏掉的 `theme-api/build` / `ui-kit/build`）、
`r8-floor` 改条件触发、本地快循环 `tools/build/fast-check.sh`、以及本文新增的 §4.3；
438 把 CI 的 `rust` 门禁也改路径触发、`dev` / `trial` 编译腿改只读缓存、
Beta 的 `package · perfBeta` 抬 JVM 内存（实验，实测 R8 段 4.5m → 3.9m）；
439 把 Beta 发布拆成两段（先发三个渠道，perfBeta 好了再补附件）；
440 把 `package-perf` 腿改只读缓存（砍掉腿尾 2.2m 的缓存上传）。
**拆模块只削 compile 段，削不动 R8**（whole-program）。

**B5c 已在 `versionCode 456` 落地（两个目标页的独占字符串搬进模块 `res`）**：

1. **重新审「独占」（B5a / B5b 把文案 key 化之后口径变了）**：模块现在出 key 的 107 个键里，
   **62 个独占**（只在模块的组合函数 / 模型里渲染）、**45 个共享**（`:app` 的页面还在用同一句）。
   判据三条：① `:app` 主源集直接引用 `R.string.<键>`（17 个，含 `action_back` / `error_load_failed` /
   分页页脚那 4 条）→ 共享；② `:app` 经壳映射渲染（搜索 18、仓库页 tab 8、账号与仓库关系 4、
   `state_completed`）→ 共享；③ 其余只在模块里渲染 → 独占。**模型层那 54 个 key 逐个判过**：
   评论徽章 5、合并提示 6、时间线事件 13 独占；搜索 18、仓库页 tab 8、关系 4 共享。
2. **搬了什么**：`feature-browse/src/main/res/values/strings.xml` + `values-en/strings.xml`（各 62 条，
   `values` = 简体中文，与 `:app` 默认语言一致），`:app` 的两份同步删掉 —— 共享键只留一份，
   不复制、不建两套 `strings.xml`（§3.2）。库模块不跑 `generateLocaleConfig`（`:downloader` /
   `:imageviewer` 同款）；`check-i18n.py --root .` 按「带 `res/values/strings.xml` 的模块」自动覆盖新模块
   （只多一条「未声明 unqualifiedResLocale」的提示）。
3. **键分成两族**：`BrowseTextKey`（共享，45 个，壳映射）与 `BrowseOwnedKey`（独占，62 个，
   模块读自己的 `com.branchbase.browse.R`），共同实现 `BrowseKey`；`BrowseText.key` 的类型变宽为 `BrowseKey`。
   **为什么不是「一个枚举 + 归属标志」**：两族各自要一张穷尽映射表（新增 key 漏映射必须编译不过），
   一个枚举做不到两张都穷尽。
4. **模块读文案的唯一入口**：`browse/BrowseOwnedText.kt` 的 `browseText(key, vararg args)` /
   `browseText(text)` 按族分派（独占键 → `stringResource(key.res, *args)`；共享键 →
   `LocalBrowseStrings.current.text(key, *args)`）。四个页面文件里约 60 处 `s.text(...)` 改成 `browseText(...)`。
   **`LocalBrowseStrings` 三个重载只剩「带参数」那一个** —— 另两个没有调用方，按 §6 删掉。
5. **壳侧删掉的死代码**：`CommentItem.badgeRes`、`BrowseText.resolve(context)`、
   `@Composable BrowseText.resolve()`、`BrowseText.res`；`BrowseText.toLocalizedText()` 遇到独占键当场 `error`。
   `:app` 的乐观更新仍构造 `BrowseText(BrowseOwnedKey.TIMELINE_…)`（key 是模块的公开枚举，字符串由模块解析）。
6. **测试**：模块新增 `BrowseOwnedTextTest`（2 条）；`:app` 的 `BrowseTextShellTest` / `BrowseStringsWiringTest`
   各 +1，两个接线钉子的禁用清单从 `stringResource(` 改成 `R.string.`（模块现在合法地读自己的 `R`），
   `UiTextResourcesTest` 的 Issue 状态那条改钉模块的 `res`，`IssueTimelineTest` / `PullDetailModelsTest`
   的资源 ID 断言改成 key 断言。**新条数口径**：`:app` **1669 / 0 / 1 skipped**、`:feature-browse` **129 / 0 / 0**。
7. **本批改变了模块 ABI**：新增 `BrowseKey` / `BrowseOwnedKey` / `browseText` 两个重载；`BrowseText.key` 类型变宽；
   `BrowseStrings` 少两个重载；`badgeKey` / `pullMergeHintKey` / `pullLocalResolveHintKey` 返回 `BrowseOwnedKey`。

**B6 由本会话按用户授权（2026-12-05）自行拆成五单，不再重开**。按符号审完的结论：B6 原范围
（仓库概览 / 列表 / 文件树 / 搜索 / 首页 + 它们的独占字符串）约 **8,500 行候选**，且五个页面的注入面
互不相同 —— 概览页是「关系模型 + 头像 + README 持有者」，列表页是「8 个取数页 + 6 个文件共用的顶层辅助 +
四个分页纯函数」，搜索页是「ViewModel + 选项落盘 + 60 个键」，首页是「列表容器 + 页面可见性 effect +
两个 store + 复数」，文件查看器是「1,232 行同一个函数体里的编辑器 / 草稿 / 提交 / 13 个决策页」。
每单一个 versionCode、一次 CI / Beta、可独立回滚：

| 子单 | versionCode | 范围 |
|---|---|---|
| **B6a** ✅ 已落地 | 457 | 仓库概览页只读内容 + 14 个独占键 + 4 个共享键 + 1 个复数键 |
| B6b | 458 | 仓库列表行卡 + 文件树渲染 + `ListPaging.kt` 整文件 + `DetailScaffold.kt` + `RepoAccessKind.kt` |
| B6c | 459 | 搜索页只读内容（结果项行 / 选项抽屉 / 骨架 / 页脚 / 计数条 / 5 个 `parse*`） |
| B6d | 460 | 首页 / 常用仓库页只读内容 + `TodoState.kt` |
| B6e | 461 | 文件查看器只读块（`FeedbackBar` / `parseLineRange` / 只读代码行） |
| B7（顺延） | 462 | `:app` 依赖倒置 + 删重复 + 包名收敛 |

**B6a 已在 `versionCode 457` 落地（仓库概览页只读内容搬进 `:feature-browse`）**：

1. **搬进模块**（新文件 `ui/repository/OverviewContent.kt`，与壳的 `RepositoryOverviewScreen.kt` **不同文件名**）：
   整页框（底色 / 整屏转圈 / 失败态）、身份卡、星标 / 复刻 / 关注三连、README 区块标题与三态、许可证卡、
   贡献者卡（+ 前 5 位与「共 N 位 · 查看全部」）、语言比例条（+ 图例默认前 5 条、其余原地展开），以及纯函数 `formatCount`（`internal`，模块单测用）。
   这 15 个组合函数在壳里原本全是 `private`、只在页面函数内被调用 —— 搬走不需要留任何薄封装。
2. **页面 API**：`OverviewContent(view: OverviewView, actions: OverviewActions?, onOpenContributors, readme, avatar, listBottomPadding)`。
   - `OverviewView`（数据）：仓库信息 / 星标显示值 / 语言 / 贡献者 / 四个加载态 / 整页失败文案 + **三个关系结论**
     （`starred` / `ignoring` / `forkEnabled`）—— 壳侧的关系模型（`RepoViewerRelation` / `ForkDecision` /
     `WatchLevel`）只被三枚卡读这三个结论，搬进来要连判定规则一起搬（那属于写链路与账号态），所以压成布尔；
   - `OverviewActions?`（可空写回调）：星标 / 复刻 / 关注的点击与长按。传 `null` = 只读页：三枚卡仍显示
     （它们同时是三个计数），但**不接手势**（同一张卡面，没有按压缩放与水波纹）；
   - `onOpenContributors`（导航，不是写入口，只读页照样给）、`readme` 插槽（壳渲染正文，给 `null` = 暂无正文）、
     `avatar` 插槽（壳的头像组件带进程内解码缓存与落盘上限，模块只给「地址 / 登录名 / 尺寸」）；
   - `listBottomPadding`：壳按悬浮栏实测占高算好传进来（`barAwareBottomPadding(0.dp, …)`，与拆之前的
     `BranchbaseLazyColumn` 同一口径），模块用普通 `LazyColumn`。
3. **留在 `:app`**（`RepositoryOverviewScreen.kt` 768 → 约 346 行）：会话解析、首帧快照记忆、缓存直出与并行回源、
   README 单独那条依赖分支的 effect、README 渲染器持有者与页面级 `release()`。
   §4.1 的四组接口仍然**不落实现**（与 B5a / B5b 同一决策）。
4. **文案（按 B5c 的判据重新审）**：概览页 22 个键里 **14 个独占**（`label_readme` / `state_loading_readme` /
   `state_no_readme` / `label_license` / `label_none_value` / `label_contributors_total` / `action_view_all` /
   `state_loading_contributors` / `label_languages` / `state_loading_languages` / `state_no_language_data` /
   `action_watch` / `state_ignored` / `state_starred`）成对搬进模块的 `res`（`values` / `values-en` 各 62 → 76 条），
   `:app` 的两份同步删掉；**4 个共享键**（`action_star` / `action_fork` / `label_contributors` /
   `state_no_contributors`，`:app` 的其它页面还在用同一句）加进 `BrowseTextKey` + 壳映射表；
   `error_load_failed` 复用已有的 `BrowseTextKey.ERROR_LOAD_FAILED`；`error_repo_not_found_or_forbidden`
   留在 `:app`（它出现在取数 effect 里，不是渲染）。
5. **模块第一次有复数读法**：贡献者行尾的「N 次提交」是复数（中文只有 `other`，英文有 `one` / `other`）。
   新增 `BrowsePluralKey`（共享复数键，壳映射 `R.plurals`）+ `BrowseStrings.plural(key, quantity, vararg args)` +
   模块的 `browseTextPlural(...)`。**为什么单独一个枚举**：复数键映射的是 `R.plurals` 而不是 `R.string`，
   混进共享键那张穷尽 `when` 就得按标志分派，「漏映射编译不过」这条保证会被 `else` 稀释。
   第一枚**独占**复数键（首页的待处理条数）留到 B6d，按两族键的同一口径加表。
6. **测试**：模块新增 `OverviewContentTest`（2 条纯函数）；`:app` 新增 `OverviewShellWiringTest`（4 条：
   模块不许碰取数 / 写链路 / 关系模型 / 资源符号、壳必须接上数据 + 写入口 + 两个插槽、模块与壳不同文件名、
   15 个组件搬走后壳里不留第二份）、`BrowseTextShellTest` +1（复数键映射到 `R.plurals` 且中英都齐）。
   `RepoOverviewLoadTest` / `ReadmeLifecycleTest` 钉的是取数 effect 与页面级 `release`，两条都仍在壳里，一行未改。
   baseline profile 补一条 `OverviewContentKt`（条目跟 facade 类名走）。
7. **本批改变了模块 ABI**：新增 `OverviewView` / `OverviewActions` / `OverviewContent` / `BrowsePluralKey` /
   `browseTextPlural`；`BrowseStrings` 多一个 `plural` 方法；`BrowseTextKey` +4、`BrowseOwnedKey` +14。

**B6a 已在 `versionCode 457` 落地**（概览页的 15 个只读组合函数搬进模块新文件 `ui/repository/OverviewContent.kt`，
页面 API = `OverviewView` 数据 + 可空 `OverviewActions` + `readme` / `avatar` 两个插槽 + `listBottomPadding`；
14 个独占键成对搬进模块 `res`、4 个共享键进 `BrowseTextKey`；模块第一次有复数读法
`BrowsePluralKey` + `BrowseStrings.plural` + `browseTextPlural`）。

**B6b 已在 `versionCode 458` 落地**（仓库列表页的**行 / 卡级只读渲染**）：

- 模块新文件 `ui/repository/ListRows.kt`（与壳的 `RepositoryListScreens.kt` 不同文件名）：整屏转圈 / 空态 /
  失败卡上的出路按钮 / 状态短名 / 「上一层」行 / 面包屑（含自定义 `Layout` 折行）/ 文件树行 /
  议题 / PR / 提交 / 工作流 / 发布 / 用户 / 复刻七种行 + 纯函数 `formatBytes` 与 `stateLabelKeyOrNull`；
- 模块新文件 `ui/repository/RelativeTime.kt`：相对时间的真源（`JUST_NOW_MS` / `RelativeTime` /
  `relativeTimeOf` / `relativeTimeText`）。**为什么不是原样搬 `shortTime`**：它原来返回「资源 ID + 参数」的
  壳侧文案模型，模块造不出来；现在逻辑搬进模块并返回键，壳里的 `shortTime` 变成「键 → 壳资源」的薄封装，
  五个调用点（含两处注入模块页面的 `relativeTime = ::shortTime`）一行未改；
- 整文件搬：`ListPaging.kt`（四个分页纯函数与 `LIST_PAGE_SIZE` 由 `internal` 转 public；
  B5b 的裁决「分页纯函数留壳」到此按规格 §1.2 的只读清单改判）、`DetailScaffold.kt`（三处文案改读键）、
  `RepoAccessKind.kt`；壳里那三份同名文件已删；
- 留在 `:app`（1,958 → 1,349 行）：八个取数页、`RepositorySettingsContent`、会话 / markdown / 外跳 / 草稿遍历 /
  失败落点 / 一次性 force / 文件树日志，以及失败卡 `ListError` 与它依赖的「为什么打不开 + 出路」判定；
- 文案：4 个独占键（`nav_up_one_level` / `suffix_asset_count` / `state_open` / `state_draft`）成对搬进模块 `res`
  （各 76 → 80 条），7 个共享键进 `BrowseTextKey`，3 个复数键进 `BrowsePluralKey`；
- **`RepoAccessHint.kt` 的裁决**：它卡在「`:app` 怎么解析模块独占键」。本单不搬它，也不为它预先公开一个
  没有调用方的解析入口（规格 §6）—— 真要搬的那一单再决定公开哪个入口。

**B6c 已在 `versionCode 459` 落地**（搜索页的只读渲染）：

- 模块新文件 `ui/search/SearchRows.kt`（与壳的 `SearchScreen.kt` **不同文件名**）：顶部搜索卡与选项入口、
  选项徽标条（槽位常驻 + 弹簧收窄）、结果计数条、加载骨架、仓库 / 用户 / 议题行卡、代码结果卡（含语法高亮与
  匹配词黄底）、PR / 提交 / 主题卡、底部三态分页页脚，以及纯声明 `searchTypeRole` / `fileIcon` / `typeIcon` /
  `buildCodeText` / `findStringEnd` / `codeKeywords` / `formatCount` / `langColor`、六个结果模型与五个 `parse*`
  （`private` → public；它们只依赖 `org.json` + `optNonNullString` + 模块已有的 `ownerRepoOf` / `codeFileTarget` /
  `topicWebUrl` / `SearchTarget` / `repoRelationOf` / `RepoRelation` / `isPullMerged`）；
- 模块新文件 `ui/search/SearchOptionsContent.kt`：选项抽屉（四维矩阵的分段 / 行卡 / 输入行）、搜索卡上的徽标折算
  `optionBadges`（**从吃 `Context` 的非组合函数升成 `@Composable`**）、两张纯表 `sortOptions` / `advancedFilters`
  （后者壳的 `buildSearchQuery` / `searchCacheKey` 也在用 → public）；`sortLabelRes` / `advancedFilterLabelRes`
  改成返回键的 `sortLabelKey` / `advancedFilterLabelKey`；
- **形变图标是插槽**：高级筛选行左侧的加号 ⇄ 减号由壳注入（`SearchOptionsSheet` / `AdvancedOptionRow` 的
  `toggleIcon: @Composable (expanded: Boolean) -> Unit`）—— 形变台账住在壳的 `ui/theme/morph/`，本单不搬；
  「这条筛选有没有填值」决定图标颜色，模块经 `LocalContentColor` 交给插槽里的图标；
- 留在 `:app`（`SearchScreen.kt` 2,257 → 493 行）：会话解析、缓存直出与回源、请求序号、分页请求、选项落盘、
  保留状态、结果点击派发、错误文案解析与日志；`BranchbaseLazyColumn` / `Logger` 只在容器里，模块不碰。
  §4.1 的四组接口仍然**不落实现**（与 B5a / B5b / B6a / B6b 同一决策）；
- 文案：**46 个独占键**成对搬进模块 `res`（`values` / `values-en` 各 80 → 126 条；其中 10 个原本是共享键 ——
  结果计数两条、加载更多进度、搜索页 Tab 的 7 个展示名），`:app` 的两份同步删掉；**5 个共享键**进
  `BrowseTextKey` + 壳映射（只有壳的取数容器在读的五种空态与「输入关键词」6 个键按规格 §6 不进表）；`SearchType.labelKey` 的类型由 `BrowseTextKey` 变窄为 `BrowseOwnedKey`；
  壳的 `SearchTextShell.kt` 删掉 `resultCountText` / `loadMoreText` / `SearchType.labelRes` / `unitKeyOf`，
  只剩 `friendlySearchError`。**顺手修掉一处既有缺陷**：`unitKeyOf` 只登记了两个单位，而容器给 PR / 提交 /
  话题三类传的是另外三个键 → 运行期 `IllegalStateException`；改成传键之后自然消失；
- 测试：`:app` 新增 `SearchRowsShellWiringTest`（4 条）；`SearchTypeRoleTest` 随代码搬进模块；
  `SearchQueryTest` −1 / `SearchPagingTest` −2（断壳资源 ID 的三条随代码搬进模块的 `SearchQueryTextTest`，改断键）；
  `ImeInsetsTest`（两个清单删掉 `SearchScreen.kt`，22 → 21）、`MorphWiringTest`（抽屉 / 分段 / 浮层卡 / 页脚那几条
  改成读模块的两个文件）、`LargeTextLayoutTest`（改读模块的 `SearchOptionsContent.kt`）、`I18nUiTextTest`
  （19 个键离开 `:app` 的 `res`）、`BrowseTextShellTest`（嵌套参数那条改用两个仍是共享的键）；
  baseline profile 补 `SearchRowsKt` / `SearchOptionsContentKt` 两条；
- **本批改变了模块 ABI**：新增 `SearchRows.kt` / `SearchOptionsContent.kt` 的全部符号（六个结果模型与五个
  `parse*` 转 public）、`SearchOptionsSheet` 的 `toggleIcon` 形参、`advancedFilters`（转 public）、
  `BrowseTextKey` +11、`BrowseOwnedKey` +46；`SearchType.labelKey` 变窄；`SearchItem.meta` 的类型由
  `LocalizedText?` 变成 `BrowseText?`（议题的 `state` 判别值改走新增的 `rawMeta`，原样透出）。

**B6d 已在 `versionCode 460` 落地**（首页 / 常用仓库页的只读内容搬进 `:feature-browse`）：

1. **搬进模块**（两个新文件 + 一个整文件，都与壳的那两份**不同文件名**）：
   - `ui/home/FrequentRepoRows.kt` —— 常用仓库页的 5 个组件：右上角计数徽标 `SelectionBadge`、行尾对勾
     `PinCheckIcon`、抽屉信息徽标 `DrawerChip`、「首页置顶仓库」抽屉 `SelectedReposSheet`、可置顶的仓库行
     `PinnableRepoRow`（壳里原本全是 `private`，本体要调 → 转 **public**）；
   - `ui/home/HomeRows.kt` —— `RepoSummary`（`internal` → public，`:app` 的 `MyReposSourceTest` 在用）、
     `Activity`（`private` → public）、`parseRepoList`（`internal` → public）、`parseActivities`（`private` → public）、
     `RepoBadges`（`internal` → public）+ 私有的 `RepoBadge`、`ActivityItem`（`private` → public）、`langColor`（`internal` → public）；
   - `ui/home/TodoState.kt` 整文件（67 行，零 import，5 个声明全是 public）。
2. **为什么 `Activity` + `ActivityItem` 必须跟着 `parseActivities` 一起搬**：`parseActivities` 在非组合里造
   `LocalizedText(R.string.home_activity_*)`，模块造不出带壳资源 ID 的 `LocalizedText`；改成
   `BrowseText(BrowseOwnedKey.HOME_ACTIVITY_*, listOf(actor, repoName))` 之后 `Activity.text` 的类型变成
   `BrowseText`，而模块的 `browseText` 是 `internal`、壳的 `BrowseText.toLocalizedText()` 遇到独占键会当场
   `error` → 留壳的渲染函数读不了它。`ActivityItem` 改用模块已有的 `relativeTimeText`（B6b 落的相对时间真源），
   壳里那份私有的相对时间随之删掉；`parseRepoList` 依赖的计数格式化不复制 —— 直接用 `OverviewContent.kt` 里
   逐字相同的 `internal fun formatCount(n: Long)`。
3. **`langColor` 原样搬，不换 `LanguageColors.of`**：两者不是逐分支相同（`langColor` 多一支
   `"Dart" -> 0xFF00B4AB`，`LanguageColors.of("Dart")` 落到灰），换掉会有行为变化。
4. **留在 `:app`**：`HomeScreen.kt`（1,167 → 984 行）与 `FrequentReposScreen.kt`（565 → 226 行）的本体 ——
   会话解析、缓存直出与回源、三路计数、预取、日志、置顶选择与折叠记忆的读写、页面骨架；`FrequentRepoStore.kt` /
   `TodoFoldStore.kt` 整文件（含 `MY_REPOS_PATH`，子页在用）。四个「硬阻塞」（列表容器 / 页面可见性 effect /
   头像组件 / 任务记录）的引用点全在留壳的本体里，本单零工作量。
5. **文案（按 B5c 的判据重新审）**：**13 个独占键**成对搬进模块的 `res`（`values` / `values-en` 各 126 → 139 条），
   `:app` 的两份同步删掉（`label_frequent_repos_pinned` / `label_frequent_repos_pinned_count` / `action_unpin_all` /
   `label_frequent_repos_total_repos` / `note_frequent_repos_pin_order` / `note_frequent_repos_selected_empty` /
   `label_repo_private` / `home_activity_*` ×6）；**2 个共享键**进 `BrowseTextKey` + 壳映射（`action_remove` /
   `state_no_repo_description` —— 壳的发布编辑 / 仓库卡 / 个人页 / 子页还在用同一句）；
   `action_fork` 复用已有的共享键，只改读法。**本单没有独占复数键**：`home_todo_pending` 的唯一引用点在留壳的
   `TodoHead` 里，模块零调用方，按规格 §6 不为它预先建表（交接单与本文 §5 原先写的「模块第一枚独占复数键」按实测收回）。
6. **测试**：`:app` 新增 `HomeRowsShellWiringTest`（4 条：模块不许碰取数 / 落盘 / 资源符号 + 三个整词禁词、
   壳必须把 5 个组件 + `RepoBadges` + `langColor` + 两个 `parse*` + `ActivityItem` 都接上且取数仍在壳里、
   模块与壳不同文件名、只读内容搬走后壳里不留第二份）；`MyReposSourceTest` / `TodoStateTest` 留在 `:app` 一行未改
   （`parseRepoList` / `RepoSummary` / `TodoState` 转 public 后照样编译）；按路径钉 `HomeScreen.kt` /
   `FrequentReposScreen.kt` 的四颗钉子（`PrefsSplitTest` / `StartupMarkerTest` / `LargeTextLayoutTest` /
   `ThemeContrastTest` / `BaselineProfileTest`）本体留壳，一行未改。baseline profile 补
   `HomeRowsKt` / `FrequentRepoRowsKt` / `TodoStateKt` 三条（条目跟 facade 类名走）。
7. **本批改变了模块 ABI**：新增 `FrequentRepoRows.kt` / `HomeRows.kt` / `TodoState.kt` 的全部符号
   （12 个符号转 public）、`BrowseTextKey` +2、`BrowseOwnedKey` +13；`Activity.text` 的类型由 `LocalizedText`
   变成 `BrowseText`。

**B6e 已在 `versionCode 461` 落地**（文件查看器的只读块搬进 `:feature-browse`）—— **B6 五单到此全部落地**：

1. **搬进模块**（新文件 `ui/repository/FileViewerReadOnly.kt`，与壳的 `RepositoryFileViewer.kt` **不同文件名**）：
   - `FeedbackBar`（结果条，`private` → **public**，签名零改：只收 `text` / `ok` / `onDismiss` / `modifier`，
     不认识壳那个反馈类型、不碰资源、不读 `Context`）；
   - `parseLineRange`（行号锚点解析，纯函数；唯一调用点在模块的只读正文里，保持 `private`）；
   - `FileViewerReadOnlyBody`（转圈 / 失败文案 / 带行号的代码行列表）与 `FileViewerTopBar`
     （返回 + 文件名 + 可选「编辑」入口 + `actions` 插槽）—— 这两块原本是 `FileViewerScreen` 函数体里的
     **内联代码**，按「函数级拆分而非整文件移动」拆成具名组合函数，壳在原位调它们。
2. **列表容器换成裸 `LazyColumn` + `itemsIndexed`**（`:app` 那个带悬浮栏清障的包装容器模块不能用），
   **但「给悬浮底栏留白」这个行为不丢**：壳算好 `contentPadding` 传进去
   （`PaddingValues(bottom = barAwareBottomPadding(0.dp, LocalFloatingBarReservedHeight.current))`，
   与包装容器的默认口径一致）。行渲染逐字照搬（高亮底 / 行号 / 正文色 / 等宽 / 空行占位）。
3. **留在 `:app`**（`RepositoryFileViewer.kt` 1,530 → 1,419 行）：`FileViewerScreen` 整页本体 —— 取数与缓存、
   编辑面、草稿与防抖落盘、敏感扫描、三条提交路、本地 git 工作台、13 个决策页、提交模式弹窗、返回守卫；
   全部反馈写入（都在非组合回调里用 `context.getString`）、反馈条的停留时长与自动收起、
   编辑态顶栏的「保存」（经 `actions` 插槽放回去）、草稿恢复检测那几步（经 `onEdit` 回调）。
   四个 `internal` 纯函数（`stagedDraftPaths` / `contentSha` / `putContentSha` / `shouldAutosaveDraft`）
   被 `:app` 的 `FileEditorDraftTest` 直接调用，必须留 `:app`。
4. **文案**：**本单没有独占键** —— 四个只读块里只有「返回」（已有的共享键）与「编辑」；
   **共享键 +1**（`action_edit`，壳的发布页与本页的 git 气泡还在用同一句）→ `BrowseTextKey` 53 → **54**
   + 壳 `BrowseTextShell.kt` 的穷尽 `when`。其余 40 来个键只在留壳的写链路 / 取数里用，不进任何表。
   `RepoAccessHint.kt` 仍不搬（B6b 的裁决：不为它预先公开「壳解析模块独占键」的入口，规格 §6）。
5. **测试**：`:app` 新增 `FileViewerReadOnlyShellWiringTest`（4 条）；`FileEditorDraftTest` 的「反馈条本身要存在」
   改读模块文件；`FileViewerThemeTest` 两条改根（色值那条同时扫壳与模块）；`EmphasisSurfaceColorTest` 的
   结果条断言改读模块文件（壳里已无 `Primer.Gray900`）；`FileEditorWiringTest` / `GitBubbleModeTest` /
   `GitWorkbenchWiringTest` / `GitPanelStageTest` / `SystemBarInsetsTest` / `BackConsumptionTest` /
   `CacheIoSourceTest` 钉的都是留壳的本体，一行未改。baseline profile 补 `FileViewerReadOnlyKt` 一条。
6. **本批改变了模块 ABI**：新增 `FileViewerReadOnly.kt` 的全部符号（`FeedbackBar` 转 public）、
   `BrowseTextKey` +1。

**B7 拆成三单**（本会话按授权拆；B7a 已在 `versionCode 462` 落地）—— 审计结论：壳里**已经没有死封装**
（B5c / B6c 删干净了），真正剩下的倒置债只有两处，加上模块内部三处重复：

1. **删掉三个内容页的 `relativeTime: (String) -> LocalizedText` 形参**（`IssueDetailContent` /
   `PullDetailContent` / `CommitDetailContent`）：模块自己的 `RelativeTime.kt` 早就是相对时间的真源
   （`relativeTimeOf` 出键、`@Composable relativeTimeText` 读键），B6b 起的行卡与首页活动都直接读它，
   三个详情页却还在收壳注入的「资源 ID + 参数」形态的函数。删形参后 7 处 `.resolve()` 改成
   `relativeTimeText(...)`，壳的 3 处 `relativeTime = ::shortTime` 注入点随之删掉；阈值与资源逐条相同，
   两条读法最终都落到 `pluralStringResource(key.res(), quantity, *args)`，**行为零变化**。
   模块主源集里 `LocalizedText` 的**代码引用归零**（只剩 5 处既有 KDoc 提到 `:ui-kit` 的那个模型）。
   壳的 `shortTime` 保留（工作流页 / 发布页 / 凭据页仍需「资源 ID + 参数」形态）。
2. **计数条的语义色与结果单位改由模块按类型自己算**：`ResultCountBar(shown, total, unit, role)` →
   `ResultCountBar(type, shown, total)`；原来 5 处调用点每一处都在传模块自己的 `searchTypeRole(type)`
   与壳里用模块的键拼出来的 `unit`。两个结果单位键（`LABEL_RESULTS` / `LABEL_CODE_RESULTS`）因此只剩模块渲染，
   按「谁独占谁拥有」转成**独占键**：`BrowseTextKey` 54 → **52**、`BrowseOwnedKey` 139 → **141**、
   模块 `res` 各 139 → **141** 条、`:app` 的 `res` 各 −2。
3. **模块内删重复**：`SearchRows.kt` 的私有 `langColor`（与 `:theme-api` 的 `LanguageColors.of` 逐条相同）
   与私有 `formatCount`（与 `OverviewContent.formatCount` 逐字相同）删掉；`SearchOptionsContent.kt` 的
   `languages` 从 9 个「名字 + 颜色字面量」改成 9 个名字，颜色取 `LanguageColors.of`。
   **`HomeRows.langColor` 保留** —— 它的 `Dart` 是 `0xFF00B4AB`，`LanguageColors.of` 会退回灰色。
4. **经审计保留**：`friendlySearchError`（`SearchTextShell.kt` 唯一符号，2 处主源集 + 两个测试文件按编译期调用）、
   `RepoPage.labelRes` / `RepoRelation.labelRes` / `ThemeMode.labelRes` / `MotionLevel.labelRes`（壳 UI 要
   `@StringRes Int`）、`ReadmeShell.kt` 的 `ReadmeWebView` 薄封装（5 处调用点的能力装配点）、
   `RepoAccessHint.kt`（那 4 个键在 `:app` 里没有第二个引用点，其实是**独占**的，而壳的
   `BrowseText.toLocalizedText()` 对独占键 `require` 失败、模块的 `browseText` 是 `internal` ——
   B6b 的裁决复核后仍成立）、`BrowseContracts` 的 5 个零调用方接口（444 的记录，留给 `:appLite` 定）。
5. **本批改变了模块 ABI**：三个内容页各少一个形参、`ResultCountBar` 换签名、`BrowseTextKey` −2 /
   `BrowseOwnedKey` +2。

**B7b 已在 `versionCode 463` 落地**（`ui/theme/morph/` 整包搬进 `:ui-kit` + 收回 `toggleIcon` 插槽）：

1. **搬进 `:ui-kit`**（`ui-kit/src/main/java/com/branchbase/ui/theme/morph/`，包名与文件名不变，6 个文件**逐字节照搬**）：
   `MorphGeometry.kt` 447 + `MorphIcon.kt` 160 + `MorphIcons.kt` 94 + `MorphParsing.kt` 398 + `MorphPlan.kt` 430 +
   `MorphSpring.kt` 47 = **1,576 行**。它们的 `com.branchbase` import 只有两个 —— `:ui-kit` 自己的
   `AnimatedStateIcon`（`Motion.kt`）与 `BranchbaseIcons`；零 `:app` 耦合、零 `R`、零硬编码颜色，
   所以不需要改任何可见性，也没有新 Gradle 依赖。
2. **测试随搬 8 个文件 / 52 条**：7 个用了 `internal` 符号（`MorphAnalyzer` / `MorphSampling` / `MorphGate` /
   `MorphParsing` / `Polyline` / `normalize` / `mapIndex` / `approximately` / `bboxHeight`）的必须进 `:ui-kit`
   （`:app` 跨模块读不到 `internal`），`MorphSpringTest` 是模块纯断言、按「纯函数断言随代码搬」一起搬；
   `MorphWiringTest` 是接线 / 源码扫描钉子，留在 `:app`。`:app` 1669 → **1617 / 0 / 1 skipped**、
   `:ui-kit` 12 → **64 / 0 / 0**。
3. **收回插槽**：`SearchOptionsSheet` 与 `AdvancedOptionRow` 的 `toggleIcon: @Composable (expanded: Boolean) -> Unit`
   形参删掉，`AdvancedOptionRow` 在原来那层 `CompositionLocalProvider(LocalContentColor provides …)` 里直接调
   壳原来传的那段代码（逐字照搬）：
   `AnimatedMorphIcon(pair = MorphIcons.PlusMinus, target = expanded, tint = LocalContentColor.current, modifier = Modifier.size(14.dp))`
   —— 「这条筛选有没有填值」决定颜色的口径不变。壳的 `SearchScreen.kt` 删掉整个实参与 5 个随之未使用的 import。
4. **钉子翻面**：`SearchRowsShellWiringTest` 的禁词清单去掉 `AnimatedMorphIcon` / `MorphIcons`，插槽断言改成
   「模块必须真的渲染形变组件并引用 `MorphIcons.PlusMinus`、模块里不许再有 `toggleIcon`、壳里不许再有
   `toggleIcon` 与 `MorphIcons.PlusMinus`」；`MorphWiringTest` 的扫描路径改读 `../ui-kit/…/morph/MorphIcon.kt`，
   「壳里恰好一处 `MorphIcons.PlusMinus`」翻转成「模块里必须引用、壳里不许引用」；`MoreBubble.kt` 仍用
   `AnimatedMorphIcon` / `MorphIcons.MoreOpen`，那四条断言原样保留。
5. **不动**：任何键与 `res`（`BrowseTextKey` 52 / `BrowseOwnedKey` 141 / `BrowsePluralKey` 4、模块 `res` 各 141 条）、
   `baseline-prof.txt`（没有形变条目）。
6. **本批改变了模块 ABI**：`SearchOptionsSheet` 少一个形参、`:ui-kit` 新增 6 个文件的全部符号。

**B7c 已在 `versionCode 464` 落地**（`:ui-kit` / `:theme-api` 包名收敛）—— **B7 三单到此全部落地**：

1. **映射**：`:ui-kit` 的 `com.branchbase.ui` → `com.branchbase.uikit`（10 文件）、`.icons` → `com.branchbase.uikit.icons`（1）、
   `.navigation` → `com.branchbase.uikit.navigation`（1）、`.theme` → `com.branchbase.uikit.theme`（9 主 + 2 测试）、
   `.theme.morph` → `com.branchbase.uikit.theme.morph`（B7b 搬进去的 6 主 + 8 测试）；`:theme-api` 的
   `com.branchbase.ui.theme` → **扁平 `com.branchbase.theme`**（5 文件，不是 `com.branchbase.theme.theme`）。
   共 **42 个文件搬目录 + 42 个 `package` 声明改写**。
2. **按符号改 import**：`com.branchbase.ui.theme` 这个包**仍然存在**（`:app` 的 5 个主源集 + 11 个测试，
   以及 `:feature-browse` 的 `ReadmeFontWeb.kt`），所以先从两个模块的 42 个文件里抽出 **143 个顶层声明**，
   只改写命中这些 FQN 的 `import` 与全限定内联引用：**547 条 import / 130 个文件**（`:app` 445 / 104、
   `:feature-browse` 78 / 16、`:ui-kit` 24 / 10）+ 9 处全限定内联引用。`:app` 自己的
   `Avatar` / `AppIcon` / `composeFamily` / `MotionLevel.labelRes` / `ThemeMode.labelRes` 与 `:feature-browse` 的
   `WENKAI_*` / `userFontWebUrl` 等 import 一条都没动。
3. **补 40 条「同包解析」消失后缺的 import**：`:app` 主源集的 `MotionShell` / `ThemeShell` / `Avatar` /
   `ImeInsets` / `NavigationShell`；`:app` 测试里 `com.branchbase.ui.theme` 那 11 个文件中的 6 个
   （其余 5 个只在字符串字面量里提到符号）、`LoadStateTest`、`BranchbaseIconsInventoryTest`、`MorphWiringTest`；
   `:ui-kit` 自己的 4 个 theme 文件（补 `:theme-api` 的 `Primer` / `UiProfileRuntime` 等）。
4. **非 Kotlin 引用**：`baseline-prof.txt` 6 条（漏一条就是 `compile*ArtProfile` 失败）、`tools/icons/generate.py` 3 处、
   21 颗按路径钉模块的钉子（15 个测试文件 / 25 处路径，含 `ImeInsetsTest` 的精确列表断言）、
   6 个 Gradle 文件里 16 处现在说谎的注释（只改注释）、5 处 KDoc `[FQN]` 链接。
5. **先修盲区再改名**：`ThemeConvergenceTest` 的 `:ui-kit` 扫描根原来没有存在性断言，
   `walkTopDown()` 遇到不存在的路径静默返回空、两条断言空过；改名前给三个根各加
   `assertTrue(root.isDirectory)`，再把 `:ui-kit` 根改成 `../ui-kit/src/main/java/com/branchbase/uikit`。
6. **本轮不收敛**（留给 `:appLite`）：`:feature-browse` 的 `com.branchbase.ui.repository` / `.search` / `.home`
   与 `:core-json` 的 `com.branchbase.core`；`com.branchbase.ui` 与 `com.branchbase.ui.icons` 现在是
   只有 `:app` 测试源的包，`com.branchbase.ui.theme` 仍由 `:app` 与 `:feature-browse` 共用。
7. **本批改变了模块 ABI**：两个模块全部公开符号的 FQN 变了（签名一个没动）。八项单测与 463 逐条相同。

之后才建 `:appLite` 壳（§5：注册表加 `appModule` 时再开）。

**466 已落地：删掉 §4.1 的零调用方接口**（`browse/BrowseContracts.kt` 整文件，73 行 / 5 个公开类型：
`BrowseEngine` / `CachedJson` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator`）：

1. **为什么删**：444 落它时就是「只有接口，没有实现，也没有调用方」，B4–B6 实际走 §4.2 的「壳取数、模块只渲染」，
   B5a 明确记「不为它们落实现」；到 466 全仓仍然零实现 / 零调用方 / 零测试（只有 `settings.gradle.kts` 与
   `feature-browse/build.gradle.kts` 两处注释提到）。规格 §6「不预先加没有调用方的能力」与 §4.3「公开 API 小而稳」
   都指向删。**形状也不合用**：`BrowsePrefs` 只有三个字段、`BrowseNavigator` 写死 5 个 GitHub 目的地、
   `BrowseEngine` 约定 JSON 原文 —— 页面时代的快照。
2. **删掉的是代码，不是设计**：§4.1 的设计意图与 444 的落地事实都留在本文（§4.1 加了「落地实况」小节）。
   真正被验证过的注入契约是 448 那一批（`BrowseServices` / `BrowseEnhancements` / `TranslateHost` /
   `TranslateBubbleSession` / `ImageHost` / `BrowseFonts` / `BrowseFontPick`）、三个写入口回调与 `:ui-kit` 的
   `MotionSettings` / `ThemeSettings` / `ThemeFonts` —— 每一个都是先有真实调用方才定签名。
3. **对插件化两条路都中性**：编译期插件（独立 Gradle 模块）要的是由真实调用方驱动、签名小而稳的契约；
   运行期插件（动态加载 / 沙箱）要的是序列化 / IPC 边界与能力发现机制。434 的草案两条都不合用，
   所以删掉它不损失任何铺路价值（用户 2026-12-06 定：编译期 + 运行期**双路支持**是长期方向，见 `PLAN.md` §五）。
4. **本批改变了模块 ABI**：少 5 个公开类型；`:app` 零改动（它既没实现也没 import）。
