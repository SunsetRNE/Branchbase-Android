package com.branchbase.messages.review

import com.branchbase.core.optNonNullString
import com.branchbase.messages.model.parseIsoMs
import org.json.JSONArray
import org.json.JSONObject

/**
 * 「这条通知对应的 PR，现在到底卡在谁那儿」—— **P1 纯逻辑层**（不接 UI、不发请求）。
 *
 * ## 为什么需要它
 *
 * 通知自带的信息只够回答「GitHub 记过一次审查请求」，回答不了「现在还等我吗」：
 * 已读 ≠ 已审（点开看一眼也算读），请求过 ≠ 还在等（PR 可能已合并 / 已关闭 / 我早审完了）。
 * 于是「待我审批」在旧模型里只能近似（`reason == review_requested`），
 * 而用户实际要面对的状态远不止一种：「首次待审」「我打回了」「我批准后作者又推了提交（审批过期）」
 * 「草稿」「已合并 / 已关闭」「CI 红 / 绿」……
 *
 * ## 为什么不是一个大枚举
 *
 * 那些状态不是一个维度的值：**生命周期**、**CI**、**我的评审**、**整体结论** 是四条独立轴，
 * 而「待我审批」是四条轴算出来的**结论**。硬塞进一个枚举会得到 4×3×5 个互斥分支，
 * 且判不清（谁打回的？我批过没有？CI 算不算审批？）。所以这里：
 *
 * - 四条轴各自成字段（[NotifPrMeta]）；
 * - 只派生**一个**「我的下一步」（[NotifReviewStage]），带明确优先级；
 * - CI 不参与派生，它是并列信息（排序与角标用）。
 *
 * ## 数据来自哪儿
 *
 * 一条 GraphQL 批量查询（[prMetaQuery]），每个 PR 约 2 点：节点本身 + `commits(last:1)`。
 * 不在这里发请求：P1 只保证「判定规则可单测、可回滚」，取数与缓存留到接线那一版。
 */

/** 一条待富化的 PR：由通知行派生（owner/repo/编号都在 `Notification` 里）。 */
data class NotifPrRef(
    /** 对应的通知 thread id：回填时用它把 meta 挂回列表行。折叠行取代表那条。 */
    val threadId: String,
    val owner: String,
    val repo: String,
    val number: Long,
)

/** 标签（只留展示需要的两样：名字与颜色）。 */
data class NotifPrLabel(val name: String, val colorHex: String)

/**
 * CI 状态（`statusCheckRollup.state` 的归一化）。
 *
 * `ERROR` 归到 [FAILURE]（对「要不要现在审」来说两者一样：得先让人修），
 * `EXPECTED` 归到 [PENDING]（检查还没开始跑，不是失败）。
 */
enum class NotifCiState { SUCCESS, FAILURE, PENDING, NONE }

/** 我的最后一次评审（`viewerLatestReview.state`）。 */
enum class NotifMyReview { NONE, PENDING, COMMENTED, APPROVED, CHANGES_REQUESTED, DISMISSED }

/**
 * 派生结论：**我**的下一步。
 *
 * 顺序即语义，判据见 [stageOf]。注意它刻意不包含「整体审批通过」——
 * 那是 [NotifPrMeta.reviewDecision]，别人的结论，不该混进「我要做什么」。
 */
enum class NotifReviewStage {
    /** 富化还没回来 / 拿不到（GHE 无 GraphQL、限流、PR 已删）。**绝不等同于「没有待办」**。 */
    UNKNOWN,

    /** 已合并 / 已关闭：整条移出待办。 */
    CLOSED,

    /** 草稿：等作者，不在等我。 */
    DRAFT,

    /** 首次待我审批（我被请求 review，且我还没提交过评审）。 */
    WAITING_ME,

    /** 等我复审：我打回 / 我批准之后，作者又推了新提交（我的结论已过期）。 */
    WAITING_ME_AGAIN,

    /** 我已打回，作者还没改：在等别人。 */
    AWAITING_AUTHOR,

    /** 我已批准，且之后没有新提交：等合并 / 等别人。 */
    APPROVED_BY_ME,
}

/** 这条 PR 现在是不是「需要我动手」。 */
val NotifReviewStage.waitingOnMe: Boolean
    get() = this == NotifReviewStage.WAITING_ME || this == NotifReviewStage.WAITING_ME_AGAIN

/**
 * 一条 PR 的富化结果。
 *
 * [myReviewAtMs] / [lastCommitAtMs] 用毫秒（`0` = 未知），因为「审批是否过期」是**比大小**，
 * 不是展示 —— 字符串比较在跨时区时会错。
 */
data class NotifPrMeta(
    val threadId: String,
    /** `OPEN` / `MERGED` / `CLOSED`（GraphQL `PullRequestState`）。 */
    val state: String,
    val isDraft: Boolean,
    val ci: NotifCiState,
    val myReview: NotifMyReview,
    val myReviewAtMs: Long,
    val lastCommitAtMs: Long,
    /** GraphQL `reviewDecision`：`APPROVED` / `CHANGES_REQUESTED` / `REVIEW_REQUIRED` / null。 */
    val reviewDecision: String?,
    /** 我被列在 `reviewRequests` 里（还没审时它是「请求」；审完会被移除）。 */
    val requestedOfMe: Boolean,
    val labels: List<NotifPrLabel>,
    val milestone: String?,
    val fetchedAtMs: Long,
) {
    /**
     * 我提交评审之后，作者是否又推了提交 —— 即「我的结论可能已经过期」。
     *
     * 留 1 秒余量：GitHub 的 `submittedAt` 与 `committedDate` 都是秒级 ISO，
     * 同一次操作里两个时间戳可能相等甚至倒挂几百毫秒，严格大于会把「刚审完」误判成过期。
     */
    val staleAfterPush: Boolean
        get() = myReviewAtMs > 0 && lastCommitAtMs > myReviewAtMs + 1_000L
}

/**
 * 派生「我的下一步」。**这个顺序就是产品决策**，改动请连同比表更新单测。
 *
 * 0. 没有富化结果 → [NotifReviewStage.UNKNOWN]（不允许当成「没有待办」）
 * 1. 已合并 / 已关闭 → [NotifReviewStage.CLOSED]
 * 2. 草稿 → [NotifReviewStage.DRAFT]（在等作者，别塞进待办）
 * 3. 我打回 + 作者已推新提交 → [NotifReviewStage.WAITING_ME_AGAIN]
 * 4. 我打回 → [NotifReviewStage.AWAITING_AUTHOR]
 * 5. 我批准 + 作者已推新提交 → [NotifReviewStage.WAITING_ME_AGAIN]（审批过期）
 * 6. 我批准 → [NotifReviewStage.APPROVED_BY_ME]
 * 7. 我被请求 review 且我还没有结论 → [NotifReviewStage.WAITING_ME]
 * 8. 其余（仅评论 / 无请求 / 已被驳回的旧审批）→ [NotifReviewStage.UNKNOWN]
 *
 * 为什么 7 排在最后：它是最`弱`的证据（只是「请求过」）。上面任何一条更强的结论成立时，
 * 都不该再显示成「待我审批」。
 */
fun stageOf(meta: NotifPrMeta?): NotifReviewStage {
    if (meta == null) return NotifReviewStage.UNKNOWN
    if (meta.state == "MERGED" || meta.state == "CLOSED") return NotifReviewStage.CLOSED
    if (meta.isDraft) return NotifReviewStage.DRAFT
    return when (meta.myReview) {
        NotifMyReview.CHANGES_REQUESTED ->
            if (meta.staleAfterPush) NotifReviewStage.WAITING_ME_AGAIN else NotifReviewStage.AWAITING_AUTHOR
        NotifMyReview.APPROVED ->
            if (meta.staleAfterPush) NotifReviewStage.WAITING_ME_AGAIN else NotifReviewStage.APPROVED_BY_ME
        else ->
            if (meta.requestedOfMe) NotifReviewStage.WAITING_ME else NotifReviewStage.UNKNOWN
    }
}

/**
 * 一批里最多几个 PR。
 *
 * 20 是**实测余量**下的保守值：每个别名带 4 条 connection（reviewRequests / commits / labels +
 * 主体的 statusCheckRollup），GraphQL 对单次查询的节点预算有限；再多就会在条目多的账号上
 * 撞 `query too costly`。50 行的首屏 = 3 个请求，可接受。
 */
const val PR_META_BATCH_SIZE = 20

/** 把待富化列表切成每批 [size] 个（纯函数，便于单测边界）。 */
fun chunkPrRefs(refs: List<NotifPrRef>, size: Int = PR_META_BATCH_SIZE): List<List<NotifPrRef>> {
    if (size <= 0) return emptyList()
    if (refs.isEmpty()) return emptyList()
    return refs.chunked(size)
}

/** GraphQL 字符串里的转义：owner/repo 只允许安全字符，但别让拼接把整条查询弄坏。 */
private fun String.gql(): String =
    replace("\\", "\\\\").replace("\"", "\\\"")

/**
 * 构造一批 PR 的富化查询（别名 `t0`/`t1`… 与入参顺序一一对应）。
 *
 * 只用单节点 `repository(...).pullRequest(number:)`，不用 `node(id:)`：后者要先知道 PR 的
 * global id，而通知里只有 `owner/repo#number`。
 */
fun prMetaQuery(refs: List<NotifPrRef>): String {
    val body = refs.mapIndexed { i, r ->
        """
        t$i: repository(owner: "${r.owner.gql()}", name: "${r.repo.gql()}") {
          pullRequest(number: ${r.number}) {
            state
            isDraft
            reviewDecision
            statusCheckRollup { state }
            viewerLatestReview { state submittedAt }
            reviewRequests(first: 20) { nodes { requestedReviewer { ... on User { login } } } }
            commits(last: 1) { nodes { commit { committedDate } } }
            labels(first: 20) { nodes { name color } }
            milestone { title }
          }
        }
        """.trimIndent()
    }.joinToString("\n")
    return "query {\n$body\n}"
}

/**
 * 解析富化响应（入参是**完整响应**，内部取 `data`）。
 *
 * 返回 `threadId → meta`；**缺失的条目不出现在结果里**（= 未知），调用方据此保持 `UNKNOWN`，
 * 不要补一个「什么都没有」的默认 meta —— 那会把「没拿到」显示成「没有待办」。
 */
fun parsePrMeta(responseJson: String, refs: List<NotifPrRef>, nowMs: Long = 0L): Map<String, NotifPrMeta> {
    val root = runCatching { JSONObject(responseJson) }.getOrNull() ?: return emptyMap()
    // 壳的 GraphQL 端口返回的已经是 `data` 部分；单测夹具用的是完整响应 —— 两种都认，
    // 免得「解析器在真机上永远拿不到」这种只有联调才会发现的错。
    val data = root.optJSONObject("data") ?: root
    val out = LinkedHashMap<String, NotifPrMeta>()
    refs.forEachIndexed { i, ref ->
        val pr = data.optJSONObject("t$i")
            ?.optJSONObject("repository")
            ?.optJSONObject("pullRequest")
            ?: return@forEachIndexed
        out[ref.threadId] = NotifPrMeta(
            threadId = ref.threadId,
            state = pr.optNonNullString("state", ""),
            isDraft = pr.optBoolean("isDraft", false),
            ci = ciStateOf(pr.optJSONObject("statusCheckRollup")?.optNonNullString("state")),
            myReview = myReviewOf(pr.optJSONObject("viewerLatestReview")?.optNonNullString("state")),
            myReviewAtMs = parseIsoMs(pr.optJSONObject("viewerLatestReview")?.optNonNullString("submittedAt").orEmpty()),
            lastCommitAtMs = parseIsoMs(
                pr.optJSONObject("commits")
                    ?.optJSONArray("nodes")
                    ?.optJSONObject(0)
                    ?.optJSONObject("commit")
                    ?.optNonNullString("committedDate")
                    .orEmpty(),
            ),
            reviewDecision = pr.optNonNullString("reviewDecision").takeIf { it.isNotBlank() },
            requestedOfMe = requestedReviewersOfMe(pr.optJSONObject("reviewRequests")),
            labels = labelsOf(pr.optJSONObject("labels")?.optJSONArray("nodes")),
            milestone = pr.optJSONObject("milestone")?.optNonNullString("title")?.takeIf { it.isNotBlank() },
            fetchedAtMs = nowMs,
        )
    }
    return out
}

/**
 * 一次「未解决讨论」扫描的结果。
 *
 * [truncated] = 该 PR 的 reviewThreads 超过一页（`hasNextPage`）：这时 [unresolved] 是**首页内的**
 * 未解决数，是个下界 —— UI 显示「未解决 3+」而不是「未解决 3」，别把下界说成确数。
 */
data class NotifThreadScan(val unresolved: Int, val truncated: Boolean, val fetchedAtMs: Long)

/**
 * 一页 reviewThreads 的上限。
 *
 * 取 50 而不是 100：`reviewThreads` 的每个 thread 节点都算点数，100 × 10 个 PR 在
 * 大 PR 上会明显吃配额；50 已能覆盖绝大多数 PR（超过的标 `truncated`，不影响「有没有」这个结论）。
 */
const val PR_THREAD_PAGE = 50

/** 每批扫几个 PR。比评审那条（20）更小：这里的每条 connection 是 50 个节点。 */
const val PR_THREAD_BATCH_SIZE = 10

/** 把待扫描列表切成每批 [size] 个。 */
fun chunkThreadRefs(refs: List<NotifPrRef>, size: Int = PR_THREAD_BATCH_SIZE): List<List<NotifPrRef>> =
    if (size <= 0) emptyList() else refs.chunked(size)

/** 构造一批「未解决讨论」扫描查询（只取 `isResolved` 与是否有下一页，不取正文）。 */
fun prThreadsQuery(refs: List<NotifPrRef>): String {
    val body = refs.mapIndexed { i, r ->
        """
        t$i: repository(owner: "${r.owner.gql()}", name: "${r.repo.gql()}") {
          pullRequest(number: ${r.number}) {
            reviewThreads(first: $PR_THREAD_PAGE) {
              pageInfo { hasNextPage }
              nodes { isResolved }
            }
          }
        }
        """.trimIndent()
    }.joinToString("\n")
    return "query {\n$body\n}"
}

/**
 * 解析扫描响应；缺失的 PR 不出现在结果里（= 未知，不是 0 —— 「没扫到」与「没有未解决」不是一回事）。
 */
fun parseThreadScans(
    responseJson: String,
    refs: List<NotifPrRef>,
    nowMs: Long = 0L,
): Map<String, NotifThreadScan> {
    val root = runCatching { JSONObject(responseJson) }.getOrNull() ?: return emptyMap()
    val data = root.optJSONObject("data") ?: root
    val out = LinkedHashMap<String, NotifThreadScan>()
    refs.forEachIndexed { i, ref ->
        val conn = data.optJSONObject("t$i")
            ?.optJSONObject("repository")
            ?.optJSONObject("pullRequest")
            ?.optJSONObject("reviewThreads")
            ?: return@forEachIndexed
        val nodes = conn.optJSONArray("nodes") ?: return@forEachIndexed
        var unresolved = 0
        for (k in 0 until nodes.length()) {
            val o = nodes.optJSONObject(k) ?: continue
            if (!o.optBoolean("isResolved", true)) unresolved++
        }
        out[ref.threadId] = NotifThreadScan(
            unresolved = unresolved,
            truncated = conn.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) == true,
            fetchedAtMs = nowMs,
        )
    }
    return out
}

private fun ciStateOf(raw: String?): NotifCiState = when (raw?.uppercase()) {
    "SUCCESS" -> NotifCiState.SUCCESS
    "FAILURE", "ERROR" -> NotifCiState.FAILURE
    "PENDING", "EXPECTED" -> NotifCiState.PENDING
    else -> NotifCiState.NONE
}

private fun myReviewOf(raw: String?): NotifMyReview = when (raw?.uppercase()) {
    "PENDING" -> NotifMyReview.PENDING
    "COMMENTED" -> NotifMyReview.COMMENTED
    "APPROVED" -> NotifMyReview.APPROVED
    "CHANGES_REQUESTED" -> NotifMyReview.CHANGES_REQUESTED
    "DISMISSED" -> NotifMyReview.DISMISSED
    else -> NotifMyReview.NONE
}

/**
 * `reviewRequests` 里有没有一个「人」——`requestedReviewer` 可能是 User **或 Team**，
 * 团队那种拿不到 login（[requestedReviewer] 上取 login 为空），按「不于我」处理更保守：
 * 宁可漏一个团队请求，也不把每条团队请求都算成「等我」。
 */
private fun requestedReviewersOfMe(requests: JSONObject?): Boolean {
    val nodes = requests?.optJSONArray("nodes") ?: return false
    for (i in 0 until nodes.length()) {
        val reviewer = nodes.optJSONObject(i)?.optJSONObject("requestedReviewer") ?: continue
        if (reviewer.optNonNullString("login").isNotBlank()) return true
    }
    return false
}

private fun labelsOf(nodes: JSONArray?): List<NotifPrLabel> {
    if (nodes == null) return emptyList()
    return (0 until nodes.length()).mapNotNull { i ->
        val o = nodes.optJSONObject(i) ?: return@mapNotNull null
        val name = o.optNonNullString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        NotifPrLabel(name = name, colorHex = o.optNonNullString("color"))
    }
}

/**
 * 富化结果的**三态计数**（P2 的 chip 与空态都要用它，所以先在这里定好口径）。
 *
 * @param values 当前这一屏每条通知的富化结果（`null` = 该条还没拿到）
 *
 * 为什么必须三态：富化是异步的，`0` 必须能区分「确实没有」和「还没核对完」。
 * 直接给 [known] / [total] 而不给一个 `count`，就是为了让 UI 无法「顺手显示 0」。
 */
data class ReviewStageCounts(
    val known: Int,
    val total: Int,
    val byStage: Map<NotifReviewStage, Int>,
) {
    /** 全部核对完（此时数字才可信）。 */
    val complete: Boolean get() = known == total && total > 0
}

fun reviewStageCounts(values: List<NotifPrMeta?>): ReviewStageCounts {
    val knownMetas = values.filterNotNull()
    return ReviewStageCounts(
        known = knownMetas.size,
        total = values.size,
        byStage = knownMetas.map { stageOf(it) }.groupingBy { it }.eachCount(),
    )
}
