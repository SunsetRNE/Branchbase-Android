package com.branchbase.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/**
 * UI profile 的**构建期参数**（不是运行时主题开关）。
 *
 * 当前只有两档，默认 `standard` 与改动前逐像素一致；`accessible` 是「以可访问为准」的第一刀：
 * 字体放大、高对比色板、减动效、大触控意图。**注意**：字体缩放、色板与动效已接进根组合/
 * `CoverMotion`；`iconTap` 的 48dp 触控目标仍是标记位，待逐处版式确认（见
 * `docs/specs/BUILD-NOTES.md` §10.7）。
 *
 * 为什么用 BuildConfig 而不是 Settings 开关：这是**构建期**的 edition 差异（不同 APK），
 * 不是用户可切的主题；运行时开关会与「用户已经调大系统字号」叠加成不可控的倍数。
 */
@Immutable
data class UiProfileTokens(
    /** 在系统 fontScale 之上再乘的倍数；standard = 1，accessible = 1.25。 */
    val fontScaleMultiplier: Float,
    /** 是否走高对比色板；`BranchbaseTheme` 据此选 `Light/DarkHighContrastPalette`。 */
    val highContrast: Boolean,
    /** 是否保留弹簧/位移动效；`CoverMotion` 据此返回 0ms tween / 0 门控。 */
    val motionEnabled: Boolean,
    /** 触控目标下限（当前只标记，尚未全面接管 `iconTap`；接线时按调用点逐处改）。 */
    val minTouchTargetDp: Int,
)

enum class UiProfile(val id: String, val tokens: UiProfileTokens) {
    STANDARD(
        id = "standard",
        tokens = UiProfileTokens(
            fontScaleMultiplier = 1f,
            highContrast = false,
            motionEnabled = true,
            minTouchTargetDp = 40,
        ),
    ),
    ACCESSIBLE(
        id = "accessible",
        tokens = UiProfileTokens(
            fontScaleMultiplier = 1.25f,
            highContrast = true,
            motionEnabled = false,
            minTouchTargetDp = 48,
        ),
    ),
    ;

    companion object {
        /** 未知值一律回落 standard（构建期校验已挡住拼错，这里兜的是手改 BuildConfig 的场景）。 */
        fun fromId(raw: String?): UiProfile =
            entries.firstOrNull { it.id == raw?.trim()?.lowercase(Locale.ROOT) } ?: STANDARD
    }
}

/**
 * 进程级 profile。`MainActivity` 在 `setContent` 之前 `init` 一次；
 * 之所以不用 CompositionLocal 单独收口，是因为非 @Composable 的 `Modifier.iconTap`
 * 也要能读到它（后续接大触控目标）。
 */
object UiProfileRuntime {
    @Volatile
    private var profile: UiProfile = UiProfile.STANDARD

    val current: UiProfile get() = profile

    fun init(raw: String) {
        profile = UiProfile.fromId(raw)
    }
}

/** 组合树里的 profile；页面/组件只读它，不直接读 BuildConfig。 */
val LocalUiProfile = staticCompositionLocalOf { UiProfile.STANDARD }
