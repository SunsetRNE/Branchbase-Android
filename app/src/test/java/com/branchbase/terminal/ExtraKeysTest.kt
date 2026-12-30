package com.branchbase.terminal

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExtraKey] / [ExtraKeys] 的钉子：每枚键的 Android keyCode、libvterm 键码、字符三者互相对得上，
 * 排布是「两行各八键、单行十六键、方向键倒 T」。
 *
 * 放在 `:app` 的单测里是因为 CI 的 android job 只跑 `:app` 的单测（与 [PromptEraseRestorerTest] 同款理由）；
 * 被测类是纯数据，`VTermKey` 与 `KeyEvent` 的常量都是编译期常量，`:terminal` 在 debug 通道的依赖里。
 */
class ExtraKeysTest {

    @Test
    fun `功能键的 Android keyCode 与 KeyEvent 常量一致`() {
        val expected = mapOf(
            ExtraKey.ESC to KeyEvent.KEYCODE_ESCAPE,
            ExtraKey.TAB to KeyEvent.KEYCODE_TAB,
            ExtraKey.HOME to KeyEvent.KEYCODE_MOVE_HOME,
            ExtraKey.END to KeyEvent.KEYCODE_MOVE_END,
            ExtraKey.PAGE_UP to KeyEvent.KEYCODE_PAGE_UP,
            ExtraKey.PAGE_DOWN to KeyEvent.KEYCODE_PAGE_DOWN,
            ExtraKey.UP to KeyEvent.KEYCODE_DPAD_UP,
            ExtraKey.DOWN to KeyEvent.KEYCODE_DPAD_DOWN,
            ExtraKey.LEFT to KeyEvent.KEYCODE_DPAD_LEFT,
            ExtraKey.RIGHT to KeyEvent.KEYCODE_DPAD_RIGHT,
        )
        expected.forEach { (key, keyCode) ->
            assertEquals(key.name, keyCode, key.androidKeyCode)
        }
        val distinct = expected.values.distinct()
        assertEquals("keyCode 不能撞（撞了会发错键）", expected.size, distinct.size)
    }

    @Test
    fun `字符键与修饰键不按 keyCode 合成`() {
        // `|` 与 `~` 的 KEYCODE 是隐藏常量，编译期就找不到 —— 四个字符键都走「一批字符」的事件。
        listOf(ExtraKey.MINUS, ExtraKey.SLASH, ExtraKey.PIPE, ExtraKey.TILDE, ExtraKey.CTRL, ExtraKey.ALT).forEach { key ->
            assertEquals(key.name, KeyEvent.KEYCODE_UNKNOWN, key.androidKeyCode)
        }
    }

    @Test
    fun `功能键的 vterm 键码与 libvterm 的 VTERM_KEY 枚举一致`() {
        // vterm.h 的 VTermKey（termlib 的 VTermKey 逐个抄的就是它）；改这里的数就是改终端协议。
        val expected = mapOf(
            ExtraKey.TAB to 2,
            ExtraKey.ESC to 4,
            ExtraKey.UP to 5,
            ExtraKey.DOWN to 6,
            ExtraKey.LEFT to 7,
            ExtraKey.RIGHT to 8,
            ExtraKey.HOME to 11,
            ExtraKey.END to 12,
            ExtraKey.PAGE_UP to 13,
            ExtraKey.PAGE_DOWN to 14,
        )
        expected.forEach { (key, vtermKey) ->
            assertEquals(key.name, vtermKey, key.vtermKey)
        }
    }

    @Test
    fun `字符键与功能键互斥 修饰键两者都没有`() {
        ExtraKey.entries.forEach { key ->
            val hasChar = key.char != null
            val hasVterm = key.vtermKey != ExtraKey.NO_VTERM_KEY
            if (key.modifier != null) {
                assertNull("${key.name} 是修饰键，不该带字符", key.char)
                assertEquals("${key.name} 是修饰键，不该带 vterm 键码", ExtraKey.NO_VTERM_KEY, key.vtermKey)
            } else {
                assertNotEquals("${key.name} 要么是字符键要么是功能键", hasChar, hasVterm)
            }
        }
        assertEquals('-', ExtraKey.MINUS.char)
        assertEquals('/', ExtraKey.SLASH.char)
        assertEquals('|', ExtraKey.PIPE.char)
        assertEquals('~', ExtraKey.TILDE.char)
        assertEquals(StickyModifier.CTRL, ExtraKey.CTRL.modifier)
        assertEquals(StickyModifier.ALT, ExtraKey.ALT.modifier)
    }

    @Test
    fun `两行各八键 单行十六键 每个键只出现一次`() {
        assertEquals(2, ExtraKeys.TWO_ROWS.size)
        ExtraKeys.TWO_ROWS.forEach { row -> assertEquals(8, row.size) }

        assertEquals(1, ExtraKeys.SINGLE_ROW.size)
        assertEquals(ExtraKey.entries.size, ExtraKeys.SINGLE_ROW[0].size)

        val twoRows = ExtraKeys.TWO_ROWS.flatten()
        assertEquals("两行不能缺键也不能重复", ExtraKey.entries.size, twoRows.size)
        assertEquals(ExtraKey.entries.toSet(), twoRows.toSet())
        assertEquals("单行就是两行接起来", twoRows, ExtraKeys.SINGLE_ROW[0])
    }

    @Test
    fun `方向键在两行里排成倒 T`() {
        val (top, bottom) = ExtraKeys.TWO_ROWS
        val upColumn = top.indexOf(ExtraKey.UP)
        assertEquals("↑ 要在 ↓ 正上方", bottom.indexOf(ExtraKey.DOWN), upColumn)
        assertEquals("← 在 ↓ 左边一格", upColumn - 1, bottom.indexOf(ExtraKey.LEFT))
        assertEquals("→ 在 ↓ 右边一格", upColumn + 1, bottom.indexOf(ExtraKey.RIGHT))
    }

    @Test
    fun `标签不空且不超过四个字符`() {
        ExtraKey.entries.forEach { key ->
            assertTrue("${key.name} 的标签是空的", key.label.isNotBlank())
            assertTrue("${key.name} 的标签太长：${key.label}", key.label.length <= 4)
        }
    }
}
