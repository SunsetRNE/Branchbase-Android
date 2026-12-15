package com.branchbase.messages.model

/**
 * 折叠「同一仓库 + 同一工作流 + 同一分支 + 同一天」的**相邻** CI 通知（纯函数，钉子见
 * `NotificationCiFoldTest`）。
 *
 * ## 为什么必须折叠
 *
 * 真机上（就是主分支上的一个仓库）连着 8 条 `Build workflow run failed for main branch`：
 * 同仓库、同分支、同一天，标题逐字相同。逐条渲染就是一屏一模一样的行 —— 读不出「今天挂了几次」，
 * 也不像消息列表。这与动态页「最近 30 条里 28 条是 PushEvent」是同一个问题，口径照抄
 * 壳里个人主页的 `collapsePushes`。
 *
 * ## 边界（与 collapsePushes 逐条对齐）
 *
 * - **只在相邻条目之间折叠**：输入必须已按时间倒序排好（页面走它自己的排序），
 *   中间夹了别的通知就断开；
 * - **不跨天**（本地时区）：跨天合并会把「今天 3 次 + 昨天 5 次」写成 8 次，那是在编造事实；
 * - **工作流名与分支必须一致**：两者都从标题解析（[parseCheckSuiteTitle]）。解析不出来的
 *   （标题格式变了 / 不是工作流通知）**不参与折叠** —— 宁可多几行，也不要猜错把两次不同的运行并成一条；
 * - 组内保留**最新一次**（输入倒序 ⇒ 组内首条），它是这一组里唯一有定位价值的东西。
 *
 * 折叠后的代表行：`title` 换成汇总文案（`Build workflow 连续失败 · main`），`fold.count` 给出条数，
 * `fold.runs` 保留每一次的原始标题与时间 —— 展开后逐条可读，信息一条不丢。
 *
 * 它只服务于三种分组模式；平铺模式不折（见 [rowsForLayout]）。
 */
fun collapseCiRuns(list: List<Notification>): List<Notification> {
    val out = ArrayList<Notification>(list.size)
    list.forEach { n ->
        val last = out.lastOrNull()
        // ⚠️ 与上一条比较时**不能**重新解析 last.title：折叠行的标题已经被改写成汇总文案
        // （`Build workflow 连续失败 · main`），再解析必然失败 —— 那样任何一组都永远折不起来。
        // 工作流名与分支随 fold 一起存着，直接比它。
        val prev = last?.fold
        val hint = ciRunHint(n)
        if (last != null && prev != null && hint != null && sameRunGroup(last, prev, n, hint)) {
            val runs = prev.runs + NotifFoldRun(n.title, n.updatedAtMs)
            val ids = prev.ids + n.id
            out[out.lastIndex] = last.copy(
                fold = prev.copy(ids = ids, runs = runs),
                title = foldedCiTitle(prev.workflowName, prev.branch, ids.size),
            )
        } else {
            out += if (hint == null) {
                n
            } else {
                n.copy(
                    title = foldedCiTitle(hint.workflowName, hint.branch, 1),
                    fold = NotifFold(
                        ids = listOf(n.id),
                        workflowName = hint.workflowName,
                        branch = hint.branch,
                        runs = listOf(NotifFoldRun(n.title, n.updatedAtMs)),
                    ),
                )
            }
        }
    }
    return out
}

/**
 * 渲染行按显示模式收口（纯函数，钉子见 `NotificationCiFoldTest`）：
 *
 * - **平铺 = 完全平铺**：一条通知一行，不折、没有「×N / 连续失败 / 展开其余 N 次」。
 *   用户选了「每条通知独立展示」，列表里却还留着一张折起来的卡加一枚「收起」，那就不是平铺。
 * - 其余三种模式（按仓库分组 / 按主题合并 / 两级折叠）才折 —— 它们的卖点本来就是「把相关的收成一组」。
 *
 * 输入需已按时间倒序（[collapseCiRuns] 的前提）。平铺时原样返回，不复制、不改一个字段。
 */
fun rowsForLayout(list: List<Notification>, layout: NotifLayout): List<Notification> =
    if (layout == NotifLayout.FLAT) list else collapseCiRuns(list)

/**
 * 这一条能不能参与折叠：reason 必须是 `ci_activity`，且标题能解析出工作流名与分支。
 *
 * 解析不出来就返回 null —— 宁可多几行，也不要猜错把两次不同的运行并成一条。
 * `reason` 也要卡：任何理由都可能挂着工作流形态的标题（例如 `subscribed`），
 * 那些不是「CI 结果」，不该被折成「连续失败 N 次」。
 */
private fun ciRunHint(n: Notification): CheckSuiteHint? {
    if (n.reason != CI_ACTIVITY) return null
    return parseCheckSuiteTitle(n.title)
}

/** 相邻两条是否属于同一组折叠（同仓库 + 同类型 + 同工作流 + 同分支 + 同一天）。 */
private fun sameRunGroup(
    last: Notification,
    prev: NotifFold,
    n: Notification,
    hint: CheckSuiteHint,
): Boolean =
    last.subjectType == n.subjectType &&
        last.repoFullName == n.repoFullName &&
        prev.workflowName == hint.workflowName &&
        prev.branch == hint.branch &&
        sameDay(last.updatedAtMs, n.updatedAtMs)

/** CI 通知的 reason（GitHub 对「工作流跑完了」一律给这个）。 */
private const val CI_ACTIVITY = "ci_activity"

/** 折叠行的汇总标题（`Build workflow 连续失败 · main`）。 */
private fun foldedCiTitle(workflow: String, branch: String, count: Int): String =
    if (count > 1) "$workflow 连续失败 · $branch" else "$workflow · $branch"

/**
 * 是否同一天（本地时区）。
 *
 * 时间未知（[Notification.updatedAtMs] <= 0）时**一律判为不同天**：
 * `parseIsoMs` 解析失败返回 0，把一批「时间未知」的通知并成一组会凭空造出一个
 * 「今天连续失败 N 次」的结论 —— 与「不跨天」是同一条原则。
 */
private fun sameDay(aMs: Long, bMs: Long): Boolean {
    if (aMs <= 0L || bMs <= 0L) return false
    return localDay(aMs) == localDay(bMs)
}

/** 本地时区的「日」键（与 `collapsePushes` 的 `localDay` 同口径）。 */
private fun localDay(ms: Long): Long {
    val c = java.util.Calendar.getInstance()
    c.timeInMillis = ms
    return c.get(java.util.Calendar.YEAR) * 1000L + c.get(java.util.Calendar.DAY_OF_YEAR)
}
