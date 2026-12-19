package com.branchbase.downloader

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 切到后台的下载横幅（2026-12-19 用户裁决，versionCode 706）。
 *
 * 「说什么」是纯函数（[backgroundNoticeOf]），直接测；「弹不弹」要真机才看得到，
 * 这里钉源码：四道闸门的顺序、每个任务只弹一次、渠道与 `onlyAlertOnce`。
 */
class BackgroundNoticeTest {

    private fun task(id: String, status: DownloadStatus, done: Long = 0L, total: Long = 0L) = DownloadTask(
        id = id,
        request = DownloadRequest(
            id = id,
            url = "https://example.com/$id.apk",
            fileName = "$id.apk",
            title = "标题-$id",
        ),
        status = status,
        downloadedBytes = done,
        totalBytes = total,
    )

    @Test
    fun `没有在跑的任务不弹`() {
        assertNull(backgroundNoticeOf(emptyList()))
        assertNull(
            "已结束的任务不算「还在后台下载」",
            backgroundNoticeOf(
                listOf(
                    task("a", DownloadStatus.COMPLETED),
                    task("b", DownloadStatus.FAILED),
                    task("c", DownloadStatus.CANCELED),
                ),
            ),
        )
    }

    @Test
    fun `一个任务_带它自己的标题与进度`() {
        val notice = backgroundNoticeOf(listOf(task("a", DownloadStatus.RUNNING, done = 42L, total = 100L)))
        assertTrue(notice is BackgroundNotice.Single)
        val state = (notice as BackgroundNotice.Single).state
        assertEquals("标题-a", state.title)
        assertEquals(42, state.percent)
        assertEquals("42 B / 100 B", state.sizeText)
    }

    @Test
    fun `一个任务在排队_也是单个`() {
        val notice = backgroundNoticeOf(listOf(task("a", DownloadStatus.QUEUED)))
        assertTrue(notice is BackgroundNotice.Single)
        assertEquals(DownloadStatus.QUEUED, (notice as BackgroundNotice.Single).state.status)
    }

    @Test
    fun `多个任务_报数量_正文给正在下载的那条`() {
        val notice = backgroundNoticeOf(
            listOf(
                task("a", DownloadStatus.QUEUED),
                task("b", DownloadStatus.RUNNING, done = 7L, total = 10L),
                task("c", DownloadStatus.QUEUED),
            ),
        )
        assertTrue(notice is BackgroundNotice.Multiple)
        notice as BackgroundNotice.Multiple
        assertEquals(3, notice.count)
        assertEquals("标题-b", notice.running?.title)

        val allQueued = backgroundNoticeOf(
            listOf(task("a", DownloadStatus.QUEUED), task("b", DownloadStatus.QUEUED)),
        )
        assertTrue(allQueued is BackgroundNotice.Multiple)
        assertEquals(2, (allQueued as BackgroundNotice.Multiple).count)
        assertNull("全都还在排队时正文没有进度可给", allQueued.running)
    }

    @Test
    fun `弹不弹的四道闸门与只弹一次`() {
        val runtime = File("src/main/java/com/branchbase/downloader/DownloaderRuntime.kt").readText()
        val fn = runtime.substringAfter("fun onAppBackgrounded(").substringBefore("\n    }\n")
        assertTrue("没有在跑的任务直接收手", fn.contains("if (active.isEmpty()) return"))
        assertTrue("每个任务只弹一次", fn.contains("backgroundNoticed.contains(it.id)") && fn.contains("backgroundNoticed.add(it.id)"))
        assertTrue("上岛已生效就不弹", fn.contains("if (islandEffective(context, prefs))"))
        assertTrue("横幅或静默开关关着不弹", fn.contains("if (!prefs.banner || prefs.silent)"))
        assertTrue("通知发不出去不弹", fn.contains("NotificationPermission.isGranted(context)"))
        assertTrue("每次判断都记一行", fn.contains("config.notificationLog("))
        assertTrue(
            "重新入队（重试）算新的一次任务",
            runtime.contains("backgroundNoticed.remove(request.id)"),
        )

        val notifications = File("src/main/java/com/branchbase/downloader/DownloadNotifications.kt").readText()
        val background = notifications.substringAfter("fun background(notice: BackgroundNotice)").substringBefore("\n    }\n")
        assertTrue("复用「下载完成提醒」那条 HIGH 渠道", background.contains("channelId = CHANNEL_DONE_ID"))
        assertTrue(
            "通知 id 固定，替换时留着 onlyAlertOnce 第二次就不会再弹",
            background.contains("setOnlyAlertOnce(false)"),
        )
        assertTrue("固定 id：新的一次顶掉上一次", notifications.contains("BACKGROUND_ID"))

        val island = notifications.substringAfter("internal fun islandEffective(").substringBefore("\n}\n")
        assertTrue("开关关着就不算上岛", island.contains("if (!prefs.island) return false"))
        assertTrue("没有可用的扩展就不算上岛", island.contains("DownloadIslandExtensions.available(context)"))
        assertTrue("只有谷歌那条路时要系统放行提升", island.contains("canPostPromotedNotifications()"))
    }
}
