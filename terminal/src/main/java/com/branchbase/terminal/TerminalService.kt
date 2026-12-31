package com.branchbase.terminal

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * 终端会话的前台服务：页面关掉后会话继续跑，靠它保活；每条活着的会话一条通知。
 *
 * - 生命周期由会话表驱动：还有活着的会话就留在前台，最后一条结束就撤通知并停掉自己；
 * - 前台通知绑在「第一条活着的会话」上；它结束时换绑到下一条，旧的那条随会话通知一起撤；
 * - 通知上的「结束会话」以 [ACTION_KILL] 回到这里（服务已在前台，后台拉起也允许）。
 *
 * 进程被系统杀掉时会话一起没（伪终端主端关闭，shell 收到 SIGHUP），所以 `START_NOT_STICKY`：
 * 不让系统在没有会话时把空服务拉起来。
 */
class TerminalService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var inForeground = false
    private var foregroundSessionId = NO_SESSION

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            // 第一次发射是「当前值」，留给 onStartCommand 统一处理（它必须先让服务进前台）。
            TerminalSessionManager.sessions.drop(1).collect { sync() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_KILL) {
            TerminalSessionManager.find(intent.getLongExtra(EXTRA_SESSION_ID, NO_SESSION))
                ?.let { TerminalSessionManager.finish(it) }
        }
        sync()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** 按会话表对齐前台状态与通知。 */
    private fun sync() {
        val states = TerminalSessionManager.sessions.value
        val first = states.firstOrNull { it.isLive }?.session
        if (first == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            inForeground = false
            foregroundSessionId = NO_SESSION
            stopSelf()
            return
        }
        if (!inForeground || foregroundSessionId != first.id) {
            enterForeground(first)
        }
        states.forEach { state ->
            if (state.isLive) {
                TerminalNotifications.postSession(this, state.session)
            } else {
                TerminalNotifications.cancelSession(this, state.session)
            }
        }
    }

    private fun enterForeground(session: TerminalSession) {
        val id = TerminalNotifications.sessionNotificationId(session.id)
        val notification = TerminalNotifications.sessionNotification(this, session)
        // 进不了前台（清单缺类型、系统拒绝）时不能让异常把整个应用带崩：记一条日志、停掉服务，
        // 会话照常留在页面里用（只是页面关掉后没有保活）。
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(id, notification)
            }
        }.onFailure { error ->
            Log.e(TAG, "终端前台服务进不了前台：${error.javaClass.simpleName}")
            inForeground = false
            stopSelf()
            return
        }
        inForeground = true
        foregroundSessionId = session.id
    }

    companion object {
        private const val TAG = "Terminal"
        const val ACTION_KILL = "com.branchbase.terminal.action.KILL_SESSION"
        const val EXTRA_SESSION_ID = "com.branchbase.terminal.extra.SESSION_ID"
        private const val NO_SESSION = -1L

        /** 拉起服务（由 [TerminalSessionManager.create] 在页面里调用，应用在前台）。 */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, TerminalService::class.java))
        }

        /**
         * 让服务按当前会话表重新对齐一次通知。
         *
         * 会话刚起来时还没有通知权限，通知发不出去；用户随后点了「允许」，得立刻补发（否则要等会话状态变化）。
         */
        fun refresh(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, TerminalService::class.java))
        }
    }
}
