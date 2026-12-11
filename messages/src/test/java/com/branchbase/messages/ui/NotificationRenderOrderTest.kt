package com.branchbase.messages.ui

import com.branchbase.messages.model.NotifLayout
import com.branchbase.messages.model.notificationOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刷选 / 区间选择的「渲染顺序 ↔ 渲染 item」映射。
 *
 * 历史：分组布局下 LazyColumn 的 item 曾是**分组容器**，而刷选用的顺序表里只有通知 id ——
 * 指针只能拿到容器 key，于是三种分组布局下「长按拖动刷选」永远匹配不上（划过即选中失效，无报错）。
 *
 * 420（M2 415，review #4 P1-9b）把分组拆成**组头一条 item + 每行一条 item**，映射跟着变：
 * 行 key = 通知 id → 它自己；组头 key 仍映射整组（拖过组头 = 选中整组，保留旧的容器语义）。
 * 本文件同时钉住「组头覆盖整组」与「组内 id 在渲染顺序里连续」—— 后者是多选区间能成立的前提。
 */
class NotificationRenderOrderTest {

    private fun n(id: String, repo: String, url: String = "https://api.github.com/repos/$repo/issues/1") =
        notificationOf(
            id = id,
            unread = true,
            reason = "subscribed",
            subjectType = "Issue",
            title = "标题 $id",
            url = url,
            latestCommentUrl = null,
            repoFullName = repo,
            updatedAtMs = 1L,
        )

    private val list = listOf(
        n("1", "a/b"),
        n("2", "c/d"),
        n("3", "a/b"),
        n("4", "c/d", url = "https://api.github.com/repos/c/d/issues/9"),
    )

    @Test
    fun `平铺布局的渲染行 key 就是通知 id`() {
        val map = renderKeyToIds(list, NotifLayout.FLAT)
        assertEquals(listOf("1"), map["1"])
        assertEquals(listOf("4"), map["4"])
        assertEquals(listOf("1", "2", "3", "4"), renderOrderIds(list, NotifLayout.FLAT))
    }

    @Test
    fun `按仓库分组：组头映射整组、每行映射自己`() {
        val map = renderKeyToIds(list, NotifLayout.GROUP_BY_REPO)
        assertEquals(listOf("1", "3"), map["repo:a/b"])
        assertEquals(listOf("2", "4"), map["repo:c/d"])
        assertEquals(listOf("1"), map["1"])
        assertEquals(listOf("4"), map["4"])
    }

    @Test
    fun `按主题合并：组头映射同主题的 id、每行映射自己`() {
        val map = renderKeyToIds(list, NotifLayout.MERGE_BY_THREAD)
        // 1 与 3 同仓库同主题（默认 url 相同）；2 与 4 主题不同
        assertEquals(listOf("1", "3"), map["thread:https://api.github.com/repos/a/b/issues/1"])
        assertEquals(listOf("2"), map["thread:https://api.github.com/repos/c/d/issues/1"])
        assertEquals(listOf("4"), map["thread:https://api.github.com/repos/c/d/issues/9"])
        assertEquals(listOf("2"), map["2"])
    }

    @Test
    fun `两级折叠：仓库组头与主题组头各映射自己的范围、单行主题没有组头`() {
        val map = renderKeyToIds(list, NotifLayout.TWO_LEVEL)
        assertEquals(listOf("1", "3"), map["l2repo:a/b"])
        assertEquals(listOf("2", "4"), map["l2repo:c/d"])
        assertEquals(
            listOf("1", "3"),
            map["l2thread:a/b|https://api.github.com/repos/a/b/issues/1"],
        )
        // c/d 的两个主题都只有一行 —— 列表里没有主题组头，这里也不许凭空造一个
        assertTrue(map.keys.none { it.startsWith("l2thread:c/d|") })
        assertEquals(listOf("3"), map["3"])
    }

    @Test
    fun `每条通知都是自己的行 item`() {
        for (layout in NotifLayout.entries) {
            val map = renderKeyToIds(list, layout)
            for (id in list.map { it.id }) {
                assertEquals("layout=$layout id=$id", listOf(id), map[id])
            }
        }
    }

    @Test
    fun `组头覆盖整组且组内 id 在渲染顺序里连续`() {
        for (layout in NotifLayout.entries) {
            val order = renderOrderIds(list, layout)
            val idSet = order.toSet()
            val map = renderKeyToIds(list, layout)
            val headerKeys = map.keys.filterNot { it in idSet }
            if (layout == NotifLayout.FLAT) {
                assertTrue("平铺布局不该有组头", headerKeys.isEmpty())
                continue
            }
            assertTrue("layout=$layout 至少应有一个组头", headerKeys.isNotEmpty())
            assertEquals(
                "layout=$layout 组头合起来应覆盖全部 id",
                idSet,
                headerKeys.flatMap { map.getValue(it) }.toSet(),
            )
            for (key in headerKeys) {
                val positions = map.getValue(key).map { order.indexOf(it) }.sorted()
                assertEquals(
                    "layout=$layout key=$key 组内 id 在渲染顺序里必须连续（区间选择依赖它）",
                    (positions.first()..positions.last()).toList(),
                    positions,
                )
            }
        }
    }
}
