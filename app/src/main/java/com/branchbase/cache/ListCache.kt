package com.branchbase.cache

/**
 * 仓库内「列表类页面」的缓存契约（代码树 / Issue / PR / 提交 / 工作流 / 发布）。
 *
 * 这些页面原先**完全不缓存**：每次切 tab 都重新请求，配合「每个请求新建 TLS 连接」
 * 就是「切一下 tab 等一秒」的主因。统一走这里之后：
 * - 进入页面先直出上次内容（[readStale]），再后台回源刷新（stale-while-revalidate）；
 * - 预加载（[RepoPrefetcher]）可以提前把常用 tab 的第一页写进同一批 key，切 tab 即秒开。
 *
 * TTL 见 `SearchCacheManager.ttlFor("仓库列表")` —— 列表变化比仓库信息频繁，取 5 分钟。
 * **TTL 内命中不再回源**（[readCached] 返回 `fresh = true`）：419 之前页面只做了「先直出」，
 * 每次重新可见仍会无条件 GET 一次，等于缓存只省了首帧、没省请求。
 */
object ListCache {

    const val TYPE = "仓库列表"

    // ── 页面标识（拼进 key，避免不同列表互相覆盖） ──
    const val PAGE_CODE = "code"
    /** 代码树右列的「每个条目最后一次提交时间」（与 `PAGE_CODE` 同一套 params 约定）。 */
    const val PAGE_CODE_TIMES = "code-times"
    const val PAGE_ISSUES = "issues"
    /** issue 筛选面板的三份小数据（各自 TTL 5 分钟）：各状态计数 / 仓库标签 / 贡献者。 */
    const val PAGE_ISSUE_COUNTS = "issue-counts"
    const val PAGE_ISSUE_LABELS = "issue-labels"
    const val PAGE_ISSUE_AUTHORS = "issue-authors"
    const val PAGE_PULLS = "pulls"
    const val PAGE_COMMITS = "commits"
    const val PAGE_WORKFLOWS = "workflows"
    const val PAGE_RELEASES = "releases"
    /** 仓库标签（发布页数量卡浮窗里的「标签」视图）。 */
    const val PAGE_TAGS = "tags"

    /**
     * 缓存键：`repo-list:{page}:{owner}/{repo}[:params]`
     * @param params 影响结果的参数（如代码树目录、分支、PR 的 base），必须参与键
     */
    fun key(owner: String, repo: String, page: String, params: String = ""): String =
        buildString {
            append("repo-list:").append(page).append(':').append(owner).append('/').append(repo)
            if (params.isNotEmpty()) append(':').append(params)
        }

    /** 代码树页的 params 约定（目录与分支都会影响结果，空值用空串占位）。 */
    fun codeParams(path: String, branch: String?): String = "$path|${branch.orEmpty()}"

    suspend fun read(manager: SearchCacheManager, key: String): String? = manager.get(key, TYPE)

    suspend fun readStale(manager: SearchCacheManager, key: String): String? = manager.getStale(key, TYPE)

    /**
     * 读列表缓存并返回新鲜度（2026-12-03，versionCode 419）。
     *
     * 页面拿到 `fresh = true` 时必须**跳过回源**；`fresh = false` 时先直出、再回源。
     * 这正是 issue #4 P1-11 修掉的那条：「先 readStale 再无条件 GET」。
     */
    suspend fun readCached(manager: SearchCacheManager, key: String): CachedValue? =
        manager.getCached(key, TYPE)

    suspend fun write(manager: SearchCacheManager, key: String, json: String) {
        manager.put(key, TYPE, json)
    }
}
