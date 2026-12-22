package com.branchbase.ui.repository

import com.branchbase.core.encodeRef
import java.net.URLDecoder

/**
 * 议题列表的筛选（纯逻辑）：状态 / 作者 / 标签 / 排序，落到一条查询路径上。
 *
 * ## 两条取数路径
 *
 * - **REST 列表**（`GET /repos/{o}/{r}/issues`）：全部 / 开启 / 已关闭，以及作者、标签、排序。
 *   默认筛选的路径与缓存键和筛选存在之前**逐字相同**（`?state=all`、`params` 为空）——
 *   预取写进缓存的那一页因此照旧命中。
 * - **搜索**（`GET /search/issues`）：只有它认得的两件事走这里 —— 网页端的「Active」
 *   （带 Todo / In progress / In review 状态的开启议题，即 `category:planned OR category:started`；
 *   REST 列表没有这个维度）与「无标签」（`no:label`）。`category:` 是新语法，REST 必须带
 *   `advanced_search=true`，否则服务端回 422（2026-12-23 实测）。
 *
 * ## 计数
 *
 * 列表接口不给总数；各状态的计数走搜索的 `total_count`（[issueCountPath]）。
 *
 * ## 编码
 *
 * [IssueFilter.encode] 是缓存键的 `params` 段，也是界面状态落盘用的那一个串：字段用 `|` 分隔，
 * 作者与标签逐个做 URL 编码（标签名里可以有空格、逗号、竖线、中文），所以分隔符不会出现在字段里。
 */

/** 状态维度。`ACTIVE` 对应网页端 Open / Active / Closed 里的那一段。 */
enum class IssueStateFilter(val wire: String) {
    ALL("all"),
    OPEN("open"),
    ACTIVE("active"),
    CLOSED("closed"),
}

/** 排序依据（网页端 Sort by 的前三项；Best match / Reactions 只有搜索页有，这里不做）。 */
enum class IssueSort(val wire: String) {
    CREATED("created"),
    UPDATED("updated"),
    COMMENTS("comments"),
}

/** 顺序：最新（倒序）/ 最旧（正序）。 */
enum class IssueOrder(val wire: String) {
    DESC("desc"),
    ASC("asc"),
}

/**
 * 一份筛选。默认值就是筛选存在之前那一页的口径（全部状态、按创建时间、最新在前）。
 *
 * @param labels 标签名集合（多选；REST 与搜索都是「同时满足」，与网页端一致）。
 * @param noLabels 「无标签」；与 [labels] 同时给出时以它为准（两者在界面上互斥）。
 */
data class IssueFilter(
    val state: IssueStateFilter = IssueStateFilter.ALL,
    val author: String? = null,
    val labels: Set<String> = emptySet(),
    val noLabels: Boolean = false,
    val sort: IssueSort = IssueSort.CREATED,
    val order: IssueOrder = IssueOrder.DESC,
) {
    /** 没有任何一维偏离默认。 */
    val isDefault: Boolean
        get() = state == IssueStateFilter.ALL &&
            author == null &&
            labels.isEmpty() &&
            !noLabels &&
            sort == IssueSort.CREATED &&
            order == IssueOrder.DESC

    /** 生效的维度数（入口按钮上的角标）。 */
    val activeCount: Int
        get() = (if (state != IssueStateFilter.ALL) 1 else 0) +
            (if (author != null) 1 else 0) +
            (if (labels.isNotEmpty() || noLabels) 1 else 0) +
            (if (sort != IssueSort.CREATED || order != IssueOrder.DESC) 1 else 0)

    /** 这一份要走搜索（REST 列表没有这两个维度）。 */
    val usesSearch: Boolean
        get() = state == IssueStateFilter.ACTIVE || noLabels

    fun encode(): String = listOf(
        state.wire,
        author.orEmpty(),
        labels.joinToString(",") { encodeRef(it) },
        if (noLabels) "1" else "0",
        sort.wire,
        order.wire,
    ).joinToString("|")

    companion object {
        /** 解析 [encode] 的串；任何一处对不上都退回默认筛选（宁可少筛，不可筛不出来还报错）。 */
        fun decode(raw: String): IssueFilter = runCatching {
            val parts = raw.split("|")
            require(parts.size == 6) { "字段数不对：${parts.size}" }
            IssueFilter(
                state = IssueStateFilter.entries.first { it.wire == parts[0] },
                author = parts[1].takeIf { it.isNotBlank() },
                labels = parts[2].split(",").filter { it.isNotBlank() }
                    .mapTo(LinkedHashSet()) { URLDecoder.decode(it, "UTF-8") },
                noLabels = parts[3] == "1",
                sort = IssueSort.entries.first { it.wire == parts[4] },
                order = IssueOrder.entries.first { it.wire == parts[5] },
            )
        }.getOrDefault(IssueFilter())
    }
}

/** 「按作者筛选」的一个候选（登录名 + 头像；头像缺失时界面画首字母）。 */
data class IssueAuthor(val login: String, val avatarUrl: String? = null)

/** 各状态下的议题总数；`null` = 没取到（那一段不显示数字）。 */
data class IssueCounts(val open: Int?, val active: Int?, val closed: Int?) {
    fun of(state: IssueStateFilter): Int? = when (state) {
        // 「全部」= 开启 + 已关闭；Active 是开启里的一部分，不重复加
        IssueStateFilter.ALL -> if (open != null && closed != null) open + closed else null
        IssueStateFilter.OPEN -> open
        IssueStateFilter.ACTIVE -> active
        IssueStateFilter.CLOSED -> closed
    }

    companion object {
        val EMPTY = IssueCounts(null, null, null)
    }
}

/**
 * 筛选后的第一页路径（不含 `per_page` / `page` —— 翻页由 `pagedPath` 在它后面追加）。
 *
 * 默认筛选返回 `/repos/{o}/{r}/issues?state=all`，与筛选存在之前逐字相同。
 */
fun issueFilterPath(owner: String, repo: String, filter: IssueFilter): String =
    if (filter.usesSearch) issueSearchPath(owner, repo, filter) else issueRestPath(owner, repo, filter)

/** 缓存键的 `params` 段：默认筛选为空串（键与筛选存在之前相同），其余是 [IssueFilter.encode]。 */
fun issueFilterCacheParams(filter: IssueFilter): String = if (filter.isDefault) "" else filter.encode()

/** 某一状态下的议题总数（`GET /search/issues` 的 `total_count`；只要 1 条，响应体很小）。 */
fun issueCountPath(owner: String, repo: String, state: IssueStateFilter): String = buildString {
    append("/search/issues?q=").append(encodeRef(issueSearchQuery(owner, repo, state, null, emptySet(), false)))
    if (state == IssueStateFilter.ACTIVE) append("&advanced_search=true")
    append("&per_page=1")
}

private fun issueRestPath(owner: String, repo: String, filter: IssueFilter): String = buildString {
    append("/repos/").append(owner).append('/').append(repo).append("/issues?state=").append(filter.state.wire)
    filter.author?.takeIf { it.isNotBlank() }?.let { append("&creator=").append(encodeRef(it)) }
    if (filter.labels.isNotEmpty()) {
        append("&labels=").append(filter.labels.joinToString(",") { encodeRef(it) })
    }
    // 默认就是「创建时间 · 最新」：不写这两个参数，路径才与筛选存在之前逐字相同
    if (filter.sort != IssueSort.CREATED || filter.order != IssueOrder.DESC) {
        append("&sort=").append(filter.sort.wire).append("&direction=").append(filter.order.wire)
    }
}

private fun issueSearchPath(owner: String, repo: String, filter: IssueFilter): String = buildString {
    append("/search/issues?q=")
    append(encodeRef(issueSearchQuery(owner, repo, filter.state, filter.author, filter.labels, filter.noLabels)))
    // 这条路径只在「Active」或「无标签」时走；`category:` 没有 advanced_search 会被服务端拒（422）
    append("&advanced_search=true")
    append("&sort=").append(filter.sort.wire).append("&order=").append(filter.order.wire)
}

/**
 * 搜索语句。`type:issue` 必须带：搜索默认把 PR 一起返回。
 *
 * 标签名里的双引号直接去掉 —— 搜索语法没有转义写法，留着会让整条查询 422。
 */
private fun issueSearchQuery(
    owner: String,
    repo: String,
    state: IssueStateFilter,
    author: String?,
    labels: Set<String>,
    noLabels: Boolean,
): String = buildString {
    append("repo:").append(owner).append('/').append(repo).append(" type:issue")
    when (state) {
        IssueStateFilter.ALL -> Unit
        IssueStateFilter.OPEN -> append(" state:open")
        IssueStateFilter.ACTIVE -> append(" state:open (category:planned OR category:started)")
        IssueStateFilter.CLOSED -> append(" state:closed")
    }
    author?.takeIf { it.isNotBlank() }?.let { append(" author:").append(it) }
    if (noLabels) {
        append(" no:label")
    } else {
        labels.forEach { append(" label:\"").append(it.replace("\"", "")).append('"') }
    }
}
