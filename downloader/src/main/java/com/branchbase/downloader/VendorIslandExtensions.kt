package com.branchbase.downloader

import android.app.Notification
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.NotificationCompat
import java.util.Locale

/**
 * 厂商官方 SDK 的**注入点**。
 *
 * `:downloader` 不引任何厂商 SDK（引了就等于把下载模块绑死在某一家的系统上）。
 * OPPO 这类「必须用官方 SDK + 必须申请白名单」的能力，由 `:app`（或未来的插件）
 * 从外面把 SDK 调用注进来：
 *
 * ```kotlin
 * DownloaderRuntime.registerIslandExtension(
 *     OppoLiveAlertExtension(attacher = { ctx, builder, state -> OPPOSDK.attach(...) }),
 * )
 * ```
 *
 * @return true = 已接管这条通知（内置兜底路径不再执行）；false = 交回内置路径。
 */
fun interface IslandAttacher {
    fun attach(
        context: Context,
        builder: NotificationCompat.Builder,
        state: DownloadNotificationState,
    ): Boolean
}

/**
 * 三家厂商的**内置**「上岛」实现。
 *
 * 共同约定：
 * - 只在本厂商设备上 `isAvailable`（判断结果缓存，`isAvailable` 会被每个进度 tick 调用）；
 * - 一律只改**同一条**通知（extras / style），不另发一条 —— 否则用户会在通知栏看到两条；
 * - 任何一步失败都静默（岛不显示是白名单问题，不是错误）。
 */
object VendorIslandExtensions {

    /**
     * 默认装配清单。App 把它塞进 [DownloaderConfig.islandExtensions] 即可；
     * 不想要某一家的行为，从这里删掉一行就行。
     */
    fun defaults(): List<DownloadIslandExtension> = listOf(
        GoogleLiveUpdateExtension(),
        XiaomiSuperIslandExtension(),
        OppoLiveAlertExtension(),
    )
}

// ───────────────────────── 谷歌：Android 16 Live Updates ─────────────────────────

/**
 * Android 16 的「实时更新」（promoted ongoing notification）。
 *
 * 使用 AndroidX Core 1.17 的公开 ProgressStyle 与提升请求 API。
 * Android 16 以下保留原有普通进度通知；提升请求不是显示保证，
 * 用户开关、渠道设置与系统策略仍参与最终决定。
 *
 * 另外清单里必须声明 `POST_PROMOTED_NOTIFICATIONS`，否则 Android 16 上系统不会把通知提升为实时更新。
 */
class GoogleLiveUpdateExtension(
    var attacher: IslandAttacher? = null,
) : DownloadIslandExtension {

    override val id: String get() = ID
    override val vendor: IslandVendor get() = IslandVendor.GOOGLE


    @Volatile
    private var cachedSupport: Boolean? = null

    override fun isAvailable(context: Context): Boolean = cachedSupport ?: (
        Build.VERSION.SDK_INT >= API_36
        ).also { cachedSupport = it }

    override fun decorate(
        context: Context,
        builder: NotificationCompat.Builder,
        state: DownloadNotificationState,
    ) {
        val attached = attacher?.let {
            runCatching { it.attach(context, builder, state) }.getOrDefault(false)
        } ?: false
        if (attached) return
        val style = NotificationCompat.ProgressStyle()
            .setProgressSegments(listOf(NotificationCompat.ProgressStyle.Segment(100)))
            .setProgress(state.percent ?: 0)
            .setProgressIndeterminate(state.indeterminate)
        builder.setStyle(style)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(state.percent?.let { "$it%" } ?: "下载中")
            .setOngoing(true)
        if (prefersColorized(context)) builder.setColorized(true)
    }

    @Volatile
    private var cachedColorize: Boolean? = null

    /** 这台机器上提升「实时更新」要不要带 colorized（实测一次就缓存）。 */
    private fun prefersColorized(context: Context): Boolean =
        cachedColorize ?: LiveUpdateRules.colorize { colorized ->
            // 探测搭不起来（极少见）就按「不带 colorized」这条较新的规则走
            runCatching { promotable(context, colorized) }.getOrDefault(true)
        }.also { cachedColorize = it }

    /**
     * 现搭一条最小的进度通知，只问系统「这样能不能被提升」—— 不发出去。
     *
     * **实测而不是看版本号**：AOSP 36.0 要「请求了 colorized」才可提升，36.1 起带 `setRequestPromotedOngoing`
     * 的通知**不得**请求 colorized；而本机的 ColorOS 16.1 报的是 36.0，行为却按 36.1 的规则 ——
     * 看版本号会判反，判反的结果是静默的：通知照常显示，只是不上岛。
     */
    private fun promotable(context: Context, colorized: Boolean): Boolean {
        val builder = Notification.Builder(context, DownloadNotifications.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(" ")
            .setOngoing(true)
            .setStyle(Notification.ProgressStyle().setProgress(0))
        builder.addExtras(Bundle().apply { putBoolean(NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING, true) })
        if (colorized) builder.setColorized(true)
        return builder.build().hasPromotableCharacteristics()
    }

    internal companion object {
        internal const val ID = "google.live_update"
        private const val API_36 = 36
    }
}

/**
 * 「实时更新」要不要请求 `colorized` —— 两个小版本的规则相反，交给实测。
 *
 * - AOSP 36.0：通知要**请求了 colorized**（且样式是进度 / 通话 / 大文本 / 无）才可被提升；
 * - 36.1 起：带 `setRequestPromotedOngoing` 的通知**不得**请求 colorized。
 *
 * 厂商会在报出来的版本号上撒谎（本机就是），所以规则只问一件事：不带 colorized 时能不能提升。
 */
internal object LiveUpdateRules {

    /**
     * @param promotable 现搭一条最小进度通知，问系统「带 / 不带 colorized 时可不可被提升」
     * @return true = 要加 colorized（只有带上才可提升时）
     */
    fun colorize(promotable: (colorized: Boolean) -> Boolean): Boolean = !promotable(false)
}

// ───────────────────────── 小米：超级岛 / 焦点通知 ─────────────────────────

/**
 * 小米超级岛（焦点通知）。
 *
 * 官方文档写明「按普通通知发送 + 在 extras 里加 `miui.focus.param`（JSON）」，是否上岛由系统决定：
 * - 支持岛且应用**拿到了焦点通知权限** → 以岛形态显示；
 * - 没权限 / 系统版本低 → 按普通通知显示（参数里的 `filterWhenNoPermission=false` 保证不会连普通通知都被吞掉）。
 *
 * 判定用官方文档给的 `Settings.System` 键 `notification_focus_protocol`：
 * 1/2 = 老焦点通知，3 = 超级岛。这里 ≥ 2 就挂参数 —— 参数本身对老版本无害。
 */
class XiaomiSuperIslandExtension(
    var attacher: IslandAttacher? = null,
) : DownloadIslandExtension {

    override val id: String get() = ID
    override val vendor: IslandVendor get() = IslandVendor.XIAOMI

    @Volatile
    private var cachedSupport: Boolean? = null

    override fun isAvailable(context: Context): Boolean = cachedSupport ?: (
        MANUFACTURERS.any { Build.MANUFACTURER.equals(it, ignoreCase = true) } &&
            XiaomiFocusProtocol.version(context) >= 2
        ).also { cachedSupport = it }

    override fun decorate(
        context: Context,
        builder: NotificationCompat.Builder,
        state: DownloadNotificationState,
    ) {
        val attached = attacher?.let {
            runCatching { it.attach(context, builder, state) }.getOrDefault(false)
        } ?: false
        if (attached) return
        val extras = Bundle().apply {
            putString(XiaomiIslandPayload.EXTRA_PARAM, XiaomiIslandPayload.build(state))
        }
        builder.addExtras(extras)
    }

    internal companion object {
        internal const val ID = "xiaomi.super_island"
        private val MANUFACTURERS = listOf("xiaomi", "redmi", "poco")
    }
}

/** 小米焦点通知的版本查询（官方文档：`notification_focus_protocol`，0 = 不支持）。 */
internal object XiaomiFocusProtocol {

    private const val KEY = "notification_focus_protocol"

    fun version(context: Context): Int =
        runCatching { Settings.System.getInt(context.contentResolver, KEY, 0) }.getOrDefault(0)
}

/**
 * 小米 `miui.focus.param` 的 JSON 构造（**纯函数，可单测**）。
 *
 * 只带「状态栏文案 + 焦点通知标题/内容」这几个稳定字段：
 * - 不带图片（`miui.focus.pics`）—— 没有需要展示的素材，带空 Bundle 反而多余；
 * - 大岛 / 小岛的分区模板字段随系统版本变化，字段名以《小米超级岛模板库》为准，
 *   这里不硬编码模板结构，缺失时系统会退化成普通焦点通知。
 */
internal object XiaomiIslandPayload {

    /** 岛参数（字符串，JSON）。 */
    const val EXTRA_PARAM = "miui.focus.param"

    /** 岛图片（Bundle<Icon>）：不传图片时无需携带，保留常量只为对照官方文档。 */
    const val EXTRA_PICS = "miui.focus.pics"

    /** 运营场景（仅用于厂商侧统计，不要写业务数据）。 */
    private const val BUSINESS = "file_download"

    fun build(state: DownloadNotificationState): String {
        val ticker = state.progressText
        return buildString {
            append("{\"param_v2\":{")
            append("\"protocol\":1")
            append(",\"business\":\"").append(BUSINESS).append('"')
            append(",\"updatable\":").append(state.isActive)
            append(",\"enableFloat\":false")
            append(",\"islandFirstFloat\":false")
            // false = 没拿到焦点通知权限时按普通通知显示（绝不能让通知消失）
            append(",\"filterWhenNoPermission\":false")
            append(",\"ticker\":\"").append(escape(ticker)).append('"')
            append(",\"param_island\":{\"islandProperty\":1}")
            append(",\"baseInfo\":{")
            append("\"title\":\"").append(escape(state.title)).append('"')
            append(",\"content\":\"").append(escape(state.sizeText)).append('"')
            append("}}")
            append('}')
        }
    }

    /** JSON 字符串转义（标题来自网络，必须转义，否则会拼出非法 JSON 让整条参数被丢弃）。 */
    internal fun escape(raw: String): String {
        val out = StringBuilder(raw.length + 8)
        for (ch in raw) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch < ' ') {
                    out.append("\\u%04x".format(Locale.ROOT, ch.code))
                } else {
                    out.append(ch)
                }
            }
        }
        return out.toString()
    }
}

// ───────────────────────── OPPO：ColorOS 实况通知 ─────────────────────────

/**
 * ColorOS「实况通知 / 流体云」。
 *
 * 此扩展只保留普通通知基线和厂商 SDK 的 [attacher] 注入点，不声称已经接入专有协议。
 * Android 16 通用实时更新由 [GoogleLiveUpdateExtension] 在所有 API 36 设备上请求，
 * 是否映射为 ColorOS 流体云需实机验证；不将用户授权开关等同于厂商 SDK 接入。
 *
 * **不写任何私有的 `oplus.*` extras**：字段名没有公开来源，猜错既没用还可能干扰系统。
 */
class OppoLiveAlertExtension(
    var attacher: IslandAttacher? = null,
) : DownloadIslandExtension {

    override val id: String get() = ID
    override val vendor: IslandVendor get() = IslandVendor.OPPO

    @Volatile
    private var cachedSupport: Boolean? = null

    override fun isAvailable(context: Context): Boolean = cachedSupport
        ?: MANUFACTURERS.any { Build.MANUFACTURER.equals(it, ignoreCase = true) }
            .also { cachedSupport = it }

    override fun decorate(
        context: Context,
        builder: NotificationCompat.Builder,
        state: DownloadNotificationState,
    ) {
        val attached = attacher?.let {
            runCatching { it.attach(context, builder, state) }.getOrDefault(false)
        } ?: false
        if (attached) return
        // 实况通知的基线形态：常驻、只响一次、归类进度
        builder.setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_PROGRESS)
    }

    internal companion object {
        internal const val ID = "oppo.live_alert"
        private val MANUFACTURERS = listOf("oppo", "oneplus", "realme")
    }
}
