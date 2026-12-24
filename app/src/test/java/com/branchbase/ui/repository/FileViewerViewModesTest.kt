package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文件页视图轨道（Markdown / 代码 / 纯文本）的钉子（versionCode 601）。
 *
 * 两层：
 * 1. 段数是纯函数 [fileViewModes] —— 只有 `.md` / `.markdown` 给三段，其余两段；
 * 2. 壳必须把轨道卡与 Markdown 预览接上，且「按编辑时从 Markdown 落到代码」。
 *
 * 第 2 层是源码级钉子（套路同 `FileEditorWiringTest`）：轨道滑没滑、预览画没画只有真机肉眼可见，
 * JVM 单测里没有 Compose 运行时，只能把规则钉在源码上。
 */
class FileViewerViewModesTest {

    private val viewerPath = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"
    private val previewPath = "src/main/java/com/branchbase/ui/repository/FileViewerMarkdownPreview.kt"
    private val screenPath = "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt"

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    // ───────────────── 段数（纯函数） ─────────────────

    @Test
    fun `md 与 markdown 给三段且 Markdown 在最前`() {
        listOf("README.md", "docs/guide.markdown", "a.MD", "x/y/z.Markdown").forEach { path ->
            assertEquals(
                "$path 应给三段（Markdown / 代码 / 纯文本）",
                listOf(FileViewMode.MARKDOWN, FileViewMode.CODE, FileViewMode.PLAIN),
                fileViewModes(path),
            )
        }
    }

    @Test
    fun `其余文件只给两段`() {
        listOf("main.kt", "core/src/lib.rs", "LICENSE", "data.json", "notes.txt", "Makefile").forEach { path ->
            assertEquals(
                "$path 不是 Markdown：给两段（代码 / 纯文本），不给「点了必然空」的分段",
                listOf(FileViewMode.CODE, FileViewMode.PLAIN),
                fileViewModes(path),
            )
        }
    }

    @Test
    fun `目录名里的点不算扩展名`() {
        // `docs/v1.2/README` 的「最后一个点之后」是 `2/README`，不是扩展名
        assertEquals(listOf(FileViewMode.CODE, FileViewMode.PLAIN), fileViewModes("docs/v1.2/README"))
        assertEquals(listOf(FileViewMode.CODE, FileViewMode.PLAIN), fileViewModes("docs/v1.2/README.txt"))
        assertEquals(listOf(FileViewMode.MARKDOWN, FileViewMode.CODE, FileViewMode.PLAIN), fileViewModes("docs/v1.2/README.md"))
    }

    // ───────────────── 壳的接线（源码级） ─────────────────

    @Test
    fun `文件页接上轨道卡与 Markdown 预览`() {
        val text = source(viewerPath)
        listOf("FileViewModeTrack(", "FileViewerMarkdownPreview(").forEach {
            assertTrue("文件页漏接了 $it", text.contains(it))
        }
    }

    @Test
    fun `Markdown 预览走的是 README 渲染器`() {
        // 601–603 用的评论渲染器没有图片与表格，README 的徽章行与表格会原样漏出标记（真机所见）。
        // 预览必须走仓库首页 README 的那一套：GitHub /markdown → HTML → WebView。
        val preview = source(previewPath)
        listOf("markdownToHtml(", "ReadmeWebView(").forEach {
            assertTrue("预览漏接了 $it", preview.contains(it))
        }
        assertFalse(
            "文件页不该再拿评论渲染器当预览",
            source(viewerPath).contains("FileViewerMarkdownBody(") || source(viewerPath).contains("MarkdownLinkBase("),
        )
        assertFalse(
            "模块的评论渲染器不该留着为文件页预览拆出来的 MarkdownBlock",
            source("../feature-browse/src/main/java/com/branchbase/ui/repository/MarkdownBody.kt").contains("fun MarkdownBlock("),
        )
    }

    @Test
    fun `轨道只在正文就绪时画`() {
        // 加载中 / 出错时没有可切换的正文，画出来就是一枚点了没反应的分段
        val text = source(viewerPath)
        assertTrue(
            "「正文就绪」必须是「非加载中且无错误」",
            Regex("""val ready = !loading && error == null""").containsMatchIn(text),
        )
        assertTrue(
            "轨道卡必须包在 ready 里",
            Regex("""if \(ready\) \{\s*FileViewModeTrack\(""").containsMatchIn(text),
        )
    }

    @Test
    fun `按编辑时从 Markdown 落到代码`() {
        // 轨道只管「怎么看」，但预览里没有能打字的地方：按「编辑」时必须落到可编辑的视图
        assertTrue(
            "onEdit 里应在进入编辑态时把 Markdown 切成代码",
            Regex("""editing = true\s+draft = content[\s\S]{0,240}?viewMode = FileViewMode\.CODE""")
                .containsMatchIn(source(viewerPath)),
        )
    }

    @Test
    fun `编辑态下的预览读的是草稿`() {
        assertTrue(
            "编辑态切到 Markdown 时预览的应是草稿（不是原文）",
            Regex("""val previewSource = if \(editing\) draft else content""").containsMatchIn(source(viewerPath)),
        )
    }

    @Test
    fun `编辑态切到预览时编辑器留在组合里`() {
        // 方案 A：切回代码时光标与撤销历史还在 —— 只能靠「不销毁编辑器」保证
        val text = source(viewerPath)
        assertTrue(
            "编辑态里编辑器必须始终组合（预览只是盖在它上面）",
            Regex("""if \(editing\) \{[\s\S]{0,600}?BranchbaseCodeEditor\(""").containsMatchIn(text),
        )
        assertTrue(
            "预览期间编辑器应被隐藏（alpha 0）并设为只读",
            Regex("""alpha\(if \(viewMode == FileViewMode\.MARKDOWN\) 0f else 1f\)""").containsMatchIn(text) &&
                Regex("""readOnly = viewMode == FileViewMode\.MARKDOWN""").containsMatchIn(text),
        )
    }

    // ───────────────── 预览的目录（versionCode 608） ─────────────────

    @Test
    fun `目录从脚本结果里解析出来`() {
        // evaluateJavascript 把 JS 字符串包成 JSON 字符串字面量；五级及更深的标题不收
        val raw = "\"[[0,1,\\\"Branchbase\\\"],[2,2,\\\"安装\\\"],[3,5,\\\"太深\\\"]]\""
        assertEquals(listOf(OutlineHeading(0, 1, "Branchbase"), OutlineHeading(2, 2, "安装")), parseOutline(raw))
    }

    @Test
    fun `目录结果形状不对就当作没有`() {
        listOf(
            null,
            "null",
            "",
            "\"\"",
            "\"not json\"",
            "\"[1,2]\"",
            "\"[[\\\"x\\\",2,\\\"t\\\"]]\"",
            "\"[[0,0,\\\"\\\"]]\"",
        ).forEach { assertEquals("「$it」不该解析出目录", emptyList<OutlineHeading>(), parseOutline(it)) }
    }

    @Test
    fun `目录的入口、面板与跳转都接上了`() {
        val text = source(viewerPath)
        listOf(
            "onOutline = { outline = it }",
            "jumpTo = outlineJump",
            "onJumped = { outlineJump = null }",
            "FileViewerOutlineSheet(",
            "BranchbaseIcons.Filled.Menu",
            "R.string.markdown_outline",
            "outline.size >= 2",
            // 换文件时清空：上一个文件的小标题不该出现在新文件上
            "var outline by remember(path) { mutableStateOf<List<OutlineHeading>>(emptyList()) }",
        ).forEach { assertTrue("文件页漏接了 $it", text.contains(it)) }
        val preview = source(previewPath)
        listOf("onDocumentReady = { readyCount++ }", "evaluateJavascript(OUTLINE_LIST_JS)", "outlineTopJs(target.index)").forEach {
            assertTrue("预览漏接了 $it", preview.contains(it))
        }
    }

    // ───────────────── 预览跳转的后退栈（versionCode 605） ─────────────────

    @Test
    fun `预览里跳到另一个文件后返回先回到上一个文件`() {
        // 604 的跳转是就地换页且返回直接退出文件页：跳一次就回不去。605 起返回先弹栈。
        val text = source(screenPath)
        assertTrue(
            "预览里的跳转要走压栈",
            text.contains("openFilePage(target, lines, current?.let { FileVisit(it.first, it.second, mode, line) })"),
        )
        assertTrue("系统返回键要先弹栈", text.contains("is RepoRoute.File -> leaveFilePage()"))
        assertTrue("顶栏的返回也要先弹栈", text.contains("onBack = { leaveFilePage() }"))
        assertTrue(
            "弹栈回到上一个文件",
            Regex("""fileBackStack\.lastOrNull\(\)[\s\S]{0,200}?filePage = previous\.path to previous\.lines""").containsMatchIn(text),
        )
        assertTrue(
            "从别处重新进来时栈清空",
            Regex("""val current = filePage\s+fileBackStack = if \(current != null\) fileBackStack \+ FileVisit\(current\.first""")
                .containsMatchIn(text),
        )
    }

    // ───────────────── 纯文本的悬挂缩进（versionCode 607） ─────────────────

    @Test
    fun `列表项与引用的标记被认出来`() {
        assertEquals("- ", hangingPrefix("- 基线见 `docs/specs/ui-design.md`"))
        assertEquals("* ", hangingPrefix("* x"))
        assertEquals("+ ", hangingPrefix("+ x"))
        assertEquals("1. ", hangingPrefix("1. x"))
        assertEquals("12) ", hangingPrefix("12) x"))
        assertEquals("- [ ] ", hangingPrefix("- [ ] 待办"))
        assertEquals("- [x] ", hangingPrefix("- [x] 已办"))
        assertEquals("  - ", hangingPrefix("  - 嵌套"))
        assertEquals("> ", hangingPrefix("> 引用"))
        assertEquals(">", hangingPrefix(">no space"))
        assertEquals(">> ", hangingPrefix(">> 套两层"))
        assertEquals("> - ", hangingPrefix("> - 引用里的列表"))
        assertEquals("    ", hangingPrefix("    缩进的正文"))
    }

    @Test
    fun `不是标记的不缩进`() {
        listOf(
            "基线见 `docs`",
            "---",
            "***",
            "# 标题",
            "-item",
            "1.no space",
            "1000000000. 十位数不是有序列表",
            "",
        ).forEach { assertEquals("「$it」不该有标记", "", hangingPrefix(it)) }
    }

    @Test
    fun `纯文本正文按标记做悬挂缩进`() {
        val plain = source("src/main/java/com/branchbase/ui/repository/FileViewerViewModes.kt")
            .substringAfter("fun FileViewerPlainBody(")
        assertTrue("续行缩进要用 TextIndent", plain.contains("style = TextStyle(textIndent = TextIndent(firstLine = 0.sp, restLine = restIndent))"))
        assertTrue("缩进量按标记实际宽度量", plain.contains("measurer.measure(AnnotatedString(prefix)"))
        assertTrue("标记宽度要带主题字体", plain.contains("LocalTextStyle.current.merge("))
    }

    // ───────────────── 三段视图的位置对齐（versionCode 606） ─────────────────

    @Test
    fun `位置换算首尾对齐且单调`() {
        val content = (1..60).joinToString("\n") { i ->
            when {
                i % 7 == 0 -> "## 小节 $i"
                i % 5 == 0 -> ""
                else -> "第 $i 段正文，".repeat(1 + i % 4)
            }
        }
        val anchor = FileViewAnchor.of(content)
        assertEquals(content.lines().size, anchor.lineCount)
        assertEquals(0f, anchor.fractionOfLine(0), 0f)
        var last = 0f
        for (line in 0 until anchor.lineCount) {
            val f = anchor.fractionOfLine(line)
            assertTrue("第 $line 行的位置应不小于上一行", f >= last)
            assertTrue("第 $line 行的位置应在 0..1 之间", f in 0f..1f)
            // 滚到这一行的位置，最上面就是这一行
            assertEquals("滚到第 $line 行的位置应回到第 $line 行", line, anchor.lineAtFraction(f))
            last = f
        }
        assertEquals(0, anchor.lineAtFraction(-1f))
        assertEquals(anchor.lineCount - 1, anchor.lineAtFraction(2f))
    }

    @Test
    fun `标题比正文占得多、空行占得少`() {
        // 「# 标题 / 空行 / 正文」：标题算两行高，空行算三分之二，正文一行
        val anchor = FileViewAnchor.of("# 标题\n\n正文")
        assertTrue("标题应占一半以上", anchor.fractionOfLine(1) > 0.5f)
        assertTrue("空行只占不到一行", anchor.fractionOfLine(2) - anchor.fractionOfLine(1) < anchor.fractionOfLine(1))
    }

    @Test
    fun `长行按折行数算权重`() {
        // 400 列的正文一行 = 10 行高（每行约 40 列）；东亚文字算两列。
        // fractionOfLine 是这一行**起点**的位置：正文「x」占 1，长行占 10，所以长行从 1/11 处开始。
        assertEquals(1f / 11f, FileViewAnchor.of("x\n" + "a".repeat(400)).fractionOfLine(1), 1e-4f)
        assertEquals(1f, FileViewAnchor.of("x\n" + "a".repeat(400)).fractionOfLine(2), 1e-4f)
        assertEquals(1f / 11f, FileViewAnchor.of("x\n" + "字".repeat(200)).fractionOfLine(1), 1e-4f)
        // 围栏里的代码按 50 列折行：100 列 = 2 行高
        val fenced = FileViewAnchor.of("```\n" + "a".repeat(100) + "\n```")
        assertEquals(0.5f / 3f, fenced.fractionOfLine(1), 1e-4f)
        assertEquals(2.5f / 3f, fenced.fractionOfLine(2), 1e-4f)
    }

    @Test
    fun `空正文不越界`() {
        // 空正文只有一行（空行）；越界的行号夹到两端
        val anchor = FileViewAnchor.of("")
        assertEquals(1, anchor.lineCount)
        assertEquals(0f, anchor.fractionOfLine(0), 0f)
        assertEquals(0f, anchor.fractionOfLine(-5), 0f)
        assertEquals(1f, anchor.fractionOfLine(99), 0f)
        assertEquals(0, anchor.lineAtFraction(0.5f))
    }

    @Test
    fun `三段的滚动状态都留在页面上`() {
        val text = source(viewerPath)
        listOf(
            // 位置由页面持有：切走再切回来不丢
            "scrollState = previewScroll",
            "holder = previewHolder",
            "state = plainListState",
            "scrollAnchor = viewAnchor",
            "scrollAnchor = editAnchor",
            // 切换时先读离开那一段的位置，再让进入的那一段摆过去
            "onSelect = { selectView(it) }",
            "anchorLine = currentAnchorLine()",
            "editAnchor.scrollToLine(anchorLine)",
            "viewAnchor.scrollToLine(anchorLine)",
            "plainListState.scrollToItem(anchorLine)",
            // 跳到另一个文件时把落点交给宿主，返回时按它恢复
            "onOpenFile(target, dest.lines, viewMode, currentAnchorLine())",
            "visit?.viewMode?.takeIf { it in viewModes }",
            "mutableIntStateOf(visit?.line ?: 0)",
        ).forEach { assertTrue("文件页漏接了 $it", text.contains(it)) }
        assertTrue(
            "返回上一个文件时宿主要把落点传回来",
            source(screenPath).contains("visit = fileVisit"),
        )
        assertTrue(
            "离开页面时要销毁预览的 WebView",
            Regex("""DisposableEffect\(Unit\) \{ onDispose \{ previewHolder\.release\(\) \} \}""").containsMatchIn(text),
        )
    }

    @Test
    fun `编辑器的滚动位置按行读写`() {
        val anchor = source("../editor/src/main/java/com/branchbase/editor/EditorScrollAnchor.kt")
        listOf("val firstVisibleLine: Int", "fun scrollToLine(line: Int)", "firstVisibleLine()", "scrollToLineNow(").forEach {
            assertTrue("EditorScrollAnchor 缺 $it", anchor.contains(it))
        }
        val editor = source("../editor/src/main/java/com/branchbase/editor/BranchbaseCodeEditor.kt")
        assertTrue("编辑器要把实例交给锚点", editor.contains("scrollAnchor?.attach(this)"))
        assertTrue("释放时要断开", editor.contains("scrollAnchor?.attach(null)"))
    }

    // ───────────────── 底色与排版（versionCode 602） ─────────────────

    @Test
    fun `底色跟着选项走`() {
        val text = source(viewerPath)
        assertTrue("代码面仍是 CodeSyntax.CodeBg", Regex("""val codeSurface = CodeSyntax\.CodeBg""").containsMatchIn(text))
        assertTrue(
            "Markdown 与纯文本落在白面（Primer.BackgroundPrimary）",
            Regex("""val pageSurface = if \(ready && viewMode != FileViewMode\.CODE\) Primer\.BackgroundPrimary else codeSurface""")
                .containsMatchIn(text),
        )
        assertTrue(
            "纯文本的编辑器底色也是白面",
            Regex("""val editorSurface = if \(viewMode == FileViewMode\.PLAIN\) Primer\.BackgroundPrimary else codeSurface""")
                .containsMatchIn(text),
        )
    }

    @Test
    fun `纯文本正文是比例字体、换行、无行号`() {
        val text = source(viewerPath)
        assertTrue("查看态的纯文本必须有自己的正文", text.contains("FileViewerPlainBody("))
        val plain = source("src/main/java/com/branchbase/ui/repository/FileViewerViewModes.kt")
            .substringAfter("fun FileViewerPlainBody(")
        listOf("Monospace", "CodeSyntax.LineNo", "CodeSyntax.CodeBg").forEach {
            assertFalse("纯文本正文不该带 $it（那是代码视图的）", plain.contains(it))
        }
        assertTrue("纯文本正文的字号行高是 14 / 22", plain.contains("fontSize = 14.sp") && plain.contains("lineHeight = 22.sp"))
    }

    @Test
    fun `纯文本的编辑排版与只读正文同一套字号行高`() {
        val text = source(viewerPath)
        assertTrue(
            "编辑态纯文本走 EditorAppearance.PLAIN",
            Regex("""appearance = if \(viewMode == FileViewMode\.PLAIN\) EditorAppearance\.PLAIN else EditorAppearance\.CODE""")
                .containsMatchIn(text),
        )
    }
}
