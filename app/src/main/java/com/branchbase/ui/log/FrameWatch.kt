package com.branchbase.ui.log

import android.app.Activity
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Display
import android.view.FrameMetrics
import android.view.Window
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/**
 * 慢帧守望：把「这一帧画了多久、卡在哪一段、当时在哪个页面」记进日志。
 *
 * ## 为什么要有它（而不是继续用「开发者选项 → dumpsys gfxinfo」）
 *
 * `adb shell dumpsys gfxinfo <pkg> framestats` 能给出一模一样的分段，但它有三个硬伤：
 *
 * 1. **只保留最近 ~120 帧**（90Hz 上约 1.3 秒）—— 想抓「点开设置页那一下」得手速极快，
 *    人去点永远慢半拍，而那一次慢帧恰恰是唯一想看的样本；
 * 2. **取数要另开终端 / 分屏**，而且 dump 本身跑在**被测量进程的主线程**上
 *    （`ActivityThread.handleDumpGfxInfo` → `ThreadedRenderer.handleDumpGfxInfo`）——
 *    测一次就自己造一根柱子，样本被自己污染；
 * 3. 只能在连着电脑、或手敲命令时用，**进不了回归**：改完一段代码，没人会再去敲一遍。
 *
 * [Window.addOnFrameMetricsAvailableListener] 拿到的分段与 framestats 同源（系统每帧下发），
 * 但发生在应用自己进程里：窗口长度只受内存限制、不打扰被测量的那次交互、还能顺带记下页面。
 *
 * ## 记什么（低噪是硬要求）
 *
 * - 单帧 ≥ [SLOW_MS]：立刻记一条完整分段（同类日志限流 [MIN_GAP_MS]，防连击刷屏）；
 * - 每 [SUMMARY_MS]：窗口内出现过慢帧才记一条小结（次数 + 最慢 + 页面 + 超预算比例）。
 *
 * ## 分段名与 framestats 的对应
 *
 * | 这里 | FrameMetrics | dumpsys 列 |
 * |---|---|---|
 * | 等待 | `UNKNOWN_DELAY_DURATION` | `IntendedVsync → HandleInputStart`（主线程没空 / 漏 vsync） |
 * | 输入 | `INPUT_HANDLING_DURATION` | `HandleInputStart → AnimationStart` |
 * | 动画 | `ANIMATION_DURATION` | `AnimationStart → PerformTraversalsStart` |
 * | 布局 | `LAYOUT_MEASURE_DURATION` | `PerformTraversalsStart → DrawStart` |
 * | 绘制 | `DRAW_DURATION` | `DrawStart → SyncStart` |
 * | 上传 | `SYNC_DURATION` | `SyncStart → IssueDrawCommandsStart` |
 * | 下发 | `COMMAND_ISSUE_DURATION` | `IssueDrawCommandsStart → SwapBuffers` |
 * | 交换 | `SWAP_BUFFERS_DURATION` | `SwapBuffers → FrameCompleted` |
 *
 * 「等待」那一栏最大 = 帧根本没开始画，**主线程被别的工作占住了** —— 这是查「切页那一刻卡一下」
 * 时最该看的一栏（对应 GPU 条形图里那根青色巨柱）。
 */
object FrameWatch {

    /**
     * 慢帧日志自己的 tag。
     *
     * 它同时是 [LogManager.lastUiMessage] 的排除标记 —— 慢帧日志也是 UI 类日志，
     * 不排除的话下一条慢帧会把上一条的正文当成「页面」，套娃到看不清（真机日志出现过五层）。
     */
    internal const val TAG = "帧"

    /** 页面名最长保留多少字符：套娃 / 超长事件名都不该把一行日志撑成一小段散文。 */
    private const val PAGE_MAX = 60

    /**
     * 兜底刷新率：读不到 Display 时按 60Hz 算（旧口径）。
     *
     * ## 阈值为什么不能写死（2026-11-30 的教训）
     *
     * 这台机器实际是 **120Hz**（`settings get system peak_refresh_rate` = 120），但我们以前的
     * 阈值写死 60Hz：预算 16ms、慢帧 32ms —— 120Hz 下「16~32ms」的帧**一帧都不会进日志**，
     * 而它们已经是掉了 2~4 个 vsync 的帧。日志看起来「变干净了」，其实是仪表失灵。
     *
     * 现在预算 = `floor(1000 / 刷新率)`（60Hz → 16、120Hz → 8），慢帧 = 2 × 预算
     * （60Hz → 32、120Hz → 16）。60Hz 下的数字与旧口径**逐字一致**，历史日志仍可比。
     */
    private const val FALLBACK_HZ = 60.0

    /** 60Hz 兜底预算（[FALLBACK_HZ] 下的值，保留给单测与文档引用）。 */
    private const val BUDGET_MS = 16.0

    /** 60Hz 兜底慢帧阈值（[FALLBACK_HZ] 下的值）。 */
    private const val SLOW_MS = 32.0

    /**
     * 当前显示刷新率（Hz）。
     *
     * 安装时读一次；运行中用户切「屏幕刷新率」时由 [DisplayManager.DisplayListener] 更新，
     * 并记一条 `[设备] 刷新率变化 60Hz → 120Hz` —— 否则导出的日志里只有**启动那一刻**的档案，
     * 中途切过的刷新率看不出来（这次真机上就踩了：日志停在 60Hz 档案，而设备已经是 120Hz）。
     */
    @Volatile private var displayHz = FALLBACK_HZ

    /** 当前预算（ms）= floor(1000 / Hz)，60Hz → 16、120Hz → 8。 */
    private fun budgetMs(): Double =
        floor(1000.0 / displayHz.coerceAtLeast(1.0)).coerceAtLeast(1.0)

    /** 当前慢帧阈值（ms）= 2 × 预算，60Hz → 32、120Hz → 16。 */
    private fun slowMs(): Double = budgetMs() * 2

    /** 同类日志最小间隔（ms）。 */
    private const val MIN_GAP_MS = 400L

    /** 面板时序的长度：60 个一秒桶。 */
    internal const val SERIES_SIZE = 60

    /**
     * 面板读取的**只读快照**（不暴露可变缓冲）。
     *
     * `parts` 是副本；`overSeries` 是「老 → 新」的 60 个点（不足时前面补 0）。
     */
    internal data class FrameSnapshot(
        val frames: Int,
        val overBudget: Int,
        val slowCount: Int,
        val worstMs: Double,
        val worstPage: String?,
        val parts: DoubleArray?,
        val hz: Double,
        val budgetMs: Double,
        val firstFrameMs: Double?,
        val overSeries: FloatArray,
        val windowStartMs: Long,
    )

    /** 小结窗口（ms）。 */
    private const val SUMMARY_MS = 60_000L

    // ── 分段下标（与 METRICS 的取数顺序一一对应；单测按它构造样本） ──

    internal const val P_WAIT = 0
    internal const val P_INPUT = 1
    internal const val P_ANIM = 2
    internal const val P_LAYOUT = 3
    internal const val P_DRAW = 4
    internal const val P_SYNC = 5
    internal const val P_ISSUE = 6
    internal const val P_SWAP = 7
    internal const val P_TOTAL = 8

    private val METRICS = intArrayOf(
        FrameMetrics.UNKNOWN_DELAY_DURATION,
        FrameMetrics.INPUT_HANDLING_DURATION,
        FrameMetrics.ANIMATION_DURATION,
        FrameMetrics.LAYOUT_MEASURE_DURATION,
        FrameMetrics.DRAW_DURATION,
        FrameMetrics.SYNC_DURATION,
        FrameMetrics.COMMAND_ISSUE_DURATION,
        FrameMetrics.SWAP_BUFFERS_DURATION,
        FrameMetrics.TOTAL_DURATION,
    )

    private val LABELS = arrayOf("等待", "输入", "动画", "布局", "绘制", "上传", "下发", "交换")

    /**
     * 复用的分段缓冲（9 项）。
     *
     * 原先每帧 `DoubleArray(METRICS.size)`：慢帧回调现在跑在 [callbackThread] 上、
     * 该线程独占这一个数组，没有并发读写，不必每帧分配一次（review #4 P0-7 的附带项）。
     */
    private val frameParts = DoubleArray(METRICS.size)

    /** 当前挂着的窗口与它的监听器（只在主线程读写：`install` / `detach` 都在 Activity 生命周期里调）。 */
    private var window: Window? = null
    private var frameListener: Window.OnFrameMetricsAvailableListener? = null
    private var displayManager: DisplayManager? = null
    private var displayListener: DisplayManager.DisplayListener? = null

    /** 慢帧回调的专属线程；随窗口生灭（见 [install]）。 */
    private var callbackThread: HandlerThread? = null

    /**
     * 仪表是否在工作。
     *
     * **默认值来自编译通道**（`BuildConfig.FRAME_WATCH_DEFAULT`：Beta 开、正式版关），
     * 由 `MainActivity` 启动时同步一次、设置页的开关随时改（见 `SettingsKeys.FRAME_WATCH`）。
     *
     * 关掉时监听器仍然挂着，但回调**第一行就返回** —— 一次 `getMetric` 都不做，
     * 每帧只多一次空调用（挂/摘监听器要在主线程且要记住同一个实例，远比这个贵）。
     */
    @Volatile private var enabled = false

    /** 打开 / 关闭仪表（设置页与启动路径各调一次）。 */
    fun setEnabled(value: Boolean) {
        enabled = value
    }

    fun isEnabled(): Boolean = enabled

    // 小结窗口内的累计（只在 [callbackThread] 上读写；`install` 在主线程初始化）
    private var windowStart = 0L
    private var frames = 0
    private var overBudget = 0
    private var slowCount = 0
    private var worstMs = 0.0
    private var worstPage: String? = null
    private var lastLoggedAt = 0L
    private var lastLoggedTotal = 0.0

    /** 统计字段的读锁：写路径是每帧（[callbackThread]），读路径是面板的 1Hz 快照。 */
    private val statsLock = Any()

    /** 进程首帧耗时（含建窗）：面板「首帧」卡片用；只在第一次帧回调时写入。 */
    private var firstFrameMs: Double? = null

    /** 最慢一帧的八段（快照要给出**副本**：不能把复用的 [frameParts] 交给读路径）。 */
    private var lastSlowParts: DoubleArray? = null

    /**
     * 最近 60 秒的「每秒超预算比例」（%），环形缓冲。
     *
     * 面板的 60 秒柱状图直接读它；只在读快照时复制一次 60 个 float（1Hz）。
     * 不落盘、不跨启动 —— 这是**面板的会话数据**，不是历史趋势（历史在日志里）。
     */
    private val overSeries = FloatArray(SERIES_SIZE)
    private var seriesPos = 0
    private var seriesCount = 0
    private var bucketSecond = 0L
    private var bucketFrames = 0
    private var bucketOver = 0

    /**
     * 注册慢帧监听（主线程；由 `MainActivity.onCreate` 在 `setContent` 前调用）。
     *
     * ## 为什么回调不在主 Looper（2026-12-03，工单 413）
     *
     * 侦听器是**测量**工具：每帧要读 9 个 metric、拼字符串、写日志。挂在主 Looper 上，
     * 它就会和被测的那一帧抢同一个线程 —— 测卡顿的工具自己成了卡顿源（review #4 P0-7）。
     * 现在只把「注册 / 注销」留在主线程（`Window` 是 UI 线程对象），回调转给专属
     * [callbackThread]；小结窗口的计数也随之为该线程独占。
     *
     * ## 与窗口同生共死
     *
     * 同一个 `Activity` 的 `onCreate` 可能被调多次（系统重建：改显示密度 / 字体缩放 / 屏幕缩放等
     * `configChanges` 未覆盖的配置；转屏 / 语言 / 深色已在 manifest 里声明，不会重建）。
     * 窗口一变就 **`detach()` 再重挂**：
     * 否则旧窗口的监听摘不掉、旧 Activity 被这个进程级单例一直持有，
     * 而新窗口的帧永远不进日志（review #4 P0-7 的「旋转后静默停摆」）。
     */
    fun install(activity: Activity) {
        val w = activity.window
        if (window === w && frameListener != null) return
        detach()

        window = w
        displayHz = refreshRateOf(activity) ?: FALLBACK_HZ
        resetWindow(System.currentTimeMillis())

        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropped ->
            onFrame(metrics, dropped)
        }
        frameListener = listener
        val thread = HandlerThread("FrameWatch").also { it.start() }
        callbackThread = thread
        w.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))

        // 运行中切刷新率（设置 → 显示 → 屏幕刷新率）不重启进程：不监听的话日志会一直停在旧 Hz
        runCatching {
            val dm = activity.getSystemService(DisplayManager::class.java) ?: return@runCatching
            val dl = object : DisplayManager.DisplayListener {
                override fun onDisplayChanged(displayId: Int) {
                    val d = displayOf(activity) ?: return
                    if (d.displayId != displayId) return
                    onRefreshRateMaybeChanged(d.refreshRate.toDouble())
                }

                override fun onDisplayAdded(displayId: Int) = Unit
                override fun onDisplayRemoved(displayId: Int) = Unit
            }
            displayManager = dm
            displayListener = dl
            dm.registerDisplayListener(dl, Handler(Looper.getMainLooper()))
        }.onFailure {
            // 兜底留痕（785）：注册不上只是日志里的 Hz 不随切换更新，不影响记帧
            Logger.warn(
                LogCategory.LOCAL_TASK, TAG,
                "刷新率监听注册失败，日志里的 Hz 不会随切换更新：${it.javaClass.simpleName}",
            )
        }
    }

    /** 摘掉窗口 / 显示监听并回收回调线程（`Activity.onDestroy`；可重复调用）。 */
    fun detach() {
        window?.let { w -> frameListener?.let { w.removeOnFrameMetricsAvailableListener(it) } }
        displayManager?.let { dm -> displayListener?.let { dm.unregisterDisplayListener(it) } }
        window = null
        frameListener = null
        displayManager = null
        displayListener = null
        callbackThread?.quitSafely()
        callbackThread = null
    }

    /** 换窗口 / 重挂时用干净的统计窗口，不把上一个 Activity 的慢帧算进来。 */
    private fun resetWindow(now: Long) {
        synchronized(statsLock) {
            windowStart = now
            frames = 0
            overBudget = 0
            slowCount = 0
            worstMs = 0.0
            worstPage = null
            lastSlowParts = null
            lastLoggedAt = 0L
            lastLoggedTotal = 0.0
            overSeries.fill(0f)
            seriesPos = 0
            seriesCount = 0
            bucketSecond = 0L
            bucketFrames = 0
            bucketOver = 0
        }
    }

    /** 刷新率真的变了才更新 + 记一条；同一 Hz 的其它显示变化（亮度等）不记。 */
    private fun onRefreshRateMaybeChanged(hz: Double) {
        if (hz <= 1.0) return
        val old = displayHz
        if (abs(hz - old) < 0.5) return
        displayHz = hz
        Logger.local(
            "刷新率变化 ${one(old)}Hz → ${one(hz)}Hz（预算 ${one(budgetMs())}ms / 慢帧 ${one(slowMs())}ms）",
            DeviceProfile.TAG,
        )
    }

    @Suppress("DEPRECATION")
    private fun displayOf(activity: Activity): Display? = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            activity.display
        } else {
            activity.windowManager.defaultDisplay
        }
    }.getOrNull()

    private fun refreshRateOf(activity: Activity): Double? =
        displayOf(activity)?.refreshRate?.toDouble()?.takeIf { it > 1.0 }

    /**
     * 这一帧该不该**单独**记一条明细（纯函数，便于单测）。
     *
     * 限流不能吞掉更慢的帧：真机日志出现过「小结写着最慢 240.9ms，明细里最慢只有 179.8ms」——
     * 那 240.9ms 的两帧挨得太近，被 [MIN_GAP_MS] 限流吃掉了，而**最慢的那几帧恰恰最不该丢**。
     * 规则：距上次记录够久就记；否则**只要这一帧比上次记下的还慢**也记 ——
     * 于是明细里的慢帧是单调升级的，最慢的一定留得下，同时天然防刷屏。
     */
    internal fun shouldLogFrame(
        totalMs: Double,
        nowMs: Long,
        lastAtMs: Long,
        lastTotalMs: Double,
        slowMs: Double = SLOW_MS,
    ): Boolean = totalMs >= slowMs && (nowMs - lastAtMs >= MIN_GAP_MS || totalMs > lastTotalMs)

    /** 单帧明细与阶段标记共用的 category；tag 见 [TAG] 与 [STARTUP_TAG]。 */
    private const val STARTUP_TAG = "启动"

    private fun onFrame(metrics: FrameMetrics, dropped: Int) {
        if (!enabled) return

        // 首帧（窗口第一次绘制）的 TOTAL_DURATION 含建窗时间，天然是慢帧，不算。
        // 但它是**启动段的收尾标记**，必须记（见下）。
        if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) {
            val cost = metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000.0
            synchronized(statsLock) { if (firstFrameMs == null) firstFrameMs = cost }
            Logger.startupOnce("first-frame", "启动 ■ 首帧已上屏（含建窗 ${ms(cost)}ms）", STARTUP_TAG)
            return
        }

        val parts = frameParts
        for (i in METRICS.indices) parts[i] = metrics.getMetric(METRICS[i]) / 1_000_000.0
        val total = parts[P_TOTAL]
        val now = System.currentTimeMillis()

        var logFrame = false
        var logSummary = false
        var sumWindowMs = 0L
        var sumWorst = 0.0
        var sumPage: String? = null
        var sumSlow = 0
        var sumOver = 0
        var sumFrames = 0

        synchronized(statsLock) {
            accountBucketLocked(now, total)
            frames++
            if (total >= budgetMs()) overBudget++
            if (total >= slowMs()) {
                slowCount++
                if (total > worstMs) {
                    worstMs = total
                    worstPage = LogManager.lastUiMessage(excludeTag = TAG)
                    lastSlowParts = parts.copyOf(8)
                }
            }
            if (shouldLogFrame(total, now, lastLoggedAt, lastLoggedTotal, slowMs())) {
                lastLoggedAt = now
                lastLoggedTotal = total
                logFrame = true
            }
            if (now - windowStart >= SUMMARY_MS) {
                sumWindowMs = now - windowStart
                sumWorst = worstMs
                sumPage = worstPage
                sumSlow = slowCount
                sumOver = overBudget
                sumFrames = frames
                logSummary = sumSlow > 0

                windowStart = now
                frames = 0
                overBudget = 0
                slowCount = 0
                worstMs = 0.0
                worstPage = null
                lastLoggedTotal = 0.0
            }
        }

        if (logFrame) {
            Logger.ui(formatSlowFrame(parts, dropped, LogManager.lastUiMessage(excludeTag = TAG)), TAG)
        }
        if (logSummary) {
            Logger.ui(
                formatSummary(sumWindowMs, sumWorst, sumPage, sumSlow, sumOver, sumFrames, budgetMs(), displayHz),
                TAG,
            )
        }
    }

    /**
     * 每秒一个桶：把「这一秒的超预算比例」推进 60 点环形缓冲。
     *
     * 跨秒时先把上一秒结账；系统卡到漏了好几秒时补 0（时间轴不断裂）。
     */
    private fun accountBucketLocked(nowMs: Long, total: Double) {
        val sec = nowMs / 1000L
        if (bucketSecond == 0L) bucketSecond = sec
        if (sec != bucketSecond) {
            pushBucketLocked()
            val gap = (sec - bucketSecond).toInt().coerceIn(0, SERIES_SIZE)
            repeat((gap - 1).coerceAtLeast(0)) { pushSeriesLocked(0f) }
            bucketSecond = sec
        }
        bucketFrames++
        if (total >= budgetMs()) bucketOver++
    }

    private fun pushBucketLocked() {
        val pct = if (bucketFrames > 0) bucketOver * 100f / bucketFrames else 0f
        pushSeriesLocked(pct)
        bucketFrames = 0
        bucketOver = 0
    }

    private fun pushSeriesLocked(value: Float) {
        overSeries[seriesPos] = value
        seriesPos = (seriesPos + 1) % SERIES_SIZE
        if (seriesCount < SERIES_SIZE) seriesCount++
    }

    /** 老 → 新；不足 60 个点时前面补 0（图表左端是「更早」）。 */
    private fun seriesSnapshotLocked(): FloatArray {
        val out = FloatArray(SERIES_SIZE)
        if (seriesCount < SERIES_SIZE) {
            for (i in 0 until seriesCount) out[SERIES_SIZE - seriesCount + i] = overSeries[i]
        } else {
            for (i in 0 until SERIES_SIZE) out[i] = overSeries[(seriesPos + i) % SERIES_SIZE]
        }
        return out
    }

    /**
     * 面板读取的快照（主线程，1Hz）。
     *
     * 计数与 [parts] 都在 [statsLock] 内复制；[overSeries] 只给出副本，
     * 调用方不能把面板的绘制和每帧更新混在同一个缓冲上。
     */
    internal fun snapshot(): FrameSnapshot = synchronized(statsLock) {
        FrameSnapshot(
            frames = frames,
            overBudget = overBudget,
            slowCount = slowCount,
            worstMs = worstMs,
            worstPage = worstPage,
            parts = lastSlowParts?.copyOf(8),
            hz = displayHz,
            budgetMs = budgetMs(),
            firstFrameMs = firstFrameMs,
            overSeries = seriesSnapshotLocked(),
            windowStartMs = windowStart,
        )
    }

    /**
     * 单帧明细（纯函数，便于单测）。
     *
     * @param parts 各分段 ms，下标见 `P_*`（[P_TOTAL] 是总计）
     * @param dropped 监听器漏掉的帧数（回调来不及消费时系统给的值）
     * @param page 这一帧发生时最近一条 UI 日志（页面名 / 动作名）
     */
    internal fun formatSlowFrame(parts: DoubleArray, dropped: Int, page: String?): String {
        // 最长的那一段打星号：一眼就能看出这一帧是「主线程没空」还是「画得慢」
        var big = P_WAIT
        for (i in LABELS.indices) if (parts[i] > parts[big]) big = i

        val sb = StringBuilder(128)
        sb.append("慢帧 ").append(ms(parts[P_TOTAL])).append("ms（")
        LABELS.forEachIndexed { i, label ->
            if (i > 0) sb.append(" / ")
            sb.append(label).append(' ').append(ms(parts[i]))
            if (i == big) sb.append('*')
        }
        sb.append("）")
        if (!page.isNullOrBlank()) sb.append(" · 页面「").append(page.take(PAGE_MAX)).append("」")
        if (dropped > 0) sb.append(" · 漏采 ").append(dropped)
        return sb.toString()
    }

    /** 每分钟小结（纯函数，便于单测）。 */
    internal fun formatSummary(
        windowMs: Long,
        worstMs: Double,
        worstPage: String?,
        slowCount: Int,
        overBudget: Int,
        frames: Int,
        budgetMs: Double = BUDGET_MS,
        hz: Double = FALLBACK_HZ,
    ): String {
        val sb = StringBuilder(96)
        sb.append("近 ").append(windowMs / 1000).append("s 慢帧 ")
            .append(slowCount).append(" 次（最慢 ").append(ms(worstMs)).append("ms")
        if (worstPage != null) sb.append("，").append(worstPage)
        sb.append("）；超 ").append(num(budgetMs)).append("ms ")
            .append(overBudget).append('/').append(frames).append(" 帧")
        // 60Hz 下不加后缀：保持与历史日志逐字一致（脚本与 review 里的旧引用都还认得）
        if (hz > 61.0) sb.append("（").append(num(hz)).append("Hz）")
        return sb.toString()
    }

    private fun ms(v: Double): String = String.format(Locale.US, "%.1f", v)

    private fun one(v: Double): String = String.format(Locale.US, "%.1f", v)

    /** 整数就不带小数点（16 而不是 16.0）：历史日志与脚本都按「超 16ms」认。 */
    private fun num(v: Double): String =
        if (abs(v - v.toLong()) < 0.05) v.toLong().toString()
        else String.format(Locale.US, "%.1f", v)
}
