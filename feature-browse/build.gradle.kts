plugins {
    // AGP 9 内置 Kotlin 支持 + Compose 编译器插件（与 :ui-kit / :imageviewer / :editor 同款组合，
    // 不需要再写 buildFeatures.compose）。B3 / B3 余下两批全是纯 Kotlin（只有 `Color` 这个值类），
    // 所以当时没挂；**B4a（versionCode 446）起搬 MarkdownBody（带 `@Composable`），必须挂上**。
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

/**
 * :feature-browse —— 只读浏览功能模块（`:app` 与未来的 `:appLite` 共用）。
 * 本文件是**逐批累积**的：B3 骨架（444）→ B3 余下（445）→ **B4a（446，本批：MarkdownBody 纯渲染）**。
 *
 * ## 为什么独立成模块
 *
 * 1. `:appLite`（只读浏览的精简壳）不能反过来依赖 `:app`，只读页面 / 模型 / 解析要先成为独立模块；
 * 2. 依赖方向单向：`:app / :appLite → :feature-browse → :ui-kit → :theme-api`；
 * 3. 引擎、缓存、偏好、导航、可选增强全部由壳注入（§4.1 的接口），模块不 import `:app` 任何类型、
 *    不 import `RustBridge` / `SessionRepository` / `SearchCacheManager` / `:translate` / `:imageviewer` / `:editor`；
 * 4. 移除步骤：删本目录 + settings.gradle.kts 的 include + :app 的依赖，
 *    再把 `UriSchemeGuard.kt` 与 `PathMatch.kt` 移回 `app/src/main/java/com/branchbase/ui/repository/`。
 *
 * ## B3（本批）搬了什么
 *
 * - `ui/repository/UriSchemeGuard.kt`（19 行）：外跳守卫 `isSafeExternalUrl` —— `internal` → **public**
 *   （`:app` 的 `ReadmeWebView` 两处调用点跨模块读不到 `internal`）；
 * - `ui/repository/BreadcrumbPath.kt`（109 行）：面包屑纯函数 `Crumb` / `CrumbLayer` / `breadcrumbLayers` /
 *   `CrumbLine` / `wrapCrumbs` / `CrumbRow` / `crumbRows` —— 从 `RepositoryModels.kt` **函数级**拆出
 *   （无 `R` / 无 `Context` / 无 core 收口函数），调用点 `RepositoryListScreens.kt` 一行未改。
 *   **已删除**：代码页路径条从只读面包屑改成可编辑的输入 + 列表匹配之后，这套折行没有调用方了，
 *   取而代之的是同目录的 `PathMatch.kt`（`PathMatchMode` / `pathSegments` / `pathDisplay` / `matchName` /
 *   `filterBySegment` / `DrillStep` / `drillStep` / `PathMatch`）；
 * - ~~`browse/BrowseContracts.kt`~~：规格 §4.1 的接口 —— `BrowseEngine` / `BrowseCache` / `BrowsePrefs` /
 *   `BrowseNavigator` + `CachedJson`。**接口在模块侧、实现由壳注入**（与 `:joblogs` / `:imageviewer` 同做法）。
 *   **已在 versionCode 466 删除**（零实现 / 零调用方 / 零测试；形状是页面时代的快照，对插件化两条路都不合用），
 *   见下面「## 466 删掉了 §4.1 的零调用方接口」。
 *
 * **本批改变了模块 ABI**：新建模块，`isSafeExternalUrl` 由 `internal` 转 public（新增模块的公开面）。
 *
 * ## B3 明确不搬（三个阻塞，不是「以后再说」而是**待裁决**，见规格 §5 / §8 与 BACKLOG）
 *
 * - `SearchQuery.kt`（198 行）：`R.string` ×9 + `engineErrorStatus` + `optNonNullString`；
 * - `SearchTarget.kt`（110 行）：`RepoDeepLink` 定义在 2,582 行的 `RepositoryScreen.kt`（仓库壳，不搬），
 *   且 `toRepoDeepLink` 是 `internal`、`:app` 在用；
 * - `RepositoryModels.kt` 其余（1,280 行）：`R.string` ×29 + `Context` ×2 + `optNonNullString`。
 *
 * 三个阻塞是同一类问题：**模块怎么拿字符串**（`LocalizedText` 携带 `@StringRes Int`，构造方必须有 `R`；
 * 字符串按规格 B5 / B6 才搬）、**`optNonNullString`（517 处 / 49 文件）与 `engineErrorStatus`（23 处 / 9 文件）
 * 是 401 的单一真源**（搬进模块要么重复一份、要么给它们找共享位置）、**`RepoDeepLink`（52 处 / 8 文件）的归属**。
 * 规格 §6 明确「不在本批临时发明」，所以本批只搬真正零耦合的两块。
 *
 * `BrowseEnhancements` + `TranslateHost` / `ImageHost` 留到 **B4b**（README 渲染器，能力注入）：
 * 草案里这两个类型**没有定义**，现在落它等于凭空发明没有调用方的 API（规格 §6），
 * 而且 B4b 一定会改它们的签名 —— 提前公开只会让依赖链多一次重编（§4.3）。
 *
 * ## B3 余下（versionCode 445）搬了什么
 *
 * `browse/BrowseText.kt`（`BrowseTextKey` 54 个 key + `BrowseText`）、`ui/search/{SearchQuery,SearchType,
 * SearchTarget}.kt`、`ui/repository/{RepositoryModels,RepoDeepLink}.kt`；模块只返回 key，壳映射成 `R`。
 *
 * ## B4a（versionCode 446）搬了什么
 *
 * - `ui/repository/MarkdownBody.kt`（604 行）：评论正文的 Markdown 渲染 —— 块级解析 `parseMarkdownBlocks` /
 *   `toggleTaskLine` / 行内 `inlineMarkdown` / `@Composable MarkdownBody`。搬进来只改一处：
 *   原来 2 处 `stringResource(R.string.…)` 改成读 `LocalBrowseStrings`（模块侧的 key → 壳映射），
 *   依赖 `:theme-api`（`Primer`）+ `:ui-kit`（`BranchbaseIcons`）+ material3；
 * - `browse/BrowseStrings.kt`：`BrowseStrings` 接口 + `LocalBrowseStrings`（**壳在根组合里 provide**，
 *   模块的组合函数只认 key，不碰 `R`）；
 * - 测试随代码搬（`MarkdownBodyTest` 20 条纯函数断言）。
 *
 * **本批改变了模块 ABI**：新增 `BrowseStrings` / `LocalBrowseStrings` / 2 个 key + MarkdownBody 的全部符号。
 *
 * ## B4 的拆单（用户裁决，2026-12-05）
 *
 * B4 原范围（README 渲染器 + 读设置的 3 个组件 + `Theme.kt` / `Motion.kt`，约 3,550 行 / 2 个模块 /
 * 8 类注入）一单做不完，拆成三单：**B4a = 446**（本批，`MarkdownBody` 纯渲染）、
 * **B4b = 447**（`ReadmeWebView` 能力注入 + 首次定义 `BrowseEnhancements` / `TranslateHost` / `ImageHost`）、
 * **B4c = 448**（读设置的 3 个组件 + `Theme.kt` / `Motion.kt` 随设置注入接口）。
 *
 * ## B5a（versionCode 454）搬了什么
 *
 * - `ui/repository/IssueDetailContent.kt`：Issue 详情页的**只读部分** —— 页头 / 状态徽章 / 主帖卡 /
 *   时间线筛选条 / 评论卡 / 反应行 / 事件行 / 加载与失败态，以及纯函数 `applyReactionDelta` /
 *   `needsRichRenderer` / `entryKey` / `filterTimeline` / `visibleTimelineEntries`；
 * - 页面 API 按规格 §4.2 收敛为「数据 + 回调」：`IssueDetailView`（数据）+ `IssueDetailActions?`
 *   （写入口，lite 传 `null` 即只读）+ 主帖富文本与吸底输入器两个插槽；
 * - `browse/BrowseStrings.kt`：`text` 增加「带参数」与「模型层 `BrowseText`」两个重载（B5a 的页面文案）；
 * - `browse/BrowseText.kt`：新增 Issue 详情只读内容用到的 32 个 key（模块只出 key，壳映射成自己的资源）。
 *
 * **本批改变了模块 ABI**：新增 `IssueDetailContent` / `IssueDetailView` / `IssueDetailActions` /
 * `IssueTimelineFilter` / `applyReactionDelta` / `needsRichRenderer` + `BrowseStrings` 的两个新重载 + 32 个 key。
 * 取数（缓存 / 引擎 / 本地反应登记表）与写链路（评论 / 反应 / 删除 / 关闭 / 重开）留在 `:app`。
 *
 * ## B5b（versionCode 455）搬了什么
 *
 * - `ui/repository/PullCommitDetailContent.kt`：PR 详情与提交详情的**只读部分** —— 整页框、页头、
 *   合并结果横幅、PR 页头、合并入口与「拉到本地解决」入口的渲染、描述正文（纯文本那条路）、
 *   文件变更（可展开看 diff）、评审卡、对话评论卡、两段分页页脚、提交详情的页头 / 文件块 / 逐行 diff；
 * - 页面 API 按规格 §4.2 收敛为「数据 + 回调」：`PullDetailView` / `CommitDetailView`（数据）+
 *   可空 `PullDetailActions`（写入口，lite 传 `null` 即只读，两个入口整块不出现）+ 描述正文富文本插槽；
 * - 四个共用件的归属（按符号审完再定，不为「以后可能用」发明 API）：
 *   ① `ListPagingFooter`（页脚）搬进模块（`ListPagingFooter.kt`），`ListPaging.kt` 的四个分页纯函数
 *   **留在 `:app`**（它们是取数 / 翻页策略，B5b 的取数整条留在壳里；整文件留给 B6）；
 *   ② `DiffLines.kt`（`DiffLineRow`）+ `BranchDiff.kt`（`parseUnifiedDiff` / `DiffLine`）整文件搬进模块
 *   （`DiffLineRow` 由 `internal` 转 public；`:app` 的分支对比 / 冲突详情 / 本地 diff 调用点一行未改）；
 *   ③ `stateColor` 从 `RepositoryListScreens.kt` **函数级拆出**到模块的 `StateColor.kt`（列表页 B6 才搬）；
 *   ④ `IconTap.kt`（`Modifier.iconTap`，`:app` 94 处调用）搬进 `:ui-kit` —— 详情页头搬进模块后要用它，
 *   而它是纯 Compose 修饰符、只读 `:theme-api` 的 `UiProfileRuntime`，属于共享 UI 底座；
 * - `browse/BrowseText.kt`：新增 PR / 提交详情与分页页脚用到的 19 个 key（模块只出 key，壳映射成自己的资源）。
 *
 * **本批改变了模块 ABI**：新增 `PullDetailContent` / `PullDetailView` / `PullDetailActions` /
 * `CommitDetailContent` / `CommitDetailView` / `ListPagingFooter` / `stateColor` / `DiffLineRow`（转 public）+
 * `BranchDiff.kt` 的全部符号 + 19 个 key。取数（缓存 / 引擎 / 分页请求）、本地仓库探测、合并子页与
 * 「拉到本地解决」真正打开决策页的那一步留在 `:app`。
 *
 * ## B5c（versionCode 456）搬了什么
 *
 * - `src/main/res/values/strings.xml` + `values-en/strings.xml`（各 62 条）：两个目标页**独占**的字符串
 *   按规格 §3.2 的「谁独占谁拥有」成对搬进模块（Markdown 1 + Issue 详情 22 + PR / 提交详情 14 +
 *   分页页脚 1 + 只被模块渲染的模型键 24）。共享键（`action_back` / `error_load_failed` / 页脚另外 4 条 /
 *   搜索与仓库 tab 的模型键，共 45 个）不搬 —— `:app` 的页面还在用同一句，模块经 `LocalBrowseStrings` 拿；
 * - `browse/BrowseText.kt`：键分成两族 —— `BrowseTextKey`（共享，壳映射）与 `BrowseOwnedKey`（独占，模块读
 *   自己的 `R`），共同实现 `BrowseKey`；`BrowseText.key` 的类型随之变成 `BrowseKey`。**为什么不是「一个枚举 +
 *   归属标志」**：两族各自要一张穷尽映射表（新增 key 漏映射编译不过），一个枚举做不到两张都穷尽；
 * - `browse/BrowseOwnedText.kt`：`BrowseOwnedKey.res`（穷尽 `when` → 模块 `R`）+ `browseText(key, …)` /
 *   `browseText(text)` —— 模块组合函数读文案的**唯一入口**，按 key 的族分派；
 * - `browse/BrowseStrings.kt`：三个重载只剩「带参数」那一个（独占键与模型层文案不再经过壳；
 *   没有调用方的重载按规格 §6 删掉，不留空壳）。
 *
 * **本批改变了模块 ABI**：新增 `BrowseKey` / `BrowseOwnedKey`（62 项）/ `browseText` 两个重载 /
 * `BrowseOwnedKey.res`；`BrowseText.key` 的类型由 `BrowseTextKey` 变宽为 `BrowseKey`；
 * `BrowseStrings` 少两个重载；`CommentItem.badgeKey` / `pullMergeHintKey` / `pullLocalResolveHintKey`
 * 的返回类型由 `BrowseTextKey` 变成 `BrowseOwnedKey`。
 *
 * ## B6b（versionCode 458）搬了什么
 *
 * - `ui/repository/ListRows.kt`（新文件，与壳的 `RepositoryListScreens.kt` **不同文件名**）：
 *   仓库列表页的**行 / 卡级只读渲染** —— 整屏转圈 / 空态 / 失败卡上的出路按钮、文件树的目录行与
 *   「上一层」行、面包屑（含折行）、议题 / PR / 提交 / 工作流 / 发布 / 用户 / 复刻七种行，以及纯函数
 *   `formatBytes`（已随文件大小那一列于 2026-12-21 撤掉）/ `stateLabelKeyOrNull`。八个取数页（会话解析 / 缓存 / 分页 / 写权限 / 日志 /
 *   失败判定）留在 `:app`，壳的调用点一行未改；
 * - `ui/repository/RelativeTime.kt`（新文件）：相对时间的真源 —— `JUST_NOW_MS` / `RelativeTime` /
 *   `relativeTimeOf`（纯函数，返回键）/ `relativeTimeText`（组合函数）。壳里的 `shortTime` 变成
 *   「键 → 壳资源」的薄封装，五个调用点一行未改；
 * - `ui/repository/ListPaging.kt` 整文件（四个分页纯函数 + `LIST_PAGE_SIZE`，`internal` → public；
 *   B5b 时留在壳里，B6b 随行卡一起搬）、`ui/repository/DetailScaffold.kt` 整文件（三处文案改读键）、
 *   `ui/repository/RepoAccessKind.kt` 整文件（纯类型 + 纯函数）；壳里那三份同名文件已删；
 * - `browse/BrowseText.kt`：共享键 +7（发布徽章三枚 + 新建发布 + 已关闭 / 已合并 + 刚刚）、
 *   复数键 +3（分钟 / 小时 / 天）、独占键 +4（上一层 / 附件数 / 开启 / 草稿）；独占键的字符串成对搬进
 *   模块 `res`（各 76 → 80 条），`:app` 的两份同步删掉。
 *
 * **本批改变了模块 ABI**：新增 `ListRows.kt` / `RelativeTime.kt` 的全部符号、`ListPaging.kt` 的四个纯函数
 * 与 `LIST_PAGE_SIZE`（转 public）、`DetailScaffold.kt` / `RepoAccessKind.kt` 的全部符号 + 14 个键。
 *
 * ## B6c（versionCode 459）搬了什么
 *
 * - `ui/search/SearchRows.kt`（新文件，与壳的 `SearchScreen.kt` **不同文件名**）：搜索页的**行 / 卡级只读渲染** ——
 *   顶部搜索卡与选项入口、选项徽标条（槽位常驻 + 弹簧收窄）、结果计数条、加载骨架、仓库 / 用户 / 议题行卡、
 *   代码结果卡（含语法高亮与匹配词黄底）、PR / 提交 / 主题卡、底部三态分页页脚，以及纯声明
 *   `searchTypeRole` / `fileIcon` / `typeIcon` / `buildCodeText`（**保留 `@Composable`**：它读的
 *   `CodeSyntax.*` 是主题令牌的 `@Composable` getter，审计「没有任何组合调用」的前提不成立）/
 *   `findStringEnd` / `codeKeywords` / `formatCount` / `langColor`、六个结果模型（`private` → public）与
 *   五个 `parse*`（`private` → public，只依赖 `org.json` + `optNonNullString` + 模块已有的真源）；
 * - `ui/search/SearchOptionsContent.kt`（新文件）：选项抽屉（四维矩阵的分段 / 行卡 / 输入行）、
 *   搜索卡上的徽标折算 `optionBadges`（**从吃 `Context` 的非组合函数改成 `@Composable`**，读 `browseText`）、
 *   两张纯表 `sortOptions` / `advancedFilters`（后者壳的 `buildSearchQuery` / `searchCacheKey` 也在用 → public）;
 *   `sortLabelRes` / `advancedFilterLabelRes` 改成返回键的 `sortLabelKey` / `advancedFilterLabelKey`;
 * - **形变图标是插槽**：`AdvancedOptionRow` / `SearchOptionsSheet` 多一个
 *   `toggleIcon: @Composable (expanded: Boolean) -> Unit` 形参 —— 形变台账在壳的 `ui/theme/morph/`（另一单的范围），
 *   模块不搬也不依赖它；「这条筛选有没有填值」决定图标颜色，模块经 `LocalContentColor` 交给插槽;
 * - `browse/BrowseText.kt`：独占键 +46（搜索页独占的那批；其中 10 个原本是共享键 —— 结果计数两条、
 *   加载更多进度、搜索页 Tab 的 7 个展示名）、共享键 +5（壳的页面与模块共用的同一句；只有壳在读的
 *   6 个空态键按规格 §6 不进表）；
 *   独占键的字符串成对搬进模块 `res`（各 80 → 126 条），`:app` 的两份同步删掉；
 * - `ui/search/SearchType.kt`：`labelKey` 的类型由 `BrowseTextKey` 变成 `BrowseOwnedKey`（展示名只在模块里渲染）。
 *
 * 留在 `:app`（`SearchScreen.kt` 2,257 → 493 行）：取数容器 —— 会话解析、缓存直出与回源、请求序号、
 * 分页请求、选项落盘（`SearchOptions` / `SearchOptionStore`）、保留状态（`SearchViewModel`）、
 * 结果点击派发、错误文案解析（`friendlySearchError`）与日志；`BranchbaseLazyColumn` 只在容器里，模块不碰。
 *
 * **本批改变了模块 ABI**：新增 `SearchRows.kt` / `SearchOptionsContent.kt` 的全部符号（六个结果模型与五个
 * `parse*` 转 public）、`SearchOptionsSheet` 的 `toggleIcon` 形参、`advancedFilters`（转 public）、
 * `BrowseTextKey` +11、`BrowseOwnedKey` +46；`SearchType.labelKey` 的类型由 `BrowseTextKey` 变窄为
 * `BrowseOwnedKey`；`SearchItem.meta` 的类型由 `LocalizedText?` 变成 `BrowseText?`（议题的 `state` 判别值
 * 改走新增的 `rawMeta`，原样透出）。
 *
 * ## B6d（versionCode 460）搬了什么
 *
 * - `ui/home/FrequentRepoRows.kt`（新文件，与壳的 `FrequentReposScreen.kt` **不同文件名**）：
 *   常用仓库页的**行 / 卡级只读渲染** —— 右上角计数徽标 `SelectionBadge`、行尾对勾 `PinCheckIcon`、
 *   抽屉信息徽标 `DrawerChip`、「首页置顶仓库」抽屉 `SelectedReposSheet`、可置顶的仓库行 `PinnableRepoRow`
 *   （五个原本都是壳里的 `private`，壳的本体要调 → 转 **public**）；
 * - `ui/home/HomeRows.kt`（新文件，与壳的 `HomeScreen.kt` **不同文件名**）：首页的模型 + 解析 + 两枚小件 ——
 *   `RepoSummary`（`internal` → **public**，`:app` 的 `MyReposSourceTest` 在用）、`Activity`（`private` → **public**）、
 *   `parseRepoList`（`internal` → **public**）、`parseActivities`（`private` → **public**）、
 *   `RepoBadges`（`internal` → **public**）+ 私有的 `RepoBadge`、`ActivityItem`（`private` → **public**）、
 *   语言色映射 `langColor`（`internal` → **public**，壳的仓库卡与管理页的行都在用）。
 *   **为什么 `Activity` / `ActivityItem` 必须跟着 `parseActivities` 一起搬**：解析函数在非组合里造文案模型，
 *   模块造不出带壳资源 ID 的那种模型；改成 `BrowseText` 之后 `Activity.text` 的类型变了，留在壳里的渲染函数
 *   读不了它（壳只能转共享键，独占键由模块自己解析）。`ActivityItem` 改用模块已有的
 *   `ui/repository/relativeTimeText`（B6b 落的相对时间真源），壳里那份私有的相对时间随之删掉；
 *   `parseRepoList` 依赖的计数格式化不复制一份 —— 直接用 `ui/repository/OverviewContent.kt` 里逐字相同的
 *   `internal fun formatCount(n: Long)`；
 * - `ui/home/TodoState.kt` 整文件（67 行，零 import，5 个声明全是 public）：首页「待处理」的四态判定与折叠规则；
 *   `:app` 的 `TodoStateTest` 照旧能编译（没有给它们加 `internal`）；
 * - `browse/BrowseText.kt`：独占键 +13（常用仓库页抽屉与徽标 6 句 + 仓库徽标的「私有」+ 活动列表 6 句）、
 *   共享键 +2（`action_remove` / `state_no_repo_description` —— 壳的发布编辑 / 仓库卡 / 个人页 / 子页还在用同一句）；
 *   独占键的字符串成对搬进模块 `res`（各 126 → 139 条），`:app` 的两份同步删掉；
 *   **本单没有独占复数键**：待处理条数的唯一引用点在留壳的折叠头里，模块零调用方，按规格 §6 不为它预先建表。
 *
 * 留在 `:app`：`HomeScreen.kt`（1,167 → 984 行）与 `FrequentReposScreen.kt`（565 → 226 行）的本体 ——
 * 会话解析、缓存直出与回源、三路计数、预取、日志、置顶选择与折叠记忆的读写、页面骨架
 * （搜索栏 / 问候 / 待处理 / 进行中 / 区块标题 / 仓库卡 / 空态 / 标题栏与边缘渐隐）；
 * `FrequentRepoStore.kt` / `TodoFoldStore.kt` 整文件（含 `MY_REPOS_PATH`，子页在用）。
 * 四个「硬阻塞」本单零工作量：`BranchbaseLazyColumn` / `PageResumeEffect` / 头像组件 / 任务记录的引用点
 * 全在留壳的本体里，模块里一行都不出现。
 *
 * **本批改变了模块 ABI**：新增 `FrequentRepoRows.kt` / `HomeRows.kt` / `TodoState.kt` 的全部符号
 * （`SelectionBadge` / `PinCheckIcon` / `DrawerChip` / `SelectedReposSheet` / `PinnableRepoRow` /
 * `RepoBadges` / `ActivityItem` / `RepoSummary` / `Activity` / `parseRepoList` / `parseActivities` /
 * `langColor` / `TodoState` 与四个纯函数转 public）、`BrowseTextKey` +2、`BrowseOwnedKey` +13；
 * `Activity.text` 的类型由 `LocalizedText` 变成 `BrowseText`。
 *
 * ## B6e（versionCode 461）搬了什么
 *
 * - `ui/repository/FileViewerReadOnly.kt`（新文件，与壳的 `RepositoryFileViewer.kt` **不同文件名**）：
 *   文件查看器的**四个只读块** —— 结果条 `FeedbackBar`（`private` → **public**，壳在页内浮层那一处调它）、
 *   行号锚点解析 `parseLineRange`（纯函数，唯一调用点在模块的只读正文里，保持 `private`）、
 *   只读正文 `FileViewerReadOnlyBody`（转圈 / 失败文案 / 带行号的代码行列表；**内联代码，函数级拆出**）、
 *   顶栏 `FileViewerTopBar`（返回 + 文件名 + 可选「编辑」入口 + `actions` 插槽；同样是**内联代码，函数级拆出**）；
 * - 列表容器换成模块能用的裸 `LazyColumn` + `itemsIndexed`（`:app` 那个带悬浮栏清障的包装容器模块不能用）——
 *   「给悬浮底栏留白」这个行为不丢：**壳算好 `contentPadding` 传进来**（`barAwareBottomPadding(0.dp, 栏高)`，
 *   与包装容器的默认口径一致）；
 * - `browse/BrowseText.kt`：共享键 +1（`action_edit` —— 壳的发布页与本页的 git 气泡还在用同一句）。
 *   **本单没有独占键**：四个只读块里只有「返回」（已有的共享键）与「编辑」两句。
 *
 * 留在 `:app`（`RepositoryFileViewer.kt` 1,530 → 1,419 行）：`FileViewerScreen` 整页本体 —— 取数与缓存、
 * 编辑面、草稿与防抖落盘、敏感扫描、三条提交路、本地 git 工作台、13 个决策页、提交模式弹窗、返回守卫；
 * 全部反馈写入（`Feedback` 类型与它在非组合回调里的构造）、反馈条的停留时长与自动收起、
 * 编辑态顶栏的「保存」（经 `actions` 插槽放回去）、草稿恢复检测那几步（经 `onEdit` 回调）。
 * `RepoAccessHint.kt` 仍不搬（B6b 的裁决：不为它预先公开「壳解析模块独占键」的入口，规格 §6）。
 *
 * **本批改变了模块 ABI**：新增 `FileViewerReadOnly.kt` 的全部符号（`FeedbackBar` 转 public）、
 * `BrowseTextKey` +1（53 → 54）。
 *
 * ## 466 删掉了 §4.1 的零调用方接口
 *
 * `browse/BrowseContracts.kt`（73 行 / 5 个公开类型：`BrowseEngine` / `CachedJson` / `BrowseCache` /
 * `BrowsePrefs` / `BrowseNavigator`）**整文件删除**。444 落它时文件自己的 KDoc 就写着「只有接口，没有实现，
 * 也没有调用方……B4 起按真实调用收敛（规格 §6：不预先加没有调用方的能力）」；B4–B6 实际走的是 §4.2 的
 * 「壳取数、模块只渲染」，B5a 明确记「不为它们落实现」—— 到 466 全仓仍然零实现 / 零调用方 / 零测试
 * （只有 `settings.gradle.kts` 与本文件两处注释提到）。删掉的是**代码**，设计意图留在规格 §4.1 与 444 的记录里。
 * 形状也不合用：`BrowsePrefs` 只有三个字段、`BrowseNavigator` 写死 5 个 GitHub 目的地、`BrowseEngine` 约定
 * JSON 原文 —— 是页面时代的快照。**本批改变了模块 ABI**（少 5 个公开类型；`:app` 零改动）。
 *
 * 模块真正在用的注入契约（都有真实调用方 + 壳实现）：448 起的 `BrowseServices` / `BrowseEnhancements` /
 * `TranslateHost` / `TranslateBubbleSession` / `ImageHost` / `BrowseFonts` / `BrowseFontPick`，
 * 三个写入口回调（`IssueDetailActions` / `PullDetailActions` / `OverviewActions`），以及 `:ui-kit` 的
 * `MotionSettings` / `ThemeSettings` / `ThemeFonts`。插件化的契约要按真实调用重新定义（见 PLAN §五）。
 *
 * ## 662 搬了什么（热门面板的保留状态与失败态）
 *
 * 模块新文件 `ui/search/TrendingState.kt`：`TrendingSince`（周期档位）+ `icon()` + `TRENDING_TTL_MS` +
 * `TrendingViewModel`（按周期各存一份快照、换档让在途响应作废）+ `TrendingFailRow`；`TrendingPanelTest` 7 条随搬。
 * 壳的 `TrendingPanel.kt` 只剩取数容器（`RustBridge.trending` / `Logger.net` / 三态接线）。
 * `TrendingSince` 不再带 `@StringRes labelRes`（模块不碰 `:app` 的 `R`），改出共享键
 * `BrowseTextKey.TRENDING_SINCE_*`（壳的 `BrowseTextShell.kt` 穷尽 `when` 多三条）；失败行的两句早就是共享键
 * （`ERROR_LOAD_FAILED` / `ACTION_RETRY`）。依赖新增 `lifecycle-viewmodel-ktx`（`ViewModel` / `viewModelFactory`）。
 * **本批改变了模块 ABI**：新增 `TrendingSince` / `TrendingViewModel` / `TrendingFailRow` / `TRENDING_TTL_MS` /
 * `TrendingSince.icon()`，共享键多三个。
 *
 * ## 包名口径
 * 搬来的文件仍是 `com.branchbase.ui.repository` / `com.branchbase.ui.search`（跨模块 split package，
 * `:app` 的 import 一行未改；**包名收敛推迟到 `:appLite` 批** —— `:ui-kit` / `:theme-api` 已在 B7c 收敛）；
 * 新接口用干净的 `com.branchbase.browse`。
 * 模块 `namespace = "com.branchbase.browse"`。
 */
android {
    namespace = "com.branchbase.browse"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // core 收口函数的共享位置（versionCode 445 / D6 裁决 ②）：`optNonNullString` 与 `engineErrorStatus` / 认码。
    // 包名仍是 com.branchbase.core（split package，推迟到 :appLite 批收敛）。
    implementation(project(":core-json"))

    // `LabelChip.onColor` / `color` 用 `androidx.compose.ui.graphics.Color`（纯值类，不带 `@Composable`，
    // 所以**不需要** compose 编译器插件；B4 搬 README 渲染器时再连插件一起加）。
    // 版本由 Compose BOM 决定（与 `:theme-api` / `:ui-kit` 同一份），不单独写版本号 ——
    // 单独写 `implementation(libs.androidx.ui)` 会解析不出版本（`Could not find androidx.compose.ui:ui:`）。
    implementation(platform(libs.androidx.compose.bom))
    // Modifier / Alignment / clip / Color / AnnotatedString / dp·sp（B3 余下起 `LabelChip.onColor` 就用它）
    implementation(libs.androidx.ui)
    // B4a（versionCode 446）起：MarkdownBody 的 `Icon` / `Text`
    // （foundation 的 background / layout / shape / horizontalScroll 由它传递，与 `:ui-kit` 同一口径）
    implementation(libs.androidx.material3)
    // B4a 起：MarkdownBody 的 `Primer.*`（`:theme-api` 纯令牌）与 `BranchbaseIcons`（`:ui-kit` 图标清单）
    implementation(project(":theme-api"))
    implementation(project(":ui-kit"))
    // B4b 起：ReadmeWebView 的 `Lifecycle` / `LifecycleEventObserver`（WebView 的暂停 / 恢复门控）
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // 662 起：`TrendingState.kt` 的 `ViewModel` / `viewModelFactory { initializer { … } }`（热门面板的保留状态）
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    // B4b 起：`Dispatchers.IO` / `withContext` / `CoroutineScope`（正文组装放后台线程、翻译桥的作用域）
    implementation(libs.kotlinx.coroutines.android)
    // B5a（versionCode 454）起：Issue 详情只读内容的作者头像（`AsyncImage`）。
    // 只用 Coil 的图片加载，不依赖 :imageviewer（看图仍是可选增强，lite 不装）。
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
    // JVM 单测里 android.jar 的 org.json 是空壳（方法抛 not mocked），补真实实现
    testImplementation(libs.org.json)
}
