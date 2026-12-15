package com.branchbase.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 下载请求里几个纯函数的钉子（规格 `docs/specs/update-feed-design.md` §6.1）。
 */
class UpdateInstallTest {

    private fun track(url: String, sha256: String = "") =
        UpdateTrack(615, "2.2.7", 0, "v2.2.7", url, 1, sha256)

    @Test
    fun `任务 id 按包名与版本码`() {
        assertEquals("update:com.branchbase.beta:615", UpdateInstall.taskId("com.branchbase.beta", 615))
        assertEquals("update:com.branchbase:589", UpdateInstall.taskId("com.branchbase", 589))
    }

    @Test
    fun `文件名取下载地址最后一段`() {
        assertEquals(
            "Branchbase-2.2.7-debug-arm64-v8a.apk",
            UpdateInstall.fileName(
                "com.branchbase",
                track("https://github.com/o/r/releases/download/v1/Branchbase-2.2.7-debug-arm64-v8a.apk"),
            ),
        )
        assertEquals("a.apk", UpdateInstall.fileName("com.branchbase", track("https://x/a.apk?token=1")))
    }

    @Test
    fun `最后一段不是 apk 时用包名与版本码兜底`() {
        val fallback = "Branchbase-com.branchbase-615.apk"
        assertEquals(fallback, UpdateInstall.fileName("com.branchbase", track("https://x/")))
        assertEquals(fallback, UpdateInstall.fileName("com.branchbase", track("https://x")))
        assertEquals(fallback, UpdateInstall.fileName("com.branchbase", track("https://x/latest")))
    }

    @Test
    fun `摘要去掉前缀并小写`() {
        assertEquals("abc123", UpdateInstall.digest("sha256:ABC123"))
        assertEquals("abc123", UpdateInstall.digest(" abc123 "))
        assertNull(UpdateInstall.digest(""))
        assertNull(UpdateInstall.digest("sha256:"))
    }
}
