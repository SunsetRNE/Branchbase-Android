package com.branchbase.ui.navigation

import com.branchbase.ui.theme.UiProfileRuntime
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 覆盖弹簧的**落定时间**与「旧页保持」的一致性。
 *
 * 这条钉子的来历（2026-11-30 用户反馈）：「coverForward 里旧页 400ms 就 1ms 闪没了，
 * 那时候边上还留着十几像素缝隙，尾段就会觉得闪/抖一下」。根因是 `HOLD_MS` 是手写常数，
 * 而它必须等于弹簧真正停下来的时刻 —— 参数一改就对不上，且不报错、不崩，只有真机看得出来。
 *
 * 现在 `holdMs` 由 [springSettleMs] 解析求出。这里做两件事：
 * 1. 用**数值积分**复算解析解（公式写错 / 参数分了家会红）；
 * 2. 钉住「旧页保持 ≥ 落定」与两档的相对关系（减弱档必须更快、不过冲）。
 */
class CoverMotionTest {

    @Before
    fun reset() {
        UiProfileRuntime.init("standard")
    }

    @After
    fun resetAfter() {
        UiProfileRuntime.init("standard")
    }

    /**
     * 单位阶跃响应：`x'' + 2ζωx' + ω²x = ω²`，从 `x=0, x'=0` 起步。
     *
     * 半隐式欧拉（dt=0.1ms）足够：这是一条二阶线性系统，误差远小于我们要对比的 10~30ms 容差。
     * 返回「此后永不超过 ε」的第一个时刻（ms）。
     */
    private fun simulateSettleMs(zeta: Float, stiffness: Float, epsilon: Float): Int {
        val dt = 0.0001 // 0.1ms，单位：秒
        val omega = kotlin.math.sqrt(stiffness)
        var x = 0.0
        var v = 0.0
        var lastOut = 0.0
        var t = 0.0
        val limit = 3.0 // 3s 内一定落定；超出说明参数不是欠阻尼
        while (t < limit) {
            val a = omega * omega * (1.0 - x) - 2.0 * zeta * omega * v
            v += a * dt
            x += v * dt
            t += dt
            if (abs(x - 1.0) > epsilon) lastOut = t
        }
        return kotlin.math.ceil(lastOut * 1000.0).toInt()
    }

    @Test
    fun `解析解与数值积分一致_标准档`() {
        val analytic = springSettleMs(
            CoverMotion.STANDARD_DAMPING_RATIO,
            CoverMotion.STANDARD_STIFFNESS,
        )
        val simulated = simulateSettleMs(
            CoverMotion.STANDARD_DAMPING_RATIO,
            CoverMotion.STANDARD_STIFFNESS,
            epsilon = 0.005f,
        )
        assertTrue(
            "解析解（$analytic ms）必须覆盖数值积分的落定点（$simulated ms）：它是包络上界，" +
                "旧页保持靠它兜底，宁可多留 10ms 也不能收早",
            analytic >= simulated - 2,
        )
        // 包络是**保守上界**：真实响应进入 ±0.5% 带比包络早约 60–90ms（相位那一下）。
        // 差得更多说明公式 / 参数分了家（例如 ζ 或刚度只改了一处）。
        assertTrue(
            "解析上界与数值落定不该差太远（analytic=$analytic, simulated=$simulated）",
            abs(analytic - simulated) <= 120,
        )
    }

    @Test
    fun `解析解与数值积分一致_减弱档`() {
        val analytic = springSettleMs(
            CoverMotion.REDUCED_DAMPING_RATIO,
            CoverMotion.REDUCED_STIFFNESS,
        )
        val simulated = simulateSettleMs(
            CoverMotion.REDUCED_DAMPING_RATIO,
            CoverMotion.REDUCED_STIFFNESS,
            epsilon = 0.005f,
        )
        assertTrue(analytic >= simulated - 2)
        assertTrue(abs(analytic - simulated) <= 120)
    }

    @Test
    fun `标准档过冲小于半屏百分比_不再有「冲过头再弹回来」`() {
        // 用户反馈：「330ms 冲过头 20 多像素再弹回来」。过冲 = exp(-πζ/√(1-ζ²))。
        val zeta = CoverMotion.STANDARD_DAMPING_RATIO
        val overshoot = kotlin.math.exp(-Math.PI * zeta / kotlin.math.sqrt(1f - zeta * zeta))
        assertTrue(
            "标准档过冲必须 ≤ 0.5%（1264px 上 ≤ 6px）：实测值 $overshoot",
            overshoot <= 0.005,
        )
        assertTrue("仍然要是欠阻尼（有点「盖上来」的手感，不是 tween）", overshoot > 0.0005)
    }

    @Test
    fun `旧页保持等于标准档落定_并向上取整到 8ms`() {
        val settle = springSettleMs(
            CoverMotion.STANDARD_DAMPING_RATIO,
            CoverMotion.STANDARD_STIFFNESS,
        )
        assertEquals("HOLD 必须由落定时间算出来，不再是手写常数", ((settle + 7) / 8) * 8, CoverMotion.HOLD_MS)
        assertEquals("标准档 holdMs 就是 HOLD_MS", CoverMotion.HOLD_MS, CoverMotion.holdMs())
    }

    @Test
    fun `减弱档更快且几乎不过冲`() {
        val standard = springSettleMs(
            CoverMotion.STANDARD_DAMPING_RATIO,
            CoverMotion.STANDARD_STIFFNESS,
        )
        val reduced = springSettleMs(
            CoverMotion.REDUCED_DAMPING_RATIO,
            CoverMotion.REDUCED_STIFFNESS,
        )
        assertTrue("减弱档必须比标准档落定更快（$reduced vs $standard）", reduced < standard)
        assertTrue("减弱档的 ζ 必须比标准档更接近 1", CoverMotion.REDUCED_DAMPING_RATIO > CoverMotion.STANDARD_DAMPING_RATIO)
        assertTrue("减弱档刚度必须更高", CoverMotion.REDUCED_STIFFNESS > CoverMotion.STANDARD_STIFFNESS)
    }
}
