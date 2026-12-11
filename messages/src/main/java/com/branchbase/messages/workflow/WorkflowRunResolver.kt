package com.branchbase.messages.workflow

import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageHttp
import com.branchbase.messages.MessageSession
import com.branchbase.messages.model.CheckSuiteHint
import com.branchbase.messages.model.parseRunCandidates
import com.branchbase.messages.model.pickRunId
import com.branchbase.messages.source.requestWithRenew
import java.net.URLEncoder

/**
 * 工作流通知 → 具体 run 的解析（规格 `docs/specs/messages-module-design.md` §1「`resolveWorkflowRunId`」→ `messages/workflow/`）。
 *
 * ## 为什么只能去 run 列表里配对
 *
 * GitHub **不在通知里给 run id**（CheckSuite 的 `subject.url` 常常就是 `null`，给了也只是 check 域的编号），
 * 能用的只有标题里的「工作流名 + 分支（+ attempt / 结论）」。所以点一条工作流通知时要发一次
 * `GET /repos/{o}/{r}/actions/runs?branch=…&per_page=50`，拿 [pickRunId] 配对；
 * **配对不上就返回 `null`**，调用方退回工作流列表 —— 绝不猜一个编号去开一个无关的 run
 * （1.0.29 修过「把 check id 当 run id」的那次 bug）。判据与纯函数都在 `model/NotificationTarget.kt`，
 * 这里只负责取数、401 自愈与一行日志。
 *
 * ## 边界
 *
 * - 不进缓存：这一路原先就没有缓存键，不为它新造一个（键与落库口径本单一个字不改）；
 * - 401 → 按账号单飞续期 → 重试一次（与主列表同一份实现）；
 * - 页面侧的状态机（点击后先本地标已读、解析不出来时提示并落到工作流列表）留在页面。
 */
class WorkflowRunResolver(
    private val http: MessageHttp,
    private val session: MessageSession,
    private val env: MessageEnv,
) {

    /**
     * @param notifUpdatedAtMs 通知的 `updated_at`：run 的 `updated_at` 就是它结束、通知发出的那一刻，
     *   用「时间最近」在同名同分支的多次运行里收口；传 0 表示不知道时间（只凭名字 + 分支硬筛）。
     * @return 配对上的 run id；取不到 / 配对不上都是 `null`。
     */
    suspend fun resolve(owner: String, repo: String, hint: CheckSuiteHint, notifUpdatedAtMs: Long): Long? {
        if (session.host.isBlank() || session.token.isBlank()) {
            env.log("run 解析 ▸ $owner/$repo ▸ 没取到（凭据不全，不发请求）")
            return null
        }
        val branch = runCatching { URLEncoder.encode(hint.branch, "UTF-8") }.getOrNull() ?: return null
        val path = "/repos/$owner/$repo/actions/runs?branch=$branch&per_page=50"
        val out = runCatching {
            val (result, retried) = requestWithRenew(session) { http.get(path) }
            val json = result.body?.takeIf { it.isNotBlank() }
            if (json == null) {
                env.log("run 解析 ▸ $path ▸ 没取到" + (result.status?.let { "｜HTTP $it" } ?: ""))
                return@runCatching null
            }
            val runId = pickRunId(parseRunCandidates(json), hint, notifUpdatedAtMs)
            env.log(
                "run 解析 ▸ $path ▸ " +
                    (if (retried) "401 → 单飞续期 → 重试成功" else "回源成功") +
                    (result.status?.let { "｜HTTP $it" } ?: "") +
                    (if (runId != null) "｜配对上 run $runId" else "｜配对不上，退回工作流列表"),
            )
            runId
        }.getOrElse { e ->
            env.log("run 解析 ▸ $path ▸ 取数异常：${e.message}")
            null
        }
        return out
    }
}
