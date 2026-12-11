package com.branchbase.messages.review

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 富化缓存的钉子（M3：进模块后**按 `accountKey` 分桶**）。
 *
 * ## 防的是什么
 *
 * 旧的内存缓存不带账号维度，靠调用方记得 `clear()`；thread id 在不同账号 / host 之间会撞，
 * 漏一次 `clear()`（例如只清了页面状态、没清缓存）就会把 A 号的评审结论挂到 B 号的同名 thread 上 ——
 * 那是把「没拿到」显示成别人的状态，比不富化更坏。这里钉三件事：
 * 1. 两个账号的同名 thread 互不可见；
 * 2. TTL 90s / 失败退避 5min（扫描 5min / 10min）逐字保留；
 * 3. 每个桶各自封顶 200 条，按插入序淘汰。
 */
class NotifPrMetaStoreTest {

    private val now = 1_800_000_000_000L

    private fun meta(threadId: String, fetchedAtMs: Long = now) = NotifPrMeta(
        threadId = threadId,
        state = "OPEN",
        isDraft = false,
        ci = NotifCiState.SUCCESS,
        myReview = NotifMyReview.NONE,
        myReviewAtMs = 0L,
        lastCommitAtMs = 0L,
        reviewDecision = null,
        requestedOfMe = true,
        labels = emptyList(),
        milestone = null,
        fetchedAtMs = fetchedAtMs,
    )

    @Test
    fun `不同账号的同名 thread 互不可见`() {
        val store = NotifPrMetaStore()
        store.put("acc-a", mapOf("t1" to meta("t1")))
        assertEquals(NotifMyReview.NONE, store.meta("acc-a", "t1")?.myReview)
        assertNull("B 号不该看到 A 号的缓存", store.meta("acc-b", "t1"))
        assertNull(store.snapshot("acc-b")["t1"])
        assertTrue("没写过的账号也要有桶（需要拉）", store.needsFetch("acc-b", "t1", now))

        store.put("acc-b", mapOf("t1" to meta("t1").copy(myReview = NotifMyReview.APPROVED)))
        assertEquals(NotifMyReview.APPROVED, store.meta("acc-b", "t1")?.myReview)
        assertEquals(NotifMyReview.NONE, store.meta("acc-a", "t1")?.myReview)

        store.clear("acc-a")
        assertNull("清 A 号不影响 B 号", store.meta("acc-a", "t1"))
        assertEquals(NotifMyReview.APPROVED, store.meta("acc-b", "t1")?.myReview)
    }

    @Test
    fun `TTL 90 秒_过期才重拉`() {
        val store = NotifPrMetaStore()
        store.put("acc", mapOf("t1" to meta("t1", fetchedAtMs = now)))
        assertFalse("刚拉过不重拉", store.needsFetch("acc", "t1", now + 89_000L))
        assertTrue("超过 90 秒要重拉", store.needsFetch("acc", "t1", now + 90_001L))
        assertTrue("没拉过的要拉", store.needsFetch("acc", "t2", now))
    }

    @Test
    fun `失败退避 5 分钟_成功后解除`() {
        val store = NotifPrMetaStore()
        store.markFailed("acc", "t1", now)
        assertFalse("退避窗口内不重试（否则一次限流让整页每帧都在重打）", store.needsFetch("acc", "t1", now + 4 * 60_000L))
        assertTrue("退避过了再试一次", store.needsFetch("acc", "t1", now + 5 * 60_000L + 1))

        store.put("acc", mapOf("t1" to meta("t1", fetchedAtMs = now + 6 * 60_000L)))
        assertFalse("成功后失败标记要清掉", store.needsFetch("acc", "t1", now + 6 * 60_000L))
    }

    @Test
    fun `未解决讨论的 TTL 与退避更长`() {
        val store = NotifPrMetaStore()
        store.putThreadScans("acc", mapOf("t1" to NotifThreadScan(unresolved = 2, truncated = false, fetchedAtMs = now)))
        assertFalse(store.needsThreadScan("acc", "t1", now + 4 * 60_000L))
        assertTrue("扫描结果 5 分钟内不重扫", store.needsThreadScan("acc", "t1", now + 5 * 60_000L + 1))
        assertEquals(2, store.threadScan("acc", "t1")?.unresolved)
        assertNull("别的账号看不到", store.threadScan("other", "t1"))

        store.markThreadScanFailed("acc", "t2", now)
        assertFalse("扫描失败退避 10 分钟", store.needsThreadScan("acc", "t2", now + 9 * 60_000L))
        assertTrue(store.needsThreadScan("acc", "t2", now + 10 * 60_000L + 1))
    }

    @Test
    fun `每个桶各自封顶 200 条_按插入序淘汰`() {
        val store = NotifPrMetaStore()
        store.put("acc", (1..200).associate { "t$it" to meta("t$it") })
        store.put("acc", mapOf("t201" to meta("t201")))
        assertEquals(200, store.snapshot("acc").size)
        assertNull("最旧的被淘汰（它本来也会被 TTL 判成需要重拉）", store.meta("acc", "t1"))
        assertTrue(store.meta("acc", "t201") != null)
    }
}
