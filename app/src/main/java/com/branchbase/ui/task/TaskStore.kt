package com.branchbase.ui.task

import android.content.Context
import com.branchbase.R
import com.branchbase.core.AccountStore
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * 任务中心门面：全 App 统一的任务记录入口（本地 Room，不上传）。
 *
 * 用法：
 * ```kotlin
 * val id = TaskStore.start(context, TaskKind.CLONE, "拉取仓库 owner/repo")
 * TaskStore.progress(context, id, 37, "正在接收对象 142/380")
 * TaskStore.finish(context, id, success = true, detail = "已拉取")
 * ```
 *
 * 多账号：账号维度由本门面内部从 [AccountStore] 取当前账号，**调用方无需传参**。
 * 所有查询/清理都只作用于当前账号，切换账号后列表自然只显示本账号的任务。
 */
object TaskStore {

    /** 短任务保留期：7 天。 */
    private const val SHORT_TASK_TTL_MS = 7L * 24 * 60 * 60 * 1000

    private fun dao(context: Context): TaskDao = TaskDatabase.getInstance(context).taskDao()

    /** 当前账号 login（空串 = 未登录）。 */
    private fun account(context: Context): String = AccountStore.currentLogin(context)

    /** 新建任务（返回 id；引擎不可用时返回 0）。 */
    suspend fun start(context: Context, kind: TaskKind, title: String): Long = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            dao(context).insert(
                TaskEntity(
                    account = account(context),
                    title = title,
                    kind = kind.name,
                    status = TaskStatus.RUNNING.name,
                    createdAt = now,
                    updatedAt = now,
                    progress = -1,
                    detail = context.getString(R.string.task_detail_started),
                    durable = kind.durable,
                ),
            )
        }.getOrDefault(0L)
    }

    /** 短时更新（运行中任务的进度/详情）。 */
    suspend fun progress(context: Context, id: Long, progress: Int, detail: String) {
        if (id <= 0) return
        withContext(Dispatchers.IO) {
            runCatching {
                dao(context).updateProgress(id, TaskStatus.RUNNING.name, System.currentTimeMillis(), progress, detail)
            }
        }
    }

    /** 结束任务（成功/失败/取消）。 */
    suspend fun finish(
        context: Context,
        id: Long,
        status: TaskStatus,
        detail: String = "",
        progress: Int = 100,
    ) {
        if (id <= 0) return
        withContext(Dispatchers.IO) {
            runCatching {
                dao(context).finish(id, status.name, System.currentTimeMillis(), progress, detail)
            }.onFailure { error ->
                // 写库失败这条记录会停在「运行中」：796 起先留痕（步骤 + 异常类型），行为没改 ——
                // 是重试还是落成失败态缺真机证据，记在 agent-constraints.md §八
                Logger.warn(LogCategory.LOCAL_TASK, "任务中心", "任务结束写库失败：${error.javaClass.simpleName}")
            }
        }
    }

    /** 便捷：成功结束。 */
    suspend fun success(context: Context, id: Long, detail: String = context.getString(R.string.task_detail_done)) =
        finish(context, id, TaskStatus.SUCCESS, detail)

    /** 便捷：失败结束（detail 建议透出具体原因）。 */
    suspend fun fail(context: Context, id: Long, detail: String) =
        finish(context, id, TaskStatus.FAILED, detail, 100)

    /** 便捷：取消。 */
    suspend fun cancel(context: Context, id: Long, detail: String = context.getString(R.string.task_detail_canceled)) =
        finish(context, id, TaskStatus.CANCELED, detail, 100)

    /** 查询当前账号的全部任务（按创建时间倒序）。 */
    suspend fun list(context: Context): List<TaskRecord> = withContext(Dispatchers.IO) {
        runCatching { dao(context).all(account(context)).map { it.toRecord() } }.getOrDefault(emptyList())
    }

    /**
     * 观察当前账号「运行中」的任务：库里一有变动就重发一整份（Room 失效通知驱动，不轮询）。
     *
     * 账号在**开始收集那一刻**读一次 —— 换账号时调用方要重启收集（首页拿账号桶做键）。
     * 读库出错时发一份空列表并留痕，不让收集方崩掉（与 [list] 的兜底口径一致）。
     */
    fun observeRunning(context: Context): Flow<List<TaskRecord>> = flow {
        emitAll(
            dao(context).observeRunning(account(context)).map { list -> list.map { it.toRecord() } },
        )
    }.catch { error ->
        Logger.warn(LogCategory.LOCAL_TASK, "任务中心", "运行中任务读取失败：${error.javaClass.simpleName}")
        emit(emptyList())
    }

    /** 查询单条（id 全局唯一，不区分账号）。 */
    suspend fun byId(context: Context, id: Long): TaskRecord? = withContext(Dispatchers.IO) {
        runCatching { dao(context).byId(id)?.toRecord() }.getOrNull()
    }

    /** 删除单条。 */
    suspend fun delete(context: Context, id: Long) {
        withContext(Dispatchers.IO) { runCatching { dao(context).delete(id) } }
    }

    /** 清理当前账号已完成/失败/取消（保留运行中）。返回清理条数。 */
    suspend fun clearFinished(context: Context): Int = withContext(Dispatchers.IO) {
        runCatching {
            val acc = account(context)
            val before = dao(context).count(acc)
            dao(context).clearFinished(acc)
            before - dao(context).count(acc)
        }.getOrDefault(0)
    }

    /**
     * 清除当前账号运行中的记录（保留已结束）。返回清理条数。
     *
     * 只删记录：后台任务本身不受影响，任务结束时 [finish] 更新的是已不存在的行（no-op），记录不会回来。
     */
    suspend fun clearUnfinished(context: Context): Int = withContext(Dispatchers.IO) {
        runCatching {
            val acc = account(context)
            val before = dao(context).count(acc)
            dao(context).clearUnfinished(acc)
            before - dao(context).count(acc)
        }.getOrDefault(0)
    }

    /** 清除当前账号全部任务（含运行中）。返回清理条数。 */
    suspend fun clearAll(context: Context): Int = withContext(Dispatchers.IO) {
        runCatching {
            val acc = account(context)
            val before = dao(context).count(acc)
            dao(context).clearAll(acc)
            before
        }.getOrDefault(0)
    }

    /** 当前账号运行中任务数（用于入口角标）。 */
    suspend fun runningCount(context: Context): Int = withContext(Dispatchers.IO) {
        runCatching { dao(context).runningCount(account(context)) }.getOrDefault(0)
    }

    /** 清理当前账号超期短任务（App 启动时调用一次）。返回清理条数。 */
    suspend fun prune(context: Context): Int = withContext(Dispatchers.IO) {
        runCatching {
            dao(context).pruneShort(account(context), System.currentTimeMillis() - SHORT_TASK_TTL_MS)
        }.getOrDefault(0)
    }

    /**
     * 把登录前产生的孤儿任务（account 为空）认领给当前账号。
     *
     * 在登录/新增账号成功后调用一次即可；未登录时是 no-op。
     */
    suspend fun claimOrphans(context: Context): Int = withContext(Dispatchers.IO) {
        val acc = account(context)
        if (acc.isBlank()) return@withContext 0
        runCatching { dao(context).claimOrphans(acc) }.getOrDefault(0)
    }
}
