package com.branchbase.ui.repository

/**
 * Git 工作台（气泡面板）的**日志锚点 tag**。
 *
 * 与 `Logging.kt` 的 `LOG_ANCHORS` 表是一份契约的两端：这里写字面量、那边写解释，
 * `LogAnchorsTest` 保证表里的每个 tag 都真的在源码里用过。抽成常量是为了**不写错** ——
 * tag 写歪一个字母日志照样打，但照表 grep 的人一条都搜不到。
 */
internal const val GIT_WORKBENCH_LOG_TAG = "Git工作台"

/**
 * Git 工作台（贴底抽屉）的**两态**（2026-11-29 定版，`git-mode-design.md` §3.1 / D-s）。
 *
 * ```
 * Collapsed（贴底胶囊）──点胶囊──► Expanded(分段) ──点空白 / 返回──► Collapsed
 * ```
 *
 * ## 为什么从三档收到两态
 *
 * 原来的中间档是「动作列表」：一张菜单，打开面板先看菜单、再点「工作区」才是内容 ——
 * 那是一次没有收益的跳。现在动作分三处落：提交模式进头部徽标、工作区成默认分段、
 * 其余进底部 4 枚动作条，于是中间档没有存在的理由。
 *
 * 仍是**一个 sealed 状态**（不是两个 Boolean）：`full`（半屏 / 全屏）是抽屉自己的手势态，
 * 不进这里 —— 它不影响返回键，也不该被宿主读到。
 */
sealed interface GitPanelStage {

    /** 只有贴底胶囊（分支 · 改动数）。 */
    data object Collapsed : GitPanelStage

    /** 抽屉展开在某一档（默认「工作区」）。 */
    data class Expanded(val kind: GitPanelKind = GitPanelKind.Workspace) : GitPanelStage
}

/**
 * 工作台视图的种类。
 *
 * **`available = false` 的档不装死也不装活**：标签上标「待接入」，点进去是一句如实的说明
 * （`GitPanelViewPlaceholder`）—— 既不放一个点了没反应的入口，也不假装它已经能用。
 */
enum class GitPanelKind(
    /**
     * 这一档是否已落地。
     *
     * 阶段 0 → 工作区；阶段 1 → 提交图；阶段 2 → 引用树；阶段 4 → 文件历史
     * （[`git-mode-design.md`](../../../../../../docs/specs/git-mode-design.md) §8）。
     * 用枚举而不是「按阶段删代码」：列表与测试都能跟着它走，落地时只改这一处。
     *
     * **落地了必须同步改这里**：阶段 1 把「提交图」渲染接上了，却漏了把 `available` 从
     * `false` 翻成 `true` —— 于是标签条上一直标着「待接入」，点进去却是一张能用的图
     * （自相矛盾，且没有任何测试拦得住，因为钉子钉的正是那个错值）。
     */
    val available: Boolean,
) {
    Workspace(available = true),
    Graph(available = true),
    Refs(available = true),
    FileHistory(available = true),
}

/**
 * 层级：收起 0 / 展开 1。
 *
 * 供**返回键**与**方向判定**共用：两处各写一遍的话，方向写反只会表现成
 * 「动画照播但方向不对」，很难查。
 */
internal fun panelDepth(stage: GitPanelStage): Int = when (stage) {
    GitPanelStage.Collapsed -> 0
    is GitPanelStage.Expanded -> 1
}

/** 返回：展开 → 收起；已在收起时原地不动（返回键不该把抽屉弹开）。 */
internal fun panelBack(stage: GitPanelStage): GitPanelStage = when (stage) {
    GitPanelStage.Collapsed -> GitPanelStage.Collapsed
    is GitPanelStage.Expanded -> GitPanelStage.Collapsed
}

/**
 * 方向：`+1` 展开 / `-1` 收起 / `0` 同级（两段之间切换）。
 *
 * 与页面级的 `pageDirection` 同一语义，但**不共用函数**：页面层级是 `PageLevel.depth`，
 * 抽屉层级是这两态 —— 硬凑成一个函数只会让两边都难改。
 */
internal fun panelDirection(from: GitPanelStage, to: GitPanelStage): Int {
    val delta = panelDepth(to) - panelDepth(from)
    return when {
        delta > 0 -> 1
        delta < 0 -> -1
        else -> 0
    }
}

/**
 * 档位的**日志名**（稳定、与界面语言无关）。
 *
 * 标签条上那套中文名会跟着界面语言变（英文模式下是 Working tree / Commit graph…），
 * 而日志的约定是「固定中文 + 可 grep」—— 拿 label 当日志名的话，同一件事在两种语言下
 * 会变成两条不同的检索词。所以日志走枚举名：`Collapsed` / `Expanded(Workspace)`。
 */
internal fun gitPanelStageLogName(stage: GitPanelStage): String = when (stage) {
    GitPanelStage.Collapsed -> "Collapsed"
    is GitPanelStage.Expanded -> "Expanded(${stage.kind.name})"
}

/**
 * 带 `openGitPanel` 的深链接进来时，面板**一上来就在哪一档**。
 *
 * 设置 → 本地仓库那一行点「进入」的落点（`git-mode-design.md` §3.4）：打开代码页，
 * 抽屉**直接展开到「工作区」段**，而不是先落在收起态再让用户自己点一次 ——
 * 用户从「本地仓库」过来时想看的就是工作台（分支 / 改动 / 引用）。
 *
 * 抽成纯函数是为了能单测：这一条写错的表现是「点了『进入』，面板关着」或
 * 「抽屉开着但停在别的段」，两者都只有真机上点一次才看得出来。
 */
internal fun initialGitPanelStage(openGitPanel: Boolean): GitPanelStage =
    if (openGitPanel) GitPanelStage.Expanded(GitPanelKind.Workspace) else GitPanelStage.Collapsed
