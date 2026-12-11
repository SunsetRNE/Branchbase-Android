package com.branchbase.ui.notification

import com.branchbase.messages.preview.NotificationPreview
import com.branchbase.messages.state.MessageSnapshot
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 419：首屏预览表不再无上限增长（issue #4 P2：`NotifSnapshot.previews` 无容量上限）。
 *
 * M3：实现搬进了 `:messages` 的 `MessageSnapshot`（`object` → `class`），壳的 `NotifSnapshot` 只是转手。
 * JVM 单测里没有 `Application`，薄封装拿不到单例，所以这里直接钉模块的类。
 */
class NotifSnapshotCapTest {

    @Test
    fun previewMapIsCapped() {
        val snapshot = MessageSnapshot()
        repeat(250) { i ->
            snapshot.putPreview(
                NotificationPreview(
                    threadId = "cap-test-$i",
                    author = "",
                    avatarUrl = "",
                    body = "",
                    createdAt = "",
                ),
            )
        }
        assertTrue("预览表必须有上限", snapshot.previewMap.size in 1..200)
        assertNull("最旧的预览应被淘汰", snapshot.previewMap["cap-test-0"])
        assertNotNull("最新的预览必须还在", snapshot.previewMap["cap-test-249"])
    }
}
