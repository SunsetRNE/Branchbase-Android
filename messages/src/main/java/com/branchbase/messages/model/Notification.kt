package com.branchbase.messages.model

import com.branchbase.core.optNonNullString
import org.json.JSONObject

/**
 * 通知模型。
 *
 * 数据模型 + `subject.type` / `reason` 语义映射 + 派生规则。取数由壳注入的 `MessageHttp` 完成，
 * 这里只解析与派生（`NotificationParse.kt` 是解析入口）。
 */

/** 通知分类维度：消息通知（人协作） vs 服务通知（机器/系统） */
enum class NotifKind { MESSAGE, SERVICE }

/** 跳转目标（通知点击后的落地页路由） */
sealed class NotifTarget {
    data class Issue(val owner: String, val repo: String, val number: Long) : NotifTarget()
    data class Pull(val owner: String, val repo: String, val number: Long) : NotifTarget()
    data class Commit(val owner: String, val repo: String, val sha: String) : NotifTarget()
    data class Run(val owner: String, val repo: String, val runId: Long) : NotifTarget()

    /**
     * 落到仓库的「工作流」tab。
     *
     * 只有 CheckSuite / CheckRun 会走这里：它们的 `subject.url` 是
     * `.../check-suites/<id>` / `.../check-runs/<id>`（对 CheckSuite 还常常直接是 `null`），
     * 那个 id 与 **run id 不同域** —— 以前这里直接当成 runId 用，点通知会打开一个
     * **编号巧合的、不相干的 run**。
     *
     * ⚠️ 这只是**纯函数的兜底**：点击时壳的页面还会拿标题里的「工作流名 + 分支」去 run 列表配对
     * （见 [CheckSuiteHint]），配对成功会改跳 [Run]；配不上才真的落到这里。
     */
    data class Workflows(val owner: String, val repo: String) : NotifTarget()
    data class Security(val owner: String, val repo: String, val title: String, val subjectUrl: String) : NotifTarget()
    data class Repo(val owner: String, val repo: String) : NotifTarget() // 兜底
}

/**
 * 通知行的**图标 key**。
 *
 * 模型层不认 Compose 的图标类型：这里只给「哪一种」，由 `ui/NotifPresentation.kt` 映射成具体图标
 * （`Notification.icon`；M6 之前映射在壳的 `NotificationPresentation.kt`）。新增类型时两边一起加。
 */
enum class NotifIcon { ISSUE, PULL_REQUEST, DISCUSSION, RELEASE, COMMIT, WORKFLOW, SECURITY, GENERIC }

/** 通知行的**语义色 key**（`ui/NotifPresentation.kt` 映射成主题角色；模型层不依赖主题模块）。 */
enum class NotifTint { ACCENT, SUCCESS, DANGER, WARNING, DONE, NEUTRAL, NEUTRAL_SUBTLE }

/**
 * 触发动因（`reason`）的**归一化 key**。
 *
 * 模型层不给文案：消息页按这个枚举取文案 key（`ui/NotifPresentation.kt` 的 `reasonLabelKeyOf`，
 * 穷尽 `when`），首页「为什么找你」经壳的 `reasonLabelResOf` 读同一组共享键。
 * [OTHER] 是「后端新增 / 认不出」的兜底，
 * [MANUAL] 与 [SUBSCRIBED] 共用同一条文案（历史上就是同一句）。
 */
enum class NotifReason {
    MENTION, TEAM_MENTION, REVIEW_REQUESTED, ASSIGN, SECURITY_ALERT,
    CI_ACTIVITY, STATE_CHANGE, COMMENT, SUBSCRIBED, MANUAL, AUTHOR, OTHER,
}

/**
 * 通知模型。
 * 原始字段 1:1 对齐 `GET /notifications` 返回；派生字段解析时计算，供 UI 直接消费。
 *
 * ⚠️ [updatedAtMs] 是**原始时间戳**，相对时间在渲染期计算。
 * 改造前把「3 分钟前」在解析期算成字符串，一旦列表来自内存快照/缓存，
 * 这个字符串就被冻结成常量（首页预取后进消息页会显示过期时间）。
 */
data class Notification(
    // ── 原始字段 ──
    val id: String,                 // thread id（唯一，PATCH 已读用）
    val unread: Boolean,
    val reason: String,             // 原始 reason
    val subjectType: String,        // 原始 subject.type
    val title: String,              // subject.title
    val url: String,                // subject.url（跳转解析用）
    // subject.latest_comment_url：该 thread 最新一条评论的 API URL。
    // 通知行里的「内容预览」（谁说了什么）靠它拉取，见 preview/NotificationPreviewLoader.kt。
    // 注意它可能退化成 issue/PR 本体或 commit/discussion 的 URL，因此消费方必须校验形态。
    val latestCommentUrl: String?,
    val repoFullName: String,       // repository.full_name
    val updatedAt: String,          // 原始 ISO8601（展示/排查用）
    val updatedAtMs: Long,          // 原始时间的毫秒值（相对时间在渲染期由它算出）
    // ── 派生字段 ──
    val kind: NotifKind,
    val iconKey: NotifIcon,
    val tintKey: NotifTint,
    /** 原因标签的**归一化 key**（不是文案）：壳按它取资源，模型层不认识文案。 */
    val reasonKind: NotifReason,
    val reasonColorKey: NotifTint,
    // 「这条通知是否在等我动手」：列表里只给高信号的挂原因标签，低信号的（CI 结果 / 你订阅的 /
    // 评论了…）不挂 —— 同一屏里 8 个「CI 运行结果」只是重复占位，结论已经在标题里了。
    // 与 `ReasonMeta.highSignal` 同源，文案本身不丢：长按动作面板仍在读原因标签。
    val reasonHighSignal: Boolean,
    val owner: String,
    val repo: String,
    val targetNumber: Long?,        // issue/PR/run/release 编号
    val targetSha: String?,         // commit sha
    // ── 折叠（见 [collapseCiRuns]；由页面渲染前派生，不来自网络）──
    val fold: NotifFold? = null,
) {
    /** issue / PR 这两类才有「内容预览」与「过往 Issue」语义。 */
    val issueLike: Boolean get() = subjectType == "Issue" || subjectType == "PullRequest"

    /**
     * 这一行**代表**的全部 thread id（折叠行 = 组内所有 id，普通行 = 只有自己）。
     *
     * 所有「按已读/完成写远端」的路径都必须用它，不能用 `id`：
     * 折叠行显示的是「N 次运行」的**汇总状态**，只把代表那条标为已读，
     * 刷新后剩下 N-1 条会重新组成一个新的折叠行冒出来（表现为「标记已读没生效」）。
     */
    val allIds: List<String> get() = fold?.ids ?: listOf(id)

    /**
     * 这一行**是不是**折叠行（组内 ≥ 2 条）。
     *
     * 判据必须是「count > 1」而不是「fold != null」：单条 CI 也带着 [fold]（组信息要留给
     * 合并时用），但它不该呈现折叠 —— 否则界面上会渲染出「展开其余 0 次」这种不成立的说法。
     */
    val isFolded: Boolean get() = (fold?.count ?: 1) > 1
}

/**
 * 折叠信息（**只在渲染层存在**，`GET /notifications` 不返回这个概念）。
 *
 * @param ids 组内全部 thread id，**首条是最新的那一次**（输入按时间倒序）
 * @param workflowName 工作流名（从标题解析；解析不出时为 null，此时整组不折叠）
 * @param branch 分支（同上）
 * @param runs 组内每一次运行的标题 + 时间，供展开后逐条显示
 */
data class NotifFold(
    val ids: List<String>,
    val workflowName: String,
    val branch: String,
    val runs: List<NotifFoldRun>,
) {
    /** 组内条数（含代表那条）。 */
    val count: Int get() = ids.size
}

/** 折叠组里的一次运行（标题与时间都取原始值，时间在渲染期算相对时间）。 */
data class NotifFoldRun(val title: String, val updatedAtMs: Long)

/** subject.type → (kind, 图标 key, 语义色 key, 标签) */
private data class TypeMeta(val kind: NotifKind, val icon: NotifIcon, val tint: NotifTint, val label: String)

private val TYPE_META: Map<String, TypeMeta> = mapOf(
    "Issue" to TypeMeta(NotifKind.MESSAGE, NotifIcon.ISSUE, NotifTint.SUCCESS, "Issue"),
    "PullRequest" to TypeMeta(NotifKind.MESSAGE, NotifIcon.PULL_REQUEST, NotifTint.DONE, "Pull Request"),
    "Discussion" to TypeMeta(NotifKind.MESSAGE, NotifIcon.DISCUSSION, NotifTint.ACCENT, "Discussion"),
    "Release" to TypeMeta(NotifKind.MESSAGE, NotifIcon.RELEASE, NotifTint.ACCENT, "Release"),
    "Commit" to TypeMeta(NotifKind.MESSAGE, NotifIcon.COMMIT, NotifTint.NEUTRAL, "Commit"),
    "CheckSuite" to TypeMeta(NotifKind.SERVICE, NotifIcon.WORKFLOW, NotifTint.DANGER, "Workflow"),
    "CheckRun" to TypeMeta(NotifKind.SERVICE, NotifIcon.WORKFLOW, NotifTint.DANGER, "Workflow"),
    "WorkflowRun" to TypeMeta(NotifKind.SERVICE, NotifIcon.WORKFLOW, NotifTint.DANGER, "Workflow"),
    "RepositoryVulnerabilityAlert" to TypeMeta(NotifKind.SERVICE, NotifIcon.SECURITY, NotifTint.DANGER, "Security"),
    "RepositoryAdvisory" to TypeMeta(NotifKind.SERVICE, NotifIcon.SECURITY, NotifTint.DANGER, "Security"),
)

private val FALLBACK_TYPE = TypeMeta(NotifKind.MESSAGE, NotifIcon.GENERIC, NotifTint.NEUTRAL, "Notification")

/**
 * reason → (归一化 key, 标签色 key, 是否高信号)。
 *
 * [highSignal] 是**构造参数**而不是类体属性：调用点用命名参数写 `highSignal = true`，
 * 写成类体属性则命名参数不成立（编译期直接报「No parameter with name」）。
 */
private data class ReasonMeta(val kind: NotifReason, val color: NotifTint, val highSignal: Boolean = false)

/**
 * 需要你**动手**的 reason 才在列表行里挂标签；其余（CI 结果 / 你订阅的 / 评论了 / 状态更新…）
 * 一律不挂 —— 一屏 8 个「CI 运行结果」只是重复占位，而结论已经在标题里。
 *
 * 判据是「这条通知是否要求我做点什么」：被 @ / 被指派 / 被请求审查 / 安全警报都要求；
 * 「你订阅的」与「CI 结果」只要求知道，不要求动作。
 */
private val REASON_META: Map<String, ReasonMeta> = mapOf(
    "mention" to ReasonMeta(NotifReason.MENTION, NotifTint.ACCENT, highSignal = true),
    "team_mention" to ReasonMeta(NotifReason.TEAM_MENTION, NotifTint.ACCENT, highSignal = true),
    "review_requested" to ReasonMeta(NotifReason.REVIEW_REQUESTED, NotifTint.DONE, highSignal = true),
    "assign" to ReasonMeta(NotifReason.ASSIGN, NotifTint.WARNING, highSignal = true),
    "security_alert" to ReasonMeta(NotifReason.SECURITY_ALERT, NotifTint.DANGER, highSignal = true),
    "ci_activity" to ReasonMeta(NotifReason.CI_ACTIVITY, NotifTint.WARNING),
    "state_change" to ReasonMeta(NotifReason.STATE_CHANGE, NotifTint.SUCCESS),
    "comment" to ReasonMeta(NotifReason.COMMENT, NotifTint.NEUTRAL_SUBTLE),
    "subscribed" to ReasonMeta(NotifReason.SUBSCRIBED, NotifTint.NEUTRAL_SUBTLE),
    "manual" to ReasonMeta(NotifReason.MANUAL, NotifTint.NEUTRAL_SUBTLE),
    "author" to ReasonMeta(NotifReason.AUTHOR, NotifTint.NEUTRAL_SUBTLE),
)

private val FALLBACK_REASON = ReasonMeta(NotifReason.OTHER, NotifTint.NEUTRAL_SUBTLE)

/**
 * 原始 reason → 归一化 key（首页待处理条目的「为什么找你」与列表行的原因标签读**同一张表**）。
 *
 * 认不出的 reason（后端新增）落 [NotifReason.OTHER]：文案与「你订阅的」同一句，
 * 但它不落进任何「待我处理」的关注点 —— 判据只读原始 [Notification.reason]。
 */
fun notifReasonOf(reason: String): NotifReason = (REASON_META[reason] ?: FALLBACK_REASON).kind

/**
 * 从 subject.url 抽取编号/sha（如 `.../issues/42` → "42"，`.../commits/abc` → "abc"）。
 *
 * 必须覆盖 `check-suites` / `check-runs`：GitHub 的 CheckSuite / CheckRun 通知
 * subject.url 就是这两种形态（只有 WorkflowRun 才是 `/actions/runs/<id>`），
 * 漏掉它们会让 targetNumber 为 null，下游再兜底成 0 → 跳到一个不存在的 run #0。
 *
 * 两条正则提到顶层：解析每条通知都要各跑一次（首屏 50–200 条），
 * 原来每次 `Regex(...)` 都在重新编译同一个常量模式。
 */
private val SUBJECT_NUMBER = Regex("/(?:issues|pulls|releases|discussions|runs|check-suites|check-runs)/(\\d+)")
private val SUBJECT_SHA = Regex("/commits/([0-9a-fA-F]+)")

private fun extractNumber(url: String): Long? =
    SUBJECT_NUMBER.find(url)?.groupValues?.get(1)?.toLongOrNull()

private fun extractSha(url: String): String? =
    SUBJECT_SHA.find(url)?.groupValues?.get(1)

/** ISO8601 → 毫秒（解析失败返回 0，调用方按「时间未知」处理） */
fun parseIsoMs(iso: String): Long =
    runCatching { java.time.Instant.parse(iso).toEpochMilli() }.getOrDefault(0L)

/**
 * 由「原始字段 + 派生规则」构造 [Notification]。
 *
 * 统一入口的意义：网络解析与本地归档回读（`ArchivedThread.toNotification`）
 * 走同一条派生规则，不会出现「归档回来的行没有图标/胶囊色」这种两套逻辑。
 */
fun notificationOf(
    id: String,
    unread: Boolean,
    reason: String,
    subjectType: String,
    title: String,
    url: String,
    latestCommentUrl: String?,
    repoFullName: String,
    updatedAtMs: Long,
    updatedAt: String = "",
): Notification {
    val tm = TYPE_META[subjectType] ?: FALLBACK_TYPE
    val rm = REASON_META[reason] ?: FALLBACK_REASON
    return Notification(
        id = id,
        unread = unread,
        reason = reason,
        subjectType = subjectType,
        // 「无标题」是**显示**文案，交给渲染层按界面语言取（模型层不持中文兜底）。
        title = title,
        url = url,
        latestCommentUrl = latestCommentUrl,
        repoFullName = repoFullName,
        updatedAt = updatedAt,
        updatedAtMs = updatedAtMs,
        kind = tm.kind,
        iconKey = tm.icon,
        tintKey = tm.tint,
        reasonKind = rm.kind,
        reasonColorKey = rm.color,
        reasonHighSignal = rm.highSignal,
        owner = repoFullName.substringBefore('/'),
        repo = repoFullName.substringAfter('/', ""),
        targetNumber = extractNumber(url),
        targetSha = extractSha(url),
    )
}

/** 解析 `GET /notifications` 返回的 JSON 数组 */
fun parseNotifications(json: String): List<Notification> = runCatching {
    val arr = org.json.JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val subject = o.optJSONObject("subject") ?: JSONObject()
        val updatedAt = o.optNonNullString("updated_at")
        notificationOf(
            id = o.optNonNullString("id"),
            unread = o.optBoolean("unread"),
            reason = o.optNonNullString("reason", "subscribed"),
            subjectType = subject.optNonNullString("type", "Issue"),
            title = subject.optNonNullString("title"),
            url = subject.optNonNullString("url"),
            // JSON null 由 optNonNullString 归一成空串（不再需要比较字面量 "null"）
            latestCommentUrl = subject.optNonNullString("latest_comment_url")
                .takeIf { it.isNotBlank() },
            repoFullName = o.optJSONObject("repository")?.optNonNullString("full_name").orEmpty(),
            updatedAtMs = parseIsoMs(updatedAt),
            updatedAt = updatedAt,
        )
    }
}.getOrDefault(emptyList())

/**
 * 首屏列表的查询串（**唯一真源**）。
 *
 * 预加载器与页面必须用同一份串拼键：少一个 `&all=true` 就会导致
 * 预取写的键与页面读的键不一致、缓存永不命中（仓库页的 README 键已经踩过一次）。
 */
fun notifListPath(participating: Boolean = false, before: String? = null): String = buildString {
    append("/notifications?per_page=50&all=true")
    if (participating) append("&participating=true")
    if (before != null) append("&before=").append(java.net.URLEncoder.encode(before, "UTF-8"))
}
