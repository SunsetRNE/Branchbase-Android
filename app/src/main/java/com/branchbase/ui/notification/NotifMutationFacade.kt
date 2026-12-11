package com.branchbase.ui.notification

import android.content.Context
import com.branchbase.messages.MessageShell

/**
 * 消息远端写操作的**壳薄封装**（M4）：实现搬进 `:messages` 的 `mutation/NotifMutations.kt`，这里只转手。
 *
 * 文件名不叫 `NotifMutations.kt`：壳薄封装必须换文件名（同包同名会生成重复 facade 类 —— B2b / 445 踩过）。
 *
 * 模块管的是**串行 + 120ms 间隔的限流保护、写成功后失效缓存与快照、每轮一行 `消息守护` 日志**；
 * 页面管的是乐观更新与回滚的界面状态机（`bulkRollbackTargets` / `rollingBackRows` / `bulkSeq` / `exitSelection`）——
 * M6 起页面在模块里，直接调 `MessageSources.mutations`。
 */
object NotifWrites {

    /** 单条已读（折叠行由页面打散成组内全部 id）：全部成功才 `true`，第一个失败即停。 */
    suspend fun markRead(context: Context, threadIds: List<String>): Boolean =
        MessageShell.sources(context).mutations.markRead(threadIds)

    /** 单条完成：全部成功才 `true`，第一个失败即停。 */
    suspend fun markDone(context: Context, threadIds: List<String>): Boolean =
        MessageShell.sources(context).mutations.markDone(threadIds)

    /** 单条静音：只动远端；全部成功才 `true`，第一个失败即停。 */
    suspend fun mute(context: Context, threadIds: List<String>): Boolean =
        MessageShell.sources(context).mutations.mute(threadIds)

    /** 全部已读（服务端整表清空，一次请求）：成功才 `true`。 */
    suspend fun markAllRead(context: Context): Boolean =
        MessageShell.sources(context).mutations.markAllRead()

    // 批量写（`bulk`）M6 起随页面搬进模块：页面的 `BulkOp` 在模块里直接映射成 `NotifMutation`，
    // 薄封装的这一项没有调用方了，按「不预先发明没有调用方的 API」删掉。
}
