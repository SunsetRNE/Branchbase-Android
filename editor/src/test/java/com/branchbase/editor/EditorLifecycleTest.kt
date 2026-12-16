package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sora 编辑器**生命周期与输入同步**的钉子（issue #2 P1-9 编辑器那一条）。
 *
 * 三件事都只在真机上看得出来，编译与普通单测都不报：
 *
 * 1. `CodeEditor.release()` 以前从来没被调用 —— `onDetachedFromWindow` 只停光标闪烁，
 *    language / 内容监听 / 输入连接都还挂着。进出一次编辑态就少释放一个编辑器。
 * 2. 内容变更订阅没人撤销 —— 编辑器释放后仍可能往上回调。
 * 3. `update` 里「只要编辑器文本与 `text` 不一致就 setText」会打断输入法合成：
 *    合成中的字符先出现在编辑器内部、还没通过 ContentChangeEvent 上报给 `text`，
 *    此时一次无关重组就会把合成内容整段抹掉 —— 表现就是「打字吞字」。
 *
 * 前两条只能靠 AndroidView 的 `onRelease`；第三条靠「最后一次上报值」判据。这里用源码扫描钉住，
 * 因为 `:editor` 的 JVM 单测没有 Android 运行时，`CodeEditor` 实例根本造不出来。
 */
class EditorLifecycleTest {

    private val sourcePath = "src/main/java/com/branchbase/editor/BranchbaseCodeEditor.kt"

    private fun source(): String {
        val file = File(sourcePath)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `AndroidView 释放时必须 release 编辑器`() {
        val text = source()
        assertTrue(
            "必须用 AndroidView 的 onRelease 钩子",
            text.contains("onRelease = { editor ->"),
        )
        assertTrue(
            "必须真正调用 CodeEditor.release()（onDetachedFromWindow 不会释放）",
            Regex("if \\(!editor\\.isReleased\\) editor\\.release\\(\\)").containsMatchIn(text),
        )
        assertFalse(
            "不能再用「无需额外释放」的空 DisposableEffect 冒充生命周期管理",
            text.contains("CodeEditor 由 AndroidView 管理生命周期，无需额外释放"),
        )
    }

    @Test
    fun `释放时撤销内容变更订阅`() {
        val text = source()
        assertTrue("要持有 subscribeEvent 的凭据", text.contains("receipt"))
        assertTrue(
            "释放前必须 unsubscribe",
            Regex("wire\\.receipt\\?\\.unsubscribe\\(\\)").containsMatchIn(text),
        )
    }

    @Test
    fun `只有调用方显式声明换文本时才回灌`() {
        val text = source()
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
            text.contains("editor.text.toString() != latestText"),
        )
    }

    @Test
    fun `取消加载时归还已经拿到手的语法句柄`() {
        val text = source()
        // 取消可能发生在 acquire 返回之后、withContext 返回之前（换语种、离开页面都会取消这个
        // LaunchedEffect）：句柄已经占了缓存的占用数，却没人接、没人还，那份语法再也淘汰不掉。
        assertTrue(
            "acquire 的结果要先记在变量里",
            Regex("EditorGrammarCache\\.acquire\\(context, target\\)\\.also \\{ acquired = it \\}").containsMatchIn(text),
        )
        assertTrue(
            "取消分支必须先归还句柄再抛出",
            Regex("catch \\(c: CancellationException\\) \\{\\s*acquired\\?\\.let \\{ EditorGrammarCache\\.release\\(it\\) \\}\\s*throw c")
                .containsMatchIn(text),
        )
    }

    @Test
    fun `高亮会话只销毁它自己那一份`() {
        val text = source()
        // 真机根因（2026-12-16）：onDispose 里读的是「此刻」的 highlighting。挂上高亮那一刻
        // （null → H）旧 effect 先被换下，那时状态里已经是 H —— 刚挂上的会话当场被 destroy：
        // Sora 的分析线程被打断、接收者置空，样式永远送不到，界面不报错也没有颜色。
        assertTrue(
            "onDispose 里必须用 effect 创建时取出的那一份",
            Regex("DisposableEffect\\(highlighting\\) \\{[\\s\\S]{0,400}?val current = highlighting\\s*onDispose \\{ current\\?\\.destroy\\(\\) \\}")
                .containsMatchIn(text),
        )
        assertFalse(
            "onDispose 里不能再读 highlighting（读到的是此刻的值）",
            Regex("onDispose \\{ highlighting\\?\\.destroy\\(\\) \\}").containsMatchIn(text),
        )
    }
}
