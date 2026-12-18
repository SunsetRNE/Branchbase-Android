package com.branchbase.uikit.adaptive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.unit.dp

class AdaptiveLayoutPolicyTest {

    private fun window(widthDp: Int) = WindowSpec(
        widthDp = widthDp,
        heightDp = 800,
        density = 2f,
        fontScale = 1f,
    )

    @Test
    fun `compact phone caps two-tab bar by cell width`() {
        val plan = AdaptiveLayoutPolicy.plan(window(360))
        val metrics = AdaptiveLayoutPolicy.metrics(plan.nav, itemCount = 2)

        // 2 × 72dp 格 + 上下 3dp 内边距：图标收到屏幕中间，不再隔着一整块屏幕
        // （2026-12-06 真机反馈「宽距偏松」：单格上限 96 → 72，整条栏 198 → 150dp）
        assertEquals(150f, metrics.barWidth.value, 0.01f)
        assertEquals(72f, metrics.cellWidth.value, 0.01f)
        assertEquals(1.0f, metrics.compression, 0.01f)
        assertTrue(metrics.barWidth <= plan.nav.maxWidth)
    }

    @Test
    fun `compact phone keeps six tabs inside screen`() {
        val plan = AdaptiveLayoutPolicy.plan(window(360))
        val metrics = AdaptiveLayoutPolicy.metrics(plan.nav, itemCount = 6)

        // 槽位多到 60dp 以下：仍保整条栏可用，图标降到下限（底栏已无文字可隐藏）。
        assertTrue(metrics.cellWidth < 60.dp)
        assertEquals(plan.nav.maxWidth, metrics.barWidth)
        assertEquals(18f, metrics.iconSize.value, 0.01f)
        assertTrue(metrics.compression in 0.60f..1.25f)
    }

    @Test
    fun `更紧的单格上限只收窄那一条栏_图标保持基准尺寸`() {
        val plan = AdaptiveLayoutPolicy.plan(window(360))
        // 仓库页底栏：单格 72 → 56dp，整条栏 366 → 286dp；上限与压缩基准一起传，图标不跟着缩
        val repo = AdaptiveLayoutPolicy.metrics(plan.nav, itemCount = 5, maxCellWidth = 56.dp, idealCellWidth = 56.dp)
        assertEquals(286f, repo.barWidth.value, 0.01f)
        assertEquals(56f, repo.cellWidth.value, 0.01f)
        assertEquals(1.0f, repo.compression, 0.01f)
        assertEquals(22f, repo.iconSize.value, 0.01f)
        // 只传上限、不传基准：图标跟着格宽缩到下限 18dp（引擎默认的口径）
        val squeezed = AdaptiveLayoutPolicy.metrics(plan.nav, itemCount = 5, maxCellWidth = 56.dp)
        assertEquals(18f, squeezed.iconSize.value, 0.01f)
        // 屏幕窄到格宽低于上限（300dp 屏：可用 270 / 5 = 54dp）才压图标
        val narrow = AdaptiveLayoutPolicy.plan(window(300))
        val tight = AdaptiveLayoutPolicy.metrics(narrow.nav, itemCount = 5, maxCellWidth = 56.dp, idealCellWidth = 56.dp)
        assertEquals(54f, tight.cellWidth.value, 0.01f)
        assertTrue(tight.iconSize < 22.dp)
        // 主界面 / 个人页不传，仍按引擎的档位值
        assertEquals(150f, AdaptiveLayoutPolicy.metrics(plan.nav, itemCount = 2).barWidth.value, 0.01f)
    }

    @Test
    fun `tablet caps bar width and keeps cells from stretching`() {
        val plan = AdaptiveLayoutPolicy.plan(window(1280))
        val twoTabs = AdaptiveLayoutPolicy.metrics(plan.nav, itemCount = 2)
        val sixTabs = AdaptiveLayoutPolicy.metrics(plan.nav, itemCount = 6)

        assertTrue(twoTabs.barWidth <= plan.nav.maxWidth)
        // 平板单格上限 96：2 槽位整条栏 198dp（正好是手机 2 槽位收紧前的那一档）。
        assertEquals(198f, twoTabs.barWidth.value, 0.01f)
        // 1280dp 平板上 6 槽位最多只能用 560dp，而不是整宽等分。
        assertEquals(560f, sixTabs.barWidth.value, 0.01f)
        assertEquals(92.33f, sixTabs.cellWidth.value, 0.01f)
        assertTrue(sixTabs.iconSize <= 26.dp)
    }

    @Test
    fun `medium window uses capped bar and tablet content width`() {
        val plan = AdaptiveLayoutPolicy.plan(window(600))
        val metrics = AdaptiveLayoutPolicy.metrics(plan.nav, itemCount = 4)

        assertEquals(560f, plan.nav.maxWidth.value, 0.01f)
        // 4 槽位 × 96dp + 6dp 内边距 = 390dp（收紧前是 4 × 120 + 6 = 486dp）
        assertEquals(390f, metrics.barWidth.value, 0.01f)
        assertEquals(720f, plan.content.maxWidth?.value ?: 0f, 0.01f)
        assertEquals(24f, plan.content.horizontalPadding.value, 0.01f)
    }

    @Test
    fun `compact content is unbounded and tablet content is readable width`() {
        assertNull(AdaptiveLayoutPolicy.plan(window(360)).content.maxWidth)
        assertEquals(840f, AdaptiveLayoutPolicy.plan(window(1280)).content.maxWidth?.value ?: 0f, 0.01f)
        assertEquals(32f, AdaptiveLayoutPolicy.plan(window(1280)).content.horizontalPadding.value, 0.01f)
    }

    @Test
    fun `portrait tablet uses narrower content than landscape`() {
        val portrait = AdaptiveLayoutPolicy.plan(WindowSpec(900, 1200, 2f, 1f))
        val landscape = AdaptiveLayoutPolicy.plan(WindowSpec(1280, 800, 2f, 1f))

        assertEquals(760f, portrait.content.maxWidth?.value ?: 0f, 0.01f)
        assertEquals(840f, landscape.content.maxWidth?.value ?: 0f, 0.01f)
        assertEquals(48f, portrait.nav.height.value, 0.01f)
    }

    @Test
    fun `phone landscape keeps the 48dp bar and only tightens its gap`() {
        val plan = AdaptiveLayoutPolicy.plan(WindowSpec(800, 360, 2f, 1f))

        // 宽度是 Medium（600–839），高度紧凑：栏高不再单独收窄（已经是 48dp 档），
        // 只把上下留白从 8dp 收到 4dp，给正文腾高度。
        assertEquals(48f, plan.nav.height.value, 0.01f)
        assertEquals(42f, plan.nav.pillHeight.value, 0.01f)
        assertEquals(4f, plan.nav.verticalSlot.value, 0.01f)
        assertEquals(720f, plan.content.maxWidth?.value ?: 0f, 0.01f)
    }

    @Test
    fun `all bottom bars share the same height`() {
        // 2026-11-25 的整体比例：原生栏 80 → 48（-2/5），玻璃栏 64 → 48（-1/4），
        // 个人页 / 仓库页整宽栏 60 / 56 → 48 —— 四者同高，页面之间切栏不再跳。
        // 2026-12-06 起整宽栏删除、三处底栏统一为悬浮形态（实心 / 玻璃两种材质），
        // 「同高」由**同一个引擎值**保证：两种材质读的是同一个 nav.height / pillHeight。
        val phones = listOf(360, 600, 800, 1280).map { AdaptiveLayoutPolicy.plan(window(it)) }
        phones.forEach { plan ->
            assertEquals(48f, plan.nav.height.value, 0.01f)
            assertEquals(42f, plan.nav.pillHeight.value, 0.01f)
        }
    }
}
