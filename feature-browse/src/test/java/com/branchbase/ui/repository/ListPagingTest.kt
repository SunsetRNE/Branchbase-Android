package com.branchbase.ui.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 列表分页的纯逻辑（[pagedPath] / [pageItemCount] / [pageMayHaveNext] / [appendUnique]）。
 *
 * ## 为什么这些必须钉住
 *
 * 「12+ 列表只拉第一页」是 issue #2 P1-5 的核心：每个列表页都自己拼 URL、自己判到底。
 * 三处最容易写错、且只有真机上才看得见的地方：
 *
 * 1. **参数拼接**：`?` vs `&` 拼错就是 404；漏 `per_page` 会让首屏与第 2 页的边界错位；
 * 2. **用过滤后的条数判到底**：`/issues` 会混进 PR，上层过滤后可能一页 0 条，
 *    但服务端明明给了 30 条 —— 据此收掉「加载更多」，真正的 issue 就永远看不到；
 * 3. **追加不去重**：GitHub 分页跨页重复同一项时，列表里会出现重复卡片。
 */
class ListPagingTest {

    @Test
    fun `分页参数按是否已有查询串选分隔符`() {
        // 没有 ? 时用 ?
        assertEquals(
            "/repos/o/r/issues?state=all&per_page=30&page=2",
            pagedPath("/repos/o/r/issues?state=all", 2),
        )
        // 无查询串
        assertEquals("/repos/o/r/releases?per_page=30&page=2", pagedPath("/repos/o/r/releases", 2))
        // 尾随 & 形态（PR 的 base 筛选）也只补参数，不再插 ?
        assertEquals(
            "/repos/o/r/pulls?state=all&base=main&per_page=30&page=3",
            pagedPath("/repos/o/r/pulls?state=all&base=main", 3),
        )
        // 页大小可覆盖（分支 / 贡献者首屏就是 100）
        assertEquals(
            "/repos/o/r/branches?per_page=100&page=2",
            pagedPath("/repos/o/r/branches", 2, perPage = 100),
        )
    }

    @Test
    fun `页码与页大小非法时直接拒绝而不是发出坏请求`() {
        val badPage = runCatching { pagedPath("/x", 0) }.exceptionOrNull()
        assertTrue("page=0 会让服务端按第 1 页返回、无限重复", badPage is IllegalArgumentException)
        val badSize = runCatching { pagedPath("/x", 1, perPage = 0) }.exceptionOrNull()
        assertTrue(badSize is IllegalArgumentException)
    }

    @Test
    fun `一页原始条数认数组与四种对象包装`() {
        assertEquals(2, pageItemCount("""[{"a":1},{"a":2}]"""))
        assertEquals(1, pageItemCount("""{"total_count":9,"items":[{"a":1}]}"""))
        assertEquals(1, pageItemCount("""{"total_count":9,"workflow_runs":[{"a":1}]}"""))
        assertEquals(1, pageItemCount("""{"total_count":9,"workflows":[{"a":1}]}"""))
        assertEquals(1, pageItemCount("""{"total_count":9,"jobs":[{"a":1}]}"""))
        assertEquals(1, pageItemCount("""{"total_count":9,"artifacts":[{"a":1}]}"""))
    }

    @Test
    fun `失败与空响应按 0 条处理_不能伪装成满页`() {
        assertEquals(0, pageItemCount(null))
        assertEquals(0, pageItemCount(""))
        assertEquals(0, pageItemCount("ERROR:HTTP 500"))
        // 非法 JSON：解析失败按 0，绝不能让上层误以为「这一页是满的」
        assertEquals(0, pageItemCount("{oops"))
        // 对象里没有列表键
        assertEquals(0, pageItemCount("""{"total_count":3}"""))
        // JSON null 的列表键：org.json 的 optJSONArray 会返回 null，不能当 0 长度数组之外的怪值
        assertEquals(0, pageItemCount("""{"items":null}"""))
    }

    @Test
    fun `满页才允许继续翻_不满即到底`() {
        assertTrue(pageMayHaveNext(30))
        assertTrue(pageMayHaveNext(31))
        assertFalse(pageMayHaveNext(29))
        assertFalse(pageMayHaveNext(0))
        // 100 条页大小的列表（分支 / 贡献者）
        assertTrue(pageMayHaveNext(100, perPage = 100))
        assertFalse(pageMayHaveNext(30, perPage = 100))
    }

    @Test
    fun `追加按定位键去重且保留先出现的顺序`() {
        data class Row(val number: Long, val title: String)
        val page1 = listOf(Row(1, "a"), Row(2, "b"))
        val page2 = listOf(Row(2, "b"), Row(3, "c"))

        val merged = appendUnique(page1, page2) { it.number }
        assertEquals(listOf(1L, 2L, 3L), merged.map { it.number })
        // 空页不动原列表（也不制造新对象语义上的差异）
        assertEquals(page1, appendUnique(page1, emptyList<Row>()) { it.number })
        assertEquals(emptyList<Row>(), appendUnique(emptyList<Row>(), emptyList<Row>()) { it.number })
        // 整页重复：不增长也不丢
        assertEquals(page1, appendUnique(page1, page1) { it.number })
    }

    @Test
    fun `Issues_的满页可能全是 PR_原始条数与解析条数必须分开`() {
        // 30 条全是 PR：上层 parseIssues 会过滤成 0 条，但服务端这一页是满的 → 还能翻
        val pageAllPulls = (0 until 30).joinToString(",", "[", "]") { """{"number":$it,"pull_request":{}}""" }
        assertEquals(30, pageItemCount(pageAllPulls))
        assertTrue("过滤后 0 条不能收掉加载更多", pageMayHaveNext(pageItemCount(pageAllPulls)))
        // 最后一页只有 7 条（都是 issue）→ 到底
        val lastPage = (0 until 7).joinToString(",", "[", "]") { """{"number":$it}""" }
        assertEquals(7, pageItemCount(lastPage))
        assertFalse(pageMayHaveNext(pageItemCount(lastPage)))
    }
}
