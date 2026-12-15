package com.branchbase.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通道的钉子（规格 `docs/specs/update-feed-design.md` §5.6）。
 */
class UpdateChannelTest {

    private fun track(versionCode: Int) =
        UpdateTrack(versionCode, "2.2.7", 0, "v2.2.7", "https://x/a.apk", 1, "a")

    private val feed = UpdateFeed(
        schema = 1,
        updatedAt = "",
        builds = mapOf(
            STABLE_APPLICATION_ID to UpdateBuild(
                STABLE_APPLICATION_ID,
                "stable",
                mapOf(TRACK_STABLE to track(589)),
            ),
            BETA_APPLICATION_ID to UpdateBuild(
                BETA_APPLICATION_ID,
                "beta",
                mapOf(TRACK_PRERELEASE to track(615), TRACK_STABLE to track(589)),
            ),
            "com.branchbase.dev" to UpdateBuild(
                "com.branchbase.dev",
                "dev",
                mapOf(TRACK_PRERELEASE to track(615)),
            ),
        ),
        releases = emptyMap(),
        announcements = emptyList(),
        events = emptyList(),
    )

    @Test
    fun `当前通道取清单_取不到按包名兜底`() {
        assertEquals("stable", currentChannel(feed, STABLE_APPLICATION_ID))
        assertEquals("beta", currentChannel(feed, BETA_APPLICATION_ID))
        assertEquals("dev", currentChannel(feed, "com.branchbase.dev"))
        assertEquals("stable", currentChannel(null, STABLE_APPLICATION_ID))
        assertEquals("perf", currentChannel(null, "com.branchbase.perf"))
    }

    @Test
    fun `包名认不出来就是未知通道`() {
        assertNull(currentChannel(null, "com.example.app"))
        assertNull(currentChannel(feed, "com.example.app"))
    }

    @Test
    fun `正式包的两行_自己锁着_另一行是 Beta 的 prerelease`() {
        val options = channelOptions(feed, STABLE_APPLICATION_ID)
        assertEquals(listOf(STABLE_APPLICATION_ID, BETA_APPLICATION_ID), options.map { it.applicationId })
        assertTrue(options[0].current)
        assertNull(options[0].track)
        assertFalse(options[1].current)
        assertEquals(615, options[1].track!!.versionCode)
    }

    @Test
    fun `Beta 包自己那一行锁着_另一行是正式包的 stable`() {
        val options = channelOptions(feed, BETA_APPLICATION_ID)
        assertFalse(options[0].current)
        assertEquals(589, options[0].track!!.versionCode)
        assertTrue(options[1].current)
        assertNull(options[1].track)
    }

    @Test
    fun `dev 包两行都不是当前_正式取 stable_Beta 取 prerelease`() {
        val options = channelOptions(feed, "com.branchbase.dev")
        assertTrue(options.none { it.current })
        assertEquals(589, options[0].track!!.versionCode)
        assertEquals(615, options[1].track!!.versionCode)
    }

    @Test
    fun `没有清单时另一行取不到构建`() {
        val options = channelOptions(null, STABLE_APPLICATION_ID)
        assertTrue(options[0].current)
        assertNull(options[1].track)
    }
}
