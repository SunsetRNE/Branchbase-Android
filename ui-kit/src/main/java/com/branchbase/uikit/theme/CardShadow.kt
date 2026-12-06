package com.branchbase.uikit.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 卡片阴影的**四参数底线**：一条阴影只允许由 4 个数 + 1 个层数决定。
 *
 * ## 为什么要有这个文件
 *
 * 之前全 App 的卡片阴影是 `Modifier.shadow(elevation, shape)`：Compose 只给一个 `elevation`，
 * 偏移/模糊/扩散/颜色四件事全被这一个数糊在一起，由 Skia 按 Material 的配方自己算。
 * 结果是**同一个 elevation 在不同圆角、不同底色的卡上「脏」得不一样**，而且改不动：
 * 想把阴影往下压一点，只能连模糊一起变。`CardSurface.kt` 里那句
 * 「原型是双层柔光（`0 1px 2px` + `0 10px 24px`），Compose 只有一个 elevation」
 * 记的就是这个缺口。
 *
 * 这里把它拆回 CSS `box-shadow` 的四个自由度（与设计稿、原型 HTML 一一对应）：
 *
 * | # | 参数 | 含义 | 本仓库的硬约束 |
 * |---|---|---|---|
 * | 1 | 偏移 | 阴影往哪投 | **只有 [ShadowLayer.offsetY]，类型上不存在 x** |
 * | 2 | 模糊 | 边缘多软 | `blur ≥ 1.5 × offsetY` |
 * | 3 | 扩散 | 往外撑还是往里收 | `spread ≤ 0`（只许收，不许撑） |
 * | 4 | 颜色 | 什么颜色的半透明 | 画布色调深 + 每层 `alpha ≤ 20%` |
 * | 5 | 层数 | 叠几层 | 两档：近层小而清楚、远层大而柔和 |
 *
 * ## 为什么把约束做进类型，而不是只写进文档
 *
 * 偏移**没有 x 参数**：想让阴影往右投，写不出来 —— 这比「写个 `require(x == 0.dp)`」可靠，
 * 因为不可能有人绕过它。同理 [ShadowLayer] 没有 `color`：颜色由主题统一给（[ShadowTint]），
 * 调用点给不了「纯黑 50%」这种值。
 *
 * 剩下的三条（模糊比例、扩散上限、不透明度上限）是数值关系，交给
 * `ShadowRule.violations()` + `CardShadowSpecTest` 在 JVM 上钉死；新增/改档位时先跑测试。
 *
 * ## 为什么不是每个页面自己写阴影
 *
 * 一页只能有一个光源（`docs/specs/card-shadow-baseline.md` §4）。所以这里只导出**固定的档位**，
 * 不提供「传四个数」的入口：页面能选的只有 [CardShadowLevel]，选不到角度，也选不到方向。
 */
@Immutable
data class ShadowLayer(
    /** 偏移：**只向下**（没有 x，见类注释）。0 表示不做偏移。 */
    val offsetY: Dp,
    /** 模糊：CSS `box-shadow` 的第三个数（模糊半径，不是 sigma）。 */
    val blur: Dp,
    /** 扩散：CSS 的第四个数，**只能 ≤ 0**（负数 = 往里收）。 */
    val spread: Dp,
    /** 不透明度：这一层颜色的 alpha，**上限 20%**。 */
    val alpha: Float,
)

/**
 * 四参数的可执行判定。
 *
 * 与 [CardShadowLevel] 同文件是为了「改档位的人一定看见规则」；测试直接调 [violations]，
 * 所以规则只有一份，不会出现「文档说一套、测试钉另一套」。
 */
object ShadowRule {

    /** 每层阴影的不透明度上限。超过 20% 在浅底上就成「一块灰」，正是「脏手印」的来源。 */
    const val MAX_ALPHA: Float = 0.20f

    /** 模糊至少要往下偏距离的 1.5 倍（视频里 Tailwind 中档 `往下 4 / 模糊 6` 的比值）。 */
    const val MIN_BLUR_RATIO: Float = 1.5f

    /** 扩散上限：0。往外撑会让阴影糊住卡边，读作「脏」。 */
    val MAX_SPREAD: Dp = 0.dp

    /** 一个档位的层数：近 + 远两层（单层做不出「接触阴影 + 环境光」的分离）。 */
    const val LAYERS: Int = 2

    /**
     * 返回该层的违规项（空 = 合规）。
     *
     * 文案直接进测试失败信息，所以写成「参数名 + 实际值 + 期望」，别写成断言编号。
     */
    fun violations(layer: ShadowLayer): List<String> = buildList {
        if (layer.offsetY < 0.dp) {
            add("偏移只能向下：offsetY=${layer.offsetY}")
        }
        val minBlur = layer.offsetY * MIN_BLUR_RATIO
        if (layer.blur < minBlur) {
            add("模糊至少是偏移的 ${MIN_BLUR_RATIO}×：blur=${layer.blur} < ${minBlur}（offsetY=${layer.offsetY}）")
        }
        if (layer.spread > MAX_SPREAD) {
            add("扩散不能往外撑：spread=${layer.spread} > ${MAX_SPREAD}")
        }
        if (layer.alpha > MAX_ALPHA) {
            add("不透明度上限 ${MAX_ALPHA * 100}%：alpha=${layer.alpha}")
        }
        if (layer.alpha <= 0f) {
            add("不透明度必须为正：alpha=${layer.alpha}")
        }
    }
}

/**
 * 全 App 唯一的阴影档位表。**新增档位 = 改设计底线**，必须同时满足：
 *
 * 1. `CardShadowSpecTest` 的两层 / 比例 / 上限断言；
 * 2. `docs/specs/card-shadow-baseline.md` 的档位表补一行（含「现有 dp → 档位」的映射）；
 * 3. 至少一处真实调用点（没有调用点的档位不进表）。
 *
 * ## 数值是怎么来的
 *
 * 近层是「接触阴影」：贴着卡底、小而实（偏移小、模糊小、不透明度高）；
 * 远层是「环境光」：大而虚（偏移大、模糊大约是近层的 3 倍、不透明度约为近层一半）。
 * 两层的 `blur ÷ offsetY` 都 ≥ 1.5，`spread` 都 ≤ 0 —— 与设计稿 `box-shadow` 的四参数同构。
 *
 * **alpha 是标定出来的，不是拍的**：以「卡底边缘比卡面暗 2%–4%（浅色纯白底）」为目标，
 * 用 `design/card-shadow-baseline/levels-preview.png` 的同一套渲染逐档量，
 * 让每层落在 Material 的 12%–20% 区间内的**下沿**——比旧的单层 `4.dp` 明显一点，
 * 但不会让 23 个页面里的卡片整体「变沉」。改 alpha 前先重跑那张对照图。
 *
 * 深色主题下阴影几乎不可读（画布 `#0D1117` 上投黑），所以引擎在深色下只保留**接触阴影**
 * （alpha × [DARK_ALPHA_SCALE]），分层仍靠卡面与画布的明度差 —— 与 `CardSurface` 既有结论一致。
 */
enum class CardShadowLevel(val layers: List<ShadowLayer>) {

    /** 0dp：贴平。选中态、嵌在卡片里的次级面用它（不再写 `shadow(0.dp)`）。 */
    Flat(emptyList()),

    /** 2dp：内嵌小卡 / 状态行（10dp 圆角那批）。 */
    Subtle(
        listOf(
            ShadowLayer(offsetY = 2.dp, blur = 3.dp, spread = (-1).dp, alpha = 0.10f),
            ShadowLayer(offsetY = 5.dp, blur = 10.dp, spread = (-2).dp, alpha = 0.05f),
        ),
    ),

    /** 4dp：列表卡 / 卡片面（[com.branchbase.uikit.CardElevation] 的默认档）。 */
    Card(
        listOf(
            ShadowLayer(offsetY = 4.dp, blur = 6.dp, spread = (-1).dp, alpha = 0.12f),
            ShadowLayer(offsetY = 10.dp, blur = 20.dp, spread = (-2).dp, alpha = 0.07f),
        ),
    ),

    /** 8dp：浮层卡 / 气泡 / 贴底胶囊。 */
    Float(
        listOf(
            ShadowLayer(offsetY = 6.dp, blur = 10.dp, spread = (-1).dp, alpha = 0.14f),
            ShadowLayer(offsetY = 16.dp, blur = 32.dp, spread = (-3).dp, alpha = 0.08f),
        ),
    ),

    /** 16dp：抽屉 / 弹窗（`CardDrawer`、贴底手板）。 */
    Sheet(
        listOf(
            ShadowLayer(offsetY = 10.dp, blur = 18.dp, spread = (-2).dp, alpha = 0.16f),
            ShadowLayer(offsetY = 28.dp, blur = 56.dp, spread = (-4).dp, alpha = 0.10f),
        ),
    ),
    ;

    /** 该档位的全部违规项（空 = 合规）。 */
    fun violations(): List<String> = buildList {
        if (this@CardShadowLevel == Flat) {
            if (layers.isNotEmpty()) add("Flat 必须没有层")
            return@buildList
        }
        if (layers.size != ShadowRule.LAYERS) {
            add("$name 必须是 ${ShadowRule.LAYERS} 层，实际 ${layers.size} 层")
        }
        layers.forEachIndexed { i, layer ->
            ShadowRule.violations(layer).forEach { add("$name 第 ${i + 1} 层：$it") }
        }
        val near = layers.getOrNull(0)
        val far = layers.getOrNull(1)
        if (near != null && far != null) {
            // 「近的清楚，远的柔和」翻译成三条可比较的关系
            if (near.blur >= far.blur) {
                add("$name：近层 blur=${near.blur} 必须小于远层 ${far.blur}")
            }
            if (near.alpha < far.alpha) {
                add("$name：近层 alpha=${near.alpha} 不得低于远层 ${far.alpha}")
            }
            if (near.offsetY >= far.offsetY) {
                add("$name：近层 offsetY=${near.offsetY} 必须小于远层 ${far.offsetY}")
            }
        }
    }

    companion object {
        /** 深色主题下的 alpha 折扣：只保留接触阴影，不做分层。 */
        const val DARK_ALPHA_SCALE: Float = 0.55f
    }
}

/**
 * 阴影色：**画布色调深**，不是纯黑（纯黑在浅底上发灰，正是「脏手印」）。
 *
 * 浅色下取 GitHub 的深底 `#0D1117`（画布白 → 调深一档的同一个中性色，带一点冷调）；
 * 深色下取纯黑（在 `#0D1117` 画布上，有色阴影会反光成脏斑）。
 */
val ShadowTint: Color
    get() = Color(0xFF0D1117)

/** 深色主题下的阴影色。 */
val ShadowTintDark: Color = Color(0xFF000000)

/** 当前主题的阴影色（[ShadowTint] / [ShadowTintDark] 二选一，调用点不判断主题）。 */
val LocalShadowTint: Color
    @androidx.compose.runtime.Composable
    @androidx.compose.runtime.ReadOnlyComposable
    get() = if (LocalIsDarkTheme.current) ShadowTintDark else ShadowTint
