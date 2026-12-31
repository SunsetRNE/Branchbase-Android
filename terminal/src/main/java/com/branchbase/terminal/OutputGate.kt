package com.branchbase.terminal

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** 主线程等写线程喂完手上这一小块的上限：正常几毫秒，超过这个数说明写线程卡住了。 */
private const val MAIN_WAIT_NANOS = 250L * 1_000_000

/** 兜底模式下写线程看主线程跑完没有的间隔：主线程不等写线程，所以不会死锁；关闸后至多这么久返回。 */
private const val POSTED_WAIT_MS = 20L

/**
 * 模拟器的「轮次闸门」：同一时刻只让一个线程碰模拟器，重的活留在写线程。
 *
 * ## 为什么需要它
 *
 * termlib 0.1.0 的模拟器不是线程安全的：读线程往原生终端写输出，主线程在尺寸变化时 `resize`、
 * 生成快照时读单元格，三者并发会把屏幕写坏（真机：`yes hello` 持续输出时收起键盘或转屏，
 * 屏幕整片空白、或每行只剩前几个字符）。
 *
 * 把喂输出整个搬到主线程能修好画面，但主线程会被喂输出占满（实测每秒约 1000 ms），界面和按键都慢半拍。
 * 所以改成这样：
 *
 * - 写线程只在**主线程两条消息之间的空档**里喂 [runTurn] 传进来的动作，一次一小块（见 [FeedChunkSizer]）；
 * - 主线程开始处理任何一条消息之前（[onDispatchBegin]）等写线程把手上的这一小块喂完 ——
 *   模拟器同一时刻只有一个线程在碰；
 * - 写线程等空档时不读 PTY，PTY 缓冲写满后 shell 自然阻塞（背压）。
 *
 * 主线程的消息起止由 [MainDispatchMonitor] 观测后转达进来。
 *
 * ## 观测不到消息起止时的兜底
 *
 * [idleDetection] 为假（自检没通过）时退回「主线程喂」：[runTurn] 把动作投到主线程执行，
 * 一次消息只喂一小块，写线程等它跑完。画面同样不会坏，只是主线程要多干一份活。
 *
 * 纯 Kotlin、不碰 Android：主线程的投递与判定都从外面传进来，单测放在 `:app`。
 */
class OutputGate(
    private val idleDetection: () -> Boolean,
    private val postToMain: (() -> Unit) -> Boolean,
    private val isMainThread: () -> Boolean,
    private val mainWaitNanos: Long = MAIN_WAIT_NANOS,
) {
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()

    /** 主线程正在处理的消息层数（0 = 空闲）。只在锁里改。 */
    private var dispatchDepth = 0

    /** 写线程正在喂模拟器。只在锁里改。 */
    private var writing = false

    @Volatile
    private var closed = false

    /**
     * 主线程开始处理一条消息时调用（主线程）：等写线程把手上的小块喂完。
     *
     * 返回 `true` 表示按时等到了。写线程卡住超过 [mainWaitNanos] 则返回 `false`，主线程不再等
     * （宁可冒一次竞争，也不能被拖成无响应），调用方应记一条日志。
     */
    fun onDispatchBegin(): Boolean {
        lock.withLock {
            dispatchDepth++
            var remaining = mainWaitNanos
            while (writing && remaining > 0) {
                remaining = changed.awaitNanos(remaining)
            }
            return !writing
        }
    }

    /** 主线程处理完一条消息时调用（主线程）：写线程可以接着喂。 */
    fun onDispatchEnd() {
        lock.withLock {
            if (dispatchDepth > 0) dispatchDepth--
            if (dispatchDepth == 0) changed.signalAll()
        }
    }

    /**
     * 写线程调用：等轮到自己，把 [action] 喂给模拟器。
     *
     * @return `false` 表示闸门已关（会话结束），[action] 没有执行，调用方应停止读取。
     */
    fun runTurn(action: () -> Unit): Boolean {
        if (closed) return false
        return if (idleDetection()) runWhenIdle(action) else runPosted(action)
    }

    /** 会话结束：写线程不再喂，等空档的写线程立刻返回 `false`。任意线程可调，重复调用无副作用。 */
    fun close() {
        lock.withLock {
            closed = true
            changed.signalAll()
        }
    }

    private fun runWhenIdle(action: () -> Unit): Boolean {
        lock.withLock {
            while (dispatchDepth > 0 && !closed) changed.await()
            if (closed) return false
            writing = true
        }
        try {
            action()
        } finally {
            lock.withLock {
                writing = false
                changed.signalAll()
            }
        }
        return true
    }

    private fun runPosted(action: () -> Unit): Boolean {
        if (isMainThread()) {
            if (closed) return false
            action()
            return true
        }
        val done = CountDownLatch(1)
        val posted = postToMain {
            try {
                if (!closed) action()
            } finally {
                done.countDown()
            }
        }
        if (!posted) return false
        while (!done.await(POSTED_WAIT_MS, TimeUnit.MILLISECONDS)) {
            if (closed) return false
        }
        return !closed
    }
}

/**
 * 喂输出的小块大小：按上一块的实际耗时调整，让主线程开始处理消息时最多等 1 ms 左右。
 *
 * termlib 0.1.0 每滚走一行都要经 JNI 造一整行单元格对象，耗时按**行数**算（实测一行约 0.1 ms），
 * 同样字节数的内容行数可能差几十倍（`yes hello` 一行 6 字节，`yes` 空行只有 1 字节），所以不能定死字节数：
 * 慢了减半，快了加倍。真机逐帧统计：块太大时主线程每条消息开头要等 1.7 ms，收紧到 1 ms 以内后等待明显变短。
 */
class FeedChunkSizer(initial: Int = INITIAL_BYTES) {

    init {
        require(initial in MIN_BYTES..MAX_BYTES) { "小块大小必须在 $MIN_BYTES..$MAX_BYTES 字节之间：$initial" }
    }

    var size: Int = initial
        private set

    /** 记下刚喂完的这一块耗时 [elapsedNanos]，给出下一块的大小。 */
    fun adapt(elapsedNanos: Long): Int {
        size = when {
            elapsedNanos > SLOW_NANOS -> (size / 2).coerceAtLeast(MIN_BYTES)
            elapsedNanos < FAST_NANOS -> (size * 2).coerceAtMost(MAX_BYTES)
            else -> size
        }
        return size
    }

    private companion object {
        const val INITIAL_BYTES = 64
        const val MIN_BYTES = 8
        const val MAX_BYTES = 4096

        /** 上一块慢过这个数就减半。 */
        const val SLOW_NANOS = 1_000_000L

        /** 上一块快过这个数就加倍。 */
        const val FAST_NANOS = 300_000L
    }
}
