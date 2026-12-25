package com.branchbase.ui.repository

import org.json.JSONArray
import org.json.JSONObject
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseText
import com.branchbase.browse.BrowseTextKey
import com.branchbase.core.optNonNullString

/**
 * 仓库详情页数据模型与 JSON 解析（对齐 `core/src/html` 解析器的输出 + GitHub REST）。
 *
 * ## 模块口径（versionCode 445 / D6 裁决 ①）
 *
 * 本文件已搬进 `:feature-browse`：模块不碰 `R`、不认识 `Context`，所以原先返回 `@StringRes Int` /
 * `LocalizedText` 的地方一律改成返回 [BrowseTextKey] / [BrowseOwnedKey] / [BrowseText]（key + 参数）。
 * B5c（versionCode 456）起两族键的归属：共享键（`RepoRelation` / 仓库页 tab）由壳映射成自己的 `R.string`
 * （`:app` 侧保留同名扩展属性 `RepoRelation.labelRes` / `RepoPage.labelRes`，调用点一行未改）；
 * 独占键（评论徽章 / 合并提示 / 时间线事件）只在模块里渲染，字符串在模块自己的 `res` 里。
 * `parseDestination` 由 `internal` 转 **public**（`:app` 的 `RepositoryListScreens.kt` 在用）。
 */

// ── 仓库信息（GET /repos/{owner}/{repo}） ──
data class RepoInfo(
    val fullName: String,
    val name: String,
    val description: String,
    val stars: Long,
    val forks: Long,
    val watchers: Long,
    val license: String?,          // spdx_id，无则 null（显示「无」）
    val defaultBranch: String,
    val ownerLogin: String,
    /** 当前登录用户是否有写权限（`permissions.push`）—— 决定编辑/新建入口是否显示。 */
    val canPush: Boolean = false,
    /** 当前登录用户是否至少有读权限（`permissions.pull`）。 */
    val canPull: Boolean = true,
    /** 是否私有仓库（判定关系时用来兜底「能不能读到」）。 */
    val isPrivate: Boolean = false,
    /** owner 类型：`User` / `Organization`。 */
    val ownerType: String? = null,
    /** 当前登录用户是否有 issue 分诊权限（`permissions.triage`）—— 决定关闭/重开按钮。 */
    val canTriage: Boolean = false,
    /**
     * 是否允许复刻（`allow_forking`）。
     *
     * 组织可以整体关闭复刻，此时网页版的复刻按钮是禁用态；判定见
     * [RepoRelationRules.forkDecision]。默认 `true`：字段缺失（老缓存）时不能把按钮误判成禁用。
     */
    val allowForking: Boolean = true,
    /** 本仓库自身是否是一个复刻（`fork`）。 */
    val isFork: Boolean = false,
    /** 复刻来源的 `owner/name`（`parent.full_name`），非复刻为 null。 */
    val parentFullName: String? = null,
    /**
     * 是否已归档（`archived`）。
     *
     * 1.1.5 起「上游」会用这一位判出「上游已归档」：归档仓库只读 —— 可以拉取、比对，
     * 但推不上去、也开不了新 PR。字段缺失（老缓存）按未归档处理。
     */
    val archived: Boolean = false,
    /**
     * owner 的头像地址（`owner.avatar_url`）。
     *
     * 1.4.95 仓库概览页改成浮层卡之后，身份卡左侧要与搜索页的仓库行卡同一形状
     * （26dp 头像 / 7dp 圆角，见 `SearchResultRow`）；这份 JSON 本来就在响应里，
     * 多解一个字段即可，**不要为此另发一次 `/users/{login}`**。
     * 字段缺失（老缓存）时为 null，`Avatar` 会退回首字母底色。
     */
    val ownerAvatarUrl: String? = null,
)

// ── 链接跳转目标（对齐 matcher 输出） ──
data class Destination(
    val type: String,              // repo/blob/tree/issue/pull/commit/user/anchor/external/raw
    val owner: String? = null,
    val repo: String? = null,
    val branch: String? = null,
    val path: String? = null,
    val lines: String? = null,     // 行号锚点（如 "L12-L34"）
    val number: Long? = null,
    val sha: String? = null,
    val login: String? = null,
    val url: String = "",
    val isOwn: Boolean = false,
    val isExternal: Boolean = false,
)

// ── 语言 / 贡献者 ──
data class LanguageStat(
    val name: String,
    val bytes: Long,
    val percent: Double,           // 0..100
)

data class Contributor(
    val login: String,
    val avatarUrl: String?,
    val commits: Long,
)

// ── 分支（GET /repos/{o}/{r}/branches） ──
data class BranchItem(
    val name: String,
    val protected: Boolean = false,
)

// ── 解析函数 ──

fun parseRepoInfo(json: String): RepoInfo? = runCatching {
    val o = JSONObject(json)
    RepoInfo(
        fullName = o.optNonNullString("full_name"),
        name = o.optNonNullString("name"),
        description = o.optNonNullString("description").orEmpty(),
        stars = o.optLong("stargazers_count"),
        forks = o.optLong("forks_count"),
        watchers = o.optLong("subscribers_count"),
        license = o.optJSONObject("license")?.optNonNullString("spdx_id")?.takeIf { it.isNotBlank() },
        defaultBranch = o.optNonNullString("default_branch", "main"),
        ownerLogin = o.optJSONObject("owner")?.optNonNullString("login").orEmpty(),
        // permissions 只在带 token 请求时返回；缺失即视为无写权限（保守）
        canPush = o.optJSONObject("permissions")?.optBoolean("push", false) ?: false,
        canPull = o.optJSONObject("permissions")?.optBoolean("pull", true) ?: true,
        isPrivate = o.optBoolean("private", false),
        ownerType = o.optJSONObject("owner")?.optNonNullString("type")?.takeIf { it.isNotBlank() },
        // 复刻能力：这三个字段一直就在响应里，此前被整段丢掉 —— 于是复刻按钮
        // 只能靠一次额外请求（或干脆不判）决定形态。默认 true / false 是「不误判禁用」。
        allowForking = if (o.has("allow_forking")) o.optBoolean("allow_forking", true) else true,
        isFork = o.optBoolean("fork", false),
        parentFullName = o.optJSONObject("parent")
            ?.optNonNullString("full_name")
            ?.takeIf { it.isNotBlank() },
        archived = o.optBoolean("archived", false),
        ownerAvatarUrl = o.optJSONObject("owner")
            ?.optNonNullString("avatar_url")
            ?.takeIf { it.isNotBlank() },
    )
}.getOrNull()

fun parseDestination(d: JSONObject): Destination =
    Destination(
        type = d.optNonNullString("type"),
        owner = d.optNonNullString("owner").takeIf { it.isNotBlank() },
        repo = d.optNonNullString("repo").takeIf { it.isNotBlank() },
        branch = d.optNonNullString("branch").takeIf { it.isNotBlank() },
        path = d.optNonNullString("path").takeIf { it.isNotBlank() },
        lines = d.optNonNullString("lines").takeIf { it.isNotBlank() },
        number = if (d.has("number")) d.optLong("number") else null,
        sha = d.optNonNullString("sha").takeIf { it.isNotBlank() },
        login = d.optNonNullString("login").takeIf { it.isNotBlank() },
        url = d.optNonNullString("url"),
        isOwn = d.optBoolean("is_own"),
        isExternal = d.optBoolean("is_external"),
    )

/** 解析 GET /repos/{o}/{r}/languages 的 {语言:字节数}，计算占比并降序 */
fun parseLanguages(json: String): List<LanguageStat> = runCatching {
    val o = JSONObject(json)
    val total = o.keys().asSequence().sumOf { o.optLong(it) }
    if (total <= 0) return@runCatching emptyList()
    o.keys().asSequence()
        .map { name ->
            val bytes = o.optLong(name)
            LanguageStat(name, bytes, bytes.toDouble() / total * 100.0)
        }
        .sortedByDescending { it.bytes }
        .toList()
}.getOrDefault(emptyList())

/** 解析 GET /repos/{o}/{r}/contributors 的 JSON 数组 */
fun parseContributors(json: String): List<Contributor> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        Contributor(
            login = o.optNonNullString("login"),
            avatarUrl = o.optNonNullString("avatar_url").takeIf { it.isNotBlank() },
            commits = o.optLong("contributions"),
        )
    }
}.getOrDefault(emptyList())

/** 解析 GET /repos/{o}/{r}/branches 的 JSON 数组 */
fun parseBranches(json: String): List<BranchItem> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        BranchItem(
            name = o.optNonNullString("name"),
            protected = o.optBoolean("protected"),
        )
    }
}.getOrDefault(emptyList())

// ── 列表模型（Issue/PR/提交/发布/工作流/文件树/用户/复刻） ──

data class IssueItem(
    val number: Long,
    val title: String,
    val state: String,       // open / closed
    val author: String,
    val createdAt: String,
    /** 作者头像（「按作者筛选」的候选行用；缺失为 null，界面画首字母）。 */
    val authorAvatar: String? = null,
    /** 标签（名字 + 颜色）：按标签筛过之后，行里要看得出来筛中了什么。 */
    val labels: List<LabelChip> = emptyList(),
)

data class PullItem(
    val number: Long,
    val title: String,
    val state: String,       // open / closed
    val author: String,
    val createdAt: String,
    /**
     * 是否已合并。
     *
     * GitHub 的 `/pulls` 列表对已合并的 PR 仍返回 `state: "closed"`（合并不是 state 取值），
     * 真正的信号是 `merged_at != null`。改造前只看 `state == "merged"`，这个值永远不会出现 ——
     * 已合并的 PR 全被画成「已关闭」的红色徽章（issue #2 P1-5「仓库 PR 列表已合并全标红」）。
     */
    val merged: Boolean = false,
) {
    /** 展示用的三态：已合并优先于 open/closed。 */
    val displayState: String get() = if (merged) "merged" else state
}

data class CommitItem(
    val sha: String,
    val message: String,
    val author: String,
    val date: String,
)

/**
 * 仓库标签（`GET /repos/{o}/{r}/tags`）：名字 + 它指向的那次提交。
 *
 * 标签可以没有对应的发布（打了 tag 没发版），所以它不是 [ReleaseItem] 的子集，是另一份数据。
 */
data class TagItem(
    val name: String,
    val sha: String,
)

/** 发布附件（可下载）。 */
data class ReleaseAsset(
    val id: Long,
    val name: String,
    val size: Long,
    val downloadUrl: String,
    val downloadCount: Long,
)

data class ReleaseItem(
    val id: Long = 0,
    val tag: String,
    val name: String,
    val createdAt: String,
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val author: String = "",
    val assets: List<ReleaseAsset> = emptyList(),
)

data class WorkflowItem(
    val id: Long,
    val name: String,
    val state: String,
    /** 工作流文件路径（如 `.github/workflows/ci.yml`）—— 读 YAML 判断能否手动触发 */
    val path: String = "",
    val htmlUrl: String = "",
    val badgeUrl: String = "",
)

data class FileTreeItem(
    val name: String,
    val type: String,        // "file" / "dir"
    val size: Long,
    /**
     * 最后修改时间（毫秒）：**只有本地工作树读出来的条目有**（`localTreeAt`），远端解析出来的一律 0 ——
     * contents API 不返回时间。文件树右列在本地管理模式下显示它（远端显示最后一次提交的时间）。
     */
    val lastModifiedMs: Long = 0L,
)

data class UserItem(
    val login: String,
    val avatarUrl: String?,
)

data class ForkItem(
    val fullName: String,
    val description: String,
    val language: String?,
    val stars: Long,
)

/**
 * 解析议题列表：REST 的数组（`GET /repos/{o}/{r}/issues`）或搜索包着的 `items`（`GET /search/issues`）。
 *
 * 两种形状的条目字段相同（搜索的 `items` 就是 issue 对象）；`pageItemCount` 本来就两种都认。
 */
fun parseIssues(json: String): List<IssueItem> = runCatching {
    val trimmed = json.trimStart()
    val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed).optJSONArray("items") ?: JSONArray()
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        // GitHub 的 /issues 端点会同时返回 PR（PR 底层也是 issue），
        // 过滤掉含 pull_request 字段的条目，避免 issue 页串台显示 PR 内容。
        if (o.optJSONObject("pull_request") != null) return@mapNotNull null
        val user = o.optJSONObject("user")
        IssueItem(
            number = o.optLong("number"),
            title = o.optNonNullString("title"),
            state = o.optNonNullString("state"),
            author = user?.optNonNullString("login").orEmpty(),
            createdAt = o.optNonNullString("created_at"),
            authorAvatar = user?.optNonNullString("avatar_url")?.takeIf { it.isNotBlank() },
            labels = o.optJSONArray("labels")?.let { labels ->
                (0 until labels.length()).mapNotNull { j ->
                    labels.optJSONObject(j)?.let { l -> LabelChip(l.optNonNullString("name"), l.optNonNullString("color", "6A6D7C")) }
                }
            } ?: emptyList(),
        )
    }
}.getOrDefault(emptyList())

/** 解析 `GET /search/issues` 的 `total_count`（只要总数时调用方带 `per_page=1`）。 */
fun parseIssueCount(json: String): Int? = runCatching {
    val o = JSONObject(json)
    if (o.has("total_count")) o.optInt("total_count") else null
}.getOrNull()

/** 解析筛选面板缓存的计数对象 `{"open":0,"active":0,"closed":3}`（任一字段缺失为 null；全缺则整体 null）。 */
fun parseIssueCounts(json: String): IssueCounts? = runCatching {
    val o = JSONObject(json)
    if (!o.has("open") && !o.has("active") && !o.has("closed")) return@runCatching null
    IssueCounts(
        open = if (o.has("open")) o.optInt("open") else null,
        active = if (o.has("active")) o.optInt("active") else null,
        closed = if (o.has("closed")) o.optInt("closed") else null,
    )
}.getOrNull()

/** 解析 GET /repos/{o}/{r}/pulls?state=… 数组 */
fun parsePulls(json: String): List<PullItem> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        PullItem(
            number = o.optLong("number"),
            title = o.optNonNullString("title"),
            state = o.optNonNullString("state"),
            author = o.optJSONObject("user")?.optNonNullString("login").orEmpty(),
            createdAt = o.optNonNullString("created_at"),
            // merged_at 是唯一可靠信号（optString 对 JSON null 会返回 "null"，必须走 optNonNullString）
            merged = o.optNonNullString("merged_at").isNotBlank(),
        )
    }
}.getOrDefault(emptyList())

/** 解析 GET /repos/{o}/{r}/commits 数组 */
fun parseCommits(json: String): List<CommitItem> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val commit = o.optJSONObject("commit") ?: JSONObject()
        val author = commit.optJSONObject("author")?.optNonNullString("name")
            ?: o.optJSONObject("author")?.optNonNullString("login").orEmpty()
        CommitItem(
            sha = o.optNonNullString("sha").take(7),
            message = commit.optNonNullString("message"),
            author = author,
            date = commit.optJSONObject("author")?.optNonNullString("date").orEmpty(),
        )
    }
}.getOrDefault(emptyList())

/** 解析 GET /repos/{o}/{r}/releases 数组 */
fun parseReleases(json: String): List<ReleaseItem> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val assetArr = o.optJSONArray("assets")
        val assets = if (assetArr == null) emptyList() else (0 until assetArr.length()).map { j ->
            val a = assetArr.getJSONObject(j)
            ReleaseAsset(
                id = a.optLong("id"),
                name = a.optNonNullString("name"),
                size = a.optLong("size"),
                downloadUrl = a.optNonNullString("browser_download_url"),
                downloadCount = a.optLong("download_count"),
            )
        }
        ReleaseItem(
            id = o.optLong("id"),
            tag = o.optNonNullString("tag_name"),
            name = o.optNonNullString("name").takeIf { it.isNotBlank() } ?: o.optNonNullString("tag_name"),
            // 草稿没有 published_at，退回 created_at
            createdAt = o.optNonNullString("published_at").takeIf { it.isNotBlank() } ?: o.optNonNullString("created_at"),
            body = o.optNonNullString("body").orEmpty(),
            draft = o.optBoolean("draft", false),
            prerelease = o.optBoolean("prerelease", false),
            author = o.optJSONObject("author")?.optNonNullString("login").orEmpty(),
            assets = assets,
        )
    }
}.getOrDefault(emptyList())

/** 解析 `GET /repos/{o}/{r}/tags` 数组；名字或提交号缺失的条目丢掉（宁可少一行，也不要一行空白）。 */
fun parseTags(json: String): List<TagItem> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.getJSONObject(i)
        val name = o.optNonNullString("name")
        val sha = o.optJSONObject("commit")?.optNonNullString("sha").orEmpty()
        if (name.isBlank() || sha.isBlank()) null else TagItem(name, sha)
    }
}.getOrDefault(emptyList())

/**
 * 解析**单体**发布接口 `GET /repos/{o}/{r}/releases/{id}`（返回对象，不是数组）。
 *
 * 复用 [parseReleases]：套一层方括号就成数组了，免得再抄一遍十个字段
 * （与 `parseWorkflowRun` 同一手法）。
 */
fun parseSingleRelease(json: String?): ReleaseItem? {
    if (json.isNullOrBlank() || json.startsWith("ERROR:")) return null
    return parseReleases("[$json]").firstOrNull()
}

/**
 * 挑出「需要回源单体接口补齐附件」的 release。
 *
 * ## 为什么需要这个
 *
 * 列表接口 `GET /repos/{o}/{r}/releases` 对**刚发布**的 release 会返回空 `assets` 数组，
 * 而同一时刻 `GET /releases/{id}` 已经是正确的。
 *
 * **它是什么**：2026-09-23 那次实测（每 4 分钟采一次、采了一小时）显示 —— **同一个 release、
 * 同一个端点，值在 `0` 与 `3` 之间反复横跳**（09:42 恢复 → 09:47 又变回 0 → 10:15 恢复 →
 * 10:20 又全部变 0 → 10:24 起稳定）。所以这**不是「按 release 年龄的缓存窗口」**，
 * 而是 GitHub 把请求分散到了数据不一致的多个副本上；约 2.5 小时后收敛。
 * 我最初按单点采样推出的「窗口 1~2 小时」是被这个假象骗了。
 *
 * 网页端也露了同一个馅：发布页标题旁的「Assets N」计数显示成「0 个上传附件 + 2 个源码包」，
 * 但**同一页的附件列表本身是完整的**（那份列表由另一个端点渲染）。
 * 顺带一个坑：`GET /releases/tags/{tag}` 也会低报 `assets`（健康的 release 它同样报 0），
 * 判断附件数**不能**用它。
 *
 * **App 只读列表接口**（见 `RepositoryListScreens` 的 releases 加载），于是「刚发完版想立刻装」
 * 这个最常见的动作会看到「没有附件」，只能去装上一版 —— 所以这里要回源补一次。
 *
 * ## 边界
 *
 * - 只挑 `assets` 为空的，正常 release 一次都不多请求；
 * - `id == 0` 的（解析异常）跳过，否则会拼出 `/releases/0`；
 * - 最多 [limit] 条 —— 列表是新→旧排的，所以天然只补最新的几条。
 *   真有仓库整仓都不传附件时，上限保证不会每个 release 都发一次请求。
 */
fun releasesNeedingAssetBackfill(items: List<ReleaseItem>, limit: Int = 3): List<ReleaseItem> =
    items.filter { it.id != 0L && it.assets.isEmpty() }.take(limit)

/** 解析 GET /repos/{o}/{r}/actions/workflows 的 {total_count, workflows:[…]} */
fun parseWorkflows(json: String): List<WorkflowItem> = runCatching {
    val arr = JSONObject(json).optJSONArray("workflows") ?: return@runCatching emptyList()
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        WorkflowItem(
            id = o.optLong("id"),
            name = o.optNonNullString("name"),
            state = o.optNonNullString("state"),
            path = o.optNonNullString("path"),
            htmlUrl = o.optNonNullString("html_url"),
            badgeUrl = o.optNonNullString("badge_url"),
        )
    }
}.getOrDefault(emptyList())

/**
 * 仓库文件列表的**展示顺序**（对齐 GitHub 网页版那一列，2026-09-26 用户拍板）。
 *
 * 三条规则，按优先级：
 * 1. **文件夹优先、文件其次**；
 * 2. 同类型内 **`.` 开头的排最前**（对齐性规则：`.github` / `.gitignore` 永远在最上面）；
 * 3. 其余按名字 **A→Z**（大小写敏感，见下）。
 *
 * 为什么名字用**大小写敏感的字节序**、而不是 `lowercase()` 再比：GitHub 的列表就是这么排的
 * （实测 `rust-lang/rust` 根目录 —— 目录 `.github` `LICENSES` `compiler` `library` `src` `tests`；
 * 文件 `.clang-format` … `AGENTS.md` … `INSTALL.md` … `README.md` … `yarn.lock`，大写在前）。
 * 而 **GitHub contents API 返回的是混着的纯名字序**（`.clang-format` `.github` `.gitignore`
 * `AGENTS.md` `LICENSES` `compiler` …，目录不提前）—— 所以要「对齐 GitHub」，渲染前必须自己排一次。
 *
 * `symlink` / `submodule` 归到**文件**侧：与点击行为一致（只有 `type == "dir"` 才会进目录）。
 */
fun sortFileTree(items: List<FileTreeItem>): List<FileTreeItem> = items.sortedWith(
    compareBy(
        { if (it.type == "dir") 0 else 1 },
        { if (it.name.startsWith(".")) 0 else 1 },
        { it.name },
    ),
)

/**
 * 解析 GET /repos/{o}/{r}/contents/{path} 数组（文件树）。
 *
 * 解析出来**就已经是** [sortFileTree] 的 GitHub 顺序 —— 排序只有这一个真源：
 * 缓存直出与回源两条路径都经过这里，渲染层不再各排一遍（否则两条路径会排出两种顺序）。
 */
fun parseFileTree(json: String): List<FileTreeItem> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        FileTreeItem(
            name = o.optNonNullString("name"),
            type = o.optNonNullString("type"),
            size = o.optLong("size"),
        )
    }
}.getOrDefault(emptyList()).let(::sortFileTree)

/** 解析 stargazers / subscribers 数组（用户列表） */
fun parseUsers(json: String): List<UserItem> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        UserItem(
            login = o.optNonNullString("login"),
            avatarUrl = o.optNonNullString("avatar_url").takeIf { it.isNotBlank() },
        )
    }
}.getOrDefault(emptyList())

/** 解析 forks 数组（复刻仓库列表） */
fun parseForks(json: String): List<ForkItem> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        ForkItem(
            fullName = o.optNonNullString("full_name"),
            description = o.optNonNullString("description").orEmpty(),
            language = o.optNonNullString("language").takeIf { it.isNotBlank() },
            stars = o.optLong("stargazers_count"),
        )
    }
}.getOrDefault(emptyList())

/**
 * `GET /repos/{o}/{r}/contents/{path}` 响应里的正文**字节**（base64 解开；versionCode 758）。
 *
 * 没有 `content` 字段、或 `encoding` 不是 base64（大文件只给 `download_url`）时返回 `null` ——
 * 调用方据此区分「空文件」（空数组）与「读不到」。
 */
fun parseFileBytes(json: String): ByteArray? = runCatching {
    val o = JSONObject(json)
    if (!o.has("content")) return@runCatching null
    val content = o.optNonNullString("content")
    if (o.optNonNullString("encoding") != "base64") return@runCatching null
    android.util.Base64.decode(content.replace("\n", ""), android.util.Base64.DEFAULT)
}.getOrNull()

/** 解析 GET /repos/{o}/{r}/contents/{path}（文件）的 {content: base64}，按 UTF-8 解码为文本 */
fun parseFileContent(json: String): String = runCatching {
    val o = JSONObject(json)
    val content = o.optNonNullString("content")
    if (o.optNonNullString("encoding") == "base64" && content.isNotBlank()) {
        String(android.util.Base64.decode(content.replace("\n", ""), android.util.Base64.DEFAULT), Charsets.UTF_8)
    } else content
}.getOrDefault("")

/** 拼接文件树路径 */
fun joinPath(parent: String, name: String): String = if (parent.isEmpty()) name else "$parent/$name"

/**
 * 上一层目录（纯函数，便于单测）：`"core/src"` → `"core"`，已经在根目录时 → `""`。
 *
 * 与 [joinPath] 是一对：进目录用它、退目录用这个，免得退回时各写一段 `substringBeforeLast`，
 * 少一处就多一条「退到 `/` 或空段」的线上 bug。
 */
fun parentPath(path: String): String =
    path.split("/").filter { it.isNotBlank() }.dropLast(1).joinToString("/")

// ── 代码页路径条（输入 + 列表匹配） ──
//
// 这一块（`PathMatchMode` / `pathSegments` / `pathDisplay` / `matchName` / `filterBySegment` /
// `DrillStep` / `drillStep` / `PathMatch`）在同目录的 `PathMatch.kt` —— 全是纯函数（无 R / 无 Context /
// 无 core 收口函数）。本文件不再保留副本。
//
// 这里原先是面包屑的纯函数（`BreadcrumbPath.kt`）：路径条改成可编辑的输入框之后，面包屑那套
// 「拆层 + 整层折行 + 行尾挂 `…`」不再有调用方，随之删除。

// `encodePath` / `encodeRef` 已挪到 `:core-json` 的 `UrlExt.kt`（versionCode 660）—— 缓存层与协作页
// 也在用它们，放在浏览 UI 模块里等于让那两层反过来依赖 UI。

// ── 详情模型（Issue/PR/评论/文件变更） ──

/** 标签（名字 + 颜色）。颜色是 6 位十六进制（GitHub 给的是不带 `#` 的 RGB）。 */
data class LabelChip(val name: String, val colorHex: String) {
    /** 按亮度决定文字用黑还是白（网页版同款算法），否则浅色标签上的白字会看不见。 */
    val onColor: androidx.compose.ui.graphics.Color
        get() {
            val hex = colorHex.removePrefix("#")
            if (hex.length < 6) return androidx.compose.ui.graphics.Color.White
            val r = hex.substring(0, 2).toIntOrNull(16) ?: 0
            val g = hex.substring(2, 4).toIntOrNull(16) ?: 0
            val b = hex.substring(4, 6).toIntOrNull(16) ?: 0
            val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            return if (lum > 0.62) androidx.compose.ui.graphics.Color(0xFF24292F) else androidx.compose.ui.graphics.Color.White
        }

    val color: androidx.compose.ui.graphics.Color
        get() = runCatching {
            androidx.compose.ui.graphics.Color(0xFF000000L or (colorHex.removePrefix("#").toLong(16) and 0xFFFFFFL))
        }.getOrDefault(androidx.compose.ui.graphics.Color(0xFF6A6D7C))
}

/** 仓库标签（`GET /repos/{o}/{r}/labels`）：名字 + 颜色 + 描述，筛选面板的「按标签」列表用。 */
data class RepoLabel(val name: String, val colorHex: String, val description: String) {
    val chip: LabelChip get() = LabelChip(name, colorHex)
}

/** 解析 GET /repos/{o}/{r}/labels 数组（按名字排序，筛选面板里顺序稳定）。 */
fun parseRepoLabels(json: String): List<RepoLabel> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val name = o.optNonNullString("name")
        if (name.isBlank()) return@mapNotNull null
        RepoLabel(name, o.optNonNullString("color", "6A6D7C"), o.optNonNullString("description"))
    }.sortedBy { it.name.lowercase() }
}.getOrDefault(emptyList())

/**
 * Issue 详情。
 *
 * 相比最初版本补齐了「网页版有、移动端此前没有」的元信息：
 * 状态原因（completed / not_planned）、标签颜色、指派者、里程碑、评论数。
 * 这些字段 REST 的 `/issues/{n}` 本来就返回，属于解析侧白丢的信息。
 */
data class IssueDetail(
    val number: Long,
    val title: String,
    val state: String,              // open / closed
    val stateReason: String?,       // completed / not_planned / reopened / null
    val body: String,
    val author: String,
    val authorAvatar: String?,
    val createdAt: String,
    val labels: List<LabelChip>,
    val assignees: List<String>,
    val milestone: String?,
    val commentsCount: Int,
    /** 主帖自身的反应（GitHub 的 issue 对象同样带 reactions 计数）。 */
    val reactions: List<ReactionSummary> = emptyList(),
) {
    val isOpen: Boolean get() = state.equals("open", ignoreCase = true)
}

/** 一条反应（emoji + 计数 + 我是否已选）。 */
data class ReactionSummary(
    val content: String,   // GitHub 的 content 值：+1 / -1 / laugh / hooray / confused / heart / rocket / eyes
    val emoji: String,
    val count: Int,
    val mine: Boolean,
)

/** 反应 content → emoji（顺序即界面展示顺序）。 */
val REACTION_ORDER: List<Pair<String, String>> = listOf(
    "+1" to "👍", "-1" to "👎", "laugh" to "😄", "hooray" to "🎉",
    "confused" to "😕", "heart" to "❤️", "rocket" to "🚀", "eyes" to "👀",
)

fun emojiOf(content: String): String = REACTION_ORDER.firstOrNull { it.first == content }?.second ?: "👍"

/** 一条评论。 */
data class CommentItem(
    val id: Long,
    val author: String,
    val avatarUrl: String?,
    val body: String,
    val createdAt: String,
    /** OWNER / MEMBER / COLLABORATOR / CONTRIBUTOR / NONE，用于「作者 / 协作者」徽章 */
    val authorAssociation: String?,
    val reactions: List<ReactionSummary>,
    val isIssueAuthor: Boolean,
    /** 编辑过的评论网页版会标「已编辑」；GitHub 用 updated_at != created_at 表达。 */
    val isEdited: Boolean = false,
) {
    /**
     * 徽章的**文案 key**（没有徽章时返回 null）：作者优先于协作者身份。
     *
     * 模型层不认识 Context，所以只给 key。B5c 起徽章是独占键：字符串在模块自己的 `res` 里、
     * 模块读自己的 `R`（徽章只在模块里渲染，`:app` 侧不再有扩展属性）。顺带修掉一个 i18n 缺口：
     * `Owner` / `Member` 原来是英文**字面量**，中文界面下也照样显示英文。
     */
    val badgeKey: BrowseOwnedKey?
        get() = when {
            isIssueAuthor -> BrowseOwnedKey.BADGE_AUTHOR
            authorAssociation.equals("OWNER", true) -> BrowseOwnedKey.BADGE_OWNER
            authorAssociation.equals("MEMBER", true) -> BrowseOwnedKey.BADGE_MEMBER
            authorAssociation.equals("COLLABORATOR", true) -> BrowseOwnedKey.BADGE_COLLABORATOR
            authorAssociation.equals("CONTRIBUTOR", true) -> BrowseOwnedKey.BADGE_CONTRIBUTOR
            else -> null
        }
}

/**
 * 时间线条目：评论与事件按时间混排。
 *
 * GitHub 的 `/issues/{n}/timeline` 把「评论」也作为一种 event（`commented`）返回，
 * 因此时间线是单一数据源；拿不到时间线时（网络/权限）回退到 `/comments` +
 * 「无事件」的降级形态，页面结构不变。
 */
sealed interface TimelineEntry {
    val createdAt: String

    data class Comment(val comment: CommentItem) : TimelineEntry {
        override val createdAt: String get() = comment.createdAt
    }

    data class Event(
        val kind: String,
        val actor: String,
        val text: BrowseText,
        override val createdAt: String,
    ) : TimelineEntry
}

data class PullDetail(
    val number: Long,
    val title: String,
    val state: String,
    val body: String,
    val author: String,
    val createdAt: String,
    val baseRef: String,
    val headRef: String,
    /**
     * `GET /pulls/{n}` 的 `merged`：是否已被合并。
     *
     * 带默认值是为了不影响只关心展示字段的构造点（手写详情的测试等）。
     */
    val merged: Boolean = false,
    /**
     * `GET /pulls/{n}` 的 `mergeable`（**三态**）：
     *
     * - `true`  GitHub 认为可以自动合并；
     * - `false` GitHub 明确判定不可自动合并（冲突 / 分支保护）；
     * - `null`  **未知** —— GitHub 还在后台计算，响应里就是 JSON `null`。
     *
     * `null` 绝不能落到 `false`：「还没算出来」与「不能合并」是两回事，
     * 前者不该给用户看一句凭空捏造的拒绝理由（[pullMergeEntry] 也不把它当 false）。
     */
    val mergeable: Boolean? = null,
    /**
     * `GET /pulls/{n}` 的 `head.repo.full_name`（**PR 的来源仓库**，`owner/name`）。
     *
     * 它决定「拉到本地解决」能不能成立：引擎的 `merge_branch` 只从本地仓库的 `origin` 拉，
     * 而复刻仓库里的 head 分支在 `origin` 上根本不存在 —— 那种情况入口要如实置灰，
     * 而不是让用户点下去才看到一句「找不到分支」。空串 = 响应里没带（缺键 / 老数据），
     * 那时**不预判**（按同仓库处理），与合并入口对 `mergeable == null` 的口径一致。
     */
    val headRepoFullName: String = "",
)

/** 详情页「合并」入口的三种形态：不露出 / 可点 / 置灰（附原因）。 */
enum class PullMergeEntry { Hidden, Enabled, Disabled }

/**
 * 「合并」入口的可见性规则（纯函数，便于单测钉住）。
 *
 * - 只有 `state == "open"` 且**未合并**的 PR 才有可合并的东西 → 其余 [Hidden]
 *   （已合并 / 已关闭的 PR 再点合并，服务端只会回一句错误）；
 * - `mergeable == false` 时**不藏、置灰**（[Disabled]）—— 用户需要知道为什么点不了；
 * - `mergeable == null`（GitHub 还在算）**放行**：算完之前不替 GitHub 下结论，
 *   真不可合并时合并页会把服务端错误原样回报；
 * - head / base 分支名为空同样置灰：合并页的副标题与「合并后删分支」都依赖它们。
 */
fun pullMergeEntry(
    state: String,
    merged: Boolean,
    mergeable: Boolean?,
    headRef: String,
    baseRef: String,
): PullMergeEntry = when {
    state != "open" || merged -> PullMergeEntry.Hidden
    mergeable == false || headRef.isBlank() || baseRef.isBlank() -> PullMergeEntry.Disabled
    else -> PullMergeEntry.Enabled
}

/**
 * 入口下方那句说明（入口露出时才有意义）：
 *
 * - `mergeable == false` → 拒绝原因（对应置灰态）；
 * - 分支信息缺失 → 为什么点不了；
 * - `mergeable == null` → 「还在算」的提醒（可点，但可能被拒）；
 * - 其余（可合并）→ `null`，不加文案。
 */
fun pullMergeHintKey(mergeable: Boolean?, headRef: String, baseRef: String): BrowseOwnedKey? = when {
    mergeable == false -> BrowseOwnedKey.MERGE_HINT_CONFLICT
    headRef.isBlank() || baseRef.isBlank() -> BrowseOwnedKey.MERGE_HINT_MISSING_BRANCH
    mergeable == null -> BrowseOwnedKey.MERGE_HINT_CALCULATING
    else -> null
}

/** 详情页「拉到本地解决」入口的三种形态（与 [PullMergeEntry] 同一套路）。 */
enum class PullLocalResolveEntry { Hidden, Enabled, Disabled }

/**
 * 「拉到本地解决」入口的可见性规则（纯函数，便于单测钉住）。
 *
 * 它是 `mergeable == false`（PR 在 GitHub 侧冲突）时的**第二条路**：把这个 PR 的 head 分支
 * 合到本地仓库的当前分支上，在本地逐文件解决（阶段 5 的合并流程已经能把这条路走完）。
 *
 * - 只有 `mergeable == false` 才露出：能自动合并的 PR 走 GitHub 那条更直接，
 *   给第二条路只会让人以为「合并」按钮坏了；
 * - 本地没有这个仓库的副本 → 置灰 + 说明：合并要有本地仓库，先去「设置 → 本地仓库」拉一份；
 * - PR 的 head 在**复刻仓库**里（`headRepoFullName` 与当前仓库不同）→ 置灰 + 说明：
 *   本地副本的 `origin` 上没有那条分支（引擎只从 `origin` 拉），点下去只能得到一句「找不到分支」；
 * - `headRepoFullName` 为空（响应没带）**不预判** —— 与 `mergeable == null` 同一条口径。
 */
fun pullLocalResolveEntry(
    mergeable: Boolean?,
    localRepoExists: Boolean,
    headRepoFullName: String,
    headRef: String,
    ownerRepo: String,
): PullLocalResolveEntry = when {
    mergeable != false || headRef.isBlank() -> PullLocalResolveEntry.Hidden
    !localRepoExists -> PullLocalResolveEntry.Disabled
    isForkHead(headRepoFullName, ownerRepo) -> PullLocalResolveEntry.Disabled
    else -> PullLocalResolveEntry.Enabled
}

/**
 * 置灰的那一句理由（可点时也用它给一句「会发生什么」的说明）；null = 不加文案。
 *
 * 与 [pullLocalResolveEntry] 一一对应：**每一个 Disabled 都要说得出原因**，
 * 否则用户只能看到一枚点不动的按钮。
 */
fun pullLocalResolveHintKey(
    mergeable: Boolean?,
    localRepoExists: Boolean,
    headRepoFullName: String,
    headRef: String,
    ownerRepo: String,
): BrowseOwnedKey? = when {
    mergeable != false || headRef.isBlank() -> null
    !localRepoExists -> BrowseOwnedKey.MERGE_LOCAL_HINT_NO_LOCAL
    isForkHead(headRepoFullName, ownerRepo) -> BrowseOwnedKey.MERGE_LOCAL_HINT_FORK
    else -> BrowseOwnedKey.MERGE_LOCAL_HINT_READY
}

/**
 * PR 的 head 是不是**复刻仓库**里的分支。
 *
 * 只在两边都非空时才能判断：空串（响应没带 / 缺键）算「不知道」，不当作复刻 ——
 * 把「不知道」渲染成「复刻仓库」会凭空造出一句拒绝理由。
 */
private fun isForkHead(headRepoFullName: String, ownerRepo: String): Boolean =
    headRepoFullName.isNotBlank() && ownerRepo.isNotBlank() &&
        !headRepoFullName.equals(ownerRepo, ignoreCase = true)

/**
 * 「合并后删 head 分支」到底删**哪个仓库**的哪条分支。
 *
 * @param repoFullName 分支所在的仓库（`owner/name`）。跨复刻时是**复刻仓**，不是合并的目标仓。
 * @param branch 分支名（PR 的 `head.ref`）
 * @param isFork head 在复刻仓库里 —— 本页对这种情况**一律不删**（见 [headBranchDeleteTarget]）
 */
data class HeadBranchTarget(
    val repoFullName: String,
    val branch: String,
    val isFork: Boolean,
)

/**
 * 合并成功后该删哪条分支（纯函数，便于单测钉住）。
 *
 * 这是 issue #2 P0-3 的「跨 Fork 默认删基础仓分支」的判据。此前 PrMergeScreen 不区分
 * head 在哪，合并完就 `DELETE /repos/{base}/git/refs/heads/{headRef}`：
 *
 * - 多数情况基础仓里没有这条分支 → 404 → 页面报「合并成功但删分支失败」（半成功的红字）；
 * - **基础仓里恰好有同名分支时是真删** —— 删掉的根本不是这次合并的分支，是别人的工作。
 *
 * 所以：跨复刻（`headRepoFullName` 与基础仓不同）→ 返回一个 `isFork = true` 的落点，
 * 界面据此**不显示删除开关**、不发起删除（fork 的 head 分支要去复刻仓里删，本页不代办：
 * 那是另一个仓库的写操作，权限与后果都不在这里）。
 *
 * 三种「不知道」都不预判成复刻：
 * - `headBranch` 为空 → `null`（没有可删的；合并入口本来也是置灰的）；
 * - `baseOwnerRepo` 不像 `owner/name` → `null`（拼不出安全的落点时不动手）；
 * - `headRepoFullName` 为空（响应没带 / 来源仓库被删）→ 按同仓库处理，与
 *   [pullLocalResolveEntry] 对 `headRepoFullName` 的口径一致。
 *   但**非空却解析不出**（没有 `/`）时返回 `null` 而不是回落到基础仓 ——
 *   回落正是「删错仓库」那条路。
 */
fun headBranchDeleteTarget(
    headRepoFullName: String,
    baseOwnerRepo: String,
    headBranch: String,
): HeadBranchTarget? {
    val branch = headBranch.trim()
    if (branch.isEmpty()) return null
    val base = baseOwnerRepo.trim()
    val baseOwner = base.substringBefore('/', "")
    val baseRepo = base.substringAfter('/', "")
    if (baseOwner.isBlank() || baseRepo.isBlank()) return null
    val head = headRepoFullName.trim()
    if (head.isEmpty() || head.equals(base, ignoreCase = true)) {
        return HeadBranchTarget(repoFullName = "${baseOwner}/${baseRepo}", branch = branch, isFork = false)
    }
    val forkOwner = head.substringBefore('/', "")
    val forkRepo = head.substringAfter('/', "")
    if (forkOwner.isBlank() || forkRepo.isBlank()) return null
    return HeadBranchTarget(repoFullName = "${forkOwner}/${forkRepo}", branch = branch, isFork = true)
}

data class PullFile(
    val filename: String,
    val status: String,
    val additions: Long,
    val deletions: Long,
    /**
     * 该文件的 unified diff 片段（`GET /pulls/{n}/files` 的 `patch`）。
     *
     * 改造前这个字段在解析时被**直接丢掉**，PR 详情只画了「文件名 + 增删行数」——
     * 用户看不到任何代码差异（issue #2 P1-6「PR 详情无法查看文件 Diff」）。
     * 二进制 / 超大文件 GitHub 不返回 patch，这里就是空串（界面如实说明，不画假行号）。
     */
    val patch: String = "",
)

/** 解析 GET /repos/{o}/{r}/issues/{n} */
fun parseIssueDetail(json: String): IssueDetail? = runCatching {
    val o = JSONObject(json)
    val labels = o.optJSONArray("labels")?.let { arr ->
        (0 until arr.length()).map { i ->
            val l = arr.getJSONObject(i)
            LabelChip(l.optNonNullString("name"), l.optNonNullString("color", "6A6D7C"))
        }
    } ?: emptyList()
    val assignees = o.optJSONArray("assignees")?.let { arr ->
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.optNonNullString("login")?.takeIf { it.isNotBlank() } }
    } ?: emptyList()
    IssueDetail(
        number = o.optLong("number"),
        title = o.optNonNullString("title"),
        state = o.optNonNullString("state"),
        stateReason = o.optNonNullString("state_reason").takeIf { it.isNotBlank() },
        body = o.optNonNullString("body").orEmpty(),
        author = o.optJSONObject("user")?.optNonNullString("login").orEmpty(),
        authorAvatar = o.optJSONObject("user")?.optNonNullString("avatar_url")?.takeIf { it.isNotBlank() },
        createdAt = o.optNonNullString("created_at"),
        labels = labels,
        assignees = assignees,
        milestone = o.optJSONObject("milestone")?.optNonNullString("title")?.takeIf { it.isNotBlank() },
        commentsCount = o.optInt("comments", 0),
        reactions = parseReactions(o.optJSONObject("reactions")),
    )
}.getOrNull()

/** 解析 reactions 子对象（缺失 / 全 0 时返回空列表，界面据此整行不渲染）。 */
fun parseReactions(o: JSONObject?, mine: Map<String, Boolean> = emptyMap()): List<ReactionSummary> {
    val r = o ?: return emptyList()
    return REACTION_ORDER.mapNotNull { (content, emoji) ->
        val count = r.optInt(content, 0)
        if (count <= 0) null else ReactionSummary(content, emoji, count, mine[content] == true)
    }
}

/** 把 timeline / comments 里的一条「评论对象」解析为 [CommentItem]。 */
fun parseCommentObject(o: JSONObject, issueAuthor: String = ""): CommentItem? {
    val body = o.optNonNullString("body").orEmpty()
    val id = o.optLong("id")
    if (id == 0L && body.isBlank()) return null
    val login = o.optJSONObject("user")?.optNonNullString("login").orEmpty()
    return CommentItem(
        id = id,
        author = login,
        avatarUrl = o.optJSONObject("user")?.optNonNullString("avatar_url")?.takeIf { it.isNotBlank() },
        body = body,
        createdAt = o.optNonNullString("created_at"),
        authorAssociation = o.optNonNullString("author_association").takeIf { it.isNotBlank() },
        reactions = parseReactions(o.optJSONObject("reactions")),
        isIssueAuthor = issueAuthor.isNotBlank() && login == issueAuthor,
        isEdited = o.optNonNullString("updated_at").let { u -> u.isNotBlank() && u != o.optNonNullString("created_at") },
    )
}

/** 解析 GET /repos/{o}/{r}/issues/{n}/comments 数组（无事件信息的降级路径） */
fun parseComments(json: String, issueAuthor: String = ""): List<CommentItem> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).mapNotNull { i -> parseCommentObject(arr.getJSONObject(i), issueAuthor) }
}.getOrDefault(emptyList())

/**
 * 解析 GET /repos/{o}/{r}/issues/{n}/timeline（`Accept: application/vnd.github+json`）。
 *
 * 只保留**移动端能讲清楚**的事件类型，未知事件一律忽略 —— 宁可少一条事件，
 * 也不要出现「某事件」这种没有信息量的占位行。事件文案在解析期就拼好，
 * 界面层只负责画，避免渲染逻辑里塞满 when 分支。
 */
fun parseIssueTimeline(json: String, issueAuthor: String = ""): List<TimelineEntry> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.getJSONObject(i)
        val event = o.optNonNullString("event")
        val actor = o.optJSONObject("actor")?.optNonNullString("login")
            ?: o.optJSONObject("user")?.optNonNullString("login").orEmpty()
        val at = o.optNonNullString("created_at")

        if (event == "commented") {
            return@mapNotNull parseCommentObject(o, issueAuthor)?.let { TimelineEntry.Comment(it) }
        }

        // 事件文案是**带参数的整句**，所以不能只给一个 key —— 用 BrowseText 把
        // 「key + 参数」一起带出去，壳映射成资源后渲染时再按界面语言解析。
        // 顺带消灭了原来的拼接：`"$actor 关闭了此 issue$suffix"` 里的后缀
        // （（已完成）/（不计划实施））已经并进整句，英文语序下才拼得对。
        val text: BrowseText? = when (event) {
            "labeled" -> o.optJSONObject("label")?.optNonNullString("name")
                ?.let { BrowseText(BrowseOwnedKey.TIMELINE_LABEL_ADDED, listOf(actor, it)) }
            "unlabeled" -> o.optJSONObject("label")?.optNonNullString("name")
                ?.let { BrowseText(BrowseOwnedKey.TIMELINE_LABEL_REMOVED, listOf(actor, it)) }
            "assigned" -> o.optJSONObject("assignee")?.optNonNullString("login")
                ?.let { BrowseText(BrowseOwnedKey.TIMELINE_ASSIGNED, listOf(actor, it)) }
            "unassigned" -> o.optJSONObject("assignee")?.optNonNullString("login")
                ?.let { BrowseText(BrowseOwnedKey.TIMELINE_UNASSIGNED, listOf(actor, it)) }
            "closed" -> {
                val key = if (o.optNonNullString("state_reason") == "not_planned") {
                    BrowseOwnedKey.TIMELINE_CLOSED_NOT_PLANNED
                } else {
                    BrowseOwnedKey.TIMELINE_CLOSED_COMPLETED
                }
                BrowseText(key, listOf(actor))
            }
            "reopened" -> BrowseText(BrowseOwnedKey.TIMELINE_REOPENED, listOf(actor))
            "milestoned" -> o.optJSONObject("milestone")?.optNonNullString("title")
                ?.let { BrowseText(BrowseOwnedKey.TIMELINE_MILESTONED, listOf(actor, it)) }
            "demilestoned" -> o.optJSONObject("milestone")?.optNonNullString("title")
                ?.let { BrowseText(BrowseOwnedKey.TIMELINE_DEMILESTONED, listOf(actor, it)) }
            "renamed" -> o.optJSONObject("rename")?.let { r ->
                BrowseText(
                    BrowseOwnedKey.TIMELINE_RENAMED,
                    listOf(actor, r.optNonNullString("from"), r.optNonNullString("to")),
                )
            }
            "referenced" -> {
                val sha = o.optNonNullString("commit_id").take(7)
                if (sha.isBlank()) {
                    BrowseText(BrowseOwnedKey.TIMELINE_REFERENCED_ISSUE, listOf(actor))
                } else {
                    BrowseText(BrowseOwnedKey.TIMELINE_REFERENCED_COMMIT, listOf(actor, sha))
                }
            }
            "cross-referenced" -> {
                val src = o.optJSONObject("source")?.optJSONObject("issue")
                val num = src?.optLong("number") ?: 0L
                val title = src?.optNonNullString("title").orEmpty()
                if (num > 0) {
                    BrowseText(BrowseOwnedKey.TIMELINE_CROSS_REFERENCED, listOf(actor, num, title))
                } else {
                    BrowseText(BrowseOwnedKey.TIMELINE_REFERENCED_ISSUE, listOf(actor))
                }
            }
            else -> null
        }
        text?.let { TimelineEntry.Event(event, actor, it, at) }
    }
}.getOrDefault(emptyList())

/** 解析 GET /repos/{o}/{r}/pulls/{n} */
fun parsePullDetail(json: String): PullDetail? = runCatching {
    val o = JSONObject(json)
    PullDetail(
        number = o.optLong("number"),
        title = o.optNonNullString("title"),
        state = o.optNonNullString("state"),
        body = o.optNonNullString("body").orEmpty(),
        author = o.optJSONObject("user")?.optNonNullString("login").orEmpty(),
        createdAt = o.optNonNullString("created_at"),
        baseRef = o.optJSONObject("base")?.optNonNullString("ref").orEmpty(),
        headRef = o.optJSONObject("head")?.optNonNullString("ref").orEmpty(),
        merged = o.optBoolean("merged", false),
        // 缺键与 JSON null 都算「未知」：`optBoolean("mergeable")` 会把两者都吞成 false，
        // 而那正是「GitHub 还在计算」被渲染成「不可合并」的路径，所以这里必须先判 isNull。
        mergeable = if (o.isNull("mergeable")) null else o.optBoolean("mergeable"),
        // head.repo 在「来源仓库被删」时是 JSON null → 空串（不预判，见字段说明）
        headRepoFullName = o.optJSONObject("head")
            ?.optJSONObject("repo")
            ?.optNonNullString("full_name")
            .orEmpty(),
    )
}.getOrNull()

/** 解析 GET /repos/{o}/{r}/pulls/{n}/files 数组 */
fun parsePullFiles(json: String): List<PullFile> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        PullFile(
            filename = o.optNonNullString("filename"),
            status = o.optNonNullString("status"),
            additions = o.optLong("additions"),
            deletions = o.optLong("deletions"),
            patch = o.optNonNullString("patch").orEmpty(),
        )
    }
}.getOrDefault(emptyList())

/**
 * PR 评审（`GET /repos/{o}/{r}/pulls/{n}/reviews` 的一条）。
 *
 * `state` 是 GitHub 的判别值（APPROVED / CHANGES_REQUESTED / COMMENTED / DISMISSED / PENDING），
 * 与评论分开建模：评审除了正文还带一个**有语义的结论**，合并前最该看的就是这个。
 */
data class PullReview(
    val id: Long,
    val author: String,
    val avatarUrl: String?,
    val state: String,
    val body: String,
    val submittedAt: String,
)

/** 解析 GET /repos/{o}/{r}/pulls/{n}/reviews 数组。 */
fun parsePullReviews(json: String): List<PullReview> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.getJSONObject(i)
        val id = o.optLong("id")
        if (id == 0L) return@mapNotNull null
        PullReview(
            id = id,
            author = o.optJSONObject("user")?.optNonNullString("login").orEmpty(),
            avatarUrl = o.optJSONObject("user")?.optNonNullString("avatar_url")?.takeIf { it.isNotBlank() },
            state = o.optNonNullString("state"),
            body = o.optNonNullString("body").orEmpty(),
            submittedAt = o.optNonNullString("submitted_at")
                .takeIf { it.isNotBlank() } ?: o.optNonNullString("created_at"),
        )
    }
}.getOrDefault(emptyList())

data class CommitFile(
    val filename: String,
    val additions: Long,
    val deletions: Long,
    val patch: String,
)

data class CommitDetail(
    val sha: String,
    val message: String,
    val author: String,
    val date: String,
    val files: List<CommitFile>,
)

/** 解析 GET /repos/{o}/{r}/commits/{sha} */
fun parseCommitDetail(json: String): CommitDetail? = runCatching {
    val o = JSONObject(json)
    val commit = o.optJSONObject("commit") ?: JSONObject()
    val filesArr = o.optJSONArray("files") ?: JSONArray()
    val files = (0 until filesArr.length()).map { i ->
        val f = filesArr.getJSONObject(i)
        CommitFile(
            filename = f.optNonNullString("filename"),
            additions = f.optLong("additions"),
            deletions = f.optLong("deletions"),
            patch = f.optNonNullString("patch").orEmpty(),
        )
    }
    CommitDetail(
        sha = o.optNonNullString("sha").take(7),
        message = commit.optNonNullString("message"),
        author = o.optJSONObject("author")?.optNonNullString("login")
            ?: commit.optJSONObject("author")?.optNonNullString("name").orEmpty(),
        date = commit.optJSONObject("author")?.optNonNullString("date").orEmpty(),
        files = files,
    )
}.getOrNull()

// ── 工作流（Actions）模型 ──

data class WorkflowRun(
    val id: Long,
    val runNumber: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val headBranch: String,
    val createdAt: String,
    val displayTitle: String = "",
    val event: String = "",
    val runAttempt: Int = 1,
    val headSha: String = "",
    val actor: String = "",
    val runStartedAt: String = "",
    val updatedAt: String = "",
    val htmlUrl: String = "",
    val path: String = "",
    val workflowId: Long = 0,
    /**
     * `head_commit.message` 的**首行**。
     *
     * 同一个响应里本来就带 `head_commit`，以前没解析 —— 于是详情页头部只能重复
     * `display_title`，用户看不出「这次跑的是哪个提交」。纯 Kotlin 侧解析，不动 JNI。
     */
    val headCommitMessage: String = "",
    /** `head_commit.author.name`（提交作者，与触发人 `actor` 不是一回事）。 */
    val headCommitAuthor: String = "",
)

data class RunJob(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val startedAt: String = "",
    val completedAt: String = "",
    val runnerName: String = "",
    val htmlUrl: String = "",
    /** jobs 接口本身就返回 steps，运行详情页一次请求即可拿到全部步骤 */
    val steps: List<JobStep> = emptyList(),
)

data class JobStep(
    val number: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val startedAt: String = "",
    val completedAt: String = "",
)

/**
 * 取一个**可空**字符串字段：缺省或空白都返回 null（纯函数，便于单测）。
 *
 * ## 为什么必须有它（真机 bug 的根因）
 *
 * GitHub 对**正在运行**的 workflow run / job / step 返回 `"conclusion": null`。
 * 旧解析直接用 `optString`，JSON `null` 会被折成**字符串 `"null"`** ——
 * 非空 ⇒ 判定层把它当成「有结论」⇒ **正在跑的工作流被算成失败**
 * （进度条写「失败 1」、详情页的「只看失败」也能筛出它）。
 *
 * 现在解析层统一走 `optNonNullString`（JSON `null` → `""`，见 `core/JsonExt.kt`），
 * 这里只剩「空白也是没有值」这一层投影；两者叠加才是判定层要的「可空字符串」。
 * 同一个坑对 `started_at` / `completed_at` / `runner_name` 一样成立（排队中的 job 全为 null）。
 */
internal fun JSONObject.optNullableString(key: String): String? =
    optNonNullString(key).takeIf { it.isNotBlank() }

/** 同上，但字段本身不可空：伪值统一成空串（避免界面把 `"null"` 当内容显示出来）。 */
internal fun JSONObject.optText(key: String): String = optNullableString(key).orEmpty()

/** 解析 GET .../actions/workflows/{id}/runs 的 {workflow_runs:[…]} */
fun parseWorkflowRuns(json: String): List<WorkflowRun> = runCatching {
    val arr = JSONObject(json).optJSONArray("workflow_runs") ?: return@runCatching emptyList()
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        WorkflowRun(
            id = o.optLong("id"),
            runNumber = o.optLong("run_number"),
            name = o.optText("name"),
            status = o.optText("status"),
            conclusion = o.optNullableString("conclusion"),
            headBranch = o.optText("head_branch"),
            createdAt = o.optText("created_at"),
            displayTitle = o.optText("display_title"),
            event = o.optText("event"),
            runAttempt = o.optInt("run_attempt", 1),
            headSha = o.optText("head_sha"),
            actor = o.optJSONObject("actor")?.optNullableString("login").orEmpty(),
            runStartedAt = o.optText("run_started_at"),
            updatedAt = o.optText("updated_at"),
            htmlUrl = o.optText("html_url"),
            path = o.optText("path"),
            workflowId = o.optLong("workflow_id"),
            headCommitMessage = o.optJSONObject("head_commit")?.optText("message").orEmpty()
                .lineSequence().firstOrNull().orEmpty(),
            headCommitAuthor = o.optJSONObject("head_commit")
                ?.optJSONObject("author")?.optNullableString("name").orEmpty(),
        )
    }
}.getOrDefault(emptyList())

/** 解析 GET .../actions/runs/{run_id}/jobs 的 {jobs:[…]} */
fun parseRunJobs(json: String): List<RunJob> = runCatching {
    val arr = JSONObject(json).optJSONArray("jobs") ?: return@runCatching emptyList()
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        RunJob(
            id = o.optLong("id"),
            name = o.optText("name"),
            status = o.optText("status"),
            conclusion = o.optNullableString("conclusion"),
            startedAt = o.optText("started_at"),
            completedAt = o.optText("completed_at"),
            runnerName = o.optText("runner_name"),
            htmlUrl = o.optText("html_url"),
            steps = parseJobSteps(o.toString()),
        )
    }
}.getOrDefault(emptyList())

/** 解析 GET .../actions/jobs/{job_id} 的 {steps:[…]} */
fun parseJobSteps(json: String): List<JobStep> = runCatching {
    val arr = JSONObject(json).optJSONArray("steps") ?: return@runCatching emptyList()
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        JobStep(
            number = o.optLong("number"),
            name = o.optText("name"),
            status = o.optText("status"),
            conclusion = o.optNullableString("conclusion"),
            startedAt = o.optText("started_at"),
            completedAt = o.optText("completed_at"),
        )
    }
}.getOrDefault(emptyList())

/**
 * 当前账号与某个仓库的关系。
 *
 * 判定依据全部来自 GitHub 返回的字段（`owner.login` / `permissions` / `private`），
 * 不猜、不额外发请求：
 *
 * | 关系 | 判定 |
 * |------|------|
 * | [OWN] | `owner.login` == 当前登录账号（**账号仓库**） |
 * | [COLLABORATOR] | 不是 owner，但 `permissions.push`（**账号协作仓库**：受邀协作 / 组织成员） |
 * | [FOREIGN] | 不是 owner 且没有写权限，但**能读到**（**非账号仓库**：别人的公开仓库） |
 * | [NOT_COLLABORATOR] | 既不是 owner、也没有协作权限（**非自身协作仓库**：通常是无权限的私有仓库） |
 *
 * 用途：决定「能做什么」（提交/推送入口）、列表分组与徽章文案。
 */
enum class RepoRelation(val labelKey: BrowseTextKey) {
    OWN(BrowseTextKey.RELATION_OWN),
    COLLABORATOR(BrowseTextKey.RELATION_COLLABORATOR),
    FOREIGN(BrowseTextKey.RELATION_FOREIGN),
    NOT_COLLABORATOR(BrowseTextKey.RELATION_NOT_COLLABORATOR),
    ;

    /** 是否有写权限（能提交 / 推送）。 */
    val canWrite: Boolean get() = this == OWN || this == COLLABORATOR
}

/**
 * 判定当前账号与仓库的关系（**纯函数**，便于单测）。
 *
 * @param ownerLogin 仓库 owner 的 login
 * @param me 当前登录账号
 * @param canPush `permissions.push`
 * @param canPull `permissions.pull`；字段缺失时用 [isPrivate] 兜底判断「能不能读到」
 * @param isPrivate 仓库是否私有（`private`）
 */
fun repoRelationOf(
    ownerLogin: String?,
    me: String,
    canPush: Boolean = false,
    canPull: Boolean = false,
    isPrivate: Boolean = false,
): RepoRelation {
    if (ownerLogin.isNullOrBlank() || me.isBlank()) return RepoRelation.FOREIGN
    if (ownerLogin.equals(me, ignoreCase = true)) return RepoRelation.OWN
    if (canPush) return RepoRelation.COLLABORATOR
    // 能读到就算「非账号仓库」；私有且读权限都没给到 → 我们其实看不到它（权限缺失/被撤销）
    val readable = canPull || !isPrivate
    return if (readable) RepoRelation.FOREIGN else RepoRelation.NOT_COLLABORATOR
}
