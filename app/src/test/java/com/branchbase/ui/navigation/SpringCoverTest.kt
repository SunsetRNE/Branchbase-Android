package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「弹簧覆盖」过渡的钉子：方向纯函数 + 几条只有真机反复切 Tab 才看得出来的结构。
 *
 * JVM 单测里没有 Compose 运行时，**动效本身测不了**（帧、插值、绘制都跑不起来），
 * 所以这里和 `NavShellStructureTest` / `BackConsumptionTest` 同一套路：
 * 把「一旦被改坏只会表现为『感觉不对』」的那几条钉在源码上。
 *
 * 钉的四件事：
 * 1. **方向**：往右边的 Tab 切，新页必须从右边进来（反过来用久了会莫名别扭）；
 * 2. **只有一页在动**：被覆盖的那一页必须是零位移（两页同时动就是「过抖」的来源）；
 * 3. **首帧从侧边外开始**：进度对象要跟着 `state` 重建（否则第一帧先看到目标页在原位，闪一下再滑进来）；
 * 4. **旧页在覆盖期间继续画、落定后停画**：前者防「缝里露出底色」，后者是保活页的绘制代价；
 * 5. **接线**：首页 ⇄ 消息必须走 [SpringCoverSwitcher]（`NavDestination` 的声明次序 = 左 → 右），
 *    不许悄悄退回 fade-through —— 那样「覆盖」这个用户可见的契约就没了，而且不红不崩。
 */
class SpringCoverTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /**
     * 只留**代码行**（去掉整行注释与 import）再做匹配。
     *
     * 这几个文件的 KDoc 里到处是 `translationX` / `LocalPageActive` 这类词（那正是它们存在的价值），
     * 不滤掉注释的话，「只许有一处」的计数会被文档本身打爆 —— 钉子钉的必须是代码，不是注释。
     */
    private fun code(path: String): String = source(path).lines()
        .filterNot { line ->
            val t = line.trimStart()
            t.startsWith("import") || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        .joinToString("\n")

    private val coverPath = "src/main/java/com/branchbase/ui/navigation/SpringCover.kt"

    // ── 方向（纯函数） ──

    @Test
    fun `并列顺序变大是从右侧盖上来`() {
        assertEquals(1, coverDirection(fromOrder = 0, toOrder = 1))
        assertEquals(1, coverDirection(fromOrder = 1, toOrder = 3))
    }

    @Test
    fun `并列顺序变小是从左侧盖上来`() {
        assertEquals(-1, coverDirection(fromOrder = 1, toOrder = 0))
        assertEquals(-1, coverDirection(fromOrder = 3, toOrder = 1))
    }

    @Test
    fun `同一顺序没有方向`() {
        assertEquals(0, coverDirection(fromOrder = 0, toOrder = 0))
        assertEquals(0, coverDirection(fromOrder = 2, toOrder = 2))
    }

    @Test
    fun `首页在左_消息在右_方向与底部导航的左右次序一致`() {
        // 方向不是页面自己声明的，而是由枚举**声明次序**给出的（MainScreen 传 `order = { it.ordinal }`）。
        // 这条同时钉住那个隐含前提：NavDestination 的声明次序就是屏幕上的左右次序。
        // 不成立时只有真机才看得出来 —— 动画照常播，但每次切都跟手指方向相反。
        assertTrue(
            "NavDestination 的声明次序必须就是屏幕上的左右次序（首页在左、消息在右）",
            NavDestination.Home.ordinal < NavDestination.Notifications.ordinal,
        )
        assertEquals(
            "首页 → 消息：新页必须从右边进来",
            1,
            coverDirection(NavDestination.Home.ordinal, NavDestination.Notifications.ordinal),
        )
        assertEquals(
            "消息 → 首页：新页必须从左边进来",
            -1,
            coverDirection(NavDestination.Notifications.ordinal, NavDestination.Home.ordinal),
        )
    }

    // ── 结构钉子（源码级） ──

    @Test
    fun `只有一页在动_被覆盖的那一页零位移`() {
        val text = code(coverPath)
        assertTrue(
            "位移必须只挂在当前页上（`if (active && enter != null) translationX = ...`）：" +
                "两页同时动时相对速度一直在变，眼睛读成「画面在晃」—— 那正是用户说的「过度抖动感」",
            text.contains("if (active && enter != null) translationX"),
        )
        assertEquals(
            "translationX 只允许出现一处（当前页那一处）",
            1,
            Regex("translationX").findAll(text).count(),
        )
    }

    @Test
    fun `未参与切换的层必须能被整层跳过重组`() {
        // 真机实测（review/log-2026-11-29-perf.md）：第一版把 `enter`（每页新建的 Animatable）与 `dir`
        // 当普通参数下发给每一层，于是个人页切一次 Tab 把**三个页面全量重组**，
        // 切回「概览」那帧 191.5ms 全在「动画」段（旧淡化档同一操作 9~15ms）。
        // 三条判据：方向收进稳定实例、动画值只给当前页、内容 lambda 每条一套。
        val text = code(coverPath)
        assertTrue("方向必须走稳定实例（绘制期读）", text.contains("val run = remember { CoverRun() }"))
        assertTrue("动画值只给当前页（其余恒 null ⇒ 参数不变）", text.contains("enter = if (active) enter else null"))
        assertTrue(
            "内容 lambda 必须按 target 记忆，否则每次重组都重建、所有层跟着重组",
            text.contains("remember(target) { { latestContent.value(target) } }"),
        )
        assertTrue("CoverRun 必须标 @Stable（否则参数比较永远不等）", text.contains("@Stable\nprivate class CoverRun"))
    }

    @Test
    fun `首帧必须从侧边外开始`() {
        // 直觉写法 `remember { Animatable(1f) }` + effect 里 snapTo(0)：动画协程在下一帧才被调度，
        // 于是换页的第一帧画的是「目标页已经在原位」，随后跳回侧边再滑进来 —— 一次 16ms 的闪。
        // 必须跟随 state 重建进度对象，让它的**初始值**就是「在侧边外」。
        val text = code(coverPath)
        assertTrue(
            "覆盖进度必须是 `remember(state) { Animatable(...) }`：跟着目的地重建，" +
                "初始值在「冷启动」与「打断」两种情况下取 1f（不播进场 / 不播位移）",
            text.contains("Animatable(if (firstRun || interruptedHere) 1f else 0f)"),
        )
        assertTrue(
            "冷启动例外（firstRun）不能丢：否则冷启动的第一帧会从侧边滑进来",
            text.contains("firstRun"),
        )
    }

    @Test
    fun `覆盖期间只画被盖住的那一页_不是所有未隐藏的层`() {
        // 判据必须**精确到那一页**：个人页有 3 枚 Tab，若按「所有没隐藏的层都画」，
        // 第三枚也会被画出来，而且层次由 `visited` 顺序决定 —— 表现为「切到动态时底下闪了一下仓库」。
        // `running`（effect 维护，覆盖全程）+ `switchFrom`（`previous != state`，换页那一帧）缺一不可。
        val text = code(coverPath)
        assertTrue(
            "被盖住的那一页 = running ?: switchFrom；打断时恒 null（新页当帧已落定，旧页一帧都不画）",
            text.contains("val underlay: S? = if (interruptedHere) null else running ?: switchFrom"),
        )
        assertTrue("层次/可见性要下发到那一层", text.contains("visible = underlay == target"))
        assertTrue(
            "绘制门控必须是 `active || visible`（提前停画会让新页左侧那条缝露出底色）",
            text.contains("if (active || visible)"),
        )
        assertTrue(
            "一轮内切回原页（A→B→A）必须把进度直接归位，否则当前页停在屏幕外 → 整屏空白",
            text.contains("enter.snapTo(1f)"),
        )
    }

    @Test
    fun `连点打断必须当帧落定_不许重播覆盖`() {
        // 2026-11-30 用户反馈：「底下导航栏点几下就一直抖、收不住」。
        // 旧实现被取消时 `running` 停在上一轮的值，新页又从侧边滑一遍，被放弃的那页还当帧
        // 「归位到 0」——三个动作叠在一起就是来回抖。现在的规则：打断 = 直接落定。
        val text = code(coverPath)
        assertTrue(
            "打断的判据必须按 `state` 记住（换页那一帧取一次）：现读 running 会在动画第一帧就判成打断",
            text.contains("val interruptedHere = remember(state) { running != null }"),
        )
        assertTrue(
            "effect 里必须识别打断并直接返回（不 delay、不 animateTo）",
            Regex("if \\(interruptedHere\\) \\{\\s*running = null\\s*return@LaunchedEffect").containsMatchIn(text),
        )
        assertTrue(
            "打断时旧页必须一帧都不画（否则先闪一下错的页）",
            text.contains("val underlay: S? = if (interruptedHere) null else running ?: switchFrom"),
        )
    }

    @Test
    fun `换页必须过起播门控_并下发 State 版可见性`() {
        // 门控（B）：把目标页首帧的组合 / 首次绘制挪到位移开始之前 —— 真机探针量到这一帧是
        // 重组 50–70ms、首次绘制 20–200ms，叠在位移上就是「卡一下 → 猛地跳过去」。
        // State 版可见性（C）：页面只在 effect 里读，才不会因为「我是不是当前页」翻转而整页重组。
        val text = code(coverPath)
        assertTrue("必须显式 delay 门控再起播", text.contains("delay(CoverMotion.gateMs()"))
        assertTrue("必须下发 State 版可见性", text.contains("LocalPageActiveState provides activeState"))
    }

    @Test
    fun `SpringCoverSwitcher 必须下发 LocalPageActive`() {
        // 与 PageTransitionsTest 里那条同一个理由：退场 / 被盖住的旧页若拿到 true，
        // 它注册的返回键会继续抢事件（连按两次返回只生效一次）。
        val text = code(coverPath)
        assertEquals(
            "SpringCoverSwitcher 必须**恰好一处**下发 LocalPageActive（多一处就有页面漏判或重判）",
            1,
            Regex("LocalPageActive provides").findAll(text).count(),
        )
        assertTrue(
            "下发值必须由 pageIsCurrent 判定（`val active = pageIsCurrent(...)`）",
            text.contains("val active = pageIsCurrent(target, state)"),
        )
        assertTrue(
            "下发的必须是那个 active（同一帧里判一次、用一次）",
            text.contains("LocalPageActive provides active"),
        )
    }

    @Test
    fun `首页与消息走弹簧覆盖_不许退回 fade-through`() {
        val main = code("src/main/java/com/branchbase/ui/main/MainScreen.kt")
        assertTrue(
            "首页 ⇄ 消息必须由 SpringCoverSwitcher 渲染（用户可见的契约：新页从侧面盖上来）",
            main.contains("SpringCoverSwitcher("),
        )
        assertTrue(
            "方向必须由 NavDestination 的声明次序给出（order = { it.ordinal }）",
            main.contains("order = { it.ordinal }"),
        )
        assertTrue(
            "主界面不该再出现 TabSwitcher( —— 那套是「保活 + 淡化」，切 Tab 会退回到 fade-through",
            !main.contains("TabSwitcher("),
        )
    }

    @Test
    fun `个人主页三枚 Tab 也走弹簧覆盖_且每层自己铺底`() {
        // 个人页底部三枚 Tab（概览 / 仓库 / 动态）是同一个语义：左右并列的世界。
        // 它原来是 fade-through，中段空白读作「卡了一下」（用户 2026-11-29 报「比较生硬」）。
        val profile = code("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
        assertTrue("个人页三枚 Tab 必须走 SpringCoverSwitcher", profile.contains("SpringCoverSwitcher("))
        assertTrue("方向由 ProfileTab 的声明次序给出", profile.contains("order = { it.ordinal }"))
        assertTrue(
            "覆盖层必须自己铺不透明底（这三页原本都没背景，否则下面那页会从卡片空隙里透出来）",
            profile.contains("Box(Modifier.fillMaxSize().background(Primer.BackgroundPrimary))"),
        )
    }
}
