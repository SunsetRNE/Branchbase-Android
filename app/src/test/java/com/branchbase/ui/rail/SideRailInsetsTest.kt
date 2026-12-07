package com.branchbase.ui.rail

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 侧边工作栏的**让位与系统栏内边距**钉子（481；`docs/specs/side-rail-design.md` §2.6 / §4.9 / §6.3）。
 *
 * ## 让位为什么是这一套
 *
 * 侧栏挂**根层**（组件页的遮罩要盖住悬浮底栏），而 `LocalFloatingBarReservedHeight` 的 Provider 在
 * `FloatingNavigationShell` **内部** —— 根层读到的恒是默认 `0.dp`。定稿做法是**不搬声明、不搬壳内那行
 * `provides`**：壳内把同一个合成值写进进程级 [FloatingBarReservedRuntime]，根层另下发一份同名 local，
 * 侧栏宿主读它并作为 `bottomReserved` 传给容器。这样三支既有源码级钉子（`FloatingLayeringTest` /
 * `GlassBackdropTest` 第十三条 / `ImeInsetsTest`）一支都不撞。
 *
 * ## 钉什么
 *
 * 1. 宿主读 local、传给容器；容器源码里**不出现写死的 bottom dp**；
 * 2. 根层确实另下发了一份；壳内那一行写入在 `FloatingNavigationShell` **内部**，且
 *    `navigationBarsPadding()` 仍然**恰好 1 处**、声明与那行 `provides` 原样；
 * 3. 组件页**不是** `Dialog` / `Popup`（留在 `ImeContentHost` 的组合树里，继承根的 `imePadding()`）；
 * 4. 侧栏留在 `ImeContentHost {` 之内。
 */
class SideRailInsetsTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private fun code(path: String): String = source(path)
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .lines()
        .filterNot { it.trimStart().startsWith("//") }
        .joinToString("\n")

    private val hostPath = "src/main/java/com/branchbase/ui/rail/SideRailHost.kt"
    private val shellPath = "src/main/java/com/branchbase/ui/navigation/NavigationShell.kt"
    private val activityPath = "src/main/java/com/branchbase/MainActivity.kt"
    private val containerDir = File("../ui-kit/src/main/java/com/branchbase/uikit/rail")

    @Test
    fun `宿主读让位 local 并作为 bottomReserved 传给容器`() {
        val host = code(hostPath)
        assertTrue(
            "侧栏宿主必须读根层那份让位高度",
            host.contains("LocalFloatingBarReservedHeight.current"),
        )
        assertTrue(
            "读到的值必须作为 bottomReserved 交给容器（容器自己不许写死 dp）",
            host.contains("bottomReserved = LocalFloatingBarReservedHeight.current"),
        )
    }

    @Test
    fun `容器源码里不出现写死的 bottom dp`() {
        assertTrue(
            "${containerDir.path} 不存在：容器必须放在 :ui-kit 的 com.branchbase.uikit.rail 包里",
            containerDir.isDirectory,
        )
        val offenders = containerDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                Regex("""bottom\s*=\s*[0-9]+(?:\.[0-9]+)?\.dp""")
                    .findAll(code(file.path))
                    .map { "${file.name}: ${it.value}" }
                    .toList()
            }
            .toList()
        assertTrue(
            "容器源码里出现了写死的 bottom dp（让位值是量出来的）：$offenders",
            offenders.isEmpty(),
        )
    }

    @Test
    fun `根层另下发一份同名 local`() {
        val activity = code(activityPath)
        assertTrue(
            "MainActivity 必须在根层 provide 一份 LocalFloatingBarReservedHeight",
            activity.contains("LocalFloatingBarReservedHeight provides FloatingBarReservedRuntime.reserved"),
        )
        val runtime = source("src/main/java/com/branchbase/ui/rail/FloatingBarReservedRuntime.kt")
        assertTrue(
            "初值必须是名义值（首帧不读 0）",
            runtime.contains("mutableStateOf(FloatingBarReservedHeight)"),
        )
    }

    @Test
    fun `壳内只新增一行写入且不搬声明`() {
        val shell = code(shellPath)
        // 声明与壳内那行 provides 一个字不动（三支钉子的字面量）
        assertTrue(shell.contains("val FloatingBarReservedHeight: Dp ="))
        assertTrue(shell.contains("val LocalFloatingBarReservedHeight = compositionLocalOf"))
        assertTrue(shell.contains("LocalFloatingBarReservedHeight provides if (imeVisible) 0.dp else reservedBottom"))

        // 写入那一行必须在 FloatingNavigationShell **内部**
        val floating = shell.substringAfter("private fun FloatingNavigationShell(")
        assertTrue(
            "写入进程级运行时的那一行必须放在 FloatingNavigationShell 内部",
            floating.contains("FloatingBarReservedRuntime.reserved = railReserved"),
        )
        val publicShell = shell.substringBefore("private fun FloatingNavigationShell(")
        assertFalse(
            "外层壳子不许出现 navigationBarsPadding()（那一处只在悬浮分支的槽位上）",
            publicShell.contains("navigationBarsPadding()"),
        )
        assertEquals(
            "NavigationShell 里仍然只有 1 处 navigationBarsPadding()（多一处就是叠两层）",
            1,
            Regex("""navigationBarsPadding\(\)""").findAll(shell).count(),
        )
        assertEquals(
            "栏槽位的横向留白仍然只有 1 处",
            1,
            Regex("""horizontal = FloatingSlotHorizontal""").findAll(shell).count(),
        )
    }

    /**
     * 写进进程级 state 的合成值必须与壳内那行 `provides` **完全同值**。
     *
     * 三个壳（主界面 / 仓库页 / 个人页）同时在组合树里，谁最后重组谁写；多带一个条件（比如
     * `!barVisible`）的话，外层壳（仓库页是 MainScreen 的 PageSwitcher 里的一页，外层 `barVisible`
     * 恒为 false）单独重组一次就把值写成 0 → 根层读到 0 → 侧栏底边掉到屏幕底、从底栏底下穿过去。
     */
    @Test
    fun `进程级让位值与壳内 provides 同形`() {
        val shell = code(shellPath)
        val rail = Regex("""val railReserved = (if \([^\n]*\) [^\n]* else reservedBottom)""")
            .find(shell)?.groupValues?.get(1)
        assertTrue("找不到 railReserved 的合成式（写法变了要同步这条钉子）", rail != null)
        val provides = Regex("""LocalFloatingBarReservedHeight provides (if \([^\n]*\) [^\n]* else reservedBottom)""")
            .find(shell)?.groupValues?.get(1)
        assertTrue("找不到壳内那行 provides 的合成式", provides != null)
        assertEquals(
            "写进进程级 state 的合成值必须与壳内 provides 完全同值（否则外层壳重组会把让位写成 0）",
            provides,
            rail,
        )
    }

    @Test
    fun `组件页留在根布局内而不是独立窗口`() {
        val offenders = containerDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val text = code(file.path)
                text.contains("Dialog(") || text.contains("Popup(")
            }
            .toList()
        assertTrue(
            "组件页必须留在 ImeContentHost 的组合树里（独立窗口拿不到根的 imePadding）：${offenders.map { it.name }}",
            offenders.isEmpty(),
        )
        val activity = code(activityPath)
        assertTrue("根内容必须仍包在 ImeContentHost 里", activity.contains("ImeContentHost {"))
        val hostAt = activity.indexOf("SideRailHost(")
        val imeAt = activity.indexOf("ImeContentHost {")
        assertTrue("侧栏宿主必须在 ImeContentHost 之内", imeAt in 0 until hostAt)
    }

    @Test
    fun `容器不在 uikit_theme 目录下`() {
        assertFalse(
            "容器不能放 uikit/theme（ThemeConvergenceTest 排除那一层，会成为盲区）",
            File("../ui-kit/src/main/java/com/branchbase/uikit/theme/rail").exists(),
        )
    }
}
