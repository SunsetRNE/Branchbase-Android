package com.branchbase.ui.notification

import android.content.Context
import com.branchbase.messages.MessageShell
import com.branchbase.messages.preview.NotificationPreview

/**
 * 通知内容预览的**壳薄封装**（M3）：实现搬进 `:messages` 的 `preview/NotificationPreviewLoader.kt`
 * （网络 / 缓存 / 日志改由端口注入），这里只转手。
 *
 * 文件名不叫 `NotificationPreviewLoader.kt`：壳薄封装必须换文件名（同包同名会生成重复 facade 类）。
 *
 * 并发 2、缓存键 `notifications:preview:<url>`（`MessageKeys.previewKey`）、单条失败静默 —— 全部保留；
 * 日志从 `GitHubAPI` tag 并到 `消息守护`（模块只有 `MessageEnv.log` 这一个出口）。
 */
@Suppress("UNUSED_PARAMETER")
suspend fun prefetchPreviews(
    context: Context,
    host: String,
    token: String,
    threadIds: List<String>,
    commentUrlOf: (String) -> String? = { null },
    maxConcurrent: Int = 2,
    onEach: (NotificationPreview) -> Unit,
) = MessageShell.sources(context).prefetchPreviews(threadIds, commentUrlOf, maxConcurrent, onEach)
