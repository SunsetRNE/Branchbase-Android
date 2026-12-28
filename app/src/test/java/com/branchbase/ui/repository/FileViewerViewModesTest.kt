package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文件页视图段的钉子（versionCode 601；741 起入口从视图轨道改成工具顶栏的「更多」列表；806 起 Markdown 多一段「实时预览」；
 * 815 起按「预览 / 编辑」分成两组）。
 *
 * 两层：
 * 1. 段数是纯函数 [fileViewModes] —— 只有 `.md` / `.markdown` 给四段（预览两段、编辑两段），其余两段；打开时落在哪一段是 [defaultViewMode]；
 * 2. 壳必须把工具顶栏、「更多」列表与 Markdown 预览接上，视图轨道不许再出现。
 *
 * 第 2 层是源码级钉子（套路同 `FileEditorWiringTest`）：列表开没开、预览画没画只有真机肉眼可见，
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
    fun `md 与 markdown 给四段：预览两段、编辑两段`() {
        listOf("README.md", "docs/guide.markdown", "a.MD", "x/y/z.Markdown").forEach { path ->
            assertEquals(
                "$path 应给四段（预览：Markdown / 纯文本；编辑：Markdown / 代码行）",
                listOf(FileViewMode.MARKDOWN_PREVIEW, FileViewMode.PLAIN_PREVIEW, FileViewMode.MARKDOWN_EDIT, FileViewMode.CODE_EDIT),
                fileViewModes(path),
            )
        }
    }

    @Test
    fun `预览只读、编辑能打字：每一段各归各组，列表里先预览后编辑`() {
        assertEquals(FileViewGroup.PREVIEW, FileViewMode.MARKDOWN_PREVIEW.group)
        assertEquals(FileViewGroup.PREVIEW, FileViewMode.PLAIN_PREVIEW.group)
        assertEquals(FileViewGroup.PREVIEW, FileViewMode.HTML_PREVIEW.group)
        assertEquals(FileViewGroup.EDIT, FileViewMode.MARKDOWN_EDIT.group)
        assertEquals(FileViewGroup.EDIT, FileViewMode.CODE_EDIT.group)
        assertEquals(
            listOf(FileViewGroup.PREVIEW, FileViewGroup.PREVIEW, FileViewGroup.EDIT, FileViewGroup.EDIT),
            fileViewModes("README.md").map { it.group },
        )
        assertEquals(
            listOf(FileViewGroup.PREVIEW, FileViewGroup.PREVIEW, FileViewGroup.EDIT),
            fileViewModes("index.html").map { it.group },
        )
        assertEquals(
            listOf(FileViewGroup.PREVIEW, FileViewGroup.EDIT),
            fileViewModes("main.kt").map { it.group },
        )
    }

    @Test
    fun `html 与 htm 多一段 HTML 预览，其余不多给`() {
        listOf("index.html", "docs/page.htm", "a.HTML", "x/y/z.Htm").forEach { path ->
            assertEquals(
                "$path 应给三段（预览：HTML / 纯文本；编辑：代码行）",
                listOf(FileViewMode.HTML_PREVIEW, FileViewMode.PLAIN_PREVIEW, FileViewMode.CODE_EDIT),
                fileViewModes(path),
            )
        }
        // `.xhtml` / `.htmlx` / `html.txt` 不是 HTML；目录名里的 html 也不算
        listOf("page.xhtml", "a.htmlx", "html.txt", "docs/v1.2/html").forEach { path ->
            assertEquals("$path 不该有 HTML 预览", listOf(FileViewMode.PLAIN_PREVIEW, FileViewMode.CODE_EDIT), fileViewModes(path))
        }
    }

    @Test
    fun `HTML 预览的基准网址：文件所在目录的 raw 路径，逐段编码`() {
        assertEquals("https://github.com/o/r/raw/main/", htmlPreviewBaseUrl("github.com", "o", "r", "main", "index.html"))
        assertEquals("https://github.com/o/r/raw/main/docs/", htmlPreviewBaseUrl("github.com", "o", "r", "main", "docs/index.html"))
        assertEquals("https://github.com/o/r/raw/main/docs/a%20b/", htmlPreviewBaseUrl("github.com", "o", "r", "main", "docs/a b/index.html"))
        // 分支名里的斜杠不编码
        assertEquals("https://github.com/o/r/raw/feature/x/docs/", htmlPreviewBaseUrl("github.com", "o", "r", "feature/x", "docs/index.html"))
        // 目录名里的点不是扩展名：`docs/v1.2/index.html` 的目录是 `docs/v1.2`
        assertEquals("https://github.com/o/r/raw/main/docs/v1.2/", htmlPreviewBaseUrl("github.com", "o", "r", "main", "docs/v1.2/index.html"))
    }

    @Test
    fun `打开时落在哪一段`() {
        val markdown = fileViewModes("README.md")
        val code = fileViewModes("main.kt")
        assertEquals("`.md` 落在 Markdown 编辑", FileViewMode.MARKDOWN_EDIT, defaultViewMode(markdown, newFile = false, highlighted = true))
        assertEquals(
            "Markdown 高亮关着时落 Markdown 预览（Markdown 编辑要有语法才画得出来）",
            FileViewMode.MARKDOWN_PREVIEW,
            defaultViewMode(markdown, newFile = false, highlighted = false),
        )
        assertEquals("新文件落代码行编辑", FileViewMode.CODE_EDIT, defaultViewMode(markdown, newFile = true, highlighted = true))
        assertEquals("新文件落代码行编辑", FileViewMode.CODE_EDIT, defaultViewMode(markdown, newFile = true, highlighted = false))
        assertEquals(FileViewMode.CODE_EDIT, defaultViewMode(code, newFile = false, highlighted = true))
        assertEquals(FileViewMode.CODE_EDIT, defaultViewMode(code, newFile = false, highlighted = false))
    }

    @Test
    fun `其余文件只给两段`() {
        listOf("main.kt", "core/src/lib.rs", "LICENSE", "data.json", "notes.txt", "Makefile", "page.xhtml", "a.htmlx").forEach { path ->
            assertEquals(
                "$path 不是 Markdown：给两段（纯文本预览 / 代码行编辑），不给「点了必然空」的分段",
                listOf(FileViewMode.PLAIN_PREVIEW, FileViewMode.CODE_EDIT),
                fileViewModes(path),
            )
        }
    }

    @Test
    fun `目录名里的点不算扩展名`() {
        // `docs/v1.2/README` 的「最后一个点之后」是 `2/README`，不是扩展名
        assertEquals(listOf(FileViewMode.PLAIN_PREVIEW, FileViewMode.CODE_EDIT), fileViewModes("docs/v1.2/README"))
        assertEquals(listOf(FileViewMode.PLAIN_PREVIEW, FileViewMode.CODE_EDIT), fileViewModes("docs/v1.2/README.txt"))
        assertEquals(
            listOf(FileViewMode.MARKDOWN_PREVIEW, FileViewMode.PLAIN_PREVIEW, FileViewMode.MARKDOWN_EDIT, FileViewMode.CODE_EDIT),
            fileViewModes("docs/v1.2/README.md"),
        )
        assertEquals(
            listOf(FileViewMode.HTML_PREVIEW, FileViewMode.PLAIN_PREVIEW, FileViewMode.CODE_EDIT),
            fileViewModes("docs/v1.2/index.html"),
        )
    }

    // ───────────────── 壳的接线（源码级） ─────────────────

    @Test
    fun `文件页接上工具顶栏与「更多」列表`() {
        val text = source(viewerPath)
        listOf("FileViewerToolBar(", "FileViewerModeSheet(", "FileViewerMarkdownPreview(").forEach {
            assertTrue("文件页漏接了 $it", text.contains(it))
        }
        assertFalse("视图轨道已拆（741）", text.contains("FileViewModeTrack("))
        val modes = source("src/main/java/com/branchbase/ui/repository/FileViewerViewModes.kt")
        assertTrue("工具顶栏在视图文件里", modes.contains("fun FileViewerToolBar("))
        assertTrue("「更多」列表在视图文件里", modes.contains("fun FileViewerModeSheet("))
        listOf(
            "FileViewGroup.entries.forEach { group ->",
            "stringResource(group.labelRes())",
            "FileViewMode.MARKDOWN_PREVIEW -> R.string.view_mode_markdown_preview",
            "FileViewMode.PLAIN_PREVIEW -> R.string.view_mode_plain_text_preview",
            "FileViewMode.MARKDOWN_EDIT -> R.string.view_mode_markdown_edit",
            "FileViewMode.CODE_EDIT -> R.string.view_mode_code_edit",
            "FileViewGroup.PREVIEW -> R.string.view_mode_group_preview",
            "FileViewGroup.EDIT -> R.string.view_mode_group_edit",
        ).forEach { assertTrue("「更多」列表漏了 $it", modes.contains(it)) }
        assertFalse("轨道卡没人再调", modes.contains("fun FileViewModeTrack("))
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
    fun `工具顶栏始终在，不按正文就绪开关`() {
        val text = source(viewerPath)
        assertTrue(
            "「正文就绪」必须是「非加载中且无错误」",
            Regex("""val ready = !loading && error == null""").containsMatchIn(text),
        )
        // 工具顶栏加载完才出现的话，下面那排动作会被顶下去一截
        assertTrue("工具顶栏接在壳里", text.contains("FileViewerToolBar(onMore = { showModeSheet = true })"))
        assertFalse(
            "工具顶栏不许包在 ready 里",
            Regex("""if \(ready\) \{\s*FileViewerToolBar\(""").containsMatchIn(text),
        )
    }

    @Test
    fun `编辑态下的预览读的是草稿`() {
        assertTrue(
            "编辑态切到 Markdown 时预览的应是草稿（不是原文）",
            Regex("""val previewSource = draft""").containsMatchIn(source(viewerPath)),
        )
    }

    @Test
    fun `编辑态切到预览时编辑器留在组合里`() {
        // 方案 A：切回代码时光标与撤销历史还在 —— 只能靠「不销毁编辑器」保证
        val text = source(viewerPath)
        assertTrue(
            "编辑器必须始终组合（预览只是盖在它上面）",
            Regex("""Box\(Modifier\.weight\(1f\)\.fillMaxWidth\(\)\) \{\s*BranchbaseCodeEditor\(""").containsMatchIn(text),
        )
        assertTrue(
            "WebView 画的预览（Markdown 与 HTML）期间编辑器应被隐藏（alpha 0）；三段预览都只读",
            text.contains("val webPreview = viewMode == FileViewMode.MARKDOWN_PREVIEW || viewMode == FileViewMode.HTML_PREVIEW") &&
                Regex("""alpha\(if \(webPreview\) 0f else 1f\)""").containsMatchIn(text) &&
                Regex("""readOnly = viewMode\.group == FileViewGroup\.PREVIEW""").containsMatchIn(text),
        )
    }

    @Test
    fun `HTML 预览接在文件页上：只读 WebView，脚本不跑`() {
        val text = source(viewerPath)
        listOf(
            "FileViewerHtmlPreview(",
            "htmlPreviewBaseUrl(host, owner, repo, ref, path)",
            "FileViewMode.HTML_PREVIEW -> FileViewAnchor.of(previewSource).lineAtFraction(htmlHolder.scrollFraction())",
            "htmlHolder.scrollToFraction(FileViewAnchor.of(previewSource).fractionOfLine(anchorLine))",
            "DisposableEffect(Unit) { onDispose { htmlHolder.release() } }",
        ).forEach { assertTrue("文件页漏接了 $it", text.contains(it)) }
        val preview = source("src/main/java/com/branchbase/ui/repository/FileViewerHtmlPreview.kt")
        listOf(
            // 脚本关着、本地文件读不了、混合内容不许
            "javaScriptEnabled = false",
            "allowFileAccess = false",
            "allowContentAccess = false",
            "mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW",
            // 联网的图片与样式照常
            "blockNetworkImage = false",
            "blockNetworkLoads = false",
            // 点链接不跳走
            "request.url.scheme != \"data\"",
            "webView.loadDataWithBaseURL(baseUrl, source, \"text/html\", \"utf-8\", null)",
            // 正文没变就不重新装载
            "if (!holder.needsLoad(source)) return@LaunchedEffect",
        ).forEach { assertTrue("HTML 预览漏了 $it", preview.contains(it)) }
        val modes = source("src/main/java/com/branchbase/ui/repository/FileViewerViewModes.kt")
        listOf(
            "FileViewMode.HTML_PREVIEW -> R.string.view_mode_html_preview",
            "FileViewMode.HTML_PREVIEW -> BranchbaseIcons.Filled.Visibility",
        ).forEach { assertTrue("视图文件漏了 $it", modes.contains(it)) }
        val strings = source("src/main/res/values/strings.xml")
        assertTrue("默认语言里要有这一段的文案", strings.contains("name=\"view_mode_html_preview\""))
        assertTrue("默认语言里要有「太大放不下」的文案", strings.contains("name=\"view_mode_html_preview_too_large\""))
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
            text.contains("openFilePage(target, current?.let { FileVisit(it, mode, line) })"),
        )
        assertTrue("系统返回键要先弹栈", text.contains("is RepoRoute.File -> leaveFilePage()"))
        assertTrue("顶栏的返回也要先弹栈", text.contains("onBack = { leaveFilePage() }"))
        assertTrue(
            "弹栈回到上一个文件",
            Regex("""fileBackStack\.lastOrNull\(\)[\s\S]{0,200}?filePage = previous\.path""").containsMatchIn(text),
        )
        assertTrue(
            "从别处重新进来时栈清空",
            Regex("""val current = filePage\s+fileBackStack = if \(current != null\) fileBackStack \+ FileVisit\(current,""")
                .containsMatchIn(text),
        )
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
            "scrollAnchor = editAnchor",
            // 切换时先读离开那一段的位置，再让进入的那一段摆过去
            "selectView(it)",
            "anchorLine = currentAnchorLine()",
            "editAnchor.scrollToLine(anchorLine)",
            // 跳到另一个文件时把落点交给宿主，返回时按它恢复
            "onOpenFile(target, viewMode, currentAnchorLine())",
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
            "Markdown 编辑与两段预览落在白面（Primer.BackgroundPrimary）",
            Regex("""val pageSurface = if \(ready && viewMode != FileViewMode\.CODE_EDIT\) Primer\.BackgroundPrimary else codeSurface""")
                .containsMatchIn(text),
        )
        assertTrue(
            "只有代码行编辑的编辑器底色是灰面",
            Regex("""val editorSurface = if \(viewMode == FileViewMode\.CODE_EDIT\) codeSurface else Primer\.BackgroundPrimary""")
                .containsMatchIn(text),
        )
    }

    @Test
    fun `Markdown 编辑接在文件页上`() {
        val text = source(viewerPath)
        listOf(
            // 语法是 Markdown 才收标记；只加样式，不改正文
            "livePreview = viewMode == FileViewMode.MARKDOWN_EDIT && highlightLanguage == EditorLanguage.MARKDOWN",
            // 默认自动换行、纯文本排版（比例字体、没有行号）、白面
            "val wordWrap = wrapOverride ?: (viewMode != FileViewMode.CODE_EDIT)",
            "appearance = if (viewMode == FileViewMode.CODE_EDIT) {",
            // 位置按行对齐（与代码行编辑 / 纯文本预览同一套）
            "FileViewMode.MARKDOWN_EDIT, FileViewMode.CODE_EDIT, FileViewMode.PLAIN_PREVIEW -> editAnchor.firstVisibleLine",
            // 两段编辑都要语法：语种按后缀定死、设置页的勾选只决定开不开、「语法选择」照常生效
            "if (viewMode.group == FileViewGroup.EDIT) HighlightPrefs.languageFor(context, path) else null",
            "if (viewMode.group == FileViewGroup.EDIT) syntaxChoice.resolve(autoLanguage) else null",
            // 打开时的默认段
            "defaultViewMode(viewModes, newFile, HighlightPrefs.languageFor(context, path) != null)",
            // 预览里搜的是源码、转到指定行也要先回到代码行编辑
            "if (viewMode.group == FileViewGroup.PREVIEW) selectView(FileViewMode.CODE_EDIT)",
        ).forEach { assertTrue("文件页漏接了 $it", text.contains(it)) }
        val modes = source("src/main/java/com/branchbase/ui/repository/FileViewerViewModes.kt")
        listOf(
            "FileViewMode.MARKDOWN_EDIT -> R.string.view_mode_markdown_edit",
            "FileViewMode.MARKDOWN_EDIT -> BranchbaseIcons.Filled.Edit",
        ).forEach { assertTrue("视图文件漏了 $it", modes.contains(it)) }
        assertTrue(
            "默认语言里要有这一段的文案",
            source("src/main/res/values/strings.xml").contains("name=\"view_mode_markdown_edit\""),
        )
    }

    @Test
    fun `Markdown 编辑与纯文本预览的排版与只读正文同一套字号行高`() {
        val text = source(viewerPath)
        assertTrue(
            "Markdown 编辑与纯文本预览走 EditorAppearance.PLAIN，代码行编辑走 CODE",
            Regex("""appearance = if \(viewMode == FileViewMode\.CODE_EDIT\) \{\s+EditorAppearance\.CODE\s+\} else \{\s+EditorAppearance\.PLAIN\s+\},""")
                .containsMatchIn(text),
        )
    }
}
