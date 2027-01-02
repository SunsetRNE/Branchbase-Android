package com.branchbase.terminal

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.io.File

/**
 * 终端会话的通知：每条活着的会话一条常驻通知（点开回到终端、带「结束会话」），
 * 空闲自动结束时再补一条说明。
 *
 * 前台服务的通知就是「第一条活着的会话」那条（见 [TerminalService]），所以这里只管造与发。
 */
internal object TerminalNotifications {

    const val CHANNEL_ID = "terminal_sessions"

    /** 能力桥 `notify` 命令的频道。 */
    const val BRIDGE_CHANNEL_ID = "terminal_bridge"

    /** 还没有会话可显示时给前台服务垫的那条（会话刚起又立刻结束的那一瞬）。 */
    const val PLACEHOLDER_ID = 6999

    private const val SESSION_ID_BASE = 7000
    private const val IDLE_NOTICE_ID_BASE = 7100
    private const val BRIDGE_NOTICE_ID_BASE = 7200
    private const val BRIDGE_NOTICE_ID_SPAN = 800
    private const val KILL_REQUEST_OFFSET = 1_000_000

    /** `notify` 的通知 id 轮转（7200..7999），同一秒里发好几条也不互相盖掉。 */
    private val bridgeNoticeCounter = java.util.concurrent.atomic.AtomicInteger(0)

    /** 会话通知的 id（会话编号从 1 起，进程内不重复）。 */
    fun sessionNotificationId(sessionId: Long): Int = SESSION_ID_BASE + (sessionId % 1000).toInt()

    fun sessionNotification(context: Context, session: TerminalSession): Notification {
        ensureChannel(context)
        return builder(context)
            .setContentTitle(session.title)
            .setContentText(sessionLocation(context, session) ?: context.getString(R.string.terminal_notification_running))
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            // 前台服务起来后立刻显示，不等系统那几秒的延迟。
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openIntent(context, session.id))
            .addAction(0, context.getString(R.string.terminal_notification_end), killIntent(context, session.id))
            .build()
    }

    fun placeholder(context: Context): Notification {
        ensureChannel(context)
        return builder(context)
            .setContentTitle(context.getString(R.string.terminal_title))
            .setContentText(context.getString(R.string.terminal_notification_running))
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** 发 / 更新一条会话通知。 */
    @SuppressLint("MissingPermission") // canPost() 查过 POST_NOTIFICATIONS
    fun postSession(context: Context, session: TerminalSession) {
        if (!canPost(context)) return
        NotificationManagerCompat.from(context)
            .notify(sessionNotificationId(session.id), sessionNotification(context, session))
    }

    fun cancelSession(context: Context, session: TerminalSession) {
        NotificationManagerCompat.from(context).cancel(sessionNotificationId(session.id))
    }

    /** 空闲自动结束后的说明（会话通知已经撤了，这条留着让用户知道它为什么没了）。 */
    @SuppressLint("MissingPermission") // canPost() 查过 POST_NOTIFICATIONS
    fun postIdleEnded(context: Context, session: TerminalSession) {
        if (!canPost(context)) return
        ensureChannel(context)
        val notification = builder(context)
            .setContentTitle(session.title)
            .setContentText(context.getString(R.string.terminal_notification_idle_ended, TerminalSessionManager.idleMinutes))
            .setAutoCancel(true)
            .setContentIntent(openIntent(context, session.id))
            .build()
        NotificationManagerCompat.from(context)
            .notify(IDLE_NOTICE_ID_BASE + (session.id % 1000).toInt(), notification)
    }

    /**
     * 能力桥 `notify` 命令发的一条通知（独立频道、会响）；点开回到终端页。
     *
     * @return `false` = 通知权限没给（系统会静默丢掉，所以要如实告诉调用方）。
     */
    @SuppressLint("MissingPermission") // canPost() 查过 POST_NOTIFICATIONS
    fun postBridge(context: Context, title: String, text: String): Boolean {
        if (!canPost(context)) return false
        ensureBridgeChannel(context)
        val notification = NotificationCompat.Builder(context, BRIDGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_terminal_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openIntent(context, TerminalSessionManager.mostRecentLive()?.id ?: TerminalActivity.NO_SESSION))
            .build()
        val id = BRIDGE_NOTICE_ID_BASE + bridgeNoticeCounter.getAndIncrement() % BRIDGE_NOTICE_ID_SPAN
        NotificationManagerCompat.from(context).notify(id, notification)
        return true
    }

    private fun builder(context: Context): NotificationCompat.Builder =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_terminal_notification)

    /**
     * 通知正文：会话此刻所在的目录（与终端提示符同一套缩写规则，见 [TerminalPathPrompt]）。
     * 还没有读到工作目录时返回 `null`，调用方退回「运行中」。
     */
    private fun sessionLocation(context: Context, session: TerminalSession): String? {
        val cwd = session.cwd.value ?: return null
        return TerminalPathPrompt.location(cwd, File(context.filesDir, "home").path, NOTIFICATION_BUDGET).text
    }

    /** 通知正文给的列数：折叠成一行时大约放得下这么多。 */
    private const val NOTIFICATION_BUDGET = 32

    /** API 33+ 要运行时权限；没给时通知发不出去（前台服务照常跑，系统在「运行中的应用」里仍能看到）。 */
    private fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.terminal_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { setShowBadge(false) },
        )
    }

    /** 能力桥 `notify` 的频道：默认重要度（会响），与会话状态那条静音频道分开。 */
    private fun ensureBridgeChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(BRIDGE_CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                BRIDGE_CHANNEL_ID,
                context.getString(R.string.terminal_bridge_notification_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

    /** 点通知：回到终端页并切到这条会话。 */
    private fun openIntent(context: Context, sessionId: Long): PendingIntent = PendingIntent.getActivity(
        context,
        sessionId.toInt(),
        Intent(context, TerminalActivity::class.java)
            .putExtra(TerminalActivity.EXTRA_SESSION_ID, sessionId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** 「结束会话」：交给服务去杀（服务本来就在前台，后台也允许拉起）。 */
    private fun killIntent(context: Context, sessionId: Long): PendingIntent {
        val intent = Intent(context, TerminalService::class.java)
            .setAction(TerminalService.ACTION_KILL)
            .putExtra(TerminalService.EXTRA_SESSION_ID, sessionId)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val request = KILL_REQUEST_OFFSET + sessionId.toInt()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(context, request, intent, flags)
        } else {
            PendingIntent.getService(context, request, intent, flags)
        }
    }
}
