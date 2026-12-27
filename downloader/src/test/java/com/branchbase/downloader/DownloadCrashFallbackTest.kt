package com.branchbase.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 「任务处理中抛出意外异常 → 落成可重试的失败态」的钉子（versionCode 795）。
 *
 * ## 它守的是哪条结论
 *
 * `DownloadService` 的队列循环原先是 `runCatching { runTask(id) }`：意外异常被吞，
 * 任务永远停在「运行中」（通知停在进度条、界面只给「取消」）。795 起异常进 [failedByCrash]：
 * 还在跑的任务落成 `FAILED` + `UNKNOWN`（带异常类名），已经结束的不动。
 */
class DownloadCrashFallbackTest {

    private fun task(status: DownloadStatus) = DownloadTask(
        id = "t1",
        request = DownloadRequest(id = "t1", url = "https://example.com/a.apk", fileName = "a.apk"),
        status = status,
    )

    @Test
    fun `运行中的任务落成失败态并带上异常类名`() {
        val failed = task(DownloadStatus.RUNNING).failedByCrash(IllegalStateException("boom"), nowMs = 42L)

        assertEquals(DownloadStatus.FAILED, failed.status)
        assertEquals(DownloadFailure(DownloadErrorCode.UNKNOWN, listOf("IllegalStateException")), failed.failure)
        assertEquals(42L, failed.updatedAtMs)
        assertFalse("失败态不再算在跑", failed.isActive)
    }

    @Test
    fun `排队中的任务同样落成失败态`() {
        assertEquals(DownloadStatus.FAILED, task(DownloadStatus.QUEUED).failedByCrash(RuntimeException(), 1L).status)
    }

    @Test
    fun `已经结束的任务原样返回`() {
        listOf(DownloadStatus.COMPLETED, DownloadStatus.FAILED, DownloadStatus.CANCELED).forEach { status ->
            val done = task(status)
            assertSame("已结束的 $status 不该被改写", done, done.failedByCrash(RuntimeException(), 1L))
        }
    }
}
