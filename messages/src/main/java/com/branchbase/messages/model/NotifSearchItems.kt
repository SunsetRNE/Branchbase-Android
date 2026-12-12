package com.branchbase.messages.model

import com.branchbase.core.optNonNullString
import org.json.JSONObject

/**
 * `GET /search/issues` 的结果 → 轨道上「搜索源」列表（过往 PR / 过往历史 Issue）的行。
 *
 * ## 为什么转成 [Notification] 而不是另立一种行模型
 *
 * 轨道上另一套数据源（本地归档）已经这么做了（`ArchivedThread.toNotification`）：同一套派生规则
 * （图标 / 语义色 / 编号抽取 / 跳转目标），页面也只需要一种行。搜索结果里**没有**通知的概念，
 * 所以未读 = false、reason = `manual`（不挂原因标签）；行上只有「打开」，也不参与收件箱的已读 / 完成。
 *
 * ## 两个必须守住的点
 *
 * 1. **id 不能与通知 thread id 撞**：搜索结果的 `id` 是 issue/PR 的全局 id（与 thread id 不同域），
 *    这里加 `search:` 前缀；行 key 也因此不会和收件箱里的行在同一个列表里冲突。
 * 2. **排序**：搜索端口只带查询串（不带 `sort`），默认是「最佳匹配」而不是时间。这里按
 *    `updated_at` 倒序重排 —— 「过往」要的是「最近动过的在前」。
 *
 * 拿不到仓库名或编号的条目直接丢掉：缺了它们就跳不到正确的页面，留着一行点不动的条目更糟。
 */
fun parseSearchItems(json: String): List<Notification> = runCatching {
    val arr = JSONObject(json).optJSONArray("items") ?: return@runCatching emptyList()
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        // `repository_url` = `https://api.github.com/repos/{owner}/{repo}`
        val repoUrl = o.optNonNullString("repository_url")
        val repoFullName = repoUrl.substringAfter("/repos/", "").takeIf { it.count { c -> c == '/' } == 1 }
            ?: return@mapNotNull null
        val number = o.optLong("number", 0L).takeIf { it > 0L } ?: return@mapNotNull null
        val updatedAt = o.optNonNullString("updated_at")
        notificationOf(
            id = "search:${o.optLong("id", number)}",
            unread = false,
            reason = "manual",
            // 搜索结果里带 `pull_request` 对象的才是 PR，其余是 Issue
            subjectType = if (o.optJSONObject("pull_request") != null) "PullRequest" else "Issue",
            title = o.optNonNullString("title"),
            // API 形态的地址（`.../issues/{number}`）：编号与跳转目标都由它派生，与通知同一条路
            url = "$repoUrl/issues/$number",
            latestCommentUrl = null,
            repoFullName = repoFullName,
            updatedAtMs = parseIsoMs(updatedAt),
            updatedAt = updatedAt,
        )
    }.sortedByDescending { it.updatedAtMs }
}.getOrDefault(emptyList())
