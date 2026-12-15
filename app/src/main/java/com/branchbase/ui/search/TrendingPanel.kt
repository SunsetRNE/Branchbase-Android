package com.branchbase.ui.search

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.branchbase.R
import com.branchbase.core.RustBridge
import com.branchbase.theme.Primer
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.uikit.TrackSegment
import com.branchbase.uikit.TrackSwitchCard
import com.branchbase.uikit.icons.BranchbaseIcons
import kotlinx.coroutines.launch

/**
 * 搜索页空态的「热门仓库」（**暂定位置**：用户 2026-12-15 决定先放这里）。
 *
 * ## 为什么在搜索页
 *
 * 热门本质是一条没有关键词的搜索：点进仓库走的就是搜索结果那条路，搜索页也已经有了
 * 「类型 / 排序 / 语言 / 筛选」这套骨架。没搜过时的那屏原来是居中一行「输入关键词搜索」，
 * 正好是「还不知道搜什么」时想看的东西。
 *
 * ## 数据从哪来
 *
 * GitHub 没有 Trending 接口（REST 的 OpenAPI 描述与 GraphQL schema 里都没有），这里解析
 * `github.com/trending` 网页（引擎侧 `api/trending.rs`）。页面结构一变就解析不出行 ——
 * 那种情况按**失败**处理（加载失败 + 重试），不画成「今天没有热门仓库」。
 *
 * ## 三态
 *
 * 加载 → 搜索页那套骨架屏；失败 → 一行「加载失败 · 重试」；就绪 → 行卡列表。
 * 切周期时先看这一档有没有没过期的快照，有就直接给，不吃网络。
 */

/** Trending 的统计周期（网页参数值 + 轨道上的文案）。 */
internal enum class TrendingSince(val wire: String, @param:StringRes val labelRes: Int) {
    DAILY("daily", R.string.trending_since_daily),
    WEEKLY("weekly", R.string.trending_since_weekly),
    MONTHLY("monthly", R.string.trending_since_monthly),
}

private fun TrendingSince.icon(): ImageVector = when (this) {
    TrendingSince.DAILY -> BranchbaseIcons.Filled.Schedule
    TrendingSince.WEEKLY -> BranchbaseIcons.Filled.Timeline
    TrendingSince.MONTHLY -> BranchbaseIcons.Filled.History
}

/** 快照保鲜期：Trending 变化很慢，15 分钟内不重复请求（每次请求是 ~550 KB 的 HTML）。 */
internal const val TRENDING_TTL_MS = 15L * 60 * 1000

/**
 * 热门列表的**保留状态**（Activity 作用域）。
 *
 * 与 [SearchViewModel] 同一个理由：点进某个仓库再返回时搜索页会被销毁重建，
 * 放 `remember` 里的话周期档位与已拿到的行全归零 —— 回来又要转一圈。
 *
 * 结果按周期各存一份快照；过期不主动清，等下次进这一档时再回源。
 */
internal class TrendingViewModel : ViewModel() {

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
 * 热门仓库面板：周期轨道 + 三态内容。
 *
 * @param host GitHub 主机（`github.com`）。
 * @param onOpenRepo 点行卡的落点（owner / repo），由壳决定怎么走导航。
 */
@Composable
internal fun TrendingPanel(
    host: String,
    onOpenRepo: (owner: String, repo: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: TrendingViewModel = viewModel(factory = TrendingViewModel.Factory)
    val scope = rememberCoroutineScope()

    fun load() {
        val token = vm.nextSeq()
        vm.onStart()
        scope.launch {
            val json = RustBridge.trending(host, vm.since.wire)
            // 回来时若不是最新一次（期间换了周期）：整份丢弃，连 loading 都不动
            if (!vm.isCurrent(token)) return@launch
            val rows = json?.takeIf { !it.startsWith("ERROR:") }?.let { parseTrending(it) }.orEmpty()
            Logger.net("trending ${vm.since.wire} → ${if (rows.isEmpty()) "失败" else "${rows.size} 条"}", "search")
            if (rows.isEmpty()) vm.onFailed() else vm.onLoaded(rows, System.currentTimeMillis())
        }
    }

    // 进面板 / 换周期：有新鲜快照直接给，没有才回源
    LaunchedEffect(vm.since) {
        val cached = vm.fresh(System.currentTimeMillis())
        if (cached != null) vm.show(cached) else load()
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) {
            TrackSwitchCard(
                segments = TrendingSince.entries.map { TrackSegment(stringResource(it.labelRes), it.icon()) },
                selectedIndex = vm.since.ordinal,
                onSelect = { vm.select(TrendingSince.entries[it]) },
            )
        }
        when {
            vm.loading -> SearchSkeleton()
            vm.failed -> TrendingFailRow(onRetry = { load() })
            else -> BranchbaseLazyColumn {
                items(vm.items, key = { "${it.owner}/${it.repo}" }) { repo ->
                    TrendingCard(repo) { onOpenRepo(repo.owner, repo.repo) }
                }
            }
        }
    }
}

/**
 * 失败态：一行「警示图标 + 加载失败 + 重试」，整行可点（48dp 命中区）。
 *
 * 不显示引擎原文：它要么是网络错误的英文、要么是「网页结构变化」这类给排障看的话，
 * 原文进日志（`Logger.net`），界面上只留一句能行动的。
 */
@Composable
private fun TrendingFailRow(onRetry: () -> Unit) {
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
                stringResource(R.string.error_load_failed),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextSecondary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.action_retry),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.Link,
            )
        }
    }
}
