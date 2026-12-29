package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语法高亮接线的钉子（versionCode 773；780 起分词在后台，源码级）。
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
            Regex("""onContentInvalidated = \{ invalidate\(\); updateSearchSpans\(\); updateHighlightSpans\(\); updateAbbrevSpans\(\) \}""")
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
            "并回结果出错退回无高亮，不让异常带走页面",
            Regex("""session\.integrate\(result\)[\s\S]{0,120}?catch \(t: Throwable\)[\s\S]{0,80}?disableHighlight\(\)""")
                .containsMatchIn(view),
        )
        assertTrue(
            "后台分词自己报的错误也退回无高亮",
            Regex("""if \(result\.error != null\) \{[\s\S]{0,80}?disableHighlight\(\)""").containsMatchIn(view),
        )
        assertTrue(
            "加载失败按不高亮处理",
            Regex("""val session = syntax\?\.let \{ EditorHighlightSession\(theme\) \} \?: return@post""")
                .containsMatchIn(view),
        )
    }

    @Test
    fun `加载、渲染与卡死三类失败都要报给调用方`() {
        val view = source("BranchbaseEditorView.kt")
        listOf(
            "failHighlight(EditorHighlightStage.LOAD, t)",
            "failHighlight(EditorHighlightStage.RENDER, t)",
            "failHighlight(EditorHighlightStage.RENDER, result.error)",
            "failHighlight(EditorHighlightStage.STALL, EditorHighlightStallException())",
            "onHighlightAttached?.invoke(wanted)",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", view.contains(it)) }
        assertTrue(
            "上报前先退回无高亮（页面不能留着半截颜色）",
            Regex("""private fun failHighlight[\s\S]{0,400}?if \(released\) return""").containsMatchIn(view),
        )
        val editor = source("BranchbaseCodeEditor.kt")
        listOf(
            "onHighlightAttached: (EditorLanguage) -> Unit = {}",
            "onHighlightFailure: (EditorHighlightFailure) -> Unit = {}",
            "onHighlightAttached = { latestOnAttached(it) }",
            "onHighlightFailure = { latestOnFailure(it) }",
        ).forEach { assertTrue("BranchbaseCodeEditor 缺 $it", editor.contains(it)) }
        val cache = source("EditorSyntaxCache.kt")
        assertTrue(
            "Error 级（OOM / 栈溢出）要上抛给调用方，普通失败仍是返回 null",
            cache.contains("catch (e: Exception) {") && cache.contains("catch (t: Error) {") && cache.contains("throw t"),
        )
        assertTrue(
            "预缓存对外（设置页的「语法高亮预缓存」按最近打开过的语种预热）",
            cache.contains("fun warm(context: Context, languages: List<EditorLanguage>)"),
        )
    }

    @Test
    fun `分词在后台线程算，一次只飞一批`() {
        val view = source("BranchbaseEditorView.kt")
        listOf(
            "private val highlightTokenizeExecutor = Executors.newSingleThreadExecutor",
            "highlightTokenizeExecutor.execute {",
            "worker.run(batch, HIGHLIGHT_BATCH_BUDGET_NANOS, cancelled, beat)",
            "post { onHighlightBatch(session, generation, result) }",
            "if (highlightInFlight) return",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", view.contains(it)) }
        assertFalse("主线程上不应再直接分词", view.contains("session.highlight("))
    }

    @Test
    fun `换语种、改文本、释放都会取消后台的活`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "后台每算一行之前对一次「还是不是这一批」",
            view.contains("val cancelled = { released || highlightGeneration != generation }"),
        )
        assertTrue(
            "过期的结果不并进会话",
            view.contains("if (generation == highlightGeneration && highlightSession === session) {"),
        )
        val apply = view.substringAfter("fun applyHighlight(").substringBefore("private fun rethemeHighlight")
        assertTrue("换语种要作废手上的活", apply.contains("highlightGeneration++"))
        val changed = view.substringAfter("private fun onHighlightTextChanged").substringBefore("private fun shiftHighlightGroups")
        assertTrue("文本变了要作废手上的活", changed.contains("highlightGeneration++"))
        val release = view.substringAfter("fun release()").substringBefore("// ───────────────────── 对外：撤销 / 重做")
        listOf(
            "highlightGeneration++",
            "highlightTokenizeExecutor.shutdownNow()",
            "removeCallbacks(highlightWatchdog)",
        ).forEach { assertTrue("release 缺 $it", release.contains(it)) }
    }

    @Test
    fun `看门狗盯着后台心跳，卡死就整页退回无高亮`() {
        val view = source("BranchbaseEditorView.kt")
        listOf(
            "private val highlightBeat = AtomicLong(0L)",
            "val beat = { highlightBeat.set(System.nanoTime()) }",
            "postDelayed(highlightWatchdog, HIGHLIGHT_WATCHDOG_MS)",
            "if (System.nanoTime() - highlightBeat.get() > HIGHLIGHT_STALL_NANOS) {",
            "highlightHung = true",
            "highlightTokenizeExecutor.shutdownNow()",
            "const val HIGHLIGHT_STALL_NANOS",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", view.contains(it)) }
        val watchdog = view.substringAfter("private val highlightWatchdog = Runnable {").substringBefore("/** 文本正在变")
        assertTrue("卡死之后要退回无高亮", watchdog.contains("disableHighlight()"))
        assertTrue(
            "卡死过就不再派活",
            Regex("""if \(highlightStale \|\| released \|\| highlightHung\) return""").containsMatchIn(view),
        )
    }

    @Test
    fun `只给可见行附近挂 span，更远的行只预取 token`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "挂 span 的范围之外再多算一些行的 token",
            view.contains("val wideFirst = max(0, near.first - HIGHLIGHT_PREFETCH_LINES)"),
        )
        assertTrue(
            "手头算好的先挂上（817 起窗口按逻辑行算，anchor 是视口顶上那一排的起点）",
            view.contains("applyHighlightWindow(session, text, session.window(wideFirst, wideLast), near.first, near.last, anchor)"),
        )
        val apply = view.substringAfter("private fun applyHighlightWindow(").substringBefore("private fun scheduleHighlightWatchdog")
        assertTrue("滚出挂 span 范围的行摘掉", apply.contains("if (entry.key in nearFirst..nearLast) continue"))
        assertTrue("只挂范围内的行", apply.contains("for (line in max(ready.first, nearFirst)..min(ready.last, nearLast))"))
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
