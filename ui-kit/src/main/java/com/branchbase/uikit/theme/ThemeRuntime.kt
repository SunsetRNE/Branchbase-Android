package com.branchbase.uikit.theme

import android.content.Context
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * 主题模式的运行时状态。
 *
 * ## 为什么要有这一层
 *
 * 开关分散在各处（登录首页右上角的太阳图标、设置页的「外观」行），
 * 而**真正的渲染**在 `MainActivity` 的根 composable。如果靠参数把 setter 一层层传下去，
 * 每个中间页面都得跟着加参数（这个 App 的页面层级有 3~4 层）。
 *
 * 这里用一个进程内 StateFlow 收口：任何地方 `ThemeRuntime.cycle(context)`，
 * 根节点订阅 [mode] 自动重组 —— 开关与被渲染的主题之间不需要任何参数管道。
 *
 * ## 两个注入点（B4c2）
 *
 * 这一层搬进共享底座后**不碰偏好存储、也不碰字体字节**：
 * 档位的落盘读写走 [settings]，原生树的字体家族走 [fonts]。
 * 壳必须在 `init` **之前**把两个实现装上 —— 没装就走内存兜底（单测 / 预览），
 * 顺序错了不会崩，只会「设置不生效」。
 */
object ThemeRuntime {

    private val _mode = MutableStateFlow(ThemeMode.default)
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    /** 档位的落盘读写（壳在 `init` 之前装上；没装时走内存兜底）。 */
    @Volatile
    var settings: ThemeSettings = InMemoryThemeSettings

    /** 原生树的字体家族（壳在 `setContent` 之前装上；没装时按默认档渲染）。 */
    @Volatile
    var fonts: ThemeFonts = NoThemeFonts

    /** 启动时同步一次持久化的档位（由 `MainActivity` 调用）。 */
    fun init(context: Context) {
        _mode.value = settings.read(context)
    }

    fun set(context: Context, mode: ThemeMode) {
        settings.write(context, mode)
        _mode.value = mode
    }

    /** 太阳图标开关：跟随系统 → 浅色 → 深色 → 跟随系统。 */
    fun cycle(context: Context): ThemeMode {
        val next = _mode.value.next()
        set(context, next)
        return next
    }
}

/** 没装壳时的兜底（单测 / 预览）：只在内存里记一份，进程内有效。 */
private object InMemoryThemeSettings : ThemeSettings {
    @Volatile
    private var mode: ThemeMode = ThemeMode.default

    override fun read(context: Context): ThemeMode = mode

    override fun write(context: Context, mode: ThemeMode) {
        this.mode = mode
    }
}

/** 没装壳时的兜底：默认档（不传 `fontFamily`），且永不变化。 */
private object NoThemeFonts : ThemeFonts {
    override fun family(context: Context): FontFamily? = null
    override val changes: Flow<Unit> = emptyFlow()
}
