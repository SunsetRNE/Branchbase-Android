package com.branchbase.ui.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 议题列表解析的钉子：筛选引入的两种形状（REST 数组 / 搜索的 `items`）与三个新解析器。
 *
 * `parseIssues` 原来只认数组；「Active」与「无标签」两种筛选走 `GET /search/issues`，
 * 条目包在 `{total_count, items}` 里 —— 解析器不认就整页空白，而接口本身是成功的。
 */
class IssueListParseTest {

    @Test
    fun `议题列表认数组与搜索的 items 两种形状_并过滤 PR`() {
        val rest = """
            [{"number":1,"title":"a","state":"open","user":{"login":"octo"},"created_at":"2026-12-01T00:00:00Z"},
             {"number":2,"title":"pr","state":"open","user":{"login":"octo"},"created_at":"2026-12-01T00:00:00Z","pull_request":{"url":"x"}}]
        """.trimIndent()
        val fromRest = parseIssues(rest)
        assertEquals(1, fromRest.size)
        assertEquals(1L, fromRest[0].number)

        val search = """
            {"total_count":2,"incomplete_results":false,
             "items":[{"number":3,"title":"c","state":"closed","user":{"login":"hubot"},"created_at":"2026-12-02T00:00:00Z"},
                      {"number":4,"title":"pr","state":"open","user":{"login":"hubot"},"created_at":"2026-12-02T00:00:00Z","pull_request":{"url":"x"}}]}
        """.trimIndent()
        val fromSearch = parseIssues(search)
        assertEquals(1, fromSearch.size)
        assertEquals(3L, fromSearch[0].number)
        assertEquals("hubot", fromSearch[0].author)
    }

    @Test
    fun `议题带标签与作者头像_缺字段时为空`() {
        val json = """
            [{"number":5,"title":"t","state":"open","created_at":"2026-12-01T00:00:00Z",
              "user":{"login":"octo","avatar_url":"https://x/a.png"},
              "labels":[{"name":"bug","color":"d73a4a"},{"name":"wip"},{"name":"x","color":null}]}]
        """.trimIndent()
        val item = parseIssues(json).single()
        assertEquals("https://x/a.png", item.authorAvatar)
        assertEquals(listOf("bug", "wip", "x"), item.labels.map { it.name })
        assertEquals("d73a4a", item.labels[0].colorHex)
        // 缺颜色 / 颜色为 null 都落到同一个中性灰
        assertEquals("6A6D7C", item.labels[1].colorHex)
        assertEquals("6A6D7C", item.labels[2].colorHex)

        val bare = parseIssues("""[{"number":6,"title":"t","state":"open","created_at":"x","user":null}]""").single()
        assertEquals("", bare.author)
        assertNull(bare.authorAvatar)
        assertTrue(bare.labels.isEmpty())
    }

    @Test
    fun `仓库标签按名字排序_缺名字的丢掉`() {
        val json = """
            [{"name":"wip","color":"ffffff","description":null},
             {"name":"Bug","color":"d73a4a","description":"Something isn't working"},
             {"color":"000000","description":"no name"},
             {"name":"  ","color":"000000"}]
        """.trimIndent()
        val labels = parseRepoLabels(json)
        assertEquals(listOf("Bug", "wip"), labels.map { it.name })
        assertEquals("Something isn't working", labels[0].description)
        assertEquals("", labels[1].description)
        assertEquals("d73a4a", labels[0].chip.colorHex)
    }

    @Test
    fun `计数解析 total_count_不是搜索响应时为 null`() {
        assertEquals(3, parseIssueCount("""{"total_count":3,"incomplete_results":false,"items":[]}"""))
        assertEquals(0, parseIssueCount("""{"total_count":0,"items":[]}"""))
        assertNull(parseIssueCount("ERROR:HTTP 403"))
        assertNull(parseIssueCount("""{"message":"Validation Failed"}"""))
        assertNull(parseIssueCount("[]"))
    }

    @Test
    fun `坏输入不抛异常`() {
        assertTrue(parseIssues("not json").isEmpty())
        assertTrue(parseIssues("").isEmpty())
        assertTrue(parseRepoLabels("ERROR:HTTP 404").isEmpty())
    }
}
