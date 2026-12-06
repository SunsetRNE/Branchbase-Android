package com.branchbase.ui.home

import com.branchbase.ui.search.SearchType

/**
 * 「待我审查」这一行的搜索入口：**PR** 列表。
 *
 * ## 查询串里为什么不写 `type:`
 *
 * `buildSearchQuery` 会按 [SearchType] 追加类型限定符（`PULLS` → `type:pr`、`ISSUES` → `type:issue`）。
 * 475 之前这里传的是 `SearchType.ISSUES`、串里又自带 `type:pr`，生效串成了
 * `review-requested:@me state:open type:pr type:issue`；GitHub 取**最后一个** `type:` 限定符
 * （475 真机实测：议题类型下搜 `repo:… type:pr` 仍返回 issue），于是点「待我审查」拿到的是 issue。
 * 现在串里不写类型、类型交给 [SearchType.PULLS] 追加，生效串只有一个 `type:pr`。
 *
 * 计数那一路（`RustBridge.searchIssues`）不受影响：它直接把整串当查询词，没有追加。
 */
internal fun reviewSearchEntry(): Pair<String, SearchType> =
    "review-requested:@me state:open" to SearchType.PULLS

/** 「分配给我」这一行的搜索入口：issue 列表（`type:issue` 由 [SearchType.ISSUES] 追加）。 */
internal fun assignedSearchEntry(): Pair<String, SearchType> =
    "assignee:@me state:open" to SearchType.ISSUES

/** 首页两栏列表（常用仓库 / 最近活动）的四态。 */
internal enum class HomeListState { Loading, Failed, Empty, Ready }

/**
 * 列表四态的判定：加载中 / 失败 / 空 / 就绪。
 *
 * ## 为什么「失败」要单独一态
 *
 * 475 之前只有「加载中 → 否则看 `isEmpty()`」：取数失败时 `finally` 把加载标记置 false，
 * 列表又是空的，于是落进空态，断网的首页会同时说「网络似乎不通」和「暂无最近活动」——
 * 两句话里有一句是假的。骨架只修好了首帧那一下（假空态 0.94 s），失败与空仍然同帧。
 *
 * 「失败但手里有数据」（缓存直出后回源失败、或手动刷新失败）算就绪：旧数据比一句「取不到」有用，
 * 用户也没有丢掉任何东西。
 */
internal fun homeListStateOf(loading: Boolean, failed: Boolean, hasData: Boolean): HomeListState = when {
    loading -> HomeListState.Loading
    failed && !hasData -> HomeListState.Failed
    hasData -> HomeListState.Ready
    else -> HomeListState.Empty
}
