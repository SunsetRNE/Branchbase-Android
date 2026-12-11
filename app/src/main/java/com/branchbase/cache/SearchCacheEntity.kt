package com.branchbase.cache

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 搜索缓存实体。
 *
 * 独立缓存库：搜索缓存单独存数据库，与主业务数据分离。
 *
 * ## 索引（2026-12-03，versionCode 419）
 *
 * [SearchCacheDao.deleteExpired] 按 `expireAt` 过滤、[SearchCacheDao.deleteOldest] 按
 * `createdAt` 排序取最旧 —— 原表只有 `key` 主键，这两条都要全表扫描。缓存涨到
 * [SearchCacheManager.MAX_ENTRIES] 条量级后，每次写入的 LRU 淘汰与每 5 分钟的清扫
 * 都会扫一遍全表。补两个单列索引即可（`key` 查询已经走主键，不需要 type 索引）。
 *
 * 索引名必须与 Room 自动生成的默认名一致（`index_search_cache_<column>`），
 * 否则 `SearchCacheDatabase` 的 2→3 迁移建出来的索引与 Room 的 schema 校验对不上。
 */
@Entity(
    tableName = "search_cache",
    indices = [
        Index(value = ["expireAt"]),
        Index(value = ["createdAt"]),
    ],
)
data class SearchCacheEntity(
    @PrimaryKey val key: String,
    val type: String,
    val data: String,
    val createdAt: Long,
    val expireAt: Long,
    /**
     * 上一次响应的 `etag` / `last-modified`（条件请求的校验值）。
     *
     * M1（`docs/specs/github-api-ports.md` §4）只加列；**M5 起读写口径接上**：
     * `SearchCacheManager.put` 带这两列写、`entry` 带这两列读、`touch`（304 续期）只推窗口不动它们。
     * 旧行没有就是 `null`，照常读（下一轮不带条件头）。
     */
    val etag: String? = null,
    val lastModified: String? = null,
)