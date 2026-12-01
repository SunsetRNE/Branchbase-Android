package com.branchbase.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.CardShadowLevel

/**
 * 抽屉里的一行：**高密度浮层卡**（10dp 圆角 / 2dp 阴影 / 3dp 卡距）+ 图标牌 + 名称 + ✓。
 *
 * 尺寸照搜索页的 `OptionRow`（h10·v7、13sp、22dp 牌）：同屏 6~7 行，
 * 旧面板那种「标题 + 说明 + 40dp 单选卡」一屏只放得下 3 行半。
 *
 * 从 `notification/NotificationPanel.kt` 提出来成为共用组件（消息页「筛选与视图」抽屉与
 * 日志页「筛选」抽屉同构）—— 两页的抽屉行不再各写一份尺寸与选中态。
 */
@Composable
internal fun DrawerOptionRow(
    label: String,
    secondary: String?,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Primer.Blue500 else Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (secondary != null) {
                Text(
                    secondary,
                    fontSize = 11.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (count != null) {
            Text(
                if (count > 99) "99+" else "$count",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Primer.Blue500 else Primer.TextTertiary,
            )
            Spacer(Modifier.width(6.dp))
        }
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = Primer.Blue500,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
