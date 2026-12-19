package com.branchbase.downloader

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 下载行为日志的纯逻辑单测：进度里程碑、时长、均速、只取 host。
 *
 * 这些是「日志里写什么」的算术：里程碑算错会要么刷屏、要么一条不记；
 * host 取错会把带签名参数的整条地址写进日志。
 */
class DownloadLogTest {

    @Test
    fun `进度每跨过一个 10 记一行_总量未知不记`() {
        assertEquals(0, progressDecile(0L, 100L))
        assertEquals(0, progressDecile(9L, 100L))
        assertEquals(1, progressDecile(10L, 100L))
        assertEquals(1, progressDecile(19L, 100L))
        assertEquals(9, progressDecile(99L, 100L))
        assertEquals(10, progressDecile(100L, 100L))
        // 服务端报小了：封顶在 10，不越界
        assertEquals(10, progressDecile(150L, 100L))
        // 总量未知 / 还没开始：0
        assertEquals(0, progressDecile(1234L, 0L))
        assertEquals(0, progressDecile(0L, 0L))
    }

    @Test
    fun `时长按量级换单位`() {
        assertEquals("0ms", formatDuration(0L))
        assertEquals("850ms", formatDuration(850L))
        assertEquals("12.3s", formatDuration(12_340L))
        assertEquals("4m23s", formatDuration(263_000L))
        assertEquals("1h02m", formatDuration(3_720_000L))
        // 负数（时钟回拨）按 0 算，不出现负号
        assertEquals("0ms", formatDuration(-5L))
    }

    @Test
    fun `均速按字节与用时算_除不尽不抛`() {
        assertEquals("1.0 KB/s", formatRate(1024L, 1_000L))
        // 37.1 MB / 658 s ≈ 56.4 KB/s，按 1024 折算是 55.1 KB
        assertEquals("55.1 KB/s", formatRate(38_103_726L - 1_000_000L, 658_000L))
        assertEquals("—", formatRate(0L, 1_000L))
        assertEquals("—", formatRate(1_000L, 0L))
    }

    @Test
    fun `只取 host_签名参数不进日志`() {
        assertEquals("github.com", hostOf("https://github.com/a/b/release.apk?X-Amz-Signature=deadbeef"))
        assertEquals("objects.githubusercontent.com", hostOf("https://objects.githubusercontent.com/x"))
        assertEquals("?", hostOf("not a url"))
    }
}
