package com.branchbase.ui.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 发布页数量卡浮窗的钉子：四档视图的口径（[ReleaseView] / [matches]）与标签列表的解析（[parseTags]）。
 *
 * 口径是纯客户端筛选：草稿只在「全部」里出现，「发行版」与「预发行版」说的都是**已发出去**的东西。
 */
class ReleaseFilterTest {

    private fun release(draft: Boolean = false, prerelease: Boolean = false) = ReleaseItem(
        id = 1L,
        tag = "v1",
        name = "v1",
        createdAt = "2026-12-01T00:00:00Z",
        draft = draft,
        prerelease = prerelease,
    )

    @Test
    fun `默认档是全部`() {
        assertTrue(ReleaseView.ALL.isDefault)
        assertFalse(ReleaseView.RELEASES.isDefault)
        assertFalse(ReleaseView.PRERELEASES.isDefault)
        assertFalse(ReleaseView.TAGS.isDefault)
    }

    @Test
    fun `全部一档什么都算`() {
        assertTrue(release().matches(ReleaseView.ALL))
        assertTrue(release(prerelease = true).matches(ReleaseView.ALL))
        assertTrue(release(draft = true).matches(ReleaseView.ALL))
        assertTrue(release(draft = true, prerelease = true).matches(ReleaseView.ALL))
    }

    @Test
    fun `发行版只算正式发布`() {
        assertTrue(release().matches(ReleaseView.RELEASES))
        assertFalse("预发行版不算发行版", release(prerelease = true).matches(ReleaseView.RELEASES))
        assertFalse("草稿不算发行版", release(draft = true).matches(ReleaseView.RELEASES))
    }

    @Test
    fun `预发行版只算标了预发布且已发出去的`() {
        assertTrue(release(prerelease = true).matches(ReleaseView.PRERELEASES))
        assertFalse("正式发布不算预发行版", release().matches(ReleaseView.PRERELEASES))
        assertFalse("草稿不算预发行版", release(draft = true, prerelease = true).matches(ReleaseView.PRERELEASES))
    }

    @Test
    fun `标签一档不算发布`() {
        assertFalse(release().matches(ReleaseView.TAGS))
        assertFalse(release(prerelease = true).matches(ReleaseView.TAGS))
    }

    @Test
    fun `标签列表解析出名字与提交号`() {
        val json = """
            [{"name":"v1.0.0","zipball_url":"https://x/zip","tarball_url":"https://x/tar",
              "commit":{"sha":"236df773df13f1af5a3ac3e06dcd07d10d0379b5","url":"https://x/c"},
              "node_id":"MDM6VGFn"},
             {"name":"v0.9.0","commit":{"sha":"a4af83b7f6aac2a4ffac80b1030e1f7d69727a5b"}}]
        """.trimIndent()
        val tags = parseTags(json)
        assertEquals(2, tags.size)
        assertEquals("v1.0.0", tags[0].name)
        assertEquals("236df773df13f1af5a3ac3e06dcd07d10d0379b5", tags[0].sha)
        assertEquals("v0.9.0", tags[1].name)
        assertEquals("a4af83b7f6aac2a4ffac80b1030e1f7d69727a5b", tags[1].sha)
    }

    @Test
    fun `标签缺名字或提交号的条目丢掉_坏 JSON 返回空`() {
        val json = """
            [{"name":"v1.0.0","commit":{"sha":"abc"}},
             {"commit":{"sha":"def"}},
             {"name":"v0.9.0"},
             {"name":"","commit":{"sha":"ghi"}},
             {"name":"v0.8.0","commit":null}]
        """.trimIndent()
        val tags = parseTags(json)
        assertEquals("只有名字与提交号齐全的那一条", 1, tags.size)
        assertEquals("v1.0.0", tags[0].name)
        assertEquals("abc", tags[0].sha)

        assertTrue(parseTags("").isEmpty())
        assertTrue(parseTags("not json").isEmpty())
        assertTrue(parseTags("""{"message":"Not Found"}""").isEmpty())
    }
}
