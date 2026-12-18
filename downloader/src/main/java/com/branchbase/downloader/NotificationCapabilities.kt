package com.branchbase.downloader

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/**
 * 系统通知的**五项能力**：通知栏 / 锁屏 / 横幅 / 静默 / 灵动岛。
 *
 * ## 为什么拆开
 *
 * 「能不能发通知」在用户那里不是一个开关，而是五个各自有出路的落点：通知栏被关时下载照常、
 * 锁屏被关时通知照样进通知栏、灵动岛没开时只是退回普通通知。把它们揉成一个布尔值，
 * 界面上就会出现「开了但没反应」的按钮 —— 所以每一项都要**自己探测、自己给出路**。
 *
 * ## 五项不是一回事（[NotificationCapabilityGrant]）
 *
 * | 能力 | 谁说了算 | 「申请」能做什么 |
 * |------|---------|----------------|
 * | 通知栏 | 运行时权限 `POST_NOTIFICATIONS` + 应用级总开关 | 真权限：还能弹授权框就直接弹，否则去设置 |
 * | 锁屏 / 横幅 / 静默 | **渠道属性**（建渠道时定下，用户可在系统设置里改） | 没有权限可申请，只能去设置 |
 * | 灵动岛 | 系统 / 厂商开关（Android 16 起是「实时更新」提升） | 没有权限可申请，只能去设置 |
 *
 * 也就是说：只有通知栏能「申请」，其余四项的「申请」= 把用户送到对的那个系统设置页。
 * 这层差别必须如实写进模型，否则调用方会以为点一下就该有反应。
 *
 * ## 探测读什么
 *
 * - 公开 API：权限与总开关、渠道原值（[NotificationChannelReading]）、Android 16 的实时更新提升位；
 * - AOSP 隐藏但带 `@Readable` 的 `Settings.Secure` 全局锁屏键（真机实测普通 App 读得到）；
 * - 厂商按应用的开关：只纳入**真机实测读得到、且值会跟着真实状态变**的那一组
 *   （ColorOS 的横幅 / 锁屏 / 铃声 / 振动，见 `OplusAppSwitches`）。
 *
 * 其余读不到的（小米焦点通知授权、渠道上的 ColorOS 私有字段）就是 [NotificationCapabilityState.UNKNOWN]，
 * 由界面如实显示「跟随系统」并给一条去设置的路 —— **不猜**。原始读数都放在
 * [NotificationCapabilityStatus.evidence] 里供日志排障。
 *
 * 规则全是纯函数（[NotificationCapabilityRules]），不碰 Android 类型，可直接单测。
 */
object NotificationCapabilities {

    /** 下载进度通知的渠道 id（公开：壳要按 id 探测渠道级能力）。 */
    const val DOWNLOAD_CHANNEL_ID: String = DownloadNotifications.CHANNEL_ID

    /** 「下载完成提醒」的渠道 id（横幅开时走它，HIGH）。 */
    const val DOWNLOAD_DONE_CHANNEL_ID: String = DownloadNotifications.CHANNEL_DONE_ID

    /**
     * 探测五项能力的当前状态。**只读、无副作用**：不会为了探测去建渠道 ——
     * 渠道不存在就是「还不知道」，不是「没开」（建渠道是 `ensureChannels` 的事）。
     */
    fun probe(context: Context, channels: NotificationChannels = NotificationChannels()): List<NotificationCapabilityStatus> {
        val manager = NotificationManagerCompat.from(context)
        val promotedSupported = Build.VERSION.SDK_INT >= API_36
        val promotedAllowed = if (promotedSupported) {
            runCatching { manager.canPostPromotedNotifications() }.getOrNull()
        } else {
            null
        }
        return NotificationCapabilityRules.snapshot(
            permission = NotificationPermission.status(context),
            notificationsEnabled = NotificationPermission.notificationsEnabled(context),
            all = channels.all.map { readChannel(context, it) },
            banner = channels.banner.map { readChannel(context, it) },
            audible = channels.audible.map { readChannel(context, it) },
            lockScreenGlobal = lockScreenGlobal(context),
            vendor = OplusAppSwitches.read(context),
            promotedSupported = promotedSupported,
            promotedAllowed = promotedAllowed,
            islandVendor = IslandVendor.ofDevice(),
        )
    }

    /**
     * 这一项现在能做什么来「申请」它。
     *
     * 只有 [NotificationCapabilityState.REQUESTABLE] 的通知栏会拿到 [NotificationCapabilityRequest.Permission]
     * （调用方用 `ActivityResultContracts.RequestPermission` 弹）；其余一律是 [NotificationCapabilityRequest.Settings] ——
     * 灵动岛在 Android 16 上有专门的设置页，落到具体哪一页由这里决定，调用方不用知道。
     */
    fun request(context: Context, status: NotificationCapabilityStatus): NotificationCapabilityRequest =
        when {
            status.capability == NotificationCapability.SHADE &&
                status.state == NotificationCapabilityState.REQUESTABLE ->
                NotificationCapabilityRequest.Permission(NotificationPermission.PERMISSION)

            status.capability == NotificationCapability.ISLAND && Build.VERSION.SDK_INT >= API_36 ->
                NotificationCapabilityRequest.Settings(promotionSettingsIntent(context))

            else -> NotificationCapabilityRequest.Settings(NotificationPermission.settingsIntent(context))
        }

    /** 读一条渠道的原始属性（公开 API；渠道不存在或系统低于 Android 8 时 `exists = false`）。 */
    fun readChannel(context: Context, channelId: String): NotificationChannelReading {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return NotificationChannelReading(channelId)
        val channel = runCatching {
            NotificationManagerCompat.from(context).getNotificationChannel(channelId)
        }.getOrNull() ?: return NotificationChannelReading(channelId)
        return NotificationChannelReading(
            id = channelId,
            exists = true,
            importance = channel.importance,
            lockscreenVisibility = channel.lockscreenVisibility,
            hasSound = channel.sound != null,
            // `getVibrationEnabled()` 在 API 26 起废弃；模式非空才是真的开着振动。
            vibrationEnabled = channel.vibrationPattern?.isNotEmpty() == true,
        )
    }

    /**
     * 全局「锁屏上显示通知」开关（1 = 开，0 = 关；读不到 = null）。
     *
     * AOSP 没有公开 API，`Settings.Secure` 里这个键是隐藏的但带 `@Readable`（源码层面允许三方读）；
     * 2026-12-18 真机实测 ColorOS 16.1 上普通 App 读得到。读不到（别的厂商 / 以后改了键名）就是 null，
     * 规则按「未知」处理，不猜。
     */
    private fun lockScreenGlobal(context: Context): Int? = runCatching {
        Settings.Secure.getInt(context.contentResolver, KEY_LOCK_SCREEN_SHOW_NOTIFICATIONS)
    }.getOrNull()

    /**
     * Android 16「实时更新 / 提升」的应用设置页；系统没有这一页时退回应用通知设置。
     *
     * 这一页就是用户在系统里开关「灵动岛」的地方（`promoted` 那一位），与 `canPostPromotedNotifications()` 读的是同一位。
     */
    private fun promotionSettingsIntent(context: Context): Intent {
        val promotion = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (promotion.resolveActivity(context.packageManager) != null) return promotion
        return NotificationPermission.settingsIntent(context)
    }

    private const val API_36 = 36
    private const val KEY_LOCK_SCREEN_SHOW_NOTIFICATIONS = "lock_screen_show_notifications"
}

/** 系统通知的五项能力（顺序即界面顺序）。 */
enum class NotificationCapability {
    /** 通知栏：通知能不能出现在通知栏里。 */
    SHADE,

    /** 锁屏：通知能不能出现在锁屏上。 */
    LOCKSCREEN,

    /** 横幅：通知能不能从屏幕顶部弹出。 */
    BANNER,

    /** 静默：通知是不是不响不震。 */
    SILENT,

    /** 灵动岛：通知能不能被提升成实时更新（各家叫法不同，见 [IslandVendor]）。 */
    ISLAND,
    ;

    /** 日志里的固定中文名（诊断行按约定固定中文，不随界面语言变）。 */
    val logName: String
        get() = when (this) {
            SHADE -> "通知栏"
            LOCKSCREEN -> "锁屏"
            BANNER -> "横幅"
            SILENT -> "静默"
            ISLAND -> "灵动岛"
        }
}

/** 这项能力由谁授予 —— 决定「申请」能做什么，也决定界面该给哪种出路。 */
enum class NotificationCapabilityGrant {
    /** 运行时权限（只有通知栏是）。 */
    RUNTIME_PERMISSION,

    /** 渠道属性：App 建渠道时定下，用户可在系统设置里改；已建渠道 App 改不了。 */
    CHANNEL_SETTING,

    /** 系统 / 厂商开关：App 只能读，改只能把用户送到设置页。 */
    SYSTEM_SWITCH,
}

/**
 * 一项能力现在的状态。
 *
 * [GRANTED] / [BLOCKED] / [PARTIAL] 是读数；[REQUESTABLE] 只可能出现在真权限上；
 * [UNSUPPORTED] 是这台设备没有这项能力；[UNKNOWN] 是**读不到**（渠道还没建、或厂商没公开）——
 * 后两者必须和「没开」区分开，否则会把「系统没说」画成「系统不让」。
 */
enum class NotificationCapabilityState {
    /** 现在就是放行的。 */
    GRANTED,

    /** 读得到的渠道里有的放行、有的不放行。 */
    PARTIAL,

    /** 还没给权限，但 App 还能直接弹系统授权框。 */
    REQUESTABLE,

    /** 已被关掉；App 弹什么都没用，只能去系统设置。 */
    BLOCKED,

    /** 这台设备 / 这个系统版本没有这项能力。 */
    UNSUPPORTED,

    /** 读不到。 */
    UNKNOWN,
}

/** 一项能力的读数。 */
data class NotificationCapabilityStatus(
    val capability: NotificationCapability,
    val grant: NotificationCapabilityGrant,
    val state: NotificationCapabilityState,
    /** 探测依据的原始读数（排障 / 日志用，不上界面）。 */
    val evidence: String,
) {
    /** 现在就是放行的。 */
    val granted: Boolean get() = state == NotificationCapabilityState.GRANTED

    /** 还能弹系统授权框（只有通知栏会有）。 */
    val canRequest: Boolean get() = state == NotificationCapabilityState.REQUESTABLE
}

/** 「申请」一项能力的两种出路。 */
sealed interface NotificationCapabilityRequest {

    /** 真权限：调用方用 `ActivityResultContracts.RequestPermission` 弹系统授权框。 */
    data class Permission(val permission: String) : NotificationCapabilityRequest

    /** 不是权限：只能把用户送到系统设置页（调用方用 Activity 上下文启动即可）。 */
    data class Settings(val intent: Intent) : NotificationCapabilityRequest
}

/**
 * App 侧的通知偏好（**意愿**，不是系统状态）。
 *
 * 四个开关各管一件事；系统那边放不放行由 [NotificationCapabilities] 探测，
 * 两者是「意愿 ∧ 放行」的关系 —— 意愿开着、系统关着，通知就是出不来，界面不能把它画成一个骗人的开关。
 */
data class NotificationPolicy(
    /** 锁屏上显示通知（逐条通知 `setVisibility`）。 */
    val lockscreen: Boolean = true,
    /** 提醒类通知走 HIGH 渠道（下载完成 / 更新提醒），会从屏幕顶部弹出。 */
    val banner: Boolean = true,
    /** 请求「上岛」（Android 16 实时更新提升 + 厂商扩展）。 */
    val island: Boolean = true,
    /** 提醒类通知静默（不响不震、不弹横幅）。 */
    val silent: Boolean = false,
)

/**
 * 探测时纳入的渠道（三组，各管各的能力）。
 *
 * 为什么不是一份：下载进度渠道按设计就是 LOW、不弹不响，把它算进「横幅 / 静默」，
 * 会把「渠道本来就是这个重要度」画成「被系统关了」。
 */
data class NotificationChannels(
    /** 锁屏：每一条通知都算。 */
    val all: List<String> = emptyList(),
    /** 横幅：本来就该从屏幕顶部弹出的渠道（下载完成提醒 / 更新提醒 / 紧急事件）。 */
    val banner: List<String> = emptyList(),
    /** 静默：本来就该响的渠道（上面这些再加普通重大事件）。 */
    val audible: List<String> = emptyList(),
)

/**
 * 一条渠道的原始读数（公开 API 读到的，不做解释）。
 *
 * 原样保留而不是直接换成结论：厂商会在这些值上叠自己的开关（ColorOS 的渠道里就多出
 * `mShowBanner` / `mOpush` 这类字段），排障时要先看系统到底存了什么。
 */
data class NotificationChannelReading(
    val id: String,
    val exists: Boolean = false,
    /** `NotificationManager.IMPORTANCE_*`；渠道不存在时为 `IMPORTANCE_NONE`。 */
    val importance: Int = NotificationManager.IMPORTANCE_NONE,
    /** `NotificationChannel.getLockscreenVisibility()` 的原值；可能是文档里没有的「未设置」。 */
    val lockscreenVisibility: Int = LOCKSCREEN_UNSET,
    val hasSound: Boolean = false,
    val vibrationEnabled: Boolean = false,
) {
    companion object {
        /**
         * 锁屏可见性的「跟随全局」：不在 `Notification` 的公开取值里（实机 ColorOS 16 上就是它），
         * 对应 AOSP 的 `NotificationManager.VISIBILITY_NO_OVERRIDE`（@hide）。
         * 读到它 = 渠道没就锁屏表过态，锁屏上显不显示由系统 / 用户的全局设置决定。
         */
        const val LOCKSCREEN_UNSET = -1000
    }
}

/**
 * 五项能力的判定规则（**纯函数**，不碰 Android 运行时，可直接单测）。
 *
 * 每一项都只回答「公开 API 读到的这些值意味着什么」，不替系统做决定，也不猜厂商的私有开关。
 */
internal object NotificationCapabilityRules {

    fun snapshot(
        permission: NotificationPermission.Status,
        notificationsEnabled: Boolean,
        all: List<NotificationChannelReading>,
        banner: List<NotificationChannelReading>,
        audible: List<NotificationChannelReading>,
        lockScreenGlobal: Int?,
        vendor: OplusAppSwitches.Reading?,
        promotedSupported: Boolean,
        promotedAllowed: Boolean?,
        islandVendor: IslandVendor,
    ): List<NotificationCapabilityStatus> = listOf(
        shade(permission, notificationsEnabled),
        lockscreen(all, lockScreenGlobal, vendor?.lockScreenVisibility),
        banner(banner, vendor?.banner),
        silent(audible, vendor),
        island(promotedSupported, promotedAllowed, islandVendor),
    )

    /**
     * 通知栏：权限与总开关**都**放行才算开。
     *
     * 权限被拒 = 还能弹授权框（[NotificationCapabilityState.REQUESTABLE]）；
     * 权限给了但总开关被关 = 弹什么都没用（[NotificationCapabilityState.BLOCKED]）。
     * 这两种必须分开，否则用户会反复点一个没有反应的按钮。
     */
    fun shade(
        permission: NotificationPermission.Status,
        notificationsEnabled: Boolean,
    ): NotificationCapabilityStatus {
        val state = when {
            permission == NotificationPermission.Status.DENIED -> NotificationCapabilityState.REQUESTABLE
            !notificationsEnabled -> NotificationCapabilityState.BLOCKED
            else -> NotificationCapabilityState.GRANTED
        }
        return status(
            NotificationCapability.SHADE,
            NotificationCapabilityGrant.RUNTIME_PERMISSION,
            state,
            "permission=$permission, notificationsEnabled=$notificationsEnabled",
        )
    }

    /**
     * 锁屏：渠道的 `lockscreenVisibility` 叠上全局开关与厂商按应用的档位。
     *
     * - 全局关（[globalShow] = 0）：锁屏上什么都不显示，渠道怎么设都没用；
     * - 厂商按应用关（[vendorVisibility] = -1，ColorOS「锁屏通知：不显示」）：同样直接算被关；
     * - `PUBLIC` / `PRIVATE` 都算放行（后者只是不显示内容）；`SECRET`（-1）算被关；
     * - 「跟随全局」（-1000，实机默认）：全局开着就是放行；全局读不到就是「未知」——
     *   读不到 ≠ 被关，不能画成「没开」。
     */
    fun lockscreen(
        channels: List<NotificationChannelReading>,
        globalShow: Int? = null,
        vendorVisibility: Int? = null,
    ): NotificationCapabilityStatus {
        val base = channelScoped(NotificationCapability.LOCKSCREEN, channels) { channel ->
            when (channel.lockscreenVisibility) {
                Notification.VISIBILITY_PUBLIC, Notification.VISIBILITY_PRIVATE ->
                    NotificationCapabilityState.GRANTED

                Notification.VISIBILITY_SECRET ->
                    NotificationCapabilityState.BLOCKED

                NotificationChannelReading.LOCKSCREEN_UNSET ->
                    if (globalShow == 1) NotificationCapabilityState.GRANTED else NotificationCapabilityState.UNKNOWN

                else -> NotificationCapabilityState.UNKNOWN
            }
        }
        val state = when {
            globalShow == 0 -> NotificationCapabilityState.BLOCKED
            vendorVisibility == Notification.VISIBILITY_SECRET -> NotificationCapabilityState.BLOCKED
            else -> base.state
        }
        return base.copy(
            state = state,
            evidence = "global=$globalShow vendorVisibility=$vendorVisibility; ${base.evidence}",
        )
    }

    /**
     * 横幅：提醒渠道的重要度是不是还够 `HIGH`，再叠上厂商按应用的横幅开关。
     *
     * AOSP 没有独立的「横幅」标志位：渠道设置里的「Pop on screen」就是 `importance >= HIGH`（Android 11 起）。
     * 重要度在渠道**首次创建**时定下，之后只有用户能改 —— 所以「未开启」的出路是去设置，
     * App 抬不了已建渠道的重要度（要改只能另起一条渠道，[NotificationPolicy.banner] 就是这么做的）。
     *
     * [vendorBanner] = false（ColorOS「应用通知管理」里把横幅关了）：渠道再高也不会弹，直接算被关。
     */
    fun banner(
        channels: List<NotificationChannelReading>,
        vendorBanner: Boolean? = null,
    ): NotificationCapabilityStatus {
        val base = channelScoped(NotificationCapability.BANNER, channels) { channel ->
            if (channel.importance >= NotificationManager.IMPORTANCE_HIGH) {
                NotificationCapabilityState.GRANTED
            } else {
                NotificationCapabilityState.BLOCKED
            }
        }
        if (vendorBanner != false) return base
        return base.copy(state = NotificationCapabilityState.BLOCKED, evidence = "vendorBanner=false; ${base.evidence}")
    }

    /**
     * 静默：提醒渠道现在是不是不响不震，再叠上厂商按应用的铃声 / 振动开关。
     *
     * 这一项**没有「授予」这回事**：[NotificationCapabilityState.GRANTED] 在这里读作「现在就是静的」，
     * [NotificationCapabilityState.BLOCKED] 读作「现在会响」。App 自己随时能让单条通知静默
     * （`setSilent(true)`，见 [NotificationPolicy.silent]），用户也能在系统设置里把渠道调成静默。
     *
     * [vendor] 里铃声与振动**都**关（ColorOS 的「静音通知」）：渠道带着声音也不会响，直接算静的。
     */
    fun silent(
        channels: List<NotificationChannelReading>,
        vendor: OplusAppSwitches.Reading? = null,
    ): NotificationCapabilityStatus {
        val base = channelScoped(NotificationCapability.SILENT, channels) { channel ->
            val silent = channel.importance <= NotificationManager.IMPORTANCE_LOW ||
                (!channel.hasSound && !channel.vibrationEnabled)
            if (silent) NotificationCapabilityState.GRANTED else NotificationCapabilityState.BLOCKED
        }
        val muted = vendor != null && vendor.ringtone == false && vendor.vibration == false
        if (!muted) return base
        return base.copy(
            state = NotificationCapabilityState.GRANTED,
            evidence = "vendorRingtone=false vendorVibration=false; ${base.evidence}",
        )
    }

    /**
     * 灵动岛：Android 16 起读系统的「实时更新」提升位（`canPostPromotedNotifications()`：
     * 36.0 上是每包开关，36.1 起是 `POST_PROMOTED_NOTIFICATIONS` 权限 / appop + 用户开关）。
     *
     * 它只回答「系统允不允许提升」；一条通知能不能被提升还要看结构条件（见 `LiveUpdateRules`），
     * 厂商还可能叠自己的准入（小米要焦点通知授权，vivo / 华为要审核或权益，OPPO 文档在登录墙后）。
     * 低于 Android 16 的机器没有公开的读取方式 —— 是 [NotificationCapabilityState.UNSUPPORTED] 而不是「没开」：
     * 岛没出现是预期内的，下载与普通通知都不受影响。
     */
    fun island(
        promotedSupported: Boolean,
        promotedAllowed: Boolean?,
        vendor: IslandVendor,
    ): NotificationCapabilityStatus {
        val state = when {
            !promotedSupported -> NotificationCapabilityState.UNSUPPORTED
            promotedAllowed == null -> NotificationCapabilityState.UNKNOWN
            promotedAllowed -> NotificationCapabilityState.GRANTED
            else -> NotificationCapabilityState.BLOCKED
        }
        return status(
            NotificationCapability.ISLAND,
            NotificationCapabilityGrant.SYSTEM_SWITCH,
            state,
            "promotedSupported=$promotedSupported, promotedAllowed=$promotedAllowed, vendor=$vendor",
        )
    }

    /**
     * 渠道级能力的汇总：读得到的渠道里全放行 = 放行，全被关 = 被关，有放有禁 = 部分。
     *
     * 「读不到」不参与表决（渠道还没建、或值是「未设置」），一个读得到的都没有才是「未知」——
     * 否则「系统没说」会被画成「系统不让」。
     */
    private fun channelScoped(
        capability: NotificationCapability,
        channels: List<NotificationChannelReading>,
        of: (NotificationChannelReading) -> NotificationCapabilityState,
    ): NotificationCapabilityStatus {
        val known = channels.filter { it.exists }.map(of).filter { it != NotificationCapabilityState.UNKNOWN }
        val state = when {
            known.isEmpty() -> NotificationCapabilityState.UNKNOWN
            known.all { it == NotificationCapabilityState.GRANTED } -> NotificationCapabilityState.GRANTED
            known.all { it == NotificationCapabilityState.BLOCKED } -> NotificationCapabilityState.BLOCKED
            else -> NotificationCapabilityState.PARTIAL
        }
        val evidence = channels.joinToString("; ") { channel ->
            val value = when (capability) {
                NotificationCapability.LOCKSCREEN -> "lockscreen=${channel.lockscreenVisibility}"
                NotificationCapability.BANNER -> "importance=${channel.importance}"
                NotificationCapability.SILENT ->
                    "importance=${channel.importance}, sound=${channel.hasSound}, vibration=${channel.vibrationEnabled}"

                else -> ""
            }
            if (channel.exists) "${channel.id}: $value" else "${channel.id}: absent"
        }.ifEmpty { "no channels" }
        return status(capability, NotificationCapabilityGrant.CHANNEL_SETTING, state, evidence)
    }

    private fun status(
        capability: NotificationCapability,
        grant: NotificationCapabilityGrant,
        state: NotificationCapabilityState,
        evidence: String,
    ) = NotificationCapabilityStatus(capability, grant, state, evidence)
}
