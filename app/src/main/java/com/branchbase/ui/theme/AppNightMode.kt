package com.branchbase.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.branchbase.uikit.theme.ThemeMode

/**
 * 把 App 的主题档位同步成**系统层面的应用级夜间模式**（API 31+）。
 *
 * ## 为什么需要它
 *
 * 启动窗口（splash）由系统在**进程启动之前**按 `Theme.MyApplication` 解析 —— 系统只知道
 * 「系统深色」，不知道 App 自己的三档（跟随 / 浅色 / 深色）。于是「App 深色 + 系统浅色」
 * 这一档每次冷启动都先白一下：2026-12-05 录屏量到白屏 ≈1.8 s（system splash + App 交接帧
 * 同色，见 `.local-plan/coldstart-20261205-2107/REPORT.md`）。
 *
 * `UiModeManager.setApplicationNightMode` 让系统按 App 档位解析**下一次**启动窗口：
 * - `DARK` → `MODE_NIGHT_YES`，即使系统浅色，启动窗口也走 `values-night`；
 * - `LIGHT` → `MODE_NIGHT_NO`，系统深色时也不会先黑一下；
 * - `SYSTEM` → `MODE_NIGHT_AUTO`，回到跟随系统。
 *
 * 本次启动的启动窗口在进程起来之前就已经画好，改不了；首帧之后由 `Theme.kt` 的 SideEffect
 * 兜底。**从第二次冷启动起**不再白闪 —— 口径见 `BUILD-NOTES` §11 与 VERSION-NOTES 2.0.2 ⑥。
 *
 * API < 31 没有这个入口（App 只能按系统深色走启动窗口），不做兜底。
 */
object AppNightMode {

    fun apply(context: Context, mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        applyApi31(context, mode)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyApi31(context: Context, mode: ThemeMode) {
        val manager = context.getSystemService(UiModeManager::class.java) ?: return
        manager.setApplicationNightMode(nightModeFor(mode))
    }
}

/** 三档 → `UiModeManager` 的夜间模式常量（纯函数，便于单测）。 */
internal fun nightModeFor(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
    ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
    ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
}
