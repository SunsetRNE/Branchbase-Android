package com.branchbase.uikit.theme

import android.graphics.BlurMaskFilter
import android.graphics.Paint as FrameworkPaint
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

/**
 * 把 [CardShadowLevel] 画成真正的双层阴影。
 *
 * ## 为什么不用 `Modifier.shadow`
 *
 * `shadow(elevation)` 只暴露一个数，偏移/模糊/扩散/颜色全由 Skia 按 Material 配方算，
 * **改一个必然牵动全部四个**。这个文件直接用 Skia 的 [BlurMaskFilter] 画路径，
 * 四个自由度逐个显式落下，与设计稿 `box-shadow` 一一对应：
 *
 * | 参数 | CSS `box-shadow` | 这里 |
 * |---|---|---|
 * | 偏移 | 第 1、2 个数 | `nativeCanvas.translate(0, offsetY)`，**x 恒为 0** |
 * | 模糊 | 第 3 个数（半径） | [BlurMaskFilter] 的 radius，取 `sigma = blur / 2`（见下） |
 * | 扩散 | 第 4 个数（可为负） | 路径按 `spread` 膨胀/收缩 |
 * | 颜色 | `rgba()` | 主题 [ShadowTint] × 层 alpha |
 *
 * ### 为什么 `sigma = blur / 2`
 *
 * CSS 的模糊半径 r 对应高斯 sigma = r/2（规范里 2σ ≈ 视觉半径）。Android 的
 * [BlurMaskFilter] 收的是 **radius**，Skia 内部按 `sigma = 0.57735 × radius + 0.5` 换算，
 * 所以反解：`radius = (sigma − 0.5) / 0.57735`。少了这一步，同一组数字在 App 里会比设计稿更糊，
 * 「模糊 ≥ 1.5 × 偏移」的比值就失真了。
 *
 * ### 深色主题
 *
 * 深色下 alpha 乘 [CardShadowLevel.DARK_ALPHA_SCALE]，只保留接触阴影；分层继续靠
 * 卡面与画布的明度差（`CardSurface` 的既有结论：深色下阴影本来就看不见）。
 *
 * ## 缓存
 *
 * 模糊是最贵的一步，而列表里的卡尺寸重复。所以每张卡的阴影**只画一次**到 [ImageBitmap]，
 * 之后按尺寸取。键 = 档位 + shape 身份 + 尺寸 + 密度 + 主题；超过 [ShadowCache.MAX_PIXELS]
 * 的大面（抽屉、全屏面板）不进缓存，直接画。
 *
 * **尺寸每帧都变的卡面**（收束 / 展开动画里的那张）传 `cache = false`：缓存键里带尺寸，
 * 每帧都是新键 —— 走缓存等于每帧新建一张位图、在 CPU 上画一次模糊再上传，直接画省掉这一圈。
 */
@Composable
fun Modifier.cardShadow(
    level: CardShadowLevel,
    shape: Shape,
    clip: Boolean = true,
    cache: Boolean = true,
): Modifier {
    if (level.layers.isEmpty()) {
        return if (clip) clip(shape) else this
    }
    val dark = LocalIsDarkTheme.current
    val tint = if (dark) ShadowTintDark else ShadowTint
    val alphaScale = if (dark) CardShadowLevel.DARK_ALPHA_SCALE else 1f
    val withShadow = drawBehind {
        drawCardShadow(level = level, shape = shape, tint = tint, alphaScale = alphaScale, cache = cache)
    }
    return if (clip) withShadow.clip(shape) else withShadow
}

private fun DrawScope.drawCardShadow(
    level: CardShadowLevel,
    shape: Shape,
    tint: Color,
    alphaScale: Float,
    cache: Boolean,
) {
    if (size.minDimension <= 0f) return
    val layers = level.layers.map { it.toPx(density = density, alphaScale = alphaScale) }
    val outline = shape.createOutline(size, layoutDirection, this)

    val maxSpread = layers.maxOf { abs(it.spread) }
    val maxBlur = layers.maxOf { it.sigma * 2f }
    val maxOffset = layers.maxOf { it.offsetY }
    // 模糊的可见外沿 ≈ 2σ = blur；再留 2px 余量，避免位图上切掉淡边
    val pad = maxSpread + maxBlur + 2f

    val cached = if (cache) {
        ShadowCache.obtain(
            level = level,
            shape = shape,
            outline = outline,
            size = size,
            density = density,
            tint = tint,
            alphaScale = alphaScale,
            layoutDirection = layoutDirection,
            padX = pad,
            padTop = pad,
            padBottom = pad + maxOffset,
        )
    } else {
        null
    }
    if (cached != null) {
        drawImage(cached.image, topLeft = Offset(-cached.pad.x, -cached.pad.y))
        return
    }
    paintShadow(
        canvas = drawContext.canvas,
        outline = outline,
        layers = layers,
        size = size,
        tint = tint,
        originY = 0f,
    )
}

/** 阴影层的像素值（dp 已乘密度）。 */
internal class ShadowLayerPx(
    val offsetY: Float,
    /** 高斯 sigma（= CSS 模糊半径 / 2）。 */
    val sigma: Float,
    /** 路径膨胀量（负 = 收缩）。 */
    val spread: Float,
    val alpha: Float,
)

internal fun ShadowLayer.toPx(density: Float, alphaScale: Float) = ShadowLayerPx(
    offsetY = offsetY.value * density,
    sigma = blur.value * density / 2f,
    spread = spread.value * density,
    alpha = (alpha * alphaScale).coerceIn(0f, ShadowRule.MAX_ALPHA),
)

/**
 * Skia 的 `ConvertRadiusToSigma` 反解：`sigma = 0.57735 × radius + 0.5`。
 *
 * 抽出来是为了让「设计稿 blur → 代码 sigma」这一步只有一处，测试也好钉。
 *
 * ## 为什么是 public（B2b）
 *
 * 它原本是 `internal`：本文件搬进 `:ui-kit` 之前，`:app` 的 `CardShadowSpecTest`
 * 与它同模块同包，`internal` 可见。搬进模块后跨模块的 `internal` 不可见，那条测试
 * （「模糊半径与 sigma 的换算是 CSS 语义」）会编译失败。两条路：把测试搬进 `:ui-kit`
 * （要给 `:ui-kit` 加测试依赖，且 `:app` 条数变化），或把这一条转 public。
 *
 * 选后者：它是**纯数值换算**（无状态、不读设置、不碰 `R`、不碰动效运行时），
 * 公开它不产生第二套模糊语义 —— 唯一出口仍由 `paintShadow` 持有
 * （`CardShadowSourceTest` 的「模糊只有一个出口」照旧钉 `BlurMaskFilter` 只出现在本文件）。
 * 代价是 `:ui-kit` 的公开面多一个符号，见 `docs/specs/feature-browse-extraction.md` §4.3。
 */
fun sigmaToMaskFilterRadius(sigma: Float): Float =
    ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.1f)

internal fun paintShadow(
    canvas: Canvas,
    outline: Outline,
    layers: List<ShadowLayerPx>,
    size: Size,
    tint: Color,
    originY: Float,
) {
    val native = canvas.nativeCanvas
    layers.forEach { layer ->
        val paint = FrameworkPaint().apply {
            isAntiAlias = true
            color = tint.copy(alpha = layer.alpha).toArgb()
            maskFilter = BlurMaskFilter(
                sigmaToMaskFilterRadius(layer.sigma),
                BlurMaskFilter.Blur.NORMAL,
            )
        }
        val path = shadowPath(outline, layer.spread, size)
        native.save()
        native.translate(0f, originY + layer.offsetY)
        native.drawPath(path.asAndroidPath(), paint)
        native.restore()
    }
}

/**
 * 把 outline 按 `spreadPx` 膨胀（负 = 收缩）成一条路径。
 *
 * 圆角矩形/矩形是精确的（`inflate` 同时放宽外框与圆角半径）；自由路径（[Outline.Generic]）
 * 没有「膨胀」的概念，按最小边等比缩放近似 —— 唯一一处近似，且只影响手绘路径形状的卡。
 */
internal fun shadowPath(outline: Outline, spreadPx: Float, size: Size): Path = when (outline) {
    is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect.inflateBy(spreadPx)) }
    is Outline.Rectangle -> Path().apply { addRect(outline.rect.inflate(spreadPx)) }
    is Outline.Generic -> Path().apply {
        addPath(outline.path)
        if (spreadPx != 0f) {
            val minSide = min(size.width, size.height).coerceAtLeast(1f)
            val factor = (1f + spreadPx * 2f / minSide).coerceAtLeast(0.05f)
            val cx = size.width / 2f
            val cy = size.height / 2f
            transform(
                Matrix().apply {
                    translate(cx, cy)
                    scale(factor, factor)
                    translate(-cx, -cy)
                },
            )
        }
    }
}

/**
 * 圆角矩形按 `delta` 膨胀（负 = 收缩）：外框与四角半径同时加减。
 *
 * Compose 的 `RoundRect` 没有 `inflate`（`Rect` 有），手写这一层是为了让「扩散」对
 * 非均匀圆角（例如抽屉的 `topStart/topEnd` 20dp、下方直角）也是精确的 —— 只放宽外框
 * 不收放圆角，圆角处的阴影会露出直角。
 */
private fun RoundRect.inflateBy(delta: Float): RoundRect {
    fun corner(c: CornerRadius) =
        CornerRadius((c.x + delta).coerceAtLeast(0f), (c.y + delta).coerceAtLeast(0f))
    return RoundRect(
        left = left - delta,
        top = top - delta,
        right = right + delta,
        bottom = bottom + delta,
        topLeftCornerRadius = corner(topLeftCornerRadius),
        topRightCornerRadius = corner(topRightCornerRadius),
        bottomRightCornerRadius = corner(bottomRightCornerRadius),
        bottomLeftCornerRadius = corner(bottomLeftCornerRadius),
    )
}

/**
 * 阴影位图缓存：LRU，键里带 shape 身份与密度。
 *
 * **为什么按 shape 身份而不是形状值**：本仓库的 shape 都是顶层 `val`（`CardShape`、
 * `FloatCardShape`、`RoundedCornerShape(10.dp)` 常量），身份稳定；按值哈希要给 `Shape`
 * 实现相等性比对，收益为零。
 *
 * **为什么带密度**：dp → px 在这里发生，同一张卡在不同密度的屏幕上不能串缓存。
 */
internal object ShadowCache {

    /**
     * 单张位图的上限：超过就不缓存。
     *
     * 位图是 ARGB8888（4 字节/像素），再加上四周的模糊余量：一张 380×120dp 的卡在 3x 屏上
     * 约 675k 像素 ≈ 2.7 MB。上限取 1.2M 像素（≈4.8 MB）是为了让「整屏抽屉/面板」不进缓存，
     * 而不是为了省这一张。
     */
    const val MAX_PIXELS: Int = 1_200_000

    /** 缓存条数：列表里同尺寸的卡共用一条，超过 6 条说明尺寸在抖动，宁可重画。 */
    private const val MAX_ENTRIES: Int = 6

    private class Key(
        val level: CardShadowLevel,
        val shapeId: Int,
        val shapeClass: String,
        val width: Int,
        val height: Int,
        val density: Float,
        val tintArgb: Int,
        val alphaScale: Float,
        val layoutDirection: LayoutDirection,
    ) {
        override fun equals(other: Any?): Boolean = other is Key &&
            level == other.level &&
            shapeId == other.shapeId &&
            shapeClass == other.shapeClass &&
            width == other.width &&
            height == other.height &&
            density == other.density &&
            tintArgb == other.tintArgb &&
            alphaScale == other.alphaScale &&
            layoutDirection == other.layoutDirection

        override fun hashCode(): Int {
            var result = level.hashCode()
            result = 31 * result + shapeId
            result = 31 * result + shapeClass.hashCode()
            result = 31 * result + width
            result = 31 * result + height
            result = 31 * result + density.hashCode()
            result = 31 * result + tintArgb
            result = 31 * result + alphaScale.hashCode()
            result = 31 * result + layoutDirection.hashCode()
            return result
        }
    }

    class Cached(val image: ImageBitmap, val pad: Offset)

    private val entries = object : LinkedHashMap<Key, Cached>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Cached>) =
            size > MAX_ENTRIES
    }

    @Synchronized
    fun obtain(
        level: CardShadowLevel,
        shape: Shape,
        outline: Outline,
        size: Size,
        density: Float,
        tint: Color,
        alphaScale: Float,
        layoutDirection: LayoutDirection,
        padX: Float,
        padTop: Float,
        padBottom: Float,
    ): Cached? {
        val w = ceil(size.width + padX * 2f).toInt().coerceAtLeast(1)
        val h = ceil(size.height + padTop + padBottom).toInt().coerceAtLeast(1)
        if (w.toLong() * h > MAX_PIXELS) return null

        val key = Key(
            level = level,
            shapeId = System.identityHashCode(shape),
            shapeClass = shape.javaClass.name,
            width = w,
            height = h,
            density = density,
            tintArgb = tint.toArgb(),
            alphaScale = alphaScale,
            layoutDirection = layoutDirection,
        )
        entries[key]?.let { return it }

        val image = ImageBitmap(w, h)
        val canvas = Canvas(image)
        canvas.nativeCanvas.translate(padX, padTop)
        paintShadow(
            canvas = canvas,
            outline = outline,
            layers = level.layers.map { it.toPx(density = density, alphaScale = alphaScale) },
            size = size,
            tint = tint,
            originY = 0f,
        )
        return Cached(image, Offset(padX, padTop)).also { entries[key] = it }
    }
}
