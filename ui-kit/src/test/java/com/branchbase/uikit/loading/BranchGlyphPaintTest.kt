package com.branchbase.uikit.loading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分支字形绘制状态的**纯函数**钉子（[pullPaint] / [waitingPaint]）。
 *
 * 画的那一层（`BranchGlyph`）是 Canvas，JVM 单测里跑不了；状态怎么算全在这两个函数里，所以钉这里。
 * 三条最容易被改坏的约定：
 *
 * 1. 下拉时点亮段**从基点长到进度处**，拉过头不再变长（`distanceFraction` 可以 > 1）；
 * 2. 光点跟着点亮段淡入，不在 0 处突然出现一颗点；
 * 3. 等待循环从空开始、到分支端点结束，中段带着拖尾 —— 登录引导与下拉刷新共用这一条。
 */
class BranchGlyphPaintTest {

    // ── 下拉：点亮段跟手 ──

    @Test
    fun `没拉时什么都不点亮`() {
        val paint = pullPaint(0f)
        assertEquals(WAITING_BASE_ALPHA, paint.baseAlpha, 0f)
        assertFalse("litEnd <= litStart 时字形不画点亮段", paint.litEnd > paint.litStart)
        assertEquals(0f, paint.headAlpha, 0f)
    }

    @Test
    fun `点亮段从基点长到进度处`() {
        val paint = pullPaint(0.5f)
        assertEquals(0f, paint.litStart, 0f)
        assertEquals(0.5f, paint.litEnd, 1e-6f)
        assertEquals(1f, paint.headAlpha, 1e-6f)
    }

    @Test
    fun `拉过头不再变长`() {
        assertEquals(1f, pullPaint(1.6f).litEnd, 0f)
        assertEquals(1f, pullPaint(Float.POSITIVE_INFINITY).litEnd, 0f)
        assertEquals(0f, pullPaint(-0.4f).litEnd, 0f)
    }

    @Test
    fun `光点随点亮段淡入`() {
        assertEquals(0.5f, pullPaint(0.03f).headAlpha, 1e-6f)
        assertEquals(1f, pullPaint(0.06f).headAlpha, 1e-6f)
    }

    @Test
    fun `越阈值的环原样交给字形`() {
        assertEquals(0.4f, pullPaint(1f, ring = 0.4f).ring, 0f)
    }

    // ── 等待 / 刷新循环 ──

    @Test
    fun `一圈从空开始到端点结束`() {
        val start = waitingPaint(0f)
        assertFalse("起点不画点亮段", start.litEnd > start.litStart)
        assertEquals(0f, start.headAlpha, 0f)

        val end = waitingPaint(1f)
        assertEquals(1f, end.litEnd, 0f)
        assertEquals("到头时光点已经淡出", 0f, end.headAlpha, 1e-6f)
    }

    @Test
    fun `中段带着拖尾走`() {
        val paint = waitingPaint(0.5f)
        assertTrue(paint.litEnd > paint.litStart)
        assertEquals(1f, paint.headAlpha, 0f)
        // 拖尾长度 = 路径的 6.5 / (12 + 9π/2)，按点亮段终点算（起点不为负时）
        val total = 12f + 9f * (Math.PI.toFloat() / 2f)
        assertEquals(6.5f / total, paint.litEnd - paint.litStart, 1e-4f)
    }

    @Test
    fun `刷新第一帧可以全亮起步`() {
        // 松手那一下路径是全亮的：刷新第一帧用 baseAlpha = 1 接住，再退回 30%（见 BranchRefreshIndicator）。
        assertEquals(1f, waitingPaint(0f, baseAlpha = 1f).baseAlpha, 0f)
        assertEquals(WAITING_BASE_ALPHA, waitingPaint(0.5f).baseAlpha, 0f)
    }

    @Test
    fun `越界的位置被夹回一圈之内`() {
        assertEquals(waitingPaint(0f).litEnd, waitingPaint(-1f).litEnd, 0f)
        assertEquals(waitingPaint(1f).litEnd, waitingPaint(2f).litEnd, 0f)
    }
}
