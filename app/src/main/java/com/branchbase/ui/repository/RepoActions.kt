package com.branchbase.ui.repository

import android.content.Context
import com.branchbase.core.engineErrorStatus
import com.branchbase.core.engineErrorText
import com.branchbase.core.EngineCodes
import com.branchbase.core.EngineError
import com.branchbase.core.parseEngineError
import com.branchbase.R
import com.branchbase.cache.PreloadStore
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.GithubWebSession
import com.branchbase.core.RustBridge
import com.branchbase.ui.log.Logger
import org.json.JSONObject
import com.branchbase.core.optNonNullString

/**
 * 星标 / 关注 / 复刻的**执行层**（网络与判定分离）。
 *
 * 判定在 [RepoRelationRules]（纯函数、可单测），这里只负责取数与写入，
 * 并统一把失败原因折叠成「null = 成功，非 null = 给用户看的一句话」。
 *
 * ## 三条写入通道，按优先级选
 *
 * | 能力 | 首选 | 回退 |
 * |---|---|---|
 * | 关系态读取 | 网页 `sidebarAbout`（最准，一次拿全） | GraphQL（一次查询） |
 * | 星标 / 复刻 | REST（`PUT /user/starred`、`POST /forks`） | — |
 * | 关注三档 | 网页订阅端点（与网页版同源） | REST `PUT /subscription` |
 * | 关注 Custom | 网页订阅端点（**唯一通道**） | 提示登录网页会话 |
 */
object RepoActions {

    /**
     * 422 响应体里的 GitHub 原话（`{"message":"..."}`）。
     *
     * 提到顶层：只在复刻失败时用，但模式是常量，没必要每次失败都重新编译一遍。
     */
    private val ERROR_MESSAGE = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"")

    /**
     * 关系态查询：一次拿齐星标 / 关注 / 复刻能力，外加 watchers 计数。
     *
     * 字段与网页版一一对应；`viewerSubscription` 读不出 Custom（GraphQL 只有三态），
     * 所以没有网页会话时 Custom 档位会退化成「参与 + @提及」—— 这是已知且可接受的降级，
     * 面板打开时会再尝试用网页补一次。
     */
    private const val RELATION_QUERY = """
        query(${'$'}owner:String!,${'$'}name:String!){
          repository(owner:${'$'}owner,name:${'$'}name){
            viewerHasStarred
            viewerSubscription
            forkingAllowed
            stargazerCount
            forkCount
            watchers{totalCount}
            isFork
            parent{nameWithOwner}
          }
        }
    """

    /**
     * 取关系态（带 5 分钟缓存）。
     *
     * 网页优先：它给的 `forkabilityError` 能区分「自己的仓库」与「组织禁用复刻」，
     * 而 GraphQL 的 `forkingAllowed` 把两者混成同一个 false。
     *
     * 缓存键带账号（见 `PreloadStore.relationKey`）：星标/关注是「谁在看」的属性，
     * 多账号切换时不能串味。命中缓存就不发请求 —— 这是「返回上一层再进来」不再
     * 重复判定的关键；[setStar] / [setWatch] 成功后会把新状态写回，不留自相矛盾的缓存。
     */
    suspend fun loadRelation(
        context: Context,
        host: String,
        token: String,
        owner: String,
        repo: String,
        account: String = "",
    ): RepoViewerRelation? {
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        val key = PreloadStore.relationKey(account, owner, repo)
        manager.get(key, PreloadStore.TYPE_RELATION)
            ?.let { RepoViewerRelation.fromCache(it) }
            ?.let { return it }

        val fresh = fetchRelation(context, host, token, owner, repo) ?: return null
        manager.put(key, PreloadStore.TYPE_RELATION, fresh.toJson())
        return fresh
    }

    /**
     * 只读关系态缓存（**含过期**）：进仓库页时先直出，别让按钮空着等一次往返。
     *
     * 现场（真机日志 2026-09-22，v1.0.65）：进仓库页 → `未命中 repo-relation` →
     * 「网页会话不可用或已过期，改用 GraphQL 判定」→ **~800ms 之后**才拿到结论
     * （`22:52:52.519 进入` → `22:52:53.320 判定`）。这段时间里星标 / Watch 的形态是空的，
     * 用户看到的就是「页面先渲染一遍、再重画一遍」。
     *
     * 为什么可以直出：这个键的 TTL 只有 5 分钟（见 `SearchCacheManager.ttlFor`），
     * 过期不代表错得离谱；调用方**紧接着会回源复核**并用新值覆盖（旧值只在复核失败时留下），
     * 所以「旧到把已星标显示成未星标」这个风险被压在「一次往返」之内 —— 与
     * 「宁可多显示一次旧值，也不要空着等半秒」是同一个取舍。
     */
    suspend fun cachedRelation(
        context: Context,
        owner: String,
        repo: String,
        account: String = "",
    ): RepoViewerRelation? {
        val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
        return manager.getStale(PreloadStore.relationKey(account, owner, repo), PreloadStore.TYPE_RELATION)
            ?.let { RepoViewerRelation.fromCache(it) }
    }

    /** 写回关系态缓存：切换星标 / 关注后调用，保证界面状态与缓存状态一致。 */
    suspend fun cacheRelation(
        context: Context,
        owner: String,
        repo: String,
        account: String,
        relation: RepoViewerRelation,
    ) {
        runCatching {
            val manager = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
            manager.put(PreloadStore.relationKey(account, owner, repo), PreloadStore.TYPE_RELATION, relation.toJson())
        }
    }

    /** 真正回源：网页一次抓取拿全；没有网页会话时用一次 GraphQL。 */
    private suspend fun fetchRelation(
        context: Context,
        host: String,
        token: String,
        owner: String,
        repo: String,
    ): RepoViewerRelation? {
        val cookie = GithubWebSession.cookie(context, host)
        if (cookie.isNotBlank()) {
            when (val web = RustBridge.webRepoEmbedded(host, cookie, owner, repo)) {
                is RustBridge.WebEmbedded.Data -> {
                    val relation = runCatching { JSONObject(web.json) }.getOrNull()
                        ?.let { RepoViewerRelation.fromWeb(it) }
                        // canStar=false 说明网页把我们当未登录，此时它给的 fork/watch 也都是游客视角 ——
                        // 不能拿来当判定输入（读路径现在会如实报「会话已失效」，这一支只是兜底）
                        ?.takeIf { it.canStar != false }
                    if (relation != null) return relation
                    Logger.net("网页判定数据不可用，改用 GraphQL 判定 $owner/$repo", "GitHubAPI")
                }
                // 读路径如实报「带 Cookie 但页面没登录」：清掉过期的 Cookie（连同 WebView 里的），
                // 免得用户打开登录页还是旧会话；判定改走 GraphQL。
                RustBridge.WebEmbedded.SessionExpired -> {
                    GithubWebSession.clear(context, host)
                    Logger.net("网页会话已失效（带 Cookie 但页面未登录），已清除，改用 GraphQL 判定 $owner/$repo", "GitHubAPI")
                }
                RustBridge.WebEmbedded.Unavailable ->
                    Logger.net("网页会话不可用，改用 GraphQL 判定 $owner/$repo", "GitHubAPI")
            }
        }
        val data = RustBridge.graphQL(host, token, RELATION_QUERY, """{"owner":"$owner","name":"$repo"}""")
            ?.takeIf { !it.startsWith("ERROR:") }
            ?.let { runCatching { JSONObject(it) }.getOrNull() }
            ?: return null
        return RepoViewerRelation.fromGraphQL(data)
    }

    /**
     * 上游关系（1.1.5，Git 模式）：自动探测本仓库在复刻网络里的上游，并给出它的状态。
     *
     * 一次调用做完三件事，调用方只拿结论：
     *
     * 1. **复刻关系**：宿主已经读到的 [info]（仓库详情）/ [relation]（关系态）直接用，
     *    两个都没有才自己读一次 `/repos/{owner}/{repo}` —— 仓库页本来就在读同一份数据，
     *    不该为了「有没有上游」再发一次；
     * 2. **上游状态**：有上游、且有令牌时探一次 `GET /repos/{parent}`。这里**必须**用
     *    [RustBridge.getJson] 而不是 `getRepoInfo`：前者把 HTTP 状态留在
     *    `ERROR:HTTP 404: …` 里，后者失败一律返回 null —— 而「404 = 复刻关系还在、
     *    却读不到」正是「上游已私有化」与「网络没打通」唯一的分界（见 [UpstreamState]）；
     * 3. **结论**：交给 [UpstreamRules.detect]（纯函数，规则可单测）。探测没打通一律
     *    收敛成「未知」，不拿它当结论。
     */
    suspend fun loadUpstream(
        host: String,
        token: String,
        owner: String,
        repo: String,
        info: RepoInfo? = null,
        relation: RepoViewerRelation? = null,
    ): UpstreamRelation {
        val self = info ?: parseRepoInfo(RustBridge.getJson(host, token, "/repos/$owner/$repo").orEmpty())
        val (isFork, parent) = UpstreamRules.resolve(self, relation)
        val parts = UpstreamRules.splitFullName(parent)
        val hasToken = token.isNotBlank()

        var attempted = false
        var denied = false
        var upstream: RepoInfo? = null
        if (parts != null && hasToken) {
            attempted = true
            val (parentOwner, parentName) = parts
            val raw = RustBridge.getJson(host, token, "/repos/$parentOwner/$parentName")
            denied = raw != null && raw.startsWith("ERROR:") && engineErrorStatus(raw) == 404
            upstream = raw?.takeIf { !it.startsWith("ERROR:") }?.let { parseRepoInfo(it) }
        }

        val rel = UpstreamRules.detect(
            isFork = isFork,
            parentFullName = parent,
            probe = UpstreamProbe(info = upstream, attempted = attempted, denied = denied),
            hasToken = hasToken,
        )
        // 判定结果写日志：真机上「界面为什么没画那枚胶囊」只靠这一行能回答
        Logger.net(
            buildString {
                append("上游 ▸ $owner/$repo：${rel.state.name}")
                rel.fullName?.let { append(" · $it") }
                append(
                    when {
                        !hasToken -> "（无令牌，未探测）"
                        !attempted -> "（没有上游可探）"
                        denied -> "（上游 404：关系还在、读不到）"
                        upstream != null -> "（上游可读）"
                        else -> "（探测未打通，按未知处理）"
                    },
                )
            },
            "GitHubAPI",
        )
        return rel
    }

    /** 星标 / 取消星标（`PUT|DELETE /user/starred/{o}/{r}`）。null = 成功。 */
    suspend fun setStar(
        host: String,
        token: String,
        owner: String,
        repo: String,
        starred: Boolean,
    ): String? = if (starred) {
        RustBridge.putJson(host, token, "/user/starred/$owner/$repo", "")
            .also { Logger.net("PUT /user/starred/$owner/$repo → ${if (it == null) "204" else it}", "GitHubAPI") }
    } else {
        RustBridge.deleteJson(host, token, "/user/starred/$owner/$repo")
            .also { Logger.net("DELETE /user/starred/$owner/$repo → ${if (it == null) "204" else it}", "GitHubAPI") }
    }

    /**
     * 设置 Watch 档位。null = 成功。
     *
     * 有网页会话时**四档都走网页端点**：与网页版完全同源（REST 表达不了 Custom，
     * 而且 REST 与网页端对「参与 + @提及」的写法不同，混用容易出现两处状态不一致）。
     */
    suspend fun setWatch(
        context: Context,
        host: String,
        token: String,
        owner: String,
        repo: String,
        relation: RepoViewerRelation?,
        level: WatchLevel,
        threadTypes: List<String> = emptyList(),
    ): String? {
        val cookie = GithubWebSession.cookie(context, host)
        // 网页端点必须带 repository_id：关系态若是 GraphQL 来的就没有它
        // （GraphQL 不回这个 id）—— 此时就地为这一次写入补一次页面抓取，
        // 而不是把「已登录」的用户误报成「需要先登录」。
        val repositoryId = relation?.repositoryId
            ?: if (cookie.isNotBlank()) fetchRelation(context, host, token, owner, repo)?.repositoryId else null
        if (cookie.isNotBlank() && repositoryId != null) {
            val fields = RepoRelationRules.webSubscribeFields(repositoryId, level, threadTypes)
            val body = RustBridge.webPostForm(
                host = host,
                cookie = cookie,
                pagePath = "/$owner/$repo",
                postPath = repoSubscribeUrl(owner, repo),
                fields = fields,
            )
            return when {
                body == null -> context.getString(R.string.error_web_no_response)
                body.startsWith("ERROR:") -> {
                    // 写的时候才发现会话失效：同样清掉过期 Cookie，下次进仓库页直接显示「需要登录」
                    if (webSessionExpired(body)) GithubWebSession.clear(context, host)
                    // 稳定码换成本地化文案（`WEB_SESSION_EXPIRED` / `HTTP_422` …）；没见过的码原样透出
                    engineErrorText(context, body) ?: body.removePrefix("ERROR:")
                }
                else -> runCatching { JSONObject(body) }.getOrNull()?.let { o ->
                    when {
                        o.optBoolean("ok", false) -> null
                        o.has("error") -> webSubscribeError(context, o.optNonNullString("error"))
                        else -> context.getString(R.string.error_write_failed)
                    }
                } ?: context.getString(R.string.error_write_failed)
            }
        }
        if (level == WatchLevel.CUSTOM) return context.getString(R.string.watch_error_custom_needs_web_login)
        return RustBridge.putJson(host, token, "/repos/$owner/$repo/subscription", RepoRelationRules.restSubscriptionBody(level))
    }

    /** 网页端点返回的错误码 → 提示语（与网页版自己的处理保持一致）。未知码原样透出。 */
    private fun webSubscribeError(context: Context, code: String): String = when (code) {
        "limit_exceeded" -> context.getString(R.string.watch_error_limit_exceeded)
        "forbidden" -> context.getString(R.string.watch_error_forbidden)
        "" -> context.getString(R.string.error_write_failed)
        else -> code
    }

    /**
     * Custom 档位的事件清单（仓库没开 Discussions 时该项不可勾）。
     *
     * 只在用户点开 Custom 时才拉：这是**未登录也能读**的公开信息，
     * 没必要为了它让每次进仓库都多一个请求。有网页会话时顺带拿到当前勾选。
     */
    suspend fun loadWatchThreadTypes(
        context: Context,
        host: String,
        owner: String,
        repo: String,
    ): List<WatchThreadType> {
        val cookie = GithubWebSession.cookie(context, host)
        val embedded = when (val web = RustBridge.webRepoEmbedded(host, cookie, owner, repo)) {
            is RustBridge.WebEmbedded.Data -> web.json
            RustBridge.WebEmbedded.SessionExpired -> {
                GithubWebSession.clear(context, host)
                Logger.net("网页会话已失效（带 Cookie 但页面未登录），已清除；事件清单按未登录再取一次", "GitHubAPI")
                // 这份清单是公开信息：会话没了也读得到，按未登录再取一次
                (RustBridge.webRepoEmbedded(host, "", owner, repo) as? RustBridge.WebEmbedded.Data)?.json
            }
            RustBridge.WebEmbedded.Unavailable -> null
        } ?: return emptyList()
        val json = runCatching { JSONObject(embedded) }.getOrNull() ?: return emptyList()
        return RepoViewerRelation.fromWeb(json)?.threadTypes.orEmpty()
    }

    /** 引擎这次的失败是不是「网页会话已失效」（稳定码，不匹配文案）。 */
    private fun webSessionExpired(raw: String): Boolean =
        (parseEngineError(raw) as? EngineError.Coded)?.code == EngineCodes.WEB_SESSION_EXPIRED

    /** 复刻目标的候选账户：当前用户 + 有建库权限的组织。 */
    suspend fun forkTargets(host: String, token: String, login: String): List<String> {
        if (login.isBlank()) return emptyList()
        val orgs = RustBridge.getJson(host, token, "/user/orgs?per_page=100")
            ?.takeIf { !it.startsWith("ERROR:") }
            ?.let { runCatching { org.json.JSONArray(it) }.getOrNull() }
            ?.let { arr -> (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optNonNullString("login")?.takeIf { s -> s.isNotBlank() } } }
            .orEmpty()
        return listOf(login) + orgs
    }

    /**
     * 目标账户下是否已存在同名仓库（网页版复刻弹窗的实时重名校验）。
     *
     * 三态：true 已存在 / false 可用 / null 校验失败（网络）。**null 不能当 false 用** ——
     * 否则一断网就允许提交一个必然 422 的请求。
     */
    suspend fun repoExists(host: String, token: String, owner: String, name: String): Boolean? {
        if (owner.isBlank() || name.isBlank()) return null
        val res = RustBridge.getJson(host, token, "/repos/$owner/$name")
        return when {
            res == null -> null
            res.startsWith("ERROR:") -> if (engineErrorStatus(res) == 404) false else null
            else -> true
        }
    }

    /** 复刻结果：成功给新仓库全名，失败给原因。 */
    data class ForkResult(val fullName: String? = null, val error: String? = null)

    /**
     * 「当前账号下有没有同名仓库、它是不是本仓库的复刻」的**四态**（§7.4.1 第 5 条 / §7.7.1 第 1 条）。
     *
     * 一次精确查询 `GET /repos/{login}/{name}`，**保留响应体**（现状 [repoExists] 把响应体丢了，
     * 分不出「同名且是本仓库的复刻」与「同名但不是」）。
     */
    sealed interface MyRepoState {
        /** 404：不存在，可以创建。 */
        data object Absent : MyRepoState

        /** 存在，且它就是 `sourceFullName` 的复刻 → **已有自己的复刻**（推送到它，不重复创建）。 */
        data class ForkOf(val fullName: String) : MyRepoState

        /** 存在，但不是本仓库的复刻 → **同名冲突**（改名弹窗）。 */
        data class Conflict(val fullName: String) : MyRepoState

        /** 查询失败（网络 / 403 限流 / 401）→ **不可确认**：绝不当成「可用」或「没有」。 */
        data object Unknown : MyRepoState
    }

    /**
     * 当前账号下 `login/name` 的四态（[MyRepoState]）。
     *
     * `fork == true` 且 `parent.full_name` 或 `source.full_name` 等于 `sourceFullName` 才算
     * 「已有自己的复刻」—— 名字相同但不是本仓库的 fork 是**冲突**，不是复刻。
     */
    suspend fun myRepoState(
        host: String,
        token: String,
        login: String,
        name: String,
        sourceFullName: String,
    ): MyRepoState {
        if (login.isBlank() || name.isBlank()) return MyRepoState.Unknown
        // `RustBridge.getJson` 不吞 `UnsatisfiedLinkError`（本地 `assembleDebug` 带的是旧 `.so`）：
        // 判定链路上的任何异常都按「不可确认」处理，绝不让它掀掉整棵组合树
        val raw = runCatching { RustBridge.getJson(host, token, "/repos/$login/$name") }.getOrNull()
            ?: return MyRepoState.Unknown
        if (raw.startsWith("ERROR:")) {
            // 404 = 不存在；403（限流与无权限同码）/ 401 / 网络一律「不可确认」
            return if (engineErrorStatus(raw) == 404) MyRepoState.Absent else MyRepoState.Unknown
        }
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return MyRepoState.Unknown
        val full = json.optNonNullString("full_name").ifBlank { "$login/$name" }
        val isFork = json.optBoolean("fork", false)
        val parent = json.optJSONObject("parent")?.optNonNullString("full_name").orEmpty()
        val source = json.optJSONObject("source")?.optNonNullString("full_name").orEmpty()
        val ofThisRepo = isFork &&
            (parent.equals(sourceFullName, ignoreCase = true) ||
                source.equals(sourceFullName, ignoreCase = true))
        return if (ofThisRepo) MyRepoState.ForkOf(full) else MyRepoState.Conflict(full)
    }

    /**
     * **现查**一次仓库详情（§7.8 第 7 条）：推送前判写权限、复刻可用性都吃这一份，
     * **不吃** [loadRelation] 的 5 分钟缓存。`null` = 读不到（不可确认）。
     */
    suspend fun repoInfoNow(host: String, token: String, owner: String, repo: String): RepoInfo? {
        // 同上：异常按「读不到（不可确认）」处理
        val raw = runCatching { RustBridge.getJson(host, token, "/repos/$owner/$repo") }.getOrNull()
            ?: return null
        if (raw.startsWith("ERROR:")) return null
        return parseRepoInfo(raw)
    }

    /**
     * 创建复刻（`POST /repos/{o}/{r}/forks`）。
     *
     * `default_branch_only` 是网页版复刻弹窗里的「只复刻默认分支」勾选；
     * `organization` 为空串表示复刻到个人账户。
     */
    suspend fun createFork(
        context: Context,
        host: String,
        token: String,
        owner: String,
        repo: String,
        organization: String,
        name: String,
        defaultBranchOnly: Boolean,
    ): ForkResult {
        val body = JSONObject()
            .put("name", name)
            .put("default_branch_only", defaultBranchOnly)
            .apply { if (organization.isNotBlank()) put("organization", organization) }
            .toString()
        // 旧 `.so` 下 `postJson` 会抛 `UnsatisfiedLinkError`：按「创建失败」处理，不掀掉协程
        val res = runCatching { RustBridge.postJson(host, token, "/repos/$owner/$repo/forks", body) }.getOrNull()
            ?: return ForkResult(error = context.getString(R.string.error_fork_no_response))
        if (res.startsWith("ERROR:")) {
            val msg = res.removePrefix("ERROR:").let { raw ->
                // 422 的响应体里有 GitHub 的原话（重名、被禁用等），比状态码有用
                ERROR_MESSAGE.find(raw)?.groupValues?.get(1) ?: raw
            }
            Logger.net("POST /repos/$owner/$repo/forks 失败：$msg", "GitHubAPI")
            return ForkResult(error = msg.take(160))
        }
        val full = runCatching { JSONObject(res).optNonNullString("full_name") }.getOrNull().orEmpty()
        Logger.net("POST /repos/$owner/$repo/forks → ${full.ifBlank { "202" }}", "GitHubAPI")
        return ForkResult(fullName = full.ifBlank { null })
    }

    /** 网页版通知设置地址（面板底部的「Watch settings」）。 */
    fun watchSettingsUrl(host: String): String =
        if (host.isBlank() || host == "github.com") "https://github.com/settings/notifications"
        else "https://$host/settings/notifications"
}
