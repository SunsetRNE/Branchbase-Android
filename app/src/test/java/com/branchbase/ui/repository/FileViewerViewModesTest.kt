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

    // ───────────────── 预览跳转的后退栈（versionCode 605） ─────────────────

    @Test
    fun `预览里跳到另一个文件后返回先回到上一个文件`() {
        // 604 的跳转是就地换页且返回直接退出文件页：跳一次就回不去。605 起返回先弹栈。
        val text = source(screenPath)
        assertTrue(
            "预览里的跳转要走压栈",
            text.contains("onOpenFile = { target, lines -> openFilePage(target, lines) }"),
        )
        assertTrue("系统返回键要先弹栈", text.contains("is RepoRoute.File -> leaveFilePage()"))
        assertTrue("顶栏的返回也要先弹栈", text.contains("onBack = { leaveFilePage() }"))
        assertTrue(
            "弹栈回到上一个文件",
            Regex("""fileBackStack\.lastOrNull\(\)[\s\S]{0,200}?filePage = previous""").containsMatchIn(text),
        )
        assertTrue(
            "从别处重新进来时栈清空",
            Regex("""val current = filePage\s+fileBackStack = if \(current != null\) fileBackStack \+ current else emptyList\(\)""")
                .containsMatchIn(text),
        )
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
