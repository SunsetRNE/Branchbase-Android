package com.branchbase.browse

/**
 * 模块侧的**文案键**：只描述「哪一句话」，不带资源 ID。
 *
 * ## 两族键（versionCode 456 / B5c 起）
 *
 * | 族 | 字符串在哪 | 谁解析 |
 * |---|---|---|
 * | [BrowseTextKey]（共享键，52 个） | `:app` 的 `res` | 壳（唯一映射点 `:app` 的 `browse/BrowseTextShell.kt`，穷尽 `when`）|
 * | [BrowseOwnedKey]（独占键，141 个） | **模块自己的 `res`**（`values` / `values-en`）| 模块（`browse/BrowseOwnedText.kt` 的穷尽 `when` → 模块自己的 `R`）|
 *
 * ## 为什么是两张表而不是一个枚举加一个「归属」标志
 *
 * D6 裁决 ①（versionCode 445）定的是「模块只返回 key、壳映射成 `R`」，当时模块不带 `res`。
 * B5c 按规格 §3.2 的「谁独占谁拥有」把两个目标页独占的字符串搬进了模块的 `res`：
 * 独占键由模块读自己的 `R`，共享键（`:app` 的页面还在用同一句）仍走壳映射。
 * 两族各自要一张**穷尽**的映射表 —— 新增 key 漏映射必须编译不过；一个枚举做不到两张都穷尽
 * （一边写 `else` 就等于把「漏映射编译不过」这条保证丢掉）。所以按类型分成两个枚举，
 * 共同实现 [BrowseKey]，[BrowseText] 与模块的读文案入口都以 [BrowseKey] 为参数。
 *
 * ## 与 `:ui-kit` 的 `LocalizedText` 的关系
 *
 * `LocalizedText` 携带 `@StringRes Int` + 参数 + 可选 `raw` / `quantity`，是 `:ui-kit` 的模型；
 * [BrowseText] 是它的**模块侧前身**：同样的「资源 + 参数」结构，但资源换成 [BrowseKey]。
 * 共享键由壳转成 `LocalizedText`（`BrowseText.toLocalizedText()`，参数里的嵌套 [BrowseText] 递归转），
 * 独占键由模块直接 `stringResource` —— 之后的渲染、复数、原文透出全部复用既有能力。
 *
 * ## key 的命名口径
 *
 * 枚举名 = 资源键去掉前缀后的**大写下划线**形态（`search_error_rate_limited` →
 * `SEARCH_ERROR_RATE_LIMITED`），一一对应、不重排；两族的映射表与 `values` / `values-en`
 * 的键集合由钉子测试校验（每个 key 在中英两边都存在且值不同）。
 */
sealed interface BrowseKey

/**
 * **共享键**：字符串仍在 `:app` 的 `res` 里（`:app` 的页面与模块都要用同一句）。
 *
 * 模块只出 key，壳映射成自己的 `R.string` —— `:app` 的 `browse/BrowseTextShell.kt` 是唯一映射点
 * （穷尽 `when`，新增共享键漏映射编译不过）；未来的 `:appLite` 会有自己的一份映射。
 */
enum class BrowseTextKey : BrowseKey {
    // ── 搜索（ui/search/SearchQuery.kt / SearchRows.kt / SearchOptionsContent.kt） ──
    SEARCH_ERROR_RATE_LIMITED,
    SEARCH_ERROR_CAP_REACHED,
    SEARCH_ERROR_VALIDATION,
    SEARCH_ERROR_UNAUTHORIZED,
    SEARCH_ERROR_NO_RESPONSE,
    SEARCH_ERROR_RAW,
    // versionCode 459 / B6c：搜索页的只读渲染搬进模块，下面 5 句是 `:app` 的页面与模块共用的同一句
    // （模块经 `browseText` 拿，壳自己也读资源）。搜索页**独占**的那批键见 [BrowseOwnedKey]；
    // 搜索页五种空态与「输入关键词」那 6 句只有壳的取数容器在读，不进这张表（没有模块调用方，规格 §6）。
    ACTION_CLEAR_SEARCH,
    ACTION_SEARCH,
    ACTION_DONE,
    LABEL_LANGUAGE,
    LABEL_ALL_LANGUAGES,

    // ── 热门仓库（ui/search/TrendingState.kt，versionCode 662：周期档位搬进模块，文案仍在 `:app` 的 res） ──
    TRENDING_SINCE_DAILY,
    TRENDING_SINCE_WEEKLY,
    TRENDING_SINCE_MONTHLY,

    // ── 仓库模型（ui/repository/RepositoryModels.kt） ──
    RELATION_OWN,
    RELATION_COLLABORATOR,
    RELATION_FOREIGN,
    RELATION_NOT_COLLABORATOR,

    // ── 仓库页 tab（ui/repository/RepoDeepLink.kt 的 RepoPage） ──
    REPO_PAGE_OVERVIEW,
    REPO_PAGE_CODE,
    REPO_PAGE_ISSUES,
    REPO_PAGE_WORKFLOWS,
    REPO_PAGE_RELEASES,
    REPO_PAGE_PULL_REQUESTS,
    REPO_PAGE_COMMITS,
    REPO_PAGE_SETTINGS,
    REPO_PAGE_MORE,

    // ── Markdown 正文（ui/repository/MarkdownBody.kt，versionCode 446 / B4a） ──
    /** 任务清单已勾选时的读屏文案（勾选图标的 `contentDescription`）。 */
    STATE_COMPLETED,

    // ── Issue 详情只读内容（ui/repository/IssueDetailContent.kt，versionCode 454 / B5a） ──
    // 命名口径不变：枚举名小写 = 资源键（`action_back` → `ACTION_BACK`）。
    ACTION_BACK,
    ACTION_MORE,
    ACTION_COPY_LINK,
    ACTION_OPEN_IN_BROWSER,
    ACTION_SHARE,
    // 「展开 / 收起」这一对：Issue 详情在用，仓库概览的语言卡底（OverviewContent.kt）也用同一句；
    // `:app` 的折叠头（关于页校验说明 / 分支对比 / 翻译设置）还在直接读这两个资源，所以是共享键。
    ACTION_EXPAND,
    ACTION_COLLAPSE,
    FILTER_ALL,
    ERROR_LOAD_FAILED,
    ERROR_NO_BROWSER,
    TOAST_LINK_COPIED,

    // ── 列表分页页脚（ui/repository/ListPagingFooter.kt，versionCode 455 / B5b） ──
    LIST_LOAD_MORE_FAILED,
    ACTION_RETRY,
    ACTION_LOAD_MORE,
    STATE_LOADING,

    // ── 仓库概览只读内容（ui/repository/OverviewContent.kt，versionCode 457 / B6a） ──
    ACTION_STAR,
    ACTION_FORK,
    LABEL_CONTRIBUTORS,
    STATE_NO_CONTRIBUTORS,

    // ── 列表行卡（ui/repository/ListRows.kt，versionCode 458 / B6b） ──
    // 发布行的三枚徽章与「新建发布」入口：壳里的发布详情 / 编辑页还在用同一句。
    ACTION_NEW_RELEASE,
    LABEL_LATEST_RELEASE,
    LABEL_PRERELEASE,
    LABEL_DRAFT,
    // 状态短名里的「已关闭 / 已合并」：壳里的 Issue 详情与合并流程还在用同一句
    //（「开启 / 草稿」只在模块里渲染，见 [BrowseOwnedKey]）。
    STATE_CLOSED,
    STATE_MERGED,

    // ── 相对时间（ui/repository/RelativeTime.kt，versionCode 458 / B6b） ──
    /** 一分钟内的「刚刚」；分钟 / 小时 / 天是复数键，见 [BrowsePluralKey]。 */
    RELATIVE_JUST_NOW,

    // ── 首页 / 常用仓库页只读内容（ui/home/FrequentRepoRows.kt + HomeRows.kt，versionCode 460 / B6d） ──
    // 命名口径不变：枚举名小写 = 资源键（`action_remove` → `ACTION_REMOVE`）。
    // 这两句是 `:app` 的页面与模块共用的同一句：发布编辑页的「移除」、壳的仓库卡 / 个人页 /
    // 子页的「此项目暂无描述」。这两个页面独占的那批键见 [BrowseOwnedKey]。
    ACTION_REMOVE,
    STATE_NO_REPO_DESCRIPTION,

    // ── 文件查看器只读块（ui/repository/FileViewerReadOnly.kt，versionCode 461 / B6e） ──
    // 命名口径不变：枚举名小写 = 资源键（`action_edit` → `ACTION_EDIT`）。
    // 这一页**没有独占键**：四个只读块里只有「返回」（上面已有的共享键）与这一句；
    // 壳的发布页与本页的 git 气泡还在用同一句，所以它是共享键。
    ACTION_EDIT,
}

/**
 * **复数键**（共享）：字符串仍在 `:app` 的 `res/plurals` 里，壳映射。
 *
 * 概览页的贡献者行要显示「N 次提交」—— 中文只有 `other`，英文有 `one` / `other`，
 * 模块不能自己拼（`1 commit` / `2 commits` 的语序与单复数都由资源决定）。
 *
 * 为什么单独一个枚举而不是给 [BrowseTextKey] 加 `isPlural` 标志：复数键映射的是 `R.plurals`，
 * 与 `R.string` 不是同一张表；混在一起就得在壳的穷尽 `when` 里按标志分派，
 * 「漏映射编译不过」这条保证会被 `else` 稀释。等第一枚**独占**复数键出现时，再按两族键的同一口径
 * 加一张独占复数表 —— B6d（versionCode 460）搬首页时**没有**这样的键：待处理条数的唯一引用点
 * 在留壳的折叠头里，模块里零调用方，按规格 §6 不为它预先建表。
 */
enum class BrowsePluralKey {
    /** 贡献者行尾的提交次数（`%1$s 次提交` / `%1$s commit(s)`）。 */
    LABEL_COMMIT_COUNT,

    /** 相对时间的三档（`ui/repository/RelativeTime.kt`，versionCode 458 / B6b）。 */
    RELATIVE_MINUTES,
    RELATIVE_HOURS,
    RELATIVE_DAYS,
    /**
     * 文件树右列的三档（`ui/repository/RelativeTime.kt` 的 `treeAgeOf`，2026-12-21）。
     *
     * 跨周 / 跨月 / 跨年之后「73 天前」不如「2 个月前」好读 —— 这一列要读的是「多久没动过」。
     * 数量为 1 的那一档不走复数（GitHub 写「上周 / 上个月 / 去年」，见 [BrowseOwnedKey]）。
     */
    RELATIVE_WEEKS,
    RELATIVE_MONTHS,
    RELATIVE_YEARS,
}

/**
 * **独占键**：字符串在模块自己的 `res` 里（versionCode 456 / B5c 搬进来 62 个，457 / B6a 再搬 14 个，
 * 458 / B6b 再搬 4 个，459 / B6c 再搬 46 个，460 / B6d 再搬 13 个，462 / B7a 再搬 2 个
 * —— 计数条的「结果」与「代码结果」两个单位改由模块按类型自己取）。
 *
 * 只被模块里的只读页面 / 模型渲染，`:app` 的页面不再引用 —— 模块读自己的 `R`
 * （`browse/BrowseOwnedText.kt` 的穷尽 `when`，漏映射编译不过）。命名口径同 [BrowseTextKey]：
 * 枚举名小写 = 资源键。
 */
enum class BrowseOwnedKey : BrowseKey {
    // ── Markdown 正文（ui/repository/MarkdownBody.kt） ──
    /** 代码块工具条上的「复制」。 */
    ACTION_COPY,

    // ── Issue 详情只读内容（ui/repository/IssueDetailContent.kt） ──
    ACTION_SHARE_ISSUE,
    ACTION_SHOW_EARLIER,
    ACTION_EXPAND_FULL_TEXT,
    ACTION_ADD_REACTION,
    ACTION_COPY_COMMENT_LINK,
    ACTION_COPY_MARKDOWN,
    ACTION_EDIT_COMMENT,
    ACTION_DELETE_COMMENT,
    ISSUE_TIMELINE_COMMENTS_ONLY,
    ISSUE_TIMELINE_EVENTS_ONLY,
    ISSUE_STATE_OPEN,
    ISSUE_STATE_CLOSED,
    ISSUE_STATE_CLOSED_COMPLETED,
    ISSUE_STATE_CLOSED_NOT_PLANNED,
    LABEL_ISSUE_META,
    LABEL_COMMENTED_AT,
    LABEL_COMMENT_ACTIONS,
    LABEL_PLUS,
    SUFFIX_EDITED,
    TOAST_CODE_COPIED,
    TOAST_COMMENT_LINK_COPIED,
    TOAST_MARKDOWN_COPIED,

    // ── PR / 提交详情只读内容（ui/repository/PullCommitDetailContent.kt） ──
    ACTION_MERGE_THIS_PR,
    ACTION_RESOLVE_LOCALLY,
    ACTION_EXPAND_FILE_DIFF,
    LABEL_MERGE_INTENT,
    LABEL_FILES_CHANGED_COUNT,
    LABEL_PULL_REVIEWS,
    LABEL_PULL_COMMENTS,
    NOTE_PULL_PATCH_UNAVAILABLE,
    STATE_NO_PULL_COMMENTS,
    STATE_REVIEW_APPROVED,
    STATE_REVIEW_CHANGES_REQUESTED,
    STATE_REVIEW_DISMISSED,
    STATE_REVIEW_PENDING,
    STATE_REVIEW_COMMENTED,

    // ── 列表分页页脚（ui/repository/ListPagingFooter.kt） ──
    LABEL_LIST_ALL_LOADED,

    // ── 模型层：只被模块渲染的键（ui/repository/RepositoryModels.kt） ──
    BADGE_AUTHOR,
    BADGE_OWNER,
    BADGE_MEMBER,
    BADGE_COLLABORATOR,
    BADGE_CONTRIBUTOR,
    MERGE_HINT_CONFLICT,
    MERGE_HINT_MISSING_BRANCH,
    MERGE_HINT_CALCULATING,
    MERGE_LOCAL_HINT_NO_LOCAL,
    MERGE_LOCAL_HINT_FORK,
    MERGE_LOCAL_HINT_READY,
    TIMELINE_LABEL_ADDED,
    TIMELINE_LABEL_REMOVED,
    TIMELINE_ASSIGNED,
    TIMELINE_UNASSIGNED,
    TIMELINE_CLOSED_NOT_PLANNED,
    TIMELINE_CLOSED_COMPLETED,
    TIMELINE_REOPENED,
    TIMELINE_MILESTONED,
    TIMELINE_DEMILESTONED,
    TIMELINE_RENAMED,
    TIMELINE_REFERENCED_ISSUE,
    TIMELINE_REFERENCED_COMMIT,
    TIMELINE_CROSS_REFERENCED,

    // ── 仓库概览只读内容（ui/repository/OverviewContent.kt，versionCode 457 / B6a） ──
    LABEL_FILE_LIST,
    LABEL_README,
    STATE_LOADING_README,
    STATE_NO_README,
    LABEL_LICENSE,
    LABEL_NONE_VALUE,
    LABEL_CONTRIBUTORS_TOTAL,
    ACTION_VIEW_ALL,
    STATE_LOADING_CONTRIBUTORS,
    LABEL_LANGUAGES,
    LABEL_LANGUAGES_TOTAL,
    STATE_LOADING_LANGUAGES,
    STATE_NO_LANGUAGE_DATA,
    ACTION_WATCH,
    STATE_IGNORED,
    STATE_STARRED,

    // ── 列表行卡（ui/repository/ListRows.kt，versionCode 458 / B6b） ──
    /** 「上一层」行的读屏标签（那一行显示的是 `..`，看名字读不出含义）。 */
    NAV_UP_ONE_LEVEL,
    /** 发布行尾的附件数。 */
    SUFFIX_ASSET_COUNT,
    // 代码页路径条（ui/repository/ListRows.kt 的 `PathFilterBar`）：倒金字塔菜单的三档与它的读屏标签。
    /** 路径条右端那枚倒金字塔的读屏标签。 */
    LABEL_PATH_MATCH_MODE,
    /** 严格：按前缀、区分大小写。 */
    PATH_MATCH_STRICT,
    /** 忽略大小写。 */
    PATH_MATCH_IGNORE_CASE,
    /** 粗略：子串命中即可。 */
    PATH_MATCH_ROUGH,
    /** 整条输入零命中时，输入框最右边那枚「创建」的读屏标签。 */
    LABEL_CREATE_PATH,
    // 文件树右列（`ui/repository/RelativeTime.kt` 的 `treeAgeOf`）：数量为 1 的那一档不写数字。
    /** 上周。 */
    RELATIVE_LAST_WEEK,
    /** 上个月。 */
    RELATIVE_LAST_MONTH,
    /** 去年。 */
    RELATIVE_LAST_YEAR,
    // 状态短名里只在模块里渲染的两档（「已关闭 / 已合并」壳里另有调用点，见 [BrowseTextKey]）。
    STATE_OPEN,
    STATE_DRAFT,

    // ── 搜索页只读渲染（ui/search/SearchRows.kt + SearchOptionsContent.kt，versionCode 459 / B6c） ──
    // 判据同 B5c：搬完之后 `:app` 主源集不再直接引用这些键 —— 其中 10 个原本是共享键
    // （结果计数两条、加载更多进度、搜索页 Tab 的 7 个展示名），随页面一起转成独占。
    /** 搜索框的占位文案。 */
    HINT_SEARCH_OR_JUMP,
    /** 选项入口卡的名字。 */
    LABEL_SEARCH_OPTIONS,
    /** 徽标条上的「高级 N」。 */
    SEARCH_BADGE_ADVANCED,
    /** 仓库结果上的「我的」徽章。 */
    LABEL_MINE,
    /** 代码结果里「同 sha 的其它路径」被折叠时的提示。 */
    NOTE_PATHS_TRUNCATED,
    /** 代码结果上的「匹配 N 处」胶囊。 */
    LABEL_MATCH_COUNT,
    /** 选项抽屉的标题。 */
    TITLE_SEARCH_OPTIONS,
    SEARCH_OPTIONS_TARGET,
    SEARCH_OPTIONS_SORT,
    SEARCH_OPTIONS_MORE,
    /** 排序只对仓库搜索生效（其余类型选了也不生效）。 */
    SEARCH_SORT_REPOS_ONLY,
    ACTION_CLEAR_ADVANCED,
    /** 高级筛选行已填值时的「名称：值」。 */
    LABEL_NAME_VALUE,
    /** 高级筛选行未填值时的「名称（语法）」。 */
    LABEL_NAME_SYNTAX,
    ACTION_APPLY,
    /** 仓库结果的说明行：「语言 · N 星」。 */
    SEARCH_REPO_META,
    SEARCH_SORT_BEST,
    SEARCH_SORT_STARS,
    SEARCH_SORT_FORKS,
    SEARCH_SORT_UPDATED,
    ADVANCED_FILTER_OWNER,
    ADVANCED_FILTER_SIZE,
    ADVANCED_FILTER_FOLLOWERS,
    ADVANCED_FILTER_FORKS,
    ADVANCED_FILTER_STARS,
    ADVANCED_FILTER_CREATED,
    ADVANCED_FILTER_PUSHED,
    ADVANCED_FILTER_TOPIC,
    ADVANCED_FILTER_LICENSE,
    ADVANCED_FILTER_ARCHIVED,
    ADVANCED_FILTER_VISIBILITY,
    /** 页脚转圈时的「加载中…」。 */
    STATE_LOADING_ELLIPSIS,
    /** 页脚的「已到底」。 */
    STATE_END_OF_RESULTS,
    /** 结果单位（`searchResultCountText` 的嵌套参数）：通用「结果」。 */
    LABEL_RESULTS,
    /** 结果单位：代码搜索的「代码结果」。 */
    LABEL_CODE_RESULTS,
    /** 结果单位：PR / 提交 / 话题三类。 */
    LABEL_PULL_RESULTS,
    LABEL_COMMIT_RESULTS,
    LABEL_TOPIC_RESULTS,
    /** 结果计数条读屏念的那句（两种形态）。 */
    RESULT_COUNT_ALL,
    RESULT_COUNT_PARTIAL,
    /** 底部「加载更多（已显示 N / 共 M）」。 */
    SEARCH_LOAD_MORE_PROGRESS,
    /** 搜索页 Tab / 选项抽屉里的展示名（ui/search/SearchType.kt 的 `labelKey`）。 */
    SEARCH_TYPE_CODE,
    SEARCH_TYPE_REPOS,
    SEARCH_TYPE_ISSUES,
    SEARCH_TYPE_PULLS,
    SEARCH_TYPE_USERS,
    SEARCH_TYPE_COMMITS,
    SEARCH_TYPE_TOPICS,

    // ── 首页 / 常用仓库页只读内容（ui/home/FrequentRepoRows.kt + HomeRows.kt，versionCode 460 / B6d） ──
    // 判据同 B5c：搬完之后 `:app` 主源集不再直接引用这些键 —— 常用仓库页的抽屉与徽标 6 句、
    // 仓库徽标的「私有」、活动列表的 6 句整句文案。
    /** 右上角计数徽标与抽屉里那枚蓝徽标：「已置顶 N / 5」。 */
    LABEL_FREQUENT_REPOS_PINNED_COUNT,
    /** 抽屉标题：「首页置顶仓库」。 */
    LABEL_FREQUENT_REPOS_PINNED,
    /** 抽屉里的「全部取消置顶」。 */
    ACTION_UNPIN_ALL,
    /** 抽屉里那枚灰徽标：「共 N 个仓库」。 */
    LABEL_FREQUENT_REPOS_TOTAL_REPOS,
    /** 抽屉里的顺序说明：「最多 N 个，顺序就是首页的显示顺序」。 */
    NOTE_FREQUENT_REPOS_PIN_ORDER,
    /** 抽屉里一个都没置顶时的那句。 */
    NOTE_FREQUENT_REPOS_SELECTED_EMPTY,
    /** 仓库徽标里的「私有」。 */
    LABEL_REPO_PRIVATE,
    /** 活动列表的 6 句整句文案（参数 = 动作人、仓库名；语序由资源决定）。 */
}

/**
 * 一段**待解析**的模块侧文案：key + 参数（参数可以是数字、字符串，也可以嵌套 [BrowseText]）。
 *
 * 渲染不在数据里：共享键由壳转成自己的 `LocalizedText` 再解析（`:app` 的 `BrowseText.toLocalizedText()`）；
 * 独占键由模块的读文案入口 `browseText(text)` 直接解析成字符串。
 * 这样模块的解析函数仍然可以在纯 JVM 单测里断言（断言 key 与参数，不碰资源）。
 */
data class BrowseText(
    val key: BrowseKey,
    val args: List<Any> = emptyList(),
)
