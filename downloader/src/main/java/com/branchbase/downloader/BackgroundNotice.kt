package com.branchbase.downloader

/**
 * 应用从前台切到后台那一刻的横幅要说什么（**纯数据**；文案在 [DownloadNotifications] 里拼）。
 *
 * 2026-12-19 用户裁决（versionCode 706）：有下载在跑、且实际没上岛时弹一次横幅，
 * 内容按当时的情况分 —— 一个任务带它的进度，多个任务报数量。
 */
internal sealed interface BackgroundNotice {

    /** 只有一个任务在跑：标题用它的通知标题，正文是它自己的进度（或「排队中」）。 */
    data class Single(val state: DownloadNotificationState) : BackgroundNotice

    /** 多个任务在跑：标题报数量，正文给正在下载的那条的进度（全都还在排队就没有正文）。 */
    data class Multiple(val count: Int, val running: DownloadNotificationState?) : BackgroundNotice
}

/**
 * 按当前在跑的任务算横幅内容；没有在跑的任务返回 `null`（不弹）。
 *
 * 「在跑」= [DownloadTask.isActive]（排队或下载中）。纯函数，可单测。
 */
internal fun backgroundNoticeOf(tasks: List<DownloadTask>): BackgroundNotice? {
    val active = tasks.filter { it.isActive }
    return when {
        active.isEmpty() -> null
        active.size == 1 -> BackgroundNotice.Single(DownloadNotificationState.of(active.first()))
        else -> BackgroundNotice.Multiple(
            count = active.size,
            running = active.firstOrNull { it.status == DownloadStatus.RUNNING }?.let(DownloadNotificationState::of),
        )
    }
}
