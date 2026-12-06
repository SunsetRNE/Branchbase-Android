package com.branchbase.ui.theme

import androidx.compose.ui.unit.dp
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.ShadowLayer
import com.branchbase.uikit.theme.ShadowRule
import com.branchbase.uikit.theme.sigmaToMaskFilterRadius
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 四参数底线的**数值钉子**（`docs/specs/card-shadow-baseline.md` §3）。
 *
 * 钉三件事：
 * 1. 每个档位都合规（两层 / 模糊 ≥ 1.5 × 偏移 / 扩散 ≤ 0 / 每层 alpha ≤ 20%）；
 * 2. 「近的清楚，远的柔和」是**可比较的**关系，不是形容词（近层 blur 更小、alpha 更高、偏移更小）；
 * 3. 判定函数本身不是空转 —— 故意塞坏数据，必须逐条报出来。
 *
 * 第 3 条是这套测试的重点：只有前两条的话，把 `violations()` 写成 `emptyList()`
 * 也能全绿，规则就名存实亡了。
 */
class CardShadowSpecTest {

    @Test
    fun `每个档位都合规`() {
        CardShadowLevel.entries.forEach { level ->
            assertEquals("$level 有违规项：${level.violations()}", emptyList<String>(), level.violations())
        }
    }

    @Test
    fun `档位只有两档层数_Flat 例外`() {
        CardShadowLevel.entries.forEach { level ->
            val expected = if (level == CardShadowLevel.Flat) 0 else ShadowRule.LAYERS
            assertEquals("$level 层数", expected, level.layers.size)
        }
    }

    @Test
    fun `近的清楚远的柔和_翻译成三条可比较关系`() {
        CardShadowLevel.entries.filter { it.layers.size == 2 }.forEach { level ->
            val (near, far) = level.layers
            assertTrue("$level：近层模糊要更小", near.blur < far.blur)
            assertTrue("$level：近层要更实（alpha 更高）", near.alpha >= far.alpha)
            assertTrue("$level：近层贴得更近（偏移更小）", near.offsetY < far.offsetY)
        }
    }

    @Test
    fun `几何关系可以逐层验算`() {
        CardShadowLevel.entries.forEach { level ->
            level.layers.forEachIndexed { i, layer ->
                assertTrue(
                    "$level 第 ${i + 1} 层：模糊 ${layer.blur} 至少是偏移 ${layer.offsetY} 的 ${ShadowRule.MIN_BLUR_RATIO}×",
                    layer.blur >= layer.offsetY * ShadowRule.MIN_BLUR_RATIO,
                )
                assertTrue("$level 第 ${i + 1} 层：扩散不能为正", layer.spread <= ShadowRule.MAX_SPREAD)
                assertTrue(
                    "$level 第 ${i + 1} 层：alpha ${layer.alpha} 不得超过 ${ShadowRule.MAX_ALPHA}",
                    layer.alpha <= ShadowRule.MAX_ALPHA,
                )
            }
        }
    }

    @Test
    fun `档位越高_模糊越大`() {
        val ordered = listOf(
            CardShadowLevel.Subtle,
            CardShadowLevel.Card,
            CardShadowLevel.Float,
            CardShadowLevel.Sheet,
        )
        ordered.zipWithNext { low, high ->
            assertTrue(
                "$high 的近层模糊应大于 $low",
                high.layers[0].blur > low.layers[0].blur,
            )
            assertTrue(
                "$high 的远层模糊应大于 $low",
                high.layers[1].blur > low.layers[1].blur,
            )
        }
    }

    @Test
    fun `判定函数能抓到违规_不是空转`() {
        val tooSmallBlur = ShadowLayer(offsetY = 8.dp, blur = 4.dp, spread = 0.dp, alpha = 0.1f)
        assertTrue(
            "模糊低于 1.5× 偏移必须报错",
            ShadowRule.violations(tooSmallBlur).any { it.contains("模糊") },
        )

        val positiveSpread = ShadowLayer(offsetY = 4.dp, blur = 6.dp, spread = 2.dp, alpha = 0.1f)
        assertTrue(
            "扩散为正必须报错",
            ShadowRule.violations(positiveSpread).any { it.contains("扩散") },
        )

        val tooDark = ShadowLayer(offsetY = 4.dp, blur = 6.dp, spread = 0.dp, alpha = 0.5f)
        assertTrue(
            "alpha 超过 20% 必须报错",
            ShadowRule.violations(tooDark).any { it.contains("不透明度") },
        )

        val upward = ShadowLayer(offsetY = (-2).dp, blur = 6.dp, spread = 0.dp, alpha = 0.1f)
        assertTrue(
            "往上的偏移必须报错",
            ShadowRule.violations(upward).any { it.contains("偏移") },
        )

        val transparent = ShadowLayer(offsetY = 4.dp, blur = 6.dp, spread = 0.dp, alpha = 0f)
        assertTrue(
            "alpha=0 的层没有意义，必须报错",
            ShadowRule.violations(transparent).any { it.contains("不透明度") },
        )
    }

    @Test
    fun `模糊半径与 sigma 的换算是 CSS 语义`() {
        // CSS 模糊半径 = 2σ；Skia 的 radius ↔ sigma 换算必须能来回对上，
        // 否则设计稿上的 blur 到了 App 里会整体偏糊，「≥1.5×」的比值失真。
        listOf(3f, 6f, 10f, 18f, 32f).forEach { cssBlur ->
            val sigma = cssBlur / 2f
            val radius = sigmaToMaskFilterRadius(sigma)
            val roundTrip = 0.57735f * radius + 0.5f
            assertEquals("cssBlur=$cssBlur 的 sigma 往返", sigma, roundTrip, 0.001f)
        }
    }
}
