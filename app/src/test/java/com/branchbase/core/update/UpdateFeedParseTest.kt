package com.branchbase.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 清单解析的容错钉子（规格 `docs/specs/update-feed-design.md` §3.4 / §10）。
 *
 * 清单是不可信输入：坏 JSON / 缺字段 / 类型不对都只丢那一项或整份，绝不抛异常。
 */
class UpdateFeedParseTest {

    private val full = """
        {
          "schema": 1,
          "updatedAt": "2026-12-16T02:51:38+08:00",
          "releases": {
            "v2.2.0": {
              "publishedAt": "2026-12-14T16:52:22Z",
              "notes": { "zh": "中文说明", "en": "English notes" },
              "url": "https://github.com/SunsetRNE/Branchbase-Android/releases/tag/v2.2.0"
            }
          },
          "builds": {
            "com.branchbase": {
              "channel": "stable",
              "tracks": {
                "stable": {
                  "versionCode": 589,
                  "versionName": "2.2.0",
                  "minSupported": 0,
                  "release": "v2.2.0",
                  "url": "https://github.com/SunsetRNE/Branchbase-Android/releases/download/v2.2.0/app.apk",
                  "size": 19181472,
                  "sha256": "cbf36868f4509a8270fad897390f2f51b2d2896876028d2c19b1fcbd2c72911a"
                }
              }
            },
            "com.branchbase.beta": {
              "channel": "beta",
              "tracks": {
                "prerelease": { "versionCode": 609, "versionName": "2.2.7", "minSupported": 600, "release": "v2.2.0", "url": "https://x/y.apk", "size": 1, "sha256": "a" },
                "stable": { "versionCode": 589, "versionName": "2.2.0", "release": "v2.2.0", "url": "https://x/z.apk", "size": 2, "sha256": "b" }
              }
            }
          },
          "announcements": [
            {
              "id": "maint-1", "level": "maintenance", "block": true,
              "title": { "zh": "今晚维护", "en": "Maintenance tonight" },
              "body": { "zh": "22:00–02:00", "en": "22:00–02:00" },
              "from": "2026-12-16T22:00:00+08:00", "until": "2026-12-17T02:00:00+08:00",
              "packages": ["com.branchbase"], "url": "https://example.com/a"
            },
            { "id": "info-1", "level": "info", "title": { "zh": "提示" }, "body": {} }
          ],
          "events": [
            { "id": "e-1", "title": { "zh": "事件", "en": "Event" }, "body": { "zh": "正文", "en": "Body" }, "at": "2026-12-20T10:00:00+08:00" }
          ]
        }
    """.trimIndent()

    @Test
    fun `完整清单解析出两条轨道与公告事件`() {
        val feed = UpdateFeedParser.parse(full)!!
        assertEquals(1, feed.schema)
        assertEquals("2026-12-16T02:51:38+08:00", feed.updatedAt)
        assertEquals(setOf("com.branchbase", "com.branchbase.beta"), feed.builds.keys)

        val stable = feed.builds.getValue("com.branchbase").tracks.getValue("stable")
        assertEquals(589, stable.versionCode)
        assertEquals(0, stable.minSupported)
        assertEquals("v2.2.0", stable.release)
        assertEquals(19181472L, stable.size)
        assertEquals("中文说明", feed.release(stable)!!.notesZh)
        assertEquals("English notes", feed.release(stable)!!.notesEn)

        val beta = feed.builds.getValue("com.branchbase.beta").tracks
        assertEquals(setOf("prerelease", "stable"), beta.keys)
        assertEquals(600, beta.getValue("prerelease").minSupported)
        // 缺 minSupported = 不强制
        assertEquals(0, beta.getValue("stable").minSupported)

        assertEquals(2, feed.announcements.size)
        val maint = feed.announcements[0]
        assertTrue(maint.block)
        assertEquals("今晚维护", maint.titleZh)
        assertEquals(listOf("com.branchbase"), maint.packages)
        // +08:00 → UTC 毫秒
        assertEquals(isoMs("2026-12-16T22:00:00+08:00"), maint.fromMs)
        assertEquals(isoMs("2026-12-17T02:00:00+08:00"), maint.untilMs)
        assertEquals("https://example.com/a", maint.url)
        val info = feed.announcements[1]
        assertEquals("info", info.level)
        assertEquals(false, info.block)
        assertNull(info.packages)
        assertNull(info.fromMs)
        assertEquals("", info.titleEn)

        assertEquals(1, feed.events.size)
        assertEquals(isoMs("2026-12-20T10:00:00+08:00"), feed.events[0].atMs)
        assertNull(feed.events[0].untilMs)
        // 缺 level = 普通事件
        assertEquals(LEVEL_INFO, feed.events[0].level)
        assertEquals(false, feed.events[0].isCritical)
    }

    @Test
    fun `事件 level 缺省是 info_只认 critical`() {
        val raw = """
            {"builds":{},"events":[
              {"id":"plain"},
              {"id":"urgent","level":"critical"},
              {"id":"null-level","level":null},
              {"id":"blank","level":"  "},
              {"id":"number","level":3},
              {"id":"other","level":"maintenance"}
            ]}
        """.trimIndent()
        val feed = UpdateFeedParser.parse(raw)!!
        assertEquals(
            listOf(LEVEL_INFO, LEVEL_CRITICAL, LEVEL_INFO, LEVEL_INFO, "3", "maintenance"),
            feed.events.map { it.level },
        )
        assertEquals(listOf(false, true, false, false, false, false), feed.events.map { it.isCritical })
    }

    private fun isoMs(raw: String): Long = java.time.OffsetDateTime.parse(raw).toInstant().toEpochMilli()

    @Test
    fun `坏 JSON 返回 null 而不是抛异常`() {
        assertNull(UpdateFeedParser.parse("{not json"))
        assertNull(UpdateFeedParser.parse(""))
        assertNull(UpdateFeedParser.parse("[1,2,3]"))
    }

    @Test
    fun `缺 builds 或 builds 不是对象返回 null`() {
        assertNull(UpdateFeedParser.parse("""{"schema":1,"announcements":[]}"""))
        assertNull(UpdateFeedParser.parse("""{"builds":[]}"""))
    }

    @Test
    fun `轨道缺版本码或地址不是 https 时整条丢掉`() {
        val raw = """
            {"builds":{"com.branchbase":{"channel":"stable","tracks":{
              "stable":{"versionName":"2.2.0","url":"https://x/a.apk"},
              "prerelease":{"versionCode":609,"url":"http://insecure/a.apk"},
              "other":{"versionCode":1,"url":"https://x/b.apk"}
            }}}}
        """.trimIndent()
        val feed = UpdateFeedParser.parse(raw)!!
        assertEquals(setOf("other"), feed.builds.getValue("com.branchbase").tracks.keys)
    }

    @Test
    fun `字段类型不对时该项被跳过`() {
        val raw = """
            {"builds":{"com.branchbase":{"channel":"stable","tracks":{"stable":{"versionCode":"abc","url":"https://x/a.apk"}}}},"announcements":[{"level":"info"}, "not-an-object", {"id":"ok"}],
             "events": 42,
             "releases": "nope"}
        """.trimIndent()
        val feed = UpdateFeedParser.parse(raw)!!
        assertTrue(feed.builds.isEmpty())
        assertEquals(listOf("ok"), feed.announcements.map { it.id })
        assertTrue(feed.events.isEmpty())
        assertTrue(feed.releases.isEmpty())
    }

    @Test
    fun `未知字段与更大的 schema 不影响已知字段`() {
        val raw = """
            {"schema":99,"future":{"x":1},"builds":{"com.branchbase":{"channel":"stable","extra":true,
             "tracks":{"stable":{"versionCode":1,"url":"https://x/a.apk","future":"y"}}}}}
        """.trimIndent()
        val feed = UpdateFeedParser.parse(raw)!!
        assertEquals(99, feed.schema)
        assertEquals(1, feed.builds.getValue("com.branchbase").tracks.getValue("stable").versionCode)
    }

    @Test
    fun `null 值落到默认值`() {
        val raw = """
            {"schema":null,"updatedAt":null,"builds":{"com.branchbase":{"channel":null,"tracks":{"stable":
             {"versionCode":1,"versionName":null,"minSupported":null,"url":"https://x/a.apk","size":null,"sha256":null}}}},
             "announcements":[{"id":"a","block":null,"packages":null,"title":null}]}
        """.trimIndent()
        val feed = UpdateFeedParser.parse(raw)!!
        val track = feed.builds.getValue("com.branchbase").tracks.getValue("stable")
        assertEquals("", track.versionName)
        assertEquals(0, track.minSupported)
        assertEquals(0L, track.size)
        assertEquals("", feed.announcements[0].titleZh)
        assertNull(feed.announcements[0].packages)
    }

    @Test
    fun `多语言字段按界面语言取并互相回落`() {
        assertEquals("中文", feedText("中文", "en", "zh"))
        assertEquals("en", feedText("中文", "en", "ja"))
        assertEquals("en", feedText("", "en", "zh"))
        assertEquals("中文", feedText("中文", "", "en"))
    }
}
