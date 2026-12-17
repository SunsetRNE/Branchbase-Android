package com.branchbase.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.core.optNonNullString
import com.branchbase.theme.LanguageColors
import com.branchbase.theme.Primer
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.repository.formatCount
import org.json.JSONArray

/**
 * Trending 列表的**只读渲染**（搜索页空态用）：模型、解析、行卡。
 *
 * 与 `SearchRows.kt` 同一层：给一条数据就能画出来。取数与点击派发留在壳里，壳经「数据 + 回调」把行卡接回去；
 * 保留状态与失败行在同包的 `TrendingState.kt`（versionCode 662 起）。
 *
 * ## 行卡与搜索结果卡的关系
 *
 * 同一套容器与字阶（`cardSurface()`、卡距 3dp、内边距 h12·v8、标题 14sp、说明 11.5sp 限 1 行），
 * 区别只在元信息：搜索结果只有「语言 · N 星」一行，Trending 多出**这一周期涨了多少** ——
 * 它是这一页唯一值得单独占位的信息，所以放在标题行右侧（与标题同高最先被看到），
 * 累计星标 / 复刻退到第三行。
 */

/** Trending 页的一行（字段与引擎返回的 JSON 一一对应）。 */
data class TrendingRepo(
    val owner: String,
    val repo: String,
    val description: String,
    val language: String?,
    /** 累计星标。 */
    val stars: Long,
    /** 累计复刻。 */
    val forks: Long,
    /** 这一周期（日报 / 周报 / 月报）新增的星标数。 */
    val starsPeriod: Long,
)

/**
 * 引擎给的仓库数组 JSON → 模型。
 *
 * 认不出 owner / repo 的行直接丢掉（宁缺毋滥）；整体不是数组时回空列表 ——
 * 壳把空列表当失败处理，不会把它画成「今天没有热门仓库」。
 */
fun parseTrending(json: String): List<TrendingRepo> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val owner = o.optNonNullString("owner")
        val repo = o.optNonNullString("repo")
        if (owner.isBlank() || repo.isBlank()) return@mapNotNull null
        TrendingRepo(
            owner = owner,
            repo = repo,
            description = o.optNonNullString("description"),
            language = o.optNonNullString("language").takeIf { it.isNotBlank() },
            stars = o.optLong("stars"),
            forks = o.optLong("forks"),
            starsPeriod = o.optLong("stars_period"),
        )
    }
}.getOrDefault(emptyList())

/** 带千分位的整数（周期增量给精确值：`+1,689` 比 `+1.7k` 有信息量）。 */
private fun grouped(n: Long): String = "%,d".format(n)

/**
 * Trending 行卡：**浮层白面 + 语义图标牌 + 三行**（标题 / 说明 / 元信息）。
 *
 * 左端图标位与搜索结果卡一致（仓库类型牌）；右端同样留一枚 `›` 表示「点进去还有」。
 */
@Composable
fun TrendingCard(repo: TrendingRepo, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(typeIcon(SearchType.REPOS), searchTypeRole(SearchType.REPOS), size = 26.dp, corner = 7.dp, iconSize = 15.dp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${repo.owner}/${repo.repo}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    BranchbaseIcons.Filled.Star,
                    contentDescription = null,
                    tint = Primer.IconSecondary,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    "+${grouped(repo.starsPeriod)}",
                    fontSize = 11.sp,
                    color = Primer.TextSecondary,
                    maxLines = 1,
                )
            }
            if (repo.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    repo.description,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = Primer.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repo.language?.let { language ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(LanguageColors.of(language)))
                        Spacer(Modifier.width(4.dp))
                        Text(language, fontSize = 11.sp, color = Primer.TextTertiary, maxLines = 1)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        BranchbaseIcons.Filled.Star,
                        contentDescription = null,
                        tint = Primer.IconSecondary,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(formatCount(repo.stars), fontSize = 11.sp, color = Primer.TextTertiary, maxLines = 1)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        BranchbaseIcons.AutoMirrored.Filled.CallSplit,
                        contentDescription = null,
                        tint = Primer.IconSecondary,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(formatCount(repo.forks), fontSize = 11.sp, color = Primer.TextTertiary, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        Text("›", fontSize = 15.sp, color = Primer.TextTertiary)
    }
}
