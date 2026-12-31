package com.branchbase.terminal

import android.content.Context
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Process
import android.system.Os
import android.util.Log
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore

/**
 * 能力桥的监听端：一条后台线程 `accept`，每条连接一个协程（最多 [MAX_CONCURRENT] 条同时在跑）。
 *
 * ## 为什么是文件系统上的 unix socket
 *
 * 客户端是终端里的 `nc -U <路径>`，它只能连**文件系统**上的 socket（抽象命名空间要 NUL 开头的地址，
 * 命令行传不进去）。socket 建在应用私有目录（`filesDir`，0700）里，别的应用进不来；
 * 再加上 `SO_PEERCRED`（[LocalSocket.getPeerCredentials]）核对对端 uid —— 两道门都过了才处理请求。
 *
 * 进程被杀后 socket 文件会留在盘上（文件系统 socket 不会自动清），所以每次起监听前先删掉旧的。
 *
 * ## 线程
 *
 * - `accept` 线程只做阻塞的 `accept()`，拿到连接就丢给协程；
 * - 每条连接的读写与命令都在 `Dispatchers.IO` 上（socket 是阻塞 IO；命令里会走网络，要等）；
 * - 读请求有超时（[READ_TIMEOUT_MS]），免得一个连上来又不说话的连接一直占着名额。
 */
internal object TerminalBridgeServer {

    private const val TAG = "Terminal"
    private const val SOCKET_NAME = "bridge.sock"
    private const val MAX_CONCURRENT = 4
    private const val READ_TIMEOUT_MS = 10_000
    private const val BACKLOG = 50

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(MAX_CONCURRENT)
    private val running = AtomicBoolean(false)

    @Volatile
    private var server: LocalServerSocket? = null

    /** 绑好地址的那个 `LocalSocket`（fd 归它和 [server] 共用）：要一直拿着引用，见 [start]。 */
    @Volatile
    private var binder: LocalSocket? = null

    /** socket 文件的路径（会话环境 `BRANCHBASE_BRIDGE` 与客户端脚本的兜底路径都按它算）。 */
    fun socketPath(context: Context): String = File(context.applicationContext.filesDir, SOCKET_NAME).path

    /**
     * 起监听（幂等；已在跑就直接返回 `true`）。主线程调用（本机动作的回调挂在主 Looper 上）。
     *
     * 起不来只记日志、返回 `false`：终端会话照常可用，只是桥命令会报连不上。
     */
    @Synchronized
    fun start(context: Context): Boolean {
        if (running.get()) return true
        val app = context.applicationContext
        val file = File(socketPath(app))
        return try {
            file.parentFile?.mkdirs()
            file.delete()
            // 文件系统 socket：`LocalServerSocket(String)` 只建**抽象命名空间**的 socket，而 `nc -U` 连的是文件系统路径
            // （命令行传不进 NUL 开头的地址）。所以先拿一个 `LocalSocket` 绑到带 FILESYSTEM 命名空间的地址上，
            // 再用 `LocalServerSocket(FileDescriptor)` 把同一个 fd 包成监听端。
            // binder 要一直拿着：`LocalSocketImpl` 的 finalizer 会关掉没人引用的 fd。
            val bound = LocalSocket()
            bound.bind(LocalSocketAddress(file.path, LocalSocketAddress.Namespace.FILESYSTEM))
            Os.listen(bound.fileDescriptor, BACKLOG)
            val socket = LocalServerSocket(bound.fileDescriptor)
            binder = bound
            server = socket
            running.set(true)
            Thread({ acceptLoop(socket) }, "terminal-bridge").apply { isDaemon = true }.start()
            Log.i(TAG, "能力桥监听已启动：${file.path}")
            true
        } catch (e: Exception) {
            // 绑不上（路径太长 / SELinux 拒 / 旧 socket 文件删不掉）、不是 Application、listen 失败…… 都在这里收掉：
            // 桥起不来不该影响终端会话，命令那边会如实报「连不上」。
            Log.w(TAG, "能力桥监听起不来：${e.javaClass.simpleName}")
            false
        }
    }

    private fun acceptLoop(socket: LocalServerSocket) {
        while (running.get()) {
            val client = try {
                socket.accept()
            } catch (e: IOException) {
                // 正常结局只有一种：监听被关掉（进程退出时线程本来也一起没了）。
                Log.d(TAG, "能力桥监听结束：${e.javaClass.simpleName}")
                return
            }
            scope.launch { serve(client) }
        }
    }

    private suspend fun serve(client: LocalSocket) {
        try {
            if (!gate.tryAcquire()) {
                reply(client, TerminalBridgeExit.BRIDGE, TerminalBridgeErrorCode.BUSY, "too many bridge requests in flight")
                return
            }
            try {
                handle(client)
            } finally {
                gate.release()
            }
        } catch (e: Throwable) {
            // 单条连接出错不能带走整条监听；连接在这里关掉，客户端那边会看到「连不上」。
            Log.w(TAG, "能力桥连接处理出错：${e.javaClass.simpleName}")
        } finally {
            runCatching { client.close() }
                .onFailure { Log.d(TAG, "关闭能力桥连接失败：${it.javaClass.simpleName}") }
        }
    }

    private suspend fun handle(client: LocalSocket) {
        val input = BufferedInputStream(client.inputStream)
        val output = client.outputStream
        val credentials = runCatching { client.peerCredentials }.getOrNull()
        if (credentials == null || credentials.uid != Process.myUid()) {
            reply(client, TerminalBridgeExit.BRIDGE, TerminalBridgeErrorCode.UNAUTHORIZED_PEER, "the bridge only serves this app's own processes")
            return
        }
        val request = try {
            client.soTimeout = READ_TIMEOUT_MS
            TerminalBridgeProtocol.read(input)
        } catch (e: TerminalBridgeProtocolException) {
            reply(client, TerminalBridgeExit.BRIDGE, TerminalBridgeErrorCode.BAD_REQUEST, e.message ?: "bad request")
            return
        } catch (e: SocketTimeoutException) {
            reply(client, TerminalBridgeExit.BRIDGE, TerminalBridgeErrorCode.BAD_REQUEST, "timed out reading the request")
            return
        }
        val actions = TerminalBridge.local
        if (actions == null) {
            reply(client, TerminalBridgeExit.BRIDGE, TerminalBridgeErrorCode.UNAVAILABLE, "the bridge is not ready")
            return
        }
        val response = TerminalBridgeCommands.run(request.command, request.args, TerminalBridge.host, actions)
        TerminalBridgeProtocol.write(output, response.exitCode, response.body)
    }

    private fun reply(client: LocalSocket, exitCode: Int, code: String, message: String) {
        TerminalBridgeProtocol.write(client.outputStream, exitCode, terminalBridgeErrorBody(code, message))
    }
}
