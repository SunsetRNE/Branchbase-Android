package com.branchbase.ui.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 显式 `TextStyle` 不丢主题字体的钉子（versionCode 810，源码级）。
 *
 * `Text` 的 `style` 与输入框的 `textStyle` 默认带着 App 的字体档位；显式传一个不带 `fontFamily` 的 `TextStyle`
 * 会把默认样式整个换掉，文字回落系统字体。这类缺陷编译不报、测试不红，只有真机上肉眼能看出来
 * （2026-12-28：系统字体被换成 OPPO Serif 之后，文件页副栏与各处输入框里的字都成了宋体）。
 */
class ThemedTextStyleWiringTest {

    private fun sources(): List<Pair<String, String>> =
        File("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }
            .map { it.path to it.readText() }.toList()

    @Test
    fun `没有哪个输入框或 Text 拿到不带字体家族的显式 TextStyle`() {
        // 允许的两种：包在 themedTextStyle(…) 里；这段 TextStyle 里自己写了 fontFamily（等宽输入框）。
        // 跨行写的那种（fontFamily 在下一行）往后看到这段 TextStyle 自己的收尾括号为止。
        val bare = Regex("""(?:textStyle|style) = (?:androidx\.compose\.ui\.text\.)?TextStyle\(""")
        val offenders = sources().filter { (_, text) ->
            bare.findAll(text).any { m ->
                val line = text.substring(m.range.first, text.indexOf('\n', m.range.first).let { if (it < 0) text.length else it })
                val rest = text.substring(m.range.last + 1, minOf(text.length, m.range.last + 300))
                val block = rest.lineSequence().takeWhile { !it.trimStart().startsWith(")") }.joinToString("\n")
                !line.contains("fontFamily") && !block.contains("fontFamily")
            }
        }.map { it.first }
        assertEquals("这些地方显式给了不带字体家族的 TextStyle：$offenders", emptyList<String>(), offenders)
    }

    @Test
    fun `包起来的样式并到默认样式上`() {
        val helper = File("src/main/java/com/branchbase/ui/theme/ThemedTextStyle.kt")
        assertTrue("找不到 ${helper.path}（单测工作目录应为 app 模块根）", helper.isFile)
        val text = helper.readText()
        assertTrue(
            "默认样式带着 App 的字体档位：并到 LocalTextStyle.current 上，不是丢掉它",
            text.contains("LocalTextStyle.current.merge(style)"),
        )
        assertTrue("常用形态只改字号、颜色、行高", text.contains("TextStyle(fontSize = fontSize, color = color, lineHeight = lineHeight)"))
    }

    @Test
    fun `文件页副栏走的是主题字体`() {
        val viewer = File("src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt").readText()
        val bar = viewer.substringAfter("private fun FileEditorStatusBar(").substringBefore("private fun FileEditorEolDialog(")
        assertTrue("副栏的共用样式要并到默认样式上", bar.contains("val textStyle = themedTextStyle(fontSize = 12.sp, lineHeight = 16.sp)"))
    }
}
