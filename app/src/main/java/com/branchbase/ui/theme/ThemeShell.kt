package com.branchbase.ui.theme

import android.content.Context
import androidx.compose.ui.text.font.FontFamily
import com.branchbase.R
import com.branchbase.core.AppPrefs
import com.branchbase.ui.settings.FontRuntime
import com.branchbase.uikit.theme.ThemeFonts
import com.branchbase.uikit.theme.ThemeMode
import com.branchbase.uikit.theme.ThemeSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * `:app` 的主题档位落盘 —— `:ui-kit` 的 [com.branchbase.uikit.theme.ThemeRuntime] 经 [ThemeSettings] 注入（B4c2）。
 *
 * 键（`ui.theme.mode`）与存储仍是 `AppPrefs` 那一处；模块只认接口，不碰资源类、也不碰偏好存储。
 * `MainActivity` 在 `ThemeRuntime.init` **之前**装上，于是启动时的读与设置页 / 太阳图标的写
 * 走的是同一份存储。
 *
 * 进程内缓存照旧留着：档位会被高频读取（每次重组都要判断深浅），缓存的失效点只有 [write]。
 */
object AppThemeSettings : ThemeSettings {

    private const val KEY_MODE = "ui.theme.mode"

    @Volatile
    private var cached: ThemeMode? = null

    override fun read(context: Context): ThemeMode =
        cached ?: ThemeMode.fromKey(AppPrefs.get(context).getString(KEY_MODE, null)).also { cached = it }

    override fun write(context: Context, mode: ThemeMode) {
        AppPrefs.get(context).edit().putString(KEY_MODE, mode.storageKey).apply()
        cached = mode
        // 下一次冷启动的启动窗口由系统按应用级夜间模式解析（API 31+）——改档位时同步过去，
        // 否则深色档用户下次启动仍会先白一下（见 AppNightMode）。
        AppNightMode.apply(context, mode)
    }
}

/**
 * `:app` 的字体家族 —— `:ui-kit` 的 [com.branchbase.uikit.theme.ThemeRuntime] 经 [ThemeFonts] 注入（B4c2）。
 *
 * 档位与字体字节都在这一侧（`FontRuntime` + `composeFamily`）：模块只问「此刻是哪个家族」
 * 与「什么时候变了」。变化流**不带值**（`Flow<Unit>`）：家族要按 `Context` 解析，
 * 流只当重算信号 —— 与 B4b 正文 WebView 那套「同步初值 + 变化流」同一条理由。
 */
object AppThemeFonts : ThemeFonts {

    override fun family(context: Context): FontFamily? = FontRuntime.pick.value.composeFamily(context)

    override val changes: Flow<Unit> = FontRuntime.pick.map { }
}

/**
 * 三档的显示名（资源）。
 *
 * 枚举搬进 `:ui-kit` 后不带资源（模块不引用 `R`），壳侧按 B3 / B4c1 的口径映射
 * （与 `RepoPage.labelRes` / `MotionLevel.labelRes` 同一形状）。
 */
val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.theme_mode_system
        ThemeMode.LIGHT -> R.string.theme_mode_light
        ThemeMode.DARK -> R.string.theme_mode_dark
    }
