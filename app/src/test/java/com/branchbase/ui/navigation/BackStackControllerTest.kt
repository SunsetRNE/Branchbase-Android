package com.branchbase.ui.navigation

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 返回栈的钉子（issue #3 P1-11 里成立的两条）。
 *
 * ## 为什么需要它
 *
 * 两条「跳层」缺陷都不是页面本身画错了：
 * - 仓库 A 里点开仓库 B（README 链接 / 复刻结果），B 的返回直接回首页 —— 宿主的 `showRepo`
 *   只记得「当前是哪个仓库」，A 被覆盖后就没了；
 * - 设置 → 提交模式 → Git 代理，Git 代理的返回目标被写死成「设置」，
 *   真正该回去的提交模式页被跳过。
 *
 * 修法是把「当前页 + 历史」收进 [BackStackController]：返回 = `pop()`，从哪来由栈回答。
 * 这里钉两件事：
 * 1. 栈语义（push / pop / resetTo / 相邻去重 / popUntil 找不到不动 / Saver 往返）；
 * 2. 两个宿主确实**接线**到了这个栈（JVM 里没有 Compose 运行时，只能源码扫描，
 *    套路同 `PageTransitionsTest` / `GlassBarWiringTest`）。
 */
class BackStackControllerTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    // ── 栈语义 ──────────────────────────────────────────────────────────────

    @Test
    fun `压栈与出栈回到上一层`() {
        val stack = BackStackController<String>()
        assertTrue(stack.isEmpty)
        assertNull(stack.current)

        assertTrue(stack.push("A"))
        assertTrue(stack.push("B"))
        assertEquals("B", stack.current)
        assertEquals(2, stack.depth)

        assertEquals("A", stack.pop())
        assertEquals("A", stack.current)
        assertEquals(1, stack.depth)

        // 最后一个是根：弹掉后回到宿主内容（空栈），不会负索引
        assertNull(stack.pop())
        assertNull(stack.pop())
        assertTrue(stack.isEmpty)
    }

    @Test
    fun `相邻重复不重复压栈`() {
        // 仓库里点自己的链接 / 复刻结果回调重复触发：不该让用户按两次返回才退出去
        val stack = BackStackController<String>()
        stack.push("A")
        assertFalse(stack.push("A"))
        assertEquals(1, stack.depth)

        stack.push("B")
        assertFalse(stack.push("B"))
        assertEquals(2, stack.depth)
    }

    @Test
    fun `resetTo 换根不保留旧历史`() {
        // 从首页 / 搜索 / 通知打开仓库 = 新的根，返回不该回到上一个仓库
        val stack = BackStackController<String>()
        stack.push("A")
        stack.push("B")
        stack.resetTo("C")
        assertEquals(listOf("C"), stack.snapshot())
        assertNull(stack.pop())
    }

    @Test
    fun `popUntil 找不到目标时不动栈`() {
        // 过期路由不能把整条历史吃掉：找不到就返回 false，由调用方决定退一层
        val stack = BackStackController<String>()
        stack.push("A")
        stack.push("B")
        assertFalse(stack.popUntil { it == "Settings" })
        assertEquals(listOf("A", "B"), stack.snapshot())

        assertTrue(stack.popUntil { it == "A" })
        assertEquals(listOf("A"), stack.snapshot())
    }

    @Test
    fun `clear 回到宿主根内容`() {
        val stack = BackStackController<String>()
        stack.push("A")
        stack.clear()
        assertTrue(stack.isEmpty)
        assertNull(stack.current)
    }

    // ── Saver（进程被回收 / 页面重建后恢复） ─────────────────────────────────

    private class AllowAllScope : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    private val stringSaver: Saver<String, Any> = Saver(
        save = { it },
        restore = { it as String },
    )

    @Test
    fun `Saver 往返保留整条历史与栈顶`() {
        val stack = BackStackController(listOf("A", "B"))
        val saver = BackStackController.saver(stringSaver)
        val scope = AllowAllScope()

        val saved = with(saver) { scope.save(stack) }
        assertTrue("两层字符串必须都能存进 Bundle", saved != null)

        val restored = saver.restore(saved!!)
        assertEquals(listOf("A", "B"), restored!!.snapshot())
        assertEquals("B", restored.current)
    }

    @Test
    fun `任何一层存不下就整条不保存`() {
        // 宁可重建后回到根，也不要把半条历史恢复成「栈顶缺一层」的错状态
        val stack = BackStackController(listOf("A", "B"))
        val refusing = Saver<String, Any>(
            save = { if (it == "B") null else it },
            restore = { it as String },
        )
        val saver = BackStackController.saver(refusing)
        val scope = AllowAllScope()
        assertNull(with(saver) { scope.save(stack) })
    }

    // ── 宿主接线（源码扫描） ─────────────────────────────────────────────────

    @Test
    fun `主界面仓库页走返回栈且仓库内打开另一个仓库是压栈`() {
        val main = source("src/main/java/com/branchbase/ui/main/MainScreen.kt")
        assertTrue(
            "主界面必须用 BackStackController 持有仓库历史",
            main.contains("BackStackController.saver(RepoDeepLinkSaver)"),
        )
        assertTrue(
            "仓库页内部的 onOpenRepo 必须 push，而不是替换 showRepo",
            main.contains("onOpenRepo = { o, r2 -> openRepoFromRepo(RepoDeepLink(o, r2)) }"),
        )
        assertTrue(
            "返回只弹栈顶（只有一层时才会回到 Tab 骨架）",
            main.contains("is MainRoute.Repo -> closeRepo()"),
        )
        assertFalse(
            "旧的单个 showRepo 状态必须退役 —— 它正是 A→B 返回退到首页的根因",
            main.contains("var showRepo"),
        )
    }

    @Test
    fun `个人页子页走返回栈且 Git 代理返回提交模式`() {
        val profile = source("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
        assertTrue(
            "个人页必须用 BackStackController 持有子页历史",
            profile.contains("BackStackController.saver(SubPageSaver)"),
        )
        assertTrue(
            "提交模式 → Git 代理必须是压栈（不是直接换 subPage）",
            profile.contains("onOpenGitProxy = { openSubPage(SubPage.GitProxy) }"),
        )
        assertTrue(
            "Git 代理的返回必须弹回上一层（提交模式），不能再写死回设置",
            profile.contains("SubPage.GitProxy -> GitProxyScreen(onBack = { backSubPage() })"),
        )
        // 其它子页一律弹回上一层：从设置进的回到设置，从提交模式进的回到提交模式
        assertTrue(
            "二级页的返回走返回栈（从设置进的回到设置）",
            profile.contains("SubPage.About -> AboutScreen(onBack = { backSubPage() })"),
        )
    }
}
