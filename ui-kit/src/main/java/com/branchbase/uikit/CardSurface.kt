package com.branchbase.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.cardShadow

/**
 * 卡片面：**中性白面 + 双层阴影、圆角 12dp**。
 *
 * 底色取 `Primer.BackgroundSecondary`（= `canvasSubtle`）：浅色板里它等于 canvas（纯白），
 * 卡片靠阴影与页面分层；深色板里它是 `#161B22`，靠与 canvas（`#0D1117`）的明度差分层 ——
 * 同一份代码两套主题都成立，不需要给阴影写主题分支（深色下阴影本来就看不见）。
 *
 * ## 为什么不是 `Gray100`
 *
 * 灰底在浅色下是「一块被染灰的白」：分组靠 5% 明度差硬造，反而压不住同屏的正文与链接；
 * 而深色下 `Gray100`（`#161B22`）正好等于 `canvasSubtle`，与白面卡片是**同一个面** ——
 * 也就是说灰底只解决浅色，且解决得不好。1.4.62 起首页与常用仓库管理页统一用本函数。
 *
 * ## 阴影改走四参数档位（[CardShadowLevel]）
 *
 * 以前是 `shadow(elevation, shape)`：Compose 只有一个 `elevation`，偏移/模糊/扩散/颜色
 * 被 Skia 糊成一个数，**同一个 elevation 在不同圆角、不同底色的卡上「脏」得不一样**，
 * 且想把阴影往下压一点就必然连模糊一起变。现在改成
 * `cardShadow(level, shape)`：双层、只向下投、模糊 ≥ 1.5 × 偏移、扩散 ≤ 0、
 * 每层不透明度 ≤ 20% —— 规则与测试见 `ui/theme/CardShadow.kt` 与
 * `docs/specs/card-shadow-baseline.md`。
 *
 * 传入的 `elevation` 参数**故意删掉**：留一个 `Dp` 入口就等于留了一个「绕过四参数」的后门，
 * 调用点选档位（[CardShadowLevel.Card] / [CardShadowLevel.Subtle] / …），选不到角度和颜色。
 *
 * ## 用法
 *
 * 放在 `padding` 之后、内容 `padding` 之前，**中间不要再插 `background`**：
 * 阴影的 shape 与 `clip` 的 shape 必须同一个，否则圆角处会露出直角阴影。
 *
 * 419：`cardShadow` 默认已经按 shape 裁切（见 `CardShadowModifier.kt`），这里不再补第二次裁剪
 * —— 同一条 modifier 链上两次裁剪不会出错，但每帧多一层裁剪节点，
 * 是 issue #4 P2 点名的「影子已裁切、外面又裁一次」。
 */
val CardShape: Shape = RoundedCornerShape(12.dp)

/** 卡片阴影档位（= 旧的 4dp，语义名比数值稳）。 */
val CardElevation: CardShadowLevel = CardShadowLevel.Card

@Composable
fun Modifier.cardSurface(
    shape: Shape = CardShape,
    level: CardShadowLevel = CardShadowLevel.Card,
): Modifier = cardShadow(level, shape).background(Primer.BackgroundSecondary)

/**
 * **变形中**的卡面：与 [cardSurface] 同一个面（同档阴影 + 同一个底色），只是阴影不进位图缓存。
 *
 * 阴影缓存按「档位 + shape 身份 + 尺寸」取，尺寸每帧都变的卡面（Actions 页收束 / 展开里的分段卡）
 * 每帧都是新键 —— 走缓存等于每帧新建一张位图、在 CPU 上画一次模糊再上传。直接画到画布上省掉这一圈；
 * 静止的两端仍用 [cardSurface]（命中缓存）。
 */
@Composable
fun Modifier.morphingCardSurface(
    shape: Shape,
    level: CardShadowLevel = CardShadowLevel.Card,
): Modifier = cardShadow(level, shape, cache = false).background(Primer.BackgroundSecondary)
