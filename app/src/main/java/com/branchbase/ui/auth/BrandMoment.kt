package com.branchbase.ui.auth

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.branchbase.uikit.adaptive.LocalLayoutPlan
import com.branchbase.uikit.loading.BranchGlyph
import com.branchbase.uikit.loading.GlyphPaint
import com.branchbase.ui.navigation.PageMotion
import com.branchbase.ui.settings.setBrandMomentPlayed
import com.branchbase.uikit.theme.BranchbaseTheme
import com.branchbase.theme.DarkPrimerPalette
import com.branchbase.theme.LightPrimerPalette
import com.branchbase.uikit.theme.LocalIsDarkTheme
import com.branchbase.uikit.theme.MotionLevel
import com.branchbase.uikit.theme.MotionRuntime
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.ThemeMode
import com.branchbase.uikit.theme.ThemeRuntime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 品牌时刻（方向：暗场点亮）—— 首次安装时完整播放的那段启动动画。
 *
 * ## 交接帧
 *
 * Android 12+ 的系统启动画面 = 窗口底色 + 居中的应用图标，**每次冷启动都有、不可关闭**。
 * 所以 t=0 必须画得和它一模一样，否则用户会看到一次跳变：
 * 浅色窗口（系统深色时是深色窗口）+ 居中的 [HandoffIconSize] 深色图标（形状见 [HandoffIconCorner]）
 * + [HandoffGlyphSize] 白色字形，圆心取**屏幕**中心（见 [handoffCenterY]）。
 * API < 31 没有系统启动图标：交接帧是空白窗口，图标与字形在 `-120..0ms` 自己出现（`iconAppears`）。
 *
 * ## 时间表（ms，与原型 `design/login-onboarding/design-demos/branchbase-login-onboarding.html` 一致）
 *
 * | 时间 | 发生什么 |
 * |---|---|
 * | 0–420 | 图标圆（clip 圆）扩张成全屏暗场；同一个字形 112→168dp、从屏幕中心移到品牌位；底描边 100%→35% |
 * | 420–1100 | 一道光沿「基点 → 主线自下而上 → 曲线」点亮，带光点；1040–1100 分支端点变亮 |
 * | 1100–1360 | 分支端点放环 |
 * | 1150–1670 | 仅 App 浅色：以分支端点为圆心 clip 圆 0→覆盖全屏，暗场变亮场（边缘两侧字形一黑一白） |
 * | 1500–2170 | 名称 / 标语、入口卡 1、入口卡 2、主题开关依次显现 |
 *
 * ## 规则
 *
 * - 只在**首次安装**完整播放（首启键 `brand_moment_played`，播完即落盘）；
 *   之后的冷启动 = 交接帧停 120ms 就交到终态，只有两张入口卡错峰（220ms，间隔 90ms）。
 * - 动效档位：`OFF` 直接终态；`REDUCED` 时间表压缩到 60%、入口卡升起位移 24→12dp（交接帧的图标尺寸由平台决定，不缩）。
 * - App 深色主题：不画亮场层，揭示那一步跳过。
 * - **所有量都是时钟 `t` 的纯函数**（`withFrameMillis` 推进），不用 `Animatable`：
 *   任何时刻被截帧 / 打断都从当前 `t` 续着画，不会跳回起点重播。
 * - 字形由本文件画（暗场白、亮场 `Primer.TextPrimary`），**欢迎页内容里不再画字形**。
 */
@Composable
fun BrandLaunch(
    /** 交接帧的窗口底色是否深色（启动窗口按系统 / 应用级夜间模式解析；App 深色档会把它设为 YES）。 */
    handoffDark: Boolean,
    /** API < 31：没有系统启动图标，图标圆与字形自己出现。 */
    iconAppears: Boolean,
    /** 首次安装：完整播放品牌时刻。 */
    firstLaunch: Boolean,
    /** 是否从交接帧起播；`false` = 直接终态（「新增账号」的欢迎页不播）。 */
    handoff: Boolean = true,
    content: @Composable (BrandProgress) -> Unit,
) {
    val context = LocalContext.current
    val motion = MotionRuntime.effective
    val appDark = LocalIsDarkTheme.current
    val settled = LocalBrandSettled.current
    val mode = when {
        motion == MotionLevel.OFF || !handoff || settled -> BrandMode.STATIC
        firstLaunch -> BrandMode.FULL
        else -> BrandMode.COLD
    }
    val startMs = if (iconAppears && mode != BrandMode.STATIC) -PreRollMs else 0f
    val endMs = when (mode) {
        BrandMode.FULL -> ToggleEndMs
        BrandMode.COLD -> ColdHoldMs + ColdCardDelayMs + ColdStaggerMs + ColdCardMs
        BrandMode.STATIC -> 0f
    }
    var t by remember { mutableFloatStateOf(startMs) }
    // 播到一半切了主题：直接落到终态再揭示（原型 `switchTheme` 里的 `seek(T_END)`）。
    var jumped by remember { mutableStateOf(false) }
    LaunchedEffect(mode, iconAppears, jumped) {
        if (mode != BrandMode.STATIC) {
            if (jumped) {
                t = endMs
            } else {
                // 减弱档：整张时间表压缩到 60%（原型 `tt = tRaw / 0.6`）—— 动得少、也动得短。
                val scale = if (motion == MotionLevel.REDUCED) ReducedDurationScale else 1f
                val start = withFrameMillis { it }
                while (true) {
                    val now = withFrameMillis { it }
                    t = startMs + (now - start) / scale
                    if (t >= endMs) {
                        t = endMs
                        break
                    }
                }
            }
        }
        // 播完才落盘：中途被杀 / 闪退则下次重播。（主题揭示的「旧主题铺底」那份拷贝不写。）
        if (firstLaunch && handoff && !settled) setBrandMomentPlayed(context)
    }
    var lastDark by remember { mutableStateOf(appDark) }
    LaunchedEffect(appDark) {
        if (appDark != lastDark) {
            lastDark = appDark
            jumped = true
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val statusBar = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        val navBar = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
        val screenHeight = LocalLayoutPlan.current.window.heightDp.dp
        val geo = BrandGeometry(
            maxWidth,
            maxHeight,
            statusBar + brandBlockTop(maxHeight - statusBar - navBar),
            handoffCenterY(maxHeight, screenHeight),
        )
        val frame = brandFrame(t, mode, geo, appDark)

        // 底：交接帧阶段跟系统启动窗口走（运行时读 manifest 主题的 windowBackground，见 [launchWindowColor]），
        // 之后换成 App 自己的画布。两者在浅色下只差 1% 亮度，看不出来；深色下由暗场层盖住。
        val handoffColor = remember(context, handoffDark) { launchWindowColor(context, handoffDark) }
        Box(Modifier.fillMaxSize().background(if (frame.baseHandoff) handoffColor else Primer.BackgroundPrimary))

        // 暗场层：图标扩张成全屏（完整版）/ 淡出（之后的冷启动、App 浅色）。App 深色时内容就画在这一层里。
        if (frame.darkRadius > 0.dp && frame.darkAlpha > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = frame.darkAlpha }
                    .clip(iconShape(frame.darkCenter, frame.darkRadius, frame.darkCorner))
                    .background(DarkPrimerPalette.canvas),
            ) {
                BrandGlyphLayer(frame, Color.White, frame.paint)
                if (appDark) content(frame.progress)
            }
        }

        // 亮场层（仅 App 浅色）：完整版里从分支端点亮起（自带底色）；冷启动 / 终态里它是透明的，
        // 底由上面那层画布给 —— 这样暗场层的图标圆才看得见。
        if (!appDark && frame.lightRadius > 0.dp) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(circleShape(geo.branchEnd, frame.lightRadius))
                    .then(if (frame.lightOpaque) Modifier.background(Primer.BackgroundPrimary) else Modifier),
            ) {
                // 冷启动：字形从交接帧的白（压在图标圆上）过渡到主题文字色。
                BrandGlyphLayer(
                    frame,
                    lerp(Color.White, Primer.TextPrimary, frame.glyphMix),
                    GlyphPaint(),
                )
                content(frame.progress)
            }
        }
    }
}

/**
 * 欢迎页内容拿到的入场进度（全部是 0..1 的**已缓动**值）。
 *
 * @param name 名称 / 标语（1500–1720）
 * @param card0 入口卡 1（1620–1840）
 * @param card1 入口卡 2（1710–1930）
 * @param toggle 主题开关（1950–2170）
 */
data class BrandProgress(
    val name: Float,
    val card0: Float,
    val card1: Float,
    val toggle: Float,
)

// ───────────────────────── 常量 ─────────────────────────

/**
 * 交接帧图标的边长（可见部分）。
 *
 * 按 Android 12+ 启动画面规范：带背景的自适应图标画在 240dp 画布上、可见部分 160dp。
 * 真机（OnePlus PJD110 / Android 16，2026-12-05）量到 640px @ 640dpi = 160dp，与规范一致。
 */
internal val HandoffIconSize = 160.dp

/**
 * 交接帧图标的圆角半径（= [HandoffIconSize] / 2 时是圆）。
 *
 * AOSP 的启动图标是**圆**；ColorOS / OxygenOS 是**圆角方形** —— 真机量到 160dp 边长、圆角约 69dp
 * （≈ 边长的 43%，面积与圆角矩形拟合差 0.02%）。按圆画会在交接处看到「方 → 圆」跳一下
 * （真机 2026-12-05：系统图标淡出的同时一枚灰圆淡入）。
 * 其它厂商没量过，先按圆走；量到别的形状就往这个 `when` 里加一行。
 */
internal val HandoffIconCorner: Dp = when (Build.MANUFACTURER.lowercase(Locale.ROOT)) {
    "oneplus", "oppo", "realme" -> 69.dp
    else -> HandoffIconSize / 2
}

/**
 * 交接帧图标的圆心高度（窗口坐标）。
 *
 * 系统启动图标居中在**屏幕**里，而冷启动头几帧的内容区比屏幕高约 12dp（窗口还在落位）——
 * 跟着内容区取中会比系统图标低 6–18px（真机量到圆心 y 从 1206 漂到 1188）。
 * 全屏时按屏幕高度取中；窗口明显小于屏幕（分屏 / 小窗，启动图标本来就居中在窗口里）才回到内容区。
 */
private fun handoffCenterY(windowHeight: Dp, screenHeight: Dp): Dp =
    if (abs(screenHeight.value - windowHeight.value) <= 48f) screenHeight / 2 else windowHeight / 2

/** 图标圆角随半径等比放大，到半径本身就成圆（暗场从图标扩成全屏时形状连续）。 */
private fun iconCorner(radius: Dp): Dp =
    (HandoffIconCorner * (radius / (HandoffIconSize / 2))).coerceAtMost(radius)

/**
 * 交接帧字形的边长。
 *
 * 自适应图标 108dp 画布里字形占 50.4 单位（24 单位视框 × 2.1 倍），160dp 可见圆里等比放大
 * 即 `160 × 50.4 / 72 ≈ 112dp`（72 = 108dp 画布的安全区直径）。同样**待真机量一次确认**。
 */
internal val HandoffGlyphSize = 112.dp

/** 品牌位字形的边长（欢迎页终态）。 */
internal val HeroGlyphSize = 168.dp

/** API < 31：图标圆与字形自己出现的时长。 */
private const val PreRollMs = 120f

private const val ExpandEndMs = 420f
private const val LitStartMs = 420f
private const val LitEndMs = 1100f
private const val HeadFadeStartMs = 1080f
private const val HeadFadeEndMs = 1110f
private const val RingStartMs = 1100f
private const val RingEndMs = 1360f
private const val RevealStartMs = 1150f
private const val RevealEndMs = 1670f
private const val NameStartMs = 1500f
private const val NameEndMs = 1720f
private const val Card0StartMs = 1620f
private const val Card0EndMs = 1840f
private const val Card1StartMs = 1710f
private const val Card1EndMs = 1930f
private const val ToggleStartMs = 1950f
private const val ToggleEndMs = 2170f

/** 之后的冷启动：交接帧停多久就开始往品牌位走。 */
private const val ColdHoldMs = 120f
/** 冷启动：字形从交接位滑到品牌位的时长。 */
private const val ColdMoveMs = 260f
private const val ColdNameStartMs = 60f
private const val ColdNameEndMs = 260f
private const val ColdCardMs = 220f
private const val ColdStaggerMs = 90f
private const val ColdCardDelayMs = 90f

/** 减弱档的时间表压缩比：时间表的 1ms 只占真实的 0.6ms（整段 2170ms → 约 1.3s）。 */
private const val ReducedDurationScale = 0.6f

/** 入口卡升起的弹簧（ζ 0.72、ω 8.6；过冲约 4%），与原型一致。 */
private const val SpringZeta = 0.72f
private const val SpringOmega = 8.6f

/** 字形两段路径的长度（24 单位视框，与 `LoginComponents.kt` 的 `TRUNK_LEN` / `CURVE_LEN` 同值）。 */
private const val GlyphTrunkLen = 12f
private const val GlyphCurveLen = 9f * (Math.PI.toFloat() / 2f)
private const val GlyphTotalLen = GlyphTrunkLen + GlyphCurveLen

/** 光点在线段衔接处（主线 → 曲线）压暗的距离阈值，避免两段圆头重叠时多出一个亮点。 */
private const val HeadDipLen = 1.4f

/** 主题切换圆形揭示的时长（整段；被打断后按剩余距离折算，最短 [ThemeRevealMinMs]）。 */
private const val ThemeRevealMs = 700f
private const val ThemeRevealMinMs = 240f

// ───────────────────────── 时钟的纯函数 ─────────────────────────

private enum class BrandMode {
    /** 首次安装：完整品牌时刻。 */
    FULL,

    /** 之后的冷启动：交接帧停 120ms → 终态，只有两张入口卡错峰。 */
    COLD,

    /** 直接终态（关闭档 / 「新增账号」的欢迎页）。 */
    STATIC,
}

/** 屏幕几何（dp，窗口坐标）。 */
private class BrandGeometry(val width: Dp, val height: Dp, val glyphTop: Dp, centerY: Dp) {
    /** 系统启动图标的圆心（全屏时 = 屏幕中心，见 [handoffCenterY]）。 */
    val center = DpOffset(width / 2, centerY)

    /** 品牌位字形的中心。 */
    val heroCenter = DpOffset(width / 2, glyphTop + HeroGlyphSize / 2)

    /** 分支端点（24 单位视框里的 (18,6)）：亮场揭示的圆心。 */
    val branchEnd = DpOffset(
        width / 2 - HeroGlyphSize / 2 + HeroGlyphSize * 18f / 24f,
        glyphTop + HeroGlyphSize * 6f / 24f,
    )

    /** 从 [center] 覆盖到最远角所需的半径。 */
    val darkMax = hypot(width.value / 2f, maxOf(centerY.value, height.value - centerY.value)).dp

    /** 从分支端点覆盖到最远角所需的半径。 */
    val lightMax = maxOf(
        hypot(branchEnd.x.value, branchEnd.y.value),
        hypot(width.value - branchEnd.x.value, branchEnd.y.value),
        hypot(branchEnd.x.value, height.value - branchEnd.y.value),
        hypot(width.value - branchEnd.x.value, height.value - branchEnd.y.value),
    ).dp
}

/** 品牌时刻某一时刻的全部量（`t` 的纯函数）。 */
private class BrandFrame(
    val glyphSize: Dp,
    val glyphCenter: DpOffset,
    val glyphAlpha: Float,
    val darkCenter: DpOffset,
    val darkRadius: Dp,
    /** 暗场层的圆角半径（= [darkRadius] 时是圆；交接帧是 [HandoffIconCorner]）。 */
    val darkCorner: Dp,
    /** 暗场层的不透明度（冷启动、App 浅色：图标淡出）。 */
    val darkAlpha: Float,
    val lightRadius: Dp,
    /** 亮场层是否自带底色（完整版的揭示需要；冷启动 / 终态是透明的，底由画布给）。 */
    val lightOpaque: Boolean,
    /** 亮场层字形的颜色：0 = 白（交接帧，压在图标圆上）→ 1 = 主题文字色。 */
    val glyphMix: Float,
    /** 底色用不用系统启动窗口的底色（交接帧阶段用，之后换 App 画布）。 */
    val baseHandoff: Boolean,
    val paint: GlyphPaint,
    val progress: BrandProgress,
)

private fun brandSeg(t: Float, from: Float, to: Float): Float = when {
    t <= from -> 0f
    t >= to -> 1f
    else -> (t - from) / (to - from)
}

private fun brandEase(u: Float): Float = PageMotion.EnterEasing.transform(u.coerceIn(0f, 1f))

/** 阻尼弹簧的阶跃响应（按 `u = 1` 归一，恰好到 1）。 */
private fun brandSpring(u: Float): Float {
    if (u <= 0f) return 0f
    if (u >= 1f) return 1f
    val wd = SpringOmega * sqrt(1f - SpringZeta * SpringZeta)
    fun f(x: Float): Float =
        1f - exp(-SpringZeta * SpringOmega * x) * (cos(wd * x) + (SpringZeta * SpringOmega / wd) * sin(wd * x))
    return f(u) / f(1f)
}

/** 进场曲线的反函数（二分；曲线单调递增，18 次迭代足够到 1e-5）。 */
private fun brandEaseInverse(p: Float): Float {
    if (p <= 0f) return 0f
    if (p >= 1f) return 1f
    var lo = 0f
    var hi = 1f
    repeat(18) {
        val mid = (lo + hi) / 2f
        if (brandEase(mid) < p) lo = mid else hi = mid
    }
    return (lo + hi) / 2f
}

/**
 * 入口卡升起位移的**剩余比例**（1 = 还在起点，0 = 到位；中途会略微为负 = 过冲）。
 *
 * [BrandProgress] 给的是已缓动的进度，而位移走的是弹簧（ζ 0.72）——
 * 这里把进度换回时间再过一遍弹簧，两条曲线与原型逐帧一致。
 */
internal fun cardRiseRemaining(progress: Float): Float = 1f - brandSpring(brandEaseInverse(progress))

/**
 * 品牌块（字形 + 名称 + 两张入口卡）上沿相对**状态栏下沿**的偏移。
 *
 * 基线是原型 360×792 的窗口坐标（字形上沿 162、入口卡 456 / 570）减去 40dp 状态栏；
 * 锚在状态栏下沿而不是窗口顶，是为了让状态栏高度不同的机型边距一致。
 *
 * - 可用高度 < 700dp：整块上移 `(700 - h) / 2`；同时保证第二张卡不被导航栏盖住（`594 - h`），上限 114dp。
 * - 可用高度 > 736dp（平板 / 长屏）：整块下移 `(h - 736) / 2`，让品牌块居中。
 */
internal fun brandBlockTop(available: Dp): Dp {
    if (available >= 700.dp) return 122.dp + (available - 736.dp).coerceAtLeast(0.dp) / 2
    val lift = ((700.dp - available) / 2).coerceAtLeast(594.dp - available).coerceAtMost(114.dp)
    return 122.dp - lift
}

private fun brandFrame(t: Float, mode: BrandMode, geo: BrandGeometry, appDark: Boolean): BrandFrame = when (mode) {
    BrandMode.STATIC -> brandFinalFrame(geo, appDark, BrandProgress(1f, 1f, 1f, 1f))
    BrandMode.COLD -> {
        val e = t - ColdHoldMs
        when {
            t < 0f -> brandHandoffFrame(brandEase(brandSeg(t, -PreRollMs, 0f)), geo)
            e < 0f -> brandHandoffFrame(1f, geo)
            else -> {
                // 交接帧 → 品牌位：字形**滑过去**（第一版是直接跳到终态，真机上像掉帧）。
                val g = brandEase(brandSeg(e, 0f, ColdMoveMs))
                // App 深色：暗场从图标扩开盖住浅色底（否则深色用户每次冷启动先白一下）；
                // App 浅色：图标原地淡出。
                val darkRadius = if (appDark) {
                    HandoffIconSize / 2 + (geo.darkMax - HandoffIconSize / 2) * g
                } else {
                    HandoffIconSize / 2
                }
                BrandFrame(
                    glyphSize = HandoffGlyphSize + (HeroGlyphSize - HandoffGlyphSize) * g,
                    glyphCenter = DpOffset(
                        geo.center.x + (geo.heroCenter.x - geo.center.x) * g,
                        geo.center.y + (geo.heroCenter.y - geo.center.y) * g,
                    ),
                    glyphAlpha = 1f,
                    darkCenter = geo.center,
                    darkRadius = darkRadius,
                    darkCorner = if (appDark) iconCorner(darkRadius) else HandoffIconCorner,
                    darkAlpha = if (appDark) 1f else 1f - g,
                    lightRadius = if (appDark) 0.dp else geo.lightMax,
                    lightOpaque = false,
                    glyphMix = g,
                    baseHandoff = false,
                    paint = GlyphPaint(),
                    progress = BrandProgress(
                        name = brandEase(brandSeg(e, ColdNameStartMs, ColdNameEndMs)),
                        card0 = brandEase(brandSeg(e, ColdCardDelayMs, ColdCardDelayMs + ColdCardMs)),
                        card1 = brandEase(
                            brandSeg(e, ColdCardDelayMs + ColdStaggerMs, ColdCardDelayMs + ColdStaggerMs + ColdCardMs),
                        ),
                        toggle = brandEase(brandSeg(e, ColdNameStartMs, ColdNameEndMs)),
                    ),
                )
            }
        }
    }
    BrandMode.FULL -> {
        if (t < 0f) {
            brandHandoffFrame(brandEase(brandSeg(t, -PreRollMs, 0f)), geo)
        } else {
            val g = brandEase(brandSeg(t, 0f, ExpandEndMs))
            val lit = brandEase(brandSeg(t, LitStartMs, LitEndMs))
            val d = lit * GlyphTotalLen
            val head = when {
                t < LitStartMs -> 0f
                t > HeadFadeStartMs -> 1f - brandSeg(t, HeadFadeStartMs, HeadFadeEndMs)
                else -> minOf(1f, abs(d - GlyphTrunkLen) / HeadDipLen)
            }
            val ring = if (t <= RingStartMs) 0f else brandEase(brandSeg(t, RingStartMs, RingEndMs))
            val darkRadius = HandoffIconSize / 2 + (geo.darkMax - HandoffIconSize / 2) * g
            BrandFrame(
                glyphSize = HandoffGlyphSize + (HeroGlyphSize - HandoffGlyphSize) * g,
                glyphCenter = DpOffset(
                    geo.center.x + (geo.heroCenter.x - geo.center.x) * g,
                    geo.center.y + (geo.heroCenter.y - geo.center.y) * g,
                ),
                glyphAlpha = 1f,
                darkCenter = geo.center,
                darkRadius = darkRadius,
                darkCorner = iconCorner(darkRadius),
                darkAlpha = 1f,
                lightRadius = if (appDark) 0.dp else geo.lightMax * brandEase(brandSeg(t, RevealStartMs, RevealEndMs)),
                lightOpaque = true,
                glyphMix = 1f,
                baseHandoff = true,
                paint = GlyphPaint(baseAlpha = 1f - 0.65f * g, litStart = 0f, litEnd = lit, headAlpha = head, ring = ring),
                progress = BrandProgress(
                    name = brandEase(brandSeg(t, NameStartMs, NameEndMs)),
                    card0 = brandEase(brandSeg(t, Card0StartMs, Card0EndMs)),
                    card1 = brandEase(brandSeg(t, Card1StartMs, Card1EndMs)),
                    toggle = brandEase(brandSeg(t, ToggleStartMs, ToggleEndMs)),
                ),
            )
        }
    }
}

/** 交接帧：窗口底色 + 居中的图标（`appear` = API < 31 时图标自己出现的进度）。 */
private fun brandHandoffFrame(appear: Float, geo: BrandGeometry) = BrandFrame(
    glyphSize = HandoffGlyphSize,
    glyphCenter = geo.center,
    glyphAlpha = appear,
    darkCenter = geo.center,
    darkRadius = HandoffIconSize / 2 * appear,
    darkCorner = HandoffIconCorner * appear,
    darkAlpha = 1f,
    lightRadius = 0.dp,
    lightOpaque = false,
    glyphMix = 0f,
    baseHandoff = true,
    paint = GlyphPaint(),
    progress = BrandProgress(0f, 0f, 0f, 0f),
)

/** 终态：字形在品牌位；App 深色时暗场铺满，App 浅色时只有画布（不画暗场层）。 */
private fun brandFinalFrame(geo: BrandGeometry, appDark: Boolean, progress: BrandProgress) = BrandFrame(
    glyphSize = HeroGlyphSize,
    glyphCenter = geo.heroCenter,
    glyphAlpha = 1f,
    darkCenter = geo.center,
    darkRadius = geo.darkMax,
    darkCorner = geo.darkMax,
    // ⚠️ App 浅色时必须是 0：终态的亮场层是**透明**的（底由画布给），暗场层一旦铺满就会露出深色画布，
    // 而内容仍按浅色调色 —— 真机上从介绍页返回 / 主题切换后是「黑底 + 白卡 + 黑字形」。
    darkAlpha = if (appDark) 1f else 0f,
    lightRadius = if (appDark) 0.dp else geo.lightMax,
    lightOpaque = false,
    glyphMix = 1f,
    baseHandoff = false,
    paint = GlyphPaint(baseAlpha = 1f, litStart = 0f, litEnd = 1f),
    progress = progress,
)

/**
 * 系统启动窗口的底色 —— 交接帧必须和它一模一样，否则首帧会跳一下。
 *
 * 运行时读 manifest 主题的 `android:windowBackground`（API 31+ 的启动画面在没有
 * `windowSplashScreenBackground` 时也用它）。父主题是 `Theme.Material.Light` / `Theme.Material`，
 * 它们的窗口底色**不是**纯白 / `#0D1117`，所以不能写死 —— 读到什么用什么。
 * 读不到（不是纯色 drawable）才按 [handoffDark] 回落。
 */
private fun launchWindowColor(context: Context, handoffDark: Boolean): Color {
    val attrs = context.theme.obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground))
    try {
        val color = (attrs.getDrawable(0) as? ColorDrawable)?.color
        if (color != null) return Color(color)
    } finally {
        attrs.recycle()
    }
    return if (handoffDark) DarkPrimerPalette.canvas else LightPrimerPalette.canvas
}

/** 以 `center` 为圆心、`radius` 为半径的圆形裁剪（圆心与半径都是窗口坐标）。 */
private fun circleShape(center: DpOffset, radius: Dp): Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }
        val c = with(density) { Offset(center.x.toPx(), center.y.toPx()) }
        return Outline.Generic(Path().apply { addOval(Rect(Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r))) })
    }
}

/**
 * 暗场层的裁剪：边长 `radius × 2`、圆角 `corner` 的圆角方形（`corner` = `radius` 时就是圆）。
 *
 * 交接帧必须和系统启动图标同形（[HandoffIconCorner]），扩成全屏时圆角等比放大到圆（[iconCorner]）。
 */
private fun iconShape(center: DpOffset, radius: Dp, corner: Dp): Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }
        val cr = with(density) { corner.coerceIn(0.dp, radius).toPx() }
        val c = with(density) { Offset(center.x.toPx(), center.y.toPx()) }
        return Outline.Rounded(
            RoundRect(Rect(Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)), CornerRadius(cr, cr)),
        )
    }
}

@Composable
private fun BrandGlyphLayer(frame: BrandFrame, color: Color, paint: GlyphPaint) {
    BranchGlyph(
        size = frame.glyphSize,
        color = color.copy(alpha = color.alpha * frame.glyphAlpha),
        modifier = Modifier.offset {
            val half = frame.glyphSize.toPx() / 2f
            IntOffset(
                (frame.glyphCenter.x.toPx() - half).roundToInt(),
                (frame.glyphCenter.y.toPx() - half).roundToInt(),
            )
        },
        paint = paint,
    )
}

// ───────────────────────── 冷启动判定 ─────────────────────────

/**
 * 本进程里欢迎页是不是**第一次组合**。
 *
 * 只有它为真才是「冷启动」：之后的冷启动走「交接帧停 120ms → 两张卡错峰」。
 * 主题切换（揭示期间内容会被重新组合一份）、从介绍页返回等**重新组合**都不是冷启动 ——
 * 否则每次返回欢迎页都会再闪一下启动图标。
 */
internal object BrandSession {

    private var composed = false

    /** 第一次调用返回 `true`，之后一律 `false`（进程内只认第一次）。 */
    fun claimColdStart(): Boolean {
        val first = !composed
        composed = true
        return first
    }
}

// ───────────────────────── 主题切换的圆形揭示 ─────────────────────────

/**
 * 主题揭示的共享状态：[LoginThemeReveal] 建，欢迎页认领。
 *
 * 认领机制存在的理由：揭示期间要把内容**组合两份**（旧主题铺底 + 新主题按圆揭示）。
 * 别的页面有副作用（设备码页进屏就复制设备码并打开浏览器），组合两份会各跑一次 ——
 * 所以只有欢迎页认领时才允许揭示，其余页面退回整树即时换色。
 */
internal class LoginThemeRevealState {
    /** 认领它的页面数（揭示期间欢迎页有两份拷贝，所以会是 2）。 */
    var claimed by mutableIntStateOf(0)
        private set

    /** 揭示圆心 = 主题开关中心（窗口坐标）。 */
    var origin by mutableStateOf(DpOffset.Zero)

    fun claim() {
        claimed++
    }

    fun release() {
        claimed = (claimed - 1).coerceAtLeast(0)
    }
}

/** 由 [LoginThemeReveal] 提供；没有包 [LoginThemeReveal] 时为 `null`（欢迎页照常工作，只是不揭示）。 */
internal val LocalLoginThemeReveal = staticCompositionLocalOf<LoginThemeRevealState?> { null }

/**
 * 「这一份内容已经落定」：为 `true` 时 [BrandLaunch] 直接画终态（不播品牌时刻、不写首启键）。
 *
 * 只由 [LoginThemeReveal] 的「旧主题铺底」那份拷贝提供 —— 它是揭示期间新组合出来的，
 * 没有品牌时刻的时钟状态；若让它从头播，揭示的头几帧会在圆外看到交接帧的图标。
 */
internal val LocalBrandSettled = staticCompositionLocalOf { false }

/**
 * 主题切换的圆形揭示：包住登录流程的内容。
 *
 * 主题档位变化且解析后的深浅**真的变了**时，旧主题铺底、新主题按圆揭示（圆心 = 主题开关中心，520ms）；
 * 深浅没变（跟随系统 → 浅色，而系统本来就是浅色）就只是换图标，不揭示。
 *
 * 关闭档、以及当前页面不是欢迎页时（没人认领）退回整树即时换色。
 */
@Composable
fun LoginThemeReveal(content: @Composable () -> Unit) {
    val state = remember { LoginThemeRevealState() }
    CompositionLocalProvider(LocalLoginThemeReveal provides state) {
        ThemeRevealHost(state, content)
    }
}

@Composable
private fun ThemeRevealHost(state: LoginThemeRevealState, content: @Composable () -> Unit) {
    val mode by ThemeRuntime.mode.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val motion = MotionRuntime.effective
    val currentDark = mode.resolveDark(systemDark)

    /** 圆**外**的主题（圆内是另一个主题）。`r = 1` 时圆内盖满，等价于「圆外就是当前主题」。 */
    var outsideDark by remember { mutableStateOf(currentDark) }

    /** 揭示半径比例：0 = 圆内完全不可见，1 = 盖满。 */
    var r by remember { mutableFloatStateOf(1f) }

    // 注意：**不能**把 `claimed` 放进 key —— 主题切换那一帧里新组合出来的那份拷贝会先认领
    // （claimed 1 → 2）再触发一次重组，按 key 重建会把刚开始的揭示直接落定。认领数在这里现读即可。
    LaunchedEffect(currentDark, motion) {
        if (motion == MotionLevel.OFF || state.claimed == 0) {
            outsideDark = currentDark
            r = 1f
            return@LaunchedEffect
        }
        // 可打断：连点时不是「落定再重开」（那会闪），而是让圆**往回收 / 继续扩**。
        val target = if (currentDark == outsideDark) 0f else 1f
        // 已落定（圆外就是当前主题，圆盖满或已收回）就没有要动的。
        // 少了 `r == 1f` 这一档，冷启动会把**反面主题整屏铺出来再缩回去**（真机 2026-12-05）：
        // 首次运行时 `claimed` 已经是 1 —— 欢迎页的 DisposableEffect 在 apply 阶段同步认领，
        // 早于本效果下一帧才跑 —— 于是 `currentDark == outsideDark` + `r = 1` 直接落进动画，
        // 而那一刻被圆裁剪的是「另一个主题」那份：浅色冷启动 = 整屏变暗再缩回开关，深色 = 整屏白闪。
        if (target == 0f && (r == 0f || r == 1f)) return@LaunchedEffect
        if (target == 1f && r == 1f) r = 0f // 圆内（= 当前主题）从头开始扩
        val from = r
        val duration = (ThemeRevealMs * abs(target - from)).coerceAtLeast(ThemeRevealMinMs)
        val start = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            val u = ((now - start) / duration).coerceIn(0f, 1f)
            r = from + (target - from) * PageMotion.EnterEasing.transform(u)
            if (u >= 1f) break
        }
        if (target == 1f) outsideDark = currentDark // 盖满后圆外也记成当前主题（r 保持 1）
    }

    /** 主题已变、揭示还没落定（圆内是另一个主题）。 */
    val pending = currentDark != outsideDark
    // 主题已变而效果还没起跑（`LaunchedEffect` 晚一帧才跑）：这一帧按 r = 0 画 ——
    // 旧主题铺底、新主题的圆还没张开。不这样写，点一下会先整屏变成新主题（真机 2026-12-05：
    // 0.12–0.17s 的整屏闪），再闪回旧主题，然后才从开关扩散。
    val rEff = if (pending && r == 1f) 0f else r
    // `r == 0` 也要算「揭示中」：那一刻圆内什么都没有，画面必须是圆外的旧主题；
    // 把它排除在外，主题切换的头一两帧仍是新主题整屏。
    val revealing = state.claimed > 0 && rEff < 1f && (pending || r > 0f)
    /** 圆内是不是当前主题（是 → 当前主题那份被圆裁剪；否 → 当前主题铺底，另一份被裁剪）。 */
    val insideIsCurrent = pending
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val o = state.origin
        val far = maxOf(
            hypot(o.x.value, o.y.value),
            hypot(maxWidth.value - o.x.value, o.y.value),
            hypot(o.x.value, maxHeight.value - o.y.value),
            hypot(maxWidth.value - o.x.value, maxHeight.value - o.y.value),
        ).dp
        val circle = if (revealing) Modifier.clip(circleShape(o, far * rEff)) else Modifier
        Box(Modifier.fillMaxSize()) {
            // 当前主题这一份**始终在场**、组合位置不变 → 里面的 remember 状态（品牌时刻的时钟等）不会丢、不会重播。
            BranchbaseTheme(mode = mode) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(0f)
                        .then(if (revealing && insideIsCurrent) circle else Modifier),
                ) {
                    content()
                }
            }
            if (revealing) {
                // 另一个主题：揭示期间才组合（它是「新组合出来的」，所以直接画终态 —— 品牌时刻不重播）。
                // 层次用 zIndex 给：圆内是当前主题时它铺在下面，否则它盖在上面（被圆裁剪）。
                CompositionLocalProvider(LocalBrandSettled provides true) {
                    BranchbaseTheme(mode = if (currentDark) ThemeMode.LIGHT else ThemeMode.DARK) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .zIndex(if (insideIsCurrent) -1f else 1f)
                                .then(if (insideIsCurrent) Modifier else circle),
                        ) {
                            content()
                        }
                    }
                }
            }
        }
    }
}
