package com.branchbase.terminal

import android.app.Application
import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException

/**
 * 能力桥的门面：壳在这里注入能力（[host]），会话起来时由 [onSessionCreated] 把客户端脚本与监听准备好。
 *
 * 桥本身不认识 GitHub / Token —— 那些全在壳注入的 [TerminalBridgeHost] 里（`app/src/terminal/java` 的接线类）。
 * 没注入时脚本照样在，只是要能力的命令会如实回 `BRIDGE_UNAVAILABLE`。
 */
object TerminalBridge {

    private const val TAG = "Terminal"

    /** 壳注入的能力实现；`null` = 没装。 */
    @Volatile
    var host: TerminalBridgeHost? = null

    /**
     * 本机动作（剪贴板 / 通知 / 前台状态）；[install] 之后才有。
     *
     * **必须在应用启动时挂上**（早于任何 Activity）：它靠 `ActivityLifecycleCallbacks` 数「有几个界面拿到焦点」，
     * 而第一条会话是在终端页的首帧里建的 —— 那时页面早已 `onResume`，会话起来时才挂的话这一页永远数不到，
     * `clip get` 会一直误报「应用不在前台」（真机踩过）。
     */
    @Volatile
    internal var local: TerminalBridgeLocal? = null

    /** 此刻拿到焦点的 Activity；`open` 借它的上下文发起启动（没有时为 `null`）。 */
    fun focusedActivity(): android.app.Activity? = local?.focusedActivity()

    /** 应用启动时由壳装上（`Application.onCreate`）：挂生命周期回调。 */
    fun install(context: Context) {
        val app = context.applicationContext as? Application ?: run {
            Log.w(TAG, "能力桥装不上：applicationContext 不是 Application")
            return
        }
        local = TerminalBridgeLocal(app)
    }

    /**
     * 每条会话起来之前调用（主线程）：把客户端脚本写进会话的 `$HOME`、起监听。
     *
     * 失败只记日志 —— 终端会话照常可用，只是桥命令会报连不上。
     */
    fun onSessionCreated(context: Context) {
        val app = context.applicationContext
        try {
            TerminalBridgeScripts.install(File(app.filesDir, "home"))
        } catch (e: IOException) {
            Log.w(TAG, "能力桥客户端脚本写不进去：${e.javaClass.simpleName}")
        }
        TerminalBridgeServer.start(app)
    }
}
