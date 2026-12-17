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
 * 任何一步不成立都返回 [Result.Unavailable] 或 [Result.Failed]，由调用方退回系统安装器；
 * 每一种不成立在返回前都先写一行日志 —— 用户服务在另一个进程里，原因只写在这边才查得到。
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

        /** 这一刻用不了（没运行、没授权、绑定没成）。 */
        data object Unavailable : Result
    }

    /** 绑定用户服务的三种结局；后两种都到不了「连上」，各有一行日志。 */
    private sealed interface Bind {
        /** 连上了，拿到用户服务的 Binder。 */
        data class Connected(val service: IUpdateInstaller) : Bind

        /** `bindUserService` 当场抛异常（参数不对、没权限、服务端不认），或连上时没给 Binder。 */
        data object Rejected : Bind

        /** 连上之前就断开：服务端没把用户服务拉起来，或那个进程起来又退了。 */
        data object Dropped : Bind
    }

    private const val TAG = "ShizukuInstall"
    private const val PERMISSION_REQUEST_CODE = 0x5A17
    private const val SERVICE_TAG = "branchbase-installer"

    /**
     * 绑定最多等这么久。
     *
     * Shizuku 服务端自己 30 秒没把用户服务拉起来就会回调断开；本地留得比它长，才来得及先收到那条断开、
     * 写进日志 —— 原因只在服务端日志里有，客户端只看得到「断了」。
     */
    private const val BIND_TIMEOUT_MS = 45_000L

    private val mainHandler = Handler(Looper.getMainLooper())

    /** 日志里带上服务端的样子（API 版本与 uid），才好判断问题出在客户端还是服务端。 */
    private val serverInfo: String
        get() = runCatching { "服务端 version=${Shizuku.getVersion()} uid=${Shizuku.getUid()}" }
            .getOrDefault("服务端信息读不到")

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
        if (_state.value != State.READY) {
            Logger.remote("静默安装跳过：Shizuku 状态 ${_state.value}", TAG)
            return Result.Unavailable
        }
        val app = context.applicationContext
        // `processNameSuffix` 在 API 13.1.5 里是**必填**的：`bindUserService` 打包参数时对它做
        // `Objects.requireNonNull(..., "process name suffix must not be null")`，漏设就在客户端抛 NPE、
        // 绑定失败、静默安装永远退回系统安装器（2026-12-17 真机日志）。`tag` 只用来区分同一个组件的多个服务。
        val args = Shizuku.UserServiceArgs(ComponentName(app.packageName, ShizukuUserService::class.java.name))
            .daemon(false)
            .tag(SERVICE_TAG)
            .processNameSuffix(SERVICE_TAG)
        val outcome = withTimeoutOrNull(BIND_TIMEOUT_MS) { bind(args) }
        if (outcome == null) {
            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "绑定用户服务超时（${BIND_TIMEOUT_MS}ms 内没连上；$serverInfo）")
            return Result.Unavailable
        }
        // 被拒 / 连上前断开：原因已经在 bind() 里写过。
        val service = (outcome as? Bind.Connected)?.service ?: return Result.Unavailable
        return try {
            withContext(Dispatchers.IO) {
                val output = service.install(file.absolutePath)
                if (pmInstallSucceeded(output)) {
                    Logger.remote("静默安装成功（pm install -r --user 0）：${output.take(120)}", TAG)
                    Result.Installed
                } else {
                    Result.Failed(output)
                }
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

    /** 绑定用户服务；被拒 / 连上前断开都先写一行日志再返回。 */
    private suspend fun bind(args: Shizuku.UserServiceArgs): Bind =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { cont ->
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        if (!cont.isActive) return
                        if (binder == null) {
                            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "用户服务连上了但没给 Binder（$serverInfo）")
                            cont.resume(Bind.Rejected)
                        } else {
                            cont.resume(Bind.Connected(IUpdateInstaller.asInterface(binder)))
                        }
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        if (!cont.isActive) return
                        Logger.warn(LogCategory.REMOTE_EXEC, TAG, "用户服务在连上之前就断开（服务端没拉起来或进程退出；$serverInfo）")
                        cont.resume(Bind.Dropped)
                    }
                }
                cont.invokeOnCancellation {
                    mainHandler.post { runCatching { Shizuku.unbindUserService(args, connection, true) } }
                }
                try {
                    Shizuku.bindUserService(args, connection)
                } catch (e: Exception) {
                    Logger.warn(LogCategory.REMOTE_EXEC, TAG, "绑定用户服务失败：$e（$serverInfo）")
                    if (cont.isActive) cont.resume(Bind.Rejected)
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
