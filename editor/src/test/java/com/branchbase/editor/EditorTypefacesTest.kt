package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编辑器字体的钉子（versionCode 808，源码级）。
 *
 * 写错了编译同样不报，只有真机上肉眼能看出来：行内代码不是等宽、标题与 `**粗体**` 不粗。
 * JVM 单测里没有 Android 运行时，`Typeface` 造不出来，所以按源码钉（套路同 `EditorLivePreviewWiringTest`）。
 */
class EditorTypefacesTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `等宽按文件加载，不依赖系统的 monospace 家族`() {
        val fonts = source("EditorTypefaces.kt")
        assertTrue(
            "按文件加载 AOSP 的等宽字体",
            fonts.contains("""private const val MONOSPACE_FILE = "/system/fonts/DroidSansMono.ttf"""") &&
                fonts.contains("Typeface.createFromFile(MONOSPACE_FILE)"),
        )
        assertTrue(
            "文件不在时回落按家族名创建",
            fonts.contains("""Typeface.create("monospace", Typeface.NORMAL)"""),
        )
        val view = source("BranchbaseEditorView.kt")
        assertFalse(
            "代码排版不再用 Typeface.MONOSPACE（系统字体被换掉后它与默认字体是同一套）",
            view.contains("Typeface.MONOSPACE"),
        )
        assertTrue(
            "代码排版用按文件加载的等宽",
            view.contains("if (code) EditorTypefaces.monospace else bodyTypeface ?: Typeface.DEFAULT"),
        )
        assertTrue(
            "行内代码的等宽 span 也用它",
            view.contains("TypefaceSpan(EditorTypefaces.monospace)"),
        )
    }

    @Test
    fun `正文跟着调用方给的字体走，代码排版始终等宽`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "纯文本 / 实时预览排版用调用方给的字体，没给才回落系统默认",
            view.contains("if (code) EditorTypefaces.monospace else bodyTypeface ?: Typeface.DEFAULT"),
        )
        val apply = view.substringAfter("fun applyBodyTypeface(typeface: Typeface?) {").substringBefore("fun applyReadOnly(")
        assertTrue("字体换了要按当前排版重落一遍", apply.contains("applyAppearance(lastAppearance, lastWordWrap, lastFontSize, lastLineSpacing, lastLineNumbers)"))
        val editor = source("BranchbaseCodeEditor.kt")
        assertTrue("组件收下正文字体", editor.contains("bodyTypeface: Typeface? = null"))
        assertTrue(
            "首次就落",
            Regex("""factory = \{ ctx ->[\s\S]{0,900}?applyBodyTypeface\(bodyTypeface\)""").containsMatchIn(editor),
        )
        assertTrue(
            "每次重组都问一次（字体变了才真动）",
            Regex("""update = \{ editor ->[\s\S]{0,2200}?editor\.applyBodyTypeface\(bodyTypeface\)""").containsMatchIn(editor),
        )
    }

    @Test
    fun `粗体与斜体自己合成，不用 StyleSpan`() {
        val fonts = source("EditorTypefaces.kt")
        assertTrue(
            "合成 span 继承 MetricAffectingSpan，绘制与测量都打开假粗体 / 倾斜",
            Regex("""class SyntheticStyleSpan\(private val bold: Boolean, private val italic: Boolean\) : MetricAffectingSpan\(\)[\s\S]{0,400}?paint\.isFakeBoldText = true[\s\S]{0,120}?paint\.textSkewX = ITALIC_SKEW""")
                .containsMatchIn(fonts),
        )
        assertTrue("绘制与测量走同一套", fonts.contains("override fun updateDrawState(paint: TextPaint) = apply(paint)") && fonts.contains("override fun updateMeasureState(paint: TextPaint) = apply(paint)"))
        val view = source("BranchbaseEditorView.kt")
        assertFalse(
            "不再用 StyleSpan（字体家族里没有粗体字面时不加粗）；SyntheticStyleSpan 不算",
            Regex("\\bStyleSpan\\(").containsMatchIn(view),
        )
        assertTrue(
            "代码排版与实时预览两处都换成合成 span",
            Regex("""if \(style\.bold \|\| style\.italic\) spans\.add\(SyntheticStyleSpan\(style\.bold, style\.italic\)\)""")
                .findAll(view).count() == 2,
        )
    }
}
