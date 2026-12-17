package com.branchbase.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 669 的钉子：「上一页」怎么算。
 *
 * 切换器只拿得到「这一次的状态」，上一页靠 [trackPreviousPage] 跟踪。
 *
 * 669 那一步**还不渲染上一页**；672 起个人页开了两格（见 [TwoCellSwitcherTest]），
 * 判据仍是这一条纯函数 —— 669 那版带状态的小类已被两格自己的状态取代。
 */
class PreviousPageTrackingTest {

    private data class P(val name: String, override val depth: Int) : PageLevel

    private val main = P("main", 0)
    private val settings = P("settings", 1)
    private val general = P("general", 2)

    private val same: (P, P) -> Boolean = { a, b -> a == b }

    @Test
    fun `第一次进来没有上一页`() {
        assertNull(trackPreviousPage(null, null, main, same))
    }

    @Test
    fun `推进时上一页是被盖住的那一页`() {
        assertEquals(main, trackPreviousPage(null, main, settings, same))
        assertEquals(settings, trackPreviousPage(main, settings, general, same))
    }

    @Test
    fun `同一页重复给_上一页不变`() {
        val sameName = P("settings", 1)
        assertEquals(main, trackPreviousPage(main, settings, sameName) { a, b -> a.name == b.name })
        assertEquals(main, trackPreviousPage(main, settings, settings, same))
    }

    @Test
    fun `返回后不知道下面是谁`() {
        assertNull(trackPreviousPage(settings, general, settings, same))
        assertNull(trackPreviousPage(main, settings, main, same))
    }

    @Test
    fun `同级切换没有上一页`() {
        val tasks = P("tasks", 1)
        assertNull(trackPreviousPage(main, settings, tasks, same))
    }
}
