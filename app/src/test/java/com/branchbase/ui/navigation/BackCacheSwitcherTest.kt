package com.branchbase.ui.navigation

import android.content.ComponentCallbacks2
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 708 的钉子：返回缓存（当前页下面那几页留在组合里，返回时当帧就位）。
 *
 * 「谁在哪一格」是纯函数 [nextBackCacheCells]；「按什么次序画」是 [backCacheOrder] —— 这两条直接测。
 * 组合本身在 JVM 里跑不了（没有 Compose 运行时），接线按源码钉住：
 * 八处 `PageSwitcher` 是不是都给了返回链、缓存页有没有摘掉交互、手势预览与底栏是不是接上了同一份预览。
 */
class BackCacheSwitcherTest {

    private data class P(val name: String, override val depth: Int) : PageLevel

    private val main = P("main", 0)
    private val settings = P("settings", 1)
    private val general = P("general", 2)
    private val theme = P("theme", 3)
    private val about = P("about", 4)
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
    private fun start(top: P) = BackCacheCells<P>(top, emptyList(), null, CellMotion.None, CellMotion.None, CellMotion.None)

    private fun next(
        last: BackCacheCells<P>,
        state: P,
        kind: TransitionKind,
        chain: List<P>,
        animates: Boolean = true,
        limit: Int = BACK_CACHE_DEPTH,
        warmed: Boolean = true,
    ) = nextBackCacheCells(last, state, kind, animates, chain, limit, warmed, same)

    // ── 谁在哪一格（纯函数） ──

    @Test
    fun `推进_刚才那页留在缓存里_新页盖上来`() {
        val cells = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        assertEquals(settings, cells.top)
        assertEquals("被盖住的是刚才那页", listOf(main), cells.below)
        assertNull("推进没有退场格", cells.exiting)
        assertEquals(CellMotion.Cover, cells.enter)
        assertEquals(CellMotion.None, cells.exit)
        assertEquals(CellMotion.None, cells.belowExit)
    }

    @Test
    fun `连推三级_每级都留在缓存里`() {
        val one = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        val two = next(one, general, TransitionKind.Forward, chain = listOf(settings, main))
        val three = next(two, theme, TransitionKind.Forward, chain = listOf(general, settings, main))
        assertEquals("近的在前", listOf(general, settings, main), three.below)
        assertEquals(theme, three.top)
    }

    @Test
    fun `封顶三页_更远的不进缓存`() {
        val cells = next(start(about), P("deeper", 5), TransitionKind.Forward, chain = listOf(about, theme, general, settings, main))
        assertEquals("只留最近的三页", listOf(about, theme, general), cells.below)
    }

    @Test
    fun `内存吃紧只留紧邻上一页`() {
        val cells = next(start(theme), about, TransitionKind.Forward, chain = listOf(theme, general, settings, main), limit = 1)
        assertEquals(listOf(theme), cells.below)
    }

    @Test
    fun `返回_缓存里那页原地升成当前页_刚才那页滑走`() {
        val pushed = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        val back = next(pushed, main, TransitionKind.Back, chain = emptyList())
        assertEquals(main, back.top)
        assertEquals(emptyList<P>(), back.below)
        assertEquals("退场的是刚才那页", settings, back.exiting)
        assertEquals("新页不播进场（当帧就在旧页底下就位）", CellMotion.None, back.enter)
        assertEquals(CellMotion.Cover, back.exit)
    }

    @Test
    fun `连推两级再退回_下面那页还在缓存里`() {
        // 两格时代的已知边界（只保一层、返回后不知道下面是谁）在这里已经不存在：
        // 链由宿主给，退回设置后它下面仍然是主页。
        val one = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        val two = next(one, general, TransitionKind.Forward, chain = listOf(settings, main))
        val back = next(two, settings, TransitionKind.Back, chain = listOf(main))
        assertEquals(settings, back.top)
        assertEquals(listOf(main), back.below)
        assertEquals(general, back.exiting)
    }

    @Test
    fun `返回后链尾多出来的页_等空闲预热才组合`() {
        // 推到第四层时主页已经超出封顶被丢掉了；退回主题页后它又回到链里，但不该和退场动画抢同一帧。
        var cells = start(main)
        cells = next(cells, settings, TransitionKind.Forward, chain = listOf(main))
        cells = next(cells, general, TransitionKind.Forward, chain = listOf(settings, main))
        cells = next(cells, theme, TransitionKind.Forward, chain = listOf(general, settings, main))
        cells = next(cells, about, TransitionKind.Forward, chain = listOf(theme, general, settings, main))
        assertEquals(listOf(theme, general, settings), cells.below)

        val chain = listOf(general, settings, main)
        val cold = next(cells, theme, TransitionKind.Back, chain = chain, warmed = false)
        assertEquals("还没组合过的页先不进缓存", listOf(general, settings), cold.below)
        val warm = next(cold, theme, TransitionKind.Back, chain = chain, warmed = true)
        assertEquals("预热放行后补上", listOf(general, settings, main), warm.below)
    }

    @Test
    fun `预热不会把已经在缓存里的页丢掉`() {
        val pushed = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        val cold = next(pushed, general, TransitionKind.Forward, chain = listOf(settings, main), warmed = false)
        assertEquals("换页那一刻预热标记被重置，但已经组合的页必须留着", listOf(settings, main), cold.below)
    }

    @Test
    fun `同级切换_旧页留在缓存里原地淡出`() {
        val pushed = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        // 链里有刚才那页（宿主的返回栈里它在下面）：留下当缓存页
        val light = next(pushed, tasks, TransitionKind.Light, chain = listOf(settings, main))
        assertEquals(tasks, light.top)
        assertEquals("旧页在链里：留下当缓存页", listOf(settings, main), light.below)
        assertNull("所以没有退场格", light.exiting)
        assertEquals("新页淡入（先等旧页淡净）", CellMotion.Light, light.enter)
        assertEquals("旧页原地淡出", CellMotion.Light, light.belowExit)
    }

    @Test
    fun `重页降级成淡化_旧页也留在缓存里`() {
        // 判据由调用方经 transitionKindFor 给出：推进但有一边是重页 ⇒ Light。
        // 708 之前这一档旧页直接退场（首帧最重的页恰恰不进缓存）；现在它淡出后留在缓存里。
        val cells = next(start(main), settings, TransitionKind.Light, chain = listOf(main))
        assertEquals(listOf(main), cells.below)
        assertNull(cells.exiting)
        assertEquals(CellMotion.Light, cells.enter)
        assertEquals(CellMotion.Light, cells.belowExit)
    }

    @Test
    fun `旧页不在链里_就退场`() {
        val pushed = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        val light = next(pushed, tasks, TransitionKind.Light, chain = emptyList())
        assertEquals(emptyList<P>(), light.below)
        assertEquals(settings, light.exiting)
        assertEquals(CellMotion.Light, light.exit)
        assertEquals(CellMotion.None, light.belowExit)
    }

    @Test
    fun `同一页只换 payload_格不动`() {
        val pushed = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        val settled = pushed.copy(enter = CellMotion.None)
        val edited = P("settings", 1)
        val cells = next(settled, edited, TransitionKind.Forward, chain = listOf(main))
        assertEquals("缓存还是主页", listOf(main), cells.below)
        assertEquals("顶格换成新状态", edited, cells.top)
        assertNull(cells.exiting)
        assertEquals("同页不重播进场", CellMotion.None, cells.enter)
    }

    @Test
    fun `同一页但宿主换了栈_缓存跟着链走`() {
        val pushed = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        val cells = next(pushed, settings, TransitionKind.Forward, chain = emptyList())
        assertEquals("链里没有主页了：它离开组合", emptyList<P>(), cells.below)
    }

    @Test
    fun `动效关闭或瞬切_不播也不留退场格`() {
        val pushed = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        val back = next(pushed, main, TransitionKind.Back, chain = emptyList(), animates = false)
        assertNull("瞬切：旧页当帧移出", back.exiting)
        assertEquals(CellMotion.None, back.exit)
        assertEquals(CellMotion.None, back.enter)

        val forward = next(start(main), settings, TransitionKind.Forward, chain = listOf(main), animates = false)
        assertEquals("瞬切：旧页仍然留下当缓存页", listOf(main), forward.below)
        assertEquals(CellMotion.None, forward.enter)
    }

    @Test
    fun `退场没播完又换页_旧退场格直接丢掉`() {
        val pushed = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        val back = next(pushed, main, TransitionKind.Back, chain = emptyList())
        assertEquals(settings, back.exiting)
        val again = next(back, general, TransitionKind.Forward, chain = listOf(main, settings))
        assertNull("上一页还在滑走就又推进：它直接出组合", again.exiting)
        assertEquals(listOf(main, settings), again.below)
        assertEquals(general, again.top)
    }

    @Test
    fun `又推回一个缓存过的页_它原地升上来_刚才那页退场`() {
        // A → B → A（又推了一次 A）：A 已经在缓存里，不能再组合一份同 key 的。
        val pushed = next(start(main), settings, TransitionKind.Forward, chain = listOf(main))
        val again = next(pushed, main, TransitionKind.Forward, chain = listOf(settings))
        assertEquals(main, again.top)
        assertEquals("B 正在退场：缓存里不能再留一份同 key 的", emptyList<P>(), again.below)
        assertEquals(settings, again.exiting)
        assertEquals(CellMotion.None, again.enter)
    }

    @Test
    fun `链里同一页出现两次_只留最近的一次`() {
        val chain = listOf(settings, main, settings, tasks)
        assertEquals(listOf(settings, main, tasks), cacheChain(chain, general, limit = 3, samePage = same))
        assertEquals("与当前页同一把 key 的不进缓存", listOf(settings, tasks), cacheChain(chain, main, limit = 3, samePage = same))
        assertEquals("封顶", listOf(settings, main), cacheChain(chain, general, limit = 2, samePage = same))
        assertEquals("封顶为 0：什么都不留", emptyList<P>(), cacheChain(chain, general, limit = 0, samePage = same))
    }

    @Test
    fun `绘制次序_最远的缓存页在最底下_退场页在最上面`() {
        val cells = BackCacheCells(theme, listOf(general, settings, main), about, CellMotion.None, CellMotion.Cover, CellMotion.None)
        assertEquals(listOf(main, settings, general, theme, about), backCacheOrder(cells))
    }

    // ── 宿主给的链（纯函数） ──

    @Test
    fun `优先级路由_谁先成立谁赢_返回链是后面成立的层加根页`() {
        val layers = listOf(null, "file", "code", null, "tab-under")
        assertEquals("file", layeredRoute(layers, "root"))
        assertEquals(listOf("code", "tab-under", "root"), layeredBelow(layers, "file", "root"))
        assertEquals(listOf("tab-under", "root"), layeredBelow(layers, "code", "root"))
        assertEquals("最后一层下面就是根页", listOf("root"), layeredBelow(layers, "tab-under", "root"))
        assertEquals("全不成立就是根", "root", layeredRoute(listOf(null, null), "root"))
        assertEquals("根下面什么都没有", emptyList<String>(), layeredBelow(listOf(null, null), "root", "root"))
    }

    @Test
    fun `优先级路由的宿主都把根页交给了返回链`() {
        // 708 首版漏了根页：个人页 / 仓库子页下面没有 Tab 骨架，返回时从零组合（真机：回首页又转圈）
        val main = code("src/main/java/com/branchbase/ui/main/MainScreen.kt")
        assertTrue("主界面外层的链要带上 Tab 骨架", main.contains("current,\n            MainRoute.Tabs,"))
        val repo = code("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        assertTrue("仓库页的链要带上 Tab 骨架", repo.contains("layeredBelow(layers, current, RepoRoute.Tab)"))
    }

    @Test
    fun `逐级往下问_凑成返回链并封顶`() {
        val below: (String) -> String? = { mapOf("d" to "c", "c" to "b", "b" to "a", "a" to null)[it] }
        assertEquals(listOf("c", "b", "a"), backChain("d", below))
        assertEquals(listOf("a"), backChain("b", below))
        assertEquals(emptyList<String>(), backChain("a", below))
    }

    @Test
    fun `内存压力等级_只有真的吃紧才算`() {
        assertTrue(trimIsPressure(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertTrue(trimIsPressure(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        assertTrue(trimIsPressure(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
        assertTrue(trimIsPressure(ComponentCallbacks2.TRIM_MEMORY_MODERATE))
        assertTrue(trimIsPressure(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
        assertFalse("界面进后台与内存无关", trimIsPressure(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertFalse("只是提醒", trimIsPressure(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        // 常量是手抄的：与框架对不上就说明这份判断是假的
        assertEquals(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW, TRIM_RUNNING_LOW)
        assertEquals(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL, TRIM_RUNNING_CRITICAL)
        assertEquals(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND, TRIM_BACKGROUND)
    }

    // ── 接线（源码级） ──

    @Test
    fun `八处切换器都给了返回链_且没有第二套开关`() {
        val files = File("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        val calls = files.sumOf { Regex("""(?m)^\s+PageSwitcher\(""").findAll(it.readText()).count() }
        assertEquals("全 App 的 PageSwitcher 调用点", 8, calls)
        val missing = files.mapNotNull { file ->
            val text = file.readText()
            val n = Regex("""(?m)^\s+PageSwitcher\(""").findAll(text).count()
            val wired = Regex("""backCache = """).findAll(text).count()
            if (n > wired) file.path else null
        }
        assertEquals("漏给返回链的切换器（后果是静默的：那一层退回「返回时从零重组」）：$missing", emptyList<String>(), missing)

        val switcher = code("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertTrue("返回链是必填参数（没有默认值）", switcher.contains("backCache: (S) -> List<S>,"))
        assertFalse("两格那个开关已经不存在了", switcher.contains("keepPreviousCell"))
        assertFalse("时间顺序的上一页判据已经被宿主返回栈取代", switcher.contains("trackPreviousPage"))
        val body = switcher.substringAfter("fun <S : PageLevel> PageSwitcher(").substringBefore("internal fun <S : PageLevel> PageCell(")
        assertTrue("切换器只有返回缓存一条路径", body.contains("BackCacheContent(") && !body.contains("AnimatedContent("))
    }

    @Test
    fun `缓存页摘掉交互_顶格进场期间紧邻那页还在画`() {
        val cache = code("src/main/java/com/branchbase/ui/navigation/PageBackCache.kt")
        assertTrue(
            "隐藏层必须在语义 / 指针 / 焦点三路上都不存在（否则点顶格的留白会点到上一页）",
            cache.contains("isolateHidden = true"),
        )
        assertTrue(
            "顶格进场期间紧邻的缓存页必须继续画（否则新页还没盖上来就露底色）",
            cache.contains("drawn = active || role == CellRole.Entering || role == CellRole.Exiting ||"),
        )
        assertTrue("进场那一格从 0 起步（首帧就在侧边外）", cache.contains("Animatable(if (role == CellRole.Entering) 0f else 1f)"))
        assertTrue("进场播完才让缓存页停画", cache.contains("cells = cells.copy(enter = CellMotion.None)"))
        assertTrue("内存吃紧时只留紧邻上一页", cache.contains("val limit = if (tight) 1 else BACK_CACHE_DEPTH"))
        assertTrue("还没组合的缓存页等空闲预热", cache.contains("delay(BACK_CACHE_WARMUP_MS)"))

        val cell = code("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertTrue(cell.contains("Modifier.hiddenLayerIsolation(isCurrent = active)"))
        assertTrue("壳子的预览只归壳子那一个切换器", cell.contains("LocalShellReveal provides null"))
    }

    @Test
    fun `缓存与单格共用同一套格子_不另起一套返回键与状态存取`() {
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
    }

    @Test
    fun `手势预览_被拖走的那格露出身后的缓存页`() {
        val handler = code("src/main/java/com/branchbase/ui/navigation/PredictiveBack.kt")
        assertTrue("手势一开始就要认领预览", handler.contains("reveal?.begin(preview)"))
        assertTrue("取消复位后把预览还回去", handler.contains("reveal?.end(preview)"))
        assertTrue("分档返回与切换器共用同一份预览", handler.contains("val LocalBackReveal = staticCompositionLocalOf<BackReveal?> { null }"))

        val cell = code("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertTrue("切换器的处理器要接上这一层的预览", cell.contains("reveal = reveal,"))
        assertTrue(
            "只有紧邻的缓存页在手势期间画（其余缓存页不画）",
            cell.contains("val revealed = nearest && reveal != null && reveal.source !== predictive && reveal.edge > 0f"),
        )
        assertTrue("拖过又离开组合的那格要把预览还回去", cell.contains("onDispose { reveal?.end(predictive) }"))

        val tier = code("src/main/java/com/branchbase/ui/navigation/PredictiveBackTier.kt")
        assertTrue("页面自己的分档返回也要认领预览", tier.contains("reveal?.begin(preview)"))
    }

    @Test
    fun `底栏跟着手势露出来_只画没被盖住的那一条`() {
        val shell = code("src/main/java/com/branchbase/ui/navigation/NavigationShell.kt")
        assertTrue("壳子按上一页带不带栏决定露不露", shell.contains("val revealed = revealWantsBar && revealing && !imeVisible"))
        assertTrue(
            "带不带栏在手势开始那一刻记下来（提交后路由变了，barVisibleBelow 已经是新路由的判据）",
            shell.contains("LaunchedEffect(revealing) { revealWantsBar = revealing && barVisibleBelow }"),
        )
        assertTrue(
            "栏只画露出来的那一条（只裁右边）",
            shell.contains("right = edge.coerceAtMost(size.width)") &&
                shell.contains(") { this@drawWithContent.drawContent() }"),
        )
        assertTrue(
            "上下不按栏高裁：投影要画到栏外（实心栏 cardShadow / 玻璃栏滑块按下投影），否则栏沿会留一条硬边",
            shell.contains("val room = BarShadowRoom.toPx()") &&
                shell.contains("top = -room") &&
                shell.contains("bottom = size.height + room"),
        )
        assertTrue("预组合的栏不接受点按", shell.contains("Modifier.hiddenLayerIsolation(isCurrent = false)"))
        assertTrue(
            "预组合的栏要挪到屏幕外（alpha 0 的层照样吃命中测试，留在原位会挡住里层页面自己的底栏）",
            shell.contains(".offset { IntOffset(0, if (hidden) parkedOffsetPx else 0) }"),
        )
        assertTrue(
            "淡出播完的栏才算「停放」；708 首版那条写反的标记（淡出后一直留着）不许回来",
            shell.contains("val hidden = parked && !barVisible && !revealed") && !shell.contains("settled"),
        )
        assertTrue("预览时也要录内容（玻璃栏要采到身后的缓存页）", shell.contains("live && (barVisible || revealed)"))

        val hosts = listOf(
            "src/main/java/com/branchbase/ui/main/MainScreen.kt",
            "src/main/java/com/branchbase/ui/profile/ProfileScreen.kt",
            "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt",
        )
        hosts.forEach { path ->
            assertTrue("$path：三个带底栏的壳都要告诉壳子「上一页带不带栏」", code(path).contains("barVisibleBelow = "))
        }
    }
}
