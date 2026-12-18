package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 672 的钉子：两格切换（当前格 + 上一格）。
 *
 * 「谁在哪一格」是纯函数 [nextTwoCells]；「位置永远不换」是 [twoCellOrder] —— 这两条直接测。
 * 组合本身在 JVM 里跑不了（没有 Compose 运行时），接线按源码钉住：
 * 哪一处开了两格、被盖住的那格有没有摘掉交互、顶格进场期间底格还在不在画。
 */
class TwoCellSwitcherTest {

    private data class P(val name: String, override val depth: Int) : PageLevel

    private val main = P("main", 0)
    private val settings = P("settings", 1)
    private val general = P("general", 2)
    private val tasks = P("tasks", 1)

    private val same: (P, P) -> Boolean = { a, b -> a == b }

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 只留代码行（去掉整行注释与 import）。 */
    private fun code(path: String): String = source(path).lines()
        .filterNot { line ->
            val t = line.trimStart()
            t.startsWith("import") || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        .joinToString("\n")

    /** 刚组合出来、只有一页的样子。 */
    private fun start(top: P) = TwoCells<P>(null, top, null, CellMotion.None, CellMotion.None)

    // ── 谁在哪一格（纯函数） ──

    @Test
    fun `推进_刚才那页留在底下_新页盖上来`() {
        val next = nextTwoCells(start(main), settings, TransitionKind.Forward, animates = true, samePage = same)
        assertEquals("被盖住的是刚才那页", main, next.bottom)
        assertEquals(settings, next.top)
        assertNull("推进没有退场格", next.exiting)
        assertEquals(CellMotion.Cover, next.enter)
        assertEquals(CellMotion.None, next.exit)
    }

    @Test
    fun `再推进_底下换成刚才那页_更早那页丢掉`() {
        val once = nextTwoCells(start(main), settings, TransitionKind.Forward, animates = true, samePage = same)
        val twice = nextTwoCells(once, general, TransitionKind.Forward, animates = true, samePage = same)
        assertEquals(settings, twice.bottom)
        assertEquals(general, twice.top)
    }

    @Test
    fun `返回_新页当帧就位_刚才那页滑走`() {
        val pushed = nextTwoCells(start(main), settings, TransitionKind.Forward, animates = true, samePage = same)
        val back = nextTwoCells(pushed, main, TransitionKind.Back, animates = true, samePage = same)
        assertNull("返回后不知道下面是谁", back.bottom)
        assertEquals(main, back.top)
        assertEquals("退场的是刚才那页", settings, back.exiting)
        assertEquals("新页不播进场（当帧就在旧页底下就位）", CellMotion.None, back.enter)
        assertEquals(CellMotion.Cover, back.exit)
    }

    @Test
    fun `返回前后两格的次序不变_底格原地变当前页`() {
        val pushed = nextTwoCells(start(main), settings, TransitionKind.Forward, animates = true, samePage = same)
        val back = nextTwoCells(pushed, main, TransitionKind.Back, animates = true, samePage = same)
        assertEquals(listOf(main, settings), twoCellOrder(pushed))
        assertEquals("同一批格、同一批下标 ⇒ key 不变、组合不重建", listOf(main, settings), twoCellOrder(back))
    }

    @Test
    fun `连推两级再退回_只保一层_底下那页不在两格里`() {
        val once = nextTwoCells(start(main), settings, TransitionKind.Forward, animates = true, samePage = same)
        val twice = nextTwoCells(once, general, TransitionKind.Forward, animates = true, samePage = same)
        val back = nextTwoCells(twice, settings, TransitionKind.Back, animates = true, samePage = same)
        assertNull("主页在第二次推进时已经被丢掉：这是已知边界", back.bottom)
        assertEquals(settings, back.top)
        assertEquals(general, back.exiting)
    }

    @Test
    fun `同级切换_旧页淡出_新页淡入`() {
        val pushed = nextTwoCells(start(main), settings, TransitionKind.Forward, animates = true, samePage = same)
        val light = nextTwoCells(pushed, tasks, TransitionKind.Light, animates = true, samePage = same)
        assertNull(light.bottom)
        assertEquals(tasks, light.top)
        assertEquals(settings, light.exiting)
        assertEquals("新页淡入（先等旧页淡净）", CellMotion.Light, light.enter)
        assertEquals(CellMotion.Light, light.exit)
    }

    @Test
    fun `重页降级成淡化_旧页退场而不是留在底下`() {
        // 判据由调用方经 transitionKindFor 给出：推进但有一边是重页 ⇒ Light。
        // 两格不能因为「深度变大」就把旧页留下当底格 —— 那会盖住正在淡入的新页。
        val next = nextTwoCells(start(main), settings, TransitionKind.Light, animates = true, samePage = same)
        assertNull(next.bottom)
        assertEquals(settings, next.top)
        assertEquals(main, next.exiting)
        assertEquals(CellMotion.Light, next.enter)
        assertEquals(CellMotion.Light, next.exit)
    }

    @Test
    fun `同一页只换 payload_两格不动`() {
        val pushed = nextTwoCells(start(main), settings, TransitionKind.Forward, animates = true, samePage = same)
        val settled = pushed.copy(enter = CellMotion.None)
        val edited = P("settings", 1)
        val next = nextTwoCells(settled, edited, TransitionKind.Forward, animates = true, samePage = same)
        assertEquals("底格还是主页", main, next.bottom)
        assertEquals("顶格换成新状态", edited, next.top)
        assertNull(next.exiting)
        assertEquals("同页不重播进场", CellMotion.None, next.enter)
    }

    @Test
    fun `动效关闭或瞬切_不播也不留退场格`() {
        val pushed = nextTwoCells(start(main), settings, TransitionKind.Forward, animates = true, samePage = same)
        val back = nextTwoCells(pushed, main, TransitionKind.Back, animates = false, samePage = same)
        assertNull("瞬切：旧页当帧移出", back.exiting)
        assertEquals(CellMotion.None, back.exit)
        assertEquals(CellMotion.None, back.enter)

        val forward = nextTwoCells(start(main), settings, TransitionKind.Forward, animates = false, samePage = same)
        assertEquals("瞬切：旧页仍然留下当底格", main, forward.bottom)
        assertEquals(CellMotion.None, forward.enter)
    }

    @Test
    fun `退场没播完又换页_旧退场格直接丢掉`() {
        val pushed = nextTwoCells(start(main), settings, TransitionKind.Forward, animates = true, samePage = same)
        val back = nextTwoCells(pushed, main, TransitionKind.Back, animates = true, samePage = same)
        assertEquals(settings, back.exiting)
        val again = nextTwoCells(back, general, TransitionKind.Forward, animates = true, samePage = same)
        assertNull("上一页还在滑走就又推进：它直接出组合，不留三层", again.exiting)
        assertEquals(main, again.bottom)
        assertEquals(general, again.top)
    }

    // ── 接线（源码级） ──

    @Test
    fun `两格默认关着_只开了个人页与主界面外层`() {
        val switcher = code("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertTrue("默认必须是单格", switcher.contains("keepPreviousCell: Boolean = false"))
        assertTrue(switcher.contains("if (keepPreviousCell) {"))

        val profile = code("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
        assertTrue("个人页开两格", profile.contains("keepPreviousCell = true"))

        val main = code("src/main/java/com/branchbase/ui/main/MainScreen.kt")
        assertTrue("主界面外层开两格（关闭个人页时首页原地变当前页）", main.contains("keepPreviousCell = true"))

        val offenders = File("src/main/java")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" && !it.path.endsWith("ProfileScreen.kt") && !it.path.endsWith("MainScreen.kt") }
            .filter { file ->
                file.readText().lines().any { line ->
                    val t = line.trimStart()
                    !t.startsWith("//") && !t.startsWith("*") && !t.startsWith("/*") && !t.startsWith("import") &&
                        line.contains("keepPreviousCell = true")
                }
            }
            .map { it.path }
            .toList()
        assertEquals("只开这两处；别处要开先改这条钉子（先量「返回那一帧」有多重）", emptyList<String>(), offenders)
    }

    @Test
    fun `被盖住的那一格摘掉交互_顶格进场期间底格还在画`() {
        val two = code("src/main/java/com/branchbase/ui/navigation/PageTwoCells.kt")
        assertTrue(
            "隐藏层必须在语义 / 指针 / 焦点三路上都不存在（否则点顶格的留白会点到上一页）",
            two.contains("isolateHidden = true"),
        )
        assertTrue(
            "顶格进场期间底格必须继续画（否则新页还没盖上来就露底色）",
            two.contains("drawn = active || role == CellRole.Entering || role == CellRole.Exiting || coveringNow"),
        )
        assertTrue("进场那一格从 0 起步（首帧就在侧边外）", two.contains("Animatable(if (role == CellRole.Entering) 0f else 1f)"))
        assertTrue("进场播完才让底格停画", two.contains("covering = false"))

        val cell = code("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertTrue(cell.contains("Modifier.hiddenLayerIsolation(isCurrent = active)"))
    }

    @Test
    fun `两格共用同一套格子_不另起一套返回键与状态存取`() {
        val cell = code("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertEquals(
            "PageSwitcher / TabSwitcher（保活层）/ PanelSwitcher 各一处",
            3,
            Regex("LocalPageActive provides").findAll(cell).count(),
        )
        assertEquals(
            "PageSwitcher 与 TabSwitcher 各一个 holder",
            2,
            Regex("rememberSaveableStateHolder\\(\\)").findAll(cell).count(),
        )
        assertEquals(
            "两个 holder 都真正包住页面内容",
            2,
            Regex("SaveableStateProvider\\(").findAll(cell).count(),
        )
        assertFalse("669 那版带状态的跟踪器已被两格自己的状态取代", cell.contains("PreviousPageTracker"))
    }
}
