package com.branchbase.ui.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.branchbase.R
import com.branchbase.core.update.UpdateStore
import com.branchbase.core.update.UpdateSurface
import com.branchbase.core.update.feedText
import com.branchbase.core.update.isCritical
import com.branchbase.core.update.pendingPushes
import com.branchbase.downloader.NotificationPermission
import com.branchbase.downloader.NotificationPolicy
import com.branchbase.ui.settings.NotificationPrefsRuntime

/**
 * 更新相关的系统通知（规格 `docs/specs/update-feed-design.md` §5.3）。
 *
 * 三条渠道：`branchbase_updates`（测试版更新）、`branchbase_events`（普通重大事件）、
 * `branchbase_events_urgent`（紧急事件，HIGH，横幅弹出）。
 * 前台拉取（[com.branchbase.core.update.UpdateRuntime]）与后台周期任务
 * （[com.branchbase.core.update.UpdateWorker]）走的是同一个入口 [push]。
 *
 * 事件只在**后台**发通知：用户正看着界面时由宿主直接弹详情（规格 §5.3）。
 *
 * ## 权限
 *
 * 没授权就**不发，也不弹权限请求**：申请只发生在用户主动表态的两处 ——
 * 引导页选了「追更」、设置里打开「重大事件推送」（规格 §5.3）。
 * 发不出去的通知不记「已推过」，授权之后下一次拉取还会再出。
 */
object UpdateNotifications {

    const val CHANNEL_UPDATES = "branchbase_updates"
    const val CHANNEL_EVENTS = "branchbase_events"

    /**
     * 「更新提醒」的 HIGH 渠道：横幅开时测试版更新走它。
     *
     * 与 [CHANNEL_EVENTS_URGENT] 同一条理由：重要度只在首次创建时定下，App 抬不了已建渠道，
     * 所以另起一条而不是把 [CHANNEL_UPDATES] 抬上去（已装的包立刻生效，用户在老渠道上的选择也不被动）。
     */
    const val CHANNEL_UPDATES_ALERT = "branchbase_updates_alert"

    /**
     * 紧急事件（`level = critical`）的渠道：HIGH，横幅弹出。
     *
     * 渠道的重要度只在**首次创建**时定下，之后重建同名渠道改不了（系统只接受用户自己改）——
     * 所以紧急事件另起一条渠道，而不是把 [CHANNEL_EVENTS] 抬上去：已装的包也能立刻生效，
     * 用户在老渠道上的选择也不被动。
     */
    const val CHANNEL_EVENTS_URGENT = "branchbase_events_urgent"

    /** 点事件通知进 App 时带在启动 Intent 上的事件 id（`MainActivity` 读它，宿主画详情）。 */
    const val EXTRA_EVENT_ID = "com.branchbase.update.EVENT_ID"

    /** 测试版更新：整条替换（新的顶掉旧的），不按版本堆。 */
    private const val ID_UPDATE = 0x0F01

    /** 事件：一条事件一条通知（id 取哈希的低 16 位，两条事件撞在一起会互相顶掉）。 */
    private const val ID_EVENT_BASE = 0x0F10
    private const val ID_EVENT_MASK = 0xFFFF
    private const val ID_EVENT_ACTION_OFFSET = 0x1_0000

    /**
     * 把这次判定里该发的通知发出去；返回**真的发出去了**的条目（调用方据此记「已推过」）。
     *
     * 没权限、渠道被用户在系统设置里关掉、`notify` 抛异常 —— 这三种都算没发出去。
     */
    fun push(context: Context, surfaces: List<UpdateSurface>): List<UpdateSurface> {
        if (!NotificationPermission.isGranted(context) || !NotificationPermission.notificationsEnabled(context)) {
            return emptyList()
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return emptyList()
        val pending = pendingPushes(surfaces, UpdateStore.pushedEventIds(context), UpdateStore.notifiedVersionCode(context))
        if (pending.isEmpty()) return emptyList()
        ensureChannels(context)
        val language = context.resources.configuration.locales[0].language
        // App 偏好（锁屏 / 横幅 / 静默）与下载通知读的是同一份运行时真源
        val policy = NotificationPrefsRuntime.policy()
        return pending.filter { surface ->
            val (channelId, id, notification) = when (surface) {
                is UpdateSurface.UpdateNotice -> Triple(
                    if (policy.banner) CHANNEL_UPDATES_ALERT else CHANNEL_UPDATES,
                    ID_UPDATE,
                    updateNotice(context, surface, policy),
                )

                is UpdateSurface.EventPush -> Triple(
                    if (surface.item.isCritical) CHANNEL_EVENTS_URGENT else CHANNEL_EVENTS,
                    ID_EVENT_BASE + (surface.item.id.hashCode() and ID_EVENT_MASK),
                    event(context, surface, language, policy),
                )

                else -> return@filter false
            }
            channelOpen(manager, channelId) && runCatching { manager.notify(id, notification) }.isSuccess
        }
    }

    /**
     * 建渠道，**每次都重写名称与描述**（与 `:downloader` 的下载通知同一条理由）：
     * 渠道只在首次创建时命名，之后不改的话，用户在系统设置里看到的渠道名会永远停在安装那一刻的语言上。
     * 重要度等用户可见的开关属于用户，重建不会覆盖。
     *
     * 公开：壳在启动时调一次，让用户在系统设置里一上来就能看到并调这几条渠道
     * （建渠道不发通知）。
     */
    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_UPDATES,
                context.getString(R.string.update_channel_updates_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.update_channel_updates_desc) },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_UPDATES_ALERT,
                context.getString(R.string.update_channel_updates_alert_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = context.getString(R.string.update_channel_updates_alert_desc) },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_EVENTS,
                context.getString(R.string.update_channel_events_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.update_channel_events_desc) },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_EVENTS_URGENT,
                context.getString(R.string.update_channel_events_urgent_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = context.getString(R.string.update_channel_events_urgent_desc) },
        )
    }

    /** 渠道被用户在系统设置里关掉（重要度 = 无）时 `notify` 会静默失败 —— 提前识别出来，算没发出去。 */
    private fun channelOpen(manager: NotificationManager, channelId: String): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            manager.getNotificationChannel(channelId)?.importance != NotificationManager.IMPORTANCE_NONE

    /** 测试版更新：标题「测试版有新版本」，点开进 App（规格 §5.3）。 */
    private fun updateNotice(
        context: Context,
        surface: UpdateSurface.UpdateNotice,
        policy: NotificationPolicy,
    ): Notification =
        builder(context, if (policy.banner) CHANNEL_UPDATES_ALERT else CHANNEL_UPDATES)
            .setContentTitle(context.getString(R.string.update_notice_title))
            .setContentText(
                context.getString(
                    R.string.update_notice_body,
                    surface.track.versionName,
                    surface.track.versionCode,
                ),
            )
            .setSilent(policy.silent)
            .setVisibility(visibility(policy.lockscreen))
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setContentIntent(launchIntent(context, eventId = null, requestCode = 0))
            .build()

    /** 重大事件：标题 / 正文取清单里的双语字段；点开进 App 看详情，有 `url` 再给「了解更多」。 */
    private fun event(
        context: Context,
        surface: UpdateSurface.EventPush,
        language: String,
        policy: NotificationPolicy,
    ): Notification {
        val item = surface.item
        val requestCode = ID_EVENT_BASE + (item.id.hashCode() and ID_EVENT_MASK)
        val builder = builder(context, if (item.isCritical) CHANNEL_EVENTS_URGENT else CHANNEL_EVENTS)
            .setSilent(policy.silent)
            .setVisibility(visibility(policy.lockscreen))
            .setContentTitle(feedText(item.titleZh, item.titleEn, language))
            .setContentText(feedText(item.bodyZh, item.bodyEn, language))
            .setStyle(NotificationCompat.BigTextStyle().bigText(feedText(item.bodyZh, item.bodyEn, language)))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(launchIntent(context, eventId = item.id, requestCode = requestCode))
        // API 26 以下没有渠道，重要度落在单条通知上：紧急事件同样要横幅弹出。
        if (item.isCritical && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setPriority(NotificationCompat.PRIORITY_HIGH)
        }
        // 清单里的外链不在应用内打开（规格 §3.4）：只交给系统浏览器，且只认 https。
        item.url?.takeIf { it.startsWith("https://") }?.let { url ->
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            builder.addAction(
                R.drawable.ic_stat_download,
                context.getString(R.string.action_learn_more),
                PendingIntent.getActivity(
                    context,
                    requestCode + ID_EVENT_ACTION_OFFSET,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        return builder.build()
    }

    private fun builder(context: Context, channelId: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setAutoCancel(true)

    /** 锁屏可见性：开 = 锁屏上显示内容；关 = 锁屏上不显示（通知栏里照常）。 */
    private fun visibility(lockscreen: Boolean): Int =
        if (lockscreen) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_SECRET

    /**
     * 点通知回应用（与 `:downloader` 同一套 `getLaunchIntentForPackage`）。
     * 带事件 id 时宿主会把那条事件的详情画出来；`requestCode` 不同的两条通知各拿各的 PendingIntent。
     */
    private fun launchIntent(context: Context, eventId: String?, requestCode: Int): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (eventId != null) intent.putExtra(EXTRA_EVENT_ID, eventId)
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            // API 31+ 必须显式声明可变性
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
