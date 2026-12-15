package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编辑器两种排版（代码 / 纯文本）的钉子（versionCode 602）。
 *
 * 这些设置写错了编译同样不报，只有真机上肉眼能看出来：
 * 纯文本若还带行号 / 等宽 / 不换行，就和代码视图长得一样，轨道切换时「互换」看不见。
 * JVM 单测里没有 Android 运行时，`CodeEditor` 实例造不出来，所以按源码钉。
 */
class EditorAppearanceTest {

    private fun source(): String {
        val file = File("src/main/java/com/branchbase/editor/BranchbaseCodeEditor.kt")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `两种排版对外可见`() {
        assertTrue(
            "必须暴露 EditorAppearance（CODE / PLAIN）",
            source().contains("enum class EditorAppearance { CODE, PLAIN }"),
        )
    }

    @Test
    fun `纯文本排版关行号、换行、用比例字体`() {
        val text = source()
        assertTrue("行号跟着排版走", Regex("setLineNumberEnabled\\(code\\)").containsMatchIn(text))
        assertTrue("代码不换行、纯文本换行", Regex("isWordwrap = !code").containsMatchIn(text))
        assertTrue(
            "代码等宽、纯文本比例字体",
            Regex("setTypefaceText\\(if \\(code\\) Typeface\\.MONOSPACE else Typeface\\.DEFAULT\\)").containsMatchIn(text),
        )
    }

    @Test
    fun `切换排版不重建编辑器`() {
        // 光标、撤销历史与滚动位置要留着：只在 update 里换外观
        val text = source()
        assertTrue(
            "update 里按 appliedAppearance 判是否需要换外观",
            Regex("if \\(wire\\.appliedAppearance != appearance\\)").containsMatchIn(text),
        )
        assertTrue(
            "factory 里落首次排版并记在 wire 上",
            Regex("applyEditorAppearance\\(appearance\\)\\s+wire\\.appliedAppearance = appearance").containsMatchIn(text),
        )
    }
}
