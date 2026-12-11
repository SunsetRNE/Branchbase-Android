package com.branchbase.messages

/**
 * 一条缓存（规格 `docs/specs/messages-module-design.md` §2）。
 *
 * @param body 落盘的原文（2xx 的 JSON）；
 * @param etag / lastModified 上一次响应的校验值（条件请求用；`null` = 没有 / 旧行没有）；
 * @param storedAtMs 落库时刻。
 */
data class CacheEntry(
    val body: String,
    val etag: String? = null,
    val lastModified: String? = null,
    val storedAtMs: Long,
)

/**
 * 缓存端口：**模块只算键，不持有缓存实现**（Room / 进程内 L1 都由壳注入）。
 *
 * 键的唯一真源仍在模块里（`notifListPath()` 那一份）；落库 type 与账号命名空间是壳的事。
 */
interface MessageCache {
    /** 未过期的条目（零网络）。 */
    suspend fun fresh(key: String): CacheEntry?

    /** 忽略 TTL 的条目（回源失败时的兜底 / 先直出再回源）。 */
    suspend fun stale(key: String): CacheEntry?

    /** 写回（只有真的回源成功才写；失败不写、不碰校验值）。 */
    suspend fun put(key: String, entry: CacheEntry)

    /** 304：只续期，不改 body（条目已被淘汰时什么也不做）。 */
    suspend fun touch(key: String, nowMs: Long)

    /** 删除（写操作成功后失效缓存，校验值一并删）。 */
    suspend fun delete(key: String)
}
