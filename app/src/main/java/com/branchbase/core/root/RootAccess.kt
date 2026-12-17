package com.branchbase.core.root

import android.content.Context
import android.os.Build
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.settings.rootEnabled
import com.branchbase.ui.settings.rootGranted
import com.branchbase.ui.settings.setRootEnabled
import com.branchbase.ui.settings.setRootGranted
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * root 能力（2026-12-17 用户裁决，规范 `docs/specs/settings-design.md` §二十七）。
 *
 * ## 三层状态，缺一不可
 *
 * | 层 | 是什么 | 怎么来 |
 * |---|---|---|
 * | 设备有没有 root | [State.NOT_DETECTED] / [State.DETECTED] / [State.GRANTED] | **被动检测**（`su` 二进制 / 管理器包 / `test-keys`），不执行 `su` |
 * | 总开关 [enabled] | 用户授权 App 整体使用 root（落盘 `root_enabled`） | 「设备特权」页那一行 |
 * | 实际授权 | root 管理器给这个包的权限 | 只在**用户点「授权」或操作某个 root 能力**时跑一次 `su -c id -u` |
 *
 * **不主动申请**：进页面、刷新、启动都不执行 `su`；没有 root 时整机只有那个总开关。
 * 总开关开着**不代表** root 实际可用 —— [isUsable] 要三层都对上。
 *
 * 「已授权」落盘（`root_granted`）：授权是设备级事实、由 root 管理器记住，进程重启不该把它忘掉；
 * 真被吊销时，下一次 `su` 会失败或重新弹框，那一次再退回别的通道。
 */
object RootAccess {

    enum class State {
        /** 设备上没有 root（被动检测没发现）。 */
        NOT_DETECTED,

        /** 有 root，但还没给这个包授权（或已吊销）。 */
        DETECTED,

        /** 已授权。 */
        GRANTED,
    }

    private const val TAG = "RootAccess"
    private const val DEFAULT_TIMEOUT_MS = 30_000L

    /** 授权要等用户回应 root 管理器的弹框，给足一分钟。 */
    private const val GRANT_TIMEOUT_MS = 60_000L

    private val SU_PATHS = listOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/debug_ramdisk/su",
        "/vendor/bin/su", "/system/sbin/su", "/su/bin/su",
    )

    /** 主流 root 管理器（manifest 的 `<queries>` 里声明了可见性）。 */
    private val MANAGER_PACKAGES = listOf("com.topjohnwu.magisk", "me.weishu.kernelsu", "me.bmax.apatch")

    private val _state = MutableStateFlow(State.NOT_DETECTED)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    /** 重新读一遍：被动检测 + 落盘的总开关与授权标记。**不执行 `su`。** */
    fun refresh(context: Context) {
        val app = context.applicationContext
        _enabled.value = rootEnabled(app)
        _state.value = when {
            !detected(app) -> State.NOT_DETECTED
            rootGranted(app) -> State.GRANTED
            else -> State.DETECTED
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        setRootEnabled(context, enabled)
        _enabled.value = enabled
    }

    /**
     * 一条 root 命令失败了（多半是授权被吊销）：把「已授权」清掉，界面回到「未授权」并给重新授权的出路。
     * 不主动申请 —— 这里只改状态，下一次 `su` 仍由用户点「授权」或操作某个能力触发。
     */
    fun markRevoked(context: Context) {
        val app = context.applicationContext
        setRootGranted(app, false)
        if (_state.value == State.GRANTED) {
            _state.value = if (detected(app)) State.DETECTED else State.NOT_DETECTED
        }
    }

    /** root 此刻能不能用：总开关开 + 检测到 + 已授权。 */
    fun isUsable(): Boolean = _enabled.value && _state.value == State.GRANTED

    /** 被动检测：只查文件与已安装的包，不执行任何东西。 */
    fun detected(context: Context): Boolean =
        SU_PATHS.any { runCatching { File(it).exists() }.getOrDefault(false) } ||
            MANAGER_PACKAGES.any { pkg ->
                runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
            } ||
            Build.TAGS?.contains("test-keys") == true

    /**
     * 用户点「授权」时调：跑一次 `su -c id -u`，由 root 管理器弹框；拿到 uid 0 才算授权。
     * 拒绝 / 超时都返回 false，并把落盘的「已授权」清掉。
     */
    suspend fun requestGrant(context: Context): Boolean {
        val app = context.applicationContext
        val result = exec("id -u", GRANT_TIMEOUT_MS)
        val granted = result.ok && result.output.trim() == "0"
        setRootGranted(app, granted)
        _state.value = when {
            granted -> State.GRANTED
            detected(app) -> State.DETECTED
            else -> State.NOT_DETECTED
        }
        return granted
    }

    /** 一次 `su -c` 的结果。 */
    data class ExecResult(val ok: Boolean, val output: String, val timedOut: Boolean)

    /**
     * 以 root 身份执行一条命令（阻塞的那段在 IO；每条命令与结果都进日志）。
     *
     * 超时后强杀 `su`：否则用户一直不回应管理器弹框时，这一程会永远挂着。
     */
    suspend fun exec(command: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): ExecResult = withContext(Dispatchers.IO) {
        val su = SU_PATHS.firstOrNull { runCatching { File(it).canExecute() }.getOrDefault(false) } ?: "su"
        Logger.remote("root 命令：$command", TAG)
        val process = runCatching { ProcessBuilder(su, "-c", command).redirectErrorStream(true).start() }.getOrNull()
        if (process == null) {
            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "root 命令起不来：找不到可执行的 su")
            return@withContext ExecResult(ok = false, output = "", timedOut = false)
        }
        val output = async {
            runCatching { process.inputStream.bufferedReader().use { it.readText() } }.getOrDefault("")
        }
        val finished = runCatching { process.waitFor(timeoutMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        if (!finished) {
            process.destroyForcibly()
            output.cancel()
            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "root 命令超时（${timeoutMs}ms），已强杀")
            return@withContext ExecResult(ok = false, output = "", timedOut = true)
        }
        val text = output.await().trim()
        val code = process.exitValue()
        Logger.remote("root 结果：exit=$code 输出=${text.take(300)}", TAG)
        ExecResult(ok = code == 0, output = text, timedOut = false)
    }
}
