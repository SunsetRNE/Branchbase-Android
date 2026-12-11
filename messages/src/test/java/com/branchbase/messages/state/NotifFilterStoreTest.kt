package com.branchbase.messages.state

import com.branchbase.messages.MessagePrefs
import com.branchbase.messages.model.NotifCategory
import com.branchbase.messages.model.NotifFocus
import com.branchbase.messages.model.NotifList
import com.branchbase.messages.model.NotifRange
import com.branchbase.messages.model.NotifSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 筛选与视图的持久化钉子（versionCode 513 / M6 随 `NotifFilterStore` 从壳搬进来）。
 *
 * ## 防的是什么
 *
 * 1. **键名与账号分桶**：键是 `notif_filters:<账号>` / `notif_views:<账号>`，改前缀或去掉账号
 *    就是丢用户数据 / 切账号互相污染（规格 §8 风险 3）；
 * 2. **按账号隔离**：A 号的筛选不能出现在 B 号那一桶里；
 * 3. **枚举按 `name` 存、认不出的回落**：后端 / 版本增删枚举时不该让整份设置作废。
 */
class NotifFilterStoreTest {

    private class FakePrefs : MessagePrefs {
        val store = mutableMapOf<String, String?>()
        val writes = mutableListOf<String>()
        override fun getString(key: String): String? = store[key]
        override fun getStringSet(key: String): Set<String>? = null
        override fun putString(key: String, value: String?) {
            writes += key
            store[key] = value
        }
    }

    private val prefs = FakePrefs()

    @Test
    fun `键名带账号且逐字不变`() {
        NotifFilterStore.save(prefs, "github.com|octocat", NotifFilterStore.State())
        NotifFilterStore.saveTasks(prefs, "github.com|octocat", emptyList())
        assertEquals(listOf("notif_filters:github.com|octocat", "notif_views:github.com|octocat"), prefs.writes)
    }

    @Test
    fun `筛选口径往返不丢维度`() {
        val state = NotifFilterStore.State(
            category = NotifCategory.PARTICIPATING,
            focus = setOf(NotifFocus.REVIEW, NotifFocus.UNRESOLVED),
            types = setOf("PullRequest", "Issue"),
            range = NotifRange.WEEK,
            sort = NotifSort.REVIEW_FIRST,
            list = NotifList.PR,
            task = "待我审批",
        )
        NotifFilterStore.save(prefs, "a", state)
        assertEquals(state, NotifFilterStore.load(prefs, "a"))
    }

    @Test
    fun `按账号分桶`() {
        NotifFilterStore.save(prefs, "a", NotifFilterStore.State(category = NotifCategory.ALL, types = setOf("Release")))
        // B 号没存过：拿到的是默认口径，不是 A 号那份
        assertEquals(NotifFilterStore.State(), NotifFilterStore.load(prefs, "b"))
        assertEquals(setOf("Release"), NotifFilterStore.load(prefs, "a").types)
    }

    @Test
    fun `认不出的枚举值回落到默认而不是整份作废`() {
        prefs.putString(
            "notif_filters:a",
            """{"category":"FUTURE","focus":["REPLY","FUTURE_FOCUS"],"types":["Issue"],"range":"WEEK","sort":"NEWEST","list":"FUTURE_LIST","task":null}""",
        )
        val state = NotifFilterStore.load(prefs, "a")
        assertEquals(NotifCategory.UNREAD, state.category)
        assertEquals(setOf(NotifFocus.REPLY), state.focus)
        assertEquals(setOf("Issue"), state.types)
        assertEquals(NotifRange.WEEK, state.range)
        assertNull("认不出的列表名回落到「没有应用」", state.list)
    }

    @Test
    fun `待办任务往返且认不出的整条丢掉`() {
        val task = NotifFilterStore.SavedTask(
            name = "待我审批",
            category = NotifCategory.UNREAD,
            focus = setOf(NotifFocus.REVIEW),
            types = setOf("PullRequest"),
            range = NotifRange.TODAY,
            sort = NotifSort.NEWEST,
            labels = setOf("bug"),
            milestone = "v1",
        )
        NotifFilterStore.saveTasks(prefs, "a", listOf(task))
        assertEquals(listOf(task), NotifFilterStore.tasks(prefs, "a"))
        // 另一条枚举认不出的任务：整条丢掉，存下的那条照旧
        prefs.putString(
            "notif_views:a",
            """[{"name":"坏","category":"FUTURE","focus":[],"types":[],"range":"ALL","sort":"NEWEST"},${prefs.store["notif_views:a"]!!.removePrefix("[").removeSuffix("]")}]""",
        )
        val tasks = NotifFilterStore.tasks(prefs, "a")
        assertEquals(listOf("待我审批"), tasks.map { it.name })
    }

    @Test
    fun `没有存过就是默认口径`() {
        assertEquals(NotifFilterStore.State(), NotifFilterStore.load(prefs, "nobody"))
        assertTrue(NotifFilterStore.tasks(prefs, "nobody").isEmpty())
    }
}
