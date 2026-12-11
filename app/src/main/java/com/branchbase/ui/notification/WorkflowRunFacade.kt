package com.branchbase.ui.notification

import android.content.Context
import com.branchbase.messages.MessageShell
import com.branchbase.messages.model.CheckSuiteHint

/**
 * 工作流通知 → 具体 run 解析的**壳薄封装**（M4）：实现搬进 `:messages` 的 `workflow/WorkflowRunResolver.kt`，这里只转手。
 *
 * 文件名不叫 `WorkflowRunResolver.kt`：壳薄封装必须换文件名（同包同名会生成重复 facade 类 —— B2b / 445 踩过）。
 *
 * 页面保留的是点击后的状态机：先本地标已读、再解析 run、解析不出来时提示并落到工作流列表。
 * 配对判据（`parseCheckSuiteTitle` / `pickRunId`）在模块的 `model/NotificationTarget.kt`。
 *
 * @return 配对上的 run id；取不到 / 配对不上都是 `null`（**绝不猜编号**）。
 */
suspend fun resolveWorkflowRunId(
    context: Context,
    owner: String,
    repo: String,
    hint: CheckSuiteHint,
    notifUpdatedAtMs: Long,
): Long? = MessageShell.sources(context).workflow.resolve(owner, repo, hint, notifUpdatedAtMs)
