package com.branchbase.terminal

/**
 * 能力桥的行模型与壳注入的端口。
 *
 * 壳（`app/src/terminal/java` 的接线类）把界面背后的同一套实现（`RustBridge` / 解析器 / `TaskStore`）
 * 映射成这里的行；命令层（[TerminalBridgeCommands]）负责参数、文案与 JSON / 文本两种输出。
 * 模块因此不认识 GitHub、不认识 Token，也不碰壳的 `R`。
 */

/**
 * `repo list` 的一行（当前账号的仓库）。
 *
 * 只有引擎的仓库模型（`core/src/models` 的 `Repository`）带得回来的字段：没有推送时间、没有 `fork` 标记，
 * 顺序也就是引擎返回的顺序 —— 界面的仓库列表同样如此。
 */
data class BridgeRepo(
    val fullName: String,
    val description: String?,
    val isPrivate: Boolean,
    val language: String?,
    val stars: Long,
    val forks: Long,
)

/** `repo view` 的详情。 */
data class BridgeRepoDetail(
    val fullName: String,
    val description: String?,
    val owner: String,
    /** `User` / `Organization`；拿不到为 `null`。 */
    val ownerType: String?,
    val isPrivate: Boolean,
    val isFork: Boolean,
    val archived: Boolean,
    /** 复刻来源的 `owner/name`；不是复刻为 `null`。 */
    val parent: String?,
    val defaultBranch: String,
    /** SPDX 标识；没有许可证为 `null`。 */
    val license: String?,
    val stars: Long,
    val forks: Long,
    val watchers: Long,
    /** 当前账号是否有写权限。 */
    val canPush: Boolean,
    /** 网页地址。 */
    val url: String,
)

/** `issue list` 的一行。 */
data class BridgeIssue(
    val number: Long,
    val title: String,
    /** `open` / `closed`。 */
    val state: String,
    val author: String,
    val createdAt: String,
    val labels: List<String>,
)

/** `issue view` 的详情。 */
data class BridgeIssueDetail(
    val number: Long,
    val title: String,
    val state: String,
    /** `completed` / `not_planned` / `reopened` / `null`。 */
    val stateReason: String?,
    val body: String,
    val author: String,
    val createdAt: String,
    val labels: List<String>,
    val assignees: List<String>,
    val milestone: String?,
    val comments: Int,
    val url: String,
)

/** `pr list` 的一行。 */
data class BridgePull(
    val number: Long,
    val title: String,
    /** `open` / `closed` / `merged`（已合并优先于 closed）。 */
    val state: String,
    val author: String,
    val createdAt: String,
)

/** `pr view` 的详情。 */
data class BridgePullDetail(
    val number: Long,
    val title: String,
    /** `open` / `closed`。 */
    val state: String,
    val merged: Boolean,
    /** `null` = GitHub 还在后台算「能不能自动合并」。 */
    val mergeable: Boolean?,
    val author: String,
    val createdAt: String,
    val base: String,
    val head: String,
    /** 来源仓库 `owner/name`；来源仓库已删时为空串。 */
    val headRepo: String,
    val body: String,
    val url: String,
)

/** `task list` 的一行（任务页的记录）。 */
data class BridgeTask(
    val id: Long,
    val title: String,
    /** `CLONE` / `PULL` / `TERMINAL` …（`TaskKind` 的名字）。 */
    val kind: String,
    /** `RUNNING` / `SUCCESS` / `FAILED` / `CANCELED`（`TaskStatus` 的名字）。 */
    val status: String,
    /** 毫秒时间戳。 */
    val createdAt: Long,
    val updatedAt: Long,
    val finishedAt: Long?,
    /** 0..100；-1 = 不确定进度。 */
    val progress: Int,
    val detail: String,
)

/** issue / PR 列表的状态筛选。 */
enum class BridgeListState(val wire: String) {
    OPEN("open"),
    CLOSED("closed"),
    ALL("all"),
    ;

    companion object {
        fun of(text: String): BridgeListState? = entries.firstOrNull { it.wire == text.lowercase() }
    }
}

/**
 * 壳注入的能力实现（只有带 `:terminal` 的通道才有；没注入时命令回 `BRIDGE_UNAVAILABLE`）。
 *
 * 全部**只读**或本机动作：不改远端数据。失败抛 [TerminalBridgeException]（带稳定码与退出码），
 * 其它异常由命令层统一折成 `INTERNAL`。
 */
interface TerminalBridgeHost {

    /** 当前账号的仓库，最近推送的在前；[limit] 条以内。 */
    suspend fun repoList(limit: Int): List<BridgeRepo>

    suspend fun repoView(owner: String, name: String): BridgeRepoDetail

    suspend fun issueList(owner: String, name: String, state: BridgeListState, limit: Int): List<BridgeIssue>

    suspend fun issueView(owner: String, name: String, number: Long): BridgeIssueDetail

    suspend fun pullList(owner: String, name: String, state: BridgeListState, limit: Int): List<BridgePull>

    suspend fun pullView(owner: String, name: String, number: Long): BridgePullDetail

    /** 当前账号的任务记录，最近创建的在前。 */
    suspend fun taskList(): List<BridgeTask>

    /**
     * 把一个地址交给系统打开（`ACTION_VIEW`）。
     *
     * 守卫在壳里（`isSafeExternalUrl`：只放行 `http(s)`）；被拦下时抛
     * [TerminalBridgeException]（`UNSAFE_URL`）。调用前命令层已确认应用在前台。
     */
    suspend fun open(url: String)
}
