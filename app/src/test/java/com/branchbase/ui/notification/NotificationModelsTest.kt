package com.branchbase.ui.notification

import com.branchbase.R
import com.branchbase.uikit.LocalizedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 通知**展示口径**里读壳 `R` 的那几条（类型短名 / 相对时间）。
 *
 * M3 起模型层（原始字段 + 解析 + 查询串 + 折叠 + 派生规则）搬进了 `:messages`，那部分钉子跟着走了
 * （模块的 `NotificationModelsTest`）；这里只剩必须读 `:app` 的 `R` 的两条口径：
 * 1. **类型短名**：未知类型必须原样透出（没有资源 → `null`），不吞掉后端新增类型；
 * 2. **相对时间**：快照/缓存会让解析期算好的相对时间失真，因此必须由原始时间戳在渲染期算。
 *
 * 消息首屏的**取数口径**（开关 / 窗口 / 401 自愈 / 兜底）在模块的 `MessageGuardianTest`。
 */
class NotificationModelsTest {

    // ───────────────── 类型短名（改造前既有） ─────────────────
    //
    // ⚠️ 断言的是**资源 ID**，不是文案：模型层已经不再持有中文字符串
    // （`typeShortNameRes` 返回 `@StringRes Int`），文案在 `values*/strings.xml` 里。
    // 断言 ID 与断言文案等价 —— 都钉住了「这个类型 → 这个名字」的映射，
    // 而且不会因为改了译文就红。

    @Test
    fun `长名映射为短名`() {
        assertEquals(R.string.notif_type_short_pr, typeShortNameRes("PullRequest"))
        assertEquals(R.string.notif_type_short_discussion, typeShortNameRes("Discussion"))
        assertEquals(R.string.notif_type_short_release, typeShortNameRes("Release"))
        assertEquals(R.string.notif_type_short_commit, typeShortNameRes("Commit"))
    }

    @Test
    fun `三种 CI 类型统一显示为工作流`() {
        assertEquals(R.string.notif_type_short_workflow, typeShortNameRes("CheckSuite"))
        assertEquals(R.string.notif_type_short_workflow, typeShortNameRes("CheckRun"))
        assertEquals(R.string.notif_type_short_workflow, typeShortNameRes("WorkflowRun"))
    }

    @Test
    fun `两种安全警报统一显示为安全`() {
        assertEquals(R.string.notif_type_short_security, typeShortNameRes("RepositoryVulnerabilityAlert"))
        assertEquals(R.string.notif_type_short_security, typeShortNameRes("RepositoryAdvisory"))
    }

    @Test
    fun `Issue 本身够短_保持原样`() {
        assertNull("Issue 没有专属短名资源，应由调用方原样透出", typeShortNameResOrNull("Issue"))
    }

    @Test
    fun `未知类型原样返回_不吞掉新类型`() {
        assertNull("未知类型必须回落到原值而不是被吞掉", typeShortNameResOrNull("SomethingNew"))
        assertNull("空串同样没有专属资源", typeShortNameResOrNull(""))
    }

    // ───────────────── 相对时间（渲染期） ─────────────────

    /**
     * 钉住一档相对时间用的是**哪条资源、什么数量、按什么顺序传参**，而不是文案本身。
     *
     * 这里原来是 `assertEquals("刚刚", relativeTimeOf(...))` 这种**钉字面量**的写法 ——
     * 文案一抽成资源就整片假红（`i18n-migration` 的坑表里记着这一条）。
     * 现在断言资源 ID 与 quantity：「哪一档走哪条资源」这个语义照样钉住，
     * 而改措辞、再抽取都不会动它。排版与两种语言的占位符一致性由
     * `tools/i18n/check-i18n.py` 负责。
     */
    private fun assertTime(res: Int, quantity: Int?, args: List<Any>, actual: LocalizedText) {
        assertEquals("用错了资源", res, actual.res)
        assertEquals("复数量词不对", quantity, actual.quantity)
        assertEquals("参数顺序/个数不对", args, actual.args)
    }

    @Test
    fun `相对时间由时间戳在渲染期计算`() {
        val now = 1_700_000_000_000L
        assertTime(R.string.relative_just_now, null, emptyList(), relativeTimeOf(now - 30_000, now))
        // 「N 分钟前」是 plurals：quantity 决定英文取 one 还是 other，参数决定填进去的数字
        assertTime(R.plurals.relative_minutes, 5, listOf(5L), relativeTimeOf(now - 5 * 60_000, now))
        assertTime(R.plurals.relative_hours, 3, listOf(3L), relativeTimeOf(now - 3 * 3_600_000, now))
        assertTime(R.string.relative_yesterday, null, emptyList(), relativeTimeOf(now - 26 * 3_600_000, now))
        assertTime(R.plurals.relative_days, 2, listOf(2L), relativeTimeOf(now - 50 * 3_600_000, now))
        // 时间戳缺失时不显示「1970 年」这类噪声：res=0 + raw="" ⇒ 解析为空串
        assertEquals(0, relativeTimeOf(0, now).res)
        assertEquals("", relativeTimeOf(0, now).raw)
    }
}
