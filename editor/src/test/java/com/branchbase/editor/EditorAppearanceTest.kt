package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编辑器两种排版（代码 / 纯文本）的钉子（versionCode 602）。
 *
 * 这些设置写错了编译同样不报，只有真机上肉眼能看出来：
 * 纯文本若还带行号 / 等宽 / 不换行，就和代码视图长得一样，轨道切换时「互换」看不见。
 * JVM 单测里没有 Android 运行时，View 实例造不出来，所以按源码钉。
 */
class EditorAppearanceTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    private fun view() = source("BranchbaseEditorView.kt")

    @Test
    fun `两种排版对外可见`() {
        assertTrue(
            "必须暴露 EditorAppearance（CODE / PLAIN）",
            source("BranchbaseCodeEditor.kt").contains("enum class EditorAppearance { CODE, PLAIN }"),
        )
    }

    @Test
    fun `纯文本排版关行号、用比例字体，默认换行`() {
        val text = view()
        // 762 起设置页能单独关掉代码排版的行号；纯文本怎么传都不画
        assertTrue(
            "行号跟着排版走",
            Regex("showLineNumbers = EditorTypography\\.showLineNumbers\\(appearance, lineNumbers\\)").containsMatchIn(text),
        )
        assertTrue(
            "调用方没给换行档时：代码不换行、纯文本换行",
            Regex("wrap = wordWrap \\?: !code").containsMatchIn(text),
        )
        assertTrue(
            "代码等宽、纯文本比例字体（808：等宽按文件加载，不依赖系统的 monospace 家族）",
            Regex("if \\(code\\) EditorTypefaces\\.monospace else bodyTypeface \\?: Typeface\\.DEFAULT").containsMatchIn(text),
        )
    }

    @Test
    fun `字号与行高跟着排版走`() {
        // 代码 12 / 16、纯文本 14 / 22：与同一页的只读正文同一套，切换「查看 ↔ 编辑」时字与行不跳
        // 762 起字号与行距的换算在 EditorTypography（设置页能改了），常量也搬到了那里
        val text = view()
        assertTrue(
            "字号、行距走 EditorTypography 的换算",
            text.contains("setTextSize(TypedValue.COMPLEX_UNIT_SP, EditorTypography.textSizeSp(appearance, fontSize))") &&
                text.contains("setLineSpacing(0f, EditorTypography.lineSpacingMultiplier(appearance, lineSpacing))"),
        )
        val typography = source("EditorTypography.kt")
        assertTrue("代码 12 / 1.15", typography.contains("CODE_TEXT_SIZE_SP = 12f") && typography.contains("CODE_LINE_SPACING_MULTIPLIER = 1.15f"))
        assertTrue("纯文本 14 / 1.35", typography.contains("PLAIN_TEXT_SIZE_SP = 14f") && typography.contains("PLAIN_LINE_SPACING_MULTIPLIER = 1.35f"))
    }

    @Test
    fun `切换排版与换行不重建编辑器`() {
        // 光标与滚动位置要留着：只在 update 里换外观
        val text = source("BranchbaseCodeEditor.kt")
        assertTrue(
            "update 里按 appliedAppearance / appliedWrap 判是否需要换外观",
            Regex("if \\(wire\\.appliedAppearance != appearance \\|\\| wire\\.appliedWrap != wordWrap \\|\\|").containsMatchIn(text) &&
                text.contains("wire.appliedFontSize != fontSize"),
        )
        assertTrue(
            "factory 里落首次排版并记在 wire 上",
            Regex("applyAppearance\\(appearance, wordWrap, fontSize, lineSpacing, lineNumbers\\)\\s+wire\\.appliedAppearance = appearance").containsMatchIn(text),
        )
        assertTrue(
            "换排版 / 换行后把最上面那一行留在顶上（旧的像素位置不再对应同一行）",
            Regex("""val anchor = firstVisibleLine\(\)[\s\S]{0,1400}?scrollToLineNow\(anchor\)""").containsMatchIn(view()),
        )
    }

    @Test
    fun `换行档按视口宽度折行`() {
        // 743 真机：自动换行开着，行却整行排到底、末尾被裁。外层是横向滚动容器，它量孩子时宽度不设上限，
        // MATCH_PARENT 在那种规格下等于「想多宽就多宽」—— 必须在输入框自己把宽度钉成视口宽度。
        assertTrue(
            "输入框在换行档把宽度规格钉成 wrapWidth",
            Regex("""override fun onMeasure\(widthMeasureSpec: Int, heightMeasureSpec: Int\)[\s\S]{0,400}?MeasureSpec\.makeMeasureSpec\(width, MeasureSpec\.EXACTLY\)""")
                .containsMatchIn(source("CodeEditText.kt")),
        )
        assertTrue(
            "外层量之前把视口宽度交给输入框",
            Regex("""editText\.wrapWidth = if \(wrap\) width else 0[\s\S]{0,200}?horizontalScroller\.measure\(""")
                .containsMatchIn(view()),
        )
    }

    @Test
    fun `行号栏右对齐、左侧留白 8dp`() {
        val text = view()
        assertTrue("右对齐", text.contains("textAlign = Paint.Align.RIGHT"))
        assertTrue("左侧留白 8dp", text.contains("GUTTER_MARGIN_DP = 8f"))
        // 811：没有行号栏的排版（纯文本 / 实时预览）正文不贴屏幕边
        assertTrue("无行号栏时左右各留 16dp", text.contains("TEXT_EDGE_DP = 16f") && text.contains("val left = if (gutter > 0) gutter else edge"))
    }
}
