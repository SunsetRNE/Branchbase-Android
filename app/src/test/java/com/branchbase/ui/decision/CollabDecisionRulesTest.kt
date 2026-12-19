package com.branchbase.ui.decision

import com.branchbase.R
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PR 行为流程 + 仓库设置页的**纯判据**单测（`CollabScreens.kt` 末尾那组函数）。
 *
 * 为什么值得钉：这些函数决定「界面说了什么」和「实际做了什么」是否一致 ——
 * 算错了不会崩，只会让用户对着一句不成立的话点下不可逆的按钮：
 * - 空改动清单放行 → 开出一个 diff 为空的 PR（这次要消灭的假象）
 * - 分支重名没查 → 直接对着别人的分支提交
 * - 合并状态猜错 → 「已合并」的分支其实有独有提交，删了就找不回
 * - 统计缺字段当成 0 → 又变回写死的假数字
 */
class CollabDecisionRulesTest {

    // ───────────────────── branchNameError（第①步校验） ─────────────────────

    @Test
    fun 分支名校验_空与空格被拒() {
        // 钉资源 ID（文案会搬家，见 i18n-migration §9），不钉字面量
        assertEquals(R.string.error_branch_name_empty, branchNameError("", listOf("main"))?.res)
        assertEquals(R.string.error_branch_name_empty, branchNameError("   ", emptyList())?.res)
        assertEquals(R.string.error_branch_name_has_space, branchNameError("patch 1", listOf("main"))?.res)
    }

    @Test
    fun 分支名校验_重名按传入清单判() {
        val existing = listOf("main", "patch-1", "release/1.x")
        val err = branchNameError("patch-1", existing)
        assertEquals(R.string.error_branch_name_exists, err?.res)
        // 名字作为 %1$s 参数带上，句子的语序交给资源
        assertEquals(listOf("patch-1"), err?.args)
        assertNull(branchNameError("patch-2", existing))
        // 大小写不同在 Git 里也是不同 ref —— 不替用户做「看起来像」的拦截
        assertNull(branchNameError("Patch-1", existing))
    }

    @Test
    fun 分支名校验_宿主没给清单时只校验格式() {
        // 关键：拿不到清单就必须放行到「不查重」而不是假装查过（界面文案同步写「本次不查重」）
        assertNull(branchNameError("patch-1", emptyList()))
    }

    // ───────────────────── commitBlockReason（第②步准入） ─────────────────────

    @Test
    fun 空清单必须拦住第二步() {
        val reason = commitBlockReason(emptyList(), "chore: 提交")
        assertEquals(R.string.hint_no_changes, reason?.res)
    }

    @Test
    fun 空提交信息也拦住() {
        assertEquals(
            R.string.error_commit_message_required,
            commitBlockReason(listOf("a.txt"), "   ")?.res,
        )
    }

    @Test
    fun 有文件有信息才放行() {
        assertNull(commitBlockReason(listOf("a.txt"), "feat: x"))
    }

    // ───────────────────── prTitleAfterCommit ─────────────────────

    @Test
    fun 标题没被手改时跟提交信息走() {
        assertEquals("feat: 新标题", prTitleAfterCommit("旧默认值", titleEdited = false, commitMessage = "feat: 新标题"))
    }

    @Test
    fun 标题被手改过就不动它() {
        assertEquals("我自己写的标题", prTitleAfterCommit("我自己写的标题", titleEdited = true, commitMessage = "feat: 新标题"))
    }

    // ───────────────────── contentResolutionOf（内容解析） ─────────────────────

    @Test
    fun 内容全齐才可提交() {
        val r = contentResolutionOf(listOf("a.txt" to "A", "b/c.txt" to ""))
        assertTrue(r is ContentResolution.Ready)
        // 空文件内容是合法内容（空串），不能当成「读不到」
        assertEquals(listOf("a.txt" to "A", "b/c.txt" to ""), (r as ContentResolution.Ready).files)
    }

    @Test
    fun 有一个读不到就整体不提交并点名() {
        val r = contentResolutionOf(listOf("a.txt" to "A", "b.txt" to null, "c.txt" to null))
        assertTrue(r is ContentResolution.Missing)
        assertEquals(listOf("b.txt", "c.txt"), (r as ContentResolution.Missing).paths)
    }

    @Test
    fun 空清单解析成空列表而不是崩溃() {
        val r = contentResolutionOf(emptyList())
        assertTrue(r is ContentResolution.Ready)
        assertTrue((r as ContentResolution.Ready).files.isEmpty())
    }

    // ───────────────────── branchReuseOf（建分支撞名） ─────────────────────

    @Test
    fun 分支撞名只在停在_base_时复用() {
        assertEquals(BranchReuse.ABSENT, branchReuseOf(null, "sha-base"))
        assertEquals(BranchReuse.SAME_AS_BASE, branchReuseOf("sha-base", "sha-base"))
        // 已含别的提交 → 不能悄悄往上叠
        assertEquals(BranchReuse.DIVERGED, branchReuseOf("sha-other", "sha-base"))
    }

    // ───────────────────── mergeStateOf / mergeStateLabel ─────────────────────

    @Test
    fun 合并状态_查不到就是查不到() {
        assertEquals(MergeState.Unknown, mergeStateOf(null))
        assertEquals(R.string.merge_state_unknown, mergeStateLabel(MergeState.Unknown).res)
        assertEquals(R.string.merge_state_unchecked, mergeStateLabel(MergeState.Unchecked).res)
    }

    @Test
    fun 合并状态_ahead_为零才算已合并() {
        assertEquals(MergeState.Merged, mergeStateOf(0))
        assertEquals(R.string.merge_state_merged, mergeStateLabel(MergeState.Merged).res)
        assertEquals(MergeState.Ahead(3), mergeStateOf(3))
        val ahead = mergeStateLabel(MergeState.Ahead(3))
        // 复数走 <plurals>：英文要分 1 commit / 2 commits
        assertEquals(R.plurals.merge_ahead_commits, ahead.res)
        assertEquals(3, ahead.quantity)
        assertEquals(listOf(3), ahead.args)
        // 负数不该出现；真出现也只能说明「没有独有提交」，不能当成失败
        assertEquals(MergeState.Merged, mergeStateOf(-1))
    }

    @Test
    fun 解析_ahead_by_缺键不当成零() {
        assertEquals(0, parseAheadBy("""{"ahead_by":0,"behind_by":2,"status":"identical"}"""))
        assertEquals(5, parseAheadBy("""{"ahead_by":5}"""))
        // 缺键 = 未知：默认成 0 会把「不知道」显示成「已合并」
        assertNull(parseAheadBy("""{"behind_by":2}"""))
        assertNull(parseAheadBy("不是 JSON"))
        assertNull(parseAheadBy(""))
        assertNull(parseAheadBy(null))
    }

    @Test
    fun 要检查的分支排除默认分支并受上限约束() {
        val all = listOf("main", "a", "b", "c")
        assertEquals(listOf("a", "b"), branchesToCheck(all, "main", limit = 2))
        assertEquals(listOf("a", "b", "c"), branchesToCheck(all, "main", limit = 20))
        assertTrue(branchesToCheck(listOf("main"), "main", 20).isEmpty())
        assertEquals(MERGE_CHECK_LIMIT, 20)
    }

    // ───────────────────── repoStatsSummary / parseRepoStats ─────────────────────

    @Test
    fun 统计一个维度都没有时不显示这一行() {
        assertNull(repoStatsSummary(null))
        assertNull(repoStatsSummary(RepoStats()))
    }

    @Test
    fun 统计只显示真拿到手的维度() {
        // 返回条目列表（不是拼好的句子）：每条是 <plurals> + 数量，英文靠它选形
        val two = repoStatsSummary(RepoStats(stars = 12, forks = 3))!!
        assertEquals(listOf(R.plurals.stat_stars, R.plurals.stat_forks), two.map { it.res })
        assertEquals(listOf(12, 3), two.map { it.quantity })

        val one = repoStatsSummary(RepoStats(commits = 128))!!
        assertEquals(listOf(R.plurals.stat_commits), one.map { it.res })
        assertEquals(listOf(128), one.map { it.quantity })

        val all = repoStatsSummary(RepoStats(stars = 1, forks = 2, commits = 3, contributors = 4))!!
        assertEquals(
            listOf(R.plurals.stat_stars, R.plurals.stat_forks, R.plurals.stat_commits, R.plurals.stat_contributors),
            all.map { it.res },
        )
        assertEquals(listOf(1, 2, 3, 4), all.map { it.quantity })
    }

    @Test
    fun 解析仓库统计_缺键是未知不是零() {
        val s = parseRepoStats("""{"full_name":"o/r","stargazers_count":12,"forks_count":3}""")
        assertEquals(12L, s?.stars)
        assertEquals(3L, s?.forks)
        assertNull(s?.commits)
        assertNull(s?.contributors)

        // 端点没给这两个键 → 维度留空（0 星标和「没拿到」是两件事）
        val empty = parseRepoStats("""{"full_name":"o/r"}""")
        assertNull(empty?.stars)
        assertNull(empty?.forks)

        assertNull(parseRepoStats("不是 JSON"))
        assertNull(parseRepoStats(""))
        assertNull(parseRepoStats(null))
    }

    // ───────────────────── branchNameSuggestions（不预填，只推荐） ─────────────────────

    @Test
    fun 推荐组合_不与现有分支重名() {
        val existing = listOf("main", "patch-1", "patch-3", "fix/20261219")
        val s = branchNameSuggestions(existing, listOf("app/src/main/java/RepositoryScreen.kt", "README.md"), "20261219")
        assertEquals(listOf("fix/", "feat/", "chore/", "docs/", "refactor/", "hotfix/"), s.formats)
        // 改动文件的那条排最前；日期撞名往后编；patch-N 取比现有最大的号大一号
        assertEquals(listOf("fix/repository-screen", "fix/20261219-2", "feat/20261219", "chore/20261219", "patch-4"), s.combos)
        s.combos.forEach { assertFalse("$it 与现有分支重名", it in existing) }
    }

    @Test
    fun 推荐组合_撞满九次就不给那一条() {
        val taken = listOf("fix/20261219") + (2..9).map { "fix/20261219-$it" }
        val s = branchNameSuggestions(taken, emptyList(), "20261219")
        assertFalse("撞满九次仍重名，这一条不给", s.combos.any { it.startsWith("fix/") })
        // 没有草稿就没有「改动文件」那条；没有任何 patch-N 时从 1 开始
        assertEquals(listOf("feat/20261219", "chore/20261219", "patch-1"), s.combos)
    }

    @Test
    fun 文件名取短词_取不出就不给() {
        assertEquals("repository-screen", branchSlugOf("app/src/main/java/com/branchbase/ui/RepositoryScreen.kt"))
        assertEquals("readme", branchSlugOf("README.md"))
        assertEquals("v2-parser", branchSlugOf("src/v2Parser.kt"))
        assertEquals("app-src", branchSlugOf("app_src.kt"))
        assertNull(branchSlugOf("文档/说明.md"))
        assertNull(branchSlugOf(null))
        assertNull(branchSlugOf(""))
    }

    // ───────────────────── 兜底冗余（697）：独立功能页的判据） ─────────────────────

    @Test
    fun 分支对比默认对比分支_优先刚用过的那条() {
        val branches = listOf("main", "fix/a", "fix/b")
        assertEquals("fix/b", prFlowCompareHead(branches, "main", "fix/b"))
        // 刚用过的那条不在清单里（清单还没刷新 / 已删）：退回清单里第一条别的分支
        assertEquals("fix/a", prFlowCompareHead(branches, "main", "fix/gone"))
        // 刚用过的是基准分支自己：同样退回
        assertEquals("fix/a", prFlowCompareHead(branches, "main", "main"))
        // 没有别的分支可比：null（面板据此把这一行置灰）
        assertNull(prFlowCompareHead(listOf("main"), "main", null))
        assertNull(prFlowCompareHead(emptyList(), "main", "fix/a"))
    }

    @Test
    fun 已有分支的候选_不含基准分支且补上刚建的() {
        assertEquals(
            listOf("fix/a", "fix/b", "fix/new"),
            prFlowBranchCandidates(listOf("main", "fix/a", "fix/b"), "main", "fix/new"),
        )
        // 刚建的那条已经在清单里：不重复
        assertEquals(listOf("fix/a"), prFlowBranchCandidates(listOf("main", "fix/a"), "main", "fix/a"))
        assertEquals(emptyList<String>(), prFlowBranchCandidates(listOf("main"), "main", null))
    }

    @Test
    fun 为已有分支开PR的准入() {
        assertEquals(R.string.error_pr_flow_pick_head, openPrBlockReason(null, "标题", 3, "main")?.res)
        assertEquals(R.string.error_pr_title_required, openPrBlockReason("fix/a", "  ", 3, "main")?.res)
        // 没有独有提交：拦住，不开空 PR（与向导第②步空清单同一个假象）
        val empty = openPrBlockReason("fix/a", "标题", 0, "main")
        assertEquals(R.string.error_pr_flow_branch_no_commits, empty?.res)
        assertEquals(listOf("fix/a", "main"), empty?.args)
        // 核验失败（ahead 未知）不拦：远端自己会判，界面如实写「没读到差异」
        assertNull(openPrBlockReason("fix/a", "标题", null, "main"))
        assertNull(openPrBlockReason("fix/a", "标题", 2, "main"))
    }

    @Test
    fun 草稿大小与长分支名() {
        assertEquals("0 B", formatDraftSize(0))
        assertEquals("1023 B", formatDraftSize(1023))
        assertEquals("1.0 KB", formatDraftSize(1024))
        assertEquals("1.5 KB", formatDraftSize(1536))
        assertEquals("1.0 MB", formatDraftSize(1024L * 1024L))
        assertEquals("main", shortBranchName("main"))
        assertEquals("feature/login", shortBranchName("feature/login"))
        val short = shortBranchName("feature/very-long-branch-name-here")
        assertEquals(18, short.length)
        assertTrue(short.endsWith("…"))
    }

    // ───────────────────── 提交成功后清草稿（698） ─────────────────────

    @Test
    fun 草稿提交后换分支名被拦住() {
        // 还没提交过：与原来一样，只看空清单 / 空提交信息
        assertNull(consumedDraftsReason(false, null, "fix/a"))
        assertNull(consumedDraftsReason(false, "fix/a", "fix/b"))
        // 同一条分支上已提交过：不拦（按钮只进下一步）
        assertNull(consumedDraftsReason(true, "fix/a", "fix/a"))
        // 草稿已随提交清掉后换分支名：拦住，否则会拿基准分支的内容空提交一次
        val reason = consumedDraftsReason(true, "fix/a", "fix/b")
        assertEquals(R.string.error_drafts_already_committed, reason?.res)
        assertEquals(listOf("fix/a"), reason?.args)
    }

    @Test
    fun 提交成功后清草稿_连旁挂文件与空目录一起收() {
        val root = File("build/tmp/pr-flow-drafts-test")
        root.deleteRecursively()
        fun write(rel: String, text: String) {
            val f = File(root, rel)
            f.parentFile?.mkdirs()
            f.writeText(text)
        }
        write("a/b.txt", "draft")
        write("a/b.txt.base", "0".repeat(40))
        write("a/b.txt.remote", "remote")
        write("e/f/g.txt", "draft")
        write("h/i.txt", "draft")
        write("h/j.txt", "draft")
        write("keep/k.txt", "draft")

        // d.txt 没有草稿（内容取自基准分支）：不算数、也不报错
        val removed = clearCommittedDrafts(root, listOf("a/b.txt", "e/f/g.txt", "h/i.txt", "h/j.txt", "d.txt"))
        assertEquals(4, removed)
        assertFalse(File(root, "a/b.txt").exists())
        assertFalse("旁挂的 .base 要一起删", File(root, "a/b.txt.base").exists())
        assertFalse("旁挂的 .remote 要一起删", File(root, "a/b.txt.remote").exists())
        assertFalse("空掉的目录要收掉", File(root, "a").exists())
        assertFalse(File(root, "e").exists())
        assertFalse(File(root, "h").exists())
        // 没让它清的草稿不动
        assertTrue(File(root, "keep/k.txt").exists())
        assertEquals(0, clearCommittedDrafts(root, listOf("d.txt")))
        root.deleteRecursively()
    }
}
