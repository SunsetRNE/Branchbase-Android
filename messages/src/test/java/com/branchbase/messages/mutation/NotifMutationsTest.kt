package com.branchbase.messages.mutation

import com.branchbase.messages.CacheEntry
import com.branchbase.messages.MessageCache
import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageRemoteWrites
import com.branchbase.messages.MessageSession
import com.branchbase.messages.model.notificationOf
import java.io.File
import com.branchbase.messages.state.MessageSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 远端写操作的钉子（M4：从页面里的五处写调用搬进模块）。
 *
 * 守的是搬动时最容易丢的四件事：
 * 1. **串行 + 120ms 间隔** —— 批量那一路原本就靠它避开 GitHub 的二级限流；单条路径（折叠行打散成 N 条）现在也有；
 * 2. **失败口径不同** —— 单条路径第一个失败即停；批量路径单条失败不影响后续并回报失败的 id（页面只回滚它们）；
 * 3. **成功后的失效** —— 删首屏列表的缓存键 + 让进程内快照失效；失败时两者都不动；
 * 4. **凭据不全不发请求、每轮一行日志**（日志里不许出现令牌本身）。
 *
 * ⚠️ 用 `runBlocking` 的用例一律 ASCII 方法名（中文名 + lambda 在本机会写出含中文的 class 文件）。
 */
class NotifMutationsTest {

    private val listKey = "notifications:/notifications?per_page=50&all=true"

    private class World(
        private val failing: Set<String> = emptySet(),
        private val allReadOk: Boolean = true,
        override val host: String = "github.com",
        override val token: String = "tok",
    ) : MessageRemoteWrites, MessageCache, MessageSession, MessageEnv {

        val calls = mutableListOf<String>()
        val deletes = mutableListOf<String>()
        val logs = mutableListOf<String>()
        val snapshot = MessageSnapshot()

        fun mutations(): NotifMutations = NotifMutations(this, this, this, this, snapshot)

        private fun write(op: String, id: String): Boolean {
            calls += "$op:$id"
            return id !in failing
        }

        override suspend fun markRead(threadId: String): Boolean = write("read", threadId)

        override suspend fun markDone(threadId: String): Boolean = write("done", threadId)

        override suspend fun mute(threadId: String): Boolean = write("mute", threadId)

        override suspend fun markAllRead(): Boolean {
            calls += "all"
            return allReadOk
        }

        override suspend fun fresh(key: String): CacheEntry? = null

        override suspend fun stale(key: String): CacheEntry? = null

        override suspend fun put(key: String, entry: CacheEntry) = Unit

        override suspend fun touch(key: String, nowMs: Long) = Unit

        override suspend fun delete(key: String) {
            deletes += key
        }

        override val accountKey: String = "acc-1"

        override suspend fun renew(seenToken: String): String? = null

        override suspend fun scopes(): String? = null

        override fun nowMs(): Long = 0L

        override fun prefetchEnabled(): Boolean = true

        override fun log(line: String) {
            logs += line
        }
    }

    private fun notif(id: String) = notificationOf(
        id = id,
        unread = true,
        reason = "mention",
        subjectType = "Issue",
        title = "t-$id",
        url = "https://api.github.com/repos/o/r/issues/1",
        latestCommentUrl = null,
        repoFullName = "o/r",
        updatedAtMs = 1_000L,
    )

    /** 先让快照里有一行，回来看它有没有被写操作失效掉。 */
    private fun World.fillSnapshot() {
        snapshot.update(listOf(notif("a")), nowMs = 1_000L)
        check(snapshot.value.isNotEmpty())
    }

    // ───────────────────────── 单条路径 ─────────────────────────

    @Test
    fun single_write_is_serial_and_keeps_the_gap() = runBlocking {
        val io = World()
        val startedAt = System.nanoTime()
        assertTrue(io.mutations().markRead(listOf("a", "b", "c")))
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
        assertEquals("顺序与入参一致、每条只写一次", listOf("read:a", "read:b", "read:c"), io.calls)
        assertTrue(
            "三条之间要有两次 120ms 间隔（实测 $elapsedMs ms）",
            elapsedMs >= 2 * NOTIF_BULK_GAP_MS - 5,
        )
    }

    @Test
    fun single_write_stops_at_the_first_failure() = runBlocking {
        val io = World(failing = setOf("b"))
        assertFalse(io.mutations().markDone(listOf("a", "b", "c")))
        assertEquals("第一个失败即停，不继续硬打远端", listOf("done:a", "done:b"), io.calls)
        assertTrue("失败不失效缓存", io.deletes.isEmpty())
        assertTrue(io.logs.single().contains("第 2 条失败即停"))
    }

    @Test
    fun single_read_success_invalidates_list_cache_and_snapshot() = runBlocking {
        val io = World()
        io.fillSnapshot()
        assertTrue(io.mutations().markRead(listOf("a")))
        assertEquals(listOf(listKey), io.deletes)
        assertTrue("快照也要失效（首页徽标与消息页同源）", io.snapshot.value.isEmpty())
    }

    @Test
    fun mute_does_not_invalidate_anything() = runBlocking {
        val io = World()
        io.fillSnapshot()
        assertTrue(io.mutations().mute(listOf("a", "b")))
        assertEquals(listOf("mute:a", "mute:b"), io.calls)
        assertTrue("静音不改列表内容（沿用搬动前的口径）", io.deletes.isEmpty())
        assertEquals(1, io.snapshot.value.size)
    }

    @Test
    fun empty_ids_are_a_vacuous_success() = runBlocking {
        val io = World()
        assertTrue(io.mutations().markRead(emptyList()))
        assertTrue(io.calls.isEmpty())
    }

    // ───────────────────────── 批量路径 ─────────────────────────

    @Test
    fun bulk_continues_after_a_failure_and_reports_the_failed_ids() = runBlocking {
        val io = World(failing = setOf("b"))
        io.fillSnapshot()
        val failed = io.mutations().bulk(NotifMutation.READ, listOf("a", "b", "c"))
        assertEquals(setOf("b"), failed)
        assertEquals("单条失败不影响后续", listOf("read:a", "read:b", "read:c"), io.calls)
        assertTrue("有失败就不失效缓存", io.deletes.isEmpty())
        assertEquals(1, io.snapshot.value.size)
    }

    @Test
    fun bulk_all_success_invalidates_list_cache_and_snapshot() = runBlocking {
        val io = World()
        io.fillSnapshot()
        assertEquals(emptySet<String>(), io.mutations().bulk(NotifMutation.MUTE, listOf("a", "b")))
        assertEquals(listOf("mute:a", "mute:b"), io.calls)
        assertEquals("批量路径全部成功即失效（含静音，沿用搬动前的口径）", listOf(listKey), io.deletes)
        assertTrue(io.snapshot.value.isEmpty())
    }

    @Test
    fun bulk_dispatches_to_the_right_write_per_op() = runBlocking {
        val io = World()
        io.mutations().bulk(NotifMutation.DONE, listOf("a"))
        assertEquals(listOf("done:a"), io.calls)
    }

    // ───────────────────────── 写不重试（M5 的钉子） ─────────────────────────

    /**
     * 规格 §4「写操作不重试」：重放有副作用。读侧的 5xx 有限重试与 401 续期都只在读策略里，
     * 写这一层连它们的符号都不该出现。
     */
    @Test
    fun a_failed_write_is_sent_exactly_once_and_never_retried() = runBlocking {
        val io = World(failing = setOf("a"))
        assertFalse(io.mutations().markRead(listOf("a")))
        assertEquals("批量路径同样只发一次", setOf("a"), io.mutations().bulk(NotifMutation.DONE, listOf("a")))
        assertEquals("每条只发一次，失败也不重发", listOf("read:a", "done:a"), io.calls)
    }

    @Test
    fun `写操作层不接读策略的重试与续期`() {
        val src = File("src/main/java/com/branchbase/messages/mutation/NotifMutations.kt").readText()
        assertFalse("写操作不许经过读策略（重试 / 单飞 / 退避）", src.contains("ReadPolicy"))
        assertFalse("写操作不许走 401 续期自愈", src.contains("requestWithRenew"))
        assertFalse("写操作不许引用读侧的单飞", src.contains("SingleFlight"))
    }

    // ───────────────────────── 全部已读 / 凭据 / 日志 ─────────────────────────

    @Test
    fun mark_all_read_invalidates_only_on_success() = runBlocking {
        val ok = World()
        ok.fillSnapshot()
        assertTrue(ok.mutations().markAllRead())
        assertEquals(listOf(listKey), ok.deletes)
        assertTrue(ok.snapshot.value.isEmpty())

        val bad = World(allReadOk = false)
        bad.fillSnapshot()
        assertFalse(bad.mutations().markAllRead())
        assertTrue(bad.deletes.isEmpty())
        assertEquals(1, bad.snapshot.value.size)
    }

    @Test
    fun blank_credentials_never_send_a_request() = runBlocking {
        val io = World(host = "")
        assertFalse(io.mutations().markRead(listOf("a")))
        assertFalse(io.mutations().markAllRead())
        assertEquals("批量路径把全部 id 如实报成失败，页面据此回滚", setOf("a"), io.mutations().bulk(NotifMutation.READ, listOf("a")))
        assertTrue(io.calls.isEmpty())
        assertTrue(io.logs.all { it.contains("凭据不全") })
    }

    @Test
    fun every_round_logs_one_line_without_the_token() = runBlocking {
        val io = World()
        io.mutations().markRead(listOf("a"))
        io.mutations().bulk(NotifMutation.DONE, listOf("a"))
        io.mutations().markAllRead()
        assertEquals(3, io.logs.size)
        assertTrue(io.logs.none { it.contains("tok") })
    }
}
