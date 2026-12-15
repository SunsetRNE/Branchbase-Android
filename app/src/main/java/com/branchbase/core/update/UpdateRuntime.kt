package com.branchbase.core.update

import android.content.Context
import com.branchbase.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/**
 * 更新提示的进程内单一真源（规格 `docs/specs/update-feed-design.md` §4.2）。
 *
 * 设置页与宿主读的是同一份：手动「检查更新」在设置页点，结果由宿主弹出来；
 * 进主界面时的自动检查也走这里。
 */
object UpdateRuntime {

    /** 手动检查的进行态与结果（贴着「检查更新」那一行显示）。 */
    enum class ManualState { IDLE, CHECKING, UP_TO_DATE, FAILED }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _surfaces = MutableStateFlow<List<UpdateSurface>>(emptyList())

    /** 最近一次判定算出来的全部出口；界面按 [visibleSurfaces] 挑当前该画的。 */
    val surfaces: StateFlow<List<UpdateSurface>> = _surfaces.asStateFlow()

    private val _feed = MutableStateFlow<UpdateFeed?>(null)

    /** 最近一次拿到的清单（缓存或刚拉的）；设置页读它显示通道。 */
    val feed: StateFlow<UpdateFeed?> = _feed.asStateFlow()

    private val _manual = MutableStateFlow(ManualState.IDLE)
    val manual: StateFlow<ManualState> = _manual.asStateFlow()

    /** 读一次缓存的清单：设置页刚进来、这一程还没拉取过时用。 */
    fun loadCached(context: Context) {
        scope.launch { _feed.value = withContext(Dispatchers.IO) { UpdateStore.cached(context) } }
    }

    /** 进主界面时调：距上次拉取已满间隔才真的去拉。 */
    fun refreshIfDue(context: Context) {
        if (!UpdateStore.due(context)) return
        scope.launch { apply(context, UpdateStore.fetch(context), manual = false) }
    }

    /** 「检查更新」：忽略间隔、忽略追更开关。 */
    fun checkNow(context: Context) {
        if (_manual.value == ManualState.CHECKING) return
        _manual.value = ManualState.CHECKING
        scope.launch { apply(context, UpdateStore.fetch(context), manual = true) }
    }

    /** 「稍后」：记下这个版本，同一版本不再弹。 */
    fun dismissVersion(context: Context, versionCode: Int) {
        UpdateStore.dismissVersion(context, versionCode)
        _surfaces.update { list ->
            list.filterNot { it is UpdateSurface.UpdatePrompt && it.track.versionCode == versionCode }
        }
    }

    /** 关掉这一条（阻断公告的「知道了」/ 更新弹窗的「立即更新」）；下次拉取时它还在时间窗内会再出。 */
    fun dismiss(surface: UpdateSurface) {
        _surfaces.update { it - surface }
    }

    /** 「不再显示」：把公告 id 记进本地登记，这条公告以后都不出。 */
    fun hideAnnouncement(context: Context, id: String) {
        UpdateStore.hideAnnouncement(context, id)
        _surfaces.update { list ->
            list.filterNot { it is UpdateSurface.Announcement && it.item.id == id }
        }
    }

    /** 离开设置页时清掉上次手动检查的结论：回来时那一行应该是干净的。 */
    fun resetManual() {
        _manual.value = ManualState.IDLE
    }

    /** 自动更新（规格 §6.6）：判定出本包更新就直接下载，不弹窗；同一个构建只发起一次。 */
    private fun autoDownload(context: Context, surfaces: List<UpdateSurface>) {
        surfaces.filterIsInstance<UpdateSurface.UpdateDownload>().forEach { surface ->
            val key = "${surface.build.applicationId}:${surface.track.versionCode}"
            if (UpdateStore.autoDownloaded(context) == key) return@forEach
            UpdateStore.markAutoDownloaded(context, key)
            UpdateInstall.download(
                context,
                surface.build.applicationId,
                surface.track,
                context.getString(
                    R.string.update_download_title,
                    surface.track.versionName,
                    surface.track.versionCode,
                ),
            )
        }
    }

    private fun apply(context: Context, result: UpdateStore.FetchResult, manual: Boolean) {
        val feed = when (result) {
            is UpdateStore.FetchResult.Updated -> result.feed
            UpdateStore.FetchResult.NotModified -> UpdateStore.cached(context)
            // 手动检查失败时不给旧结论：用户刚点了「检查」，拿到的必须是这一次的答案。
            // 后台拉取失败则不打扰用户（规格 §4.3）：缓存里的结论不知道放了多久，不拿它弹窗。
            is UpdateStore.FetchResult.Failed -> if (manual) null else return
        }
        val surfaces = decide(feed, UpdateStore.local(context), System.currentTimeMillis(), manual)
        _feed.value = feed
        _surfaces.value = surfaces
        autoDownload(context, surfaces)
        if (manual) {
            _manual.value = when {
                surfaces.any { it is UpdateSurface.UpdatePrompt } -> ManualState.IDLE
                feed == null -> ManualState.FAILED
                else -> ManualState.UP_TO_DATE
            }
        }
    }
}
