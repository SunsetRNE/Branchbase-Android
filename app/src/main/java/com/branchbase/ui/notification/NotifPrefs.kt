package com.branchbase.ui.notification

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 通知本地覆盖层（已读 / 归档 / 已丢弃）的独立落盘文件。
 *
 * ## 为什么从 `branchbase` 拆出来
 *
 * 这三份是**用户数据**（归档里的 done 是显式操作，丢了找不回来），但不是设置：
 * - 体积不受控：归档最多 [ARCHIVE_MAX] 条、已读 / 丢弃各 500 个 id，重度用户能到上百 KB；
 * - 它们只在消息页 / 通知预取里用，**冷启动不该为它们付解析成本**；
 * - 备份白名单只放行 `ui_settings.xml`，它们本来就不该跟着设置走。
 *
 * 所以单独一份 `notif_state.xml`：不备份、不进 `ui_settings`、冷启动不打开。
 *
 * ## 为什么不迁 Room
 *
 * 开工前核验（416 真机）：这三份键**一个都不存在**（`branchbase.xml` 只有 7 个键，
 * `notif_archive` / `notif_read_order` / `notif_discarded` 均无），归档上限 300 条、
 * 已读 / 丢弃各 500 个 id，读路径本来就按原始字符串记忆化（`NotifArchive`），
 * 且写入是「整表覆盖」。为这点数据加一张 Room 表 + 一次 schema 迁移（还要处理 v2 缓存库）
 * 收益不抵风险；独立 prefs 已达到本单的两个目标：**出冷启动文件** + **不进备份**。
 * 若将来归档真的涨到拖慢消息页，再迁 Room（届时按表 + 主键 id 做）。
 *
 * 迁移：`ensureMigrated()` 只在 IO 线程调用（`StartupWork` / `NotificationPrefetcher`），
 * 把旧 `branchbase` 里的四个键抄过来；旧键由 `StartupWork` 统一清理，读路径不碰 legacy。
 */
object NotifPrefs {

    const val FILE = "notif_state"

    /** 迁移标记：只做一次；失败（commit false）下次重试。 */
    private const val MIGRATED_KEY = "notif_state_v1"

    /** 旧文件里的四个键（`notif_read_ids` 是已读的旧键，仍然要搬）。 */
    internal val LEGACY_KEYS = listOf(
        "notif_archive",
        "notif_read_order",
        "notif_read_ids",
        "notif_discarded",
    )

    @Volatile
    private var migrated = false

    private val lock = Any()

    fun get(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * 一次性迁移（IO）。已迁移 / 没有旧值时只是一次内存标记检查。
     *
     * 已存在的目标键不覆盖：用户在新文件里已经写过的新状态优先（例如迁移前已经点过已读）。
     */
    suspend fun ensureMigrated(context: Context) {
        if (migrated) return
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val target = get(app)
            if (migrated || target.getBoolean(MIGRATED_KEY, false)) {
                migrated = true
                return@withContext
            }
            synchronized(lock) {
                if (migrated) return@synchronized
                val legacy = app.getSharedPreferences(com.branchbase.core.AppPrefs.LEGACY_FILE, Context.MODE_PRIVATE)
                val editor = target.edit()
                LEGACY_KEYS.forEach { key ->
                    if (!target.contains(key)) {
                        legacy.getString(key, null)?.let { editor.putString(key, it) }
                    }
                }
                editor.putBoolean(MIGRATED_KEY, true).commit()
                migrated = true
            }
        }
    }
}
