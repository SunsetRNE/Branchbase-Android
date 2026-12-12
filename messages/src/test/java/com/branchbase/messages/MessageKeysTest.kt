package com.branchbase.messages

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 缓存键字面量的钉子（M3）。
 *
 * 键前缀与壳的 `PageCache.notificationKey` 逐字一致（壳的 `MessageShellWiringTest` 对拍）——
 * 改了这里，旧缓存全成孤儿：升级后首页与消息页各拉各的，用户看到的是「明明看过的消息又要转圈」。
 */
class MessageKeysTest {

    @Test
    fun `列表键是 notifications 加查询串`() {
        assertEquals("notifications:", MessageKeys.PREFIX)
        assertEquals("notifications:/notifications?per_page=50&all=true", MessageKeys.notificationsKey("/notifications?per_page=50&all=true"))
    }

    @Test
    fun `搜索源列表键是 notifications search 加查询串`() {
        assertEquals(
            "notifications:search:involves:@me type:pr is:closed",
            MessageKeys.searchListKey("involves:@me type:pr is:closed"),
        )
    }

    @Test
    fun `预览键是 notifications preview 加评论 URL`() {
        assertEquals(
            "notifications:preview:https://api.github.com/repos/o/r/issues/comments/9",
            MessageKeys.previewKey("https://api.github.com/repos/o/r/issues/comments/9"),
        )
    }
}
