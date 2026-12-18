package com.branchbase.ui.search

import com.branchbase.ui.repository.RepoDeepLink
import com.branchbase.ui.repository.RepoPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 搜索跳转目标的**模块侧**钉子（versionCode 445）。
 *
 * `SearchTarget` 与 `toRepoDeepLink` 现在和 `RepoDeepLink` / `RepoPage` 同在 `:feature-browse`
 * （D6 裁决 ③），所以「搜索结果 → 仓库深链接」这条路由在模块里就能钉住；
 * `:app` 的 `SearchTargetTest` 仍然从壳一侧钉同一批断言。
 */
class SearchTargetModuleTest {

    @Test
    fun `full_name 与 API 地址都能拆出 owner_repo`() {
        assertEquals("octo" to "hello", ownerRepoOf("octo/hello"))
        assertEquals("octo" to "hello", ownerRepoOf("https://api.github.com/repos/octo/hello"))
        assertEquals("octo" to "hello", ownerRepoOf("https://api.github.com/repos/octo/hello?x=1"))
        assertNull(ownerRepoOf("octo"))
        assertNull(ownerRepoOf(" "))
        assertNull(ownerRepoOf(null))
    }

    @Test
    fun `代码搜索结果拆成文件目标`() {
        val target = codeFileTarget("octo/hello", "src/Main.kt")
        assertEquals(SearchTarget.File("octo", "hello", "src/Main.kt"), target)
        assertNull("拆不出两段就没有目标（卡片仍可展示，只是不可点）", codeFileTarget("octo", "src/Main.kt"))
        assertNull(codeFileTarget("octo/hello", "  "))
    }

    @Test
    fun `主题页走浏览器`() {
        assertEquals("https://github.com/topics/kotlin", topicWebUrl(" #kotlin "))
    }

    @Test
    fun `去重键优先用定位信息`() {
        assertEquals("repo:o/r", searchItemKey(SearchTarget.Repo("o", "r"), "标题"))
        assertEquals("issue:o/r#42", searchItemKey(SearchTarget.Issue("o", "r", 42), "标题"))
        assertEquals("pr:o/r#7", searchItemKey(SearchTarget.PullRequest("o", "r", 7), "标题"))
        assertEquals("commit:o/r@deadbeef", searchItemKey(SearchTarget.Commit("o", "r", "deadbeef"), "标题"))
        assertEquals("file:o/r/src/Main.kt", searchItemKey(SearchTarget.File("o", "r", "src/Main.kt"), "标题"))
        assertEquals("web:https://x", searchItemKey(SearchTarget.Web("https://x"), "标题"))
        assertEquals("title:同名 issue", searchItemKey(null, "同名 issue"))
    }

    @Test
    fun `站内目标转成仓库深链接`() {
        assertEquals(RepoDeepLink("o", "r"), SearchTarget.Repo("o", "r").toRepoDeepLink())
        assertEquals(RepoDeepLink("o", "r", issueNumber = 42), SearchTarget.Issue("o", "r", 42).toRepoDeepLink())
        assertEquals(RepoDeepLink("o", "r", pullNumber = 7), SearchTarget.PullRequest("o", "r", 7).toRepoDeepLink())
        assertEquals(RepoDeepLink("o", "r", commitSha = "abc"), SearchTarget.Commit("o", "r", "abc").toRepoDeepLink())
        assertEquals(
            RepoDeepLink("o", "r", path = "src/Main.kt"),
            SearchTarget.File("o", "r", "src/Main.kt").toRepoDeepLink(),
        )
        assertNull("站内没有页面的目标返回 null（调用方改用浏览器）", SearchTarget.Web("https://x").toRepoDeepLink())
    }

    @Test
    fun `深链接默认落在项目页且不开面板`() {
        val link = RepoDeepLink("o", "r")
        assertNull(link.page)
        assertEquals(false, link.openGitPanel)
        // 仓库页 tab 搬进模块后是 9 项（691 起多一个「更多」）
        assertEquals(9, RepoPage.entries.size)
        assertEquals("项目页", RepoPage.Overview.logLabel)
    }
}
