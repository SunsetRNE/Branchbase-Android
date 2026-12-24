package com.branchbase.editor

import com.branchbase.editor.SymbolBarGesture.Release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 符号栏手势的单测（versionCode 734）。密度取 1、触摸阈值取 8，于是 1dp = 1px。
 *
 * 钉的是清单 §3.5 的三条：上下拖动展开 / 收起且夹在两档之间、拖动期间按键不插入字符、
 * 在按键上与在标签栏空白处都能起拖。
 */
class SymbolBarGestureTest {

    private val geometry = SymbolBarGeometry(density = 1f)

    private fun gesture() = SymbolBarGesture(geometry, touchSlop = 8f)

    @Test
    fun `没怎么动就抬手算点按`() {
        val gesture = gesture()
        gesture.down(keyIndex = 3, x = 100f, y = 500f, height = 48f)
        assertEquals(3, gesture.pressedKey)
        assertNull(gesture.move(103f, 503f))
        assertEquals(Release.Tap(3), gesture.up())
        assertEquals(-1, gesture.pressedKey)
    }

    @Test
    fun `上下拖动时栏顶跟手`() {
        val gesture = gesture()
        gesture.down(keyIndex = 3, x = 100f, y = 500f, height = 48f)
        assertNull("还没超过触摸阈值，栏不动", gesture.move(100f, 495f))
        assertFalse(gesture.isDragging)
        // 手指往上走了 20：栏从 48 长到 68
        assertEquals(68f, gesture.move(100f, 480f)!!, 0.01f)
        assertTrue(gesture.isDragging)
        assertEquals("拖动期间那个键保持按下高亮", 3, gesture.pressedKey)
        // 68 离收起态（48）比离展开态（160）近
        assertEquals(Release.DragEnd(48f), gesture.up())
    }

    @Test
    fun `拖动期间不产生点按`() {
        val gesture = gesture()
        gesture.down(keyIndex = 5, x = 100f, y = 500f, height = 48f)
        gesture.move(100f, 400f)
        val release = gesture.up()
        assertFalse(release is Release.Tap)
        assertEquals(Release.DragEnd(160f), release)
    }

    @Test
    fun `拖到头就停在那一档`() {
        val gesture = gesture()
        gesture.down(keyIndex = 3, x = 100f, y = 500f, height = 48f)
        // 手指往上走了 200，栏最多长到 160
        assertEquals(160f, gesture.move(100f, 300f)!!, 0.01f)
        assertEquals(Release.DragEnd(160f), gesture.up())
    }

    @Test
    fun `从展开态往下拖回到收起态`() {
        val gesture = gesture()
        gesture.down(keyIndex = 2, x = 100f, y = 500f, height = 160f)
        assertEquals(100f, gesture.move(100f, 560f)!!, 0.01f)
        assertEquals(Release.DragEnd(48f), gesture.up())
    }

    @Test
    fun `拖过头再往回走栏立刻跟着回`() {
        val gesture = gesture()
        gesture.down(keyIndex = 3, x = 100f, y = 500f, height = 48f)
        assertEquals(160f, gesture.move(100f, 300f)!!, 0.01f)
        assertEquals(160f, gesture.move(100f, 280f)!!, 0.01f)
        // 往回走了 10：栏立刻缩 10，而不是先把多拖的那一截走完
        assertEquals(150f, gesture.move(100f, 290f)!!, 0.01f)
    }

    @Test
    fun `斜着走以纵向为准算拖动`() {
        val gesture = gesture()
        gesture.down(keyIndex = 3, x = 100f, y = 500f, height = 48f)
        assertEquals(58f, gesture.move(108f, 490f)!!, 0.01f)
    }

    @Test
    fun `横向滑走这次按键作废`() {
        val gesture = gesture()
        gesture.down(keyIndex = 2, x = 100f, y = 500f, height = 48f)
        assertNull(gesture.move(130f, 502f))
        assertEquals(-1, gesture.pressedKey)
        assertFalse(gesture.isDragging)
        assertEquals(Release.Nothing, gesture.up())
    }

    @Test
    fun `横向滑走之后不会再变成拖动`() {
        val gesture = gesture()
        gesture.down(keyIndex = 2, x = 100f, y = 500f, height = 48f)
        gesture.move(130f, 502f)
        assertNull(gesture.move(130f, 400f))
        assertFalse(gesture.isDragging)
    }

    @Test
    fun `按在标签栏空白处也能拖`() {
        val gesture = gesture()
        gesture.down(keyIndex = -1, x = 100f, y = 500f, height = 160f)
        assertEquals(120f, gesture.move(100f, 540f)!!, 0.01f)
        assertEquals(-1, gesture.pressedKey)
        // 120 离展开态（160）比离收起态（48）近
        assertEquals(Release.DragEnd(160f), gesture.up())
    }

    @Test
    fun `按在标签栏空白处不拖就抬手什么都不发生`() {
        val gesture = gesture()
        gesture.down(keyIndex = -1, x = 100f, y = 500f, height = 160f)
        assertEquals(Release.Nothing, gesture.up())
    }

    @Test
    fun `手势被打断时栏回到起拖时的高度`() {
        val gesture = gesture()
        gesture.down(keyIndex = 3, x = 100f, y = 500f, height = 48f)
        gesture.move(100f, 450f)
        assertEquals(48f, gesture.cancel()!!, 0.01f)
        assertEquals(-1, gesture.pressedKey)
        assertFalse(gesture.isDragging)
    }

    @Test
    fun `没拖动就被打断不用恢复高度`() {
        val gesture = gesture()
        gesture.down(keyIndex = 3, x = 100f, y = 500f, height = 48f)
        assertNull(gesture.cancel())
    }

    @Test
    fun `没按下手势就不响应`() {
        val gesture = gesture()
        assertNull(gesture.move(1f, 1f))
        assertEquals(Release.Nothing, gesture.up())
        assertNull(gesture.cancel())
    }
}
