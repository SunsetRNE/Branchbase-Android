package com.branchbase.ui.repository

import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 议题筛选的纯逻辑（[IssueFilter] / [issueFilterPath] / [issueFilterCacheParams] / [issueCountPath]）。
 *
 * ## 为什么这些必须钉住
 *
 * 1. **默认筛选必须与筛选存在之前逐字相同**（路径 `?state=all`、缓存 `params` 为空）——
 *    预取（`RepoPrefetcher`）按老路径写缓存，差一个字符就全部落空；
 * 2. **两条路径不能串**：Active 与「无标签」只有搜索认得（`category:` / `no:label`），
 *    走 REST 列表会拿到一份口径不对的结果；`category:` 不带 `advanced_search=true` 服务端回 422；
 * 3. **编码**：路径是原样拼到基础地址后面的（Rust 侧不做编码），空格、中文、逗号、竖线必须自己编码。
 */
class IssueFilterTest {

    @Test
    fun `默认筛选的路径与缓存键和筛选存在之前逐字相同`() {
        val filter = IssueFilter()
        assertTrue(filter.isDefault)
        assertEquals(0, filter.activeCount)
        assertEquals("/repos/o/r/issues?state=all", issueFilterPath("o", "r", filter))
        assertEquals("", issueFilterCacheParams(filter))
        assertFalse(filter.usesSearch)
    }

    @Test
    fun `状态与作者与标签与排序走 REST 列表参数`() {
        val filter = IssueFilter(
            state = IssueStateFilter.OPEN,
            author = "octo-cat",
            labels = linkedSetOf("bug", "help wanted"),
            sort = IssueSort.UPDATED,
            order = IssueOrder.ASC,
        )
        assertEquals(
            "/repos/o/r/issues?state=open&creator=octo-cat&labels=bug,help%20wanted&sort=updated&direction=asc",
            issueFilterPath("o", "r", filter),
        )
        assertFalse(filter.usesSearch)
        assertEquals(4, filter.activeCount)
    }

    @Test
    fun `只改顺序时也带上排序参数`() {
        assertEquals(
            "/repos/o/r/issues?state=closed&sort=created&direction=asc",
            issueFilterPath("o", "r", IssueFilter(state = IssueStateFilter.CLOSED, order = IssueOrder.ASC)),
        )
    }

    @Test
    fun `Active 走搜索并带 advanced_search`() {
        val path = issueFilterPath("o", "r", IssueFilter(state = IssueStateFilter.ACTIVE))
        assertTrue(IssueFilter(state = IssueStateFilter.ACTIVE).usesSearch)
        assertTrue("Active 要走搜索：$path", path.startsWith("/search/issues?q="))
        assertTrue("category: 没有 advanced_search 会被服务端拒（422）：$path", path.contains("&advanced_search=true"))
        assertTrue("搜索的排序参数与 REST 同名同义：$path", path.contains("&sort=created&order=desc"))
        val q = queryOf(path)
        assertEquals("repo:o/r type:issue state:open (category:planned OR category:started)", q)
    }

    @Test
    fun `无标签走搜索且与标签互斥时以无标签为准`() {
        val filter = IssueFilter(noLabels = true, labels = setOf("bug"), author = "octo")
        val path = issueFilterPath("o", "r", filter)
        assertTrue(filter.usesSearch)
        assertEquals("repo:o/r type:issue author:octo no:label", queryOf(path))
        // 标签维度只算一格
        assertEquals(2, filter.activeCount)
    }

    @Test
    fun `搜索里的标签逐个加引号_双引号被去掉`() {
        val labels = linkedSetOf("help wanted", "a\"b")
        // 搜索语句里标签名用双引号包住（名字里有空格）；名字自带的双引号去掉，否则整条查询 422
        val path = issueFilterPath("o", "r", IssueFilter(state = IssueStateFilter.ACTIVE, labels = labels))
        assertEquals(
            "repo:o/r type:issue state:open (category:planned OR category:started) label:\"help wanted\" label:\"ab\"",
            queryOf(path),
        )
        // 同一组标签走 REST 列表：逐个编码后用逗号连起来（双引号编码成 %22，不丢）
        assertEquals(
            "/repos/o/r/issues?state=closed&labels=help%20wanted,a%22b",
            issueFilterPath("o", "r", IssueFilter(state = IssueStateFilter.CLOSED, labels = labels)),
        )
    }

    @Test
    fun `计数路径只取一条_Active 才带 advanced_search`() {
        assertEquals("/search/issues?q=repo%3Ao%2Fr%20type%3Aissue%20state%3Aopen&per_page=1", issueCountPath("o", "r", IssueStateFilter.OPEN))
        assertEquals("/search/issues?q=repo%3Ao%2Fr%20type%3Aissue%20state%3Aclosed&per_page=1", issueCountPath("o", "r", IssueStateFilter.CLOSED))
        val active = issueCountPath("o", "r", IssueStateFilter.ACTIVE)
        assertTrue("Active 计数要带 category:planned：$active", active.contains("category%3Aplanned"))
        assertTrue("Active 计数要带 advanced_search：$active", active.endsWith("&advanced_search=true&per_page=1"))
    }

    @Test
    fun `编码与解码往返_标签名带分隔符与中文也不串字段`() {
        val filter = IssueFilter(
            state = IssueStateFilter.ACTIVE,
            author = "octo",
            labels = linkedSetOf("a|b,c", "中文 标签", "x=y"),
            noLabels = false,
            sort = IssueSort.COMMENTS,
            order = IssueOrder.ASC,
        )
        val encoded = filter.encode()
        assertEquals(filter, IssueFilter.decode(encoded))
        // 编码后的串里只有 5 个分隔符
        assertEquals(5, encoded.count { it == '|' })
    }

    @Test
    fun `不同筛选的缓存键互不相同`() {
        val a = issueFilterCacheParams(IssueFilter(author = "octo"))
        val b = issueFilterCacheParams(IssueFilter(author = "hubot"))
        val c = issueFilterCacheParams(IssueFilter(labels = setOf("bug")))
        val d = issueFilterCacheParams(IssueFilter(labels = setOf("bug", "wip")))
        assertEquals(4, setOf(a, b, c, d).size)
        assertTrue(a.isNotEmpty())
    }

    @Test
    fun `解码失败退回默认筛选`() {
        assertEquals(IssueFilter(), IssueFilter.decode(""))
        assertEquals(IssueFilter(), IssueFilter.decode("garbage"))
        assertEquals(IssueFilter(), IssueFilter.decode("all|octo||0|nope|desc"))
        assertEquals(IssueFilter(), IssueFilter.decode("all|octo||0|created"))
    }

    @Test
    fun `计数里全部等于开启加已关闭_Active 不重复加`() {
        val counts = IssueCounts(open = 2, active = 1, closed = 3)
        assertEquals(5, counts.of(IssueStateFilter.ALL))
        assertEquals(2, counts.of(IssueStateFilter.OPEN))
        assertEquals(1, counts.of(IssueStateFilter.ACTIVE))
        assertEquals(3, counts.of(IssueStateFilter.CLOSED))
        // 任一侧缺失时「全部」不显示数字，而不是显示 0
        assertNull(IssueCounts(open = 2, active = null, closed = null).of(IssueStateFilter.ALL))
        assertNull(IssueCounts.EMPTY.of(IssueStateFilter.ACTIVE))
    }

    /** 取出路径里的 `q` 并解码（顺带钉住「编码过」这件事）。 */
    private fun queryOf(path: String): String {
        val q = path.substringAfter("q=").substringBefore("&")
        return URLDecoder.decode(q, "UTF-8")
    }
}
