package com.branchbase.ui.repository

import android.content.Context
import com.branchbase.R
import com.branchbase.core.RustBridge
import com.branchbase.core.engineErrorOrRaw
import com.branchbase.ui.decision.parseGitStatus
import com.branchbase.ui.log.Logger
import com.branchbase.ui.task.TaskKind
import com.branchbase.ui.task.TaskStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * 本地仓库「拉取 / 推送」的 **A 链路共用运行器**（任务中心 + 拒推进分叉决策页 + 上游缺失引导）。
 *
 * ## 为什么抽出来
 *
 * 现状有两条口径不同的链路：
 * - **A**：设置 → 本地仓库的「推送 / 拉取」行 —— 任务中心记一条、拒推 `nff` 跳分叉决策页、
 *   上游缺失先引导设上游；
 * - **B**：`LocalBranchSyncScreen` 页内 `busy` —— 无任务记录、拒推只渲染原因、不跳决策页。
 *
 * 侧栏动作段是常驻入口，走 **A**（§5.2.1）。原来 A 的实现是 `SubPageScreens.kt` 里
 * `doPush` / `doPull` 两个局部函数；这里把**运行逻辑**抽成一份，两个调用点（设置列表、仓库页
 * 宿主）共用，状态与页面路由仍由调用方接（路由有两份的话「返回时先关哪个」会有两种答案）。
 *
 * 同步页（B）保持原样 —— 文档里写明「动作段走 A、同步页走 B」。
 */
/** 与 `RustBridge` 内部同一个约定：符号缺失时的统一原因串（界面文案由 `engineErrorText` 解析）。 */
private const val ENGINE_UNAVAILABLE = "ERROR:ENGINE_UNAVAILABLE"

sealed interface LocalSyncOutcome {
    /** 成功（任务中心已记一条）。 */
    data object Success : LocalSyncOutcome

    /** 远端领先 / 本地与远端分叉（`nff`）→ 调用方打开既有的分叉决策页。 */
    data object Diverged : LocalSyncOutcome

    /** 当前分支没有上游 → 调用方打开既有的上游引导页（拉取不会走到这一档）。 */
    data object NeedsUpstream : LocalSyncOutcome

    /**
     * 失败。[raw] 是引擎原话（`ERROR:<CODE>:<msg>` 或 `nff` 之外的文本），
     * 调用方要按稳定码分流（比如 `REMOTE_DENIED`）就认它；[reason] 是已本地化的一句话。
     */
    data class Failed(val raw: String, val reason: String) : LocalSyncOutcome
}

/**
 * A 链路 · 拉取：`TaskStore.start(TaskKind.PULL)` → `gitPullDetailed` → 三态。
 *
 * `nff`（本地与远端分叉）**不是失败**：任务中心记一条失败原因，调用方把用户送进分叉决策页。
 */
suspend fun runLocalPull(
    context: Context,
    dir: String,
    repoName: String,
    token: String,
): LocalSyncOutcome = withContext(NonCancellable) {
    // 568：从建任务到任务收尾**整段不许被取消打断**。引擎调用是阻塞的 JNI 调用，本来就停不下来；
    // 协程一取消，`withContext` 会在引擎返回时抛 `CancellationException`，任务中心那条就永远停在「运行中」。
    // 取消只该挡掉**之后**的界面反馈（提示条 / 页面回调），不该让任务记录说谎。
    val taskId = TaskStore.start(context, TaskKind.PULL, context.getString(R.string.action_update_repo, repoName))
    // 引擎调用兜底：旧 `.so`（本地 `assembleDebug` 带的就是旧的）会在 JNI 边界抛 `UnsatisfiedLinkError`，
    // 不接住的话整棵组合树直接没
    val result = withContext(Dispatchers.IO) {
        runCatching { RustBridge.gitPullDetailed(dir, token) }.getOrElse { ENGINE_UNAVAILABLE }
    }
    // 错误同时落日志：UI 的反馈一闪而过无法回看，日志才能事后定位
    // 日志专用名（固定中文，见 i18n 规范 §7；`I18nUiTextTest` 只放行名字带 logLabel 的行）。
    val logLabel = "git pull ($repoName) → ${result ?: "成功"}"
    Logger.net(logLabel, "LocalGit")
    when (result) {
        null -> {
            TaskStore.success(context, taskId, context.getString(R.string.state_updated))
            LocalSyncOutcome.Success
        }
        "nff" -> {
            TaskStore.fail(context, taskId, context.getString(R.string.state_diverged_needs_decision))
            LocalSyncOutcome.Diverged
        }
        else -> {
            val reason = context.engineErrorOrRaw(result)
            TaskStore.fail(context, taskId, reason)
            LocalSyncOutcome.Failed(result, reason)
        }
    }
}

/**
 * A 链路 · 推送：先读一次 `gitStatus`（没有上游先引导，不硬推）→ `TaskStore.start(TaskKind.PUSH)`
 * → `gitPushDetailed` → 三态。
 *
 * 读不到状态时**不建任务**（连「推没推」都不知道，记一条任务是在撒谎）。
 */
suspend fun runLocalPush(
    context: Context,
    dir: String,
    repoName: String,
    token: String,
): LocalSyncOutcome = withContext(NonCancellable) {
    // 568：同拉取 —— 引擎调用与任务收尾整段不许被取消打断（否则任务中心那条永远停在「运行中」）。
    val status = withContext(Dispatchers.IO) {
        runCatching { RustBridge.gitStatus(dir)?.let { parseGitStatus(it) } }.getOrNull()
    }
        ?: return@withContext LocalSyncOutcome.Failed(
            "",
            context.getString(R.string.error_repo_status_engine_unavailable),
        )
    if (!status.hasUpstream) return@withContext LocalSyncOutcome.NeedsUpstream
    val taskId = TaskStore.start(context, TaskKind.PUSH, context.getString(R.string.action_push_repo, repoName))
    val result = withContext(Dispatchers.IO) {
        runCatching { RustBridge.gitPushDetailed(dir, token, status.branch) }.getOrElse { ENGINE_UNAVAILABLE }
    }
    // 日志专用名（固定中文，见 i18n 规范 §7；`I18nUiTextTest` 只放行名字带 logLabel 的行）。
    val logLabel = "git push ${status.branch} ($repoName) → ${result ?: "成功"}"
    Logger.net(logLabel, "LocalGit")
    when (result) {
        null -> {
            TaskStore.success(context, taskId, context.getString(R.string.toast_pushed_branch, status.branch))
            LocalSyncOutcome.Success
        }
        "nff" -> {
            TaskStore.fail(context, taskId, context.getString(R.string.state_push_rejected))
            LocalSyncOutcome.Diverged
        }
        else -> {
            val reason = context.engineErrorOrRaw(result)
            TaskStore.fail(context, taskId, reason)
            LocalSyncOutcome.Failed(result, reason)
        }
    }
}
