package com.branchbase.ui.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 应用监控面板的口径（纯 JVM）。
 *
 * 面板不写日志、不落盘，所以它的「正确性」全在这些纯函数上：
 * 没有帧时是不是 0%、几列方块、复制出去的四行长什么样。
 */
class AppMonitorSpecTest {

    @Test
    fun `没有帧时不是零`() {
        assertNull(overBudgetPercent(0, 0))
        assertEquals(0f, overBudgetPercent(0, 120)!!, 0.0001f)
    }

    @Test
    fun `超预算比例`() {
        assertEquals(0.8f, overBudgetPercent(1, 120)!!, 0.05f)
        assertEquals(100f, overBudgetPercent(240, 240)!!, 0.0001f)
    }

    @Test
    fun `颜色阈值`() {
        assertEquals(MonitorTone.OK, percentTone(null))
        assertEquals(MonitorTone.OK, percentTone(4.9f))
        assertEquals(MonitorTone.WARN, percentTone(5f))
        assertEquals(MonitorTone.BAD, percentTone(10f))
    }

    @Test
    fun `主段并列取靠前`() {
        assertEquals(2, dominantPartIndex(doubleArrayOf(1.0, 2.0, 3.0, 3.0)))
        assertEquals(0, dominantPartIndex(doubleArrayOf(4.0, 1.0)))
        assertEquals(-1, dominantPartIndex(doubleArrayOf(0.0, 0.0)))
        assertEquals(-1, dominantPartIndex(null))
        assertEquals(-1, dominantPartIndex(doubleArrayOf()))
    }

    @Test
    fun `九项数组只在前八段里选主段`() {
        // FrameWatch 的原始分段数组第 9 项是 TOTAL_DURATION（必然最大）；
        // 面板只有 8 个阶段名，427 在这里 names[8] 越界闪退。
        val withTotal = doubleArrayOf(1.0, 2.0, 10.0, 3.0, 4.0, 5.0, 6.0, 7.0, 99.0)
        assertEquals(2, dominantPartIndex(withTotal))
    }

    @Test
    fun `内存单位`() {
        assertEquals("190 MB", formatMemoryKb(190L * 1024L))
        assertEquals("2.5 GB", formatMemoryKb((2.5 * 1024 * 1024).toLong()))
        assertEquals("—", formatMemoryKb(0L))
        assertEquals("5.4 GB", formatGb((5.4 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun `方块断点`() {
        assertEquals(2, tileColumns(360, 1.0f))
        assertEquals(2, tileColumns(400, 1.2f))
        assertEquals(1, tileColumns(320, 1.0f))
        assertEquals(1, tileColumns(412, 1.3f))
        assertEquals(1, tileColumns(339, 1.0f))
        assertEquals(2, tileColumns(340, 1.0f))
    }

    private fun facts(
        percent: Float? = 8.0f,
        firstFrameMs: Double? = 164.7,
    ) = DigestFacts(
        version = "2.0.1",
        android = "Android 16 (API 36)",
        hz = 120.0,
        percent = percent,
        worstMs = 138.4,
        dominant = "绘制 61.5ms",
        pssKb = 190L * 1024L,
        heapUsedMb = 96,
        heapMaxMb = 512,
        availGb = 5.4,
        totalGb = 12.0,
        threads = 62,
        hangMs = 0L,
        errors = 2,
        firstFrameMs = firstFrameMs,
    )

    @Test
    fun `诊断摘要四行`() {
        val lines = diagnosticsDigest(facts()).lines()
        assertEquals(4, lines.size)
        assertTrue(lines[0].startsWith("应用监控"))
        assertTrue(lines[0].contains("2.0.1"))
        assertTrue(lines[1].contains("120Hz"))
        assertTrue(lines[1].contains("超预算 8.0%"))
        assertTrue(lines[2].contains("190 MB"))
        assertTrue(lines[2].contains("96/512MB"))
        assertTrue(lines[3].contains("线程 62"))
        assertTrue(lines[3].contains("首帧 164.7ms"))
        assertFalse(lines.any { it.contains("token", ignoreCase = true) })
        assertFalse(lines.any { it.contains("Bearer", ignoreCase = true) })
    }

    @Test
    fun `摘要的空值写未检查`() {
        val lines = diagnosticsDigest(facts(percent = null, firstFrameMs = null)).lines()
        assertTrue(lines[1].contains("超预算 —"))
        assertTrue(lines[3].contains("首帧 未检查"))
    }

    @Test
    fun `摘要把卡顿写成秒`() {
        val lines = diagnosticsDigest(facts().copy(hangMs = 4_200)).lines()
        assertTrue(lines[3].contains("卡顿 4.2s"))
    }

    @Test
    fun `一位小数不补零`() {
        assertEquals("16", formatOneDecimal(16.0))
        assertEquals("16.4", formatOneDecimal(16.4))
        assertEquals("8", formatOneDecimal(8.0))
    }
}
