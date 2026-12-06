package com.branchbase.ui.search

import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseText
import com.branchbase.browse.BrowseTextKey
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 搜索纯逻辑的**模块侧**钉子（versionCode 445）。
 *
 * `:app` 的 `SearchQueryTest` / `SearchPagingTest` 从壳一侧钉同一批条件（断言资源 ID，
 * 走 `friendlySearchError` 薄封装）；这里钉模块自己的口径 —— **条件 → key**
 * （模块不碰 `R`，所以断言 key 与参数）。
 *
 * B6c（versionCode 459）起结果计数两条与「加载更多」进度转成**独占键**（字符串在模块自己的
 * `res` 里），断言跟着改成 [BrowseOwnedKey]。
 */
class SearchQueryTextTest {

    @Test
    fun `限流与 403_429 走限流提示`() {
        // 认码只认 `HTTP_<status>` 形状（`HTTP 403 Forbidden` 中间有空格，认不出状态码 → 落 RAW）
        assertEquals(BrowseTextKey.SEARCH_ERROR_RATE_LIMITED, searchErrorText("ERROR:HTTP_403:Forbidden").key)
        assertEquals(BrowseTextKey.SEARCH_ERROR_RATE_LIMITED, searchErrorText("ERROR:HTTP_429: rate limit").key)
        assertEquals(
            BrowseTextKey.SEARCH_ERROR_RATE_LIMITED,
            searchErrorText("API rate limit exceeded for user").key,
        )
    }

    @Test
    fun `搜索结果上限单独判_不与语法错误混`() {
        val raw = "ERROR:HTTP 422 Unprocessable Entity: Only the first 1000 search results are available"
        assertTrue(searchResultCapReached(raw))
        assertEquals(BrowseTextKey.SEARCH_ERROR_CAP_REACHED, searchErrorText(raw).key)
        assertFalse(searchResultCapReached("ERROR:HTTP 422 Unprocessable Entity: Validation Failed"))
        assertFalse(searchResultCapReached(null))
    }

    @Test
    fun `422 与 Validation Failed 走语法错误`() {
        assertEquals(BrowseTextKey.SEARCH_ERROR_VALIDATION, searchErrorText("ERROR:HTTP_422").key)
        assertEquals(
            BrowseTextKey.SEARCH_ERROR_VALIDATION,
            searchErrorText("""ERROR:HTTP 422 Unprocessable Entity: {"message":"Validation Failed"}""").key,
        )
    }

    @Test
    fun `401 与 Bad credentials 走未登录`() {
        assertEquals(BrowseTextKey.SEARCH_ERROR_UNAUTHORIZED, searchErrorText("ERROR:HTTP_401").key)
        assertEquals(
            BrowseTextKey.SEARCH_ERROR_UNAUTHORIZED,
            searchErrorText("ERROR:HTTP 401 Unauthorized: Bad credentials").key,
        )
    }

    @Test
    fun `空串走无响应_其余带原文`() {
        assertEquals(BrowseTextKey.SEARCH_ERROR_NO_RESPONSE, searchErrorText(null).key)
        assertEquals(BrowseTextKey.SEARCH_ERROR_NO_RESPONSE, searchErrorText("   ").key)
        val raw = searchErrorText("ERROR:boom")
        assertEquals(BrowseTextKey.SEARCH_ERROR_RAW, raw.key)
        assertEquals(listOf("ERROR:boom"), raw.args)
    }

    @Test
    fun `结果计数两种形态与嵌套单位`() {
        val unit = BrowseText(BrowseOwnedKey.LABEL_CODE_RESULTS)
        val all = searchResultCountText(total = 12, shown = 12, unit = unit)
        assertEquals(BrowseOwnedKey.RESULT_COUNT_ALL, all.key)
        assertEquals(listOf(12L, unit), all.args)

        val partial = searchResultCountText(total = 1200, shown = 30, unit = unit)
        assertEquals(BrowseOwnedKey.RESULT_COUNT_PARTIAL, partial.key)
        assertEquals(listOf(30, 1200L, unit), partial.args)
    }

    @Test
    fun `加载更多文案带进度`() {
        val more = searchLoadMoreText(shown = 30, total = 1200)
        assertEquals(BrowseOwnedKey.SEARCH_LOAD_MORE_PROGRESS, more.key)
        assertEquals(2, more.args.size)
        assertEquals(30, more.args[0] as Int)
        assertEquals(1200L, more.args[1] as Long)
    }

    @Test
    fun `PR 合并判定不吃 JSON null`() {
        assertTrue(isPullMerged(JSONObject("""{"merged_at":"2026-01-01T00:00:00Z"}""")))
        assertFalse("JSON null 不能算已合并（org.json 会把它折成字符串 \"null\"）", isPullMerged(JSONObject("""{"merged_at":null}""")))
        assertFalse(isPullMerged(JSONObject("""{"url":"x"}""")))
        assertFalse(isPullMerged(null))
    }

    @Test
    fun `查询串带语言与类型限定_缓存键带账号`() {
        val q = buildSearchQuery(
            query = "  retrofit ",
            type = SearchType.ISSUES,
            language = "Kotlin",
            advanced = mapOf("stars" to ">100"),
            advancedFilters = listOf("stars" to "stars:"),
        )
        assertEquals("retrofit language:Kotlin stars:>100 type:issue", q)
        // 缓存键带账号与生效查询串（语言 / 筛选任一变化就换一条键）
        // 键里放的是「生效查询串」（含类型限定符），不是用户敲的原文
        val key = searchCacheKey(SearchType.ISSUES, "retrofit", "Kotlin", emptyMap(), emptyList(), "best", "me")
        assertEquals("search:me:issues|retrofit language:Kotlin type:issue", key)
        // 只有仓库类型带排序键
        val repoKey = searchCacheKey(SearchType.REPOS, "retrofit", null, emptyMap(), emptyList(), "stars", "me")
        assertEquals("search:me:repos|retrofit|stars", repoKey)
    }
}
