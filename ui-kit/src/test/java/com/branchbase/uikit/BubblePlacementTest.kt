package com.branchbase.uikit

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 气泡落位的三条规则（纯函数部分）。
 *
 * 这三条正是「提示往上飘 / 被窗口切掉 / 被锚点夹住」那一类问题的解药，而它们全是**肉眼才看得见**的：
 * 顶栏图标离窗口顶只有 8dp，气泡一旦放上方就落进状态栏 —— 没人写单测的话，下一次改版又会把它改回去。
 * 所以把「放哪」抽成可单测的纯函数：宿主只负责把窗口尺寸与锚点包围盒喂进来。
 *
 * 坐标一律是**宿主层（= 窗口内容区）的 px**，不是屏幕 px —— App 没有开 edge-to-edge，
 * 窗口顶就是状态栏下沿，按屏幕算会把气泡放到窗口外。
 */
class BubblePlacementTest {

    // 锚点 34dp、气泡约 19dp、缝 2dp：统一用一组接近真机的数字（density 4.0 → 1dp = 4px）
    private val anchorHeight = 136
    private val bubbleHeight = 72
    private val gap = 8
    private val margin = 32

    @Test
    fun `上方放得下就放上方`() {
        assertEquals(
            BubbleSide.Above,
            bubbleSide(
                anchorTop = 400,
                anchorBottom = 400 + anchorHeight,
                bubbleHeight = bubbleHeight,
                gap = gap,
                containerHeight = 2400,
                preference = BubblePreference.Auto,
            ),
        )
    }

    @Test
    fun `上方放不下就翻到下方`() {
        // 顶栏图标：锚点上沿离窗口顶只有 8dp（32px），气泡放上方必然落进状态栏那条带子
        assertEquals(
            BubbleSide.Below,
            bubbleSide(
                anchorTop = 32,
                anchorBottom = 32 + anchorHeight,
                bubbleHeight = bubbleHeight,
                gap = gap,
                containerHeight = 2400,
                preference = BubblePreference.Auto,
            ),
        )
    }

    @Test
    fun `两边都放不下取剩余空间大的一侧`() {
        // 上方缺 40px、下方缺 16px → 下方（两边都是负的才走这一支；
        // 只要上方放得下（roomAbove ≥ 0）就仍然放上方，那是上一条用例）
        assertEquals(
            BubbleSide.Below,
            bubbleSide(
                anchorTop = 40,
                anchorBottom = 40 + anchorHeight,
                bubbleHeight = bubbleHeight,
                gap = gap,
                containerHeight = 240,
                preference = BubblePreference.Auto,
            ),
        )
        // 上方缺 20px、下方缺 36px → 上方
        assertEquals(
            BubbleSide.Above,
            bubbleSide(
                anchorTop = 60,
                anchorBottom = 60 + anchorHeight,
                bubbleHeight = bubbleHeight,
                gap = gap,
                containerHeight = 240,
                preference = BubblePreference.Auto,
            ),
        )
    }

    @Test
    fun `显式偏好优先于空间判定`() {
        // 调用方比宿主更清楚（例如「这条提示必须压在按钮下面」）
        assertEquals(
            BubbleSide.Below,
            bubbleSide(400, 400 + anchorHeight, bubbleHeight, gap, 2400, BubblePreference.Below),
        )
        assertEquals(
            BubbleSide.Above,
            bubbleSide(32, 32 + anchorHeight, bubbleHeight, gap, 2400, BubblePreference.Above),
        )
    }

    @Test
    fun `横向以锚点居中`() {
        assertEquals(426, bubbleX(anchorCenterX = 500, bubbleWidth = 148, containerWidth = 1000, margin = margin))
    }

    @Test
    fun `横向夹进窗口`() {
        // 贴左边：不让它越出左边缘
        assertEquals(margin, bubbleX(anchorCenterX = 60, bubbleWidth = 148, containerWidth = 1000, margin = margin))
        // 贴右边：最右那枚图标的长提示不许越出右边缘
        assertEquals(
            1000 - margin - 148,
            bubbleX(anchorCenterX = 980, bubbleWidth = 148, containerWidth = 1000, margin = margin),
        )
    }

    @Test
    fun `纵向按落位摆放并夹回窗口`() {
        // 上方：锚点上沿 − 缝 − 气泡高
        assertEquals(
            400 - gap - bubbleHeight,
            bubbleY(BubbleSide.Above, 400, 400 + anchorHeight, bubbleHeight, gap, containerHeight = 2400),
        )
        // 下方：锚点下沿 + 缝
        assertEquals(
            32 + anchorHeight + gap,
            bubbleY(BubbleSide.Below, 32, 32 + anchorHeight, bubbleHeight, gap, containerHeight = 2400),
        )
        // 两边都放不下时也不越出窗口（宁可压住锚点，也不画到窗口外被系统盖掉）
        assertEquals(0, bubbleY(BubbleSide.Above, 40, 40 + anchorHeight, bubbleHeight, gap, containerHeight = 300))
        assertEquals(
            200 - bubbleHeight,
            bubbleY(BubbleSide.Below, 40, 40 + anchorHeight, bubbleHeight, gap, containerHeight = 200),
        )
    }
}
