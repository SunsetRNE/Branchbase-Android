package com.branchbase.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * OAuth Device Flow 事务状态机的钉子（2.0.0 / versionCode 397）。
 *
 * 这些是「真机上才炸、而且炸得很难查」的边界：
 * - 设备码过期后还在轮询；
 * - 用户返回上一页后，上一轮协程的下一次轮询才成功 —— 迟到的 token 不能落库；
 * - 同一轮被消费两次（GitHub 侧设备码一次性）；
 * - 已登录时没有「添加账号」意图却能发起登录。
 *
 * 全部用注入时钟，不 sleep：TTL 是 10 分钟，真等会拖死测试。
 */
class OAuthStateMachineTest {

    private var nowMs = 1_700_000_000_000L

    /** 每次调用产生不同的 32 字节（256 bit），保证 `begin` 两次的 flowId 不同。 */
    private fun machine(): OAuthStateMachine {
        var counter = 0
        return OAuthStateMachine(
            now = { nowMs },
            randomBytes = {
                counter += 1
                ByteArray(32) { i -> (counter * 31 + i).toByte() }
            },
        )
    }

    private fun begin(
        m: OAuthStateMachine,
        intent: OAuthIntent = OAuthIntent.SIGN_IN,
        expiresInSec: Long = 900L,
        intervalSec: Long = 5L,
    ) = m.begin(
        intent = intent,
        deviceCode = "device-code-1",
        userCode = "WDJB-MJHT",
        verificationUri = "https://github.com/login/device",
        expiresInSec = expiresInSec,
        intervalSec = intervalSec,
    )

    @Test
    fun `flowId 是 256 bit 且每轮不同`() {
        val m = machine()
        val a = begin(m)
        val b = begin(m)
        assertEquals("hex 编码 32 字节应为 64 个字符", 64, a.flowId.length)
        assertTrue("flowId 只应含小写十六进制：${a.flowId}", a.flowId.matches(Regex("[0-9a-f]{64}")))
        assertNotEquals("重试必须是新的一轮", a.flowId, b.flowId)
    }

    @Test
    fun `TTL 取_10_分钟与服务端有效期的小值`() {
        val m = machine()
        val longLived = begin(m, expiresInSec = 900L)
        assertEquals(
            "服务端 15 分钟也要收到本机 10 分钟上限",
            nowMs + OAuthStateMachine.TTL_MS,
            longLived.expiresAtMs,
        )

        val shortLived = begin(m, expiresInSec = 60L)
        assertEquals("服务端更短时听服务端", nowMs + 60_000L, shortLived.expiresAtMs)
    }

    @Test
    fun `轮询间隔不低于_5_秒`() {
        val m = machine()
        assertEquals(5L, begin(m, intervalSec = 1L).intervalSec)
        assertEquals(7L, begin(m, intervalSec = 7L).intervalSec)
    }

    @Test
    fun `单次消费_第二次拿不到且设备码已清零`() {
        val m = machine()
        val flow = begin(m)
        assertEquals("device-code-1", m.deviceCodeFor(flow.flowId))

        val first = m.consume(flow.flowId)
        assertEquals("WDJB-MJHT", first?.userCode)
        assertNull("同一轮只能消费一次", m.consume(flow.flowId))
        assertNull("消费后设备码必须清掉", m.deviceCodeFor(flow.flowId))
        assertNull(m.active(flow.flowId))
    }

    @Test
    fun `过期后不可见_不可消费_设备码清掉`() {
        val m = machine()
        val flow = begin(m, expiresInSec = 900L)

        nowMs += OAuthStateMachine.TTL_MS - 1
        assertTrue("最后一毫秒仍然有效", m.active(flow.flowId) != null)
        assertEquals("device-code-1", m.deviceCodeFor(flow.flowId))

        nowMs += 1
        assertNull("到点即过期", m.active(flow.flowId))
        assertNull("过期后不能再取设备码（否则会拿死码继续轮询）", m.deviceCodeFor(flow.flowId))
        assertNull("过期后不能消费（迟到的 token 不许落库）", m.consume(flow.flowId))
    }

    @Test
    fun `取消后旧流程的迟到结果被拒绝`() {
        val m = machine()
        val old = begin(m)
        val new = begin(m)

        // 旧 flowId 在新一轮开始后失效
        assertNull(m.active(old.flowId))
        assertNull(m.consume(old.flowId))
        assertEquals("device-code-1", m.deviceCodeFor(new.flowId))

        // 用户点返回：取消当前轮，轮询协程下一轮拿不到设备码
        assertTrue(m.cancel(new.flowId))
        assertNull(m.deviceCodeFor(new.flowId))
        assertNull(m.consume(new.flowId))
        assertFalse("重复取消不影响别的轮次", m.cancel(new.flowId))
    }

    @Test
    fun `flowId_必须逐字相等_不接受前缀`() {
        val m = machine()
        val flow = begin(m)
        val nearMiss = flow.flowId.dropLast(1)
        assertNull(m.active(nearMiss))
        assertNull(m.consume(nearMiss))
        assertNull(m.deviceCodeFor(nearMiss))
        assertTrue("原 flowId 不受影响", m.active(flow.flowId) != null)
    }

    @Test
    fun `已登录时只有添加账号意图能开新流程`() {
        val m = machine()
        assertTrue("未登录：普通登录允许", m.canBegin(OAuthIntent.SIGN_IN, loggedIn = false))
        assertTrue("已登录 + 添加账号：允许", m.canBegin(OAuthIntent.ADD_ACCOUNT, loggedIn = true))
        assertFalse("已登录 + 普通登录：拒绝", m.canBegin(OAuthIntent.SIGN_IN, loggedIn = true))
    }

    @Test
    fun `clear_清空一切`() {
        val m = machine()
        val flow = begin(m)
        m.clear()
        assertNull(m.active(flow.flowId))
        assertNull(m.deviceCodeFor(flow.flowId))
        assertNull(m.consume(flow.flowId))
    }
}
