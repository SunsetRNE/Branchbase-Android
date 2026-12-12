package com.branchbase.messages.model

import com.branchbase.messages.NotifOwnedKey
import com.branchbase.messages.NotifTextKey
import com.branchbase.messages.review.NotifPrMeta
import com.branchbase.messages.review.stageOf
import com.branchbase.messages.review.waitingOnMe

/**
 * 消息页「筛选与视图」抽屉里的六个维度（versionCode 513 / M6 从壳的 `NotificationPresentation.kt` 搬进来）。
 *
 * ## 为什么它们在模块里
 *
 * M3 的裁决是「带 `@StringRes` 的六个 UI 枚举留壳、M6 改 key 后再搬」：它们当时读壳的 `R`。
 * M6 把读法改成**文案 key**（[NotifOwnedKey] / [NotifTextKey]，不带资源 ID），枚举本身就不再依赖壳，
 * 于是连同 `NotifFilterStore`（筛选任务的持久化）与读它们的纯函数（[matchesFocus] / [matchesAnyFocus] /
 * [matchesList]）一起搬进模块。显示模式的**运行时**（`NotifLayoutRuntime`：两个入口共享的 `StateFlow` +
 * 壳的偏好落盘）仍留壳里，页面经参数收 `layout` / `onLayout`。
 *
 * ## 枚举按 `name` 落盘
 *
 * 筛选口径按账号存成 JSON（`state/NotifFilterStore.kt`），枚举写的是 `name`；后端 / 版本增删枚举时
 * 认不出的值回落到默认，而不是整份设置作废。**所以枚举名一个都不能改**（改了就是丢用户数据）。
 */

// ───────────────────────── 筛选 / 视图维度（右下角面板用） ─────────────────────────

/**
 * 分类（面板第一段）。
 *
 * 与改造前的「未读 / 全部」两格相比新增两类：
 * - [PARTICIPATING]：服务端 `participating=true`（我参与/被提及的会话），此前没有入口；
 * - [DONE]：本地归档（GitHub 没有 done 列表，官方 App 也是本地维护），
 *   让「处理完的消息」有一个可回看的去处，而不是从列表里凭空消失。
 */
enum class NotifCategory(val labelKey: NotifOwnedKey) {
    UNREAD(NotifOwnedKey.NOTIF_CATEGORY_UNREAD),
    ALL(NotifOwnedKey.NOTIF_CATEGORY_ALL),
    PARTICIPATING(NotifOwnedKey.NOTIF_CATEGORY_PARTICIPATING),
    DONE(NotifOwnedKey.NOTIF_CATEGORY_DONE),
}

/**
 * 「关注点」轴：这条通知**要我做什么**。
 *
 * 与 [NotifCategory]（状态：未读 / 全部 / 参与 / 已完成）**正交**：状态回答「这条还在不在收件箱里」，
 * 关注点回答「它是不是我现在要处理的那一类」。两者相乘才是「专精查看」——
 * 例如「未读 × 待我处理」就是真正的待办队列，「全部 × CI」就是构建看板。
 *
 * ⚠️ 轴只能到 6 个：抽屉里是一行方块标签，再多就会换行、把「分类」段撑到一屏之外。
 * 想加新的先问「它能不能由现有 6 个的组合表达」——例如「我参与的评论」= 参与 + 有人回复。
 */
enum class NotifFocus(val labelKey: NotifOwnedKey) {
    /**
     * **真正等我审批**的 PR（需要富化：`NotifReviewStage.waitingOnMe`）。
     *
     * 与 [ACTION] 的区别正是用户指出的那一点：`reason == review_requested` 只证明
     * 「GitHub 记过一次审查请求」，不代表现在还等我（可能已审 / 已合并 / 已关闭）。
     * 这一项**必须**有 [NotifPrMeta] 才判定；未核对时计数显示为空，而不是 0。
     */
    REVIEW(NotifOwnedKey.NOTIF_FOCUS_REVIEW),

    /** 等我动手：被 @ / 被指派 / 被请求审查（**不依赖富化**的近似口径）。 */
    ACTION(NotifOwnedKey.NOTIF_FOCUS_ACTION),

    /** 有人在本会话里说话（不含 CI 与状态变更）。 */
    REPLY(NotifOwnedKey.NOTIF_FOCUS_REPLY),

    /** 工作流 / 检查运行结果（折叠后一折一行）。 */
    CI(NotifOwnedKey.NOTIF_FOCUS_CI),

    /** 新版本发布。 */
    RELEASE(NotifOwnedKey.NOTIF_FOCUS_RELEASE),

    /** 安全告警 / 依赖漏洞。 */
    SECURITY(NotifOwnedKey.NOTIF_FOCUS_SECURITY),

    /**
     * 有未解决讨论（`reviewThreads` 里存在 `isResolved = false`）。
     *
     * 代价最高的一项（每 PR 一次 50 节点的 connection），所以**按需**：只有用户选中它之后才扫，
     * 且扫描结果 TTL 5 分钟。没扫到的行不匹配（未知 ≠ 没有），计数在扫完前不显示数字。
     */
    UNRESOLVED(NotifOwnedKey.NOTIF_FOCUS_UNRESOLVED),
}

/** 「待我处理」包含的 reason。与模块里原因表的 `highSignal` 同源，但这里是**可筛**的判据。 */
private val ACTION_REASONS = setOf("review_requested", "assign", "mention", "team_mention")

/**
 * 一条通知是否落在某个关注点里（纯函数，钉子见模块的 `NotificationFocusTest`）。
 *
 * 判据只读 [Notification.reason] / [Notification.subjectType] 两个原始字段 ——
 * 不引入新的网络字段，也不依赖解析期派生的图标/颜色，因此后端新增 reason 时
 * 最坏只是「不落进任何关注点」，不会把整条通知判错。
 */
fun matchesFocus(
    n: Notification,
    focus: NotifFocus,
    meta: NotifPrMeta? = null,
    /** 未解决讨论数；`null` = 还没扫过（不等于 0）。 */
    unresolvedThreads: Int? = null,
): Boolean = when (focus) {
    // 唯一需要富化的关注点：判据是「PR 现在还等我吗」，不是「reason 说了什么」
    NotifFocus.REVIEW -> stageOf(meta).waitingOnMe
    NotifFocus.UNRESOLVED -> (unresolvedThreads ?: 0) > 0
    NotifFocus.ACTION -> n.reason in ACTION_REASONS
    NotifFocus.REPLY -> n.reason == "comment"
    NotifFocus.CI -> n.reason == "ci_activity"
    NotifFocus.RELEASE -> n.subjectType == "Release"
    NotifFocus.SECURITY ->
        n.reason == "security_alert" ||
            n.subjectType == "RepositoryVulnerabilityAlert" ||
            n.subjectType == "RepositoryAdvisory"
}

/**
 * 空集合 = 不筛（沿用「未选即全部」的全局口径）。多选之间是**并集**。
 *
 * [meta] 只有 `REVIEW` 用得上：没传 / 没核对完时它不匹配任何行（**不会**退化成
 * 「reason 里带 review_requested 就算」——那就又变成近似口径，而这一项存在的意义就是不近似）。
 */
fun matchesAnyFocus(
    n: Notification,
    focus: Set<NotifFocus>,
    meta: NotifPrMeta? = null,
    unresolvedThreads: Int? = null,
): Boolean = focus.isEmpty() || focus.any { matchesFocus(n, it, meta, unresolvedThreads) }

/**
 * 顶栏「扩展常驻槽」上的**功能列表**：提前预设好的一套口径。
 *
 * 与抽屉里的参数是**两层**：列表判定 ∧ 分类 ∧ 参数 同时成立，列表不写任何抽屉状态。
 * 自带判定的几枚（[PR] / [SUBSCRIBED] / [REVIEW_PR]）只读 [Notification.reason] /
 * [Notification.subjectType] 两个原始字段，不依赖富化，后端新增 reason / 类型时最坏只是
 * 「不落进这个列表」；另一套数据源的几枚（[ASSIGNED_ISSUE] / [PAST_ISSUE] / [PAST_PR] /
 * [PAST_HISTORY_ISSUE]）不是判定，主列表整个换掉。
 */
enum class NotifList(val labelKey: NotifOwnedKey) {
    /** 全部 PR（不分 reason）。 */
    PR(NotifOwnedKey.NOTIF_LIST_PR),

    /** 订阅仓库产生的通知（没有直接参与）。 */
    SUBSCRIBED(NotifOwnedKey.NOTIF_LIST_SUBSCRIBED),

    /**
     * 被指派给我的、**还开着**的 Issue（搜索 `assignee:@me type:issue state:open`，见 [searchQuery]）。
     *
     * 它是**另一套数据源**（搜索），不是判定：505 起按收件箱里的 `reason == assign` ∧ `Issue` 判，
     * 528 改成搜索。通知只记「谁在什么时候指派过我」，**不等于**「现在有哪些议题指派给我」——
     * 自己指派给自己的不产生通知、thread 被标 done 之后收件箱里也没有、翻出已加载的那几页之后更没有，
     * 列表于是显示「没有」，而 GitHub 上明明挂着几条。指派的现状只存在于 issue 的 assignees 里，
     * 所以口径与首页「待处理」那一路（`assignee:@me state:open`）对齐。
     */
    ASSIGNED_ISSUE(NotifOwnedKey.NOTIF_LIST_ASSIGNED_ISSUE),

    /**
     * 过往 Issue：我参与过、已经**关闭或已合并**的 Issue / PR。
     *
     * 另一套数据源（搜索 `involves:@me is:closed`，见 [searchQuery]）：主列表换成搜索结果，
     * 抽屉的分类与参数不参与，所以 [matchesList] 对它恒真 —— 走普通管线的旁路（计数等）不会因此出错。
     *
     * 原来这一枚读的是**本地归档**（`NotifArchive`，只收我在本机点开 / 标记完成过的），新装机或
     * 换设备时必然是空的（空态「没有过往 Issue」），而 GitHub 上明明有一堆已经结束的事。
     * 远端口径与空态那句「标记完成的 Issue / PR 会收在这里」一致：结束 = `is:closed`（合并的 PR 也算）。
     */
    PAST_ISSUE(NotifOwnedKey.LABEL_PAST_ISSUES),

    /**
     * 待我审查的 PR：**收件箱里现在还等我审批**的 PR（`PullRequest` ∧ `waitingOnMe`）。
     *
     * 与抽屉里的关注点「待我审批」同一个判据，但它是轨道上的**预设列表**（第 0 条轴），
     * 不写任何抽屉状态。判据依赖评审富化（[NotifPrMeta]）：没核对到的行**不匹配**，
     * 列表因此在核对完成前是空的 —— 页面据此显示「正在核对」，不许把它显示成「没有」（见 [needsPrMeta]）。
     */
    REVIEW_PR(NotifOwnedKey.NOTIF_LIST_REVIEW_PR),

    /**
     * 过往 PR：我参与过、已经**关闭或已合并**的 PR。
     *
     * 另一套数据源（搜索 `involves:@me type:pr is:closed`，见 [searchQuery]）：主列表换成搜索结果，
     * 抽屉的分类与参数不参与，所以 [matchesList] 对它恒真 —— 走普通管线的旁路（计数等）不会因此出错。
     */
    PAST_PR(NotifOwnedKey.NOTIF_LIST_PAST_PR),

    /**
     * 过往历史 Issue：我参与过的 Issue（创建 / 被指派 / 被提及 / **我评论过的**都算）。
     *
     * 与 [PAST_ISSUE] 的区别：那一枚只看**已经结束**的（`is:closed`，含 PR），这一枚是 GitHub 上的
     * 全部 Issue 历史（搜索 `involves:@me type:issue`，见 [searchQuery]），不设状态限定 —— 开着与关着的都在。
     */
    PAST_HISTORY_ISSUE(NotifOwnedKey.NOTIF_LIST_PAST_HISTORY_ISSUE),
}

/** 轨道列表的**数据源**（页面据此决定主列表画什么）。 */
enum class NotifListSource {
    /** 收件箱：自带判定，走普通管线（列表判定 ∧ 分类 ∧ 参数）。 */
    INBOX,

    /**
     * 本地归档（`NotifArchive`）：处理过的 Issue / PR，行上可「恢复未读」。
     *
     * **现在没有列表映射到它**（「过往 Issue」已改走 [SEARCH]）；页面那一路管线原样留着，
     * 要退回本地归档只需把 [NotifList.PAST_ISSUE] 的 [source] 改回这一枚。
     */
    ARCHIVE,

    /** 搜索（`GET /search/issues`）：按 [searchQuery] 取一页，行上只有「打开」。 */
    SEARCH,
}

/** 这一枚列表的数据源。 */
val NotifList.source: NotifListSource
    get() = when (this) {
        NotifList.PR, NotifList.SUBSCRIBED, NotifList.REVIEW_PR -> NotifListSource.INBOX
        NotifList.PAST_ISSUE, NotifList.ASSIGNED_ISSUE, NotifList.PAST_PR, NotifList.PAST_HISTORY_ISSUE -> NotifListSource.SEARCH
    }

/**
 * 搜索源列表的查询串（**唯一真源**：缓存键也从它拼）；非搜索源为 `null`。
 *
 * `involves:@me` = 我创建的 ∪ 被指派给我的 ∪ 被提及的 ∪ 我评论过的；`is:closed` 把范围收到
 * 「已经结束的」—— 这才是「过往」。`assignee:@me` 只看**现在还指派给我**的，`state:open` 去掉已关闭的。
 * 搜索端口不带排序参数，结果按 `updated_at` 倒序在客户端排（见 `parseSearchItems`）。
 */
val NotifList.searchQuery: String?
    get() = when (this) {
        NotifList.PAST_ISSUE -> "involves:@me is:closed"
        NotifList.ASSIGNED_ISSUE -> "assignee:@me type:issue state:open"
        NotifList.PAST_PR -> "involves:@me type:pr is:closed"
        NotifList.PAST_HISTORY_ISSUE -> "involves:@me type:issue"
        else -> null
    }

/**
 * 这个列表的判定是否**依赖评审富化**（[NotifPrMeta]）。
 *
 * 依赖它的轴不能反过来决定「去富化谁」：否则「没核对 → 不匹配 → 不可见 → 不去核对」会死锁
 * （列表永远空）。页面用它在**富化的底**里跳过这一条轴，见 `NotificationScreen` 的 `matchesEnrichBase`。
 */
val NotifList.needsPrMeta: Boolean get() = this == NotifList.REVIEW_PR

/** 这个关注点的判定是否依赖富化 / 扫描结果（[NotifFocus.REVIEW] / [NotifFocus.UNRESOLVED]）。同 [needsPrMeta] 的用途。 */
val NotifFocus.needsPrMeta: Boolean
    get() = this == NotifFocus.REVIEW || this == NotifFocus.UNRESOLVED

/**
 * 一条通知是否落在某个功能列表里（纯函数，钉子见模块的 `NotificationListTest`）。`null` = 没有应用列表。
 *
 * @param meta 评审富化结果：只有 [NotifList.REVIEW_PR] 用得上；没传 / 没核对到时它不匹配任何行
 *   （**不**退化成「reason 里带 `review_requested` 就算」—— 那一项存在的意义就是不近似）。
 */
fun matchesList(n: Notification, list: NotifList?, meta: NotifPrMeta? = null): Boolean = when (list) {
    null -> true
    NotifList.PR -> n.subjectType == "PullRequest"
    NotifList.SUBSCRIBED -> n.reason == "subscribed"
    NotifList.REVIEW_PR -> n.subjectType == "PullRequest" && stageOf(meta).waitingOnMe
    // 另一套数据源，见 [NotifList.ASSIGNED_ISSUE] / [NotifList.PAST_ISSUE] / [NotifList.PAST_PR] / [NotifList.PAST_HISTORY_ISSUE]
    NotifList.ASSIGNED_ISSUE, NotifList.PAST_ISSUE, NotifList.PAST_PR, NotifList.PAST_HISTORY_ISSUE -> true
}

/** 时间范围（客户端过滤，基于 `updated_at`）。 */
enum class NotifRange(val labelKey: NotifOwnedKey, val maxAgeMs: Long?) {
    TODAY(NotifOwnedKey.NOTIF_RANGE_TODAY, 24 * 60 * 60 * 1000L),
    THREE_DAYS(NotifOwnedKey.NOTIF_RANGE_THREE_DAYS, 3 * 24 * 60 * 60 * 1000L),
    WEEK(NotifOwnedKey.NOTIF_RANGE_WEEK, 7 * 24 * 60 * 60 * 1000L),
    ALL(NotifOwnedKey.NOTIF_RANGE_ALL, null),
}

/** 排序。 */
enum class NotifSort(val labelKey: NotifOwnedKey) {
    NEWEST(NotifOwnedKey.NOTIF_SORT_NEWEST),
    OLDEST(NotifOwnedKey.NOTIF_SORT_OLDEST),
    UNREAD_FIRST(NotifOwnedKey.NOTIF_SORT_UNREAD_FIRST),

    /**
     * 等我审批优先（需要 [NotifPrMeta]）。
     *
     * 没有富化结果的行**排在后面**而不是被藏起来：未核对 ≠ 不需要处理。
     * 组内仍按时间倒序（同一天里先看新的）。
     */
    REVIEW_FIRST(NotifOwnedKey.NOTIF_SORT_REVIEW_FIRST),
}

/**
 * 通知列表显示模式：平铺 / 按仓库分组 / 按 thread 合并 / 两级折叠。
 *
 * 两条文案都是**共享键**：设置 → 通知那个入口（壳）也在渲染同一句。
 */
enum class NotifLayout(val labelKey: NotifTextKey, val descKey: NotifTextKey) {
    FLAT(NotifTextKey.NOTIF_LAYOUT_FLAT, NotifTextKey.NOTIF_LAYOUT_FLAT_DESC),
    GROUP_BY_REPO(NotifTextKey.NOTIF_LAYOUT_GROUP_BY_REPO, NotifTextKey.NOTIF_LAYOUT_GROUP_BY_REPO_DESC),
    MERGE_BY_THREAD(NotifTextKey.NOTIF_LAYOUT_MERGE_BY_THREAD, NotifTextKey.NOTIF_LAYOUT_MERGE_BY_THREAD_DESC),
    TWO_LEVEL(NotifTextKey.NOTIF_LAYOUT_TWO_LEVEL, NotifTextKey.NOTIF_LAYOUT_TWO_LEVEL_DESC),
}
