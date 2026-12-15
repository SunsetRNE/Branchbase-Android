package com.branchbase.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trending 列表的解析（[parseTrending]）。
 *
 * 引擎给的是仓库数组 JSON；这里只管「数组 → 模型」与「认不出的行丢掉」。
 * 整体不是数组时回空列表 —— 壳把空列表当失败处理，不会画成「今天没有热门仓库」。
 */
class TrendingRowsTest {

    @Test
    fun `仓库数组解析成模型`() {
        val json = """
            [
              {"owner":"cli","repo":"cli","description":"GitHub’s official command line tool","language":"Go","stars":39812,"forks":6300,"stars_period":1689},
              {"owner":"o","repo":"r","description":"","language":null,"stars":12,"forks":3,"stars_period":0}
            ]
        """.trimIndent()
        assertEquals(
            listOf(
                TrendingRepo("cli", "cli", "GitHub’s official command line tool", "Go", 39812, 6300, 1689),
                TrendingRepo("o", "r", "", null, 12, 3, 0),
            ),
            parseTrending(json),
        )
    }

    @Test
    fun `认不出 owner 或 repo 的行丢掉`() {
        val json = """
            [
              {"repo":"no-owner","stars":1},
              {"owner":"no-repo","stars":1},
              {"owner":"","repo":"blank","stars":1},
              {"owner":"ok","repo":"kept","stars":1}
            ]
        """.trimIndent()
        assertEquals(listOf("kept"), parseTrending(json).map { it.repo })
    }

    @Test
    fun `缺字段按空处理`() {
        val rows = parseTrending("""[{"owner":"o","repo":"r"}]""")
        assertEquals(1, rows.size)
        assertEquals("", rows[0].description)
        assertNull(rows[0].language)
        assertEquals(0L, rows[0].stars)
        assertEquals(0L, rows[0].forks)
        assertEquals(0L, rows[0].starsPeriod)
    }

    @Test
    fun `不是数组或坏 JSON 回空列表`() {
        assertTrue(parseTrending("").isEmpty())
        assertTrue(parseTrending("not json").isEmpty())
        assertTrue(parseTrending("""{"items":[]}""").isEmpty())
        assertTrue(parseTrending("[]").isEmpty())
    }
}
