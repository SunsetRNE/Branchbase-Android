package com.branchbase.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.theme.Primer
import com.branchbase.uikit.icons.BranchbaseIcons

/**
 * 热门面板的**保留状态与失败态**（versionCode 662 从 `:app` 的 `TrendingPanel.kt` 搬来）。
 *
 * 与 `TrendingRows.kt` 同一层：模型 / 解析 / 行卡之外，周期档位、按周期记住快照的状态机与失败行也住在这里；
 * 取数（`RustBridge.trending`）、日志与点击派发留在壳的 `TrendingPanel`。
 *
 * ## 为什么 [TrendingSince] 不带 `@StringRes`
 *
 * 模块不碰 `:app` 的 `R`：档位只出共享键 [BrowseTextKey]，壳经 `BrowseTextKey.res()` 映射成自己的资源
 * （与 `:ui-kit` 的 `MotionLevel` / `ThemeMode` 同一口径）。
 */

/** Trending 的统计周期（网页参数值 + 轨道上的文案键）。 */
enum class TrendingSince(val wire: String, val labelKey: BrowseTextKey) {
    DAILY("daily", BrowseTextKey.TRENDING_SINCE_DAILY),
    WEEKLY("weekly", BrowseTextKey.TRENDING_SINCE_WEEKLY),
    MONTHLY("monthly", BrowseTextKey.TRENDING_SINCE_MONTHLY),
}

fun TrendingSince.icon(): ImageVector = when (this) {
    TrendingSince.DAILY -> BranchbaseIcons.Filled.Schedule
    TrendingSince.WEEKLY -> BranchbaseIcons.Filled.Timeline
    TrendingSince.MONTHLY -> BranchbaseIcons.Filled.History
}

/** 快照保鲜期：Trending 变化很慢，15 分钟内不重复请求（每次请求是 ~550 KB 的 HTML）。 */
const val TRENDING_TTL_MS = 15L * 60 * 1000

/**
 * 热门列表的**保留状态**（Activity 作用域）。
 *
 * 与 `SearchViewModel` 同一个理由：点进某个仓库再返回时搜索页会被销毁重建，
 * 放 `remember` 里的话周期档位与已拿到的行全归零 —— 回来又要转一圈。
 *
 * 结果按周期各存一份快照；过期不主动清，等下次进这一档时再回源。
 */
class TrendingViewModel : ViewModel() {

    private data class Snapshot(val items: List<TrendingRepo>, val loadedAt: Long)

    var since by mutableStateOf(TrendingSince.DAILY)
        private set
    var items by mutableStateOf<List<TrendingRepo>>(emptyList())
        private set
    /** 首帧就是加载态：没有任何请求会把它置回 false 之前，页面不能先闪一帧空列表。 */
    var loading by mutableStateOf(true)
        private set
    var failed by mutableStateOf(false)
        private set

    private val snapshots = mutableMapOf<TrendingSince, Snapshot>()
    private var seq = 0

    /** 换周期。序号同时 +1：上一档还在飞的响应回来时不是最新序号，会被丢掉。 */
    fun select(next: TrendingSince) {
        if (next == since) return
        since = next
        seq += 1
    }

    /** 领一个请求序号（发起请求前调用）。 */
    fun nextSeq(): Int {
        seq += 1
        return seq
    }

    /** 这份响应还是不是最新的（不是就丢弃）。 */
    fun isCurrent(token: Int): Boolean = token == seq

    /** 当前周期有没有还没过期的快照；有过就直接用它，不再请求。 */
    fun fresh(now: Long): List<TrendingRepo>? =
        snapshots[since]?.takeIf { now - it.loadedAt < TRENDING_TTL_MS }?.items

    fun show(rows: List<TrendingRepo>) {
        items = rows
        loading = false
        failed = false
    }

    fun onStart() {
        loading = true
        failed = false
    }

    fun onLoaded(rows: List<TrendingRepo>, now: Long) {
        snapshots[since] = Snapshot(rows, now)
        show(rows)
    }

    fun onFailed() {
        loading = false
        failed = true
    }

    companion object {
        /** 显式工厂：不经反射拿无参构造。 */
        val Factory = viewModelFactory { initializer { TrendingViewModel() } }
    }
}

/**
 * 失败态：一行「警示图标 + 加载失败 + 重试」，整行可点（48dp 命中区）。
 *
 * 不显示引擎原文：它要么是网络错误的英文、要么是「网页结构变化」这类给排障看的话，
 * 原文进日志（壳的 `Logger.net`），界面上只留一句能行动的。
 */
@Composable
fun TrendingFailRow(onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onRetry)
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                BranchbaseIcons.Filled.Warning,
                contentDescription = null,
                tint = Primer.Red500,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                browseText(BrowseTextKey.ERROR_LOAD_FAILED),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextSecondary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                browseText(BrowseTextKey.ACTION_RETRY),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.Link,
            )
        }
    }
}
