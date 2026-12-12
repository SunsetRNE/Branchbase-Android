package com.branchbase.messages

/**
 * 消息相关缓存键的**唯一真源**（模块只算键，落库实现由壳经 [MessageCache] 注入）。
 *
 * ## 为什么键在模块里
 *
 * 首屏那一路（首页预取）与消息页必须用**同一份**串拼键：少一个 `&all=true` 就会导致
 * 预取写的键与页面读的键不一致、缓存永不命中（仓库页的 README 键已经踩过一次）。
 * 查询串的真源是 `notifListPath()`；前缀在这里；壳的 `PageCache.notificationKey` 与
 * [notificationsKey] 逐字一致（钉子 `MessageCacheKeysTest`）—— 改了前缀，旧缓存全成孤儿。
 */
object MessageKeys {

    /** 通知类缓存的键前缀（列表 `notifications:<path>`、预览 `notifications:preview:<url>`）。 */
    const val PREFIX = "notifications:"

    /** 通知列表：`<前缀><查询串>`。 */
    fun notificationsKey(path: String): String = "$PREFIX$path"

    /** 内容预览：`notifications:preview:<评论 URL>`（与列表同一种落库类型，键不冲突）。 */
    fun previewKey(commentUrl: String): String = notificationsKey("preview:$commentUrl")

    /**
     * 轨道上「搜索源」列表（过往 PR / 过往历史 Issue）：`notifications:search:<查询串>`。
     *
     * 查询串是唯一真源（`NotifList.searchQuery`），键从它拼 —— 换了口径就是另一份数据，不会读到旧口径的结果。
     */
    fun searchListKey(query: String): String = notificationsKey("search:$query")
}
