package com.branchbase.downloader

import java.net.URL

/**
 * 下载行为日志的级别：正常流转 / 需要人看一眼。
 *
 * 只有两档：模块不知道 App 的日志体系（依赖方向是 `:app → :downloader`），给多了壳也接不住。
 */
enum class DownloadLogLevel { INFO, WARN }

/**
 * 一行下载行为日志（纯数据）。
 *
 * 依赖方向是 `:app → :downloader`，模块不能反过来引用 App 的 Logger —— 所以模块只把
 * 「发生了什么」发出来（[DownloaderConfig.downloadLog]），壳决定怎么落日志。
 *
 * [id] 是任务 id（`update:<包名>:<版本码>` / `release-…-asset-…`），壳拼在行首，grep 一个任务用。
 * [message] 里**不放**整条 URL、不放异常原文：下载地址可能带签名参数，异常原文里也常带着它。
 */
data class DownloadLogLine(val id: String, val level: DownloadLogLevel, val message: String)

/** 发一行（内部用）：日志不得影响下载 —— 壳那边抛了异常也吞掉。 */
internal fun emitDownloadLog(line: DownloadLogLine) {
    runCatching { DownloaderRuntime.config.downloadLog(line) }
}

/** 只取 host（纯函数）：`https://github.com/a/b?sig=…` → `github.com`；认不出来给 `?`。 */
internal fun hostOf(url: String): String = runCatching { URL(url).host }.getOrDefault("?")

/**
 * 进度走到第几个 10%（纯函数）。
 *
 * 总量未知或还没开始都是 0 —— 那种下载只有「开始」与终态两行，不刷进度。
 * 超过总量（服务端报小了）按 10 算，不越界。
 */
internal fun progressDecile(done: Long, total: Long): Int =
    if (total <= 0L || done <= 0L) 0 else (done.coerceAtMost(total) * 10L / total).toInt()

/** 人类可读的时长（纯函数）：`850ms` / `12.3s` / `4m23s` / `1h02m`。 */
internal fun formatDuration(ms: Long): String {
    val v = ms.coerceAtLeast(0L)
    return when {
        v < 1_000L -> "${v}ms"
        v < 60_000L -> "%.1fs".format(v / 1000.0)
        v < 3_600_000L -> "${v / 60_000L}m${"%02d".format((v % 60_000L) / 1000L)}s"
        else -> "${v / 3_600_000L}h${"%02d".format((v % 3_600_000L) / 60_000L)}m"
    }
}

/** 平均速度（纯函数）：`56.5 KB/s`；字节数或用时为 0 时给 `—`。 */
internal fun formatRate(bytes: Long, ms: Long): String =
    if (bytes <= 0L || ms <= 0L) "—" else "${DownloadPaths.formatBytes(bytes * 1000L / ms)}/s"
