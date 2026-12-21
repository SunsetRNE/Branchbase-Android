package com.branchbase.uikit

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.rememberPressFeedback
import com.branchbase.uikit.theme.CardShadowLevel

/**
 * 单行浮层小卡的圆角：**9dp**，比页面卡片的 12dp 小一档。
 *
 * 只有一行字高的卡用 12dp 会读成胶囊，9dp 才还是「一张卡」——这是 1.4.84
 * 「编辑资料」那颗小卡定下来的结论，「仓库」Tab 的搜索卡 / 筛选入口沿用。
 *
 * ## 阴影必须与列表卡同层（[CardElevation]）
 *
 * 1.4.88 第一版给这两枚小卡用了 3dp。真机上「头部 ↔ 列表」的交界处立刻读出一条**悬空灰带**：
 * 3dp 的阴影尾（约 5.5dp）够不到 8dp 外的第一张列表卡，于是阴影整条摊在空白上、下面还剩 2dp 纯白，
 * 而每张卡自己的顶边又是白压白（看不见）—— 全页只有这一处接缝「没有接住者」，读作断层。
 * 另外 3dp 与 4dp 的光晕半径差约 2dp，列表看起来比头部宽一点点，左右各出现一道台阶。
 * 现在两枚小卡走 [CardElevation]，卡距也收到与列表卡一致（6dp）：接缝的读法与「卡与卡之间」同构。
 */
val FloatCardShape: Shape = RoundedCornerShape(9.dp)

/**
 * 浮层小卡的一行高度：32dp。
 *
 * 旧搜索框是 36dp 的灰底（`Gray150` + 纯黑描边），没有卡片、也没有落点；换成浮层卡后
 * 阴影与圆角已经承担了「这是一块可操作的面」，高度就能再收 4dp，横向内边距从 12dp 收到 9dp。
 * 这一行省下的高度与留白全给下面的内容 —— 一屏能多看见一张卡。
 */
val FloatCardRowHeight: Dp = 32.dp

/**
 * 浮层卡片按钮：卡面（[cardSurface]：圆角 + 阴影 + 卡底）+ 按下缩放。
 *
 * 为什么不用 `Card(onClick = …)`：那要自己再接一遍 `interactionSource`，而按压缩放
 * 必须复用全 App 唯一的按压原语 [rememberPressFeedback]（0.94 / 120ms）——
 * 另写一份 tween 迟早会和图标、导航项、按钮的反馈分家（同 `docs/specs` 的动效约定）。
 *
 * 顺序有讲究：`graphicsLayer` 必须在 [cardSurface] **之前**。
 * 放后面就只缩内容：按下时卡片保持原大、字往里缩，读作「内容在抖」而不是「卡被按下去」；
 * 而 [cardSurface] 已经把自己的 shadow/clip/background 串好，插不进 `background`，所以只能前置缩放。
 *
 * 调用点（「仓库」Tab 的搜索卡 / 语言入口、个人页统计卡、搜索页的选项入口）共用同一份实现，
 * 不再各写一份缩放 tween。
 *
 * ## 长按是可选项（1.4.95）
 *
 * 仓库页的三枚动作卡（星标 / 复刻 / 关注）沿用**点击做动作、长按看列表**的两层交互，
 * 所以这里多接一层 `combinedClickable`：只在调用方给了 [onLongClick] 时才换，
 * 没给的卡仍走 `clickable` —— 两种都复用同一个 `interactionSource`，
 * 按压缩放不会因为换手势而分家。
 *
 * ## 长按提示气泡（[hint]）
 *
 * 只有图标、没有文字的小卡（返回卡、登出卡）需要「按住看这颗图标是干什么的」。
 * [HintTooltip] 是给「自己就是手势 owner」的图标按钮用的，套在已经带手势的卡外面两层会互相吃掉，
 * 所以这里直接接 `hint`：手势仍是这一份 `combinedClickable`，气泡交给根层 [BubbleHost] 画。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingCardButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    /**
     * 阴影档位；`null` = **只要卡面、不要阴影**。
     *
     * 2026-12-21：文件列表页对齐 GitHub 网页端，用户的裁决是「悬浮球去掉阴影、球本身保留」。
     */
    level: CardShadowLevel? = CardElevation,
    contentPadding: PaddingValues,
    /** 长按回调：给了才启用长按（读屏会念 [onLongClickLabel]）。 */
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    /**
     * 长按提示气泡的文案：给了就启用长按，**按住只出提示、不触发动作**（[onClick] / [onLongClick] 都不触发）。
     *
     * 气泡由根层 [BubbleHost] 画（与 [HintTooltip] 同一份 [HintAnchor]），不是画在这张卡里。
     * 没 provide [BubbleHost] 就当场报错，不静默不画。
     */
    hint: String? = null,
    /** 不可点时卡面仍在、只是不响应（提交中 / 忙碌态的返回卡）。 */
    enabled: Boolean = true,
    /**
     * 卡面底色；`null` = 走 [cardSurface] 的中性白面。
     *
     * 给了就在卡面之上、水波纹之下再铺一层（`cardShadow` 已按 shape 裁切，不会露出直角）。
     */
    containerColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val press = rememberPressFeedback()
    val hintAnchor = if (hint != null) rememberHintAnchor(hint) else null
    // indication 跟随手势的节点：卡面已 clip，水波纹不会溢出圆角
    val gestures = if (onLongClick != null || hintAnchor != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            interactionSource = press.interaction,
            indication = LocalIndication.current,
            onLongClickLabel = onLongClickLabel ?: hint,
            // 给了 hint 就只看提示：按住不出动作，「按住看提示」不会误触发破坏性操作。
            onLongClick = { hintAnchor?.onLongPress() ?: onLongClick?.invoke() },
            onClick = {
                hintAnchor?.dismiss()
                onClick()
            },
        )
    } else {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = press.interaction,
            indication = LocalIndication.current,
            onClick = onClick,
        )
    }
    Box(
        modifier
            .then(if (hintAnchor != null) Modifier.onGloballyPositioned(hintAnchor::attach) else Modifier)
            .graphicsLayer {
                scaleX = press.scale.value
                scaleY = press.scale.value
            }
            .then(
                if (level != null) {
                    Modifier.cardSurface(shape = shape, level = level)
                } else {
                    Modifier.clip(shape).background(containerColor ?: Primer.BackgroundSecondary)
                },
            )
            .then(if (level != null && containerColor != null) Modifier.background(containerColor) else Modifier)
            .then(gestures)
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) { content() }
}
