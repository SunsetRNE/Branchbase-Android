package com.branchbase.core

import android.content.Context
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * Rust 引擎的**后台单飞启动**：加载 `.so`、落 CA、重放代理，全部离开主线程。
 *
 * ## 为什么需要它（M2 412 / versionCode 417）
 *
 * 416 的 `MainActivity.onCreate` 在 `setContent` 之前同步调用 `RustBridge.gitInitSsl(...)`：
 * 这一行会首次触碰 `RustBridge` → 类初始化 → `System.loadLibrary("branchbase_core")`
 * （`libbranchbase_core.so` 10.74 MiB），随后由 native 写/校验 186 KiB 的 CA bundle，
 * 再把路径交给 libgit2（`GIT_OPT_SET_SSL_CERT_LOCATIONS`）。同时它还会读一次密文库里的
 * git 代理并在主线程重放。任何一个慢 IO 都直接吃掉首帧预算。
 *
 * **Android 上 `GIT_OPT_SET_SSL_CERT_LOCATIONS` 必然失败**（vendored OpenSSL 被强制 `no-stdio`，
 * 见 `docs/specs/git-tls-ca-NOTES.md` §3）：失败只表示「CA 没进 store」，不是「TLS 不可用」——
 * 信任由 Rust 侧 `check_cert` 回调完成。因此 [init] 按 [GitSslInit] 三态写日志：
 * store 应用 / callback-only（WARN + 原文，**不是** ERROR）/ 真失败（证书文件写不进）才 ERROR。
 * [awaitReady] 的 `true` / `false` 语义不变：callback-only 也是 `true`（网络操作照常等它完成）。
 *
 * 现在由 [start] 在 `Application.onCreate` 里交给 IO 协程做一次（幂等），
 * 结果是一个 [Deferred]；需要 CA / 代理**已经就位**的 git 网络操作先 `awaitReady()`。
 *
 * ## 为什么不会出现「JNI 没加载完就被调用」
 *
 * 两层保险：
 * 1. `RustBridge` 自己的 `init { }` 仍然保留 `System.loadLibrary` —— 任何 native 调用
 *    都会先完成类初始化；[start] 只是把这件事提前到 IO 线程，不改变语义；
 * 2. `RustBridge` 里 8 个会走 HTTPS / 代理的 git 操作在调用 native 前 `awaitReady()`，
 *    等 CA 与代理都装好；如果 [start] 从未被调用（单测 / 旧入口），`awaitReady()` 立即返回
 *    `true`，退回「按需加载」的旧行为，不会把单测卡死。
 *
 * CA 落盘用**版本目录** `cacheDir/ca-v1`：native 侧本来就按内容幂等（相同就不重写），
 * 版本目录保证将来 CA 来源/格式变化时不会读到上一版的旧文件。
 */
object RustRuntime {

    /** CA 目录版本：内容/格式变化时 +1；旧目录留着不碍事。 */
    internal const val CA_DIR_VERSION = "ca-v1"

    private val started = java.util.concurrent.atomic.AtomicBoolean(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var ready: Deferred<Boolean>? = null

    /** 启动一次（幂等）。放在 `Application.onCreate` 最前面附近即可，不阻塞调用方。 */
    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val app = context.applicationContext
        ready = scope.async { init(app) }
    }

    /**
     * 等「CA 已交给 libgit2（或确认走证书回调）+ 代理已重放」完成。
     *
     * 返回 `false` = **真失败**（证书文件写不进 / `.so` 未重编），调用方按原有错误路径处理；
     * `true` / 从未启动都按「可以继续」处理。Android `no-stdio` 的 callback-only 是**成功**，
     * 不是失败（信任走 Rust 侧 `check_cert`）。
     */
    suspend fun awaitReady(): Boolean = ready?.await() ?: true

    internal fun caDir(context: Context): File =
        File(context.applicationContext.cacheDir, CA_DIR_VERSION)

    private fun init(app: Context): Boolean {
        val dir = caDir(app)
        val ssl = runCatching { RustBridge.gitInitSsl(dir.absolutePath) }.getOrElse {
            GitSslInit.Failed("引擎不可用（native 库未加载或调用失败：${it.javaClass.simpleName}）")
        }
        val sslOk = when (ssl) {
            // store 装上（host / 桌面平台）：正常路径
            is GitSslInit.StoreApplied -> {
                Logger.ui("git TLS 证书初始化完成", "SSL")
                true
            }
            // Android no-stdio：store 装不上，但信任走 check_cert 回调 —— **不是失败**，
            // 原文进日志供归因；不要再打「本次进程的 HTTPS …可能失败」（那行是旧误报）。
            is GitSslInit.CallbackOnly -> {
                Logger.ui("git TLS 证书初始化完成（CA 存储不可用，改用证书回调校验）", "SSL")
                Logger.warn(
                    LogCategory.LOCAL_TASK,
                    "SSL",
                    "CA 存储不可用，改用证书回调校验（${ssl.detail}）",
                )
                true
            }
            // 只有证书文件写不进这类真失败才 ERROR
            is GitSslInit.Failed -> {
                Logger.ui("git TLS 证书初始化失败", "SSL")
                Logger.error(
                    LogCategory.LOCAL_TASK,
                    "SSL",
                    "git TLS 证书初始化失败：${ssl.message}（CA 目录 ${dir.name}）",
                )
                false
            }
        }

        // 代理值在密文库（可能含 user:pass@），只在后台读一次并交给进程内槽位。
        val proxy = runCatching { CredentialVault.get(app, CredentialVault.ID_GIT_PROXY) }.getOrNull()
        if (!proxy.isNullOrBlank() && !RustBridge.setGitProxy(app.cacheDir.absolutePath, proxy)) {
            Logger.ui("git 代理恢复失败（本次将直连）", "Proxy")
        }
        return sslOk
    }
}
