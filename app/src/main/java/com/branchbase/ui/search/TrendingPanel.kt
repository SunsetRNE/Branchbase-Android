package com.branchbase.ui.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.branchbase.browse.res
import com.branchbase.core.RustBridge
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.uikit.TrackSegment
import com.branchbase.uikit.TrackSwitchCard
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
 *
 * ## 这里只剩取数容器（versionCode 662 起）
 *
 * 模型 / 解析 / 行卡（`TrendingRows.kt`）与保留状态 / 周期档位 / 失败行（`TrendingState.kt`）都在
 * `:feature-browse`；本文件只负责发请求、记日志、按三态把它们接起来。
 */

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
                segments = TrendingSince.entries.map { TrackSegment(stringResource(it.labelKey.res()), it.icon()) },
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
