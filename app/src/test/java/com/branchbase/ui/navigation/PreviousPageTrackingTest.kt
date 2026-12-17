package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 669 的钉子：切换器的「上一页」跟踪。
 *
 * 手势期间预览上一页、返回零首帧，都得先知道「当前页下面是谁」。切换器只拿得到这一次的状态，
 * 上一页靠 [PreviousPageTracker] 跟踪，判据在纯函数 [trackPreviousPage] 里。
 *
 * 这一步**还不渲染上一页**：最后一条钉子钉住「跟踪器接了、但没拿去渲染」—— 670 开两格时它会红，
 * 那是提醒人 consciously 改掉。
 */
class PreviousPageTrackingTest {

    private data class P(val name: String, override val depth: Int) : PageLevel

    private val main = P("main", 0)
    private val settings = P("settings", 1)
    private val general = P("general", 2)

    private val same: (P, P) -> Boolean = { a, b -> a == b }

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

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

    @Test
    fun `跟踪器走一整条往返`() {
        val t = PreviousPageTracker<P>()
        assertNull(t.update(main))
        assertEquals(main, t.update(settings))
        assertEquals("重组（状态没变）不该动上一页", main, t.update(settings))
        assertEquals(settings, t.update(general))
        assertNull("退回一级：下面是谁不知道", t.update(settings))
        assertEquals("再推进：重新跟踪到", settings, t.update(general))
        assertNull(t.update(main))
    }

    @Test
    fun `PageSwitcher 接了跟踪器_但还不渲染上一页`() {
        val text = source("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertTrue(
            "切换器必须建跟踪器",
            text.contains("val previousTracker = remember { PreviousPageTracker<S>() }"),
        )
        assertTrue("每次组合都要更新跟踪器", text.contains("previousTracker.update(state)"))
        assertTrue("同一页的判据走 contentKey", text.contains("contentKey(a) == contentKey(b)"))
        assertFalse("跟踪器还不参与渲染（670 才开两格）", text.contains("content(previousTracker"))
    }
}
