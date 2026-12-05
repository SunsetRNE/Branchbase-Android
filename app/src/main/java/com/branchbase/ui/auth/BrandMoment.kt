package com.branchbase.ui.auth

import android.content.Context
import android.graphics.drawable.ColorDrawable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.branchbase.ui.navigation.PageMotion
import com.branchbase.ui.settings.setBrandMomentPlayed
import com.branchbase.ui.theme.BranchbaseTheme
import com.branchbase.ui.theme.DarkPrimerPalette
import com.branchbase.ui.theme.LightPrimerPalette
import com.branchbase.ui.theme.LocalIsDarkTheme
import com.branchbase.ui.theme.MotionLevel
import com.branchbase.ui.theme.MotionRuntime
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.ThemeRuntime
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
 * Android 12+ 的系统启动画面 = 窗口底色 + 居中的圆形应用图标，**每次冷启动都有、不可关闭**。
 * 所以 t=0 必须画得和它一模一样，否则用户会看到一次跳变：
 * 浅色窗口（系统深色时是深色窗口）+ 居中的 [HandoffIconSize] 深色圆 + [HandoffGlyphSize] 白色字形。
 * API < 31 没有系统启动图标：交接帧是空白窗口，图标圆与字形在 `-120..0ms` 自己出现（`iconAppears`）。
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
    /** 交接帧的窗口底色是否深色（系统深色；与 App 主题无关）。 */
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
        BrandMode.COLD -> ColdHoldMs + ColdStaggerMs + ColdCardMs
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
        val geo = BrandGeometry(maxWidth, maxHeight, statusBar + brandBlockTop(maxHeight - statusBar - navBar))
        val frame = brandFrame(t, mode, geo, appDark)

        // 交接帧底色：跟系统启动窗口走（运行时读 manifest 主题的 windowBackground，见 [launchWindowColor]）。
        val handoffColor = remember(context, handoffDark) { launchWindowColor(context, handoffDark) }
        Box(Modifier.fillMaxSize().background(handoffColor))

        // 暗场层：图标圆扩张成全屏。App 深色时内容就画在这一层里。
        val darkCovered = !appDark && frame.lightRadius >= geo.lightMax
        if (frame.darkRadius > 0.dp && !darkCovered) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(circleShape(frame.darkCenter, frame.darkRadius))
                    .background(DarkPrimerPalette.canvas),
            ) {
                BrandGlyphLayer(frame, Color.White, frame.paint)
                if (appDark) content(frame.progress)
            }
        }

        // 亮场层（仅 App 浅色）：从分支端点亮起。
        if (!appDark && frame.lightRadius > 0.dp) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(circleShape(geo.branchEnd, frame.lightRadius))
                    .background(Primer.BackgroundPrimary),
            ) {
                BrandGlyphLayer(frame, Primer.TextPrimary, GlyphPaint())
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
 * 交接帧图标圆的直径。
 *
 * 按 Android 12+ 启动画面规范：带背景的自适应图标画在 240dp 画布上、可见圆直径 160dp。
 * **待真机量一次确认**（不同厂商 ROM 的启动画面实现可能不同）—— 量到的值与这里不同就改这一行。
 */
internal val HandoffIconSize = 160.dp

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

/** 之后的冷启动：交接帧停多久就交到终态。 */
private const val ColdHoldMs = 120f
private const val ColdCardMs = 220f
private const val ColdStaggerMs = 90f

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

/** 主题切换圆形揭示的时长。 */
private const val ThemeRevealMs = 520f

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
private class BrandGeometry(val width: Dp, val height: Dp, val glyphTop: Dp) {
    /** 屏幕中心 = 系统启动图标的圆心。 */
    val center = DpOffset(width / 2, height / 2)

    /** 品牌位字形的中心。 */
    val heroCenter = DpOffset(width / 2, glyphTop + HeroGlyphSize / 2)

    /** 分支端点（24 单位视框里的 (18,6)）：亮场揭示的圆心。 */
    val branchEnd = DpOffset(
        width / 2 - HeroGlyphSize / 2 + HeroGlyphSize * 18f / 24f,
        glyphTop + HeroGlyphSize * 6f / 24f,
    )

    /** 从屏幕中心覆盖到最远角所需的半径。 */
    val darkMax = hypot(width.value / 2f, height.value / 2f).dp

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
    val lightRadius: Dp,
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
            else -> brandFinalFrame(
                geo,
                appDark,
                BrandProgress(
                    name = 1f,
                    card0 = brandEase(brandSeg(e, 0f, ColdCardMs)),
                    card1 = brandEase(brandSeg(e, ColdStaggerMs, ColdStaggerMs + ColdCardMs)),
                    toggle = 1f,
                ),
            )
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
            BrandFrame(
                glyphSize = HandoffGlyphSize + (HeroGlyphSize - HandoffGlyphSize) * g,
                glyphCenter = DpOffset(
                    geo.center.x + (geo.heroCenter.x - geo.center.x) * g,
                    geo.center.y + (geo.heroCenter.y - geo.center.y) * g,
                ),
                glyphAlpha = 1f,
                darkCenter = geo.center,
                darkRadius = HandoffIconSize / 2 + (geo.darkMax - HandoffIconSize / 2) * g,
                lightRadius = if (appDark) 0.dp else geo.lightMax * brandEase(brandSeg(t, RevealStartMs, RevealEndMs)),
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

/** 交接帧：窗口底色 + 居中的圆形图标（`appear` = API < 31 时图标自己出现的进度）。 */
private fun brandHandoffFrame(appear: Float, geo: BrandGeometry) = BrandFrame(
    glyphSize = HandoffGlyphSize,
    glyphCenter = geo.center,
    glyphAlpha = appear,
    darkCenter = geo.center,
    darkRadius = HandoffIconSize / 2 * appear,
    lightRadius = 0.dp,
    paint = GlyphPaint(),
    progress = BrandProgress(0f, 0f, 0f, 0f),
)

/** 终态：字形在品牌位、暗场与亮场都铺满。 */
private fun brandFinalFrame(geo: BrandGeometry, appDark: Boolean, progress: BrandProgress) = BrandFrame(
    glyphSize = HeroGlyphSize,
    glyphCenter = geo.heroCenter,
    glyphAlpha = 1f,
    darkCenter = geo.center,
    darkRadius = geo.darkMax,
    lightRadius = if (appDark) 0.dp else geo.lightMax,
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
    val claimed = state.claimed

    /** 当前铺底的那一档（不揭示时它就等于 [mode]）。 */
    var baseMode by remember { mutableStateOf(mode) }

    /** 上一次揭示正在奔向的那一档（被打断时先让它落定）。 */
    var targetMode by remember { mutableStateOf(mode) }

    /** 揭示进度 0..1（1 = 不在揭示）。 */
    var reveal by remember { mutableFloatStateOf(1f) }

    // 注意：**不能**把 `claimed` 放进 key。主题切换那一帧里，新组合出来的那份拷贝会先认领
    // （claimed 1 → 2）再触发一次重组；若按 key 重建，下面「上一次揭示被打断」的分支会把刚开始的
    // 揭示直接落定。认领数在这里现读即可。
    LaunchedEffect(mode, systemDark, motion) {
        if (reveal < 1f) {
            // 上一次揭示被打断：先让它落定，再决定这一次要不要揭示。
            baseMode = targetMode
            reveal = 1f
        }
        if (baseMode.resolveDark(systemDark) == mode.resolveDark(systemDark) ||
            motion == MotionLevel.OFF ||
            state.claimed == 0
        ) {
            baseMode = mode
            return@LaunchedEffect
        }
        targetMode = mode
        // 先把进度落到 0 再起时钟：否则第一帧还是「单份内容」，会闪一帧新主题。
        reveal = 0f
        val start = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            val u = ((now - start) / ThemeRevealMs).coerceIn(0f, 1f)
            reveal = PageMotion.EnterEasing.transform(u)
            if (u >= 1f) break
        }
        baseMode = mode
    }

    val revealing = reveal < 1f && claimed > 0
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val o = state.origin
        val far = maxOf(
            hypot(o.x.value, o.y.value),
            hypot(maxWidth.value - o.x.value, o.y.value),
            hypot(o.x.value, maxHeight.value - o.y.value),
            hypot(maxWidth.value - o.x.value, maxHeight.value - o.y.value),
        ).dp
        Box(Modifier.fillMaxSize()) {
            if (revealing) {
                // 旧主题铺底：这份拷贝是「新组合出来的」，所以让它直接画终态（品牌时刻不重播）。
                CompositionLocalProvider(LocalBrandSettled provides true) {
                    BranchbaseTheme(mode = baseMode) { content() }
                }
            }
            // 新主题按圆揭示。这一份**始终在场**：揭示结束后它就是唯一的一份，
            // 组合位置不变 → 里面的 remember 状态（品牌时刻的时钟等）不会丢、不会重播。
            BranchbaseTheme(mode = mode) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (revealing) Modifier.clip(circleShape(o, far * reveal)) else Modifier),
                ) {
                    content()
                }
            }
        }
    }
}
