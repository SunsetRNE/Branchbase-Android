/*
 * 分支字形（git-branch）与由它派生的两个加载指示。
 *
 * ## 为什么在 `:ui-kit`
 *
 * 字形与等待态原来长在 `:app` 的 `ui/auth/LoginComponents.kt`（登录引导的零件）。加载指示是**全 App 的通用件**
 * —— 强刷新（下拉）与部分页面加载都要用 —— 而 `:messages` / `:feature-browse` 不能反过来依赖 `:app`，
 * 所以整组搬进共享底座。登录引导与品牌时刻照旧调用，行为一个字没动。
 *
 * ## 三个指示共用一枚字形
 *
 * | 指示 | 用在哪 | 画面上在说什么 |
 * |---|---|---|
 * | [BranchGlyph] | 品牌时刻、静态图标 | 只是一枚字形 |
 * | [WaitingGlyph] | 行内等待（整页 / 分区 / 分页） | 「有东西正沿着分支在走」 |
 * | [BranchRefreshIndicator] | 下拉刷新（[BranchPullToRefresh] 的默认指示器，见 `BranchPullToRefresh.kt`） | 下拉：分支正从基点往端点长；长到头就可以松手；松手后光点开始沿分支循环 |
 *
 * 三者共用同一份几何与同一条「基点 → 主线 → 曲线 → 分支端点」路径，所以页面之间不会各画各的。
 * 绘制状态是纯数据 [GlyphPaint]，由纯函数 [pullPaint] / [waitingPaint]（下拉刷新再叠一层 [branchRefreshPaint]）算出来（单测钉住），
 * 画的那一层不含任何动画逻辑。
 *
 * 信息性动画：等待态与刷新态**不随动效档位关闭** —— 与转圈同类，关掉会让「正在加载」读成「卡死」。
 */
package com.branchbase.uikit.loading

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.branchbase.theme.Primer
import kotlin.math.cos
import kotlin.math.sin

// ───────────────────────── 路径与节奏 ─────────────────────────

/** 字形路径的两段长度（24 单位视框）：主线 12、曲线是半径 9 的四分之一圆。 */
private const val TRUNK_LEN = 12f
private const val CURVE_LEN = 9f * (Math.PI.toFloat() / 2f)

/** 光点拖尾占整条路径的比例（等待态用）。 */
private const val WAIT_TAIL = 6.5f / (TRUNK_LEN + CURVE_LEN)

/** 等待态底描边的不透明度：字形先以 30% 存在，光走过才变 100%。 */
const val WAITING_BASE_ALPHA = 0.3f

/** 等待态一圈的时长（毫秒）。 */
const val WAITING_LOOP_MS = 1600

/** 光点随点亮段冒头淡入的区间（按路径比例）——不在 0 处突然出现一颗点。 */
private const val HEAD_FADE_IN = 0.06f

/**
 * 点亮段沿路径推进的缓动：与页面级进场 `PageMotion.EnterEasing`（`0.25, 0, 0.15, 1`）同值。
 *
 * `:ui-kit` 不能依赖 `:app`，所以这里写一份；改页面级那条曲线时记得同步。
 */
private val LitEasing: Easing = CubicBezierEasing(0.25f, 0f, 0.15f, 1f)

// ───────────────────────── 字形 ─────────────────────────

/**
 * 分支字形的绘制状态。
 *
 * @param baseAlpha 底描边的不透明度（暗场里先 35%，光走过才变 100%）。
 * @param litStart 已点亮段的起点（0..1，沿「基点 → 主线自下而上 → 曲线 → 分支端点」）。
 * @param litEnd 已点亮段的终点（0..1）。`litEnd <= litStart` = 不画点亮段。
 * @param headAlpha 光点的不透明度（0 = 不画）。
 * @param ring 分支端点放环的进度（0..1，调用方给**已缓动**的值；0 与 1 都不画）。
 */
data class GlyphPaint(
    val baseAlpha: Float = 1f,
    val litStart: Float = 0f,
    val litEnd: Float = 0f,
    val headAlpha: Float = 0f,
    val ring: Float = 0f,
)

/**
 * 应用图标里的那枚 **git-branch** 字形（Feather Icons，MIT），用 Canvas 现画。
 *
 * 24 单位视框里的四条路径（描边 2、圆头、不填充）：
 * 主线 `M6,3 L6,15`、分支端点圆心 (18,6) r=3、基点圆心 (6,18) r=3、
 * 曲线从 (9,18) 弧到 (18,9)（圆心 (9,9)、半径 9 的四分之一圆）。
 *
 * 曲线的圆心**必须是 (9,9)**（与应用图标 `ic_launcher_foreground.xml` 的 `M18,9 a9,9 0 0 1 -9,9`
 * 是同一条弧）：它从基点圆的右侧水平离开、竖直向上接进分支端点圆的下方。
 * 圆心取 (18,18) 会画成镜像的另一条（从基点圆上方离开、水平接进分支端点圆左侧）——
 * 2026-12-22 用户真机截图指出应用内字形与应用图标「画反了」，就是这一处。
 * 钉子：`BranchGlyphGeometryTest`。
 *
 * 「从基点长出分支」的点亮顺序：基点 → 主线（自下而上）→ 曲线 → 分支端点。
 * 几何全部是解析算出来的（不依赖 `PathMeasure`），所以同一份代码既能画静态图标，
 * 也能给品牌时刻与等待态当动画轨道。
 *
 * @param paint 固定的绘制状态；每帧都要变的指示器用下面那个读状态的版本。
 */
@Composable
fun BranchGlyph(
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    paint: GlyphPaint = GlyphPaint(),
) {
    Canvas(modifier.size(size)) { drawBranchGlyph(color, paint) }
}

/**
 * 同上，但 [paint] 在**绘制时**才读 —— 状态每帧都变时只重画、不重组。
 */
@Composable
fun BranchGlyph(
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    paint: () -> GlyphPaint,
) {
    Canvas(modifier.size(size)) { drawBranchGlyph(color, paint()) }
}

private fun DrawScope.drawBranchGlyph(color: Color, paint: GlyphPaint) {
    val k = this.size.minDimension / 24f
    val w = 2f * k
    fun p(x: Float, y: Float) = Offset(x * k, y * k)
    val base = color.copy(alpha = color.alpha * paint.baseAlpha.coerceIn(0f, 1f))
    val lit = paint.litEnd > paint.litStart
    // 光从基点出发时基点先亮；光走到头时分支端点才亮。
    val baseNode = if (lit && paint.litStart <= 0f) color else base
    val endNode = if (lit && paint.litEnd >= 1f) color else base
    // 曲线的外接正方形：左上 (0,0)、边长 18（圆心 (9,9)、半径 9）。
    // 起点角 90° = 6 点钟方向 (9,18)（基点圆右侧），扫角 -90° = 逆时针走到 3 点钟方向 (18,9)（分支端点圆下方）。
    val arcTopLeft = p(0f, 0f)
    val arcSize = Size(18f * k, 18f * k)

    drawLine(base, p(6f, 3f), p(6f, 15f), w, StrokeCap.Round)
    drawArc(base, 90f, -90f, false, arcTopLeft, arcSize, style = Stroke(width = w, cap = StrokeCap.Round))
    drawCircle(endNode, 3f * k, p(18f, 6f), style = Stroke(w))
    drawCircle(baseNode, 3f * k, p(6f, 18f), style = Stroke(w))

    if (lit) {
        val total = TRUNK_LEN + CURVE_LEN
        val d0 = paint.litStart.coerceIn(0f, 1f) * total
        val d1 = paint.litEnd.coerceIn(0f, 1f) * total
        val a1 = minOf(d1, TRUNK_LEN)
        if (a1 > d0) drawLine(color, p(6f, 15f - d0), p(6f, 15f - a1), w, StrokeCap.Round)
        if (d1 > TRUNK_LEN) {
            val b0 = maxOf(d0, TRUNK_LEN)
            val from = 90f * ((b0 - TRUNK_LEN) / CURVE_LEN)
            val sweep = 90f * ((d1 - b0) / CURVE_LEN)
            if (sweep > 0f) {
                drawArc(color, 90f - from, -sweep, false, arcTopLeft, arcSize, style = Stroke(width = w, cap = StrokeCap.Round))
            }
        }
        if (paint.headAlpha > 0f) {
            val head = if (d1 <= TRUNK_LEN) {
                p(6f, 15f - d1)
            } else {
                val th = Math.toRadians((90f - 90f * ((d1 - TRUNK_LEN) / CURVE_LEN)).toDouble())
                p(9f + 9f * cos(th).toFloat(), 9f + 9f * sin(th).toFloat())
            }
            drawCircle(color.copy(alpha = color.alpha * 0.28f * paint.headAlpha), 3.2f * k, head)
            drawCircle(color.copy(alpha = color.alpha * paint.headAlpha), 1.6f * k, head)
        }
    }

    if (paint.ring > 0f && paint.ring < 1f) {
        drawCircle(
            color.copy(alpha = 0.9f * (1f - paint.ring)),
            (4.2f + 5.3f * paint.ring) * k,
            p(18f, 6f),
            style = Stroke(1.2f * k),
        )
    }
}

// ───────────────────────── 绘制状态（纯函数） ─────────────────────────

/**
 * 下拉阶段：点亮段从基点跟着手指长到分支端点。
 *
 * [progress] 是「间隙高度 ÷ 触发阈值」（[BranchPullToRefreshState.fraction]）：
 * 0 = 没拉，1 = 拉到阈值（间隙到阈值就封顶，再往下拉不再变长）。未点亮的其余部分留在 30% 底描边里，
 * 读起来就是「分支正在长，长到端点就可以松手」。
 *
 * @param ring 越阈值那一刻分支端点放环的进度（0..1，已缓动）。
 */
fun pullPaint(progress: Float, ring: Float = 0f): GlyphPaint {
    val p = progress.coerceIn(0f, 1f)
    return GlyphPaint(
        baseAlpha = WAITING_BASE_ALPHA,
        litStart = 0f,
        litEnd = p,
        headAlpha = (p / HEAD_FADE_IN).coerceIn(0f, 1f),
        ring = ring,
    )
}

/**
 * 等待 / 刷新循环里的一帧：光点带拖尾沿「基点 → 主线 → 曲线 → 分支端点」走。
 *
 * @param u 一圈里的位置（0..1，匀速）。
 * @param baseAlpha 底描边的不透明度；刷新刚开始时由 1 退回 [WAITING_BASE_ALPHA]（见 [BranchRefreshIndicator]）。
 */
fun waitingPaint(u: Float, baseAlpha: Float = WAITING_BASE_ALPHA): GlyphPaint {
    val t = u.coerceIn(0f, 1f)
    val lit = LitEasing.transform(t)
    return GlyphPaint(
        baseAlpha = baseAlpha,
        litStart = (lit - WAIT_TAIL).coerceAtLeast(0f),
        litEnd = lit,
        headAlpha = when {
            t < 0.06f -> t / 0.06f
            t > 0.88f -> (1f - t) / 0.12f
            else -> 1f
        },
    )
}

// ───────────────────────── 行内等待 ─────────────────────────

/**
 * 等待态：字形以 30% 描边存在，一枚光点沿「主线 → 曲线」循环走（周期 1.6s）。
 *
 * 这是**信息性**动画（表示「在等结果」），所以不随动效档位关闭 —— 与转圈同类：
 * 关掉会让「正在加载」读成「卡死」。
 *
 * 读屏语义由调用方给（`Modifier.semantics { contentDescription = … }` 或 `progressSemantics()`）。
 */
@Composable
fun WaitingGlyph(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    color: Color = Primer.IconPrimary,
) {
    val transition = rememberInfiniteTransition(label = "waiting-glyph")
    val u by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(WAITING_LOOP_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "waiting-glyph-u",
    )
    BranchGlyph(
        size = size,
        color = color,
        modifier = modifier,
        paint = waitingPaint(u),
    )
}
