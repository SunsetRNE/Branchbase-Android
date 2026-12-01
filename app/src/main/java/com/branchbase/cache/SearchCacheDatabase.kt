package com.branchbase.cache

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 搜索缓存独立数据库。
 *
 * ## 版本 2（2.0.0 / 401）：缓存键带账号命名空间
 *
 * 键从 `<key>` 变成 `<accountId>:<key>`（见 `SearchCacheManager.scoped`），这样切号后
 * **不会命中共用同一 key 的另一个账号的数据**（私有仓库的 issue / PR / 通知都在里面）。
 *
 * 旧版本的行没有前缀，新代码永远读不到它们；留着只是占容量。所以这里抬版本 +
 * `fallbackToDestructiveMigration()`：升级首次启动**整库重建**，是一次性的、显式的失效
 * （而不是让几百条死行留在库里等 LRU 慢慢淘汰）。
 */
@Database(entities = [SearchCacheEntity::class], version = 2, exportSchema = false)
abstract class SearchCacheDatabase : RoomDatabase() {

    abstract fun searchCacheDao(): SearchCacheDao

    companion object {
        @Volatile
        private var instance: SearchCacheDatabase? = null

        fun getInstance(context: Context): SearchCacheDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SearchCacheDatabase::class.java,
                    "search_cache.db",
                )
                    // 见文件头「版本 2」：旧版无账号前缀的行一次性丢弃，不做迁移
                    // （Room 2.7+ 的显式写法；无参重载已废弃）
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}