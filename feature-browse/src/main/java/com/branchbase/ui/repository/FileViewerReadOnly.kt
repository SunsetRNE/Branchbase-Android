package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer

/**
 * 文件查看器的**结果条**（versionCode 461 / B6e 搬进模块；740 起模块里只剩这一块）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给数据就能画出来」的结果条 [FeedbackBar]。原先同住这里的只读正文、行号锚点解析与
 * 文件页的壳（返回卡片 + 文件名卡片 + 「编辑」）在 740 拆掉了：用户裁决文件页打开即编辑、
 * 返回改成预测性返回手势、文件名放副栏 —— 只读的查看态整块下线，那三块没有人再调。
 *
 * 留在壳里的是整页本体 —— 取数与缓存、编辑面、草稿与防抖落盘、敏感扫描、三条提交路、
 * 决策页、提交模式弹窗与返回守卫（规格 §1.4：这一页是「只读写混装」，只能函数级拆）。
 */

/**
 * 文件页的结果条：一次性动作的结果（成功 / 失败 / 中性说明）。
 *
 * 语气**由产生方给出的 `ok` 决定**，不按文案猜 —— 文案切成英文后 `contains("失败")` 永不成立，
 * 成功会被画成红色。点一下即收起；停留时长与自动收起由壳控制（它持有那条状态）。
 */
@Composable
fun FeedbackBar(
    text: String,
    ok: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().clickable(onClick = onDismiss),
        color = Primer.Gray900,
        shape = RoundedCornerShape(10.dp),
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(if (ok) Primer.Green500 else Primer.Red500, RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text,
                fontSize = 12.5.sp,
                // 同 `NotificationScreen` 的浮层：底是强调底，字必须成对反色。
                color = Primer.OnEmphasis,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
