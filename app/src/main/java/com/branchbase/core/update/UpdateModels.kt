package com.branchbase.core.update

/**
 * 更新清单（feed）的数据模型与本地状态（规格 `docs/specs/update-feed-design.md` §3 / §4.4）。
 *
 * 这一层是纯 Kotlin：不碰 `Context`、不读 `R`、不读偏好存储 —— 解析与判定都能在 JVM 单测里跑。
 */

/** 更新节奏：测试包看哪条轨道（规格 §3.3）。落盘存 `name`。 */
enum class UpdateTrackChoice { EVERY_COMMIT, FORMAL_RELEASE }

/** 定时检查间隔（规格 §7）。落盘存 `name`；WorkManager 的下限是 15 分钟，最低档半小时没问题。 */
enum class UpdateInterval(val millis: Long) {
    MIN_30(30L * 60_000L),
    HOUR_1(60L * 60_000L),
    HOUR_3(3L * 60L * 60_000L),
    HOUR_6(6L * 60L * 60_000L),
    HOUR_12(12L * 60L * 60_000L),
    HOUR_24(24L * 60L * 60_000L),
    HOUR_72(72L * 60L * 60_000L),
    WEEK_1(7L * 24L * 60L * 60_000L),
    MONTH_1(30L * 24L * 60L * 60_000L),
    ;

    companion object {
        /** 读到脏值（老版本残留 / 枚举改名）返回 null，由调用方给默认值（`settings-design.md` §8.2）。 */
        fun fromName(raw: String?): UpdateInterval? = entries.firstOrNull { it.name == raw }
    }
}

/** 自动更新（规格 §6.6）。落盘存 `name`。 */
enum class UpdateAuto {
    /** 关：只在用户点「立即更新」时下载（O2）。 */
    OFF,

    /** 仅 Wi-Fi：当前网络不计费才自动下载。 */
    WIFI_ONLY,

    /** 始终：什么网络都自动下载。 */
    ALWAYS,
    ;

    companion object {
        /** 读到脏值（老版本残留 / 枚举改名）返回 null，由调用方给默认值。 */
        fun fromName(raw: String?): UpdateAuto? = entries.firstOrNull { it.name == raw }
    }
}

/** 某条轨道上的一个构建（清单 `builds.<包名>.tracks.<轨道>`）。 */
data class UpdateTrack(
    val versionCode: Int,
    val versionName: String,
    /** 低于它的本包构建必须更新；0 = 不强制。 */
    val minSupported: Int,
    /** 出自哪场发布（`releases` 的键，= 发布页 tag）。 */
    val release: String,
    val url: String,
    val size: Long,
    val sha256: String,
)

/** 一场发布的说明（清单 `releases.<tag>`）：同一场发布的所有包共用一份。 */
data class UpdateRelease(
    val tag: String,
    val publishedAt: String,
    val notesZh: String,
    val notesEn: String,
    /** 发布页地址。 */
    val url: String,
)

data class UpdateBuild(
    val applicationId: String,
    val channel: String,
    val tracks: Map<String, UpdateTrack>,
)

data class UpdateAnnouncement(
    val id: String,
    val level: String,
    /** true = 不可关闭、不看追更开关。 */
    val block: Boolean,
    val titleZh: String,
    val titleEn: String,
    val bodyZh: String,
    val bodyEn: String,
    val fromMs: Long?,
    val untilMs: Long?,
    /** 目标包名；null = 全部。 */
    val packages: List<String>?,
    val url: String?,
)

/** 事件的默认重要程度（清单里缺 `level` 时取它）。 */
const val LEVEL_INFO = "info"

/** 紧急事件：通知走 HIGH 渠道（横幅弹出），其余走 DEFAULT（规格 §3.2 / §5.3）。 */
const val LEVEL_CRITICAL = "critical"

data class UpdateEvent(
    val id: String,
    val titleZh: String,
    val titleEn: String,
    val bodyZh: String,
    val bodyEn: String,
    /** 到点才推。 */
    val atMs: Long?,
    /** 过点不再补推；null = 一直可推。 */
    val untilMs: Long?,
    val packages: List<String>?,
    val url: String?,
    /** 重要程度；只认 [LEVEL_CRITICAL]，其余一律按普通事件。 */
    val level: String = LEVEL_INFO,
)

/** 这条事件是不是紧急事件（通知要横幅弹出）。 */
val UpdateEvent.isCritical: Boolean get() = level == LEVEL_CRITICAL

data class UpdateFeed(
    val schema: Int,
    val updatedAt: String,
    val builds: Map<String, UpdateBuild>,
    val releases: Map<String, UpdateRelease>,
    val announcements: List<UpdateAnnouncement>,
    val events: List<UpdateEvent>,
) {
    fun release(track: UpdateTrack?): UpdateRelease? = track?.let { releases[it.release] }
}

/**
 * 清单里的多语言字段只带 zh / en：界面是中文取 zh，否则取 en；缺一个回落到另一个。
 *
 * [language] 由界面层给（`LocalConfiguration` 的当前语言），这一层不读系统状态。
 */
fun feedText(zh: String, en: String, language: String): String = when {
    language == "zh" -> zh.ifBlank { en }
    else -> en.ifBlank { zh }
}
