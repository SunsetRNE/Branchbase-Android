package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 撤销 / 重做编辑栈的钉子（versionCode 729）。
 *
 * 并错了、撤销到底了还能撤、清不掉重做栈 —— 这些编译都不报，现象是「撤销一次只退一个字符」
 * 「撤销把文本弄乱」「重做出幽灵修改」，只有用起来才知道，所以按纯逻辑钉住。
 */
class EditorHistoryTest {

    private fun typed(start: Int, text: String): EditorHistory.Edit = EditorHistory.Edit(
        start = start,
        removed = "",
        inserted = text,
        selectionBefore = start,
        selectionAfter = start + text.length,
        typing = EditorHistory.isTyping("", text),
    )

    @Test
    fun `空栈没有可撤销也没有可重做`() {
        val history = EditorHistory()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertNull(history.undo())
        assertNull(history.redo())
    }

    @Test
    fun `记一条后能撤销再重做`() {
        val history = EditorHistory()
        val edit = EditorHistory.Edit(start = 5, removed = "old", inserted = "new", selectionBefore = 4, selectionAfter = 8)
        history.record(edit, merge = false)
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)

        assertEquals(edit, history.undo())
        assertFalse("撤销到底就没有可撤销的了", history.canUndo)
        assertTrue(history.canRedo)

        assertEquals(edit, history.redo())
        assertTrue(history.canUndo)
        assertFalse("重做到底就没有可重做的了", history.canRedo)
    }

    @Test
    fun `撤销之后有新编辑就清空重做栈`() {
        val history = EditorHistory()
        history.record(EditorHistory.Edit(0, "", "a", 0, 1), merge = false)
        history.undo()
        assertTrue(history.canRedo)
        history.record(EditorHistory.Edit(0, "", "b", 0, 1), merge = false)
        assertFalse("新编辑之后不能再重做旧的", history.canRedo)
        assertEquals("b", history.undo()?.inserted)
    }

    @Test
    fun `连续打字并成一条`() {
        val history = EditorHistory()
        history.record(typed(0, "a"), merge = true)
        history.record(typed(1, "b"), merge = true)
        history.record(typed(2, "c"), merge = true)
        val undone = history.undo()
        assertEquals(0, undone?.start)
        assertEquals("", undone?.removed)
        assertEquals("abc", undone?.inserted)
        assertEquals("光标回到整串开始之前", 0, undone?.selectionBefore)
        assertEquals(3, undone?.selectionAfter)
        assertFalse("一次撤销退完整串", history.canUndo)
    }

    @Test
    fun `换行不并进上一条`() {
        val history = EditorHistory()
        history.record(typed(0, "a"), merge = true)
        history.record(typed(1, "\n"), merge = true)
        assertEquals("\n", history.undo()?.inserted)
        assertEquals("a", history.undo()?.inserted)
    }

    @Test
    fun `粘贴进来的一长串不与后面的打字并成一条`() {
        val history = EditorHistory()
        history.record(EditorHistory.Edit(0, "", "xyz", 0, 3), merge = true)
        history.record(typed(3, "a"), merge = true)
        assertEquals("a", history.undo()?.inserted)
        assertEquals("xyz", history.undo()?.inserted)
    }

    @Test
    fun `替换选区不与后面的打字并成一条`() {
        val history = EditorHistory()
        history.record(EditorHistory.Edit(0, "old", "n", 0, 1), merge = true)
        history.record(typed(1, "e"), merge = true)
        assertEquals("e", history.undo()?.inserted)
        assertEquals("old", history.undo()?.removed)
    }

    @Test
    fun `连续退格并成一条`() {
        val history = EditorHistory()
        // "abcd" 光标在末尾，连按三次退格
        history.record(EditorHistory.Edit(3, "d", "", 4, 3), merge = true)
        history.record(EditorHistory.Edit(2, "c", "", 3, 2), merge = true)
        history.record(EditorHistory.Edit(1, "b", "", 2, 1), merge = true)
        val undone = history.undo()
        assertEquals(1, undone?.start)
        assertEquals("bcd", undone?.removed)
        assertEquals("", undone?.inserted)
        assertEquals("光标回到整串开始之前", 4, undone?.selectionBefore)
        assertEquals(1, undone?.selectionAfter)
        assertFalse(history.canUndo)
    }

    @Test
    fun `连续向后删除并成一条`() {
        val history = EditorHistory()
        // "abcd" 光标在 1，连按两次 Delete
        history.record(EditorHistory.Edit(1, "b", "", 1, 1), merge = true)
        history.record(EditorHistory.Edit(1, "c", "", 1, 1), merge = true)
        val undone = history.undo()
        assertEquals(1, undone?.start)
        assertEquals("bc", undone?.removed)
        assertFalse(history.canUndo)
    }

    @Test
    fun `退格与向后删除不互相并`() {
        val history = EditorHistory()
        history.record(EditorHistory.Edit(2, "c", "", 3, 2), merge = true)
        // 位置不同、也不相邻：这是两次独立的删除
        history.record(EditorHistory.Edit(0, "a", "", 0, 0), merge = true)
        assertEquals("a", history.undo()?.removed)
        assertEquals("c", history.undo()?.removed)
    }

    @Test
    fun `merge 为 false 时不并`() {
        val history = EditorHistory()
        history.record(typed(0, "a"), merge = false)
        history.record(typed(1, "b"), merge = false)
        assertEquals("b", history.undo()?.inserted)
        assertEquals("a", history.undo()?.inserted)
    }

    @Test
    fun `什么都没改不记`() {
        val history = EditorHistory()
        history.record(EditorHistory.Edit(3, "", "", 3, 3), merge = true)
        assertFalse(history.canUndo)
    }

    @Test
    fun `超过上限丢最旧的一条`() {
        val history = EditorHistory()
        val total = EditorHistory.MAX_ENTRIES + 1
        repeat(total) { index -> history.record(EditorHistory.Edit(0, "", "e$index", 0, 1), merge = false) }
        repeat(EditorHistory.MAX_ENTRIES) { history.undo() }
        assertFalse("最旧的那条已经被丢掉，撤销到底了", history.canUndo)
    }

    @Test
    fun `clear 之后两栈都空`() {
        val history = EditorHistory()
        history.record(EditorHistory.Edit(0, "", "a", 0, 1), merge = false)
        history.record(EditorHistory.Edit(1, "", "b", 1, 2), merge = false)
        history.undo()
        history.clear()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
    }

    @Test
    fun `isTyping 的判据`() {
        assertTrue(EditorHistory.isTyping("", "a"))
        assertTrue(EditorHistory.isTyping("", "中"))
        assertFalse("换行单独成一条", EditorHistory.isTyping("", "\n"))
        assertFalse("一次插一长串不算打字", EditorHistory.isTyping("", "ab"))
        assertFalse("替换选区不算打字", EditorHistory.isTyping("x", "a"))
        assertFalse(EditorHistory.isTyping("", ""))
    }
}
