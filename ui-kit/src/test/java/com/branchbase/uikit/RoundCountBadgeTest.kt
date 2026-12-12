package com.branchbase.uikit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 圆形计数徽标的两条规则（纯函数部分）。
 *
 * 形状与字数是**肉眼才看得见**的东西：徽标从胶囊改成圆之后，最容易被改回去的方式是
 * 「有人把 `> 99` 放宽成 `> 999`」或「有人觉得 `99+` 也该是圆」—— 两种都不报错，
 * 只是屏幕上多出一枚椭圆。所以把这两条钉成可单测的纯函数。
 */
class RoundCountBadgeTest {

    @Test
    fun `三位数起收成 99+`() {
        assertEquals("1", countBadgeLabel(1))
        assertEquals("9", countBadgeLabel(9))
        assertEquals("12", countBadgeLabel(12))
        assertEquals("99", countBadgeLabel(99))
        assertEquals("99+", countBadgeLabel(100))
        assertEquals("99+", countBadgeLabel(1234))
    }

    @Test
    fun `1 到 2 位是正圆_99+ 退化成胶囊`() {
        assertTrue("个位数是圆", isRoundCountLabel(countBadgeLabel(1)))
        assertTrue("两位数是圆", isRoundCountLabel(countBadgeLabel(42)))
        assertTrue("99 仍是圆", isRoundCountLabel(countBadgeLabel(99)))
        assertFalse("99+ 放不进圆，只能是胶囊", isRoundCountLabel(countBadgeLabel(100)))
    }

    @Test
    fun `零不参与形状判定_由调用方决定显隐`() {
        // 0 画成徽标是噪声（角标写「0」）；这里只保证它不会把形状规则带偏。
        assertEquals("0", countBadgeLabel(0))
        assertTrue(isRoundCountLabel(countBadgeLabel(0)))
    }

    @Test
    fun `数字按墨迹居中_不是按行盒居中`() {
        // 真机截图：只靠 Box(contentAlignment = Center) 时，11sp 的 `1` 落在 18dp 圆的底边 ——
        // 行盒上方要为汉字与声调留一截，数字墨迹只占下半截。偏多少取决于当前字体与 fontScale，
        // 所以必须取字形轮廓的包围盒来算偏移，写死 padding 换一台机器就又歪了。
        val src = java.io.File("src/main/java/com/branchbase/uikit/RoundCountBadge.kt").readText()
        assertTrue("必须取字形轮廓的包围盒（getPathForRange）", src.contains("getPathForRange("))
        assertTrue(
            "墨迹偏移只改摆放（offset 的 lambda 版本：布局阶段读，不重排文字、不自激）",
            src.contains(".offset { inkShift }"),
        )
    }

    @Test
    fun `文字按自然尺寸量_不被徽标的小盒子夹住`() {
        // 真机：角标里的 `3` 缺了底弧、`2` 缺了底横 —— Text 继承 LocalTextStyle 的 lineHeight（24sp），
        // 行盒比 14dp 的徽标高，被父盒夹住后数字下半截落在布局盒之外被裁掉。
        val src = java.io.File("src/main/java/com/branchbase/uikit/RoundCountBadge.kt").readText()
        assertTrue("行高不许继承 LocalTextStyle（24sp 的行盒比徽标还高）", src.contains("lineHeight = TextUnit.Unspecified"))
        assertTrue(
            "文字必须按自然尺寸量（unbounded），不能被徽标高度夹住",
            src.contains("wrapContentSize(") && src.contains("unbounded = true"),
        )
    }
}
