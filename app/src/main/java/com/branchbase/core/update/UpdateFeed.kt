package com.branchbase.core.update

import com.branchbase.core.optNonNullString
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime

/**
 * 清单解析（规格 `docs/specs/update-feed-design.md` §3.4）。
 *
 * 清单是**不可信输入**：解析失败、缺 `builds`、字段类型不对，都只让「这一项」或「整份」被丢掉，
 * 绝不抛异常 —— 调用方拿不到清单时保留上一份好的。
 */
object UpdateFeedParser {

    fun parse(raw: String): UpdateFeed? = try {
        val root = JSONObject(raw)
        val builds = root.optJSONObject("builds") ?: return null
        UpdateFeed(
            schema = root.int("schema"),
            updatedAt = root.string("updatedAt"),
            builds = parseBuilds(builds),
            releases = parseReleases(root.optJSONObject("releases")),
            announcements = parseAnnouncements(root.optJSONArray("announcements")),
            events = parseEvents(root.optJSONArray("events")),
        )
    } catch (e: Exception) {
        null
    }

    private fun parseBuilds(json: JSONObject): Map<String, UpdateBuild> {
        val out = LinkedHashMap<String, UpdateBuild>()
        for (appId in json.keys()) {
            val build = json.optJSONObject(appId) ?: continue
            val tracksJson = build.optJSONObject("tracks") ?: continue
            val tracks = LinkedHashMap<String, UpdateTrack>()
            for (name in tracksJson.keys()) {
                val track = tracksJson.optJSONObject(name) ?: continue
                val versionCode = track.int("versionCode", -1)
                val url = track.string("url")
                // 没有版本码或下载地址不是 https 的轨道一律丢掉：宁可不提示，也不指向一个不明来源的包。
                if (versionCode < 0 || !url.startsWith("https://")) continue
                tracks[name] = UpdateTrack(
                    versionCode = versionCode,
                    versionName = track.string("versionName"),
                    minSupported = track.int("minSupported").coerceAtLeast(0),
                    release = track.string("release"),
                    url = url,
                    size = track.long("size"),
                    sha256 = track.string("sha256"),
                )
            }
            if (tracks.isEmpty()) continue
            out[appId] = UpdateBuild(appId, build.string("channel"), tracks)
        }
        return out
    }

    private fun parseReleases(json: JSONObject?): Map<String, UpdateRelease> {
        if (json == null) return emptyMap()
        val out = LinkedHashMap<String, UpdateRelease>()
        for (tag in json.keys()) {
            val release = json.optJSONObject(tag) ?: continue
            val notes = release.pair("notes")
            out[tag] = UpdateRelease(
                tag = tag,
                publishedAt = release.string("publishedAt"),
                notesZh = notes.first,
                notesEn = notes.second,
                url = release.string("url"),
            )
        }
        return out
    }

    private fun parseAnnouncements(array: JSONArray?): List<UpdateAnnouncement> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val id = item.string("id")
            if (id.isEmpty()) return@mapNotNull null
            val title = item.pair("title")
            val body = item.pair("body")
            UpdateAnnouncement(
                id = id,
                level = item.string("level"),
                block = item.bool("block"),
                titleZh = title.first,
                titleEn = title.second,
                bodyZh = body.first,
                bodyEn = body.second,
                fromMs = item.time("from"),
                untilMs = item.time("until"),
                packages = item.packages(),
                url = item.string("url").takeIf { it.isNotEmpty() },
            )
        }
    }

    private fun parseEvents(array: JSONArray?): List<UpdateEvent> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val id = item.string("id")
            if (id.isEmpty()) return@mapNotNull null
            val title = item.pair("title")
            val body = item.pair("body")
            UpdateEvent(
                id = id,
                titleZh = title.first,
                titleEn = title.second,
                bodyZh = body.first,
                bodyEn = body.second,
                atMs = item.time("at"),
                untilMs = item.time("until"),
                packages = item.packages(),
                url = item.string("url").takeIf { it.isNotEmpty() },
                // 缺字段 / null / 空串都按普通事件；别的值（包括数字）原样留着，只认 critical。
                level = item.string("level").ifEmpty { LEVEL_INFO },
            )
        }
    }
}

// ── 取值助手：JSON 里的 null / 缺字段 / 类型不对都落到默认值，不抛异常 ──

private fun JSONObject.string(name: String): String = optNonNullString(name).trim()

private fun JSONObject.int(name: String, fallback: Int = 0): Int =
    if (isNull(name)) fallback else optInt(name, fallback)

private fun JSONObject.long(name: String, fallback: Long = 0L): Long =
    if (isNull(name)) fallback else optLong(name, fallback)

private fun JSONObject.bool(name: String, fallback: Boolean = false): Boolean =
    if (isNull(name)) fallback else optBoolean(name, fallback)

/** `{ "zh": …, "en": … }` → (zh, en)。 */
private fun JSONObject.pair(name: String): Pair<String, String> {
    val obj = optJSONObject(name) ?: return "" to ""
    return obj.string("zh") to obj.string("en")
}

/** ISO-8601 带时区的时间戳 → 毫秒；解析不了返回 null。 */
private fun JSONObject.time(name: String): Long? {
    val raw = string(name)
    if (raw.isEmpty()) return null
    return runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()
}

private fun JSONObject.packages(): List<String>? {
    val array = optJSONArray("packages") ?: return null
    return (0 until array.length()).mapNotNull {
        array.optNonNullString(it).trim().takeIf(String::isNotEmpty)
    }
}
