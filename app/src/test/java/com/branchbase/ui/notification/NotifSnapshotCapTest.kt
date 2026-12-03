package com.branchbase.ui.notification

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 419：首屏预览表不再无上限增长（issue #4 P2：`NotifSnapshot.previews` 无容量上限）。 */
class NotifSnapshotCapTest {

    @Test
    fun previewMapIsCapped() {
        repeat(250) { i ->
            NotifSnapshot.putPreview(
                NotificationPreview(
                    threadId = "cap-test-$i",
                    author = "",
                    avatarUrl = "",
                    body = "",
                    createdAt = "",
                ),
            )
        }
        assertTrue("预览表必须有上限", NotifSnapshot.previewMap.size in 1..200)
        assertNull("最旧的预览应被淘汰", NotifSnapshot.previewMap["cap-test-0"])
        assertNotNull("最新的预览必须还在", NotifSnapshot.previewMap["cap-test-249"])
    }
}
