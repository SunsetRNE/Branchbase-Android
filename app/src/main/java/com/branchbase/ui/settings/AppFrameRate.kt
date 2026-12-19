package com.branchbase.ui.settings

import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.Display
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import com.branchbase.R
import com.branchbase.ui.log.DeviceProfile
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 应用帧率（设置 → 通用 → 应用帧率）—— 文档里记作「应用内局部刷新与帧率控制」。
 *
 * 2026-12-19 用户裁决：二级入口放在「通用」页，四档行为模型 —— 跟随系统 / 120 / 90 / 60。
 *
 * 只管**本应用自己的窗口**：向系统要一个刷新率，不改系统设置，也不影响别的应用。
 * 「跟随系统」= 不提任何要求（缺键也是这一档）；其余三档 = 这个窗口想要那个刷新率，
 * 给不给最终由系统定（见 [applyAppFrameRate]）。
 */
enum class AppFrameRate(val hz: Float?, @StringRes val labelRes: Int) {
    FOLLOW_SYSTEM(null, R.string.frame_rate_follow_system),
    HZ_120(120f, R.string.frame_rate_120),
    HZ_90(90f, R.string.frame_rate_90),
    HZ_60(60f, R.string.frame_rate_60),
    ;

    companion object {
        /** 落盘值 → 档位；认不出来的脏值回落「跟随系统」。 */
        fun fromName(raw: String?): AppFrameRate = entries.firstOrNull { it.name == raw } ?: FOLLOW_SYSTEM
    }
}

/** 一个显示模式里与「挑哪个模式」有关的四件事（纯数据；把 `Display.Mode` 摘出来是为了能单测）。 */
internal data class RefreshMode(val modeId: Int, val width: Int, val height: Int, val refreshRate: Float)

/** 屏幕支持的刷新率（去重、升序）；读不到给空表。 */
fun supportedRefreshRates(context: Context): List<Float> =
    displayOf(context)?.supportedModes?.map { it.refreshRate }?.distinct()?.sorted().orEmpty()

/** 这一档在当前屏幕上能不能兑现（纯函数）：跟随系统恒为 true。 */
internal fun supportsRate(supported: List<Float>, hz: Float?): Boolean =
    hz == null || supported.any { abs(it - hz) < 0.5f }

/**
 * API < 30 的退路：按刷新率挑一个**分辨率与当前相同**的显示模式（纯函数）。
 *
 * 挑不到给 0（= 不偏好）。同一刷新率有多个模式（60.0 / 59.94）时取最接近的。
 */
internal fun pickDisplayModeId(modes: List<RefreshMode>, currentWidth: Int, currentHeight: Int, hz: Float?): Int {
    if (hz == null) return 0
    return modes
        .filter { it.width == currentWidth && it.height == currentHeight && abs(it.refreshRate - hz) < 0.5f }
        .minByOrNull { abs(it.refreshRate - hz) }
        ?.modeId
        ?: 0
}

/**
 * 把某一档落到窗口上。
 *
 * - **API 30+**：`LayoutParams.preferredRefreshRate` —— 平台推荐的做法（文档原话：想指定刷新率、
 *   不想顺带指定分辨率等别的模式属性时用它），等价于对这个窗口的 surface 调
 *   `Surface.setFrameRate(刷新率, DEFAULT, ONLY_IF_SEAMLESS)`：只给系统一票，切换也只在无缝时发生。0 = 不偏好。
 * - **API 24–29**：没有这个字段，退到 `preferredDisplayModeId`，按刷新率挑一个分辨率不变的显示模式；0 = 不偏好。
 *
 * 屏幕不支持这一档时如实退回「跟随系统」并记一行 WARN —— 宁可不动，也不让窗口停在一个系统不认的刷新率上。
 */
fun applyAppFrameRate(activity: Activity, choice: AppFrameRate) {
    val display = displayOf(activity)
    val hz = choice.hz
    if (hz != null && !supportsRate(display?.supportedModes?.map { it.refreshRate }.orEmpty(), hz)) {
        Logger.warn(LogCategory.LOCAL_TASK, DeviceProfile.TAG, "应用帧率 ▸ ${hz.toInt()}Hz 屏幕不支持，按跟随系统处理")
        applyAppFrameRate(activity, AppFrameRate.FOLLOW_SYSTEM)
        return
    }
    val via = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        applyPreferredRefreshRate(activity, hz ?: 0f)
        "preferredRefreshRate"
    } else {
        applyPreferredDisplayMode(activity, display, hz)
        "preferredDisplayModeId"
    }
    Logger.local("应用帧率 ▸ ${hz?.let { "${it.toInt()}Hz" } ?: "跟随系统"}（$via）", DeviceProfile.TAG)
}

@RequiresApi(Build.VERSION_CODES.R)
private fun applyPreferredRefreshRate(activity: Activity, hz: Float) {
    val attrs = activity.window.attributes
    attrs.preferredRefreshRate = hz
    // 「preferredDisplayModeId 设了的话 preferredRefreshRate 会被忽略」—— 两边只能留一个
    attrs.preferredDisplayModeId = 0
    activity.window.attributes = attrs
}

@Suppress("DEPRECATION")
private fun applyPreferredDisplayMode(activity: Activity, display: Display?, hz: Float?) {
    val attrs = activity.window.attributes
    attrs.preferredDisplayModeId = display?.let { d ->
        pickDisplayModeId(
            d.supportedModes.map { RefreshMode(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate) },
            d.mode.physicalWidth,
            d.mode.physicalHeight,
            hz,
        )
    } ?: 0
    activity.window.attributes = attrs
}

@Suppress("DEPRECATION")
private fun displayOf(context: Context): Display? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.display
    } else {
        (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
    }
}.getOrNull()

/**
 * 应用帧率的**运行时单一真源**（与 [GlassNavigationRuntime] 同一个模式）。
 *
 * 写它的是「通用 → 应用帧率」那一页，读它的是入口行的值列与 `MainActivity`（改完立刻落到窗口上）。
 * 两处各自 `remember { readPrefs() }` 的话，在独立页改完退回来，入口行还停在旧档位。
 */
object AppFrameRateRuntime {

    private val _choice = MutableStateFlow(AppFrameRate.FOLLOW_SYSTEM)
    val choice: StateFlow<AppFrameRate> = _choice.asStateFlow()

    fun init(context: Context) {
        _choice.value = appFrameRate(context)
    }

    fun set(context: Context, choice: AppFrameRate) {
        setAppFrameRate(context, choice)
        _choice.value = choice
    }
}
