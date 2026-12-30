package com.branchbase.terminal

import com.branchbase.terminal.StickyModifiers.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [StickyModifiers] 的钉子：点一下生效一次、长按锁定、发完键清掉「只生效一次」的；
 * 修饰位与 libvterm 一致（Ctrl = 4、Alt = 2）。
 *
 * 放在 `:app` 的单测里是因为 CI 的 android job 只跑 `:app` 的单测（与 [PromptEraseRestorerTest] 同款理由）。
 */
class StickyModifiersTest {

    private val ctrl = StickyModifier.CTRL
    private val alt = StickyModifier.ALT

    @Test
    fun `初始全关`() {
        val sticky = StickyModifiers()
        assertEquals(Phase.OFF, sticky.state.value.phase(ctrl))
        assertEquals(Phase.OFF, sticky.state.value.phase(alt))
        assertEquals(0, sticky.state.value.mask())
    }

    @Test
    fun `点一下生效一次 再点一下取消`() {
        val sticky = StickyModifiers()
        sticky.tap(ctrl)
        assertEquals(Phase.ONE_SHOT, sticky.state.value.phase(ctrl))
        assertTrue(sticky.state.value.isActive(ctrl))
        sticky.tap(ctrl)
        assertEquals(Phase.OFF, sticky.state.value.phase(ctrl))
        assertFalse(sticky.state.value.isActive(ctrl))
    }

    @Test
    fun `长按锁定 锁着时再长按关掉`() {
        val sticky = StickyModifiers()
        sticky.longPress(ctrl)
        assertEquals(Phase.LOCKED, sticky.state.value.phase(ctrl))
        sticky.longPress(ctrl)
        assertEquals(Phase.OFF, sticky.state.value.phase(ctrl))
    }

    @Test
    fun `点过再长按是锁定 长按后再点是关掉`() {
        val sticky = StickyModifiers()
        sticky.tap(ctrl)
        sticky.longPress(ctrl)
        assertEquals(Phase.LOCKED, sticky.state.value.phase(ctrl))
        sticky.tap(ctrl)
        assertEquals(Phase.OFF, sticky.state.value.phase(ctrl))
    }

    @Test
    fun `发完键只清掉生效一次的 锁定的留着`() {
        val sticky = StickyModifiers()
        sticky.tap(ctrl)
        sticky.longPress(alt)
        sticky.clearTransients()
        assertEquals(Phase.OFF, sticky.state.value.phase(ctrl))
        assertEquals(Phase.LOCKED, sticky.state.value.phase(alt))

        sticky.tap(alt) // 锁着时点一下是关掉，不是回到「生效一次」
        assertEquals(Phase.OFF, sticky.state.value.phase(alt))
        sticky.clearTransients()
        assertEquals(Phase.OFF, sticky.state.value.phase(alt))
    }

    @Test
    fun `两个修饰键互不影响`() {
        val sticky = StickyModifiers()
        sticky.tap(ctrl)
        assertEquals(Phase.ONE_SHOT, sticky.state.value.phase(ctrl))
        assertEquals(Phase.OFF, sticky.state.value.phase(alt))

        sticky.tap(alt)
        assertEquals(Phase.ONE_SHOT, sticky.state.value.phase(alt))
        sticky.clearTransients()
        assertEquals(Phase.OFF, sticky.state.value.phase(ctrl))
        assertEquals(Phase.OFF, sticky.state.value.phase(alt))
    }

    @Test
    fun `修饰位是 libvterm 的 Ctrl 4 与 Alt 2`() {
        assertEquals(1, StickyModifiers.MASK_SHIFT)
        assertEquals(2, StickyModifiers.MASK_ALT)
        assertEquals(4, StickyModifiers.MASK_CTRL)

        val sticky = StickyModifiers()
        sticky.tap(ctrl)
        assertEquals(4, sticky.state.value.mask())
        sticky.tap(alt)
        assertEquals(6, sticky.state.value.mask())
        sticky.longPress(ctrl) // 已经是 ONE_SHOT：长按变锁定，位不变
        assertEquals(6, sticky.state.value.mask())
        sticky.tap(alt)
        assertEquals(4, sticky.state.value.mask())
        sticky.tap(ctrl)
        assertEquals(0, sticky.state.value.mask())
    }

    @Test
    fun `状态是整份替换的 读到的永远自洽`() {
        val sticky = StickyModifiers()
        val before = sticky.state.value
        sticky.tap(ctrl)
        val after = sticky.state.value
        assertEquals(Phase.OFF, before.phase(ctrl))
        assertEquals(Phase.ONE_SHOT, after.phase(ctrl))
    }
}
