package com.branchbase.quality

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 下载链路「失败不能停在运行中 / 排队中」的源码级钉子（versionCode 795）。
 *
 * ## 为什么钉源码
 *
 * 结论落在两个模块里：`:downloader` 的服务循环（`runTask` 抛意外异常）与 `:app` 的产物行
 * （入队时起前台服务被拒）。`:downloader` 的单测不在 CI 的 `3 test` 里（那一腿只跑
 * `:app:testStandardDebugUnitTest` 与 `:translate`），所以这里从 `:app` 读那边的源码钉住形状；
 * 纯函数 `failedByCrash` 的行为由模块内的 `DownloadCrashFallbackTest` 核。
 *
 * ## 它守的是哪条结论
 *
 * 787 盘点出的两处静默兜底：`runCatching { runTask(id) }` 与产物行的 `runCatching { enqueue(…) }`。
 * 吞掉异常后任务永远停在「运行中 / 排队中」，用户看不到原因、也没有「重试」。795 起两处都落成失败态。
 */
class DownloadFailureFeedbackTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根，仓库根在 ..）", file.isFile)
        return file.readText()
    }

    private val service = "../downloader/src/main/java/com/branchbase/downloader/DownloadService.kt"
    private val models = "../downloader/src/main/java/com/branchbase/downloader/DownloadModels.kt"
    private val artifactRow = "src/main/java/com/branchbase/ui/repository/WorkflowRunDetailScreen.kt"

    @Test
    fun `服务循环不再吞掉 runTask 的异常`() {
        val src = source(service)
        // 注释里提到过旧写法，所以按「整行就是那一句」判，不按包含
        assertFalse("不许回到 runCatching { runTask(id) }", src.lines().any { it.trim() == "runCatching { runTask(id) }" })
        assertTrue("意外异常要进收尾", src.contains("failOnCrash(id, error)"))
        assertTrue("取消信号必须照常往上走", src.contains("throw cancellation"))
        assertTrue("收尾只改还在跑的任务", src.contains("DownloadStore.task(id)?.takeIf { it.isActive } ?: return"))
    }

    @Test
    fun `失败态的形状只有一处定义`() {
        val src = source(models)
        assertTrue("模块内要有 failedByCrash", src.contains("internal fun DownloadTask.failedByCrash("))
        assertTrue("分类用 UNKNOWN + 异常类名", src.contains("DownloadFailure(DownloadErrorCode.UNKNOWN, listOf(error.javaClass.simpleName))"))
    }

    @Test
    fun `产物行入队失败要落成失败态`() {
        val src = source(artifactRow)
        val block = src.substringAfter("DownloaderRuntime.enqueue(").substringAfter("}.onFailure { error ->").substringBefore("\n            }")
        assertTrue("入队失败要改任务表", block.contains("DownloadStore.update(artifactTaskId(artifact.id))"))
        assertTrue("只改还在跑的任务", block.contains("if (task.isActive)"))
        assertTrue("落成失败态", block.contains("status = DownloadStatus.FAILED"))
        assertTrue("带原因", block.contains("DownloadFailure(DownloadErrorCode.UNKNOWN, listOf(error.javaClass.simpleName))"))
    }
}
