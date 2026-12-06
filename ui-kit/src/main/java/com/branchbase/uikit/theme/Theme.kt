package com.branchbase.uikit.theme

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.core.view.WindowCompat
import com.branchbase.theme.DarkHighContrastPalette
import com.branchbase.theme.DarkPrimerPalette
import com.branchbase.theme.LightHighContrastPalette
import com.branchbase.theme.LightPrimerPalette
import com.branchbase.theme.LocalPrimerPalette
import com.branchbase.theme.Primer
import com.branchbase.theme.PrimerPalette
import com.branchbase.theme.UiProfileRuntime
import kotlinx.coroutines.flow.Flow

/**
 * 主题模式：跟随系统 / 强制浅色 / 强制深色。
 *
 * 不做成二元的「深色开关」是有原因的：需要**强制浅色**的用户和需要深色的一样多
 * （深色在强光下看不清、部分用户对深色的对比度更敏感），所以给三档、允许显式锁定。
 *
 * ## 三档的名字是**资源**，但资源不在这层（B4c2）
 *
 * 原先这里是 `val label: String` + 写死的中文（`SYSTEM("system", "跟随系统")`）。
 * 枚举不是 `@Composable`，写死中文就永远不跟语言走 —— 界面切英文后，设置页的
 * 三档按钮与登录页主题开关的读屏文案仍是「跟随系统 / 浅色 / 深色」。
 * 所以照 `NotifLayout` / `SearchType` 的范式（§5.1 路径 A′）只带「指向资源的资格」，
 * **解析留给调用方**（那里本来就是 composable）。
 *
 * B4c2 起这一层搬进 `:ui-kit`：模块不引用任何资源类，所以 `labelRes` 改成**壳侧扩展属性**
 * （与 `MotionLevel` / `RepoPage` 同一口径）；`storageKey` 留在枚举上 —— 它是落盘格式，
 * 不是显示名。
 *
 * `storageKey` 与显示名是两件事，不能互相顶替：前者落盘（`system`/`light`/`dark`，
 * 键的声明与读写由壳经 [ThemeSettings] 注入），后者只用于显示。
 */
enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    /** 供「太阳图标」开关循环切换：跟随系统 → 浅色 → 深色 → 跟随系统。 */
    fun next(): ThemeMode = when (this) {
        SYSTEM -> LIGHT
        LIGHT -> DARK
        DARK -> SYSTEM
    }

    /** 该档位在 UI 上是否呈现为「深色」（SYSTEM 由系统决定，交给调用方判断）。 */
    fun resolveDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        val default: ThemeMode = SYSTEM

        /** 容错解析（老配置 / 手改过的值一律回落到跟随系统）。 */
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: default
    }
}

/** 当前生效的主题模式（设置页展示「当前档位」用）。 */
val LocalThemeMode = staticCompositionLocalOf { ThemeMode.default }

// `LocalIsDarkTheme` 的声明在 B2b 起搬到 `:ui-kit`（`ui/theme/IsDarkTheme.kt`）：
// 阴影引擎搬进模块后要读它，跨模块读不到 `:app` 的声明。包名 / 默认值 / FQN 都没变，
// 所以下面的 provide 点与全仓 8 处引用一行都不用改。

/**
 * 主题档位的**落盘读写**（设置注入接口，B4c2）。
 *
 * 档位是运行时设置，键与存储由壳决定：标准版走自己的偏好存储（设置键的唯一声明处），
 * 精简壳可以走别的。模块只认这个接口（与 [MotionSettings] 同一形状）。
 */
interface ThemeSettings {
    fun read(context: Context): ThemeMode
    fun write(context: Context, mode: ThemeMode)
}

/**
 * 原生树的**字体家族**（注入接口，B4c2）。
 *
 * 字体档位（系统 / 内置文楷 / 用户导入）与字节都在壳那一侧：模块只关心
 * 「此刻该用哪个 `FontFamily`」和「什么时候要重新问一次」。
 *
 * ## 为什么是「同步初值 + 变化流」两个口
 *
 * 组合期的第一帧就要拿到家族，不能只给流：只给流的话，装了文楷的用户进任何页面都会
 * 先按系统字体渲染一帧、下一帧档位才到（B4b 在正文 WebView 上踩过同一条）。
 * [changes] 因此**没有初值语义**，初值走 [family]。
 *
 * ## 为什么变化流不带值
 *
 * 家族要按 `Context` 解析（字体文件在 `filesDir`），而 `Context` 只有组合期才有；
 * 所以流只当**重算的信号**，值由 [family] 现取 —— 壳实现不必在流里提前解析，
 * 也不必把 `Context` 捕获成应用级单例。
 */
interface ThemeFonts {
    /** 当前生效的字体家族（同步）；`null` = 默认档，调用方据此**不传** `fontFamily`。 */
    fun family(context: Context): FontFamily?

    /** 档位变化（组合期订阅；没有初值语义，初值用 [family]）。 */
    val changes: Flow<Unit>
}

/**
 * 应用主题（GitHub Primer，浅色 + 深色）。
 *
 * ## 深色是怎么做到的（改造前后）
 *
 * 改造前这里只有一份 `lightColorScheme`，而 `Primer` 是写死的静态色值 ——
 * 没有深色模式可言（`isSystemInDarkTheme()` 全项目 0 处使用）。现在：
 *
 * 1. [LightPrimerPalette] / [DarkPrimerPalette] 按 [mode] 选择，经 [LocalPrimerPalette] 下发；
 *    `Primer.XXX` 全部读它，于是 **1254 处调用点一行未改**就跟着主题走；
 * 2. M3 的 `ColorScheme` 由**同一份色板**生成：对话框 / 菜单 / 手板 / 底部导航指示器
 *    这些组件读的是 M3 角色（`surfaceContainer*` / `secondaryContainer`），
 *    只改 `Primer` 会在深色下漏出浅色块；
 * 3. 系统状态栏图标明暗 + 窗口底色一并跟随，否则深色页面顶部会压一条白条。
 *
 * ## 这里**不再** provide 模块的文案入口（B4c2）
 *
 * 组合函数读文案的入口（key → 壳资源）由**壳的根组合** provide 一次，模块里所有组合函数
 * 都能读到。这一层搬进共享底座后不能再 provide 它 —— 那会让底座反过来依赖上层模块。
 * 接线由壳侧的源码钉子守住（漏 provide = 进页面当场崩，不会静默显示 key 名）。
 */
@Composable
fun BranchbaseTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = mode.resolveDark(isSystemInDarkTheme())
    // accessible profile 只换「读」的角色（文字/图标/边界），品牌与语义色不动；
    // 选择逻辑放在主题层，1254 处 Primer.XXX 调用点一行不改。
    val highContrast = UiProfileRuntime.current.tokens.highContrast
    val palette = when {
        dark && highContrast -> DarkHighContrastPalette
        dark -> DarkPrimerPalette
        highContrast -> LightHighContrastPalette
        else -> LightPrimerPalette
    }
    val colorScheme = when {
        dark && highContrast -> DarkHighContrastM3Scheme
        dark -> DarkM3Scheme
        highContrast -> LightHighContrastM3Scheme
        else -> LightM3Scheme
    }

    // 状态栏 / 导航栏图标与窗口底色（Compose 管不到的部分）
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(palette.canvas.toArgb()),
            )
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    // 字体档位：与主题同一层收口。为什么在 `MaterialTheme` 上换 `typography` 而不是
    // 在根组合里给 `LocalTextStyle` 换个 family —— Material3 会**重新**用
    // `typography.bodyLarge` 覆盖 `LocalTextStyle`，只改外层会被它盖掉；而按钮 / 菜单
    // 走的是 `ProvideTextStyle(typography.labelLarge)` 这类角色样式，只有逐个角色换家族
    // 才能「正文 + 控件」一次生效（见 `TypographyFamily.kt` 的 `withFamily`）。
    //
    // 家族由注入接口给（壳那一侧才知道档位与字体字节在哪）：初值同步取，变化流只当重算信号。
    // `produceState` 的 key 是「接口 + Context」—— 换壳或换窗口才重启订阅；
    // 不用 `collectAsState` 是因为变化流不带值（`Flow<Unit>`），值要按 `Context` 现取。
    val fonts = ThemeRuntime.fonts
    val fontContext = LocalContext.current
    val family by produceState(fonts.family(fontContext), fonts, fontContext) {
        fonts.changes.collect { value = fonts.family(fontContext) }
    }
    // `remember(family)`：家族实例变了才重建 `Typography`；主题深浅切换不重建，
    // 避免一次「字体没变、样式对象变了」的整树重组。
    val typography = remember(family) {
        // `family` 是委托属性（`by produceState`），Kotlin 不对委托属性做智能转换 —— 先绑局部 val。
        val resolved = family
        if (resolved == null) Typography() else Typography().withFamily(resolved)
    }

    CompositionLocalProvider(
        LocalPrimerPalette provides palette,
        LocalThemeMode provides mode,
        LocalIsDarkTheme provides dark,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}

// ───────────────────────── M3 角色映射 ─────────────────────────

/**
 * 把色板映射到 M3 角色。
 *
 * 关键点是**容器角色**（漏一个就会在深色下冒出一块浅色）：
 * `DropdownMenu` 读 `surfaceContainer`、`AlertDialog` 读 `surfaceContainerHigh`、
 * `ModalBottomSheet` 读 `surfaceContainerLow`、`NavigationBarItem` 指示器读 `secondaryContainer`。
 */
private fun primerScheme(p: PrimerPalette, dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = p.accent,
        onPrimary = Color.White,
        primaryContainer = p.accent.copy(alpha = 0.18f),
        onPrimaryContainer = if (dark) p.textPrimary else p.accentStrong,
        inversePrimary = p.link,
        secondaryContainer = p.accent.copy(alpha = 0.18f),
        onSecondaryContainer = p.link,
        secondary = p.success,
        background = p.canvas,
        onBackground = p.textPrimary,
        surface = p.canvas,
        onSurface = p.textPrimary,
        surfaceBright = p.canvasSubtle,
        surfaceDim = p.canvas,
        surfaceContainerLowest = p.canvas,
        surfaceContainerLow = p.canvasSubtle,
        surfaceContainer = p.canvasSubtle,
        surfaceContainerHigh = p.canvasSubtle,
        surfaceContainerHighest = p.neutralFillStrong,
        surfaceVariant = p.neutralBorder,
        onSurfaceVariant = p.textSecondary,
        surfaceTint = p.accent,
        outline = p.border,
        outlineVariant = p.neutralBorder,
        scrim = Color.Black,
        inverseSurface = p.inverseSurface,
        inverseOnSurface = p.inverseOnSurface,
        error = p.danger,
        onError = Color.White,
        errorContainer = p.dangerSubtle,
        onErrorContainer = if (dark) p.textPrimary else p.danger,
    )
}

// 色板是常量：M3 映射只算一次，避免每次重组都 copy 一份 ColorScheme
private val LightM3Scheme: ColorScheme = primerScheme(LightPrimerPalette, dark = false)
private val DarkM3Scheme: ColorScheme = primerScheme(DarkPrimerPalette, dark = true)
private val LightHighContrastM3Scheme: ColorScheme = primerScheme(LightHighContrastPalette, dark = false)
private val DarkHighContrastM3Scheme: ColorScheme = primerScheme(DarkHighContrastPalette, dark = true)
