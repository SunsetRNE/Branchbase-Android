package com.branchbase.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 判定的表驱动钉子（规格 `docs/specs/update-feed-design.md` §4.4 / §10）。
 *
 * 每条规则一个用例：强制更新不看追更、测试包只发通知、公告不看追更、事件去重与过期、轨道选择。
 */
class UpdateDecideTest {

    private val now = 1_800_000_000_000L

    private fun track(versionCode: Int, minSupported: Int = 0) = UpdateTrack(
        versionCode = versionCode,
        versionName = "2.2.7",
        minSupported = minSupported,
        release = "v2.2.7",
        url = "https://x/a.apk",
        size = 1,
        sha256 = "a",
    )

    private fun feed(
        stable: UpdateTrack? = track(589),
        prerelease: UpdateTrack? = track(609),
        announcements: List<UpdateAnnouncement> = emptyList(),
        events: List<UpdateEvent> = emptyList(),
    ) = UpdateFeed(
        schema = 1,
        updatedAt = "",
        builds = buildMap {
            if (stable != null || prerelease != null) {
                put(
                    STABLE_APPLICATION_ID,
                    UpdateBuild(
                        STABLE_APPLICATION_ID,
                        "stable",
                        buildMap { if (stable != null) put(TRACK_STABLE, stable) },
                    ),
                )
                put(
                    "com.branchbase.beta",
                    UpdateBuild(
                        "com.branchbase.beta",
                        "beta",
                        buildMap {
                            if (prerelease != null) put(TRACK_PRERELEASE, prerelease)
                            if (stable != null) put(TRACK_STABLE, stable)
                        },
                    ),
                )
            }
        },
        releases = mapOf("v2.2.7" to UpdateRelease("v2.2.7", "", "中文", "en", "https://x/tag")),
        announcements = announcements,
        events = events,
    )

    private fun local(
        applicationId: String = STABLE_APPLICATION_ID,
        versionCode: Int = 589,
        follow: Boolean = true,
        trackChoice: UpdateTrackChoice = UpdateTrackChoice.EVERY_COMMIT,
        dismissed: Int = 0,
        hidden: Set<String> = emptySet(),
        pushed: Set<String> = emptySet(),
        eventsPush: Boolean = true,
        autoDownload: Boolean = false,
    ) = UpdateLocal(applicationId, versionCode, follow, trackChoice, dismissed, hidden, pushed, eventsPush, autoDownload)

    private fun announcement(
        id: String = "a",
        block: Boolean = false,
        fromMs: Long? = null,
        untilMs: Long? = null,
        packages: List<String>? = null,
    ) = UpdateAnnouncement(id, "info", block, "标题", "title", "正文", "body", fromMs, untilMs, packages, null)

    private fun event(
        id: String = "e",
        atMs: Long? = now - 1,
        untilMs: Long? = null,
        packages: List<String>? = null,
        level: String = LEVEL_INFO,
    ) = UpdateEvent(id, "事件", "event", "正文", "body", atMs, untilMs, packages, null, level)

    // ── 更新 ──────────────────────────────────────────────────────────

    @Test
    fun `正式包有新版本时弹对话框`() {
        val out = decide(feed(), local(versionCode = 588), now)
        assertEquals(1, out.size)
        val prompt = out[0] as UpdateSurface.UpdatePrompt
        assertEquals(false, prompt.forced)
        assertEquals(589, prompt.track.versionCode)
        assertEquals("中文", prompt.release!!.notesZh)
    }

    @Test
    fun `测试包有新版本时只发通知`() {
        val out = decide(feed(), local(applicationId = "com.branchbase.beta", versionCode = 608), now)
        assertEquals(1, out.size)
        assertTrue(out[0] is UpdateSurface.UpdateNotice)
    }

    @Test
    fun `追更关掉时普通更新不出现`() {
        assertTrue(decide(feed(), local(versionCode = 588, follow = false), now).isEmpty())
    }

    @Test
    fun `点过稍后的版本不再弹_更新的版本照常弹`() {
        assertTrue(decide(feed(), local(versionCode = 588, dismissed = 589), now).isEmpty())
        val newer = decide(feed(stable = track(590)), local(versionCode = 588, dismissed = 589), now)
        assertEquals(1, newer.size)
    }

    @Test
    fun `强制更新不看追更与稍后`() {
        val out = decide(
            feed(stable = track(600, minSupported = 590)),
            local(versionCode = 589, follow = false, dismissed = 600),
            now,
        )
        assertEquals(1, out.size)
        assertTrue((out[0] as UpdateSurface.UpdatePrompt).forced)
    }

    @Test
    fun `手动检查忽略追更与稍后_测试包也弹对话框`() {
        val out = decide(
            feed(),
            local(applicationId = "com.branchbase.beta", versionCode = 608, follow = false, dismissed = 609),
            now,
            manual = true,
        )
        assertEquals(1, out.size)
        assertTrue(out[0] is UpdateSurface.UpdatePrompt)
    }

    @Test
    fun `没有新版本或没有清单时什么都不出`() {
        assertTrue(decide(feed(), local(versionCode = 589), now).isEmpty())
        assertTrue(decide(null, local(versionCode = 1), now).isEmpty())
        assertTrue(decide(feed(stable = null, prerelease = null), local(versionCode = 1), now).isEmpty())
    }

    // ── 轨道 ──────────────────────────────────────────────────────────

    @Test
    fun `测试包按节奏偏好选轨道_缺 prerelease 时回落`() {
        val f = feed(stable = track(595), prerelease = track(609))
        val every = decide(f, local("com.branchbase.beta", 590), now)
        assertEquals(609, (every[0] as UpdateSurface.UpdateNotice).track.versionCode)
        val formal = decide(f, local("com.branchbase.beta", 590, trackChoice = UpdateTrackChoice.FORMAL_RELEASE), now)
        assertEquals(595, (formal[0] as UpdateSurface.UpdateNotice).track.versionCode)
        val fallback = decide(
            feed(stable = track(595), prerelease = null),
            local("com.branchbase.beta", 590),
            now,
        )
        assertEquals(595, (fallback[0] as UpdateSurface.UpdateNotice).track.versionCode)
    }

    @Test
    fun `正式包不看 prerelease 轨道`() {
        val out = decide(feed(stable = track(589), prerelease = track(999)), local(versionCode = 588), now)
        assertEquals(589, (out[0] as UpdateSurface.UpdatePrompt).track.versionCode)
    }

    @Test
    fun `selectTrack 覆盖三个分支`() {
        val build = UpdateBuild("com.branchbase.beta", "beta", mapOf(TRACK_STABLE to track(1), TRACK_PRERELEASE to track(2)))
        assertEquals(1, selectTrack(build, STABLE_APPLICATION_ID, UpdateTrackChoice.EVERY_COMMIT)!!.versionCode)
        assertEquals(2, selectTrack(build, "com.branchbase.beta", UpdateTrackChoice.EVERY_COMMIT)!!.versionCode)
        assertEquals(1, selectTrack(build, "com.branchbase.beta", UpdateTrackChoice.FORMAL_RELEASE)!!.versionCode)
        assertEquals(null, selectTrack(null, "x", UpdateTrackChoice.EVERY_COMMIT))
    }

    // ── 公告 ──────────────────────────────────────────────────────────

    @Test
    fun `阻断公告不看追更_普通公告可不再显示`() {
        val f = feed(announcements = listOf(announcement("block", block = true), announcement("info")))
        val out = decide(f, local(versionCode = 589, follow = false, hidden = setOf("info")), now)
        assertEquals(listOf(UpdateSurface.BlockingAnnouncement(announcement("block", block = true))), out)
    }

    @Test
    fun `公告看时间窗与目标包名`() {
        val inWindow = announcement("in", fromMs = now - 10, untilMs = now + 10)
        val tooEarly = announcement("early", fromMs = now + 10)
        val tooLate = announcement("late", untilMs = now - 10)
        val other = announcement("other", packages = listOf("com.branchbase.beta"))
        val out = decide(
            feed(announcements = listOf(inWindow, tooEarly, tooLate, other)),
            local(versionCode = 589, follow = false),
            now,
        )
        assertEquals(listOf("in"), out.map { (it as UpdateSurface.Announcement).item.id })
    }

    // ── 事件 ──────────────────────────────────────────────────────────

    @Test
    fun `事件到点才推_过期或推过的不再推`() {
        val f = feed(events = listOf(event("due"), event("future", atMs = now + 1), event("expired", untilMs = now - 1), event("pushed")))
        val out = decide(f, local(versionCode = 589, pushed = setOf("pushed")), now)
        assertEquals(listOf("due"), out.map { (it as UpdateSurface.EventPush).item.id })
    }

    @Test
    fun `事件推送关掉或缺 at 时不推`() {
        val f = feed(events = listOf(event("due"), event("no-at", atMs = null)))
        assertTrue(decide(f, local(versionCode = 589, eventsPush = false), now).isEmpty())
        val out = decide(f, local(versionCode = 589), now)
        assertEquals(listOf("due"), out.map { (it as UpdateSurface.EventPush).item.id })
    }

    @Test
    fun `追更关掉后事件也不推`() {
        // 「追更」那一行写的是「关闭后不弹更新、不推事件」：事件推送的开关只在追更开着时出现，
        // 关掉追更后不能留一个看不见的开关继续推事件（手动检查也不推）。
        val f = feed(events = listOf(event("due")))
        assertTrue(decide(f, local(versionCode = 589, follow = false, eventsPush = true), now).isEmpty())
        assertTrue(decide(f, local(versionCode = 589, follow = false, eventsPush = true), now, manual = true).isEmpty())
    }

    @Test
    fun `手动检查事件只看时间窗与包名_不看开关与已推过`() {
        val f = feed(
            events = listOf(
                event("due"),
                event("future", atMs = now + 1),
                event("expired", untilMs = now - 1),
                event("no-at", atMs = null),
                event("other", packages = listOf("com.branchbase.beta")),
            ),
        )
        assertEquals(listOf("due"), activeEvents(f, STABLE_APPLICATION_ID, now).map { it.id })
        assertTrue(activeEvents(null, STABLE_APPLICATION_ID, now).isEmpty())
    }

    @Test
    fun `事件的 level 只认 critical`() {
        assertFalse(event(level = LEVEL_INFO).isCritical)
        assertFalse(event(level = "maintenance").isCritical)
        assertTrue(event(level = LEVEL_CRITICAL).isCritical)
        // level 不改判定：紧急事件照样是一条 EventPush，走哪条渠道由通知层决定。
        val out = decide(feed(events = listOf(event(level = LEVEL_CRITICAL))), local(versionCode = 589), now)
        assertEquals(1, out.size)
        assertTrue(out[0] is UpdateSurface.EventPush)
    }

    @Test
    fun `同一条事件只排一次队列`() {
        val a = event("a")
        val b = event("b")
        val queue = withQueuedEvent(withQueuedEvent(emptyList(), a), b)
        assertEquals(listOf("a", "b"), queue.map { it.id })
        assertEquals("已在队列里的不重复排", queue, withQueuedEvent(queue, event("a")))
        assertEquals("顺序不变", listOf("a", "b"), withQueuedEvent(queue, a).map { it.id })
    }

    // ── 顺序 ──────────────────────────────────────────────────────────

    @Test
    fun `同屏顺序_阻断公告_强制更新_普通更新_公告_事件`() {
        val f = feed(
            stable = track(600, minSupported = 590),
            announcements = listOf(announcement("block", block = true), announcement("info")),
            events = listOf(event()),
        )
        val out = decide(f, local(versionCode = 589), now)
        assertEquals(
            listOf(
                "BlockingAnnouncement",
                "UpdatePrompt",
                "Announcement",
                "EventPush",
            ),
            out.map { it::class.simpleName },
        )
    }

    // ── 自动更新 ──────────────────────────────────────────────────────

    @Test
    fun `自动更新开着时直接下载不弹窗`() {
        val out = decide(feed(), local(versionCode = 588, autoDownload = true), now)
        assertEquals(1, out.size)
        assertEquals(589, (out[0] as UpdateSurface.UpdateDownload).track.versionCode)
    }

    @Test
    fun `自动更新对测试包同样直接下载`() {
        val out = decide(feed(), local(applicationId = "com.branchbase.beta", versionCode = 608, autoDownload = true), now)
        assertTrue(out[0] is UpdateSurface.UpdateDownload)
    }

    @Test
    fun `自动更新不越过追更与稍后_手动检查照常弹窗`() {
        assertTrue(decide(feed(), local(versionCode = 588, follow = false, autoDownload = true), now).isEmpty())
        assertTrue(decide(feed(), local(versionCode = 588, dismissed = 589, autoDownload = true), now).isEmpty())
        val manual = decide(feed(), local(versionCode = 588, autoDownload = true), now, manual = true)
        assertTrue(manual[0] is UpdateSurface.UpdatePrompt)
    }

    @Test
    fun `强制更新不自动下载`() {
        val out = decide(feed(stable = track(600, minSupported = 590)), local(versionCode = 589, autoDownload = true), now)
        assertTrue((out[0] as UpdateSurface.UpdatePrompt).forced)
    }

    // ── 当前该画什么 ──────────────────────────────────────────────────

    @Test
    fun `引导期间只出阻断公告与强制更新`() {
        val f = feed(
            stable = track(600, minSupported = 590),
            announcements = listOf(announcement("block", block = true), announcement("info")),
            events = listOf(event()),
        )
        val out = decide(f, local(versionCode = 589), now)
        assertEquals(
            listOf("BlockingAnnouncement", "UpdatePrompt"),
            visibleSurfaces(out, mainActive = false).map { it::class.simpleName },
        )
        assertTrue((out[1] as UpdateSurface.UpdatePrompt).forced)
    }

    @Test
    fun `进了主界面才出普通更新弹窗与公告条`() {
        val out = decide(feed(announcements = listOf(announcement("info"))), local(versionCode = 588), now)
        assertEquals(listOf("UpdatePrompt", "Announcement"), out.map { it::class.simpleName })
        assertEquals(out, visibleSurfaces(out, mainActive = true))
    }

    @Test
    fun `测试包更新提醒与事件不在界面上出`() {
        val out = decide(feed(events = listOf(event())), local(applicationId = "com.branchbase.beta", versionCode = 608), now)
        assertEquals(listOf("UpdateNotice", "EventPush"), out.map { it::class.simpleName })
        assertTrue(visibleSurfaces(out, mainActive = true).isEmpty())
        assertTrue(visibleSurfaces(out, mainActive = false).isEmpty())
    }

    // ── 该发哪些通知 ──────────────────────────────────────────────────

    @Test
    fun `事件推过一次就不再推_测试版更新只推更高的版本码`() {
        val surfaces = decide(
            feed(events = listOf(event("e1"), event("e2"))),
            local(applicationId = "com.branchbase.beta", versionCode = 608),
            now,
        )
        assertEquals(listOf("UpdateNotice", "EventPush", "EventPush"), surfaces.map { it::class.simpleName })
        // 什么都没推过：三条都该发。
        assertEquals(3, pendingPushes(surfaces, emptySet(), 0).size)
        // e1 推过、609 通知过：只剩 e2。
        val left = pendingPushes(surfaces, setOf("e1"), 609)
        assertEquals(1, left.size)
        assertEquals("e2", (left[0] as UpdateSurface.EventPush).item.id)
        // 更新的版本码照常推；不比已通知过的新的不补推。
        val newer = decide(
            feed(prerelease = track(610)),
            local(applicationId = "com.branchbase.beta", versionCode = 608),
            now,
        )
        assertEquals(1, pendingPushes(newer, setOf("e1", "e2"), 609).size)
        assertTrue(pendingPushes(surfaces, setOf("e1", "e2"), 610).isEmpty())
    }

    @Test
    fun `弹窗公告与自动下载不发通知`() {
        val prompt = decide(feed(announcements = listOf(announcement("info"))), local(versionCode = 588), now)
        assertTrue(pendingPushes(prompt, emptySet(), 0).isEmpty())
        val download = decide(feed(), local(versionCode = 588, autoDownload = true), now)
        assertTrue(pendingPushes(download, emptySet(), 0).isEmpty())
    }
}
