package com.branchbase.ui.repository

import com.branchbase.browse.BrowseTextKey

/**
 * 仓库页的 tab（D6 裁决 ③：与 [RepoDeepLink] 一起从 2,582 行的仓库壳 `RepositoryScreen.kt` 拆出搬进模块）。
 *
 * [labelKey] 是**显示**文案，跟随界面语言 —— 模块只给 key，壳映射成自己的 `R.string`
 * （`:app` 侧是 `val RepoPage.labelRes` 扩展属性，调用点一行未改）；[logLabel] 是**日志**专用的
 * 中文名。两者不能合并：日志按约定固定中文，界面语言一换，日志侧就对不上了（同 `ProfileTab`）。
 */
enum class RepoPage(val labelKey: BrowseTextKey, val logLabel: String) {
    Overview(BrowseTextKey.REPO_PAGE_OVERVIEW, "项目页"),
    Code(BrowseTextKey.REPO_PAGE_CODE, "代码"),
    Issues(BrowseTextKey.REPO_PAGE_ISSUES, "issue"),
    Workflows(BrowseTextKey.REPO_PAGE_WORKFLOWS, "工作流"),
    Releases(BrowseTextKey.REPO_PAGE_RELEASES, "发布"),
    PullRequests(BrowseTextKey.REPO_PAGE_PULL_REQUESTS, "拉取请求"),
    Commits(BrowseTextKey.REPO_PAGE_COMMITS, "提交"),
    Settings(BrowseTextKey.REPO_PAGE_SETTINGS, "设置"),
    More(BrowseTextKey.REPO_PAGE_MORE, "更多"),
}

/**
 * 仓库深链接目标：从通知等外部入口直达仓库的某个子页/详情页。
 * 仅用于初始化 `RepositoryScreen` 的状态（后续用户操作覆盖）。
 *
 * 搬进模块后 `SearchTarget.toRepoDeepLink()` 也在模块里（搜索结果与通知走**同一条路由**）；
 * `RepoDeepLinkSaver`（Compose `Saver`）与落点纯函数（`tabPageOf` / `initialCodePageOpen`）留在 `:app` 的仓库壳里。
 */
data class RepoDeepLink(
    val owner: String,
    val repo: String,
    val page: RepoPage? = null,       // 初始 tab（默认 Overview）
    val issueNumber: Long? = null,    // 直达 issue 详情
    val pullNumber: Long? = null,     // 直达 PR 详情
    val commitSha: String? = null,    // 直达提交详情
    val runId: Long? = null,          // 直达 Run 详情
    val path: String? = null,         // 直达文件查看页（代码搜索结果用）
    /**
     * 进页就把 Git 面板展开到**视图档**（工作台）。
     *
     * 唯一的出发点是「设置 → 本地仓库」那一行的进入入口：用户在那里看到的是一排本地副本，
     * 点进去要的是**工作台**（分支 / 改动 / 引用），不是仓库首页。
     * 它**隐式带上文件列表页**（见 `initialCodePageOpen`）—— 「进入」要的就是那一页加工作台。
     */
    val openGitPanel: Boolean = false,
)
