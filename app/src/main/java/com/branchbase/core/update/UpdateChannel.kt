package com.branchbase.core.update

/**
 * 通道（规格 `docs/specs/update-feed-design.md` §5.6）。
 *
 * 通道 = 包名 + 签名，切换通道只能**并排安装**（两个 App 并存）。界面上只露两个包（正式 + Beta），
 * dev / test / perf 不露出，但它们的「当前通道」照样按包名显示。
 */

const val BETA_APPLICATION_ID = "com.branchbase.beta"

/** 通道页的一行。 */
data class ChannelOption(
    val applicationId: String,
    /** 清单里的通道名（`stable` / `beta`）。 */
    val channel: String,
    /** 是不是本包：选中 + 锁图标，不能选。 */
    val current: Boolean,
    /** 另一个通道要装的构建；当前通道、或清单里取不到时为 null。 */
    val track: UpdateTrack?,
)

/**
 * 当前通道：清单里 `builds.<本包名>.channel`；取不到按包名兜底；再取不到返回 null（界面显示「未知通道」）。
 *
 * 不落盘 —— 它跟着安装包走。
 */
fun currentChannel(feed: UpdateFeed?, applicationId: String): String? {
    val fromFeed = feed?.builds?.get(applicationId)?.channel?.takeIf { it.isNotBlank() }
    if (fromFeed != null) return fromFeed
    if (applicationId == STABLE_APPLICATION_ID) return TRACK_STABLE
    return applicationId.substringAfterLast('.', "").takeIf { it in KNOWN_CHANNELS }
}

private val KNOWN_CHANNELS = setOf("beta", "dev", "test", "perf")

/**
 * 通道页的两行：正式 + Beta。
 *
 * 另一个通道装的是哪个构建：本包是正式包 → Beta 包的 `prerelease`；否则 → 正式包的 `stable`。
 */
fun channelOptions(feed: UpdateFeed?, applicationId: String): List<ChannelOption> = listOf(
    ChannelOption(
        applicationId = STABLE_APPLICATION_ID,
        channel = TRACK_STABLE,
        current = applicationId == STABLE_APPLICATION_ID,
        track = if (applicationId == STABLE_APPLICATION_ID) {
            null
        } else {
            feed?.builds?.get(STABLE_APPLICATION_ID)?.tracks?.get(TRACK_STABLE)
        },
    ),
    ChannelOption(
        applicationId = BETA_APPLICATION_ID,
        channel = "beta",
        current = applicationId == BETA_APPLICATION_ID,
        track = if (applicationId == BETA_APPLICATION_ID) {
            null
        } else {
            feed?.builds?.get(BETA_APPLICATION_ID)?.tracks?.get(TRACK_PRERELEASE)
        },
    ),
)
