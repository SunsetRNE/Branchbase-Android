package com.branchbase.ui.rail

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 侧边工作栏的**接线钉子**（481；`docs/specs/side-rail-design.md` §6.3 的「B 写 481 的范围」）。
 *
 * 与 `GitWorkbenchWiringTest` / `ReadmeShellWiringTest` 同一套路：这些事**编译期一个都拦不住**，
 * 漏了的表现全是「真机上看一眼才知道」—— 侧栏画在别的 Tab 上、换边没落盘、设置页改了值侧栏还显示旧的、
 * 组件页的开关带了一堆解释性文字。所以按源码钉结构。
 *
 * 工作目录是模块目录（`app/`）；`:translate` 与 `:ui-kit` 的源码用 `../` 上去读。
 */
class SideRailWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    /** 去注释后的源码：钉的是「代码里有没有这件事」，KDoc 里写着同样的词不算。 */
    private fun code(path: String): String = source(path)
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .lines()
        .filterNot { it.trimStart().startsWith("//") }
        .joinToString("\n")

    private val hostPath = "src/main/java/com/branchbase/ui/rail/SideRailHost.kt"
    private val hostStatePath = "../translate/src/main/java/com/branchbase/translate/rail/TranslateRailHost.kt"
    private val stringsPath = "src/main/java/com/branchbase/ui/translate/TranslateRailStrings.kt"
    private val shellPath = "src/main/java/com/branchbase/ui/repository/ReadmeShell.kt"
    private val activityPath = "src/main/java/com/branchbase/MainActivity.kt"
    private val contributionPath =
        "../translate/src/main/java/com/branchbase/translate/rail/TranslateRailContribution.kt"
    private val moduleRailDir = File("../translate/src/main/java/com/branchbase/translate/rail")
    private val containerDir = File("../ui-kit/src/main/java/com/branchbase/uikit/rail")

    private fun moduleRailSources(): List<File> {
        assertTrue(
            "${moduleRailDir.path} 不存在：翻译宿主的段内容必须住在 :translate 的 rail 包里",
            moduleRailDir.isDirectory,
        )
        return moduleRailDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private fun containerSources(): List<File> {
        assertTrue(
            "${containerDir.path} 不存在：容器必须放在 :ui-kit 的 com.branchbase.uikit.rail 包里" +
                "（不能放 uikit/theme —— ThemeConvergenceTest 排除那一层）",
            containerDir.isDirectory,
        )
        return containerDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    // ── ① 宿主接同一个容器 ─────────────────────────────────────────────────

    @Test
    fun `根层宿主只接一次容器`() {
        val host = code(hostPath)
        assertEquals(
            "侧栏容器只有一个：481 的翻译宿主与 482 的 Git 宿主必须接**同一个** SideRail(",
            1,
            Regex("""\bSideRail\(""").findAll(host).count(),
        )
        assertTrue(
            "宿主必须把各宿主的声明交给容器（一条侧栏、两个宿主共存）",
            host.contains("contributions = contributions") &&
                host.contains("listOfNotNull(translateContribution, gitContribution)"),
        )
        assertTrue(
            "翻译宿主的段内容必须由 :translate 提供（宿主只做接线）",
            host.contains("TranslateRailContribution("),
        )
        assertTrue(
            "Git 宿主的段内容必须由 ui/repository 提供（宿主只做接线）",
            host.contains("GitRailContribution("),
        )
        assertTrue(
            "注册顺序：翻译在前、Git 在后（§7.6.1 第 1 条）",
            host.indexOf("TranslateRailContribution(") < host.indexOf("GitRailContribution("),
        )
    }

    @Test
    fun `翻译宿主不 import 任何 app 类型`() {
        val importApp = Regex("""^import com\.branchbase\.(ui|core)\.""", RegexOption.MULTILINE)
        val offenders = moduleRailSources().filter { file ->
            val text = code(file.path)
            importApp.containsMatchIn(text) || text.contains("com.branchbase.R")
        }
        assertTrue(
            ":translate 的段内容不许 import :app 的类型（依赖方向单向）：${offenders.map { it.name }}",
            offenders.isEmpty(),
        )
    }

    // ── ② 状态与返回键 ─────────────────────────────────────────────────────

    @Test
    fun `根层只挂一个返回处理器且不裸用 BackHandler`() {
        val host = code(hostPath)
        assertEquals(
            "根层只挂一个 InterceptingBackHandler（Collapsed 时不拦，不因为挂在根层就永远抢返回键）",
            1,
            Regex("""InterceptingBackHandler\(""").findAll(host).count(),
        )
        assertTrue(
            "返回键必须按深度收敛：enabled = railDepth(stage) > 0；弹窗浮层开着时先收弹窗、再退侧轨" +
                "（弹窗是根层自绘的一层、不是独立窗口，返回键到不了它）；" +
                "560 起 Git 模态弹窗排在最前（onModalBack）",
            host.contains("InterceptingBackHandler(") &&
                host.contains("enabled = railDepth(stage) > 0 || openPopup != null || gitRailHost.modalOpen,") &&
                host.contains("reRegisterKey = stage,") &&
                host.contains("if (gitRailHost.onModalBack()) return@InterceptingBackHandler") &&
                host.contains("if (openPopup != null) openPopup = null else stage = railBack(stage)"),
        )
        assertFalse(
            "宿主不许裸用 BackHandler（绕过 LocalPageActive）",
            Regex("""\bBackHandler\(""").containsMatchIn(host),
        )
        assertFalse(
            "宿主不许再用 PageBackHandler：它的回调在应用启动那一帧就注册，永远排在页面后面（485 真机复验）",
            host.contains("PageBackHandler("),
        )
    }

    @Test
    fun `宿主模态弹窗开着时正文与侧轨一起让出读屏与焦点`() {
        // 560：Git 的确认弹窗从独立窗口改成根层自绘的贴轨弹窗卡 —— 指针由弹窗的全屏接点层挡住
        // （点侧轨 = 点外面），读屏与焦点这两条通道要由宿主（正文）与容器（侧轨）各自隔离。
        val host = code(hostPath)
        assertTrue(
            "正文子树要在模态弹窗开着时隔离",
            host.contains("hiddenLayerIsolation(isCurrent = railDepth(stage) < 2 && !gitRailHost.modalOpen)"),
        )
        assertTrue("容器要知道模态弹窗开着", host.contains("modalOpen = gitRailHost.modalOpen,"))
        val rail = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt")
        assertTrue("容器要有 modalOpen 这个口", rail.contains("modalOpen: Boolean = false,"))
        assertTrue(
            "容器自己这一层要整体让出读屏与焦点",
            rail.contains("Modifier.clearAndSetSemantics { }.focusProperties { canFocus = false }"),
        )
        // 宿主那一侧的真源：在途时返回键只吞不关。
        val gitHost = code("src/main/java/com/branchbase/ui/repository/GitRailHost.kt")
        val backAt = gitHost.indexOf("internal fun onModalBack(")
        assertTrue("Git 宿主要给出 onModalBack", backAt >= 0)
        val backBody = gitHost.substring(backAt, gitHost.indexOf("\n    }", backAt))
        assertTrue(
            "在途时只吞不关",
            backBody.contains("if (!flow.busy) flow.cancel()") && backBody.contains("return true"),
        )
        // 562：「组织禁用复刻」弹层也算模态弹窗；Git 根层覆盖物里不再有独立窗口。
        assertTrue("禁用复刻弹层也要被返回键先接到", gitHost.contains("if (disabledReason != null) return true"))
        assertFalse(
            "Git 根层覆盖物里不许再有独立窗口",
            code("src/main/java/com/branchbase/ui/repository/GitRailOverlays.kt").contains("AlertDialog("),
        )
    }

    @Test
    fun `目标语言是组件页子页而不是弹窗`() {
        // 563：翻译「设置」组件页的目标语言十档从 AlertDialog（独立窗口，盖住侧轨与组件页）
        // 改成组件页的子页：点一项即生效并回设置页。
        val translate = code(contributionPath)
        assertFalse("翻译侧栏里不许再有独立窗口", translate.contains("AlertDialog("))
        assertTrue(
            "「设置」组件要声明目标语言子页",
            translate.contains("RailSubPage(") &&
                translate.contains("id = SUB_TARGET_LANGUAGE,") &&
                translate.contains("content = { TranslateTargetLanguageSub(onCommand) },"),
        )
        assertTrue("选择行开子页", translate.contains("scope.openSub(SUB_TARGET_LANGUAGE)"))
        assertTrue("点一项即生效并回设置页", translate.contains("closeSub()"))
        val registry = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/RailRegistry.kt")
        assertTrue("组件页作用域要有 closeSub", registry.contains("fun closeSub()"))
        val sheet = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/RailSheet.kt")
        assertTrue("子页的关闭要接回容器", sheet.contains("onCloseSub: () -> Unit,"))
        val rail = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt")
        assertTrue(
            "容器里回组件页 = 退一层（与返回键 / 握柄同一条链路）",
            rail.contains("onCloseSub = { if (stage is RailStage.SubSheet) onStageChange(railBack(stage)) },"),
        )
    }

    @Test
    fun `页面切换与声明变化都会收起`() {
        val host = code(hostPath)
        assertTrue(
            "pageToken 变化要整体收起",
            host.contains("LaunchedEffect(pageToken) {") &&
                host.contains("stage = RailStage.Collapsed"),
        )
        assertTrue(
            "深链接例外：先挂起，等那枚组件**真的可用**再开（484 起 workspace 恒声明但首帧置灰，判据从「声明出来」换成「可用」）",
            host.contains("pendingDeepLink = gitRailHost.consumeDeepLink()?.componentId") &&
                host.contains("LaunchedEffect(pendingDeepLink, availableIds)") &&
                host.contains("if (want in availableIds)") &&
                host.contains("stage = RailStage.Sheet(want)"),
        )
        assertTrue(
            "选中组件不再可用时要收起（条件件消失、或组件变置灰时组件页必须跟着收起，577）",
            host.contains("railAfterDeclarationChange(stage, availableIds)") &&
                !host.contains("declaredIds"),
        )
        // 容器自己也按「可用」归一（它不知道深链接在不在途）：判据同样是 available，不是「声明」
        val rail = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt")
        assertTrue(
            "容器的归一判据是可用组件",
            rail.contains("contributions.flatMap { it.components }.filter { it.available }.map { it.id }.toSet()") &&
                rail.contains("railAfterDeclarationChange(stage, available)"),
        )
    }

    // ── ③ 设置镜像读时取（不许再存一次性快照）───────────────────────────────

    @Test
    fun `宿主不存设置快照`() {
        val state = code(hostStatePath)
        assertFalse(
            "宿主不许再存一份设置镜像（旧面板的 settings 一次性快照会说谎）",
            state.contains("TranslateSettings") || state.contains("TranslateConfig"),
        )
        val shell = code(shellPath)
        assertFalse(
            "壳侧 bind 不许再把一次性设置镜像推给宿主",
            shell.contains("settings = TranslateSettings.read"),
        )
        assertTrue(
            "组件页必须读时取设置（TranslateSettings 有进程内缓存、写时失效）",
            code(contributionPath).contains("TranslateSettings.read(context)"),
        )
    }

    // ── ④ 宿主缝：5 个调用点都传页面身份 ───────────────────────────────────

    @Test
    fun `五个正文页都传页面身份`() {
        val expected = mapOf(
            "src/main/java/com/branchbase/ui/repository/RepositoryOverviewScreen.kt" to "PAGE_README",
            "src/main/java/com/branchbase/ui/repository/IssueDetailScreen.kt" to "PAGE_ISSUE",
            "src/main/java/com/branchbase/ui/repository/RepositoryDetailScreens.kt" to "PAGE_PULL",
            "src/main/java/com/branchbase/ui/repository/ReleaseScreens.kt" to "PAGE_RELEASE",
        )
        expected.forEach { (path, key) ->
            assertTrue("$path 必须传页面身份（$key）", code(path).contains("pageKey = $key"))
        }
        val release = code("src/main/java/com/branchbase/ui/repository/ReleaseScreens.kt")
        assertTrue("发布说明预览是另一页（短页）：只留「数据」", release.contains("pageKey = PAGE_RELEASE_PREVIEW"))
    }

    @Test
    fun `页面活跃由壳显式下发`() {
        val shell = code(shellPath)
        assertTrue(
            "保活 Tab 下 bind/unbind 不随可见性变：壳必须把 LocalPageActive 推给宿主",
            shell.contains("LocalPageActive.current") && shell.contains("setPageActive(pageActive)"),
        )
        val state = code(hostStatePath)
        assertTrue("宿主必须真的存页面活跃", state.contains("var pageActive by mutableStateOf(false)"))
    }

    @Test
    fun `翻译宿主按 WebView 实例记住最后快照`() {
        // 570：WebView 被摘下来再挂回去（不 destroy）时模块会重新 bind 同一个实例，页面脚本不会自己重报 ——
        // 不补回去的话侧栏会显示成「本页翻译关」。
        val state = code(hostStatePath)
        assertTrue(
            "按实例（弱引用）记住最后快照",
            state.contains("private val lastSnapshots = WeakHashMap<Any, TranslatePageSnapshot>()"),
        )
        val bindAt = state.indexOf("fun bind(owner: Any")
        val bindBody = state.substring(bindAt, state.indexOf("\n    }", bindAt))
        assertTrue(
            "重新绑定时恢复它最后一次上报的快照",
            bindBody.contains("this.snapshot = lastSnapshots[owner] ?: TranslatePageSnapshot()"),
        )
        val updateAt = state.indexOf("fun update(owner: Any")
        val updateBody = state.substring(updateAt, state.indexOf("\n    }", updateAt))
        assertTrue("上报时记进表里", updateBody.contains("lastSnapshots[owner] = snapshot"))
        val boot = source("../translate/src/main/assets/translate/03-boot.js")
        assertTrue("脚本已开时也上报一次", boot.contains("if (state.on) { IT.report(); return; }"))
    }

    // ── ⑤ 文案：模块出 key、壳做穷尽映射 ───────────────────────────────────

    @Test
    fun `文案键由壳侧穷尽映射且模块不碰 R`() {
        assertTrue("壳侧映射必须是穷尽 when（漏一个 key 编译不过）", code(stringsPath).contains("when (key)"))
        moduleRailSources().forEach { file ->
            val text = code(file.path)
            assertFalse(
                "${file.name} 不许碰 R（模块不建 res、不复制 :app 的值）",
                text.contains("R.string.") || text.contains("stringResource"),
            )
        }
        assertTrue(
            "根层宿主必须 provide 文案解析器",
            code(hostPath).contains("LocalTranslateRailStrings provides AppTranslateRailStrings"),
        )
        assertFalse("MainActivity 不再需要旧的悬浮球宿主", code(activityPath).contains("TranslateBubble"))
    }

    /**
     * Provider 必须在**调用点之前**（`contains` 断言挡不住顺序）。
     *
     * 段内容 `TranslateRailContribution(...)` 读 `LocalTranslateRailStrings.current`，而 Provider 只覆盖
     * 它自己 lambda 的子树 —— 放在调用点之后的话，启动时不崩（宿主不出现就 `return null`），
     * **一旦正文页绑上、活跃且 `snapshot.on = true` 就必崩**（读到 `error(...)` 默认值）。
     */
    @Test
    fun `文案解析器在段内容调用点之前 provide`() {
        val host = code(hostPath)
        val providerAt = host.indexOf("LocalTranslateRailStrings provides AppTranslateRailStrings")
        val contributionAt = host.indexOf("TranslateRailContribution(")
        assertTrue("找不到 Provider 或段内容调用点", providerAt >= 0 && contributionAt >= 0)
        assertTrue(
            "Provider 必须写在 TranslateRailContribution(...) 之前（否则段内容读到 error 默认值、一开翻译就崩）",
            providerAt in 0 until contributionAt,
        )
        // 段内容本身也必须落在 Provider 的 lambda 里（Box 之前）
        val boxAt = host.indexOf("Box(modifier)")
        assertTrue("段内容调用点必须在 Box(modifier) 之前", contributionAt in 0 until boxAt)
    }

    // ── ⑥ 日志锚点 ─────────────────────────────────────────────────────────

    @Test
    fun `侧栏日志锚点落在 app 且登记进表`() {
        assertTrue(
            "tag 常量必须落在 :app 源码里（LogAnchorsTest 只扫 app/src/main/java）",
            code(hostPath).contains("const val SIDE_RAIL_LOG_TAG = \"侧边栏\""),
        )
        assertTrue(
            "锚点必须登记进 LOG_ANCHORS",
            source("src/main/java/com/branchbase/ui/log/Logging.kt").contains("SIDE_RAIL_LOG_TAG to "),
        )
        (moduleRailSources() + containerSources()).forEach { file ->
            val text = code(file.path)
            assertFalse("${file.name} 里不许出现日志 tag 字面量", text.contains("\"侧边栏\""))
            assertFalse("${file.name} 里不许声明 LOG_TAG 常量", text.contains("LOG_TAG"))
        }
    }

    // ── ⑦ 容器与段内容的硬约束 ─────────────────────────────────────────────

    @Test
    fun `侧栏源码里阴影只走 cardShadow`() {
        val roots = moduleRailSources() + containerSources() + listOf(
            File(hostPath), File(hostStatePath), File(stringsPath),
        )
        val offenders = roots.flatMap { file ->
            Regex("""(?<!card)shadow\(""").findAll(code(file.path))
                .map { "${file.path}: ${it.value}" }
                .toList()
        }
        assertTrue("侧栏源码里出现了裸 shadow(（阴影只走 cardShadow 档位）：$offenders", offenders.isEmpty())
    }

    @Test
    fun `组件页不是 Dialog 或 Popup`() {
        val offenders = containerSources().filter { file ->
            val text = code(file.path)
            text.contains("Dialog(") || text.contains("Popup(")
        }
        assertTrue(
            "组件页必须留在 ImeContentHost 的组合树里（独立窗口拿不到根的 imePadding）：${offenders.map { it.name }}",
            offenders.isEmpty(),
        )
    }

    @Test
    fun `根层宿主不给容器挂指针`() {
        val host = code(hostPath)
        assertFalse(
            "根层覆盖层的容器不许挂 pointerInput / clickable（收起态必须完全穿透）",
            host.contains("pointerInput") || host.contains("clickable"),
        )
    }

    /**
     * 容器**自己**的根节点也不许接指针（只看宿主文件不够）。
     *
     * 根层的覆盖层容器一旦挂上 `pointerInput` / `clickable`，就会把正文与悬浮底栏的触摸全吃掉 ——
     * 收起态必须完全穿透。所以把容器里每个 `BoxWithConstraints(` 到 `) {` 之间的 modifier 链扫一遍。
     */
    @Test
    fun `容器根节点的 modifier 链不接指针`() {
        val offenders = containerSources().flatMap { file ->
            val text = code(file.path)
            Regex("""BoxWithConstraints\(([\s\S]*?)\) \{""").findAll(text)
                .filter { match ->
                    val head = match.groupValues[1]
                    head.contains("pointerInput") || head.contains("clickable")
                }
                .map { "${file.name}: ${it.groupValues[1].trim()}" }
                .toList()
        }
        assertTrue(
            "容器根节点的 modifier 链里出现了 pointerInput / clickable（根层覆盖层必须完全穿透）：$offenders",
            offenders.isEmpty(),
        )
    }

    /**
     * 组件页的遮罩必须在面板**之前**组合，且是 `fillMaxSize()`（§2.3 / §2.6）。
     *
     * 遮罩在根层自绘才盖得住悬浮底栏；顺序反了遮罩会压在面板上面，「再点一次收起」点不到。
     */
    @Test
    fun `组件页遮罩在面板之前组合且铺满`() {
        val sheet = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/RailSheet.kt")
        val scrimAt = sheet.indexOf("RailScrimAlpha")
        val panelAt = sheet.indexOf("railPaneTitle(")
        assertTrue("找不到遮罩或面板（RailSheet.kt 的结构变了）", scrimAt >= 0 && panelAt >= 0)
        assertTrue("遮罩必须在面板之前组合", scrimAt in 0 until panelAt)
        val scrimHead = sheet.substring(sheet.lastIndexOf("Box(", scrimAt), scrimAt)
        assertTrue("遮罩那一块必须 fillMaxSize()（要盖住正文与悬浮底栏）", scrimHead.contains("fillMaxSize()"))
    }

    /**
     * 组件页遮罩的 `clickable` 不许带水波纹（580）。
     *
     * 遮罩铺满整屏：默认的 indication 会在半透明层上炸开一圈全屏涟漪。与 `RailOverlayCard` 的模态接点层同一条。
     */
    @Test
    fun `组件页遮罩点按不带水波纹`() {
        val sheet = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/RailSheet.kt")
        val scrimAt = sheet.indexOf("RailScrimAlpha")
        assertTrue("找不到遮罩（RailSheet.kt 的结构变了）", scrimAt >= 0)
        val scrim = sheet.substring(scrimAt, sheet.indexOf("railPaneTitle(", scrimAt))
        assertTrue("遮罩的 clickable 要 indication = null", scrim.contains("indication = null"))
        assertFalse("遮罩不许退回不带 indication 的 clickable(onClick = …)", scrim.contains("clickable(onClick = onClose)"))
    }

    /**
     * 动效时长的第一个实参必须过 `MotionRuntime.duration`。
     *
     * 形如 `tween(220)` 的写法在「关闭动效」档不会当帧到位 —— 侧栏收起时会留下一段没人接的动画。
     */
    @Test
    fun `每个 tween 的时长都过 MotionRuntime`() {
        val motion = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/RailMotion.kt")
        val allowed = setOf(
            "railCellFadeMs()",
            "railBodyRevealMs()",
            "railSheetRevealMs()",
            "railSelectionMs()",
            "durationMs",
        )
        val firstArgs = tweenFirstArgs(motion)
        assertTrue("一个 tween( 都没扫到，判据写歪了", firstArgs.isNotEmpty())
        val offenders = firstArgs.filterNot { it in allowed }
        assertTrue(
            "RailMotion.kt 里有 tween 的时长没过 MotionRuntime.duration：$offenders",
            offenders.isEmpty(),
        )
    }

    /** 每个 `tween(` 的**第一个实参**（括号配平后按顶层逗号切；`railCellFadeMs()` 里的括号不能切）。 */
    private fun tweenFirstArgs(text: String): List<String> {
        val out = mutableListOf<String>()
        var from = 0
        while (true) {
            val at = text.indexOf("tween(", from)
            if (at < 0) break
            var depth = 0
            var i = at + "tween".length
            val start = i + 1
            var end = text.length
            while (i < text.length) {
                when (text[i]) {
                    '(' -> depth++
                    ')' -> {
                        depth--
                        if (depth == 0) {
                            end = i
                            break
                        }
                    }
                }
                i++
            }
            out += text.substring(start, end).substringBefore(',').trim()
            from = end
        }
        return out
    }

    @Test
    fun `组件页里的开关行只有标签与开关`() {
        val contribution = code(contributionPath)
        assertFalse(
            "开关行不许带「关掉会怎样」的说明（§4.12：副作用说明留在 App 设置页）",
            contribution.contains("desc =") || contribution.contains("sub ="),
        )
        assertTrue(
            "开关行只有标签 + 开关（564 起是设置风格的 RailSwitchRow + Switch）",
            contribution.contains("RailSwitchRow(") &&
                contribution.contains("Switch(") &&
                contribution.contains("onCheckedChange = onChange"),
        )
        assertFalse(
            "开关行不许挂 supportingContent（那会变成一行解释性副标题，§4.12）",
            contribution.contains("supportingContent"),
        )
    }

    @Test
    fun `组件页里的可滚动内容走设置页的行`() {
        // 564：Git 四档与翻译组件页里的可点行 / 出口行改成设置页那一套（卡片 + 48dp 行 + 图标牌 + 分隔线）。
        val panels = listOf(
            "src/main/java/com/branchbase/ui/repository/GitWorkspacePanel.kt",
            "src/main/java/com/branchbase/ui/repository/CommitGraphPanel.kt",
            "src/main/java/com/branchbase/ui/repository/GitRefsPanel.kt",
            "src/main/java/com/branchbase/ui/repository/GitFileHistoryPanel.kt",
        ).map { code(it) }
        assertTrue(
            "Git 四档的出口行走 PanelActionRow，并装在 SettingsSection 卡片里",
            panels[0].contains("internal fun PanelActionRow(") && panels[0].contains("SettingsSection("),
        )
        assertFalse("侧栏四档里不许再有 PanelChip(", panels.any { it.contains("PanelChip(") })
        assertTrue("提交行 48dp", panels[1].contains("internal val GRAPH_ROW_HEIGHT = 48.dp"))
        assertTrue("文件历史行 48dp", panels[3].contains("internal val HISTORY_ROW_HEIGHT = 48.dp"))
        val settingsRow = code("src/main/java/com/branchbase/ui/settings/SettingsRow.kt")
        assertTrue("InfoRow 的图标语义色不许再漏传", settingsRow.contains("RowIcon(icon, name, tint)"))
        val translate = code(contributionPath)
        assertTrue("翻译组件页的行装在 RailCard 里", translate.contains("private fun RailCard(") && translate.contains("cardSurface()"))
        assertTrue(
            "翻译组件页的开关行走设置风格的行",
            translate.contains("RailSwitchRow(") && translate.contains("defaultMinSize(minHeight = RailRowMinHeight)"),
        )
    }

    @Test
    fun `没有分组小标题与解释性副标题`() {
        val contribution = code(contributionPath)
        assertFalse("组件页里不许再画 BlockTitle 分组小标题（§4.12）", contribution.contains("BlockTitle"))
        assertFalse("旧面板那条「更多设置见…」必须删掉", contribution.contains("NOTE_MORE_SETTINGS"))
        assertFalse(
            "「重置悬浮球」已删（第二轮裁决第 8 条）",
            contribution.contains("resetBall") || contribution.contains("ACTION_RESET"),
        )
        assertFalse(
            "旧面板文件必须整块替换（不是搬）",
            File("src/main/java/com/branchbase/ui/translate/TranslateBubble.kt").exists(),
        )
    }

    @Test
    fun `动画时长不写死数字`() {
        val host = code(hostPath)
        assertFalse("宿主不许自己写动画时长（时长过 MotionRuntime.duration）", host.contains("tween("))
        val container = containerSources().joinToString("\n") { code(it.path) }
        assertTrue("容器的时长必须过 MotionRuntime.duration", container.contains("MotionRuntime.duration("))
        assertTrue("动画值必须在 graphicsLayer 里读", container.contains("graphicsLayer"))
    }

    /**
     * 侧轨的返回处理器必须**启用那一刻才注册**（485）。
     *
     * `OnBackPressedDispatcher` 的优先级是**注册顺序**（后注册的先被调用），而「组合顺序」只在同一次
     * 组合里等于注册顺序。根层这一层在应用启动那一帧就组合完了：用 `PageBackHandler` 的话它的回调永远
     * 排在最底下，页面之后（进页面那一帧）注册的处理器优先级更高 —— 侧轨展开着按返回键直接回上一页
     * （484 真机复验复现；484 试过「挪到 `content()` 之后组合」，但那一刻 `content()` 里只有首页）。
     */
    @Test
    fun `侧轨的返回处理器启用时才注册`() {
        val host = code(hostPath)
        assertTrue(
            "宿主必须用 InterceptingBackHandler（启用那一刻才注册），并让组件页 / 子页打开时重新注册",
            host.contains("InterceptingBackHandler(") && host.contains("reRegisterKey = stage,"),
        )
        val nav = code("src/main/java/com/branchbase/ui/navigation/PageTransitions.kt")
        assertTrue(
            "找不到 InterceptingBackHandler（PageTransitions.kt 的结构变了）",
            nav.contains("fun InterceptingBackHandler("),
        )
        assertTrue(
            "必须按 handle 决定注册 / 摘掉（启用那一刻才 addCallback，排在最后 = 优先级最高）",
            nav.contains("DisposableEffect(dispatcher, handle, reRegisterKey)") &&
                nav.contains("if (handle) dispatcher.addCallback(callback) else callback.remove()"),
        )
        assertTrue(
            "摘掉必须写在 onDispose 里（重组换键 / 离开组合都要摘）",
            nav.contains("onDispose { callback.remove() }"),
        )
        assertTrue(
            "判定仍要走 shouldHandleBack（根层拿不到页面级 LocalPageActive，但语义要一致）",
            nav.contains("val handle = shouldHandleBack(enabled, LocalPageActive.current)"),
        )
    }

    // ── ⑧ 484：触控与滚动渐隐的两条硬修 ─────────────────────────────────────

    /**
     * 握柄命中区必须挂 `systemGestureExclusion`。
     *
     * 手势导航下左右两缘**都是**系统返回区；握柄贴着停靠边，不排除的话横向拖动（换边）会被系统
     * 当成返回 —— 481 / 482 全仓 0 处排除，用户的原话是「触控体验比较差」。
     */
    @Test
    fun `握柄命中区排除系统手势`() {
        val rail = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt")
        assertTrue(
            "握柄必须挂 systemGestureExclusion()（否则横向拖动与系统侧滑返回抢同一条边）",
            rail.contains(".systemGestureExclusion()"),
        )
        val handleAt = rail.indexOf("private fun RailHandle(")
        val exclusionAt = rail.indexOf(".systemGestureExclusion()")
        assertTrue("排除区必须挂在握柄上（RailHandle 之后）", handleAt in 0 until exclusionAt)
    }

    /**
     * 全轨图标唯一（584；§5.4）。
     *
     * 侧轨那一列上（固定件 / 组件 / 动作 / 更多 / 二级 / 状态牌的主动作）不许两枚同图标：
     * 575 之前状态牌与「分支切换」同用 `CallSplit`，584 之前「翻译当前视口」与「看图」同用 `Visibility`、
     * 「翻译中」与 Git 的「刷新」同用 `Sync`。组件页**里面**的行不在此列（它们不在侧轨上）。
     */
    @Test
    fun `全轨图标唯一`() {
        val declaration =
            Regex("""^\s*(?:icon|actionIcon) = BranchbaseIcons\.(?:AutoMirrored\.)?Filled\.(\w+)""")
        val opener = Regex("""(RailFixedItem\.\w+|RailComponent|RailAction|RailMoreEntry|RailNavRow|RailRow)\(""")
        val onRail = setOf("RailFixedItem.Switch", "RailFixedItem.Status", "RailComponent", "RailAction", "RailMoreEntry")
        val icons = mutableListOf<String>()
        for (path in listOf(contributionPath, "src/main/java/com/branchbase/ui/repository/GitRailContribution.kt")) {
            val lines = code(path).lines()
            lines.forEachIndexed { index, line ->
                val icon = declaration.find(line)?.groupValues?.get(1) ?: return@forEachIndexed
                // 往回找最近的构造器：声明（侧轨上）算数，组件页里的行（RailNavRow / RailRow）不算
                val owner = (index - 1 downTo 0)
                    .asSequence()
                    .mapNotNull { opener.find(lines[it]) }
                    .firstOrNull()
                    ?.groupValues
                    ?.get(1)
                if (owner in onRail) icons += icon
            }
        }
        assertTrue(
            "扫描没认出货架上的图标（源码结构变了，钉子要跟着改）：只认出 ${icons.size} 枚",
            icons.size >= 24,
        )
        val duplicates = icons.groupingBy { it }.eachCount().filterValues { it > 1 }
        assertTrue("侧轨上有重复图标：$duplicates", duplicates.isEmpty())
        val translate = code(contributionPath)
        assertTrue(
            "「翻译当前视口」用 Dashboard（「看图」保留 Visibility）",
            translate.contains("icon = BranchbaseIcons.Filled.Dashboard,"),
        )
        assertTrue("「翻译中」状态行用 AutoAwesome", translate.contains("BranchbaseIcons.Filled.AutoAwesome,"))
    }

    /**
     * 握柄常态色必须用 `Primer.BorderControl`（574）。
     *
     * 深色下侧轨底是 `#161B22`，`BorderEmphasis`（`#30363D`）对它的对比度只有 1.42:1 —— 握柄几乎看不见；
     * `BorderControl`（`#6E7681`）是 3.77:1，过 WCAG 1.4.11（非文字控件 ≥ 3:1）。浅色下两者都是纯黑，外观不变。
     */
    @Test
    fun `握柄常态色在深色下看得见`() {
        val rail = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt")
        assertTrue(
            "握柄常态色必须是 Primer.BorderControl（深色下 BorderEmphasis 对侧轨底只有 1.42:1）",
            rail.contains(".background(if (dragging) Primer.Blue500 else Primer.BorderControl)"),
        )
        assertFalse("握柄不许退回 Primer.BorderEmphasis", rail.contains("else Primer.BorderEmphasis"))
    }

    /**
     * 状态牌角标的字号固定 9 dp（576）。
     *
     * 角标是固定尺寸的装饰（压在 28 dp 图标牌的角上）：写成 `9.sp` 时系统字体放大多少它就大多少，
     * 角标从 16 dp 的圆里漫出去。要按 `fontScale` 反算（`Dp.toSp()` 在当前密度下就是「这么多 dp 等于多少 sp」）。
     */
    @Test
    fun `状态牌角标字号固定 9dp 不随系统字体放大`() {
        val rail = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt")
        assertTrue(
            "角标字号要按 fontScale 反算成固定 9 dp",
            rail.contains("with(LocalDensity.current) { RailStatusBadgeTextSizeDp.toSp() }"),
        )
        assertTrue("字号常量以 dp 记", rail.contains("internal val RailStatusBadgeTextSizeDp = 9.dp"))
        assertFalse("角标不许直接用 sp 字号", rail.contains("fontSize = RailStatusBadgeTextSize"))
    }

    /**
     * 握柄跟随布局方向（581）。
     *
     * `RailSide` 是**逻辑边**（`Right` = 布局的 end 侧）：本体用 `Alignment.TopEnd`、组件页与浮层都是方向感知的，
     * 只有握柄原先按物理像素算 —— RTL 下会与本体分处两侧。
     */
    @Test
    fun `握柄跟随布局方向`() {
        val rail = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt")
        assertTrue(
            "握柄的落点按布局方向换算",
            rail.contains("val atPhysicalEnd = (side == RailSide.Right) == (layoutDirection == LayoutDirection.Ltr)"),
        )
        assertFalse(
            "握柄不许退回纯物理像素的 restX",
            rail.contains("val restX = if (side == RailSide.Right) maxX else 0f"),
        )
        assertTrue("换边判定带上布局方向", rail.contains("layoutDirection = layoutDirection,"))
        assertTrue(
            "指针协程的键带上布局方向与停靠边",
            rail.contains(".pointerInput(containerWidthPx, layoutDirection, side)"),
        )
        val stage = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/RailStage.kt")
        assertTrue(
            "railSideAfterDrag 按布局方向换算",
            stage.contains("layoutDirection: LayoutDirection,") &&
                stage.contains("if (physicallyLeft == (layoutDirection == LayoutDirection.Ltr)) RailSide.Left else RailSide.Right"),
        )
    }

    /**
     * 展开态握柄贴侧轨本体的内侧（587，用户裁决）。
     *
     * 「轨道铺开了，握柄也要跑到侧轨位置」：收起态贴屏幕边，展开态贴本体朝正文的那条边，
     * 两个落点之间读**本体那段展开进度**（同一个值，不是第二个运动体）。
     */
    @Test
    fun `展开态握柄贴侧轨本体内侧`() {
        val rail = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt")
        val handleAt = rail.indexOf("private fun RailHandle(")
        assertTrue("找不到 RailHandle", handleAt >= 0)
        val handle = rail.substring(handleAt, rail.indexOf("\n}\n", handleAt))
        assertTrue("握柄收本体的展开进度", handle.contains("bodyReveal: RailRevealState,"))
        assertTrue(
            "命中区跟着本体进度走",
            handle.contains("railHandleRestX(atPhysicalEnd, containerWidthPx, railWidthPx, hitWidthPx, bodyReveal.progress.value)"),
        )
        assertTrue(
            "胶囊跟着本体进度走",
            handle.contains("railHandlePillX(atPhysicalEnd, hitWidthPx, insetPx, pillWidthPx, bodyReveal.progress.value)"),
        )
        assertTrue("调用处把本体进度传进去", rail.contains("bodyReveal = bodyReveal,"))
        val stage = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/RailStage.kt")
        assertTrue(
            "命中区的两个落点：屏幕边 / 本体内侧",
            stage.contains("val collapsed = if (atPhysicalEnd) containerWidthPx - hitWidthPx else 0f") &&
                stage.contains("val expanded = if (atPhysicalEnd) containerWidthPx - railWidthPx else railWidthPx - hitWidthPx"),
        )
        assertTrue(
            "胶囊的两个落点：屏幕边那一端 / 本体内侧那一端",
            stage.contains("val collapsed = if (atPhysicalEnd) atEnd else insetPx") &&
                stage.contains("val expanded = if (atPhysicalEnd) insetPx else atEnd"),
        )
    }

    /**
     * 滚动渐隐必须挂在 `verticalScroll` **外层**。
     *
     * 481 把它挂在里面：`drawWithContent` 拿到的 `size` 是内容高度，渐隐画在内容末尾而不是可视区末尾，
     * 可视区底边那枚图标被硬裁成几像素（用户截图里 ②③ 段之间那粒黑点）。
     */
    @Test
    fun `滚动渐隐挂在 verticalScroll 外层`() {
        val rail = code("../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt")
        val fadeAt = rail.indexOf(".railScrollFade(")
        val scrollAt = rail.indexOf(".verticalScroll(")
        assertTrue("找不到渐隐或滚动（SideRail.kt 的结构变了）", fadeAt >= 0 && scrollAt >= 0)
        assertTrue(
            "railScrollFade( 必须写在 verticalScroll( 之前（外层）：挂在里面时 size 是内容高度，渐隐位置全错",
            fadeAt < scrollAt,
        )
    }

    // ── ⑨ 「更多」浮层（2026-12-08）：贴轨不盖轨、无大白底、带底色图标 ───────────

    private val containerPath = "../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt"
    private val overlayPath = "../ui-kit/src/main/java/com/branchbase/uikit/rail/RailOverlay.kt"

    /** 容器里某一段（从 [from] 到下一个 `private fun` 之前）的代码。 */
    private fun segment(rail: String, from: String): String {
        val start = rail.indexOf(from)
        assertTrue("找不到 $from（SideRail.kt 的结构变了）", start >= 0)
        val end = rail.indexOf("\nprivate fun ", start + from.length)
        return if (end < 0) rail.substring(start) else rail.substring(start, end)
    }

    @Test
    fun `弹窗浮层的开合状态由宿主持有`() {
        val host = code(hostPath)
        assertTrue(
            "弹窗开合必须住在宿主（容器不接返回键，返回键先收弹窗、再退侧轨；同一时刻只开一个）",
            host.contains("var openPopup by remember { mutableStateOf<String?>(null) }") &&
                host.contains("openPopup = openPopup,") &&
                host.contains("onOpenPopupChange = { openPopup = it },"),
        )
        assertTrue("换页 / 离开宿主页时弹窗也要收起", host.contains("openPopup = null"))
        val rail = code(containerPath)
        assertTrue(
            "容器必须声明这两个参数并渲染弹窗",
            rail.contains("openPopup: String? = null,") &&
                rail.contains("onOpenPopupChange: (String?) -> Unit = {},") &&
                rail.contains("RailOverlayCard("),
        )
    }

    /**
     * 状态牌浮层（556）：贴轨的根层弹窗卡，不再是 Material 菜单。
     *
     * `DropdownMenu` 是独立窗口，从那一格往右下长出一整块白底，把 ② 段与握柄全盖住。
     */
    @Test
    fun `状态牌浮层贴轨且不再挂 Material 菜单`() {
        val rail = code(containerPath)
        assertFalse(
            "状态牌浮层不再是 DropdownMenu（独立窗口，盖住侧轨本体）",
            segment(rail, "private fun RailStatusCell(").contains("DropdownMenu("),
        )
        val overlay = code(overlayPath)
        assertTrue(
            "弹窗卡必须贴侧轨内侧（留白 = railWidth + gap，不写死 dp）",
            overlay.contains("Modifier.padding(end = geometry.railWidth + geometry.gap)") &&
                overlay.contains("Modifier.padding(start = geometry.railWidth + geometry.gap)"),
        )
        assertTrue(
            "弹窗卡面：白面 + 1dp 描边 + Float 档阴影（branchbase-style §2.5）",
            overlay.contains(".cardShadow(CardShadowLevel.Float, RailOverlayShape)") &&
                overlay.contains("Primer.BackgroundPrimary") &&
                overlay.contains("Primer.Border"),
        )
        val rowBody = overlay.substringAfter("fun RailOverlayRow(")
        assertTrue(
            "弹窗行按设置页硬参数：48dp 最小高 + TintChip 图标牌",
            rowBody.contains("defaultMinSize(minHeight = RailOverlayRowMinHeight)") &&
                rowBody.contains("TintChip("),
        )
    }

    /**
     * 弹窗卡贴轨不盖轨、随停靠边镜像（556 起三枚弹窗与宿主的覆盖物共用这一张卡）。
     */
    @Test
    fun `弹窗卡贴轨不盖轨且随停靠边镜像`() {
        val body = code(overlayPath)
        assertTrue(
            "停右贴本体左侧、停左镜像（留白 = geometry.railWidth + geometry.gap，不写死 dp）",
            body.contains("Alignment.BottomEnd") &&
                body.contains("Alignment.BottomStart") &&
                body.contains("Modifier.padding(end = geometry.railWidth + geometry.gap)") &&
                body.contains("Modifier.padding(start = geometry.railWidth + geometry.gap)"),
        )
        assertTrue(
            "底边走宿主给的让位线（不写死 bottom dp）",
            body.contains("Modifier.padding(bottom = geometry.bottomInset)"),
        )
    }

    /**
     * 弹窗卡是一张设置风格的单卡（558：取代「每行一枚独立小卡、无大白底」）。
     *
     * 卡面 = 白面 + 1dp 描边 + 16dp 圆角 + Float 档阴影；行 = 48dp 最小高 + `TintChip` 图标牌 + 行顶分隔线。
     */
    @Test
    fun `弹窗卡是设置风格的单卡`() {
        val overlay = code(overlayPath)
        assertTrue(
            "卡面：Float 档阴影 + 白面 + 1dp 描边",
            overlay.contains(".cardShadow(CardShadowLevel.Float, RailOverlayShape)") &&
                overlay.contains("Primer.BackgroundPrimary") &&
                overlay.contains("Primer.Border"),
        )
        assertTrue("组内分隔线走 Primer.Border（与设置页同一档）", overlay.contains("background(Primer.Border)"))
        val rowBody = overlay.substringAfter("fun RailOverlayRow(")
        assertTrue(
            "行：48dp 最小高 + TintChip 图标牌 + 14sp 名称 + 12sp 值",
            rowBody.contains("defaultMinSize(minHeight = RailOverlayRowMinHeight)") &&
                rowBody.contains("TintChip(") &&
                rowBody.contains("fontSize = 14.sp") &&
                rowBody.contains("fontSize = 12.sp"),
        )
        val rail = code(containerPath)
        assertFalse(
            "容器里不再有「每行一枚小卡」的那一套（RailMenuRow / RailMoreMenuHost 已删）",
            rail.contains("RailMenuRow(") || rail.contains("RailMoreMenuHost("),
        )
    }

    /**
     * 容器里不再有任何 Material 菜单（557）。
     *
     * 侧栏的三枚弹窗 —— 状态牌浮层（556）、二级展开（557）、「更多」（492 起）—— 都是根层自绘的贴轨浮层；
     * `DropdownMenu` 是独立窗口，从那一格往左上 / 右下长出一整块白底，把 ③ 段与握柄全盖住。
     */
    @Test
    fun `容器里不再有任何 Material 菜单`() {
        val rail = code(containerPath)
        assertFalse(
            "容器里不许再有 DropdownMenu（三枚弹窗都是根层自绘的贴轨浮层）",
            rail.contains("DropdownMenu("),
        )
        assertTrue(
            "二级展开走根层弹窗卡（开合由宿主的 openPopup 持有）",
            rail.contains("RailOverlayId.secondary(") && rail.contains("RailOverlayCard("),
        )
    }
}
