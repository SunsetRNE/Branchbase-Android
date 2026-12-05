package com.branchbase.ui.repository

import com.branchbase.browse.BrowseOwnedKey
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * PR / 提交详情只读内容的**模块侧**钉子（versionCode 455 / B5b）。
 *
 * 搬进 `:feature-browse` 的是渲染与两个纯函数；这里钉纯函数的口径 ——
 * 组合函数本身要真机 / 截图才验得到，单测只覆盖「给数据算得出什么」。
 *
 * （`parseUnifiedDiff` 的口径在同目录的 `BranchDiffTest`，随 `BranchDiff.kt` 一起搬进模块。）
 */
class PullCommitDetailContentTest {

    // ── 评审结论 → 文案 key ──

    @Test
    fun `四种已知结论各自对应一条文案`() {
        assertEquals(BrowseOwnedKey.STATE_REVIEW_APPROVED, reviewStateKey("APPROVED"))
        assertEquals(BrowseOwnedKey.STATE_REVIEW_CHANGES_REQUESTED, reviewStateKey("CHANGES_REQUESTED"))
        assertEquals(BrowseOwnedKey.STATE_REVIEW_DISMISSED, reviewStateKey("DISMISSED"))
        assertEquals(BrowseOwnedKey.STATE_REVIEW_PENDING, reviewStateKey("PENDING"))
    }

    @Test
    fun `结论大小写不敏感`() {
        // GitHub 给的是大写，但缓存里的老数据 / 手工构造的测试数据可能是小写
        assertEquals(BrowseOwnedKey.STATE_REVIEW_APPROVED, reviewStateKey("approved"))
        assertEquals(BrowseOwnedKey.STATE_REVIEW_CHANGES_REQUESTED, reviewStateKey("Changes_Requested"))
    }

    @Test
    fun `未知结论按评论过处理而不是吞掉`() {
        // COMMENTED 与后端新增的未知值都落到「评论过」：结论徽章不能因此消失
        assertEquals(BrowseOwnedKey.STATE_REVIEW_COMMENTED, reviewStateKey("COMMENTED"))
        assertEquals(BrowseOwnedKey.STATE_REVIEW_COMMENTED, reviewStateKey("SOMETHING_NEW"))
        assertEquals(BrowseOwnedKey.STATE_REVIEW_COMMENTED, reviewStateKey(""))
    }

    // ── 提交详情逐行 diff 的分类 ──

    @Test
    fun `增删行按首字符分类`() {
        assertEquals(DiffTone.Add, diffToneOf("+added"))
        assertEquals(DiffTone.Remove, diffToneOf("-removed"))
        assertEquals(DiffTone.Plain, diffToneOf(" context"))
        assertEquals(DiffTone.Plain, diffToneOf("no prefix"))
        assertEquals(DiffTone.Plain, diffToneOf(""))
    }

    @Test
    fun `文件头不算增删行`() {
        // `+++` / `---` 以 + / - 开头，按增删行上色会把文件头染成绿 / 红
        assertEquals(DiffTone.FileHeader, diffToneOf("+++ b/app/src/Main.kt"))
        assertEquals(DiffTone.FileHeader, diffToneOf("--- a/app/src/Main.kt"))
        // 只有三个字符的文件头（无路径）同样算文件头
        assertEquals(DiffTone.FileHeader, diffToneOf("+++"))
        assertEquals(DiffTone.FileHeader, diffToneOf("---"))
    }

    @Test
    fun `hunk 头单独一类`() {
        // `@@` 不以 + / - 开头，但也不能落进 Plain（要单独上色）；带不带上下文尾巴都一样
        assertEquals(DiffTone.Hunk, diffToneOf("@@ -12,5 +14,7 @@"))
        assertEquals(DiffTone.Hunk, diffToneOf("@@"))
        assertEquals(DiffTone.Hunk, diffToneOf("@@ -1 +1 @@ fun main()"))
    }
}
