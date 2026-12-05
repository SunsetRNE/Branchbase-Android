package com.branchbase.ui.repository

import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseTextKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 仓库模型的**模块侧**钉子（versionCode 445）。
 *
 * 模型层搬进 `:feature-browse` 之后不再返回资源 ID，而是返回 [BrowseTextKey] / `BrowseText`；
 * `:app` 的 `IssueTimelineTest` / `PullDetailModelsTest` / `RepoViewerRelationTest` 仍从壳一侧
 * 断言资源 ID（走扩展属性与薄封装）。这里钉模块自己的口径：**解析结果 + key**。
 */
class RepositoryModelsModuleTest {

    @Test
    fun `仓库信息解析出权限与归档位`() {
        val json = """
            {"full_name":"octo/hello","name":"hello","description":null,"stargazers_count":12,
             "forks_count":3,"watchers_count":4,"license":{"spdx_id":"MIT"},"default_branch":"main",
             "owner":{"login":"octo","type":"User","avatar_url":"https://x/a.png"},
             "permissions":{"push":true,"pull":true,"triage":false},
             "private":false,"allow_forking":true,"fork":false,"archived":false}
        """.trimIndent()
        val info = parseRepoInfo(json)
        assertNotNull(info)
        info!!
        assertEquals("octo/hello", info.fullName)
        assertEquals("MIT", info.license)
        assertTrue(info.canPush)
        assertTrue(info.canPull)
        assertFalse(info.canTriage)
        assertFalse(info.isPrivate)
        assertTrue(info.allowForking)
        assertEquals("User", info.ownerType)
    }

    @Test
    fun `时间线事件带 key 与参数_未知事件被丢掉`() {
        val json = """
            [
              {"event":"labeled","actor":{"login":"wangyan"},"created_at":"2026-09-08T01:00:00Z",
               "label":{"name":"设计"}},
              {"event":"head_ref_deleted","actor":{"login":"x"},"created_at":"2026-09-08T04:00:00Z"},
              {"event":"closed","actor":{"login":"wangyan"},"created_at":"2026-09-08T05:00:00Z",
               "state_reason":"not_planned"}
            ]
        """.trimIndent()
        val entries = parseIssueTimeline(json)
        assertEquals("未知事件应被丢弃", 2, entries.size)
        val labeled = entries[0] as TimelineEntry.Event
        assertEquals(BrowseOwnedKey.TIMELINE_LABEL_ADDED, labeled.text.key)
        assertEquals(listOf("wangyan", "设计"), labeled.text.args)
        val closed = entries[1] as TimelineEntry.Event
        assertEquals(BrowseOwnedKey.TIMELINE_CLOSED_NOT_PLANNED, closed.text.key)
        assertEquals(listOf("wangyan"), closed.text.args)
    }

    @Test
    fun `关闭原因缺失时不臆造为不计划实施`() {
        val entries = parseIssueTimeline(
            """[{"event":"closed","actor":{"login":"a"},"created_at":"2026-09-08T05:00:00Z"}]""",
        )
        val closed = entries.single() as TimelineEntry.Event
        assertEquals(BrowseOwnedKey.TIMELINE_CLOSED_COMPLETED, closed.text.key)
    }

    @Test
    fun `评论徽章给 key_作者优先于组织身份`() {
        val json = """
            [{"event":"commented","id":1,"body":"hi","created_at":"2026-09-08T02:00:00Z",
              "user":{"login":"wangyan"},"author_association":"MEMBER"}]
        """.trimIndent()
        val member = (parseIssueTimeline(json, issueAuthor = "someone").single() as TimelineEntry.Comment).comment
        assertEquals(BrowseOwnedKey.BADGE_MEMBER, member.badgeKey)
        val author = (parseIssueTimeline(json, issueAuthor = "wangyan").single() as TimelineEntry.Comment).comment
        assertEquals(BrowseOwnedKey.BADGE_AUTHOR, author.badgeKey)
        val none = (parseIssueTimeline(
            """[{"event":"commented","id":1,"body":"hi","created_at":"x","user":{"login":"u"}}]""",
        ).single() as TimelineEntry.Comment).comment
        assertNull(none.badgeKey)
    }

    @Test
    fun `合并入口的三态与说明 key`() {
        assertEquals(PullMergeEntry.Hidden, pullMergeEntry("closed", false, true, "f", "main"))
        assertEquals(PullMergeEntry.Disabled, pullMergeEntry("open", false, false, "f", "main"))
        assertEquals(PullMergeEntry.Enabled, pullMergeEntry("open", false, true, "f", "main"))
        assertEquals(
            BrowseOwnedKey.MERGE_HINT_CONFLICT,
            pullMergeHintKey(mergeable = false, headRef = "f", baseRef = "main"),
        )
        assertEquals(
            BrowseOwnedKey.MERGE_HINT_MISSING_BRANCH,
            pullMergeHintKey(mergeable = true, headRef = "", baseRef = "main"),
        )
        assertEquals(
            BrowseOwnedKey.MERGE_HINT_CALCULATING,
            pullMergeHintKey(mergeable = null, headRef = "f", baseRef = "main"),
        )
        assertNull("可合并时不加多余文案", pullMergeHintKey(mergeable = true, headRef = "f", baseRef = "main"))
    }

    @Test
    fun `拉到本地解决的说明 key`() {
        assertNull(
            pullLocalResolveHintKey(
                mergeable = true, localRepoExists = false, headRepoFullName = "o/r", headRef = "f", ownerRepo = "o/r",
            ),
        )
        assertEquals(
            BrowseOwnedKey.MERGE_LOCAL_HINT_NO_LOCAL,
            pullLocalResolveHintKey(
                mergeable = false, localRepoExists = false, headRepoFullName = "o/r", headRef = "f", ownerRepo = "o/r",
            ),
        )
        assertEquals(
            BrowseOwnedKey.MERGE_LOCAL_HINT_FORK,
            pullLocalResolveHintKey(
                mergeable = false, localRepoExists = true, headRepoFullName = "someone/r", headRef = "f", ownerRepo = "o/r",
            ),
        )
        assertEquals(
            BrowseOwnedKey.MERGE_LOCAL_HINT_READY,
            pullLocalResolveHintKey(
                mergeable = false, localRepoExists = true, headRepoFullName = "o/r", headRef = "f", ownerRepo = "o/r",
            ),
        )
    }

    @Test
    fun `账号与仓库关系四档`() {
        assertEquals(RepoRelation.OWN, repoRelationOf("me", "me"))
        assertEquals(RepoRelation.COLLABORATOR, repoRelationOf("other", "me", canPush = true))
        assertEquals(RepoRelation.FOREIGN, repoRelationOf("other", "me", canPull = true))
        assertEquals(RepoRelation.NOT_COLLABORATOR, repoRelationOf("other", "me", isPrivate = true))
        assertEquals("账号仓库与协作仓库可写", true, RepoRelation.OWN.canWrite)
        assertEquals(false, RepoRelation.FOREIGN.canWrite)
        assertEquals(BrowseTextKey.RELATION_OWN, RepoRelation.OWN.labelKey)
    }

    @Test
    fun `标签文字色按亮度决定`() {
        val dark = LabelChip("dark", "8250df")
        val light = LabelChip("light", "d4f7d4")
        assertEquals(androidx.compose.ui.graphics.Color.White, dark.onColor)
        assertFalse(light.onColor == androidx.compose.ui.graphics.Color.White)
    }

    @Test
    fun `坏 JSON 不炸`() {
        assertTrue(parseIssueTimeline("not json").isEmpty())
        assertTrue(parseComments("").isEmpty())
        assertNull(parseRepoInfo("这不是 JSON"))
    }
}
