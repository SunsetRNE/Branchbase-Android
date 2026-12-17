package com.branchbase.core.update

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.File
import kotlin.coroutines.resume

/**
 * Shizuku / Stellar 静默安装（规格 `docs/specs/update-feed-design.md` §6.1 / §6.4）。
 *
 * 状态有三种：服务没运行、运行但没授权、可用。设置页按它决定画开关还是「去处理」的那一行。
 * 状态跟着 Binder 的生死与授权结果自己刷新（[Shizuku.addBinderReceivedListener] 等），不需要页面轮询。
 *
 * 安装走用户服务（[ShizukuUserService]）：绑定 → 在 IO 线程上做一次阻塞调用 → 解绑并销毁。
 * 任何一步不成立都返回 [Result.Unavailable] 或 [Result.Failed]，由调用方退回系统安装器。
 */
object ShizukuInstaller {

    enum class State {
        /** Shizuku / Stellar 没在运行（或版本太老，不支持用户服务）。 */
        NOT_RUNNING,

        /** 在运行，但还没把权限给这个包。 */
        NOT_GRANTED,

        /** 可用。 */
        READY,
    }

    sealed interface Result {
        /** `pm install` 成功。 */
        data object Installed : Result

        /** 调用失败，或 `pm install` 报失败；[output] 是原话（可能是英文的 `Failure [...]`）。 */
        data class Failed(val output: String) : Result

        /** 这一刻用不了（没运行、没授权、绑定超时）。 */
        data object Unavailable : Result
    }

    private const val TAG = "ShizukuInstall"
    private const val PERMISSION_REQUEST_CODE = 0x5A17
    private const val SERVICE_TAG = "branchbase-installer"
    private const val BIND_TIMEOUT_MS = 30_000L

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(State.NOT_RUNNING)

    /** 当前能不能用；设置页直接收它。 */
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        Shizuku.addBinderReceivedListener { refresh() }
        Shizuku.addBinderDeadListener { refresh() }
        Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
        refresh()
    }

    /** 重新读一次状态（Binder 是否活着、权限是否已给）。任何线程都能调。 */
    fun refresh() {
        _state.value = runCatching {
            when {
                !Shizuku.pingBinder() -> State.NOT_RUNNING
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> State.NOT_GRANTED
                else -> State.READY
            }
        }.getOrDefault(State.NOT_RUNNING)
    }

    /** 弹 Shizuku / Stellar 的授权框；结果由监听器收回来刷新状态。 */
    fun requestPermission() {
        if (_state.value != State.NOT_GRANTED) return
        runCatching { Shizuku.requestPermission(PERMISSION_REQUEST_CODE) }
            .onFailure { Logger.warn(LogCategory.REMOTE_EXEC, TAG, "申请授权失败：$it") }
    }

    /**
     * 静默安装一个已经校验过包名与签名的 APK。
     *
     * 阻塞的那一段（`pm install`）跑在 IO 线程上；绑定与解绑必须在主线程（库把回调投在主线程的 Handler 上）。
     */
    suspend fun install(context: Context, file: File): Result {
        refresh()
        if (_state.value != State.READY) return Result.Unavailable
        val app = context.applicationContext
        // `processNameSuffix` 在 API 13.1.5 里是**必填**的：`bindUserService` 打包参数时对它做
        // `Objects.requireNonNull(..., "process name suffix must not be null")`，漏设就在客户端抛 NPE、
        // 绑定失败、静默安装永远退回系统安装器（2026-12-17 真机日志）。`tag` 只用来区分同一个组件的多个服务。
        val args = Shizuku.UserServiceArgs(ComponentName(app.packageName, ShizukuUserService::class.java.name))
            .daemon(false)
            .tag(SERVICE_TAG)
            .processNameSuffix(SERVICE_TAG)
        val service = withTimeoutOrNull(BIND_TIMEOUT_MS) { bind(args) } ?: return Result.Unavailable
        return try {
            withContext(Dispatchers.IO) {
                val output = service.install(file.absolutePath)
                if (pmInstallSucceeded(output)) Result.Installed else Result.Failed(output)
            }
        } catch (e: Exception) {
            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "静默安装调用失败：$e")
            Result.Failed(e.toString())
        } finally {
            // 协程被取消时也要解绑：用户服务不是守护进程，App 活着它就一直留着。
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                runCatching { Shizuku.unbindUserService(args, null, true) }
            }
        }
    }

    /** 绑定用户服务，连上才返回；连不上 / 抛异常返回 null。 */
    private suspend fun bind(args: Shizuku.UserServiceArgs): IUpdateInstaller? =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { cont ->
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        if (cont.isActive) cont.resume(binder?.let(IUpdateInstaller::asInterface))
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
                cont.invokeOnCancellation {
                    mainHandler.post { runCatching { Shizuku.unbindUserService(args, connection, true) } }
                }
                try {
                    Shizuku.bindUserService(args, connection)
                } catch (e: Exception) {
                    Logger.warn(LogCategory.REMOTE_EXEC, TAG, "绑定用户服务失败：$e")
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
}

/**
 * `pm install` 的输出里有没有成功那一行（纯函数，钉在单测里）。
 *
 * 成功时是单独一行 `Success`；失败是 `Failure [INSTALL_FAILED_…]` 或一段异常栈，整段原样留给日志。
 */
internal fun pmInstallSucceeded(output: String): Boolean =
    output.lineSequence().any { it.trim() == "Success" }
