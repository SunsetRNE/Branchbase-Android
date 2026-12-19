package com.branchbase.core.update

import android.content.Context
import com.branchbase.downloader.DownloaderRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 应用从前台切到后台那一刻的下载横幅（2026-12-19 用户裁决，versionCode 706）。
 *
 * ## 为什么要有防抖
 *
 * Activity 重建、旋转、快速切回来，都会让「可见的 Activity 数」瞬时归零 —— 那一瞬不是
 * 「用户把应用放到了后台」。这里等 1 秒再问一次 [UpdateRuntime.foreground]，仍为 false 才算。
 *
 * ## 弹不弹不归这里管
 *
 * 有没有任务在跑、是不是已经上岛、用户的横幅 / 静默开关 —— 都由 `:downloader` 判断并自己记日志
 * （[DownloaderRuntime.onAppBackgrounded]）。依赖方向不变，App 这边不碰通知。
 */
object BackgroundDownloadNotice {

    private const val SETTLE_MS = 1_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pending: Job? = null

    /** 有一个 Activity 可见了：1 秒之内又回来了，这次切后台不算。 */
    fun onActivityStarted() {
        pending?.cancel()
        pending = null
    }

    /** 最后一个可见的 Activity 也不可见了：等 1 秒确认它确实停在后台。 */
    fun onActivityStopped(context: Context) {
        if (UpdateRuntime.foreground) return
        pending?.cancel()
        pending = scope.launch {
            delay(SETTLE_MS)
            if (UpdateRuntime.foreground) return@launch
            runCatching { DownloaderRuntime.onAppBackgrounded(context.applicationContext) }
        }
    }
}
