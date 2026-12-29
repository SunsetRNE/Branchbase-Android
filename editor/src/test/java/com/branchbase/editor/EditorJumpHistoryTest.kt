package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 位置历史（versionCode 831）的钉子：两摞位置怎么记、怎么走、什么时候作废。
 *
 * 纯逻辑，不碰 Android 运行时；接线（转到行 / 搜索 / 句柄 / 文件页）在 `EditorJumpHistoryWiringTest` 与
 * `FileEditorPositionHistoryTest` 里按源码钉。
 */
class EditorJumpHistoryTest {

    @Test
    fun `跳走之前的位置能回退，退回来之后能再前进`() {
        val history = EditorJumpHistory()
        assertFalse(history.canGoBack)
        assertFalse(history.canGoForward)
        assertNull("没有可回退的：返回 null，当前位置也不该压进往前那一摞", history.back(current = 10))
        assertNull("没有可前进的：返回 null", history.forward(current = 10))
        assertFalse(history.canGoForward)

        history.record(10) // 从 10 跳到 30
        history.record(30) // 从 30 跳到 50
        assertTrue(history.canGoBack)
        assertFalse(history.canGoForward)

        assertEquals(30, history.back(current = 50))
        assertEquals(10, history.back(current = 30))
        assertFalse(history.canGoBack)
        assertTrue(history.canGoForward)

        assertEquals(30, history.forward(current = 10))
        assertEquals(50, history.forward(current = 30))
        assertFalse(history.canGoForward)
        assertTrue(history.canGoBack)
    }

    @Test
    fun `新跳一次清掉往前那一摞`() {
        val history = EditorJumpHistory()
        history.record(10) // 从 10 跳到 30
        assertEquals(10, history.back(current = 30)) // 退回到 10：往回那一摞弹空，往前那一摞是 30
        assertTrue(history.canGoForward)

        history.record(10) // 退回来之后又从 10 跳走：历史从这里分叉
        assertFalse(history.canGoForward)
        assertEquals(10, history.back(current = 60))
    }

    @Test
    fun `自己挪了光标也清掉往前那一摞，往回那一摞留着`() {
        val history = EditorJumpHistory()
        history.record(10) // 10 → 30
        history.record(30) // 30 → 50
        assertEquals(30, history.back(current = 50)) // 退到 30：往回那一摞还剩 10，往前那一摞是 50
        history.branch()
        assertFalse(history.canGoForward)
        assertTrue(history.canGoBack)
        assertEquals(10, history.back(current = 99))
    }

    @Test
    fun `同一个位置不重复记`() {
        val history = EditorJumpHistory()
        history.record(10)
        history.record(10)
        assertEquals(10, history.back(current = 30))
        assertFalse(history.canGoBack)
    }

    @Test
    fun `每一摞最多记 capacity 个，最旧的先掉`() {
        val history = EditorJumpHistory(capacity = 3)
        listOf(1, 2, 3, 4, 5).forEach { history.record(it) }
        assertEquals(5, history.back(current = 6))
        assertEquals(4, history.back(current = 5))
        assertEquals(3, history.back(current = 4))
        assertFalse(history.canGoBack)
    }

    @Test
    fun `正文变了记着的位置跟着挪`() {
        val history = EditorJumpHistory()
        history.record(5) // 改动点之前：不动
        history.record(13) // 落在被换掉的那一段里：夹到新内容之后
        history.record(20) // 改动点之后：跟着挪
        history.shift(start = 10, removed = 5, inserted = 2) // 10..15 换成 2 个字符
        assertEquals(17, history.back(current = 99))
        assertEquals(12, history.back(current = 99))
        assertEquals(5, history.back(current = 99))
        assertFalse(history.canGoBack)
    }

    @Test
    fun `只插入不改动的位置不动，往后的整体挪`() {
        val history = EditorJumpHistory()
        history.record(10) // 正好在插入点上：不动
        history.record(11)
        history.record(15)
        history.shift(start = 10, removed = 0, inserted = 5)
        assertEquals(20, history.back(current = 99))
        assertEquals(16, history.back(current = 99))
        assertEquals(10, history.back(current = 99))
    }

    @Test
    fun `只删除时落在被删那段里的位置夹到删除点`() {
        val history = EditorJumpHistory()
        history.record(8)
        history.record(12) // 被删掉的那一段里
        history.record(20)
        history.shift(start = 10, removed = 4, inserted = 0)
        assertEquals(16, history.back(current = 99))
        assertEquals(10, history.back(current = 99))
        assertEquals(8, history.back(current = 99))
    }

    @Test
    fun `往前那一摞里的位置也跟着挪`() {
        val history = EditorJumpHistory()
        history.record(10)
        assertEquals(10, history.back(current = 30)) // 往前那一摞里是 30
        history.shift(start = 0, removed = 0, inserted = 4) // 开头插了 4 个字符
        assertEquals(34, history.forward(current = 10))
    }

    @Test
    fun `换了一篇正文两摞都清空`() {
        val history = EditorJumpHistory()
        history.record(10)
        history.back(current = 30)
        history.clear()
        assertFalse(history.canGoBack)
        assertFalse(history.canGoForward)
    }
}
