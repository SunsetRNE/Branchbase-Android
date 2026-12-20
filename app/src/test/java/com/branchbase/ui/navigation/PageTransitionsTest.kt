package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页面切换方向单测。
 *
 * 方向是动效里最隐蔽的一类 bug：动画照常播放，只是前进/返回的滑动方向与用户的手指方向相反，
 * 看久了会觉得「哪里不对」但说不出是哪。这里把方向规则钉死。
 */
class PageTransitionsTest {

    @Test
    fun `层级增加是前进`() {
        assertEquals(1, pageDirection(initialDepth = 0, targetDepth = 1))
        assertEquals(1, pageDirection(initialDepth = 1, targetDepth = 3))
    }

    @Test
    fun `层级减少是返回`() {
        assertEquals(-1, pageDirection(initialDepth = 2, targetDepth = 1))
        assertEquals(-1, pageDirection(initialDepth = 1, targetDepth = 0))
    }

    @Test
    fun `面板过渡：进档是前进、退档是返回、同层是淡入淡出`() {
        // Git 气泡三档（折叠 0 / 动作 1 / 视图 2）与未来的其它浮层共用这条判定。
        // 它和页面级同一套语义，但没有「重页降级」那一档 —— 面板不存在整页首帧重的问题。
        assertEquals(TransitionKind.Forward, panelTransitionKind(initialDepth = 1, targetDepth = 2))
        assertEquals(TransitionKind.Back, panelTransitionKind(initialDepth = 2, targetDepth = 1))
        assertEquals(TransitionKind.Light, panelTransitionKind(initialDepth = 2, targetDepth = 2))
        assertEquals(TransitionKind.Light, panelTransitionKind(initialDepth = 1, targetDepth = 1))
    }

    @Test
    fun `同级不位移`() {
        // 仓库页里切 Tab、同级页面互跳都属于这一类：应当淡入淡出，而不是横滑
        assertEquals(0, pageDirection(initialDepth = 0, targetDepth = 0))
        assertEquals(0, pageDirection(initialDepth = 2, targetDepth = 2))
    }

    @Test
    fun `顶层按返回是退出应用_而不是回登录首页`() {
        // 需求变更（用户反馈）：会话还在，回登录首页是与真实登录状态不符的死状态
        // （重启应用又直接回主界面）。顶层改为「再按一次退出应用」，
        // 见 TopLevelBack.kt 与 TopLevelBackTest。
        assertEquals(BackDisposition.ExitApp, backDisposition(0))
    }

    @Test
    fun `退场中的旧页必须放手_否则会吃掉紧接着的第二次返回键`() {
        // 现场：主界面顶层按返回触发顶层动作（外层开始播动画），
        // 用户在动画没播完时再按一次 —— 那一下曾被退场中的 MainScreen 吃掉，
        // 表现成「按了没反应，得再按一次」（双击退出直接失灵）。
        assertTrue(shouldHandleBack(enabled = true, pageActive = true))
        assertFalse("退场中的旧页不能抢返回键", shouldHandleBack(enabled = true, pageActive = false))
        // 自身条件不满足时，无论是否当前页都不抢
        assertFalse(shouldHandleBack(enabled = false, pageActive = true))
        assertFalse(shouldHandleBack(enabled = false, pageActive = false))
    }

    @Test
    fun `子页按返回仍然是先关页面`() {
        assertEquals(BackDisposition.ClosePage, backDisposition(1))
        assertEquals(BackDisposition.ClosePage, backDisposition(2))
        assertEquals(BackDisposition.ClosePage, backDisposition(3))
    }

    @Test
    fun `只有当前状态那一格算当前页`() {
        // 目标页 true、退场中的旧页 false —— 这是「退场旧页放手」的唯一判据
        assertTrue(pageIsCurrent("A", "A"))
        assertFalse("退场中的旧页不能算当前页", pageIsCurrent("A", "B"))
        assertFalse(pageIsCurrent(null, "A"))
        assertTrue(pageIsCurrent(null, null))
    }

    @Test
    fun `三个切换器都必须下发 LocalPageActive`() {
        // 回归钉子：PageSwitcher 曾经漏了下发（只有 TabSwitcher 有），于是文档 / 提交信息 /
        // shouldHandleBack 单测都写着「退场中的旧页放手」，但走 PageSwitcher 的页面
        // （主界面路由 / 仓库页十几个子页 / 个人页子页 / 登录流程步骤）拿到的恒为 true ——
        // 机制在最常用的那条路径上没生效。谁再把其中一个改回 `content = content`，这里立刻红。
        //
        // 1.0.57 起 TabSwitcher 改成**保活**：下发点从 AnimatedContent 的 lambda 挪进了
        // `KeepAliveTab`（多了一层），所以这里钉的不再是「那一行的字面写法」，而是两件事：
        // ① 全文件有**三处** `LocalPageActive provides`（PageSwitcher / TabSwitcher / PanelSwitcher
        //    各一处，一个都不能少 —— 1.0.94 加的面板切换器同样要下发，否则退场中的旧档会抢返回键）；
        // ② 三处都必须由 `pageIsCurrent` 判定 —— 少了它，「退场 / 隐藏中的旧页」会拿到 true，
        //    然后继续抢返回键（就是上面那串 bug 的根因）。
        val file = File("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertTrue("找不到 PageTransitions.kt：${file.absolutePath}", file.exists())
        val source = file.readText()
        val dispatched = Regex("LocalPageActive provides").findAll(source).count()
        assertEquals(
            "PageSwitcher / TabSwitcher（保活层）/ PanelSwitcher 都要下发「是不是当前页」",
            3,
            dispatched,
        )

        val judged = Regex("pageIsCurrent\\(").findAll(source).count()
        assertTrue(
            "三处下发都必须由 pageIsCurrent 判定（当前只匹配到 $judged 处，含函数声明）",
            judged >= 3,
        )
    }

    @Test
    fun `PageSwitcher 也接 SaveableStateHolder`() {
        // 仓库 A 里点开仓库 B 再返回时，A 已经离开过组合：它的滚动位置 / 输入 / 展开态
        // 靠 SaveableStateHolder 按 key 存回来。TabSwitcher（保活）与 PageSwitcher（换页）
        // 各有一个 holder，两处都不能少 —— 少一处就只有「保活的 Tab」能恢复，
        // 走 PageSwitcher 的仓库/个人页子页仍会重置。
        val file = File("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertTrue("找不到 PageTransitions.kt：${file.absolutePath}", file.exists())
        val source = file.readText()
        assertEquals(
            "PageSwitcher 与 TabSwitcher 必须各有一个 rememberSaveableStateHolder",
            2,
            Regex("rememberSaveableStateHolder\\(\\)").findAll(source).count(),
        )
        assertEquals(
            "两个 holder 都必须真正包住页面内容（SaveableStateProvider）",
            2,
            Regex("SaveableStateProvider\\(").findAll(source).count(),
        )
        assertTrue(
            "PageSwitcher 的 key 必须是 Bundle 能存的类型（默认由 contentKey 转字符串）",
            source.contains("saveableKey: (S) -> String = { contentKey(it)?.toString() ?: \"null\" }"),
        )
        assertTrue(
            "key 要在 SaveableStateProvider 上真正生效",
            source.contains("stateHolder.SaveableStateProvider(saveableKey(target))"),
        )
    }

    // ── 过渡选择（重页降级） ──

    @Test
    fun `轻页按层级差选方向`() {
        assertEquals(
            TransitionKind.Forward,
            transitionKindFor(heavyFrom = false, heavyTo = false, initialDepth = 0, targetDepth = 2),
        )
        assertEquals(
            TransitionKind.Back,
            transitionKindFor(heavyFrom = false, heavyTo = false, initialDepth = 2, targetDepth = 0),
        )
        assertEquals(
            TransitionKind.Light,
            transitionKindFor(heavyFrom = false, heavyTo = false, initialDepth = 1, targetDepth = 1),
        )
    }

    @Test
    fun `重页优先降级_方向判定必须让位`() {
        // 顺序反了的话，重页在「推进」时照样拿到位移动画 —— 位移每帧重新 place + 重叠期多画一页，
        // 正好压在最重的那一帧上。真机现象只是「那几个页面还是卡」，很难反查到是这里。
        assertEquals(
            TransitionKind.Light,
            transitionKindFor(heavyFrom = false, heavyTo = true, initialDepth = 0, targetDepth = 2),
        )
        assertEquals(
            TransitionKind.Light,
            transitionKindFor(heavyFrom = true, heavyTo = false, initialDepth = 2, targetDepth = 0),
        )
        assertEquals(
            TransitionKind.Light,
            transitionKindFor(heavyFrom = true, heavyTo = true, initialDepth = 0, targetDepth = 0),
        )
    }

    @Test
    fun `重页优先降级是两边都看_否则进出重页是两种形态`() {
        // 2026-11-30 用户反馈：「从设置页返回的时候画面会抖一下，进出很割裂」。
        // 旧判据只看 `targetState.heavyFirstFrame`：
        //   进设置（目标 = 重页）→ fade-through；从设置回个人页（目标 = 轻页）→ 整页弹簧。
        // 同一条往返拿到两种形态，来回切就是「风格打架」。现在任一边是重页都走淡化。
        assertEquals(
            "进入重页：淡化",
            TransitionKind.Light,
            transitionKindFor(heavyFrom = false, heavyTo = true, initialDepth = 0, targetDepth = 1),
        )
        assertEquals(
            "离开重页：也必须是淡化（旧判据在这里会给出 Back）",
            TransitionKind.Light,
            transitionKindFor(heavyFrom = true, heavyTo = false, initialDepth = 1, targetDepth = 0),
        )
    }

    @Test
    fun `PageLevel 默认不标重页`() {
        // 默认 false 是台账的闸门：不加 `heavyFirstFrame` 的路由不该被降级（否则全站都没方向感了）
        assertFalse("默认不能是重页", PlainPageLevel(1).heavyFirstFrame)
    }

    // ── 覆盖的「谁在上面」 ──

    @Test
    fun `覆盖：前进时新页在上_返回时旧页在上`() {
        // 覆盖是**两层同时在场**，绘制层次不能靠组合顺序（`AnimatedContent` 的内部次序是实现细节，
        // 升级 Compose 就可能反过来）。前进：新页压住旧页；返回：走掉的旧页压在上面 ——
        // 否则「滑走、露出下面那页」会变成「被下面那页盖住」，观感是「返回时画面被一张旧图盖掉」。
        val incomingZ = coverLayerZ(isCurrent = true, kindFromLayer = TransitionKind.Light)
        assertTrue(
            "前进：新页必须在旧页之上",
            incomingZ > coverLayerZ(isCurrent = false, kindFromLayer = TransitionKind.Forward),
        )
        assertTrue(
            "返回：走掉的旧页必须压在新页之上",
            coverLayerZ(isCurrent = false, kindFromLayer = TransitionKind.Back) > incomingZ,
        )
        assertEquals(
            "淡化档两段不重叠，层次恒 0",
            0f,
            coverLayerZ(isCurrent = false, kindFromLayer = TransitionKind.Light),
            0f,
        )
    }

    @Test
    fun `可见性必须以 State 下发_页面体不许在组合期读它`() {
        // 真机探针（2026-11-29，`[重组] X 第 N 次`）量到：切一次 Tab，进入和离开的两页都会重跑页面体
        // （合 50–70ms 重组）。唯一原因就是「我是不是当前页」这个布尔值在**组合期**被读了 ——
        // 页面因此无法被 Compose 跳过。修法是同时下发一个 `State<Boolean>`，
        // 页面只在 effect / snapshotFlow 里读值。
        val text = File("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
            .readText()
            .lines()
            .filterNot { line ->
                val t = line.trimStart()
                t.startsWith("import") || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
            }
            .joinToString("\n")
        assertTrue(
            "必须提供 LocalPageActiveState（State 版）",
            text.contains("val LocalPageActiveState = staticCompositionLocalOf<State<Boolean>>"),
        )
        assertTrue(
            "PageResumeEffect 必须在 effect 里读可见性",
            text.contains("snapshotFlow { active.value }"),
        )
        assertFalse(
            "resume 不许再退回「组合期状态 + 自增 tick」的写法（`rememberPageResumeTick`）—— " +
                "页面只要在组合期读它，切一次 Tab 就必然整页重组",
            text.contains("fun rememberPageResumeTick") || text.contains("mutableIntStateOf"),
        )
        assertFalse(
            "页面不许在组合期直接读 LocalPageActive 的值（旧写法 `val visible = LocalPageActive.current`）",
            text.contains("val visible = LocalPageActive.current"),
        )
        assertEquals(
            "三个切换器（PageSwitcher / TabSwitcher 保活层 / PanelSwitcher）都要下发 State 版",
            3,
            Regex("LocalPageActiveState provides").findAll(text).count(),
        )
    }

    @Test
    fun `页面重新可见必须走 PageResumeEffect_不许再下发组合期 tick`() {
        // 379：`rememberPageResumeTick()` 返回的 Int 是组合期状态 —— 可见性一翻转，页面为了读
        // 新的键就必须重组一次（377 探针里那是切一次 Tab 两页各 50–70ms 的一部分）。
        // 现在统一走 `PageResumeEffect`：组合期只取 State 对象，值只在 effect 里观察。
        // 这条钉子扫全 App 主源码，防止哪天又有人把 tick 加回某个页面。
        val offenders = File("src/main/java")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                file.readText().lines().any { line ->
                    val t = line.trimStart()
                    !t.startsWith("//") && !t.startsWith("*") && !t.startsWith("import") &&
                        (t.contains("rememberPageResumeTick(") || t.contains("+ resumeTick"))
                }
            }
            .map { it.path }
            .toList()
        assertEquals(
            "重新可见必须用 PageResumeEffect（effect 里 snapshotFlow），不许在页面里拼组合期 tick。违规：$offenders",
            emptyList<String>(),
            offenders,
        )
    }

    @Test
    fun `层级页必须走弹簧覆盖_两页各动一半的老写法不许回来`() {
        // 回归钉子：`pageTransform` 是「新页滑入 1/10 + 旧页反向淡出」的老实现 —— 新页靠位移、
        // 旧页靠淡化，两个运动体。层级页现在统一走覆盖（前进盖、返回滑走），它必须消失；
        // 同时层次必须经 `coverLayerZ` 显式给，不能指望组合顺序。
        val text = File("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
            .readText()
            .lines()
            .filterNot { line ->
                val t = line.trimStart()
                t.startsWith("import") || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
            }
            .joinToString("\n")
        val cache = File("src/main/java/com/branchbase/ui/navigation/PageBackCache.kt")
            .readText()
            .lines()
            .filterNot { line ->
                val t = line.trimStart()
                t.startsWith("import") || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
            }
            .joinToString("\n")
        assertTrue("前进：新页整页从右侧盖上来（弹簧）", cache.contains("presence.animateTo(1f, CoverMotion.spec())"))
        assertTrue("返回：旧页整页向右滑走（同一个弹簧）", cache.contains("presence.animateTo(0f, CoverMotion.spec())"))
        assertTrue("层次必须由 coverLayerZ 显式给（zIndex）", text.contains("coverLayerZ(") && text.contains(".zIndex("))
        assertFalse(
            "老的 pageTransform（新页滑入 + 旧页反向淡出，两页各动一半）必须删掉",
            text.contains("pageTransform(") || cache.contains("pageTransform("),
        )
    }
}

/**
 * 只实现 [PageLevel] 的最小路由：钉住「默认不标重页」这条闸门。
 *
 * ⚠️ **必须是文件级类，不能写成测试函数里的匿名对象 / 局部类**：Kotlin 会把外层函数名编进类名
 * （`PageTransitionsTest$PageLevel 默认不标重页$plain$1.class`），而反引号里的方法是中文 ——
 * 在 locale 不是 UTF-8 的机器上，编译器写这个 class 文件时直接
 * `java.nio.file.InvalidPathException: Malformed input or input contains unmappable characters`
 * （本机就踩到了，报出来是「Internal compiler error」，真因在 `e:` 那一行）。
 * 反引号中文方法名本身没问题，**别在它里面声明类**。
 */
private class PlainPageLevel(override val depth: Int) : PageLevel
