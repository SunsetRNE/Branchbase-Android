package com.branchbase.uikit.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.branchbase.theme.UiProfileRuntime

/**
 * 图标点击目标：把点击反馈裁成**圆形**。
 *
 * ## 为什么需要它
 *
 * 直接给图标挂 `clickable`（如 `Modifier.size(24.dp)` + `clickable {}`）时，
 * 点击区就是那 24dp 方块，
 * 而默认 indication（水波纹）**跟随点击区且不做形状裁剪** —— 点下去会闪出一个方块，
 * 与图标本身的圆形语义不一致（用户反馈的「存在图标，但点击后渲染为正方形」）。
 *
 * 在 `clickable` 之前 `clip(CircleShape)` 即可让水波纹按圆形裁切，
 * 与 Material 的 `IconButton` 行为一致。
 *
 * ## 长按形态
 *
 * 「点一下」和「长按」都要圆形反馈时（如个人页头像：点击无操作、长按强制刷新），
 * 传 [onLongClick] 即可 —— 内部走 `combinedClickable`，clip 仍在点击节点之前。
 * **不要**自己在调用处写 `Modifier.combinedClickable(...)`：那样点击节点在裁剪之外，
 * 反馈会退回成正方形（本次修的就是这个）。
 *
 * ## 触控区：accessible profile 才放大
 *
 * 标准档**只改反馈形状，不改任何尺寸**：布局与改动前逐像素一致，风险为零。
 * `-PuiProfile=accessible` 时在链首补 `minimumInteractiveComponentSize()`，
 * 把触控目标抬到 48dp；图标本身的视觉尺寸不变。这是「以可访问为准」的显式取舍 ——
 * 标准用户的行高不该被可访问性改动顺带改掉。
 */
fun Modifier.iconTap(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    // accessible 才把 48dp 触控目标补在链首（外层），标准档一行不加；
    // 视觉尺寸仍由调用点的 size 决定，放大的是命中区。
    val touchTarget = if (UiProfileRuntime.current.tokens.minTouchTargetDp >= 48) {
        Modifier.minimumInteractiveComponentSize()
    } else {
        Modifier
    }
    // clip 在 clickable/combinedClickable **之前**：点击节点落在裁剪内部，水波纹才会被裁成圆形
    val circular = touchTarget.then(this).clip(CircleShape)
    return if (onLongClick == null) {
        circular.clickable(enabled = enabled, onClick = onClick)
    } else {
        circular.combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
    }
}
