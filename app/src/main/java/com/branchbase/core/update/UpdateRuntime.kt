package com.branchbase.core.update

import android.content.Context
import com.branchbase.BuildConfig
import com.branchbase.R
import com.branchbase.ui.log.Logger
import com.branchbase.ui.update.UpdateNotifications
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
 * 进主界面时的自动检查也走这里；后台周期任务（[UpdateWorker]）拉到的东西同样汇进来。
 */
object UpdateRuntime {

    /** 手动检查的进行态与结果（贴着「检查更新」那一行显示）。 */
    enum class ManualState { IDLE, CHECKING, UP_TO_DATE, FAILED }

    /** 手动「检查重大事件」的进行态与结果（贴着那一行显示）；有事件时直接弹详情，这一行不留结论。 */
    enum class EventsManualState { IDLE, CHECKING, NONE, FAILED }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _surfaces = MutableStateFlow<List<UpdateSurface>>(emptyList())

    /** 最近一次判定算出来的全部出口；界面按 [visibleSurfaces] 挑当前该画的。 */
    val surfaces: StateFlow<List<UpdateSurface>> = _surfaces.asStateFlow()

    private val _feed = MutableStateFlow<UpdateFeed?>(null)

    /** 最近一次拿到的清单（缓存或刚拉的）；设置页读它显示通道。 */
    val feed: StateFlow<UpdateFeed?> = _feed.asStateFlow()

    private val _manual = MutableStateFlow(ManualState.IDLE)
    val manual: StateFlow<ManualState> = _manual.asStateFlow()

    private val _eventsManual = MutableStateFlow(EventsManualState.IDLE)
    val eventsManual: StateFlow<EventsManualState> = _eventsManual.asStateFlow()

    private val _openedEvents = MutableStateFlow<List<UpdateEvent>>(emptyList())

    /**
     * 排队等弹详情的事件（规格 §5.3）：前台检查到的直接排进来，从通知点进来的也排进来。
     * 一次弹一条（队头），关掉再弹下一条；同一条事件只排一次。
     */
    val openedEvents: StateFlow<List<UpdateEvent>> = _openedEvents.asStateFlow()

    /** 进程里已经 `onStart` 的 Activity 数；0 = 用户此刻看不见界面（后台周期任务把进程拉起来时也是 0）。 */
    private var startedActivities = 0

    /**
     * 用户此刻看不看得见界面 —— 重大事件按它分流：看得见就直接弹详情，看不见才发通知（规格 §5.3）。
     *
     * 由 `BranchbaseApp` 的 Activity 生命周期回调维护；Activity 重建那一瞬的 0 不影响判定
     * （判定只发生在拉取完成的那一刻）。
     */
    @Volatile
    var foreground: Boolean = false
        private set

    /** `BranchbaseApp` 的生命周期回调：有一个 Activity 可见了。 */
    fun onActivityStarted() {
        startedActivities++
        foreground = true
    }

    /** `BranchbaseApp` 的生命周期回调：有一个 Activity 不可见了；全不可见才算后台。 */
    fun onActivityStopped() {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        foreground = startedActivities > 0
    }

    /** 这一程是否已经判定过。进程刚起、还没判定过时，进主界面先按缓存算一遍（见 [refreshIfDue]）。 */
    @Volatile
    private var decided = false

    /** 读一次缓存的清单：设置页刚进来、这一程还没拉取过时用。 */
    fun loadCached(context: Context) {
        scope.launch { _feed.value = withContext(Dispatchers.IO) { UpdateStore.cached(context) } }
    }

    /**
     * 进主界面时调：距上次拉取已满间隔才真的去拉。
     *
     * 没满间隔但这一程还没判定过（进程刚起）时，按缓存算一遍：后台周期任务可能刚拉过，
     * 它的结论（强制更新、公告、事件）不能因为「间隔内不重复拉」而丢掉。
     * 已经判定过就不再按缓存重算 —— 否则刚点「知道了」关掉的阻断公告会被缓存复活。
     */
    fun refreshIfDue(context: Context) {
        scope.launch {
            if (UpdateStore.due(context)) {
                apply(context, UpdateStore.fetch(context), manual = false)
            } else if (!decided) {
                apply(context, UpdateStore.FetchResult.NotModified, manual = false)
            }
        }
    }

    /** 「检查更新」：忽略间隔、忽略追更开关；只管更新，事件有独立的按钮（[checkEventsNow]）。 */
    fun checkNow(context: Context) {
        if (_manual.value == ManualState.CHECKING) return
        _manual.value = ManualState.CHECKING
        scope.launch { apply(context, UpdateStore.fetch(context), manual = true) }
    }

    /**
     * 「检查重大事件」：只查事件，忽略间隔、追更与事件推送开关、「已推过」登记 —— 用户点了就要看到。
     *
     * 有事件就直接弹详情（按钮在前台，弹窗也在前台）；没有就那一行提示「暂无重大事件」，拉不到提示「获取失败」。
     * 详情真的画出来时照常记「已推过」（[markEventShown]），之后后台不再为它发通知。
     */
    fun checkEventsNow(context: Context) {
        if (_eventsManual.value == EventsManualState.CHECKING) return
        _eventsManual.value = EventsManualState.CHECKING
        scope.launch {
            val feed = when (val result = UpdateStore.fetch(context)) {
                is UpdateStore.FetchResult.Updated -> result.feed
                UpdateStore.FetchResult.NotModified -> withContext(Dispatchers.IO) { UpdateStore.cached(context) }
                is UpdateStore.FetchResult.Failed -> null
            }
            if (feed != null) _feed.value = feed
            val events = activeEvents(feed, BuildConfig.APPLICATION_ID, System.currentTimeMillis())
            events.forEach(::queueEvent)
            _eventsManual.value = when {
                feed == null -> EventsManualState.FAILED
                events.isEmpty() -> EventsManualState.NONE
                else -> EventsManualState.IDLE
            }
        }
    }

    /** 后台周期任务（规格 §7）：拉清单 → 判定 → 发通知 → 记「已推过」。后台不自动下载。 */
    suspend fun background(context: Context) {
        apply(context, UpdateStore.fetch(context), manual = false, auto = false)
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

    /**
     * 从事件通知点进来：把那条事件排进详情队列给宿主画。清单还没读进内存就先读缓存。
     *
     * 清单里已经找不到这条事件（发完通知后被从清单里删了）就不动队列 —— 正在排队的别的事件不能被清掉。
     */
    fun openEvent(context: Context, id: String?) {
        if (id.isNullOrEmpty()) return
        scope.launch {
            val feed = _feed.value ?: withContext(Dispatchers.IO) { UpdateStore.cached(context) }
            feed?.events?.firstOrNull { it.id == id }?.let(::queueEvent)
        }
    }

    /** 关掉正在看的那条事件详情（队头），下一条接着弹。 */
    fun closeEvent() {
        _openedEvents.update { it.drop(1) }
    }

    /** 详情真的画出来了：记「已推过」，之后后台不再为它发通知。 */
    fun markEventShown(context: Context, id: String) {
        UpdateStore.markEventsPushed(context, setOf(id))
    }

    /** 把一条事件排进详情队列；已经在队列里的不重复排。 */
    private fun queueEvent(event: UpdateEvent) {
        _openedEvents.update { withQueuedEvent(it, event) }
    }

    /** 离开设置页时清掉上次手动检查的结论：回来时那两行应该是干净的。 */
    fun resetManual() {
        _manual.value = ManualState.IDLE
        _eventsManual.value = EventsManualState.IDLE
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

    /**
     * 拿到一份清单（刚拉的或缓存的）之后：判定 → 更新真源 → 事件分流 → 发通知 →（前台才）自动下载。
     *
     * @param auto 后台周期任务传 false：它只发通知，不发起下载（规格 §7）。
     */
    private suspend fun apply(context: Context, result: UpdateStore.FetchResult, manual: Boolean, auto: Boolean = true) {
        val feed = when (result) {
            is UpdateStore.FetchResult.Updated -> result.feed
            UpdateStore.FetchResult.NotModified -> withContext(Dispatchers.IO) { UpdateStore.cached(context) }
            // 手动检查失败时不给旧结论：用户刚点了「检查」，拿到的必须是这一次的答案。
            // 后台拉取失败则不打扰用户（规格 §4.3）：缓存里的结论不知道放了多久，不拿它弹窗。
            is UpdateStore.FetchResult.Failed -> if (manual) null else return
        }
        val surfaces = decide(feed, UpdateStore.local(context), System.currentTimeMillis(), manual)
        decided = true
        _feed.value = feed
        _surfaces.value = surfaces
        // 重大事件按「看不看得见界面」分流（规格 §5.3）：前台直接弹详情，后台才发通知。
        // 前台排进队列的不发通知，也不急着记「已推过」—— 真的画出来时才记（[markEventShown]），
        // 没画出来（进程被杀）的事件下次拉取还会再出。
        // 「检查更新」只管更新：事件有独立的按钮（[checkEventsNow]），自动检查与后台才推事件。
        val visible = foreground
        val events = if (manual) emptyList() else surfaces.filterIsInstance<UpdateSurface.EventPush>()
        val toNotify = if (visible || manual) surfaces.filterNot { it is UpdateSurface.EventPush } else surfaces
        val posted = UpdateNotifications.push(context, toNotify)
        UpdateStore.markPushed(context, posted)
        if (visible) events.forEach { queueEvent(it.item) }
        if (events.isNotEmpty()) {
            // 真机验收时按这一行看事件走了哪条路。
            Logger.remote(
                if (visible) "重大事件 ${events.size} 条：前台直接弹详情" else "重大事件 ${events.size} 条：后台发通知（发出 ${posted.count { it is UpdateSurface.EventPush }} 条）",
                "UpdateFeed",
            )
        }
        if (auto) autoDownload(context, surfaces)
        if (manual) {
            _manual.value = when {
                surfaces.any { it is UpdateSurface.UpdatePrompt } -> ManualState.IDLE
                feed == null -> ManualState.FAILED
                else -> ManualState.UP_TO_DATE
            }
        }
    }
}
