package com.branchbase.ui.repository

import org.json.JSONArray
import org.json.JSONObject

/**
 * 列表分页的**共用骨架**（仓库列表 / 工作流 / PR 详情等「30 条硬顶」的页面）。
 *
 * ## 为什么要有这一层
 *
 * 改造前全仓有 12+ 个列表页只拉**第一页**：GitHub 的 REST 列表接口默认 `per_page=30`，
 * 不显式带 `page` 就永远只看得到前 30 条。界面没有任何「还有更多」的提示，
 * 用户只能得出一个错误结论 —— 「这个仓库只有 30 个 issue」。
 *
 * 分页这件事本身很简单（拼 URL、追加、判到底），但**每一处都容易写错**：
 * - 把 `page` 拼进 `q`（搜索）或拼成 `?page=2&` 覆盖已有参数；
 * - 用「解析后的条数」判到底：Issues 接口会混进 PR、上层会过滤，一页全被过滤掉时
 *   会被误判成「没有更多」（这正是「Issues 被 PR 占满首屏 0 议题」的另一面）；
 * - 追加时不去重：GitHub 分页在数据变动时会跨页重复同一项。
 *
 * 所以这里把三件事抽成**纯函数**（可 JVM 单测），UI 只负责画一个页脚。
 *
 * ## 归属（versionCode 458 / B6b）
 *
 * 本文件在 B5b（455）时留在 `:app`（当时 PR / 提交详情的取数整条留在壳里），B6b 随列表页的
 * 行卡一起搬进 `:feature-browse`：它只依赖 `org.json`，对壳零耦合。四个纯函数与
 * [LIST_PAGE_SIZE] 因此由 `internal` 转 **public**（壳里 6 个列表页与详情页都在用），
 * `ListPagingTest` 随代码搬进模块的 `src/test`。壳里那份同名文件已删（同包同名会生成重复的
 * facade 类）；页脚 `ListPagingFooter` 早在 B5b 就在模块里。
 */

/** GitHub REST 列表的默认页大小；拼 `page` 时必须与首屏一致，否则翻页会跳条。 */
const val LIST_PAGE_SIZE = 30

/**
 * 在已有 path 上追加 `per_page` / `page`。
 *
 * 必须同时带 `per_page`：只带 `page` 时服务端按它自己的默认页大小切页，
 * 首屏（我们按 30 拼/解析）与第 2 页的边界就对不上，会漏条或重复。
 * 已有 `?` 时用 `&`，没有时用 `?` —— 直接拼 `&` 会得到 `.../issues&page=2`（404）。
 */
fun pagedPath(base: String, page: Int, perPage: Int = LIST_PAGE_SIZE): String {
    require(page >= 1) { "page must be >= 1" }
    require(perPage >= 1) { "perPage must be >= 1" }
    val sep = if (base.contains('?')) '&' else '?'
    return "$base${sep}per_page=$perPage&page=$page"
}

/**
 * 一页响应里的**原始条数**（不是过滤后的条数）。
 *
 * 两种形状都要认：数组（`/issues`、`/pulls`、`/commits`、`/releases`、`/reviews`）
 * 与对象包着数组（`{items|workflow_runs|workflows|jobs|artifacts: [...]}`）。
 *
 * 为什么不能用解析后的条数判到底：`/issues` 会同时返回 issue 与 PR，上层 `parseIssues`
 * 会过滤掉 PR。一页 30 条恰好全是 PR 时解析结果是 0 —— 若据此收掉「加载更多」，
 * 用户就永远看不到第 31 条之后真正的 issue。判断「还有没有下一页」只能看**服务端给了多少条**。
 */
fun pageItemCount(json: String?): Int {
    if (json.isNullOrBlank() || json.startsWith("ERROR:")) return 0
    return runCatching {
        val trimmed = json.trimStart()
        if (trimmed.startsWith("[")) {
            JSONArray(trimmed).length()
        } else {
            val o = JSONObject(trimmed)
            PAGE_ARRAY_KEYS.firstNotNullOfOrNull { key ->
                if (o.isNull(key)) null else o.optJSONArray(key)
            }?.length() ?: 0
        }
    }.getOrDefault(0)
}

/** 一页响应里可能承载列表的键（顺序即优先级）。 */
private val PAGE_ARRAY_KEYS = listOf("items", "workflow_runs", "workflows", "jobs", "artifacts")

/**
 * 「这一页是满的」⇒ 可能还有下一页。
 *
 * 满页不等于一定有下一页（最后一页恰好整除时也会满），所以只作为**继续加载的许可**，
 * 真正的「到底」在下一页返回 0 条新增时收掉 —— 这与搜索页的分页口径一致。
 */
fun pageMayHaveNext(rawCount: Int, perPage: Int = LIST_PAGE_SIZE): Boolean = rawCount >= perPage

/**
 * 追加一页并按 [key] 去重（保留先出现的顺序）。
 *
 * 去重是必须的：GitHub 的列表分页在数据变动时会出现**同一项跨页重复**
 * （按 `updated` / `stars` 排序时尤其常见），不去重会让列表里冒出重复卡片。
 * 用定位键（issue number / sha / release id）而不是标题，避免误伤同名项。
 */
fun <T> appendUnique(existing: List<T>, incoming: List<T>, key: (T) -> Any): List<T> {
    if (incoming.isEmpty()) return existing
    val seen = existing.mapTo(HashSet()) { key(it) }
    val merged = existing.toMutableList()
    incoming.forEach { item ->
        if (seen.add(key(item))) merged += item
    }
    return merged
}
