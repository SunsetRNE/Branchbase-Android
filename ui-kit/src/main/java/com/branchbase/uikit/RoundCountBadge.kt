package com.branchbase.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * 计数徽标的字（纯函数，便于单测）：三位数起收成 `99+`。
 *
 * 16dp 的圆里放 4 个字符就会撑破圆角，而 `1000+` 与 `99+` 对用户是同一个意思。
 * 底栏角标、消息页标题徽标与图标角标共用这一个 —— 同一句规则只留一份实现，
 * 免得三处各写一遍后一个 `99+`、一个 `100+`。
 */
fun countBadgeLabel(count: Int): String = if (count > 99) "99+" else "$count"

/**
 * 这枚徽标该画成圆还是胶囊（纯函数，便于单测）：**1~2 个字符是圆，3 个字符（`99+`）是胶囊**。
 *
 * 抽出来是因为它决定了形状，而形状是最容易在「改一个数」时被悄悄改回去的东西：
 * 有人把 `> 99` 放宽成 `> 999`，徽标就变回椭圆。
 */
internal fun isRoundCountLabel(label: String): Boolean = label.length <= 2

/**
 * 圆形计数徽标：**1~2 位是正圆，`99+`（3 位）退化成胶囊**。
 *
 * ## 为什么不是「一律胶囊」
 *
 * 胶囊的宽度跟着字数走，单数字也会被撑成椭圆 —— 读起来是「一枚药丸」而不是「一个点」。
 * 正圆把 1~2 位钉成同一个直径：数字只换内容、不换形状；只有 `99+` 三个字符放不进圆，
 * 那时才退回胶囊（两端仍是全圆角，与圆同一条弧）。
 *
 * ## 数字按**墨迹**居中，不按行盒居中
 *
 * `Box(contentAlignment = Center)` 居中的是 `Text` 的**行盒**（ascent + descent + 字体留白），
 * 不是数字的墨迹。行盒上方要为汉字与声调留一截，数字的墨迹只占下半截 —— 于是「居中」之后
 * 数字仍然偏下（真机截图：11sp 的 `1` 落在 18dp 圆的底边）。偏多少完全取决于当前字体
 * （系统字体 / 霞鹜文楷 / 用户导入字体）与 `fontScale`，写死一个 `padding` 换一台机器就又歪了。
 * 所以这里在排版后取**字形轮廓的包围盒**（`getPathForRange`），把它挪到圆心：与字体无关。
 *
 * 偏移只改**摆放**（`Modifier.offset {}` 在布局阶段读），不重排文字，所以不会自激；
 * 取整到像素是为了让字形栅格化保持锐利。
 *
 * ## 文字必须按**自然尺寸**量，不能被徽标的小盒子夹住
 *
 * `Text` 默认继承 `LocalTextStyle` 的 `lineHeight`（Material3 的 `bodyLarge` = 24sp），
 * 行盒比 14~18dp 的徽标还高。行盒被父盒夹到徽标那么高之后，数字的**下半截落在布局盒之外，
 * 被裁掉**（真机：角标里的 `3` 缺了底弧、`2` 缺了底横，`1` 底是平的所以看不出来）。
 * 所以这里把 `lineHeight` 交回字体自己的度量，并让文字按自然尺寸量（`unbounded`），
 * 再由上面的墨迹偏移居中 —— 徽标的大小仍由 `size` 说了算，文字只是不再被它夹。
 *
 * ## 为什么是 `background(color, shape)` 而不是 `clip(shape) + background(color)`
 *
 * 徽标是**版式尺寸**，不跟 `fontScale` 长高（`LargeTextLayoutTest` 的口径）。大字体下
 * 数字可能比圆宽：`clip` 会把多出来的半个字切掉，`background(shape)` 只裁底色、字仍画得出来。
 *
 * 颜色由调用方从 `Primer` / `TintRole` 取，这里不碰色板、不写死色值。
 * **计数为 0 时不要调用** —— 0 不该画成徽标，显隐由调用方决定。
 */
@Composable
fun RoundCountBadge(
    count: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    fontSize: TextUnit = 10.sp,
) {
    val label = countBadgeLabel(count)
    val round = isRoundCountLabel(label)
    // 行盒中心 → 墨迹中心的偏移（像素）；排版后由 onTextLayout 填
    var inkShift by remember(label, fontSize) { mutableStateOf(IntOffset.Zero) }
    Box(
        modifier
            .then(if (round) Modifier.size(size) else Modifier.height(size).widthIn(min = size))
            .background(containerColor, if (round) CircleShape else RoundedCornerShape(percent = 50))
            .then(if (round) Modifier else Modifier.padding(horizontal = 4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            // 行高不继承 LocalTextStyle（24sp 的行盒比徽标高，夹住后数字下半截会被裁，见 KDoc）
            style = LocalTextStyle.current.copy(lineHeight = TextUnit.Unspecified),
            color = contentColor,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { result ->
                val ink = result.getPathForRange(0, label.length).getBounds()
                if (!ink.isEmpty) {
                    inkShift = IntOffset(
                        (result.size.width / 2f - (ink.left + ink.right) / 2f).roundToInt(),
                        (result.size.height / 2f - (ink.top + ink.bottom) / 2f).roundToInt(),
                    )
                }
            },
            modifier = Modifier
                // 按自然尺寸量、在徽标里居中（不把行盒夹到徽标高度）；墨迹偏移在它之后
                .wrapContentSize(Alignment.Center, unbounded = true)
                .offset { inkShift },
        )
    }
}
