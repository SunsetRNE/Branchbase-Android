package com.branchbase.cache

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
 *
 * ## 版本 3（2.0.0 / 419）：补 `expireAt` / `createdAt` 索引
 *
 * 只加索引、不动账号命名空间（401 的 `<accountId>:` 前缀仍由 `SearchCacheManager.scoped`
 * 负责）：2→3 走显式迁移建索引，**不清库**；1→3 没有迁移路径，仍按原策略整库重建
 * （v1 的行本来就永远读不到）。
 *
 * ## 版本 4（M1，`docs/specs/github-api-ports.md` §4）：补 `etag` / `lastModified` 两列
 *
 * 条件请求的校验值落库：带 `If-None-Match` / `If-Modified-Since` 命中 304 时零 body、
 * 不计入 primary rate limit。3→4 走显式迁移加两列（可空，旧行是 `NULL`，照常读），**不清库**；
 * 2→3 仍按上面的显式迁移走。
 */
@Database(entities = [SearchCacheEntity::class], version = 4, exportSchema = false)
abstract class SearchCacheDatabase : RoomDatabase() {

    abstract fun searchCacheDao(): SearchCacheDao

    companion object {
        /**
         * v2 → v3：`deleteExpired` 按 `expireAt`、`deleteOldest` 按 `createdAt`。
         *
         * 索引名必须与 Room 从 `@Entity(indices = …)` 推导出的默认名一致，
         * 否则打开数据库时 schema 校验会判「索引缺失」并抛异常。
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_cache_expireAt` ON `search_cache` (`expireAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_cache_createdAt` ON `search_cache` (`createdAt`)")
            }
        }

        /**
         * v3 → v4：加 `etag` / `lastModified` 两列（可空）。
         *
         * 列名与类型必须与 Room 从实体推导的一致（`TEXT`，默认 `NULL`），否则打开数据库时
         * schema 校验会判「列缺失 / 类型不符」并抛异常。
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `search_cache` ADD COLUMN `etag` TEXT")
                db.execSQL("ALTER TABLE `search_cache` ADD COLUMN `lastModified` TEXT")
            }
        }

        @Volatile
        private var instance: SearchCacheDatabase? = null

        fun getInstance(context: Context): SearchCacheDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SearchCacheDatabase::class.java,
                    "search_cache.db",
                )
                    // 2→3 建索引、3→4 加两列（都保留缓存数据）；1→2 等没有迁移路径的仍整库重建
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}