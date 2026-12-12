package com.branchbase.messages.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 轨道「搜索源」列表取数解析的钉子（`parseSearchItems`，纯函数）。
 *
 * 钉三件容易出错的事：
 * 1. **id 不与通知 thread id 撞**（搜索结果的 `id` 是 issue/PR 的全局 id，不同域）；
 * 2. **PR 与 Issue 靠 `pull_request` 字段区分** —— 判错的话点一行会跳到另一个页面；
 * 3. **按 `updated_at` 倒序**（搜索端口不带 `sort`，默认是「最佳匹配」）。
 */
class NotifSearchItemsTest {

    private fun item(
        id: Long,
        number: Long,
        title: String,
        updatedAt: String,
        pr: Boolean,
        repoUrl: String = "https://api.github.com/repos/o/r",
    ): String = buildString {
        append("""{"id":$id,"number":$number,"title":"$title","updated_at":"$updatedAt","repository_url":"$repoUrl"""")
        if (pr) append(""","pull_request":{"url":"$repoUrl/pulls/$number"}""")
        append("}")
    }

    @Test
    fun `PR 与 Issue 按 pull_request 字段区分`() {
        val rows = parseSearchItems("""{"total_count":2,"items":[${item(1, 11, "pr", "2026-12-01T00:00:00Z", pr = true)},${item(2, 22, "issue", "2026-12-02T00:00:00Z", pr = false)}]}""")
        assertEquals(2, rows.size)
        val pr = rows.first { it.title == "pr" }
        val issue = rows.first { it.title == "issue" }
        assertEquals("PullRequest", pr.subjectType)
        assertEquals("Issue", issue.subjectType)
        assertEquals(11L, pr.targetNumber)
        assertEquals(22L, issue.targetNumber)
        assertEquals("o/r", pr.repoFullName)
        assertEquals("o", pr.owner)
        assertEquals("r", pr.repo)
        // 跳转目标与通知同一条路
        assertTrue(resolveTarget(pr) is NotifTarget.Pull)
        assertTrue(resolveTarget(issue) is NotifTarget.Issue)
    }

    @Test
    fun `id 带 search 前缀且不会落进未读`() {
        val n = parseSearchItems("""{"items":[${item(7, 3, "t", "2026-12-01T00:00:00Z", pr = true)}]}""").single()
        assertEquals("search:7", n.id)
        assertFalse(n.unread)
        assertTrue(n.issueLike)
    }

    @Test
    fun `按更新时间倒序`() {
        val rows = parseSearchItems(
            """{"items":[${item(1, 1, "old", "2026-01-01T00:00:00Z", pr = true)},${item(2, 2, "new", "2026-12-01T00:00:00Z", pr = true)},${item(3, 3, "mid", "2026-06-01T00:00:00Z", pr = false)}]}""",
        )
        assertEquals(listOf("new", "mid", "old"), rows.map { it.title })
    }

    @Test
    fun `缺仓库名或编号的条目丢掉`() {
        val rows = parseSearchItems(
            """{"items":[${item(1, 0, "no number", "2026-12-01T00:00:00Z", pr = true)},${item(2, 5, "no repo", "2026-12-01T00:00:00Z", pr = true, repoUrl = "https://api.github.com/repos/o")},${item(3, 6, "ok", "2026-12-01T00:00:00Z", pr = true)}]}""",
        )
        assertEquals(listOf("ok"), rows.map { it.title })
    }

    @Test
    fun `坏输入返回空列表`() {
        assertTrue(parseSearchItems("不是 JSON").isEmpty())
        assertTrue(parseSearchItems("""{"total_count":0}""").isEmpty())
        assertTrue(parseSearchItems("""{"items":[]}""").isEmpty())
    }
}
