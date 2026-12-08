package com.branchbase.uikit.rail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 注册表合并与槽位的**纯函数**钉子。
 *
 * 合并函数是泛型的，所以这里用文件级的最小数据类当注册项（不碰图标与内容槽），
 * 钉住全部规则：跨宿主去重、顺序稳定、缺席不留痕、固定槽位、槽位溢出与「更多」的顺序。
 */
class SideRailRegistryTest {

    // ── 跨宿主去重 ──

    @Test
    fun `同一 id 只画一次_取第一次出现的那个`() {
        val first = Item("data", owner = "translate")
        val second = Item("data", owner = "git")
        val merged = mergeRailItems(
            previousIds = emptyList(),
            sources = listOf(listOf(first), listOf(second)),
            idOf = { it.id },
        )
        assertEquals(listOf(first), merged)
    }

    // ── 顺序稳定 ──

    @Test
    fun `新声明的追加在列尾_不打乱已有顺序`() {
        val a = Item("a")
        val b = Item("b")
        val c = Item("c")
        // 第一次：a、b
        val first = mergeRailItems(emptyList(), listOf(listOf(a, b))) { it.id }
        assertEquals(listOf(a, b), first)
        // 第二个宿主加了 c：c 追加在列尾，a、b 不动
        val second = mergeRailItems(first.map { it.id }, listOf(listOf(a, b), listOf(c))) { it.id }
        assertEquals(listOf(a, b, c), second)
        // 第一个宿主的声明顺序变了也不打乱（按 previousIds 保持原位）
        val third = mergeRailItems(second.map { it.id }, listOf(listOf(b, a), listOf(c))) { it.id }
        assertEquals(listOf(a, b, c), third)
    }

    @Test
    fun `previousIds 里的 id 不再声明时直接消失_不留占位`() {
        val a = Item("a")
        val b = Item("b")
        val merged = mergeRailItems(listOf("a", "b"), listOf(listOf(b))) { it.id }
        assertEquals("缺席不留痕：不画占位、不留空槽", listOf(b), merged)
    }

    @Test
    fun `一个宿主整体消失_另一个宿主不受影响`() {
        val translate = Item("translate.data")
        val git = Item("git.graph")
        val both = mergeRailItems(emptyList(), listOf(listOf(translate), listOf(git))) { it.id }
        assertEquals(listOf(translate, git), both)
        // 翻译那部分整体消失：Git 的那一枚位置不变
        val gitOnly = mergeRailItems(both.map { it.id }, listOf(listOf(git))) { it.id }
        assertEquals(listOf(git), gitOnly)
    }

    @Test
    fun `全部不声明时合并结果为空`() {
        assertEquals(emptyList<Item>(), mergeRailItems(listOf("a"), emptyList<List<Item>>()) { it.id })
    }

    // ── ③ 段槽位 ──

    @Test
    fun `pinned 恒占位_此刻不画也留空槽`() {
        val retry = Item("retry", pinned = true, present = false)
        val pull = Item("pull")
        val layout = layoutRailActions(
            sources = listOf(listOf(retry, pull)),
            idOf = { it.id },
            pinnedOf = { it.pinned },
            presentOf = { it.present },
            overflowOf = { it.overflow },
        )
        assertEquals("固定槽位占位不画图标，段高不变", listOf(null, pull), layout.slots)
        assertEquals(emptyList<Item>(), layout.overflow)
    }

    @Test
    fun `非 pinned 且此刻不画的_既不占槽也不进更多`() {
        val hidden = Item("hidden", present = false)
        val pull = Item("pull")
        val layout = layoutRailActions(
            sources = listOf(listOf(hidden, pull)),
            idOf = { it.id },
            pinnedOf = { it.pinned },
            presentOf = { it.present },
            overflowOf = { it.overflow },
        )
        assertEquals(listOf(pull), layout.slots)
        assertEquals(emptyList<Item>(), layout.overflow)
    }

    @Test
    fun `超过槽位上限时_低频的先进更多`() {
        val pull = Item("pull")
        val push = Item("push")
        val commit = Item("commit")
        val clear = Item("clear", overflow = true)
        val refresh = Item("refresh", overflow = true)
        val layout = layoutRailActions(
            sources = listOf(listOf(pull, push, commit), listOf(clear, refresh)),
            idOf = { it.id },
            pinnedOf = { it.pinned },
            presentOf = { it.present },
            overflowOf = { it.overflow },
            maxSlots = 4,
        )
        assertEquals(listOf(pull, push, commit, clear), layout.slots)
        assertEquals(listOf(refresh), layout.overflow)
    }

    @Test
    fun `默认上限是六个动作位`() {
        // 495：仓库页把顶栏的「分支切换」「刷新」挪进动作段后，Git 的 5 枚 + 翻译宿主那一枚固定槽位
        // 都要放得下 —— 默认上限从 4 改成 6（规则本身一个字没改）。
        val items = (1..7).map { Item("a$it") }
        val layout = layoutRailActions(
            sources = listOf(items),
            idOf = { it.id },
            pinnedOf = { it.pinned },
            presentOf = { it.present },
            overflowOf = { it.overflow },
        )
        assertEquals(items.take(6), layout.slots)
        assertEquals(listOf(items[6]), layout.overflow)
    }

    @Test
    fun `放不下的先取 overflow 标记的_再按声明顺序`() {
        val a = Item("a")
        val b = Item("b")
        val c = Item("c")
        val low = Item("low", overflow = true)
        val layout = layoutRailActions(
            sources = listOf(listOf(a, b, c, low)),
            idOf = { it.id },
            pinnedOf = { it.pinned },
            presentOf = { it.present },
            overflowOf = { it.overflow },
            maxSlots = 2,
        )
        assertEquals(listOf(a, b), layout.slots)
        // 放不下的是 c 与 low：先 low（低频），再 c（声明顺序）
        assertEquals(listOf(low, c), layout.overflow)
    }

    @Test
    fun `固定槽位与普通动作合并后仍不超过槽位上限`() {
        val retry = Item("retry", pinned = true, present = false)
        val a = Item("a")
        val b = Item("b")
        val c = Item("c")
        val d = Item("d")
        val layout = layoutRailActions(
            sources = listOf(listOf(retry, a, b, c, d)),
            idOf = { it.id },
            pinnedOf = { it.pinned },
            presentOf = { it.present },
            overflowOf = { it.overflow },
            maxSlots = 4,
        )
        assertEquals("pinned 算一个位", 4, layout.slots.size)
        assertEquals(listOf(null, a, b, c), layout.slots)
        assertEquals(listOf(d), layout.overflow)
    }

    @Test
    fun `pinned 超过槽位上限的部分进更多`() {
        val p1 = Item("p1", pinned = true)
        val p2 = Item("p2", pinned = true)
        val p3 = Item("p3", pinned = true)
        val layout = layoutRailActions(
            sources = listOf(listOf(p1, p2, p3)),
            idOf = { it.id },
            pinnedOf = { it.pinned },
            presentOf = { it.present },
            overflowOf = { it.overflow },
            maxSlots = 2,
        )
        assertEquals(listOf(p1, p2), layout.slots)
        assertEquals(listOf(p3), layout.overflow)
    }

    @Test
    fun `两个宿主的动作合并时同样按 id 去重`() {
        val pull = Item("pull", owner = "git")
        val dup = Item("pull", owner = "translate")
        val layout = layoutRailActions(
            sources = listOf(listOf(dup), listOf(pull)),
            idOf = { it.id },
            pinnedOf = { it.pinned },
            presentOf = { it.present },
            overflowOf = { it.overflow },
        )
        assertEquals(listOf(dup), layout.slots)
    }

    // ── ② 段是否需要滚动 ──

    @Test
    fun `不足一屏不滚_超过一屏才滚`() {
        assertFalse(railComponentsNeedScroll(count = 0, cellHeightDp = 52, availableDp = 300))
        assertFalse(railComponentsNeedScroll(count = 4, cellHeightDp = 52, availableDp = 300))
        assertTrue(railComponentsNeedScroll(count = 8, cellHeightDp = 52, availableDp = 300))
        assertFalse("刚好一屏不算超过", railComponentsNeedScroll(count = 5, cellHeightDp = 52, availableDp = 260))
    }
}

/**
 * 最小注册项（文件级：反引号中文方法名里声明类，在 locale 不是 UTF-8 的机器上
 * 会让编译器写 class 文件时直接失败）。
 */
private data class Item(
    val id: String,
    val owner: String = "",
    val pinned: Boolean = false,
    val present: Boolean = true,
    val overflow: Boolean = false,
)
