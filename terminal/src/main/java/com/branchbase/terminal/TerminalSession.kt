package com.branchbase.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.system.Os
import android.util.Log
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.connectbot.terminal.TerminalDimensions
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory

/**
 * 一个终端会话：PTY 上的 shell + 模拟器 + 两条后台线程（读 / 写）。
 *
 * ## 线程模型
 *
 * - **读线程**：`poll(PTY 主端, 唤醒管道)` → 可读才 `read` → 自己把字节喂给模拟器（termlib 0.6.0 的模拟器内部用一把锁
 *   串行化写入 / 改尺寸 / 快照构建，快照在后台线程，读线程直接喂即可）。
 *   读到 EOF（shell 退出）后 `waitpid` 取退出码，最后由**它自己**关掉主端 fd；
 * - **写线程**：键盘 / 粘贴的字节排队写进 PTY（粘贴一大段时主线程不能被写阻塞）；
 * - **主线程**：模拟器的回调（按键、尺寸变化、OSC 52 剪贴板）、尺寸变化与按键都挂在主 Looper 上。
 *
 * ## 三条收尾纪律（错了会串会话）
 *
 * 1. **关页不能靠「关 fd」**：另一个线程 `close(fd)` 唤不醒阻塞在 `read(fd)` 上的线程。
 *    所以 [finish] 杀进程组后往唤醒管道写一个字节，读线程从 `poll` 醒来自己收尾
 *    （见 `core/src/pty/mod.rs` 的 `poll_readable`）。
 * 2. **主端 fd 只由读线程关**，写与改尺寸都在 [masterLock] 里先看 [masterOpen]：
 *    否则排队中的按键可能在 fd 号被新会话复用后写进**别人的**终端。
 * 3. **回收之后不再按 pid 发信号**：子进程被 `waitpid` 回收后 pid 号可能被复用，
 *    [finish] 只在 [reaped] 为假时杀进程组。
 *
 * ## 生命周期
 *
 * 会话归 [TerminalSessionManager] 所有，不再随页面生灭：页面关掉后它继续跑（前台服务保活），
 * 页面再打开时把同一个 [emulator] 挂回去就能看到后台期间的输出（模拟器自带回滚缓冲）。
 * 结束时由读线程在收尾处统一发布 [end] 并回调 [onEnded]。
 */
class TerminalSession private constructor(
    /** 会话编号（进程内从 1 递增；标题、通知、任务记录都用它）。 */
    val id: Long,
    /** 显示用的名字（`终端会话 N`）。 */
    val title: String,
    val emulator: TerminalEmulator,
    private val masterFd: Int,
    /** shell 的 pid（空闲判定读它的 `/proc/<pid>/stat`）。 */
    val pid: Int,
    private val wakeReadFd: Int,
    private val wakeWriteFd: Int,
    private val appContext: Context,
    /** shell 的 `$HOME`（子进程环境里给的那一条；[refreshCwd] 用它认出家目录）。 */
    private val home: String,
    /** 收尾完成（fd 已关、进程已回收）后回调一次，在读线程上。 */
    private val onEnded: (TerminalSession) -> Unit,
) {

    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "terminal-writer").apply { isDaemon = true }
    }

    /** 读写主端 fd 与关闭它互斥：写可能阻塞，所以只在收尾（进程组已被杀）时才会与关闭撞上。 */
    private val masterLock = Any()
    private var masterOpen = true

    @Volatile
    private var finished = false

    @Volatile
    private var reaped = false

    /** 读线程已经开始收尾（shell 自己退出的那条路）：`finish()` 不用再叫醒它。 */
    @Volatile
    private var readerDone = false

    /** [finish] 传进来的结束原因（读线程收尾时读）。 */
    @Volatile
    private var killReason: TerminalEndReason? = null

    /** 最近一次有输入或输出的时刻（`SystemClock.elapsedRealtime()`）；空闲判定读它。 */
    @Volatile
    var lastActivityAt: Long = SystemClock.elapsedRealtime()
        private set

    private val _end = MutableStateFlow<TerminalEnd?>(null)

    /** 会话结束后的最终状态；还在跑时是 `null`。 */
    val end: StateFlow<TerminalEnd?> = _end.asStateFlow()

    /** 还没结束（[end] 还是 `null`）。 */
    val isLive: Boolean get() = _end.value == null

    /** 模拟器当前的列数（主线程写、读线程读）：补画提示符时判断那一行放不放得下。 */
    @Volatile
    private var columns = INITIAL_COLS

    /**
     * 「刚改过列数」的窗口截止时刻（`System.nanoTime()`）：只有在这个窗口里读到的输出才去认
     * shell 的擦除序列（见 [PromptEraseRestorer]）。
     */
    @Volatile
    private var eraseWindowUntil = Long.MIN_VALUE

    private val _exitCode = MutableStateFlow<Int?>(null)

    /** shell 已结束时是退出码（被信号杀死为负的信号号），还在跑时是 `null`。 */
    val exitCode: StateFlow<Int?> = _exitCode.asStateFlow()

    private val _cwd = MutableStateFlow<String?>(null)

    /** shell 此刻的工作目录（[refreshCwd] 读 `/proc/<pid>/cwd` 得来）；读不到时为 `null`。 */
    val cwd: StateFlow<String?> = _cwd.asStateFlow()

    init {
        Thread(::readLoop, "terminal-reader").apply { isDaemon = true }.start()
    }

    /**
     * 结束会话：杀掉 shell 所在的进程组，再叫醒读线程收尾。任意线程可调，重复调用无副作用。
     *
     * 结束原因由读线程在收尾时并进 [end]（连同 shell 的退出码一起发布）。
     */
    fun finish(reason: TerminalEndReason = TerminalEndReason.KILLED) {
        if (finished) return
        finished = true
        killReason = reason
        if (!reaped) {
            PtyNative.nativeKill(pid, SIGKILL)
        }
        writer.shutdownNow()
        // 唤醒管道的写端只由这里关。读线程已经在收尾时不用再叫（读端已关，写了只会 EPIPE）。
        if (!readerDone) {
            val n = PtyNative.nativeWrite(wakeWriteFd, WAKE_BYTES, 0, WAKE_BYTES.size)
            // 写不进去只剩一种情况：读线程刚把读端关掉（正常退出后用户才离开页面），它已在退出路上。
            if (n < 0) Log.d(TAG, "唤醒管道写不进去：errno=${-n}（读线程已在收尾）")
        }
        runCatching { PtyNative.nativeClose(wakeWriteFd) }
            .onFailure { Log.w(TAG, "关闭唤醒管道写端失败", it) }
    }

    private fun write(bytes: ByteArray) {
        if (finished || bytes.isEmpty()) return
        lastActivityAt = SystemClock.elapsedRealtime()
        // 模拟器给的数组可能复用，排队前先拷贝一份。
        val data = bytes.copyOf()
        try {
            writer.execute {
                var offset = 0
                while (offset < data.size && !finished) {
                    val n = synchronized(masterLock) {
                        if (masterOpen) {
                            PtyNative.nativeWrite(masterFd, data, offset, data.size - offset)
                        } else {
                            -1
                        }
                    }
                    if (n <= 0) break
                    offset += n
                }
            }
        } catch (_: RejectedExecutionException) {
            // finish() 刚把写线程关掉、排队中的按键才到：会话已结束，没有地方可写，直接丢弃。
        }
    }

    private fun resize(dimensions: TerminalDimensions) {
        // PTY 的像素宽高按 0 传（模拟器给的 `TerminalDimensions` 带像素值，shell 用不到）。
        synchronized(masterLock) {
            if (masterOpen) {
                PtyNative.nativeSetWindowSize(masterFd, dimensions.rows, dimensions.columns, 0, 0)
            }
        }
    }

    /**
     * 界面量好了尺寸（模拟器的 `onResize`，主线程）：把尺寸告诉 PTY。
     *
     * 列数变了就开一段补画窗口 —— shell 收到 SIGWINCH 后会把提示符那一行擦掉而不重画
     * （见 [PromptEraseRestorer]）；只变行数时 shell 什么都不做，不用开。
     */
    private fun onResize(dimensions: TerminalDimensions) {
        val columnsChanged = dimensions.columns != columns
        columns = dimensions.columns
        if (columnsChanged) {
            eraseWindowUntil = System.nanoTime() + ERASE_WINDOW_NANOS
        }
        resize(dimensions)
    }

    /**
     * 把 [buffer] 的前 [length] 个字节喂给模拟器（读线程）。
     *
     * termlib 0.6.0 的模拟器自己用一把锁串行化写入 / 改尺寸 / 快照构建（快照在后台线程），读线程直接喂即可。
     */
    private fun feed(buffer: ByteArray, length: Int) {
        emulator.writeInput(buffer, 0, length)
    }

    private fun copyToClipboard(text: String) {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
    }

    private fun readLoop() {
        val buffer = ByteArray(READ_BUFFER_BYTES)
        val restorer = PromptEraseRestorer()
        // -1 = 一直等；有待确认的补画时改成只等 CONFIRM_MS 毫秒。
        var timeout = -1
        var pendingRestore: ByteArray? = null
        try {
            while (!finished) {
                val ready = PtyNative.nativePoll(masterFd, wakeReadFd, timeout)
                if (ready == WAKE) break
                if (ready == TIMEOUT) {
                    // 确认窗口内没有新输出：shell 擦完在等输入，把那一行补画回屏幕（只给模拟器，不回写 PTY）。
                    // 「先重画再擦」正好断在退格中间时也在这里收尾（不补画；mksh 自己重画出了上一行那条提示符时删掉它）。
                    val restored = pendingRestore ?: restorer.settle(columns)
                    if (restored != null) {
                        feed(restored, restored.size)
                        // 屏幕上那一行现在是补画的字节：行跟踪要跟上，否则下一次旋转后补不回来（真机录屏）。
                        restorer.onRestored(restored)
                        if (PromptEraseRestorer.isRemoveAbove(restored)) {
                            Log.d(TAG, "删掉上一行多余的提示符")
                        } else {
                            Log.d(TAG, "补画被 shell 擦掉的一行 ${restored.size} 字节")
                        }
                    }
                    pendingRestore = null
                    timeout = -1
                    continue
                }
                if (ready != READABLE) {
                    if (ready < 0) Log.w(TAG, "poll 出错：errno=${-ready}")
                    break
                }
                val n = PtyNative.nativeRead(masterFd, buffer, 0, buffer.size)
                if (n <= 0) break
                lastActivityAt = SystemClock.elapsedRealtime()
                // 字节由读线程自己喂给模拟器。
                feed(buffer, n)
                // 确认窗口里又来了输出：上一段擦除作废（restorer 只在再次认出完整序列时才返回）。
                pendingRestore = restorer.feed(buffer, n, columns, match = System.nanoTime() < eraseWindowUntil)
                timeout = if (pendingRestore != null || restorer.awaitingQuiet) PromptEraseRestorer.CONFIRM_MS else -1
            }
            // 无论怎么出循环都回收子进程（不回收会留僵尸）；shell 自己退出时，缓冲里的输出
            // 这时已经全部读完并喂给模拟器，退出码也在这里取。
            val code = PtyNative.nativeWaitFor(pid)
            reaped = true
            publishEnd(code)
        } catch (e: Throwable) {
            // 原生层抛异常（fd 已被别处关掉等）：会话就此结束并留一条日志，不能让线程带着异常崩掉进程。
            Log.e(TAG, "读线程异常结束", e)
        } finally {
            synchronized(masterLock) {
                masterOpen = false
                runCatching { PtyNative.nativeClose(masterFd) }
                    .onFailure { Log.w(TAG, "关闭 PTY 主端失败", it) }
            }
            readerDone = true
            runCatching { PtyNative.nativeClose(wakeReadFd) }
                .onFailure { Log.w(TAG, "关闭唤醒管道读端失败", it) }
            // 异常路径没走到上面的发布：没有退出码也要把「已结束」发出去，否则界面与通知都以为它还活着。
            if (_end.value == null) publishEnd(null)
            onEnded(this)
        }
    }

    /** 发布最终状态：被 [finish] 结束的就是那个原因，shell 自己退出的算 [TerminalEndReason.EXITED]。 */
    private fun publishEnd(exitCode: Int?) {
        val reason = if (finished) killReason ?: TerminalEndReason.KILLED else TerminalEndReason.EXITED
        _end.value = TerminalEnd(reason, exitCode)
    }

    /**
     * 重新读一次 shell 的工作目录（`/proc/<pid>/cwd` 这个符号链接）；有变化才发新值。任意线程可调。
     *
     * 读到的路径先换成以 shell 的 `$HOME` 为前缀的写法（[TerminalPathPrompt.underHome]）：内核报告的可能是
     * 同一个目录的另一种写法（`/data/data/<包>/…` 与 `/data/user/0/<包>/…`），不换的话浮窗 / 通知 / 顶栏
     * 认不出家目录，显示不出 `~`。
     *
     * 会话结束后进程被回收就读不到了，所以只在还活着时调用 —— 结束后的浮窗 / 通知保留最后一次读到的目录。
     */
    fun refreshCwd() {
        val raw = runCatching { Os.readlink("/proc/$pid/cwd") }.getOrNull() ?: return
        val path = TerminalPathPrompt.underHome(raw, home, ::sameDirectory)
        if (path != _cwd.value) _cwd.value = path
    }

    /** 两个路径是不是同一个目录（比 `stat` 的设备号与 inode；读不到就算不是）。 */
    private fun sameDirectory(a: String, b: String): Boolean = runCatching {
        val first = Os.stat(a)
        val second = Os.stat(b)
        first.st_dev == second.st_dev && first.st_ino == second.st_ino
    }.getOrDefault(false)

    /**
     * shell 前面有没有命令在跑（`/proc/<pid>/stat` 的前台进程组不是 shell 自己）。
     *
     * @return `true` 有；`false` 没有；`null` 读不到（空闲判定按「不结束」处理，见 [TerminalIdlePolicy]）。
     */
    fun foregroundJob(): Boolean? {
        val text = runCatching { File("/proc/$pid/stat").readText() }.getOrNull() ?: return null
        return TerminalIdlePolicy.foregroundJob(text)
    }

    companion object {
        private const val TAG = "Terminal"
        private const val READ_BUFFER_BYTES = 8 * 1024

        private const val SIGKILL = 9
        private const val READABLE = 1
        private const val WAKE = 2
        private const val TIMEOUT = 0

        /** 改完列数后这么久内读到的输出才去认擦除序列（shell 回 SIGWINCH 只要几毫秒）。 */
        private const val ERASE_WINDOW_NANOS = 500L * 1_000_000
        private val WAKE_BYTES = byteArrayOf(1)

        private const val SHELL = "/system/bin/sh"
        private const val INITIAL_ROWS = 24
        private const val INITIAL_COLS = 80

        /**
         * 在应用私有目录起一个交互式 shell。**必须在主线程调用**（模拟器的回调挂在主 Looper 上）。
         *
         * 失败（开不了 `/dev/ptmx`、exec 不了 shell）会抛异常，唤醒管道已收掉。
         */
        fun start(
            context: Context,
            id: Long,
            title: String,
            onEnded: (TerminalSession) -> Unit,
        ): TerminalSession {
            val app = context.applicationContext
            val home = File(app.filesDir, "home").apply { mkdirs() }
            val tmp = File(app.cacheDir, "tmp").apply { mkdirs() }
            // 提示符的 rc：写不进去就不给 ENV（会话照常可用，只是提示符还是系统默认的）。
            val rc = runCatching { TerminalPromptScripts.install(app, home) }
                .onFailure { Log.w(TAG, "提示符 rc 写不进去：${it.javaClass.simpleName}") }
                .getOrNull()

            var session: TerminalSession? = null
            val emulator = TerminalEmulatorFactory.create(
                looper = Looper.getMainLooper(),
                initialRows = INITIAL_ROWS,
                initialCols = INITIAL_COLS,
                onKeyboardInput = { bytes -> session?.write(bytes) },
                onResize = { dimensions -> session?.onResize(dimensions) },
                onClipboardCopy = { text -> session?.copyToClipboard(text) },
            )

            // 唤醒管道也由原生层建（`pipe2` + `O_CLOEXEC`）：公开 SDK 里拿不到 `FileDescriptor` 的原始 fd 号，
            // 而读线程的 `poll` 要用。`wake[0]` = 读端、`wake[1]` = 写端；写端只由 `finish()` 关。
            val wake = IntArray(2)
            PtyNative.nativeCreateWakePipe(wake)
            val pidOut = IntArray(1)
            val masterFd = try {
                PtyNative.nativeCreateSubprocess(
                    cmd = SHELL,
                    cwd = home.path,
                    args = arrayOf("sh"),
                    envVars = environment(home, tmp, TerminalBridgeServer.socketPath(app), rc).toTypedArray(),
                    pidOut = pidOut,
                    rows = INITIAL_ROWS,
                    cols = INITIAL_COLS,
                    cellWidth = 0,
                    cellHeight = 0,
                )
            } catch (e: Throwable) {
                runCatching { PtyNative.nativeClose(wake[0]) }
                    .onFailure { Log.w(TAG, "启动失败后关闭唤醒管道读端失败", it) }
                runCatching { PtyNative.nativeClose(wake[1]) }
                    .onFailure { Log.w(TAG, "启动失败后关闭唤醒管道写端失败", it) }
                throw e
            }
            return TerminalSession(id, title, emulator, masterFd, pidOut[0], wake[0], wake[1], app, home.path, onEnded)
                .also {
                    session = it
                    it.refreshCwd()
                    Log.d(TAG, "会话启动 pid=${pidOut[0]} masterFd=$masterFd")
                }
        }

        /**
         * 子进程的环境变量 —— **只有**这几条（不继承 App 进程的）。
         *
         * `TERM` 必须给：Android 的 `/system/etc/mkshrc` 在它缺失时会补成 `vt102`。
         * `ANDROID_*` 给系统工具（`app_process` 之类）认路用。
         * `FPATH` 让 mksh 自动装载能力桥的命令函数，`BRANCHBASE_BRIDGE` 是桥的 socket 路径（见 [TerminalBridge]）。
         * 数据目录不可执行，所以桥命令不走 `PATH`（直接执行会被 SELinux 拒，见 [TerminalBridgeScripts]）。
         * `ENV` 让**交互式** mksh 读提示符的 rc（见 [TerminalPromptScripts]）；rc 没装上时不给这条。
         */
        private fun environment(home: File, tmp: File, bridgeSocket: String, rc: File?): List<String> = listOfNotNull(
            "HOME=${home.path}",
            "PWD=${home.path}",
            "PATH=/system/bin:/system/xbin",
            "FPATH=${File(home, TerminalBridgeScripts.BIN_DIR).path}",
            "BRANCHBASE_BRIDGE=$bridgeSocket",
            "TERM=xterm-256color",
            "COLORTERM=truecolor",
            "LANG=en_US.UTF-8",
            "TMPDIR=${tmp.path}",
            "ANDROID_ROOT=/system",
            "ANDROID_DATA=/data",
            "ANDROID_STORAGE=/storage",
            "EXTERNAL_STORAGE=/storage/emulated/0",
            rc?.let { "ENV=${it.path}" },
        )
    }
}
