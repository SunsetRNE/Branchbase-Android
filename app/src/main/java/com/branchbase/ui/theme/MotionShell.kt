package com.branchbase.ui.theme

import android.content.Context
import com.branchbase.R
import com.branchbase.ui.settings.motionLevel
import com.branchbase.ui.settings.setMotionLevel
import com.branchbase.uikit.theme.MotionLevel
import com.branchbase.uikit.theme.MotionRuntime
import com.branchbase.uikit.theme.MotionSettings

/**
 * `:app` 的动效档位落盘 —— `:ui-kit` 的 [MotionRuntime] 经 [MotionSettings] 注入（B4c1）。
 *
 * 键与存储仍是 `SettingsKeys` 那一处（`AppPrefs`，设置项落盘键的唯一声明处）；模块只认接口，
 * 不碰资源类、也不碰偏好存储。`MainActivity` 在 `MotionRuntime.init` **之前**装上，
 * 于是启动时的读与设置页的写走的是同一份存储。
 */
object AppMotionSettings : MotionSettings {
    override fun read(context: Context): MotionLevel = motionLevel(context)
    override fun write(context: Context, level: MotionLevel) = setMotionLevel(context, level)
}

/**
 * 档位的显示名（资源）。
 *
 * 枚举搬进 `:ui-kit` 后不带资源（模块不引用 `R`），壳侧按 B3 的口径映射
 * （与 `RepoPage.labelRes` / `RepoRelation.labelRes` 同一形状）。
 */
val MotionLevel.labelRes: Int
    get() = when (this) {
        MotionLevel.STANDARD -> R.string.motion_level_standard
        MotionLevel.REDUCED -> R.string.motion_level_reduced
        MotionLevel.OFF -> R.string.motion_level_off
    }
