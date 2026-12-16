package com.branchbase.core.update

/**
 * 判定（规格 `docs/specs/update-feed-design.md` §4.4）：清单 + 本地状态 + 现在 → 要展示什么。
 *
 * 纯函数，没有副作用：弹窗 / 公告条 / 通知 / 自动下载都只是这里算出来的 [UpdateSurface] 的不同画法。
 * 顺序即优先级 —— 同屏只出一个对话框时取列表里的第一个。
 */

const val STABLE_APPLICATION_ID = "com.branchbase"
const val TRACK_STABLE = "stable"
const val TRACK_PRERELEASE = "prerelease"

/** 判定要读的本地状态（全部由壳从 `BuildConfig` / 设置 / 本地登记里取好传进来）。 */
data class UpdateLocal(
    val applicationId: String,
    val versionCode: Int,
    /** 追更：关 = 不弹更新、不推事件。 */
    val follow: Boolean,
    val trackChoice: UpdateTrackChoice,
    /** 用户点过「稍后」的那个版本码；0 = 没点过。 */
    val dismissedVersionCode: Int,
    val hiddenAnnouncementIds: Set<String>,
    val pushedEventIds: Set<String>,
    val eventsPush: Boolean,
    /** 自动更新开着且网络满足（规格 §6.6）：判定出本包更新就直接下载，不弹窗。 */
    val autoDownload: Boolean = false,
)

sealed interface UpdateSurface {
    /** 阻断公告：不可关闭，不看追更。 */
    data class BlockingAnnouncement(val item: UpdateAnnouncement) : UpdateSurface

    /** 普通公告：主界面顶部细条，可「不再显示」。 */
    data class Announcement(val item: UpdateAnnouncement) : UpdateSurface

    /** 更新对话框。`forced` = 低于 `minSupported`，没有「稍后」。 */
    data class UpdatePrompt(
        val build: UpdateBuild,
        val track: UpdateTrack,
        val release: UpdateRelease?,
        val forced: Boolean,
    ) : UpdateSurface

    /** 自动更新：直接下载，不弹窗（规格 §6.6）。 */
    data class UpdateDownload(
        val build: UpdateBuild,
        val track: UpdateTrack,
        val release: UpdateRelease?,
    ) : UpdateSurface

    /** 测试包的更新提醒：只发通知，不弹窗。 */
    data class UpdateNotice(
        val build: UpdateBuild,
        val track: UpdateTrack,
        val release: UpdateRelease?,
    ) : UpdateSurface

    /** 到点且未推过的重大事件：前台直接弹详情，后台发通知（规格 §5.3）。 */
    data class EventPush(val item: UpdateEvent) : UpdateSurface
}

/**
 * 这台包看哪条轨道（规格 §3.3）。
 *
 * 正式包只有 `stable` 一条；测试包按节奏偏好选，缺 `prerelease` 时回落到 `stable`。
 */
fun selectTrack(build: UpdateBuild?, applicationId: String, choice: UpdateTrackChoice): UpdateTrack? = when {
    build == null -> null
    applicationId == STABLE_APPLICATION_ID -> build.tracks[TRACK_STABLE]
    choice == UpdateTrackChoice.FORMAL_RELEASE -> build.tracks[TRACK_STABLE]
    else -> build.tracks[TRACK_PRERELEASE] ?: build.tracks[TRACK_STABLE]
}

/**
 * @param manual 「检查更新」按钮：普通更新忽略追更开关与「稍后」记忆，测试包也一律弹对话框。
 */
fun decide(
    feed: UpdateFeed?,
    local: UpdateLocal,
    nowMs: Long,
    manual: Boolean = false,
): List<UpdateSurface> {
    val out = mutableListOf<UpdateSurface>()

    // ① 阻断公告：服务不可用是事实，不看追更。
    out += feed?.announcements.orEmpty()
        .filter { it.block && it.targets(local.applicationId) && it.activeAt(nowMs) }
        .map(UpdateSurface::BlockingAnnouncement)

    // ② 强制更新 → ③ 普通更新。
    val build = feed?.builds?.get(local.applicationId)
    val track = selectTrack(build, local.applicationId, local.trackChoice)
    if (build != null && track != null) {
        val release = feed.release(track)
        when {
            track.minSupported > local.versionCode ->
                out += UpdateSurface.UpdatePrompt(build, track, release, forced = true)

            track.versionCode > local.versionCode &&
                (manual || local.follow) &&
                (manual || track.versionCode != local.dismissedVersionCode) ->
                when {
                    // 手动检查一律弹对话框：用户正看着这一行，要的是答案。
                    manual || local.applicationId == STABLE_APPLICATION_ID && !local.autoDownload ->
                        out += UpdateSurface.UpdatePrompt(build, track, release, forced = false)

                    local.autoDownload -> out += UpdateSurface.UpdateDownload(build, track, release)

                    else -> out += UpdateSurface.UpdateNotice(build, track, release)
                }
        }
    }

    // ④ 普通公告：同样不看追更（公告不是营销），但用户可以「不再显示」。
    out += feed?.announcements.orEmpty()
        .filter {
            !it.block && it.targets(local.applicationId) && it.activeAt(nowMs) &&
                it.id !in local.hiddenAnnouncementIds
        }
        .map(UpdateSurface::Announcement)

    // ⑤ 事件：到点、没过期、没推过，且用户开着追更与事件推送（「追更」关掉后不推事件）。
    if (local.follow && local.eventsPush) {
        out += activeEvents(feed, local.applicationId, nowMs)
            .filter { it.id !in local.pushedEventIds }
            .map(UpdateSurface::EventPush)
    }

    return out
}

/**
 * 这一刻该画什么（规格 §5.1 / §5.2）。
 *
 * 阻断公告与强制更新不受「已进入主界面」限制 —— 服务不可用、必须更新是事实，登录后的引导期间也要出；
 * 普通更新弹窗与公告条等进了主界面再说，不打断登录与引导。
 * 测试包的更新提醒只走通知；重大事件在前台由宿主直接弹详情（`UpdateRuntime.openedEvents`，不走这里），
 * 后台走通知。
 */
fun visibleSurfaces(surfaces: List<UpdateSurface>, mainActive: Boolean): List<UpdateSurface> =
    surfaces.filter { surface ->
        when (surface) {
            is UpdateSurface.BlockingAnnouncement -> true
            is UpdateSurface.UpdatePrompt -> surface.forced || mainActive
            is UpdateSurface.Announcement -> mainActive
            is UpdateSurface.UpdateDownload, is UpdateSurface.UpdateNotice, is UpdateSurface.EventPush -> false
        }
    }

/**
 * 这次该发哪些通知（规格 §5.3 / §7）：事件没推过；测试版更新的版本码要高于已通知过的那个。
 *
 * 纯函数，只管「该不该」；发不发得出去（通知权限、渠道被关）由通知层判断，
 * 没发出去的不记「已推过」，授权之后下一次拉取还会再出。
 */
fun pendingPushes(
    surfaces: List<UpdateSurface>,
    pushedEventIds: Set<String>,
    notifiedVersionCode: Int,
): List<UpdateSurface> = surfaces.filter { surface ->
    when (surface) {
        is UpdateSurface.EventPush -> surface.item.id !in pushedEventIds
        is UpdateSurface.UpdateNotice -> surface.track.versionCode > notifiedVersionCode
        else -> false
    }
}

/**
 * 把一条事件排进待弹队列（规格 §5.3）：已经在队列里的不重复排 —— 同一条事件只弹一次。
 *
 * 纯函数：前台判定出的事件、从通知点进来的事件都从这里进队列。
 */
fun withQueuedEvent(queue: List<UpdateEvent>, event: UpdateEvent): List<UpdateEvent> =
    if (queue.any { it.id == event.id }) queue else queue + event

/**
 * 此刻到点、没过期、命中这个包的事件（规格 §4.4 第 5 条的时间窗部分）。
 *
 * 不看追更、事件推送开关与「已推过」—— 手动「检查重大事件」要的就是这份全集；
 * 自动检查与后台推送在 [decide] 里再按那三样筛。
 */
fun activeEvents(feed: UpdateFeed?, applicationId: String, nowMs: Long): List<UpdateEvent> =
    feed?.events.orEmpty().filter { it.targets(applicationId) && it.dueAt(nowMs) }

private fun UpdateAnnouncement.targets(applicationId: String): Boolean =
    packages == null || applicationId in packages

private fun UpdateAnnouncement.activeAt(nowMs: Long): Boolean =
    (fromMs == null || fromMs <= nowMs) && (untilMs == null || nowMs <= untilMs)

private fun UpdateEvent.targets(applicationId: String): Boolean =
    packages == null || applicationId in packages

private fun UpdateEvent.dueAt(nowMs: Long): Boolean =
    (atMs?.let { at -> at <= nowMs } == true) && (untilMs == null || nowMs <= untilMs)
