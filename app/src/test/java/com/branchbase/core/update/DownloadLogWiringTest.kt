package com.branchbase.core.update

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「下载行为」日志的接线钉子（2026-12-19 用户裁决，versionCode 703）。
 *
 * 两个方向都会悄悄断：壳忘了注入 `downloadLog`（模块照常下载，一条不写）；
 * 模块里某个环节漏发（下载照常，日志里那一段是空的）。所以两头都按源码钉住。
 */
class DownloadLogWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}（单测工作目录应为 app 模块根）", file.isFile)
        return file.readText()
    }

    @Test
    fun `壳把下载行为接到日志上`() {
        val app = source("src/main/java/com/branchbase/BranchbaseApp.kt")
        assertTrue("注入 downloadLog", app.contains("downloadLog = { line ->"))
        assertTrue("正常流转走网络类 INFO", app.contains("Logger.net(text, \"下载\")"))
        assertTrue("失败与被拒走 WARN", app.contains("Logger.warn(LogCategory.NETWORK, \"下载\", text)"))
    }

    @Test
    fun `模块每个环节都发一行`() {
        val runtime = source("../downloader/src/main/java/com/branchbase/downloader/DownloaderRuntime.kt")
        val service = source("../downloader/src/main/java/com/branchbase/downloader/DownloadService.kt")
        val engine = source("../downloader/src/main/java/com/branchbase/downloader/DownloadEngine.kt")
        assertTrue("配置项在", runtime.contains("val downloadLog: (DownloadLogLine) -> Unit"))
        listOf("重复入队忽略", "入队 ▸", "用户取消", "重试 ▸").forEach { word ->
            assertTrue("DownloaderRuntime 缺：$word", runtime.contains(word))
        }
        listOf("开始 ▸", "进度 ", "完成 ▸", "失败 ▸", "CHECKSUM_MISMATCH", "FOREGROUND_DENIED", "BACKGROUND_TIMEOUT").forEach { word ->
            assertTrue("DownloadService 缺：$word", service.contains(word))
        }
        listOf("跳转 ▸", "响应 ▸", "异常 ▸").forEach { word ->
            assertTrue("HttpDownloadEngine 缺：$word", engine.contains(word))
        }
    }

    @Test
    fun `日志里不放整条地址与异常原文`() {
        val engine = source("../downloader/src/main/java/com/branchbase/downloader/DownloadEngine.kt")
        val log = source("../downloader/src/main/java/com/branchbase/downloader/DownloadLog.kt")
        assertTrue("跳转只记 host", engine.contains("hostOf(current)"))
        assertTrue("异常只记类名", engine.contains("e.javaClass.simpleName"))
        assertTrue("hostOf 只取 host", log.contains("URL(url).host"))
    }
}
