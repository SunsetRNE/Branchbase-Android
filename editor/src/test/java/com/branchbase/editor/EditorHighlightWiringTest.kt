package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语法高亮接线的钉子（versionCode 773，源码级）。
 *
 * 少接一处界面不报错：颜色不出来、滚一下颜色错位、或者切文件后上一份的颜色还挂着 ——
 * 这些只有真机肉眼能看出来，JVM 单测里没有 Android 运行时，所以按源码钉（套路同 `EditorCursorWiringTest`）。
 */
class EditorHighlightWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `滚动与布局变化都要刷新可见行的颜色`() {
        assertTrue(
            "内容 / 滚动 / 布局变了要重挂可见行的 span",
            Regex("""onContentInvalidated = \{ invalidate\(\); updateSearchSpans\(\); updateHighlightSpans\(\) \}""")
                .containsMatchIn(source("BranchbaseEditorView.kt")),
        )
    }

    @Test
    fun `文本变了要通知会话并按行记账`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "文本正在变的那一段不能碰 span（带着旧排版往新正文上挂会错位）",
            Regex("""override fun onTextChanged[\s\S]{0,700}?highlightStale = true""").containsMatchIn(view),
        )
        assertTrue(
            "文本变完了才让会话从改动所在的行起重算",
            Regex("""override fun afterTextChanged[\s\S]{0,400}?onHighlightTextChanged\(s\)""").containsMatchIn(view),
        )
        assertTrue("会话要知道改动在哪、删了几行插了几行", view.contains("session.onTextChanged("))
        assertTrue("已挂的 span 按行号跟着增删的行平移", view.contains("shiftHighlightGroups(text, changedLine, delta)"))
    }

    @Test
    fun `整段换文本与释放都要收干净`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "回灌整段文本前先摘掉旧正文上的颜色",
            Regex("""fun setTextFromCaller[\s\S]{0,300}?clearHighlightSpans\(\)""").containsMatchIn(view),
        )
        assertTrue(
            "释放时停掉加载线程",
            Regex("""fun release\(\)[\s\S]{0,900}?highlightExecutor\.shutdownNow\(\)""").containsMatchIn(view),
        )
    }

    @Test
    fun `语法在后台线程加载且出错只降级`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "加载是阻塞的，不能占主线程",
            Regex("""highlightExecutor\.execute \{[\s\S]{0,200}?EditorSyntaxCache\.load\(context, wanted\)""")
                .containsMatchIn(view),
        )
        assertTrue(
            "分词出错退回无高亮，不让异常带走页面",
            Regex("""session\.highlight\([\s\S]{0,260}?catch \(t: Throwable\)[\s\S]{0,80}?disableHighlight\(\)""")
                .containsMatchIn(view),
        )
        assertTrue(
            "加载失败按不高亮处理",
            Regex("""val session = syntax\?\.let \{ EditorHighlightSession\(it, theme\) \} \?: return@post""")
                .containsMatchIn(view),
        )
    }

    @Test
    fun `组件把语种与颜色交给编辑器`() {
        val editor = source("BranchbaseCodeEditor.kt")
        assertTrue(editor.contains("highlightLanguage: EditorLanguage? = null"))
        assertTrue(editor.contains("highlightColors: EditorHighlightColors? = null"))
        assertTrue(
            "每次重组都问一次（语种或颜色变了才真动）",
            Regex("""update = \{ editor ->[\s\S]{0,900}?editor\.applyHighlight\(highlightLanguage, highlightColors\)""")
                .containsMatchIn(editor),
        )
    }
}
