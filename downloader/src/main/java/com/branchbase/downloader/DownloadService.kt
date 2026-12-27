package com.branchbase.downloader

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.annotation.RequiresApi
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * 下载前台服务（`foregroundServiceType="dataSync"`）。
 *
 * ## 生命周期
 * - `DownloaderRuntime.enqueue()` → `startForegroundService(ACTION_ENQUEUE)`；
 * - `onStartCommand` 里**必须先 `startForeground`**（系统只给 5 秒窗口，超时直接 ANR/崩溃）；
 * - 任务**串行**执行：同一条链路上并发多个大文件只会互相抢带宽，进度条也失去意义；
 * - 队列清空 → 撤掉前台通知并 `stopSelf()`。
 *
 * ## 版本适配
 * - API 29+ 必须把 [ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC] 传给 `startForeground`；
 * - API 34+ 清单里还要有 `FOREGROUND_SERVICE_DATA_SYNC` 权限与 service 的 type（见模块清单）；
 * - Android 15 起 `dataSync` 前台服务有累计时长上限，超时回调 [onTimeout]：超时后必须自己停，
 *   并把在跑的任务落成「可重试的失败态」（手机下载附件远到不了这个量级，这是纯兜底）；
 * - API 31+ 禁止从后台启动前台服务：本项目只在用户点击下载（应用在前台）时启动，符合要求。
 *
 * ## 进程
 * 与 App 默认同进程：取消信号 [CancelRegistry] 是进程内集合，跨进程不成立 ——
 * 真要把服务拆到独立进程时，取消必须改成 Intent/Binder 传递（见 [CancelRegistry] 注释）。
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val diagnosticJob = SupervisorJob()
    private val diagnosticScope = CoroutineScope(diagnosticJob + Dispatchers.IO)
    private val queue = Channel<String>(Channel.UNLIMITED)
    private val pending = AtomicInteger(0)

    /**
     * 最近一次 `onStartCommand` 的 startId。
     *
     * 收尾必须用 `stopSelfResult(lastStartId)` 而不是 `stopSelf()`：前者在新任务已经到达
     * （startId 更大）时返回 false，服务继续跑；后者会把刚入队、还没处理的那条任务一起停掉，
     * 任务表里留下一条永远 QUEUED 的记录。
     */
    private var lastStartId = 0

    private lateinit var notifications: DownloadNotifications
    private lateinit var notificationDiagnostics: DownloadNotificationDiagnostics
    private lateinit var engine: HttpDownloadEngine

    override fun onCreate() {
        super.onCreate()
        val config = DownloaderRuntime.config
        notifications = DownloadNotifications(this, config.smallIconRes, config.notificationPolicy)
        notificationDiagnostics = DownloadNotificationDiagnostics(this, config.notificationLog, diagnosticScope)
        notifications.ensureChannel()
        engine = HttpDownloadEngine(config.auth, config.userAgent)
        scope.launch {
            while (true) {
                val id = queue.receive()
                try {
                    runTask(id)
                } catch (cancellation: CancellationException) {
                    // 服务销毁时协程被取消：任务表在内存里，随进程一起没；取消信号必须照常往上走
                    throw cancellation
                } catch (error: Throwable) {
                    // 795 之前这里是 runCatching { runTask(id) }：意外异常被吞，任务永远停在「运行中」
                    failOnCrash(id, error)
                }
                if (pending.decrementAndGet() <= 0 && stopSelfResult(lastStartId)) stopSelfSafely()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action == ACTION_ENQUEUE) {
            val id = intent.getStringExtra(EXTRA_ID)
            val task = if (id != null) DownloadStore.task(id) else null
            if (task == null) {
                // 同进程入队时理论上不会走到这里；真发生了也必须先满足「5 秒内 startForeground」
                emitDownloadLog(DownloadLogLine(id ?: "?", DownloadLogLevel.WARN, "入队意图里的任务在任务表中不存在，已收尾"))
                runCatching { startForegroundCompat(notifications.placeholder()) }
                stopSelfSafely()
            } else {
                // 5 秒窗口内起前台服务；被系统拒绝（后台限制 / 权限被关）时如实落成失败，
                // 而不是让异常直接把进程打崩
                val started = runCatching {
                    startForegroundCompat(notifications.progress(task, 0L, task.request.sizeHint))
                }
                if (started.isFailure) {
                    emitDownloadLog(
                        DownloadLogLine(
                            task.id,
                            DownloadLogLevel.WARN,
                            "失败 ▸ FOREGROUND_DENIED（前台服务被系统拒绝：后台启动限制 / FGS 权限被关）· 尚未开始下载",
                        ),
                    )
                    DownloadStore.update(task.id) {
                        it.copy(
                            status = DownloadStatus.FAILED,
                            failure = DownloadFailure(DownloadErrorCode.FOREGROUND_DENIED),
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    }
                    DownloadStore.task(task.id)?.let { notifications.finished(it, ok = false) }
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                pending.incrementAndGet()
                queue.trySend(task.id)
            }
        }
        // 进程被杀不重启：任务表在内存里，重启也无从恢复
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        if (::notificationDiagnostics.isInitialized) notificationDiagnostics.close()
        diagnosticJob.complete()
        super.onDestroy()
    }

    /**
     * Android 15+：`dataSync` 前台服务累计超时回调。
     * 超时后系统不会再让我们继续跑，必须主动收尾，否则会被判 ANR。
     */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onTimeout(startId: Int, fgsType: Int) {
        val active = DownloadStore.tasks.value.filter { it.isActive }
        emitDownloadLog(
            DownloadLogLine(
                active.firstOrNull()?.id ?: "?",
                DownloadLogLevel.WARN,
                "失败 ▸ BACKGROUND_TIMEOUT（前台服务累计超时）· ${active.size} 条在跑的任务落成可重试的失败态",
            ),
        )
        active.forEach { task ->
            DownloadStore.update(task.id) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    failure = DownloadFailure(DownloadErrorCode.BACKGROUND_TIMEOUT),
                    updatedAtMs = System.currentTimeMillis(),
                )
            }
        }
        stopSelfSafely()
    }

    private suspend fun runTask(id: String) {
        val queued = DownloadStore.task(id) ?: return
        // 排队期间被取消：清掉半截文件，保持「可重试」语义
        if (CancelRegistry.isCanceled(id)) {
            CancelRegistry.clear(id)
            DownloadPaths.partFile(this, id, queued.request.fileName).delete()
            emitDownloadLog(DownloadLogLine(id, DownloadLogLevel.INFO, "排队期间被取消 ▸ 已清掉半截文件"))
            return
        }
        if (queued.status != DownloadStatus.QUEUED) return

        DownloadStore.update(id) { it.copy(status = DownloadStatus.RUNNING, updatedAtMs = System.currentTimeMillis()) }
        val target = DownloadPaths.partFile(this, id, queued.request.fileName)
        val startedAt = System.currentTimeMillis()
        val resumeFrom = target.length().takeIf { it > 0L } ?: 0L
        emitDownloadLog(
            DownloadLogLine(
                id,
                DownloadLogLevel.INFO,
                "开始 ▸ " + if (resumeFrom > 0L) "续传自 ${DownloadPaths.formatBytes(resumeFrom)}" else "从头下载",
            ),
        )
        var lastDecile = 0
        val result = engine.download(
            request = queued.request,
            target = target,
            onProgress = { done, total ->
                DownloadStore.update(id) {
                    it.copy(
                        downloadedBytes = done,
                        totalBytes = maxOf(total, done),
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                val current = DownloadStore.task(id) ?: return@download
                runCatching { startForegroundCompat(notifications.progress(current, done, total)) }
                // 每跨过一个 10% 记一行（100% 由「完成」那一行收尾，不再单独记）
                val decile = progressDecile(done, total)
                if (decile > lastDecile && decile < 10) {
                    lastDecile = decile
                    emitDownloadLog(
                        DownloadLogLine(id, DownloadLogLevel.INFO, "进度 ${decile * 10}% ▸ ${stats(done, total, resumeFrom, startedAt)}"),
                    )
                }
            },
            isCanceled = { CancelRegistry.isCanceled(id) },
            onNote = { note -> emitDownloadLog(DownloadLogLine(id, DownloadLogLevel.INFO, note)) },
        )
        finalize(id, target, result, resumeFrom, startedAt)
    }

    /**
     * `runTask` 抛出意外异常时的收尾（795）：任务不能停在「运行中」。
     *
     * 引擎自己把网络异常都转成了 `DownloadResult.Failed`（`HttpDownloadEngine` 的 `catch`），
     * 走到这里的只剩任务表 / 通知这些环节的意外异常 —— 照样落成可重试的失败态，并写一行下载日志。
     * 已经结束的任务（异常出在收尾通知里）不动。
     */
    private fun failOnCrash(id: String, error: Throwable) {
        val name = error.javaClass.simpleName
        emitDownloadLog(DownloadLogLine(id, DownloadLogLevel.WARN, "失败 ▸ UNKNOWN（$name）· 任务处理中抛出意外异常"))
        val active = DownloadStore.task(id)?.takeIf { it.isActive } ?: return
        val failed = active.failedByCrash(error, System.currentTimeMillis())
        DownloadStore.update(id) { failed }
        // 收尾通知尽力而为：任务状态已经落成失败态，它自己再抛也不能把下载服务打崩
        runCatching { notifications.finished(failed, ok = false) }
    }

    /** 一行里的「已下 / 总量 · 用时 · 均速」三段（进度、失败、完成三处共用）。 */
    private fun stats(done: Long, total: Long, resumeFrom: Long, startedAt: Long): String {
        val elapsed = System.currentTimeMillis() - startedAt
        val fetched = (done - resumeFrom).coerceAtLeast(0L)
        return buildString {
            append(DownloadPaths.formatBytes(done))
            if (total > 0L) append(" / ").append(DownloadPaths.formatBytes(total))
            append(" · 用时 ").append(formatDuration(elapsed))
            append(" · 均速 ").append(formatRate(fetched, elapsed))
        }
    }

    private fun finalize(id: String, part: File, result: DownloadResult, resumeFrom: Long, startedAt: Long) {
        val task = DownloadStore.task(id) ?: return
        when (result) {
            is DownloadResult.Ok -> {
                val expected = task.request.sha256
                if (!expected.isNullOrBlank() && !DownloadPaths.sha256Of(part).equals(expected, ignoreCase = true)) {
                    part.delete()
                    DownloadStore.update(id) {
                        it.copy(
                            status = DownloadStatus.FAILED,
                            failure = DownloadFailure(DownloadErrorCode.CHECKSUM_MISMATCH),
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    }
                    emitDownloadLog(
                        DownloadLogLine(
                            id,
                            DownloadLogLevel.WARN,
                            "失败 ▸ CHECKSUM_MISMATCH（sha256 与清单不符，已删包）· ${stats(result.bytes, 0L, resumeFrom, startedAt)}",
                        ),
                    )
                    DownloadStore.task(id)?.let { notifications.finished(it, ok = false) }
                    return
                }
                val finalFile = DownloadPaths.finalFile(this, task.request.fileName)
                if (finalFile.exists()) finalFile.delete()
                val moved = part.renameTo(finalFile)
                DownloadStore.update(id) {
                    it.copy(
                        status = DownloadStatus.COMPLETED,
                        downloadedBytes = result.bytes,
                        totalBytes = maxOf(result.bytes, it.totalBytes),
                        file = if (moved) finalFile else part,
                        failure = null,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                if (!moved) {
                    emitDownloadLog(DownloadLogLine(id, DownloadLogLevel.WARN, "改名失败 ▸ 仍是 .part（${part.name}）"))
                }
                emitDownloadLog(
                    DownloadLogLine(
                        id,
                        DownloadLogLevel.INFO,
                        "完成 ▸ ${stats(result.bytes, 0L, resumeFrom, startedAt)}" +
                            " · sha256 ${if (expected.isNullOrBlank()) "未校验" else "校验通过"}" +
                            " · 落盘 ${if (getExternalFilesDir(null) != null) "外部私有目录（FUSE）" else "外部存储不可用"}",
                    ),
                )
                DownloadStore.task(id)?.let { notifications.finished(it, ok = true) }
            }
            is DownloadResult.Failed -> {
                DownloadStore.update(id) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        failure = result.failure,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                emitDownloadLog(
                    DownloadLogLine(
                        id,
                        DownloadLogLevel.WARN,
                        "失败 ▸ ${result.failure.code}" +
                            (if (result.failure.args.isEmpty()) "" else "（${result.failure.args.joinToString()}）") +
                            " · ${stats(task.downloadedBytes, task.totalBytes, resumeFrom, startedAt)}",
                    ),
                )
                DownloadStore.task(id)?.let { notifications.finished(it, ok = false) }
            }
            DownloadResult.Canceled -> {
                // 「用户取消」那一行在 DownloaderRuntime.cancel 里已经写过，这里不重复
                CancelRegistry.clear(id)
                DownloadStore.update(id) {
                    it.copy(status = DownloadStatus.CANCELED, updatedAtMs = System.currentTimeMillis())
                }
                notifications.cancelFinished(id)
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    DownloadNotifications.FOREGROUND_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(DownloadNotifications.FOREGROUND_ID, notification)
            }
        } catch (error: Exception) {
            notificationDiagnostics.failed(error)
            throw error
        }
        notificationDiagnostics.published(notification)
    }

    private fun stopSelfSafely() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            .onSuccess { notificationDiagnostics.removed() }
            .onFailure { notificationDiagnostics.failed(it) }
        stopSelf()
    }

    companion object {
        internal const val ACTION_ENQUEUE = "com.branchbase.downloader.action.ENQUEUE"
        internal const val EXTRA_ID = "com.branchbase.downloader.extra.ID"
    }
}
