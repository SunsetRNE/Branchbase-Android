package com.branchbase.core.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.settings.updateCheckInterval
import com.branchbase.ui.settings.updateFollow
import java.util.concurrent.TimeUnit

/**
 * 更新清单的周期拉取（规格 `docs/specs/update-feed-design.md` §7）。
 *
 * Worker 本身只做一件事：拉清单 → 判定 → 发通知（事件、测试版更新）→ 记「已推过」。
 * 前台那份真源由 [UpdateRuntime.background] 一并跟上 —— 进程里开着界面时，
 * 后台拉到的强制更新 / 公告下一次进主界面就能出，不用等下一个间隔。
 *
 * 拉不到就当这一轮没发生：不拿旧清单发通知，也不重试（缓存里的结论不知道放了多久，规格 §4.3）。
 * 后台通知受 ROM 后台管控影响，是尽力而为；可靠的是进主界面时的前台检查。
 */
class UpdateWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        UpdateRuntime.background(applicationContext)
        return Result.success()
    }

    companion object {

        const val UNIQUE_NAME = "branchbase-feed"

        /**
         * 按当前设置排周期任务：追更开 → 入队；追更关 → 撤掉。
         * 启动时（`BranchbaseApp.onCreate`）、追更开关变化时、改间隔时都调它。
         *
         * 间隔没变就用 `KEEP`：冷启动时正在跑的那一轮不能被自己顶掉
         * （进程本来就是为跑这一轮才起的，`Application.onCreate` 紧跟在后面）。
         * 间隔变了才 `UPDATE` —— 它保留原来的入队时间，改的是「多久一次」，不是「从现在起重新计时」。
         */
        fun schedule(context: Context) {
            runCatching {
                val manager = WorkManager.getInstance(context)
                if (!updateFollow(context)) {
                    manager.cancelUniqueWork(UNIQUE_NAME)
                    UpdateStore.setScheduledInterval(context, null)
                    return
                }
                val interval = updateCheckInterval(context)
                val unchanged = UpdateStore.scheduledInterval(context) == interval.name
                val request = PeriodicWorkRequestBuilder<UpdateWorker>(interval.millis, TimeUnit.MILLISECONDS)
                    .setConstraints(
                        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                    )
                    .build()
                manager.enqueueUniquePeriodicWork(
                    UNIQUE_NAME,
                    if (unchanged) ExistingPeriodicWorkPolicy.KEEP else ExistingPeriodicWorkPolicy.UPDATE,
                    request,
                )
                UpdateStore.setScheduledInterval(context, interval.name)
            }.onFailure { Logger.warn(LogCategory.REMOTE_EXEC, "UpdateFeed", "更新清单周期任务排程失败：$it") }
        }
    }
}
