package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.ui.theme.Primer

/**
 * 列表底部的分页页脚（四种状态：已到底 / 可加载 / 加载中 / 失败可重试）—— versionCode 455 / B5b。
 *
 * 失败**不清空已有结果**：只在页脚这一行说明「这一页没拉到」并给重试。
 * 列表页整屏变错误态是翻页最坏的交互 —— 用户本来已经看到内容，一次网络抖动就把它们全抹掉，
 * 还会误以为数据没了（这正是 issue #2 P1-7 的形态）。
 *
 * ## 归属：页脚与分页纯函数现在都在模块
 *
 * PR 详情的文件变更 / 评论两段分页都要画这个页脚，而页脚是**纯渲染**（给状态就画），
 * 所以它随 PR 详情一起搬进 `:feature-browse`，`internal` → **public**，
 * `:app` 其余 6 个列表页的调用点一行未改（包名不变、签名不变）。
 *
 * B5b 当时把 `ListPaging.kt` 的四个纯函数（`pagedPath` / `pageItemCount` / `pageMayHaveNext` /
 * `appendUnique`）留在 `:app`（B5b 的取数整条留在壳里，不为了「以后可能用」提前公开，规格 §6）。
 * **B6b（versionCode 458）起那份文件整份搬进模块** —— 它只依赖 `org.json`、对壳零耦合，
 * 规格 §1.2 也把它整个列在只读文件清单里；四个纯函数与 `LIST_PAGE_SIZE` 因此转 public，
 * `ListPagingTest` 随代码搬进模块的 `src/test`。
 *
 * ## 文案
 *
 * 5 个 key 走 [browseText]：4 个是共享键（`:app` 的 6 个列表页也在用同一句，字符串仍在 `:app` 的 `res`，
 * 由壳映射）；「已加载全部」是独占键，B5c（versionCode 456）起字符串搬进模块的 `res`、模块读自己的 `R`。
 */
@Composable
fun ListPagingFooter(
    shown: Int,
    hasMore: Boolean,
    loadingMore: Boolean,
    error: String?,
    onLoadMore: () -> Unit,
) {
    if (shown <= 0 && error == null && !loadingMore) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (error != null) {
            Text(
                browseText(BrowseTextKey.LIST_LOAD_MORE_FAILED, error),
                fontSize = 11.5.sp,
                color = Primer.Red500,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                browseText(BrowseTextKey.ACTION_RETRY),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.Link,
                modifier = Modifier.clickable { onLoadMore() },
            )
            return@Column
        }
        if (loadingMore) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    color = Primer.Blue500,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(browseText(BrowseTextKey.STATE_LOADING), fontSize = 11.5.sp, color = Primer.TextTertiary)
            }
            return@Column
        }
        if (hasMore) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clickable { onLoadMore() }
                    .background(Primer.Gray100)
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    browseText(BrowseTextKey.ACTION_LOAD_MORE),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Link,
                )
            }
        } else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    browseText(BrowseOwnedKey.LABEL_LIST_ALL_LOADED, shown),
                    fontSize = 11.sp,
                    color = Primer.TextTertiary,
                )
            }
        }
    }
}
