package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「隐藏 Tab 不是交互 Tab」的结构性钉子（issue #3 P1-9）。
 *
 * 保活切换器（[TabSwitcher] / [SpringCoverSwitcher]）把访问过的页面留在组合树里，
 * 于是「看不见」只由绘制期的一次判断表达 —— 隐藏页仍然在**无障碍树**、**命中测试**
 * 与**焦点遍历**里。后果不是崩溃而是「点了别的页的东西」：读屏念出并不存在的按钮、
 * 点空白处触发另一个 Tab 的交互、焦点跑到隐藏页的输入框里。
 *
 * 与 `PageTransitionsTest` / `BackConsumptionTest` 同一套路：JVM 单测里没有 Compose 运行时，
 * 只能把结构钉在源码上。这里钉四件事：
 *
 * 1. 隔离手段齐全（语义 / 指针 / 焦点三条通道各一条，缺一条就漏一类交互）；
 * 2. 两个切换器的保活层**共用同一个**入口（不许各写一份，迟早分家）；
 * 3. 隔离**只加在非当前层**（当前层原样返回，不引入任何额外节点）；
 * 4. 保活契约没被「隔离」顺手改成「隐藏就 uncompose」——那会把滚动位置与状态一起丢掉。
 */
class HiddenLayerIsolationTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val guardPath = "src/main/java/com/branchbase/ui/navigation/HiddenLayer.kt"
    private val transitionsPath = "src/main/java/com/branchbase/ui/navigation/PageTransitions.kt"
    private val coverPath = "src/main/java/com/branchbase/ui/navigation/SpringCover.kt"

    /** 去掉注释，避免「注释里写了这条规则」被当成实现了它。 */
    private fun code(path: String): String = source(path)
        .lines()
        .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
        .joinToString("\n")

    @Test
    fun `隔离手段三条通道缺一不可`() {
        val guard = code(guardPath)

        assertTrue(
            "读屏：隐藏层必须 clearAndSetSemantics —— 只加 invisibleToUser 仍会把子节点留在语义树里",
            guard.contains(".clearAndSetSemantics { }"),
        )
        assertTrue(
            "指针：必须在 PointerEventPass.Initial 段消费变更（根 → 叶，先于子节点识别器）",
            guard.contains("PointerEventPass.Initial"),
        )
        assertTrue(
            "指针：每个 change 都要 consume —— clickable 的 awaitFirstDown(requireUnconsumed = true) " +
                "与 scrollable 的 awaitPointerSlopOrCancellation 都看这个标志",
            guard.contains(".changes.forEach { it.consume() }"),
        )
        assertTrue(
            "焦点：focusProperties { canFocus = false } 让本子树的焦点目标既拿不到新焦点、也会被清焦",
            guard.contains(".focusProperties { canFocus = false }"),
        )
        // 反向：不许用「只是不响应点按」的弱手段糊过去
        assertFalse(
            "不能靠 `alpha = 0` / `enabled = false` 之类的视觉或开关手段充当隔离",
            guard.contains("alpha = 0f"),
        )
    }

    @Test
    fun `两个保活切换器共用同一个隔离入口`() {
        val transitions = code(transitionsPath)
        assertTrue(
            "KeepAliveTab 必须过 hiddenLayerIsolation（TabSwitcher 的保活层）",
            transitions.contains(".hiddenLayerIsolation(isCurrent = active)"),
        )
        val cover = code(coverPath)
        assertTrue(
            "CoverLayer 也必须过同一个入口（SpringCoverSwitcher 是主界面 / 个人页的底栏 Tab）",
            cover.contains(".hiddenLayerIsolation(isCurrent = active)"),
        )
        // 单点真源：隔离只允许有这一份实现，两个切换器不许各自内联一套
        listOf(transitionsPath, coverPath).forEach { path ->
            val text = code(path)
            assertFalse(
                "$path 里出现了内联的 clearAndSetSemantics —— 隔离只允许走 HiddenLayer.kt 一处",
                text.contains("clearAndSetSemantics"),
            )
        }
    }

    @Test
    fun `隔离只加在非当前层_当前层原样返回`() {
        val guard = code(guardPath)
        assertTrue(
            "当前层必须原样返回：多加一个节点就会改变命中测试 / 语义 / 焦点的既有行为",
            guard.contains("if (isCurrent) {") || guard.contains("if (isCurrent) this"),
        )
        // 三个通道都在 else 分支里（同一层缩进），不允许在 isCurrent 为 true 时也挂上去
        val elseBranch = guard.substringAfter("} else {", missingDelimiterValue = "")
        assertTrue("找不到 else 分支：隔离必须只在非当前层生效", elseBranch.isNotEmpty())
        assertTrue(
            "三条通道必须都在「非当前层」分支里",
            elseBranch.contains("clearAndSetSemantics") &&
                elseBranch.contains("focusProperties") &&
                elseBranch.contains("PointerEventPass.Initial"),
        )
    }

    @Test
    fun `保活没有被改成隐藏就 uncompose`() {
        val transitions = code(transitionsPath)
        val keepAlive = transitions.substringAfter("private fun KeepAliveTab(", missingDelimiterValue = "")
        assertTrue("找不到 KeepAliveTab", keepAlive.isNotEmpty())
        assertTrue(
            "隐藏层的内容必须继续组合（保活的全部价值：切回零重建）—— `if (active) content()` 会把" +
                "组合、remember、滚动位置一起丢掉",
            keepAlive.contains("content()") && !keepAlive.contains("if (active) content()"),
        )
        assertTrue(
            "LocalPageActive / LocalPageActiveState 仍要下发（返回键与 PageResumeEffect 的契约）",
            keepAlive.contains("LocalPageActive provides active") &&
                keepAlive.contains("LocalPageActiveState provides activeState"),
        )

        val cover = code(coverPath)
        val layer = cover.substringAfter("private fun CoverLayer(", missingDelimiterValue = "")
        assertTrue("找不到 CoverLayer", layer.isNotEmpty())
        assertTrue("覆盖层也不许按可见性 uncompose", !layer.contains("if (active || visible) content()"))

        // 保存态 holder 仍在（进程被杀后的恢复），与「保活」是两件事，不能互相替代
        assertEquals(
            "两个切换器各一个 rememberSaveableStateHolder",
            2,
            Regex("rememberSaveableStateHolder\\(\\)").findAll(transitions).count(),
        )
        assertEquals(
            "两个 holder 都要真正包住页面内容",
            2,
            Regex("SaveableStateProvider\\(").findAll(transitions).count(),
        )
    }
}
