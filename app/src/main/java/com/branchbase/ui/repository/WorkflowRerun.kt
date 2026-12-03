package com.branchbase.ui.repository

import com.branchbase.core.RustBridge

/**
 * 工作流「重新运行」的端点选择与调用。
 *
 * 旧实现把「重跑」当成「手动触发」送进了 dispatch 表单（`POST /actions/workflows/{id}/dispatches`），
 * 而且路由顺序让这个表单根本弹不出来（run 详情页仍压在最上面）—— 结果是**点了没反应**。
 * 重跑的正确入口是运行级的两个端点：
 *
 * | 运行结论 | 端点 | 语义 |
 * |---|---|---|
 * | `failure` | `POST /actions/runs/{id}/rerun-failed-jobs` | 只重跑失败的任务（成功的任务保留） |
 * | 其余（`cancelled` / `timed_out` / …） | `POST /actions/runs/{id}/rerun` | 整条运行重跑 |
 *
 * 两个端点都返回 204（空体）。成功与失败都从 [RustBridge.postJson] 的原文判断：
 * `null` / 非 `ERROR:` = 成功；`ERROR:` 前缀 = 失败原因。
 */
internal fun rerunPath(runId: Long, conclusion: String?): String {
    val tail = if (conclusion?.trim()?.lowercase() == "failure") "/rerun-failed-jobs" else "/rerun"
    return "/actions/runs/$runId$tail"
}

internal fun rerunApiPath(owner: String, repo: String, runId: Long, conclusion: String?): String =
    "/repos/$owner/$repo${rerunPath(runId, conclusion)}"

/**
 * 触发一次重跑；返回 `null` = 已受理，否则是给用户看的原因。
 *
 * 失败原因**保留原文**（含 HTTP 码），展示层再用
 * [com.branchbase.core.engineErrorText] 归一成当前界面语言。
 */
internal suspend fun rerunWorkflowRun(
    host: String,
    token: String,
    owner: String,
    repo: String,
    runId: Long,
    conclusion: String?,
): String? = runCatching {
    RustBridge.postJson(host, token, rerunApiPath(owner, repo, runId, conclusion), "")
}.fold(
    onSuccess = { raw ->
        if (raw == null || !raw.startsWith("ERROR:")) null else raw.removePrefix("ERROR:").trim()
    },
    onFailure = { error -> error.message ?: error.javaClass.simpleName },
)
