package com.branchbase.terminal

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [OutputGate] 的钉子：主线程处理消息时写线程不碰模拟器、写线程喂着时主线程等它喂完、
 * 会话结束后写线程不再喂、观测不到消息起止时退回主线程喂。
 *
 * 放在 `:app` 的单测里是因为 CI 的 android job 只跑 `:app` 的单测（与 [StickyModifiersTest] 同款理由）。
 */
class OutputGateTest {

    private val forever = TimeUnit.SECONDS.toNanos(10)

    /** 空闲观测模式下的闸门：`postToMain` 不该被用到，投了就说明走错了路。 */
    private fun idleGate(waitNanos: Long = forever) = OutputGate(
        idleDetection = { true },
        postToMain = { throw AssertionError("空闲观测可用时不该往主线程投递") },
        isMainThread = { false },
        mainWaitNanos = waitNanos,
    )

    /** 兜底模式下的闸门：`posted` 是「主线程」的消息队列，测试自己决定什么时候跑。 */
    private fun fallbackGate(
        posted: ConcurrentLinkedQueue<() -> Unit>,
        onMain: Boolean = false,
        accept: Boolean = true,
    ) = OutputGate(
        idleDetection = { false },
        postToMain = { task -> if (accept) posted.add(task); accept },
        isMainThread = { onMain },
        mainWaitNanos = forever,
    )

    private fun started(action: () -> Unit): Thread = thread(name = "gate-writer", start = true, block = action)

    @Test
    fun `空闲时写线程直接喂`() {
        val gate = idleGate()
        var ran = false
        assertTrue(gate.runTurn { ran = true })
        assertTrue(ran)
    }

    @Test
    fun `主线程处理消息期间写线程等着`() {
        val gate = idleGate()
        gate.onDispatchBegin()
        val ran = AtomicBoolean(false)
        var result = false
        val writer = started { result = gate.runTurn { ran.set(true) } }
        // 不管写线程排没排上，主线程还在处理消息，它就不该喂。
        Thread.sleep(100)
        assertFalse(ran.get())
        gate.onDispatchEnd()
        writer.join(5_000)
        assertFalse("写线程该被放行", writer.isAlive)
        assertTrue(ran.get())
        assertTrue(result)
    }

    @Test
    fun `主线程开始处理消息前等写线程喂完手上这一块`() {
        val gate = idleGate()
        val inAction = CountDownLatch(1)
        val release = CountDownLatch(1)
        val writer = started { gate.runTurn { inAction.countDown(); release.await() } }
        assertTrue(inAction.await(5, TimeUnit.SECONDS))

        val began = CountDownLatch(1)
        var onTime = false
        val main = started { onTime = gate.onDispatchBegin(); began.countDown() }
        assertFalse("写线程还在喂，主线程不该开始处理消息", began.await(100, TimeUnit.MILLISECONDS))

        release.countDown()
        assertTrue(began.await(5, TimeUnit.SECONDS))
        assertTrue(onTime)
        writer.join(5_000)
        main.join(5_000)
    }

    @Test
    fun `嵌套消息要等最外层结束`() {
        val gate = idleGate()
        gate.onDispatchBegin()
        gate.onDispatchBegin()
        val ran = AtomicBoolean(false)
        val writer = started { gate.runTurn { ran.set(true) } }
        Thread.sleep(100)
        gate.onDispatchEnd()
        Thread.sleep(100)
        assertFalse("还有一层消息在处理", ran.get())
        gate.onDispatchEnd()
        writer.join(5_000)
        assertFalse(writer.isAlive)
        assertTrue(ran.get())
    }

    @Test
    fun `会话结束后写线程不再喂`() {
        val gate = idleGate()
        gate.onDispatchBegin()
        val ran = AtomicBoolean(false)
        var result = true
        val writer = started { result = gate.runTurn { ran.set(true) } }
        Thread.sleep(100)
        gate.close()
        writer.join(5_000)
        assertFalse("关闸后写线程该立刻返回", writer.isAlive)
        assertFalse(result)
        assertFalse(ran.get())
        gate.onDispatchEnd()
    }

    @Test
    fun `关闸后不再喂`() {
        val gate = idleGate()
        gate.close()
        var ran = false
        assertFalse(gate.runTurn { ran = true })
        assertFalse(ran)
        // 重复关闸无副作用。
        gate.close()
    }

    @Test
    fun `主线程最多等上限时间`() {
        val gate = idleGate(waitNanos = TimeUnit.MILLISECONDS.toNanos(50))
        val inAction = CountDownLatch(1)
        val release = CountDownLatch(1)
        val writer = started { gate.runTurn { inAction.countDown(); release.await() } }
        assertTrue(inAction.await(5, TimeUnit.SECONDS))

        val startedAt = System.nanoTime()
        assertFalse("写线程卡住时主线程该放弃等待", gate.onDispatchBegin())
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
        assertTrue("等了 $elapsedMs ms，不该超过上限太多", elapsedMs < 2_000)

        release.countDown()
        writer.join(5_000)
        gate.onDispatchEnd()
    }

    @Test
    fun `动作抛异常也会把轮次还回去`() {
        val gate = idleGate()
        var thrown: Throwable? = null
        val writer = started { thrown = runCatching { gate.runTurn { error("喂失败") } }.exceptionOrNull() }
        writer.join(5_000)
        assertTrue(thrown is IllegalStateException)
        // 轮次已经还回去：主线程开始处理消息不用等。
        assertTrue(gate.onDispatchBegin())
        gate.onDispatchEnd()
    }

    @Test
    fun `观测不到消息起止时动作投到主线程执行`() {
        val posted = ConcurrentLinkedQueue<() -> Unit>()
        val gate = fallbackGate(posted)
        val ran = AtomicBoolean(false)
        var result = false
        val writer = started { result = gate.runTurn { ran.set(true) } }
        Thread.sleep(100)
        assertEquals("写线程该排了一条任务", 1, posted.size)
        assertFalse("主线程还没跑，写线程不该自己喂", ran.get())

        requireNotNull(posted.poll()).invoke()
        writer.join(5_000)
        assertFalse(writer.isAlive)
        assertTrue(ran.get())
        assertTrue(result)
    }

    @Test
    fun `兜底时已在主线程就直接喂`() {
        val gate = fallbackGate(ConcurrentLinkedQueue(), onMain = true)
        var ran = false
        assertTrue(gate.runTurn { ran = true })
        assertTrue(ran)
    }

    @Test
    fun `兜底时投递失败返回 false`() {
        val gate = fallbackGate(ConcurrentLinkedQueue(), accept = false)
        var ran = false
        assertFalse(gate.runTurn { ran = true })
        assertFalse(ran)
    }

    @Test
    fun `兜底时关闸让写线程返回`() {
        val posted = ConcurrentLinkedQueue<() -> Unit>()
        val gate = fallbackGate(posted)
        val ran = AtomicBoolean(false)
        var result = true
        val writer = started { result = gate.runTurn { ran.set(true) } }
        Thread.sleep(100)
        gate.close()
        writer.join(5_000)
        assertFalse("关闸后写线程不该一直等主线程", writer.isAlive)
        assertFalse(result)
        // 排在主线程队列里的那块之后才轮到：会话已结束，不再喂。
        posted.poll()?.invoke()
        assertFalse(ran.get())
    }

    @Test
    fun `兜底时关闸后不再投递`() {
        val posted = ConcurrentLinkedQueue<() -> Unit>()
        val gate = fallbackGate(posted)
        gate.close()
        var ran = false
        assertFalse(gate.runTurn { ran = true })
        assertTrue(posted.isEmpty())
        assertFalse(ran)
    }
}

/** [FeedChunkSizer] 的钉子：慢了减半、快了加倍、不快不慢不动、上下限不越界。 */
class FeedChunkSizerTest {

    private val slow = 1_500_000L
    private val fast = 200_000L
    private val mid = 500_000L

    @Test
    fun `慢了减半`() {
        assertEquals(128, FeedChunkSizer(256).adapt(slow))
    }

    @Test
    fun `快了加倍`() {
        assertEquals(512, FeedChunkSizer(256).adapt(fast))
    }

    @Test
    fun `不快不慢不变`() {
        val sizer = FeedChunkSizer(256)
        assertEquals(256, sizer.adapt(mid))
        assertEquals(256, sizer.size)
    }

    @Test
    fun `不会小于下限`() {
        assertEquals(16, FeedChunkSizer(32).adapt(slow))
        assertEquals(8, FeedChunkSizer(16).adapt(slow))
        assertEquals(8, FeedChunkSizer(8).adapt(slow))
    }

    @Test
    fun `不会大于上限`() {
        assertEquals(4096, FeedChunkSizer(4096).adapt(fast))
        assertEquals(4096, FeedChunkSizer(2048).adapt(fast))
    }

    @Test
    fun `连续调整`() {
        val sizer = FeedChunkSizer(256)
        sizer.adapt(slow)
        sizer.adapt(slow)
        assertEquals(64, sizer.size)
        sizer.adapt(fast)
        sizer.adapt(fast)
        assertEquals(256, sizer.size)
    }

    @Test
    fun `初值越界抛异常`() {
        assertThrows(IllegalArgumentException::class.java) { FeedChunkSizer(4) }
        assertThrows(IllegalArgumentException::class.java) { FeedChunkSizer(8192) }
    }
}
