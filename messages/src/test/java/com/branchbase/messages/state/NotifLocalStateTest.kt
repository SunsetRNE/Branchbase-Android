package com.branchbase.messages.state

import com.branchbase.messages.MessagePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本地状态三份（已读 / 已丢弃 / 归档）的钉子（M3 随代码搬进 `:messages`）。
 *
 * ## 防的是什么
 *
 * 这三份是**用户数据**（归档里的 `done` 是显式操作，丢了找不回来），而模块与壳之间隔着一个
 * [MessagePrefs] 端口 —— 搬动时最容易悄悄改掉的就是**键名**与**顺序语义**：
 * 键名改一个字符 = 升级后已读 / 归档全部失效（用户看到「处理完的消息又回来了」）；
 * 顺序丢了 = 「淘汰最早写入的」退化成「淘汰哈希序靠后的一批」，刚点开的那条可能当场被丢掉。
 *
 * 键名在这里钉成字面量；壳那边另有 `MessageShellWiringTest` 对拍 `SettingsKeys.NOTIF_DISCARDED`。
 */
class NotifLocalStateTest {

    private class FakePrefs(
        private val strings: MutableMap<String, String> = HashMap(),
        private val sets: MutableMap<String, Set<String>> = HashMap(),
    ) : MessagePrefs {
        val writes = mutableListOf<String>()
        override fun getString(key: String): String? = strings[key]
        override fun getStringSet(key: String): Set<String>? = sets[key]
        override fun putString(key: String, value: String?) {
            writes += key
            if (value == null) strings.remove(key) else strings[key] = value
        }
    }

    // ───────────────── 已读（notif_read_order / 旧键 notif_read_ids） ─────────────────

    @Test
    fun `已读写在保序键上_旧键只在没有新键时兜底读`() {
        val legacy = FakePrefs(sets = mutableMapOf("notif_read_ids" to setOf("a", "b")))
        assertEquals(setOf("a", "b"), NotifReadStore(legacy).ids())

        val fresh = FakePrefs(strings = mutableMapOf("notif_read_order" to """["x","y"]"""))
        val store = NotifReadStore(fresh)
        assertEquals(setOf("x", "y"), store.ids())
        store.add(listOf("z"))
        assertEquals(listOf("notif_read_order"), fresh.writes)
        assertEquals("""["x","y","z"]""", fresh.getString("notif_read_order"))
        // 旧键原样不动：迁移是壳的事，这里只读
        assertNull(fresh.getString("notif_read_ids"))
    }

    @Test
    fun `超过上限淘汰最早写入的_保住刚点开的那条`() {
        val prefs = FakePrefs()
        val store = NotifReadStore(prefs)
        store.add((1..500).map { "t$it" })
        store.add(listOf("t501", "t502"))
        val ids = store.ids()
        assertEquals(500, ids.size)
        assertFalse("最早写入的先被淘汰", "t1" in ids)
        assertTrue("刚点开的必须还在", "t502" in ids)
        assertTrue("t501" in ids)
    }

    @Test
    fun `已读集合只盖住远端的未读`() {
        val store = NotifReadStore(FakePrefs(strings = mutableMapOf("notif_read_order" to """["1"]""")))
        val list = listOf(
            com.branchbase.messages.model.notificationOf("1", true, "mention", "Issue", "a", "", null, "a/b", 1L),
            com.branchbase.messages.model.notificationOf("2", true, "mention", "Issue", "b", "", null, "a/b", 2L),
        )
        assertEquals(listOf(false, true), store.apply(list).map { it.unread })
    }

    // ───────────────── 已丢弃（notif_discarded） ─────────────────

    @Test
    fun `丢弃写在 notif_discarded 上且撤销是整表替换`() {
        val prefs = FakePrefs()
        val store = NotifDiscard(prefs)
        assertEquals(emptySet<String>(), store.ids())
        store.add(listOf("d1", "d2"))
        assertEquals(listOf("notif_discarded"), prefs.writes)
        assertEquals("""["d1","d2"]""", prefs.getString("notif_discarded"))
        store.replace(setOf("d1"))
        assertEquals(setOf("d1"), store.ids())
        store.remove(listOf("d1"))
        assertEquals(emptySet<String>(), store.ids())
    }

    // ───────────────── 归档（notif_archive） ─────────────────

    private fun thread(id: String, state: String) = ArchivedThread(
        id = id, title = "标题 $id", repoFullName = "a/b", number = 1L, subjectType = "Issue",
        reason = "mention", updatedAtMs = 1L, state = state, archivedAtMs = 2L,
    )

    @Test
    fun `归档写在 notif_archive 上且 done 不会被 read 降级`() {
        val prefs = FakePrefs()
        val store = NotifArchive(prefs)
        assertEquals(emptyList<ArchivedThread>(), store.entries())
        store.put(listOf(thread("1", ArchivedThread.STATE_DONE)))
        assertEquals(listOf("notif_archive"), prefs.writes)
        assertTrue(store.entries().single().isDone)

        store.put(listOf(thread("1", ArchivedThread.STATE_READ)))
        assertTrue("done 是不可降级的终态", store.entries().single().isDone)

        // 记忆化：内容没变就不重解析（组合期每次进消息页都要读一遍）
        val before = store.entries()
        assertTrue(before === store.entries())
    }

    @Test
    fun `容量淘汰优先丢 read_保住 done`() {
        val prefs = FakePrefs()
        val store = NotifArchive(prefs)
        store.put((1..300).map { thread("r$it", ArchivedThread.STATE_READ) })
        store.put(listOf(thread("d1", ArchivedThread.STATE_DONE)))
        val entries = store.entries()
        assertEquals(300, entries.size)
        assertEquals(listOf("d1"), entries.filter { it.isDone }.map { it.id })
        assertFalse("最早的一条 read 被挤掉", entries.any { it.id == "r1" })
        assertTrue("新的 read 留着", entries.any { it.id == "r300" })
    }

    @Test
    fun `恢复未读把条目从归档里取出来`() {
        val store = NotifArchive(FakePrefs())
        store.put(listOf(thread("1", ArchivedThread.STATE_READ), thread("2", ArchivedThread.STATE_DONE)))
        val taken = store.take("1")
        assertEquals("1", taken?.id)
        assertNull("再取一次就没有了", store.take("1"))
        assertEquals(listOf("2"), store.entries().map { it.id })
    }
}
