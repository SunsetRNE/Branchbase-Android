package com.branchbase.ui.repository

import com.branchbase.ui.profile.CommitMode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Git 侧栏**门控**的钉子（`showGitRail`，2026-12-07 第三 + 第四轮裁决）。
 *
 * ## 现状到裁决
 *
 * 原来这里是「模式 **且** 可写」：`mode == CommitMode.LOCAL_REPO && relation?.canWrite == true`
 * —— 无写权限时整枚球不出现，把只读能力（提交图 / 引用树 / 文件历史 / 工作区视图）一起藏掉。
 * 现在**只留模式门控**：权限不再决定侧栏是否存在，[RepoRelation] 只用于
 * 「写动作给不给提示」（`GitRailHost.requireWrite`）。
 *
 * ## 484 之后这条判定只管「置灰」，不再管「在场」
 *
 * 侧栏的在场条件改成「宿主有页面且页面活跃」；这个纯函数仍然只回答
 * 「当前提交模式是不是本地仓库」，宿主拿它去把条目**全部置灰 + 给原因**
 * （`rail_git_mode_off`），而不是撤声明。所以下面「不出现」几条断言钉的是
 * **判定函数**的取值，不是侧栏在场与否；判定本身一个字没改。
 *
 * 判定收进一个纯函数是为了能单测（真机上要看「切模式 / 换仓库后侧栏有没有立刻消失」，
 * 光靠肉眼回归很容易漏）。源码级钉子确认：两个页面都把关系态**报给宿主**（参数没有默认值 ——
 * 少传一个就编不过），且门控只在侧栏声明那一处调用。
 */
class GitBubbleModeTest {

    @Test
    fun `本地仓库模式一律出现_写权限不再门控`() {
        for (relation in listOf(
            RepoRelation.OWN,
            RepoRelation.COLLABORATOR,
            RepoRelation.FOREIGN,
            RepoRelation.NOT_COLLABORATOR,
        )) {
            assertTrue(
                "无写权限时侧栏也必须出现（只读能力不该被藏掉）：$relation",
                showGitRail(CommitMode.LOCAL_REPO, relation),
            )
        }
    }

    @Test
    fun `单文件与多文件模式都不出现`() {
        assertFalse(
            "单文件模式走远端 API，没有本地工作树",
            showGitRail(CommitMode.SINGLE_FILE, RepoRelation.OWN),
        )
        assertFalse(
            "多文件模式走暂存区 + 远端 API，同样没有本地工作树",
            showGitRail(CommitMode.MULTI_FILE, RepoRelation.COLLABORATOR),
        )
    }

    @Test
    fun `未配置提交模式时不出现`() {
        // 未配置时提交会先弹「选择提交模式」；此时出现一个「本地仓库未拉取」的侧栏只会误导
        assertFalse("未配置模式（null）时不该出现", showGitRail(null, RepoRelation.OWN))
    }

    @Test
    fun `判定实现只剩模式一条_不再看 canWrite`() {
        val source = sourceOf("src/main/java/com/branchbase/ui/repository/GitBubblePanel.kt")
        assertTrue(
            "判定实现必须就这一条：mode == CommitMode.LOCAL_REPO",
            source.contains("mode == CommitMode.LOCAL_REPO"),
        )
        assertFalse(
            "写权限不再决定侧栏是否存在（否则第三轮裁决就白做了）",
            source.contains("canWrite"),
        )
    }

    @Test
    fun `两个页面都把关系态报给宿主_参数没有默认值`() {
        val repoPage = sourceOf("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        val filePage = sourceOf("src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt")

        assertTrue(
            "仓库页要算出关系态（owner / permissions.push 口径）",
            repoPage.contains("val gitBallRelation = repoRelationOf("),
        )
        // 关系态由页面算一次、报给宿主：文件页参数**没有默认值**，宿主漏传就编不过
        assertTrue(
            "仓库页必须把关系态报给侧栏宿主",
            repoPage.contains("relation = gitBallRelation,"),
        )
        assertTrue(
            "文件页必须把关系态报给侧栏宿主",
            filePage.contains("relation = gitBallRelation,"),
        )
        assertTrue(
            "文件页的参数不能有默认值（漏传应当编不过，而不是静默当成可写）",
            filePage.contains("gitBallRelation: RepoRelation,"),
        )
    }

    @Test
    fun `门控只在侧栏声明那一处调用`() {
        // 第二个调用点意味着第二处门控（多半会漏）—— 找到就得一起改，这条钉子逼着改的人看见。
        val call = Regex("showGitRail\\(")
        assertEquals(
            "侧栏声明里只应有一处门控",
            1,
            call.findAll(sourceOf("src/main/java/com/branchbase/ui/repository/GitRailContribution.kt")).count(),
        )
        for (path in listOf(
            "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt",
            "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt",
        )) {
            assertEquals(
                "页面不再各自门控（门控只在侧栏声明那一处）：$path",
                0,
                call.findAll(sourceOf(path)).count(),
            )
        }
    }

    private fun sourceOf(relative: String): String {
        val file = File(relative)
        assertTrue("找不到源文件：${file.absolutePath}", file.exists())
        return file.readText()
    }
}
