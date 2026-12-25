package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拖动光标锁的钉子（versionCode 774）。
 *
 * 规矩只有一条：手指拖动只滚内容，光标一步不动。真机上踩的是「拖着滚，光标跑到视口底部那一行的行尾，
 * 整篇正文被横向带偏」，这里把「什么时候上锁、位移怎么算、抬手要不要摆回去」逐条钉死。
 */
class EditorDragGuardTest {

    private val slop = 24f

    private fun guard() = EditorDragGuard(slop)

    private fun EditorDragGuard.move(
        x: Float,
        y: Float,
        finger: Boolean = true,
        shift: Boolean = false,
        start: Int = 7,
        end: Int = 7,
    ): EditorDragGuard.Move = onMove(x, y, finger, shift, start, end)

    private fun EditorDragGuard.scroll(
        x: Float,
        y: Float,
        start: Int = 7,
        end: Int = 7,
    ): EditorDragGuard.Move.Scroll {
        val move = move(x, y, start = start, end = end)
        assertTrue("该上锁自己滚，却是 $move", move is EditorDragGuard.Move.Scroll)
        return move as EditorDragGuard.Move.Scroll
    }

    @Test
    fun `容差之内照常交给框架`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        assertEquals(EditorDragGuard.Move.Forward, guard.move(100f, 110f))
        // 斜着走、两轴都没到容差：直线距离 18.0 < 24
        assertEquals(EditorDragGuard.Move.Forward, guard.move(110f, 115f))
        assertFalse(guard.isLocked)
    }

    @Test
    fun `正好在容差上不算拖动`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        assertEquals(EditorDragGuard.Move.Forward, guard.move(100f, 100f + slop))
        assertFalse(guard.isLocked)
    }

    @Test
    fun `越过容差就上锁，位移从按下算起`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        // 手指往下走了 30：内容跟着往下走
        val first = guard.scroll(100f, 130f)
        assertEquals(-30f, first.dy, 0f)
        assertTrue(first.first)
        assertTrue(guard.isLocked)
    }

    @Test
    fun `上锁之后每一下各算各的`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        guard.scroll(100f, 130f)
        val second = guard.scroll(100f, 160f)
        assertEquals(-30f, second.dy, 0f)
        assertFalse(second.first)
        // 往回走：内容跟着往回
        assertEquals(10f, guard.scroll(100f, 150f).dy, 0f)
        // 横向挪动不算纵向位移
        assertEquals(0f, guard.scroll(400f, 150f).dy, 0f)
    }

    @Test
    fun `斜着挪过容差也算拖动`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        // 两轴各 20，都没到 24，但直线距离 28.3 过了
        val first = guard.scroll(120f, 120f)
        assertEquals(-20f, first.dy, 0f)
        assertTrue(first.first)
    }

    @Test
    fun `长按出来的选区不上锁`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        // 长按选中了 7..12，随后手指拖出去
        assertEquals(EditorDragGuard.Move.Forward, guard.move(100f, 200f, start = 7, end = 12))
        assertFalse(guard.isLocked)
        // 整段手势都归框架：选区接着被拖长
        assertEquals(EditorDragGuard.Move.Forward, guard.move(100f, 300f, start = 7, end = 20))
        assertFalse(guard.isLocked)
    }

    @Test
    fun `双击重选出来的选区不上锁`() {
        val guard = guard()
        // 按下时本来就有一段选区；双击把选区换到了别处并开始拖
        guard.onDown(100f, 100f, 7, 12)
        assertEquals(EditorDragGuard.Move.Forward, guard.move(100f, 200f, start = 40, end = 45))
        assertFalse(guard.isLocked)
    }

    @Test
    fun `按下时就有、没变过的选区照锁`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 12)
        // 带着选区拖动：只滚内容，选区不动
        assertTrue(guard.move(100f, 200f, start = 7, end = 12) is EditorDragGuard.Move.Scroll)
        assertTrue(guard.isLocked)
    }

    @Test
    fun `光标被挪过但没有选区照锁`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        // 框架在容差之内把光标挪到了别处（没有选区）：不是选区拖动，照锁
        assertTrue(guard.move(100f, 200f, start = 9, end = 9) is EditorDragGuard.Move.Scroll)
        assertTrue(guard.isLocked)
    }

    @Test
    fun `鼠标与触控笔不上锁`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        assertEquals(EditorDragGuard.Move.Forward, guard.move(100f, 200f, finger = false))
        assertFalse(guard.isLocked)
        assertEquals(EditorDragGuard.Move.Forward, guard.move(100f, 300f, finger = false))
    }

    @Test
    fun `按着 Shift 不上锁`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        assertEquals(EditorDragGuard.Move.Forward, guard.move(100f, 200f, shift = true))
        assertFalse(guard.isLocked)
    }

    @Test
    fun `没按下就来挪动照常交给框架`() {
        val guard = guard()
        assertEquals(EditorDragGuard.Move.Forward, guard.move(100f, 500f))
        assertFalse(guard.isLocked)
    }

    @Test
    fun `抬手时光标没动过不用摆回去`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        guard.scroll(100f, 130f)
        val finish = guard.onFinish(7, 7)
        assertTrue(finish.wasLocked)
        assertEquals(-1, finish.restoreStart)
        assertEquals(-1, finish.restoreEnd)
    }

    @Test
    fun `抬手时光标被带跑了给回上锁时的位置`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        guard.scroll(100f, 130f)
        val finish = guard.onFinish(500, 500)
        assertTrue(finish.wasLocked)
        assertEquals(7, finish.restoreStart)
        assertEquals(7, finish.restoreEnd)
    }

    @Test
    fun `上锁之后才有的选区也按上锁时的光标摆回去`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        guard.scroll(100f, 130f)
        val finish = guard.onFinish(500, 520)
        assertEquals(7, finish.restoreStart)
        assertEquals(7, finish.restoreEnd)
    }

    @Test
    fun `光标压根没有时不摆回去`() {
        val guard = guard()
        guard.onDown(100f, 100f, -1, -1)
        guard.scroll(100f, 130f, start = -1, end = -1)
        val finish = guard.onFinish(500, 500)
        assertTrue(finish.wasLocked)
        assertEquals(-1, finish.restoreStart)
        assertEquals(-1, finish.restoreEnd)
    }

    @Test
    fun `没上锁的手势抬手不摆回去`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        guard.move(100f, 110f)
        // 点按：抬手时框架把光标挪到手指处是本分
        val finish = guard.onFinish(500, 500)
        assertFalse(finish.wasLocked)
        assertEquals(-1, finish.restoreStart)
        assertEquals(-1, finish.restoreEnd)
    }

    @Test
    fun `抬手之后复位，下一次按下重新算`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        guard.scroll(100f, 130f)
        guard.onFinish(7, 7)
        assertFalse(guard.isLocked)
        // 没按下就来：照常交给框架
        assertEquals(EditorDragGuard.Move.Forward, guard.move(100f, 500f))
        // 再按一次：容差从头算，上一段上过的锁不带过来
        guard.onDown(500f, 500f, 7, 7)
        assertEquals(EditorDragGuard.Move.Forward, guard.move(500f, 510f))
        assertTrue(guard.scroll(500f, 600f).first)
    }

    @Test
    fun `上锁前后的位移加起来等于手指走过的距离`() {
        val guard = guard()
        guard.onDown(100f, 100f, 7, 7)
        var total = 0f
        var y = 100f
        repeat(40) {
            y += if (it % 3 == 0) -7f else 11f
            when (val move = guard.move(100f, y)) {
                is EditorDragGuard.Move.Scroll -> total += move.dy
                EditorDragGuard.Move.Forward -> Unit
            }
        }
        // 内容最终停在哪儿，只看手指最后在哪儿
        assertEquals(100f - y, total, 0.01f)
    }
}
