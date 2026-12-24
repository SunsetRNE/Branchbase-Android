package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编辑器**生命周期与输入同步**的钉子（issue #2 P1-9 编辑器那一条）。
 *
 * 三件事都只在真机上看得出来，编译与普通单测都不报：
 *
 * 1. 编辑器卸载时监听没人摘 —— 文本监听还挂着，之后仍可能往上抛。
 * 2. `update` 里「只要编辑器文本与 `text` 不一致就 setText」会打断输入法合成：
 *    合成中的字符先出现在编辑器内部、还没上报给 `text`，此时一次无关重组就会把合成内容整段抹掉 ——
 *    表现就是「打字吞字」。判据只能是 `textRevision`。
 * 3. 调用方主动换文本被当作用户输入上报 → 回调里又写回状态 → 循环。
 *
 * 这里用源码扫描钉住，因为 `:editor` 的 JVM 单测没有 Android 运行时，View 实例根本造不出来。
 */
class EditorLifecycleTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    private fun composable() = source("BranchbaseCodeEditor.kt")

    private fun view() = source("BranchbaseEditorView.kt")

    @Test
    fun `AndroidView 释放时必须摘掉监听`() {
        val text = composable()
        assertTrue(
            "必须用 AndroidView 的 onRelease 钩子",
            text.contains("onRelease = { editor ->"),
        )
        assertTrue(
            "必须真正调用 release()",
            Regex("editor\\.release\\(\\)").containsMatchIn(text),
        )
        assertTrue(
            "释放时要断开滚动锚点",
            text.contains("scrollAnchor?.attach(null)"),
        )
        val view = view()
        assertTrue(
            "release() 里必须摘掉文本监听",
            Regex("removeTextChangedListener\\(textWatcher\\)").containsMatchIn(view),
        )
    }

    @Test
    fun `只有调用方显式声明换文本时才回灌`() {
        val text = composable()
        assertTrue(
            "必须暴露 textRevision 参数（外部替换整段文本的版本号）",
            Regex("textRevision: Int = 0").containsMatchIn(text),
        )
        assertTrue(
            "回灌判据必须是比较版本号，而不是比较文本",
            Regex("if \\(textRevision != wire\\.appliedRevision\\)").containsMatchIn(text),
        )
        // 真机复现（2026-12-03）：`adb shell input text` 连打时 `text` 暂时落后于编辑器内部文本，
        // 按文本比较回灌会把刚输入的字符抹掉并打乱顺序（t－tdesdraft-test）。
        assertFalse(
            "不得再按「与 text 不一致」回灌（输入法合成 / 连打会吞字）",
            Regex("""!= latestText""").containsMatchIn(text),
        )
    }

    @Test
    fun `调用方主动换文本不上报为用户输入`() {
        val view = view()
        assertTrue(
            "回灌前后要用同一个闸门包住",
            Regex("suppressUserChange = true[\\s\\S]{0,200}?suppressUserChange = false").containsMatchIn(view),
        )
        assertTrue(
            "只有闸门关着时才上报",
            Regex("if \\(!suppressUserChange\\) onUserTextChanged\\?\\.invoke").containsMatchIn(view),
        )
    }

    @Test
    fun `工厂里接上滚动锚点`() {
        assertTrue(
            "编辑器要把实例交给锚点",
            composable().contains("scrollAnchor?.attach(this)"),
        )
    }

    @Test
    fun `只读态拿不到焦点所以建不了输入连接`() {
        // 预览期间编辑器只是被盖住（alpha 0）：键盘不能自己弹回来。拿不到焦点 → onCreateInputConnection 返回 null。
        val view = view()
        assertTrue(
            "只读必须清掉焦点并设为不可聚焦",
            Regex("""if \(readOnly\) \{[\s\S]{0,400}?isFocusable = false""").containsMatchIn(view),
        )
        assertTrue(
            "只读不画光标",
            Regex("""if \(readOnly\) \{[\s\S]{0,400}?isCursorVisible = false""").containsMatchIn(view),
        )
    }
}
