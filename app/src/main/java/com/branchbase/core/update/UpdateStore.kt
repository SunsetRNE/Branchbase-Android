package com.branchbase.core.update

import android.content.Context
import com.branchbase.BuildConfig
import com.branchbase.cache.networkMetered
import com.branchbase.core.LocalPrefs
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.settings.gitProxy
import com.branchbase.ui.settings.updateAuto
import com.branchbase.ui.settings.updateCheckInterval
import com.branchbase.ui.settings.updateEventsPush
import com.branchbase.ui.settings.updateFollow
import com.branchbase.ui.settings.updateTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Authenticator
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.URI
import java.net.URL

/**
 * 拉取与缓存（规格 `docs/specs/update-feed-design.md` §4.3）。
 *
 * - 清单原文落 `filesDir/update_feed.json`；etag / 上次拉取时间 / 「稍后」落 `LocalPrefs.STATE_FILE`。
 *   两者都不进 `ui_settings.xml`（`core/AppPrefs.kt` 的拆分表：设置文件只放纯设置小标量）。
 * - 失败不打扰用户：记一条日志，调用方拿上一份好的清单继续。
 */
object UpdateStore {

    const val FEED_URL = "https://sunsetrne.github.io/branchbase-feed/feed.json"

    private const val TAG = "UpdateFeed"
    private const val CACHE_FILE = "update_feed.json"
    private const val KEY_ETAG = "update_feed_etag"
    private const val KEY_LAST_CHECKED = "update_last_checked_at"
    private const val KEY_DISMISSED = "update_dismissed_version_code"
    private const val KEY_HIDDEN_ANNOUNCEMENTS = "update_hidden_announcements"
    private const val KEY_AUTO_DOWNLOADED = "update_auto_downloaded"
    private const val KEY_PUSHED_EVENTS = "update_pushed_events"
    private const val KEY_NOTIFIED_VERSION = "update_notified_version_code"
    private const val KEY_SCHEDULED_INTERVAL = "update_scheduled_interval"

    sealed interface FetchResult {
        data class Updated(val feed: UpdateFeed) : FetchResult
        data object NotModified : FetchResult
        data object Failed : FetchResult
    }

    private fun cacheFile(context: Context): File = File(context.filesDir, CACHE_FILE)

    /** 上一份好的清单；没有或解析不了返回 null。 */
    fun cached(context: Context): UpdateFeed? {
        val file = cacheFile(context)
        if (!file.isFile) return null
        val raw = runCatching { file.readText() }.getOrNull() ?: return null
        return UpdateFeedParser.parse(raw)
    }

    fun lastCheckedAt(context: Context): Long =
        LocalPrefs.state(context).getLong(KEY_LAST_CHECKED, 0L)

    /** 距上次拉取是否已满所选间隔（前台节流与后台周期共用这一把尺）。 */
    fun due(context: Context): Boolean =
        System.currentTimeMillis() - lastCheckedAt(context) >= updateCheckInterval(context).millis

    fun local(context: Context): UpdateLocal = UpdateLocal(
        applicationId = BuildConfig.APPLICATION_ID,
        versionCode = BuildConfig.VERSION_CODE,
        follow = updateFollow(context),
        trackChoice = updateTrack(context),
        dismissedVersionCode = LocalPrefs.state(context).getInt(KEY_DISMISSED, 0),
        hiddenAnnouncementIds = LocalPrefs.state(context).getStringSet(KEY_HIDDEN_ANNOUNCEMENTS, emptySet()).orEmpty().toSet(),
        pushedEventIds = pushedEventIds(context),
        eventsPush = updateEventsPush(context),
        autoDownload = autoDownloadAllowed(context),
    )

    /** 自动更新的网络条件（规格 §6.6）：关 = 不自动；「仅 Wi-Fi」要求当前网络不计费。 */
    private fun autoDownloadAllowed(context: Context): Boolean = when (updateAuto(context)) {
        UpdateAuto.OFF -> false
        UpdateAuto.WIFI_ONLY -> !networkMetered(context)
        UpdateAuto.ALWAYS -> true
    }

    /** 自动下载已经发起过的那个构建（`包名:版本码`）；避免每次拉取都重新下一遍。 */
    fun autoDownloaded(context: Context): String? =
        LocalPrefs.state(context).getString(KEY_AUTO_DOWNLOADED, null)

    /** 记下「这个构建已经自动发起过下载」。 */
    fun markAutoDownloaded(context: Context, key: String) {
        LocalPrefs.state(context).edit().putString(KEY_AUTO_DOWNLOADED, key).apply()
    }

    /** 已经推过通知的事件 id。 */
    fun pushedEventIds(context: Context): Set<String> =
        LocalPrefs.state(context).getStringSet(KEY_PUSHED_EVENTS, emptySet()).orEmpty().toSet()

    /** 已经发过「测试版有新版本」通知的最高版本码；0 = 还没发过。 */
    fun notifiedVersionCode(context: Context): Int =
        LocalPrefs.state(context).getInt(KEY_NOTIFIED_VERSION, 0)

    /**
     * 记下「这些通知真的发出去了」：[UpdateNotifications.push] 返回的条目（权限没给、渠道被关的不算）。
     * 事件 id 进集合、测试版更新记最高版本码 —— 下次判定时它们不再出（规格 §5.3 / §7）。
     */
    fun markPushed(context: Context, posted: List<UpdateSurface>) {
        if (posted.isEmpty()) return
        val state = LocalPrefs.state(context)
        val events = posted.filterIsInstance<UpdateSurface.EventPush>().map { it.item.id }
        val version = posted.filterIsInstance<UpdateSurface.UpdateNotice>().maxOfOrNull { it.track.versionCode } ?: 0
        val editor = state.edit()
        if (events.isNotEmpty()) {
            editor.putStringSet(KEY_PUSHED_EVENTS, pushedEventIds(context) + events)
        }
        if (version > 0) editor.putInt(KEY_NOTIFIED_VERSION, version)
        editor.apply()
    }

    /**
     * 记下「这些事件已经送到用户眼前了」：在前台弹过详情。
     *
     * 与 [markPushed] 记的是同一份登记 —— 判定只看「送没送到」，不区分走的哪条路。
     */
    fun markEventsPushed(context: Context, ids: Set<String>) {
        if (ids.isEmpty()) return
        val state = LocalPrefs.state(context)
        state.edit().putStringSet(KEY_PUSHED_EVENTS, pushedEventIds(context) + ids).apply()
    }

    /** 周期任务当前排的是哪一档间隔（[UpdateWorker.schedule] 用来决定要不要重排）；没排过 = null。 */
    fun scheduledInterval(context: Context): String? =
        LocalPrefs.state(context).getString(KEY_SCHEDULED_INTERVAL, null)

    /** 记下周期任务排的间隔；传 null = 撤掉了。 */
    fun setScheduledInterval(context: Context, interval: String?) {
        val editor = LocalPrefs.state(context).edit()
        if (interval == null) editor.remove(KEY_SCHEDULED_INTERVAL) else editor.putString(KEY_SCHEDULED_INTERVAL, interval)
        editor.apply()
    }

    /** 记下「这个版本点过稍后」：同一版本不再弹。 */
    fun dismissVersion(context: Context, versionCode: Int) {
        LocalPrefs.state(context).edit().putInt(KEY_DISMISSED, versionCode).apply()
    }

    /** 记下「这条公告不再显示」。 */
    fun hideAnnouncement(context: Context, id: String) {
        val state = LocalPrefs.state(context)
        val hidden = state.getStringSet(KEY_HIDDEN_ANNOUNCEMENTS, emptySet()).orEmpty().toSet() + id
        state.edit().putStringSet(KEY_HIDDEN_ANNOUNCEMENTS, hidden).apply()
    }

    /**
     * 拉一次清单。304 = 命中缓存；解析失败 / 网络失败 = [FetchResult.Failed]：缓存里的上一份原样留着。
     *
     * 无论成败都会记下「这次检查过了」，否则断网时每次进主界面都会重试一遍。
     */
    suspend fun fetch(context: Context): FetchResult = withContext(Dispatchers.IO) {
        val state = LocalPrefs.state(context)
        val etag = state.getString(KEY_ETAG, null)
        state.edit().putLong(KEY_LAST_CHECKED, System.currentTimeMillis()).apply()

        val proxy = proxyConfig(context)
        if (proxy?.auth != null) {
            // 只应答代理的质询；普通请求拿不到凭据。
            Authenticator.setDefault(object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication? =
                    if (requestorType == RequestorType.PROXY) proxy.auth else null
            })
        }
        var connection: HttpURLConnection? = null
        try {
            val url = URL(FEED_URL)
            connection = (if (proxy != null) url.openConnection(proxy.proxy) else url.openConnection())
                as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "Branchbase/${BuildConfig.VERSION_CODE}")
            connection.setRequestProperty("Accept", "application/json")
            if (!etag.isNullOrEmpty()) connection.setRequestProperty("If-None-Match", etag)

            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    Logger.remote("更新清单未变更（304）", TAG)
                    FetchResult.NotModified
                }

                HttpURLConnection.HTTP_OK -> {
                    val raw = connection.inputStream.bufferedReader().use { it.readText() }
                    val feed = UpdateFeedParser.parse(raw)
                    if (feed == null) {
                        Logger.warn(LogCategory.REMOTE_EXEC, TAG, "更新清单解析失败，保留上一份")
                        FetchResult.Failed
                    } else {
                        cacheFile(context).writeText(raw)
                        connection.getHeaderField("ETag")?.let {
                            state.edit().putString(KEY_ETAG, it).apply()
                        }
                        Logger.remote("更新清单已更新（${feed.builds.size} 个包）", TAG)
                        FetchResult.Updated(feed)
                    }
                }

                else -> {
                    Logger.warn(LogCategory.REMOTE_EXEC, TAG, "更新清单拉取失败 HTTP $code")
                    FetchResult.Failed
                }
            }
        } catch (e: Exception) {
            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "更新清单拉取异常：$e")
            FetchResult.Failed
        } finally {
            connection?.disconnect()
            if (proxy?.auth != null) Authenticator.setDefault(null)
        }
    }

    private data class ProxyConfig(val proxy: Proxy, val auth: PasswordAuthentication?)

    /**
     * 清单拉取走「Git 行为管理」里那份代理（与 Rust 侧同一份设置）；没设就走系统默认。
     *
     * 地址形如 `http://user:pass@host:7890` / `socks5://host:1080`，解析不了就当作没设。
     */
    private fun proxyConfig(context: Context): ProxyConfig? {
        val raw = gitProxy(context).trim()
        if (raw.isEmpty()) return null
        return runCatching {
            val uri = URI(raw)
            val host = uri.host ?: return@runCatching null
            val port = uri.port.takeIf { it > 0 } ?: return@runCatching null
            val type = if (uri.scheme.equals("socks5", ignoreCase = true)) Proxy.Type.SOCKS else Proxy.Type.HTTP
            val userInfo = uri.userInfo?.split(':', limit = 2)
            val auth = userInfo?.let {
                PasswordAuthentication(it[0], (it.getOrNull(1) ?: "").toCharArray())
            }
            ProxyConfig(Proxy(type, InetSocketAddress(host, port)), auth)
        }.getOrNull()
    }
}
