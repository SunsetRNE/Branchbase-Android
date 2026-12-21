package com.branchbase.ui.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文件树右列「每个条目最后一次提交的时间」的钉子（2026-12-21，对齐 GitHub 网页端）。
 *
 * 取数在壳里（模块不碰引擎）：一个目录一次 GraphQL，`Commit.history(path:, first: 1)` 每条路径一个别名。
 * 这里钉三件不依赖网络的事：
 * 1. 查询串按路径数生成别名与变量（路径走变量，不拼进查询串）；
 * 2. GitHub 的 ISO-8601 时间戳解析成毫秒，解析不了就当没有（那一格留空）；
 * 3. 缓存里那份「名字 → 毫秒」的 JSON 读得回来，坏 JSON 不炸。
 */
class TreeTimesTest {

    @Test
    fun `查询按路径数生成别名与变量`() {
        val q = treeTimesQuery(3)
        assertTrue(
            "三个固定变量 + 三条路径变量",
            q.startsWith("query(\$owner: String!, \$name: String!, \$expr: String!, \$p0: String!, \$p1: String!, \$p2: String!)"),
        )
        assertTrue("路径走变量", q.contains("h0: history(path: \$p0, first: 1) { nodes { committedDate } }"))
        assertTrue("最后一条也有", q.contains("h2: history(path: \$p2, first: 1) { nodes { committedDate } }"))
        assertFalse("不多生成别名", q.contains("h3:"))
        assertTrue("只取最近一次提交", q.contains("first: 1"))
        assertTrue("从 Commit 上取历史", q.contains("... on Commit {"))
    }

    @Test
    fun `ISO 时间戳解析成毫秒`() {
        assertEquals(1_796_420_994_000L, parseIsoMs("2026-12-04T21:49:54Z"))
        // 带小数秒的也认（GraphQL 的 committedDate 偶尔带）
        assertEquals(1_790_370_129_250L, parseIsoMs("2026-09-25T21:02:09.250Z"))
        // 解析不了就当没有
        assertEquals(0L, parseIsoMs("not a timestamp"))
        assertEquals(0L, parseIsoMs(""))
    }

    @Test
    fun `缓存里的名字到毫秒`() {
        assertEquals(
            mapOf("app" to 1_700_000_000_000L, "README.md" to 1_600_000_000_000L),
            parseTreeTimes("""{"app":1700000000000,"README.md":1600000000000}"""),
        )
        // 0 / 负数 / 缺键都不进结果（那一格留空）
        assertEquals(mapOf("app" to 1_700_000_000_000L), parseTreeTimes("""{"app":1700000000000,"zero":0}"""))
    }

    @Test
    fun `坏 JSON 当作没有`() {
        assertEquals(emptyMap<String, Long>(), parseTreeTimes("not json"))
        assertEquals(emptyMap<String, Long>(), parseTreeTimes("[]"))
        assertEquals(emptyMap<String, Long>(), parseTreeTimes(""))
    }
}
