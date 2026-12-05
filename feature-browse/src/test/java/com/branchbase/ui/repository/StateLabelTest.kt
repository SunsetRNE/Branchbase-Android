package com.branchbase.ui.repository

import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseTextKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * `stateLabelKeyOrNull` 的分类钉子（versionCode 458 / B6b 随代码搬进 `:feature-browse`）。
 *
 * ## 为什么钉**键**而不是文案
 *
 * 这个函数以前直接返回中文（`"开启"` / `"已关闭"` / `"已合并"` / `"草稿"`），
 * 于是 Issue/PR 列表里「星标者 / 分支 / 提交」都是中文，唯独状态是英文 —— 它压根没走资源。
 *
 * 改成返回键之后，测试断言键：既钉住「哪个状态走哪条分支」这个**语义**，
 * 又不会在改措辞、再抽取一次的时候假红。钉字面量的测试每抽取一次假红一次，
 * 见 `docs/specs/i18n-migration.md` 的坑表。
 *
 * 四个状态分属两族键：「开启 / 草稿」只在模块里渲染（独占键，模块读自己的资源），
 * 「已关闭 / 已合并」壳里另有调用点（共享键，壳映射）—— 归属由 `BrowseTextShellTest` 与
 * `BrowseOwnedTextTest` 分别钉住。
 *
 * ## 未知状态必须是 null
 *
 * 调用方 `stateLabelOf` 据此**原样透出**后端的原始值。后端新增 `queued` 这类状态时，
 * 列表里应该显示 `queued` 本身，而不是空一格、也不是猜成「开启」。
 */
class StateLabelTest {

    @Test
    fun `已知状态各自映射到自己的键`() {
        assertEquals(BrowseOwnedKey.STATE_OPEN, stateLabelKeyOrNull("open"))
        assertEquals(BrowseTextKey.STATE_CLOSED, stateLabelKeyOrNull("closed"))
        assertEquals(BrowseTextKey.STATE_MERGED, stateLabelKeyOrNull("merged"))
        assertEquals(BrowseOwnedKey.STATE_DRAFT, stateLabelKeyOrNull("draft"))
    }

    @Test
    fun `状态匹配不区分大小写`() {
        assertEquals(BrowseOwnedKey.STATE_OPEN, stateLabelKeyOrNull("OPEN"))
        assertEquals(BrowseTextKey.STATE_MERGED, stateLabelKeyOrNull("Merged"))
        assertEquals(BrowseOwnedKey.STATE_DRAFT, stateLabelKeyOrNull("DrAfT"))
    }

    @Test
    fun `未知状态返回 null 交给调用方原样透出`() {
        assertNull(stateLabelKeyOrNull("queued"))
        assertNull(stateLabelKeyOrNull(""))
    }
}
