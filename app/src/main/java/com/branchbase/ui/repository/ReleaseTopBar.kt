package com.branchbase.ui.repository

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.theme.CardShadowLevel
import java.util.Locale

/**
 * 发布页顶栏右端的**数量卡**（2026-12-23 用户裁决：「发布数量」显示挪到右上角，成为方块卡片）。
 *
 * 它原先是列表最上面那行「发布 · N」标题里的数字。挪进顶栏后，列表第一张卡直接落在顶栏下面，
 * 不再被一行只有两个字的标题占掉一屏的开头。
 *
 * 卡面与返回小卡、「新建发布」入口同一套（[FloatCardRowHeight] 32dp / [FloatCardShape] 9dp / Subtle 阴影），
 * 所以三枚卡在顶栏里是一排同形的方块。数字只占中间，**不写「发布」二字** —— 32dp 里放不下，
 * 顶栏这一行本身就是发布页。
 *
 * 数字是**已加载**的条数（每页 30 条，翻页后变大），不是仓库的发布总数 —— REST 列表接口不给总数。
 */
@Composable
fun ReleaseCountCard(count: Int) {
    Box(
        Modifier
            .defaultMinSize(minWidth = FloatCardRowHeight, minHeight = FloatCardRowHeight)
            .cardSurface(shape = FloatCardShape, level = CardShadowLevel.Subtle)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            compactReleaseCount(count),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.TextPrimary,
            maxLines = 1,
        )
    }
}

/**
 * 数量卡上的数字：上千条压成 `1.2k` / `12k`，卡面因此始终是 32dp 见方。
 *
 * 列表是一页页翻出来的，真要上千条得翻三十多页；那时候「1.2k」比把卡撑成一条长方形要合适。
 */
internal fun compactReleaseCount(n: Int): String = when {
    n < 1_000 -> "$n"
    n < 10_000 -> String.format(Locale.US, "%.1fk", n / 1_000.0)
    else -> "${n / 1_000}k"
}
